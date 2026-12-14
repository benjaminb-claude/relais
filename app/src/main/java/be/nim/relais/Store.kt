package be.nim.relais

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Msg(val sender: String, val text: String, val time: Long, val me: Boolean = false)

data class Conv(
    val id: String,
    val svc: Svc,
    val title: String,
    val isGroup: Boolean = false,
    val messages: List<Msg> = emptyList(),
    /** Nombre de messages non lus (0 = pas d'alerte). */
    val unread: Int = 0,
    val lastTime: Long = 0L,
    /** Favori (étoile dorée) : reste visible même sans nouveau message. */
    val starred: Boolean = false,
    /** Rangé dans « Groupes » : reste visible même sans nouveau message. */
    val pinnedGroup: Boolean = false,
) {
    val last: Msg? get() = messages.lastOrNull()
    val kept: Boolean get() = starred || pinnedGroup
}

/** Liens vivants vers la notification d'origine (perdus si l'appli est tuée, ce n'est pas grave). */
class Live(
    var key: String? = null,
    var contentIntent: PendingIntent? = null,
    var reply: Notification.Action? = null,
    var markRead: Notification.Action? = null,
)

object Store {
    val convs = MutableStateFlow<List<Conv>>(emptyList())
    val live = HashMap<String, Live>()
    private var file: File? = null

    fun load(ctx: Context) {
        if (file != null) return
        val f = File(ctx.filesDir, "conversations.json")
        file = f
        if (!f.exists()) return
        try {
            val arr = JSONArray(f.readText())
            val out = ArrayList<Conv>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val svc = Svc.byId(o.optString("svc")) ?: continue
                val ms = o.optJSONArray("m") ?: JSONArray()
                val msgs = (0 until ms.length()).map { j ->
                    val m = ms.getJSONObject(j)
                    Msg(m.optString("s"), m.optString("t"), m.optLong("w"), m.optBoolean("me"))
                }
                out += Conv(
                    o.getString("id"), svc, o.optString("title"), o.optBoolean("group"), msgs,
                    o.optInt("unread"), o.optLong("last"), o.optBoolean("star"), o.optBoolean("pin")
                )
            }
            // Nettoyage : fausses conversations créées par les notifs techniques de Messenger
            convs.value = out.filter { !it.title.startsWith("Bulles de discussion", true) && !(it.svc.webUrl != null && it.title.equals(it.svc.label, true)) }
        } catch (_: Exception) {
        }
    }

    @Synchronized
    private fun save() {
        val f = file ?: return
        val arr = JSONArray()
        convs.value.forEach { c ->
            val ms = JSONArray()
            c.messages.takeLast(60).forEach { m ->
                ms.put(JSONObject().put("s", m.sender).put("t", m.text).put("w", m.time).put("me", m.me))
            }
            arr.put(
                JSONObject().put("id", c.id).put("svc", c.svc.id).put("title", c.title).put("group", c.isGroup)
                    .put("m", ms).put("unread", c.unread).put("last", c.lastTime).put("star", c.starred).put("pin", c.pinnedGroup)
            )
        }
        try {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(arr.toString())
            tmp.renameTo(f)
        } catch (_: Exception) {
        }
    }

    fun get(id: String): Conv? = convs.value.firstOrNull { it.id == id }

    private fun update(id: String, f: (Conv) -> Conv?) {
        synchronized(this) {
            val list = convs.value.toMutableList()
            val i = list.indexOfFirst { it.id == id }
            if (i < 0) return
            val n = f(list[i])
            if (n == null) list.removeAt(i) else list[i] = n
            convs.value = list
        }
        save()
    }

    /**
     * Ajoute les messages reçus d'une notification. Renvoie le nombre de messages vraiment nouveaux
     * (les applis renvoient souvent tout l'historique récent à chaque notif).
     */
    fun ingest(id: String, svc: Svc, title: String, isGroup: Boolean, incoming: List<Msg>): Int {
        var added = 0
        synchronized(this) {
            val list = convs.value.toMutableList()
            val i = list.indexOfFirst { it.id == id }
            val old = if (i >= 0) list[i] else Conv(id, svc, title, isGroup)
            val msgs = old.messages.toMutableList()
            var unread = old.unread
            for (m in incoming.sortedBy { it.time }) {
                val dup = msgs.any { it.text == m.text && it.sender == m.sender && kotlin.math.abs(it.time - m.time) < 24 * 3_600_000L }
                if (dup) continue
                msgs += m
                if (!m.me) { added++; unread++ }
            }
            if (added == 0 && i >= 0) return 0
            val n = old.copy(
                title = title.ifBlank { old.title }, isGroup = isGroup || old.isGroup,
                messages = msgs.sortedBy { it.time }.takeLast(60), unread = unread,
                lastTime = maxOf(old.lastTime, msgs.maxOfOrNull { it.time } ?: 0L)
            )
            if (i >= 0) list[i] = n else list += n
            convs.value = list
        }
        save()
        return added
    }

    fun addSent(id: String, text: String) = update(id) {
        val now = System.currentTimeMillis()
        it.copy(messages = (it.messages + Msg("Moi", text, now, true)).takeLast(60), lastTime = now)
    }

    /** Alerte retirée (lu ici ou ailleurs). */
    fun markRead(id: String) = update(id) { it.copy(unread = 0) }

    /** Archivé : l'alerte disparaît, sans marquer comme lu chez l'appli d'origine. */
    fun archive(id: String) = update(id) { it.copy(unread = 0) }

    /** Une conversation ajoutée à la main sans aucun message disparaît quand elle n'est plus ni favorite ni dans Groupes. */
    private fun keepOrDrop(c: Conv): Conv? = if (!c.starred && !c.pinnedGroup && c.messages.isEmpty()) null else c

    fun toggleStar(id: String) = update(id) { keepOrDrop(it.copy(starred = !it.starred)) }
    fun togglePinGroup(id: String) = update(id) { keepOrDrop(it.copy(pinnedGroup = !it.pinnedGroup)) }

    /** Conversation déjà connue sous ce nom pour cette messagerie (pour ne pas créer de doublon). */
    fun findByTitle(svc: Svc, title: String): Conv? {
        val t = SyncService.norm(title)
        return convs.value.firstOrNull { it.svc == svc && SyncService.norm(it.title) == t }
    }

    /** Ajoute en Favoris ou dans Groupes une discussion vue dans le client web, sans attendre un nouveau message. */
    fun addKept(svc: Svc, title: String, star: Boolean, group: Boolean): String {
        findByTitle(svc, title)?.let { c ->
            update(c.id) { keepOrDrop(it.copy(starred = if (star) !it.starred else it.starred, pinnedGroup = if (group) !it.pinnedGroup else it.pinnedGroup)) }
            return c.id
        }
        val id = svc.id + ":" + title
        synchronized(this) {
            convs.value = convs.value + Conv(id, svc, title, isGroup = group, starred = star, pinnedGroup = group, lastTime = System.currentTimeMillis())
        }
        save()
        return id
    }
    fun remove(id: String) = update(id) { null }

    fun liveFor(id: String): Live = live.getOrPut(id) { Live() }
    fun idForKey(key: String): String? = live.entries.firstOrNull { it.value.key == key }?.key
}
