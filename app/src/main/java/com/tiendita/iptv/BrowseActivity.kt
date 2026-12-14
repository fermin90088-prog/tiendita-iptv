package com.tiendita.iptv

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.inputmethod.EditorInfo
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

class BrowseActivity : Activity() {
    private var modo = 0
    private var esMovil = false
    private lateinit var listaCats: ListView
    private lateinit var grid: GridView
    private lateinit var estado: TextView
    private lateinit var buscar: EditText
    private val chips = ArrayList<TextView>()
    private lateinit var scrollCats: HorizontalScrollView
    private lateinit var filaCats: LinearLayout
    private lateinit var scrollPlat: HorizontalScrollView
    private lateinit var filaPlat: LinearLayout
    private var cats: List<Item> = emptyList()
    private var items: List<Item> = emptyList()
    private var vistaRecientes = false
    private var vistaFavoritos = false
    private var favIds = HashSet<String>()
    private lateinit var adCats: CatsAdapter
    private lateinit var adItems: ItemsAdapter
    private var ultimaCarga = System.currentTimeMillis()
    private var visible = false
    private val reloj = Handler(Looper.getMainLooper())
    private val chequeoDiario = object : Runnable {
        override fun run() {
            if (!isFinishing) {
                if (visible) recargarSiToca()
                reloj.postDelayed(this, 3600000L)
            }
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    inner class CatsAdapter : BaseAdapter() {
        var datos: List<Item> = emptyList()
        var sel = -1
        override fun getCount(): Int = datos.size
        override fun getItem(p: Int): Any = datos[p]
        override fun getItemId(p: Int): Long = p.toLong()
        override fun getView(p: Int, v: View?, parent: ViewGroup): View {
            val t = (v as? TextView) ?: TextView(this@BrowseActivity)
            t.text = datos[p].name
            t.textSize = 17f
            t.maxLines = 1
            t.ellipsize = TextUtils.TruncateAt.END
            t.setPadding(dp(16), dp(12), dp(16), dp(12))
            t.setTextColor(if (p == sel) Color.parseColor("#FF4D8D") else Color.WHITE)
            t.typeface = if (p == sel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            return t
        }
    }

    inner class Fila(val raiz: LinearLayout, val img: ImageView, val titulo: TextView, val badge: TextView)

    inner class ItemsAdapter : BaseAdapter() {
        var datos: List<Item> = emptyList()
        override fun getCount(): Int = datos.size
        override fun getItem(p: Int): Any = datos[p]
        override fun getItemId(p: Int): Long = p.toLong()
        override fun getView(p: Int, v: View?, parent: ViewGroup): View {
            val f: Fila
            if (v == null) {
                val ctx = this@BrowseActivity
                val raiz = LinearLayout(ctx)
                raiz.orientation = LinearLayout.VERTICAL
                raiz.setPadding(dp(6), dp(6), dp(6), dp(8))
                raiz.setBackgroundResource(R.drawable.tarjeta_bg)

                val marco = FrameLayout(ctx)
                marco.setBackgroundResource(R.drawable.poster_bg)
                marco.outlineProvider = ViewOutlineProvider.BACKGROUND
                marco.clipToOutline = true
                val img = ImageView(ctx)
                img.setBackgroundResource(R.drawable.poster_bg)
                img.outlineProvider = ViewOutlineProvider.BACKGROUND
                img.clipToOutline = true
                marco.addView(img, FrameLayout.LayoutParams(MATCH, dp(100)))

                val badge = TextView(ctx)
                badge.setTextColor(Color.parseColor("#FFC83D"))
                badge.textSize = 12f
                badge.typeface = Typeface.DEFAULT_BOLD
                badge.setBackgroundResource(R.drawable.badge_bg)
                badge.setPadding(dp(6), dp(2), dp(6), dp(2))
                val lpb = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END)
                lpb.setMargins(0, dp(6), dp(6), 0)
                marco.addView(badge, lpb)
                val velo = View(ctx)
                velo.setBackgroundResource(R.drawable.velo_poster)
                marco.addView(velo, FrameLayout.LayoutParams(MATCH, dp(78), Gravity.BOTTOM))

                val titulo = TextView(ctx)
                titulo.setTextColor(Color.WHITE)
                titulo.textSize = 13f
                titulo.typeface = Typeface.DEFAULT_BOLD
                titulo.maxLines = 2
                titulo.ellipsize = TextUtils.TruncateAt.END
                titulo.setShadowLayer(6f, 0f, 1f, Color.BLACK)
                titulo.setPadding(dp(8), 0, dp(8), dp(8))
                marco.addView(titulo, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))

                raiz.addView(marco, LinearLayout.LayoutParams(MATCH, WRAP))

                f = Fila(raiz, img, titulo, badge)
                raiz.tag = f
            } else {
                f = v.tag as Fila
            }

            val x = datos[p]
            val poster = modo != 0
            val lp = f.img.layoutParams
            lp.height = if (poster) dp(210) else dp(92)
            f.img.layoutParams = lp
            f.titulo.text = (if (favIds.contains(x.id)) "★ " else "") + x.name

            val rating = x.extra.toDoubleOrNull()
            if (poster && rating != null && rating > 0) {
                f.badge.visibility = View.VISIBLE
                f.badge.text = "★ " + x.extra.take(3)
            } else {
                f.badge.visibility = View.GONE
            }

            if (x.img.isEmpty()) {
                f.img.tag = null
                f.img.scaleType = ImageView.ScaleType.FIT_CENTER
                f.img.setPadding(dp(28), dp(16), dp(28), dp(16))
                f.img.setImageResource(R.drawable.marca)
                f.img.alpha = 0.3f
            } else {
                f.img.alpha = 1f
                f.img.scaleType = if (poster) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
                val pad = if (poster) 0 else dp(10)
                f.img.setPadding(pad, pad, pad, pad)
                Imagenes.cargar(f.img, x.img, 300)
            }
            return f.raiz
        }
    }

    private fun chip(texto: String, accion: () -> Unit): TextView {
        val t = TextView(this)
        t.text = texto
        t.setTextColor(Color.WHITE)
        t.textSize = if (esMovil) 14f else 16f
        t.typeface = Typeface.DEFAULT_BOLD
        t.gravity = Gravity.CENTER
        t.setPadding(dp(18), dp(9), dp(18), dp(9))
        t.setBackgroundResource(R.drawable.chip)
        t.isFocusable = true
        t.isClickable = true
        t.setOnClickListener { accion() }
        val lp = LinearLayout.LayoutParams(WRAP, WRAP)
        lp.setMargins(dp(4), 0, dp(4), 0)
        t.layoutParams = lp
        return t
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Api.base.isEmpty() && !Api.restaurar(this)) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        if (intent.getBooleanExtra("mega", false)) Api.entrarMegazord()

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.TRANSPARENT)
        root.setPadding(dp(24), dp(12), dp(24), dp(8))

