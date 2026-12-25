package br.com.pocketquiz

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64
import java.util.UUID

enum class EssayGrade(val code: Int, val label: String) {
    CORRECT(-2, "Correta"), PARTIAL(-3, "Parcialmente correta"), INCORRECT(-4, "Incorreta");

    companion object {
        fun fromCode(code: Int?) = entries.find { it.code == code }
    }
}

data class QuizQuestion(
    val number: Int,
    val title: String,
    val subjects: List<String>,
    val options: List<String>,
    val answer: Int,
    val explanation: String,
    val images: List<String>,
    val id: String = QuestionIdentity.forContent(title, options),
    val annulled: Boolean = false,
    val essayKey: String? = null,
    val commentImages: List<String> = emptyList(),
) {
    fun acceptsSelection(selected: Int): Boolean = !annulled &&
        (if (essayKey != null) EssayGrade.fromCode(selected) != null else selected in options.indices)

    fun isCorrect(selected: Int?): Boolean = !annulled &&
        selected == (if (essayKey != null) EssayGrade.CORRECT.code else answer)

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("anulada", annulled)
        put("numero", number)
        put("pergunta", title)
        put("temas", JSONArray(subjects))
        put("opcoes", JSONArray(options))
        put("gabarito", answer)
        if (essayKey != null) put("espelho", essayKey)
        put("comentario", explanation)
        put("imagens", JSONArray(images))
        put("imagensComentario", JSONArray(commentImages))
    }

    fun toPortableJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("anulada", annulled)
        put("numero", number)
        put("pergunta", title)
        put("temas", JSONArray(subjects))
        put("tipo", if (essayKey != null) "discursiva" else "objetiva")
        put("opcoes", JSONArray(options))
        put("gabarito", if (annulled) "ANULADA" else essayKey ?: "Opção ${'A' + answer}")
        if (explanation.isNotBlank()) put("comentario", explanation)
        if (images.isNotEmpty()) put("imagens", JSONArray(images))
        if (commentImages.isNotEmpty()) put("imagensComentario", JSONArray(commentImages))
    }

    companion object {
        fun fromStoredJson(obj: JSONObject): QuizQuestion = QuizQuestion(
            number = obj.getInt("numero"),
            title = obj.getString("pergunta"),
            subjects = obj.optJSONArray("temas")?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty(),
            options = obj.getJSONArray("opcoes").let { a -> (0 until a.length()).map(a::getString) },
            essayKey = if (obj.has("espelho")) obj.getString("espelho") else null,
            answer = obj.getInt("gabarito"),
            explanation = QuestionCommentCodec.read(obj),
            images = obj.optJSONArray("imagens")?.let { a -> (0 until a.length()).mapNotNull { idx -> if (a.isNull(idx)) null else a.optString(idx) } }.orEmpty(),
            commentImages = obj.optJSONArray("imagensComentario")?.let { a -> (0 until a.length()).mapNotNull { idx -> if (a.isNull(idx)) null else a.optString(idx) } }.orEmpty(),
            id = QuestionIdentity.fromImport(if (obj.isNull("id")) null else obj.optString("id"), obj.getString("pergunta"), obj.getJSONArray("opcoes").let { a -> (0 until a.length()).map(a::getString) }),
            annulled = obj.optBoolean("anulada", false)
        )
    }
}

data class QuestionBank(val id: Long, val name: String, val count: Int)
data class SavedAnswer(val selected: Int, val correct: Boolean) {
    val partial: Boolean get() = selected == EssayGrade.PARTIAL.code
}

data class BankProgressSummary(
    val bankId: Long,
    val answeredCount: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val favoriteCount: Int,
)

data class SpecialtyStat(
    val subject: String,
    val totalCount: Int,
    val answeredCount: Int,
    val correctCount: Int,
    val wrongCount: Int,
) {
    val accuracyPercent: Int
        get() = if (answeredCount == 0) 0 else ((correctCount * 100f) / answeredCount).toInt()
}

data class ExamSessionRecord(
    val id: Long,
    val bankId: Long,
    val bankName: String,
    val totalQuestions: Int,
    val answeredCount: Int,
    val correctCount: Int,
    val durationSeconds: Int,
    val elapsedSeconds: Int,
    val completedAt: Long,
) {
    val accuracyPercent: Int
        get() = if (totalQuestions == 0) 0 else ((correctCount * 100f) / totalQuestions).toInt()
}

data class FavoriteQuestionItem(
    val bankId: Long,
    val bankName: String,
    val ordinal: Int,
    val question: QuizQuestion,
    val answer: SavedAnswer?,
)

data class BackupAnswerEntry(val ordinal: Int, val selected: Int, val correct: Boolean)
data class BackupAttemptEntry(
    val token: String,
    val questionId: String,
    val ordinal: Int,
    val selected: Int,
    val correct: Boolean,
    val answeredAt: Long,
    val elapsedSeconds: Int,
    val mode: String,
)

data class BackupExamEntry(
    val totalQuestions: Int,
    val answeredCount: Int,
    val correctCount: Int,
    val durationSeconds: Int,
    val elapsedSeconds: Int,
    val completedAt: Long,
)

data class BackupBankEntry(
    val name: String,
    val createdAt: Long,
    val questions: List<QuizQuestion>,
    val answers: List<BackupAnswerEntry>,
    val favorites: List<Int>,
    val examSessions: List<BackupExamEntry>,
    val attempts: List<BackupAttemptEntry> = emptyList(),
    val reviewSchedules: List<ReviewSchedule> = emptyList(),
)

data class BackupPayload(
    val version: Int,
    val exportedAt: Long,
    val banks: List<BackupBankEntry>,
)

data class BackupRestoreResult(
    val banksImported: Int,
    val questionsImported: Int,
    val answersRestored: Int,
    val favoritesRestored: Int,
    val examSessionsRestored: Int,
    val banksMerged: Int = 0,
    val attemptsRestored: Int = 0,
)

class BankFormatException(message: String) : IllegalArgumentException(message)

/**
 * Um comentário opcional por questão, independente do nome do campo no JSON.
 * Aceita campos históricos e combina dados legados sem perder texto na migração.
 */
object QuestionCommentCodec {
    private val keys = listOf("comentario", "comentário", "comentarios", "comentários", "comment", "comments", "explicacao", "explicação", "explanation")
    private val textKeys = listOf("texto", "text", "conteudo", "conteúdo", "content", "comentario", "comment", "body")
    private val authorKeys = listOf("autor", "author", "professor", "responsavel", "responsável", "fonte")

    private fun asText(value: Any?): String = when (value) {
        null, JSONObject.NULL -> ""
        is String -> value.trim()
        is JSONObject -> {
            val text = textKeys.firstNotNullOfOrNull { k ->
                if (value.has(k) && !value.isNull(k)) value.optString(k).trim().takeIf { it.isNotEmpty() } else null
            } ?: throw BankFormatException("Comentário sem texto")
            val author = authorKeys.firstNotNullOfOrNull { k ->
                if (value.has(k) && !value.isNull(k)) value.optString(k).trim().takeIf { it.isNotEmpty() } else null
            }
            if (author == null) text else "$author: $text"
        }
        is JSONArray -> {
            if (value.length() > 100) throw BankFormatException("Mais de 100 entradas de comentário")
            (0 until value.length()).map { asText(value.get(it)) }.filter { it.isNotBlank() }.joinToString("\n\n")
        }
        else -> throw BankFormatException("Comentário deve ser texto ou objeto com texto")
    }

