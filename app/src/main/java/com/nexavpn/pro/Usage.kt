package com.nexavpn.pro

import android.content.Context
import org.json.JSONObject

/**
 * Consommation envoyée à report_usage : chaque connexion a un session_id unique et
 * l'application envoie le TOTAL d'octets de cette session. La base calcule la différence,
 * donc un renvoi ne compte jamais deux fois. Les totaux pas encore confirmés sont gardés
 * sur le téléphone et renvoyés plus tard (coupure réseau, app fermée...).
 */
object Usage {
    private fun p(ctx: Context) = ctx.getSharedPreferences("camer_usage", Context.MODE_PRIVATE)
    private fun k(t: String) = "pending_" + t.trim().uppercase()

    @Synchronized
    fun savePending(ctx: Context, token: String, sessionId: String, total: Long) {
        if (total <= 0) return
        val o = try { JSONObject(p(ctx).getString(k(token), "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        if (o.optLong(sessionId, 0L) < total) o.put(sessionId, total)
        p(ctx).edit().putString(k(token), o.toString()).commit()
    }

    @Synchronized
    fun pendingSessions(ctx: Context, token: String): Map<String, Long> {
        val o = try { JSONObject(p(ctx).getString(k(token), "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        val m = HashMap<String, Long>()
        o.keys().forEach { m[it] = o.optLong(it, 0L) }
        return m
    }

    /** Retire une session une fois son total confirmé par la base. */
    @Synchronized
    fun confirmed(ctx: Context, token: String, sessionId: String, total: Long) {
        val o = try { JSONObject(p(ctx).getString(k(token), "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        if (o.optLong(sessionId, 0L) <= total) o.remove(sessionId)
        p(ctx).edit().putString(k(token), o.toString()).commit()
    }

    @Synchronized
    fun clear(ctx: Context, token: String) { p(ctx).edit().remove(k(token)).commit() }

    /** Octets de la connexion en cours (affichage). */
    fun shown(s: Session): Long = s.usedBytes + (if (VpnState.connected) VpnState.sessionBytes else 0L)

    /** Quota restant à afficher : valeur de la base moins ce qui n'est pas encore confirmé. */
    fun remainingGo(s: Session): Double? {
        val q = s.quotaRemainingGo ?: return null
        val live = (VpnState.quotaGo ?: q)
        val unsent = VpnState.unreported.toDouble() / 1073741824.0
        return (minOf(q, live) - unsent).coerceAtLeast(0.0)
    }
}
