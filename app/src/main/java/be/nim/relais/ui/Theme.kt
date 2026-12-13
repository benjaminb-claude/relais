package be.nim.relais.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import be.nim.relais.Prefs
import be.nim.relais.R
import be.nim.relais.Svc

/** Palette Onyx & Or (sombre) / Marbre (clair), la même que Vox et Arca. */
data class Pal(
    val page: Color, val bg: Color, val card: Color, val card2: Color, val cardLow: Color, val chip: Color,
    val line: Color, val txt: Color, val txt2: Color, val muted: Color, val dim: Color,
    val gold: Color, val goldFill: Color, val goldLine: Color, val tint: Color, val bubbleMe: Color, val overlay: Color,
    val glassA: Color, val glassB: Color, val shadow: Color, val hi: Color, val amb1: Color, val amb2: Color,
)

val DarkPal = Pal(
    page = Color(0xFF0B090A), bg = Color(0xFF120E10), card = Color(0xFF1C1619), card2 = Color(0xFF241D20), cardLow = Color(0xFF171214),
    chip = Color(0x0DFFFFFF), line = Color(0xFF2E2520), txt = Color(0xFFF3EAD8), txt2 = Color(0xFFE6DCCB), muted = Color(0xFFA8998A), dim = Color(0xFF9C8F80),
    gold = Color(0xFFD4A537), goldFill = Color(0xFFD4A537), goldLine = Color(0x52D4A537), tint = Color(0x24D4A537), bubbleMe = Color(0xFF3A2A12), overlay = Color(0x8C080607),
    glassA = Color(0x8C3A2E25), glassB = Color(0xA8161113), shadow = Color(0x8C000000), hi = Color(0x1AFFF0D2), amb1 = Color(0xFF3B2A1A), amb2 = Color(0xFF2A1620),
)

val LightPal = Pal(
    page = Color(0xFFE9E4DA), bg = Color(0xFFF4F1EA), card = Color(0xFFFFFFFF), card2 = Color(0xFFF1ECE2), cardLow = Color(0xFFFAF8F3),
    chip = Color(0xB3FFFFFF), line = Color(0xFFE2DBCD), txt = Color(0xFF1C1A17), txt2 = Color(0xFF3A342C), muted = Color(0xFF6B6356), dim = Color(0xFF6E665A),
    gold = Color(0xFF8C6517), goldFill = Color(0xFFC9962E), goldLine = Color(0x66A0731E), tint = Color(0x29C9962E), bubbleMe = Color(0xFFF3E4C2), overlay = Color(0x473C3223),
    glassA = Color(0xCCFFFFFF), glassB = Color(0xC7F4EEE2), shadow = Color(0x2E5A461E), hi = Color(0xE6FFFFFF), amb1 = Color(0x38C9962E), amb2 = Color(0x24C8788C),
)

private fun lerpPal(a: Pal, b: Pal, f: Float): Pal {
    if (f <= 0f) return a
    if (f >= 1f) return b
    fun l(x: Color, y: Color) = lerp(x, y, f)
    return Pal(
        l(a.page, b.page), l(a.bg, b.bg), l(a.card, b.card), l(a.card2, b.card2), l(a.cardLow, b.cardLow), l(a.chip, b.chip),
        l(a.line, b.line), l(a.txt, b.txt), l(a.txt2, b.txt2), l(a.muted, b.muted), l(a.dim, b.dim),
        l(a.gold, b.gold), l(a.goldFill, b.goldFill), l(a.goldLine, b.goldLine), l(a.tint, b.tint), l(a.bubbleMe, b.bubbleMe), l(a.overlay, b.overlay),
        l(a.glassA, b.glassA), l(a.glassB, b.glassB), l(a.shadow, b.shadow), l(a.hi, b.hi), l(a.amb1, b.amb1), l(a.amb2, b.amb2),
    )
}

val LocalPal = staticCompositionLocalOf { DarkPal }
val LocalDark = staticCompositionLocalOf { true }
val ThemeEasing = CubicBezierEasing(.6f, 0f, .2f, 1f)

val Cinzel = FontFamily(
    Font(R.font.cinzel_semibold, FontWeight.SemiBold),
    Font(R.font.cinzel_bold, FontWeight.Bold),
)

