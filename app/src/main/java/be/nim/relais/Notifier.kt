package be.nim.relais

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat

/** Notifications du Relais : une par conversation, dans un canal par messagerie. */
object Notifier {
    const val KEY_REPLY = "relais_reply"
    private const val GROUP = "relais"

    private fun channel(s: Svc) = "relais_" + s.id

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        Svc.entries.forEach { s ->
            nm.createNotificationChannel(
                NotificationChannel(channel(s), s.label, NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Messages ${s.label} relayés par Le Relais"
                }
            )
        }
    }

    private fun allowed(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun nid(id: String) = id.hashCode()

    fun show(ctx: Context, c: Conv, silent: Boolean = false) {
        if (!allowed(ctx) || c.unread <= 0) return
        when (Prefs.level(c.svc)) {
            "none" -> return
            "fav" -> if (!c.kept) return
        }
        val open = PendingIntent.getActivity(
            ctx, nid(c.id),
            Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_CONV, c.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val me = Person.Builder().setName("Moi").build()
        val style = NotificationCompat.MessagingStyle(me)
            .setConversationTitle(if (c.isGroup) c.title else null)
            .setGroupConversation(c.isGroup)
        c.messages.filter { !it.me }.takeLast(c.unread.coerceIn(1, 6)).forEach { m ->
            style.addMessage(m.text, m.time, Person.Builder().setName(if (c.isGroup) m.sender else c.title).build())
        }
        val b = NotificationCompat.Builder(ctx, channel(c.svc))
            .setSmallIcon(R.drawable.ic_notif)
            .setColor(c.svc.color.toInt())
            .setSubText(c.svc.label)
            .setStyle(style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(silent)
            .setSilent(silent)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP + c.svc.id)
            .setWhen(c.lastTime)
        if (Store.live[c.id]?.reply != null) {
            val replyPi = PendingIntent.getBroadcast(
                ctx, nid(c.id) * 4 + 1,
                Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.ACTION_REPLY).putExtra(MainActivity.EXTRA_CONV, c.id),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            b.addAction(
                NotificationCompat.Action.Builder(R.drawable.ic_notif, "Répondre", replyPi)
                    .addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel("Répondre").build())
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                    .build()
            )
        }
        val readPi = PendingIntent.getBroadcast(
            ctx, nid(c.id) * 4 + 2,
            Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.ACTION_READ).putExtra(MainActivity.EXTRA_CONV, c.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        b.addAction(R.drawable.ic_notif, "Marquer comme lu", readPi)
        try {
            NotificationManagerCompat.from(ctx).notify(nid(c.id), b.build())
        } catch (_: SecurityException) {
        }
    }

    fun cancel(ctx: Context, id: String) {
        NotificationManagerCompat.from(ctx).cancel(nid(id))
    }
}
