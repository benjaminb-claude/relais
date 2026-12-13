package be.nim.relais

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.io.FileOutputStream

/** Photos de profil récupérées dans les notifications, gardées sur le téléphone. */
object Avatars {
    /** Change à chaque nouvelle photo, pour rafraîchir l'affichage. */
    val version = MutableStateFlow(0)
    private val cache = HashMap<String, ImageBitmap>()
    private val missing = HashSet<String>()

    private fun file(ctx: Context, key: String): File {
        val dir = File(ctx.filesDir, "avatars")
        if (!dir.exists()) dir.mkdirs()
        val name = key.hashCode().toUInt().toString(16) + "_" + key.length
        return File(dir, "$name.png")
    }

    fun save(ctx: Context, key: String, d: Drawable?) {
        if (d == null) return
        try {
            val w = d.intrinsicWidth.takeIf { it > 0 } ?: 128
            val h = d.intrinsicHeight.takeIf { it > 0 } ?: 128
            if (w < 24 || h < 24) return
            val bmp = d.toBitmap(160, 160, Bitmap.Config.ARGB_8888)
            FileOutputStream(file(ctx, key)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            synchronized(cache) { cache.remove(key); missing.remove(key) }
            version.value = version.value + 1
        } catch (_: Exception) {
        }
    }

    fun has(ctx: Context, key: String) = file(ctx, key).exists()

    fun saveBitmap(ctx: Context, key: String, bmp: Bitmap) {
        try {
            val sq = Bitmap.createScaledBitmap(bmp, 160, 160, true)
            FileOutputStream(file(ctx, key)).use { sq.compress(Bitmap.CompressFormat.PNG, 100, it) }
            synchronized(cache) { cache.remove(key); missing.remove(key) }
            version.value = version.value + 1
        } catch (_: Exception) {
        }
    }

    fun get(ctx: Context, key: String?): ImageBitmap? {
        if (key == null) return null
        synchronized(cache) {
            cache[key]?.let { return it }
            if (key in missing) return null
        }
        val f = file(ctx, key)
        val img = if (f.exists()) try { BitmapFactory.decodeFile(f.path)?.asImageBitmap() } catch (_: Exception) { null } else null
        synchronized(cache) { if (img != null) cache[key] = img else missing += key }
        return img
    }
}
