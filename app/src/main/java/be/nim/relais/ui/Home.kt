package be.nim.relais.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import be.nim.relais.Conv
import be.nim.relais.MainActivity
import be.nim.relais.R
import be.nim.relais.RelaisListener
import be.nim.relais.Screen
import be.nim.relais.Store
import be.nim.relais.Svc
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun fmtTime(t: Long): String {
    if (t <= 0) return ""
    val now = Calendar.getInstance()
    val c = Calendar.getInstance().apply { timeInMillis = t }
    val sameDay = now.get(Calendar.YEAR) == c.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR)
    if (sameDay) return SimpleDateFormat("HH:mm", Locale.FRENCH).format(Date(t))
    now.add(Calendar.DAY_OF_YEAR, -1)
    if (now.get(Calendar.YEAR) == c.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR)) return "Hier"
    return SimpleDateFormat("d MMM", Locale.FRENCH).format(Date(t))
}

/** Barre du haut en verre fumé : icône, titre, interrupteur clair/sombre, réglages. */
@Composable
fun TopGlassBar(act: MainActivity) {
    val p = LocalPal.current
    Row(
        Modifier.statusBarsPadding().padding(start = 10.dp, end = 10.dp, top = 8.dp).fillMaxWidth()
            .glass(p, RoundedCornerShape(22.dp)).padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Image(painterResource(R.drawable.relais_logo), null, Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)))
        Text("LE RELAIS", Modifier.weight(1f), fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 2.5.sp, color = p.txt)
        ThemeToggle()
        IconBtn(Ic.gear, "Réglages", 36.dp) { act.go(Screen.Settings) }
    }
}

@Composable
fun HomeScreen(act: MainActivity) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val convs by Store.convs.collectAsState()
    val webLists by be.nim.relais.WebList.lists.collectAsState()
    val tick by act.tick
    val listenerOn = remember(tick) { RelaisListener.isEnabled(ctx) }
    val notifOk = remember(tick) {
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { act.tick.value++ }
    var filter by remember { mutableStateOf<Svc?>(null) }
    val closed = remember { mutableStateMapOf<String, Boolean>() }
    var preview by remember { mutableStateOf<String?>(null) }
    var agendaFor by remember { mutableStateOf<String?>(null) }

    val visible = convs.filter { filter == null || it.svc == filter }
    val groups = visible.filter { it.pinnedGroup }.sortedByDescending { it.lastTime }
    val favs = visible.filter { it.starred && !it.pinnedGroup }.sortedByDescending { it.lastTime }
    val bySvc = Svc.entries.associateWith { s -> visible.filter { it.svc == s && !it.kept && it.unread > 0 }.sortedByDescending { it.lastTime } }
    val newCount = convs.count { it.unread > 0 }

    Box(Modifier.fillMaxSize().ambient(p)) {
        Column(Modifier.fillMaxSize()) {
            TopGlassBar(act)
            // Pastilles : « Nouveaux » puis chaque messagerie
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Chip("Nouveaux" + if (newCount > 0) " · $newCount" else "", null, filter == null) { filter = null }
                Svc.entries.forEach { s ->
                    val n = convs.count { it.svc == s && it.unread > 0 }
                    Chip(s.label + if (n > 0) " · $n" else "", s.c, filter == s) { filter = if (filter == s) null else s }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
                if (!listenerOn || !notifOk) item {
                    SetupCard(listenerOn, notifOk,
                        onListener = { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                        onNotif = { if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) })
                }
                if (filter != null && filter!!.webUrl != null) item {
                    WebEntry(filter!!) { act.go(Screen.Web(filter!!)) }
                }
                fun section(key: String, title: String, list: List<Conv>) {
                    if (list.isEmpty()) return
                    val open = closed[key] != true
                    item(key = "h_$key") {
                        SectionTitle(title, list.count { it.unread > 0 }, open) { closed[key] = open }
                    }
                    if (open) items(list, key = { key + "_" + it.id }) { c ->
                        ConvRow(c, onClick = { act.go(Screen.Conversation(c.id)) }, onLong = { preview = c.id })
                    }
                }
                // Onglet d'une messagerie : toutes ses discussions, telles que le client web les affiche
                val fs = filter
                if (fs != null && fs.webUrl != null) {
                    val wl = webLists[fs.id] ?: emptyList()
                    val open = closed["web"] != true
                    item(key = "h_web") {
                        SectionTitle("Toutes les discussions", wl.count { it.unread }, open) { closed["web"] = open }
                    }
                    if (open) {
                        if (wl.isEmpty()) item(key = "web_empty") {
                            Text("La liste apparaîtra dès que le client web ${fs.label} est connecté (Réglages › Messageries).",
                                Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 12.5.sp, color = p.muted)
                        }
                        items(wl, key = { "web_" + it.name }) { w ->
                            WebConvRow(fs, w) {
                                val local = convs.firstOrNull { it.svc == fs && be.nim.relais.SyncService.norm(it.title) == be.nim.relais.SyncService.norm(w.name) }
                                if (local != null) act.go(Screen.Conversation(local.id))
                                else act.go(Screen.Web(fs, w.href.takeIf { it.isNotBlank() }))
                            }
                        }
                    }
                }
                section("groups", "Groupes", groups)
                section("favs", "Favoris", favs)
                Svc.entries.forEach { s -> section(s.id, s.label, bySvc[s] ?: emptyList()) }
                if (groups.isEmpty() && favs.isEmpty() && bySvc.values.all { it.isEmpty() }) item {
                    EmptyState(listenerOn)
                }
            }
        }
        preview?.let { id ->
            val c = convs.firstOrNull { it.id == id }
            if (c == null) preview = null else PreviewSheet(
                c,
                onDismiss = { preview = null },
                onOpen = { preview = null; act.go(Screen.Conversation(c.id)) },
                onRead = { RelaisListener.markRead(ctx, c.id); preview = null },
                onArchive = { RelaisListener.archive(ctx, c.id); preview = null },
                onAgenda = { preview = null; agendaFor = c.id },
            )
        }
        agendaFor?.let { id ->
            val c = convs.firstOrNull { it.id == id }
            if (c == null) agendaFor = null else AgendaSheet(c) { agendaFor = null }
        }
    }
}

