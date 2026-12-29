package com.nexavpn.pro

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Base64

/**
 * Générateur de config pour Xray-core 26.12.22 (aucune dépendance Android : testable en JVM).
 *
 * Règles de ce cycle Xray :
 *  - jamais "allowInsecure" (refusé au démarrage) : verifyPeerCertByName / pinnedPeerCertSha256 à la place ;
 *  - outbounds au format plat : plus de "settings.vnext" ni de "settings.servers" ;
 *  - multiplex dans "settings.multiplex" avec maxInnerConns / xudpMaxInnerConns.
 */

class UnsupportedProtocolException(msg: String) : IllegalArgumentException(msg)

data class XrayServer(
    val protocol: String,            // vless, vmess, trojan, shadowsocks, socks, http, hysteria, wireguard
    val address: String,
    val port: Int,
    val name: String = "",
    // identifiants
    val id: String = "",
    val password: String = "",
    val method: String = "",
    val user: String = "",
    val flow: String = "",
    val encryption: String = "none",
    val vmessSecurity: String = "auto",
    val level: Int? = null,
    // transport
    val network: String = "raw",     // raw, ws, grpc, xhttp, httpupgrade, kcp
    val security: String = "none",   // none, tls, reality
    val sni: String = "",
    val fingerprint: String = "",
    val alpn: List<String> = emptyList(),
    val publicKey: String = "",
    val shortId: String = "",
    val spiderX: String = "",
    val mldsa65Verify: String = "",
    val verifyName: String = "",
    val pinnedSha256: String = "",
    val host: String = "",
    val path: String = "",
    val serviceName: String = "",
    val authority: String = "",
    val grpcMultiMode: Boolean = false,
    val xhttpMode: String = "",
    val headerType: String = "",
    val kcpSeed: String = "",
    // Hysteria2
    val obfs: String = "",
    val obfsPassword: String = "",
    // WireGuard
    val secretKey: String = "",
    val peerPublicKey: String = "",
    val preSharedKey: String = "",
    val localAddresses: List<String> = emptyList(),
    val reserved: List<Int> = emptyList(),
    val mtu: Int = 0,
    // multiplex (0 = pas de mux)
    val muxMaxInnerConns: Int = 0,
    val muxXudpMaxInnerConns: Int = 0
)

object XrayConfig {

    val SUPPORTED = setOf("vless", "vmess", "trojan", "shadowsocks", "socks", "http", "hysteria", "wireguard")
    private val NOT_IN_CORE = setOf("tuic", "anytls", "ssh")

    /** Nom de protocole normalisé (alias des liens et du panel). */
    fun normalizeProtocol(p: String): String = when (p.trim().lowercase()) {
        "ss", "shadowsocks" -> "shadowsocks"
        "socks", "socks5" -> "socks"
        "hy2", "hysteria2", "hysteria" -> "hysteria"
        "wg", "wireguard" -> "wireguard"
        "vitora" -> "vless"
        else -> p.trim().lowercase()
    }

    fun isXray(p: String): Boolean = normalizeProtocol(p) in SUPPORTED

    fun normalizeNetwork(n: String): String = when (n.trim().lowercase()) {
        "", "tcp", "raw" -> "raw"
        "ws", "websocket" -> "ws"
        "grpc", "gun" -> "grpc"
        "xhttp", "splithttp" -> "xhttp"
        "httpupgrade" -> "httpupgrade"
        "kcp", "mkcp" -> "kcp"
        "h2", "http", "quic" -> throw UnsupportedProtocolException(
            "Transport « $n » supprimé dans Xray-core : utilise xhttp."
        )
        else -> throw UnsupportedProtocolException("Transport « $n » non pris en charge.")
    }

    // ------------------------------------------------------------------ outbound

