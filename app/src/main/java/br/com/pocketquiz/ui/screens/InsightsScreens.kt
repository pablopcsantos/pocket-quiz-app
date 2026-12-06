package br.com.pocketquiz.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.pocketquiz.ui.i18n.Text
import br.com.pocketquiz.ui.i18n.uiString
import br.com.pocketquiz.FavoriteQuestionItem
import br.com.pocketquiz.QuizUiState
import br.com.pocketquiz.ui.theme.JetBrainsMono
import br.com.pocketquiz.ui.theme.QuizSemanticColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    state: QuizUiState,
    onSelectBankFilter: (Long?) -> Unit,
    onPracticeSpecialty: (subject: String, onlyWrong: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var bankMenuExpanded by remember { mutableStateOf(false) }
    val selectedBankName = state.banks.firstOrNull { it.id == state.statsBankFilterId }?.name
        ?: uiString("Todos os bancos")

    val totalQuestions = remember(state.specialtyStats, state.statsBankFilterId, state.banks) {
        if (state.statsBankFilterId != null) {
            state.banks.firstOrNull { it.id == state.statsBankFilterId }?.count ?: 0
        } else {
            state.banks.sumOf { it.count }
        }
    }
    val totalAnswered = remember(state.statsBankFilterId, state.bankSummaries) {
        if (state.statsBankFilterId != null) {
            state.bankSummaries[state.statsBankFilterId]?.answeredCount ?: 0
        } else {
            state.bankSummaries.values.sumOf { it.answeredCount }
        }
    }
    val totalCorrect = remember(state.statsBankFilterId, state.bankSummaries) {
        if (state.statsBankFilterId != null) {
            state.bankSummaries[state.statsBankFilterId]?.correctCount ?: 0
        } else {
            state.bankSummaries.values.sumOf { it.correctCount }
        }
    }
    val overallAcc = if (totalAnswered == 0) 0 else ((totalCorrect * 100f) / totalAnswered).toInt()
    val dateFormatter = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ExposedDropdownMenuBox(
                expanded = bankMenuExpanded,
                onExpandedChange = { bankMenuExpanded = it }
            ) {
                OutlinedTextField(
                    value = selectedBankName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Filtrar estatísticas") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = bankMenuExpanded) },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                        .testTag("stats_bank_filter")
                )
                ExposedDropdownMenu(
                    expanded = bankMenuExpanded,
                    onDismissRequest = { bankMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Todos os bancos") },
                        onClick = {
                            onSelectBankFilter(null)
                            bankMenuExpanded = false
                        }
                    )
                    state.banks.forEach { bank ->
                        DropdownMenuItem(
                            text = { Text(bank.name, translate = false) },
                            onClick = {
                                onSelectBankFilter(bank.id)
                                bankMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatKpiColumn("Aproveitamento", "$overallAcc%", Modifier.weight(1f))
                    StatKpiColumn("Respondidas", "$totalAnswered/$totalQuestions", Modifier.weight(1f))
                    StatKpiColumn("Simulados", "${state.examHistory.size}", Modifier.weight(1f))
                }
            }
        }

        item {
            Text("Desempenho por assunto", style = MaterialTheme.typography.titleMedium)
        }

        if (state.specialtyStats.isEmpty()) {
            item {
                EmptyPlaceholderCard(
                    icon = Icons.Filled.BarChart,
                    title = "Sem estatísticas disponíveis",
                    subtitle = "Importe um banco e responda questões para acompanhar sua evolução por assunto."
                )
            }
        } else {
            items(state.specialtyStats, key = { it.subject }) { stat ->
                val accColor = when {
                    stat.answeredCount == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                    stat.accuracyPercent >= 75 -> QuizSemanticColors.successLight
                    stat.accuracyPercent >= 50 -> QuizSemanticColors.warningLight
                    else -> MaterialTheme.colorScheme.error
                }
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stat.subject,
                                translate = stat.subject == "Sem tema",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (stat.answeredCount == 0) "Sem respostas" else "${stat.accuracyPercent}%",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                color = accColor
                            )
                        }
                        Text(
                            "${stat.answeredCount} de ${stat.totalCount} respondidas · ${stat.correctCount} acertos · ${stat.wrongCount} erros",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LinearProgressIndicator(
                            progress = { if (stat.answeredCount == 0) 0f else stat.correctCount.toFloat() / stat.answeredCount },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp),
                            color = accColor
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onPracticeSpecialty(stat.subject, false) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Praticar")
                            }
                            if (stat.wrongCount > 0) {
                                OutlinedButton(
                                    onClick = { onPracticeSpecialty(stat.subject, true) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Erros (${stat.wrongCount})")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.dailyHistory.isNotEmpty()) {
            item {
                Text("Evolução de estudo por dia", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Histórico de tentativas a partir desta versão. Cada resposta confirmada conta como uma tentativa.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(state.dailyHistory.take(14), key = { "day_${it.day}" }) { day ->
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(day.day, translate = false, fontWeight = FontWeight.SemiBold)
                        Text("${day.attempts} respostas · ${day.correct} acertos · ${day.accuracyPercent}% · tempo médio ${day.averageSeconds}s")
                        LinearProgressIndicator(
                            progress = { day.accuracyPercent / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (state.weeklyHistory.isNotEmpty()) {
            item {
                Text("Evolução semanal", style = MaterialTheme.typography.titleMedium)
            }
            items(state.weeklyHistory.take(8), key = { "week_${it.week}" }) { week ->
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(week.week, translate = false, fontWeight = FontWeight.SemiBold)
                        Text("${week.attempts} tentativas · ${week.correct} acertos · ${week.accuracyPercent}%")
                        LinearProgressIndicator(
                            progress = { week.accuracyPercent / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (state.topicHistory.isNotEmpty()) {
            item {
                Text("Tentativas e tempo por assunto", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Inclui todas as tentativas, não apenas a resposta mais recente da questão.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(state.topicHistory.take(20), key = { "attempt_topic_${it.subject}" }) { topic ->
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(topic.subject, translate = topic.subject == "Sem tema", fontWeight = FontWeight.SemiBold)
                        Text("${topic.attempts} tentativas · ${topic.accuracyPercent}% acertos · ${topic.averageSeconds}s/questão")
                    }
                }
            }
        }

        if (state.examHistory.isNotEmpty()) {
            item {
                Text(
                    "Simulados cronometrados recentes",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(state.examHistory, key = { it.id }) { exam ->
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(exam.bankName, translate = false, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${exam.correctCount}/${exam.totalQuestions} acertos · ${formatSeconds(exam.elapsedSeconds)} · ${dateFormatter.format(Date(exam.completedAt))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                "${exam.accuracyPercent}%",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatKpiColumn(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun FavoritesScreen(
    favorites: List<FavoriteQuestionItem>,
    onOpenFavorite: (FavoriteQuestionItem) -> Unit,
    onRemoveFavorite: (bankId: Long, ordinal: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (favorites.isEmpty()) {
            item {
                EmptyPlaceholderCard(
                    icon = Icons.Filled.Star,
                    title = "Nenhuma questão favoritada",
                    subtitle = "Toque na estrela durante o estudo, simulado ou listagem do banco para salvar questões importantes para revisão."
                )
            }
        } else {
            item {
                Text(
                    "${favorites.size} questão(ões) favorita(s)",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(favorites, key = { "${it.bankId}_${it.ordinal}" }) { item ->
                ElevatedCard(
                    onClick = { onOpenFavorite(item) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("favorite_item_${item.bankId}_${item.ordinal}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    item.bankName,
                            translate = false,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "· Nº ${item.question.number}",
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Text(
                                item.question.title,
                        translate = false,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val statusLabel = item.answer?.let { uiString(if (it.partial) "Parcialmente correta" else if (it.correct) "Acerto" else "Erro") }
                            val meta = buildString {
                                if (item.question.subjects.isNotEmpty()) append(item.question.subjects.joinToString(", "))
                                if (statusLabel != null) {
                                    if (isNotEmpty()) append(" · ")
                                    append(statusLabel)
                                }
                            }
                            if (meta.isNotEmpty()) {
                                Text(
                                    meta,
                                    translate = false,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = { onRemoveFavorite(item.bankId, item.ordinal) },
                            modifier = Modifier.testTag("remove_fav_${item.bankId}_${item.ordinal}")
                        ) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = uiString("Remover dos favoritos"),
                                tint = QuizSemanticColors.favoriteGold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyPlaceholderCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
