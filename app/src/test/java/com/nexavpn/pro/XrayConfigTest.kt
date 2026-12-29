package com.nexavpn.pro

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.Base64

/**
 * Tests du générateur Xray-core 26.12.22.
 * Chaque config est aussi écrite dans build/xray-samples/ : le workflow GitHub la passe à « xray run -test ».
 */
class XrayConfigTest {

    private val uuid = "6aa4f234-eda8-453a-bba4-d412871d86c8"
    private val pbk = "3qJ9jS_4zZEjLKTJzf44X-vY-a5Qst8qBndPPe3dnTI"
    private val wgPriv = "8HNVVYPZn3kQ04qLME7GEkh09NIJkOEQfGrwQ72JT0c="
    private val wgPub = "NpuYv4Nkkki3XEMOsblWbQ4xyRIKYi577t9hGE9EKFo="
    private val ss2022Key = "FpZ0F1ZU+wWjMKK+iVN8aA=="
    private val pin = "AB:CD:EF:01:23:45:67:89:AB:CD:EF:01:23:45:67:89:AB:CD:EF:01:23:45:67:89:AB:CD:EF:01:23:45:67:89"

    private fun save(name: String, cfg: JSONObject) {
        val dir = File("build/xray-samples").apply { mkdirs() }
        File(dir, "$name.json").writeText(cfg.toString(2))
    }

    private fun build(link: String, name: String): JSONObject {
        val cfg = XrayConfig.full(ShareLinks.parse(link))
        assertNoLegacy(cfg)
        save(name, cfg)
        return cfg.getJSONArray("outbounds").getJSONObject(0)
    }

    /** Aucun ancien format dans la config produite. */
    private fun assertNoLegacy(cfg: JSONObject) {
        val txt = cfg.toString()
        for (bad in listOf("\"vnext\"", "\"allowInsecure\"", "\"insecure\"", "\"concurrency\"", "\"xudpConcurrency\"", "\"mux\"", "\"users\"")) {
            assertFalse("$bad trouvé dans $txt", txt.contains(bad))
        }
        val out = cfg.getJSONArray("outbounds").getJSONObject(0)
        out.optJSONObject("settings")?.let { assertFalse("settings.servers trouvé", it.has("servers")) }
    }

    // ---------------------------------------------------------------- VLESS complet

    @Test fun vlessFlatComplet() {
        val o = build("vless://$uuid@vpn.example.com:443?type=ws&security=tls&sni=cdn.example.com&host=cdn.example.com&path=%2Fcamer&fp=chrome&alpn=h2,http%2F1.1#CAMER%20VLESS", "vless_ws_tls")
        assertEquals("vless", o.getString("protocol"))
        val st = o.getJSONObject("settings")
        assertEquals("vpn.example.com", st.getString("address"))
        assertEquals(443, st.getInt("port"))
        assertEquals(uuid, st.getString("id"))
        assertEquals("none", st.getString("encryption"))
        assertFalse(st.has("flow"))          // flow vide → absent
        assertFalse(st.has("level"))
        assertFalse(st.has("vnext"))
        assertFalse(st.has("users"))
        val ss = o.getJSONObject("streamSettings")
        assertEquals("ws", ss.getString("network"))
        assertEquals("/camer", ss.getJSONObject("wsSettings").getString("path"))
        assertEquals("cdn.example.com", ss.getJSONObject("wsSettings").getString("host"))
        val tls = ss.getJSONObject("tlsSettings")
        assertEquals("cdn.example.com", tls.getString("serverName"))
        assertFalse(tls.has("allowInsecure"))
    }

    @Test fun vlessAvecVerifyNameEtPin() {
        val o = build("vless://$uuid@1.2.3.4:443?security=tls&sni=fake.example.com&vcn=real.example.com&pcs=${pin.replace(":", "%3A")}&allowInsecure=1#pin", "vless_tls_pin")
        val tls = o.getJSONObject("streamSettings").getJSONObject("tlsSettings")
        assertEquals("fake.example.com", tls.getString("serverName"))
        assertEquals("real.example.com", tls.getString("verifyPeerCertByName"))
        assertEquals(pin.replace(":", ""), tls.getString("pinnedPeerCertSha256"))
        assertFalse(tls.has("allowInsecure"))
    }

