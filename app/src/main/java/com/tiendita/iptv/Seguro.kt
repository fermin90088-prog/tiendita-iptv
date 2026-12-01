package com.tiendita.iptv

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

// Guarda el usuario y la contrasena cifrados con una clave que vive dentro del aparato.
// Si el aparato no lo permite, cae al almacenamiento normal para que la app siga funcionando.
object Seguro {
    private fun cifradas(ctx: Context): SharedPreferences? = try {
        val clave = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            ctx,
            "tiendita_seguro",
            clave,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Throwable) {
        null
    }

    private fun normales(ctx: Context): SharedPreferences = ctx.getSharedPreferences("tiendita", 0)

    fun guardar(ctx: Context, u: String, p: String) {
        val s = cifradas(ctx)
        try {
            if (s != null) {
                s.edit().putString("u", u).putString("p", p).apply()
                normales(ctx).edit().remove("u").remove("p").apply()
                return
            }
        } catch (e: Throwable) {
        }
        normales(ctx).edit().putString("u", u).putString("p", p).apply()
    }

    fun leer(ctx: Context): Pair<String, String>? {
        try {
            val s = cifradas(ctx)
            if (s != null) {
                val u = s.getString("u", null)
                val p = s.getString("p", null)
                if (u != null && p != null) return Pair(u, p)
            }
        } catch (e: Throwable) {
        }
        // Versiones anteriores lo guardaban sin cifrar: se recoge y se pasa al cifrado
        val n = normales(ctx)
        val u = n.getString("u", null)
        val p = n.getString("p", null)
        if (u != null && p != null) {
            guardar(ctx, u, p)
            return Pair(u, p)
        }
        return null
    }

    fun borrar(ctx: Context) {
        try {
            cifradas(ctx)?.edit()?.remove("u")?.remove("p")?.apply()
        } catch (e: Throwable) {
        }
        normales(ctx).edit().remove("u").remove("p").apply()
    }
}
