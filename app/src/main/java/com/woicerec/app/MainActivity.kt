package com.woicerec.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.woicerec.app.ui.onboarding.OnboardingScreen
import com.woicerec.app.ui.WoiceRecNavHost
import com.woicerec.app.ui.theme.WoiceRecTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settingsFlow = (application as WoiceRecApp).container.settings.settings
        setContent {
            // null hasta leer los ajustes: así no aparece el tutorial un instante a quien ya lo vio.
            val settings by settingsFlow.collectAsStateWithLifecycle(null)
            val s = settings ?: return@setContent
            WoiceRecTheme(s.theme) {
                Surface(Modifier.fillMaxSize()) {
                    if (s.onboardingDone) WoiceRecNavHost() else OnboardingScreen()
                }
            }
        }
    }
}
