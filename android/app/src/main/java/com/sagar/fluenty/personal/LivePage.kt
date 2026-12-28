package com.sagar.fluenty.personal

import android.Manifest
import android.content.pm.PackageManager
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

@Composable internal fun LivePage(vm: DotsModel, lifecycle: Lifecycle) {
    val context = LocalContext.current
    val view: View = LocalView.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) vm.message("Permita o acesso ao microfone para iniciar a chamada.")
        else if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) vm.startCall()
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) vm.stopCall() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); vm.stopCall() }
    }
    DisposableEffect(vm.inCall) {
        val previous = view.keepScreenOn
        if (vm.inCall) view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }
    val messages = vm.chat?.messages.orEmpty()
    val list = rememberLazyListState()
    val rows = messages.size + (if (vm.heard.isBlank()) 0 else 1) + (if (vm.spoken.isBlank()) 0 else 1)
    LaunchedEffect(rows) { if (rows > 0) list.scrollToItem(rows - 1) }
    Column(Modifier.fillMaxSize().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SpriteAvatar(vm.inCall && vm.avatarSpeaking)
        if (vm.inCall) {
            Text(vm.callStatus, style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Text("Você pode falar a qualquer momento. O Dots interrompe a resposta quando detecta sua fala.")
        } else {
            Text("Conversa por voz", style = MaterialTheme.typography.headlineSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Text("Escolha o idioma e toque em iniciar. Fale normalmente, sem gravar ou enviar mensagens.")
            LanguagePicker(vm)
        }
        LazyColumn(Modifier.weight(1f), state = list, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(messages) { LiveLine(it.role, it.text) }
            if (vm.heard.isNotBlank()) item { LiveLine("user", vm.heard) }
            if (vm.spoken.isNotBlank()) item { LiveLine("model", vm.spoken) }
        }
        when {
            vm.inCall -> Button(vm::stopCall, Modifier.fillMaxWidth()) { Text("Encerrar conversa") }
            vm.canResumeCall -> Button(vm::startCall, Modifier.fillMaxWidth(), enabled = !vm.busy) {
                Text("Retomar esta conversa")
            }
            !vm.hasKey -> Button(vm::settings, Modifier.fillMaxWidth()) { Text("Configurar Gemini") }
            else -> Button({
                if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.startCall()
                else permission.launch(Manifest.permission.RECORD_AUDIO)
            }, Modifier.fillMaxWidth(), enabled = !vm.configuring && !vm.busy) {
                Text(if (messages.isEmpty()) "Começar a falar" else "Nova conversa por voz")
            }
        }
    }
}

@Composable private fun LiveLine(role: String, text: String) {
    Column {
        Text(if (role == "user") "Você" else "Dots", style = MaterialTheme.typography.labelMedium)
        Text(text)
    }
}
