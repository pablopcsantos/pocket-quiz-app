package br.com.pocketquiz

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class BankV2Test {
    private fun item(n: Int, key: Char): JSONObject {
        val choices = JSONArray()
        for (letter in "EDCBA") {
            choices.put(JSONObject().put("letra", letter.toString())
                .put("texto", "Texto $letter").put("correta", key == letter))
        }
        return JSONObject().put("numero", n).put("id", "sample-q$n")
            .put("tipo", "objetiva").put("enunciado", "Pergunta $n")
            .put("anulada", key == '-').put("alternativas", choices)
            .put("grande_area", "area").put("tema_principal", "tema")
            .put("temas_secundarios", JSONArray("""["tema","subtema"]"""))
            .put("etiquetas", JSONArray("""["grupo"]"""))
            .put("comentario", if (key == '-') "Anulação defendida" else "")
    }

    private fun bank(items: List<JSONObject>) = JSONObject().put("versao", 2)
        .put("contextos", JSONArray()).put("questoes", JSONArray(items))

    @Test fun importsHundredQuestionsAndPreservesStudyData() {
        val keys = "BAEDBBCBACEBC-CABECB-DECEBBDDBDEBACAABECD-B--C--B-CEEBD-DADBCBAECEDCBACEDEEADEBCDCECBCEBCADBAADBEBDC"
        val questions = QuestionParser.parse(bank(keys.mapIndexed { i, c -> item(i + 1, c) }).toString())
        assertEquals(100, questions.size)
        assertEquals(9, questions.count { it.annulled })
        questions.forEachIndexed { i, q ->
            assertEquals(i + 1, q.number)
            assertEquals(listOf("area", "tema", "subtema", "grupo"), q.subjects)
            assertEquals("ABCDE".map { "Texto $it" }, q.options)
            if (keys[i] == '-') {
                assertTrue(q.annulled)
                assertEquals(-1, q.answer)
                assertFalse(q.acceptsSelection(0))
                assertEquals("Anulação defendida", q.explanation)
            } else assertTrue(q.isCorrect(keys[i] - 'A'))
            assertEquals(q, QuizQuestion.fromStoredJson(q.toJson()))
        }
        assertEquals(questions, QuestionParser.parse(BackupCodec.encodeQuestionsOnly(questions)))
    }

    @Test fun contextAndCommentFiguresStaySeparate() {
        val q = item(1, 'B').put("contexto_ref", "ctx")
            .put("comentario", "[Imagem 1 do comentário]")
            .put("imagens_comentario", JSONArray("""["data:image/png;base64,Yg=="]"""))
        val root = bank(listOf(q))
        assertThrows(BankFormatException::class.java) { QuestionParser.parse(root.toString()) }
        root.getJSONArray("contextos").put(JSONObject("""{"id":"ctx","texto":"Caso","imagens":["data:image/png;base64,YQ=="]}"""))
        val parsed = QuestionParser.parse(root.toString()).single()
        assertEquals("Caso\n\nPergunta 1", parsed.title)
        assertEquals("data:image/png;base64,YQ==", parsed.images.single())
        assertEquals("data:image/png;base64,Yg==", parsed.commentImages.single())
    }

    @Test fun rejectsAmbiguousOrMissingAnswersAndRepeatedLetters() {
        val q = item(1, 'A')
        val a = q.getJSONArray("alternativas").getJSONObject(0)
        for (bad in listOf(item(1, 'X'), q.apply { a.put("correta", true) })) {
            assertThrows(BankFormatException::class.java) { QuestionParser.parse(bank(listOf(bad)).toString()) }
        }
        a.put("correta", false).put("letra", "B")
        assertThrows(BankFormatException::class.java) { QuestionParser.parse(bank(listOf(q)).toString()) }
    }
}
