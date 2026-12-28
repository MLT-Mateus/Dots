package com.sagar.fluenty.personal

import android.app.Application
import android.content.pm.PackageManager
import android.system.Os
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sagar.fluenty.ui.managers.EncryptedSharedPreferencesManagerImpl
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import java.io.File
import java.security.MessageDigest

private fun androidGemini(app: Application): Gemini {
    @Suppress("DEPRECATION")
    val cert=app.packageManager.getPackageInfo(app.packageName,PackageManager.GET_SIGNATURES).signatures?.firstOrNull()?.let {
        MessageDigest.getInstance("SHA-1").digest(it.toByteArray()).joinToString("") { b->"%02X".format(b) }
    }.orEmpty()
    return Gemini(packageName=app.packageName,cert=cert)
}

class DotsModel(app: Application, private val api: Gemini): AndroidViewModel(app) {
    constructor(app: Application) : this(app, androidGemini(app))
    private val prefs=EncryptedSharedPreferencesManagerImpl(app)
    private val archive=ChatArchive(File(app.noBackupFilesDir,"chats")) { temp,target -> Os.rename(temp.path,target.path) }
    var entries by mutableStateOf(emptyList<Entry>()); private set
    var chat by mutableStateOf<Chat?>(null); private set
    var page by mutableStateOf("home"); private set
    var notice by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set
    var selected by mutableStateOf(prefs.get("MODEL").orEmpty()); private set
    var hasKey by mutableStateOf(!prefs.get("API_KEY").isNullOrBlank()); private set
    private var lastWav:ByteArray?=null
    var draft by mutableStateOf(""); private set
    var pendingRecording by mutableStateOf<ByteArray?>(null); private set
    var transcribing by mutableStateOf(false); private set
    var keyInput by mutableStateOf(""); private set
    var configuring by mutableStateOf(false); private set
    var keyError by mutableStateOf(""); private set
    private var configuration: Job? = null
    private var callJob: Job? = null
    var inCall by mutableStateOf(false); private set
    var callStatus by mutableStateOf(""); private set
    var heard by mutableStateOf(""); private set
    var spoken by mutableStateOf(""); private set
    var canResumeCall by mutableStateOf(false); private set
    var avatarSpeaking by mutableStateOf(false); private set
    var mouthLevel by mutableStateOf(0f); private set
    private val mouthUpdates = MutableStateFlow(0f)
    val languages = listOf("Português (Brasil)" to "pt-BR", "English" to "en-US", "Español" to "es-ES")
    var language by mutableStateOf(prefs.get("LANGUAGE").orEmpty().ifBlank { "pt-BR" }); private set
    fun chooseLanguage(value: String) { language = value; prefs.save("LANGUAGE", value) }
    init {
        launch { refresh() }
        viewModelScope.launch {
            mouthUpdates.collectLatest { value -> mouthLevel = if (inCall) value else 0f }
        }
        if (hasKey && selected.isBlank()) updateKey("")
    }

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
    fun home(){if(!busy){page="home";chat=null;lastWav=null;draft="";pendingRecording=null;canResumeCall=false;heard="";spoken="";notice=""}}
    fun settings(){if(!busy){page="settings";notice=""}}
    fun new(mode:String){if(!busy){chat=archive.create(mode);page="chat";lastWav=null;notice=""}}
    fun open(id:String)=launch {chat=withContext(Dispatchers.IO){archive.load(id)};lastWav=null;page="chat"}
    fun remove(ids:List<String>)=launch {
        try{withContext(Dispatchers.IO){ids.forEach(archive::delete)}}finally{refresh()}
        notice="Histórico atualizado."
    }
    fun updateKey(input: String) {
        configuration?.cancel()
        keyInput = input
        keyError = ""
        notice = ""
        configuring = input.isNotBlank() || (hasKey && selected.isBlank())
        if (!configuring) return
        configuration = viewModelScope.launch {
            try {
                delay(900)
                configure(input)
                keyInput = ""
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                keyError = when (e) {
                    is java.net.UnknownHostException, is java.net.SocketTimeoutException -> "Sem resposta do Google. Confira a conexão e tente novamente."
                    else -> e.localizedMessage ?: "Falha ao verificar a chave."
                }
            } finally { if (isActive) configuring = false }
        }
    }
    private suspend fun configure(input: String) {
        val key = input.trim().ifEmpty { prefs.get("API_KEY").orEmpty() }
        val found=withContext(Dispatchers.IO){api.models(key)}
        val model = found.firstOrNull().orEmpty()
        if (model.isEmpty() && withContext(Dispatchers.IO) { api.models(key, live = true) }.isEmpty())
            error("Esta chave não retornou modelos de conversa ou de voz ao vivo.")
        currentCoroutineContext().ensureActive()
        prefs.save("API_KEY",key)
        hasKey=true
        saveModel(model)
        notice="Gemini conectado."
    }
    private fun saveModel(name: String) {
        prefs.save("MODEL", name)
        selected = name
    }
    fun forget(){if(!busy){prefs.save("API_KEY","");saveModel("");hasKey=false;updateKey("");notice="Chave removida deste aparelho."}}
    private suspend fun generate(operation: (String, String) -> String): String {
        val key = prefs.get("API_KEY").orEmpty()
        require(key.isNotBlank()) { "Cole sua chave do Gemini em Ajustes." }
        val cached = selected
        val (model, text) = withContext(Dispatchers.IO) {
            api.withAvailableModel(key, cached) { model -> operation(key, model) }
        }
        if (model != selected) saveModel(model)
        return text
    }
    fun editDraft(text: String) { draft = text.take(8000) }
    fun startCall() {
        if (inCall || busy || configuring || !hasKey || chat?.head?.mode != "live") return
        canResumeCall = false
        heard = ""
        spoken = ""
        notice = ""
        callStatus = "Conectando ao Gemini…"
        inCall = true
        callJob = viewModelScope.launch {
            try {
                val key = prefs.get("API_KEY").orEmpty()
                val models = withContext(Dispatchers.IO) { api.models(key, live = true) }
                require(models.isNotEmpty()) { "Sua chave não retornou um modelo compatível com Gemini Live." }
                val session = LiveSession(openAudio = {
                    PhoneCallAudio(getApplication(), { value ->
                        mouthUpdates.value = value
                    }) { viewModelScope.launch { stopCall() } }
                })
                val request = api.liveRequest(key)
                for (model in models.take(3)) {
                    try {
                        session.run(request, model, language, { callStatus = it; avatarSpeaking = it == "Dots está respondendo" }, { user, ai ->
                            heard += user
                            spoken += ai
                        }, ::saveCallTurn, chat?.messages.orEmpty())
                        break
                    } catch (e: LiveSetupRejected) {
                        if (model == models.take(3).last()) throw e
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { canResumeCall = true; notice = when (e) {
                is java.net.UnknownHostException -> "Confira a conexão com a internet."
                else -> e.localizedMessage ?: "A chamada foi interrompida."
            } }
            finally {
                withContext(NonCancellable) {
                    try { saveCallTurn(); refresh() }
                    catch (_: Exception) { notice = "Não foi possível salvar a transcrição no aparelho." }
                    finally { inCall = false; callStatus = ""; avatarSpeaking = false; mouthUpdates.value = 0f; mouthLevel = 0f; callJob = null }
                }
            }
        }
    }
    private suspend fun saveCallTurn() {
        val existing = chat ?: return
        val turn = listOf(Message("user", heard.trim()), Message("model", spoken.trim())).filter { it.text.isNotEmpty() }
        if (turn.isEmpty()) return
        val title = if (existing.messages.isEmpty()) turn.first().text.take(56) else existing.head.title
        val updated = Chat(existing.head.copy(title = title, updated = System.currentTimeMillis()), existing.messages + turn)
        withContext(NonCancellable + Dispatchers.IO) { archive.save(updated) }
        chat = updated
        heard = ""
        spoken = ""
    }
    fun stopCall() {
        if (inCall) { mouthUpdates.value = 0f; mouthLevel = 0f; callStatus = "Encerrando…"; callJob?.cancel() }
    }
    fun discardRecording() { if (!busy) pendingRecording = null }
    fun transcribe(sample: ByteArray) = launch {
        pendingRecording = sample
        transcribing = true
        try {
            val text = generate { key, model -> api.transcribe(key, model, sample) }
            val combined = listOf(draft.trimEnd(), text).filter { it.isNotEmpty() }.joinToString(" ")
            require(combined.length <= 8000) { "Encurte o rascunho antes de acrescentar esta gravação." }
            draft = combined
            pendingRecording = null
        } finally { transcribing = false }
    }
    fun send(text:String,wav:ByteArray?=null,retry:Boolean=false)=launch {
        val existing=chat ?: return@launch
        require(hasKey){"Cole sua chave do Gemini em Ajustes."}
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
            draft=""
        } else if(existing.messages.lastOrNull()?.text==AUDIO_NOTE && lastWav==null) {
            error("O áudio temporário foi descartado. Faça outra gravação.")
        }
        val requestChat=current
        val replyLanguage = language
        val reply=generate { key, model -> api.reply(key,model,requestChat,lastWav,replyLanguage) }
        val done=current.copy(head=current.head.copy(updated=System.currentTimeMillis()),messages=current.messages+Message("model",reply,replyLanguage))
        withContext(Dispatchers.IO){archive.save(done)}
        chat=done;lastWav=null
        refresh()
    }
    fun leaveChat(){if(!busy){
        if (inCall) { stopCall(); return }
        if(page=="settings" && chat!=null){page="chat";notice="";return}
        home();launch { refresh() }
    }}
    companion object {const val AUDIO_NOTE="Avalie esta gravação de pronúncia."}
}
