package be.nim.relais

import android.content.Context
import android.graphics.BitmapFactory
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Une discussion telle que le client web officiel l'affiche. */
data class WebConv(val name: String, val snippet: String, val unread: Boolean, val href: String, val img: String)

/** Listes complètes des discussions, lues en coulisse dans les clients web (les plus récentes d'abord). */
object WebList {
    val lists = MutableStateFlow<Map<String, List<WebConv>>>(emptyMap())
    private var file: File? = null
    private val tried = HashSet<String>()

    fun photoKey(svc: Svc, name: String) = "web:" + svc.id + ":" + SyncService.norm(name)

    fun load(ctx: Context) {
        if (file != null) return
        val f = File(ctx.filesDir, "weblists.json"); file = f
        if (!f.exists()) return
        try {
            val o = JSONObject(f.readText())
            val m = HashMap<String, List<WebConv>>()
            o.keys().forEach { k ->
                val a = o.getJSONArray(k)
                m[k] = (0 until a.length()).map { i ->
                    val x = a.getJSONObject(i)
                    WebConv(x.optString("n"), x.optString("s"), x.optBoolean("u"), x.optString("h"), x.optString("i"))
                }
            }
            lists.value = m
        } catch (_: Exception) {}
    }

    fun set(ctx: Context, svc: Svc, list: List<WebConv>) {
        lists.value = lists.value + (svc.id to list)
        try {
            val o = JSONObject()
            lists.value.forEach { (k, v) ->
                val a = JSONArray()
                v.forEach { w -> a.put(JSONObject().put("n", w.name).put("s", w.snippet).put("u", w.unread).put("h", w.href).put("i", w.img)) }
                o.put(k, a)
            }
            file?.writeText(o.toString())
        } catch (_: Exception) {}
        // Photos des discussions : téléchargées une fois, en arrière-plan
        list.forEach { w ->
            val key = photoKey(svc, w.name)
            if (!w.img.startsWith("http") || Avatars.has(ctx, key) || !tried.add(key)) return@forEach
            Thread {
                try {
                    val c = URL(w.img).openConnection() as HttpURLConnection
                    c.connectTimeout = 10_000; c.readTimeout = 10_000
                    c.setRequestProperty("User-Agent", SyncService.DESKTOP_UA)
                    val bmp = c.inputStream.use { BitmapFactory.decodeStream(it) }
                    if (bmp != null) Avatars.saveBitmap(ctx, key, bmp)
                } catch (_: Exception) {}
            }.start()
        }
    }

    fun find(svc: Svc, title: String): WebConv? {
        val t = SyncService.norm(title)
        val l = lists.value[svc.id] ?: return null
        return l.firstOrNull { SyncService.norm(it.name) == t }
            ?: l.firstOrNull { val n = SyncService.norm(it.name); n.isNotEmpty() && (n.startsWith(t) || t.startsWith(n)) }
    }
}
