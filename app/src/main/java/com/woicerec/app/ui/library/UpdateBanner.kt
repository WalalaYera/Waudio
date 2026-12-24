package com.woicerec.app.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.woicerec.app.ui.BouncyButton
import com.woicerec.app.ui.ButtonText
import com.woicerec.app.ui.GroupGap

/** Aviso de una versión nueva, encontrada al abrir la app. */
@Composable
internal fun UpdateBanner(version: String, onUpdate: () -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
        modifier = Modifier.padding(bottom = 11.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("Hay una versión nueva: $version", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Tus grabaciones se conservan.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(GroupGap)) {
                BouncyButton(onDismiss, Modifier.weight(1f), shape = RoundedCornerShape(24.dp, 10.dp, 10.dp, 24.dp)) {
                    ButtonText("Ahora no")
                }
                BouncyButton(
                    onUpdate,
                    Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp, 24.dp, 24.dp, 10.dp),
                    container = colors.primary,
                    content = colors.onPrimary,
                ) { ButtonText("Actualizar") }
            }
        }
    }
}
