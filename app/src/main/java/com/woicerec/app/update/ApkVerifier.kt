package com.woicerec.app.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.security.MessageDigest

/**
 * Comprueba que un APK descargado sea una actualización de esta app. Android solo compara firmas
 * cuando el paquete ya está instalado: un APK con otro nombre interno se instalaría como app nueva,
 * y quien robara la cuenta de GitHub podría disfrazarlo de Waudio.
 */
internal class ApkVerifier(private val context: Context) {

    /** Ante cualquier duda responde false. */
    fun isOurs(apk: File): Boolean {
        val pm = context.packageManager
        val update = pm.getPackageArchiveInfo(apk.path, FLAGS) ?: return false
        val installed = pm.getPackageInfo(context.packageName, FLAGS)
        return isTrustedUpdate(
            packageName = context.packageName,
            signers = installed.signers(withHistory = false),
            updatePackage = update.packageName,
            updateSigners = update.signers(withHistory = true),
        )
    }

    /** SHA-256 de los certificados. Con [withHistory], también los que tuvo antes de cambiar de llave. */
    @Suppress("DEPRECATION")
    private fun PackageInfo.signers(withHistory: Boolean): Set<String> {
        val modern = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            signingInfo?.let {
                if (withHistory && !it.hasMultipleSigners()) it.signingCertificateHistory else it.apkContentsSigners
            }
        } else {
            null
        }
        // Si el sistema no entrega el dato moderno, el clásico también viene verificado.
        val certificates: Array<Signature>? = modern?.takeIf { it.isNotEmpty() } ?: signatures
        return certificates.orEmpty().mapTo(mutableSetOf()) { c ->
            MessageDigest.getInstance("SHA-256").digest(c.toByteArray()).joinToString("") { "%02x".format(it) }
        }
    }

    private companion object {
        // Android 9 solo lee la firma de un archivo si además se pide GET_SIGNATURES.
        @Suppress("DEPRECATION")
        val FLAGS = PackageManager.GET_SIGNATURES or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0
    }
}

/**
 * La actualización debe ser del mismo paquete y traer la firma de la app instalada. [updateSigners]
 * incluye las llaves anteriores, para que un cambio de llave bien hecho siga siendo válido.
 */
internal fun isTrustedUpdate(
    packageName: String,
    signers: Set<String>,
    updatePackage: String?,
    updateSigners: Set<String>,
): Boolean = updatePackage == packageName && signers.isNotEmpty() && updateSigners.containsAll(signers)
