package com.tiendita.iptv

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration

// Que aparato es: movil, tablet o tele (Android TV, Fire TV, TV box). Se mira el aparato, no solo el ancho de la pantalla:
// un movil puesto en horizontal sigue siendo un movil.
object Aparato {
    enum class Tipo { MOVIL, TABLET, TV }

    fun tipo(ctx: Context): Tipo {
        val pm = ctx.packageManager
        val modo = ctx.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
        val tv = modo == Configuration.UI_MODE_TYPE_TELEVISION ||
            pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            pm.hasSystemFeature("amazon.hardware.fire_tv") ||
            !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
        if (tv) return Tipo.TV
        return if (ctx.resources.configuration.smallestScreenWidthDp >= 600) Tipo.TABLET else Tipo.MOVIL
    }

    // Diseno con barra de abajo y tarjetas pequenas (solo moviles)
    fun compacto(ctx: Context): Boolean = tipo(ctx) == Tipo.MOVIL
}
