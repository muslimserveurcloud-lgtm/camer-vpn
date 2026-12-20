package com.nexavpn.pro

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// ====================================================================== CAMER VPN : style néon bleu

val CBlue = Color(0xFF1E8BFF)
val CBlueLight = Color(0xFF5CB8FF)
val CCard = Color(0xFF0D1626)
val CCardLine = Color(0xFF1C3354)
val CBg = Color(0xFF040A16)

/** Connexion automatique déjà tentée dans ce processus. */
object AutoConnectOnce { var done = false }

fun flagFor(country: String): String {
    val c = country.trim().lowercase()
    val code = when {
        c.isEmpty() -> ""
        c.startsWith("cam") || c == "cm" -> "CM"
        c.contains("rdc") || c.contains("congo-kin") || c.contains("dr congo") || c == "cd" -> "CD"
        c.contains("congo") || c == "cg" -> "CG"
        c.startsWith("gab") || c == "ga" -> "GA"
        c.startsWith("tch") || c.startsWith("chad") || c == "td" -> "TD"
        c.startsWith("nig") && c.contains("ria") -> "NG"
        c.startsWith("fra") || c == "fr" -> "FR"
        c.startsWith("all") || c.startsWith("ger") || c == "de" -> "DE"
        c.startsWith("sing") || c == "sg" -> "SG"
        c.startsWith("usa") || c.startsWith("états") || c.startsWith("etats") || c == "us" -> "US"
        c.startsWith("roy") || c.startsWith("uk") || c == "gb" -> "GB"
        c.startsWith("pays-bas") || c.startsWith("neth") || c == "nl" -> "NL"
        c.startsWith("côte") || c.startsWith("cote") || c == "ci" -> "CI"
        c.startsWith("sén") || c.startsWith("sen") || c == "sn" -> "SN"
        c.length == 2 -> c.uppercase()
        else -> ""
    }
    if (code.length != 2) return "🌐"
    val a = Character.toChars(0x1F1E6 + (code[0] - 'A'))
    val b = Character.toChars(0x1F1E6 + (code[1] - 'A'))
    return String(a) + String(b)
}

// ---------------------------------------------------------------- éléments

@Composable
fun CamerWordmark(size: Int = 20) {
    Text(
        buildAnnotatedString {
            append("CAMER ")
            withStyle(SpanStyle(color = CBlue)) { append("VPN") }
        },
        color = TextC, fontSize = size.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp
    )
}

@Composable
fun NeonCard(modifier: Modifier = Modifier, glow: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xFF0F1B2E), CCard)), shape)
            .border(1.dp, if (glow) CBlue.copy(alpha = 0.8f) else CCardLine, shape)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        content = content
    )
}

@Composable
fun StatLine(icon: ImageVector, label: String, value: String, valueColor: Color = Muted, divider: Boolean = true) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = CBlueLight, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
            Text(label, color = TextC, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(value, color = valueColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        if (divider) Box(Modifier.fillMaxWidth().height(1.dp).background(CCardLine.copy(alpha = 0.6f)))
    }
}

@Composable
fun FlagBox(country: String, size: Int = 54) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF13233B)),
        contentAlignment = Alignment.Center
    ) {
        Text(flagFor(country), fontSize = (size * 0.62f).sp)
    }
}

@Composable
fun SignalBars(ms: Long?) {
    val lvl = when {
        ms == null -> 0
        ms < 80 -> 4
        ms < 150 -> 3
        ms < 300 -> 2
        else -> 1
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 1..4) {
            Box(
                Modifier
                    .width(5.dp)
                    .height((6 + i * 5).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i <= lvl) Ok else CCardLine)
            )
        }
    }
}

/** Mesure réelle du temps de connexion TCP vers le serveur (null = injoignable). */
suspend fun measurePing(host: String, port: Int): Long? = withContext(Dispatchers.IO) {
    try { Net.connectMs(host, port, 4000) } catch (_: Exception) { null }
}

// ---------------------------------------------------------------- Splash