    @Test fun vlessSansVerifyNameNiPin() {
        val o = build("vless://$uuid@vpn.example.com:443?security=tls&sni=vpn.example.com#nopin", "vless_tls_nopin")
        val tls = o.getJSONObject("streamSettings").getJSONObject("tlsSettings")
        assertFalse(tls.has("verifyPeerCertByName"))
        assertFalse(tls.has("pinnedPeerCertSha256"))
        assertFalse(tls.has("allowInsecure"))
    }

    @Test fun vlessPanelVerifyNamePinned() {
        val c = JSONObject().put("security", "tls").put("sni", "fake.example.com").put("network", "tcp")
            .put("verify_name", "real.example.com").put("pinned_sha256", pin)
        val k = JSONObject().put("uuid", uuid)
        val cfg = XrayConfig.full(XrayConfig.fromPanel("vless", "vpn.example.com", 443, "panel", c, k, ""))
        assertNoLegacy(cfg); save("vless_panel_pin", cfg)
        val tls = cfg.getJSONArray("outbounds").getJSONObject(0).getJSONObject("streamSettings").getJSONObject("tlsSettings")
        assertEquals("real.example.com", tls.getString("verifyPeerCertByName"))
        assertEquals(pin.replace(":", ""), tls.getString("pinnedPeerCertSha256"))
        // Champs vides → rien n'est écrit
        val c2 = JSONObject().put("security", "tls").put("verify_name", "").put("pinned_sha256", "")
        val tls2 = XrayConfig.outbound(XrayConfig.fromPanel("vless", "vpn.example.com", 443, "p", c2, k, ""))
            .getJSONObject("streamSettings").getJSONObject("tlsSettings")
        assertFalse(tls2.has("verifyPeerCertByName"))
        assertFalse(tls2.has("pinnedPeerCertSha256"))
    }

    @Test fun vlessRealityVision() {
        val o = build("vless://$uuid@vpn.example.com:443?type=tcp&security=reality&sni=www.microsoft.com&fp=chrome&pbk=$pbk&sid=6ba85179e30d4fc2&spx=%2F&flow=xtls-rprx-vision#reality", "vless_reality")
        assertEquals("xtls-rprx-vision", o.getJSONObject("settings").getString("flow"))
        val r = o.getJSONObject("streamSettings").getJSONObject("realitySettings")
        assertEquals("www.microsoft.com", r.getString("serverName"))
        assertEquals(pbk, r.getString("publicKey"))
        assertEquals("6ba85179e30d4fc2", r.getString("shortId"))
        assertEquals("/", r.getString("spiderX"))
        assertEquals("chrome", r.getString("fingerprint"))
    }

    @Test fun vlessTransports() {
        val g = build("vless://$uuid@vpn.example.com:443?type=grpc&security=tls&serviceName=camer&sni=vpn.example.com#g", "vless_grpc")
        assertEquals("camer", g.getJSONObject("streamSettings").getJSONObject("grpcSettings").getString("serviceName"))
        val x = build("vless://$uuid@vpn.example.com:443?type=xhttp&security=tls&path=%2Fx&mode=auto&sni=vpn.example.com#x", "vless_xhttp")
        assertEquals("xhttp", x.getJSONObject("streamSettings").getString("network"))
        assertEquals("auto", x.getJSONObject("streamSettings").getJSONObject("xhttpSettings").getString("mode"))
        val h = build("vless://$uuid@vpn.example.com:443?type=httpupgrade&security=tls&sni=vpn.example.com&path=%2Fhu&host=vpn.example.com#h", "vless_httpupgrade")
        assertEquals("/hu", h.getJSONObject("streamSettings").getJSONObject("httpupgradeSettings").getString("path"))
        val k = build("vless://$uuid@vpn.example.com:4000?type=kcp&security=tls&sni=vpn.example.com&headerType=wechat&seed=camer#k", "vless_kcp")
        assertEquals("kcp", k.getJSONObject("streamSettings").getString("network"))
        assertTrue(k.getJSONObject("streamSettings").has("finalmask"))
        val r = build("vmess://$uuid@vpn.example.com:80?type=tcp&security=none&headerType=http&host=m.facebook.com&path=%2F#raw", "vmess_raw_http")
        assertEquals("raw", r.getJSONObject("streamSettings").getString("network"))
        assertTrue(r.getJSONObject("streamSettings").has("rawSettings"))
    }

