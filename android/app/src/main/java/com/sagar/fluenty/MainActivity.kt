package com.sagar.fluenty

import android.app.KeyguardManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sagar.fluenty.personal.DotsModel
import com.sagar.fluenty.personal.PersonalDots
import com.sagar.fluenty.ui.theme.FluentyTheme

class MainActivity : ComponentActivity() {
    private val dots: DotsModel by viewModels()
    private var unlocked by mutableStateOf(false)
    private var checking=false
    private var reason by mutableStateOf("")
    private val confirm=registerForActivityResult(ActivityResultContracts.StartActivityForResult()){ result ->
        checking=false
        unlocked=result.resultCode==RESULT_OK
        if(!unlocked)reason="Confirme o desbloqueio para acessar o histórico."
    }
    @Suppress("DEPRECATION")
    private fun unlock(){
        if(checking)return
        val manager=getSystemService(KeyguardManager::class.java)
        val intent=manager.createConfirmDeviceCredentialIntent("Dots","Use o desbloqueio deste aparelho.")
        if(intent==null){reason="Configure um PIN, senha ou padrão de bloqueio nas configurações do Android.";return}
        checking=true
        confirm.launch(intent)
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        checking=savedInstanceState?.getBoolean("confirming")==true
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            FluentyTheme(dynamicColor=false) {
                Surface(modifier=Modifier.fillMaxSize()){
                    if(unlocked) PersonalDots(dots)
                    else Column(Modifier.fillMaxSize().padding(28.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
                        Text("Dots",style=MaterialTheme.typography.displayMedium)
                        Spacer(Modifier.height(16.dp))
                        Text(reason.ifBlank{"Seu espaço pessoal de conversa."})
                        Spacer(Modifier.height(20.dp))
                        Button(onClick=::unlock){Text("Desbloquear no aparelho")}
                    }
                }
            }
        }
    }
    override fun onSaveInstanceState(outState:Bundle){outState.putBoolean("confirming",checking);super.onSaveInstanceState(outState)}
    override fun onStop(){super.onStop();if(!isChangingConfigurations && !checking)unlocked=false}
}
