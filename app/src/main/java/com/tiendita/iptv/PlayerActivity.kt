package com.tiendita.iptv

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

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
    private lateinit var titulo: TextView
    private val h = Handler(Looper.getMainLooper())
    private val ocultar = Runnable { titulo.visibility = View.GONE }
    private val tick = object : Runnable {
        override fun run() {
            guardar()
            h.postDelayed(this, 20000)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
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
        raiz.addView(vista, FrameLayout.LayoutParams(-1, -1))

        titulo = TextView(this)
        titulo.setTextColor(Color.WHITE)
        titulo.textSize = 24f
        titulo.typeface = Typeface.DEFAULT_BOLD
        titulo.setBackgroundResource(R.drawable.titulo_bg)
        titulo.setPadding(dp(32), dp(20), dp(32), dp(48))
        titulo.visibility = View.GONE
        raiz.addView(titulo, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        setContentView(raiz)

        vista.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
            h.removeCallbacks(ocultar)
            titulo.visibility = if (v == View.VISIBLE) View.VISIBLE else View.GONE
        })

        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("VLC/3.0.20 LibVLC/3.0.20")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10000)
            .setReadTimeoutMs(10000)
        val carga = DefaultLoadControl.Builder()
            .setBufferDurationsMs(25000, 60000, 3000, 8000)
            .build()
        val ruedas = DefaultRenderersFactory(this).setEnableDecoderFallback(true)
        val fuente = DefaultMediaSourceFactory(http).setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(8))
        val p = ExoPlayer.Builder(this, ruedas)
            .setLoadControl(carga)
            .setMediaSourceFactory(fuente)
            .build()
        vista.setKeepContentOnPlayerReset(true)
        player = p
        vista.player = p

        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(estado: Int) {
                if (estado == Player.STATE_READY) {
                    if (listoDesde == 0L) listoDesde = System.currentTimeMillis()
                    h.removeCallbacks(vigilante)
                } else if (estado == Player.STATE_BUFFERING && vivo) {
                    // Si se queda cargando mas de 20 segundos sin dar error, se reconecta
                    h.removeCallbacks(vigilante)
                    h.postDelayed(vigilante, 20000)
                } else {
                    h.removeCallbacks(vigilante)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (vivo) {
                    reconectarVivo()
                    return
                }
                val a = alt
                if (a != null) {
                    alt = null
                    p.setMediaItem(MediaItem.fromUri(a))
                    p.prepare()
                    p.playWhenReady = true
                } else {
                    Toast.makeText(this@PlayerActivity, "No se pudo reproducir. Prueba con otro", Toast.LENGTH_LONG).show()
                }
            }
        })

        iniciar(url, intent.getStringExtra("alt"), intent.getStringExtra("titulo") ?: "", inicio)
        if (itemReg != null) h.postDelayed(tick, 20000)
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
        titulo.visibility = View.VISIBLE
        h.removeCallbacks(ocultar)
        h.postDelayed(ocultar, 4000)
        val p = player ?: return
        p.setMediaItem(itemDe(url), inicio)
        p.prepare()
        p.playWhenReady = true
        if (inicio > 0) Toast.makeText(this, "Continuando donde lo dejaste", Toast.LENGTH_SHORT).show()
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
    private fun reconectarVivo() {
        h.removeCallbacks(vigilante)
        val ahora = System.currentTimeMillis()
        if (listoDesde > 0 && ahora - listoDesde > 30000) intentos = 0
        listoDesde = 0L
        if (intentos >= 10) {
            Toast.makeText(this, "Sin senal de este canal. Prueba con otro", Toast.LENGTH_LONG).show()
            return
        }
        intentos++
        val cand = listOfNotNull(principal, secundaria) + extras
        urlReintento = cand[intentos % cand.size]
        if (intentos >= 2) Toast.makeText(this, "Reconectando...", Toast.LENGTH_SHORT).show()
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
        if (vivo && e.action == KeyEvent.ACTION_DOWN) {
            val k = e.keyCode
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
        h.removeCallbacks(tick)
        h.removeCallbacks(relanzar)
        h.removeCallbacks(vigilante)
        player?.release()
        player = null
    }
}
