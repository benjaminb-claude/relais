package be.nim.relais

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.load(this)
        Store.load(this)
        WebList.load(this)
        Notifier.createChannels(this)
        try { android.webkit.WebView.setWebContentsDebuggingEnabled(true) } catch (_: Exception) {}
    }
}
