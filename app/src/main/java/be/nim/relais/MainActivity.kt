package be.nim.relais

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import be.nim.relais.ui.ConversationScreen
import be.nim.relais.ui.HomeScreen
import be.nim.relais.ui.RelaisTheme
import be.nim.relais.ui.SettingsScreen
import be.nim.relais.ui.WebScreen

sealed class Screen {
    data object Home : Screen()
    data class Conversation(val id: String) : Screen()
    data class Web(val svc: Svc, val url: String? = null, val chat: String? = null, val convId: String? = null) : Screen()
    data object Settings : Screen()
    data object Journal : Screen()
}

class MainActivity : ComponentActivity() {
    /** Pile de navigation très simple. */
    val stack = mutableStateOf<List<Screen>>(listOf(Screen.Home))
    /** Incrémenté au retour dans l'appli (pour revérifier les autorisations). */
    val tick = mutableStateOf(0)

    fun go(s: Screen) { stack.value = stack.value + s }
    fun back() { if (stack.value.size > 1) stack.value = stack.value.dropLast(1) else finish() }
    fun home() { stack.value = listOf(Screen.Home) }

    /** Ouvre une discussion : dans le vrai client web pour Messenger et WhatsApp, sinon dans les bulles du Relais. */
    fun openConv(c: Conv) { go(convScreen(c)) }

    /** Ouvre une discussion de la liste complète d'une messagerie. */
    fun openWeb(svc: Svc, w: WebConv) {
        val local = Store.convs.value.firstOrNull { it.svc == svc && SyncService.norm(it.title) == SyncService.norm(w.name) }
        when {
            svc.nativeWeb -> go(Screen.Web(svc, w.href.takeIf { it.isNotBlank() }, w.name, local?.id))
            local != null -> go(Screen.Conversation(local.id))
            else -> go(Screen.Web(svc, w.href.takeIf { it.isNotBlank() }))
        }
    }

    private fun convScreen(c: Conv): Screen {
        val href = WebList.find(c.svc, c.title)?.href?.takeIf { it.isNotBlank() }
        return when {
            c.svc.nativeWeb -> Screen.Web(c.svc, href, c.title, c.id)
            c.messages.isEmpty() && c.svc.webUrl != null -> Screen.Web(c.svc, href)
            else -> Screen.Conversation(c.id)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Prefs.load(this); Store.load(this)
        handle(intent)
        SyncService.start(this)
        setContent {
            RelaisTheme {
                BackHandler(enabled = stack.value.size > 1) { back() }
                when (val s = stack.value.last()) {
                    Screen.Home -> HomeScreen(this)
                    is Screen.Conversation -> ConversationScreen(this, s.id)
                    is Screen.Web -> WebScreen(this, s.svc, s.url, s.chat, s.convId)
                    Screen.Settings -> SettingsScreen(this)
                    Screen.Journal -> be.nim.relais.ui.JournalScreen(this)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        tick.value++
    }

    private fun handle(i: Intent?) {
        val id = i?.getStringExtra(EXTRA_CONV) ?: return
        i.removeExtra(EXTRA_CONV)
        Store.get(id)?.let { c -> stack.value = listOf(Screen.Home, convScreen(c)) }
    }

    companion object {
        const val EXTRA_CONV = "conv"
    }
}
