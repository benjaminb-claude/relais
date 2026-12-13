package be.nim.relais

import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract
import java.util.Calendar
import java.util.TimeZone

data class Proposal(
    var title: String,
    /** Jour choisi (minuit), ou null si rien trouvé. */
    var day: Long?,
    var hour: Int?,
    var minute: Int,
    var place: String,
    var note: String,
)

data class AgendaCal(val id: Long, val name: String, val account: String)

/** Propose un événement à partir des derniers messages, par des règles simples (gratuit, sur le téléphone). */
object Agenda {
    private val weekdays = listOf("dimanche", "lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi")
    private val months = listOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre")
    private val keywords = listOf(
        "barbecue" to "Barbecue", "bbq" to "Barbecue", "souper" to "Souper", "dîner" to "Dîner", "diner" to "Dîner",
        "déjeuner" to "Déjeuner", "dejeuner" to "Déjeuner", "resto" to "Restaurant", "restaurant" to "Restaurant",
        "apéro" to "Apéro", "apero" to "Apéro", "anniversaire" to "Anniversaire", "anniv" to "Anniversaire",
        "réunion" to "Réunion", "reunion" to "Réunion", "rendez-vous" to "Rendez-vous", "rdv" to "Rendez-vous",
        "cinéma" to "Cinéma", "cine" to "Cinéma", "ciné" to "Cinéma", "match" to "Match", "fête" to "Fête", "fete" to "Fête",
        "soirée" to "Soirée", "on mange" to "Repas", "manger" to "Repas", "repas" to "Repas", "café" to "Café",
    )
    private val timeRe = Regex("""(?<![\d/])([01]?\d|2[0-3])\s?(?:h|:|heures?)\s?([0-5]\d)?(?![\d/])""")
    private val dateNumRe = Regex("""\b([0-3]?\d)/([01]?\d)(?:/(\d{2,4}))?\b""")
    private val dateTxtRe = Regex("""\b([0-3]?\d)\s+(janvier|février|fevrier|mars|avril|mai|juin|juillet|août|aout|septembre|octobre|novembre|décembre|decembre)\b""")
    private val placeRe = Regex("""\b(chez [^,.!?\n]{2,40})""", RegexOption.IGNORE_CASE)
    private val placeRe2 = Regex("""\b(?:au|à la|à l'|aux)\s+((?:restaurant|resto|café|cinéma|bar|parc|salle|stade|gare|bowling|piscine)[^,.!?\n]{0,30})""", RegexOption.IGNORE_CASE)