    /** Outbound "proxy". [addr] = adresse à écrire (ex. IP déjà résolue), le SNI garde le nom d'hôte. */
    fun outbound(s: XrayServer, addr: String = s.address): JSONObject {
        val proto = normalizeProtocol(s.protocol)
        if (proto in NOT_IN_CORE) throw UnsupportedProtocolException(
            "${proto.uppercase()} n'est pas dans Xray-core : non supporté par le core actuel."
        )
        if (proto !in SUPPORTED) throw UnsupportedProtocolException("Protocole « ${s.protocol} » non pris en charge.")
        if (s.port !in 1..65535) throw IllegalArgumentException("Port invalide : ${s.port}")

        val out = JSONObject().put("tag", "proxy").put("protocol", proto)
        when (proto) {
            "vless" -> {
                require(s.id.isNotBlank()) { "VLESS : UUID manquant." }
                val st = flat(addr, s.port).put("id", s.id).put("encryption", s.encryption.ifBlank { "none" })
                if (s.flow.isNotBlank()) st.put("flow", s.flow)
                level(st, s); mux(st, s)
                out.put("settings", st)
            }
            "vmess" -> {
                require(s.id.isNotBlank()) { "VMess : UUID manquant." }
                val st = flat(addr, s.port).put("id", s.id).put("security", s.vmessSecurity.ifBlank { "auto" })
                level(st, s); mux(st, s)
                out.put("settings", st)
            }
            "trojan" -> {
                require(s.password.isNotEmpty()) { "Trojan : mot de passe manquant." }
                val st = flat(addr, s.port).put("password", s.password)
                level(st, s)
                out.put("settings", st)
            }
            "shadowsocks" -> {
                require(s.method.isNotBlank() && s.password.isNotEmpty()) { "Shadowsocks : méthode ou mot de passe manquant." }
                val st = flat(addr, s.port).put("method", s.method).put("password", s.password)
                level(st, s)
                out.put("settings", st)
            }
            "socks", "http" -> {
                val st = flat(addr, s.port)
                if (s.user.isNotEmpty()) st.put("user", s.user)
                if (s.password.isNotEmpty()) st.put("pass", s.password)
                level(st, s)
                out.put("settings", st)
            }
            "hysteria" -> {
                // Format natif Xray : protocole "hysteria" version 2 + transport "hysteria".
                out.put("settings", JSONObject().put("version", 2).put("address", addr).put("port", s.port))
            }
            "wireguard" -> {
                require(s.secretKey.isNotBlank() && s.peerPublicKey.isNotBlank()) { "WireGuard : clés manquantes." }
                val peer = JSONObject()
                    .put("publicKey", s.peerPublicKey)
                    .put("endpoint", endpoint(addr, s.port))
                if (s.preSharedKey.isNotBlank()) peer.put("preSharedKey", s.preSharedKey)
                val st = JSONObject()
                    .put("secretKey", s.secretKey)
                    .put("address", JSONArray(s.localAddresses.ifEmpty { listOf("172.16.0.2/32") }))
                    .put("peers", JSONArray().put(peer))
                    .put("noKernelTun", true)
                if (s.mtu > 0) st.put("mtu", s.mtu)
                if (s.reserved.isNotEmpty()) st.put("reserved", JSONArray(s.reserved))
                out.put("settings", st)
                return out // WireGuard n'utilise pas streamSettings
            }
        }
        val stream = stream(s, proto)
        // Xray-core 26.12.22 refuse VLESS (sans chiffrement VLESS) et Trojan sans TLS/REALITY vers une adresse publique.
        if (stream.optString("security") == "none" && !isPrivate(addr) && !isPrivate(s.address)) {
            if (proto == "vless" && s.encryption.ifBlank { "none" } == "none") throw UnsupportedProtocolException(
                "VLESS sans TLS ni REALITY est refusé par Xray-core. Active TLS ou REALITY sur ce serveur, ou utilise VMess."
            )
            if (proto == "trojan") throw UnsupportedProtocolException("Trojan sans TLS est refusé par Xray-core. Active TLS sur ce serveur.")
        }
        out.put("streamSettings", stream)
        return out
    }