    @Test fun vlessSansTlsRefuse() {
        try { build("vless://$uuid@vpn.example.com:80?type=ws&security=none#n", "x"); fail() }
        catch (e: UnsupportedProtocolException) { assertTrue(e.message!!.contains("TLS")) }
        // Réseau local : autorisé par Xray
        build("vless://$uuid@192.168.1.10:80?type=ws&security=none&path=%2F#lan", "vless_lan_none")
    }

    @Test fun vmessKcpSansTls() {
        val o = build("vmess://$uuid@vpn.example.com:4000?type=kcp&security=none&headerType=dns&seed=camer#k", "vmess_kcp")
        assertEquals("kcp", o.getJSONObject("streamSettings").getString("network"))
    }

    @Test fun realityWsRefuse() {
        try { build("vless://$uuid@vpn.example.com:443?type=ws&security=reality&pbk=$pbk#r", "x"); fail() }
        catch (e: UnsupportedProtocolException) { assertTrue(e.message!!.contains("REALITY")) }
    }

    @Test fun h2Refuse() {
        try { build("vless://$uuid@vpn.example.com:443?type=h2&security=tls#h2", "x"); fail() }
        catch (e: UnsupportedProtocolException) { assertTrue(e.message!!.contains("xhttp")) }
    }

    // ---------------------------------------------------------------- autres protocoles

    @Test fun vmess() {
        val json = JSONObject().put("v", "2").put("ps", "VMess WS").put("add", "vpn.example.com").put("port", "443")
            .put("id", uuid).put("aid", "0").put("scy", "auto").put("net", "ws").put("type", "none")
            .put("host", "vpn.example.com").put("path", "/vm").put("tls", "tls").put("sni", "vpn.example.com")
        val link = "vmess://" + Base64.getEncoder().encodeToString(json.toString().toByteArray())
        val o = build(link, "vmess_ws_tls")
        val st = o.getJSONObject("settings")
        assertEquals("vpn.example.com", st.getString("address"))
        assertEquals(443, st.getInt("port"))
        assertEquals(uuid, st.getString("id"))
        assertEquals("auto", st.getString("security"))
        assertFalse(st.has("alterId"))
        assertEquals("ws", o.getJSONObject("streamSettings").getString("network"))
    }

    @Test fun trojan() {
        val o = build("trojan://p%40ss@vpn.example.com:443?security=tls&sni=vpn.example.com&type=ws&path=%2Ftr#Trojan", "trojan_ws_tls")
        val st = o.getJSONObject("settings")
        assertEquals("vpn.example.com", st.getString("address"))
        assertEquals(443, st.getInt("port"))
        assertEquals("p@ss", st.getString("password"))
        assertEquals("tls", o.getJSONObject("streamSettings").getString("security"))
    }

    @Test fun shadowsocksAead() {
        val ui = Base64.getUrlEncoder().withoutPadding().encodeToString("chacha20-ietf-poly1305:secret".toByteArray())
        val o = build("ss://$ui@vpn.example.com:8388#SS", "ss_aead")
        val st = o.getJSONObject("settings")
        assertEquals("chacha20-ietf-poly1305", st.getString("method"))
        assertEquals("secret", st.getString("password"))
        assertEquals(8388, st.getInt("port"))
    }

    @Test fun shadowsocks2022() {
        val o = build("ss://2022-blake3-aes-128-gcm:${ss2022Key.replace("+", "%2B").replace("/", "%2F").replace("=", "%3D")}@vpn.example.com:8443#SS2022", "ss_2022")
        val st = o.getJSONObject("settings")
        assertEquals("2022-blake3-aes-128-gcm", st.getString("method"))
        assertEquals(ss2022Key, st.getString("password"))
    }

    @Test fun shadowsocksAncienFormat() {
        val b = Base64.getEncoder().encodeToString("aes-256-gcm:pw@vpn.example.com:8388".toByteArray())
        val o = build("ss://$b#Old", "ss_legacy")
        assertEquals("aes-256-gcm", o.getJSONObject("settings").getString("method"))
        assertEquals("vpn.example.com", o.getJSONObject("settings").getString("address"))
    }

