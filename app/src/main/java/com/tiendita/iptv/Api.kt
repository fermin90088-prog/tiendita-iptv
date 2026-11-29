package com.tiendita.iptv

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors

class Item(val id: String, val name: String, val ext: String, val img: String = "", val extra: String = "")

object Api {
    const val REMOTE = "https://raw.githubusercontent.com/fermin90088-prog/tiendita-iptv/main/servidores.json"
    const val REMOTE_PLAT = "https://raw.githubusercontent.com/fermin90088-prog/tiendita-iptv/main/plataformas.json"
    val EMBEDDED = listOf("http://luzaprendida.online:80", "http://bacanostyle.online:80", "http://mazcurate.online:80", "http://tebasmalnacido.store:80")

    var base = ""
    var user = ""
    var pass = ""
    private var hostXui = ""
    var dominios: List<String> = emptyList()

    // Canales de la categoria abierta, para cambiar de canal en el reproductor
    var cola: List<Item> = emptyList()
    var pos = 0

    // Plataforma de cada pelicula y serie (id -> "netflix,hbo")
    var platV: Map<String, String> = emptyMap()
    var platS: Map<String, String> = emptyMap()
    private var platListo = false
    private val cacheTodos = HashMap<Int, List<Item>>()

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun get(url: String, timeout: Int = 15000): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = timeout
        c.readTimeout = timeout * 2
        c.setRequestProperty("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")
        try {
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun servers(ctx: Context): List<String> {
        val out = LinkedHashSet<String>()
        try {
            val j = JSONObject(get(REMOTE + "?t=" + System.currentTimeMillis(), 6000))
            val a = j.getJSONArray("servidores")
            for (i in 0 until a.length()) out.add(a.getString(i).trim().trimEnd('/'))
        } catch (e: Exception) {
        }
        for (s in EMBEDDED) out.add(s)
        return out.toList()
    }

    private class Res(val s: String, val estado: String, val hostXui: String = "")

    private fun probar(s: String, u: String, p: String): Res {
        return try {
            val j = JSONObject(get(s + "/player_api.php?username=" + enc(u) + "&password=" + enc(p), 6000))
            val ui = j.optJSONObject("user_info")
            if (ui != null && ui.optInt("auth") == 1) {
                if (ui.optString("status") != "Active") Res(s, "exp")
                else Res(s, "ok", j.optJSONObject("server_info")?.optString("url", "") ?: "")
            } else Res(s, "bad")
        } catch (e: Exception) {
            Res(s, "net")
        }
    }

    // Prueba todos los dominios a la vez y entra con el primero que contesta bien.
    // Devuelve: ok, bad (usuario o clave mal), exp (caducada), net (sin conexion)
    fun login(ctx: Context, u: String, p: String): String {
        val lista = servers(ctx)
        dominios = lista
        val pool = Executors.newFixedThreadPool(if (lista.isEmpty()) 1 else lista.size)
        try {
            val cs = ExecutorCompletionService<Res>(pool)
            for (s in lista) cs.submit(Callable { probar(s, u, p) })
            var rechazado = false
            var caducada = false
            for (i in lista.indices) {
                val r = cs.take().get()
                when (r.estado) {
                    "ok" -> {
                        base = r.s
                        hostXui = r.hostXui
                        user = u
                        pass = p
                        ctx.getSharedPreferences("tiendita", 0).edit()
                            .putString("last", r.s).putString("u", u).putString("p", p).apply()
                        return "ok"
                    }
                    "exp" -> caducada = true
                    "bad" -> rechazado = true
                }
            }
            return if (caducada) "exp" else if (rechazado) "bad" else "net"
        } finally {
            pool.shutdownNow()
        }
    }

    // Si Android cerro la app en segundo plano, recupera la sesion guardada sin volver a la pantalla de entrada.
    fun restaurar(ctx: Context): Boolean {
        if (base.isNotEmpty() && user.isNotEmpty()) return true
        val sp = ctx.getSharedPreferences("tiendita", 0)
        val u = sp.getString("u", null)
        val p = sp.getString("p", null)
        val ultimo = sp.getString("last", null)
        if (u == null || p == null || ultimo == null) return false
        user = u
        pass = p
        base = ultimo
        if (dominios.isEmpty()) dominios = (listOf(ultimo) + EMBEDDED).distinct()
        return true
    }

    const val RELEASE_API = "https://api.github.com/repos/fermin90088-prog/tiendita-iptv/releases/latest"
    const val DESCARGA = "https://github.com/fermin90088-prog/tiendita-iptv/releases/latest/download/tiendita-iptv.apk"

    // Devuelve el numero de la ultima version publicada si es mayor que la instalada; si no, o si falla, null.
    fun versionNueva(actual: Int): Int? {
        return try {
            val j = JSONObject(get(RELEASE_API, 5000))
            val n = j.optString("tag_name").removePrefix("v").toIntOrNull() ?: return null
            if (n > actual) n else null
        } catch (e: Exception) {
            null
        }
    }

    // Olvida lo guardado en memoria (peliculas y series por plataforma) para volver a pedirlo al servidor.
    fun limpiarCache() {
        cacheTodos.clear()
        platListo = false
    }

    fun logout(ctx: Context) {
        ctx.getSharedPreferences("tiendita", 0).edit().remove("u").remove("p").apply()
        base = ""
        cacheTodos.clear()
    }

    private fun api(action: String, extra: String = ""): String =
        get(base + "/player_api.php?username=" + enc(user) + "&password=" + enc(pass) + "&action=" + action + extra, 30000)

    private fun array(action: String, extra: String = ""): JSONArray {
        for (i in 0..1) {
            try {
                return JSONArray(api(action, extra))
            } catch (e: Exception) {
                if (i == 0) Thread.sleep(600)
            }
        }
        return JSONArray()
    }

    fun categorias(modo: Int): List<Item> {
        val a = array(
            when (modo) {
                0 -> "get_live_categories"
                1 -> "get_vod_categories"
                else -> "get_series_categories"
            }
        )
        val out = ArrayList<Item>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            out.add(Item(o.optString("category_id"), o.optString("category_name"), ""))
        }
        return out
    }

