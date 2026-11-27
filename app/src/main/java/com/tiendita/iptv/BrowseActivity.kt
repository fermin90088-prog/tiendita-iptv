package com.tiendita.iptv

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

class BrowseActivity : Activity() {
    private var modo = 0
    private lateinit var listaCats: ListView
    private lateinit var listaItems: ListView
    private lateinit var estado: TextView
    private lateinit var buscar: EditText
    private var cats: List<Item> = emptyList()
    private var items: List<Item> = emptyList()

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    inner class Adaptador(datos: List<String>) :
        ArrayAdapter<String>(this@BrowseActivity, android.R.layout.simple_list_item_1, datos) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = super.getView(position, convertView, parent) as TextView
            v.setTextColor(Color.WHITE)
            v.textSize = 18f
            v.setPadding(dp(12), dp(10), dp(12), dp(10))
            return v
        }
    }

    private fun lista(): ListView {
        val lv = ListView(this)
        lv.selector = ColorDrawable(Color.parseColor("#66E50914"))
        lv.dividerHeight = 0
        lv.isFocusable = true
        return lv
    }

    private fun boton(texto: String, accion: () -> Unit): Button {
        val bt = Button(this)
        bt.text = texto
        bt.setOnClickListener { accion() }
        return bt
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Api.base.isEmpty()) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor("#101820"))
        root.setPadding(dp(16), dp(8), dp(16), dp(8))

        val barra = LinearLayout(this)
        barra.orientation = LinearLayout.HORIZONTAL
        barra.addView(boton("TV en vivo") { cambiar(0) })
        barra.addView(boton("Películas") { cambiar(1) })
        barra.addView(boton("Series") { cambiar(2) })

        buscar = EditText(this)
        buscar.hint = "Buscar..."
        buscar.setSingleLine(true)
        buscar.setTextColor(Color.WHITE)
        buscar.setHintTextColor(Color.GRAY)
        buscar.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        barra.addView(buscar, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        barra.addView(boton("Salir") {
            Api.logout(this)
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        })
        root.addView(barra)

        val cuerpo = LinearLayout(this)
        cuerpo.orientation = LinearLayout.HORIZONTAL
        listaCats = lista()
        listaItems = lista()
        cuerpo.addView(listaCats, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        cuerpo.addView(listaItems, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2f))
        root.addView(cuerpo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        estado = TextView(this)
        estado.setTextColor(Color.LTGRAY)
        estado.textSize = 14f
        estado.setPadding(dp(8), dp(4), dp(8), dp(4))
        root.addView(estado)

        setContentView(root)

        listaCats.setOnItemClickListener { _, _, pos, _ ->
            if (pos < cats.size) cargarItems(cats[pos].id, null)
        }
        listaItems.setOnItemClickListener { _, _, pos, _ ->
            if (pos < items.size) abrir(items[pos])
        }
        buscar.setOnEditorActionListener { _, _, _ ->
            val t = buscar.text.toString().trim()
            if (t.length >= 2) cargarItems(null, t)
            true
        }

        cargarCats()
    }

    private fun cambiar(m: Int) {
        modo = m
        cargarCats()
    }

    private fun cargarCats() {
        estado.text = "Cargando categorías..."
        listaCats.adapter = Adaptador(emptyList())
        listaItems.adapter = Adaptador(emptyList())
        cats = emptyList()
        items = emptyList()
        val m = modo
        Thread {
            val c = Api.categorias(m)
            runOnUiThread {
                if (isFinishing || m != modo) return@runOnUiThread
                cats = c
                listaCats.adapter = Adaptador(c.map { it.name })
                estado.text = if (c.isEmpty()) "No se pudieron cargar las categorías" else "Elige una categoría"
                if (c.isNotEmpty()) listaCats.requestFocus()
            }
        }.start()
    }

    private fun cargarItems(cat: String?, filtro: String?) {
        estado.text = "Cargando..."
        val m = modo
        Thread {
            var r = Api.items(m, cat)
            if (filtro != null) {
                val f = filtro.lowercase()
                r = r.filter { it.name.lowercase().contains(f) }.take(300)
            }
            val res = r
            runOnUiThread {
                if (isFinishing || m != modo) return@runOnUiThread
                items = res
                listaItems.adapter = Adaptador(res.map { it.name })
                estado.text = if (res.isEmpty()) "No hay resultados" else res.size.toString() + " resultados"
                if (res.isNotEmpty()) listaItems.requestFocus()
            }
        }.start()
    }

    private fun abrir(x: Item) {
        when (modo) {
            0 -> reproducir(Api.urlLive(x.id, "m3u8"), Api.urlLive(x.id, "ts"), x.name)
            1 -> reproducir(Api.urlVod(x.id, x.ext), null, x.name)
            else -> episodios(x)
        }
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
                    .setItems(nombres) { _, i -> reproducir(Api.urlSerie(e[i].id, e[i].ext), null, e[i].name) }
                    .show()
            }
        }.start()
    }

    private fun reproducir(url: String, alt: String?, titulo: String) {
        val i = Intent(this, PlayerActivity::class.java)
        i.putExtra("url", url)
        i.putExtra("alt", alt)
        i.putExtra("titulo", titulo)
        startActivity(i)
    }
}