    /** Adresse privée (réseau local) : seule exception de Xray pour VLESS/Trojan sans TLS. */
    fun isPrivate(h: String): Boolean {
        val x = h.lowercase().trim('[', ']')
        if (x == "localhost" || x.endsWith(".local") || x.endsWith(".lan") || x.endsWith(".internal")) return true
        val p = x.split('.').mapNotNull { it.toIntOrNull() }
        if (p.size == 4 && !x.contains(':')) {
            return p[0] == 10 || p[0] == 127 || (p[0] == 172 && p[1] in 16..31) || (p[0] == 192 && p[1] == 168) || (p[0] == 169 && p[1] == 254)
        }
        return x == "::1" || x.startsWith("fc") || x.startsWith("fd") || x.startsWith("fe80")
    }

    private fun flat(addr: String, port: Int) = JSONObject().put("address", addr).put("port", port)
    private fun level(st: JSONObject, s: XrayServer) { s.level?.let { st.put("level", it) } }
    private fun mux(st: JSONObject, s: XrayServer) {
        if (s.muxMaxInnerConns <= 0 && s.muxXudpMaxInnerConns <= 0) return
        val m = JSONObject()
        if (s.muxMaxInnerConns > 0) m.put("maxInnerConns", s.muxMaxInnerConns)
        if (s.muxXudpMaxInnerConns > 0) m.put("xudpMaxInnerConns", s.muxXudpMaxInnerConns)
        st.put("multiplex", m)
    }
    private fun endpoint(addr: String, port: Int) = if (addr.contains(':') && !addr.startsWith("[")) "[$addr]:$port" else "$addr:$port"

    private fun cleanPin(v: String) = v.split(",").map { it.replace(":", "").replace(" ", "").trim() }
        .filter { it.isNotEmpty() }.joinToString(",")

    // ------------------------------------------------------------------ streamSettings