    fun read(obj: JSONObject): String {
        val values = keys.mapNotNull { key ->
            if (obj.has(key) && !obj.isNull(key)) asText(obj.get(key)).takeIf { it.isNotBlank() } else null
        }.distinct()
        // Mesmo bancos antigos com campos duplicados passam a conter um único texto.
        return values.joinToString("\n\n")
    }
}

/** Importação local, sem serviços ou permissões de Internet. */
object QuestionParser {
    private fun JSONObject.firstText(vararg names: String): String =
        names.firstNotNullOfOrNull { key ->
            if (!isNull(key)) optString(key).trim().takeIf { it.isNotEmpty() } else null
        }.orEmpty()

    private fun JSONArray.strings(): List<String> = (0 until length()).mapNotNull {
        if (isNull(it)) null else optString(it).trim().takeIf(String::isNotEmpty)
    }

    private fun JSONObject.firstArray(vararg names: String): JSONArray? =
        names.firstNotNullOfOrNull { optJSONArray(it) }

    fun parse(input: String): List<QuizQuestion> {
        val trimmed = input.trimStart('\uFEFF', ' ', '\n', '\t', '\r')
        val array = try {
            if (trimmed.startsWith("[")) JSONArray(trimmed)
            else {
                val root = JSONObject(trimmed)
                val items = root.optJSONArray("questoes") ?: root.optJSONArray("questions")
                    ?: root.optJSONArray("items")
                    ?: throw BankFormatException("Objeto JSON sem campo questoes, questions ou items")
                if (root.optInt("versao", 0) == 2) BankV2.normalize(root, items)
                items
            }
        } catch (e: BankFormatException) {
            throw e
        } catch (e: Exception) {
            throw BankFormatException("JSON inválido: ${e.message}")
        }
        if (array.length() == 0) throw BankFormatException("Banco vazio")
        if (array.length() > 50000) throw BankFormatException("Máximo de 50.000 questões por arquivo")
        val parsed = ArrayList<QuizQuestion>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: throw BankFormatException("Questão ${i + 1}: objeto inválido")
            val number = obj.optInt("numero", obj.optInt("number", i + 1))
            val prompt = obj.firstText("pergunta", "enunciado", "question", "text")
            // Não descartar alternativas vazias: isso deslocaria o índice do gabarito.
            val essay = obj.optString("tipo").equals("discursiva", ignoreCase = true)
            val options = obj.firstArray("opcoes", "alternativas", "options")?.let { arr ->
                (0 until arr.length()).map { index -> if (arr.isNull(index)) "" else arr.optString(index).trim() }
            }.orEmpty()
            if (prompt.isEmpty() || (if (essay) options.isNotEmpty() else options.size !in 2..10 || options.any { it.isEmpty() })) {
                throw BankFormatException("Questão ${i + 1}: enunciado vazio, alternativas vazias ou quantidade fora de 2 a 10")
            }
            val subjects = obj.firstArray("temas", "subjects", "topics")?.strings()
                ?: listOfNotNull(obj.firstText("tema", "assunto", "subject").takeIf(String::isNotEmpty))
            val raw = obj.firstText("gabarito", "resposta", "answer", "correctAnswer")
            val annulled = obj.optBoolean("anulada", false) || raw.equals("ANULADA", ignoreCase = true)
            if (essay && !annulled && (obj.opt("gabarito") !is String || raw.isBlank())) {
                throw BankFormatException("Questão ${i + 1}: informe o espelho textual oficial da discursiva")
            }
            val answer = if (annulled || essay) -1 else parseAnswer(raw, options)
            if (!essay && !annulled && answer !in options.indices) {
                throw BankFormatException("Questão ${i + 1}: gabarito '${raw}' não reconhecido")
            }
            val images = obj.firstArray("imagens", "images")?.strings().orEmpty()
            val commentArray = obj.optJSONArray("imagensComentario")
            if (obj.has("imagensComentario") && commentArray == null) {
                throw BankFormatException("Questão ${i + 1}: imagensComentario deve ser uma lista")
            }
            // Não descartar elementos vazios: isso deslocaria as referências do comentário.
            val commentImages = commentArray?.let { array ->
                (0 until array.length()).map { idx -> if (array.isNull(idx)) "" else array.optString(idx) }
            }.orEmpty()
            for ((field, sources) in listOf("imagens" to images, "imagensComentario" to commentImages)) {
                sources.forEach { source ->
                    if (!source.startsWith("data:image/png;base64,") &&
                        !source.startsWith("data:image/jpeg;base64,") &&
                        !source.startsWith("data:image/webp;base64,")) {
                        throw BankFormatException("Questão ${i + 1}: $field deve conter Base64 PNG, JPEG ou WebP")
                    }
                    val encoded = source.substringAfter(",")
                    if (encoded.length > 8_000_000) throw BankFormatException("Questão ${i + 1}: imagem de $field muito grande")
                    try { Base64.getMimeDecoder().decode(encoded) }
                    catch (_: Exception) { throw BankFormatException("Questão ${i + 1}: Base64 inválido em $field") }
                }
            }
            val comment = try {
                QuestionCommentCodec.read(obj)
            } catch (e: BankFormatException) {
                throw BankFormatException("Questão ${i + 1}: ${e.message}")
            }
            val markers = Regex("""\[Imagem (\d+) do comentário\]""").findAll(comment)
                .map { it.groupValues[1].toInt() }.toList()
            if (markers != (1..commentImages.size).toList()) {
                throw BankFormatException("Questão ${i + 1}: marcadores do comentário não correspondem a imagensComentario")
            }
            parsed.add(
                QuizQuestion(
                    number = number,
                    title = prompt,
                    subjects = subjects,
                    options = options,
                    answer = answer,
                    explanation = comment,
                    images = images,
                    commentImages = commentImages,
                    id = QuestionIdentity.fromImport(if (obj.isNull("id")) null else obj.optString("id"), prompt, options),
                    annulled = annulled,
                    essayKey = if (essay) raw else null
                )
            )
        }
        return parsed
    }

    private fun parseAnswer(value: String, options: List<String>): Int {
        val cleaned = value.trim()
        val letter = Regex("^(?:op[cç][aã]o|alternativa|option)?\\s*([A-J])\\s*[).]?$", RegexOption.IGNORE_CASE)
            .matchEntire(cleaned)?.groupValues?.get(1)?.uppercase()
        if (letter != null) return letter[0] - 'A'
        cleaned.toIntOrNull()?.let { return if (it in 1..options.size) it - 1 else -1 }
        return options.indexOfFirst { it.equals(cleaned, ignoreCase = true) }
    }
}

