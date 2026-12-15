package be.nim.relais.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import be.nim.relais.MainActivity
import be.nim.relais.Prefs
import be.nim.relais.Svc

/** Le Relais se présente comme Chrome sur PC : les clients web officiels refusent sinon les téléphones. */
private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

/** Liens externes : Firefox si installé (et choisi), sinon le navigateur par défaut. */
fun openLink(ctx: Context, url: String) {
    val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (Prefs.firefox.value) {
        val ff = Intent(i).setPackage("org.mozilla.firefox")
        try { ctx.startActivity(ff); return } catch (_: Exception) {}
    }
    try { ctx.startActivity(i) } catch (_: Exception) {}
}

private fun hostOk(svc: Svc, url: Uri): Boolean {
    val h = url.host ?: return true
    return svc.webHosts.any { h == it || h.endsWith(".$it") }
}

/** Retouches d'affichage pour que les clients web soient lisibles sur un écran de téléphone. */
private fun fitCss(svc: Svc): String = when (svc) {
    else -> ""
}

/** État partagé entre le WebView et les fenêtres Android (fichiers, appareil photo, micro). */
private class WebHolder {
    var fileCb: ValueCallback<Array<Uri>>? = null
    var params: WebChromeClient.FileChooserParams? = null
    var photo: Uri? = null
    var photoFile: java.io.File? = null
    var permReq: PermissionRequest? = null
}

