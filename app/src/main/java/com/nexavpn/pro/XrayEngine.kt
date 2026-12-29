package com.nexavpn.pro

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * VLESS, VMess, Trojan, Shadowsocks, SOCKS, HTTP, Hysteria2 et WireGuard via le noyau Xray (binaire embarqué sous le nom libxray.so).
 * Xray expose un SOCKS5 sur 127.0.0.1:1080, comme le moteur SSH.
 */
class XrayEngine(private val ctx: Context, private val s: Session) : Engine {

    override val socksPort = 1080
    override val supportsUdp = true

    private var proc: Process? = null
    private val logBuf = StringBuilder()

    override fun connect() {
        val bin = File(ctx.applicationInfo.nativeLibraryDir, "libxray.so")
        if (!bin.exists()) throw IOException("Noyau Xray absent de l'application.")
        val cfg = File(ctx.cacheDir, "xray.json")
        cfg.writeText(buildConfig().toString())

        val p = ProcessBuilder(bin.absolutePath, "run", "-c", cfg.absolutePath)
            .redirectErrorStream(true)
            .start()
        proc = p
        Thread {
            try {
                p.inputStream.bufferedReader().forEachLine { line ->
                    synchronized(logBuf) {
                        logBuf.append(line).append('\n')
                        if (logBuf.length > 2000) logBuf.delete(0, logBuf.length - 2000)
                    }
                }
            } catch (_: Exception) {
            }
        }.start()

        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (!alive(p)) throw IOException("Xray s'est arrêté. " + lastLog())
            try {
                Socket().use { it.connect(InetSocketAddress("127.0.0.1", socksPort), 300) }
                return
            } catch (_: Exception) {
                Thread.sleep(250)
            }
        }
        stop()
        throw IOException("Xray ne démarre pas. " + lastLog())
    }

    override fun isAlive(): Boolean = proc?.let { alive(it) } ?: false

    override fun stop() {
        try { proc?.destroy() } catch (_: Exception) {}
        proc = null
    }

    private fun alive(p: Process): Boolean = try {
        p.exitValue()
        false
    } catch (_: IllegalThreadStateException) {
        true
    }

    private fun lastLog(): String = synchronized(logBuf) { logBuf.toString().trim().takeLast(300) }

    // ------------------------------------------------------------------ génération de la config Xray

    private fun resolve(host: String): String = try {
        InetAddress.getByName(host).hostAddress ?: host
    } catch (_: Exception) {
        host
    }

    /** Config Xray-core 26.12.22 : format plat, sans allowInsecure (voir XrayConfig). */
    private fun buildConfig(): JSONObject {
        val srv = s.currentServer
        val server = XrayConfig.fromPanel(
            s.type, s.host, s.port, s.serverName, s.config, s.credentials,
            if (srv.isNull("raw_config")) "" else srv.optString("raw_config", "")
        )
        // On résout l'adresse ici (l'app est exclue du VPN) ; le SNI garde le nom d'hôte.
        return XrayConfig.full(server, socksPort, resolve(server.address))
    }
}