        esMovil = resources.configuration.screenWidthDp < 600
        val movil = esMovil
        root.setPadding(dp(if (movil) 12 else 24), dp(if (movil) 8 else 12), dp(if (movil) 12 else 24), dp(8))

        val cab = LinearLayout(this)
        cab.orientation = LinearLayout.HORIZONTAL
        cab.gravity = Gravity.CENTER_VERTICAL

        val m = ImageView(this)
        m.setImageResource(R.drawable.marca)
        cab.addView(m, LinearLayout.LayoutParams(dp(if (movil) 38 else 46), dp(if (movil) 38 else 46)))

        val n = ImageView(this)
        n.setImageResource(R.drawable.nombre)
        val lpn = LinearLayout.LayoutParams(dp(if (movil) 130 else 150), dp(if (movil) 26 else 30))
        lpn.setMargins(dp(10), 0, dp(if (movil) 0 else 20), 0)
        cab.addView(n, lpn)

        chips.add(chip("TV en vivo") { cambiar(0) })
        chips.add(chip("Películas") { cambiar(1) })
        chips.add(chip("Series") { cambiar(2) })

        buscar = EditText(this)
        buscar.hint = "Buscar..."
        buscar.setSingleLine(true)
        buscar.textSize = 16f
        buscar.setTextColor(Color.WHITE)
        buscar.setHintTextColor(Color.parseColor("#88FFFFFF"))
        buscar.setBackgroundResource(R.drawable.campo)
        buscar.setPadding(dp(16), dp(8), dp(16), dp(8))
        buscar.imeOptions = EditorInfo.IME_ACTION_SEARCH