@Composable
private fun Chip(label: String, dot: Color?, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier.height(32.dp).clip(RoundedCornerShape(16.dp))
            .background(if (selected) p.goldFill else p.chip)
            .border(1.dp, if (selected) Color.Transparent else p.line, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        if (dot != null) Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (selected) Color(0xFF1A1205) else p.txt2)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConvRow(c: Conv, onClick: () -> Unit, onLong: () -> Unit) {
    val p = LocalPal.current
    val unread = c.unread > 0
    val shape = RoundedCornerShape(14.dp)
    val bgMod = if (unread) Modifier.background(Brush.horizontalGradient(0f to p.tint, 0.6f to p.card)).border(1.dp, p.goldLine, shape)
    else Modifier.background(p.cardLow).border(1.dp, p.line, shape)
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 3.dp).fillMaxWidth().clip(shape).then(bgMod)
            .combinedClickable(onClick = onClick, onLongClick = onLong),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(4.dp).height(64.dp).background(if (unread) p.goldFill else Color.Transparent))
        Spacer(Modifier.width(8.dp))
        Avatar(c.title, c.svc, 40.dp, group = c.isGroup, dim = !unread, photo = c.id, fallback = be.nim.relais.WebList.photoKey(c.svc, c.title))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).padding(vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(c.title, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontSize = 13.5.sp, fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium, color = if (unread) p.txt else p.txt2)
                if (c.starred) LineIcon(Ic.star, p.goldFill, 13.dp, fill = true)
                Spacer(Modifier.weight(1f))
                Text(fmtTime(c.lastTime), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (unread) p.gold else p.muted)
                if (unread) Box(Modifier.size(9.dp).shadow(6.dp, CircleShape, ambientColor = p.goldFill, spotColor = p.goldFill).clip(CircleShape).background(p.goldFill))
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(c.svc.c))
                    Text(c.svc.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = p.muted)
                }
                val last = c.last
                val preview = when {
                    last == null -> ""
                    last.me -> "Toi : " + last.text
                    c.isGroup -> last.sender + " : " + last.text
                    else -> last.text
                }
                Text(preview, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.5.sp,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal, color = if (unread) p.txt else p.dim)
                if (unread) Badge(c.unread)
            }
        }
        Spacer(Modifier.width(10.dp))
    }
}

@Composable
fun WebConvRow(s: Svc, w: be.nim.relais.WebConv, onClick: () -> Unit) {
    val p = LocalPal.current
    val shape = RoundedCornerShape(14.dp)
    val bgMod = if (w.unread) Modifier.background(Brush.horizontalGradient(0f to p.tint, 0.6f to p.card)).border(1.dp, p.goldLine, shape)
    else Modifier.background(p.cardLow).border(1.dp, p.line, shape)
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 3.dp).fillMaxWidth().clip(shape).then(bgMod).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(4.dp).height(60.dp).background(if (w.unread) p.goldFill else Color.Transparent))
        Spacer(Modifier.width(8.dp))
        Avatar(w.name, s, 40.dp, dim = !w.unread, photo = be.nim.relais.WebList.photoKey(s, w.name))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).padding(vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(w.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontSize = 13.5.sp, fontWeight = if (w.unread) FontWeight.Bold else FontWeight.Medium, color = if (w.unread) p.txt else p.txt2)
                if (w.unread) Box(Modifier.size(9.dp).clip(CircleShape).background(p.goldFill))
            }
            if (w.snippet.isNotBlank()) Text(w.snippet, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.5.sp,
                fontWeight = if (w.unread) FontWeight.SemiBold else FontWeight.Normal, color = if (w.unread) p.txt else p.dim)
        }
        Spacer(Modifier.width(10.dp))
    }
}

