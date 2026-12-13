package be.nim.relais.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.nim.relais.BuildConfig
import be.nim.relais.MainActivity
import be.nim.relais.Prefs
import be.nim.relais.RelaisListener
import be.nim.relais.Screen
import be.nim.relais.Svc

@Composable
fun SettingsScreen(act: MainActivity) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val tick by act.tick
    val listenerOn = remember(tick) { RelaisListener.isEnabled(ctx) }
    val replace by Prefs.replace.collectAsState()
    val firefox by Prefs.firefox.collectAsState()
    val syncReads by Prefs.syncReads.collectAsState()
    val webSync by Prefs.webSync.collectAsState()
    val webStatus by be.nim.relais.SyncService.status.collectAsState()
    val levels by Prefs.levels.collectAsState()

    Box(Modifier.fillMaxSize().ambient(p)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.statusBarsPadding().padding(start = 10.dp, end = 10.dp, top = 8.dp).fillMaxWidth()
                    .glass(p, RoundedCornerShape(22.dp)).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconBtn(Ic.back, "Retour", 36.dp) { act.back() }
                Text("RÉGLAGES", Modifier.weight(1f), fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 1.8.sp, color = p.txt)
                ThemeToggle()
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Title("Accès")
                GlassCard {
                    Opt("Accès aux notifications", if (listenerOn) "Actif : Le Relais voit arriver tes messages" else "Inactif : touche pour l'activer", last = true,
                        onClick = { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(if (listenerOn) Color(0xFF3DBE73) else Color(0xFFE0485F)))
                    }
                }
                Title("Messageries")
                GlassCard {
                    Svc.entries.forEachIndexed { i, s ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(s.c.copy(alpha = .18f)).border(1.dp, s.c.copy(alpha = .55f), RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(s.c))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(s.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.txt)
                                if (s.webUrl != null) {
                                    val st = webStatus[s.id]
                                    val (label, col) = when {
                                        !webSync -> "Ouvrir le client web" to p.gold
                                        st == "ok" -> "Connecté · ouvrir" to Color(0xFF3DBE73)
                                        st == "login" -> "À connecter · ouvrir" to Color(0xFFE0485F)
                                        else -> "Vérification… · ouvrir" to p.muted
                                    }
                                    Text(label, Modifier.clickable { act.go(Screen.Web(s)) }, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = col)
                                }
                                else Text("Via Aegis", fontSize = 11.5.sp, color = p.muted)
                            }
                            Seg(listOf("all" to "Tout", "fav" to "Favoris", "none" to "Rien"), levels[s.id] ?: "all") { Prefs.setLevel(s, it) }
                        }
                        if (i < Svc.entries.size - 1) Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
                    }
                }
                Title("Synchronisation")
                GlassCard {
                    Opt(
                        "Synchro par les clients web (en continu)",
                        "Messenger, WhatsApp et Discord tournent en coulisse : lu sur le PC ou ailleurs = alerte retirée ici, en une minute environ. Connecte-toi d'abord à chaque client web (Messageries, ci-dessus).",
                        onClick = {
                            val v = !webSync
                            Prefs.setWebSync(v)
                            if (v) be.nim.relais.SyncService.start(ctx) else be.nim.relais.SyncService.stop(ctx)
                        }
                    ) { Toggle(webSync) }
                    Opt(
                        "Remplacer les notifs officielles",
                        if (replace) "Le Relais retire la notif d'origine et affiche la sienne : jamais de doublon."
                        else "Les notifs restent celles des applis officielles ; Le Relais suit leur état (lu ailleurs = lu ici).",
                        onClick = { Prefs.setReplace(!replace) }
                    ) { Toggle(replace) }
                    if (replace) Opt(
                        "Suivre les lectures de Vox et Arca (essai)",
                        "Pour les messageries sans client web : notif d'origine mise en sommeil, lu ailleurs = lu ici en 3 à 4 minutes.",
                        onClick = { Prefs.setSyncReads(!syncReads) }
                    ) { Toggle(syncReads) }
                    Opt("Archiver retire l'alerte", "Sans marquer le message comme lu chez l'expéditeur", last = true) { Toggle(true) }
                }
                if (replace && syncReads) {
                    Title("Applis officielles muettes")
                    GlassCard {
                        Text(
                            "Pour Vox et Arca, Le Relais garde leurs notifs en sommeil au lieu de les supprimer ; elles réapparaissent un instant toutes les 3 minutes. Règle les applis sur « Silencieux » pour ne rien entendre : c'est Le Relais qui te prévient.",
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp), fontSize = 12.sp, color = p.muted
                        )
                        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
                        val apps = listOf("Messenger" to "com.facebook.orca", "WhatsApp" to "com.whatsapp", "Discord" to "com.discord", "Vox et Arca (Aegis)" to "be.nim.bloqueur")
                            .filter { (_, pkg) -> try { ctx.packageManager.getPackageInfo(pkg, 0); true } catch (_: Exception) { false } }
                        apps.forEachIndexed { i, (label, pkg) ->
                            Opt(label, "Ouvrir ses réglages de notifications", last = i == apps.size - 1, onClick = {
                                try {
                                    ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg))
                                } catch (_: Exception) {}
                            }) { LineIcon(Ic.chevR, p.muted, 18.dp) }
                        }
                    }
                }
                Title("Liens")
                GlassCard {
                    Opt("Ouvrir dans Firefox", "Les liens reçus s'ouvrent dans Firefox s'il est installé", last = true, onClick = { Prefs.setFirefox(!firefox) }) { Toggle(firefox) }
                }
                Title("Diagnostic")
                GlassCard {
                    Opt("Journal de diagnostic", "Ce que Le Relais reçoit et fait : notifs, photos, synchro", last = true, onClick = { act.go(Screen.Journal) }) {
                        LineIcon(Ic.chevR, p.muted, 18.dp)
                    }
                }
                Text("Le Relais ${BuildConfig.VERSION_NAME}", Modifier.fillMaxWidth().padding(16.dp), fontSize = 11.5.sp, color = p.muted)
            }
        }
    }
}

@Composable
private fun Title(t: String) = SectionTitle(t)

@Composable
private fun GlassCard(content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    Column(Modifier.fillMaxWidth().glass(p, RoundedCornerShape(18.dp), 6.dp), content = content)
}

@Composable
private fun Opt(title: String, sub: String, last: Boolean = false, onClick: (() -> Unit)? = null, right: @Composable () -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.txt)
            Text(sub, fontSize = 11.5.sp, color = p.muted)
        }
        right()
    }
    if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
}

@Composable
fun Toggle(on: Boolean) {
    val p = LocalPal.current
    Box(Modifier.size(46.dp, 28.dp).clip(RoundedCornerShape(14.dp)).background(if (on) p.goldFill else p.line)) {
        Box(
            Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart).offset(x = if (on) (-3).dp else 3.dp)
                .size(22.dp).clip(CircleShape).background(if (on) Color(0xFF1A1205) else p.muted)
        )
    }
}

@Composable
private fun Seg(opts: List<Pair<String, String>>, sel: String, onPick: (String) -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier.clip(RoundedCornerShape(11.dp)).background(p.chip).border(1.dp, p.line, RoundedCornerShape(11.dp)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        opts.forEach { (k, label) ->
            Text(
                label,
                Modifier.clip(RoundedCornerShape(8.dp)).background(if (k == sel) p.goldFill else Color.Transparent)
                    .clickable { onPick(k) }.padding(horizontal = 8.dp, vertical = 5.dp),
                fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (k == sel) Color(0xFF1A1205) else p.muted
            )
        }
    }
}