        val btnRecargar = chip(if (movil) "↻" else "Recargar") { recargar(true) }
        val btnSalir = chip("Salir") {
            Api.logout(this)
            val i2 = Intent(this, MainActivity::class.java)
            i2.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            startActivity(i2)
            finish()
        }

        if (movil) {
            cab.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            cab.addView(btnRecargar)
            cab.addView(btnSalir)
            root.addView(cab, LinearLayout.LayoutParams(MATCH, WRAP))
            val pestanas = LinearLayout(this)
            pestanas.orientation = LinearLayout.HORIZONTAL
            for (c in chips) {
                val lpc2 = LinearLayout.LayoutParams(0, WRAP, 1f)
                lpc2.setMargins(dp(3), 0, dp(3), 0)
                pestanas.addView(c, lpc2)
            }
            val lpp = LinearLayout.LayoutParams(MATCH, WRAP)
            lpp.topMargin = dp(8)
            root.addView(pestanas, lpp)
            val lpb2 = LinearLayout.LayoutParams(MATCH, WRAP)
            lpb2.topMargin = dp(8)
            root.addView(buscar, lpb2)
        } else {
            for (c in chips) cab.addView(c)
            val lps = LinearLayout.LayoutParams(0, WRAP, 1f)
            lps.setMargins(dp(12), 0, dp(12), 0)
            cab.addView(buscar, lps)
            cab.addView(btnRecargar)
            cab.addView(btnSalir)
            root.addView(cab, LinearLayout.LayoutParams(MATCH, WRAP))
        }

        scrollCats = HorizontalScrollView(this)
        scrollCats.isHorizontalScrollBarEnabled = false
        filaCats = LinearLayout(this)
        filaCats.orientation = LinearLayout.HORIZONTAL
        scrollCats.addView(filaCats, FrameLayout.LayoutParams(WRAP, WRAP))
        val lpsc = LinearLayout.LayoutParams(MATCH, WRAP)
        lpsc.topMargin = dp(10)
        root.addView(scrollCats, lpsc)

        scrollPlat = HorizontalScrollView(this)
        scrollPlat.isHorizontalScrollBarEnabled = false
        filaPlat = LinearLayout(this)
        filaPlat.orientation = LinearLayout.HORIZONTAL
        filaPlat.gravity = Gravity.CENTER_VERTICAL
        scrollPlat.addView(filaPlat, FrameLayout.LayoutParams(WRAP, WRAP))
        val lpsp = LinearLayout.LayoutParams(MATCH, WRAP)
        lpsp.topMargin = dp(6)
        root.addView(scrollPlat, lpsp)

        val cuerpo = LinearLayout(this)
        cuerpo.orientation = LinearLayout.HORIZONTAL
        val lpc = LinearLayout.LayoutParams(MATCH, 0, 1f)
        lpc.topMargin = dp(12)
        root.addView(cuerpo, lpc)

        adCats = CatsAdapter()
        listaCats = ListView(this)
        listaCats.setBackgroundResource(R.drawable.panel)
        listaCats.setSelector(getDrawable(R.drawable.fila_sel))
        listaCats.dividerHeight = 0
        listaCats.setPadding(dp(6), dp(6), dp(6), dp(6))
        listaCats.clipToPadding = false
        listaCats.adapter = adCats
        cuerpo.addView(listaCats, LinearLayout.LayoutParams(dp(250), MATCH))

