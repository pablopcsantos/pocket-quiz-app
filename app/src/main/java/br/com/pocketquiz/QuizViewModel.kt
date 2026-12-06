package br.com.pocketquiz

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class HomeTab { BANKS, STATS, FAVORITES, SETTINGS }

enum class AppScreen { HOME, BANK_DETAIL, SESSION, SESSION_SUMMARY }

enum class StudyMode { STUDY, TIMED_EXAM, REVIEW }

enum class QuestionFilter(val label: String) {
    ALL("Todas"),
    UNANSWERED("Não respondidas"),
    WRONG("Erradas"),
    FAVORITES("Favoritas"),
    DUE("Revisões de hoje"),
    ANNULLED("Anuladas")
}

data class SessionQuestion(val ordinal: Int, val question: QuizQuestion)

data class ActiveSessionState(
    val bankId: Long,
    val bankName: String,
    val mode: StudyMode,
    val questions: List<SessionQuestion>,
    val position: Int = 0,
    val writtenResponses: Map<Int, String> = emptyMap(),
    val openEssayKeys: Set<Int> = emptySet(),
    val draftSelections: Map<Int, Int> = emptyMap(),
    val confirmedOrdinals: Set<Int> = emptySet(),
    val durationSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val elapsedSeconds: Int = 0,
    val timedOut: Boolean = false,
    val questionBeganAt: Long = System.currentTimeMillis(),
    val selectionSeconds: Map<Int, Int> = emptyMap(),
)

data class SessionSummaryState(
    val bankId: Long,
    val bankName: String,
    val mode: StudyMode,
    val questions: List<SessionQuestion>,
    val writtenResponses: Map<Int, String>,
    val partialCount: Int,
    val sessionSelections: Map<Int, Int>,
    val correctCount: Int,
    val wrongCount: Int,
    val unansweredCount: Int,
    val elapsedSeconds: Int,
    val durationSeconds: Int,
    val timedOut: Boolean,
    val specialtyBreakdown: List<SpecialtyStat>,
)

data class QuizUiState(
    val currentTab: HomeTab = HomeTab.BANKS,
    val language: AppLanguage = AppLanguage.PORTUGUESE,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val currentScreen: AppScreen = AppScreen.HOME,
    val banks: List<QuestionBank> = emptyList(),
    val bankSummaries: Map<Long, BankProgressSummary> = emptyMap(),
    val selectedBank: QuestionBank? = null,
    val bankQuestions: List<QuizQuestion> = emptyList(),
    val bankAnswers: Map<Int, SavedAnswer> = emptyMap(),
    val bankFavorites: Set<Int> = emptySet(),
    val selectedTopic: String = "Todos",
    val questionFilter: QuestionFilter = QuestionFilter.ALL,
    val shuffleQuestions: Boolean = false,
    val selectedMode: StudyMode = StudyMode.STUDY,
    val examDurationMinutes: Int = 60,
    val bankBrowserPage: Int = 0,
    val bankBrowserPageSize: Int = 10,
    val activeSession: ActiveSessionState? = null,
    val sessionSummary: SessionSummaryState? = null,
    val statsBankFilterId: Long? = null,
    val specialtyStats: List<SpecialtyStat> = emptyList(),
    val examHistory: List<ExamSessionRecord> = emptyList(),
    val allFavorites: List<FavoriteQuestionItem> = emptyList(),
    val dailyHistory: List<DailyStudyStat> = emptyList(),
    val weeklyHistory: List<WeeklyStudyStat> = emptyList(),
    val topicHistory: List<TopicStudyStat> = emptyList(),
    val reviewDueOrdinals: Map<Long, Set<Int>> = emptyMap(),
    val loadingBanks: Boolean = true,
    val catalogWarning: String? = null,
    val importing: Boolean = false,
    val message: String? = null,
    val isErrorMessage: Boolean = false,
)

class QuizViewModel(application: Application) : AndroidViewModel(application) {
    private val store = QuizStore(application.applicationContext)
    private val languagePrefs = application.applicationContext.getSharedPreferences("pocketquiz_preferences", Context.MODE_PRIVATE)
    private val _uiState = MutableStateFlow(
        QuizUiState(
            language = AppLanguage.fromCode(languagePrefs.getString("interface_language", "pt")),
            themePreference = ThemePreference.fromCode(languagePrefs.getString("interface_theme", "system"))
        )
    )
    val uiState: StateFlow<QuizUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var pendingAnswerSave: Job? = null
    private var finishingSession = false
    private var bootstrapping = true
    private val refreshMutex = Mutex()

