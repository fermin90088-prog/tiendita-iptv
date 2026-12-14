package com.tiendita.iptv

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

private const val MI = ViewGroup.LayoutParams.MATCH_PARENT
private const val WI = ViewGroup.LayoutParams.WRAP_CONTENT

// Pantalla de inicio: destacado grande que va cambiando y filas de peliculas, series y canales.
class InicioActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(3)
    private var movil = true
    private var lado = 0
    private lateinit var filas: LinearLayout
    private lateinit var fondoA: ImageView
    private lateinit var fondoB: ImageView
    private var frenteA = true
    private lateinit var textoHero: LinearLayout
    private lateinit var heroTitulo: TextView
    private lateinit var heroMeta: TextView
    private lateinit var heroPlot: TextView
    private lateinit var heroPill: TextView
    private lateinit var btnVer: TextView
    private lateinit var puntos: LinearLayout
    private lateinit var bloqueSeguir: LinearLayout
    private lateinit var rowSeguir: LinearLayout
    private lateinit var bloqueFav: LinearLayout
    private lateinit var rowFav: LinearLayout
    private val destacados = ArrayList<Pair<Item, Int>>()
    private var heroIdx = -1
    private var top10Hecho = false
    private val fondos = HashMap<String, String>()
    private val plots = HashMap<String, String>()

    private val rotar = object : Runnable {
        override fun run() {
            if (isFinishing) return
            if (destacados.size > 1) mostrarHero((heroIdx + 1) % destacados.size)
            h.postDelayed(this, 7000)
        }
    }

    // En el movil, al inclinarlo el fondo del destacado se desplaza un poco (efecto profundidad)
    private var sm: SensorManager? = null
    private var movX = 0f
    private val inclinacion = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            if (!::fondoA.isInitialized) return
            val destino = (-e.values[0] * dp(3)).coerceIn(-dp(18).toFloat(), dp(18).toFloat())
            movX += (destino - movX) * 0.06f
            fondoA.translationX = movX
            fondoB.translationX = movX
        }

        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    }

    private fun registrarInclinacion() {
        try {
            val manager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
            sm = manager
            val s = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
            manager.registerListener(inclinacion, s, SensorManager.SENSOR_DELAY_UI)
        } catch (e: Throwable) {
        }
    }

    private fun pararInclinacion() {
        try {
            sm?.unregisterListener(inclinacion)
        } catch (e: Throwable) {
        }
    }

    private class Fila(val bloque: LinearLayout, val fila: LinearLayout)

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun boton(texto: String, principal: Boolean, accion: () -> Unit): TextView {
        val t: TextView = if (principal) BotonBrillo(this) else TextView(this)
        t.text = texto
        t.textSize = if (movil) 15f else 17f
        t.typeface = Typeface.DEFAULT_BOLD
        t.setTextColor(Color.WHITE)
        t.gravity = Gravity.CENTER
        t.setPadding(dp(if (movil) 18 else 26), dp(if (movil) 11 else 13), dp(if (movil) 18 else 26), dp(if (movil) 11 else 13))
        t.setBackgroundResource(if (principal) R.drawable.boton else R.drawable.chip)
        t.minimumHeight = dp(if (movil) 48 else 52)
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
            // Si el inicio no se puede dibujar en este aparato, se abre la pantalla de explorar
            startActivity(Intent(this, BrowseActivity::class.java))
            finish()
        }
    }

    private fun construir() {
        if (Api.base.isEmpty() && !Api.restaurar(this)) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }
        movil = Aparato.compacto(this)
        lado = dp(if (movil) 16 else 44)

        val raiz = FrameLayout(this)
        raiz.setBackgroundColor(Color.parseColor("#070B18"))
        raiz.addView(AuroraView(this), FrameLayout.LayoutParams(MI, MI))

        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        scroll.addView(col, ViewGroup.LayoutParams(MI, WI))
        raiz.addView(scroll, FrameLayout.LayoutParams(MI, MI))

        // ---- Destacado ----
        val altoHero = (resources.displayMetrics.heightPixels * (if (movil) 0.6f else 0.74f)).toInt()
        val hero = FrameLayout(this)
        col.addView(hero, LinearLayout.LayoutParams(MI, altoHero))
        fondoA = ImageView(this)
        fondoA.scaleType = ImageView.ScaleType.CENTER_CROP
        fondoB = ImageView(this)
        fondoB.scaleType = ImageView.ScaleType.CENTER_CROP
        fondoB.alpha = 0f
        hero.addView(fondoA, FrameLayout.LayoutParams(MI, MI))
        hero.addView(fondoB, FrameLayout.LayoutParams(MI, MI))
        val veloAbajo = View(this)
        veloAbajo.setBackgroundResource(R.drawable.velo_abajo)
        hero.addView(veloAbajo, FrameLayout.LayoutParams(MI, MI))
        val veloArriba = View(this)
        veloArriba.setBackgroundResource(R.drawable.velo_arriba)
        hero.addView(veloArriba, FrameLayout.LayoutParams(MI, dp(130), Gravity.TOP))

        textoHero = LinearLayout(this)
        textoHero.orientation = LinearLayout.VERTICAL
        textoHero.setPadding(lado, 0, lado, dp(if (movil) 22 else 38))

        heroPill = TextView(this)
        heroPill.text = "DESTACADO"
        heroPill.setTextColor(Color.WHITE)
        heroPill.textSize = 11f
        heroPill.typeface = Typeface.DEFAULT_BOLD
        heroPill.setPadding(dp(12), dp(4), dp(12), dp(4))
        heroPill.setBackgroundResource(R.drawable.pill)
        textoHero.addView(heroPill, LinearLayout.LayoutParams(WI, WI))

        heroTitulo = TextView(this)
        heroTitulo.setTextColor(Color.WHITE)
        heroTitulo.textSize = if (movil) 30f else 44f
        heroTitulo.typeface = Typeface.DEFAULT_BOLD
        heroTitulo.maxLines = 2
        heroTitulo.ellipsize = TextUtils.TruncateAt.END
        heroTitulo.setShadowLayer(10f, 0f, 2f, Color.BLACK)
        heroTitulo.setPadding(0, dp(10), 0, 0)
        textoHero.addView(heroTitulo)

        heroMeta = TextView(this)
        heroMeta.setTextColor(Color.parseColor("#FFFFC83D"))
        heroMeta.textSize = 15f
        heroMeta.typeface = Typeface.DEFAULT_BOLD
        heroMeta.setPadding(0, dp(6), 0, 0)
        textoHero.addView(heroMeta)

        heroPlot = TextView(this)
        heroPlot.setTextColor(Color.parseColor("#D9FFFFFF"))
        heroPlot.textSize = 14f
        heroPlot.maxLines = if (movil) 2 else 3
        heroPlot.ellipsize = TextUtils.TruncateAt.END
        heroPlot.setLineSpacing(0f, 1.1f)
        heroPlot.setPadding(0, dp(8), 0, 0)
        if (!movil) heroPlot.maxWidth = dp(620)
        textoHero.addView(heroPlot)

        val botones = LinearLayout(this)
        botones.orientation = LinearLayout.HORIZONTAL
        btnVer = boton("▶  Ver ahora", true) { verDestacado() }
        botones.addView(btnVer)
        val btnInfo = boton("ℹ  Más info", false) { infoDestacado() }
        val lpi = LinearLayout.LayoutParams(WI, WI)
        lpi.setMargins(dp(10), 0, 0, 0)
        botones.addView(btnInfo, lpi)
        val lpb = LinearLayout.LayoutParams(WI, WI)
        lpb.topMargin = dp(16)
        textoHero.addView(botones, lpb)

        puntos = LinearLayout(this)
        puntos.orientation = LinearLayout.HORIZONTAL
        puntos.gravity = Gravity.CENTER_VERTICAL
        val lpp = LinearLayout.LayoutParams(WI, WI)
        lpp.topMargin = dp(16)
        textoHero.addView(puntos, lpp)

        hero.addView(textoHero, FrameLayout.LayoutParams(MI, WI, Gravity.BOTTOM))

        // ---- Filas ----
        filas = LinearLayout(this)
        filas.orientation = LinearLayout.VERTICAL
        filas.setPadding(0, 0, 0, dp(if (movil) 110 else 40))
        col.addView(filas, LinearLayout.LayoutParams(MI, WI))

        val aw = anchoTarjeta(1)
        val ah = altoTarjeta(1)
        val seguir = nuevaFila("▶  Seguir viendo", aw, ah, false)
        bloqueSeguir = seguir.bloque
        rowSeguir = seguir.fila
        bloqueSeguir.visibility = View.GONE
        filas.addView(bloqueSeguir)
        val favs = nuevaFila("★  Mis favoritos", aw, ah, false)
        bloqueFav = favs.bloque
        rowFav = favs.fila
        bloqueFav.visibility = View.GONE
        filas.addView(bloqueFav)

        // ---- Cabecera encima del destacado ----
        val cab = LinearLayout(this)
        cab.orientation = LinearLayout.HORIZONTAL
        cab.gravity = Gravity.CENTER_VERTICAL
        cab.setPadding(lado, dp(12), lado, 0)
        val logo = ImageView(this)
        logo.setImageResource(R.drawable.marca)
        cab.addView(logo, LinearLayout.LayoutParams(dp(if (movil) 38 else 46), dp(if (movil) 38 else 46)))
        val nombre = ImageView(this)
        nombre.setImageResource(R.drawable.nombre)
        val lpn = LinearLayout.LayoutParams(dp(if (movil) 130 else 150), dp(if (movil) 26 else 30))
        lpn.setMargins(dp(10), 0, dp(20), 0)
        cab.addView(nombre, lpn)
        if (!movil) {
            val etiquetas = listOf("TV en vivo", "Películas", "Series")
            for (i in etiquetas.indices) {
                val c = boton(etiquetas[i], false) { abrirBrowse(i, false) }
                val lpc = LinearLayout.LayoutParams(WI, WI)
                lpc.setMargins(dp(4), 0, dp(4), 0)
                cab.addView(c, lpc)
            }
            if (Api.megazordDisponible()) {
                val cm = boton("Lista Megazord", false) { abrirMega() }
                val lpm = LinearLayout.LayoutParams(WI, WI)
                lpm.setMargins(dp(4), 0, dp(4), 0)
                cab.addView(cm, lpm)
            }
        }
        cab.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val btnBuscar = boton("🔍", false) { abrirBrowse(1, true) }
        cab.addView(btnBuscar)
        val btnSalir = boton("Salir", false) {
            Api.logout(this)
            val i = Intent(this, MainActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            ir(i)
            finish()
        }
        val lps = LinearLayout.LayoutParams(WI, WI)
        lps.setMargins(dp(8), 0, 0, 0)
        cab.addView(btnSalir, lps)
        raiz.addView(cab, FrameLayout.LayoutParams(MI, WI, Gravity.TOP))

        // ---- Barra de abajo (movil) ----
        if (movil) {
            val nav = LinearLayout(this)
            nav.orientation = LinearLayout.HORIZONTAL
            nav.setBackgroundResource(R.drawable.nav_bg)
            nav.setPadding(dp(6), dp(8), dp(6), dp(10))
            val tabs = listOf("🏠" to "Inicio", "📺" to "TV", "🎬" to "Películas", "🍿" to "Series") + (if (Api.megazordDisponible()) listOf("📡" to "Megazord") else emptyList())
            for (i in tabs.indices) {
                val c = LinearLayout(this)
                c.orientation = LinearLayout.VERTICAL
                c.gravity = Gravity.CENTER
                c.setPadding(0, dp(4), 0, dp(4))
                val ic = TextView(this)
                ic.text = tabs[i].first
                ic.textSize = 21f
                ic.gravity = Gravity.CENTER
                c.addView(ic)
                val lb = TextView(this)
                lb.text = tabs[i].second
                lb.textSize = 11f
                lb.typeface = Typeface.DEFAULT_BOLD
                lb.gravity = Gravity.CENTER
                lb.setTextColor(if (i == 0) Color.parseColor("#FF4D8D") else Color.parseColor("#B3FFFFFF"))
                c.addView(lb)
                c.isFocusable = true
                c.isClickable = true
                c.setOnClickListener { if (i == 4) abrirMega() else if (i > 0) abrirBrowse(i - 1, false) }
                nav.addView(c, LinearLayout.LayoutParams(0, WI, 1f))
            }
            raiz.addView(nav, FrameLayout.LayoutParams(MI, WI, Gravity.BOTTOM))
        }

        setContentView(raiz)
        Actualizador.comprobar(this, raiz)
        scroll.viewTreeObserver.addOnScrollChangedListener {
            val y = scroll.scrollY * 0.4f
            fondoA.translationY = y
            fondoB.translationY = y
        }
        btnVer.requestFocus()
        cargarFilas()
        h.postDelayed(rotar, 7000)
    }

    override fun onResume() {
        super.onResume()
        if (movil) registrarInclinacion()
        if (::rowSeguir.isInitialized) refrescarLocales()
        h.removeCallbacks(rotar)
        h.postDelayed(rotar, 7000)
    }

    override fun onPause() {
        pararInclinacion()
        h.removeCallbacks(rotar)
        super.onPause()
    }

    override fun onDestroy() {
        h.removeCallbacks(rotar)
        pool.shutdownNow()
        super.onDestroy()
    }

    private fun anchoTarjeta(modo: Int): Int = dp(if (modo == 0) (if (movil) 150 else 200) else (if (movil) 120 else 156))
    private fun altoTarjeta(modo: Int): Int = dp(if (modo == 0) (if (movil) 96 else 124) else (if (movil) 180 else 234))

    private fun nuevaFila(titulo: String, aw: Int, ah: Int, esqueletos: Boolean): Fila {
        val bloque = LinearLayout(this)
        bloque.orientation = LinearLayout.VERTICAL
        val cab = LinearLayout(this)
        cab.orientation = LinearLayout.HORIZONTAL
        cab.gravity = Gravity.CENTER_VERTICAL
        cab.setPadding(lado, dp(18), lado, dp(6))
        val barra = View(this)
        barra.setBackgroundResource(R.drawable.barra)
        cab.addView(barra, LinearLayout.LayoutParams(dp(4), dp(20)))
        val t = TextView(this)
        t.text = titulo
        t.setTextColor(Color.WHITE)
        t.textSize = if (movil) 17f else 20f
        t.typeface = Typeface.DEFAULT_BOLD
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.setPadding(dp(10), 0, 0, 0)
        cab.addView(t)
        bloque.addView(cab)
        val sh = HorizontalScrollView(this)
        sh.isHorizontalScrollBarEnabled = false
        sh.clipToPadding = false
        sh.setPadding(lado - dp(5), 0, lado, 0)
        val fila = LinearLayout(this)
        fila.orientation = LinearLayout.HORIZONTAL
        sh.addView(fila, FrameLayout.LayoutParams(WI, WI))
        bloque.addView(sh, LinearLayout.LayoutParams(MI, WI))
        if (esqueletos) {
            for (i in 0 until 6) fila.addView(esqueleto(aw, ah))
        }
        return Fila(bloque, fila)
    }

    private fun esqueleto(aw: Int, ah: Int): View {
        val v = View(this)
        v.setBackgroundResource(R.drawable.poster_bg)
        v.outlineProvider = ViewOutlineProvider.BACKGROUND
        v.clipToOutline = true
        val a = ObjectAnimator.ofFloat(v, "alpha", 0.3f, 0.8f)
        a.duration = 900
        a.repeatCount = ValueAnimator.INFINITE
        a.repeatMode = ValueAnimator.REVERSE
        a.start()
        v.tag = a
        val lp = LinearLayout.LayoutParams(aw, ah)
        lp.setMargins(dp(5), dp(6), dp(5), dp(10))
        v.layoutParams = lp
        return v
    }

    private fun vaciar(fila: LinearLayout) {
        for (i in 0 until fila.childCount) {
            val a = fila.getChildAt(i).tag
            if (a is ObjectAnimator) a.cancel()
        }
        fila.removeAllViews()
    }

    private fun tarjeta(x: Item, modo: Int, aw: Int, ah: Int, lista: List<Item>?, pos: Int, reciente: Boolean): View {
        val marco = FrameLayout(this)
        marco.setBackgroundResource(R.drawable.poster_bg)
        marco.outlineProvider = ViewOutlineProvider.BACKGROUND
        marco.clipToOutline = true
        marco.isFocusable = true
        marco.isClickable = true

        val img = ImageView(this)
        if (x.img.isEmpty()) {
            img.scaleType = ImageView.ScaleType.FIT_CENTER
            img.setPadding(dp(24), dp(16), dp(24), dp(16))
            img.setImageResource(R.drawable.marca)
            img.alpha = 0.3f
        } else {
            img.scaleType = if (modo == 0) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
            if (modo == 0) img.setPadding(dp(10), dp(10), dp(10), dp(10))
            Imagenes.cargar(img, x.img, 300)
        }
        marco.addView(img, FrameLayout.LayoutParams(MI, MI))

        val velo = View(this)
        velo.setBackgroundResource(R.drawable.velo_poster)
        marco.addView(velo, FrameLayout.LayoutParams(MI, dp(72), Gravity.BOTTOM))
        val t = TextView(this)
        t.text = x.name
        t.setTextColor(Color.WHITE)
        t.textSize = 12f
        t.typeface = Typeface.DEFAULT_BOLD
        t.maxLines = 2
        t.ellipsize = TextUtils.TruncateAt.END
        t.setShadowLayer(6f, 0f, 1f, Color.BLACK)
        t.setPadding(dp(8), 0, dp(8), dp(7))
        marco.addView(t, FrameLayout.LayoutParams(MI, WI, Gravity.BOTTOM))

        val r = x.extra.toDoubleOrNull()
        if (modo != 0 && r != null && r > 0) {
            val badge = TextView(this)
            badge.text = "★ " + x.extra.take(3)
            badge.setTextColor(Color.parseColor("#FFC83D"))
            badge.textSize = 11f
            badge.typeface = Typeface.DEFAULT_BOLD
            badge.setBackgroundResource(R.drawable.badge_bg)
            badge.setPadding(dp(6), dp(2), dp(6), dp(2))
            val lpb = FrameLayout.LayoutParams(WI, WI, Gravity.TOP or Gravity.END)
            lpb.setMargins(0, dp(6), dp(6), 0)
            marco.addView(badge, lpb)
        }

        val borde = View(this)
        borde.setBackgroundResource(R.drawable.tarjeta_sel)
        borde.isDuplicateParentStateEnabled = true
        marco.addView(borde, FrameLayout.LayoutParams(MI, MI))

        marco.setOnFocusChangeListener { v, f ->
            v.animate().scaleX(if (f) 1.07f else 1f).scaleY(if (f) 1.07f else 1f).setDuration(140).start()
        }
        marco.setOnClickListener { abrir(x, modo, lista, pos, reciente) }
        marco.setOnTouchListener { v, ev ->
            if (ev.action == android.view.MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
            } else if (ev.action == android.view.MotionEvent.ACTION_UP || ev.action == android.view.MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }
            false
        }
        val lp = LinearLayout.LayoutParams(aw, ah)
        lp.setMargins(dp(5), dp(6), dp(5), dp(10))
        marco.layoutParams = lp
        return marco
    }

    private fun refrescarLocales() {
        val aw = anchoTarjeta(1)
        val ah = altoTarjeta(1)
        vaciar(rowSeguir)
        val rec = Guardado.recientes(this, 1).map { Pair(it.item, 1) } + Guardado.recientes(this, 2).map { Pair(it.item, 2) }
        bloqueSeguir.visibility = if (rec.isEmpty()) View.GONE else View.VISIBLE
        for ((i, p) in rec.take(20).withIndex()) rowSeguir.addView(tarjeta(p.first, p.second, aw, ah, null, i, true))
        vaciar(rowFav)
        val fav = Guardado.favoritos(this, 1).map { Pair(it, 1) } + Guardado.favoritos(this, 2).map { Pair(it, 2) }
        bloqueFav.visibility = if (fav.isEmpty()) View.GONE else View.VISIBLE
        for ((i, p) in fav.take(30).withIndex()) rowFav.addView(tarjeta(p.first, p.second, aw, ah, null, i, false))
    }

    private fun cargarFilas() {
        refrescarLocales()
        pool.execute {
            val c1 = Api.categorias(1)
            val c2 = Api.categorias(2)
            val c0 = Api.categorias(0)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                for (c in c1.take(5)) crearFila("🎬  " + c.name, 1, c.id)
                for (c in c2.take(4)) crearFila("🍿  " + c.name, 2, c.id)
                for (c in c0.take(2)) crearFila("📺  " + c.name, 0, c.id)
                if (c1.isEmpty() && c2.isEmpty() && c0.isEmpty()) mostrarVacio()
            }
        }
    }

    private fun mostrarVacio() {
        if (destacados.isNotEmpty()) return
        heroTitulo.text = "No se pudo cargar el contenido"
        heroPlot.text = "Revisa tu conexión y pulsa Reintentar."
        heroPill.text = "SIN CONEXIÓN"
        btnVer.text = "Reintentar"
        btnVer.setOnClickListener { recreate() }
    }

    private fun crearFila(titulo: String, modo: Int, catId: String) {
        val aw = anchoTarjeta(modo)
        val ah = altoTarjeta(modo)
        val f = nuevaFila(titulo, aw, ah, true)
        filas.addView(f.bloque)
        f.bloque.alpha = 0f
        f.bloque.translationY = dp(26).toFloat()
        f.bloque.animate().alpha(1f).translationY(0f).setStartDelay(70L * filas.childCount).setDuration(450).start()
        pool.execute {
            val lista: List<Item> = try {
                Api.items(modo, catId).take(30)
            } catch (e: Exception) {
                emptyList()
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                vaciar(f.fila)
                if (lista.isEmpty()) {
                    filas.removeView(f.bloque)
                    return@runOnUiThread
                }
                for ((i, x) in lista.withIndex()) f.fila.addView(tarjeta(x, modo, aw, ah, lista, i, false))
                if (modo != 0) anadirDestacados(lista, modo)
                if (modo == 1 && !top10Hecho) {
                    top10Hecho = true
                    crearTop10(lista)
                }
            }
        }
    }

    // Fila "Top 10" con numeros enormes con degradado
    private fun crearTop10(lista: List<Item>) {
        val top = lista.filter { it.img.isNotEmpty() }.take(10)
        if (top.size < 3) return
        val aw = anchoTarjeta(1)
        val ah = altoTarjeta(1)
        val f = nuevaFila("🏆  Top 10", aw, ah, false)
        for ((i, x) in top.withIndex()) {
            val caja = FrameLayout(this)
            val num = TextView(this)
            num.text = (i + 1).toString()
            num.textSize = if (movil) 96f else 120f
            num.typeface = Typeface.DEFAULT_BOLD
            num.includeFontPadding = false
            num.setTextColor(Color.parseColor("#FFFFC83D"))
            num.paint.shader = LinearGradient(
                0f, 0f, 0f, dp(if (movil) 110 else 140).toFloat(),
                Color.parseColor("#FFFFC83D"), Color.parseColor("#55FF4D8D"), Shader.TileMode.CLAMP
            )
            caja.addView(num, FrameLayout.LayoutParams(WI, WI, Gravity.BOTTOM or Gravity.START))
            val t = tarjeta(x, 1, aw, ah, top, i, false)
            val lp = FrameLayout.LayoutParams(aw, ah)
            lp.setMargins(dp(if (movil) 54 else 70), dp(6), dp(5), dp(10))
            t.layoutParams = lp
            caja.addView(t)
            f.fila.addView(caja, LinearLayout.LayoutParams(aw + dp(if (movil) 62 else 80), ah + dp(16)))
        }
        filas.addView(f.bloque, Math.min(2, filas.childCount))
    }

    // ---------- Destacado ----------
    private fun anadirDestacados(lista: List<Item>, modo: Int) {
        if (destacados.size >= 6) return
        var n = 0
        for (x in lista) {
            if (n >= 3 || destacados.size >= 6) break
            if (x.img.isEmpty()) continue
            if (destacados.any { it.first.id == x.id && it.second == modo }) continue
            destacados.add(Pair(x, modo))
            n++
        }
        if (heroIdx < 0 && destacados.isNotEmpty()) mostrarHero(0)
        pintarPuntos()
    }

    private fun pintarPuntos() {
        puntos.removeAllViews()
        for (i in destacados.indices) {
            val v = View(this)
            val activo = i == heroIdx
            v.setBackgroundResource(if (activo) R.drawable.punto_on else R.drawable.punto_off)
            val lp = LinearLayout.LayoutParams(dp(if (activo) 22 else 6), dp(6))
            lp.setMargins(0, 0, dp(6), 0)
            puntos.addView(v, lp)
        }
    }

    private fun cruzar(url: String) {
        val entra = if (frenteA) fondoB else fondoA
        val sale = if (frenteA) fondoA else fondoB
        Imagenes.cargar(entra, url, 900)
        // Zoom lento mientras se ve (efecto cine)
        entra.scaleX = 1.08f
        entra.scaleY = 1.08f
        val zoom = ObjectAnimator.ofPropertyValuesHolder(
            entra,
            android.animation.PropertyValuesHolder.ofFloat("scaleX", 1.08f, 1.2f),
            android.animation.PropertyValuesHolder.ofFloat("scaleY", 1.08f, 1.2f)
        )
        zoom.duration = 9000
        zoom.start()
        entra.animate().alpha(1f).setDuration(600).start()
        sale.animate().alpha(0f).setDuration(600).start()
        frenteA = !frenteA
    }

    private fun mostrarHero(i: Int) {
        if (i < 0 || i >= destacados.size) return
        heroIdx = i
        val x = destacados[i].first
        val m = destacados[i].second
        val clave = m.toString() + ":" + x.id
        heroTitulo.text = x.name
        heroPill.text = if (m == 1) "PELÍCULA" else "SERIE"
        val r = x.extra.toDoubleOrNull()
        heroMeta.text = if (r != null && r > 0) "★ " + x.extra.take(3) else ""
        heroPlot.text = plots[clave] ?: ""
        textoHero.alpha = 0f
        textoHero.animate().alpha(1f).setDuration(500).start()
        cruzar(fondos[clave] ?: x.img)
        pintarPuntos()
        if (!fondos.containsKey(clave)) {
            pool.execute {
                val d = Api.detalle(m, x.id)
                runOnUiThread {
                    if (isFinishing) return@runOnUiThread
                    val f = if (d != null && d.fondo.isNotEmpty()) d.fondo else ""
                    fondos[clave] = if (f.isNotEmpty()) f else x.img
                    plots[clave] = (d?.plot ?: "").take(240)
                    val actual = destacados.getOrNull(heroIdx)
                    if (actual != null && actual.first.id == x.id && actual.second == m) {
                        heroPlot.text = plots[clave]
                        if (f.isNotEmpty()) cruzar(f)
                    }
                }
            }
        }
    }

    private fun verDestacado() {
        val p = destacados.getOrNull(heroIdx) ?: return
        if (p.second == 1) reproducir(p.first, 1) else detalle(p.first, 2)
    }

    private fun infoDestacado() {
        val p = destacados.getOrNull(heroIdx) ?: return
        detalle(p.first, p.second)
    }

    // ---------- Abrir ----------
    private fun abrir(x: Item, modo: Int, lista: List<Item>?, pos: Int, reciente: Boolean) {
        if (modo == 0) {
            Api.cola = lista ?: listOf(x)
            Api.pos = pos
            val i = Intent(this, PlayerActivity::class.java)
            i.putExtra("url", Api.urlLive(x.id, "m3u8"))
            i.putExtra("alt", Api.urlLive(x.id, "ts"))
            i.putExtra("titulo", x.name)
            i.putExtra("vivo", true)
            i.putExtra("modo", -1)
            ir(i)
        } else if (reciente) {
            reproducir(x, modo)
        } else {
            detalle(x, modo)
        }
    }

    private fun reproducir(x: Item, modo: Int) {
        val i = Intent(this, PlayerActivity::class.java)
        i.putExtra("url", if (modo == 1) Api.urlVod(x.id, x.ext) else Api.urlSerie(x.id, x.ext))
        i.putExtra("alt", null as String?)
        i.putExtra("titulo", x.name)
        i.putExtra("vivo", false)
        i.putExtra("modo", modo)
        i.putExtra("id", x.id)
        i.putExtra("ext", x.ext)
        i.putExtra("img", x.img)
        ir(i)
    }

    private fun detalle(x: Item, modo: Int) {
        val i = Intent(this, DetalleActivity::class.java)
        i.putExtra("modo", modo)
        i.putExtra("id", x.id)
        i.putExtra("nombre", x.name)
        i.putExtra("ext", x.ext)
        i.putExtra("img", x.img)
        i.putExtra("extra", x.extra)
        ir(i)
    }

    // Abre otra pantalla con un fundido suave
    private fun ir(destino: Intent) {
        startActivity(destino)
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    private fun abrirMega() {
        val i = Intent(this, BrowseActivity::class.java)
        i.putExtra("modo", 0)
        i.putExtra("buscar", false)
        i.putExtra("mega", true)
        ir(i)
    }

    private fun abrirBrowse(modo: Int, buscar: Boolean) {
        val i = Intent(this, BrowseActivity::class.java)
        i.putExtra("modo", modo)
        i.putExtra("buscar", buscar)
        ir(i)
    }
}
