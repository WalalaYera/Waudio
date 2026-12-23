package com.woicerec.app.ui.recorder

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.woicerec.app.audio.RecState
import com.woicerec.app.ui.BigTitle
import com.woicerec.app.ui.BouncyButton
import com.woicerec.app.ui.ButtonText
import com.woicerec.app.ui.GroupGap
import com.woicerec.app.ui.cappedSp
import com.woicerec.app.ui.formatDuration
import com.woicerec.app.ui.settings.label

@Composable
fun RecorderScreen(
    padding: PaddingValues,
    onSaved: () -> Unit,
    onOpenSettings: () -> Unit,
    vm: RecorderViewModel = viewModel(factory = RecorderViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // La notificación es opcional: sin ese permiso se graba igual.
        if (granted(Manifest.permission.RECORD_AUDIO)) vm.start()
    }
    LaunchedEffect(Unit) { vm.saved.collect { onSaved() } }
    val onRecord = {
        val missing = buildList {
            if (!granted(Manifest.permission.RECORD_AUDIO)) add(Manifest.permission.RECORD_AUDIO)
            // Aparte del micrófono: quien lo dio en una versión anterior nunca vio esta pregunta.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !vm.askedNotifications &&
                !granted(Manifest.permission.POST_NOTIFICATIONS)
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
                vm.markNotificationsAsked()
            }
        }
        if (missing.isEmpty()) vm.start() else request.launch(missing.toTypedArray())
    }

    val settings by vm.settings.collectAsStateWithLifecycle(null)
    val recording = ui.state == RecState.RECORDING
    val idle = ui.state == RecState.IDLE

    // null: todavía no se sabe si hay voz, o este teléfono no permite saberlo.
    var voice by remember { mutableStateOf<Boolean?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(recording) {
        voice = null
        if (recording) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.voice().collect { voice = it } }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(padding).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = 120.dp).padding(top = 20.dp)) {
            if (idle) {
                BigTitle("Nueva grabación")
            } else {
                Text(
                    formatDuration(ui.elapsedMs),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = cappedSp(60), lineHeight = 1.1.em, fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (recording) "Grabando" else "En pausa",
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        RecordButton(
            state = ui.state,
            level = ui.levels.lastOrNull() ?: 0f,
            voice = voice,
            onClick = { if (idle) onRecord() else vm.stop() },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        Column(
            Modifier.fillMaxWidth().heightIn(min = 112.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (idle) {
                settings?.let {
                    BouncyButton(
                        onOpenSettings,
                        container = MaterialTheme.colorScheme.surfaceContainer,
                        content = MaterialTheme.colorScheme.onSurface,
                    ) {
                        ButtonText("${it.format.name} · Calidad ${it.quality.label.lowercase()}", Modifier.padding(horizontal = 16.dp))
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(GroupGap)) {
                    BouncyButton(
                        { if (recording) vm.pause() else vm.resume() },
                        Modifier.weight(1f),
                        shape = RoundedCornerShape(32.dp, 12.dp, 12.dp, 32.dp),
                        minHeight = 64.dp,
                    ) { ButtonText(if (recording) "Pausar" else "Reanudar") }
                    BouncyButton(
                        vm::mark,
                        Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp, 32.dp, 32.dp, 12.dp),
                        minHeight = 64.dp,
                    ) { ButtonText("Marcar") }
                }
                if (ui.marks.isEmpty()) {
                    Text(
                        "Puedes bloquear el teléfono: la grabación sigue.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    MarksTable(ui.marks)
                }
            }
            ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
        }
    }
}
