package com.sagar.fluenty.personal

import android.Manifest
import android.content.pm.PackageManager
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import java.util.Locale

private val modes=mapOf("live" to "Voz ao vivo","chat" to "Conversação","english" to "Praticar inglês","pronunciation" to "Pronúncia")
private val modeHelp=mapOf(
    "live" to "Fale naturalmente e ouça respostas sem tocar em enviar.",
    "chat" to "Escreva ou grave uma mensagem para revisar antes de enviar.",
    "english" to "Pratique inglês com correções e exemplos curtos.",
    "pronunciation" to "Envie sua voz para receber uma avaliação da pronúncia."
)
// Sizes are the actual compressed file lengths.
private fun storage(bytes:Long)=if(bytes<1024) "$bytes B" else if(bytes<1048576) String.format(Locale.getDefault(),"%.1f KB",bytes/1024.0) else String.format(Locale.getDefault(),"%.1f MB",bytes/1048576.0)

@Composable internal fun LanguagePicker(vm: DotsModel) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) {
            Text(vm.languages.firstOrNull { it.second == vm.language }?.first ?: "Idioma")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            vm.languages.forEach { (label, code) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { vm.chooseLanguage(code); expanded = false })
            }
        }
    }
}

@Composable fun PersonalDots(vm:DotsModel, lifecycle: Lifecycle){
    var deletion by remember { mutableStateOf<List<Entry>>(emptyList()) }
    BackHandler(enabled=vm.page!="home"){if(!vm.busy)vm.leaveChat()}
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal=18.dp)){
        Row(Modifier.fillMaxWidth().heightIn(min=64.dp),verticalAlignment=Alignment.CenterVertically){
            if(vm.page!="home") TextButton(onClick=vm::leaveChat,enabled=!vm.busy){Text("Voltar")}
            Text(when(vm.page){"settings"->"Ajustes";"chat"->modes[vm.chat?.head?.mode]?:"Conversa";else->"Dots"},
                modifier=Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            if(vm.page=="home")TextButton(onClick=vm::settings,enabled=!vm.busy){Text("Ajustes")}
        }
        if(vm.busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(vm.notice.isNotBlank())Text(vm.notice,Modifier.padding(vertical=8.dp),color=MaterialTheme.colorScheme.primary)
        when(vm.page){
            "settings"->Settings(vm)
            "chat"->if (vm.chat?.head?.mode == "live") LivePage(vm, lifecycle) else ChatPage(vm, lifecycle)
            else->LazyColumn(verticalArrangement=Arrangement.spacedBy(12.dp)){
                item {
                    Text("Como você quer conversar?",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                    Text("Escolha uma opção para começar. Você pode mudar de modo a qualquer momento.",style=MaterialTheme.typography.bodyMedium)
                }
                items(modes.toList()){ (mode,label)->
                    Card(onClick={vm.new(mode)},enabled=!vm.busy,modifier=Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            Text(label,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
                            Text(modeHelp[mode].orEmpty(),style=MaterialTheme.typography.bodyMedium)
                            Text(if(mode=="live") "Falar agora  →" else "Abrir  →",color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)
                        }
                    }
                }
                item{HorizontalDivider();Spacer(Modifier.height(8.dp));Text("Suas conversas",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    Text("${vm.entries.size} conversa(s) · ${storage(vm.entries.sumOf{it.bytes})} no aparelho",style=MaterialTheme.typography.bodySmall)}
                if(vm.entries.isEmpty()) item{Text("Suas conversas salvas aparecerão aqui.")}
                items(vm.entries,key={it.head.id}){e->Row(verticalAlignment=Alignment.CenterVertically){
                    TextButton({vm.open(e.head.id)},Modifier.weight(1f),enabled=!vm.busy&&!e.damaged){Column(Modifier.fillMaxWidth()){Text(e.head.title,maxLines=2);Text(storage(e.bytes),style=MaterialTheme.typography.bodySmall)}}
                    TextButton({deletion=listOf(e)},enabled=!vm.busy){Text("Excluir")}}}
                if(vm.entries.isNotEmpty())item{TextButton({deletion=vm.entries},enabled=!vm.busy){Text("Excluir todo o histórico")}}
            }
        }
    }
    if(deletion.isNotEmpty())AlertDialog(onDismissRequest={deletion=emptyList()},title={Text("Excluir histórico?")},
        text={Text("Serão removidas ${deletion.size} conversa(s), ocupando ${storage(deletion.sumOf{it.bytes})}. A exclusão é permanente.")},
        confirmButton={TextButton({vm.remove(deletion.map{it.head.id});deletion=emptyList()}){Text("Excluir")}},
        dismissButton={TextButton({deletion=emptyList()}){Text("Cancelar")}})
}

@Composable private fun Settings(vm:DotsModel){
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Conectar o Gemini",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
        Text("Cole sua chave do Google AI Studio uma vez. O Dots verifica a chave e escolhe automaticamente um modelo compatível.",style=MaterialTheme.typography.bodyMedium)
        OutlinedTextField(vm.keyInput,vm::updateKey,Modifier.fillMaxWidth(),label={Text(if(vm.hasKey)"Substituir chave salva" else "Chave do Google AI Studio")},singleLine=true,visualTransformation=PasswordVisualTransformation())
        if(vm.configuring) Text("Verificando a chave e selecionando o modelo…")
        if(vm.keyError.isNotEmpty()){
            Text(vm.keyError,color=MaterialTheme.colorScheme.error)
            TextButton({vm.updateKey(vm.keyInput)}){Text("Tentar novamente")}
        }
        if(vm.selected.isNotBlank()) {
            AssistChip(onClick={},label={Text("Conectado · " + vm.selected)})
        }
        Text("Idioma das respostas",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
        LanguagePicker(vm)
        Text("A chave fica protegida neste aparelho. O texto e o áudio enviados são processados pelo Google.",style=MaterialTheme.typography.bodySmall)
        if(vm.hasKey)TextButton(vm::forget){Text("Remover chave deste aparelho")}
    }
}

@Composable private fun ChatPage(vm:DotsModel, lifecycle: Lifecycle){
    val chat=vm.chat ?: return
    val ctx=LocalContext.current
    var recording by remember{mutableStateOf(false)}
    var audio by remember{mutableStateOf<ByteArray?>(null)}
    val capture=remember{WavCapture()}
    var tts by remember{mutableStateOf<TextToSpeech?>(null)}
    var voiceReady by remember{mutableStateOf(false)}
    DisposableEffect(lifecycle){
        val engine=TextToSpeech(ctx.applicationContext){status->voiceReady=status==TextToSpeech.SUCCESS};tts=engine
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && recording) {
                recording=false
                runCatching { capture.finish() }
                vm.message("Gravação interrompida ao sair do aplicativo.")
            }
        }
        lifecycle.addObserver(observer)
        onDispose{lifecycle.removeObserver(observer);capture.close();engine.stop();engine.shutdown()}
    }
    fun finishRecording(){
        recording=false
        runCatching{capture.finish()}.onSuccess {
            if(chat.head.mode=="pronunciation") audio=it else vm.transcribe(it)
        }.onFailure {vm.message("Falha ao concluir a gravação. Tente falar por mais tempo.")}
    }
    LaunchedEffect(recording){if(recording){delay(45000);if(recording)finishRecording()}}
    fun startMic(){
        vm.message("")
        runCatching {capture.start();recording=true}.onFailure{vm.message("Não foi possível abrir o microfone.")}
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->if(ok)startMic() else vm.message("Permita o microfone no Android para usar voz.")}
    val list=rememberLazyListState()
    LaunchedEffect(chat.messages.size){if(chat.messages.isNotEmpty())list.animateScrollToItem(chat.messages.lastIndex)}
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)){
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,verticalArrangement=Arrangement.spacedBy(8.dp)){
            if(chat.messages.isEmpty())item{Text(when(chat.head.mode){"english"->"Comece em inglês por texto ou ditado.";"pronunciation"->"Peça uma palavra para praticar ou envie sua pronúncia.";else->"O que você quer conversar hoje?"},style=MaterialTheme.typography.headlineMedium)}
            items(chat.messages){msg->Surface(shape=MaterialTheme.shapes.large,color=if(msg.role=="user")MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant){
                Column(Modifier.fillMaxWidth().padding(14.dp)){Text(if(msg.role=="user")"Você" else "Dots",fontWeight=FontWeight.Bold);Text(msg.text)
                    if(msg.role=="model")TextButton({tts?.language=if(chat.head.mode=="english")Locale.US else Locale.forLanguageTag("pt-BR");tts?.speak(msg.text.take(TextToSpeech.getMaxSpeechInputLength()),TextToSpeech.QUEUE_FLUSH,null,"dots")},enabled=voiceReady){Text("Ouvir")}}
            }}
        }
        if(chat.messages.lastOrNull()?.role=="user"&&!vm.busy)TextButton({vm.send("",retry=true)}){Text("Tentar resposta novamente")}
        if(!vm.hasKey){Button(onClick=vm::settings){Text("Configurar Gemini")}}
        if(chat.head.mode!="pronunciation" && !recording && !vm.transcribing && vm.pendingRecording==null && chat.messages.isEmpty())
            Text("Grave até 45 segundos. O Gemini transcreve a fala e você revisa o texto antes de enviar.",style=MaterialTheme.typography.bodySmall)
        if(recording) Text("Gravando…")
        if(vm.transcribing) Text("Transcrevendo áudio…")
        if(vm.pendingRecording!=null && !vm.busy){
            Row {
                TextButton({vm.pendingRecording?.let(vm::transcribe)}){Text("Tentar transcrição novamente")}
                TextButton(vm::discardRecording){Text("Descartar")}
            }
        }
        if (audio == null) {
            OutlinedTextField(vm.draft, vm::editDraft, Modifier.fillMaxWidth(), label = { Text("Escreva uma mensagem") },
                minLines = 2, maxLines = 6, enabled = !recording && !vm.busy)
        } else {
            Text("Áudio pronto para envio · ${storage(audio!!.size.toLong())}")
        }
        val ready = vm.hasKey && !vm.configuring && !vm.busy && vm.pendingRecording == null
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LanguagePicker(vm)
            Spacer(Modifier.weight(1f))
            val micLabel = when {
                recording && chat.head.mode != "pronunciation" -> "Parar e transcrever"
                recording -> "Concluir gravação"
                audio != null -> "Descartar áudio"
                else -> "Gravar áudio"
            }
            OutlinedButton(onClick = {
                when {
                    recording -> finishRecording()
                    audio != null -> audio = null
                    ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> startMic()
                    else -> permission.launch(Manifest.permission.RECORD_AUDIO)
                }
            }, enabled = ready || recording) { Text(if (recording) "Parar" else "🎙") }
            Button(onClick = {
                val sample = audio
                vm.send(if (sample == null) vm.draft else DotsModel.AUDIO_NOTE, sample)
                audio = null
            }, enabled = ready && !recording && (vm.draft.isNotBlank() || audio != null)) { Text("Enviar") }
        }
    }
}
