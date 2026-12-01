package com.tiendita.iptv

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.view.View
import android.widget.Toast
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var usuario: EditText
    private lateinit var clave: EditText
    private lateinit var boton: Button
    private lateinit var estado: TextView
    private lateinit var rueda: ProgressBar

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun campo(pista: String, password: Boolean): EditText {
        val e = EditText(this)
        e.hint = pista
        e.setSingleLine(true)
        e.textSize = 18f
        e.setTextColor(Color.WHITE)
        e.setHintTextColor(Color.parseColor("#88FFFFFF"))
        e.setBackgroundResource(R.drawable.campo)
        e.setPadding(dp(18), dp(14), dp(18), dp(14))
        if (password) {
            e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            e.imeOptions = EditorInfo.IME_ACTION_DONE
        } else {
            e.imeOptions = EditorInfo.IME_ACTION_NEXT
        }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(12)
        e.layoutParams = lp
        return e
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        try {
            construir()
        } catch (e: Throwable) {
            mostrarFalloAlAbrir(e)
        }
    }

    // Si algo falla al dibujar la pantalla en un aparato raro, se ve el motivo en vez de cerrarse sin mas
    private fun mostrarFalloAlAbrir(e: Throwable) {
        try {
            Api.guardarFallo(applicationContext, e)
        } catch (x: Throwable) {
        }
        val t = TextView(this)
        t.setTextColor(Color.WHITE)
        t.setBackgroundColor(Color.parseColor("#0B1020"))
        t.textSize = 15f
        t.setPadding(dp(24), dp(48), dp(24), dp(24))
        t.text = "No se pudo abrir la pantalla de entrada.\n\nEnvía una captura de este mensaje:\n\n" +
            e.javaClass.simpleName + ": " + (e.message ?: "") + "\n" + (e.stackTrace.firstOrNull()?.toString() ?: "")
        setContentView(t)
    }

    private fun construir() {

        // Si la app se cierra sola, guarda el motivo para verlo en el diagnostico
        val previo = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                Api.guardarFallo(applicationContext, e)
            } catch (x: Exception) {
            }
            previo?.uncaughtException(t, e)
        }

        val scroll = ScrollView(this)
        scroll.isFillViewport = true
        scroll.setBackgroundColor(Color.TRANSPARENT)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER
        root.setPadding(dp(16), dp(24), dp(16), dp(56))
        scroll.addView(root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val ancho = Math.min(dp(460), resources.displayMetrics.widthPixels - dp(32))
        val tarjeta = LinearLayout(this)
        tarjeta.orientation = LinearLayout.VERTICAL
        tarjeta.gravity = Gravity.CENTER_HORIZONTAL
        tarjeta.setBackgroundResource(R.drawable.panel)
        tarjeta.setPadding(dp(28), dp(28), dp(28), dp(28))
        root.addView(tarjeta, LinearLayout.LayoutParams(ancho, ViewGroup.LayoutParams.WRAP_CONTENT))

        tarjeta.alpha = 0f
        tarjeta.translationY = dp(28).toFloat()
        tarjeta.animate().alpha(1f).translationY(0f).setDuration(500).start()

        val marca = ImageView(this)
        marca.setImageResource(R.drawable.marca)
        val caja = FrameLayout(this)
        caja.addView(AnilloView(this), FrameLayout.LayoutParams(dp(150), dp(150)))
        caja.addView(marca, FrameLayout.LayoutParams(dp(110), dp(110), Gravity.CENTER))
        tarjeta.addView(caja, LinearLayout.LayoutParams(dp(150), dp(150)))
        caja.alpha = 0f
        caja.scaleX = 0.4f
        caja.scaleY = 0.4f
        caja.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(80).setDuration(750)
            .setInterpolator(android.view.animation.OvershootInterpolator(1.3f)).start()
        val pulso = android.animation.ObjectAnimator.ofPropertyValuesHolder(
            marca,
            android.animation.PropertyValuesHolder.ofFloat("scaleX", 1f, 1.07f),
            android.animation.PropertyValuesHolder.ofFloat("scaleY", 1f, 1.07f)
        )
        pulso.duration = 1600
        pulso.repeatCount = android.animation.ValueAnimator.INFINITE
        pulso.repeatMode = android.animation.ValueAnimator.REVERSE
        pulso.start()

        val nombre = ImageView(this)
        nombre.setImageResource(R.drawable.nombre)
        val lpn = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lpn.topMargin = dp(8)
        tarjeta.addView(nombre, lpn)

        val sub = TextView(this)
        sub.text = "Entra con tu usuario y contraseña de IPTV"
        sub.setTextColor(Color.parseColor("#B3FFFFFF"))
        sub.textSize = 15f
        sub.gravity = Gravity.CENTER
        sub.setPadding(0, dp(16), 0, dp(8))
        tarjeta.addView(sub)

        usuario = campo("Usuario", false)
        clave = campo("Contraseña", true)
        tarjeta.addView(usuario)
        tarjeta.addView(clave)

        val ver = TextView(this)
        ver.text = "Mostrar contraseña"
        ver.setTextColor(Color.parseColor("#FFC83D"))
        ver.textSize = 14f
        ver.setPadding(dp(4), dp(10), dp(4), dp(4))
        ver.isFocusable = true
        ver.isClickable = true
        ver.setOnClickListener {
            val visible = (clave.inputType and InputType.TYPE_TEXT_VARIATION_PASSWORD) == 0
            clave.inputType = InputType.TYPE_CLASS_TEXT or (if (visible) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
            clave.setSelection(clave.text.length)
            ver.text = if (visible) "Mostrar contraseña" else "Ocultar contraseña"
        }
        val lpv = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lpv.gravity = Gravity.START
        tarjeta.addView(ver, lpv)

        boton = BotonBrillo(this)
        boton.text = "ENTRAR"
        boton.textSize = 18f
        boton.typeface = Typeface.DEFAULT_BOLD
        boton.setTextColor(Color.WHITE)
        boton.setBackgroundResource(R.drawable.boton)
        boton.stateListAnimator = null
        val lpb = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56))
        lpb.topMargin = dp(22)
        tarjeta.addView(boton, lpb)

        estado = TextView(this)
        estado.setTextColor(Color.LTGRAY)
        estado.textSize = 15f
        estado.gravity = Gravity.CENTER
        estado.setPadding(0, dp(16), 0, 0)
        rueda = ProgressBar(this)
        rueda.isIndeterminate = true
        rueda.visibility = View.GONE
        tarjeta.addView(rueda, LinearLayout.LayoutParams(dp(32), dp(32)))
        tarjeta.addView(estado)

        val diag = TextView(this)
        diag.text = "Diagnóstico de conexión"
        diag.setTextColor(Color.parseColor("#FFC83D"))
        diag.textSize = 14f
        diag.gravity = Gravity.CENTER
        diag.setPadding(0, dp(14), 0, dp(4))
        diag.isFocusable = true
        diag.isClickable = true
        diag.setOnClickListener { diagnosticar() }
        tarjeta.addView(diag)

        val spx = getSharedPreferences("tiendita", 0)
        if (spx.getBoolean("fallo_nuevo", false)) {
            spx.edit().putBoolean("fallo_nuevo", false).apply()
            estado.setTextColor(Color.parseColor("#FFD166"))
            estado.text = "La app se cerró sola la última vez. Pulsa «Diagnóstico de conexión» y envíanos la captura."
        }

        val verVersion = TextView(this)
        verVersion.text = "Versión " + packageManager.getPackageInfo(packageName, 0).versionName + " · " + BuildInfo.nombre
        verVersion.setTextColor(Color.parseColor("#66FFFFFF"))
        verVersion.textSize = 12f
        verVersion.gravity = Gravity.CENTER
        verVersion.setPadding(0, dp(12), 0, 0)
        tarjeta.addView(verVersion)

        val aviso = TextView(this)
        aviso.setTextColor(Color.parseColor("#FFD166"))
        aviso.textSize = 14f
        aviso.gravity = Gravity.CENTER
        aviso.setPadding(0, dp(12), 0, 0)
        aviso.visibility = View.GONE
        aviso.isFocusable = true
        tarjeta.addView(aviso)
        Thread {
            val actual = try {
                packageManager.getPackageInfo(packageName, 0).versionName?.substringAfterLast('.')?.toIntOrNull()
            } catch (e: Exception) {
                null
            }
            val nueva = if (actual != null) Api.versionNueva(actual) else null
            if (nueva != null) runOnUiThread {
                if (isFinishing) return@runOnUiThread
                aviso.text = "Hay una versión nueva de la app. Pulsa aquí para descargarla"
                aviso.visibility = View.VISIBLE
                aviso.setOnClickListener {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Api.DESCARGA)))
                    } catch (e: Exception) {
                        Toast.makeText(this, "Descárgala desde: " + Api.DESCARGA, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }.start()

        val fondoVivo = FrameLayout(this)
        fondoVivo.addView(AuroraView(this), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        fondoVivo.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        for (i in 0 until tarjeta.childCount) {
            val c = tarjeta.getChildAt(i)
            c.alpha = 0f
            c.translationY = dp(14).toFloat()
            c.animate().alpha(1f).translationY(0f).setStartDelay(150L + i * 70L).setDuration(380).start()
        }
        setContentView(fondoVivo)
        Actualizador.comprobar(this, fondoVivo)

        boton.setOnClickListener { entrar(usuario.text.toString().trim(), clave.text.toString().trim()) }
        clave.setOnEditorActionListener { _, _, _ ->
            boton.performClick()
            true
        }

        val sp = getSharedPreferences("tiendita", 0)
        val cr = Seguro.leer(this)
        val u = cr?.first
        val p = cr?.second
        if (u != null && p != null) {
            usuario.setText(u)
            clave.setText(p)
            entrar(u, p)
        }
    }

    private fun diagnosticar() {
        estado.setTextColor(Color.LTGRAY)
        estado.text = "Haciendo el diagnóstico..."
        rueda.visibility = View.VISIBLE
        Thread {
            val t = try {
                Api.diagnostico(usuario.text.toString().trim(), clave.text.toString().trim(), this)
            } catch (e: Exception) {
                "Error: " + e
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                rueda.visibility = View.GONE
                estado.text = ""
                val tv = TextView(this)
                tv.text = t
                tv.setTextColor(Color.WHITE)
                tv.textSize = 12f
                tv.typeface = Typeface.MONOSPACE
                tv.setPadding(dp(16), dp(12), dp(16), dp(12))
                val sv = ScrollView(this)
                sv.addView(tv)
                AlertDialog.Builder(this).setTitle("Diagnóstico").setView(sv).setPositiveButton("Cerrar", null).show()
            }
        }.start()
    }

    private fun mostrar(t: String) {
        estado.setTextColor(Color.parseColor("#FF6B8B"))
        estado.text = t
        boton.isEnabled = true
        boton.text = "ENTRAR"
        rueda.visibility = View.GONE
        android.animation.ObjectAnimator.ofFloat(estado, "translationX", 0f, -16f, 16f, -10f, 10f, 0f).setDuration(400).start()
    }

    private fun entrar(u: String, p: String) {
        if (u.isEmpty() || p.isEmpty()) {
            mostrar("Escribe tu usuario y contraseña")
            return
        }
        boton.isEnabled = false
        Api.progreso = { t -> runOnUiThread { if (!isFinishing) estado.text = t } }
        estado.setTextColor(Color.LTGRAY)
        estado.text = "Conectando... puede tardar unos segundos"
        boton.text = "CONECTANDO..."
        rueda.visibility = View.VISIBLE
        Thread {
            val r = Api.login(this, u, p)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                when (r) {
                    "ok" -> {
                        startActivity(Intent(this, InicioActivity::class.java))
                        finish()
                    }
                    "bad" -> mostrar("Usuario o contraseña incorrectos")
                    "exp" -> mostrar("Tu cuenta está caducada. Contacta con La Tiendita de Fer")
                    else -> mostrar("No hay conexión con el servidor. Revisa tu internet e inténtalo otra vez" + (if (Api.ultimoError.isNotEmpty()) "\n(" + Api.ultimoError + ")" else ""))
                }
            }
        }.start()
    }
}
