package com.sagar.fluenty

import android.Manifest
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.JsonParser
import com.sagar.fluenty.personal.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList

class ConversationTest {
    @get:Rule val screen = createAndroidComposeRule<ComponentActivity>()

    @Test fun lessonsOfferEditableStartersAndLiveCallShowsLanguageBeforeStarting() {
        val vm = DotsModel(screen.activity.application)
        val lifecycle = screen.activity.lifecycle
        screen.setContent { PersonalDots(vm, lifecycle) }
        screen.waitUntil(5000) { !vm.busy }
        for ((mode, starter) in listOf("Praticar inglês" to "Praticar no restaurante", "Pronúncia" to "Pedir uma palavra")) {
            screen.onNodeWithText(mode).performScrollTo().performClick()
            screen.onNodeWithText(starter).performClick()
            screen.onNode(hasSetTextAction()).assertTextContains(vm.draft)
            assertTrue(vm.draft.isNotBlank() && vm.chat!!.messages.isEmpty())
            screen.onNodeWithText("Voltar").performClick()
            screen.waitUntil(5000) { !vm.busy }
        }
        screen.onNodeWithText("Voz ao vivo").performScrollTo().performClick()
        screen.onNodeWithText("Idioma da chamada").assertIsDisplayed()
        screen.onNodeWithText(if (vm.hasKey) "Começar a falar" else "Configurar Gemini").assertIsDisplayed()
    }

    @Test fun recordingBecomesAnEditableDraftBeforeSending() {
        val app = screen.activity.application
        val fixture = "dots-instrumentation-only"
        val calls = CopyOnWriteArrayList<String>()
        val api = Gemini(connect = { url ->
            object : HttpURLConnection(URL(url)) {
                val payload = ByteArrayOutputStream()
                override fun connect() {}
                override fun disconnect() {}
                override fun usingProxy() = false
                override fun getResponseCode() = 200
                override fun getOutputStream() = payload
                override fun getInputStream(): java.io.InputStream {
                    assertEquals(fixture, getRequestProperty("x-goog-api-key"))
                    if (url.contains("pageSize=")) {
                        calls.add("catalogue")
                        return """{"models":[{"name":"models/gemini-test-flash","supportedGenerationMethods":["generateContent"]}]}""".byteInputStream()
                    }
                    assertTrue(url.endsWith("gemini-test-flash:generateContent"))
                    val parts = JsonParser.parseString(payload.toString("UTF-8")).asJsonObject
                        .getAsJsonArray("contents").last().asJsonObject.getAsJsonArray("parts")
                    val inline = parts.last().asJsonObject.getAsJsonObject("inlineData")
                    val result = if (inline != null) {
                        val wav = Base64.decode(inline.get("data").asString, Base64.DEFAULT)
                        assertEquals("audio/wav", inline.get("mimeType").asString)
                        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
                        assertTrue(wav.size > 44)
                        calls.add("transcription")
                        "minha gravação"
                    } else {
                        assertEquals("texto revisado", parts[0].asJsonObject.get("text").asString)
                        calls.add("reply")
                        "mensagem recebida"
                    }
                    return """{"candidates":[{"content":{"parts":[{"text":"$result"}]}}]}""".byteInputStream()
                }
            }
        })
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.RECORD_AUDIO)
        lateinit var vm: DotsModel
        screen.runOnUiThread { vm = DotsModel(app, api) }
        val lifecycle = screen.activity.lifecycle
        screen.setContent { PersonalDots(vm, lifecycle) }
        screen.waitUntil(15000) { !vm.busy }
        screen.runOnIdle { vm.forget() }
        screen.onNodeWithText("Conversação").performClick()
        screen.onNodeWithText("Configurar Gemini").performClick()
        screen.onNode(hasSetTextAction()).performTextInput(fixture)
        screen.waitUntil(20000) { vm.selected == "gemini-test-flash" }
        screen.onNodeWithText("Voltar").performClick()
        screen.onNode(hasSetTextAction()).performTextReplacement("Rascunho")
        screen.onNodeWithText("Gravar áudio").performClick()
        screen.onNodeWithText("Parar e transcrever").assertExists()
        Thread.sleep(1000)
        screen.onNodeWithText("Parar e transcrever").performClick()
        screen.waitUntil(20000) { vm.draft == "Rascunho minha gravação" }
        assertEquals(listOf("catalogue","transcription"), calls.toList())
        assertTrue(vm.chat!!.messages.isEmpty())
        screen.onNode(hasSetTextAction()).performTextReplacement("texto revisado")
        screen.onNodeWithText("Enviar").performClick()
        screen.waitUntil(20000) { vm.chat?.messages?.lastOrNull()?.text == "mensagem recebida" }
        assertEquals(listOf("catalogue","transcription","reply"), calls.toList())
        val savedId = vm.chat!!.head.id
        screen.onNodeWithText("Voltar").performClick()
        screen.onNodeWithText("Histórico").performClick()
        screen.waitUntil(5000) { !vm.busy && vm.entries.any { it.head.id == savedId } }
        screen.onAllNodesWithText("texto revisado").onFirst().performClick()
        screen.waitUntil(5000) { vm.chat?.head?.id == savedId }
        screen.onNodeWithText("mensagem recebida").assertExists()
        screen.onNodeWithText("Voltar").performClick()
        screen.onAllNodesWithContentDescription("Excluir conversa: texto revisado").onFirst().performClick()
        screen.onNodeWithText("Cancelar").performClick()
        screen.onAllNodesWithText("texto revisado").onFirst().assertExists()
    }
}