@Composable
fun CamerSplash(onFinished: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(1200)
        onFinished()
    }
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Image(
            painter = painterResource(R.drawable.splash_screen),
            contentDescription = "CAMER VPN",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(color = CBlue, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(12.dp))
            Text("Veuillez patienter...", color = Muted, fontSize = 13.sp)
            Text("by Muslim Tech Dev", color = Dim, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

// ---------------------------------------------------------------- en-tête

@Composable
fun CamerHeader(left: ImageVector, onLeft: () -> Unit, right: ImageVector, onRight: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onLeft), contentAlignment = Alignment.Center) {
            Icon(left, contentDescription = null, tint = TextC, modifier = Modifier.size(26.dp))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { CamerWordmark(22) }
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(CBlue.copy(alpha = 0.18f))
                .border(1.dp, CBlue.copy(alpha = 0.6f), RoundedCornerShape(10.dp)).clickable(onClick = onRight),
            contentAlignment = Alignment.Center
        ) {
            Icon(right, contentDescription = null, tint = CBlueLight, modifier = Modifier.size(22.dp))
        }
    }
}

// ---------------------------------------------------------------- bouton CONNECT circulaire

@Composable
fun BigConnectButton(connecting: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "c")
    val pulse by inf.animateFloat(0.55f, 1f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "p")
    val angle by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "a")
    Box(
        modifier = Modifier.size(230.dp).drawBehind {
            val r = size.minDimension / 2
            drawCircle(Brush.radialGradient(listOf(CBlue.copy(alpha = 0.35f * pulse), Color.Transparent), radius = r), radius = r)
        },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(196.dp)) {
            val sw = 5.dp.toPx()
            if (connecting) {
                drawCircle(CCardLine, style = Stroke(sw))
                rotate(angle) {
                    drawArc(
                        Brush.sweepGradient(listOf(Color.Transparent, CBlueLight, CBlue)),
                        0f, 300f, false, style = Stroke(sw, cap = StrokeCap.Round)
                    )
                }
            } else {
                drawCircle(
                    Brush.sweepGradient(listOf(CBlue, CBlueLight, Color(0xFF8FD3FF), CBlue)),
                    style = Stroke(sw * (if (enabled) 1f else 0.5f)),
                    alpha = if (enabled) pulse else 0.35f
                )
            }
        }
        Box(
            modifier = Modifier
                .size(170.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF13233D), Color(0xFF070E1C))))
                .clickable(enabled = enabled || connecting, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = TextC, modifier = Modifier.size(52.dp))
                Spacer(Modifier.height(10.dp))
                Text(
                    if (connecting) "CONNEXION..." else "CONNECTER",
                    color = if (enabled || connecting) TextC else Dim,
                    fontSize = if (connecting) 17.sp else 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.5.sp
                )
            }
        }
    }
}

// ---------------------------------------------------------------- carte serveur

@Composable
fun ServerCard(name: String, country: String, proto: String, ping: Long?, selected: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF0F2140), CCard)))
            .border(1.2.dp, if (selected) CBlue else CCardLine, shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FlagBox(country)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(if (country.isNotEmpty()) country else "Serveur", color = TextC, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("$name · $proto", color = Muted, fontSize = 12.sp, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier.border(1.dp, Ok.copy(alpha = 0.6f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text("Ping : " + (ping?.let { "$it ms" } ?: "-- ms"), color = Ok, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        SignalBars(ping)
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Muted)
    }
}

@Composable
private fun CWarn(text: String, tint: Color) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier.fillMaxWidth().background(tint.copy(alpha = 0.08f), shape)
            .border(1.dp, tint.copy(alpha = 0.3f), shape).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = tint, fontSize = 12.sp)
    }
}

// ---------------------------------------------------------------- Accueil + écran Connecté

