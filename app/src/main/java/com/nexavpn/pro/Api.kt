package com.nexavpn.pro

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed class Act {
    data class Ok(val session: Session) : Act()
    data class Fail(val status: String) : Act()
    data class NetErr(val msg: String) : Act()
}

/** Messages clairs pour chaque erreur renvoyée par la base CAMER. */
object AppErrors {
    /** Erreurs qui invalident le code sur ce téléphone : retour à l'écran d'activation. */
    val HARD = setOf(
        "code_introuvable", "code_desactive", "code_expire",
        "autre_appareil", "max_appareils", "appareil_bloque", "requete_invalide"
    )

    fun text(e: String): String = when (e) {
        "code_introuvable" -> "Code introuvable. Vérifie la saisie ou contacte ton revendeur."
        "code_desactive" -> "Ce code a été désactivé. Contacte ton revendeur."
        "code_expire" -> "Ce code a expiré. Contacte ton revendeur pour le renouveler."
        "autre_appareil" -> "Ce code est déjà lié à un autre téléphone."
        "max_appareils" -> "Nombre maximum d'appareils atteint pour ce code."
        "quota_epuise" -> "Ton quota de données est épuisé. Contacte ton revendeur pour recharger."
        "appareil_bloque" -> "Ce téléphone a été bloqué pour ce code. Contacte ton revendeur."
        "serveur_indisponible" -> "Aucun serveur disponible pour ce code pour le moment. Contacte ton revendeur."
        "requete_invalide" -> "Requête invalide. Vérifie le code saisi ou mets l'application à jour."
        "valeur_incoherente" -> "Consommation refusée par le serveur (valeur incohérente)."
        else -> if (e.contains(' ')) e else "Erreur inconnue ($e)."
    }
}

object Api {
    private suspend fun call(fn: String, body: JSONObject): String = withContext(Dispatchers.IO) {
        val c = URL("${Config.SUPABASE_URL}/rest/v1/rpc/$fn").openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("apikey", Config.SUPABASE_KEY)
            c.setRequestProperty("Authorization", "Bearer ${Config.SUPABASE_KEY}")
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IOException("HTTP $code")
            text
        } finally {
            c.disconnect()
        }
    }

    private suspend fun rpc(fn: String, body: JSONObject): JSONObject = JSONObject(call(fn, body))

    /** Appel RPC public qui renvoie le corps JSON. */
    suspend fun rpcPublic(fn: String, body: JSONObject): JSONObject = rpc(fn, body)

    /** Normalise le type de serveur envoyé par le panneau. */
    fun normType(t: String): String {
        val x = t.trim().lowercase()
        return when {
            x.contains("ssh") -> "ssh"
            x.contains("vless") -> "vless"
            x.contains("vmess") -> "vmess"
            x.contains("trojan") -> "trojan"
            x.contains("udp") -> "udp"
            x.contains("dns") -> "slowdns"
            x.isEmpty() -> "ssh"
            else -> x
        }
    }

    /** Convertit la réponse de validate_code au format de session de l'application. */
    fun toRaw(r: JSONObject): JSONObject {
        val srv = r.optJSONObject("server") ?: JSONObject()
        val s = JSONObject()
        fun copyStr(from: String, to: String) {
            if (!srv.isNull(from)) s.put(to, srv.get(from).toString())
        }
        copyStr("id", "id")
        s.put("name", if (srv.isNull("nom")) "Serveur CAMER" else srv.getString("nom"))
        copyStr("pays", "country")
        copyStr("drapeau", "flag")
        copyStr("operateur", "operator")
        s.put("protocol", normType(if (srv.isNull("type")) "" else srv.getString("type")))
        if (!srv.isNull("host")) s.put("host", srv.getString("host").trim())
        s.put("port", srv.optInt("port", 443))
        val cfg = srv.opt("config")
        val cfgObj = when (cfg) {
            is JSONObject -> cfg
            is String -> try { JSONObject(cfg) } catch (_: Exception) { null }
            else -> null
        }
        if (cfgObj != null) s.put("config", cfgObj)
        // credentials peut être absent ou null : on n'ajoute rien dans ce cas.
        srv.optJSONObject("credentials")?.let { s.put("credentials", it) }

        val raw = JSONObject().put("servers", JSONArray().put(s))
        if (!r.isNull("expire_at")) raw.put("expires_at", r.getString("expire_at"))
        if (!r.isNull("quota_restant_go")) raw.put("quota_restant_go", r.optDouble("quota_restant_go", 0.0))
        if (!r.isNull("max_appareils")) raw.put("max_appareils", r.optInt("max_appareils", 1))
        raw.put("validated_at", System.currentTimeMillis())
        return raw
    }

    /** POST /rpc/validate_code : à chaque lancement et avant chaque connexion. */
    suspend fun validate(code: String, deviceId: String): Act = try {
        val c = code.trim().uppercase()
        val r = rpc("validate_code", JSONObject().put("p_code", c).put("p_device_id", deviceId))
        if (r.optBoolean("ok", false)) Act.Ok(Session(c, toRaw(r)))
        else Act.Fail(r.optString("error", "code_introuvable"))
    } catch (e: Exception) {
        Act.NetErr(e.message ?: "Erreur de connexion réseau")
    }

    /** Ancien nom conservé pour l'import de fichiers. */
    suspend fun activate(token: String, deviceId: String): Act = validate(token, deviceId)

    /** Liste publique des serveurs gratuits (nom, pays, drapeau, opérateur, type : aucun identifiant). */
    suspend fun freeServers(): JSONArray {
        val t = call("get_free_servers", JSONObject()).trim()
        return if (t.startsWith("[")) JSONArray(t) else JSONArray()
    }

    /** POST /rpc/report_usage : total d'octets de la session en cours (la base calcule la différence). */
    suspend fun reportUsage(code: String, deviceId: String, sessionId: String, total: Long): JSONObject = rpc(
        "report_usage",
        JSONObject().put("p_code", code.trim().uppercase()).put("p_device_id", deviceId)
            .put("p_session_id", sessionId).put("p_octets_total", total)
    )
}
