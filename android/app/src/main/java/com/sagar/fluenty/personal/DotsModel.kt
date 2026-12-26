package com.sagar.fluenty.personal

import android.app.Application
import android.content.pm.PackageManager
import android.system.Os
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sagar.fluenty.ui.managers.EncryptedSharedPreferencesManagerImpl
import kotlinx.coroutines.*
import java.io.File
import java.security.MessageDigest

class DotsModel(app: Application): AndroidViewModel(app) {
    private val prefs=EncryptedSharedPreferencesManagerImpl(app)
    private val archive=ChatArchive(File(app.noBackupFilesDir,"chats")) { temp,target -> Os.rename(temp.path,target.path) }
    @Suppress("DEPRECATION")
    private val cert=app.packageManager.getPackageInfo(app.packageName,PackageManager.GET_SIGNATURES).signatures?.firstOrNull()?.let {
        MessageDigest.getInstance("SHA-1").digest(it.toByteArray()).joinToString("") { b->"%02X".format(b) }
    }.orEmpty()
    private val api=Gemini(packageName=app.packageName,cert=cert)
    var entries by mutableStateOf(emptyList<Entry>()); private set
    var chat by mutableStateOf<Chat?>(null); private set
    var page by mutableStateOf("home"); private set
    var notice by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set
    var models by mutableStateOf(emptyList<String>()); private set
    var selected by mutableStateOf(prefs.get("MODEL").orEmpty()); private set
    var hasKey by mutableStateOf(!prefs.get("API_KEY").isNullOrBlank()); private set
    private var lastWav:ByteArray?=null
    init { launch { refresh() } }

    private fun launch(block:suspend ()->Unit){
        if(busy)return
        busy=true;notice=""
        viewModelScope.launch {
            try{block()} catch(e:CancellationException){throw e}
            catch(e:Exception){notice=when(e){is java.net.UnknownHostException->"Sem conexão com o Google.";is java.net.SocketTimeoutException->"O Google demorou a responder. Tente novamente.";else->e.localizedMessage?.take(350)?:"Falha na operação."}}
            finally{busy=false}
        }
    }
    private suspend fun refresh(){entries=withContext(Dispatchers.IO){archive.list()}}
    fun message(text:String){notice=text}
    fun home(){if(!busy){page="home";chat=null;lastWav=null;notice=""}}
    fun settings(){if(!busy){page="settings";notice=""}}
    fun new(mode:String){if(!busy){chat=archive.create(mode);page="chat";lastWav=null;notice=""}}
    fun open(id:String)=launch {chat=withContext(Dispatchers.IO){archive.load(id)};lastWav=null;page="chat"}
    fun remove(ids:List<String>)=launch {
        try{withContext(Dispatchers.IO){ids.forEach(archive::delete)}}finally{refresh()}
        notice="Histórico atualizado."
    }
    fun discover(input:String)=launch {
        val key=input.trim().ifEmpty{prefs.get("API_KEY").orEmpty()}
        val found=withContext(Dispatchers.IO){api.models(key)}
        require(found.isNotEmpty()){"Esta chave não retornou modelos de conversa."}
        val changed=key!=prefs.get("API_KEY")
        prefs.save("API_KEY",key);hasKey=true;models=found
        if(changed || selected !in found){selected="";prefs.save("MODEL","")}
        notice="Chave verificada. Selecione o modelo que deseja usar."
    }
    fun select(name:String){if(name in models){selected=name;prefs.save("MODEL",name);notice="Modelo salvo."}}
    fun forget(){if(!busy){prefs.save("API_KEY","");prefs.save("MODEL","");selected="";hasKey=false;models=emptyList();notice="Chave removida deste aparelho."}}
    fun send(text:String,wav:ByteArray?=null,retry:Boolean=false)=launch {
        val existing=chat ?: return@launch
        val key=prefs.get("API_KEY").orEmpty()
        require(key.isNotBlank() && selected.isNotBlank()){"Verifique sua chave e escolha um modelo em Ajustes."}
        val clean=text.trim()
        if(!retry)require(clean.isNotBlank()&&clean.length<=8000){"Digite até 8.000 caracteres."}
        var current=existing
        if(!retry){
            lastWav=wav
            val title=if(existing.messages.isEmpty())clean.take(56) else existing.head.title
            current=existing.copy(head=existing.head.copy(title=title,updated=System.currentTimeMillis()),messages=existing.messages+Message("user",clean))
            val pending=current
            withContext(Dispatchers.IO){archive.save(pending)}
            chat=current
        } else if(existing.messages.lastOrNull()?.text==AUDIO_NOTE && lastWav==null) {
            error("O áudio temporário foi descartado. Faça outra gravação.")
        }
        val requestChat=current
        val reply=withContext(Dispatchers.IO){api.reply(key,selected,requestChat,lastWav)}
        val done=current.copy(head=current.head.copy(updated=System.currentTimeMillis()),messages=current.messages+Message("model",reply))
        withContext(Dispatchers.IO){archive.save(done)}
        chat=done;lastWav=null
        refresh()
    }
    fun leaveChat(){if(!busy){home();launch { refresh() }}}
    companion object {const val AUDIO_NOTE="Avalie esta gravação de pronúncia."}
}
