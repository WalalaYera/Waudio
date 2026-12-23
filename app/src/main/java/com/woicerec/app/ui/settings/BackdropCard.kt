package com.woicerec.app.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.data.AppBackdrop
import com.woicerec.app.data.AppSettings
import com.woicerec.app.ui.Backdrop
import com.woicerec.app.ui.BouncyButton
import com.woicerec.app.ui.ButtonText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Elige el fondo decorativo: un patrón o una foto propia. */
@Composable
internal fun BackdropCard(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val app = LocalContext.current.applicationContext as WoiceRecApp
    // El selector de fotos de Android entrega solo la foto elegida; no hace falta pedir permisos.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) app.appScope.launch {
            val photos = app.container.backdropPhoto
            try {
                val name = photos.import(uri)
                app.container.settings.update { it.copy(backdrop = AppBackdrop.PHOTO, backdropPhoto = name) }
                photos.keepOnly(name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(app, "No se pudo usar esa foto", Toast.LENGTH_LONG).show()
            }
        }
    }
    val pick = {
        // Falla si el teléfono no tiene un selector de fotos.
        runCatching { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            .onFailure { Toast.makeText(app, "No se pudo abrir el selector de fotos", Toast.LENGTH_LONG).show() }
        Unit
    }

    CardTitle("Fondo")
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AppBackdrop.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { b ->
                    Sample(b, s, Modifier.weight(1f)) {
                        if (b == AppBackdrop.PHOTO && s.backdropPhoto == null) pick() else set { it.copy(backdrop = b) }
                    }
                }
            }
        }
    }
    if (s.backdrop == AppBackdrop.PHOTO) {
        BouncyButton(pick, Modifier.fillMaxWidth().padding(top = 12.dp)) { ButtonText("Cambiar foto") }
    }
    if (s.backdrop != AppBackdrop.NONE) {
        Column(Modifier.padding(top = 18.dp)) {
            // Copia local: guardar toma un instante y el control no debe saltar mientras se arrastra.
            var strength by remember { mutableFloatStateOf(s.backdropStrength) }
            CardTitle("Intensidad del fondo: ${(strength * 100).roundToInt()}%")
            Slider(
                value = strength,
                onValueChange = { v ->
                    strength = v
                    set { it.copy(backdropStrength = v) }
                },
                modifier = Modifier.semantics { contentDescription = "Intensidad del fondo" },
            )
        }
    }
}

@Composable
private fun Sample(b: AppBackdrop, s: AppSettings, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val selected = b == s.backdrop
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .clip(shape)
            .background(colors.surfaceContainerHigh)
            .border(3.dp, if (selected) colors.primary else Color.Transparent, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(14.dp)).background(colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            // Más marcado que en la app: en una muestra tan chica casi no se vería.
            Backdrop(b, 0.9f, s.backdropPhoto, Modifier.fillMaxSize(), scale = 0.75f)
            if (b == AppBackdrop.PHOTO && s.backdropPhoto == null) Icon(Icons.Filled.Add, null)
        }
        Text(
            b.label,
            fontSize = 14.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

private val AppBackdrop.label get() = when (this) {
    AppBackdrop.NONE -> "Liso"
    AppBackdrop.HOLIDAYS -> "Fiestas"
    AppBackdrop.JAGUAR -> "Jaguar"
    AppBackdrop.CATS -> "Gatitos"
    AppBackdrop.DOGS -> "Perritos"
    AppBackdrop.PHOTO -> "Tu foto"
}
