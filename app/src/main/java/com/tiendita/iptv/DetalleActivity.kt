package com.tiendita.iptv

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

private const val MATCH_D = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP_D = ViewGroup.LayoutParams.WRAP_CONTENT

class DetalleActivity : Activity() {
    private var modo = 1
    private lateinit var item: Item
    private lateinit var fondo: ImageView
    private lateinit var titulo: TextView
    private lateinit var meta: TextView
    private lateinit var sinopsis: TextView
    private lateinit var episodiosBox: LinearLayout
    private lateinit var btnFav: TextView
    private var episodios: List<Item> = emptyList()
    private var nombreSerie = ""

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun boton(texto: String, principal: Boolean, accion: () -> Unit): TextView {
        val t: TextView = if (principal) BotonBrillo(this) else TextView(this)
        t.text = texto
        t.textSize = 17f
        t.typeface = Typeface.DEFAULT_BOLD
        t.setTextColor(Color.WHITE)
        t.gravity = Gravity.CENTER
        t.setPadding(dp(22), dp(13), dp(22), dp(13))
        t.setBackgroundResource(if (principal) R.drawable.boton else R.drawable.chip)
        t.isFocusable = true
        t.isClickable = true
        t.setOnClickListener { accion() }
        return t
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        try {
            construir()
        } catch (e: Throwable) {
            try {
                Api.guardarFallo(applicationContext, e)
            } catch (x: Throwable) {
            }
            finish()
        }
    }

    private fun construir() {
        if (Api.base.isEmpty() && !Api.restaurar(this)) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }
        modo = intent.getIntExtra("modo", 1)
        item = Item(
            intent.getStringExtra("id") ?: "",
            intent.getStringExtra("nombre") ?: "",
            intent.getStringExtra("ext") ?: "mp4",
            intent.getStringExtra("img") ?: "",
            intent.getStringExtra("extra") ?: ""
        )
        nombreSerie = item.name
        val movil = resources.configuration.screenWidthDp < 600

        val raiz = FrameLayout(this)
        raiz.setBackgroundColor(Color.parseColor("#070B18"))
        raiz.addView(AuroraView(this), FrameLayout.LayoutParams(MATCH_D, MATCH_D))

        val alto = (resources.displayMetrics.heightPixels * 0.62f).toInt()
        fondo = ImageView(this)
        fondo.scaleType = ImageView.ScaleType.CENTER_CROP
        fondo.alpha = 0.55f
        raiz.addView(fondo, FrameLayout.LayoutParams(MATCH_D, alto))
        val velo = View(this)
        velo.setBackgroundResource(R.drawable.velo_abajo)
        raiz.addView(velo, FrameLayout.LayoutParams(MATCH_D, alto))

        val scroll = ScrollView(this)
        scroll.isFillViewport = true
        scroll.isVerticalScrollBarEnabled = false
        val contenido = LinearLayout(this)
        contenido.orientation = LinearLayout.VERTICAL
        val lado = dp(if (movil) 18 else 48)
        contenido.setPadding(lado, dp(if (movil) 74 else 96), lado, dp(32))
        scroll.addView(contenido, ViewGroup.LayoutParams(MATCH_D, WRAP_D))
        raiz.addView(scroll, FrameLayout.LayoutParams(MATCH_D, MATCH_D))

        val volver = boton("←  Volver", false) { finish() }
        val lpv = FrameLayout.LayoutParams(WRAP_D, WRAP_D, Gravity.TOP or Gravity.START)
        lpv.setMargins(dp(if (movil) 14 else 40), dp(if (movil) 14 else 24), 0, 0)
        raiz.addView(volver, lpv)

        // Portada y titulo
        val fila = LinearLayout(this)
        fila.orientation = LinearLayout.HORIZONTAL
        fila.gravity = Gravity.BOTTOM
        val poster = ImageView(this)
        poster.scaleType = ImageView.ScaleType.CENTER_CROP
        poster.setBackgroundResource(R.drawable.poster_bg)
        poster.outlineProvider = ViewOutlineProvider.BACKGROUND
        poster.clipToOutline = true
        fila.addView(poster, LinearLayout.LayoutParams(dp(if (movil) 112 else 170), dp(if (movil) 168 else 255)))

        val cabeza = LinearLayout(this)
        cabeza.orientation = LinearLayout.VERTICAL
        titulo = TextView(this)
        titulo.text = item.name
        titulo.setTextColor(Color.WHITE)
        titulo.textSize = if (movil) 24f else 32f
        titulo.typeface = Typeface.DEFAULT_BOLD
        titulo.maxLines = 3
        titulo.setShadowLayer(8f, 0f, 2f, Color.BLACK)
        cabeza.addView(titulo)
        meta = TextView(this)
        meta.setTextColor(Color.parseColor("#E6FFFFFF"))
        meta.textSize = 14f
        meta.setPadding(0, dp(8), 0, 0)
        val r = item.extra.toDoubleOrNull()
        if (r != null && r > 0) meta.text = "★ " + item.extra.take(3)
        cabeza.addView(meta)
        val lpc = LinearLayout.LayoutParams(0, WRAP_D, 1f)
        lpc.setMargins(dp(16), 0, 0, 0)
        fila.addView(cabeza, lpc)
        contenido.addView(fila, LinearLayout.LayoutParams(MATCH_D, WRAP_D))

        if (item.img.isNotEmpty()) {
            Imagenes.cargar(poster, item.img, 400)
            Imagenes.cargar(fondo, item.img, 800)
        }

