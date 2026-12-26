package com.sagar.fluenty

import com.sagar.fluenty.personal.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.GZIPInputStream

class PersonalTest {
    @Test fun compressedHistorySurvivesRestartAndDeletionReclaimsSpace(){
        val dir=Files.createTempDirectory("dots-history").toFile()
        fun store()=ChatArchive(dir){a,b->Files.move(a.toPath(),b.toPath(),StandardCopyOption.REPLACE_EXISTING)}
        try{
            val a=store()
            val first=a.create("chat").copy(messages=listOf(Message("user","Olá, memória! ".repeat(900))))
            val second=a.create("english").copy(messages=listOf(Message("model","Hello!")))
            a.save(first);a.save(second)
            val changed=first.copy(messages=first.messages+Message("model","Olá!"))
            a.save(changed)
            val b=store()
            assertEquals(changed,b.load(first.head.id))
            val blob=dir.listFiles()!!.first{it.name.startsWith(first.head.id)}
            assertTrue(blob.length()<first.messages[0].text.toByteArray().size)
            GZIPInputStream(blob.inputStream()).use{assertTrue(it.read()>=0)}
            val before=b.list().sumOf { it.bytes }
            val freed=blob.length()
            b.delete(first.head.id)
            assertEquals(before-freed,b.list().sumOf { it.bytes })
            assertEquals(second,b.load(second.head.id))
            b.delete(second.head.id)
            assertTrue(b.list().isEmpty())
        }finally{dir.deleteRecursively()}
    }

    private class Exchange(path:String,val code:Int,val result:String):HttpURLConnection(URL(path)){
        val output=ByteArrayOutputStream()
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy()=false
        override fun getResponseCode()=code
        override fun getInputStream()=result.byteInputStream()
        override fun getErrorStream()=result.byteInputStream()
        override fun getOutputStream()=output
    }

    @Test fun opaqueKeyHeaderAndPaginationAndSelectedModel(){
        val captured=mutableListOf<Exchange>()
        val key="AQ.example-key-with-no-fixed-length"
        val responses=listOf("""{"models":[{"name":"models/embedding-x","supportedGenerationMethods":["embedContent"]}],"nextPageToken":"p/2"}""",
            """{"models":[{"name":"models/gemini-test-flash","supportedGenerationMethods":["generateContent"]}]}""",
            """{"candidates":[{"content":{"parts":[{"text":"private","thought":true},{"text":"Olá!"}]}}]}""")
        val api=Gemini({url->Exchange(url,200,responses[captured.size]).also{captured.add(it)}},"cloud.insideforged.dots","AABB")
        assertEquals(listOf("gemini-test-flash"),api.models(key))
        assertTrue(captured[1].url.query.contains("p%2F2"))
        val chat=Chat(Header("id","chat","oi",1), listOf(Message("user","Olá")))
        assertEquals("Olá!",api.reply(key,"gemini-test-flash",chat))
        assertTrue(captured.all{it.getRequestProperty("x-goog-api-key")==key && !it.url.toString().contains(key)})
        assertTrue(captured.last().url.path.endsWith("gemini-test-flash:generateContent"))
        assertTrue(captured.last().output.toString("UTF-8").contains("Olá"))
    }
    @Test fun apiErrorsDoNotExposeTheKey(){
        for(code in listOf(400,401,403,404,429,500)){
            val api=Gemini({url->Exchange(url,code,"sensitive-example-value")})
            try{api.models("opaque-token");fail("Expected HTTP error")}
            catch(e:java.io.IOException){assertFalse(e.message.orEmpty().contains("sensitive-example-value"));assertFalse(e.message.orEmpty().contains("opaque-token"))}
        }
    }
    @Test fun retiredModelIsReplacedByStableRecentFlashWithoutManualSelection() {
        val names = listOf("gemini-9-pro-preview","gemini-2.5-flash","gemini-3-flash","gemini-3-tts")
        val catalogue = names.joinToString(",") {
            """{"name":"models/$it","supportedGenerationMethods":["generateContent"]}"""
        }
        val api = Gemini({ url -> Exchange(url, 200, """{"models":[$catalogue]}""") })
        val attempts = mutableListOf<String>()
        val (selected, result) = api.withAvailableModel("example", "gemini-retired") { model ->
            attempts += model
            if (model == "gemini-retired") throw ModelUnavailable()
            "ok"
        }
        assertEquals(listOf("gemini-retired","gemini-3-flash"), attempts)
        assertEquals("gemini-3-flash", selected)
        assertEquals("ok", result)
    }
}
