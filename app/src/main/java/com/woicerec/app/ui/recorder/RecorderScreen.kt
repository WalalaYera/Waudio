package com.woicerec.app.ui.recorder

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.woicerec.app.R
import com.woicerec.app.audio.RecState
import com.woicerec.app.audio.RecordingSession
import com.woicerec.app.ui.formatDuration

@Composable
fun RecorderScreen(
    onSaved: () -> Unit,
    vm: RecorderViewModel = viewModel(factory = RecorderViewModel.Factory),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        // La notificación es opcional: sin ese permiso se graba igual.
        if (result[Manifest.permission.RECORD_AUDIO] == true) vm.start()
    }
    LaunchedEffect(Unit) { vm.saved.collect { onSaved() } }
    val onRecord = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) vm.start() else {
            permission.launch(
                buildList {
                    add(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
                }.toTypedArray(),
            )
        }
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(formatDuration(ui.elapsedMs), style = MaterialTheme.typography.displayLarge)
        Text(
            when (ui.state) {
                RecState.IDLE -> "Listo para grabar"
                RecState.RECORDING -> "Grabando"
                RecState.PAUSED -> "En pausa"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(32.dp))
        Waveform(ui.levels, Modifier.fillMaxWidth().height(96.dp))
        // Pendiente: aviso "voz detectada / sonido sin voz" y transcripción en vivo (VAD + ASR streaming).
        Spacer(Modifier.height(48.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ui.state != RecState.IDLE) {
                OutlinedIconButton(
                    onClick = { if (ui.state == RecState.RECORDING) vm.pause() else vm.resume() },
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(
                        painterResource(if (ui.state == RecState.RECORDING) R.drawable.ic_pause else R.drawable.ic_mic),
                        contentDescription = if (ui.state == RecState.RECORDING) "Pausar" else "Reanudar",
                    )
                }
            }
            FilledIconButton(
                onClick = { if (ui.state == RecState.IDLE) onRecord() else vm.stop() },
                modifier = Modifier.size(80.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.error),
            ) {
                Icon(
                    painterResource(if (ui.state == RecState.IDLE) R.drawable.ic_mic else R.drawable.ic_stop),
                    contentDescription = if (ui.state == RecState.IDLE) "Grabar" else "Detener y guardar",
                    modifier = Modifier.size(36.dp),
                )
            }
            if (ui.state != RecState.IDLE) {
                OutlinedIconButton(onClick = vm::mark, modifier = Modifier.size(56.dp)) {
                    Icon(painterResource(R.drawable.ic_flag), contentDescription = "Marcar este momento")
                }
            }
        }
        if (ui.state != RecState.IDLE) {
            Text(
                when (ui.marks.size) {
                    0 -> "Puedes bloquear el teléfono: la grabación sigue."
                    1 -> "1 marca, en ${formatDuration(ui.marks.last())}"
                    else -> "${ui.marks.size} marcas, la última en ${formatDuration(ui.marks.last())}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 16.dp)) }
    }
}

@Composable
private fun Waveform(levels: List<Float>, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val n = RecordingSession.MAX_LEVELS
        val step = size.width / n
        val mid = size.height / 2
        levels.forEachIndexed { i, l ->
            val x = (n - levels.size + i) * step + step / 2
            val h = (l * size.height / 2).coerceAtLeast(2f)
            drawLine(color, Offset(x, mid - h), Offset(x, mid + h), strokeWidth = step * 0.6f, cap = StrokeCap.Round)
        }
    }
}
