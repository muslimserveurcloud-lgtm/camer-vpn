package com.nexavpn.pro

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    /** Identifiant stable de l'appareil : CAMER-XXXX-XXXX-XXXX. */
    val deviceId: String = Device.id(app)

    var session by mutableStateOf(store.load())
        private set
    var busy by mutableStateOf(false)
        private set
    /** Message sur l'écran d'activation. */
    var message by mutableStateOf<String?>(null)
        private set
    /** Blocage durable (quota épuisé, serveur indisponible) : empêche la connexion. */
    var blockReason by mutableStateOf<String?>(null)
        private set
    /** Message ponctuel sur l'écran d'accueil (vérification avant connexion). */
    var notice by mutableStateOf<String?>(null)
        private set
    var checking by mutableStateOf(false)
        private set

    private var fromImport = false

    /** Serveurs gratuits (get_free_servers) : affichage seulement, aucun identifiant. */
    var freeServers by mutableStateOf<List<JSONObject>>(emptyList())
        private set
    var freeLoading by mutableStateOf(false)
        private set
    var freeMessage by mutableStateOf<String?>(null)
        private set

    // ---------- Ancien essai gratuit (non utilisé avec la base CAMER) ----------
    private val trials = TrialStore(app)
    var trial by mutableStateOf(trials.load())
        private set
    var trialStatus by mutableStateOf<String?>(null)
        private set
    var trialBusy by mutableStateOf(false)
        private set
    var trialMessage by mutableStateOf<String?>(null)
        private set
    var justRegistered by mutableStateOf(false)
        private set

    /** L'utilisateur déclare ne pas avoir de données mobiles : activation via VPN autorisée. */
    var noMobileData by mutableStateOf(false)

    init {
        // Revalidation du code à chaque lancement de l'application.
        session?.let {
            if (it.token != FreeQuota.FREE_TOKEN) {
                VpnState.quotaGo = it.quotaRemainingGo
                flushUsage(it.token)
                activate(it.token, silent = true)
            }
        }
        loadFreeServers()
    }

    fun loadFreeServers() {
        viewModelScope.launch {
            freeLoading = true
            try {
                val a = Api.freeServers()
                freeServers = (0 until a.length()).mapNotNull { a.optJSONObject(it) }
                freeMessage = if (freeServers.isEmpty()) "Aucun serveur gratuit pour le moment." else null
            } catch (e: Exception) {
                freeServers = emptyList()
                freeMessage = "Liste des serveurs gratuits indisponible pour le moment."
            }
            freeLoading = false
        }
    }

    /** Renvoie les totaux de session pas encore confirmés par la base. */
    private fun flushUsage(token: String) {
        val app = getApplication<Application>()
        if (VpnState.connected || VpnState.connecting) return
        val pend = Usage.pendingSessions(app, token)
        if (pend.isEmpty()) return
        viewModelScope.launch {
            for ((sid, total) in pend) {
                try {
                    val r = withContext(Dispatchers.IO) { Api.reportUsage(token, deviceId, sid, total) }
                    // ok=true : compté. ok=false : la base refuse de compter (code désactivé...), inutile de renvoyer.
                    Usage.confirmed(app, token, sid, total)
                    if (r.optBoolean("ok", false) && r.has("quota_restant_go") && !r.isNull("quota_restant_go")) {
                        VpnState.quotaGo = r.optDouble("quota_restant_go")
                    }
                } catch (_: Exception) {
                    return@launch // pas de réseau : on réessaiera au prochain lancement
                }
            }
        }
    }

    fun registerTrial(code: String, first: String, last: String, country: String?) {
        trialMessage = "L'essai gratuit se fait avec un code de test fourni par ton revendeur."
    }

    fun checkTrial() {}

    fun clearTrial() {
        trials.clear(); trial = null; trialStatus = null; trialMessage = null
        justRegistered = false
    }

    fun dismissWelcome() { justRegistered = false }

    /** Serveurs gratuits : pas de connexion sans code (aucun identifiant n'est public). */
    fun useFreeServer(server: JSONObject) {
        message = "Pour utiliser ce serveur, saisis un code de test fourni par ton revendeur."
    }

    fun submit(token: String) {
        val t = token.trim()
        if (t.isEmpty()) {
            message = "Saisis ton code d'accès."
            return
        }
        if (!vpnAllowed()) return
        activate(t)
    }

    fun selectServer(i: Int) {
        val s = session ?: return
        if (i < 0 || i >= s.servers.length()) return
        store.saveSelection(i)
        session = s.copy(selectedServerIndex = i)
    }

    fun refresh() {
        session?.let { if (it.token != FreeQuota.FREE_TOKEN) activate(it.token, silent = true) }
    }

    fun logout() {
        store.clear()
        session = null
        message = null
        blockReason = null
        notice = null
        VpnState.quotaGo = null
    }

    /**
     * Revalide le code juste avant la connexion, puis appelle [onOk] si tout est bon.
     * Sans réseau : la dernière validation réussie est acceptée si elle a moins de 12 h.
     */
    fun connectChecked(onOk: () -> Unit) {
        val s = session ?: return
        if (checking) return
        notice = null
        activate(s.token, silent = true, onOk = {
            val cur = session ?: return@activate
            when {
                cur.type == "udp" || cur.type == "slowdns" || cur.type == "dnst" ->
                    notice = "UDP Custom et Slow DNS ne sont pas encore disponibles dans cette version."
                cur.type == "ssh" && cur.credentials.optString("username").isEmpty() ->
                    notice = "Identifiants SSH absents pour ce serveur. Contacte ton revendeur."
                cur.host.isEmpty() || cur.host == "127.0.0.1" ->
                    notice = "Adresse du serveur manquante. Contacte ton revendeur."
                else -> onOk()
            }
        })
    }

    fun importText(raw: String?) {
        val cfg = NexaFile.parse(raw)
        if (cfg == null) {
            message = "Fichier de configuration invalide."
            toast("Fichier de configuration invalide.")
            return
        }
        val target = cfg.device
        if (target != null && !target.equals(deviceId, ignoreCase = true)) {
            val m = "Ce fichier est réservé à un autre appareil ($target). Ton identifiant : $deviceId"
            message = m
            toast(m)
            return
        }
        if (!vpnAllowed()) { toast(message ?: ""); return }
        fromImport = true
        activate(cfg.token)
    }

    fun importUri(uri: Uri) {
        viewModelScope.launch {
            val txt = withContext(Dispatchers.IO) { NexaFile.readUri(getApplication(), uri) }
            importText(txt)
        }
    }

    /** Consigne de l'administrateur : activer avec une connexion normale, sauf sans données mobiles. */
    private fun vpnAllowed(): Boolean {
        if (!noMobileData && NetCheck.vpnActive(getApplication())) {
            message = "Coupe ton VPN et utilise une connexion normale pour activer ton code (consigne de l'administrateur). " +
                "Si tu n'as pas de données mobiles, coche « Je n'ai pas de données mobiles »."
            return false
        }
        return true
    }

    private fun toast(msg: String) {
        Toast.makeText(getApplication<Application>(), msg, Toast.LENGTH_LONG).show()
    }

    private fun activate(token: String, silent: Boolean = false, onOk: (() -> Unit)? = null) {
        viewModelScope.launch {
            if (!silent) busy = true
            if (onOk != null) checking = true
            if (!silent) message = null
            when (val r = Api.validate(token, deviceId)) {
                is Act.Ok -> {
                    val n = r.session.servers.length()
                    val sel = store.selection()
                    val ns = if (sel in 0 until n) r.session.copy(selectedServerIndex = sel) else r.session
                    store.save(ns)
                    session = ns
                    blockReason = null
                    message = null
                    VpnState.quotaGo = ns.quotaRemainingGo
                    if (fromImport) toast("Code activé : ${ns.serverName}")
                    onOk?.invoke()
                }
                is Act.Fail -> {
                    val txt = AppErrors.text(r.status)
                    if (r.status in AppErrors.HARD) {
                        logout()
                        message = txt
                    } else if (session != null) {
                        blockReason = txt
                        if (onOk != null) notice = txt
                    } else {
                        message = txt
                    }
                    if (fromImport) toast(txt)
                }
                is Act.NetErr -> {
                    val cur = session
                    val last = cur?.raw?.optLong("validated_at", 0L) ?: 0L
                    if (onOk != null) {
                        if (cur != null && blockReason == null &&
                            System.currentTimeMillis() - last < Config.OFFLINE_GRACE_MS) {
                            onOk()
                        } else {
                            notice = "Impossible de vérifier ton code : pas d'accès Internet. Active tes données mobiles et réessaie."
                        }
                    } else if (!silent) {
                        message = "Connexion impossible. Vérifie ton réseau."
                    }
                    if (fromImport) toast("Connexion impossible. Vérifie ton réseau.")
                }
            }
            fromImport = false
            busy = false
            checking = false
        }
    }
}
