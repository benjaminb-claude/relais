package be.nim.relais.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import be.nim.relais.Agenda
import be.nim.relais.AgendaCal
import be.nim.relais.Conv
import be.nim.relais.Prefs
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** « Ajouter à l'agenda » : proposition pré-remplie, modifiable, puis écrite dans Google Agenda. */
@Composable
fun AgendaSheet(c: Conv, onClose: () -> Unit) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val prop = remember(c.id) { Agenda.propose(c) }
    var title by remember { mutableStateOf(prop.title) }
    var day by remember { mutableStateOf(prop.day) }
    var hour by remember { mutableStateOf(prop.hour) }
    var minute by remember { mutableIntStateOf(prop.minute) }
    var place by remember { mutableStateOf(prop.place) }
    var note by remember { mutableStateOf(prop.note) }
    fun granted() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
    var perm by remember { mutableStateOf(granted()) }
    var cals by remember { mutableStateOf(if (perm) Agenda.calendars(ctx) else emptyList()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        perm = granted(); if (perm) cals = Agenda.calendars(ctx)
    }
    var calIdx by remember(cals) {
        mutableIntStateOf(cals.indexOfFirst { it.id == Prefs.calendarId.value }.coerceAtLeast(0))
    }
    val cal: AgendaCal? = cals.getOrNull(calIdx)

    Box(Modifier.fillMaxSize().background(p.overlay).pointerInput(Unit) { detectTapGestures { onClose() } }) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding()
                .glass(p, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), 20.dp)
                .pointerInput(Unit) { detectTapGestures { } }
                .navigationBarsPadding().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.goldLine))
            Text("Ajouter à l'agenda", fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = p.txt)
            Text("Proposé d'après les derniers messages de « ${c.title} ». Vérifie et ajuste avant d'ajouter.", fontSize = 12.sp, color = p.muted)
            EditField(Ic.edit, "Intitulé", title) { title = it }
            val dayTxt = day?.let { SimpleDateFormat("EEEE d MMMM yyyy", Locale.FRENCH).format(Date(it)).replaceFirstChar { ch -> ch.uppercase() } } ?: "À choisir"
            PickField(Ic.cal, "Date", dayTxt) {
                val cc = Calendar.getInstance().apply { day?.let { timeInMillis = it } }
                DatePickerDialog(ctx, { _, y, m, d ->
                    day = Calendar.getInstance().apply { clear(); set(y, m, d) }.timeInMillis
                }, cc.get(Calendar.YEAR), cc.get(Calendar.MONTH), cc.get(Calendar.DAY_OF_MONTH)).show()
            }
            PickField(Ic.clock, "Heure", hour?.let { "%02d:%02d".format(it, minute) } ?: "Toute la journée") {
                TimePickerDialog(ctx, { _, h, m -> hour = h; minute = m }, hour ?: 19, minute, true).show()
            }
            EditField(Ic.pin, "Lieu", place) { place = it }
            EditField(Ic.edit, "Note", note) { note = it }
            if (!perm) {
                PickField(Ic.cal, "Agenda Google", "Autoriser l'accès à l'agenda") {
                    launcher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                }
            } else {
                PickField(Ic.cal, "Agenda", cal?.let { it.name + if (it.account.isNotBlank() && it.account != it.name) " · " + it.account else "" } ?: "Aucun agenda modifiable") {
                    if (cals.isNotEmpty()) calIdx = (calIdx + 1) % cals.size
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GoldButton("Annuler", Modifier.weight(1f), primary = false, onClick = onClose)
                GoldButton("Ajouter à l'agenda", Modifier.weight(1.4f)) {
                    when {
                        !perm -> launcher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                        cal == null -> Toast.makeText(ctx, "Aucun agenda trouvé sur le téléphone", Toast.LENGTH_SHORT).show()
                        day == null -> Toast.makeText(ctx, "Choisis une date", Toast.LENGTH_SHORT).show()
                        else -> {
                            prop.title = title.ifBlank { "Rendez-vous" }; prop.day = day; prop.hour = hour; prop.minute = minute
                            prop.place = place; prop.note = note
                            Prefs.setCalendar(cal.id)
                            if (Agenda.insert(ctx, cal.id, prop)) {
                                Toast.makeText(ctx, "Ajouté à ${cal.name}", Toast.LENGTH_SHORT).show(); onClose()
                            } else Toast.makeText(ctx, "Impossible d'ajouter l'événement", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditField(icon: String, label: String, value: String, onChange: (String) -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.chip).border(1.dp, p.line, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LineIcon(icon, p.gold, 20.dp)
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 11.sp, color = p.muted)
            BasicTextField(value, onChange, Modifier.fillMaxWidth(), textStyle = TextStyle(color = p.txt, fontSize = 14.sp, fontWeight = FontWeight.SemiBold), cursorBrush = SolidColor(p.gold))
        }
    }
}

@Composable
private fun PickField(icon: String, label: String, value: String, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.chip).border(1.dp, p.line, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LineIcon(icon, p.gold, 20.dp)
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 11.sp, color = p.muted)
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.txt)
        }
        LineIcon(Ic.chevR, p.muted, 16.dp)
    }
}
