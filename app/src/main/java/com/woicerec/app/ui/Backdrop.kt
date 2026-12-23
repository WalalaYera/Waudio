package com.woicerec.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.core.content.ContextCompat
import com.woicerec.app.R
import com.woicerec.app.WoiceRecApp
import com.woicerec.app.data.AppBackdrop
import com.woicerec.app.data.BackdropStrength
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Cuánto se nota un patrón. */
internal val BackdropStrength.patternAlpha get() = when (this) {
    BackdropStrength.SOFT -> 0.09f
    BackdropStrength.MEDIUM -> 0.15f
    BackdropStrength.STRONG -> 0.24f
}

/** Cuánto del color de fondo cubre la foto: sin esto, los títulos no se leerían (ver DesignTest). */
internal val BackdropStrength.photoVeil get() = when (this) {
    BackdropStrength.SOFT -> 0.88f
    BackdropStrength.MEDIUM -> 0.77f
    BackdropStrength.STRONG -> 0.66f
}

@get:DrawableRes
private val AppBackdrop.pattern: Int? get() = when (this) {
    AppBackdrop.NONE, AppBackdrop.PHOTO -> null
    AppBackdrop.HOLIDAYS -> R.drawable.pattern_holidays
    AppBackdrop.JAGUAR -> R.drawable.pattern_jaguar
    AppBackdrop.CATS -> R.drawable.pattern_cats
    AppBackdrop.DOGS -> R.drawable.pattern_dogs
}

/** Fondo decorativo detrás de todas las pantallas: un patrón repetido o una foto del usuario. */
@Composable
fun Backdrop(
    backdrop: AppBackdrop,
    strength: BackdropStrength,
    photo: String?,
    modifier: Modifier = Modifier,
    /** Tamaño del patrón; las muestras de Ajustes lo achican. */
    scale: Float = 1f,
) {
    val res = backdrop.pattern
    when {
        res != null -> Pattern(res, strength, scale, modifier)
        backdrop == AppBackdrop.PHOTO && photo != null -> Photo(photo, strength, modifier)
    }
}

@Composable
private fun Pattern(@DrawableRes res: Int, strength: BackdropStrength, scale: Float, modifier: Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    // El azulejo se dibuja una vez y después solo se repite.
    val brush by produceState<ShaderBrush?>(null, res, density, scale) {
        value = withContext(Dispatchers.Default) {
            val drawable = ContextCompat.getDrawable(context, res)!!
            val side = (TILE_DP * density * scale).toInt()
            val tile = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, side, side)
            drawable.draw(Canvas(tile))
            ShaderBrush(ImageShader(tile.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
        }
    }
    val tint = ColorFilter.tint(MaterialTheme.colorScheme.primary)
    Box(modifier.drawBehind { brush?.let { drawRect(it, alpha = strength.patternAlpha, colorFilter = tint) } })
}

@Composable
private fun Photo(name: String, strength: BackdropStrength, modifier: Modifier) {
    val photos = (LocalContext.current.applicationContext as WoiceRecApp).container.backdropPhoto
    val image by produceState<ImageBitmap?>(null, name) { value = photos.load(name)?.asImageBitmap() }
    val veil = MaterialTheme.colorScheme.surface.copy(alpha = strength.photoVeil)
    Box(modifier) {
        image?.let {
            Image(
                it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().drawWithContent { drawContent(); drawRect(veil) },
            )
        }
    }
}

private const val TILE_DP = 240
