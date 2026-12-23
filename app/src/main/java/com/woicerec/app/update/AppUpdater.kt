package com.woicerec.app.update

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** Una versión publicada, con el APK para teléfonos arm64. */
data class AppRelease(val version: String, val url: String, val bytes: Long, val sha256: String)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: AppRelease) : UpdateState
    data class Downloading(val release: AppRelease, val progress: Float) : UpdateState
    data class Ready(val release: AppRelease, val apk: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Busca versiones nuevas en las Releases de GitHub y descarga el APK. Solo se conecta cuando el
 * usuario lo pide. El SHA-256 detecta descargas dañadas; [ApkVerifier], archivos de otra persona.
 */
class AppUpdater(private val context: Context, private val releasesUrl: String = RELEASES_URL) {

    // El APK de una actualización anterior ya no sirve: libera ~50 MB.
    private val dir = File(context.cacheDir, "updates").also { it.deleteRecursively() }

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    val installedVersion: String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    suspend fun check() {
        val before = _state.value
        if (before is UpdateState.Checking || before is UpdateState.Downloading) return
        _state.value = UpdateState.Checking
        attempt {
            // No se usa /releases/latest porque omite las versiones de prueba.
            val json = open(releasesUrl).inputStream.use { it.readBytes().decodeToString() }
            val newer = newestAfter(installedVersion, parseReleases(json))
            _state.value = if (newer == null) UpdateState.UpToDate else UpdateState.Available(newer)
        }
    }

    suspend fun download() {
        val release = (_state.value as? UpdateState.Available)?.release ?: return
        _state.value = UpdateState.Downloading(release, 0f)
        attempt {
            dir.deleteRecursively()
            dir.mkdirs()
            val apk = File(dir, "Waudio-${release.version}.apk")
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            open(release.url).inputStream.use { input ->
                apk.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        done += n
                        val progress = (done.toFloat() / release.bytes).coerceAtMost(1f)
                        // Una actualización por punto porcentual basta.
                        if (progress - (_state.value as UpdateState.Downloading).progress >= 0.01f) {
                            _state.value = UpdateState.Downloading(release, progress)
                        }
                    }
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (hash != release.sha256) {
                apk.delete()
                throw UpdateException("La descarga llegó dañada. Inténtalo de nuevo.")
            }
            if (!ApkVerifier(context).isOurs(apk)) {
                apk.delete()
                throw UpdateException("La actualización no trae la firma de Waudio y se borró por seguridad. No la instales desde otro lugar.")
            }
            _state.value = UpdateState.Ready(release, apk)
        }
    }

    /** Abre el instalador de Android, que pide el permiso si falta y confirma con el usuario. */
    fun install() {
        val ready = _state.value as? UpdateState.Ready ?: return
        if (!ready.apk.exists()) {
            // Android puede vaciar la caché si falta espacio.
            _state.value = UpdateState.Available(ready.release)
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", ready.apk)
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure {
            Log.w(TAG, "No se pudo abrir el instalador", it)
            _state.value = UpdateState.Failed("No se pudo abrir el instalador de Android.")
        }
    }

    private suspend fun attempt(work: suspend () -> Unit) = withContext(Dispatchers.IO) {
        try {
            work()
        } catch (e: CancellationException) {
            _state.value = UpdateState.Idle
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Falló la actualización", e)
            _state.value = UpdateState.Failed(
                when (e) {
                    is UpdateException -> e.message!!
                    is IOException -> "No se pudo conectar. Revisa tu conexión a internet."
                    else -> "No se pudo leer la lista de versiones."
                },
            )
        }
    }

    private fun open(url: String): HttpURLConnection {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            // Sin esto, Android envía el modelo del teléfono.
            setRequestProperty("User-Agent", "Waudio")
        }
        val code = conn.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            conn.disconnect()
            throw UpdateException("El servidor de versiones respondió con un error ($code).")
        }
        return conn
    }

    private class UpdateException(message: String) : Exception(message)

    companion object {
        private const val TAG = "AppUpdater"

        /** Debe ser un repositorio público: la app no lleva ninguna clave de GitHub. */
        private const val RELEASES_URL = "https://api.github.com/repos/WalalaYera/Waudio/releases?per_page=10"
    }
}

/** Lee la respuesta de GitHub. Omite las versiones sin APK arm64 o sin SHA-256 para verificarlo. */
private fun parseReleases(json: String): List<AppRelease> {
    val list = JSONArray(json)
    return (0 until list.length()).map { list.getJSONObject(it) }.mapNotNull { r ->
        val assets = r.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.getString("name").endsWith("-arm64.apk") }
        val digest = apk?.optString("digest").orEmpty()
        if (apk == null || !digest.startsWith("sha256:")) return@mapNotNull null
        AppRelease(
            version = r.getString("tag_name").removePrefix("v"),
            url = apk.getString("browser_download_url"),
            bytes = apk.getLong("size"),
            sha256 = digest.removePrefix("sha256:"),
        )
    }
}

/** La versión más alta de [releases], si es más nueva que [installed]. */
internal fun newestAfter(installed: String, releases: List<AppRelease>): AppRelease? =
    releases.maxWithOrNull { a, b -> compareVersions(a.version, b.version) }
        ?.takeIf { compareVersions(it.version, installed) > 0 }

/** Compara por números: 0.10.0 es mayor que 0.9.0. */
internal fun compareVersions(a: String, b: String): Int {
    val x = a.split('.').map { it.toIntOrNull() ?: 0 }
    val y = b.split('.').map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(x.size, y.size)) {
        val c = (x.getOrNull(i) ?: 0).compareTo(y.getOrNull(i) ?: 0)
        if (c != 0) return c
    }
    return 0
}
