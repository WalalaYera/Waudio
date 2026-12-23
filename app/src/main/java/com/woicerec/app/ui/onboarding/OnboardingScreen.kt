package com.woicerec.app.ui.onboarding

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.woicerec.app.R
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.data.AppSettings
import com.woicerec.app.ml.ModelManager
import com.woicerec.app.ml.ModelState
import com.woicerec.app.ui.ModelCard
import kotlinx.coroutines.launch

/** [icon] null muestra el logo de la app. */
private data class Page(val icon: (@Composable () -> Painter)?, val title: String, val points: List<String>)

private val pages = listOf(
    Page(
        null,
        "Bienvenido a Waudio",
        listOf(
            "Graba audio y lo convierte en texto, frase por frase.",
            "La divide en frases y te deja saltar a cualquier momento tocando una.",
            "Todo se procesa en tu teléfono: el audio no se envía a internet.",
        ),
    ),
    Page(
        { painterResource(R.drawable.ic_mic) },
        "Grabar",
        listOf(
            "Abajo, en el centro, está el botón Grabar.",
            "Toca el botón grande para empezar: las ondas que lo rodean muestran que te está escuchando. Puedes pausar, marcar momentos y bloquear el teléfono: la grabación sigue.",
            "Al detener, la grabación se guarda y se transcribe sola.",
        ),
    ),
    Page(
        { painterResource(R.drawable.ic_library) },
        "Biblioteca",
        listOf(
            "Abajo a la izquierda están todas tus grabaciones.",
            "La flechita muestra un resumen y las opciones Favorita, Renombrar y Borrar.",
            "Arriba puedes buscar, también dentro de lo que se dijo.",
            "Con el botón de arriba a la derecha, o desde Compartir en otra app, agregas audios de WhatsApp o reuniones.",
        ),
    ),
    Page(
        { rememberVectorPainter(Icons.Filled.PlayArrow) },
        "Escuchar",
        listOf(
            "Toca una grabación para abrirla.",
            "Toca una frase para saltar a ese momento; mantenla presionada para copiarla o corregirla.",
            "\"Solo voz\" se salta los silencios y ruidos.",
        ),
    ),
    Page(
        { rememberVectorPainter(Icons.Filled.Settings) },
        "Ajustes",
        listOf(
            "Abajo a la derecha: colores, tamaño y tipo de letra, calidad de grabación e idioma.",
            "Ahí también se descargan o eliminan los modelos.",
        ),
    ),
)

/** Tutorial deslizable del primer inicio. La última página ofrece descargar los modelos. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen() {
    val app = LocalContext.current.applicationContext as WoiceRecApp
    val scope = rememberCoroutineScope()
    val total = pages.size + 1
    val pager = rememberPagerState { total }
    val finish: () -> Unit = { app.appScope.launch { app.container.settings.update { it.copy(onboardingDone = true) } } }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.End) {
            if (pager.currentPage < total - 1) {
                TextButton(onClick = { scope.launch { pager.animateScrollToPage(total - 1) } }) { Text("Saltar") }
            } else {
                Spacer(Modifier.height(48.dp))
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { i ->
            if (i < pages.size) InfoPage(pages[i]) else ModelPage()
        }
        Dots(pager, total)
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pager.currentPage > 0) {
                TextButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }) {
                    Text("Atrás")
                }
            } else {
                Spacer(Modifier.size(1.dp))
            }
            if (pager.currentPage < total - 1) {
                Button(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) {
                    Text("Siguiente")
                }
            } else {
                Button(onClick = finish) { Text("Empezar") }
            }
        }
    }
}

@Composable
private fun InfoPage(page: Page) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (page.icon == null) Logo() else Box(
            Modifier.size(112.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                page.icon(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(56.dp),
            )
        }
        Spacer(Modifier.height(32.dp))
        Text(page.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        page.points.forEach {
            Text(
                it,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp),
            )
        }
    }
}

/** El ícono de la app. Su lienzo tiene un margen que cada teléfono recorta: se ven 72 de 108. */
@Composable
private fun Logo() {
    Box(Modifier.size(128.dp).background(colorResource(R.color.ic_launcher_background), RoundedCornerShape(32.dp)).clip(RoundedCornerShape(32.dp)), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(192.dp))
    }
}

/** Última página: descargar los modelos ahora o dejarlo para después. */
@Composable
private fun ModelPage() {
    val container = (LocalContext.current.applicationContext as WoiceRecApp).container
    // El modelo elegido en Ajustes: importa al repetir el tutorial.
    val settings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
    val model = ModelManager.forAsr(settings.asrModel)
    val state by container.models.state(model).collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(96.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_download),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(48.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        Text("Descarga el modelo de transcripción", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            "Para convertir el audio en texto, la app necesita un modelo de inteligencia artificial que " +
                "funciona dentro del teléfono. Se descarga una sola vez; después no usa internet.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        ModelCard(model, "Necesario para transcribir.")
        Spacer(Modifier.height(8.dp))
        Text(
            when (state) {
                is ModelState.Downloading -> "Puedes tocar Empezar: la descarga sigue mientras usas la app."
                ModelState.Ready -> "Listo. Ya puedes transcribir."
                else -> "Si prefieres hacerlo después, lo encuentras en Ajustes → Transcripción. " +
                    "Mientras tanto puedes grabar igual."
            },
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Dots(pager: PagerState, total: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        repeat(total) { i ->
            Box(
                Modifier
                    .padding(4.dp)
                    .size(if (i == pager.currentPage) 10.dp else 8.dp)
                    .background(
                        if (i == pager.currentPage) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        CircleShape,
                    ),
            )
        }
    }
}
