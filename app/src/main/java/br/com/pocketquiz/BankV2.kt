package br.com.pocketquiz

import org.json.JSONArray
import org.json.JSONObject

/** Adapta o arquivo em memória antes das validações comuns e da gravação no SQLite. */
internal object BankV2 {
    fun normalize(root: JSONObject, questions: JSONArray) {
        val contexts = mutableMapOf<String, JSONObject>()
        val list = root.optJSONArray("contextos") ?: JSONArray()
        for (i in 0 until list.length()) {
            val context = list.optJSONObject(i) ?: throw BankFormatException("Contexto inválido")
            val id = context.text("id")
            if (id.isEmpty() || contexts.put(id, context) != null)
                throw BankFormatException("Contexto sem id ou duplicado")
        }
        val ids = mutableSetOf<String>()
        for (i in 0 until questions.length()) {
            val q = questions.optJSONObject(i) ?: throw BankFormatException("Questão ${i + 1} inválida")
            val number = q.optInt("numero", i + 1)
            fun fail(reason: String): Nothing = throw BankFormatException("Questão $number: $reason")
            val id = q.text("id")
            if (id.isNotEmpty() && !ids.add(id)) fail("id repetido")
            val prompt = q.text("enunciado")
            if (prompt.isBlank()) fail("enunciado vazio")
            val ref = q.text("contexto_ref")
            val context = if (ref.isEmpty()) null else contexts[ref] ?: fail("contexto ausente")
            val prefix = context?.let { it.text("texto").ifEmpty { it.text("enunciado") } }.orEmpty()
            val images = JSONArray()
            for (source in listOfNotNull(context, q)) {
                if (source.isNull("imagens")) continue
                val parts = source.optJSONArray("imagens") ?: fail("imagens deve ser uma lista")
                for (j in 0 until parts.length()) images.put(parts.opt(j))
            }
            if (context != null && prefix.isEmpty() && (context.optJSONArray("imagens")?.length() ?: 0) == 0)
                fail("contexto vazio")
            q.put("pergunta", listOf(prefix, prompt).filter { it.isNotEmpty() }.joinToString("\n\n"))
            q.put("imagens", images)
            if (q.has("imagens_comentario")) q.put("imagensComentario", q.get("imagens_comentario"))
            val subjects = linkedSetOf(q.text("grande_area"), q.text("tema_principal"))
            for (field in listOf("temas_secundarios", "etiquetas")) {
                val items = q.optJSONArray(field) ?: continue
                for (j in 0 until items.length()) if (!items.isNull(j)) subjects.add(items.optString(j).trim())
            }
            subjects.remove("")
            q.put("temas", JSONArray(subjects))
            val comment = q.text("comentario")
            val author = q.text("comentario_autor").takeIf { comment.isNotEmpty() && it.isNotEmpty() }
            q.put("comentario", listOfNotNull(q.text("comentario_aviso"), comment, author)
                .filter { it.isNotBlank() }.joinToString("\n\n"))

            if (q.text("tipo").equals("discursiva", true)) continue
            if (q.has("anulada") && q.opt("anulada") !is Boolean) fail("anulada deve ser booleana")
            val choices = q.optJSONArray("alternativas") ?: fail("alternativas ausentes")
            if (choices.length() !in 2..10) fail("esperadas 2 a 10 alternativas")
            val texts = MutableList(choices.length()) { "" }
            val correct = mutableListOf<Int>()
            for (j in texts.indices) {
                val choice = choices.optJSONObject(j) ?: fail("alternativa inválida")
                val letter = choice.text("letra").uppercase().singleOrNull() ?: fail("letra inválida")
                val index = letter - 'A'
                if (index !in texts.indices || texts[index].isNotEmpty()) fail("letra ausente ou repetida")
                texts[index] = choice.text("texto").ifEmpty { fail("alternativa $letter vazia") }
                val marked = choice.opt("correta") as? Boolean ?: fail("correta deve ser booleana")
                if (marked) correct.add(index)
            }
            q.put("opcoes", JSONArray(texts))
            if (q.optBoolean("anulada", false)) {
                q.put("gabarito", "ANULADA")
            } else {
                val key = correct.singleOrNull() ?: fail("esperada exatamente uma alternativa correta")
                q.put("gabarito", ('A' + key).toString())
            }
        }
    }

    private fun JSONObject.text(key: String) = (opt(key) as? String)?.trim().orEmpty()
}