object BackupCodec {
    private const val BACKUP_FORMAT = "pocketquiz_backup_v1"
    private val SUPPORTED_BACKUP_FORMATS = setOf(BACKUP_FORMAT, "android_quiz_backup_v1")

    fun encodeFullBackup(payload: BackupPayload): String {
        val banksJson = JSONArray()
        payload.banks.forEach { bank ->
            val questionsJson = JSONArray()
            bank.questions.forEach { questionsJson.put(it.toPortableJson()) }

            val answersJson = JSONArray()
            bank.answers.forEach { ans ->
                answersJson.put(JSONObject().apply {
                    put("ordinal", ans.ordinal)
                    put("selected", ans.selected)
                    put("correct", ans.correct)
                })
            }

            val favoritesJson = JSONArray()
            bank.favorites.forEach { favoritesJson.put(it) }

            val sessionsJson = JSONArray()
            bank.examSessions.forEach { s ->
                sessionsJson.put(JSONObject().apply {
                    put("totalQuestions", s.totalQuestions)
                    put("answeredCount", s.answeredCount)
                    put("correctCount", s.correctCount)
                    put("durationSeconds", s.durationSeconds)
                    put("elapsedSeconds", s.elapsedSeconds)
                    put("completedAt", s.completedAt)
                })
            }

            val attemptsJson = JSONArray()
            bank.attempts.forEach { attempt ->
                attemptsJson.put(JSONObject().apply {
                    put("token", attempt.token)
                    put("questionId", attempt.questionId)
                    put("ordinal", attempt.ordinal)
                    put("selected", attempt.selected)
                    put("correct", attempt.correct)
                    put("answeredAt", attempt.answeredAt)
                    put("elapsedSeconds", attempt.elapsedSeconds)
                    put("mode", attempt.mode)
                })
            }

            val schedulesJson = JSONArray()
            bank.reviewSchedules.forEach { schedule ->
                schedulesJson.put(JSONObject().apply {
                    put("questionId", schedule.questionId)
                    put("repetitions", schedule.repetitions)
                    put("intervalDays", schedule.intervalDays)
                    put("dueAt", schedule.dueAt)
                    put("lastAnsweredAt", schedule.lastAnsweredAt)
                })
            }

            banksJson.put(JSONObject().apply {
                put("name", bank.name)
                put("createdAt", bank.createdAt)
                put("questions", questionsJson)
                put("answers", answersJson)
                put("favorites", favoritesJson)
                put("examSessions", sessionsJson)
                put("attempts", attemptsJson)
                put("reviewSchedules", schedulesJson)
            })
        }
        return JSONObject().apply {
            put("format", BACKUP_FORMAT)
            put("version", payload.version)
            put("exportedAt", payload.exportedAt)
            put("banks", banksJson)
        }.toString(2)
    }

    fun decodeFullBackup(input: String): BackupPayload {
        val trimmed = input.trimStart('\uFEFF', ' ', '\n', '\t', '\r')
        val root = try {
            JSONObject(trimmed)
        } catch (e: Exception) {
            throw BankFormatException("Arquivo de backup JSON inválido: ${e.message}")
        }
        val format = root.optString("format")
        if (format !in SUPPORTED_BACKUP_FORMATS) {
            throw BankFormatException("Formato de backup não reconhecido (esperado $BACKUP_FORMAT)")
        }
        val banksArray = root.optJSONArray("banks")
            ?: throw BankFormatException("Backup sem lista de bancos")
        val banks = mutableListOf<BackupBankEntry>()
        for (i in 0 until banksArray.length()) {
            val bankObj = banksArray.optJSONObject(i)
                ?: throw BankFormatException("Banco ${i + 1} inválido no backup")
            val rawName = if (bankObj.isNull("name")) "" else bankObj.optString("name")
            val name = rawName.filterNot(Char::isISOControl).trim().ifEmpty { "Banco restaurado ${i + 1}" }
            val createdAt = bankObj.optLong("createdAt", System.currentTimeMillis())
            val questionsJson = bankObj.optJSONArray("questions")
                ?: throw BankFormatException("Banco '$name' sem questões")
            val questions = QuestionParser.parse(questionsJson.toString())

            val answersArray = bankObj.optJSONArray("answers") ?: JSONArray()
            val answers = mutableListOf<BackupAnswerEntry>()
            for (j in 0 until answersArray.length()) {
                val ansObj = answersArray.optJSONObject(j) ?: continue
                val ordinal = ansObj.optInt("ordinal", -1)
                val selected = ansObj.optInt("selected", -1)
                if (ordinal in questions.indices && questions[ordinal].acceptsSelection(selected)) {
                    val correct = ansObj.optBoolean("correct", questions[ordinal].isCorrect(selected))
                    answers.add(BackupAnswerEntry(ordinal, selected, correct))
                }
            }

            val favArray = bankObj.optJSONArray("favorites") ?: JSONArray()
            val favorites = mutableListOf<Int>()
            for (j in 0 until favArray.length()) {
                val ordinal = favArray.optInt(j, -1)
                if (ordinal in questions.indices) favorites.add(ordinal)
            }

            val sessionsArray = bankObj.optJSONArray("examSessions") ?: JSONArray()
            val examSessions = mutableListOf<BackupExamEntry>()
            for (j in 0 until sessionsArray.length()) {
                val sObj = sessionsArray.optJSONObject(j) ?: continue
                examSessions.add(
                    BackupExamEntry(
                        totalQuestions = sObj.optInt("totalQuestions", 0),
                        answeredCount = sObj.optInt("answeredCount", 0),
                        correctCount = sObj.optInt("correctCount", 0),
                        durationSeconds = sObj.optInt("durationSeconds", 0),
                        elapsedSeconds = sObj.optInt("elapsedSeconds", 0),
                        completedAt = sObj.optLong("completedAt", System.currentTimeMillis())
                    )
                )
            }

            val knownIds = questions.map { it.id }.toSet()
            val attemptsArray = bankObj.optJSONArray("attempts") ?: JSONArray()
            val attempts = mutableListOf<BackupAttemptEntry>()
            for (j in 0 until attemptsArray.length()) {
                val a = attemptsArray.optJSONObject(j) ?: continue
                val ordinal = a.optInt("ordinal", -1)
                if (ordinal !in questions.indices) continue
                val questionId = if (a.isNull("questionId")) questions[ordinal].id else a.optString("questionId", questions[ordinal].id)
                val selected = a.optInt("selected", -1)
                if (questionId !in knownIds || !questions[ordinal].acceptsSelection(selected)) continue
                val token = (if (a.isNull("token")) "" else a.optString("token")).takeIf { it.isNotBlank() } ?: continue
                attempts.add(BackupAttemptEntry(token, questionId, ordinal, selected,
                    a.optBoolean("correct", questions[ordinal].isCorrect(selected)),
                    a.optLong("answeredAt", 0L), a.optInt("elapsedSeconds", 0).coerceAtLeast(0),
                    a.optString("mode", "STUDY")
                ))
            }

            val schedulesArray = bankObj.optJSONArray("reviewSchedules") ?: JSONArray()
            val schedules = mutableListOf<ReviewSchedule>()
            for (j in 0 until schedulesArray.length()) {
                val s = schedulesArray.optJSONObject(j) ?: continue
                val questionId = if (s.isNull("questionId")) "" else s.optString("questionId")
                if (questionId !in knownIds) continue
                schedules.add(ReviewSchedule(questionId,
                    s.optInt("repetitions", 0), s.optInt("intervalDays", 1),
                    s.optLong("dueAt", 0), s.optLong("lastAnsweredAt", 0)))
            }

            banks.add(
                BackupBankEntry(
                    name = name,
                    createdAt = createdAt,
                    questions = questions,
                    answers = answers,
                    favorites = favorites.distinct(),
                    examSessions = examSessions,
                    attempts = attempts,
                    reviewSchedules = schedules
                )
            )
        }
        if (banks.isEmpty()) throw BankFormatException("Backup sem bancos para restaurar")
        return BackupPayload(
            version = root.optInt("version", 1),
            exportedAt = root.optLong("exportedAt", System.currentTimeMillis()),
            banks = banks
        )
    }

