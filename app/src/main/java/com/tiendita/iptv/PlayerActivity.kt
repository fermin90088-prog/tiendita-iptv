package com.tiendita.iptv

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import java.util.Locale

class PlayerActivity : Activity() {
    private var player: ExoPlayer? = null
    private var alt: String? = null
    private var principal = ""
    private var secundaria: String? = null
    private var intentos = 0
    private var listoDesde = 0L
    private var urlReintento = ""
    private var extras: List<String> = emptyList()
    private var enSegundoPlano = false
    private val vigilante = Runnable { if (vivo) reconectarVivo() }
    private val relanzar = Runnable {
        val pl = player ?: return@Runnable
        pl.setMediaItem(itemDe(urlReintento))
        pl.prepare()
        pl.playWhenReady = true
    }
    private var vivo = false
    private var modoReg = -1
    private var itemReg: Item? = null
    private lateinit var vista: PlayerView
    private lateinit var barra: LinearLayout
    private lateinit var titulo: TextView
    private lateinit var aviso: TextView
    private lateinit var indicador: TextView
    private lateinit var btnVel: TextView
    private var modoAjuste = 0
    private var velocidad = 1f
    private var volF = -1f
    private var brilloF = -1f
    private val h = Handler(Looper.getMainLooper())
    private val ocultar = Runnable { if (!vista.isControllerFullyVisible) barra.visibility = View.GONE }
    private val ocultarAviso = Runnable { aviso.visibility = View.GONE }
    private val ocultarIndicador = Runnable { indicador.visibility = View.GONE }
    private val tick = object : Runnable {
        override fun run() {
            guardar()
            h.postDelayed(this, 20000)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun chipP(texto: String, accion: () -> Unit): TextView {
        val t = TextView(this)
        t.text = texto
        t.setTextColor(Color.WHITE)
        t.textSize = 16f
        t.typeface = Typeface.DEFAULT_BOLD
        t.gravity = Gravity.CENTER
        t.setPadding(dp(14), dp(8), dp(14), dp(8))
        t.setBackgroundResource(R.drawable.chip)
        t.isFocusable = true
        t.isClickable = true
        t.setOnClickListener { accion() }
        return t
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        // Pantalla siempre encendida mientras se reproduce
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Api.restaurar(this)
        val url = intent.getStringExtra("url")
        if (url == null) {
            finish()
            return
        }
        vivo = intent.getBooleanExtra("vivo", false)

        modoReg = intent.getIntExtra("modo", -1)
        val idReg = intent.getStringExtra("id")
        if (modoReg >= 1 && idReg != null) {
            itemReg = Item(
                idReg,
                intent.getStringExtra("titulo") ?: "",
                intent.getStringExtra("ext") ?: "mp4",
                intent.getStringExtra("img") ?: ""
            )
        }
        val inicio = if (idReg != null && modoReg >= 1) Guardado.posicion(this, modoReg, idReg) else 0L

        val raiz = FrameLayout(this)
        raiz.setBackgroundColor(Color.BLACK)
        vista = PlayerView(this)
        vista.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
        vista.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        raiz.addView(vista, FrameLayout.LayoutParams(-1, -1))

        // Barra de arriba: volver, titulo, formato de imagen, audio y subtitulos, velocidad
        barra = LinearLayout(this)
        barra.orientation = LinearLayout.HORIZONTAL
        barra.gravity = Gravity.CENTER_VERTICAL
        barra.setBackgroundResource(R.drawable.titulo_bg)
        barra.setPadding(dp(16), dp(12), dp(16), dp(40))
        barra.visibility = View.GONE
        barra.addView(chipP("←") { finish() })
        titulo = TextView(this)
        titulo.setTextColor(Color.WHITE)
        titulo.textSize = 20f
        titulo.typeface = Typeface.DEFAULT_BOLD
        titulo.maxLines = 1
        titulo.setShadowLayer(8f, 0f, 2f, Color.BLACK)
        val lpt = LinearLayout.LayoutParams(0, -2, 1f)
        lpt.setMargins(dp(14), 0, dp(10), 0)
        barra.addView(titulo, lpt)
        btnVel = chipP("1x") { cambiarVelocidad() }
        val lpm = LinearLayout.LayoutParams(-2, -2)
        lpm.setMargins(dp(6), 0, 0, 0)
        if (!vivo) barra.addView(btnVel, lpm)
        barra.addView(chipP("🎧") { elegirPistas() }, lpm)
        barra.addView(chipP("⤢") { cambiarAspecto() }, lpm)
        raiz.addView(barra, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        aviso = TextView(this)
        aviso.setTextColor(Color.WHITE)
        aviso.textSize = 15f
        aviso.typeface = Typeface.DEFAULT_BOLD
        aviso.setBackgroundResource(R.drawable.panel)
        aviso.setPadding(dp(18), dp(10), dp(18), dp(10))
        aviso.visibility = View.GONE
        val lpa = FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        lpa.topMargin = dp(90)
        raiz.addView(aviso, lpa)

        indicador = TextView(this)
        indicador.setTextColor(Color.WHITE)
        indicador.textSize = 22f
        indicador.typeface = Typeface.DEFAULT_BOLD
        indicador.setBackgroundResource(R.drawable.panel)
        indicador.setPadding(dp(24), dp(14), dp(24), dp(14))
        indicador.visibility = View.GONE
        raiz.addView(indicador, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        setContentView(raiz)

        vista.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
            h.removeCallbacks(ocultar)
            if (v == View.VISIBLE) {
                barra.alpha = 0f
                barra.visibility = View.VISIBLE
                barra.animate().alpha(1f).setDuration(220).start()
            } else {
                barra.visibility = View.GONE
            }
        })

        // Gestos: toque = mostrar u ocultar controles, doble toque = +-10 s, deslizar = brillo (izquierda) y volumen (derecha)
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (vista.isControllerFullyVisible) vista.hideController() else vista.showController()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (!vivo) {
                    val der = e.x > vista.width / 2
                    saltar(if (der) 10000L else -10000L)
                }
                return true
            }

            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
                if (e1 == null) return false
                if (Math.abs(distanceY) < Math.abs(distanceX)) return false
                if (e1.x > vista.width / 2) ajustarVolumen(distanceY) else ajustarBrillo(distanceY)
                return true
            }
        })
        vista.setOnTouchListener { _, ev ->
            detector.onTouchEvent(ev)
            if (ev.action == MotionEvent.ACTION_UP || ev.action == MotionEvent.ACTION_CANCEL) {
                volF = -1f
                brilloF = -1f
            }
            true
        }

        val http = OkHttpDataSource.Factory(Api.clienteReproductor).setUserAgent(Api.ua)
        // Puntos 2 y 3: tope de memoria del colchón y límite de 1080p en aparatos flojos
        val am = getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val lowRam = am.isLowRamDevice || am.memoryClass <= 128
        val conTope = lowRam || am.memoryClass <= 256
        val topeMemoria = if (lowRam) 24 * 1024 * 1024 else if (am.memoryClass <= 256) 64 * 1024 * 1024 else C.LENGTH_UNSET
        val carga = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                if (vivo) (if (lowRam) 12000 else 25000) else (if (lowRam) 20000 else 40000),
                if (vivo) (if (lowRam) 25000 else 45000) else (if (lowRam) 40000 else 90000),
                2000, 5000,
            )
            .setTargetBufferBytes(topeMemoria)
            .setPrioritizeTimeOverSizeThresholds(!conTope)
            .build()
        val ruedas = DefaultRenderersFactory(this).setEnableDecoderFallback(true)
        val fuente = DefaultMediaSourceFactory(http).setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(8))
        val p = ExoPlayer.Builder(this, ruedas)
            .setLoadControl(carga)
            .setMediaSourceFactory(fuente)
            .build()
        if (lowRam || android.os.Build.MODEL in setOf("AFTSS", "AFTSSS")) {
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setMaxVideoSize(1920, 1080).build()
        }
        vista.setKeepContentOnPlayerReset(true)
        player = p
        vista.player = p

        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(estado: Int) {
                if (estado == Player.STATE_READY) {
                    reintentosVod = 0
                    if (listoDesde == 0L) listoDesde = System.currentTimeMillis()
                    h.removeCallbacks(vigilante)
                } else if (estado == Player.STATE_BUFFERING && vivo) {
                    // Si se queda cargando mas de 20 segundos sin dar error, se reconecta
                    h.removeCallbacks(vigilante)
                    h.postDelayed(vigilante, 12000)
                } else if (estado == Player.STATE_ENDED && !vivo) {
                    guardar()
                    siguienteEpisodio()
                } else {
                    h.removeCallbacks(vigilante)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                informarFallo(error)
                if (vivo) {
                    reconectarVivo()
                    return
                }
                // Película o serie: antes de pasar a otra señal se reintenta la misma hasta 2 veces (retoma por donde iba)
                if (reintentosVod < 2) {
                    reintentosVod++
                    p.prepare()
                    p.playWhenReady = true
                    return
                }
                val a = alt
                if (a != null) {
                    alt = null
                    p.setMediaItem(MediaItem.fromUri(a))
                    p.prepare()
                    p.playWhenReady = true
                } else {
                    avisar("No se pudo reproducir. Prueba con otro", 4000)
                }
            }
        })

        iniciar(url, intent.getStringExtra("alt"), intent.getStringExtra("titulo") ?: "", inicio)
        if (itemReg != null) h.postDelayed(tick, 20000)
    }

    private fun avisar(t: String, ms: Long = 2500L) {
        aviso.text = t
        aviso.visibility = View.VISIBLE
        h.removeCallbacks(ocultarAviso)
        h.postDelayed(ocultarAviso, ms)
    }

    private fun mostrarIndicador(t: String) {
        indicador.text = t
        indicador.visibility = View.VISIBLE
        h.removeCallbacks(ocultarIndicador)
        h.postDelayed(ocultarIndicador, 900)
    }

    private fun saltar(ms: Long) {
        val p = player ?: return
        val dur = p.duration
        var destino = p.currentPosition + ms
        if (destino < 0) destino = 0
        if (dur > 0 && destino > dur) destino = dur
        p.seekTo(destino)
        mostrarIndicador(if (ms > 0) "⏩  +10 s" else "⏪  -10 s")
    }

    private fun ajustarVolumen(dy: Float) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (volF < 0) volF = am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
        volF = (volF + dy / vista.height * max * 1.5f).coerceIn(0f, max.toFloat())
        am.setStreamVolume(AudioManager.STREAM_MUSIC, volF.toInt(), 0)
        mostrarIndicador("🔊  " + (volF * 100 / max).toInt() + "%")
    }

    private fun ajustarBrillo(dy: Float) {
        val lp = window.attributes
        if (brilloF < 0) brilloF = if (lp.screenBrightness >= 0) lp.screenBrightness else 0.5f
        brilloF = (brilloF + dy / vista.height * 1.5f).coerceIn(0.02f, 1f)
        lp.screenBrightness = brilloF
        window.attributes = lp
        mostrarIndicador("☀  " + (brilloF * 100).toInt() + "%")
    }

    private fun cambiarAspecto() {
        modoAjuste = (modoAjuste + 1) % 3
        vista.resizeMode = when (modoAjuste) {
            1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        avisar(when (modoAjuste) {
            1 -> "Ampliar (recorta los bordes)"
            2 -> "Estirar a pantalla completa"
            else -> "Ajustar a la pantalla"
        })
    }

    private fun cambiarVelocidad() {
        val p = player ?: return
        val lista = listOf(1f, 1.25f, 1.5f, 2f, 0.75f)
        val i = lista.indexOf(velocidad)
        velocidad = lista[(i + 1) % lista.size]
        p.setPlaybackSpeed(velocidad)
        btnVel.text = (if (velocidad == velocidad.toInt().toFloat()) velocidad.toInt().toString() else velocidad.toString()) + "x"
        avisar("Velocidad " + btnVel.text)
    }

    private fun nombreIdioma(cod: String?): String? {
        if (cod == null || cod == "und") return null
        val n = Locale(cod).displayLanguage
        return if (n.isNullOrEmpty()) cod else n.replaceFirstChar { it.uppercase() }
    }

    // Lista de audios y subtitulos que trae el video
    private fun elegirPistas() {
        val p = player ?: return
        val etiquetas = ArrayList<String>()
        val acciones = ArrayList<() -> Unit>()
        var n = 0
        for (g in p.currentTracks.groups) {
            if (g.type != C.TRACK_TYPE_AUDIO && g.type != C.TRACK_TYPE_TEXT) continue
            for (i in 0 until g.length) {
                if (!g.isTrackSupported(i)) continue
                n++
                val f = g.getTrackFormat(i)
                val nombre = f.label ?: nombreIdioma(f.language) ?: ("Pista " + n)
                val icono = if (g.type == C.TRACK_TYPE_AUDIO) "🎧  " else "💬  "
                etiquetas.add(icono + nombre + (if (g.isTrackSelected(i)) "   ✓" else ""))
                val grupo = g
                val idx = i
                acciones.add {
                    p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(grupo.type, false)
                        .setOverrideForType(TrackSelectionOverride(grupo.mediaTrackGroup, idx))
                        .build()
                }
            }
        }
        etiquetas.add("🚫  Sin subtítulos")
        acciones.add {
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        }
        AlertDialog.Builder(this)
            .setTitle("Audio y subtítulos")
            .setItems(etiquetas.toTypedArray()) { _, i -> acciones[i]() }
            .show()
    }

    private fun siguienteEpisodio() {
        if (modoReg != 2) return
        val lista = Api.colaEp
        val n = Api.posEp + 1
        if (lista.isEmpty() || n >= lista.size) {
            avisar("Fin de la serie", 4000)
            return
        }
        Api.posEp = n
        val e = lista[n]
        val completo = Item(e.id, Api.tituloSerie + " · " + e.name, e.ext, Api.imgSerie)
        itemReg = completo
        avisar("Siguiente: " + e.name.substringAfter(" "), 4000)
        iniciar(Api.urlSerie(e.id, e.ext), null, completo.name, 0L)
    }

    private fun iniciar(url: String, alt2: String?, nombre: String, inicio: Long) {
        alt = alt2
        principal = url
        secundaria = alt2
        extras = if (vivo) (Api.cola.getOrNull(Api.pos)?.let { Api.alternas(it.id) } ?: emptyList()) else emptyList()
        h.removeCallbacks(vigilante)
        intentos = 0
        listoDesde = 0L
        h.removeCallbacks(relanzar)
        titulo.text = nombre
        barra.visibility = View.VISIBLE
        h.removeCallbacks(ocultar)
        h.postDelayed(ocultar, 4000)
        val p = player ?: return
        p.setMediaItem(itemDe(url), inicio)
        p.prepare()
        p.playWhenReady = true
        if (inicio > 0) avisar("Continuando donde lo dejaste")
    }

    // En directo se pide estar unos segundos por detras del vivo: asi un microcorte del origen no se nota.
    private fun itemDe(url: String): MediaItem {
        if (!vivo) return MediaItem.fromUri(url)
        return MediaItem.Builder()
            .setUri(url)
            .setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(10000).build())
            .build()
    }

    // Si el canal en directo se corta, vuelve a conectar solo (alternando los dos formatos) antes de rendirse.
    private var reintentosVod = 0
    private var ultimoInforme = 0L

    // Punto 1: avisa de qué aparato falla y por qué (como mucho 1 aviso cada 20 s)
    private fun informarFallo(error: PlaybackException) {
        val ahora = System.currentTimeMillis()
        if (ahora - ultimoInforme < 20000) return
        ultimoInforme = ahora
        val fmt = player?.videoFormat
        val cuerpo = org.json.JSONObject()
            .put("app", "tiendita-nueva")
            .put("modelo", android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL)
            .put("android", android.os.Build.VERSION.SDK_INT)
            .put("error", error.errorCodeName)
            .put("causa", error.cause?.javaClass?.simpleName ?: "?")
            .put("mensaje", (error.cause?.message ?: error.message ?: "").take(160))
            .put("vivo", vivo)
            .put("intentos", intentos)
            .put("tamano", if (fmt != null) fmt.width.toString() + "x" + fmt.height else "?")
            .put("titulo", intent.getStringExtra("titulo") ?: "")
            .toString()
        Thread {
            try {
                val c = java.net.URL("https://hooks.glideapps.dev/wf/GWTT_khiQzWTkHZoxJi4XFYdYiVLaEzOlFR0W2kVP0-QKuyaAaIq3dJVDlJ22Qcg").openConnection() as java.net.HttpURLConnection
                c.requestMethod = "POST"
                c.doOutput = true
                c.connectTimeout = 5000
                c.readTimeout = 5000
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(cuerpo.toByteArray()) }
                c.responseCode
                c.disconnect()
            } catch (e: Exception) {
            }
        }.start()
    }

    private fun reconectarVivo() {
        h.removeCallbacks(vigilante)
        val ahora = System.currentTimeMillis()
        if (listoDesde > 0 && ahora - listoDesde > 30000) intentos = 0
        listoDesde = 0L
        if (intentos >= 10) {
            avisar("Sin señal de este canal. Prueba con otro", 5000)
            return
        }
        intentos++
        val cand = listOfNotNull(principal, secundaria) + extras
        urlReintento = cand[intentos % cand.size]
        if (intentos >= 2) avisar("Reconectando...  (" + intentos + "/10)", 3000)
        h.removeCallbacks(relanzar)
        h.postDelayed(relanzar, 1500)
    }

    private fun guardar() {
        val p = player ?: return
        val x = itemReg ?: return
        val pos = p.currentPosition
        if (pos < 20000) return
        val d = p.duration
        Guardado.guardarProgreso(this, modoReg, x, pos, if (d > 0) d else 0L)
    }

    private fun canal(i: Int) {
        val lista = Api.cola
        if (lista.isEmpty()) return
        var n = i
        if (n < 0) n = lista.size - 1
        if (n >= lista.size) n = 0
        Api.pos = n
        val x = lista[n]
        iniciar(Api.urlLive(x.id, "m3u8"), Api.urlLive(x.id, "ts"), (n + 1).toString() + "  " + x.name, 0L)
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN) {
            val k = e.keyCode
            if (vivo) {
                val sube = k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_PAGE_UP ||
                    (k == KeyEvent.KEYCODE_DPAD_UP && !vista.isControllerFullyVisible)
                val baja = k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_PAGE_DOWN ||
                    (k == KeyEvent.KEYCODE_DPAD_DOWN && !vista.isControllerFullyVisible)
                if (sube) {
                    canal(Api.pos + 1)
                    return true
                }
                if (baja) {
                    canal(Api.pos - 1)
                    return true
                }
            } else if (!vista.isControllerFullyVisible) {
                // Con el mando y sin controles a la vista: izquierda y derecha saltan 10 segundos
                if (k == KeyEvent.KEYCODE_DPAD_LEFT) {
                    saltar(-10000L)
                    return true
                }
                if (k == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    saltar(10000L)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(e)
    }

    // Al volver a la app con un canal en directo, salta al directo en vez de quedarse con la imagen vieja
    override fun onStart() {
        super.onStart()
        if (enSegundoPlano) {
            enSegundoPlano = false
            if (vivo) {
                intentos = 0
                urlReintento = principal
                h.post(relanzar)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        enSegundoPlano = true
        h.removeCallbacks(vigilante)
        h.removeCallbacks(tick)
        guardar()
        player?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        h.removeCallbacks(ocultar)
        h.removeCallbacks(ocultarAviso)
        h.removeCallbacks(ocultarIndicador)
        h.removeCallbacks(tick)
        h.removeCallbacks(relanzar)
        h.removeCallbacks(vigilante)
        player?.release()
        player = null
    }
}
