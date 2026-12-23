package com.woicerec.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * La foto de fondo del usuario. Se guarda una copia reducida dentro de la app: así sigue ahí
 * aunque se borre la original, y no lleva los datos de ubicación.
 */
class BackdropPhoto(private val context: Context) {
    private val dir = File(context.filesDir, "backdrop")

    /** Copia la foto y devuelve el nombre del archivo, distinto cada vez para que se note el cambio. */
    suspend fun import(uri: Uri): String = withContext(Dispatchers.IO) {
        val photo = decode(uri)
        dir.mkdirs()
        val file = File(dir, "${System.currentTimeMillis()}.jpg")
        file.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        file.name
    }

    /** Borra las fotos anteriores a [name]. */
    suspend fun keepOnly(name: String) = withContext(Dispatchers.IO) {
        dir.listFiles().orEmpty().filter { it.name != name }.forEach { it.delete() }
    }

    /** null si el archivo ya no está, por ejemplo tras restaurar los ajustes en otro teléfono. */
    suspend fun load(name: String): Bitmap? = withContext(Dispatchers.IO) {
        BitmapFactory.decodeFile(File(dir, name).path)
    }

    private fun decode(uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > MAX_SIDE) {
                    decoder.setTargetSize(
                        (info.size.width * MAX_SIDE / longest).coerceAtLeast(1),
                        (info.size.height * MAX_SIDE / longest).coerceAtLeast(1),
                    )
                }
            }
        }
        fun open() = context.contentResolver.openInputStream(uri) ?: throw IOException("No se pudo abrir la foto")
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, size) }
        val sample = BitmapFactory.Options().apply {
            inSampleSize = (maxOf(size.outWidth, size.outHeight) / MAX_SIDE).coerceAtLeast(1)
        }
        val photo = open().use { BitmapFactory.decodeStream(it, null, sample) } ?: throw IOException("No es una foto")
        // Antes de Android 9 hay que girarla a mano según lo que anotó la cámara.
        val degrees = open().use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }
        if (degrees == 0f) return photo
        return Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, Matrix().apply { postRotate(degrees) }, true)
    }

    private companion object {
        const val MAX_SIDE = 1920
    }
}