    init {
        viewModelScope.launch {
            try {
                seedExampleBankIfNeeded()
                bootstrapping = false
                refreshAllData()
            } catch (error: Exception) {
                bootstrapping = false
                showLocalStorageError(error)
            }
        }
    }

    private fun showLocalStorageError(error: Exception) {
        android.util.Log.e("PocketQuiz", "Erro ao consultar SQLite local", error)
        _uiState.update {
            it.copy(
                loadingBanks = false,
                catalogWarning = "Não foi possível carregar os bancos do armazenamento local. " +
                    "Não desinstale o aplicativo nem limpe seus dados. Abra novamente e procure um backup antes de qualquer reinstalação."
            )
        }
    }

    /**
     * Popula o banco de questões de exemplo na primeira abertura do aplicativo.
     *
     * Nota para outros desenvolvedores: o banco de exemplo (`SampleBankAssets.DEFAULT_SAMPLE_ASSET`)
     * é gravado no SQLite apenas uma vez (controlado pela chave `KEY_SAMPLE_BANK_SEEDED` em
     * SharedPreferences) quando não há bancos cadastrados. Isso garante que, se o usuário deletar
     * o banco de exemplo, ele permaneça excluído nas execuções seguintes.
     */
    private suspend fun seedExampleBankIfNeeded() {
        withContext(Dispatchers.IO) {
            val appContext = getApplication<Application>().applicationContext
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (prefs.getBoolean(KEY_SAMPLE_BANK_SEEDED, false)) return@withContext

            if (store.banks().isNotEmpty()) {
                // Instalações com bancos já existentes não recebem o exemplo automaticamente.
                prefs.edit().putBoolean(KEY_SAMPLE_BANK_SEEDED, true).apply()
                return@withContext
            }

            val rawJson = SampleBankAssets.readDefaultSampleJson(appContext)
            if (rawJson.isNullOrBlank()) {
                android.util.Log.w("PocketQuiz", "Banco de exemplo ausente; será tentado novamente na próxima abertura.")
                return@withContext
            }
            try {
                val parsed = QuestionParser.parse(rawJson)
                store.importBank(SampleBankAssets.DEFAULT_SAMPLE_BANK_NAME, parsed)
                // Só marcar como importado após o sucesso: falhas transitórias podem ser repetidas.
                prefs.edit().putBoolean(KEY_SAMPLE_BANK_SEEDED, true).apply()
            } catch (e: Exception) {
                android.util.Log.w("PocketQuiz", "Falha ao importar banco de exemplo; nova tentativa na próxima abertura.", e)
            }
        }
    }

    private suspend fun refreshAllData() = refreshMutex.withLock {
        val statsFilter = _uiState.value.statsBankFilterId
        val selectedId = _uiState.value.selectedBank?.id
        val snapshot = withContext(Dispatchers.IO) {
            val banks = store.banks()
            val summaries = store.bankProgressSummaries()
            val stats = store.specialtyStats(statsFilter)
            val exams = store.examSessions(statsFilter)
            val favs = store.allFavorites()
            val updatedSelected = selectedId?.let { id -> banks.firstOrNull { it.id == id } }
            val qList = updatedSelected?.let { store.questions(it.id) }.orEmpty()
            val aMap = updatedSelected?.let { store.answers(it.id) }.orEmpty()
            val fSet = updatedSelected?.let { store.favorites(it.id) }.orEmpty()
            Triple(
                Triple(banks, summaries, stats),
                Triple(exams, favs, updatedSelected),
                Triple(qList, aMap, fSet)
            )
        }
        val history = withContext(Dispatchers.IO) {
            val banks = snapshot.first.first
            val all = store.attempts(statsFilter)
            val subjectsByIdentity = mutableMapOf<Pair<Long, String>, List<String>>()
            banks.forEach { bank ->
                store.questions(bank.id).forEach { question ->
                    subjectsByIdentity[bank.id to question.id] = question.subjects
                }
            }
            val due = banks.associate { bank -> bank.id to store.dueReviewOrdinals(bank.id) }
            Triple(
                StudyHistoryAnalytics.daily(all) to StudyHistoryAnalytics.weekly(all),
                StudyHistoryAnalytics.byTopic(all, subjectsByIdentity),
                due
            )
        }
        val warning = withContext(Dispatchers.IO) { store.catalogIntegrityWarning() }
        _uiState.update {
            val refreshedSelected = if (it.selectedBank != null && snapshot.second.third?.id == it.selectedBank.id) {
                snapshot.second.third
            } else {
                null
            }
            it.copy(
                banks = snapshot.first.first,
                bankSummaries = snapshot.first.second,
                specialtyStats = snapshot.first.third,
                examHistory = snapshot.second.first,
                allFavorites = snapshot.second.second,
                selectedBank = refreshedSelected ?: it.selectedBank,
                bankQuestions = if (refreshedSelected != null) snapshot.third.first else it.bankQuestions,
                bankAnswers = if (refreshedSelected != null) snapshot.third.second else it.bankAnswers,
                bankFavorites = if (refreshedSelected != null) snapshot.third.third else it.bankFavorites,
                dailyHistory = history.first.first,
                weeklyHistory = history.first.second,
                topicHistory = history.second,
                reviewDueOrdinals = history.third,
                loadingBanks = false,
                catalogWarning = warning
            )
        }
    }

