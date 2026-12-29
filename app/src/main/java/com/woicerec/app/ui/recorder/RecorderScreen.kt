package com.woicerec.app.ui.recorder

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.woicerec.app.audio.RecState
import com.woicerec.app.ui.BigTitle
import com.woicerec.app.ui.BouncyButton
import com.woicerec.app.ui.ButtonText
import com.woicerec.app.ui.GroupGap
import com.woicerec.app.ui.cappedSp
import com.woicerec.app.ui.formatDuration
import com.woicerec.app.ui.settings.AppPermission
import com.woicerec.app.ui.settings.isGranted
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
    // Lo que se quería hacer cuando faltaba un permiso.
    var afterRequest by remember { mutableStateOf({}) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // La notificación es opcional: sin ese permiso se graba igual.
        if (granted(Manifest.permission.RECORD_AUDIO)) afterRequest()
    }
    LaunchedEffect(Unit) { vm.saved.collect { onSaved() } }
    fun withPermissions(action: () -> Unit) {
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
        if (missing.isEmpty()) {
            action()
        } else {
            afterRequest = action
            request.launch(missing.toTypedArray())
        }
    }

    val bubbleOpen by vm.bubbleOpen.collectAsStateWithLifecycle()
    val canOverlay = isGranted(AppPermission.OVERLAY)
    var explainOverlay by rememberSaveable { mutableStateOf(false) }
    // Se fue a los ajustes del teléfono a dar el permiso: al volver, la burbuja se abre sola.
    var waitingOverlay by rememberSaveable { mutableStateOf(false) }
    val resumed = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value == Lifecycle.State.RESUMED
    LaunchedEffect(resumed) {
        if (resumed && waitingOverlay) {
            waitingOverlay = false
            if (canOverlay) vm.openBubble()
        }
    }
    if (explainOverlay) {
        OverlayDialog(
            onConfirm = {
                explainOverlay = false
                waitingOverlay = true
                AppPermission.OVERLAY.openSettings(context)
            },
            onDismiss = { explainOverlay = false },
        )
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
                    if (!recording) "En pausa" else if (ui.silenced) "Sin sonido" else "Grabando",
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        // Al crecer empuja el botón hacia abajo; el resorte lo hace llegar con un leve rebote.
        Box(Modifier.fillMaxWidth().animateContentSize(spring(dampingRatio = 0.5f, stiffness = 300f))) {
            if (ui.marks.isNotEmpty()) MarksTable(ui.marks, Modifier.padding(top = 12.dp))
        }
        RecordButton(
            state = ui.state,
            level = ui.levels.lastOrNull() ?: 0f,
            voice = voice,
            onClick = { if (idle) withPermissions(vm::start) else vm.stop() },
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
                BouncyButton({
                    if (bubbleOpen) {
                        vm.closeBubble()
                    } else {
                        withPermissions { if (canOverlay) vm.openBubble() else explainOverlay = true }
                    }
                }) { ButtonText(if (bubbleOpen) "Cerrar burbuja" else "Abrir burbuja", Modifier.padding(horizontal = 16.dp)) }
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
                Text(
                    "Puedes bloquear el teléfono: la grabación sigue.",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
            val warning = when {
                ui.silenced -> "Otra app usa el micrófono o está bloqueado. La grabación sigue, pero en silencio."
                !idle && ui.minutesLeft < 15 -> spaceLeft(ui.minutesLeft) + " Al llegar al límite se detiene y se guarda."
                !idle && ui.silencedMs > 0 -> "El micrófono estuvo en silencio ${formatDuration(ui.silencedMs)}."
                idle && ui.error == null -> settings?.let { s ->
                    remember(s, ui.state) { vm.minutesLeft(s) }.takeIf { it < 60 }?.let(::spaceLeft)
                }
                else -> null
            }
            warning?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
            ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun OverlayDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Burbuja para grabar") },
        text = {
            Text(
                "Para verla encima de otras apps, activa Waudio en Mostrar sobre otras apps. Se hace una sola vez.\n\n" +
                    "Si Android no te deja, abre la información de la app en los ajustes del teléfono, toca ⋮ y elige " +
                    "Permitir ajustes restringidos.",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Abrir los ajustes") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

private fun spaceLeft(minutes: Int) = when {
    minutes < 1 -> "No queda espacio para grabar. Libera espacio o vacía la papelera."
    minutes == 1 -> "Queda espacio para 1 minuto de grabación."
    else -> "Queda espacio para unos $minutes minutos de grabación."
}