    fun stream(s: XrayServer, proto: String = normalizeProtocol(s.protocol)): JSONObject {
        if (proto == "hysteria") {
            val tls = tls(s, defaultAlpn = listOf("h3"))
            val st = JSONObject().put("network", "hysteria").put("security", "tls").put("tlsSettings", tls)
                .put("hysteriaSettings", JSONObject().put("version", 2).put("auth", s.password))
            if (s.obfs.equals("salamander", true) && s.obfsPassword.isNotEmpty()) {
                st.put("finalmask", JSONObject().put("udp", JSONArray().put(
                    JSONObject().put("type", "salamander").put("settings", JSONObject().put("password", s.obfsPassword))
                )))
            }
            return st
        }
        val net = normalizeNetwork(s.network)
        val sec = s.security.trim().lowercase().ifEmpty { "none" }
        val st = JSONObject().put("network", net).put("security", sec)
        when (sec) {
            "none" -> {}
            "tls" -> st.put("tlsSettings", tls(s))
            "reality" -> {
                require(s.publicKey.isNotBlank()) { "REALITY : publicKey (pbk) manquante." }
                if (net !in setOf("raw", "xhttp", "grpc")) throw UnsupportedProtocolException(
                    "REALITY fonctionne seulement avec raw (tcp), xhttp ou grpc dans Xray-core."
                )
                val r = JSONObject()
                    .put("serverName", s.sni.ifBlank { s.address })
                    .put("fingerprint", s.fingerprint.ifBlank { "chrome" })
                    .put("publicKey", s.publicKey)
                if (s.shortId.isNotBlank()) r.put("shortId", s.shortId)
                if (s.spiderX.isNotBlank()) r.put("spiderX", s.spiderX)
                if (s.mldsa65Verify.isNotBlank()) r.put("mldsa65Verify", s.mldsa65Verify)
                st.put("realitySettings", r)
            }
            else -> throw UnsupportedProtocolException("Sécurité « $sec » non prise en charge.")
        }
        val path = s.path.ifBlank { "/" }
        // En-tête Host : celui du serveur, sinon le SNI, sinon le nom d'hôte d'origine (jamais une IP résolue).
        val hostHdr = s.host.ifBlank { s.sni.ifBlank { if (isIp(s.address)) "" else s.address } }
        when (net) {
            "raw" -> if (s.headerType.equals("http", true)) {
                val headers = JSONObject()
                if (s.host.isNotBlank()) headers.put("Host", JSONArray(s.host.split(",").map { it.trim() }.filter { it.isNotEmpty() }))
                val req = JSONObject().put("path", JSONArray().put(path)).put("headers", headers)
                st.put("rawSettings", JSONObject().put("header", JSONObject().put("type", "http").put("request", req)))
            }
            "ws" -> st.put("wsSettings", JSONObject().put("path", path).also { if (hostHdr.isNotBlank()) it.put("host", hostHdr) })
            "httpupgrade" -> st.put("httpupgradeSettings", JSONObject().put("path", path).also { if (hostHdr.isNotBlank()) it.put("host", hostHdr) })
            "xhttp" -> {
                val x = JSONObject().put("path", path)
                if (hostHdr.isNotBlank()) x.put("host", hostHdr)
                if (s.xhttpMode.isNotBlank()) x.put("mode", s.xhttpMode)
                st.put("xhttpSettings", x)
            }
            "grpc" -> {
                val g = JSONObject().put("serviceName", s.serviceName)
                if (s.authority.isNotBlank()) g.put("authority", s.authority)
                if (s.grpcMultiMode) g.put("multiMode", true)
                st.put("grpcSettings", g)
            }
            "kcp" -> {
                // Xray 26 : l'en-tête et le seed mKCP passent par finalmask "mkcp-legacy".
                val masks = JSONArray()
                val ht = s.headerType.trim().lowercase()
                if (ht.isNotEmpty() && ht != "none") masks.put(JSONObject().put("type", "mkcp-legacy").put("settings", JSONObject().put("header", ht)))
                masks.put(JSONObject().put("type", "mkcp-legacy").put("settings",
                    if (s.kcpSeed.isNotEmpty()) JSONObject().put("value", s.kcpSeed) else JSONObject()))
                st.put("kcpSettings", JSONObject())
                st.put("finalmask", JSONObject().put("udp", masks))
            }
        }
        return st
    }

    fun isIp(h: String): Boolean = h.contains(':') || Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(h)

    private fun tls(s: XrayServer, defaultAlpn: List<String> = emptyList()): JSONObject {
        val t = JSONObject()
        val sni = s.sni.ifBlank { s.address }
        if (sni.isNotBlank() && !(s.sni.isBlank() && isIp(sni))) t.put("serverName", sni)
        if (s.fingerprint.isNotBlank()) t.put("fingerprint", s.fingerprint)
        val alpn = s.alpn.ifEmpty { defaultAlpn }
        if (alpn.isNotEmpty()) t.put("alpn", JSONArray(alpn))
        if (s.verifyName.isNotBlank()) t.put("verifyPeerCertByName", s.verifyName.trim())
        val pin = cleanPin(s.pinnedSha256)
        if (pin.isNotEmpty()) t.put("pinnedPeerCertSha256", pin)
        return t
    }

    // ------------------------------------------------------------------ config complète

    fun full(s: XrayServer, socksPort: Int = 1080, addr: String = s.address): JSONObject {
        val inbound = JSONObject()
            .put("tag", "socks-in").put("listen", "127.0.0.1").put("port", socksPort).put("protocol", "socks")
            .put("settings", JSONObject().put("auth", "noauth").put("udp", true).put("ip", "127.0.0.1"))
        return JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("inbounds", JSONArray().put(inbound))
            .put("outbounds", JSONArray().put(outbound(s, addr)).put(JSONObject().put("tag", "direct").put("protocol", "freedom")))
    }

