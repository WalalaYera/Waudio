package com.woicerec.app.ui.settings

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.woicerec.app.ui.BouncyButton
import com.woicerec.app.ui.ButtonText

/** Lo que la app necesita que el usuario permita. */
internal enum class AppPermission(
    val title: String,
    val reason: String,
    /** Texto del botón cuando falta. */
    val action: String,
    /** El que Android pregunta con un diálogo; los demás se activan en los ajustes del teléfono. */
    val dialog: String? = null,
) {
    MICROPHONE("Micrófono", "Para grabar.", "Permitir", Manifest.permission.RECORD_AUDIO),
    NOTIFICATIONS(
        "Notificaciones",
        "Para pausar, marcar y detener la grabación sin abrir la app.",
        "Permitir",
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else null,
    ),
    BACKGROUND(
        "Segundo plano sin restricciones",
        "Para que el teléfono no corte grabaciones largas ni transcripciones por ahorrar batería. " +
            "Toca el botón, entra en Batería y elige Sin restricciones.",
        "Abrir los ajustes de la app",
    ),
    INSTALL("Instalar actualizaciones", "Para instalar las versiones nuevas desde Waudio.", "Abrir los ajustes del teléfono"),
    OVERLAY(
        "Mostrar sobre otras apps",
        "Solo si quieres usar la burbuja para grabar. Si Android no te deja activarlo, abre la información de la app " +
            "en los ajustes del teléfono, toca ⋮ y elige Permitir ajustes restringidos.",
        "Abrir los ajustes del teléfono",
    );

    /** Hace falta solo para algo que se activa aparte: no se cuenta entre los que faltan. */
    val optional: Boolean get() = this == OVERLAY

    fun isGranted(context: Context): Boolean = when (this) {
        MICROPHONE -> ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        NOTIFICATIONS -> NotificationManagerCompat.from(context).areNotificationsEnabled()
        BACKGROUND -> context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        INSTALL -> context.packageManager.canRequestPackageInstalls()
        OVERLAY -> Settings.canDrawOverlays(context)
    }

    fun openSettings(context: Context) {
        val app = Uri.fromParts("package", context.packageName, null)
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
        val intent = when (this) {
            // La batería no tiene acceso directo en todas las marcas: está dentro de la ficha de la app.
            MICROPHONE, BACKGROUND -> details
            NOTIFICATIONS ->
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            INSTALL -> Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, app)
            // Desde Android 11 abre la lista de apps, y hay que elegir Waudio.
            OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)
        }
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            context.startActivity(details)
        }
    }
}

/** Estado de [permission]; se vuelve a mirar al regresar de un diálogo o de los ajustes del teléfono. */
@Composable
internal fun isGranted(permission: AppPermission): Boolean {
    val context = LocalContext.current
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return remember(state) { permission.isGranted(context) }
}

@Composable
internal fun permissionsSummary(): String = when (val missing = AppPermission.entries.count { !isGranted(it) && !it.optional }) {
    0 -> "Todo permitido"
    1 -> "Falta 1 por permitir"
    else -> "Faltan $missing por permitir"
}

@Composable
internal fun PermissionCard(permission: AppPermission) {
    val context = LocalContext.current
    val granted = isGranted(permission)
    // Android deja de preguntar tras dos rechazos. Entonces no aparece nada y hay que ir a los ajustes.
    fun canExplain() = permission.dialog != null && context is Activity &&
        ActivityCompat.shouldShowRequestPermissionRationale(context, permission.dialog)
    var couldExplain by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (!allowed && !couldExplain && !canExplain()) permission.openSettings(context)
    }
    CardTitle(permission.title)
    Note(permission.reason)
    if (granted) {
        Row(
            Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.CheckCircle, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Text("Permitido")
        }
    } else {
        BouncyButton(
            {
                // Con el permiso ya dado y las notificaciones apagadas, solo sirven los ajustes.
                val ask = permission.dialog != null &&
                    ContextCompat.checkSelfPermission(context, permission.dialog) != PackageManager.PERMISSION_GRANTED
                if (ask) {
                    couldExplain = canExplain()
                    request.launch(permission.dialog!!)
                } else {
                    permission.openSettings(context)
                }
            },
            Modifier.fillMaxWidth().padding(top = 14.dp),
        ) { ButtonText(permission.action) }
    }
}
