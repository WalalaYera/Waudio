package com.woicerec.app.logo

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.woicerec.app.AppActivity
import com.woicerec.app.R

/** Acceso a la app en la pantalla de inicio, con el logo en cualquier color. */
object LogoShortcut {
    private const val ID = "logo"

    enum class Result { REQUESTED, UPDATED, UNSUPPORTED }

    /** Pide a Android agregar el acceso, que el usuario confirma; si ya está puesto, le cambia los colores. */
    fun put(context: Context, back: Int, string: Int): Result {
        val shortcut = ShortcutInfoCompat.Builder(context, ID)
            .setShortLabel(context.getString(R.string.app_name))
            .setIcon(IconCompat.createWithAdaptiveBitmap(draw(context, back, string)))
            .setIntent(
                Intent(Intent.ACTION_MAIN, null, context, AppActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
            .build()
        val pinned = ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED)
        return when {
            pinned.any { it.id == ID } && ShortcutManagerCompat.updateShortcuts(context, listOf(shortcut)) -> Result.UPDATED
            ShortcutManagerCompat.isRequestPinShortcutSupported(context) &&
                ShortcutManagerCompat.requestPinShortcut(context, shortcut, null) -> Result.REQUESTED
            else -> Result.UNSUPPORTED
        }
    }

    /** El logo cuadrado y a sangre, sin el margen de los íconos adaptables. */
    fun cover(context: Context, back: Int, string: Int): Bitmap {
        val side = 320
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(back)
        ContextCompat.getDrawable(context, R.drawable.logo_monocromo)!!.mutate().run {
            setTint(string)
            // Se ven 72 de los 108 de su lienzo.
            setBounds(-side / 4, -side / 4, side + side / 4, side + side / 4)
            draw(canvas)
        }
        return bitmap
    }

    /** Lienzo de ícono adaptable: 108 dp, del que cada teléfono muestra la parte central. */
    internal fun draw(context: Context, back: Int, string: Int): Bitmap {
        val side = (108 * context.resources.displayMetrics.density).toInt()
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(back)
        ContextCompat.getDrawable(context, R.drawable.logo_monocromo)!!.mutate().run {
            setTint(string)
            setBounds(0, 0, side, side)
            draw(canvas)
        }
        return bitmap
    }
}
