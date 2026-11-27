package com.tiendita.iptv

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object Imagenes {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val pool = Executors.newFixedThreadPool(4)
    private val handler = Handler(Looper.getMainLooper())

    fun cargar(v: ImageView, url: String, ancho: Int) {
        v.tag = url
        v.setImageDrawable(null)
        val c = cache.get(url)
        if (c != null) {
            v.setImageBitmap(c)
            return
        }
        pool.execute {
            val bmp = descargar(url, ancho)
            if (bmp != null) {
                cache.put(url, bmp)
                handler.post {
                    if (v.tag == url) v.setImageBitmap(bmp)
                }
            }
        }
    }

    private fun descargar(url: String, ancho: Int): Bitmap? {
        return try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 10000
            c.setRequestProperty("User-Agent", "Mozilla/5.0")
            val bytes = c.inputStream.use { it.readBytes() }
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            var s = 1
            while (o.outWidth / (s * 2) >= ancho) s *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = s
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o2)
        } catch (e: Throwable) {
            null
        }
    }
}