    fun isBackupJson(input: String): Boolean {
        val trimmed = input.trimStart('\uFEFF', ' ', '\n', '\t', '\r')
        if (!trimmed.startsWith("{")) return false
        return runCatching {
            JSONObject(trimmed).optString("format") in SUPPORTED_BACKUP_FORMATS
        }.getOrDefault(false)
    }

    fun encodeQuestionsOnly(questions: List<QuizQuestion>): String {
        val array = JSONArray()
        questions.forEach { array.put(it.toPortableJson()) }
        return array.toString(2)
    }
}

object QuizStatisticsCalculator {
    fun computeSpecialtyStats(
        questionsByBank: List<Pair<List<QuizQuestion>, Map<Int, SavedAnswer>>>
    ): List<SpecialtyStat> {
        data class Acc(var total: Int = 0, var answered: Int = 0, var correct: Int = 0, var wrong: Int = 0)
        val bySubject = linkedMapOf<String, Acc>()
        questionsByBank.forEach { (questions, answers) ->
            questions.forEachIndexed { ordinal, question ->
                if (question.annulled) return@forEachIndexed
                val subjects = question.subjects.ifEmpty { listOf("Sem tema") }
                val ans = answers[ordinal]
                subjects.distinct().forEach { subject ->
                    val acc = bySubject.getOrPut(subject) { Acc() }
                    acc.total += 1
                    if (ans != null) {
                        acc.answered += 1
                        if (ans.correct) acc.correct += 1 else if (!ans.partial) acc.wrong += 1
                    }
                }
            }
        }
        return bySubject.entries
            .map { (subject, acc) ->
                SpecialtyStat(
                    subject = subject,
                    totalCount = acc.total,
                    answeredCount = acc.answered,
                    correctCount = acc.correct,
                    wrongCount = acc.wrong
                )
            }
            .sortedWith(compareByDescending<SpecialtyStat> { it.answeredCount }.thenBy { it.subject })
    }
}

/** SQLite privado ao aplicativo; respostas, favoritos e simulados persistem após encerrar o processo. */
class QuizStore(context: Context) : SQLiteOpenHelper(context, "pocketquiz.db", null, 3) {
    // Stored outside SQLite so an unexpectedly empty catalog can be diagnosed.
    // This does not provide recovery if Android itself clears all app data.
    private val integrityPrefs = context.applicationContext.getSharedPreferences("pocketquiz_catalog_integrity", Context.MODE_PRIVATE)

    private fun rememberCatalogSize() {
        integrityPrefs.edit().putInt("last_known_bank_count", banks().size).apply()
    }

    fun catalogIntegrityWarning(): String? {
        val actual = banks().size
        val expected = integrityPrefs.getInt("last_known_bank_count", -1)
        if (expected < 0 || actual > expected) {
            // First run after upgrading older installations: establish a baseline
            // without modifying the database or any user questions.
            integrityPrefs.edit().putInt("last_known_bank_count", actual).apply()
            return null
        }
        return if (actual < expected) {
            "O catálogo local contém $actual banco(s), mas havia $expected na última contagem registrada. " +
                "O botão Voltar não exclui bancos. Não desinstale nem limpe os dados. " +
                "Verifique a instalação e um backup JSON antes de prosseguir."
        } else null
    }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE banks(id INTEGER PRIMARY KEY, name TEXT NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE questions(bank_id INTEGER NOT NULL, ordinal INTEGER NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(bank_id, ordinal), FOREIGN KEY(bank_id) REFERENCES banks(id))")
        db.execSQL("CREATE TABLE answers(bank_id INTEGER NOT NULL, ordinal INTEGER NOT NULL, selected INTEGER NOT NULL, correct INTEGER NOT NULL, PRIMARY KEY(bank_id, ordinal))")
        createVersion2Tables(db)
        createVersion3Tables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Additive migrations only. Never DROP or delete a user's question banks.
        if (oldVersion < 2) createVersion2Tables(db)
        if (oldVersion < 3) createVersion3Tables(db)
    }

    private fun createVersion2Tables(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS favorites(bank_id INTEGER NOT NULL, ordinal INTEGER NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY(bank_id, ordinal))")
        db.execSQL("CREATE TABLE IF NOT EXISTS exam_sessions(id INTEGER PRIMARY KEY, bank_id INTEGER NOT NULL, bank_name TEXT NOT NULL, total_questions INTEGER NOT NULL, answered_count INTEGER NOT NULL, correct_count INTEGER NOT NULL, duration_seconds INTEGER NOT NULL, elapsed_seconds INTEGER NOT NULL, completed_at INTEGER NOT NULL)")
    }

