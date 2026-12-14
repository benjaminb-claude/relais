package be.nim.relais

import android.graphics.Bitmap
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient

/** Fait parler les clients web dans le journal : erreurs, page réellement chargée, texte affiché. */
object WebDiag {
    private val consoleCount = HashMap<String, Int>()

    const val PAGE_STATE_JS = "(function(){var b=document.body?document.body.innerText:'';return JSON.stringify({u:location.href,t:document.title,x:(b||'').replace(/\\s+/g,' ').trim().slice(0,160),n:document.querySelectorAll('*').length});})()"

    fun logState(tag: String, w: WebView, prefix: String) {
        try {
            w.evaluateJavascript(PAGE_STATE_JS) { raw ->
                try {
                    val s = org.json.JSONTokener(raw ?: "null").nextValue() as? String ?: return@evaluateJavascript Journal.log(tag, "$prefix : page illisible")
                    val o = org.json.JSONObject(s)
                    Journal.log(tag, "$prefix : ${o.optString("u")} · titre « ${o.optString("t")} » · ${o.optInt("n")} éléments · texte « ${o.optString("x")} »")
                } catch (e: Exception) { Journal.log(tag, "$prefix : ${e.message}") }
            }
        } catch (_: Exception) {}
    }

    fun console(tag: String, m: ConsoleMessage) {
        // Seules les vraies erreurs nous intéressent ; le bruit habituel des pages Meta/Discord est ignoré
        if (m.messageLevel() != ConsoleMessage.MessageLevel.ERROR) return
        val msg = m.message()
        if (NOISE.any { msg.contains(it) }) return
        val n = (consoleCount[tag] ?: 0) + 1
        consoleCount[tag] = n
        if (n > 40) return
        Journal.log(tag, "console ${m.messageLevel().name.lowercase()} : ${m.message().take(220)} (${m.sourceId().substringAfterLast('/').take(40)}:${m.lineNumber()})")
    }

    private val NOISE = listOf("Permissions-Policy", "Permissions policy", "Content Security Policy", "ErrorUtils", "PerformanceObserver")

    fun error(tag: String, req: WebResourceRequest, desc: String) {
        if (!req.isForMainFrame) return
        Journal.log(tag, "échec de chargement ${req.url} : $desc")
    }

    /** Client web de base avec diagnostic, pour les WebView en coulisse. */
    open class Client(private val tag: String) : WebViewClient() {
        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            Journal.log(tag, "chargement : $url")
        }
        override fun onPageFinished(view: WebView, url: String?) {
            view.postDelayed({ WebDiag.logState(tag, view, "page après 8 s") }, 8_000)
        }
        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            WebDiag.error(tag, request, "${error.errorCode} ${error.description}")
        }
        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            WebDiag.error(tag, request, "HTTP ${response.statusCode}")
        }
    }

    class Chrome(private val tag: String) : WebChromeClient() {
        override fun onConsoleMessage(m: ConsoleMessage): Boolean { WebDiag.console(tag, m); return true }
    }
}
