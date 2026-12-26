package com.sagar.fluenty

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.sagar.fluenty.personal.DotsModel
import com.sagar.fluenty.personal.PersonalDots
import com.sagar.fluenty.ui.theme.FluentyTheme

class MainActivity : ComponentActivity() {
    private val dots: DotsModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            FluentyTheme(dynamicColor = false) {
                Surface(Modifier.fillMaxSize()) { PersonalDots(dots, lifecycle) }
            }
        }
    }
}