    private fun createVersion3Tables(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS answer_attempts(
            token TEXT PRIMARY KEY,
            bank_id INTEGER NOT NULL,
            question_id TEXT NOT NULL,
            ordinal INTEGER NOT NULL,
            selected INTEGER NOT NULL,
            correct INTEGER NOT NULL,
            answered_at INTEGER NOT NULL,
            elapsed_seconds INTEGER NOT NULL DEFAULT 0,
            mode TEXT NOT NULL DEFAULT 'STUDY'
        )""")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_attempts_bank_date ON answer_attempts(bank_id, answered_at)")
        db.execSQL("""CREATE TABLE IF NOT EXISTS review_schedules(
            bank_id INTEGER NOT NULL,
            question_id TEXT NOT NULL,
            repetitions INTEGER NOT NULL,
            interval_days INTEGER NOT NULL,
            due_at INTEGER NOT NULL,
            last_answered_at INTEGER NOT NULL,
            PRIMARY KEY(bank_id, question_id)
        )""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS bank_events(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            bank_id INTEGER NOT NULL,
            event_type TEXT NOT NULL,
            recorded_at INTEGER NOT NULL
        )""")
    }

    private fun recordBankEvent(db: SQLiteDatabase, bankId: Long, eventType: String) {
        db.insertOrThrow("bank_events", null, ContentValues().apply {
            put("bank_id", bankId)
            put("event_type", eventType)
            put("recorded_at", System.currentTimeMillis())
        })
    }

    fun importBank(name: String, questions: List<QuizQuestion>): Long {
        val cleanName = name.filterNot(Char::isISOControl).trim().ifEmpty { "Banco importado" }.take(200)
        val db = writableDatabase
        db.beginTransaction()
        val id = try {
            val values = ContentValues().apply {
                put("name", cleanName)
                put("created_at", System.currentTimeMillis())
            }
            val id = db.insertOrThrow("banks", null, values)
            questions.forEachIndexed { index, question ->
                val row = ContentValues().apply {
                    put("bank_id", id)
                    put("ordinal", index)
                    put("payload", question.toJson().toString())
                }
                db.insertOrThrow("questions", null, row)
            }
            recordBankEvent(db, id, "IMPORT")
            db.setTransactionSuccessful()
            id
        } finally { db.endTransaction() }
        rememberCatalogSize()
        return id
    }

    fun banks(): List<QuestionBank> {
        val result = mutableListOf<QuestionBank>()
        readableDatabase.rawQuery(
            "SELECT b.id, b.name, COUNT(q.ordinal) FROM banks b LEFT JOIN questions q ON q.bank_id=b.id GROUP BY b.id ORDER BY b.id DESC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) result.add(QuestionBank(cursor.getLong(0), cursor.getString(1), cursor.getInt(2)))
        }
        return result
    }

    fun bankProgressSummaries(): Map<Long, BankProgressSummary> {
        val map = mutableMapOf<Long, BankProgressSummary>()
        val answerCounts = mutableMapOf<Long, Triple<Int, Int, Int>>()
        readableDatabase.rawQuery(
            "SELECT bank_id, COUNT(*), SUM(CASE WHEN correct=1 THEN 1 ELSE 0 END), SUM(CASE WHEN selected=${EssayGrade.PARTIAL.code} THEN 1 ELSE 0 END) FROM answers GROUP BY bank_id",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val bankId = cursor.getLong(0)
                val total = cursor.getInt(1)
                val correct = cursor.getInt(2)
                answerCounts[bankId] = Triple(total, correct, cursor.getInt(3))
            }
        }
        val favCounts = mutableMapOf<Long, Int>()
        readableDatabase.rawQuery(
            "SELECT bank_id, COUNT(*) FROM favorites GROUP BY bank_id",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                favCounts[cursor.getLong(0)] = cursor.getInt(1)
            }
        }
        (answerCounts.keys + favCounts.keys).forEach { bankId ->
            val (answered, correct, partial) = answerCounts[bankId] ?: Triple(0, 0, 0)
            map[bankId] = BankProgressSummary(
                bankId = bankId,
                answeredCount = answered,
                correctCount = correct,
                wrongCount = (answered - correct - partial).coerceAtLeast(0),
                favoriteCount = favCounts[bankId] ?: 0
            )
        }
        return map
    }

    fun questions(bankId: Long): List<QuizQuestion> {
        val result = mutableListOf<QuizQuestion>()
        readableDatabase.rawQuery(
            "SELECT payload FROM questions WHERE bank_id=? ORDER BY ordinal",
            arrayOf(bankId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(QuizQuestion.fromStoredJson(JSONObject(cursor.getString(0))))
            }
        }
        return result
    }

    fun answers(bankId: Long): Map<Int, SavedAnswer> {
        val result = mutableMapOf<Int, SavedAnswer>()
        readableDatabase.rawQuery(
            "SELECT ordinal, selected, correct FROM answers WHERE bank_id=?", arrayOf(bankId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) result[cursor.getInt(0)] =
                SavedAnswer(cursor.getInt(1), cursor.getInt(2) == 1)
        }
        return result
    }

    /** Latest completed answer by time; legacy saved answers may have no attempts. */
    fun lastAnsweredOrdinal(bankId: Long): Int? =
        readableDatabase.rawQuery(
            "SELECT ordinal FROM answer_attempts WHERE bank_id=? " +
                "ORDER BY answered_at DESC, rowid DESC LIMIT 1",
            arrayOf(bankId.toString())
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else null }

    fun record(
        bankId: Long, ordinal: Int, selected: Int, correct: Boolean,
        elapsedSeconds: Int = 0, mode: String = "STUDY",
        answeredAt: Long = System.currentTimeMillis(),
    ) {
        val question = readableDatabase.rawQuery(
            "SELECT payload FROM questions WHERE bank_id=? AND ordinal=?",
            arrayOf(bankId.toString(), ordinal.toString())
        ).use { cursor ->
            if (!cursor.moveToFirst()) throw IllegalArgumentException("Questão não encontrada; resposta não registrada")
            QuizQuestion.fromStoredJson(JSONObject(cursor.getString(0)))
        }
        require(!question.annulled) { "Questão anulada não pode ser respondida" }
        require(question.acceptsSelection(selected)) { "Alternativa inválida" }
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("answers", null, ContentValues().apply {
                put("bank_id", bankId); put("ordinal", ordinal)
                put("selected", selected); put("correct", if (correct) 1 else 0)
            }, SQLiteDatabase.CONFLICT_REPLACE)
            insertAttempt(db, AnswerAttempt(
                token = UUID.randomUUID().toString(), bankId = bankId,
                questionId = question.id, ordinal = ordinal,
                selected = selected, correct = correct, answeredAt = answeredAt,
                elapsedSeconds = elapsedSeconds.coerceAtLeast(0), mode = mode
            ))
            val previous = db.rawQuery(
                "SELECT repetitions, interval_days, due_at, last_answered_at FROM review_schedules WHERE bank_id=? AND question_id=?",
                arrayOf(bankId.toString(), question.id)
            ).use { cursor ->
                if (cursor.moveToFirst()) ReviewSchedule(
                    question.id, cursor.getInt(0), cursor.getInt(1), cursor.getLong(2), cursor.getLong(3)
                ) else null
            }
            val next = SpacedRepetition.next(previous, correct, answeredAt, question.id)
            insertReviewSchedule(db, bankId, next)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    private fun insertAttempt(db: SQLiteDatabase, attempt: AnswerAttempt) {
        db.insertWithOnConflict("answer_attempts", null, ContentValues().apply {
            put("token", attempt.token); put("bank_id", attempt.bankId)
            put("question_id", attempt.questionId); put("ordinal", attempt.ordinal)
            put("selected", attempt.selected); put("correct", if (attempt.correct) 1 else 0)
            put("answered_at", attempt.answeredAt)
            put("elapsed_seconds", attempt.elapsedSeconds)
            put("mode", attempt.mode)
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    private fun insertReviewSchedule(db: SQLiteDatabase, bankId: Long, schedule: ReviewSchedule) {
        db.insertWithOnConflict("review_schedules", null, ContentValues().apply {
            put("bank_id", bankId); put("question_id", schedule.questionId)
            put("repetitions", schedule.repetitions)
            put("interval_days", schedule.intervalDays)
            put("due_at", schedule.dueAt)
            put("last_answered_at", schedule.lastAnsweredAt)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun attempts(bankId: Long? = null): List<AnswerAttempt> {
        val result = mutableListOf<AnswerAttempt>()
        val where = if (bankId != null) " WHERE bank_id=?" else ""
        readableDatabase.rawQuery(
            "SELECT token, bank_id, question_id, ordinal, selected, correct, answered_at, elapsed_seconds, mode " +
                "FROM answer_attempts$where ORDER BY answered_at DESC, rowid DESC",
            if (bankId != null) arrayOf(bankId.toString()) else null
        ).use { cursor ->
            while (cursor.moveToNext()) result.add(AnswerAttempt(
                token = cursor.getString(0), bankId = cursor.getLong(1),
                questionId = cursor.getString(2), ordinal = cursor.getInt(3),
                selected = cursor.getInt(4), correct = cursor.getInt(5) == 1,
                answeredAt = cursor.getLong(6), elapsedSeconds = cursor.getInt(7),
                mode = cursor.getString(8)
            ))
        }
        return result
    }

    fun reviewSchedules(bankId: Long): List<ReviewSchedule> {
        val result = mutableListOf<ReviewSchedule>()
        readableDatabase.rawQuery(
            "SELECT question_id, repetitions, interval_days, due_at, last_answered_at " +
                "FROM review_schedules WHERE bank_id=? ORDER BY due_at",
            arrayOf(bankId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) result.add(ReviewSchedule(
                cursor.getString(0), cursor.getInt(1), cursor.getInt(2),
                cursor.getLong(3), cursor.getLong(4)
            ))
        }
        return result
    }

    fun dueReviewOrdinals(bankId: Long, now: Long = System.currentTimeMillis()): Set<Int> {
        val dueIds = reviewSchedules(bankId).filter { it.dueAt <= now }.map { it.questionId }.toSet()
        return questions(bankId).mapIndexedNotNull { ordinal, question ->
            ordinal.takeIf { question.id in dueIds }
        }.toSet()
    }

    fun favorites(bankId: Long): Set<Int> {
        val result = linkedSetOf<Int>()
        readableDatabase.rawQuery(
            "SELECT ordinal FROM favorites WHERE bank_id=? ORDER BY ordinal",
            arrayOf(bankId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) result.add(cursor.getInt(0))
        }
        return result
    }

    fun setFavorite(bankId: Long, ordinal: Int, favorite: Boolean) {
        if (favorite) {
            val row = ContentValues().apply {
                put("bank_id", bankId)
                put("ordinal", ordinal)
                put("created_at", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict("favorites", null, row, SQLiteDatabase.CONFLICT_REPLACE)
        } else {
            writableDatabase.delete("favorites", "bank_id=? AND ordinal=?", arrayOf(bankId.toString(), ordinal.toString()))
        }
    }

    fun toggleFavorite(bankId: Long, ordinal: Int): Boolean {
        val current = readableDatabase.rawQuery(
            "SELECT 1 FROM favorites WHERE bank_id=? AND ordinal=?",
            arrayOf(bankId.toString(), ordinal.toString())
        ).use { it.moveToFirst() }
        val next = !current
        setFavorite(bankId, ordinal, next)
        return next
    }

    fun allFavorites(): List<FavoriteQuestionItem> {
        val bankNames = banks().associate { it.id to it.name }
        val result = mutableListOf<FavoriteQuestionItem>()
        readableDatabase.rawQuery(
            """
            SELECT f.bank_id, f.ordinal, q.payload, a.selected, a.correct
            FROM favorites f
            JOIN questions q ON q.bank_id = f.bank_id AND q.ordinal = f.ordinal
            LEFT JOIN answers a ON a.bank_id = f.bank_id AND a.ordinal = f.ordinal
            ORDER BY f.created_at DESC, f.ordinal ASC
            """.trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val bankId = cursor.getLong(0)
                val ordinal = cursor.getInt(1)
                val question = QuizQuestion.fromStoredJson(JSONObject(cursor.getString(2)))
                val answer = if (!cursor.isNull(3)) {
                    SavedAnswer(cursor.getInt(3), cursor.getInt(4) == 1)
                } else null
                result.add(
                    FavoriteQuestionItem(
                        bankId = bankId,
                        bankName = bankNames[bankId] ?: "Banco",
                        ordinal = ordinal,
                        question = question,
                        answer = answer
                    )
                )
            }
        }
        return result
    }

    fun recordExamSession(
        bankId: Long,
        bankName: String,
        totalQuestions: Int,
        answeredCount: Int,
        correctCount: Int,
        durationSeconds: Int,
        elapsedSeconds: Int,
    ): Long {
        val row = ContentValues().apply {
            put("bank_id", bankId)
            put("bank_name", bankName.take(200))
            put("total_questions", totalQuestions)
            put("answered_count", answeredCount)
            put("correct_count", correctCount)
            put("duration_seconds", durationSeconds)
            put("elapsed_seconds", elapsedSeconds)
            put("completed_at", System.currentTimeMillis())
        }
        return writableDatabase.insertOrThrow("exam_sessions", null, row)
    }

    fun examSessions(bankId: Long? = null): List<ExamSessionRecord> {
        val result = mutableListOf<ExamSessionRecord>()
        val sql = if (bankId != null) {
            "SELECT id, bank_id, bank_name, total_questions, answered_count, correct_count, duration_seconds, elapsed_seconds, completed_at FROM exam_sessions WHERE bank_id=? ORDER BY completed_at DESC LIMIT 50"
        } else {
            "SELECT id, bank_id, bank_name, total_questions, answered_count, correct_count, duration_seconds, elapsed_seconds, completed_at FROM exam_sessions ORDER BY completed_at DESC LIMIT 50"
        }
        val args = if (bankId != null) arrayOf(bankId.toString()) else null
        readableDatabase.rawQuery(sql, args).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    ExamSessionRecord(
                        id = cursor.getLong(0),
                        bankId = cursor.getLong(1),
                        bankName = cursor.getString(2),
                        totalQuestions = cursor.getInt(3),
                        answeredCount = cursor.getInt(4),
                        correctCount = cursor.getInt(5),
                        durationSeconds = cursor.getInt(6),
                        elapsedSeconds = cursor.getInt(7),
                        completedAt = cursor.getLong(8)
                    )
                )
            }
        }
        return result
    }

    fun specialtyStats(bankId: Long? = null): List<SpecialtyStat> {
        val targetBanks = if (bankId != null) listOf(bankId) else banks().map { it.id }
        val data = targetBanks.map { id -> questions(id) to answers(id) }
        return QuizStatisticsCalculator.computeSpecialtyStats(data)
    }

    fun renameBank(id: Long, newName: String) {
        val cleanName = newName.filterNot(Char::isISOControl).trim().take(200)
        require(cleanName.isNotEmpty()) { "O título do banco não pode ficar vazio" }
        val db = writableDatabase
        db.beginTransaction()
        try {
            val bankValues = ContentValues().apply {
                put("name", cleanName)
            }
            val updated = db.update("banks", bankValues, "id=?", arrayOf(id.toString()))
            require(updated > 0) { "Banco não encontrado" }
            val examValues = ContentValues().apply {
                put("bank_name", cleanName)
            }
            db.update("exam_sessions", examValues, "bank_id=?", arrayOf(id.toString()))
            recordBankEvent(db, id, "RENAME")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun removeBank(id: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            // Only reachable from an explicitly confirmed delete action in the UI.
            val exists = db.rawQuery(
                "SELECT 1 FROM banks WHERE id=? LIMIT 1", arrayOf(id.toString())
            ).use { it.moveToFirst() }
            if (!exists) throw IllegalArgumentException("Banco não encontrado; exclusão cancelada")
            recordBankEvent(db, id, "USER_CONFIRMED_DELETE")
            // Delete dependent rows first in case foreign-key enforcement is enabled.
            db.delete("exam_sessions", "bank_id=?", arrayOf(id.toString()))
            db.delete("favorites", "bank_id=?", arrayOf(id.toString()))
            db.delete("answers", "bank_id=?", arrayOf(id.toString()))
            db.delete("answer_attempts", "bank_id=?", arrayOf(id.toString()))
            db.delete("review_schedules", "bank_id=?", arrayOf(id.toString()))
            db.delete("questions", "bank_id=?", arrayOf(id.toString()))
            db.delete("banks", "id=?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        rememberCatalogSize()
    }

    fun exportFullBackupJson(): String {
        val bankRows = mutableListOf<Pair<QuestionBank, Long>>()
        readableDatabase.rawQuery(
            "SELECT b.id, b.name, COUNT(q.ordinal), b.created_at FROM banks b LEFT JOIN questions q ON q.bank_id=b.id GROUP BY b.id ORDER BY b.id ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                bankRows.add(QuestionBank(cursor.getLong(0), cursor.getString(1), cursor.getInt(2)) to cursor.getLong(3))
            }
        }
        val bankEntries = bankRows.map { (bank, createdAt) ->
            val questionsList = questions(bank.id)
            val ansList = answers(bank.id).entries.map { (ord, ans) ->
                BackupAnswerEntry(ord, ans.selected, ans.correct)
            }
            val favList = favorites(bank.id).toList()
            val sessions = examSessions(bank.id).map { s ->
                BackupExamEntry(
                    totalQuestions = s.totalQuestions,
                    answeredCount = s.answeredCount,
                    correctCount = s.correctCount,
                    durationSeconds = s.durationSeconds,
                    elapsedSeconds = s.elapsedSeconds,
                    completedAt = s.completedAt
                )
            }
            BackupBankEntry(
                name = bank.name,
                createdAt = createdAt,
                questions = questionsList,
                answers = ansList,
                favorites = favList,
                examSessions = sessions,
                attempts = attempts(bank.id).map { a -> BackupAttemptEntry(
                    a.token, a.questionId, a.ordinal, a.selected, a.correct, a.answeredAt, a.elapsedSeconds, a.mode
                ) },
                reviewSchedules = reviewSchedules(bank.id)
            )
        }
        return BackupCodec.encodeFullBackup(
            BackupPayload(
                version = 2,
                exportedAt = System.currentTimeMillis(),
                banks = bankEntries
            )
        )
    }

    fun exportSingleBankJson(bankId: Long, includeProgress: Boolean): String {
        if (!includeProgress) {
            return BackupCodec.encodeQuestionsOnly(questions(bankId))
        }
        val bank = banks().firstOrNull { it.id == bankId }
            ?: throw IllegalArgumentException("Banco não encontrado")
        val createdAt = readableDatabase.rawQuery(
            "SELECT created_at FROM banks WHERE id=?",
            arrayOf(bankId.toString())
        ).use { if (it.moveToFirst()) it.getLong(0) else System.currentTimeMillis() }
        val entry = BackupBankEntry(
            name = bank.name,
            createdAt = createdAt,
            questions = questions(bankId),
            answers = answers(bankId).entries.map { (ord, ans) -> BackupAnswerEntry(ord, ans.selected, ans.correct) },
            favorites = favorites(bankId).toList(),
            examSessions = examSessions(bankId).map { s ->
                BackupExamEntry(
                    totalQuestions = s.totalQuestions,
                    answeredCount = s.answeredCount,
                    correctCount = s.correctCount,
                    durationSeconds = s.durationSeconds,
                    elapsedSeconds = s.elapsedSeconds,
                    completedAt = s.completedAt
                )
            },
            attempts = attempts(bankId).map { a -> BackupAttemptEntry(
                a.token, a.questionId, a.ordinal, a.selected, a.correct, a.answeredAt, a.elapsedSeconds, a.mode
            ) },
            reviewSchedules = reviewSchedules(bankId)
        )
        return BackupCodec.encodeFullBackup(
            BackupPayload(version = 2, exportedAt = System.currentTimeMillis(), banks = listOf(entry))
        )
    }

    /**
     * Restores old and new backup versions. Exact same-name, same-question-content banks
     * may be merged non-destructively, including reordered questions. Never delete
     * existing banks or overwrite a more recent local answer.
     */
    fun restoreFullBackupJson(input: String, mergeExisting: Boolean = true): BackupRestoreResult {
        val payload = BackupCodec.decodeFullBackup(input)
        val existingBanks = banks()
        val existingQuestions = if (mergeExisting) existingBanks.associate { it.id to questions(it.id) } else emptyMap()
        val db = writableDatabase
        var totalQuestions = 0
        var totalAnswers = 0
        var totalFavorites = 0
        var totalSessions = 0
        var mergedBanks = 0
        var totalAttempts = 0

        // Content fingerprint independent of order, answer-key changes, and source-specific IDs.
        fun signature(items: List<QuizQuestion>): List<String> =
            items.map { QuestionIdentity.forContent(it.title, it.options) }.sorted()

        db.beginTransaction()
        try {
            payload.banks.forEach { bank ->
                val sourceSignature = signature(bank.questions)
                val existing = if (mergeExisting) existingBanks.firstOrNull { existingBank ->
                    existingBank.name.equals(bank.name, ignoreCase = true) &&
                        signature(existingQuestions[existingBank.id].orEmpty()) == sourceSignature
                } else null
                val targetId: Long
                val targetQuestions: List<QuizQuestion>
                if (existing != null) {
                    targetId = existing.id
                    targetQuestions = existingQuestions[existing.id].orEmpty()
                    mergedBanks++
                    recordBankEvent(db, targetId, "BACKUP_PROGRESS_MERGED")
                } else {
                    targetId = db.insertOrThrow("banks", null, ContentValues().apply {
                        put("name", bank.name.take(200))
                        put("created_at", bank.createdAt)
                    })
                    targetQuestions = bank.questions
                    bank.questions.forEachIndexed { index, q ->
                        db.insertOrThrow("questions", null, ContentValues().apply {
                            put("bank_id", targetId)
                            put("ordinal", index)
                            put("payload", q.toJson().toString())
                        })
                        totalQuestions++
                    }
                    recordBankEvent(db, targetId, "RESTORE_IMPORT")
                }

                // Match duplicate content by occurrence, not only by ID, so reorder is safe.
                val byFingerprint = targetQuestions.withIndex().groupBy {
                    QuestionIdentity.forContent(it.value.title, it.value.options)
                }
                val used = mutableMapOf<String, Int>()
                val targetOrdinal = bank.questions.map { sourceQuestion ->
                    val key = QuestionIdentity.forContent(sourceQuestion.title, sourceQuestion.options)
                    val position = used.getOrDefault(key, 0)
                    used[key] = position + 1
                    byFingerprint[key]?.getOrNull(position)?.index ?: -1
                }
                val oldAnswers = if (existing != null) answers(targetId) else emptyMap()
                val oldAttemptTimes = if (existing != null) attempts(targetId)
                    .groupBy { it.ordinal }.mapValues { (_, values) -> values.maxOf { it.answeredAt } } else emptyMap()
                val newAttemptTimes = bank.attempts.groupBy { targetOrdinal.getOrNull(it.ordinal) ?: -1 }
                    .mapValues { (_, values) -> values.maxOf { it.answeredAt } }

                bank.answers.forEach { answer ->
                    val ordinal = targetOrdinal.getOrNull(answer.ordinal) ?: -1
                    if (ordinal !in targetQuestions.indices) return@forEach
                    val lastLocal = oldAttemptTimes[ordinal] ?: Long.MAX_VALUE
                    val incomingLast = newAttemptTimes[ordinal] ?: Long.MIN_VALUE
                    if (existing != null && ordinal in oldAnswers && incomingLast <= lastLocal) return@forEach
                    val corrected = targetQuestions[ordinal].isCorrect(answer.selected)
                    db.insertWithOnConflict("answers", null, ContentValues().apply {
                        put("bank_id", targetId); put("ordinal", ordinal)
                        put("selected", answer.selected); put("correct", if (corrected) 1 else 0)
                    }, SQLiteDatabase.CONFLICT_REPLACE)
                    totalAnswers++
                }

                bank.favorites.forEach { originalOrdinal ->
                    val ordinal = targetOrdinal.getOrNull(originalOrdinal) ?: -1
                    if (ordinal !in targetQuestions.indices) return@forEach
                    val result = db.insertWithOnConflict("favorites", null, ContentValues().apply {
                        put("bank_id", targetId); put("ordinal", ordinal)
                        put("created_at", System.currentTimeMillis())
                    }, SQLiteDatabase.CONFLICT_IGNORE)
                    if (result != -1L) totalFavorites++
                }

                bank.attempts.forEach { attempt ->
                    val ordinal = targetOrdinal.getOrNull(attempt.ordinal) ?: -1
                    if (ordinal !in targetQuestions.indices) return@forEach
                    val targetQuestion = targetQuestions[ordinal]
                    if (!targetQuestion.acceptsSelection(attempt.selected)) return@forEach
                    val before = db.rawQuery(
                        "SELECT 1 FROM answer_attempts WHERE token=? LIMIT 1",
                        arrayOf(attempt.token)
                    ).use { it.moveToFirst() }
                    if (!before) {
                        insertAttempt(db, AnswerAttempt(
                            attempt.token, targetId, targetQuestion.id, ordinal,
                            attempt.selected, targetQuestion.isCorrect(attempt.selected),
                            attempt.answeredAt, attempt.elapsedSeconds.coerceAtLeast(0), attempt.mode
                        ))
                        totalAttempts++
                    }
                }

                val targetIds = targetQuestions.map { it.id }.toSet()
                val currentSchedules = if (existing != null) reviewSchedules(targetId)
                    .associateBy { it.questionId } else emptyMap()
                bank.reviewSchedules.forEach { schedule ->
                    val sourceIdx = bank.questions.indexOfFirst { it.id == schedule.questionId }
                    val ordinal = targetOrdinal.getOrNull(sourceIdx) ?: -1
                    val targetQuestionId = targetQuestions.getOrNull(ordinal)?.id ?: return@forEach
                    if (targetQuestionId !in targetIds) return@forEach
                    val previous = currentSchedules[targetQuestionId]
                    if (previous == null || schedule.lastAnsweredAt > previous.lastAnsweredAt) {
                        insertReviewSchedule(db, targetId, schedule.copy(questionId = targetQuestionId))
                    }
                }

                val seenSessions = if (existing != null) examSessions(targetId).map {
                    listOf(it.completedAt, it.totalQuestions, it.answeredCount,
                        it.correctCount, it.elapsedSeconds)
                }.toMutableSet() else mutableSetOf()
                bank.examSessions.forEach { session ->
                    val key = listOf(session.completedAt, session.totalQuestions,
                        session.answeredCount, session.correctCount, session.elapsedSeconds)
                    if (!seenSessions.add(key)) return@forEach
                    db.insertOrThrow("exam_sessions", null, ContentValues().apply {
                        put("bank_id", targetId)
                        put("bank_name", if (existing != null) existing.name else bank.name.take(200))
                        put("total_questions", session.totalQuestions)
                        put("answered_count", session.answeredCount)
                        put("correct_count", session.correctCount)
                        put("duration_seconds", session.durationSeconds)
                        put("elapsed_seconds", session.elapsedSeconds)
                        put("completed_at", session.completedAt)
                    })
                    totalSessions++
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        rememberCatalogSize()
        return BackupRestoreResult(
            banksImported = payload.banks.size - mergedBanks,
            questionsImported = totalQuestions,
            answersRestored = totalAnswers,
            favoritesRestored = totalFavorites,
            examSessionsRestored = totalSessions,
            banksMerged = mergedBanks,
            attemptsRestored = totalAttempts
        )
    }
}

/**
 * Banco de questões de exemplo empacotado nos assets do aplicativo.
 *
 * Nota para outros desenvolvedores: este aplicativo inclui o arquivo de exemplo
 * `HRPP-2024_e074d6e6.json` (armazenado em `public/assets/aistudio/` e mapeado para
 * `assets` via `sourceSets` em `app/build.gradle.kts`) para que o usuário tenha um
 * banco pronto para testar logo ao abrir o aplicativo pela primeira vez.
 *
 * A importação automática ocorre apenas uma única vez na primeira execução (controlada
 * por `SharedPreferences` em [QuizViewModel]), de modo que o usuário possa excluir o
 * banco de exemplo normalmente sem que ele seja recriado ao reiniciar o app.
 */
object SampleBankAssets {
    const val DEFAULT_SAMPLE_ASSET = "HRPP-2024_e074d6e6.json"
    const val DEFAULT_SAMPLE_BANK_NAME = "HRPP 2024 (Exemplo)"

    fun readDefaultSampleJson(context: Context): String? =
        runCatching {
            context.assets.open(DEFAULT_SAMPLE_ASSET).bufferedReader(Charsets.UTF_8).use {
                it.readText()
            }
        }.getOrNull()
}