    private fun midnight(c: Calendar): Long {
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun findDay(t: String): Long? {
        val c = Calendar.getInstance()
        when {
            t.contains("après-demain") || t.contains("apres-demain") || t.contains("après demain") -> { c.add(Calendar.DAY_OF_YEAR, 2); return midnight(c) }
            t.contains("demain") -> { c.add(Calendar.DAY_OF_YEAR, 1); return midnight(c) }
            t.contains("aujourd'hui") || t.contains("ce soir") || t.contains("ce midi") || t.contains("tantôt") -> return midnight(c)
        }
        dateNumRe.find(t)?.let { m ->
            val d = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt()
            if (d in 1..31 && mo in 1..12) {
                c.set(Calendar.MONTH, mo - 1); c.set(Calendar.DAY_OF_MONTH, d)
                val y = m.groupValues[3]
                if (y.isNotEmpty()) c.set(Calendar.YEAR, if (y.length == 2) 2000 + y.toInt() else y.toInt())
                else if (midnight(c.clone() as Calendar) < midnight(Calendar.getInstance())) c.add(Calendar.YEAR, 1)
                return midnight(c)
            }
        }
        dateTxtRe.find(t)?.let { m ->
            val d = m.groupValues[1].toInt()
            val name = m.groupValues[2].replace("fevrier", "février").replace("aout", "août").replace("decembre", "décembre")
            val mo = months.indexOf(name)
            if (d in 1..31 && mo >= 0) {
                c.set(Calendar.MONTH, mo); c.set(Calendar.DAY_OF_MONTH, d)
                if (midnight(c.clone() as Calendar) < midnight(Calendar.getInstance())) c.add(Calendar.YEAR, 1)
                return midnight(c)
            }
        }
        weekdays.forEachIndexed { i, w ->
            if (Regex("""\b$w\b""").containsMatchIn(t)) {
                val today = c.get(Calendar.DAY_OF_WEEK) - 1
                var delta = (i - today + 7) % 7
                if (t.contains("$w prochain")) delta = if (delta == 0) 7 else delta + if (delta < 3) 7 else 0
                c.add(Calendar.DAY_OF_YEAR, delta)
                return midnight(c)
            }
        }
        return null
    }

    private fun findTime(t: String): Pair<Int, Int>? {
        timeRe.find(t)?.let { m -> return m.groupValues[1].toInt() to (m.groupValues[2].toIntOrNull() ?: 0) }
        if (Regex("""\bmidi\b""").containsMatchIn(t)) return 12 to 0
        if (Regex("""\bminuit\b""").containsMatchIn(t)) return 0 to 0
        return null
    }

    fun propose(c: Conv): Proposal {
        val recent = c.messages.takeLast(6).reversed()
        var day: Long? = null
        var time: Pair<Int, Int>? = null
        var place = ""
        var kw: String? = null
        var note = ""
        for (m in recent) {
            val t = m.text.lowercase()
            if (day == null) day = findDay(t)
            if (time == null) time = findTime(t)
            if (place.isEmpty()) {
                (placeRe.find(m.text) ?: placeRe2.find(m.text))?.let { r ->
                    place = r.groupValues[1].trim().replaceFirstChar { it.uppercase() }
                }
            }
            if (kw == null) kw = keywords.firstOrNull { t.contains(it.first) }?.second
            if (note.isEmpty()) Regex("""(ramène|ramene|apporte|prends|pense à)\s+([^,.!?\n]{2,40})""", RegexOption.IGNORE_CASE).find(m.text)?.let {
                note = it.value.trim().replaceFirstChar { ch -> ch.uppercase() }
            }
        }
        val title = (kw ?: "Rendez-vous") + " — " + c.title
        return Proposal(title, day, time?.first, time?.second ?: 0, place, note)
    }

    fun calendars(ctx: Context): List<AgendaCal> {
        val out = ArrayList<AgendaCal>()
        try {
            ctx.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CalendarContract.Calendars.ACCOUNT_NAME, CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL),
                "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ? AND ${CalendarContract.Calendars.VISIBLE} = 1",
                arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()), null
            )?.use { cur ->
                while (cur.moveToNext()) {
                    out += AgendaCal(cur.getLong(0), cur.getString(1) ?: "Agenda", cur.getString(2) ?: "")
                }
            }
        } catch (_: Exception) {
        }
        // Agendas Google (Gmail) en premier
        return out.sortedByDescending { it.account.endsWith("@gmail.com") || it.account.endsWith("@googlemail.com") }
    }

    /** Ajoute l'événement dans l'agenda choisi (synchronisé avec Google Agenda). Renvoie true si c'est fait. */
    fun insert(ctx: Context, calId: Long, p: Proposal): Boolean {
        val day = p.day ?: return false
        val c = Calendar.getInstance().apply { timeInMillis = day }
        val allDay = p.hour == null
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calId)
            put(CalendarContract.Events.TITLE, p.title)
            if (p.place.isNotBlank()) put(CalendarContract.Events.EVENT_LOCATION, p.place)
            if (p.note.isNotBlank()) put(CalendarContract.Events.DESCRIPTION, p.note)
            if (allDay) {
                val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    clear(); set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
                }
                put(CalendarContract.Events.DTSTART, utc.timeInMillis)
                put(CalendarContract.Events.DTEND, utc.timeInMillis + 86_400_000L)
                put(CalendarContract.Events.ALL_DAY, 1)
                put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
            } else {
                c.set(Calendar.HOUR_OF_DAY, p.hour ?: 0); c.set(Calendar.MINUTE, p.minute)
                put(CalendarContract.Events.DTSTART, c.timeInMillis)
                put(CalendarContract.Events.DTEND, c.timeInMillis + 2 * 3_600_000L)
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            }
        }
        return try {
            ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values) != null
        } catch (_: Exception) {
            false
        }
    }
}
