package com.tiendita.iptv

import android.content.Context
import android.net.Uri
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.dnsoverhttps.DnsOverHttps
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.UnknownHostException
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class Item(val id: String, val name: String, val ext: String, val img: String = "", val extra: String = "")

class Detalle(
    val titulo: String,
    val plot: String,
    val genero: String,
    val anio: String,
    val rating: String,
    val duracion: String,
    val fondo: String,
    val portada: String,
    val episodios: List<Item>
)

object Api {
    const val REMOTE = "https://raw.githubusercontent.com/fermin90088-prog/tiendita-iptv/main/servidores.json"
    const val REMOTE_PLAT = "https://raw.githubusercontent.com/fermin90088-prog/tiendita-iptv/main/plataformas.json"
    val EMBEDDED = listOf("http://bacanostyle.online:80", "http://mazcurate.online:80", "http://tebasmalnacido.store:80")

    const val UA_VLC = "VLC/3.0.20 LibVLC/3.0.20"
    val UAS = listOf(
        UA_VLC,
        "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
        "okhttp/4.12.0"
    )
    @Volatile
    var ua: String = UA_VLC

    @Volatile
    var ultimoError: String = ""

    // Para que la pantalla de entrada vea en que intento va
    @Volatile
    var progreso: ((String) -> Unit)? = null

    var base = ""
    var user = ""
    var pass = ""
    private var hostXui = ""
    var dominios: List<String> = emptyList()

    var cola: List<Item> = emptyList()
    var pos = 0

    // Episodios de la serie que se esta viendo, para pasar al siguiente solo
    var colaEp: List<Item> = emptyList()
    var posEp = -1
    var tituloSerie = ""
    var imgSerie = ""

    var platV: Map<String, String> = emptyMap()
    var platS: Map<String, String> = emptyMap()
    private var platListo = false
    private val cacheTodos = HashMap<Int, List<Item>>()

    private val base0: OkHttpClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val doh: List<DnsOverHttps> = listOf(
        DnsOverHttps.Builder().client(base0)
            .url("https://1.1.1.1/dns-query".toHttpUrl())
            .bootstrapDnsHosts(listOf(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("1.0.0.1")))
            .includeIPv6(false).build(),
        DnsOverHttps.Builder().client(base0)
            .url("https://8.8.8.8/dns-query".toHttpUrl())
            .bootstrapDnsHosts(listOf(InetAddress.getByName("8.8.8.8"), InetAddress.getByName("8.8.4.4")))
            .includeIPv6(false).build()
    )

    private fun resolverDoh(host: String): List<InetAddress> {
        for (d in doh) {
            try {
                val r = d.lookup(host)
                if (r.isNotEmpty()) return r
            } catch (e: Exception) {
            }
        }
        throw UnknownHostException(host)
    }

