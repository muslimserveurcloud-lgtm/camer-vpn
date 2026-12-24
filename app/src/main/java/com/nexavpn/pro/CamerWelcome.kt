package com.nexavpn.pro

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// ====================================================================== CAMER VPN : ouverture (thème propre, différent de NEXA)

/** Écran de démarrage CAMER : bouclier néon animé + barre de chargement. */
@Composable
fun CamerSplash(onFinished: () -> Unit) {
    LaunchedEffect(Unit) { delay(1400); onFinished() }
    val inf = rememberInfiniteTransition(label = "s")
    val angle by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "a")
    val glow by inf.animateFloat(0.35f, 0.9f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "g")
    val bar by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "b")
    Box(
        modifier = Modifier.fillMaxSize().background(
            Brush.radialGradient(listOf(Color(0xFF0B2A55), CBg, Color(0xFF01040A)), radius = 1400f)
        )
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(210.dp)) {
                Canvas(Modifier.size(210.dp)) {
                    drawCircle(Brush.radialGradient(listOf(CBlue.copy(alpha = 0.45f * glow), Color.Transparent)))
                    rotate(angle) {
                        drawArc(
                            Brush.sweepGradient(listOf(Color.Transparent, CBlueLight, CBlue)),
                            0f, 280f, false, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                            topLeft = androidx.compose.ui.geometry.Offset(18.dp.toPx(), 18.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(size.width - 36.dp.toPx(), size.height - 36.dp.toPx())
                        )
                    }
                }
                Image(
                    painter = painterResource(R.drawable.ic_logo),
                    contentDescription = "CAMER VPN",
                    modifier = Modifier.size(120.dp).clip(RoundedCornerShape(30.dp))
                )
            }
            Spacer(Modifier.height(18.dp))
            CamerWordmark(30)
            Text("SÉCURISÉ  •  RAPIDE  •  237", color = CBlueLight, fontSize = 11.sp, letterSpacing = 3.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 46.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.width(180.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(CCardLine)) {
                Box(
                    Modifier.fillMaxWidth(bar).height(4.dp).clip(RoundedCornerShape(2.dp))
                        .background(Brush.horizontalGradient(listOf(CBlue, CBlueLight)))
                )
            }
            Text("by Muslim Tech Dev", color = Dim, fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

/** Écran d'accueil sans token : style CAMER (image néon, champ code, tuiles). */
@Composable
fun CamerWelcome(vm: AppViewModel, onTrial: () -> Unit) {
    var token by remember { mutableStateOf("") }
    var showFree by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importUri(uri)
    }
    fun open(url: String) {
        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Throwable) {}
    }
    Column(
        modifier = Modifier.fillMaxSize().background(CBg).verticalScroll(rememberScrollState())
    ) {
        Box(Modifier.fillMaxWidth().height(270.dp)) {
            Image(
                painter = painterResource(R.drawable.connected_hero),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, CBg))
                )
            )
            Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                CamerWordmark(30)
                Text("Internet libre et protégé", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(18.dp))
            NeonCard(glow = true) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = CBlueLight, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Ton code d'accès", color = TextC, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    "Code fourni par ton revendeur. Active-le avec tes données mobiles normales, sans autre VPN.",
                    color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                )
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF071021))
                        .border(1.5.dp, if (token.isBlank()) CCardLine else CBlue, RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    if (token.isEmpty()) Text("TON CODE", color = Dim, fontSize = 17.sp, fontFamily = FontFamily.Monospace)
                    BasicTextField(
                        value = token,
                        onValueChange = { token = it.uppercase() },
                        singleLine = true,
                        textStyle = TextStyle(color = TextC, fontSize = 17.sp, fontFamily = FontFamily.Monospace, letterSpacing = 1.sp),
                        cursorBrush = SolidColor(CBlueLight),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                ) {
                    Text("Je n'ai pas de données mobiles", color = TextC, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(
                        checked = vm.noMobileData, onCheckedChange = { vm.noMobileData = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = CBlue)
                    )
                }
                Box(
                    Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 10.dp).height(54.dp)
                        .clip(RoundedCornerShape(27.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF0E5BD8), CBlue, CBlueLight)))
                        .clickable(enabled = !vm.busy) { vm.submit(token) },
                    contentAlignment = Alignment.Center
                ) {
                    if (vm.busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    else Text("ACTIVER", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                }
                vm.message?.let {
                    Text(it, color = Bad, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp))
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CCard)
                    .border(1.dp, CCardLine, RoundedCornerShape(14.dp))
                    .clickable {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("ID", vm.deviceId))
                        Toast.makeText(ctx, "Identifiant copié", Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = CBlueLight, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("ID de ton téléphone", color = Muted, fontSize = 11.sp)
                    Text(vm.deviceId, color = TextC, fontSize = 14.sp, fontFamily = FontFamily.Monospace)
                }
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copier", tint = Muted, modifier = Modifier.size(18.dp))
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WelcomeTile(Icons.Rounded.CardGiftcard, "Serveurs gratuits", Modifier.weight(1f)) { showFree = !showFree; if (showFree) vm.loadFreeServers() }
                WelcomeTile(Icons.Rounded.Payments, "J'ai payé", Modifier.weight(1f)) { open(Config.PORTAL_URL) }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WelcomeTile(Icons.Rounded.FileOpen, "Importer un fichier", Modifier.weight(1f)) { picker.launch(arrayOf("*/*")) }
                WelcomeTile(Icons.Rounded.HeadsetMic, "Nous contacter", Modifier.weight(1f)) {
                    open("https://chat.whatsapp.com/LgJPzCEhkI9Fby1vEIr42S?s=cl&p=a&mlu=4&ilr=4&iam=2")
                }
            }
            if (showFree) {
                Spacer(Modifier.height(12.dp))
                NeonCard {
                    Text("Serveurs gratuits", color = TextC, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                    Text(
                        "Pour t'y connecter, saisis le code de test fourni par ton revendeur.",
                        color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                    )
                    if (vm.freeLoading) {
                        CircularProgressIndicator(color = CBlueLight, strokeWidth = 2.dp, modifier = Modifier.size(22.dp).padding(bottom = 8.dp))
                    }
                    vm.freeMessage?.let { Text(it, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp)) }
                    vm.freeServers.forEach { sv ->
                        val pays = if (sv.isNull("pays")) "" else sv.optString("pays")
                        val nom = if (sv.isNull("nom")) "Serveur" else sv.optString("nom")
                        val op = if (sv.isNull("operateur")) "" else sv.optString("operateur")
                        val ty = if (sv.isNull("type")) "" else sv.optString("type").uppercase()
                        val flag = if (sv.isNull("drapeau")) "" else sv.optString("drapeau")
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                            if (flag.isNotBlank() && flag.length <= 8) Text(flag, fontSize = 26.sp) else FlagBox(pays, 34)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(nom, color = TextC, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(listOf(pays, op, ty).filter { it.isNotBlank() }.joinToString(" · "), color = Muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            Text(
                "by Muslim Tech Dev", color = Dim, fontSize = 11.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp)
            )
        }
    }
}

@Composable
private fun WelcomeTile(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF0F1B2E), CCard)))
            .border(1.dp, CCardLine, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(CBlue.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = null, tint = CBlueLight, modifier = Modifier.size(22.dp)) }
        Text(label, color = TextC, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
    }
}
