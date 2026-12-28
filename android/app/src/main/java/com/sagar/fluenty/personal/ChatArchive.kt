package com.sagar.fluenty.personal

import com.google.gson.Gson
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class Message(val role: String, val text: String, val language: String? = null)
data class Header(val id: String, val mode: String, val title: String, val updated: Long)
data class Chat(val head: Header, val messages: List<Message>)
data class Entry(val head: Header, val bytes: Long, val damaged: Boolean = false)

class ChatArchive(private val dir: File, private val replace: (File, File) -> Unit) {
    private val json = Gson()
    init { if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Falha ao abrir o histórico.") }

    private fun file(id: String): File {
        require(UUID.fromString(id).toString() == id)
        return File(dir, "$id.chat.gz")
    }

    fun create(mode: String) = Chat(Header(UUID.randomUUID().toString(), mode, "Nova conversa", System.currentTimeMillis()), emptyList())

    @Synchronized fun save(chat: Chat) {
        val target = file(chat.head.id)
        val temp = File.createTempFile("chat-", ".tmp", dir)
        try {
            FileOutputStream(temp).use { stream ->
                val gzip = GZIPOutputStream(stream)
                val writer = gzip.bufferedWriter(Charsets.UTF_8)
                writer.appendLine(json.toJson(chat.head))
                chat.messages.forEach { writer.appendLine(json.toJson(it)) }
                writer.flush()
                gzip.finish()
                stream.fd.sync()
                gzip.close()
            }
            replace(temp, target)
        } finally { temp.delete() }
    }

    fun load(id: String): Chat = GZIPInputStream(file(id).inputStream()).bufferedReader().use { input ->
        val header = json.fromJson(input.readLine(), Header::class.java)
        require(header.id == id)
        Chat(header,input.lineSequence().map { json.fromJson(it, Message::class.java) }.toList())
    }

    fun list(): List<Entry> = dir.listFiles().orEmpty().filter { it.name.endsWith(".chat.gz") }.map { f ->
        val id = f.name.removeSuffix(".chat.gz")
        try {
            val header = GZIPInputStream(f.inputStream()).bufferedReader().use { json.fromJson(it.readLine(),Header::class.java) }
            require(header.id == id)
            Entry(header,f.length())
        } catch (_: Exception) { Entry(Header(id,"chat","Conversa ilegível",f.lastModified()),f.length(),true) }
    }.sortedByDescending { it.head.updated }

    @Synchronized fun delete(id: String) {
        val f = file(id)
        if (f.exists() && !f.delete()) throw IOException("Não foi possível excluir a conversa.")
    }
}
