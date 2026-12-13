package br.com.pocketquiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ImportFormatTest {
    @Test fun writtenQuestionKeepsItsKeyAndThreeGrades() {
        val key = "Item 1: resposta.\nItem 2: justificativa."
        val json = org.json.JSONObject().put("tipo", "discursiva").put("pergunta", "Justifique.").put("gabarito", key)
        val q = QuestionParser.parse("[$json]").single()
        assertEquals(key, q.essayKey)
        assertTrue(q.options.isEmpty())
        assertEquals(q, QuizQuestion.fromStoredJson(q.toJson()))
        assertEquals(q, QuestionParser.parse("[${q.toPortableJson()}]").single())
        EssayGrade.entries.forEach { grade ->
            assertTrue(q.acceptsSelection(grade.code))
            assertEquals(grade == EssayGrade.CORRECT, q.isCorrect(grade.code))
        }
        assertFalse(q.acceptsSelection(0))
        assertFalse(q.acceptsSelection(-1))
        json.put("gabarito", "   ")
        assertThrows(BankFormatException::class.java) { QuestionParser.parse("[$json]") }
    }
    @Test fun importedBankTitleExcludesExtensionAndSeparatesHyphens() {
        assertEquals("ses - df - 2024 - r1", ImportedBankName.fromFile("ses-df-2024-r1.json", "opaque-id"))
        assertEquals("UEPA Neurologia", ImportedBankName.fromFile("UEPA Neurologia.json"))
        assertEquals("prova 2026", ImportedBankName.fromFile(null, "document:prova 2026.json"))
        assertEquals("Banco importado", ImportedBankName.fromFile(null, null))
        assertEquals("Banco importado", ImportedBankName.fromFile(" ", ""))
        assertEquals("banco", ImportedBankName.fromFile("folder/banco.json"))
        assertEquals("abc", ImportedBankName.fromFile("abc.json\\u0000".replace("\\u0000", "\u0000")))
        assertEquals("simulado - 01", ImportedBankName.fromFile("simulado - 01.JSON"))
        assertEquals("arquivo.tar", ImportedBankName.fromFile("arquivo.tar.gz"))
    }

    @Test fun legacyHrppFormat() {
        val q = QuestionParser.parse("""[{"numero":1,"temas":["Neurologia"],"tipo":"objetiva","pergunta":"Pergunta","opcoes":["A","B","C"],"gabarito":"Opção C"}]""")
        assertEquals(1, q.size)
        assertEquals(2, q[0].answer)
        assertEquals("Neurologia", q[0].subjects.single())
    }
    @Test fun supportedVariants() {
        val q = QuestionParser.parse("""{"questions":[{"question":"Example","options":["First","Second"],"answer":2}]}""")
        assertEquals(1, q[0].answer)
    }
    @Test fun invalidAnswerRejected() {
        assertThrows(BankFormatException::class.java) {
            QuestionParser.parse("""[{"pergunta":"P","opcoes":["A","B"],"gabarito":"D"}]""")
        }
    }
    @Test fun emptyOptionDoesNotShiftAnswerKey() {
        assertThrows(BankFormatException::class.java) {
            QuestionParser.parse("""[{"pergunta":"P","opcoes":["A","","C"],"gabarito":"Opção B"}]""")
        }
    }

    @Test fun annulledQuestionAndEmptyCommentSurviveImportAndExport() {
        val q = QuestionParser.parse(
            """[{"numero":7,"pergunta":"Enunciado original","opcoes":["Alternativa A","Alternativa B","Alternativa C"],"gabarito":"ANULADA","anulada":true,"comentario":""}]"""
        ).single()
        assertTrue(q.annulled)
        assertEquals(-1, q.answer)
        assertEquals("", q.explanation)
        val exported = BackupCodec.encodeQuestionsOnly(listOf(q))
        val imported = QuestionParser.parse(exported).single()
        assertTrue(imported.annulled)
        assertEquals(-1, imported.answer)
        assertEquals("", imported.explanation)
        assertEquals(3, imported.options.size)
    }

    @Test fun optionalCommentAndSynonymousFieldNames() {
        val base = """{"pergunta":"Pergunta","opcoes":["A","B"],"gabarito":"A" """
        val absent = QuestionParser.parse("""[{"pergunta":"Pergunta","opcoes":["A","B"],"gabarito":"A"}]""").single()
        assertEquals("", absent.explanation)
        for (key in listOf("comentario", "comentarios", "explicacao", "explanation", "comment", "comments")) {
            val q = QuestionParser.parse("""[$base,"$key":"Comentário didático"}]""").single()
            assertEquals("Comentário didático", q.explanation)
        }
    }

    @Test fun oneCommentSurvivesStorageExportAndBackup() {
        val q = QuestionParser.parse(
            """[{"pergunta":"Pergunta","opcoes":["A","B"],"gabarito":"B","comentario":{"texto":"Raciocínio clínico","autor":"Professor A"}}]"""
        ).single()
        assertEquals("Professor A: Raciocínio clínico", q.explanation)
        assertEquals(q.explanation, QuizQuestion.fromStoredJson(q.toJson()).explanation)
        assertEquals(q.explanation, QuestionParser.parse(BackupCodec.encodeQuestionsOnly(listOf(q))).single().explanation)
        val backup = BackupCodec.encodeFullBackup(BackupPayload(
            1, 0, listOf(BackupBankEntry("Teste", 0, listOf(q), emptyList(), emptyList(), emptyList()))
        ))
        assertEquals(q.explanation, BackupCodec.decodeFullBackup(backup).banks.single().questions.single().explanation)
    }

    @Test fun legacyFieldsCollapseIntoOneComment() {
        val q = QuestionParser.parse(
            """[{"pergunta":"P","opcoes":["A","B"],"gabarito":"A","explicacao":"Fundamento","comentarios":[{"texto":"Nota extra","professor":"Professor B"}]}]"""
        ).single()
        assertEquals("Professor B: Nota extra\n\nFundamento", q.explanation)
    }

    @Test fun invalidCommentIsRejected() {
        assertThrows(BankFormatException::class.java) {
            QuestionParser.parse(
                """[{"pergunta":"P","opcoes":["A","B"],"gabarito":"A","comentario":{"autor":"Sem texto"}}]"""
            )
        }
    }

    @Test fun commentImagesSurviveImportStorageExportAndBackup() {
        val png = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/MqkAAAAASUVORK5CYII="
        val source = org.json.JSONObject()
            .put("numero", 3)
            .put("pergunta", "Questão com fluxograma")
            .put("opcoes", org.json.JSONArray(listOf("A", "B")))
            .put("gabarito", "Opção A")
            .put("comentario", "Observe o fluxograma:\n\n[Imagem 1 do comentário]\n\nConduta.")
            .put("imagensComentario", org.json.JSONArray(listOf(png)))
        val parsed = QuestionParser.parse("[" + source + "]").single()
        assertEquals(listOf(png), parsed.commentImages)
        assertEquals(parsed.commentImages, QuizQuestion.fromStoredJson(parsed.toJson()).commentImages)
        assertEquals(parsed.commentImages, QuestionParser.parse("[" + parsed.toPortableJson() + "]").single().commentImages)
        assertEquals(parsed.commentImages, QuestionParser.parse(BackupCodec.encodeQuestionsOnly(listOf(parsed))).single().commentImages)
        val backup = BackupCodec.encodeFullBackup(
            BackupPayload(1, 0, listOf(BackupBankEntry("Teste", 0, listOf(parsed), emptyList(), emptyList(), emptyList())))
        )
        assertEquals(parsed.commentImages, BackupCodec.decodeFullBackup(backup).banks.single().questions.single().commentImages)
    }

    @Test fun commentImageMarkersAreValidatedWithoutBreakingLegacyBanks() {
        val png = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/MqkAAAAASUVORK5CYII="
        val source = org.json.JSONObject()
            .put("pergunta", "Pergunta")
            .put("opcoes", org.json.JSONArray(listOf("A", "B")))
            .put("gabarito", "Opção A")
            .put("comentario", "[Imagem 2 do comentário]")
            .put("imagensComentario", org.json.JSONArray(listOf(png)))
        assertThrows(BankFormatException::class.java) { QuestionParser.parse("[" + source + "]") }
        source.put("comentario", "[Imagem 1 do comentário]")
        source.put("imagensComentario", org.json.JSONArray(listOf("https://example.org/image.png")))
        assertThrows(BankFormatException::class.java) { QuestionParser.parse("[" + source + "]") }
        source.remove("imagensComentario")
        source.put("comentario", "Comentário sem imagens")
        val legacy = QuestionParser.parse("[" + source + "]").single()
        assertTrue(legacy.commentImages.isEmpty())
        assertFalse(legacy.toPortableJson().has("desconsiderada"))
    }

    @Test fun userImportSampleParsesCleanly() {
        val file = listOf(
            File("samples/exemplo-ficticio.json"),
            File("../samples/exemplo-ficticio.json")
        ).firstOrNull { it.exists() }
        assertTrue("User-import sample file should exist", file != null)
        val questions = QuestionParser.parse(file!!.readText(Charsets.UTF_8))
        assertEquals(2, questions.size)
        assertTrue(questions.all { it.options.size >= 2 })
        assertTrue(questions.none { it.images.isNotEmpty() })
    }

    @Test fun bundledSampleHrppBankParsesCleanly() {
        val file = listOf(
            File("public/assets/aistudio/${SampleBankAssets.DEFAULT_SAMPLE_ASSET}"),
            File("../public/assets/aistudio/${SampleBankAssets.DEFAULT_SAMPLE_ASSET}")
        ).firstOrNull { it.exists() }
        assertTrue("Bundled sample HRPP-2024 test bank file should exist", file != null)
        val questions = QuestionParser.parse(file!!.readText(Charsets.UTF_8))
        assertEquals(50, questions.size)
        assertEquals(3, questions.count { it.images.isNotEmpty() })
        assertTrue(questions.all { it.options.size == 5 })
    }

    @Test fun backupCodecRoundTripAndValidation() {
        val q1 = QuizQuestion(
            number = 1,
            title = "Qual o tratamento inicial?",
            subjects = listOf("Cardiologia", "Clínica Médica"),
            options = listOf("Opção 1", "Opção 2", "Opção 3"),
            answer = 1,
            explanation = "Explicação clínica",
            images = emptyList()
        )
        val q2 = QuizQuestion(
            number = 2,
            title = "Diagnóstico provável?",
            subjects = listOf("Neurologia"),
            options = listOf("AVC", "Enxaqueca"),
            answer = 0,
            explanation = "",
            images = emptyList()
        )
        val payload = BackupPayload(
            version = 1,
            exportedAt = 1_700_000_000_000L,
            banks = listOf(
                BackupBankEntry(
                    name = "Simulado Teste",
                    createdAt = 1_699_000_000_000L,
                    questions = listOf(q1, q2),
                    answers = listOf(
                        BackupAnswerEntry(ordinal = 0, selected = 1, correct = true),
                        BackupAnswerEntry(ordinal = 1, selected = 1, correct = false)
                    ),
                    favorites = listOf(1, 1),
                    examSessions = listOf(
                        BackupExamEntry(
                            totalQuestions = 2,
                            answeredCount = 2,
                            correctCount = 1,
                            durationSeconds = 900,
                            elapsedSeconds = 240,
                            completedAt = 1_700_000_000_000L
                        )
                    )
                )
            )
        )
        val json = BackupCodec.encodeFullBackup(payload)
        assertTrue(BackupCodec.isBackupJson(json))
        assertFalse(BackupCodec.isBackupJson("""[{"pergunta":"P","opcoes":["A","B"],"gabarito":"A"}]"""))

        val decoded = BackupCodec.decodeFullBackup(json)
        assertEquals(1, decoded.version)
        assertEquals(1, decoded.banks.size)
        val bank = decoded.banks.single()
        assertEquals("Simulado Teste", bank.name)
        assertEquals(2, bank.questions.size)
        assertEquals(1, bank.questions[0].answer)
        assertEquals("Explicação clínica", bank.questions[0].explanation)
        assertEquals(2, bank.answers.size)
        assertEquals(listOf(1), bank.favorites)
        assertEquals(1, bank.examSessions.size)
        assertEquals(240, bank.examSessions.single().elapsedSeconds)

        assertThrows(BankFormatException::class.java) {
            BackupCodec.decodeFullBackup("""{"format":"outro","banks":[]}""")
        }
    }

    @Test fun specialtyStatsAggregatesCorrectly() {
        val questions = listOf(
            QuizQuestion(1, "Q1", listOf("Neurologia", "Pediatria"), listOf("A", "B"), 0, "", emptyList()),
            QuizQuestion(2, "Q2", listOf("Neurologia"), listOf("A", "B"), 1, "", emptyList()),
            QuizQuestion(3, "Q3", emptyList(), listOf("A", "B"), 0, "", emptyList())
        )
        val answers = mapOf(
            0 to SavedAnswer(selected = 0, correct = true),
            1 to SavedAnswer(selected = 0, correct = false)
        )
        val stats = QuizStatisticsCalculator.computeSpecialtyStats(listOf(questions to answers))
        val neuro = stats.first { it.subject == "Neurologia" }
        assertEquals(2, neuro.totalCount)
        assertEquals(2, neuro.answeredCount)
        assertEquals(1, neuro.correctCount)
        assertEquals(1, neuro.wrongCount)
        assertEquals(50, neuro.accuracyPercent)

        val ped = stats.first { it.subject == "Pediatria" }
        assertEquals(1, ped.totalCount)
        assertEquals(1, ped.answeredCount)
        assertEquals(1, ped.correctCount)
        assertEquals(100, ped.accuracyPercent)

        val semTema = stats.first { it.subject == "Sem tema" }
        assertEquals(1, semTema.totalCount)
        assertEquals(0, semTema.answeredCount)
        assertEquals(0, semTema.accuracyPercent)
    }

    @Test fun nullOptionsRejectedAndNullIdDoesNotBecomeLiteralNull() {
        assertThrows(BankFormatException::class.java) {
            QuestionParser.parse("""[{"pergunta":"P","opcoes":[null,"B"],"gabarito":"B"}]""")
        }
        val parsed = QuestionParser.parse("""[{"id":null,"pergunta":"Pergunta única","opcoes":["A","B"],"gabarito":"A"}]""").single()
        assertFalse(parsed.id == "null")
        assertTrue(parsed.id.isNotBlank())
    }

    @Test fun legacyAndroidQuizBackupFormatRemainsAccepted() {
        val legacyJson = """
            {
              "format": "android_quiz_backup_v1",
              "version": 1,
              "exportedAt": 1700000000000,
              "banks": [
                {
                  "name": "Banco Antigo",
                  "createdAt": 1699000000000,
                  "questions": [
                    {"numero":1,"temas":["Clínica"],"pergunta":"P?","opcoes":["A","B"],"gabarito":"Opção A","comentario":""}
                  ],
                  "answers": [{"ordinal":0,"selected":0,"correct":true}],
                  "favorites": [0],
                  "examSessions": []
                }
              ]
            }
        """.trimIndent()
        assertTrue(BackupCodec.isBackupJson(legacyJson))
        val decoded = BackupCodec.decodeFullBackup(legacyJson)
        assertEquals("Banco Antigo", decoded.banks.single().name)
        assertEquals(1, decoded.banks.single().answers.size)
    }
}