@Composable
fun CamerHome(vm: AppViewModel, s: Session, onMenu: () -> Unit, onPremium: () -> Unit, onServers: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val haptic = LocalHapticFeedback.current
    val days = s.daysLeft()
    val lim = s.limitBytes
    val used = s.usedBytes + (if (VpnState.connected) VpnState.sessionBytes else 0L)
    val expired = days != null && days <= 0
    val limitReached = lim != null && used >= lim
    val supported = s.type in setOf("ssh", "vmess", "vless", "trojan", "udp", "dnst", "slowdns")
    val canConnect = supported && !expired && !limitReached && !VpnState.connecting

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) startVpn(ctx)
    }
    var tapped by remember { mutableStateOf(false) }
    LaunchedEffect(VpnState.connecting, VpnState.connected) { tapped = false }
    LaunchedEffect(tapped) { if (tapped) { delay(4000); tapped = false } }

    fun connect() {
        val prepare = VpnService.prepare(ctx)
        if (prepare != null) launcher.launch(prepare) else startVpn(ctx)
    }

    // Connexion automatique (réglage), une seule fois à l'ouverture.
    LaunchedEffect(Unit) {
        if (!AutoConnectOnce.done) {
            AutoConnectOnce.done = true
            if (prefs.autoConnect && canConnect && !VpnState.connected && VpnService.prepare(ctx) == null) {
                tapped = true
                startVpn(ctx)
            }
        }
    }

    var wasConnected by remember { mutableStateOf(false) }
    LaunchedEffect(VpnState.connected) {
        if (wasConnected && !VpnState.connected) { delay(2000); vm.refresh() }
        wasConnected = VpnState.connected
    }

    var ping by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(s.host, s.port) {
        while (true) {
            ping = measurePing(s.host, s.port)
            delay(15000)
        }
    }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(VpnState.connected) {
        while (VpnState.connected) { now = System.currentTimeMillis(); delay(1000) }
    }

    val countryLabel = if (s.country.isNotEmpty()) s.country else s.serverName

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CamerHeader(Icons.Rounded.Menu, onMenu, Icons.Rounded.WorkspacePremium, onPremium)

        if (VpnState.connected) {
            // ------------------------------------------------ écran « Connecté »
            Spacer(Modifier.height(4.dp))
            Image(
                painter = painterResource(R.drawable.connected_hero),
                contentDescription = "Connecté",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().height(300.dp)
            )
            val sec = ((now - VpnState.connectedAt) / 1000).coerceAtLeast(0)
            Spacer(Modifier.height(8.dp))
            NeonCard(glow = true) {
                StatLine(Icons.Rounded.Public, "Serveur :", countryLabel, CBlueLight)
                StatLine(Icons.Rounded.SignalCellularAlt, "Ping :", ping?.let { "$it ms" } ?: "-- ms", CBlueLight)
                StatLine(Icons.Rounded.Download, "Téléchargement :", fmtBps(VpnState.downBps), CBlueLight)
                StatLine(Icons.Rounded.Upload, "Envoi :", fmtBps(VpnState.upBps), CBlueLight)
                StatLine(
                    Icons.Rounded.AccessTime, "Durée de connexion :",
                    String.format("%02d:%02d:%02d", sec / 3600, (sec / 60) % 60, sec % 60), CBlueLight, divider = false
                )
            }
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.size(86.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFF13233D), Color(0xFF070E1C))))
                    .border(3.dp, CBlue, CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        stopVpn(ctx)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = "Déconnecter", tint = CBlueLight, modifier = Modifier.size(42.dp))
            }
            Text("Appuie pour déconnecter", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))
        } else {
            // ------------------------------------------------ écran d'accueil
            Spacer(Modifier.height(8.dp))
            BigConnectButton(connecting = VpnState.connecting || tapped, enabled = canConnect) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (VpnState.connecting || tapped) return@BigConnectButton
                tapped = true
                connect()
            }
            if (VpnState.status.isNotEmpty() && VpnState.status != "Déconnecté") {
                Text(VpnState.status, color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(14.dp))
            NeonCard {
                StatLine(
                    Icons.Rounded.WifiTethering, "Statut de connexion",
                    if (VpnState.connecting || tapped) "Connexion..." else "Non connecté",
                    if (VpnState.connecting || tapped) Warn else Muted
                )
                StatLine(Icons.Rounded.Public, "Serveur", countryLabel, CBlueLight)
                StatLine(Icons.Rounded.GraphicEq, "Ping", ping?.let { "$it ms" } ?: "-- ms")
                StatLine(Icons.Rounded.Download, "Téléchargement", "-- Mb/s")
                StatLine(Icons.Rounded.Upload, "Envoi", "-- Mb/s", divider = false)
            }
            Spacer(Modifier.height(14.dp))
            ServerCard(s.serverName, s.country, protoLabel(s.type), ping, onClick = onServers)
            Spacer(Modifier.height(12.dp))
            // Consommation
            NeonCard {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Données", color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(
                        fmtBytes(used) + " / " + (if (lim == null) "Illimité" else fmtBytes(lim)),
                        color = TextC, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                    )
                }
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Validité", color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(
                        if (days == null) "Illimitée" else if (days <= 0) "Expiré" else "$days jour(s)",
                        color = if (expired) Bad else TextC, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (expired) { Spacer(Modifier.height(10.dp)); CWarn("Ton accès est expiré. Contacte ton revendeur pour renouveler.", Bad) }
            else if (limitReached) { Spacer(Modifier.height(10.dp)); CWarn("Quota de données atteint. Contacte ton revendeur.", Bad) }
            else if (!supported) { Spacer(Modifier.height(10.dp)); CWarn("Protocole \"${s.type}\" non supporté sur cet appareil.", Warn) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ---------------------------------------------------------------- Serveurs

@Composable
fun CamerServers(vm: AppViewModel, s: Session) {
    val list = (0 until s.servers.length()).mapNotNull { s.servers.optJSONObject(it) }
    val pings = remember { mutableStateOf<Map<Int, Long?>>(emptyMap()) }
    var round by remember { mutableIntStateOf(0) }
    LaunchedEffect(s.servers.toString(), round) {
        val m = HashMap<Int, Long?>()
        list.forEachIndexed { i, srv ->
            m[i] = measurePing(srv.optString("host", ""), srv.optInt("port", 443))
            pings.value = HashMap(m)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Serveurs", color = TextC, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(CBlue.copy(alpha = 0.15f)).clickable { round++; vm.refresh() },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.Refresh, contentDescription = "Actualiser", tint = CBlueLight) }
        }
        Text(
            "Serveurs autorisés pour ton accès. Le ping est mesuré en direct depuis ton téléphone.",
            color = Muted, fontSize = 12.sp
        )
        if (list.isEmpty()) {
            CWarn("Aucun serveur n'est attribué à ton accès pour le moment.", Warn)
        }
        list.forEachIndexed { i, srv ->
            val country = if (srv.isNull("country")) "" else srv.optString("country", "")
            val proto = protoLabel(srv.optString("protocol", srv.optString("type", "ssh")))
            ServerCard(
                srv.optString("name", "Serveur ${i + 1}"), country, proto, pings.value[i],
                selected = i == s.selectedServerIndex
            ) { vm.selectServer(i) }
        }
        if (VpnState.connected) {
            Text("Le changement de serveur s'applique à la prochaine connexion.", color = Dim, fontSize = 12.sp)
        }
    }
}

// ---------------------------------------------------------------- Protection (compte, consommation, contact)

@Composable
fun CamerProtection(vm: AppViewModel, s: Session) {
    var seg by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(14.dp)).background(CCard)
                .border(1.dp, CCardLine, RoundedCornerShape(14.dp)).padding(4.dp)
        ) {
            listOf("Consommation", "Mon accès", "Contact").forEachIndexed { i, t ->
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(if (seg == i) CBlue else Color.Transparent)
                        .clickable { seg = i }.padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) { Text(t, color = if (seg == i) Color.White else Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (seg) {
                0 -> UsageScreen(s)
                1 -> AccountScreen(vm, s)
                else -> ContactScreen()
            }
        }
    }
}