@Composable
fun RelaisTheme(content: @Composable () -> Unit) {
    val mode by Prefs.theme.collectAsState()
    val sys = isSystemInDarkTheme()
    val dark = when (mode) { "light" -> false; "dark" -> true; else -> sys }
    val f by animateFloatAsState(if (dark) 1f else 0f, tween(550, easing = ThemeEasing), label = "theme")
    val pal = lerpPal(LightPal, DarkPal, f)
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        (view.context as? android.app.Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val scheme = if (dark) darkColorScheme(primary = pal.gold, background = pal.bg, surface = pal.bg, onSurface = pal.txt)
    else lightColorScheme(primary = pal.gold, background = pal.bg, surface = pal.bg, onSurface = pal.txt)
    CompositionLocalProvider(LocalPal provides pal, LocalDark provides dark) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Verre fumé : dégradé translucide, liseré doré, reflet en haut (comme le volet d'Arca). */
fun Modifier.glass(p: Pal, shape: Shape, elevation: Dp = 14.dp): Modifier = this
    .shadow(elevation, shape, ambientColor = p.shadow, spotColor = p.shadow)
    .clip(shape)
    .background(Brush.linearGradient(listOf(p.glassA, p.glassB)))
    .drawBehind { drawLine(p.hi, Offset(size.width * .08f, 1f), Offset(size.width * .92f, 1f), strokeWidth = 2f) }
    .border(1.dp, p.goldLine, shape)

/** Fond ambré et prune qui transparaît derrière le verre. */
fun Modifier.ambient(p: Pal): Modifier = this.drawBehind {
    drawRect(p.bg)
    drawCircle(Brush.radialGradient(listOf(p.amb1, Color.Transparent), Offset(size.width * .15f, size.height * .18f), size.width * .95f), size.width * .95f, Offset(size.width * .15f, size.height * .18f))
    drawCircle(Brush.radialGradient(listOf(p.amb2, Color.Transparent), Offset(size.width * .9f, size.height * .85f), size.width * .9f), size.width * .9f, Offset(size.width * .9f, size.height * .85f))
}

/** Icône au trait, dessinée depuis un chemin SVG 24×24 (mêmes pictos que la planche). */
@Composable
fun LineIcon(d: String, color: Color, size: Dp = 20.dp, stroke: Float = 2f, fill: Boolean = false) {
    val path = remember(d) { PathParser().parsePathString(d).toPath() }
    Canvas(Modifier.size(size)) {
        val k = this.size.width / 24f
        scale(k, k, pivot = Offset.Zero) {
            if (fill) drawPath(path, color)
            else drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

object Ic {
    const val search = "M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14M20 20l-4-4"
    const val back = "M15 5l-7 7 7 7"
    const val close = "M6 6l12 12M18 6L6 18"
    const val cal = "M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM3 10h18M8 3v4M16 3v4"
    const val eye = "M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12zM12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6"
    const val check = "M5 12l5 5 9-10"
    const val archive = "M5 9h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2zM5 9a7 5 0 0 1 14 0M10.5 12h3v4h-3z"
    const val reply = "M10 8L4 13l6 5M4 13h11a5 5 0 0 1 5 5v1"
    const val send = "M4 12l16-8-6 16-2.5-6.5z"
    const val chev = "M6 9l6 6 6-6"
    const val chevR = "M9 6l6 6-6 6"
    const val ext = "M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5"
    const val reload = "M20 11a8 8 0 1 0-2.3 5.7M20 4v7h-7"
    const val globe = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M3 12h18M12 3c3 3 3 15 0 18M12 3c-3 3-3 15 0 18"
    const val edit = "M4 20l4-1 11-11-3-3L5 16z"
    const val pin = "M12 21s-7-6-7-11a7 7 0 0 1 14 0c0 5-7 11-7 11zM12 7.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5"
    const val clock = "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M12 7v5l3 2"
    const val group = "M9 6a3 3 0 1 0 0 6a3 3 0 1 0 0-6M3 19c0-3 3-5 6-5s6 2 6 5M17 8.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5M14 19c0-2 1.5-3.5 3-3.5s3 1.5 3 3.5"
    const val star = "M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1-4.4-4.3 6.1-.9z"
    const val gear = "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6M19 12a7 7 0 0 0-.1-1.2l2-1.6-2-3.4-2.4 1a7 7 0 0 0-2-1.2L14 3h-4l-.5 2.6a7 7 0 0 0-2 1.2l-2.4-1-2 3.4 2 1.6A7 7 0 0 0 5 12a7 7 0 0 0 .1 1.2l-2 1.6 2 3.4 2.4-1a7 7 0 0 0 2 1.2L10 21h4l.5-2.6a7 7 0 0 0 2-1.2l2.4 1 2-3.4-2-1.6A7 7 0 0 0 19 12z"
    const val bell = "M6 16V11a6 6 0 0 1 12 0v5l2 2H4zM10 21h4"
    const val trash = "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"
    const val menu = "M4 7h16M4 12h16M4 17h16"
    const val clip = "M21 11l-8.5 8.5a5 5 0 0 1-7-7L14 4a3.5 3.5 0 0 1 5 5l-8.5 8.5a2 2 0 0 1-3-3L15 7"
}

/** Bouton rond à icône, fond légèrement teinté. */
@Composable
fun IconBtn(d: String, label: String, size: Dp = 40.dp, color: Color? = null, bg: Color? = null, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(
        Modifier.size(size).clip(CircleShape).background(bg ?: p.chip).border(1.dp, p.line, CircleShape)
            .clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { LineIcon(d, color ?: p.txt2, 18.dp) }
}

/** Avatar : photo de profil si on l'a, sinon l'initiale ; cerclé de la couleur du service, avec sa pastille. */
@Composable
fun Avatar(name: String, svc: Svc, size: Dp = 42.dp, group: Boolean = false, dim: Boolean = false, photo: String? = null, badge: Boolean = true, fallback: String? = null) {
    val p = LocalPal.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val v by be.nim.relais.Avatars.version.collectAsState()
    val img = remember(photo, fallback, v) { be.nim.relais.Avatars.get(ctx, photo) ?: be.nim.relais.Avatars.get(ctx, fallback) }
    val shape = if (group) RoundedCornerShape(12.dp) else CircleShape
    Box(Modifier.size(size)) {
        Box(
            Modifier.size(size).clip(shape).background(p.card2).border(2.dp, svc.c, shape),
            contentAlignment = Alignment.Center
        ) {
            if (img != null) androidx.compose.foundation.Image(
                img, null,
                Modifier.size(size).padding(2.dp).clip(shape),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                alpha = if (dim) .8f else 1f
            ) else Text(
                name.trim().firstOrNull()?.uppercase() ?: "?",
                color = if (dim) p.muted else p.txt, fontFamily = Cinzel, fontWeight = FontWeight.Bold,
                fontSize = (size.value * .38f).sp
            )
        }
        if (badge) Box(
            Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp).size(14.dp).clip(CircleShape).background(p.bg)
                .padding(2.dp).clip(CircleShape).background(svc.c)
        )
    }
}

/**
 * Interrupteur clair / sombre, le même qu'Aegis, Vox, Arca et Nexus : le curseur glisse,
 * la lune devient soleil, halo bleuté ou doré, particules et traînée de poussière.
 */
@Composable
fun ThemeToggle(modifier: Modifier = Modifier) {
    val dark = LocalDark.current
    val x by animateDpAsState(if (dark) 3.dp else 31.dp, tween(550, easing = ThemeEasing), label = "curseur")
    val f by animateFloatAsState(if (dark) 1f else 0f, tween(550, easing = ThemeEasing), label = "teinte")
    val inf = rememberInfiniteTransition(label = "particules")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2400), RepeatMode.Reverse), label = "t")
    val dust = remember { Animatable(1f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(dark) {
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        dust.snapTo(0f)
        dust.animateTo(1f, tween(1000, easing = LinearEasing))
    }
    val track = lerp(Color(0xFFE2DCD1), Color(0xFF09090C), f)
    val edge = lerp(Color(0xFFDCD4C5), Color(0xFF2B2730), f)
    val glow = lerp(Color(0xFFF2A93B), Color(0xFF6E86FF), f)
    val knobA = lerp(Color(0xFFFFFFFF), Color(0xFF2C3250), f)
    val knobB = lerp(Color(0xFFECE4D4), Color(0xFF141726), f)
    Box(
        modifier.size(60.dp, 32.dp).clip(RoundedCornerShape(11.dp)).background(track)
            .border(1.dp, edge, RoundedCornerShape(11.dp))
            .clickable { Prefs.setTheme(if (dark) "light" else "dark") }
            .semantics { contentDescription = if (dark) "Passer en thème clair" else "Passer en thème sombre" }
    ) {
        if (dust.value < 1f) Canvas(Modifier.size(60.dp, 32.dp)) {
            val u = size.height / 32f
            val from = if (dark) 43f else 15f
            val to = if (dark) 15f else 43f
            val cols = if (dark) listOf(Color(0xFFBFD0FF), Color(0xFF8FA5FF), Color(0xFFE4EBFF)) else listOf(Color(0xFFF7B54A), Color(0xFFFFD98A), Color(0xFFF2A93B))
            val pr = dust.value
            for (i in 0 until 18) {
                val k = i / 17f
                val born = k * .5f
                if (pr < born) continue
                val life = ((pr - born) / .5f).coerceIn(0f, 1f)
                val alpha = if (life < .12f) life / .12f else 1f - (life - .12f) / .88f
                val dir = if (dark) -1f else 1f
                val px = (from + (to - from) * k + ((i * 13) % 9 - 4) * .6f - dir * life * (3f + (i % 5))) * u
                val py = (16f + ((i * 29) % 17 - 8) * .9f + ((i % 7) - 3) * life * 1.4f) * u
                val c = cols[i % 3]
                drawCircle(c.copy(alpha = alpha * .35f), radius = (1.6f + (i % 3) * .5f) * u * 1.8f, center = Offset(px, py))
                drawCircle(c.copy(alpha = alpha), radius = (0.9f + (i % 3) * .35f) * u * (1f - life * .6f), center = Offset(px, py))
            }
        }
        Box(
            Modifier.offset(x = x, y = 3.dp).size(24.dp)
                .drawBehind {
                    drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = .55f), Color.Transparent), center, size.minDimension), radius = size.minDimension)
                }
                .clip(RoundedCornerShape(8.dp)).background(Brush.linearGradient(listOf(knobA, knobB)))
                .border(1.dp, glow.copy(alpha = .45f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(24.dp)) {
                val u = size.width / 24f
                val pc = lerp(Color(0xFFF7B54A), Color(0xFFBFD0FF), f)
                for (i in 0 until 7) {
                    val bx = (3 + (i * 37) % 18) * u
                    val by = (3 + (i * 53) % 18) * u
                    val k = ((t + i * .17f) % 1f)
                    drawCircle(pc.copy(alpha = .25f + .65f * k), radius = 1.05f * u, center = Offset(bx + ((i % 5) - 2) * k * u, by + ((i % 3) - 1) * k * 1.2f * u))
                }
                if (f > .5f) {
                    val a = (f - .5f) * 2f
                    val pth = Path().apply {
                        moveTo(18.5f * u, 14f * u)
                        cubicTo(17.2f * u, 17.4f * u, 13.6f * u, 19.4f * u, 10f * u, 18.6f * u)
                        cubicTo(5.6f * u, 17.6f * u, 3.4f * u, 13f * u, 4.6f * u, 9f * u)
                        cubicTo(5.4f * u, 6.6f * u, 7.3f * u, 4.9f * u, 9.6f * u, 4.4f * u)
                        cubicTo(8.2f * u, 8.4f * u, 10.4f * u, 13f * u, 14.6f * u, 14.2f * u)
                        cubicTo(16f * u, 14.6f * u, 17.3f * u, 14.5f * u, 18.5f * u, 14f * u)
                        close()
                    }
                    drawPath(pth, Color(0xFFDDE6FF).copy(alpha = a))
                } else {
                    val a = (.5f - f) * 2f
                    val sun = Color(0xFFF2A93B).copy(alpha = a)
                    drawCircle(sun, radius = 4.2f * u, center = Offset(12f * u, 12f * u))
                    for (k in 0 until 8) {
                        val ang = Math.toRadians(k * 45.0)
                        val c = kotlin.math.cos(ang).toFloat(); val s = kotlin.math.sin(ang).toFloat()
                        drawLine(sun, Offset(12f * u + c * 6.4f * u, 12f * u + s * 6.4f * u), Offset(12f * u + c * 8.6f * u, 12f * u + s * 8.6f * u), strokeWidth = 1.6f * u, cap = StrokeCap.Round)
                    }
                }
            }
        }
    }
}

/** Titre de section doré, filet dégradé, badge, chevron (catégories repliables). */
@Composable
fun SectionTitle(title: String, count: Int = 0, open: Boolean? = null, onClick: (() -> Unit)? = null) {
    val p = LocalPal.current
    Row(
        Modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title.uppercase(), fontFamily = Cinzel, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, letterSpacing = 1.8.sp, color = p.gold)
        if (count > 0) Badge(count)
        Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(p.gold, Color.Transparent))))
        if (open != null) Box(Modifier.rotate(if (open) 0f else -90f)) { LineIcon(Ic.chev, p.muted, 16.dp) }
    }
}

@Composable
fun Badge(n: Int) {
    val p = LocalPal.current
    Box(
        Modifier.clip(RoundedCornerShape(10.dp)).background(p.goldFill).padding(horizontal = 7.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center
    ) { Text(n.toString(), color = Color(0xFF1A1205), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
}

