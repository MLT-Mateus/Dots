package com.sagar.fluenty.personal

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class ModelUnavailable : IOException("O modelo selecionado está indisponível para esta solicitação.")

class Gemini(private val connect: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection },
             private val packageName: String = "", private val cert: String = "",
             private val encodeAudio: (ByteArray) -> String = { android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP) }) {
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
                if (body != null && (code == 404 || (code == 400 &&
                    listOf("not supported", "does not support", "unsupported").any { reason.contains(it, true) }))) {
                    throw ModelUnavailable()
                }
                val message = when {
                    reason.contains("API_KEY_INVALID") || code==401 -> "A chave foi recusada. Confira a chave no AI Studio. Se acabou de criá-la, aguarde um minuto."
                    code==403 -> "Acesso negado. Confira as restrições da chave e a permissão para a Generative Language API."
                    code==429 -> "Cota ou limite de frequência do Google atingido. Tente mais tarde."
                    code in 500..599 -> "O Gemini está indisponível no momento."
                    else -> "O Gemini recusou a solicitação (HTTP $code)."
                }
                throw IOException(message)
            }
            return connection.inputStream.bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
        } finally { connection.disconnect() }
    }

    fun models(key: String, live: Boolean = false): List<String> {
        val models = linkedSetOf<String>()
        val tokens = mutableSetOf<String>()
        var page = ""
        do {
            val data = request("/models?pageSize=100" + if (page.isEmpty()) "" else "&pageToken="+URLEncoder.encode(page,"UTF-8"),key)
            for (item in data.getAsJsonArray("models").orEmpty()) {
                val m = item.asJsonObject
                val name = m.get("name")?.asString?.removePrefix("models/") ?: continue
                if (!modelId.matches(name) || !name.startsWith("gemini-")) continue
                val methods = m.getAsJsonArray("supportedGenerationMethods").orEmpty().map { it.asString }
                if (live) {
                    if ("bidiGenerateContent" in methods && !name.contains("duplex")) models.add(name)
                } else if (
                    listOf("tts","image","embedding","robotics","native-audio","live","computer-use","deep-research","audio-dialog","audio-generation").none { name.contains(it) } &&
                    "generateContent" in methods) models.add(name)
            }
            page = data.get("nextPageToken")?.asString.orEmpty()
        } while (page.isNotBlank() && tokens.add(page))
        val version = Regex("^gemini-(\\d+)(?:\\.(\\d+))?")
        return models.sortedWith(compareBy<String> { it.contains("preview") || it.contains("-exp") }
            .thenBy { !it.contains("flash") }
            .thenByDescending { version.find(it)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }
            .thenByDescending { version.find(it)?.groupValues?.get(2)?.toIntOrNull() ?: 0 }
            .thenBy { it.contains("lite") }.thenBy { it })
    }

    private fun audioPart(wav: ByteArray) = mapOf("inlineData" to mapOf("mimeType" to "audio/wav", "data" to encodeAudio(wav)))

    fun liveRequest(key: String): okhttp3.Request {
        val request = okhttp3.Request.Builder()
            .url("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent")
            .header("x-goog-api-key", key)
        if (cert.isNotBlank() && packageName.isNotBlank()) {
            request.header("X-Android-Package", packageName).header("X-Android-Cert", cert)
        }
        return request.build()
    }

    fun withAvailableModel(key: String, saved: String, operation: (String) -> String): Pair<String, String> {
        if (saved.startsWith("gemini-")) {
            try { return saved to operation(saved) } catch (_: ModelUnavailable) { /* Refresh after retirement. */ }
        }
        for (candidate in models(key).filter { it != saved }.take(3)) {
            try { return candidate to operation(candidate) } catch (_: ModelUnavailable) { continue }
        }
        throw IOException("O Google não disponibilizou um modelo compatível para esta operação.")
    }

    fun transcribe(key: String, model: String, wav: ByteArray): String {
        val instruction = "Transcreva fielmente a fala no idioma original, com pontuação. Retorne apenas a transcrição, sem responder ao falante. Se não houver fala inteligível, retorne [SEM_FALA]."
        val parts = listOf(mapOf("text" to instruction), audioPart(wav))
        val body = mapOf("contents" to listOf(mapOf("role" to "user", "parts" to parts)))
        val text = generate(key, model, body)
        if (text == "[SEM_FALA]") throw IOException("Não consegui identificar fala. Grave novamente.")
        return text
    }

    fun reply(key: String, model: String, chat: Chat, wav: ByteArray? = null, language: String = "pt-BR"): String {
        require(modelId.matches(model)) { "Escolha o modelo nos ajustes." }
        require(chat.messages.lastOrNull()?.role=="user")
        val forced = when (language) {
            "en-US" -> "Reply exclusively in English."
            "es-ES" -> "Responde exclusivamente en español."
            else -> "Responda exclusivamente em português brasileiro."
        }
        val prompt = when(chat.head.mode) {
            "english" -> "Teach English. Give concise corrections in the selected response language and use English for practice examples."
            "pronunciation" -> "Ajude a praticar pronúncia em inglês. Proponha uma palavra com fonemas. Quando receber áudio, descreva o que ouviu no idioma de resposta escolhido. Só avalie pronúncia se receber áudio."
            else -> "Você é Dots, meu assistente pessoal."
        } + " $forced"
        val history = chat.messages.takeLast(24).dropWhile { it.role != "user" }
        val contents = history.mapIndexed { i, message ->
            val parts = mutableListOf<Map<String,Any>>(mapOf("text" to message.text.take(8000)))
            if (i==history.lastIndex && wav != null) {
                parts.add(audioPart(wav))
            }
            mapOf("role" to message.role, "parts" to parts)
        }
        val body = mapOf("systemInstruction" to mapOf("parts" to listOf(mapOf("text" to prompt))),
            "contents" to contents, "generationConfig" to mapOf("maxOutputTokens" to 2048))
        return generate(key, model, body)
    }

    private fun generate(key: String, model: String, body: Any): String {
        require(modelId.matches(model)) { "O modelo do Gemini é inválido." }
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