        // Botones
        val botones = LinearLayout(this)
        botones.orientation = LinearLayout.HORIZONTAL
        val ver = boton(if (modo == 1) "▶  Ver ahora" else "▶  Empezar", true) { empezar() }
        botones.addView(ver, LinearLayout.LayoutParams(0, WRAP_D, 1f))
        val esFav = Guardado.favoritos(this, modo).any { it.id == item.id }
        btnFav = boton(if (esFav) "★ En favoritos" else "☆ Favorito", false) { alternar() }
        val lpf = LinearLayout.LayoutParams(0, WRAP_D, 1f)
        lpf.setMargins(dp(10), 0, 0, 0)
        botones.addView(btnFav, lpf)
        val lpb = LinearLayout.LayoutParams(MATCH_D, WRAP_D)
        lpb.topMargin = dp(20)
        contenido.addView(botones, lpb)

        // Sinopsis
        sinopsis = TextView(this)
        sinopsis.setTextColor(Color.parseColor("#CCFFFFFF"))
        sinopsis.textSize = 15f
        sinopsis.setLineSpacing(0f, 1.15f)
        sinopsis.text = "Cargando información..."
        val lps = LinearLayout.LayoutParams(MATCH_D, WRAP_D)
        lps.topMargin = dp(20)
        contenido.addView(sinopsis, lps)

        episodiosBox = LinearLayout(this)
        episodiosBox.orientation = LinearLayout.VERTICAL
        val lpe = LinearLayout.LayoutParams(MATCH_D, WRAP_D)
        lpe.topMargin = dp(12)
        contenido.addView(episodiosBox, lpe)

        setContentView(raiz)
        ver.requestFocus()

        val m = modo
        Thread {
            val d = Api.detalle(m, item.id)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                pintar(d)
            }
        }.start()
    }

    private fun pintar(d: Detalle?) {
        if (d == null) {
            sinopsis.text = "No hay más información de este título."
            return
        }
        val partes = ArrayList<String>()
        val r = (if (d.rating.isNotEmpty()) d.rating else item.extra).toDoubleOrNull()
        if (r != null && r > 0) partes.add("★ " + r.toString().take(3))
        if (d.anio.isNotEmpty()) partes.add(d.anio)
        if (d.duracion.isNotEmpty()) partes.add(d.duracion)
        if (d.genero.isNotEmpty()) partes.add(d.genero)
        if (partes.isNotEmpty()) meta.text = partes.joinToString("  ·  ")
        sinopsis.text = if (d.plot.isNotEmpty()) d.plot else "Sin sinopsis."
        val f = if (d.fondo.isNotEmpty()) d.fondo else d.portada
        if (f.isNotEmpty()) Imagenes.cargar(fondo, f, 900)
        if (d.titulo.isNotEmpty()) {
            titulo.text = d.titulo
            nombreSerie = d.titulo
        }
        if (modo == 2) {
            episodios = d.episodios
            armarEpisodios()
        }
    }

    private fun armarEpisodios() {
        episodiosBox.removeAllViews()
        if (episodios.isEmpty()) {
            val t = TextView(this)
            t.text = "Esta serie no tiene episodios."
            t.setTextColor(Color.parseColor("#99FFFFFF"))
            episodiosBox.addView(t)
            return
        }
        var temporada = ""
        for (e in episodios) {
            val t = e.name.substringBefore(" ")
            if (t != temporada) {
                temporada = t
                val h = TextView(this)
                h.text = "Temporada " + t.removePrefix("T")
                h.setTextColor(Color.parseColor("#FFC83D"))
                h.textSize = 18f
                h.typeface = Typeface.DEFAULT_BOLD
                h.setPadding(0, dp(18), 0, dp(6))
                episodiosBox.addView(h)
            }
            val fila = TextView(this)
            fila.text = e.name.substringAfter(" ")
            fila.setTextColor(Color.WHITE)
            fila.textSize = 15f
            fila.setPadding(dp(14), dp(12), dp(14), dp(12))
            fila.setBackgroundResource(R.drawable.tarjeta_bg)
            fila.isFocusable = true
            fila.isClickable = true
            fila.setOnClickListener { reproducirEpisodio(e) }
            val lp = LinearLayout.LayoutParams(MATCH_D, WRAP_D)
            lp.topMargin = dp(6)
            episodiosBox.addView(fila, lp)
        }
    }

    private fun alternar() {
        val ahora = Guardado.alternarFavorito(this, modo, item)
        btnFav.text = if (ahora) "★ En favoritos" else "☆ Favorito"
        btnFav.animate().scaleX(1.25f).scaleY(1.25f).setDuration(120).withEndAction {
            btnFav.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
        }.start()
    }

    private fun empezar() {
        if (modo == 1) {
            lanzar(Api.urlVod(item.id, item.ext), item.name, 1, item)
        } else if (episodios.isNotEmpty()) {
            reproducirEpisodio(episodios[0])
        }
    }

    private fun reproducirEpisodio(e: Item) {
        val completo = Item(e.id, nombreSerie + " · " + e.name, e.ext, item.img)
        Api.colaEp = episodios
        Api.posEp = episodios.indexOfFirst { it.id == e.id }
        Api.tituloSerie = nombreSerie
        Api.imgSerie = item.img
        lanzar(Api.urlSerie(e.id, e.ext), completo.name, 2, completo)
    }

    private fun lanzar(url: String, titulo: String, modoReg: Int, x: Item) {
        val i = Intent(this, PlayerActivity::class.java)
        i.putExtra("url", url)
        i.putExtra("alt", null as String?)
        i.putExtra("titulo", titulo)
        i.putExtra("vivo", false)
        i.putExtra("modo", modoReg)
        i.putExtra("id", x.id)
        i.putExtra("ext", x.ext)
        i.putExtra("img", x.img)
        startActivity(i)
    }
}
