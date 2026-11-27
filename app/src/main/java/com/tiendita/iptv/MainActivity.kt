package com.tiendita.iptv

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var usuario: EditText
    private lateinit var clave: EditText
    private lateinit var boton: Button
    private lateinit var estado: TextView

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER
        root.setBackgroundColor(Color.parseColor("#101820"))
        root.setPadding(dp(32), dp(24), dp(32), dp(24))

        val titulo = TextView(this)
        titulo.text = "IPTV La Tiendita de Fer"
        titulo.setTextColor(Color.WHITE)
        titulo.textSize = 30f
        titulo.gravity = Gravity.CENTER
        titulo.setPadding(0, 0, 0, dp(8))
        root.addView(titulo)

        val sub = TextView(this)
        sub.text = "Entra con tu usuario y contraseña de IPTV"
        sub.setTextColor(Color.LTGRAY)
        sub.textSize = 16f
        sub.gravity = Gravity.CENTER
        sub.setPadding(0, 0, 0, dp(24))
        root.addView(sub)

        val form = LinearLayout(this)
        form.orientation = LinearLayout.VERTICAL
        root.addView(form, LinearLayout.LayoutParams(dp(420), LinearLayout.LayoutParams.WRAP_CONTENT))

        usuario = EditText(this)
        usuario.hint = "Usuario"
        usuario.setSingleLine(true)
        usuario.setTextColor(Color.WHITE)
        usuario.setHintTextColor(Color.GRAY)
        usuario.imeOptions = EditorInfo.IME_ACTION_NEXT
        form.addView(usuario)

        clave = EditText(this)
        clave.hint = "Contraseña"
        clave.setSingleLine(true)
        clave.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        clave.setTextColor(Color.WHITE)
        clave.setHintTextColor(Color.GRAY)
        clave.imeOptions = EditorInfo.IME_ACTION_DONE
        form.addView(clave)

        boton = Button(this)
        boton.text = "ENTRAR"
        form.addView(boton)

        estado = TextView(this)
        estado.setTextColor(Color.LTGRAY)
        estado.textSize = 16f
        estado.gravity = Gravity.CENTER
        estado.setPadding(0, dp(16), 0, 0)
        form.addView(estado)

        setContentView(root)

        boton.setOnClickListener { entrar(usuario.text.toString().trim(), clave.text.toString().trim()) }
        clave.setOnEditorActionListener { _, _, _ ->
            boton.performClick()
            true
        }

        val sp = getSharedPreferences("tiendita", 0)
        val u = sp.getString("u", null)
        val p = sp.getString("p", null)
        if (u != null && p != null) {
            usuario.setText(u)
            clave.setText(p)
            entrar(u, p)
        }
    }

    private fun mostrar(t: String) {
        estado.setTextColor(Color.parseColor("#FF6B6B"))
        estado.text = t
        boton.isEnabled = true
    }

    private fun entrar(u: String, p: String) {
        if (u.isEmpty() || p.isEmpty()) {
            mostrar("Escribe tu usuario y contraseña")
            return
        }
        boton.isEnabled = false
        estado.setTextColor(Color.LTGRAY)
        estado.text = "Conectando..."
        Thread {
            val r = Api.login(this, u, p)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                when (r) {
                    "ok" -> {
                        startActivity(Intent(this, BrowseActivity::class.java))
                        finish()
                    }
                    "bad" -> mostrar("Usuario o contraseña incorrectos")
                    "exp" -> mostrar("Tu cuenta está caducada. Contacta con La Tiendita de Fer")
                    else -> mostrar("No hay conexión con el servidor. Revisa tu internet e inténtalo otra vez")
                }
            }
        }.start()
    }
}
