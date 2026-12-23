package com.woicerec.app.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.woicerec.app.data.TextMatch

/**
 * Barra para buscar en la transcripción abierta. Reemplaza al encabezado.
 * [current] es la posición de la coincidencia elegida, desde 0.
 */
@Composable
internal fun TranscriptSearchBar(
    query: String,
    current: Int,
    total: Int,
    onQuery: (String) -> Unit,
    /** -1 va a la coincidencia anterior y 1 a la siguiente. */
    onStep: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler(onBack = onClose)
    val box = MaterialTheme.colorScheme.surfaceContainerHigh
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text("Buscar", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = if (query.isBlank()) {
                null
            } else {
                {
                    Text(
                        if (total == 0) "0" else "${current + 1}/$total",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        modifier = Modifier.padding(end = 16.dp).semantics {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription =
                                if (total == 0) "Sin coincidencias" else "Coincidencia ${current + 1} de $total"
                        },
                    )
                }
            },
            singleLine = true,
            shape = CircleShape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            // Como en un navegador: buscar guarda el teclado y se sigue con las flechas.
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = box,
                unfocusedContainerColor = box,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.weight(1f).focusRequester(focus),
        )
        IconButton(onClick = { onStep(-1) }, enabled = total > 0) {
            Icon(Icons.Filled.KeyboardArrowUp, "Coincidencia anterior")
        }
        IconButton(onClick = { onStep(1) }, enabled = total > 0) {
            Icon(Icons.Filled.KeyboardArrowDown, "Coincidencia siguiente")
        }
        IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Cerrar la búsqueda") }
    }
}

/** Marca [matches] en [text]; [current] se destaca más. [active] indica que la burbuja lleva el color principal. */
@Composable
internal fun highlight(text: String, matches: List<TextMatch>, current: TextMatch?, active: Boolean): AnnotatedString {
    if (matches.isEmpty()) return AnnotatedString(text)
    val colors = MaterialTheme.colorScheme
    val other = SpanStyle(background = colors.primaryContainer, color = colors.onPrimaryContainer)
    val chosen = SpanStyle(
        background = if (active) colors.onPrimary else colors.primary,
        color = if (active) colors.primary else colors.onPrimary,
        fontWeight = FontWeight.Bold,
    )
    return buildAnnotatedString {
        append(text)
        for (m in matches) {
            // El texto pudo editarse justo antes de recalcular las coincidencias.
            if (m.end <= text.length) addStyle(if (m == current) chosen else other, m.start, m.end)
        }
    }
}
