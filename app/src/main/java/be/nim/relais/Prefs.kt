package be.nim.relais

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow

/** Réglages du Relais. */
object Prefs {
    private lateinit var sp: SharedPreferences

    /** "auto", "light" ou "dark" */
    val theme = MutableStateFlow("dark")
    /** Le Relais retire la notif de l'appli d'origine et affiche la sienne. */
    val replace = MutableStateFlow(true)
    /** En mode « Remplacer » : suivre les lectures faites ailleurs (mise en sommeil des notifs d'origine). */
    val syncReads = MutableStateFlow(true)
    /** Synchro en continu par les clients web (Messenger, WhatsApp, Discord). */
    val webSync = MutableStateFlow(true)
    /** Ouvrir les liens dans Firefox (si installé). */
    val firefox = MutableStateFlow(true)
    /** Niveau de notification par service : "all", "fav" ou "none". */
    val levels = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Agenda choisi pour « Ajouter à l'agenda » (-1 = le premier disponible). */
    val calendarId = MutableStateFlow(-1L)

    fun load(ctx: Context) {
        if (::sp.isInitialized) return
        sp = ctx.applicationContext.getSharedPreferences("relais", Context.MODE_PRIVATE)
        theme.value = sp.getString("theme", "dark") ?: "dark"
        replace.value = sp.getBoolean("replace", true)
        firefox.value = sp.getBoolean("firefox", true)
        syncReads.value = sp.getBoolean("syncReads", true)
        webSync.value = sp.getBoolean("webSync", true)
        levels.value = Svc.entries.associate { it.id to (sp.getString("level_" + it.id, "all") ?: "all") }
        calendarId.value = sp.getLong("calendar", -1L)
    }

    fun setTheme(v: String) { theme.value = v; sp.edit().putString("theme", v).apply() }
    fun setReplace(v: Boolean) { replace.value = v; sp.edit().putBoolean("replace", v).apply() }
    fun setSyncReads(v: Boolean) { syncReads.value = v; sp.edit().putBoolean("syncReads", v).apply() }
    fun setWebSync(v: Boolean) { webSync.value = v; sp.edit().putBoolean("webSync", v).apply() }
    fun setFirefox(v: Boolean) { firefox.value = v; sp.edit().putBoolean("firefox", v).apply() }
    fun setCalendar(id: Long) { calendarId.value = id; sp.edit().putLong("calendar", id).apply() }
    fun level(s: Svc): String = levels.value[s.id] ?: "all"
    fun setLevel(s: Svc, v: String) {
        levels.value = levels.value + (s.id to v)
        sp.edit().putString("level_" + s.id, v).apply()
    }
}
