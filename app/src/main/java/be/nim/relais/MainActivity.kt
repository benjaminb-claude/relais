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
    data class Web(val svc: Svc, val url: String? = null) : Screen()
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
                    is Screen.Web -> WebScreen(this, s.svc, s.url)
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
        if (Store.get(id) != null) stack.value = listOf(Screen.Home, Screen.Conversation(id))
    }

    companion object {
        const val EXTRA_CONV = "conv"
    }
}