private fun granted(ctx: Context, perm: String) =
    androidx.core.content.ContextCompat.checkSelfPermission(ctx, perm) == android.content.pm.PackageManager.PERMISSION_GRANTED

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebScreen(act: MainActivity, svc: Svc, startUrl: String? = null, chat: String? = null, convId: String? = null) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    // Discussion : on emprunte le client déjà chargé en coulisse (aucun rechargement)
    val borrowed = remember(svc) { if (chat != null) be.nim.relais.SyncService.instance?.borrow(svc, act) else null }
    val sp = remember { ctx.getSharedPreferences("relais", Context.MODE_PRIVATE) }
    var loading by remember { mutableStateOf(borrowed == null) }
    /** Mode discussion : "ouverture" tant que la bonne discussion n'est pas affichée, puis "ok" (ou "liste" si introuvable). */
    var chatState by remember { mutableStateOf(if (chat != null) "ouverture" else "") }
    val h = remember { WebHolder() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        var res = WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data)
        val f = h.photoFile
        if (res == null && r.resultCode == Activity.RESULT_OK && f != null && f.exists() && f.length() > 0) res = arrayOf(h.photo!!)
        h.fileCb?.onReceiveValue(res)
        h.fileCb = null; h.params = null
    }
    // Choix de fichiers, avec « Prendre une photo » quand l'appareil photo est autorisé
    val launchChooser: () -> Unit = launch@{
        val params = h.params ?: return@launch
        val base = try { params.createIntent() } catch (_: Exception) { Intent(Intent.ACTION_GET_CONTENT).setType("*/*") }
        base.addCategory(Intent.CATEGORY_OPENABLE)
        if (params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) base.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        val extra = ArrayList<Intent>()
        h.photo = null; h.photoFile = null
        if (granted(ctx, android.Manifest.permission.CAMERA)) {
            try {
                val dir = java.io.File(ctx.cacheDir, "photos").apply { mkdirs() }
                val f = java.io.File(dir, "photo_${System.currentTimeMillis()}.jpg")
                val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "be.nim.relais.files", f)
                h.photo = uri; h.photoFile = f
                extra += Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).putExtra(android.provider.MediaStore.EXTRA_OUTPUT, uri)
                    .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
        }
        val chooser = Intent.createChooser(base, "Joindre")
        if (extra.isNotEmpty()) chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, extra.toTypedArray())
        try { picker.launch(chooser) } catch (_: Exception) { h.fileCb?.onReceiveValue(null); h.fileCb = null }
    }
    val camAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { launchChooser() }
    // Micro et caméra demandés par le client web (messages vocaux, appels vidéo…)
    val mediaAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val req = h.permReq ?: return@rememberLauncherForActivityResult
        h.permReq = null
        val ok = req.resources.filter {
            (it == PermissionRequest.RESOURCE_AUDIO_CAPTURE && granted(ctx, android.Manifest.permission.RECORD_AUDIO)) ||
                (it == PermissionRequest.RESOURCE_VIDEO_CAPTURE && granted(ctx, android.Manifest.permission.CAMERA))
        }
        if (ok.isEmpty()) req.deny() else req.grant(ok.toTypedArray())
    }
    val web = remember(svc) {
        (borrowed ?: WebView(act)).apply {
            // Sans ça, la page n'a pas de hauteur dans Compose et les applis web (100vh) s'affichent vides
            layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            @Suppress("DEPRECATION")
            settings.databaseEnabled = true
            settings.userAgentString = DESKTOP_UA
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            // Discussion : page fixe (pas de zoom ni de glissement) ; client complet : zoom libre
            settings.setSupportZoom(chat == null)
            settings.builtInZoomControls = chat == null
            settings.displayZoomControls = false
            settings.mediaPlaybackRequiresUserGesture = false
            setBackgroundColor(android.graphics.Color.rgb(17, 17, 17))
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val u = request.url
                    if (u.scheme == "http" || u.scheme == "https") {
                        if (hostOk(svc, u)) return false
                        openLink(ctx, u.toString()); return true
                    }
                    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
                    return true
                }
                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    loading = true
                    be.nim.relais.Journal.log(svc.label + " · écran", "chargement : $url")
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                    be.nim.relais.WebDiag.error(svc.label + " · écran", request, "${error.errorCode} ${error.description}")
                }
                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: android.webkit.WebResourceResponse) {
                    be.nim.relais.WebDiag.error(svc.label + " · écran", request, "HTTP ${response.statusCode}")
                }
                override fun onPageFinished(view: WebView, url: String?) {
                    loading = false
                    view.postDelayed({ be.nim.relais.WebDiag.logState(svc.label + " · écran", view, "page après 8 s") }, 8_000)
                    val css = fitCss(svc)
                    if (css.isNotEmpty()) view.evaluateJavascript(
                        "(function(){var s=document.getElementById('relais-css');if(!s){s=document.createElement('style');s.id='relais-css';document.head.appendChild(s);}s.textContent=" +
                            org.json.JSONObject.quote(css) + ";})()", null
                    )
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
                    be.nim.relais.WebDiag.console(svc.label + " · écran", m); return true
                }
                override fun onShowFileChooser(view: WebView, cb: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                    h.fileCb?.onReceiveValue(null)
                    h.fileCb = cb; h.params = params
                    if (granted(ctx, android.Manifest.permission.CAMERA)) launchChooser()
                    else camAsk.launch(android.Manifest.permission.CAMERA)
                    return true
                }
                override fun onPermissionRequest(request: PermissionRequest) {
                    val wanted = request.resources.mapNotNull {
                        when (it) {
                            PermissionRequest.RESOURCE_AUDIO_CAPTURE -> android.Manifest.permission.RECORD_AUDIO
                            PermissionRequest.RESOURCE_VIDEO_CAPTURE -> android.Manifest.permission.CAMERA
                            else -> null
                        }
                    }
                    if (wanted.isEmpty()) { request.deny(); return }
                    if (wanted.all { granted(ctx, it) }) {
                        request.grant(request.resources.filter { it == PermissionRequest.RESOURCE_AUDIO_CAPTURE || it == PermissionRequest.RESOURCE_VIDEO_CAPTURE }.toTypedArray())
                    } else {
                        h.permReq?.deny()
                        h.permReq = request
                        mediaAsk.launch(wanted.toTypedArray())
                    }
                }
            }
            if (borrowed == null) loadUrl(startUrl?.takeIf { it.startsWith("https://") } ?: svc.webUrl ?: "about:blank")
        }
    }
    // Mode discussion : ouvre la bonne conversation, cache la liste et adapte la page au téléphone
    if (chat != null) DisposableEffect(web) {
        // Repère « /t/<numéro> » : vaut aussi pour les discussions chiffrées (/messages/e2ee/t/…)
        val path = startUrl?.let { android.net.Uri.parse(it).path?.trimEnd('/') }?.let { pth -> pth.indexOf("/t/").takeIf { it >= 0 }?.let { pth.substring(it) } }
        val js = ChatMode.script(svc, chat, path, sp.getInt("chatW_" + svc.id, ChatMode.WIDTH))
        var tries = 0
        var alive = true
        val loop = object : Runnable {
            override fun run() {
                if (!alive) return
                web.evaluateJavascript(js) { r ->
                    if (!alive) return@evaluateJavascript
                    val st = try { org.json.JSONTokener(r ?: "null").nextValue() as? String } catch (_: Exception) { null } ?: ""
                    tries++
                    if (st.startsWith("plein:")) be.nim.relais.Journal.log(svc.label + " · discussion", "mise en page annulée (sinon page vide) : " + st.removePrefix("plein:"))
                    if (st.startsWith("ok:")) {
                        val parts = st.split(":", limit = 3)
                        // Page mise en page plus large que l'écran : on grossit le texte d'autant pour qu'il reste lisible
                        parts.getOrNull(1)?.toIntOrNull()?.let { w ->
                            if (sp.getInt("chatW_" + svc.id, 0) != w) sp.edit().putInt("chatW_" + svc.id, w).apply()
                            val z = (100 * w / 520).coerceIn(100, 230)
                            if (web.settings.textZoom != z) web.settings.textZoom = z
                        }
                        parts.getOrNull(2)?.let { be.nim.relais.Journal.log(svc.label + " · discussion", "mise en page : $it") }
                    }
                    val next = when {
                        st.startsWith("ok") -> "ok"
                        st.startsWith("plein") -> "plein"
                        st == "absent" && tries > 25 -> "liste"
                        else -> chatState.takeIf { it == "ok" || it == "plein" } ?: "ouverture"
                    }
                    if (next != chatState) {
                        chatState = next
                        be.nim.relais.Journal.log(svc.label + " · discussion", "« $chat » : " + when (next) {
                            "ok" -> "ouverte"; "plein" -> "affichée en page complète"; "liste" -> "introuvable dans la liste, liste affichée"; else -> "ouverture…"
                        })
                    }
                }
                if (alive && chatState != "plein") web.postDelayed(this, if (chatState == "ok") 1_500 else 700)
            }
        }
        web.postDelayed(loop, 600)
        // La discussion est lue dans le vrai client : l'alerte du Relais et la notif d'origine disparaissent
        convId?.let { be.nim.relais.RelaisListener.readElsewhere(ctx, it) }
        be.nim.relais.RelaisListener.openChat = svc to chat
        onDispose {
            alive = false
            web.removeCallbacks(loop)
            if (be.nim.relais.RelaisListener.openChat == svc to chat) be.nim.relais.RelaisListener.openChat = null
        }
    }
    DisposableEffect(web) {
        // Un seul client web à la fois par messagerie (WhatsApp Web refuse deux fenêtres ouvertes)
        if (borrowed == null) be.nim.relais.SyncService.instance?.pause(svc)
        onDispose {
            CookieManager.getInstance().flush()
            val sync = be.nim.relais.SyncService.instance
            if (borrowed != null && sync != null) sync.giveBack(svc, web)
            else {
                sync?.resume(svc)
                web.stopLoading(); web.destroy()
            }
        }
    }
    androidx.activity.compose.BackHandler { if (web.canGoBack()) web.goBack() else act.back() }

    Box(Modifier.fillMaxSize().ambient(p)) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(
                Modifier.statusBarsPadding().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 6.dp).fillMaxWidth()
                    .glass(p, RoundedCornerShape(22.dp)).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconBtn(Ic.back, "Retour", 36.dp) { act.back() }
                if (chat != null) {
                    Avatar(chat, svc, 36.dp, photo = convId, fallback = be.nim.relais.WebList.photoKey(svc, chat))
                    Column(Modifier.weight(1f)) {
                        Text(chat, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = p.txt, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text(svc.label + " · " + when {
                            loading || chatState == "ouverture" -> "ouverture…"
                            chatState == "liste" -> "choisis la discussion"
                            else -> "synchronisé"
                        }, fontSize = 11.sp, color = p.muted)
                    }
                } else {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(svc.c))
                    Column(Modifier.weight(1f)) {
                        Text(svc.label, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = p.txt)
                        Text(if (loading) "Chargement…" else "Client web officiel", fontSize = 11.sp, color = p.muted)
                    }
                }
                IconBtn(Ic.reload, "Recharger", 36.dp) { web.reload() }
                IconBtn(Ic.close, "Fermer", 36.dp) { act.home() }
            }
            Box(
                Modifier.weight(1f).fillMaxWidth().navigationBarsPadding()
            ) {
                AndroidView({ web }, Modifier.fillMaxSize())
            }
        }
    }
}
