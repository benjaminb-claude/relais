package be.nim.relais

import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Journal de diagnostic : ce que Le Relais reçoit et fait réellement (visible dans les Réglages). */
object Journal {
    val lines = MutableStateFlow<List<String>>(emptyList())
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.FRENCH)

    fun log(tag: String, msg: String) {
        val l = fmt.format(Date()) + " [" + tag + "] " + msg
        synchronized(this) { lines.value = (lines.value + l).takeLast(500) }
    }

    fun clear() { lines.value = emptyList() }
}
