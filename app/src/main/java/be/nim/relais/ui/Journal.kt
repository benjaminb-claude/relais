package be.nim.relais.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.nim.relais.BuildConfig
import be.nim.relais.Journal
import be.nim.relais.MainActivity

@Composable
fun JournalScreen(act: MainActivity) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val lines by Journal.lines.collectAsState()
    Box(Modifier.fillMaxSize().ambient(p)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.statusBarsPadding().padding(start = 10.dp, end = 10.dp, top = 8.dp).fillMaxWidth()
                    .glass(p, RoundedCornerShape(22.dp)).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconBtn(Ic.back, "Retour", 36.dp) { act.back() }
                Text("JOURNAL", Modifier.weight(1f), fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 1.8.sp, color = p.txt)
                GoldButton("Copier") {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Journal du Relais", "Le Relais ${BuildConfig.VERSION_NAME}\n" + lines.joinToString("\n")))
                    Toast.makeText(ctx, "Journal copié", Toast.LENGTH_SHORT).show()
                }
                GoldButton("Vider", primary = false) { Journal.clear() }
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (lines.isEmpty()) item {
                    Text("Rien pour l'instant. Le journal se remplit au fil des notifications et de la synchro.", fontSize = 13.sp, color = p.muted)
                }
                items(lines.reversed()) { l ->
                    Text(l, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, color = p.txt2)
                }
            }
        }
    }
}
