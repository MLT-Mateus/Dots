package com.sagar.fluenty.personal

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class Gemini(private val connect: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection },
             private val packageName: String = "", private val cert: String = "") {
    private val root = "https://generativelanguage.googleapis.com/v1beta"
    private val gson = Gson()
    private val modelId = Regex("[a-zA-Z0-9._-]+")

    private fun request(path: String, key: String, body: Any? = null): JsonObject {
        val token = key.trim()
        require(token.isNotBlank() && token.none { it.isWhitespace() || it.isISOControl() }) { "Cole a chave completa do Google AI Studio." }
        val connection = connect(root + path)
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15000
            connection.readTimeout = 60000
            connection.setRequestProperty("x-goog-api-key", token)
            if (packageName.isNotBlank() && cert.isNotBlank()) {
                connection.setRequestProperty("X-Android-Package", packageName)
                connection.setRequestProperty("X-Android-Cert", cert)
            }
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type","application/json; charset=utf-8")
                connection.outputStream.use { it.write(gson.toJson(body).toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                val reason = connection.errorStream?.bufferedReader()?.use { it.readText().take(12000) }.orEmpty()
                val message = when {
                    reason.contains("API_KEY_INVALID") || code==401 -> "A chave foi recusada. Confira a chave no AI Studio. Se acabou de criá-la, aguarde um minuto."
                    code==403 -> "Acesso negado. Confira as restrições da chave e a permissão para a Generative Language API."
                    code==404 || (code==400 && reason.contains("model",true)) -> "Modelo ou entrada incompatível. Atualize os modelos nos ajustes e escolha um compatível."
                    code==429 -> "Cota ou limite de frequência do Google atingido. Tente mais tarde."
                    code in 500..599 -> "O Gemini está indisponível no momento."
                    else -> "O Gemini recusou a solicitação (HTTP $code)."
                }
                throw IOException(message)
            }
            return connection.inputStream.bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
        } finally { connection.disconnect() }
    }

    fun models(key: String): List<String> {
        val models = linkedSetOf<String>()
        val tokens = mutableSetOf<String>()
        var page = ""
        do {
            val data = request("/models?pageSize=100" + if (page.isEmpty()) "" else "&pageToken="+URLEncoder.encode(page,"UTF-8"),key)
            for (item in data.getAsJsonArray("models").orEmpty()) {
                val m = item.asJsonObject
                val name = m.get("name")?.asString?.removePrefix("models/") ?: continue
                if (modelId.matches(name) && (name.startsWith("gemini-") || name.startsWith("gemma-")) &&
                    listOf("tts","image","embedding","robotics","native-audio","live","computer-use","deep-research").none { name.contains(it) } &&
                    m.getAsJsonArray("supportedGenerationMethods").orEmpty().any { it.asString == "generateContent" }) models.add(name)
            }
            page = data.get("nextPageToken")?.asString.orEmpty()
        } while (page.isNotBlank() && tokens.add(page))
        return models.sortedWith(compareBy<String> { if (it.contains("flash") && !it.contains("preview")) 0 else 1 }.thenBy { it })
    }

    fun reply(key: String, model: String, chat: Chat, wav: ByteArray? = null): String {
        require(modelId.matches(model)) { "Escolha o modelo nos ajustes." }
        require(chat.messages.lastOrNull()?.role=="user")
        val prompt = when(chat.head.mode) {
            "english" -> "You are a friendly English tutor. Converse in English. Gently correct mistakes and keep replies short."
            "pronunciation" -> "Ajude-me a praticar pronúncia em inglês. Proponha uma palavra com fonemas. Quando receber áudio, descreva o que ouviu e dê uma avaliação breve em português. Não avalie áudio ausente."
            else -> "Você é Dots, meu assistente pessoal. Responda em português brasileiro, salvo se eu pedir outro idioma."
        }
        val history = chat.messages.takeLast(24).dropWhile { it.role != "user" }
        val contents = history.mapIndexed { i, message ->
            val parts = mutableListOf<Map<String,Any>>(mapOf("text" to message.text.take(8000)))
            if (i==history.lastIndex && wav != null) {
                parts.add(mapOf("inlineData" to mapOf("mimeType" to "audio/wav","data" to android.util.Base64.encodeToString(wav,android.util.Base64.NO_WRAP))))
            }
            mapOf("role" to message.role, "parts" to parts)
        }
        val body = mapOf("systemInstruction" to mapOf("parts" to listOf(mapOf("text" to prompt))),
            "contents" to contents, "generationConfig" to mapOf("maxOutputTokens" to 2048))
        val data = request("/models/$model:generateContent",key,body)
        val candidate = data.getAsJsonArray("candidates")?.firstOrNull()?.asJsonObject
        val text = candidate?.getAsJsonObject("content")?.getAsJsonArray("parts").orEmpty()
            .filter { it.asJsonObject.get("thought")?.asBoolean!=true }
            .mapNotNull { it.asJsonObject.get("text")?.asString }.joinToString("").trim()
        if(text.isEmpty()) throw IOException("O modelo não retornou texto. Tente outra mensagem ou modelo.")
        return text
    }
}
private fun com.google.gson.JsonArray?.orEmpty(): Iterable<com.google.gson.JsonElement> = this ?: emptyList()
