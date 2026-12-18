package com.woicerec.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.woicerec.app.data.AppSettings
import com.woicerec.app.ui.WoiceRecNavHost
import com.woicerec.app.ui.theme.WoiceRecTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settingsFlow = (application as WoiceRecApp).container.settings.settings
        setContent {
            val settings by settingsFlow.collectAsStateWithLifecycle(AppSettings())
            WoiceRecTheme(settings.theme) {
                WoiceRecNavHost()
            }
        }
    }
}