    private val dnsSoloDoh = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> = resolverDoh(hostname)
    }

    private val dnsResistente = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val s = try { Dns.SYSTEM.lookup(hostname) } catch (e: UnknownHostException) { emptyList() }
            return if (s.isNotEmpty()) s else resolverDoh(hostname)
        }
    }

    private fun cliente(dns: Dns, conectar: Long, leer: Long): OkHttpClient =
        base0.newBuilder().dns(dns).connectTimeout(conectar, TimeUnit.MILLISECONDS).readTimeout(leer, TimeUnit.MILLISECONDS).build()

    private val clienteSistema = cliente(Dns.SYSTEM, 8000, 16000)
    private val clienteDoh = cliente(dnsSoloDoh, 12000, 24000)

    val cliente: OkHttpClient = cliente(dnsResistente, 10000, 15000)

    // Para ver canales y peliculas: reutiliza conexiones para ir mas fluido
    val clienteReproductor: OkHttpClient = base0.newBuilder()
        .dns(dnsResistente)
        .connectionPool(ConnectionPool(5, 30, TimeUnit.SECONDS))
        .connectTimeout(10000, TimeUnit.MILLISECONDS)
        .readTimeout(20000, TimeUnit.MILLISECONDS)
        .build()

    private fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")

    private fun get(url: String, timeout: Int = 15000, agente: String = ua, c: OkHttpClient = cliente): String {
        val req = Request.Builder().url(url).header("User-Agent", agente).header("Connection", "close").build()
        val cc = c.newBuilder()
            .connectTimeout(timeout.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout((timeout * 2).toLong(), TimeUnit.MILLISECONDS)
            .build()
        cc.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP " + r.code)
            return r.body?.string() ?: ""
        }
    }

    // Lista de dominios: el ultimo que funciono, los de GitHub (se guardan por si luego no hay acceso) y los de fabrica.
    private fun servers(ctx: Context): List<String> {
        val sp = ctx.getSharedPreferences("tiendita", 0)
        val out = LinkedHashSet<String>()
        try {
            val j = JSONObject(get(REMOTE + "?t=" + System.currentTimeMillis(), 3000))
            val a = j.getJSONArray("servidores")
            val nuevos = ArrayList<String>()
            for (i in 0 until a.length()) nuevos.add(a.getString(i).trim().trimEnd('/'))
            if (nuevos.isNotEmpty()) sp.edit().putString("lista", nuevos.joinToString(",")).apply()
            out.addAll(nuevos)
        } catch (e: Exception) {
            sp.getString("lista", null)?.split(",")?.filter { it.startsWith("http") }?.let { out.addAll(it) }
        }
        for (s in EMBEDDED) out.add(s)
        sp.getString("last", null)?.let { out.add(it) }
        return out.toList()
    }

    private class Res(val s: String, val estado: String, val hostXui: String = "", val error: String = "")

    private fun nombreCorto(s: String): String =
        s.removePrefix("http://").removePrefix("https://").substringBefore("/").substringBefore(":")

    private fun causa(e: Exception): String = when (e) {
        is java.net.SocketTimeoutException -> "tiempo agotado"
        is UnknownHostException -> "no encuentra el dominio"
        is java.net.ConnectException -> "conexion rechazada"
        is org.json.JSONException -> "respuesta rara"
        else -> {
            val msg = e.message ?: e.javaClass.simpleName
            when {
                msg.contains("end of stream", true) -> "el servidor cierra la conexion"
                msg.contains("reset", true) -> "conexion cortada"
                msg.contains("Cleartext", true) -> "http no permitido"
                msg.startsWith("HTTP ") -> "error " + msg.removePrefix("HTTP ").take(3)
                else -> msg.substringBefore("http").trim().ifEmpty { e.javaClass.simpleName }.take(40)
            }
        }
    }

    private fun probar(s: String, u: String, p: String, timeout: Int, agente: String, c: OkHttpClient): Res {
        return try {
            val j = JSONObject(get(s + "/player_api.php?username=" + enc(u) + "&password=" + enc(p), timeout, agente, c))
            val ui = j.optJSONObject("user_info")
            if (ui != null && ui.optInt("auth") == 1) {
                if (ui.optString("status") != "Active") Res(s, "exp")
                else Res(s, "ok", j.optJSONObject("server_info")?.optString("url", "") ?: "")
            } else Res(s, "bad")
        } catch (e: Exception) {
            Res(s, "net", "", nombreCorto(s) + ": " + causa(e))
        }
    }

    fun login(ctx: Context, u: String, p: String): String {
        val lista = servers(ctx)
        dominios = lista
        ultimoError = ""
        for (ronda in 0..2) {
            progreso?.invoke("Conectando... intento " + (ronda + 1) + " de 3")
            val timeout = if (ronda == 0) 8000 else if (ronda == 1) 12000 else 15000
            val agente = UAS[ronda]
            val c = if (ronda == 0) clienteSistema else if (ronda == 1) clienteDoh else cliente
            val pool = Executors.newFixedThreadPool(if (lista.isEmpty()) 1 else lista.size)
            try {
                val cs = ExecutorCompletionService<Res>(pool)
                val futs = lista.map { s -> cs.submit(Callable { probar(s, u, p, timeout, agente, c) }) }
                var rechazado = false
                var caducada = false
                val errores = ArrayList<String>()
                for (i in lista.indices) {
                    val r = cs.take().get()
                    if (r.estado == "ok") {
                        var el = r
                        if (r.s != lista[0]) {
                            try {
                                val f0 = futs[0].get(1500, TimeUnit.MILLISECONDS)
                                if (f0.estado == "ok") el = f0
                            } catch (e: Exception) {
                            }
                        }
                        base = el.s
                        hostXui = el.hostXui
                        user = u
                        pass = p
                        ua = agente
                        ctx.getSharedPreferences("tiendita", 0).edit()
                            .putString("ua", agente).putString("last", el.s).apply()
                        Seguro.guardar(ctx, u, p)
                        return "ok"
                    } else if (r.estado == "exp") caducada = true
                    else if (r.estado == "bad") rechazado = true
                    else if (r.error.isNotEmpty()) errores.add(r.error)
                }
                if (caducada) return "exp"
                if (rechazado) return "bad"
                ultimoError = errores.joinToString(" · ") + " [intento " + (ronda + 1) + "]"
            } finally {
                pool.shutdownNow()
            }
            if (ronda < 2) Thread.sleep(1000)
        }
        return "net"
    }

    fun guardarFallo(ctx: Context, e: Throwable) {
        val txt = e.javaClass.name + ": " + (e.message ?: "") + " @ " + (e.stackTrace.firstOrNull()?.toString() ?: "")
        ctx.getSharedPreferences("tiendita", 0).edit().putString("fallo", txt.take(300)).putBoolean("fallo_nuevo", true).apply()
    }

    fun diagnostico(u: String, p: String, ctx: Context? = null): String {
        val sb = StringBuilder()
        fun linea(t: String) { sb.append(t).append('\n') }
        linea("Version " + BuildInfo.nombre)
        linea("Android " + android.os.Build.VERSION.RELEASE + " (API " + android.os.Build.VERSION.SDK_INT + ") · " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL)
        ctx?.getSharedPreferences("tiendita", 0)?.getString("fallo", null)?.let { linea("Ultimo cierre inesperado: " + it) }
        try {
            val t = System.currentTimeMillis()
            val r = cliente(Dns.SYSTEM, 6000, 6000).newCall(Request.Builder().url("https://www.google.com/generate_204").build()).execute()
            linea("Internet: ok (" + r.code + ", " + (System.currentTimeMillis() - t) + " ms)")
            r.close()
        } catch (e: Exception) {
            linea("Internet: falla (" + causa(e) + ")")
        }
        try {
            val t = System.currentTimeMillis()
            get(REMOTE + "?t=" + t, 5000)
            linea("GitHub: ok (" + (System.currentTimeMillis() - t) + " ms)")
        } catch (e: Exception) {
            linea("GitHub: falla (" + causa(e) + ")")
        }
        linea("")
        val q = if (u.isNotEmpty() && p.isNotEmpty()) "/player_api.php?username=" + enc(u) + "&password=" + enc(p) else "/player_api.php"
        for (s in EMBEDDED) {
            val host = nombreCorto(s)
            linea(host)
            var ip: InetAddress? = null
            try {
                val t = System.currentTimeMillis()
                val r = Dns.SYSTEM.lookup(host)
                ip = r.firstOrNull { it.address.size == 4 } ?: r.firstOrNull()
                linea("  DNS operadora: " + r.joinToString(", ") { it.hostAddress ?: "?" } + " (" + (System.currentTimeMillis() - t) + " ms)")
            } catch (e: Exception) {
                linea("  DNS operadora: falla (" + causa(e) + ")")
            }
            try {
                val t = System.currentTimeMillis()
                val r = resolverDoh(host)
                linea("  DNS seguro: " + r.joinToString(", ") { it.hostAddress ?: "?" } + " (" + (System.currentTimeMillis() - t) + " ms)")
                if (ip == null) ip = r.first()
            } catch (e: Exception) {
                linea("  DNS seguro: falla (" + causa(e) + ")")
            }
            if (ip != null) {
                try {
                    val t = System.currentTimeMillis()
                    Socket().use { it.connect(InetSocketAddress(ip, 80), 6000) }
                    linea("  Conexion al puerto 80: ok (" + (System.currentTimeMillis() - t) + " ms)")
                } catch (e: Exception) {
                    linea("  Conexion al puerto 80: falla (" + causa(e) + ")")
                }
            }
            for (a in listOf(UAS[0], UAS[2])) {
                try {
                    val t = System.currentTimeMillis()
                    val txt = get(s + q, 8000, a, clienteSistema)
                    linea("  Respuesta (" + a.take(6) + "): ok " + txt.length + " bytes (" + (System.currentTimeMillis() - t) + " ms)")
                } catch (e: Exception) {
                    linea("  Respuesta (" + a.take(6) + "): falla (" + causa(e) + ")")
                }
            }
            linea("")
        }
        return sb.toString()
    }

    fun restaurar(ctx: Context): Boolean {
        if (base.isNotEmpty() && user.isNotEmpty()) return true
        val sp = ctx.getSharedPreferences("tiendita", 0)
        val cr = Seguro.leer(ctx)
        val u = cr?.first
        val p = cr?.second
        val ultimo = sp.getString("last", null)
        sp.getString("ua", null)?.let { ua = it }
        if (u == null || p == null || ultimo == null) return false
        user = u
        pass = p
        base = sp.getString("lista", null)?.split(",")?.firstOrNull { it.startsWith("http") } ?: EMBEDDED[0]
        if (dominios.isEmpty()) dominios = (listOf(base) + EMBEDDED + listOf(ultimo)).distinct()
        return true
    }

    const val DESCARGA = "https://github.com/fermin90088-prog/tiendita-iptv/releases/latest/download/tiendita-iptv.apk"

    const val RELEASE_API = "https://api.github.com/repos/fermin90088-prog/tiendita-iptv/releases/latest"

    // Devuelve el numero de la ultima version publicada si es mayor que la instalada; si no, o si falla, null.
    // Numero de la ultima version publicada. Lee la redireccion de la pagina de releases (sin limites de la API) y,
    // si falla, pregunta a la API de GitHub.
    fun ultimaVersion(): Int? {
        try {
            val c = clienteReproductor.newBuilder().followRedirects(false).followSslRedirects(false).build()
            val req = Request.Builder().url("https://github.com/fermin90088-prog/tiendita-iptv/releases/latest").header("User-Agent", "Mozilla/5.0").build()
            c.newCall(req).execute().use { r ->
                val loc = r.header("Location") ?: ""
                val n = loc.substringAfterLast("/tag/", "").removePrefix("v").toIntOrNull()
                if (n != null) return n
            }
        } catch (e: Exception) {
        }
        return try {
            JSONObject(get(RELEASE_API, 5000)).optString("tag_name").removePrefix("v").toIntOrNull()
        } catch (e: Exception) {
            null
        }
    }

    // Interruptor en servidores.json: "actualizacion_obligatoria": true o false. Si no se puede leer, es obligatoria.
    fun actualizacionObligatoria(): Boolean {
        return try {
            JSONObject(get(REMOTE + "?t=" + System.currentTimeMillis(), 4000)).optBoolean("actualizacion_obligatoria", true)
        } catch (e: Exception) {
            true
        }
    }

    // El aviso viejo (un texto pequeno en la entrada) ya no se usa: ahora lo hace el Actualizador
    fun versionNueva(actual: Int): Int? = null

    fun versionNuevaApi(actual: Int): Int? {
        return try {
            val j = JSONObject(get(RELEASE_API, 5000))
            val n = j.optString("tag_name").removePrefix("v").toIntOrNull() ?: return null
            if (n > actual) n else null
        } catch (e: Exception) {
            null
        }
    }

    // ---- Lista directa de Megazord (version de prueba) ----
    // La app entra con la cuenta de Megazord (viene de Fuente, que se rellena al compilar) y enseña sus categorias tal cual.
    @Volatile
    var mega = false
    private var guardadoMega: Array<String>? = null
    private var dominiosMega: List<String> = emptyList()

    fun megazordDisponible(): Boolean = Fuente.base.isNotEmpty() && Fuente.user.isNotEmpty()

    fun entrarMegazord() {
        if (mega || !megazordDisponible()) return
        guardadoMega = arrayOf(base, user, pass, hostXui)
        dominiosMega = dominios
        base = Fuente.base
        user = Fuente.user
        pass = Fuente.pass
        hostXui = ""
        dominios = listOf(base)
        cacheTodos.clear()
        mega = true
    }

    fun salirMegazord() {
        if (!mega) return
        guardadoMega?.let {
            base = it[0]
            user = it[1]
            pass = it[2]
            hostXui = it[3]
        }
        dominios = dominiosMega
        cacheTodos.clear()
        mega = false
    }

    fun limpiarCache() {
        cacheTodos.clear()
        platListo = false
    }

    fun logout(ctx: Context) {
        Seguro.borrar(ctx)
        mega = false
        base = ""
        cacheTodos.clear()
    }

    // Si el dominio actual falla, prueba los demas y se queda con el que conteste.
    private fun api(action: String, extra: String = ""): String {
        val ruta = "/player_api.php?username=" + enc(user) + "&password=" + enc(pass) + "&action=" + action + extra
        try {
            return get(base + ruta, 12000)
        } catch (e: Exception) {
            if (mega) throw e
            for (otro in (dominios + EMBEDDED).distinct().filter { it != base }) {
                try {
                    val r = get(otro + ruta, 20000)
                    base = otro
                    return r
                } catch (e2: Exception) {
                }
            }
            throw e
        }
    }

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

    private fun txt(o: JSONObject?, k: String): String {
        if (o == null || o.isNull(k)) return ""
        val s = o.optString(k, "").trim()
        return if (s == "null") "" else s
    }

    // Ficha de una pelicula o serie: sinopsis, genero, ano, valoracion, fondo y, si es serie, sus episodios
    fun detalle(modo: Int, id: String): Detalle? {
        return try {
            if (modo == 1) {
                val j = JSONObject(api("get_vod_info", "&vod_id=" + enc(id)))
                val i = j.optJSONObject("info") ?: return null
                val bd = i.opt("backdrop_path")
                val fondo = if (bd is JSONArray) bd.optString(0, "") else if (bd is String) bd else ""
                Detalle(
                    txt(i, "name"),
                    txt(i, "plot").ifEmpty { txt(i, "description") },
                    txt(i, "genre"),
                    txt(i, "releasedate").ifEmpty { txt(i, "release_date") }.take(4),
                    txt(i, "rating"),
                    txt(i, "duration"),
                    propia(fondo),
                    propia(txt(i, "movie_image")),
                    emptyList()
                )
            } else {
                val j = JSONObject(api("get_series_info", "&series_id=" + enc(id)))
                val i = j.optJSONObject("info")
                val bd = i?.opt("backdrop_path")
                val fondo = if (bd is JSONArray) bd.optString(0, "") else if (bd is String) bd else ""
                val out = ArrayList<Item>()
                val eps = j.optJSONObject("episodes")
                if (eps != null) {
                    val temporadas = eps.keys().asSequence().toList().sortedBy { it.toIntOrNull() ?: 0 }
                    for (t in temporadas) {
                        val arr = eps.optJSONArray(t) ?: continue
                        for (n in 0 until arr.length()) {
                            val e = arr.optJSONObject(n) ?: continue
                            out.add(Item(e.optString("id"), "T" + t + " E" + e.optString("episode_num") + " - " + e.optString("title"), e.optString("container_extension", "mp4")))
                        }
                    }
                }
                Detalle(
                    txt(i, "name"),
                    txt(i, "plot"),
                    txt(i, "genre"),
                    txt(i, "releaseDate").ifEmpty { txt(i, "releasedate") }.take(4),
                    txt(i, "rating"),
                    txt(i, "episode_run_time"),
                    propia(fondo),
                    propia(txt(i, "cover")),
                    out
                )
            }
        } catch (e: Exception) {
            null
        }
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