    // ------------------------------------------------------------------ serveur du panel

    /** Construit un serveur depuis les données du panel (colonnes, config, identifiants, raw_config). */
    fun fromPanel(type: String, host: String, port: Int, name: String, c: JSONObject, k: JSONObject, rawConfig: String): XrayServer {
        val base = rawConfig.trim().takeIf { it.contains("://") }?.let {
            try { ShareLinks.parse(it) } catch (_: Exception) { null }
        }
        fun g(o: JSONObject, vararg keys: String): String {
            for (key in keys) if (o.has(key) && !o.isNull(key)) { val v = o.opt(key).toString().trim(); if (v.isNotEmpty()) return v }
            return ""
        }
        if (base != null) {
            // Le panel peut compléter le lien avec verify_name / pinned_sha256.
            return base.copy(
                name = name.ifBlank { base.name },
                verifyName = g(c, "verify_name", "verifyPeerCertByName").ifEmpty { base.verifyName },
                pinnedSha256 = g(c, "pinned_sha256", "pinnedPeerCertSha256", "pcs").ifEmpty { base.pinnedSha256 }
            )
        }
        val proto = normalizeProtocol(type)
        val explicitSec = g(c, "security").lowercase()
        val tlsFlag = if (c.has("tls")) c.optBoolean("tls", true) else true
        val sec = when {
            proto == "hysteria" -> "tls"
            explicitSec.isNotEmpty() -> explicitSec
            proto in setOf("shadowsocks", "socks", "http") -> "none"
            proto == "trojan" -> "tls"
            tlsFlag -> "tls"
            else -> "none"
        }
        val sni = g(c, "sni", "serverName", "peer").ifEmpty { g(c, "host") }
        return XrayServer(
            protocol = proto, address = host, port = port, name = name,
            id = g(k, "uuid", "id").ifEmpty { g(c, "uuid", "id") },
            password = g(k, "password", "auth").ifEmpty { g(c, "password", "auth") },
            method = g(c, "method", "cipher").ifEmpty { g(k, "method") }.let { if (proto == "shadowsocks") it else "" },
            user = g(k, "username", "user"),
            flow = g(c, "flow"),
            encryption = g(c, "encryption").ifEmpty { "none" },
            vmessSecurity = if (proto == "vmess") g(c, "cipher", "scy", "vmess_security").ifEmpty { "auto" } else "auto",
            level = if (c.has("level")) c.optInt("level") else null,
            network = g(c, "network", "type", "net").ifEmpty { "raw" },
            security = sec,
            sni = sni,
            fingerprint = g(c, "fp", "fingerprint"),
            alpn = g(c, "alpn").split(",").map { it.trim() }.filter { it.isNotEmpty() },
            publicKey = g(c, "pbk", "publicKey", "public_key"),
            shortId = g(c, "sid", "shortId", "short_id"),
            spiderX = g(c, "spx", "spiderX"),
            mldsa65Verify = g(c, "pqv", "mldsa65Verify"),
            verifyName = g(c, "verify_name", "verifyPeerCertByName", "vcn"),
            pinnedSha256 = g(c, "pinned_sha256", "pinnedPeerCertSha256", "pcs"),
            host = g(c, "host").ifEmpty { if (sec == "tls") sni else "" },
            path = g(c, "path"),
            serviceName = g(c, "serviceName", "service_name").ifEmpty { if (g(c, "network", "type").equals("grpc", true)) g(c, "path") else "" },
            authority = g(c, "authority"),
            grpcMultiMode = g(c, "mode").equals("multi", true),
            xhttpMode = if (g(c, "network", "type").lowercase() in setOf("xhttp", "splithttp")) g(c, "mode") else "",
            headerType = g(c, "headerType", "header_type"),
            kcpSeed = g(c, "seed"),
            obfs = g(c, "obfs"),
            obfsPassword = g(c, "obfs_password", "obfs-password", "obfsPassword"),
            secretKey = g(k, "private_key", "secret_key", "secretKey").ifEmpty { g(c, "private_key", "secret_key", "secretKey") },
            peerPublicKey = g(c, "peer_public_key", "public_key", "publicKey").let { if (proto == "wireguard") it else "" },
            preSharedKey = g(k, "preshared_key", "preSharedKey").ifEmpty { g(c, "preshared_key", "preSharedKey") },
            localAddresses = g(c, "local_address", "address", "addresses").split(",").map { it.trim() }.filter { it.isNotEmpty() },
            reserved = g(c, "reserved").split(",").mapNotNull { it.trim().toIntOrNull() },
            mtu = c.optInt("mtu", 0),
            muxMaxInnerConns = c.optInt("mux_max_inner_conns", c.optInt("maxInnerConns", 0)),
            muxXudpMaxInnerConns = c.optInt("mux_xudp_max_inner_conns", c.optInt("xudpMaxInnerConns", 0))
        )
    }
}

