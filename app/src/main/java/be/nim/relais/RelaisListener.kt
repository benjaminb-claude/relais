package be.nim.relais

import android.app.Notification
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat

/**
 * Lit les notifications de Messenger, WhatsApp, Discord, Vox et Arca pour remplir la boîte commune.
 * Si « Remplacer les notifs » est actif, retire la notif d'origine et affiche celle du Relais (zéro doublon).
 */
class RelaisListener : NotificationListenerService() {

    /** Clés des notifs que le Relais a lui-même retirées (pour ne pas les prendre pour une lecture). */
    private val selfCancelled = HashSet<String>()

    override fun onListenerConnected() {
        instance = this
        try {
            activeNotifications?.forEach { handle(it, initial = true) }
        } catch (_: Exception) {
        }
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try { handle(sbn, initial = false) } catch (_: Exception) {}
    }

    private fun handle(sbn: StatusBarNotification, initial: Boolean) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        val svc = Svc.from(sbn.packageName, n.channelId) ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        val ex = n.extras ?: return

        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val title: String
        val isGroup: Boolean
        val msgs: List<Msg>
        if (style != null && style.messages.isNotEmpty()) {
            val fallbackTitle = ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
                ?: ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: svc.label
            title = style.conversationTitle?.toString() ?: fallbackTitle
            isGroup = style.isGroupConversation
            msgs = style.messages.mapNotNull { m ->
                val t = m.text?.toString() ?: return@mapNotNull null
                val p = m.person
                Msg(p?.name?.toString() ?: "Moi", t, if (m.timestamp > 0) m.timestamp else sbn.postTime, me = p == null)
            }
        } else {
            title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
            val text = ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                ?: ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return
            isGroup = false
            msgs = listOf(Msg(title, text, sbn.postTime))
        }
        if (msgs.isEmpty()) return

        val id = svc.id + ":" + (n.shortcutId?.takeIf { it.isNotBlank() } ?: title)
        val live = Store.liveFor(id)
        live.key = sbn.key
        live.contentIntent = n.contentIntent ?: live.contentIntent
        n.actions?.let { acts ->
            acts.firstOrNull { (it.remoteInputs?.isNotEmpty() == true) && it.semanticAction != Notification.Action.SEMANTIC_ACTION_MARK_AS_READ }
                ?.let { live.reply = it }
            acts.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ }
                ?.let { live.markRead = it }
                ?: acts.firstOrNull { a ->
                    val t = a.title?.toString()?.lowercase() ?: ""
                    t.contains("marquer comme lu") || t.contains("mark as read") || t == "lu"
                }?.let { live.markRead = it }
        }

        // Photos de profil : celle de la conversation (grande icône) et celle de chaque participant
        try {
            val people = style?.messages?.mapNotNull { it.person }?.distinctBy { it.name?.toString() } ?: emptyList()
            people.forEach { pp ->
                val nm = pp.name?.toString() ?: return@forEach
                pp.icon?.loadDrawable(this)?.let { Avatars.save(this, "$id:$nm", it) }
            }
            val large = n.getLargeIcon()?.loadDrawable(this)
            if (large != null) Avatars.save(this, id, large)
            else if (!isGroup) people.firstOrNull()?.icon?.loadDrawable(this)?.let { Avatars.save(this, id, it) }
        } catch (_: Exception) {
        }

        val added = Store.ingest(id, svc, title, isGroup, msgs)

        if (Prefs.replace.value) {
            selfCancelled += sbn.key
            try { cancelNotification(sbn.key) } catch (_: Exception) {}
            if (added > 0 && !initial) Store.get(id)?.let { Notifier.show(this, it) }
            else if (initial) Store.get(id)?.takeIf { it.unread > 0 }?.let { Notifier.show(this, it, silent = true) }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap?, reason: Int) {
        try {
            if (sbn.packageName == packageName) return
            if (selfCancelled.remove(sbn.key)) return
            val id = Store.idForKey(sbn.key) ?: return
            Store.live[id]?.key = null
            when (reason) {
                // L'appli d'origine retire sa notif : le message a été lu ailleurs (PC, appli, autre appareil)
                REASON_APP_CANCEL, REASON_APP_CANCEL_ALL, REASON_GROUP_SUMMARY_CANCELED, REASON_CLICK -> {
                    Store.markRead(id); Notifier.cancel(this, id)
                }
                // Balayée à la main : comme un archivage (alerte retirée, pas de « vu »)
                REASON_CANCEL, REASON_CANCEL_ALL -> {
                    Store.archive(id); Notifier.cancel(this, id)
                }
            }
        } catch (_: Exception) {
        }
    }

    fun cancelOriginal(key: String) {
        selfCancelled += key
        try { cancelNotification(key) } catch (_: Exception) {}
    }

    companion object {
        @Volatile var instance: RelaisListener? = null

        fun isEnabled(ctx: Context): Boolean {
            val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(ctx, RelaisListener::class.java).flattenToString()
            return flat.split(":").any { it == me }
        }

        /** Réponse rapide via l'action « Répondre » de la notif d'origine. */
        fun sendReply(ctx: Context, id: String, text: String): Boolean {
            val action = Store.live[id]?.reply ?: return false
            val inputs = action.remoteInputs ?: return false
            return try {
                val intent = Intent()
                val b = Bundle()
                inputs.forEach { b.putCharSequence(it.resultKey, text) }
                RemoteInput.addResultsToIntent(inputs, intent, b)
                action.actionIntent.send(ctx, 0, intent)
                Store.addSent(id, text)
                true
            } catch (_: Exception) {
                false
            }
        }

        /** Marque comme lu ici et, si possible, dans l'appli d'origine (« vu » envoyé). */
        fun markRead(ctx: Context, id: String) {
            val live = Store.live[id]
            try { live?.markRead?.actionIntent?.send() } catch (_: Exception) {}
            live?.key?.let { k -> instance?.cancelOriginal(k) }
            Store.markRead(id)
            Notifier.cancel(ctx, id)
        }

        /** Archive : retire l'alerte sans transformer le message en message lu. */
        fun archive(ctx: Context, id: String) {
            Store.live[id]?.key?.let { k -> instance?.cancelOriginal(k) }
            Store.archive(id)
            Notifier.cancel(ctx, id)
        }
    }
}
