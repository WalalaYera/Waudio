package com.woicerec.app.logo

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.woicerec.app.R

/**
 * Íconos que puede tener la app. Android no deja crear uno con cualquier color: solo alternar entre
 * los que vienen en el APK, cada uno con su alias en el manifiesto. Los genera herramientas/logo.py.
 */
enum class LogoIcon(
    val label: String,
    internal val alias: String,
    @DrawableRes val icon: Int,
    @ColorRes val back: Int,
    @ColorRes val string: Int,
) {
    FOREST("Bosque", "MainActivity", R.drawable.logo_app, R.color.logo_fondo, R.color.logo_color),
    FOREST_ORANGE("Bosque y naranjo", "LogoBosqueNaranjo", R.drawable.logo_app_bosque_naranjo, R.color.logo_fondo_bosque_naranjo, R.color.logo_color_bosque_naranjo),
    CORAL("Coral", "LogoCoral", R.drawable.logo_app_coral, R.color.logo_fondo_coral, R.color.logo_color_coral),
    OCEAN_CORAL("Océano y coral", "LogoOceanoCoral", R.drawable.logo_app_oceano_coral, R.color.logo_fondo_oceano_coral, R.color.logo_color_oceano_coral),
    INDIGO_AMBER("Índigo y ámbar", "LogoIndigoAmbar", R.drawable.logo_app_indigo_ambar, R.color.logo_fondo_indigo_ambar, R.color.logo_color_indigo_ambar),
    PLUM_MINT("Ciruela y menta", "LogoCiruelaMenta", R.drawable.logo_app_ciruela_menta, R.color.logo_fondo_ciruela_menta, R.color.logo_color_ciruela_menta),
    GRAPHITE("Grafito", "LogoGrafito", R.drawable.logo_app_grafito, R.color.logo_fondo_grafito, R.color.logo_color_grafito),
    AMOLED("Negro y verde", "LogoNegroVerde", R.drawable.logo_app_negro_verde, R.color.logo_fondo_negro_verde, R.color.logo_color_negro_verde),
    LIGHT("Claro", "LogoClaro", R.drawable.logo_app_claro, R.color.logo_fondo_claro, R.color.logo_color_claro);

    private fun component(context: Context) = ComponentName(context.packageName, "$PACKAGE.$alias")

    private fun isActive(context: Context) =
        when (context.packageManager.getComponentEnabledSetting(component(context))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> this == FOREST
            else -> false
        }

    companion object {
        /** El de las clases: no cambia aunque cambie el identificador de la app. */
        private const val PACKAGE = "com.woicerec.app"

        /** El ícono activo, según Android: así no se desajusta al restaurar una copia de los ajustes. */
        fun current(context: Context): LogoIcon = entries.firstOrNull { it.isActive(context) } ?: FOREST

        fun apply(context: Context, icon: LogoIcon) {
            // Primero se activa el nuevo: la app nunca queda sin ícono.
            for (i in listOf(icon) + (entries - icon)) {
                val state = if (i == icon) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                context.packageManager.setComponentEnabledSetting(i.component(context), state, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