/** Liens de partage et abonnements (liste de liens, brute ou en Base64). */
object ShareLinks {

    private data class Parts(
        val scheme: String, val userInfo: String, val host: String, val port: Int,
        val path: String, val query: Map<String, String>, val fragment: String
    )

    fun pctDecode(s: String): String {
        if (!s.contains('%')) return s
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '%' && i + 2 < s.length) {
                val h = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (h != null) { out.write(h); i += 3; continue }
            }
            out.write(ch.toString().toByteArray(Charsets.UTF_8))
            i++
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    fun b64(s: String): String? {
        val t = s.trim().replace("\n", "").replace("\r", "").replace(" ", "")
        if (t.isEmpty()) return null
        val norm = t.replace('-', '+').replace('_', '/').let { it + "=".repeat((4 - it.length % 4) % 4) }
        return try { String(Base64.getDecoder().decode(norm), Charsets.UTF_8) } catch (_: Exception) { null }
    }

    private fun split(link: String): Parts {
        val schemeEnd = link.indexOf("://")
        require(schemeEnd > 0) { "Lien invalide." }
        val scheme = link.substring(0, schemeEnd).lowercase()
        var rest = link.substring(schemeEnd + 3)
        var frag = ""
        rest.indexOf('#').let { if (it >= 0) { frag = pctDecode(rest.substring(it + 1)); rest = rest.substring(0, it) } }
        val q = LinkedHashMap<String, String>()
        rest.indexOf('?').let {
            if (it >= 0) {
                rest.substring(it + 1).split('&').filter { p -> p.isNotEmpty() }.forEach { p ->
                    val e = p.indexOf('=')
                    if (e > 0) q[pctDecode(p.substring(0, e))] = pctDecode(p.substring(e + 1)) else q[pctDecode(p)] = ""
                }
                rest = rest.substring(0, it)
            }
        }
        var path = ""
        rest.indexOf('/').let { if (it >= 0) { path = rest.substring(it); rest = rest.substring(0, it) } }
        var user = ""
        rest.lastIndexOf('@').let { if (it >= 0) { user = rest.substring(0, it); rest = rest.substring(it + 1) } }
        val host: String
        var portStr: String
        if (rest.startsWith("[")) {
            val end = rest.indexOf(']')
            host = rest.substring(1, end)
            portStr = rest.substring(end + 1).removePrefix(":")
        } else {
            val c = rest.lastIndexOf(':')
            host = if (c >= 0) rest.substring(0, c) else rest
            portStr = if (c >= 0) rest.substring(c + 1) else ""
        }
        // Hysteria2 : saut de ports "443,5000-6000" → premier port.
        portStr = portStr.split(',', '-').first()
        return Parts(scheme, user, host, portStr.toIntOrNull() ?: -1, path, q, frag)
    }

    private fun Map<String, String>.v(vararg keys: String): String {
        for (k in keys) { val x = this[k]; if (!x.isNullOrBlank()) return x.trim() }
        return ""
    }

