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
    FOREST_ORANGE("Bosque y naranjo", "MainActivity", R.drawable.logo_app, R.color.logo_fondo, R.color.logo_color),
    FOREST("Bosque", "LogoBosque", R.drawable.logo_app_bosque, R.color.logo_fondo_bosque, R.color.logo_color_bosque),
    CORAL("Coral", "LogoCoral", R.drawable.logo_app_coral, R.color.logo_fondo_coral, R.color.logo_color_coral),
    OCEAN_CORAL("Océano y coral", "LogoOceanoCoral", R.drawable.logo_app_oceano_coral, R.color.logo_fondo_oceano_coral, R.color.logo_color_oceano_coral),
    INDIGO_AMBER("Índigo y ámbar", "LogoIndigoAmbar", R.drawable.logo_app_indigo_ambar, R.color.logo_fondo_indigo_ambar, R.color.logo_color_indigo_ambar),
    PLUM_MINT("Ciruela y menta", "LogoCiruelaMenta", R.drawable.logo_app_ciruela_menta, R.color.logo_fondo_ciruela_menta, R.color.logo_color_ciruela_menta),
    GRAPHITE("Grafito", "LogoGrafito", R.drawable.logo_app_grafito, R.color.logo_fondo_grafito, R.color.logo_color_grafito),
    AMOLED("Negro y verde", "LogoNegroVerde", R.drawable.logo_app_negro_verde, R.color.logo_fondo_negro_verde, R.color.logo_color_negro_verde),
    LIGHT("Claro", "LogoClaro", R.drawable.logo_app_claro, R.color.logo_fondo_claro, R.color.logo_color_claro);

    private fun isActive(context: Context) =
        when (context.packageManager.getComponentEnabledSetting(component(context, alias))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> this == FOREST_ORANGE
            else -> false
        }

    companion object {
        /** El de las clases: no cambia aunque cambie el identificador de la app. */
        private const val PACKAGE = "com.woicerec.app"

        /**
         * Alias de Bosque y naranjo en 0.15.0, antes de ser el predeterminado. Sigue en el manifiesto
         * para quien lo tenga elegido, y se apaga al elegir cualquier otro.
         */
        internal const val OLD_FOREST_ORANGE = "LogoBosqueNaranjo"

        private fun component(context: Context, alias: String) = ComponentName(context.packageName, "$PACKAGE.$alias")

        /** El ícono activo, según Android: así no se desajusta al restaurar una copia de los ajustes. */
        fun current(context: Context): LogoIcon = entries.firstOrNull { it.isActive(context) } ?: FOREST_ORANGE

        fun apply(context: Context, icon: LogoIcon) {
            // Primero se activa el nuevo: la app nunca queda sin ícono.
            for (alias in listOf(icon.alias) + (entries - icon).map { it.alias } + OLD_FOREST_ORANGE) {
                val state = if (alias == icon.alias) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                context.packageManager.setComponentEnabledSetting(component(context, alias), state, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
