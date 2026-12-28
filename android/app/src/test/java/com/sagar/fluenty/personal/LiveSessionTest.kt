package com.sagar.fluenty.personal

import com.google.gson.JsonParser
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class LiveSessionTest {
    @Test fun twoHandsFreeTurnsUseOneSocketAndReleaseAudioOnHangup() = runBlocking {
        val server = MockWebServer()
        val inputs = AtomicInteger()
        val setup = CompletableDeferred<String>()
        val replies = arrayListOf<String>()
        val played = arrayListOf<Int>()
        var interrupted = false
        var closed = false
        val audio = object : CallAudio {
            override suspend fun capture(send: (ByteArray) -> Unit) {
                repeat(2) { send(byteArrayOf(1, 2)); delay(60) }
                awaitCancellation()
            }
            override suspend fun play(): Unit = awaitCancellation()
            override fun enqueue(pcm: ByteArray) { played += pcm.size }
            override fun interrupt() { interrupted = true }
            override fun close() { closed = true }
        }
        server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
            override fun onMessage(ws: WebSocket, text: String) {
                val frame = JsonParser.parseString(text).asJsonObject
                if (frame.has("setup")) {
                    setup.complete(text)
                    ws.send("""{"setupComplete":{}}""")
                } else {
                    val blob = frame.getAsJsonObject("realtimeInput").getAsJsonObject("audio")
                    if (blob.get("mimeType").asString != "audio/pcm;rate=16000" || blob.get("data").asString != "AQI=") return
                    val n = inputs.incrementAndGet()
                    ws.send("""{"serverContent":{"inputTranscription":{"text":"fala$n"},"outputTranscription":{"text":"resposta$n"},"modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"AQI="}}]}}}""")
                    ws.send(if (n == 1) """{"serverContent":{"interrupted":true}}""" else """{"serverContent":{"turnComplete":true}}""")
                }
            }
        }))
        server.start()
        try {
            val finished = CompletableDeferred<Unit>()
            var turns = 0
            val call = launch {
                LiveSession(openAudio = { audio }).run(Request.Builder().url(server.url("/live")).build(), "gemini-live-test", "pt-BR",
                    {}, { user, ai -> replies.add("$user/$ai") }, { if (++turns == 2) finished.complete(Unit) },
                    history = listOf(Message("user", "Vamos praticar no restaurante.")))
            }
            try {
                withTimeout(6000) { finished.await() }
                val config = JsonParser.parseString(setup.await()).asJsonObject.getAsJsonObject("setup")
                assertEquals("models/gemini-live-test", config.get("model").asString)
                assertTrue(config.getAsJsonObject("systemInstruction").toString().contains("Vamos praticar no restaurante."))
                assertEquals("AUDIO",config.getAsJsonObject("generationConfig").getAsJsonArray("responseModalities")[0].asString)
                assertEquals(listOf("fala1/resposta1","fala2/resposta2"), replies)
                assertEquals(listOf(2,2), played)
                assertTrue(interrupted)
                assertEquals(1, server.requestCount)
            } finally { call.cancelAndJoin() }
            assertTrue(closed)
        } finally { server.shutdown() }
    }
}