    private fun list(v: String) = v.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    /** Paramètres communs VLESS / Trojan (style Xray / v2rayN). */
    private fun common(p: Parts, proto: String, defaultSec: String): XrayServer {
        val q = p.query
        val net = q.v("type", "network").ifEmpty { "tcp" }
        val sec = q.v("security").lowercase().ifEmpty { defaultSec }.let { if (it == "xtls") "tls" else it }
        val mode = q.v("mode")
        return XrayServer(
            protocol = proto, address = p.host, port = p.port, name = p.fragment,
            network = net, security = sec,
            sni = q.v("sni", "peer", "serverName"), fingerprint = q.v("fp"), alpn = list(q.v("alpn")),
            publicKey = q.v("pbk", "publicKey"), shortId = q.v("sid", "shortId"), spiderX = q.v("spx", "spiderX"),
            mldsa65Verify = q.v("pqv"),
            verifyName = q.v("vcn", "verify_name"), pinnedSha256 = q.v("pcs", "pinned_sha256"),
            host = q.v("host"), path = q.v("path"),
            serviceName = q.v("serviceName", "service_name").ifEmpty { if (net == "grpc") q.v("path") else "" },
            authority = q.v("authority"),
            grpcMultiMode = net == "grpc" && mode.equals("multi", true),
            xhttpMode = if (net == "xhttp" || net == "splithttp") mode else "",
            headerType = q.v("headerType"), kcpSeed = q.v("seed"),
            flow = q.v("flow"), encryption = q.v("encryption").ifEmpty { "none" }
        )
    }

    fun parse(link0: String): XrayServer {
        val link = link0.trim()
        val scheme = link.substringBefore("://").lowercase()
        return when (scheme) {
            "vless" -> {
                val p = split(link)
                common(p, "vless", "none").copy(id = pctDecode(p.userInfo))
            }
            "trojan" -> {
                val p = split(link)
                common(p, "trojan", "tls").copy(password = pctDecode(p.userInfo))
            }
            "vmess" -> parseVmess(link)
            "ss" -> parseSs(link)
            "socks", "socks5" -> {
                val p = split(link)
                var ui = pctDecode(p.userInfo)
                if (ui.isNotEmpty() && !ui.contains(':')) ui = b64(ui) ?: ui
                XrayServer("socks", p.host, p.port, p.fragment, user = ui.substringBefore(':', ui), password = if (ui.contains(':')) ui.substringAfter(':') else "")
            }
            "http" -> {
                val p = split(link)
                val ui = pctDecode(p.userInfo)
                XrayServer("http", p.host, p.port.takeIf { it > 0 } ?: 80, p.fragment,
                    user = ui.substringBefore(':', ui), password = if (ui.contains(':')) ui.substringAfter(':') else "")
            }
            "hysteria2", "hy2" -> {
                val p = split(link)
                val q = p.query
                XrayServer(
                    "hysteria", p.host, p.port.takeIf { it > 0 } ?: 443, p.fragment,
                    password = pctDecode(p.userInfo).ifEmpty { q.v("auth") },
                    security = "tls", sni = q.v("sni", "peer"), alpn = list(q.v("alpn")),
                    fingerprint = q.v("fp"),
                    pinnedSha256 = q.v("pinSHA256", "pcs"), verifyName = q.v("vcn"),
                    obfs = q.v("obfs"), obfsPassword = q.v("obfs-password", "obfs_password")
                )
            }
            "wireguard", "wg" -> {
                val p = split(link)
                val q = p.query
                XrayServer(
                    "wireguard", p.host, p.port.takeIf { it > 0 } ?: 51820, p.fragment,
                    secretKey = pctDecode(p.userInfo).ifEmpty { q.v("privatekey", "secretkey", "private_key") },
                    peerPublicKey = q.v("publickey", "publicKey", "public_key", "pk"),
                    preSharedKey = q.v("presharedkey", "preSharedKey", "psk"),
                    localAddresses = list(q.v("address", "ip", "addresses")),
                    reserved = list(q.v("reserved")).mapNotNull { it.toIntOrNull() },
                    mtu = q.v("mtu").toIntOrNull() ?: 0
                )
            }
            "tuic", "anytls", "ssh" -> throw UnsupportedProtocolException(
                "${scheme.uppercase()} n'est pas dans Xray-core : non supporté par le core actuel."
            )
            else -> throw UnsupportedProtocolException("Lien « $scheme:// » non pris en charge.")
        }
    }

