package be.nim.relais

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput

/** Boutons des notifs du Relais : « Répondre » et « Marquer comme lu ». */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Prefs.load(ctx); Store.load(ctx)
        val id = intent.getStringExtra(MainActivity.EXTRA_CONV) ?: return
        when (intent.action) {
            ACTION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(Notifier.KEY_REPLY)?.toString()
                if (!text.isNullOrBlank()) {
                    RelaisListener.sendReply(ctx, id, text)
                    RelaisListener.markRead(ctx, id)
                }
            }
            ACTION_READ -> RelaisListener.markRead(ctx, id)
        }
    }

    companion object {
        const val ACTION_REPLY = "be.nim.relais.REPLY"
        const val ACTION_READ = "be.nim.relais.READ"
    }
}