@Composable
private fun SetupCard(listenerOn: Boolean, notifOk: Boolean, onListener: () -> Unit, onNotif: () -> Unit) {
    val p = LocalPal.current
    Column(
        Modifier.padding(12.dp).fillMaxWidth().glass(p, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Pour commencer", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = p.txt)
        if (!listenerOn) SetupLine("Accès aux notifications", "Indispensable : c'est ainsi que Le Relais voit arriver tes messages.", onListener)
        if (!notifOk) SetupLine("Notifications du Relais", "Pour être prévenu à la place des applis officielles.", onNotif)
    }
}

@Composable
private fun SetupLine(title: String, sub: String, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = p.txt)
            Text(sub, fontSize = 12.sp, color = p.muted)
        }
        GoldButton("Activer", onClick = onClick)
    }
}

@Composable
fun GoldButton(label: String, modifier: Modifier = Modifier, primary: Boolean = true, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(
        modifier.height(42.dp).clip(RoundedCornerShape(13.dp))
            .background(if (primary) p.goldFill else p.chip)
            .border(1.dp, if (primary) Color.Transparent else p.line, RoundedCornerShape(13.dp))
            .clickable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (primary) Color(0xFF1A1205) else p.txt2) }
}

@Composable
private fun WebEntry(s: Svc, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().glass(p, RoundedCornerShape(16.dp), 6.dp)
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LineIcon(Ic.globe, s.c, 22.dp)
        Column(Modifier.weight(1f)) {
            Text("Toutes les discussions ${s.label}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = p.txt)
            Text("Client web officiel : historique complet, pièces jointes, réactions", fontSize = 11.5.sp, color = p.muted)
        }
        LineIcon(Ic.chevR, p.muted, 18.dp)
    }
}

@Composable
private fun EmptyState(listenerOn: Boolean) {
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(painterResource(R.drawable.relais_logo), null, Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)))
        Text("Tous vos échanges, un seul Relais", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = p.gold)
        Text(
            if (listenerOn) "Rien de nouveau pour l'instant. Les nouveaux messages apparaîtront ici."
            else "Active l'accès aux notifications pour commencer.",
            fontSize = 13.sp, color = p.muted
        )
    }
}

/** Aperçu à l'appui long : nouveaux messages sans envoyer de « vu ». */
@Composable
fun PreviewSheet(c: Conv, onDismiss: () -> Unit, onOpen: () -> Unit, onRead: () -> Unit, onArchive: () -> Unit, onAgenda: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.fillMaxSize().background(p.overlay).clickable(onClick = onDismiss)) {
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp).fillMaxWidth()
                .glass(p, RoundedCornerShape(26.dp), 20.dp).pointerInput(Unit) { detectTapGestures { } }.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(c.title, c.svc, 42.dp, c.isGroup, photo = c.id, fallback = be.nim.relais.WebList.photoKey(c.svc, c.title))
                Column(Modifier.weight(1f)) {
                    Text(c.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = p.txt, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(c.svc.label + if (c.unread > 0) " · ${c.unread} nouveau" + (if (c.unread > 1) "x" else "") else "", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.muted)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    LineIcon(Ic.eye, p.gold, 14.dp); Text("Sans « vu »", fontSize = 11.sp, color = p.muted)
                }
            }
            val shown = c.messages.filter { !it.me }.takeLast(maxOf(2, minOf(c.unread, 5)))
            shown.forEach { m ->
                Column(
                    Modifier.fillMaxWidth(.88f).clip(RoundedCornerShape(14.dp, 14.dp, 14.dp, 4.dp)).background(p.card)
                        .border(1.dp, p.line, RoundedCornerShape(14.dp, 14.dp, 14.dp, 4.dp)).padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    if (c.isGroup) Text(m.sender, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.svc.c)
                    Text(m.text, fontSize = 13.sp, color = p.txt2, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    Text(fmtTime(m.time), Modifier.align(Alignment.End), fontSize = 10.sp, color = p.muted)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetAction(Ic.reply, "Ouvrir", true, Modifier.weight(1f), onOpen)
                SheetAction(Ic.check, "Marquer lu", false, Modifier.weight(1f), onRead)
                SheetAction(Ic.archive, "Archiver", false, Modifier.weight(1f), onArchive)
                SheetAction(Ic.cal, "Agenda", false, Modifier.weight(1f), onAgenda)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetAction(Ic.star, if (c.starred) "Retirer des favoris" else "Ajouter aux favoris", false, Modifier.weight(1f)) { Store.toggleStar(c.id) }
                SheetAction(Ic.group, if (c.pinnedGroup) "Retirer de Groupes" else "Ranger dans Groupes", false, Modifier.weight(1f)) { Store.togglePinGroup(c.id) }
            }
        }
    }
}

@Composable
fun SheetAction(icon: String, label: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    val fg = if (primary) Color(0xFF1A1205) else p.txt2
    Column(
        modifier.height(62.dp).clip(RoundedCornerShape(14.dp)).background(if (primary) p.goldFill else p.chip)
            .border(1.dp, if (primary) Color.Transparent else p.line, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        LineIcon(icon, fg, 19.dp)
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
