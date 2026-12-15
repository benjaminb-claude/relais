package be.nim.relais

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONTokener
import java.text.Normalizer

/**
 * Synchro lu / non lu en continu : les clients web officiels (Messenger, WhatsApp, Discord) tournent en
 * coulisse, avec tes sessions. Dès que leur liste bouge (et au moins chaque minute), Le Relais relit l'état
 * de tes discussions et retire les alertes de ce que tu as déjà lu ailleurs (PC, autre appareil…).
 */
class SyncService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val views = HashMap<Svc, WebView>()
    private val loadedAt = HashMap<Svc, Long>()
    private val paused = HashSet<Svc>()
    private val tick = object : Runnable {
        override fun run() {
            try { checkAll() } catch (e: Exception) { Journal.log("Synchro", "erreur : ${e.message}") }
            handler.postDelayed(this, PERIOD_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Prefs.load(this); Store.load(this)
        instance = this
        startFg()
        Journal.log("Synchro", "service démarré")
        webSvcs().forEach { create(it) }
        handler.postDelayed(tick, 25_000)
        // Première surveillance installée tôt, sans attendre la minute
        handler.postDelayed({ views.values.forEach { it.evaluateJavascript(OBSERVE_JS, null) } }, 12_000)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        views.values.forEach { try { it.destroy() } catch (_: Exception) {} }
        views.clear()
        if (instance === this) instance = null
        Journal.log("Synchro", "service arrêté")
        super.onDestroy()
    }

    private fun webSvcs() = Svc.entries.filter { it.webUrl != null }

    private fun startFg() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Le Relais actif", NotificationManager.IMPORTANCE_MIN).apply {
            description = "Synchro des lectures avec les clients web"
            setShowBadge(false)
        })
        val open = PendingIntent.getActivity(this, 7, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("Le Relais actif")
            .setContentText("Synchronise les lectures avec Messenger, WhatsApp et Discord")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(open)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(NID, n)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun create(svc: Svc) {
        if (svc in paused || views.containsKey(svc)) return
        try {
            // Contexte interchangeable : la même page peut être prêtée à l'écran (ouverture instantanée)
            val w = WebView(android.content.MutableContextWrapper(this))
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)
            w.settings.javaScriptEnabled = true
            w.settings.domStorageEnabled = true
            @Suppress("DEPRECATION")
            w.settings.databaseEnabled = true
            w.settings.userAgentString = DESKTOP_UA
            w.settings.useWideViewPort = true
            w.settings.loadWithOverviewMode = true
            w.webViewClient = WebDiag.Client(svc.label + " · coulisse")
            w.webChromeClient = WebDiag.Chrome(svc.label + " · coulisse")
            w.addJavascriptInterface(Bridge(svc), "RelaisSync")
            w.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY))
            w.layout(0, 0, 1280, 900)
            w.onResume()
            w.resumeTimers()
            w.loadUrl(svc.webUrl!!)
            views[svc] = w
            loadedAt[svc] = System.currentTimeMillis()
            Journal.log(svc.label, "client web chargé en coulisse")
            handler.postDelayed({ views[svc]?.evaluateJavascript(OBSERVE_JS, null) }, 15_000)
        } catch (e: Exception) {
            Journal.log(svc.label, "client web impossible à charger : ${e.message}")
        }
    }

    /** Appelé par la page dès que la liste des discussions bouge (message reçu, lu ailleurs…). */
    private inner class Bridge(val svc: Svc) {
        @android.webkit.JavascriptInterface
        fun changed() { handler.post { quickCheck(svc) } }
    }

    private val lastQuick = HashMap<Svc, Long>()
    private val pending = HashSet<Svc>()

    /** Relecture immédiate (au plus toutes les 2 s) : c'est ce qui rend la synchro « instantanée ». */
    private fun quickCheck(svc: Svc) {
        val w = views[svc] ?: return
        val wait = 2_000 - (System.currentTimeMillis() - (lastQuick[svc] ?: 0L))
        if (wait > 0) {
            if (pending.add(svc)) handler.postDelayed({ pending.remove(svc); quickCheck(svc) }, wait)
            return
        }
        lastQuick[svc] = System.currentTimeMillis()
        w.evaluateJavascript(script(svc)) { raw -> apply(svc, raw, quiet = true) }
    }

    private fun checkAll() {
        val now = System.currentTimeMillis()
        views.toMap().forEach { (svc, w) ->
            if (now - (loadedAt[svc] ?: now) > RELOAD_MS) {
                loadedAt[svc] = now
                w.reload()
                return@forEach
            }
            w.evaluateJavascript(OBSERVE_JS, null)
            w.evaluateJavascript(script(svc)) { raw -> apply(svc, raw) }
        }
    }

    private val lastRaw = HashMap<Svc, String>()

    private fun apply(svc: Svc, raw: String?, quiet: Boolean = false) {
        val s = try { JSONTokener(raw ?: "null").nextValue() as? String } catch (_: Exception) { null }
        // Relecture déclenchée par la page : on ne traite (et ne note au journal) que ce qui a changé
        if (quiet && (s == null || s == lastRaw[svc])) return
        if (s != null) lastRaw[svc] = s
        if (s == null) { Journal.log(svc.label, "lecture impossible (page pas prête ?)"); return }
        val arr = try { JSONArray(s) } catch (_: Exception) { JSONArray() }
        if (arr.length() == 0) {
            Journal.log(svc.label, "aucune discussion trouvée")
            views[svc]?.let { w ->
                WebDiag.logState(svc.label + " · coulisse", w, "état de la page")
                w.evaluateJavascript(LOGIN_JS) { r ->
                    val login = r?.contains("true") == true
                    setStatus(svc, if (login) "login" else "?")
                }
            }
            return
        }
        setStatus(svc, "ok")
        val full = ArrayList<WebConv>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val n = o.optString("n").trim()
            if (n.isEmpty() || full.any { it.name == n }) continue
            full += WebConv(n, o.optString("s").trim(), o.optBoolean("u"), o.optString("h"), o.optString("i"))
        }
        WebList.set(this, svc, full)
        val state = HashMap<String, Boolean>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val n = norm(o.optString("n"))
            if (n.isNotEmpty()) state[n] = (state[n] ?: false) || o.optBoolean("u")
        }
        val unreadThere = state.values.count { it }
        var cleared = 0
        val seenNames = state.entries.take(8).joinToString(", ") { (k, v) -> k + if (v) " (non lu)" else "" }
        Store.convs.value.filter { it.svc == svc && it.unread > 0 }.forEach { c ->
            val t = norm(c.title)
            val match = state[t] ?: state.entries.firstOrNull { (k, _) -> k.isNotEmpty() && (k.startsWith(t) || t.startsWith(k)) }?.value
            if (match == null) Journal.log(svc.label, "« ${c.title} » non lu ici, introuvable côté web parmi : $seenNames")
            else if (match) Journal.log(svc.label, "« ${c.title} » encore non lu côté web")
            if (match == false) {
                RelaisListener.readElsewhere(this, c.id)
                cleared++
                Journal.log(svc.label, "« ${c.title} » lu ailleurs : alerte retirée")
            }
        }
        Journal.log(svc.label, "${state.size} discussions vues, $unreadThere non lues" + (if (cleared > 0) ", $cleared alerte(s) retirée(s)" else "") + " · $seenNames")
    }

    /** Prête le client déjà chargé et connecté à l'écran de discussion : pas de rechargement, ouverture rapide. */
    fun borrow(svc: Svc, ctx: Context): WebView? {
        val w = views.remove(svc) ?: return null
        paused += svc
        (w.context as? android.content.MutableContextWrapper)?.baseContext = ctx
        Journal.log(svc.label, "client de coulisse prêté à l'écran")
        return w
    }

    /** Récupère le client prêté : on défait la mise en page « discussion » et il reprend sa veille. */
    fun giveBack(svc: Svc, w: WebView) {
        handler.post {
            (w.parent as? android.view.ViewGroup)?.removeView(w)
            (w.context as? android.content.MutableContextWrapper)?.baseContext = this
            w.settings.textZoom = 100
            w.webViewClient = WebDiag.Client(svc.label + " · coulisse")
            w.webChromeClient = WebDiag.Chrome(svc.label + " · coulisse")
            w.evaluateJavascript(be.nim.relais.ui.ChatMode.RESET, null)
            // Deuxième passage au cas où un dernier réglage de l'écran serait arrivé juste après
            handler.postDelayed({ w.evaluateJavascript(be.nim.relais.ui.ChatMode.RESET, null) }, 1_500)
            w.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY))
            w.layout(0, 0, 1280, 900)
            w.onResume(); w.resumeTimers()
            paused -= svc
            if (views.containsKey(svc)) { try { w.destroy() } catch (_: Exception) {}; return@post }
            views[svc] = w
            loadedAt[svc] = System.currentTimeMillis()
            Journal.log(svc.label, "client rendu à la coulisse")
        }
    }

    fun pause(svc: Svc) {
        paused += svc
        views.remove(svc)?.let { try { it.destroy() } catch (_: Exception) {} }
    }

    fun resume(svc: Svc) {
        paused -= svc
        handler.postDelayed({ create(svc) }, 3_000)
    }

    companion object {
        private const val CH = "relais_sync"
        private const val NID = 4242
        private const val PERIOD_MS = 60_000L
        private const val RELOAD_MS = 30 * 60_000L
        const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        @Volatile var instance: SyncService? = null

        /** État de connexion de chaque client web : "ok", "login" (à connecter) ou "?" (vérification). */
        val status = kotlinx.coroutines.flow.MutableStateFlow<Map<String, String>>(emptyMap())
        fun setStatus(svc: Svc, v: String) { status.value = status.value + (svc.id to v) }

        /** Surveille la page : prévient Le Relais dès que quelque chose change (au plus toutes les 1,5 s). */
        private const val OBSERVE_JS = "(function(){if(window.__relaisObs||!document.body)return;var t=null;new MutationObserver(function(){if(t)return;t=setTimeout(function(){t=null;try{RelaisSync.changed();}catch(e){}},1500);}).observe(document.body,{subtree:true,childList:true,characterData:true,attributes:true,attributeFilter:['aria-label']});window.__relaisObs=1;})()"

        private const val LOGIN_JS = "(function(){var u=location.href.toLowerCase();var t=(document.body?document.body.innerText:'').toLowerCase();return u.indexOf('login')>=0||t.indexOf('code qr')>=0||t.indexOf('scannez')>=0||t.indexOf('mot de passe')>=0||t.indexOf('password')>=0||t.indexOf('se connecter')>=0;})()"

        fun start(ctx: Context) {
            if (!Prefs.webSync.value || instance != null) return
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, SyncService::class.java))
            } catch (e: Exception) {
                Journal.log("Synchro", "démarrage refusé par Android : ${e.message}")
            }
        }

        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, SyncService::class.java)) }

        fun norm(s: String): String = Normalizer.normalize(s.lowercase().trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").replace(Regex("\\s+"), " ")

        private const val UNREAD_SEL = "[aria-label*=\"non lu\"],[aria-label*=\"Non lu\"],[aria-label*=\"unread\"],[aria-label*=\"Unread\"]"

        private const val IMG = "var im=r.querySelector('img');var src=im?(im.currentSrc||im.src):'';if(!src){var si=r.querySelector('image');if(si)src=si.getAttribute('xlink:href')||si.getAttribute('href')||'';}"

        fun script(svc: Svc): String = when (svc) {
            Svc.WHATSAPP -> """(function(){var out=[];var rows=document.querySelectorAll('#pane-side [role="listitem"],#pane-side [role="row"]');for(var i=0;i<rows.length;i++){var r=rows[i];var ts=r.querySelectorAll('span[title]');if(!ts.length)continue;var name=ts[0].getAttribute('title');var sn=ts.length>1?ts[ts.length-1].getAttribute('title'):'';if(sn==name)sn='';$IMG out.push({n:name,s:sn,u:!!r.querySelector('$UNREAD_SEL'),h:'',i:src});}return JSON.stringify(out);})()"""
            Svc.MESSENGER -> """(function(){var out=[];var seen={};var as=document.querySelectorAll('a[href*="/t/"]');for(var i=0;i<as.length;i++){var r=as[i];var sp=[].slice.call(r.querySelectorAll('span[dir="auto"]')).filter(function(s){return !s.querySelector('span[dir="auto"]')&&s.innerText&&s.innerText.trim().length>0;});if(!sp.length)continue;var name=sp[0].innerText.trim();if(seen[name])continue;seen[name]=1;var u=!!r.querySelector('$UNREAD_SEL');if(!u){for(var j=1;j<sp.length;j++){var w=parseInt(getComputedStyle(sp[j]).fontWeight)||400;if(w>=600){u=true;break;}}}var sn=sp.length>1?sp[1].innerText.trim():'';$IMG out.push({n:name,s:sn,u:u,h:r.href,i:src});}return JSON.stringify(out);})()"""
            Svc.DISCORD -> """(function(){var out=[];var as=document.querySelectorAll('a[href^="/channels/@me/"]');for(var i=0;i<as.length;i++){var r=as[i];var label=(r.getAttribute('aria-label')||'');var lines=(r.innerText||'').split('\n');var name=(lines[0]||'').trim();if(!name)name=label.split(',')[0].trim();if(!name)continue;var l=label.toLowerCase();$IMG out.push({n:name,s:(lines[1]||'').trim(),u:(l.indexOf('non lu')>=0||l.indexOf('unread')>=0||l.indexOf('mention')>=0),h:r.href,i:src});}return JSON.stringify(out);})()"""
            else -> "JSON.stringify([])"
        }
    }
}