        adItems = ItemsAdapter()
        grid = GridView(this)
        grid.setNumColumns(GridView.AUTO_FIT)
        grid.setColumnWidth(dp(150))
        grid.setHorizontalSpacing(dp(6))
        grid.setVerticalSpacing(dp(6))
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH)
        grid.setSelector(getDrawable(R.drawable.tarjeta_sel))
        grid.setDrawSelectorOnTop(true)
        grid.clipToPadding = false
        grid.setPadding(dp(10), dp(4), dp(4), dp(4))
        grid.adapter = adItems
        cuerpo.addView(grid, LinearLayout.LayoutParams(0, MATCH, 1f))

        estado = TextView(this)
        estado.setTextColor(Color.parseColor("#99FFFFFF"))
        estado.textSize = 13f
        estado.setPadding(dp(8), dp(4), dp(8), 0)
        root.addView(estado, LinearLayout.LayoutParams(MATCH, WRAP))

        val fondoVivo = FrameLayout(this)
        fondoVivo.addView(AuroraView(this), FrameLayout.LayoutParams(MATCH, MATCH))
        fondoVivo.addView(root, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(fondoVivo)

        listaCats.setOnItemClickListener { _, _, pos, _ ->
            if (pos < cats.size) {
                adCats.sel = pos
                adCats.notifyDataSetChanged()
                if (cats[pos].id == "__fav") mostrarFavoritos() else cargarItems(cats[pos].id, null, true)
            }
        }
        grid.setOnItemClickListener { _, _, pos, _ ->
            if (pos < items.size) abrir(items[pos], pos)
        }
        grid.setOnItemLongClickListener { _, _, pos, _ ->
            if (pos < items.size) alternar(items[pos])
            true
        }
        buscar.setOnEditorActionListener { _, _, _ ->
            val t = buscar.text.toString().trim()
            if (t.length >= 2) {
                for (k in 0 until filaCats.childCount) filaCats.getChildAt(k).isSelected = false
                adCats.sel = -1
                adCats.notifyDataSetChanged()
                cargarItems(null, t, true)
            }
            true
        }

        modo = intent.getIntExtra("modo", 0)
        refrescarChips()
        cargarCats()
        if (intent.getBooleanExtra("buscar", false)) buscar.requestFocus()
        reloj.postDelayed(chequeoDiario, 3600000L)
    }

    override fun onResume() {
        super.onResume()
        visible = true
        if (::estado.isInitialized) {
            recargarSiToca()
            favIds = Guardado.favoritos(this, modo).map { it.id }.toHashSet()
            adItems.notifyDataSetChanged()
        }
    }

    override fun onPause() {
        visible = false
        super.onPause()
    }

    override fun onDestroy() {
        reloj.removeCallbacks(chequeoDiario)
        if (isFinishing && Api.mega) Api.salirMegazord()
        super.onDestroy()
    }

    // Una vez al dia (si la app sigue abierta o se vuelve a ella) se vuelven a pedir categorias y canales.
    private fun recargarSiToca() {
        if (System.currentTimeMillis() - ultimaCarga > 24L * 60 * 60 * 1000) recargar(false)
    }

    private fun recargar(aviso: Boolean) {
        ultimaCarga = System.currentTimeMillis()
        Api.limpiarCache()
        buscar.setText("")
        if (aviso) Toast.makeText(this, "Recargando canales...", Toast.LENGTH_SHORT).show()
        refrescarChips()
        cargarCats()
    }

    private fun refrescarChips() {
        for (i in 0 until 3) chips[i].isSelected = (i == modo)
        listaCats.visibility = if (modo == 0 && !esMovil) View.VISIBLE else View.GONE
        scrollCats.visibility = if (modo == 0 && !esMovil) View.GONE else View.VISIBLE
        scrollPlat.visibility = if (modo == 0) View.GONE else View.VISIBLE
        favIds = Guardado.favoritos(this, modo).map { it.id }.toHashSet()
    }

    private fun cambiar(nuevo: Int) {
        modo = nuevo
        buscar.setText("")
        refrescarChips()
        cargarCats()
    }

    private fun cargarCats() {
        estado.text = "Cargando categorías..."
        cats = emptyList()
        items = emptyList()
        adCats.datos = cats
        adCats.sel = -1
        adCats.notifyDataSetChanged()
        adItems.datos = items
        adItems.notifyDataSetChanged()
        filaCats.removeAllViews()
        filaPlat.removeAllViews()
        val m = modo
        Thread {
            val c = Api.categorias(m)
            runOnUiThread {
                if (isFinishing || m != modo) return@runOnUiThread
                cats = if (m == 0) listOf(Item("__fav", "★ Favoritos", "")) + c else c
                adCats.datos = cats
                adCats.sel = if (c.isEmpty()) -1 else if (m == 0) 1 else 0
                adCats.notifyDataSetChanged()
                if (c.isEmpty()) {
                    estado.text = "No se pudieron cargar las categorías. Pulsa Recargar para intentarlo otra vez"
                } else {
                    cargarItems(c[0].id, null, false, 0)
                    if (m == 0) {
                        if (esMovil) armarChipsLive(cats) else listaCats.requestFocus()
                    } else {
                        armarChipsCats(c)
                        armarChipsPlat()
                    }
                }
            }
        }.start()
    }

    private fun cargarItems(cat: String?, filtro: String?, enfocar: Boolean, limite: Int = 0) {
        vistaRecientes = false
        vistaFavoritos = false
        estado.text = "Cargando..."
        val m = modo
        Thread {
            var r = Api.items(m, cat)
            if (limite > 0) r = r.take(limite)
            if (filtro != null) {
                val f = filtro.lowercase()
                r = r.filter { it.name.lowercase().contains(f) }.take(300)
            }
            val res = r
            runOnUiThread {
                if (isFinishing || m != modo) return@runOnUiThread
                items = res
                adItems.datos = res
                adItems.notifyDataSetChanged()
                grid.setSelection(0)
                aparecer()
                estado.text = if (res.isEmpty()) "No hay resultados" else res.size.toString() + " resultados · mantén pulsado OK para añadir a favoritos"
                if (enfocar && res.isNotEmpty()) grid.requestFocus()
            }
        }.start()
    }

    private fun armarChipsLive(todas: List<Item>) {
        filaCats.removeAllViews()
        for (i in todas.indices) {
            val t = chip(todas[i].name) {
                for (k in 0 until filaCats.childCount) filaCats.getChildAt(k).isSelected = (k == i)
                adCats.sel = i
                if (todas[i].id == "__fav") mostrarFavoritos() else cargarItems(todas[i].id, null, true)
            }
            t.isSelected = (i == (if (todas.size > 1) 1 else 0))
            filaCats.addView(t)
        }
    }

    private fun aparecer() {
        grid.alpha = 0.2f
        grid.animate().alpha(1f).setDuration(220).start()
    }

    private fun armarChipsCats(c: List<Item>) {
        filaCats.removeAllViews()
        val nombres = ArrayList<String>()
        nombres.add("★ Favoritos")
        nombres.add("Seguir viendo")
        nombres.add("Todas")
        for (x in c) nombres.add(x.name)
        for (i in nombres.indices) {
            val t = chip(nombres[i]) { elegirChip(i, c) }
            t.isSelected = (i == 3)
            filaCats.addView(t)
        }
        if (filaCats.childCount > 3) filaCats.getChildAt(3).requestFocus()
    }

    private fun elegirChip(i: Int, c: List<Item>) {
        for (k in 0 until filaCats.childCount) filaCats.getChildAt(k).isSelected = (k == i)
        for (k in 0 until filaPlat.childCount) filaPlat.getChildAt(k).isSelected = false
        when (i) {
            0 -> mostrarFavoritos()
            1 -> mostrarRecientes()
            2 -> cargarItems(null, null, true, 600)
            else -> cargarItems(c[i - 3].id, null, true, 0)
        }
    }

    private val plataformas = listOf(
        Pair("netflix", "Netflix"), Pair("hbo", "HBO Max"), Pair("disney", "Disney+"),
        Pair("prime", "Prime Video"), Pair("apple", "Apple TV+"), Pair("movistar", "Movistar+"),
        Pair("sky", "SkyShowtime"), Pair("paramount", "Paramount+"), Pair("filmin", "Filmin")
    )

    private fun armarChipsPlat() {
        val m = modo
        Thread {
            Api.cargarPlataformas()
            runOnUiThread {
                if (isFinishing || m != modo) return@runOnUiThread
                filaPlat.removeAllViews()
                val mapa = if (m == 1) Api.platV else Api.platS
                for (p in plataformas) {
                    val n = mapa.values.count { it.split(",").contains(p.first) }
                    if (n == 0) continue
                    val t = chip(p.second + " (" + n + ")") { elegirPlat(p.first) }
                    t.tag = p.first
                    filaPlat.addView(t)
                }
                if (filaPlat.childCount > 0) {
                    val lbl = TextView(this)
                    lbl.text = "Plataformas"
                    lbl.setTextColor(Color.parseColor("#99FFFFFF"))
                    lbl.textSize = 14f
                    lbl.setPadding(dp(8), 0, dp(8), 0)
                    filaPlat.addView(lbl, 0)
                }
            }
        }.start()
    }

    private fun elegirPlat(clave: String) {
        vistaRecientes = false
        vistaFavoritos = false
        for (k in 0 until filaCats.childCount) filaCats.getChildAt(k).isSelected = false
        for (k in 0 until filaPlat.childCount) filaPlat.getChildAt(k).isSelected = (filaPlat.getChildAt(k).tag == clave)
        estado.text = "Cargando..."
        val m = modo
        Thread {
            val res = Api.dePlataforma(m, clave)
            runOnUiThread {
                if (isFinishing || m != modo) return@runOnUiThread
                items = res
                adItems.datos = res
                adItems.notifyDataSetChanged()
                grid.setSelection(0)
                aparecer()
                estado.text = if (res.isEmpty()) "No hay títulos" else res.size.toString() + " títulos"
                if (res.isNotEmpty()) grid.requestFocus()
            }
        }.start()
    }

    private fun mostrarLista(res: List<Item>, vacio: String) {
        items = res
        adItems.datos = res
        adItems.notifyDataSetChanged()
        grid.setSelection(0)
                aparecer()
        estado.text = if (res.isEmpty()) vacio else res.size.toString() + " títulos · mantén pulsado OK para quitar"
        if (res.isNotEmpty()) grid.requestFocus()
    }

    private fun mostrarFavoritos() {
        vistaFavoritos = true
        vistaRecientes = false
        mostrarLista(Guardado.favoritos(this, modo), "Aún no tienes favoritos. Mantén pulsado OK sobre un título para añadirlo")
    }

    private fun mostrarRecientes() {
        vistaFavoritos = false
        vistaRecientes = true
        mostrarLista(Guardado.recientes(this, modo).map { it.item }, "Aquí aparecerá lo que empieces a ver")
    }

    private fun alternar(x: Item) {
        if (vistaRecientes) {
            Guardado.quitarReciente(this, modo, x.id)
            mostrarRecientes()
            return
        }
        val ahora = Guardado.alternarFavorito(this, modo, x)
        favIds = Guardado.favoritos(this, modo).map { it.id }.toHashSet()
        Toast.makeText(this, if (ahora) "Añadido a favoritos" else "Quitado de favoritos", Toast.LENGTH_SHORT).show()
        if (vistaFavoritos) mostrarFavoritos() else adItems.notifyDataSetChanged()
    }

    private fun abrir(x: Item, pos: Int) {
        when (modo) {
            0 -> {
                Api.cola = items
                Api.pos = pos
                reproducir(Api.urlLive(x.id, "m3u8"), Api.urlLive(x.id, "ts"), x.name, true, -1, null)
            }
            1 -> if (vistaRecientes) reproducir(Api.urlVod(x.id, x.ext), null, x.name, false, 1, x) else detalle(x, 1)
            else -> if (vistaRecientes) reproducir(Api.urlSerie(x.id, x.ext), null, x.name, false, 2, x) else detalle(x, 2)
        }
    }

    private fun detalle(x: Item, m: Int) {
        val i = Intent(this, DetalleActivity::class.java)
        i.putExtra("modo", m)
        i.putExtra("id", x.id)
        i.putExtra("nombre", x.name)
        i.putExtra("ext", x.ext)
        i.putExtra("img", x.img)
        i.putExtra("extra", x.extra)
        startActivity(i)
    }

    private fun episodios(s: Item) {
        estado.text = "Cargando episodios..."
        Thread {
            val e = Api.episodios(s.id)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                estado.text = ""
                if (e.isEmpty()) {
                    Toast.makeText(this, "Esta serie no tiene episodios", Toast.LENGTH_SHORT).show()
                    return@runOnUiThread
                }
                val nombres = e.map { it.name }.toTypedArray()
                AlertDialog.Builder(this)
                    .setTitle(s.name)
                    .setItems(nombres) { _, i ->
                        val ep = e[i]
                        val completo = Item(ep.id, s.name + " · " + ep.name, ep.ext, s.img)
                        reproducir(Api.urlSerie(ep.id, ep.ext), null, completo.name, false, 2, completo)
                    }
                    .show()
            }
        }.start()
    }

    private fun reproducir(url: String, alt: String?, titulo: String, vivo: Boolean, modoReg: Int, x: Item?) {
        val i = Intent(this, PlayerActivity::class.java)
        i.putExtra("url", url)
        i.putExtra("alt", alt)
        i.putExtra("titulo", titulo)
        i.putExtra("vivo", vivo)
        i.putExtra("modo", modoReg)
        if (x != null) {
            i.putExtra("id", x.id)
            i.putExtra("ext", x.ext)
            i.putExtra("img", x.img)
        }
        startActivity(i)
    }
}
