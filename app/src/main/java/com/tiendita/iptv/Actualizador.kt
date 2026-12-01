package com.tiendita.iptv

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.FileProvider
import java.io.File

// Avisa en pantalla cuando hay una version nueva y la descarga e instala desde la propia app.
object Actualizador {
    private var ignorada = false
    private var listo: File? = null
    private val h = Handler(Looper.getMainLooper())

    fun comprobar(act: Activity, raiz: FrameLayout) {
        if (ignorada) return
        val actual: Int = (try {
            act.packageManager.getPackageInfo(act.packageName, 0).versionName?.substringAfterLast('.')?.toIntOrNull()
        } catch (e: Exception) {
            null
        }) ?: return
        Thread {
            val ultima = Api.ultimaVersion()
            if (ultima != null && ultima > actual) {
                val obligatoria = Api.actualizacionObligatoria()
                act.runOnUiThread {
                    if (act.isFinishing) return@runOnUiThread
                    if (obligatoria) {
                        val i = Intent(act, ActualizacionActivity::class.java)
                        i.putExtra("version", ultima)
                        act.startActivity(i)
                    } else {
                        mostrar(act, raiz, ultima)
                    }
                }
            }
        }.start()
    }

    private fun abrirNavegador(act: Activity) {
        try {
            act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Api.DESCARGA)))
        } catch (e: Exception) {
        }
    }

    private fun instalar(act: Activity, archivo: File, avisar: (String) -> Unit) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !act.packageManager.canRequestPackageInstalls()) {
                avisar("Activa «Permitir de esta fuente» y vuelve a pulsar Actualizar")
                act.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + act.packageName)))
                return
            }
            val uri = FileProvider.getUriForFile(act, act.packageName + ".fileprovider", archivo)
            val i = Intent(Intent.ACTION_VIEW)
            i.setDataAndType(uri, "application/vnd.android.package-archive")
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            act.startActivity(i)
        } catch (e: Throwable) {
            avisar("No se pudo abrir el instalador. Se abre la descarga en el navegador")
            abrirNavegador(act)
        }
    }

    fun descargar(act: Activity, version: Int, avisar: (String) -> Unit, progreso: (Int) -> Unit) {
        val previo = listo
        if (previo != null && previo.exists()) {
            instalar(act, previo, avisar)
            return
        }
        try {
            val dm = act.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val carpeta = act.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: throw IllegalStateException("sin carpeta")
            val destino = File(carpeta, "tiendita-iptv-" + version + ".apk")
            if (destino.exists()) destino.delete()
            val req = DownloadManager.Request(Uri.parse(Api.DESCARGA))
                .setTitle("La Tiendita de Fer")
                .setDescription("Descargando la actualización")
                .setMimeType("application/vnd.android.package-archive")
                .setDestinationUri(Uri.fromFile(destino))
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            val id = dm.enqueue(req)
            avisar("Descargando...")
            val vigilar = object : Runnable {
                override fun run() {
                    try {
                        val c = dm.query(DownloadManager.Query().setFilterById(id))
                        if (c != null && c.moveToFirst()) {
                            val estado = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                            val bajado = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                            c.close()
                            if (estado == DownloadManager.STATUS_SUCCESSFUL) {
                                progreso(100)
                                listo = destino
                                avisar("Listo. Se abre el instalador...")
                                instalar(act, destino, avisar)
                                return
                            }
                            if (estado == DownloadManager.STATUS_FAILED) {
                                avisar("Falló la descarga. Se abre en el navegador")
                                abrirNavegador(act)
                                return
                            }
                            if (total > 0) progreso((bajado * 100 / total).toInt())
                        } else {
                            c?.close()
                        }
                    } catch (e: Throwable) {
                        abrirNavegador(act)
                        return
                    }
                    if (!act.isFinishing) h.postDelayed(this, 600)
                }
            }
            h.postDelayed(vigilar, 600)
        } catch (e: Throwable) {
            avisar("No se pudo descargar aquí. Se abre en el navegador")
            abrirNavegador(act)
        }
    }

    private fun mostrar(act: Activity, raiz: FrameLayout, version: Int) {
        val dens = act.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * dens).toInt()

        val velo = FrameLayout(act)
        velo.setBackgroundColor(Color.parseColor("#E6050814"))
        velo.isClickable = true
        velo.alpha = 0f

        val tarjeta = LinearLayout(act)
        tarjeta.orientation = LinearLayout.VERTICAL
        tarjeta.gravity = Gravity.CENTER_HORIZONTAL
        tarjeta.setBackgroundResource(R.drawable.panel)
        tarjeta.setPadding(dp(26), dp(26), dp(26), dp(22))
        val ancho = Math.min(dp(430), act.resources.displayMetrics.widthPixels - dp(40))
        velo.addView(tarjeta, FrameLayout.LayoutParams(ancho, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        val logo = ImageView(act)
        logo.setImageResource(R.drawable.marca)
        tarjeta.addView(logo, LinearLayout.LayoutParams(dp(76), dp(76)))

        val titulo = TextView(act)
        titulo.text = "Nueva versión disponible"
        titulo.setTextColor(Color.WHITE)
        titulo.textSize = 22f
        titulo.typeface = Typeface.DEFAULT_BOLD
        titulo.gravity = Gravity.CENTER
        titulo.setPadding(0, dp(14), 0, dp(6))
        tarjeta.addView(titulo)

        val texto = TextView(act)
        texto.text = "Hay una versión más reciente de La Tiendita de Fer (v" + version + "). Actualiza para tener las últimas mejoras y que todo funcione bien."
        texto.setTextColor(Color.parseColor("#CCFFFFFF"))
        texto.textSize = 14f
        texto.gravity = Gravity.CENTER
        texto.setLineSpacing(0f, 1.15f)
        tarjeta.addView(texto)

        val barra = ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal)
        barra.max = 100
        barra.visibility = View.GONE
        val lpb = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8))
        lpb.topMargin = dp(16)
        tarjeta.addView(barra, lpb)

        val estado = TextView(act)
        estado.setTextColor(Color.parseColor("#FFC83D"))
        estado.textSize = 13f
        estado.gravity = Gravity.CENTER
        estado.setPadding(0, dp(8), 0, 0)
        estado.visibility = View.GONE
        tarjeta.addView(estado)

        val si = BotonBrillo(act)
        si.text = "Actualizar ahora"
        si.textSize = 17f
        si.typeface = Typeface.DEFAULT_BOLD
        si.setTextColor(Color.WHITE)
        si.setBackgroundResource(R.drawable.boton)
        si.setPadding(dp(20), dp(13), dp(20), dp(13))
        si.isFocusable = true
        val lps = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lps.topMargin = dp(20)
        tarjeta.addView(si, lps)

        val no = TextView(act)
        no.text = "Más tarde"
        no.setTextColor(Color.WHITE)
        no.textSize = 15f
        no.typeface = Typeface.DEFAULT_BOLD
        no.gravity = Gravity.CENTER
        no.setBackgroundResource(R.drawable.chip)
        no.setPadding(dp(20), dp(11), dp(20), dp(11))
        no.isFocusable = true
        no.isClickable = true
        val lpn = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lpn.topMargin = dp(10)
        tarjeta.addView(no, lpn)

        val cerrar = {
            ignorada = true
            velo.animate().alpha(0f).setDuration(200).withEndAction { raiz.removeView(velo) }.start()
        }
        no.setOnClickListener { cerrar() }
        var bajando = false
        si.setOnClickListener {
            if (!bajando) {
                bajando = true
                barra.visibility = View.VISIBLE
                estado.visibility = View.VISIBLE
                descargar(act, version, { t ->
                    act.runOnUiThread {
                        estado.text = t
                        if (t.startsWith("Activa") || t.startsWith("Falló") || t.startsWith("No se pudo")) bajando = false
                    }
                }, { p -> act.runOnUiThread { barra.progress = p } })
            }
        }

        raiz.addView(velo, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        velo.animate().alpha(1f).setDuration(260).start()
        si.requestFocus()
    }
}
