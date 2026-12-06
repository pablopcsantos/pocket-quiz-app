package br.com.pocketquiz.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.pocketquiz.QuestionFilter
import br.com.pocketquiz.QuizUiState
import br.com.pocketquiz.SessionQuestion
import br.com.pocketquiz.StudyMode
import br.com.pocketquiz.ui.theme.JetBrainsMono
import br.com.pocketquiz.ui.i18n.Text
import br.com.pocketquiz.ui.i18n.uiString
import br.com.pocketquiz.ui.theme.QuizSemanticColors
import kotlin.math.ceil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankDetailScreen(
    state: QuizUiState,
    filteredCandidates: List<SessionQuestion>,
    sessionCandidateCount: Int,
    onTopicSelected: (String) -> Unit,
    onFilterSelected: (QuestionFilter) -> Unit,
    onShuffleChanged: (Boolean) -> Unit,
    onModeChanged: (StudyMode) -> Unit,
    onDurationChanged: (Int) -> Unit,
    onBrowserPageChanged: (Int) -> Unit,
    onStartSession: () -> Unit,
    onOpenQuestionAt: (List<SessionQuestion>, Int, StudyMode) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onExportBank: (includeProgress: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bank = state.selectedBank ?: return
    var showExportDialog by remember { mutableStateOf(false) }
    var topicDropdownExpanded by remember { mutableStateOf(false) }

    val topics = remember(state.bankQuestions) {
        listOf("Todos") + state.bankQuestions.flatMap { it.subjects }.distinct().sorted() +
            if (state.bankQuestions.any { it.subjects.isEmpty() }) listOf("Sem tema") else emptyList()
    }
    val correctCount = remember(state.bankAnswers) { state.bankAnswers.values.count { it.correct } }
    val wrongCount = remember(state.bankAnswers) { state.bankAnswers.values.count { !it.correct && !it.partial } }

    val pageSize = state.bankBrowserPageSize
    val totalPages = if (filteredCandidates.isEmpty()) 1 else ceil(filteredCandidates.size / pageSize.toDouble()).toInt()
    val safePage = state.bankBrowserPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
    val pageItems = remember(filteredCandidates, safePage, pageSize) {
        val from = safePage * pageSize
        val to = (from + pageSize).coerceAtMost(filteredCandidates.size)
        if (from in filteredCandidates.indices) filteredCandidates.subList(from, to) else emptyList()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = bank.name,
                        translate = false,
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f)
                    )

                }
                Text(
                    "${state.bankQuestions.size} questões · ${state.bankQuestions.count { it.annulled }} anuladas · $correctCount acertos · $wrongCount erros · ${state.bankFavorites.size} favoritas",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text("Modo da sessão", style = MaterialTheme.typography.titleSmall)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = state.selectedMode != StudyMode.TIMED_EXAM,
                onClick = { onModeChanged(StudyMode.STUDY) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.testTag("mode_study_button")
            ) {
                Text("Estudo livre")
            }
            SegmentedButton(
                selected = state.selectedMode == StudyMode.TIMED_EXAM,
                onClick = { onModeChanged(StudyMode.TIMED_EXAM) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = { Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("mode_timed_exam_button")
            ) {
                Text("Simulado")
            }
        }

        if (state.selectedMode == StudyMode.TIMED_EXAM) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Duração do simulado", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "${state.examDurationMinutes} min",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(15, 30, 60, 90, 120).forEach { mins ->
                            FilterChip(
                                selected = state.examDurationMinutes == mins,
                                onClick = { onDurationChanged(mins) },
                                label = { Text("${mins}m", fontFamily = JetBrainsMono) },
                                modifier = Modifier.testTag("duration_chip_$mins")
                            )
                        }
                    }
                    Text(
                        "No simulado cronometrado, o gabarito só é exibido ao finalizar ou quando o tempo terminar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Text("Filtrar seleção", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuestionFilter.entries.forEach { filter ->
                FilterChip(
                    selected = state.questionFilter == filter,
                    onClick = { onFilterSelected(filter) },
                    label = { Text(filter.label) },
                    modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                )
            }
        }

        ExposedDropdownMenuBox(
            expanded = topicDropdownExpanded,
            onExpandedChange = { topicDropdownExpanded = it }
        ) {
            OutlinedTextField(
                value = if (state.selectedTopic == "Todos" || state.selectedTopic == "Sem tema") uiString(state.selectedTopic) else state.selectedTopic,
                onValueChange = {},
                readOnly = true,
                label = { Text("Assunto / Tema") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = topicDropdownExpanded) },
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
                    .testTag("topic_dropdown")
            )
            ExposedDropdownMenu(
                expanded = topicDropdownExpanded,
                onDismissRequest = { topicDropdownExpanded = false }
            ) {
                topics.forEach { topic ->
                    DropdownMenuItem(
                        text = { Text(topic, translate = topic == "Todos" || topic == "Sem tema") },
                        onClick = {
                            onTopicSelected(topic)
                            topicDropdownExpanded = false
                        }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = state.shuffleQuestions,
                    onCheckedChange = onShuffleChanged,
                    modifier = Modifier.testTag("shuffle_checkbox")
                )
                Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Embaralhar questões")
            }
            Text(
                "$sessionCandidateCount disponíveis",
                fontFamily = JetBrainsMono,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Button(
            onClick = onStartSession,
            enabled = sessionCandidateCount > 0,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("start_study_button")
        ) {
            Icon(
                if (state.selectedMode == StudyMode.TIMED_EXAM) Icons.Filled.Timer else Icons.Filled.PlayArrow,
                contentDescription = null
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (state.selectedMode == StudyMode.TIMED_EXAM)
                    "Iniciar simulado (${state.examDurationMinutes} min)"
                else
                    "Começar estudo"
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { showExportDialog = true },
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("export_bank_button")
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Exportar")
            }

        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Explorar questões", style = MaterialTheme.typography.titleMedium)
            Text(
                "Página ${safePage + 1} de $totalPages",
                fontFamily = JetBrainsMono,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (pageItems.isEmpty()) {
            Text(
                "Nenhuma questão corresponde aos filtros selecionados.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            pageItems.forEachIndexed { localIdx, item ->
                val globalFilteredIdx = safePage * pageSize + localIdx
                val saved = state.bankAnswers[item.ordinal]
                val isFav = item.ordinal in state.bankFavorites
                val statusColor = when {
                    saved == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    saved.correct -> QuizSemanticColors.successLight
                    else -> MaterialTheme.colorScheme.error
                }

                OutlinedCard(
                    onClick = {
                        val openMode = if (saved != null) StudyMode.REVIEW else StudyMode.STUDY
                        onOpenQuestionAt(filteredCandidates, globalFilteredIdx, openMode)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("browse_question_${item.ordinal}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when {
                                saved == null -> Icons.Filled.RadioButtonUnchecked
                                saved.correct -> Icons.Filled.CheckCircle
                                else -> Icons.Filled.Cancel
                            },
                            contentDescription = uiString(
                                when {
                                    saved == null -> "Não respondida"
                                    saved.correct -> "Acerto"
                                    else -> "Erro"
                                }
                            ),
                            tint = statusColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "Nº ${item.question.number}",
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (item.question.annulled) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.testTag("annulled_question_${item.question.number}")
                                    ) {
                                        Text(
                                            "Anulada",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                val topicText = item.question.subjects.firstOrNull()
                                if (topicText != null) {
                                    Text(
                                        topicText,
                                        translate = false,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                item.question.title,
                                translate = false,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onToggleFavorite(item.ordinal) },
                            modifier = Modifier.testTag("browse_fav_${item.ordinal}")
                        ) {
                            Icon(
                                imageVector = if (isFav) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = uiString(if (isFav) "Remover dos favoritos" else "Favoritar questão"),
                                tint = if (isFav) QuizSemanticColors.favoriteGold else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (totalPages > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onBrowserPageChanged(safePage - 1) },
                        enabled = safePage > 0,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("browse_prev_page")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                        Text("Anterior")
                    }
                    Text(
                        "${safePage + 1} / $totalPages",
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.labelLarge
                    )
                    OutlinedButton(
                        onClick = { onBrowserPageChanged(safePage + 1) },
                        enabled = safePage < totalPages - 1,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("browse_next_page")
                    ) {
                        Text("Próxima")
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Exportar ${bank.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedCard(
                        onClick = {
                            showExportDialog = false
                            onExportBank(false)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text("Somente questões (.json)", fontWeight = FontWeight.SemiBold)
                            Text("Formato padrão compatível com importação.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    OutlinedCard(
                        onClick = {
                            showExportDialog = false
                            onExportBank(true)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text("Backup completo do banco (.json)", fontWeight = FontWeight.SemiBold)
                            Text("Inclui questões, respostas, favoritos e simulados.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Fechar") }
            }
        )
    }
}
