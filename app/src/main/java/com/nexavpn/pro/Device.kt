package com.nexavpn.pro

import android.content.Context
import android.provider.Settings
import java.security.MessageDigest

object Device {
    private val RE = Regex("^CAMER-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}$")

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("camer_device", Context.MODE_PRIVATE)

    /**
     * Identifiant stable de l'appareil au format CAMER-XXXX-XXXX-XXXX (hexadécimal majuscule).
     * Calculé une fois à partir de l'empreinte du téléphone, puis conservé dans l'application.
     */
    fun id(ctx: Context): String {
        val p = prefs(ctx)
        val saved = p.getString("id", null)
        if (saved != null && RE.matches(saved)) return saved
        val a = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: ""
        val seed = if (a.length >= 8) a else java.util.UUID.randomUUID().toString()
        val h = MessageDigest.getInstance("SHA-256")
            .digest(("camer:" + seed).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02X".format(it) }
        val id = "CAMER-" + h.substring(0, 4) + "-" + h.substring(4, 8) + "-" + h.substring(8, 12)
        p.edit().putString("id", id).apply()
        return id
    }

    /** Compatibilité : un seul identifiant désormais. */
    fun boundId(ctx: Context, token: String): String = id(ctx)
}
