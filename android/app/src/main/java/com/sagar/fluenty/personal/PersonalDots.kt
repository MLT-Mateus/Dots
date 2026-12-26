package com.sagar.fluenty.personal

import android.Manifest
import android.content.pm.PackageManager
import android.speech.SpeechRecognizer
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
import com.sagar.fluenty.ui.managers.SpeechRecognitionListener
import com.sagar.fluenty.ui.managers.SpeechRecognizerManagerImpl
import kotlinx.coroutines.delay
import java.util.Locale

private val modes=mapOf("chat" to "Conversa pessoal","english" to "Praticar inglês","pronunciation" to "Pronúncia")
// Sizes are the actual compressed file lengths.
private fun storage(bytes:Long)=if(bytes<1024) "$bytes B" else if(bytes<1048576) String.format(Locale.getDefault(),"%.1f KB",bytes/1024.0) else String.format(Locale.getDefault(),"%.1f MB",bytes/1048576.0)

@Composable fun PersonalDots(vm:DotsModel){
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
            "chat"->ChatPage(vm)
            else->LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp)){
                item{Text("Nova conversa",style=MaterialTheme.typography.titleLarge)}
                items(modes.toList()){ (mode,label)->OutlinedButton({vm.new(mode)},Modifier.fillMaxWidth(),enabled=!vm.busy){Text(label)} }
                item{HorizontalDivider();Spacer(Modifier.height(14.dp));Text("Histórico",style=MaterialTheme.typography.titleLarge)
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
    var key by remember { mutableStateOf("") }
    LaunchedEffect(vm.models){if(vm.models.isNotEmpty())key=""}
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Google Gemini",style=MaterialTheme.typography.titleLarge)
        Text("A chave fica neste aparelho. O texto recente e o áudio que você enviar são processados pelo Google. Aplicam-se as cotas e tarifas do projeto no AI Studio.")
        OutlinedTextField(key,{key=it},Modifier.fillMaxWidth(),label={Text(if(vm.hasKey)"Substituir chave salva" else "Chave do AI Studio")},singleLine=true,visualTransformation=PasswordVisualTransformation())
        Button({vm.discover(key)},enabled=!vm.busy&&(vm.hasKey||key.isNotBlank())){Text("Verificar chave e listar modelos")}
        if(vm.selected.isNotBlank())Text("Modelo em uso · "+vm.selected)
        vm.models.forEach{name->OutlinedButton({vm.select(name)},Modifier.fillMaxWidth(),enabled=!vm.busy){Text(if(name==vm.selected)"✓  $name" else name)}}
        if(vm.hasKey)TextButton({key="";vm.forget()},enabled=!vm.busy){Text("Remover chave deste aparelho")}
    }
}

@Composable private fun ChatPage(vm:DotsModel){
    val chat=vm.chat ?: return
    val ctx=LocalContext.current
    var input by remember(chat.head.id){mutableStateOf("")}
    var listening by remember{mutableStateOf(false)}
    var recording by remember{mutableStateOf(false)}
    var audio by remember{mutableStateOf<ByteArray?>(null)}
    val capture=remember{WavCapture()}
    var speech by remember { mutableStateOf<SpeechRecognizerManagerImpl?>(null) }
    var tts by remember{mutableStateOf<TextToSpeech?>(null)}
    var voiceReady by remember{mutableStateOf(false)}
    DisposableEffect(Unit){
        val engine=TextToSpeech(ctx.applicationContext){status->voiceReady=status==TextToSpeech.SUCCESS};tts=engine
        onDispose{speech?.destroyRecognizer();capture.close();engine.stop();engine.shutdown()}
    }
    fun finishRecording(){
        recording=false
        runCatching{capture.finish()}.onSuccess {audio=it}.onFailure {vm.message("Falha ao concluir a gravação.")}
    }
    LaunchedEffect(recording){if(recording){delay(45000);if(recording)finishRecording()}}
    fun startMic(){
        if(chat.head.mode=="pronunciation"){
            runCatching {capture.start();recording=true}.onFailure{vm.message("Não foi possível abrir o microfone.")}
        }else{
            if(!SpeechRecognizer.isRecognitionAvailable(ctx)){vm.message("Reconhecimento de fala indisponível. Você pode digitar.");return}
            val manager=speech ?: SpeechRecognizerManagerImpl(ctx.applicationContext,if(chat.head.mode=="english")"en-US" else "pt-BR").also{speech=it}
            manager.initListener(object:SpeechRecognitionListener{
                override fun onPartialRecognition(currentResult:String){input=currentResult}
                override fun onCompleteRecognition(result:String){listening=false;input=result}
                override fun onErrorRecognition(){listening=false;vm.message("Não foi possível reconhecer a fala. Tente novamente.")}
            })
            manager.startListening();listening=true
        }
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
        if(vm.selected.isBlank()||!vm.hasKey){Button(onClick=vm::settings){Text("Configurar Gemini")}}
        else{
            if(audio==null)OutlinedTextField(input,{input=it.take(8000)},Modifier.fillMaxWidth(),label={Text("Mensagem")},maxLines=4,enabled=!recording&&!vm.busy)
            else Text("Áudio pronto para envio · ${storage(audio!!.size.toLong())}")
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                TextButton({when{
                    recording->finishRecording()
                    audio!=null->audio=null
                    listening->{speech?.stopListening();listening=false}
                    ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED->startMic()
                    else->permission.launch(Manifest.permission.RECORD_AUDIO)
                }},enabled=!vm.busy){Text(when{recording->"Concluir gravação";audio!=null->"Descartar áudio";listening->"Cancelar ditado";chat.head.mode=="pronunciation"->"Gravar áudio";else->"Ditar"})}
                Button({val sample=audio;vm.send(if(sample==null)input else DotsModel.AUDIO_NOTE,sample);input="";audio=null},enabled=!vm.busy&&!recording&&!listening&&(input.isNotBlank()||audio!=null)){Text("Enviar")}
            }
        }
    }
}
