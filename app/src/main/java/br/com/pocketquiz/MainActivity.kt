/*
 * PocketQuiz
 *
 * PT-BR: Aplicativo Android para estudo e resolução offline de questões de
 * diferentes áreas, com bancos importados pelo usuário. Desenvolvido de forma
 * independente por Pablo Phillipe Cândido dos Santos. Ferramentas de IA generativa
 * foram utilizadas como apoio; concepção, implementação, integração e verificação
 * são de responsabilidade do autor.
 *
 * EN: Native Android app for offline question-based learning across subjects,
 * with user-imported question banks. Independently developed by Pablo Phillipe
 * Cândido dos Santos. Generative AI tools assisted development; the author is
 * responsible for design, implementation, integration, and verification.
 *
 * ES: Aplicación nativa Android para estudiar preguntas de distintas áreas sin
 * conexión, con bancos importados por el usuario. Desarrollada de forma
 * independiente por Pablo Phillipe Cândido dos Santos. Se utilizaron herramientas
 * de IA generativa como apoyo; el autor es responsable del diseño, desarrollo,
 * integración y verificación.
 *
 * Currículo Lattes: http://lattes.cnpq.br/9500873674712528
 */

package br.com.pocketquiz

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.pocketquiz.ui.screens.BankDetailScreen
import br.com.pocketquiz.ui.screens.BanksHomeContent
import br.com.pocketquiz.ui.screens.FavoritesScreen
import br.com.pocketquiz.ui.screens.SessionScreen
import br.com.pocketquiz.ui.screens.SessionSummaryScreen
import br.com.pocketquiz.ui.screens.SettingsScreen
import br.com.pocketquiz.ui.screens.StatsScreen
import br.com.pocketquiz.ui.theme.PocketQuizTheme
import br.com.pocketquiz.ui.i18n.Text
import br.com.pocketquiz.ui.i18n.uiString
import br.com.pocketquiz.ui.i18n.LocalAppLanguage
import br.com.pocketquiz.ui.i18n.UiTranslations
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Limita a leitura *durante* a importação para evitar carregar arquivos enormes
// antes de verificar seu tamanho. Não utiliza rede nem permissões de armazenamento amplo.
private fun readBoundedJson(context: Context, uri: android.net.Uri): String {
    val limit = 50_000_000
    val builder = StringBuilder()
    context.contentResolver.openInputStream(uri)?.use { input ->
        BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
            val buffer = CharArray(8192)
            while (true) {
                val read = reader.read(buffer)
                if (read < 0) break
                if (builder.length + read > limit) {
                    throw IllegalArgumentException("Arquivo JSON excede 50 milhões de caracteres")
                }
                builder.append(buffer, 0, read)
            }
        }
    } ?: error("Não foi possível abrir o arquivo")
    return builder.toString()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val model: QuizViewModel = viewModel()
            val appState by model.uiState.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalAppLanguage provides appState.language) {
                PocketQuizTheme(darkTheme = when (appState.themePreference) {
                    ThemePreference.LIGHT -> false
                    ThemePreference.DARK -> true
                    ThemePreference.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
                }) {
                    PocketQuizApp(viewModel = model)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PocketQuizApp(viewModel: QuizViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshFromDisk()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }


    var pendingExportJson by remember { mutableStateOf<String?>(null) }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val readResult = runCatching {
                    withContext(Dispatchers.IO) {
                        readBoundedJson(context, uri)
                    }
                }
                readResult.onSuccess { text ->
                    // URI de documento não garante que lastPathSegment seja o nome real.
                    // O provedor informa o título por OpenableColumns.DISPLAY_NAME.
                    val displayName = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.query(
                                uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                            )?.use { cursor ->
                                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
                            }
                        }.getOrNull()
                    }
                    val name = ImportedBankName.fromFile(displayName, uri.lastPathSegment)
                    viewModel.importFromJsonText(name, text)
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(UiTranslations.translate("Erro ao ler arquivo: ${err.message}", state.language))
                }
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val readResult = runCatching {
                    withContext(Dispatchers.IO) {
                        readBoundedJson(context, uri)
                    }
                }
                readResult.onSuccess { text ->
                    viewModel.restoreBackupText(text)
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(UiTranslations.translate("Erro ao abrir backup: ${err.message}", state.language))
                }
            }
        }
    }

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val payload = pendingExportJson
        pendingExportJson = null
        if (uri != null && payload != null) {
            scope.launch {
                val writeResult = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(payload.toByteArray(Charsets.UTF_8))
                        } ?: error("Não foi possível gravar o arquivo")
                    }
                }
                writeResult.onSuccess {
                    snackbarHostState.showSnackbar(UiTranslations.translate("Arquivo JSON salvo com sucesso.", state.language))
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(UiTranslations.translate("Falha ao salvar: ${err.message}", state.language))
                }
            }
        }
    }

    LaunchedEffect(state.message) {
        val msg = state.message
        if (msg != null) {
            snackbarHostState.showSnackbar(UiTranslations.translate(msg, state.language))
            viewModel.clearMessage()
        }
    }

    BackHandler(
        enabled = state.currentScreen != AppScreen.HOME ||
            state.currentTab != HomeTab.BANKS || state.importing
    ) {
        when {
            state.importing -> scope.launch {
                snackbarHostState.showSnackbar(UiTranslations.translate("Importação em andamento. Aguarde a confirmação antes de sair.", state.language))
            }
            state.currentScreen == AppScreen.HOME && state.currentTab != HomeTab.BANKS ->
                viewModel.selectTab(HomeTab.BANKS)
            else -> viewModel.navigateBack()
        }
    }

    val topBarTitle = when (state.currentScreen) {
        AppScreen.HOME -> when (state.currentTab) {
            HomeTab.BANKS -> "PocketQuiz"
            HomeTab.STATS -> "Estatísticas"
            HomeTab.FAVORITES -> "Favoritas"
            HomeTab.SETTINGS -> "Configurações"
        }
        AppScreen.BANK_DETAIL -> "Preparar estudo"
        AppScreen.SESSION -> when (state.activeSession?.mode) {
            StudyMode.TIMED_EXAM -> "Simulado cronometrado"
            StudyMode.REVIEW -> "Revisar questões"
            else -> "Resolver questões"
        }
        AppScreen.SESSION_SUMMARY -> "Resumo da sessão"
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(topBarTitle) },
                navigationIcon = {
                    if (state.currentScreen != AppScreen.HOME) {
                        IconButton(
                            onClick = { viewModel.navigateBack() },
                            modifier = Modifier.testTag("back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = uiString("Voltar")
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (state.currentScreen == AppScreen.HOME) {
                NavigationBar {
                    NavigationBarItem(
                        selected = state.currentTab == HomeTab.BANKS,
                        onClick = { viewModel.selectTab(HomeTab.BANKS) },
                        icon = {
                            Icon(
                                if (state.currentTab == HomeTab.BANKS) Icons.AutoMirrored.Filled.LibraryBooks else Icons.AutoMirrored.Outlined.LibraryBooks,
                                contentDescription = null
                            )
                        },
                        label = { Text("Bancos") },
                        modifier = Modifier.testTag("nav_tab_banks")
                    )
                    NavigationBarItem(
                        selected = state.currentTab == HomeTab.STATS,
                        onClick = { viewModel.selectTab(HomeTab.STATS) },
                        icon = {
                            Icon(
                                if (state.currentTab == HomeTab.STATS) Icons.Filled.BarChart else Icons.Outlined.BarChart,
                                contentDescription = null
                            )
                        },
                        label = { Text("Estatísticas") },
                        modifier = Modifier.testTag("nav_tab_stats")
                    )
                    NavigationBarItem(
                        selected = state.currentTab == HomeTab.FAVORITES,
                        onClick = { viewModel.selectTab(HomeTab.FAVORITES) },
                        icon = {
                            Icon(
                                if (state.currentTab == HomeTab.FAVORITES) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = null
                            )
                        },
                        label = { Text("Favoritas") },
                        modifier = Modifier.testTag("nav_tab_favorites")
                    )
                    NavigationBarItem(
                        selected = state.currentTab == HomeTab.SETTINGS,
                        onClick = { viewModel.selectTab(HomeTab.SETTINGS) },
                        icon = {
                            Icon(
                                if (state.currentTab == HomeTab.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                                contentDescription = null
                            )
                        },
                        label = { Text("Configurações") },
                        modifier = Modifier.testTag("nav_tab_settings")
                    )
                }
            }
        }
    ) { insets ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                if (state.importing) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }

                when (state.currentScreen) {
                    AppScreen.HOME -> when (state.currentTab) {
                        HomeTab.BANKS -> BanksHomeContent(
                            state = state,
                            onOpenBank = { viewModel.openBank(it) },
                            onGoToSettings = { viewModel.selectTab(HomeTab.SETTINGS) }
                        )

                        HomeTab.STATS -> StatsScreen(
                            state = state,
                            onSelectBankFilter = { viewModel.setStatsBankFilter(it) },
                            onPracticeSpecialty = { subject, onlyWrong ->
                                viewModel.practiceSpecialty(subject, onlyWrong)
                            }
                        )

                        HomeTab.FAVORITES -> FavoritesScreen(
                            favorites = state.allFavorites,
                            onOpenFavorite = { favItem ->
                                val sameBankFavs = state.allFavorites.filter { it.bankId == favItem.bankId }
                                val list = sameBankFavs.map { SessionQuestion(it.ordinal, it.question) }
                                val idx = sameBankFavs.indexOfFirst { it.ordinal == favItem.ordinal }.coerceAtLeast(0)
                                val mode = if (favItem.answer != null) StudyMode.REVIEW else StudyMode.STUDY
                                viewModel.openSingleQuestionInSession(
                                    bankId = favItem.bankId,
                                    bankName = favItem.bankName,
                                    questions = list,
                                    startIndex = idx,
                                    mode = mode
                                )
                            },
                            onRemoveFavorite = { bankId, ordinal ->
                                viewModel.toggleFavorite(bankId, ordinal)
                            }
                        )

                        HomeTab.SETTINGS -> SettingsScreen(
                            state = state,
                            onOpenDevicePicker = {
                                importDocumentLauncher.launch(
                                    arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")
                                )
                            },
                            onImportPastedJson = { name, json, onSuccess, onError ->
                                viewModel.importFromJsonText(name, json, onSuccess, onError)
                            },
                            onExportFullBackupFile = {
                                scope.launch {
                                    val json = viewModel.buildFullBackupJson()
                                    pendingExportJson = json
                                    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                                    exportDocumentLauncher.launch("pocketquiz-backup-$stamp.json")
                                }
                            },
                            onCopyFullBackupClipboard = {
                                scope.launch {
                                    val json = viewModel.buildFullBackupJson()
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("PocketQuiz Backup", json))
                                    snackbarHostState.showSnackbar(UiTranslations.translate("Backup JSON copiado para a área de transferência.", state.language))
                                }
                            },
                            onRestoreBackupFile = {
                                restoreBackupLauncher.launch(
                                    arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")
                                )
                            },
                            onRestoreBackupPasted = { json, onSuccess, onError ->
                                viewModel.restoreBackupText(json, onSuccess, onError)
                            },
                            onRenameBank = { bank, newName -> viewModel.renameBank(bank.id, newName) },
                            onDeleteBank = { bank -> viewModel.removeBank(bank) },
                            onLanguageChanged = { viewModel.setLanguage(it) },
                            onThemeChanged = { viewModel.setThemePreference(it) },
                            onExportSingleBank = { bankId, bankName, includeProgress ->
                                scope.launch {
                                    val json = viewModel.buildSingleBankJson(bankId, includeProgress)
                                    pendingExportJson = json
                                    val safeName = bankName.lowercase(Locale.ROOT)
                                        .replace(Regex("[^a-z0-9]+"), "-")
                                        .trim('-')
                                        .ifEmpty { "banco" }
                                    val suffix = if (includeProgress) "completo" else "questoes"
                                    exportDocumentLauncher.launch("$safeName-$suffix.json")
                                }
                            }
                        )
                    }

                    AppScreen.BANK_DETAIL -> {
                        val candidates = remember(
                            state.selectedBank?.id,
                            state.bankQuestions,
                            state.bankAnswers,
                            state.bankFavorites,
                            state.reviewDueOrdinals,
                            state.selectedTopic,
                            state.questionFilter
                        ) {
                            viewModel.browseCandidates(state)
                        }
                        BankDetailScreen(
                            state = state,
                            filteredCandidates = candidates,
                            sessionCandidateCount = candidates.count { !it.question.annulled },
                            onTopicSelected = { viewModel.setTopicFilter(it) },
                            onFilterSelected = { viewModel.setQuestionFilter(it) },
                            onShuffleChanged = { viewModel.setShuffle(it) },
                            onModeChanged = { viewModel.setStudyMode(it) },
                            onDurationChanged = { viewModel.setExamDurationMinutes(it) },
                            onBrowserPageChanged = { viewModel.setBrowserPage(it) },
                            onStartSession = { viewModel.startConfiguredSession() },
                            onOpenQuestionAt = { list, idx, mode ->
                                val bank = state.selectedBank ?: return@BankDetailScreen
                                viewModel.openSingleQuestionInSession(bank.id, bank.name, list, idx, mode)
                            },
                            onToggleFavorite = { ordinal ->
                                val bank = state.selectedBank ?: return@BankDetailScreen
                                viewModel.toggleFavorite(bank.id, ordinal)
                            },
                            onExportBank = { includeProgress ->
                                val bank = state.selectedBank ?: return@BankDetailScreen
                                scope.launch {
                                    val json = viewModel.buildSingleBankJson(bank.id, includeProgress)
                                    pendingExportJson = json
                                    val safeName = bank.name.lowercase(Locale.ROOT)
                                        .replace(Regex("[^a-z0-9]+"), "-")
                                        .trim('-')
                                        .ifEmpty { "banco" }
                                    val suffix = if (includeProgress) "completo" else "questoes"
                                    exportDocumentLauncher.launch("$safeName-$suffix.json")
                                }
                            },
                         )
                    }

                    AppScreen.SESSION -> {
                        val session = state.activeSession
                        if (session != null) {
                            SessionScreen(
                                session = session,
                                favorites = state.bankFavorites,
                                savedAnswers = state.bankAnswers,
                                onSelectOption = { viewModel.selectOption(it) },
                                onEditWrittenResponse = viewModel::editWrittenResponse,
                                onRevealEssayKey = viewModel::revealEssayKey,
                                onConfirmAnswer = { viewModel.confirmCurrentQuestion() },
                                onGoToPosition = { viewModel.goToSessionPosition(it) },
                                onToggleFavorite = { ordinal ->
                                    viewModel.toggleFavorite(session.bankId, ordinal)
                                },
                                onFinishSession = { viewModel.finishSession(timedOut = false) }
                            )
                        }
                    }

                    AppScreen.SESSION_SUMMARY -> {
                        val summary = state.sessionSummary
                        if (summary != null) {
                            SessionSummaryScreen(
                                summary = summary,
                                onReviewWrong = { viewModel.reviewSummary(onlyWrong = true) },
                                onReviewAll = { viewModel.reviewSummary(onlyWrong = false) },
                                onBackToBank = { viewModel.navigateBack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
