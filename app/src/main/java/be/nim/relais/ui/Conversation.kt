package be.nim.relais.ui

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import android.widget.Toast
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.nim.relais.Conv
import be.nim.relais.MainActivity
import be.nim.relais.RelaisListener
import be.nim.relais.Screen
import be.nim.relais.Store
import be.nim.relais.Svc

/** Lance l'intention d'une notif d'origine (ouvre la bonne conversation dans l'appli officielle). */
fun openPending(ctx: Context, pi: PendingIntent?): Boolean {
    if (pi == null) return false
    return try {
        if (Build.VERSION.SDK_INT >= 34) {
            val o = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            pi.send(ctx, 0, null, null, null, null, o.toBundle())
        } else pi.send()
        true
    } catch (_: Exception) {
        false
    }
}

fun openOfficial(ctx: Context, c: Conv) {
    if (openPending(ctx, Store.live[c.id]?.contentIntent)) return
    val i = c.svc.packages.firstNotNullOfOrNull { ctx.packageManager.getLaunchIntentForPackage(it) }
    if (i != null) ctx.startActivity(i) else Toast.makeText(ctx, "${c.svc.label} n'est pas installé", Toast.LENGTH_SHORT).show()
}

@Composable
fun ConversationScreen(act: MainActivity, id: String) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val convs by Store.convs.collectAsState()
    val c = convs.firstOrNull { it.id == id }
    if (c == null) { LaunchedEffect(Unit) { act.back() }; return }
    var agenda by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    // Ouvrir la conversation = lue (l'alerte disparaît, la conversation reste ouverte pour répondre)
    LaunchedEffect(id) { if ((Store.get(id)?.unread ?: 0) > 0) RelaisListener.markRead(ctx, id) }
    val canReply = Store.live[id]?.reply != null

    Box(Modifier.fillMaxSize().ambient(p)) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(
                Modifier.statusBarsPadding().padding(start = 10.dp, end = 10.dp, top = 8.dp).fillMaxWidth()
                    .glass(p, RoundedCornerShape(22.dp)).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconBtn(Ic.back, "Retour", 36.dp) { act.back() }
                Avatar(c.title, c.svc, 36.dp, c.isGroup, photo = c.id, fallback = be.nim.relais.WebList.photoKey(c.svc, c.title))
                Column(Modifier.weight(1f)) {
                    Text(c.title, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = p.txt, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(c.svc.c))
                        Text(c.svc.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = p.muted)
                    }
                }
                IconBtn(Ic.cal, "Ajouter à l'agenda", 36.dp, color = p.gold) { agenda = true }
                IconBtn(Ic.close, "Fermer la conversation", 36.dp) { act.home() }
            }
            // Accès à la discussion complète
            val full = if (c.svc.webUrl != null) "Discussion complète · client ${c.svc.label} Web officiel" else "Ouvrir dans ${c.svc.label}"
            Row(
                Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(p.tint).border(1.dp, p.goldLine, RoundedCornerShape(10.dp))
                    .clickable { if (c.svc.webUrl != null) act.go(Screen.Web(c.svc, be.nim.relais.WebList.find(c.svc, c.title)?.href?.takeIf { it.isNotBlank() })) else openOfficial(ctx, c) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LineIcon(if (c.svc.webUrl != null) Ic.globe else Ic.ext, p.gold, 15.dp)
                Text(full, Modifier.weight(1f), fontSize = 12.sp, color = p.txt2)
                if (c.svc.webUrl != null) Text("Appli", Modifier.clip(RoundedCornerShape(8.dp)).clickable { openOfficial(ctx, c) }.padding(horizontal = 6.dp, vertical = 2.dp),
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.gold)
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp)
            ) {
                items(c.messages.reversed()) { m ->
                    Bubble(c, m)
                }
                item {
                    Text(
                        "Le Relais garde les messages arrivés depuis son installation. L'historique complet est dans la discussion complète.",
                        Modifier.fillMaxWidth().padding(8.dp), fontSize = 11.sp, color = p.muted
                    )
                }
            }
            // Barre de saisie en verre fumé
            Row(
                Modifier.navigationBarsPadding().padding(start = 10.dp, end = 10.dp, bottom = 10.dp).fillMaxWidth()
                    .glass(p, RoundedCornerShape(26.dp)).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(21.dp)).background(p.chip)
                        .border(1.dp, p.line, RoundedCornerShape(21.dp)).padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (text.isEmpty()) Text(if (canReply) "Message" else "Réponse rapide indisponible ici", fontSize = 14.sp, color = p.muted)
                    BasicTextField(
                        text, { text = it }, Modifier.fillMaxWidth(), enabled = canReply,
                        textStyle = TextStyle(color = p.txt, fontSize = 14.sp), cursorBrush = SolidColor(p.gold), maxLines = 4
                    )
                }
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(if (canReply && text.isNotBlank()) p.goldFill else p.chip)
                        .clickable(enabled = canReply && text.isNotBlank()) {
                            val t = text.trim()
                            if (RelaisListener.sendReply(ctx, id, t)) text = ""
                            else Toast.makeText(ctx, "Impossible d'envoyer : ouvre la discussion complète", Toast.LENGTH_SHORT).show()
                        },
                    contentAlignment = Alignment.Center
                ) { LineIcon(Ic.send, if (canReply && text.isNotBlank()) Color(0xFF1A1205) else p.muted, 19.dp) }
            }
        }
        if (agenda) AgendaSheet(c) { agenda = false }
    }
}

@Composable
private fun Bubble(c: Conv, m: be.nim.relais.Msg) {
    val p = LocalPal.current
    val shape = if (m.me) RoundedCornerShape(14.dp, 14.dp, 4.dp, 14.dp) else RoundedCornerShape(14.dp, 14.dp, 14.dp, 4.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.me) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
        if (!m.me && c.isGroup) {
            Avatar(m.sender, c.svc, 28.dp, photo = c.id + ":" + m.sender, badge = false)
            Spacer(Modifier.size(6.dp))
        }
        Column(
            Modifier.widthIn(max = 290.dp).clip(shape).background(if (m.me) p.bubbleMe else p.card)
                .border(1.dp, if (m.me) p.goldLine else p.line, shape).padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            if (!m.me && c.isGroup) Text(m.sender, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.svc.c)
            Text(m.text, fontSize = 13.5.sp, color = if (m.me) p.txt else p.txt2)
            Spacer(Modifier.height(3.dp))
            Text(fmtTime(m.time), Modifier.align(Alignment.End), fontSize = 10.sp, color = p.muted)
        }
    }
}
