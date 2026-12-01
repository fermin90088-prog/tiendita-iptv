package com.tiendita.iptv

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

// Pantalla que no se puede cerrar: obliga a instalar la version nueva antes de seguir usando la app.
class ActualizacionActivity : Activity() {
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val version = intent.getIntExtra("version", 0)

        val raiz = FrameLayout(this)
        raiz.setBackgroundColor(Color.parseColor("#070B18"))
        raiz.addView(AuroraView(this), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val tarjeta = LinearLayout(this)
        tarjeta.orientation = LinearLayout.VERTICAL
        tarjeta.gravity = Gravity.CENTER_HORIZONTAL
        tarjeta.setBackgroundResource(R.drawable.panel)
        tarjeta.setPadding(dp(26), dp(28), dp(26), dp(24))
        val ancho = Math.min(dp(440), resources.displayMetrics.widthPixels - dp(40))
        raiz.addView(tarjeta, FrameLayout.LayoutParams(ancho, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        val caja = FrameLayout(this)
        caja.addView(AnilloView(this), FrameLayout.LayoutParams(dp(130), dp(130)))
        val logo = ImageView(this)
        logo.setImageResource(R.drawable.marca)
        caja.addView(logo, FrameLayout.LayoutParams(dp(92), dp(92), Gravity.CENTER))
        tarjeta.addView(caja, LinearLayout.LayoutParams(dp(130), dp(130)))

        val titulo = TextView(this)
        titulo.text = "Actualización necesaria"
        titulo.setTextColor(Color.WHITE)
        titulo.textSize = 23f
        titulo.typeface = Typeface.DEFAULT_BOLD
        titulo.gravity = Gravity.CENTER
        titulo.setPadding(0, dp(16), 0, dp(8))
        tarjeta.addView(titulo)

        val texto = TextView(this)
        texto.text = "Para seguir viendo tienes que instalar la versión " + version + " de La Tiendita de Fer. Es rápido y no pierdes nada: tu usuario, tus favoritos y lo que estabas viendo se quedan."
        texto.setTextColor(Color.parseColor("#CCFFFFFF"))
        texto.textSize = 14f
        texto.gravity = Gravity.CENTER
        texto.setLineSpacing(0f, 1.15f)
        tarjeta.addView(texto)

        val barra = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        barra.max = 100
        barra.visibility = View.GONE
        val lpb = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8))
        lpb.topMargin = dp(18)
        tarjeta.addView(barra, lpb)

        val estado = TextView(this)
        estado.setTextColor(Color.parseColor("#FFC83D"))
        estado.textSize = 13f
        estado.gravity = Gravity.CENTER
        estado.setPadding(0, dp(8), 0, 0)
        estado.visibility = View.GONE
        tarjeta.addView(estado)

        val si = BotonBrillo(this)
        si.text = "Actualizar ahora"
        si.textSize = 18f
        si.typeface = Typeface.DEFAULT_BOLD
        si.setTextColor(Color.WHITE)
        si.setBackgroundResource(R.drawable.boton)
        si.setPadding(dp(20), dp(14), dp(20), dp(14))
        si.isFocusable = true
        val lps = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lps.topMargin = dp(22)
        tarjeta.addView(si, lps)

        var bajando = false
        si.setOnClickListener {
            if (!bajando) {
                bajando = true
                barra.visibility = View.VISIBLE
                estado.visibility = View.VISIBLE
                Actualizador.descargar(this, version, { t ->
                    runOnUiThread {
                        estado.text = t
                        if (t.startsWith("Activa") || t.startsWith("Falló") || t.startsWith("No se pudo")) bajando = false
                    }
                }, { p -> runOnUiThread { barra.progress = p } })
            }
        }

        setContentView(raiz)
        si.requestFocus()
    }

    // No se puede salir hacia atras: hay que actualizar
    override fun onBackPressed() {
    }
}