    /** Re-read persisted data when the activity returns from the background. */
    fun refreshFromDisk() {
        if (!bootstrapping) viewModelScope.launch {
            try { refreshAllData() }
            catch (error: Exception) { showLocalStorageError(error) }
        }
    }

    fun setThemePreference(preference: ThemePreference) {
        languagePrefs.edit().putString("interface_theme", preference.code).apply()
        _uiState.update { it.copy(themePreference = preference) }
    }

    fun setLanguage(language: AppLanguage) {
        languagePrefs.edit().putString("interface_language", language.code).apply()
        _uiState.update { it.copy(language = language) }
    }

    fun selectTab(tab: HomeTab) {
        _uiState.update { it.copy(currentTab = tab, message = null) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null, isErrorMessage = false) }
    }

    fun openBank(bank: QuestionBank) {
        viewModelScope.launch {
            val (questions, answers, favorites) = withContext(Dispatchers.IO) {
                Triple(
                    store.questions(bank.id),
                    store.answers(bank.id),
                    store.favorites(bank.id)
                )
            }
            _uiState.update {
                it.copy(
                    currentScreen = AppScreen.BANK_DETAIL,
                    selectedBank = bank,
                    bankQuestions = questions,
                    bankAnswers = answers,
                    bankFavorites = favorites,
                    selectedTopic = "Todos",
                    questionFilter = QuestionFilter.ALL,
                    bankBrowserPage = 0,
                    message = null
                )
            }
        }
    }

    fun navigateBack() {
        val state = _uiState.value
        when (state.currentScreen) {
            AppScreen.SESSION -> {
                stopTimer()
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.BANK_DETAIL,
                        activeSession = null,
                        message = null
                    )
                }
            }
            AppScreen.SESSION_SUMMARY -> {
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.BANK_DETAIL,
                        sessionSummary = null,
                        message = null
                    )
                }
            }
            AppScreen.BANK_DETAIL -> {
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.HOME,
                        selectedBank = null,
                        bankQuestions = emptyList(),
                        bankAnswers = emptyMap(),
                        bankFavorites = emptySet(),
                        message = null
                    )
                }
            }
            AppScreen.HOME -> Unit
        }
    }

    fun setTopicFilter(topic: String) {
        _uiState.update { it.copy(selectedTopic = topic, bankBrowserPage = 0) }
    }

    fun setQuestionFilter(filter: QuestionFilter) {
        _uiState.update { it.copy(questionFilter = filter, bankBrowserPage = 0) }
    }

    fun setShuffle(shuffle: Boolean) {
        _uiState.update { it.copy(shuffleQuestions = shuffle) }
    }

    fun setStudyMode(mode: StudyMode) {
        _uiState.update { it.copy(selectedMode = mode) }
    }

    fun setExamDurationMinutes(minutes: Int) {
        _uiState.update { it.copy(examDurationMinutes = minutes.coerceIn(1, 360)) }
    }

    fun setBrowserPage(page: Int) {
        _uiState.update { it.copy(bankBrowserPage = page.coerceAtLeast(0)) }
    }

    /** Explore all items, including cancelled ones, so their full text remains accessible. */
    fun browseCandidates(state: QuizUiState = _uiState.value): List<SessionQuestion> =
        selectCandidates(state, includeAnnulled = true)

    /** Scored sessions never contain annulled items. */
    fun filteredCandidates(state: QuizUiState = _uiState.value): List<SessionQuestion> =
        selectCandidates(state, includeAnnulled = false)

    private fun selectCandidates(state: QuizUiState, includeAnnulled: Boolean): List<SessionQuestion> {
        return state.bankQuestions.withIndex().filter { (index, q) ->
            if (q.annulled && !includeAnnulled) return@filter false
            val topicOk = state.selectedTopic == "Todos" ||
                (state.selectedTopic == "Sem tema" && q.subjects.isEmpty()) ||
                state.selectedTopic in q.subjects
            val filterOk = when (state.questionFilter) {
                QuestionFilter.ALL -> true
                QuestionFilter.UNANSWERED -> !q.annulled && state.bankAnswers[index] == null
                QuestionFilter.WRONG -> !q.annulled && state.bankAnswers[index]?.correct == false
                QuestionFilter.FAVORITES -> index in state.bankFavorites
                QuestionFilter.DUE -> !q.annulled && index in state.reviewDueOrdinals[state.selectedBank?.id].orEmpty()
                QuestionFilter.ANNULLED -> q.annulled
            }
            topicOk && filterOk
        }.map { SessionQuestion(it.index, it.value) }
    }

    fun startConfiguredSession() {
        val requested = _uiState.value
        val bank = requested.selectedBank ?: return
        viewModelScope.launch {
            // A very recent confirmation may still be finishing its SQLite transaction.
            // Never resume from an older snapshot while that save is pending.
            pendingAnswerSave?.join()
            // Re-read SQLite just before starting. A recent answer may have been saved
            // after the user left the previous session, so UI state alone is not enough.
            val (savedAnswers, lastAnswered) = try {
                withContext(Dispatchers.IO) {
                    store.answers(bank.id) to store.lastAnsweredOrdinal(bank.id)
                }
            } catch (error: Exception) {
                showLocalStorageError(error)
                return@launch
            }
            val state = _uiState.value
            if (state.currentScreen != AppScreen.BANK_DETAIL ||
                state.selectedBank?.id != bank.id ||
                state.selectedTopic != requested.selectedTopic ||
                state.questionFilter != requested.questionFilter ||
                state.selectedMode != requested.selectedMode ||
                state.shuffleQuestions != requested.shuffleQuestions
            ) return@launch

            val current = state.copy(bankAnswers = savedAnswers)
            val base = filteredCandidates(current)
            if (base.isEmpty()) return@launch
            val ordered = if (current.shuffleQuestions) base.shuffled() else base
            val mode = if (current.selectedMode == StudyMode.TIMED_EXAM) StudyMode.TIMED_EXAM else StudyMode.STUDY
            val startPosition = if (mode == StudyMode.STUDY) {
                StudyResume.nextPosition(
                    candidateOrdinals = ordered.map { it.ordinal },
                    answeredOrdinals = savedAnswers.keys,
                    lastAnsweredOrdinal = lastAnswered,
                    shuffled = current.shuffleQuestions
                )
            } else 0
            _uiState.update { it.copy(bankAnswers = savedAnswers) }
            launchSession(
                bankId = bank.id,
                bankName = bank.name,
                mode = mode,
                questions = ordered,
                startIndex = startPosition,
                durationSeconds = if (mode == StudyMode.TIMED_EXAM) current.examDurationMinutes * 60 else 0
            )
        }
    }

    fun openSingleQuestionInSession(
        bankId: Long,
        bankName: String,
        questions: List<SessionQuestion>,
        startIndex: Int,
        mode: StudyMode
    ) {
        viewModelScope.launch {
            val (allQ, answers, favs) = withContext(Dispatchers.IO) {
                Triple(store.questions(bankId), store.answers(bankId), store.favorites(bankId))
            }
            val bank = _uiState.value.banks.firstOrNull { it.id == bankId }
            _uiState.update {
                it.copy(
                    selectedBank = bank ?: QuestionBank(bankId, bankName, allQ.size),
                    bankQuestions = allQ,
                    bankAnswers = answers,
                    bankFavorites = favs
                )
            }
            launchSession(
                bankId = bankId,
                bankName = bankName,
                mode = mode,
                questions = questions,
                startIndex = startIndex.coerceIn(0, (questions.size - 1).coerceAtLeast(0)),
                durationSeconds = 0
            )
        }
    }

    fun practiceSpecialty(subject: String, onlyWrong: Boolean) {
        viewModelScope.launch {
            val targetBankId = _uiState.value.statsBankFilterId
            val candidateBanks = if (targetBankId != null) {
                _uiState.value.banks.filter { it.id == targetBankId }
            } else {
                _uiState.value.banks
            }
            for (bank in candidateBanks) {
                val (questions, answers, favs) = withContext(Dispatchers.IO) {
                    Triple(store.questions(bank.id), store.answers(bank.id), store.favorites(bank.id))
                }
                val matching = questions.withIndex().filter { (idx, q) ->
                    if (q.annulled) return@filter false
                    val subjMatch = if (subject == "Sem tema") q.subjects.isEmpty() else subject in q.subjects
                    val wrongMatch = !onlyWrong || answers[idx]?.correct == false
                    subjMatch && wrongMatch
                }.map { SessionQuestion(it.index, it.value) }
                if (matching.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            selectedBank = bank,
                            bankQuestions = questions,
                            bankAnswers = answers,
                            bankFavorites = favs,
                            selectedTopic = subject,
                            questionFilter = if (onlyWrong) QuestionFilter.WRONG else QuestionFilter.ALL
                        )
                    }
                    launchSession(
                        bankId = bank.id,
                        bankName = bank.name,
                        mode = StudyMode.STUDY,
                        questions = matching,
                        startIndex = 0,
                        durationSeconds = 0
                    )
                    return@launch
                }
            }
            _uiState.update {
                it.copy(
                    message = if (onlyWrong) "Nenhuma questão errada para revisar em $subject." else "Nenhuma questão encontrada em $subject.",
                    isErrorMessage = false
                )
            }
        }
    }

    private fun launchSession(
        bankId: Long,
        bankName: String,
        mode: StudyMode,
        questions: List<SessionQuestion>,
        startIndex: Int,
        durationSeconds: Int
    ) {
        stopTimer()
        val initialSelections = if (mode == StudyMode.REVIEW) {
            val saved = _uiState.value.bankAnswers
            questions.mapNotNull { sq -> saved[sq.ordinal]?.selected?.let { sq.ordinal to it } }.toMap()
        } else {
            emptyMap()
        }
        val initialConfirmed = if (mode == StudyMode.REVIEW) {
            questions.map { it.ordinal }.toSet()
        } else {
            emptySet()
        }

        _uiState.update {
            it.copy(
                currentScreen = AppScreen.SESSION,
                sessionSummary = null,
                message = null,
                activeSession = ActiveSessionState(
                    bankId = bankId,
                    bankName = bankName,
                    mode = mode,
                    questions = questions,
                    position = startIndex,
                    draftSelections = initialSelections,
                    confirmedOrdinals = initialConfirmed,
                    durationSeconds = durationSeconds,
                    remainingSeconds = durationSeconds,
                    elapsedSeconds = 0,
                    timedOut = false
                )
            )
        }
        startTimer(mode)
    }

    private fun startTimer(mode: StudyMode) {
        timerJob?.cancel()
        if (mode == StudyMode.REVIEW) return
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val current = _uiState.value.activeSession ?: break
                if (current.mode == StudyMode.TIMED_EXAM) {
                    val nextRemaining = (current.remainingSeconds - 1).coerceAtLeast(0)
                    val nextElapsed = current.elapsedSeconds + 1
                    _uiState.update { state ->
                        val s = state.activeSession ?: return@update state
                        state.copy(
                            activeSession = s.copy(
                                remainingSeconds = nextRemaining,
                                elapsedSeconds = nextElapsed
                            )
                        )
                    }
                    if (nextRemaining == 0) {
                        finishSession(timedOut = true)
                        break
                    }
                } else {
                    _uiState.update { state ->
                        val s = state.activeSession ?: return@update state
                        state.copy(activeSession = s.copy(elapsedSeconds = s.elapsedSeconds + 1))
                    }
                }
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    fun editWrittenResponse(text: String) {
        _uiState.update { state ->
            val session = state.activeSession ?: return@update state
            val item = session.questions[session.position]
            if (session.mode == StudyMode.REVIEW || item.ordinal in session.openEssayKeys || item.question.essayKey == null) return@update state
            state.copy(activeSession = session.copy(writtenResponses = session.writtenResponses + (item.ordinal to text)))
        }
    }

    fun revealEssayKey() {
        _uiState.update { state ->
            val session = state.activeSession ?: return@update state
            val ordinal = session.questions[session.position].ordinal
            if (session.writtenResponses[ordinal].isNullOrBlank()) return@update state
            state.copy(activeSession = session.copy(openEssayKeys = session.openEssayKeys + ordinal))
        }
    }

    fun selectOption(optionIndex: Int) {
        _uiState.update { state ->
            val session = state.activeSession ?: return@update state
            val item = session.questions.getOrNull(session.position) ?: return@update state
            if (!item.question.acceptsSelection(optionIndex) || session.mode == StudyMode.REVIEW ||
                (item.question.essayKey != null && item.ordinal !in session.openEssayKeys) ||
                (session.mode != StudyMode.TIMED_EXAM && item.ordinal in session.confirmedOrdinals)) {
                return@update state
            }
            state.copy(
                activeSession = session.copy(
                    draftSelections = session.draftSelections + (item.ordinal to optionIndex),
                    selectionSeconds = session.selectionSeconds + (
                        item.ordinal to ((System.currentTimeMillis() - session.questionBeganAt) / 1000L).toInt().coerceIn(0, 36000)
                    )
                )
            )
        }
    }

    fun confirmCurrentQuestion() {
        val session = _uiState.value.activeSession ?: return
        val item = session.questions.getOrNull(session.position) ?: return
        val selected = session.draftSelections[item.ordinal] ?: return
        if (item.question.annulled || item.ordinal in session.confirmedOrdinals) return
        val isCorrect = item.question.isCorrect(selected)
        val answeredAt = System.currentTimeMillis()
        val elapsed = ((answeredAt - session.questionBeganAt) / 1000L).toInt().coerceIn(0, 36000)

        // Confirma visualmente de imediato para evitar que um avanço rápido de tela
        // deixe a última resposta fora do resumo enquanto o SQLite é atualizado.
        _uiState.update { state ->
            val cur = state.activeSession ?: return@update state
            if (cur.bankId != session.bankId) return@update state
            state.copy(
                activeSession = cur.copy(confirmedOrdinals = cur.confirmedOrdinals + item.ordinal)
            )
        }
        val earlierSave = pendingAnswerSave
        pendingAnswerSave = viewModelScope.launch {
            // Keep rapid consecutive confirmations serialized before another study begins.
            earlierSave?.join()
            withContext(NonCancellable + Dispatchers.IO) {
                // Exit/back must not cancel an already confirmed SQLite write.
                store.record(session.bankId, item.ordinal, selected, isCorrect,
                    elapsedSeconds = elapsed, mode = session.mode.name, answeredAt = answeredAt)
            }
            refreshAllData()
        }
    }

    fun goToSessionPosition(newPosition: Int) {
        _uiState.update { state ->
            val session = state.activeSession ?: return@update state
            val bounded = newPosition.coerceIn(0, (session.questions.size - 1).coerceAtLeast(0))
            state.copy(activeSession = session.copy(position = bounded, questionBeganAt = System.currentTimeMillis()))
        }
    }

    fun finishSession(timedOut: Boolean = false) {
        if (finishingSession) return
        val session = _uiState.value.activeSession ?: return
        finishingSession = true
        stopTimer()
        viewModelScope.launch {
            try {
                pendingAnswerSave?.join()
                val summary = withContext(NonCancellable + Dispatchers.IO) {
                    var correct = 0
                    var partial = 0
                    var wrong = 0
                    var unanswered = 0
                    val sessionAnswersMap = mutableMapOf<Int, SavedAnswer>()

                    // Em estudo, rascunhos não confirmados não contam como respostas.
                    // No simulado, as escolhas são definitivas somente ao encerrar.
                    val finalizedSelections = session.draftSelections.filterKeys { ordinal ->
                        session.mode == StudyMode.TIMED_EXAM || ordinal in session.confirmedOrdinals
                    }
                    session.questions.forEachIndexed { idx, sq ->
                        if (sq.question.annulled) return@forEachIndexed
                        val chosen = finalizedSelections[sq.ordinal]
                        if (chosen != null) {
                            val isCorrect = sq.question.isCorrect(chosen)
                            if (isCorrect) correct++ else if (chosen == EssayGrade.PARTIAL.code) partial++ else wrong++
                            sessionAnswersMap[idx] = SavedAnswer(chosen, isCorrect)
                            if (session.mode == StudyMode.TIMED_EXAM) {
                                store.record(session.bankId, sq.ordinal, chosen, isCorrect,
                                    elapsedSeconds = session.selectionSeconds[sq.ordinal] ?: 0,
                                    mode = session.mode.name)
                            }
                        } else {
                            unanswered++
                        }
                    }

                    if (session.mode == StudyMode.TIMED_EXAM) {
                        store.recordExamSession(
                            bankId = session.bankId,
                            bankName = session.bankName,
                            totalQuestions = session.questions.count { !it.question.annulled },
                            answeredCount = correct + partial + wrong,
                            correctCount = correct,
                            durationSeconds = session.durationSeconds,
                            elapsedSeconds = session.elapsedSeconds
                        )
                    }

                    val breakdown = QuizStatisticsCalculator.computeSpecialtyStats(
                        listOf(session.questions.map { it.question } to sessionAnswersMap)
                    )

                    SessionSummaryState(
                        bankId = session.bankId,
                        bankName = session.bankName,
                        mode = session.mode,
                        questions = session.questions,
                        sessionSelections = finalizedSelections,
                        writtenResponses = session.writtenResponses,
                        partialCount = partial,
                        correctCount = correct,
                        wrongCount = wrong,
                        unansweredCount = unanswered,
                        elapsedSeconds = session.elapsedSeconds,
                        durationSeconds = session.durationSeconds,
                        timedOut = timedOut,
                        specialtyBreakdown = breakdown
                    )
                }

                refreshAllData()

                _uiState.update {
                    it.copy(
                        currentScreen = if (session.mode == StudyMode.REVIEW) AppScreen.BANK_DETAIL else AppScreen.SESSION_SUMMARY,
                        activeSession = null,
                        sessionSummary = if (session.mode == StudyMode.REVIEW) null else summary
                    )
                }
            } finally {
                finishingSession = false
            }
        }
    }

    fun reviewSummary(onlyWrong: Boolean) {
        val summary = _uiState.value.sessionSummary ?: return
        val filtered = if (onlyWrong) {
            summary.questions.filter { sq ->
                val chosen = summary.sessionSelections[sq.ordinal]
                chosen == null || !sq.question.isCorrect(chosen)
            }
        } else {
            summary.questions
        }
        if (filtered.isEmpty()) return

        stopTimer()
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.SESSION,
                activeSession = ActiveSessionState(
                    bankId = summary.bankId,
                    bankName = summary.bankName,
                    mode = StudyMode.REVIEW,
                    questions = filtered,
                    position = 0,
                    writtenResponses = summary.writtenResponses,
                    draftSelections = summary.sessionSelections,
                    confirmedOrdinals = filtered.map { sq -> sq.ordinal }.toSet()
                )
            )
        }
    }

    fun toggleFavorite(bankId: Long, ordinal: Int) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                store.toggleFavorite(bankId, ordinal)
            }
            refreshAllData()
        }
    }

    fun renameBank(bankId: Long, newName: String) {
        val cleanName = newName.filterNot(Char::isISOControl).trim().take(200)
        if (cleanName.isEmpty()) {
            _uiState.update {
                it.copy(
                    message = "O título do banco não pode ficar vazio.",
                    isErrorMessage = true
                )
            }
            return
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                store.renameBank(bankId, cleanName)
            }
            _uiState.update { state ->
                val updatedSelected = if (state.selectedBank?.id == bankId) {
                    state.selectedBank.copy(name = cleanName)
                } else {
                    state.selectedBank
                }
                val updatedSession = if (state.activeSession?.bankId == bankId) {
                    state.activeSession.copy(bankName = cleanName)
                } else {
                    state.activeSession
                }
                val updatedSummary = if (state.sessionSummary?.bankId == bankId) {
                    state.sessionSummary.copy(bankName = cleanName)
                } else {
                    state.sessionSummary
                }
                state.copy(
                    selectedBank = updatedSelected,
                    activeSession = updatedSession,
                    sessionSummary = updatedSummary,
                    message = "Banco renomeado para '$cleanName'.",
                    isErrorMessage = false
                )
            }
            refreshAllData()
        }
    }

    fun removeSelectedBank() {
        val bank = _uiState.value.selectedBank ?: return
        removeBank(bank)
    }

    fun removeBank(bank: QuestionBank) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.removeBank(bank.id) }
            _uiState.update { state ->
                val isViewingDeleted = state.selectedBank?.id == bank.id
                state.copy(
                    currentScreen = if (isViewingDeleted && state.currentScreen != AppScreen.HOME) AppScreen.HOME else state.currentScreen,
                    selectedBank = if (isViewingDeleted) null else state.selectedBank,
                    bankQuestions = if (isViewingDeleted) emptyList() else state.bankQuestions,
                    bankAnswers = if (isViewingDeleted) emptyMap() else state.bankAnswers,
                    bankFavorites = if (isViewingDeleted) emptySet() else state.bankFavorites,
                    statsBankFilterId = if (state.statsBankFilterId == bank.id) null else state.statsBankFilterId,
                    message = "Banco '${bank.name}' excluído.",
                    isErrorMessage = false
                )
            }
            refreshAllData()
        }
    }

    fun setStatsBankFilter(bankId: Long?) {
        viewModelScope.launch {
            _uiState.update { it.copy(statsBankFilterId = bankId) }
            refreshAllData()
        }
    }

    fun importFromJsonText(
        name: String,
        text: String,
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            if (_uiState.value.importing) return@launch
            _uiState.update { it.copy(importing = true, message = null) }
            try {
                if (text.length > 50_000_000) error("Limite de 50 MB por arquivo")
                if (BackupCodec.isBackupJson(text)) {
                    val result = withContext(Dispatchers.IO) { store.restoreFullBackupJson(text) }
                    refreshAllData()
                    _uiState.update {
                        it.copy(
                            message = "Backup: ${result.banksImported} banco(s) importado(s), ${result.banksMerged} mesclado(s), ${result.answersRestored} respostas e ${result.attemptsRestored} tentativas restauradas.",
                            isErrorMessage = false
                        )
                    }
                } else {
                    val count = withContext(Dispatchers.IO) {
                        val parsed = QuestionParser.parse(text)
                        store.importBank(name, parsed)
                        parsed.size
                    }
                    refreshAllData()
                    _uiState.update {
                        it.copy(
                            message = "Importadas $count questões de $name.",
                            isErrorMessage = false
                        )
                    }
                }
                onSuccess?.invoke()
            } catch (e: Exception) {
                val err = e.message ?: "Erro na importação"
                _uiState.update {
                    it.copy(
                        message = "Importação não concluída: $err",
                        isErrorMessage = true
                    )
                }
                onError?.invoke(err)
            } finally {
                _uiState.update { it.copy(importing = false) }
            }
        }
    }

    suspend fun buildFullBackupJson(): String = withContext(Dispatchers.IO) {
        store.exportFullBackupJson()
    }

    suspend fun buildSingleBankJson(bankId: Long, includeProgress: Boolean): String = withContext(Dispatchers.IO) {
        store.exportSingleBankJson(bankId, includeProgress)
    }

    fun restoreBackupText(
        text: String,
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            if (_uiState.value.importing) return@launch
            _uiState.update { it.copy(importing = true, message = null) }
            try {
                val result = withContext(Dispatchers.IO) {
                    store.restoreFullBackupJson(text)
                }
                refreshAllData()
                _uiState.update {
                    it.copy(
                        message = "Backup: ${result.banksImported} banco(s) importado(s), ${result.banksMerged} mesclado(s), ${result.answersRestored} respostas e ${result.attemptsRestored} tentativas restauradas.",
                        isErrorMessage = false
                    )
                }
                onSuccess?.invoke()
            } catch (e: Exception) {
                val err = e.message ?: "Backup inválido"
                _uiState.update {
                    it.copy(
                        message = "Falha ao restaurar backup: $err",
                        isErrorMessage = true
                    )
                }
                onError?.invoke(err)
            } finally {
                _uiState.update { it.copy(importing = false) }
            }
        }
    }

    override fun onCleared() {
        stopTimer()
        super.onCleared()
    }

    companion object {
        private const val PREFS_NAME = "pocketquiz_prefs"
        private const val KEY_SAMPLE_BANK_SEEDED = "sample_bank_seeded"
    }
}
