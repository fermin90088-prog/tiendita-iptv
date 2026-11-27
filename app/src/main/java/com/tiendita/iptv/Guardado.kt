package com.tiendita.iptv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Reciente(val modo: Int, val item: Item, val pos: Long, val dur: Long)

// Favoritos y "seguir viendo": se guardan en el propio aparato.
object Guardado {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("tiendita", 0)

    private fun aJson(x: Item): JSONObject =
        JSONObject().put("id", x.id).put("name", x.name).put("ext", x.ext).put("img", x.img).put("extra", x.extra)

    private fun deJson(o: JSONObject): Item =
        Item(o.optString("id"), o.optString("name"), o.optString("ext", "mp4"), o.optString("img"), o.optString("extra"))

    fun favoritos(ctx: Context, modo: Int): List<Item> {
        val out = ArrayList<Item>()
        try {
            val a = JSONArray(sp(ctx).getString("fav_" + modo, "[]"))
            for (i in 0 until a.length()) out.add(deJson(a.getJSONObject(i)))
        } catch (e: Exception) {
        }
        return out
    }

    // Devuelve true si despues de pulsar queda como favorito
    fun alternarFavorito(ctx: Context, modo: Int, x: Item): Boolean {
        val l = ArrayList(favoritos(ctx, modo))
        val ya = l.indexOfFirst { it.id == x.id }
        if (ya >= 0) l.removeAt(ya) else l.add(0, x)
        val a = JSONArray()
        for (f in l.take(300)) a.put(aJson(f))
        sp(ctx).edit().putString("fav_" + modo, a.toString()).apply()
        return ya < 0
    }

    private fun todosRecientes(ctx: Context): ArrayList<Reciente> {
        val out = ArrayList<Reciente>()
        try {
            val a = JSONArray(sp(ctx).getString("seguir", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(Reciente(o.optInt("modo"), deJson(o), o.optLong("pos"), o.optLong("dur")))
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun guardarRecientes(ctx: Context, l: List<Reciente>) {
        val a = JSONArray()
        for (r in l.take(60)) a.put(aJson(r.item).put("modo", r.modo).put("pos", r.pos).put("dur", r.dur))
        sp(ctx).edit().putString("seguir", a.toString()).apply()
    }

    fun recientes(ctx: Context, modo: Int): List<Reciente> = todosRecientes(ctx).filter { it.modo == modo }

    fun posicion(ctx: Context, modo: Int, id: String): Long =
        todosRecientes(ctx).firstOrNull { it.modo == modo && it.item.id == id }?.pos ?: 0L

    // Al pasar del 95% se da por visto y sale de la lista
    fun guardarProgreso(ctx: Context, modo: Int, x: Item, pos: Long, dur: Long) {
        val l = todosRecientes(ctx)
        l.removeAll { it.modo == modo && it.item.id == x.id }
        if (!(dur > 0 && pos > dur * 95 / 100)) l.add(0, Reciente(modo, x, pos, dur))
        guardarRecientes(ctx, l)
    }

    fun quitarReciente(ctx: Context, modo: Int, id: String) {
        val l = todosRecientes(ctx)
        l.removeAll { it.modo == modo && it.item.id == id }
        guardarRecientes(ctx, l)
    }
}
