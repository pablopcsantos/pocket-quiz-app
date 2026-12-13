package br.com.pocketquiz.ui.screens

import br.com.pocketquiz.ui.i18n.Text
import br.com.pocketquiz.ui.i18n.uiString
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import br.com.pocketquiz.ActiveSessionState
import br.com.pocketquiz.EssayGrade
import br.com.pocketquiz.SavedAnswer
import br.com.pocketquiz.SessionSummaryState
import br.com.pocketquiz.StudyMode
import br.com.pocketquiz.ui.theme.JetBrainsMono
import br.com.pocketquiz.ui.theme.QuizSemanticColors
import kotlin.math.ceil

fun formatSeconds(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private val COMMENT_IMAGE_MARKER = Regex("""\[Imagem (\d+) do comentário\]""")

/** Exibe texto e figuras na sequência original, sem antecipar as imagens do comentário. */
@Composable
private fun CommentWithFigures(
    comment: String,
    images: List<String>,
    onImageClick: (String) -> Unit,
) {
    val markers = remember(comment) { COMMENT_IMAGE_MARKER.findAll(comment).toList() }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        var cursor = 0
        markers.forEach { marker ->
            val before = comment.substring(cursor, marker.range.first).trim('\n', '\r')
            if (before.isNotBlank()) {
                Text(before, translate = false, style = MaterialTheme.typography.bodyMedium)
            }
            val index = marker.groupValues[1].toIntOrNull()?.minus(1)
            if (index != null && index in images.indices) {
                val image = images[index]
                QuestionImage(
                    source = image,
                    onClick = { onImageClick(image) },
                    description = "Imagem do comentário"
                )
            }
            cursor = marker.range.last + 1
        }
        val after = comment.substring(cursor).trim('\n', '\r')
        if (after.isNotBlank()) {
            Text(after, translate = false, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun SessionScreen(
    session: ActiveSessionState,
    favorites: Set<Int>,
    savedAnswers: Map<Int, SavedAnswer>,
    onSelectOption: (Int) -> Unit,
    onEditWrittenResponse: (String) -> Unit,
    onRevealEssayKey: () -> Unit,
    onConfirmAnswer: () -> Unit,
    onGoToPosition: (Int) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onFinishSession: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = session.questions.getOrNull(session.position) ?: return
    val question = item.question
    val isExam = session.mode == StudyMode.TIMED_EXAM
    val isReview = session.mode == StudyMode.REVIEW
    val isRevealed = isReview || (!isExam && item.ordinal in session.confirmedOrdinals)
    val currentSelection = session.draftSelections[item.ordinal] ?: -1
    val isFavorite = item.ordinal in favorites
    val previousSaved = savedAnswers[item.ordinal]

    var showQuestionMap by remember { mutableStateOf(false) }
    var showFinishConfirm by remember { mutableStateOf(false) }
    var mapPage by remember { mutableIntStateOf(0) }
    var zoomedImage by remember { mutableStateOf<String?>(null) }

    val unansweredInExam = remember(session.questions, session.draftSelections) {
        session.questions.count { it.ordinal !in session.draftSelections }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Sub-header status bar with timer & pagination quick strip
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = when (session.mode) {
                            StudyMode.TIMED_EXAM -> MaterialTheme.colorScheme.primaryContainer
                            StudyMode.REVIEW -> MaterialTheme.colorScheme.tertiaryContainer
                            StudyMode.STUDY -> MaterialTheme.colorScheme.secondaryContainer
                        }
                    ) {
                        Text(
                            text = when (session.mode) {
                                StudyMode.TIMED_EXAM -> "Simulado"
                                StudyMode.REVIEW -> "Revisão"
                                StudyMode.STUDY -> "Estudo"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = "${session.position + 1}/${session.questions.size}",
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (session.mode != StudyMode.REVIEW) {
                        val timerSeconds = if (isExam) session.remainingSeconds else session.elapsedSeconds
                        val isLow = isExam && session.remainingSeconds <= 300
                        val isCritical = isExam && session.remainingSeconds <= 60
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = when {
                                isCritical -> MaterialTheme.colorScheme.errorContainer
                                isLow -> QuizSemanticColors.warningContainerLight
                                else -> MaterialTheme.colorScheme.surface
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Timer,
                                    contentDescription = uiString("Cronômetro"),
                                    modifier = Modifier.size(15.dp),
                                    tint = when {
                                        isCritical -> MaterialTheme.colorScheme.error
                                        isLow -> QuizSemanticColors.warningLight
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = formatSeconds(timerSeconds),
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = when {
                                        isCritical -> MaterialTheme.colorScheme.error
                                        isLow -> QuizSemanticColors.warningLight
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.testTag("session_timer_text")
                                )
                            }
                        }
                    }

                    TextButton(
                        onClick = {
                            mapPage = session.position / 20
                            showQuestionMap = true
                        },
                        modifier = Modifier.testTag("open_question_map_button")
                    ) {
                        Icon(Icons.Filled.GridView, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Mapa")
                    }
                }
            }
        }

        // Question scroll body
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Questão ${session.position + 1} de ${session.questions.size} · Nº ${question.number}",
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = JetBrainsMono,
                    color = MaterialTheme.colorScheme.primary
                )
                if (question.annulled) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.testTag("annulled_question_tag")
                    ) {
                        Text(
                            "Anulada",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { onToggleFavorite(item.ordinal) },
                    modifier = Modifier.testTag("session_favorite_button")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = uiString(if (isFavorite) "Remover favorito" else "Favoritar questão"),
                        tint = if (isFavorite) QuizSemanticColors.favoriteGold else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (question.subjects.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    question.subjects.forEach { subject ->
                        SuggestionChip(
                            onClick = {},
                            label = { Text(subject, translate = false, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            Text(
                question.title,
                translate = false,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            question.images.forEach { source ->
                QuestionImage(
                    source = source,
                    onClick = { zoomedImage = source }
                )
            }

            Spacer(Modifier.height(14.dp))

            val key = question.essayKey
            if (key != null && !question.annulled) {
                val draft = session.writtenResponses[item.ordinal].orEmpty()
                val keyVisible = isRevealed || item.ordinal in session.openEssayKeys
                if (!isReview || draft.isNotEmpty()) {
                    OutlinedTextField(
                        value = draft, onValueChange = onEditWrittenResponse,
                        readOnly = keyVisible, minLines = 4, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Sua resposta") }
                    )
                }
                if (!keyVisible) {
                    Button(onClick = onRevealEssayKey, enabled = draft.isNotBlank()) { Text("Mostrar gabarito") }
                } else {
                    Text("Gabarito", style = MaterialTheme.typography.titleMedium)
                    Text(key, translate = false)
                    if (question.explanation.isNotBlank() || question.commentImages.isNotEmpty()) {
                        CommentWithFigures(
                            comment = question.explanation,
                            images = question.commentImages,
                            onImageClick = { zoomedImage = it }
                        )
                    }
                    val grade = EssayGrade.fromCode(currentSelection)
                    if (grade != null) Text(grade.label)
                    else if (!isReview) EssayGrade.entries.forEach { choice ->
                        OutlinedButton(onClick = {
                            onSelectOption(choice.code)
                            if (!isExam) onConfirmAnswer()
                        }) { Text(choice.label) }
                    }
                }
            }

            question.options.forEachIndexed { index, option ->
                val chosen = currentSelection == index
                val isCorrectOption = !question.annulled && index == question.answer
                val letter = ('A' + index).toString()

                val containerColor = when {
                    isRevealed && isCorrectOption -> MaterialTheme.colorScheme.secondaryContainer
                    isRevealed && chosen && !isCorrectOption -> MaterialTheme.colorScheme.errorContainer
                    chosen -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .minimumInteractiveComponentSize()
                        .clickable(enabled = !isRevealed && !question.annulled) { onSelectOption(index) }
                        .testTag("option_card_$index"),
                    colors = CardDefaults.cardColors(containerColor = containerColor)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = chosen,
                            onClick = { if (!isRevealed && !question.annulled) onSelectOption(index) },
                            enabled = !isRevealed && !question.annulled
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "$letter) $option",
                            translate = false,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = (isRevealed && key == null) || question.annulled) {
                Column(modifier = Modifier.padding(top = 14.dp)) {
                    val hasValidAnswer = !question.annulled && question.answer in question.options.indices
                    val userRight = hasValidAnswer && currentSelection == question.answer
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = when {
                                !hasValidAnswer -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                                userRight -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = when {
                                    !hasValidAnswer -> "Questão anulada"
                                    currentSelection < 0 -> "Questão não respondida"
                                    userRight -> "Resposta correta"
                                    else -> "Resposta incorreta"
                                },
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    !hasValidAnswer -> MaterialTheme.colorScheme.onSurfaceVariant
                                    userRight -> MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.error
                                }
                            )
                            if (hasValidAnswer) {
                                Text(
                                    "Gabarito: ${'A' + question.answer} — ${question.options[question.answer]}",
                                    translate = false,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (question.explanation.isNotBlank() || question.commentImages.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Text(
                                    "Comentário",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.testTag("question_comment")
                                )
                                if (question.annulled) {
                                    Text(
                                        "Questão anulada: comentários de terceiros podem citar o gabarito preliminar.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                CommentWithFigures(
                                    comment = question.explanation,
                                    images = question.commentImages,
                                    onImageClick = { zoomedImage = it }
                                )
                            }
                        }
                    }
                }
            }

            if (previousSaved != null && key == null && !isRevealed && !isExam) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Respondida anteriormente · ${if (previousSaved.correct) "acerto" else "erro"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(20.dp))
        }

        // Bottom navigation & pagination bar
        Surface(
            tonalElevation = 3.dp,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onGoToPosition(session.position - 1) },
                    enabled = session.position > 0,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("prev_question_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = uiString("Anterior"))
                }

                when {
                    isExam -> {
                        if (session.position < session.questions.lastIndex) {
                            Button(
                                onClick = { onGoToPosition(session.position + 1) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("next_question_button")
                            ) {
                                Text("Próxima")
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (unansweredInExam > 0) showFinishConfirm = true else onFinishSession()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("finish_exam_button")
                            ) {
                                Icon(Icons.Filled.DoneAll, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Finalizar simulado")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                if (unansweredInExam > 0) showFinishConfirm = true else onFinishSession()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("finish_exam_quick_button")
                        ) {
                            Text("Entregar")
                        }
                    }

                    !isRevealed && !question.annulled && question.essayKey == null -> {
                        Button(
                            onClick = onConfirmAnswer,
                            enabled = currentSelection >= 0 && !question.annulled,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("confirm_answer_button")
                        ) {
                            Text("Confirmar resposta")
                        }
                        if (session.position < session.questions.lastIndex) {
                            OutlinedButton(
                                onClick = { onGoToPosition(session.position + 1) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("skip_question_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = uiString("Próxima"))
                            }
                        }
                    }

                    else -> {
                        if (session.position < session.questions.lastIndex) {
                            Button(
                                onClick = { onGoToPosition(session.position + 1) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("next_question_button")
                            ) {
                                Text("Próxima questão")
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                            }
                        } else {
                            Button(
                                onClick = onFinishSession,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("finish_session_button")
                            ) {
                                Text(if (isReview) "Concluir revisão" else "Ver resumo")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQuestionMap) {
        val pageSize = 20
        val totalPages = ceil(session.questions.size / pageSize.toDouble()).toInt().coerceAtLeast(1)
        val safeMapPage = mapPage.coerceIn(0, totalPages - 1)
        val start = safeMapPage * pageSize
        val end = (start + pageSize).coerceAtMost(session.questions.size)

        AlertDialog(
            onDismissRequest = { showQuestionMap = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Mapa de questões")
                    Text(
                        "Pág. ${safeMapPage + 1}/$totalPages",
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val slice = (start until end).toList()
                    slice.chunked(5).forEach { rowIndices ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowIndices.forEach { idx ->
                                val sq = session.questions[idx]
                                val isCurrent = idx == session.position
                                val chosen = session.draftSelections[sq.ordinal]
                                val revealedItem = isReview || (!isExam && sq.ordinal in session.confirmedOrdinals)
                                val bg = when {
                                    isCurrent -> MaterialTheme.colorScheme.primary
                                    revealedItem && !sq.question.annulled && sq.question.isCorrect(chosen) -> MaterialTheme.colorScheme.secondaryContainer
                                    revealedItem && !sq.question.annulled && !sq.question.isCorrect(chosen) -> MaterialTheme.colorScheme.errorContainer
                                    chosen != null -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                }
                                val fg = when {
                                    isCurrent -> MaterialTheme.colorScheme.onPrimary
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                Surface(
                                    onClick = {
                                        onGoToPosition(idx)
                                        showQuestionMap = false
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    color = bg,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("map_pill_$idx")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            "${idx + 1}",
                                            fontFamily = JetBrainsMono,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                            color = fg,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        if (sq.ordinal in favorites) {
                                            Icon(
                                                Icons.Filled.Star,
                                                contentDescription = null,
                                                tint = QuizSemanticColors.favoriteGold,
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .align(Alignment.TopEnd)
                                                    .padding(2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            repeat(5 - rowIndices.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    if (totalPages > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = { mapPage = (safeMapPage - 1).coerceAtLeast(0) },
                                enabled = safeMapPage > 0
                            ) { Text("Anterior") }
                            TextButton(
                                onClick = { mapPage = (safeMapPage + 1).coerceAtMost(totalPages - 1) },
                                enabled = safeMapPage < totalPages - 1
                            ) { Text("Próxima") }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQuestionMap = false }) { Text("Fechar") }
            }
        )
    }

    if (showFinishConfirm) {
        AlertDialog(
            onDismissRequest = { showFinishConfirm = false },
            title = { Text("Finalizar simulado?") },
            text = {
                Text("Ainda restam $unansweredInExam questão(ões) sem resposta marcada. Deseja entregar agora?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFinishConfirm = false
                        onFinishSession()
                    },
                    modifier = Modifier.testTag("confirm_finish_exam_button")
                ) { Text("Finalizar") }
            },
            dismissButton = {
                TextButton(onClick = { showFinishConfirm = false }) { Text("Continuar") }
            }
        )
    }

    zoomedImage?.let { img ->
        Dialog(
            onDismissRequest = { zoomedImage = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.92f))
                    .clickable { zoomedImage = null }
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                QuestionImage(source = img, zoomed = true)
                IconButton(
                    onClick = { zoomedImage = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                ) {
                    Icon(Icons.Filled.Close, contentDescription = uiString("Fechar imagem"), tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}

@Composable
fun SessionSummaryScreen(
    summary: SessionSummaryState,
    onReviewWrong: () -> Unit,
    onReviewAll: () -> Unit,
    onBackToBank: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = summary.questions.size
    val accuracy = if (total == 0) 0 else ((summary.correctCount * 100f) / total).toInt()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = MaterialTheme.shapes.large
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = when {
                        summary.timedOut -> "Tempo esgotado — Simulado entregue"
                        summary.mode == StudyMode.TIMED_EXAM -> "Simulado concluído"
                        else -> "Sessão de estudo concluída"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    summary.bankName,
                    translate = false,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryStatBox("Aproveitamento", "$accuracy%", Modifier.weight(1f))
                    SummaryStatBox("Acertos", "${summary.correctCount}/$total", Modifier.weight(1f))
                    SummaryStatBox("Tempo", formatSeconds(summary.elapsedSeconds), Modifier.weight(1f))
                }

                if (summary.partialCount > 0) Text("${summary.partialCount} · " + uiString("Parcialmente correta"))
                if (summary.wrongCount + summary.partialCount + summary.unansweredCount > 0) {
                    Text(
                        "${summary.wrongCount} erro(s) · ${summary.unansweredCount} não respondida(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        if (summary.wrongCount + summary.partialCount + summary.unansweredCount > 0) {
            Button(
                onClick = onReviewWrong,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("review_wrong_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(uiString("Revisar questões") + " (${summary.wrongCount + summary.partialCount + summary.unansweredCount})")
            }
        }

        OutlinedButton(
            onClick = onReviewAll,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("review_all_button")
        ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Revisar todas com gabarito")
        }

        OutlinedButton(
            onClick = onBackToBank,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("summary_back_to_bank_button")
        ) {
            Text("Voltar ao banco")
        }

        if (summary.specialtyBreakdown.isNotEmpty()) {
            Text("Desempenho por especialidade", style = MaterialTheme.typography.titleMedium)
            summary.specialtyBreakdown.forEach { stat ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stat.subject, translate = stat.subject == "Sem tema", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${stat.correctCount}/${stat.totalCount} (${stat.accuracyPercent}%)",
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        LinearProgressIndicator(
                            progress = { if (stat.totalCount == 0) 0f else stat.correctCount.toFloat() / stat.totalCount },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SummaryStatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                value,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun QuestionImage(
    source: String,
    zoomed: Boolean = false,
    onClick: (() -> Unit)? = null,
    description: String = "Imagem da questão",
) {
    val bitmap = remember(source) {
        runCatching {
            val raw = Base64.decode(source.substringAfter(','), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(raw, 0, raw.size)?.asImageBitmap()
        }.getOrNull()
    }
    if (bitmap != null) {
        Spacer(Modifier.height(12.dp))
        Image(
            bitmap = bitmap,
            contentDescription = description,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (zoomed) Modifier.fillMaxHeight(0.85f) else Modifier.heightIn(max = 320.dp))
                .clip(MaterialTheme.shapes.medium)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            contentScale = ContentScale.Fit
        )
        if (!zoomed && onClick != null) {
            Text(
                "Toque na imagem para ampliar",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    } else {
        Text("Não foi possível exibir a imagem.", color = MaterialTheme.colorScheme.error)
    }
}
