package be.nim.relais

import androidx.compose.ui.graphics.Color

/** Les messageries rassemblées dans Le Relais, avec leur couleur (validée sur la planche). */
enum class Svc(
    val id: String,
    val label: String,
    val color: Long,
    val packages: List<String>,
    val channel: String? = null,
    val webUrl: String? = null,
    val webHosts: List<String> = emptyList(),
    /** Écran d'Aegis dont l'icône représente ce service (Vox, Arca). */
    val component: String? = null,
) {
    MESSENGER("messenger", "Messenger", 0xFF5B8CFF, listOf("com.facebook.orca", "com.facebook.mlite"),
        webUrl = "https://www.facebook.com/messages/", webHosts = listOf("messenger.com", "facebook.com", "fbcdn.net", "fbsbx.com")),
    WHATSAPP("whatsapp", "WhatsApp", 0xFF3DBE73, listOf("com.whatsapp", "com.whatsapp.w4b"),
        webUrl = "https://web.whatsapp.com/", webHosts = listOf("whatsapp.com", "whatsapp.net")),
    DISCORD("discord", "Discord", 0xFF9A9EFF, listOf("com.discord"),
        webUrl = "https://discord.com/app", webHosts = listOf("discord.com", "discordapp.com", "discordapp.net", "discord.gg")),
    VOX("vox", "Vox", 0xFFE3B341, listOf("be.nim.bloqueur"), channel = "sms", component = "be.nim.bloqueur.ui.MessagesActivity"),
    ARCA("arca", "Arca", 0xFFE0485F, listOf("be.nim.bloqueur"), channel = "arca", component = "be.nim.bloqueur.ui.arca.ArcaActivity");

    val c: Color get() = Color(color)

    /** Discussions ouvertes directement dans le vrai client web (historique, envois, « vu », réactions…). */
    val nativeWeb: Boolean get() = this == MESSENGER || this == WHATSAPP

    /** Pictogramme simplifié (chemin SVG 24×24, au trait), dans la DA du volet. */
    val glyph: String get() = when (this) {
        MESSENGER -> "M12 3c5 0 9 3.6 9 8s-4 8-9 8c-1 0-2-.1-3-.4L4 20l1.3-3.9C3.8 14.8 3 13 3 11c0-4.4 4-8 9-8z"
        WHATSAPP -> "M12 3a9 9 0 0 1 0 18c-1.6 0-3.1-.4-4.4-1.1L3 21l1.2-4.4A9 9 0 0 1 12 3zM9.2 8.2c.3-.4.8-.4 1 0l.8 1.4c.2.3.1.7-.1.9l-.5.5c.5 1 1.3 1.8 2.3 2.3l.5-.5c.2-.2.6-.3.9-.1l1.4.8c.4.2.4.7 0 1l-.6.6c-.6.6-1.6.7-2.4.3a8 8 0 0 1-3.8-3.8c-.4-.8-.3-1.8.3-2.4z"
        DISCORD -> "M6 8h12a4 4 0 0 1 4 4v2a3 3 0 0 1-5.3 1.9L15 14H9l-1.7 1.9A3 3 0 0 1 2 14v-2a4 4 0 0 1 4-4zM7 11v3M5.5 12.5h3M15.5 12h.01M17.5 13.5h.01"
        VOX -> "M5 4h14a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H10l-5 4v-4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM7 9h10M7 12.5h6"
        ARCA -> "M4 6h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1zM3.5 7l8.5 6 8.5-6"
    }

    companion object {
        fun byId(id: String?): Svc? = entries.firstOrNull { it.id == id }

        fun from(pkg: String, channel: String?): Svc? = entries.firstOrNull { s ->
            pkg in s.packages && (s.channel == null || s.channel == channel)
        }
    }
}
