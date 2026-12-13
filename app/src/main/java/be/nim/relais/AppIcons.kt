package be.nim.relais

import android.content.ComponentName
import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

/** Icônes des applis réellement installées (Messenger, WhatsApp, Discord, Vox et Arca d'Aegis). */
object AppIcons {
    private val cache = HashMap<Svc, ImageBitmap?>()

    fun get(ctx: Context, s: Svc): ImageBitmap? = synchronized(cache) {
        cache.getOrPut(s) {
            try {
                val pm = ctx.packageManager
                val d = s.component?.let { pm.getActivityIcon(ComponentName(s.packages.first(), it)) }
                    ?: s.packages.firstNotNullOfOrNull { p -> try { pm.getApplicationIcon(p) } catch (_: Exception) { null } }
                d?.toBitmap(96, 96)?.asImageBitmap()
            } catch (_: Exception) { null }
        }
    }
}
