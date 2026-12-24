package com.woicerec.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.woicerec.app.ui.BouncyButton
import com.woicerec.app.ui.ButtonText
import com.woicerec.app.ui.CircleButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Textos que las licencias ajenas piden entregar junto con la app. Ver docs/licencias.md. */
private val NOTICES = listOf("avisos.txt", "Archivo-OFL.txt", "onnxruntime-terceros.txt")

@Composable
internal fun LicensesCard() {
    var open by rememberSaveable { mutableStateOf(false) }
    CardTitle("Licencias")
    Note("Autores y licencias de los modelos, las bibliotecas y la letra que usa Waudio.")
    BouncyButton({ open = true }, Modifier.fillMaxWidth().padding(top = 12.dp)) { ButtonText("Ver licencias") }
    if (open) LicensesDialog { open = false }
}

@Composable
private fun LicensesDialog(onClose: () -> Unit) {
    val assets = LocalContext.current.assets
    // Son miles de líneas: por párrafos, la lista solo dibuja los que se ven.
    val paragraphs by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.IO) {
            NOTICES.flatMap { name ->
                assets.open("licencias/$name").bufferedReader().use { it.readText() }
                    .replace("\r\n", "\n").split(Regex("\n\\s*\n")).filter { it.isNotBlank() }
            }
        }
    }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(
                    Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleButton("Volver", onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
                    Text("Licencias", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                }
                LazyColumn(
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(paragraphs) { Text(it.trimEnd(), style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}
