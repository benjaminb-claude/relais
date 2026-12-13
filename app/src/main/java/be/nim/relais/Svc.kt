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

    companion object {
        fun byId(id: String?): Svc? = entries.firstOrNull { it.id == id }

        fun from(pkg: String, channel: String?): Svc? = entries.firstOrNull { s ->
            pkg in s.packages && (s.channel == null || s.channel == channel)
        }
    }
}