    private fun parseVmess(link: String): XrayServer {
        val body = link.substringAfter("://").substringBefore('#')
        val json = b64(body)?.trim()
        if (json != null && json.startsWith("{")) {
            val j = JSONObject(json)
            fun s(k: String) = if (j.has(k) && !j.isNull(k)) j.opt(k).toString().trim() else ""
            val net = s("net").ifEmpty { "tcp" }
            val tls = s("tls").lowercase()
            return XrayServer(
                protocol = "vmess", address = s("add"), port = s("port").toIntOrNull() ?: -1, name = s("ps"),
                id = s("id"), vmessSecurity = s("scy").ifEmpty { "auto" },
                network = net, security = if (tls == "tls" || tls == "reality") tls else "none",
                sni = s("sni"), fingerprint = s("fp"), alpn = list(s("alpn")),
                publicKey = s("pbk"), shortId = s("sid"), spiderX = s("spx"),
                host = s("host"), path = s("path"),
                serviceName = if (net == "grpc") s("path") else "",
                xhttpMode = if (net == "xhttp") s("type") else "",
                grpcMultiMode = net == "grpc" && s("type").equals("multi", true),
                headerType = if (net == "tcp" || net == "kcp") s("type") else "",
                kcpSeed = if (net == "kcp") s("path") else "",
                verifyName = s("vcn"), pinnedSha256 = s("pcs")
            )
        }
        val p = split(link)
        return common(p, "vmess", "none").copy(id = pctDecode(p.userInfo), vmessSecurity = p.query.v("encryption", "scy").ifEmpty { "auto" }, encryption = "none")
    }

    private fun parseSs(link: String): XrayServer {
        val name = if (link.contains('#')) pctDecode(link.substringAfter('#')) else ""
        var body = link.substringAfter("://").substringBefore('#')
        if (!body.contains('@')) {
            // Ancien format : ss://base64(method:password@host:port)
            body = b64(body.substringBefore('?')) ?: throw IllegalArgumentException("Lien ss:// invalide.")
        }
        val p = split("ss://$body")
        if (p.query.containsKey("plugin")) throw UnsupportedProtocolException("Shadowsocks avec plugin non pris en charge.")
        var ui = pctDecode(p.userInfo)
        if (!ui.contains(':')) ui = b64(ui) ?: ui
        val method = ui.substringBefore(':')
        val pass = ui.substringAfter(':', "")
        return XrayServer("shadowsocks", p.host, p.port, name.ifEmpty { p.fragment }, method = method, password = pass)
    }

    /** Abonnement : liens séparés par des retours à la ligne, en clair ou encodés en Base64. */
    fun parseSubscription(text: String): Pair<List<XrayServer>, Int> {
        val (list, bad) = parseSubscriptionWithLinks(text)
        return list.map { it.second } to bad
    }

    /** Comme parseSubscription, en gardant chaque lien d'origine. */
    fun parseSubscriptionWithLinks(text: String): Pair<List<Pair<String, XrayServer>>, Int> {
        var t = text.trim()
        if (!t.contains("://")) t = b64(t) ?: ""
        val ok = ArrayList<Pair<String, XrayServer>>()
        var bad = 0
        t.lines().map { it.trim() }.filter { it.contains("://") }.forEach {
            try { ok.add(it to parse(it)) } catch (_: Exception) { bad++ }
        }
        return ok to bad
    }
}
