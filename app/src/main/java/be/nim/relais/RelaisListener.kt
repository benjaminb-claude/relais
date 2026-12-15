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
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    /** Dernier passage de chaque notif d'origine mise en sommeil (clé → heure). */
    private val lastSeen = HashMap<String, Long>()

    override fun onListenerConnected() {
        instance = this
        Journal.log("Notifs", "accès aux notifications connecté")
        SyncService.start(this)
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
        // Notifs techniques des applis (ex. « Bulles de discussion activées » de Messenger) : pas des messages
        val rawTitle = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        if (rawTitle.startsWith("Bulles de discussion", true) || rawTitle.startsWith("Chat heads", true) || rawTitle.startsWith("Bubbles", true)) return
        if (svc == Svc.MESSENGER && style == null && n.category != Notification.CATEGORY_MESSAGE) return
        // Notif au nom de l'appli elle-même (« WhatsApp : Recherche de nouveaux messages », sauvegarde…) : technique
        if (svc.webUrl != null && style == null && rawTitle.equals(svc.label, true)) return
        val rawText = (ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "").lowercase()
        if (listOf("recherche de nouveaux messages", "checking for new messages", "sauvegarde", "backup", "connexion en cours", "connecting").any { rawText.startsWith(it) }) return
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

        // Même discussion déjà connue sous ce nom (ajoutée à la main ou vue avant) : on la réutilise
        val id = Store.findByTitle(svc, title)?.id ?: (svc.id + ":" + (n.shortcutId?.takeIf { it.isNotBlank() } ?: title))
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
            if (!initial) Journal.log(svc.label, "notif « $title » : ${msgs.size} msg, photo conversation ${if (large != null) "oui" else "non"}, photos participants ${people.count { it.icon != null }}/${people.size}")
        } catch (e: Exception) {
            Journal.log(svc.label, "photo illisible : ${e.message}")
        }

        // Notif d'origine qui revient après sa mise en sommeil : rien de nouveau, on la rendort sans rien annoncer
        val isRepost = Prefs.replace.value && lastSeen.containsKey(sbn.key)
        val added = if (isRepost) 0 else Store.ingest(id, svc, title, isGroup, msgs)

        // Discussion ouverte à l'écran : tu la vois déjà, comme dans l'appli native → pas d'alerte, c'est lu
        val viewing = openChat?.let { (s, t) -> s == svc && SyncService.norm(t) == SyncService.norm(title) } == true
        if (viewing && !initial) {
            cancelOriginal(sbn.key)
            Store.markRead(id)
            Notifier.cancel(this, id)
            Journal.log(svc.label, "« $title » ouverte à l'écran : pas d'alerte")
            return
        }

        if (Prefs.replace.value) {
            val stillUnread = (Store.get(id)?.unread ?: 0) > 0
            // Messageries suivies par leur client web : la synchro passe par là, pas besoin de sommeil
            val webWatched = svc.webUrl != null && Prefs.webSync.value
            hideOriginal(sbn.key, id, keepWatching = stillUnread && !webWatched, svc = svc)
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
            Journal.log("Notifs", "notif d'origine retirée par ${sbn.packageName} (raison $reason)")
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

    /**
     * Retire la notif d'origine de la vue. Avec « Suivre les lectures » : mise en sommeil courte au lieu
     * d'une suppression. Android la ressort à la fin du sommeil tant qu'elle existe encore ; si l'appli
     * d'origine l'a retirée entre-temps (message lu sur le PC, etc.), elle ne revient pas → lu ailleurs.
     */
    private fun hideOriginal(key: String, id: String, keepWatching: Boolean, svc: Svc) {
        selfCancelled += key
        if (!Prefs.syncReads.value || !keepWatching) {
            lastSeen.remove(key)
            try { cancelNotification(key) } catch (_: Exception) {}
            return
        }
        val now = System.currentTimeMillis()
        lastSeen[key] = now
        try {
            snoozeNotification(key, SNOOZE_MS)
            Journal.log(svc.label, "notif d'origine mise en sommeil (suivi des lectures)")
        } catch (e: Exception) {
            Journal.log(svc.label, "mise en sommeil refusée : ${e.message}")
            try { cancelNotification(key) } catch (_: Exception) {}
            return
        }
        handler.postDelayed({ checkGone(key, id, now) }, SNOOZE_MS + GRACE_MS)
    }

    private fun checkGone(key: String, id: String, since: Long) {
        val last = lastSeen[key] ?: return
        if (last != since) return // revenue entre-temps et remise en sommeil : toujours non lue
        lastSeen.remove(key)
        if (Store.live[id]?.key == key) Store.live[id]?.key = null
        if ((Store.get(id)?.unread ?: 0) > 0) {
            Store.markRead(id)
            Notifier.cancel(this, id)
            Journal.log("Notifs", "notif d'origine retirée pendant le sommeil : lu ailleurs")
        }
    }

    fun cancelOriginal(key: String) {
        selfCancelled += key
        lastSeen.remove(key)
        try { cancelNotification(key) } catch (_: Exception) {}
    }

    companion object {
        @Volatile var instance: RelaisListener? = null
        /** Discussion affichée en ce moment dans Le Relais (messagerie, nom). */
        @Volatile var openChat: Pair<Svc, String>? = null
        private const val SNOOZE_MS = 3 * 60_000L
        private const val GRACE_MS = 45_000L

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

        /** Lu ailleurs (constaté par la synchro web) : alerte retirée, notif d'origine aussi. */
        fun readElsewhere(ctx: Context, id: String) {
            Store.live[id]?.key?.let { k -> instance?.cancelOriginal(k) }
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