// ---------------------------------------------------------------- Paramètres

@Composable
private fun SetRow(icon: ImageVector, title: String, value: String? = null, toggle: Boolean? = null, onToggle: ((Boolean) -> Unit)? = null, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CCard)
            .border(1.dp, CCardLine, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = if (toggle != null) 8.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = CBlueLight, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(title, color = TextC, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (value != null) Text(value, color = CBlueLight, fontSize = 13.sp)
        if (toggle != null) {
            Switch(
                checked = toggle, onCheckedChange = { onToggle?.invoke(it) },
                colors = SwitchDefaults.colors(checkedTrackColor = CBlue, checkedThumbColor = Color.White)
            )
        } else if (onClick != null) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Muted)
        }
    }
}

@Composable
fun CamerSettings(s: Session, onServers: () -> Unit, open: (Sub) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    var auto by remember { mutableStateOf(prefs.autoConnect) }
    var showAbout by remember { mutableStateOf(false) }
    fun go(i: Intent) { try { ctx.startActivity(i) } catch (_: Throwable) {} }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
            Column(Modifier.weight(1f)) {
                CamerWordmark(26)
                Text("Paramètres", color = CBlue, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            Image(painterResource(R.drawable.ic_logo), contentDescription = null, modifier = Modifier.size(84.dp).clip(RoundedCornerShape(20.dp)))
        }
        SetRow(Icons.Rounded.Bolt, "Connexion auto", toggle = auto, onToggle = { auto = it; prefs.autoConnect = it })
        SetRow(Icons.Rounded.Shield, "Kill Switch", value = "Android") {
            go(Intent(Settings.ACTION_VPN_SETTINGS))
        }
        Text(
            "Kill Switch : dans Android, ouvre CAMER VPN, active « VPN permanent » et « Bloquer les connexions sans VPN ».",
            color = Dim, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 6.dp)
        )
        SetRow(Icons.Rounded.Share, "Protocole", value = protoLabel(s.type))
        SetRow(Icons.Rounded.Public, "Choix du serveur", value = if (s.country.isNotEmpty()) s.country else s.serverName, onClick = onServers)
        SetRow(Icons.Rounded.Notifications, "Notifications", value = "Gérer") {
            if (Build.VERSION.SDK_INT >= 26) {
                go(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
            } else {
                go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
            }
        }
        SetRow(Icons.Rounded.SwapVert, "Mode de connexion", value = "VPN")
        SetRow(Icons.Rounded.Apps, "Applications exclues", value = "${prefs.excluded.size}") { open(Sub.APPS) }
        SetRow(Icons.Rounded.Tune, "Avancé (MTU, outils, logs)") { open(Sub.ADVANCED) }
        SetRow(Icons.Rounded.Language, "Langue", value = "Français")
        SetRow(Icons.Rounded.Info, "À propos de CAMER VPN") { showAbout = !showAbout }
        if (showAbout) {
            NeonCard {
                Text("CAMER VPN · version $APP_VERSION", color = TextC, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                Text(
                    "Développé par Muslim Tech Dev. Protocoles : SSH, VLESS, VMess, Trojan, UDP Custom, SlowDNS.",
                    color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

// ---------------------------------------------------------------- barre du bas

@Composable
fun CamerBottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val items = listOf(
        "Accueil" to Icons.Rounded.Home,
        "Serveurs" to Icons.Rounded.Public,
        "Protection" to Icons.Rounded.Shield,
        "Réglages" to Icons.Rounded.Tune
    )
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF07101F)).border(1.dp, CCardLine).padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround
    ) {
        items.forEachIndexed { i, (label, icon) ->
            val sel = selected == i
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .background(if (sel) CBlue.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onSelect(i) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(icon, contentDescription = label, tint = if (sel) CBlueLight else Dim, modifier = Modifier.size(24.dp))
                Text(label, color = if (sel) CBlueLight else Dim, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

@Suppress("unused")
private val keepImports = listOf(FontFamily.Monospace, Icons.Rounded.HeadsetMic, Offset.Zero)