    fun items(modo: Int, cat: String?): List<Item> {
        val action = when (modo) {
            0 -> "get_live_streams"
            1 -> "get_vod_streams"
            else -> "get_series"
        }
        val a = array(action, if (cat != null) "&category_id=" + enc(cat) else "")
        val out = ArrayList<Item>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val id = if (modo == 2) o.optString("series_id") else o.optString("stream_id")
            val img = if (modo == 2) o.optString("cover") else o.optString("stream_icon")
            out.add(Item(id, o.optString("name"), o.optString("container_extension", "mp4"), propia(img), o.optString("rating")))
        }
        return out
    }

    private fun mapa(o: JSONObject?): Map<String, String> {
        val m = HashMap<String, String>()
        if (o == null) return m
        val ks = o.keys()
        while (ks.hasNext()) {
            val k = ks.next()
            m[k] = o.optString(k)
        }
        return m
    }

    fun cargarPlataformas() {
        if (platListo) return
        try {
            val j = JSONObject(get(REMOTE_PLAT + "?t=" + (System.currentTimeMillis() / 300000), 20000))
            platV = mapa(j.optJSONObject("v"))
            platS = mapa(j.optJSONObject("s"))
            platListo = true
        } catch (e: Exception) {
        }
    }

    fun dePlataforma(modo: Int, clave: String): List<Item> {
        var todos: List<Item>? = cacheTodos[modo]
        if (todos == null) {
            todos = items(modo, null)
            if (todos.isNotEmpty()) cacheTodos[modo] = todos
        }
        val mapa = if (modo == 1) platV else platS
        return todos.filter { mapa[it.id]?.split(",")?.contains(clave) == true }
    }

    fun episodios(serieId: String): List<Item> {
        val out = ArrayList<Item>()
        try {
            val j = JSONObject(api("get_series_info", "&series_id=" + enc(serieId)))
            val eps = j.optJSONObject("episodes") ?: return out
            val temporadas = eps.keys().asSequence().toList().sortedBy { it.toIntOrNull() ?: 0 }
            for (t in temporadas) {
                val arr = eps.optJSONArray(t) ?: continue
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    out.add(
                        Item(
                            e.optString("id"),
                            "T" + t + " E" + e.optString("episode_num") + " - " + e.optString("title"),
                            e.optString("container_extension", "mp4")
                        )
                    )
                }
            }
        } catch (e: Exception) {
        }
        return out
    }

    // Las imagenes que da el XUI traen su propio dominio: se piden por el dominio protegido.
    private fun propia(u: String): String {
        if (hostXui.isEmpty()) return u
        val p = u.indexOf("://")
        if (p < 0) return u
        val fin = u.indexOf('/', p + 3)
        if (fin < 0) return u
        val host = u.substring(p + 3, fin).substringBefore(':')
        return if (host.equals(hostXui, true)) base + u.substring(fin) else u
    }

    private fun ruta(tipo: String, id: String, ext: String): String =
        base + "/" + tipo + "/" + Uri.encode(user) + "/" + Uri.encode(pass) + "/" + id + "." + ext

    fun urlLive(id: String, ext: String) = ruta("live", id, ext)
    fun urlVod(id: String, ext: String) = ruta("movie", id, ext)
    fun urlSerie(id: String, ext: String) = ruta("series", id, ext)

    // El mismo canal pedido por otros dominios, por si el que se usa se cae a mitad
    fun alternas(id: String): List<String> =
        dominios.filter { it != base }.take(3).map { it + "/live/" + Uri.encode(user) + "/" + Uri.encode(pass) + "/" + id + ".ts" }
}