    @Test fun socks() {
        val o = build("socks5://user:pw@vpn.example.com:1080#S", "socks_auth")
        val st = o.getJSONObject("settings")
        assertEquals("user", st.getString("user")); assertEquals("pw", st.getString("pass"))
        val o2 = build("socks://vpn.example.com:1080#S2", "socks_noauth").getJSONObject("settings")
        assertFalse(o2.has("user")); assertFalse(o2.has("pass"))
        val b = Base64.getEncoder().encodeToString("u2:p2".toByteArray())
        val o3 = build("socks://$b@vpn.example.com:1080#S3", "socks_b64").getJSONObject("settings")
        assertEquals("u2", o3.getString("user"))
    }

    @Test fun http() {
        val st = build("http://user:pw@vpn.example.com:8080#H", "http_auth").getJSONObject("settings")
        assertEquals("vpn.example.com", st.getString("address")); assertEquals(8080, st.getInt("port"))
        assertEquals("user", st.getString("user")); assertEquals("pw", st.getString("pass"))
    }

    @Test fun hysteria2() {
        val o = build("hysteria2://secret@vpn.example.com:443/?sni=vpn.example.com&obfs=salamander&obfs-password=obfspw&insecure=1#HY2", "hysteria2")
        assertEquals("hysteria", o.getString("protocol"))
        val st = o.getJSONObject("settings")
        assertEquals(2, st.getInt("version")); assertEquals(443, st.getInt("port"))
        val ss = o.getJSONObject("streamSettings")
        assertEquals("hysteria", ss.getString("network"))
        assertEquals("secret", ss.getJSONObject("hysteriaSettings").getString("auth"))
        assertEquals("salamander", ss.getJSONObject("finalmask").getJSONArray("udp").getJSONObject(0).getString("type"))
        assertFalse(ss.toString().contains("insecure"))
        val o2 = build("hy2://pw2@vpn.example.com:8443?sni=vpn.example.com#hy2", "hy2")
        assertEquals("pw2", o2.getJSONObject("streamSettings").getJSONObject("hysteriaSettings").getString("auth"))
    }

    @Test fun wireguard() {
        val link = "wireguard://${wgPriv.replace("+", "%2B").replace("/", "%2F").replace("=", "%3D")}@vpn.example.com:51820?publickey=${wgPub.replace("+", "%2B").replace("/", "%2F").replace("=", "%3D")}&address=10.0.0.2%2F32&reserved=1,2,3&mtu=1280#WG"
        val o = build(link, "wireguard")
        val st = o.getJSONObject("settings")
        assertEquals(wgPriv, st.getString("secretKey"))
        assertEquals(wgPub, st.getJSONArray("peers").getJSONObject(0).getString("publicKey"))
        assertEquals("vpn.example.com:51820", st.getJSONArray("peers").getJSONObject(0).getString("endpoint"))
        assertEquals(1280, st.getInt("mtu"))
        assertFalse(o.has("streamSettings"))
        build(link.replace("wireguard://", "wg://"), "wg")
    }

    @Test fun multiplexRenomme() {
        val s = ShareLinks.parse("vless://$uuid@vpn.example.com:443?security=tls#m").copy(muxMaxInnerConns = 8, muxXudpMaxInnerConns = 16)
        val cfg = XrayConfig.full(s)
        assertNoLegacy(cfg); save("vless_mux", cfg)
        val m = cfg.getJSONArray("outbounds").getJSONObject(0).getJSONObject("settings").getJSONObject("multiplex")
        assertEquals(8, m.getInt("maxInnerConns")); assertEquals(16, m.getInt("xudpMaxInnerConns"))
    }

    @Test fun nonSupportesParLeCore() {
        for (l in listOf("tuic://u:p@h.com:443", "anytls://p@h.com:443", "ssh://u@h.com:22")) {
            try { ShareLinks.parse(l); fail(l) } catch (e: UnsupportedProtocolException) {
                assertTrue(e.message!!.contains("non supporté par le core actuel"))
            }
        }
    }

    @Test fun abonnementBase64() {
        val links = listOf(
            "vless://$uuid@a.example.com:443?security=tls#A",
            "trojan://pw@b.example.com:443#B",
            "hy2://pw@c.example.com:443#C",
            "tuic://u:p@d.example.com:443#D"
        ).joinToString("\n")
        val (list, bad) = ShareLinks.parseSubscription(Base64.getEncoder().encodeToString(links.toByteArray()))
        assertEquals(3, list.size); assertEquals(1, bad)
        val (list2, _) = ShareLinks.parseSubscription(links)
        assertEquals(listOf("vless", "trojan", "hysteria"), list2.map { it.protocol })
    }
}
