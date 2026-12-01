package com.tiendita.iptv

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.View
import android.view.animation.LinearInterpolator

// Fondo vivo: cuatro manchas de luz de colores que se mueven despacio por detras de todo.
class AuroraView(ctx: Context) : View(ctx) {
    private val colores = intArrayOf(0xFF7C3AED.toInt(), 0xFFDB2777.toInt(), 0xFF2563EB.toInt(), 0xFFFFC83D.toInt())
    private val alfas = intArrayOf(0x70, 0x66, 0x55, 0x30)
    private val kx = intArrayOf(1, 1, 2, 1)
    private val ky = intArrayOf(1, 2, 1, 3)
    private val pinturas = Array(4) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val shaders = arrayOfNulls<RadialGradient>(4)
    private val m = Matrix()
    private var t = 0f
    private var ultimo = 0L
    private val estatico: Boolean = try {
        (ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isLowRamDevice
    } catch (e: Exception) {
        false
    }
    private val esTv: Boolean = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION
    private val intervalo: Long = if (esTv) 50L else 32L

    // Particulas de luz que suben despacio y brillan
    private val nPart: Int = if (estatico) 0 else if (esTv) 10 else 24
    private val rnd = java.util.Random(11)
    private val px = FloatArray(nPart) { rnd.nextFloat() }
    private val py = FloatArray(nPart) { rnd.nextFloat() }
    private val pr = FloatArray(nPart) { (1.2f + rnd.nextFloat() * 3.2f) * ctx.resources.displayMetrics.density }
    private val pk = IntArray(nPart) { 1 + rnd.nextInt(3) }
    private val pj = IntArray(nPart) { 1 + rnd.nextInt(4) }
    private val pc = IntArray(nPart) { colores[rnd.nextInt(4)] }
    private val pp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 30000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            t = it.animatedValue as Float
            val ahora = System.currentTimeMillis()
            if (ahora - ultimo > intervalo) {
                ultimo = ahora
                invalidate()
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val r = Math.max(w, h) * 0.62f
        for (i in 0 until 4) {
            val c = colores[i]
            val s = RadialGradient(0f, 0f, r * (0.8f + 0.12f * i), (c and 0x00FFFFFF) or (alfas[i] shl 24), c and 0x00FFFFFF, Shader.TileMode.CLAMP)
            shaders[i] = s
            pinturas[i].shader = s
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // En aparatos con poca memoria el fondo queda quieto para que todo vaya fluido
        if (!estatico) anim.start()
    }

    override fun onDetachedFromWindow() {
        anim.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(0xFF070B18.toInt())
        val w = width.toFloat()
        val h = height.toFloat()
        val tau = (Math.PI * 2).toFloat()
        for (i in 0 until 4) {
            val ax = t * tau * kx[i] + i * 1.7f
            val ay = t * tau * ky[i] + i * 2.3f
            val cx = w * (0.5f + 0.42f * Math.cos(ax.toDouble()).toFloat())
            val cy = h * (0.5f + 0.42f * Math.sin(ay.toDouble()).toFloat())
            m.setTranslate(cx, cy)
            shaders[i]?.setLocalMatrix(m)
            c.drawRect(0f, 0f, w, h, pinturas[i])
        }
        for (i in 0 until nPart) {
            val y = (((py[i] - t * pk[i]) % 1f) + 1f) % 1f
            val x = px[i] + 0.025f * Math.sin((t * tau * pj[i] + i).toDouble()).toFloat()
            val tw = 0.5f + 0.5f * Math.sin((t * tau * pj[i] * 2 + i * 1.3f).toDouble()).toFloat()
            pp.color = (pc[i] and 0x00FFFFFF) or ((40 + (110 * tw).toInt()) shl 24)
            c.drawCircle(x * w, y * h, pr[i], pp)
        }
    }
}

// Aro de luz que gira alrededor del logo.
class AnilloView(ctx: Context) : View(ctx) {
    private val p1 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val p2 = Paint(Paint.ANTI_ALIAS_FLAG)
    private var ang = 0f
    private val anim = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 3200
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            ang = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        p1.style = Paint.Style.STROKE
        p2.style = Paint.Style.STROKE
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val cx = w / 2f
        val cy = h / 2f
        val cols = intArrayOf(0x00FF4D8D, 0xFFFF4D8D.toInt(), 0xFFFFC83D.toInt(), 0xFF7C3AED.toInt(), 0x00FF4D8D)
        val sg = SweepGradient(cx, cy, cols, floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f))
        p1.shader = sg
        p2.shader = sg
        p1.strokeWidth = w * 0.03f
        p2.strokeWidth = w * 0.09f
        p2.alpha = 70
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim.start()
    }

    override fun onDetachedFromWindow() {
        anim.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = width / 2f - p2.strokeWidth
        c.save()
        c.rotate(ang, cx, cy)
        c.drawCircle(cx, cy, r, p2)
        c.drawCircle(cx, cy, r, p1)
        c.restore()
    }
}

// Boton con un destello de luz que lo cruza cada pocos segundos.
class BotonBrillo(ctx: Context) : android.widget.Button(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var fase = 0f
    private val ruta = Path()
    private val rect = RectF()
    private val radio = 14f * ctx.resources.displayMetrics.density
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 3400
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            fase = it.animatedValue as Float
            if (fase > 0.55f) invalidate()
        }
    }

    init {
        setAllCaps(false)
        stateListAnimator = null
        minHeight = 0
        minWidth = 0
        minimumHeight = 0
        minimumWidth = 0
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim.start()
    }

    override fun onDetachedFromWindow() {
        anim.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        if (fase < 0.55f || !isEnabled) return
        val k = (fase - 0.55f) / 0.45f
        val w = width.toFloat()
        val h = height.toFloat()
        val ancho = w * 0.35f
        val x = -ancho + (w + ancho * 2f) * k
        rect.set(0f, 0f, w, h)
        ruta.reset()
        ruta.addRoundRect(rect, radio, radio, Path.Direction.CW)
        c.save()
        c.clipPath(ruta)
        p.shader = LinearGradient(x, 0f, x + ancho, h * 0.4f, intArrayOf(0x00FFFFFF, 0x66FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        c.restore()
    }
}
