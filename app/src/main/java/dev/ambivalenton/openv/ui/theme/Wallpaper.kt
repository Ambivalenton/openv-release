// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.ambivalenton.openv.data.model.FieldStyle
import dev.ambivalenton.openv.data.model.WallpaperKind
import dev.ambivalenton.openv.data.model.WallpaperSettings
import dev.ambivalenton.openv.data.model.isWallpaperName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Build 141 · the main screen's background (appThemeBackground(capture = true)) shows what the person chose under
 * "Hintergrund": the design's own backdrop, its plain ground, a colour, a gradient or a picture. A change does not cut:
 * the new background spreads like a liquid from the tile that was tapped – a wobbling, springy front with a light
 * meniscus at its edge that settles as it fills the screen (one spring, read while drawing; reduced motion swaps at
 * once). Pictures are decoded once at screen size and drawn filling the screen, a little wider for the parallax with
 * the pages. Glass designs take every background into their blurred backdrop like their own shapes.
 */

/** What is shown instead of the design's own backdrop. Equal [key]s are the same background (a new veil is no change). */
@Stable sealed class WallpaperLook(val veil: Float) {
    abstract val key: String
    class Plain : WallpaperLook(0f) { override val key get() = "plain" }
    class Solid(val color: Color, veil: Float) : WallpaperLook(veil) { override val key get() = "color:${color.value}" }
    class Gradient(val colors: List<Color>, veil: Float) : WallpaperLook(veil) { override val key get() = "gradient:${colors.map { it.value }}" }
    class Picture(val name: String, val bitmap: ImageBitmap, veil: Float) : WallpaperLook(veil) { override val key get() = "picture:$name" }
    /** Build 142: the person's colour field, already spread and blurred into a small picture (drawn smoothly enlarged). */
    class Field(val signature: String, val bitmap: ImageBitmap, veil: Float, val grain: Float = 0f) : WallpaperLook(veil) { override val key get() = "field:$signature" }
    /** A motif from the wallpaper gallery, identified by its canonical ID. */
    class Motif(val id: String, veil: Float) : WallpaperLook(veil) { override val key get() = "motif:$id" }
}

/** The background on stage and, while a change spreads, the one it replaces. */
@Stable class WallpaperStage {
    /** null: the design's own backdrop. */
    var current: WallpaperLook? by mutableStateOf(null); internal set
    var previous: WallpaperLook? by mutableStateOf(null); internal set
    /** 0 → 1 while the new background spreads; 1 at rest. */
    val progress = Animatable(1f)
    /** Where the next change starts (root coordinates), set by the tile that was tapped; else the bottom centre. */
    var origin: Offset? = null
    internal var spreadFrom: Offset? = null
    internal var settledKey: String? = null
    /** Build 171: the mean colour of the picture or colour field on stage (HeadingInk.kt), made once per picture. */
    internal var averaged: Pair<ImageBitmap, Color>? by mutableStateOf(null)
    /** The average colour of what is on stage, drawn over [ground]; null for the design's own backdrop. */
    fun average(ground: Color): Color? {
        val look = current
        val picture = (look as? WallpaperLook.Picture)?.bitmap ?: (look as? WallpaperLook.Field)?.bitmap
        return wallpaperAverage(look, ground, averaged?.takeIf { picture != null && it.first === picture }?.second)
    }
}

/** The background stage of the main screen; null elsewhere (onboarding, previews, other windows). */
val LocalWallpaperStage = staticCompositionLocalOf<WallpaperStage?> { null }

/** The settings' background resolved (pictures loaded off the main thread), changing with the liquid spread. */
@Composable fun rememberWallpaperStage(settings: WallpaperSettings, quiet: Boolean): WallpaperStage {
    val context = LocalContext.current.applicationContext
    val stage = remember { WallpaperStage() }
    val name = settings.image?.takeIf { settings.kind == WallpaperKind.PICTURE && isWallpaperName(it) }
    // Build 142: the picture blurred as asked (made once off the main thread, smaller the softer it is).
    val blurStep = (settings.pictureBlur.coerceIn(0f, 1f) * 20).roundToInt()
    val bitmap by produceState<Pair<String, ImageBitmap?>?>(null, name, blurStep) {
        value = if (name == null) null else name to withContext(Dispatchers.IO) {
            WallpaperFiles.load(context, name)?.let { if (blurStep > 0) withContext(Dispatchers.Default) { softened(it, blurStep / 20f) } else it }
        }
    }
    val spots = settings.field.takeIf { settings.kind == WallpaperKind.COLOR || settings.kind == WallpaperKind.GRADIENT }
    val fieldSignature = spots?.let { fieldSignature(it, settings.softness, settings.style) }
    val field by produceState<Pair<String, ImageBitmap>?>(null, fieldSignature) {
        value = if (spots.isNullOrEmpty() || fieldSignature == null) null
            else fieldSignature to withContext(Dispatchers.Default) { colourField(spots, settings.softness, settings.style) }
    }
    // Build 167: grain is drawn over the field at screen resolution; a new amount needs no new picture and no spread.
    val grain = settings.style.shown.grain
    val veil = settings.shownVeil
    // null target: the design's own backdrop; a picture still loading keeps what is shown.
    val loading = name != null && bitmap?.first != name || fieldSignature != null && spots!!.isNotEmpty() && field?.first != fieldSignature
    val target: WallpaperLook? = when (settings.kind) {
        WallpaperKind.DESIGN -> null
        WallpaperKind.PLAIN -> WallpaperLook.Plain()
        WallpaperKind.COLOR, WallpaperKind.GRADIENT -> field?.takeIf { it.first == fieldSignature }?.let { WallpaperLook.Field(it.first, it.second, veil, grain) }
        WallpaperKind.PICTURE -> bitmap?.takeIf { it.first == name }?.second?.let { WallpaperLook.Picture(name!!, it, veil) }
        WallpaperKind.MOTIF -> wallpaperMotif(settings.motif)?.let { WallpaperLook.Motif(it.id, veil) }
    }
    val targetKey = target?.key ?: "design"
    // Build 143: the content takes part too – a picture softened anew (or a field recomputed) keeps its key but must be
    // shown at once. The spreading runs in its own scope, so a restart of this effect never leaves it half done.
    val content = (target as? WallpaperLook.Picture)?.bitmap ?: (target as? WallpaperLook.Field)?.bitmap
    val spreading = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(content) {
        if (content != null && stage.averaged?.first !== content)
            // Build 172: a picture that cannot be read leaves the headings on the design's own background colour.
            withContext(Dispatchers.Default) { runCatching { averageOf(content) }.getOrNull() }?.let { stage.averaged = content to it }
    }
    LaunchedEffect(targetKey, veil, grain, loading, quiet, content) {
        if (loading) return@LaunchedEffect
        if (targetKey == stage.settledKey) {
            stage.current = target
            if (quiet) stage.progress.snapTo(1f)
            else if (stage.progress.value < 1f) stage.progress.animateTo(1f, wallpaperSpreadSpring)
            stage.previous = null
            return@LaunchedEffect
        }
        val first = stage.settledKey == null
        stage.previous = stage.current
        stage.current = target
        stage.settledKey = targetKey
        stage.spreadFrom = stage.origin; stage.origin = null
        if (quiet || first) { stage.progress.snapTo(1f); stage.previous = null; return@LaunchedEffect }
        spreading.launch {
            stage.progress.snapTo(0f)
            stage.progress.animateTo(1f, wallpaperSpreadSpring)
            stage.previous = null
        }
    }
    return stage
}

private val wallpaperSpreadSpring = spring<Float>(dampingRatio = .74f, stiffness = 70f)

/*
 * Build 142 · the colour field: every spot shines over the grid with a Gaussian of width σ (from the softness, in grid
 * cells), mixed in Oklab so blends stay clean (no grey between complementary colours). With little softness the
 * nearest spot wins (clear patches); with much, all of them melt into one gradient. Computed once into a small picture
 * (ten pixels a cell) and drawn enlarged with smooth filtering – no blur at drawing time, nothing per frame.
 */
internal const val FIELD_PIXELS_PER_CELL = 10

internal fun fieldSignature(spots: List<dev.ambivalenton.openv.data.model.WallpaperDot>, softness: Float, style: FieldStyle = FieldStyle()) =
    spots.joinToString(",") { "${it.column}.${it.row}.${it.color}" } + "~" + (softness * 100).roundToInt() +
        style.shown.let { if (style.plain) "" else "~${(it.flow * 100).roundToInt()}.${it.texture}.${(it.vibrance * 100).roundToInt()}.${it.seed}" }

internal fun fieldSigma(softness: Float) = .42f + (3.6f - .42f) * softness.coerceIn(0f, 1f)

/**
 * The colour field of [spots] as a small picture ([FIELD_PIXELS_PER_CELL] pixels per grid cell). Build 167: a [style]
 * with flowing, a texture or another colour strength is painted finer by [styledFieldPixels]; the plain one stays as
 * it was, pixel for pixel.
 */
internal fun colourField(spots: List<dev.ambivalenton.openv.data.model.WallpaperDot>, softness: Float, style: FieldStyle = FieldStyle(),
                         sigma: Float = fieldSigma(softness), styledPerCell: Int = STYLED_FIELD_PIXELS_PER_CELL): ImageBitmap {
    if (!style.plain && spots.isNotEmpty()) {
        val per = styledPerCell
        val w = dev.ambivalenton.openv.data.model.WALLPAPER_GRID_COLUMNS * per; val h = dev.ambivalenton.openv.data.model.WALLPAPER_GRID_ROWS * per
        return android.graphics.Bitmap.createBitmap(styledFieldPixels(spots, softness, style, per), w, h, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    val cols = dev.ambivalenton.openv.data.model.WALLPAPER_GRID_COLUMNS; val rows = dev.ambivalenton.openv.data.model.WALLPAPER_GRID_ROWS
    val w = cols * FIELD_PIXELS_PER_CELL; val h = rows * FIELD_PIXELS_PER_CELL
    val pixels = IntArray(w * h)
    if (spots.isEmpty()) return android.graphics.Bitmap.createBitmap(pixels, w, h, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    val lab = spots.map { Color(it.color).convert(androidx.compose.ui.graphics.colorspace.ColorSpaces.Oklab) }
    val l = FloatArray(lab.size) { lab[it].red }; val a = FloatArray(lab.size) { lab[it].green }; val b = FloatArray(lab.size) { lab[it].blue }
    val cx = FloatArray(spots.size) { spots[it].column + .5f }; val cy = FloatArray(spots.size) { spots[it].row + .5f }
    val twoSigma2 = 2f * sigma * sigma
    val d2 = FloatArray(spots.size)
    for (y in 0 until h) for (x in 0 until w) {
        val gx = (x + .5f) / FIELD_PIXELS_PER_CELL; val gy = (y + .5f) / FIELD_PIXELS_PER_CELL
        var nearest = Float.MAX_VALUE
        for (i in spots.indices) { val dx = gx - cx[i]; val dy = gy - cy[i]; d2[i] = dx * dx + dy * dy; if (d2[i] < nearest) nearest = d2[i] }
        var sw = 0f; var sl = 0f; var sa = 0f; var sb = 0f
        for (i in spots.indices) { val wgt = kotlin.math.exp(-(d2[i] - nearest) / twoSigma2); sw += wgt; sl += wgt * l[i]; sa += wgt * a[i]; sb += wgt * b[i] }
        pixels[y * w + x] = Color(sl / sw, sa / sw, sb / sw, 1f, androidx.compose.ui.graphics.colorspace.ColorSpaces.Oklab)
            .convert(androidx.compose.ui.graphics.colorspace.ColorSpaces.Srgb).toArgb()
    }
    return android.graphics.Bitmap.createBitmap(pixels, w, h, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** [image] softened by [amount] (0…1): made smaller, box-blurred twice and drawn enlarged later – cheap and smooth. */
internal fun softened(image: ImageBitmap, amount: Float): ImageBitmap {
    val source = image.asAndroidBitmap()
    val factor = 1f + amount.coerceIn(0f, 1f) * 15f
    val w = (source.width / factor).roundToInt().coerceAtLeast(8); val h = (source.height / factor).roundToInt().coerceAtLeast(8)
    val small = Bitmap.createScaledBitmap(source, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
    val pixels = IntArray(w * h); small.getPixels(pixels, 0, w, 0, 0, w, h)
    val radius = (1 + amount * 3).roundToInt()
    repeat(2) { boxBlur(pixels, w, h, radius) }
    small.setPixels(pixels, 0, w, 0, 0, w, h)
    return small.asImageBitmap()
}

/** One horizontal and one vertical box blur of [radius] pixels over ARGB [pixels]. */
private fun boxBlur(pixels: IntArray, w: Int, h: Int, radius: Int) {
    val out = IntArray(pixels.size)
    fun pass(src: IntArray, dst: IntArray, horizontal: Boolean) {
        val lines = if (horizontal) h else w; val length = if (horizontal) w else h
        for (line in 0 until lines) {
            for (i in 0 until length) {
                var r = 0; var g = 0; var b = 0; var n = 0
                for (k in -radius..radius) {
                    val j = (i + k).coerceIn(0, length - 1)
                    val p = if (horizontal) src[line * w + j] else src[j * w + line]
                    r += (p shr 16) and 0xff; g += (p shr 8) and 0xff; b += p and 0xff; n++
                }
                val idx = if (horizontal) line * w + i else i * w + line
                dst[idx] = (0xff shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
            }
        }
    }
    pass(pixels, out, true); pass(out, pixels, false)
}

/** How far a picture follows the pages: a twentieth of the screen width per page. */
internal const val WALLPAPER_PARALLAX = .05f

/** One background (not the design's own) filling this scope, under the veil of [ground]. */
internal fun DrawScope.drawWallpaperLook(
    look: WallpaperLook,
    ground: Color,
    drift: Float,
    artwork: WallpaperMotifArtwork?,
    motifOffset: Float,
) {
    if (look is WallpaperLook.Motif && artwork != null) {
        artwork.draw(this, motifOffset, look.veil)
        return
    }
    drawRect(ground)
    when (look) {
        is WallpaperLook.Plain -> return
        is WallpaperLook.Solid -> drawRect(look.color)
        is WallpaperLook.Gradient -> drawRect(Brush.linearGradient(look.colors, Offset.Zero, Offset(size.width, size.height)))
        is WallpaperLook.Picture -> drawPicture(look.bitmap, drift)
        is WallpaperLook.Field -> {
            drawImage(look.bitmap, IntOffset.Zero, IntSize(look.bitmap.width, look.bitmap.height), IntOffset.Zero,
                IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.High)
            drawFieldGrain(look.grain)
        }
        is WallpaperLook.Motif -> Unit
    }
    if (look.veil > 0f) drawRect(ground.copy(alpha = look.veil))
}

/**
 * Build 167 · film grain over a colour field, as in today's grainy gradients: one small tile of soft noise (made once),
 * repeated over the scope and laid on with "overlay", so it lifts light parts and deepens dark ones without greying.
 */
internal fun DrawScope.drawFieldGrain(grain: Float) {
    if (grain <= 0f) return
    drawRect(grainBrush, alpha = (grain.coerceIn(0f, 1f) * .6f), blendMode = androidx.compose.ui.graphics.BlendMode.Overlay)
}

private val grainBrush: Brush by lazy {
    val side = 128
    val random = java.util.Random(167)
    val pixels = IntArray(side * side) {
        val v = (128 + random.nextGaussian() * 46).roundToInt().coerceIn(0, 255)
        (0xff shl 24) or (v shl 16) or (v shl 8) or v
    }
    val tile = Bitmap.createScaledBitmap(Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888), side * 2, side * 2, true)
    androidx.compose.ui.graphics.ShaderBrush(androidx.compose.ui.graphics.ImageShader(tile.asImageBitmap(),
        androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated))
}

/** The picture filling the scope (cover), [drift] pages along (parallax: page 1 in the middle). */
private fun DrawScope.drawPicture(bitmap: ImageBitmap, drift: Float) {
    val w = size.width; val h = size.height
    if (w <= 0f || h <= 0f || bitmap.width <= 0 || bitmap.height <= 0) return
    // A little wider than the screen, so the parallax never shows an edge.
    val scale = max(w * (1f + 4 * WALLPAPER_PARALLAX) / bitmap.width, h / bitmap.height)
    val dw = bitmap.width * scale; val dh = bitmap.height * scale
    val room = (dw - w) / 2f
    val x = (w - dw) / 2f + ((1f - drift) * w * WALLPAPER_PARALLAX).coerceIn(-room, room)
    val y = (h - dh) / 2f
    drawImage(bitmap, IntOffset.Zero, IntSize(bitmap.width, bitmap.height), IntOffset(x.roundToInt(), y.roundToInt()),
        IntSize(dw.roundToInt(), dh.roundToInt()), filterQuality = FilterQuality.Medium)
}

/**
 * The front of a spreading background at [t] (0 → 1, a little beyond while the spring overshoots) from [from]: a
 * circle whose edge wobbles in three waves that calm down as it fills the scope.
 */
internal fun DrawScope.liquidFront(t: Float, from: Offset?): Path {
    val w = size.width; val h = size.height
    val c = from ?: Offset(w / 2f, h)
    val reach = maxOf(hypot(c.x, c.y), hypot(w - c.x, c.y), hypot(c.x, h - c.y), hypot(w - c.x, h - c.y))
    val r = reach * 1.12f * t.coerceAtLeast(0f)
    val calm = (1f - t).coerceIn(0f, 1f)
    val path = Path()
    val n = 180
    for (i in 0..n) {
        val a = (i.toFloat() / n) * 2f * PI.toFloat()
        val wobble = calm * (.07f * sin(5 * a + 7 * t) + .04f * sin(9 * a - 11 * t) + .02f * sin(14 * a + 4 * t))
        val rr = r * (1f + wobble)
        val x = c.x + cos(a) * rr; val y = c.y + sin(a) * rr
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/** The meniscus along the spreading front: brightest mid-way, gone when the screen is filled. */
internal fun DrawScope.drawLiquidMeniscus(front: Path, t: Float, dark: Boolean) {
    val glow = sin(PI.toFloat() * t.coerceIn(0f, 1f))
    if (glow <= .01f) return
    drawPath(front, Color.White.copy(alpha = (if (dark) .22f else .45f) * glow), style = Stroke(3.5f * density))
    drawPath(front, Color.Black.copy(alpha = (if (dark) .22f else .08f) * glow), style = Stroke(9f * density))
}

/** The private copies of the chosen pictures, each with a small thumbnail for the chooser. */
object WallpaperFiles {
    private const val FOLDER = "wallpaper"
    private const val THUMB_EDGE = 240

    /** The file of [name], or null for anything but a name the app gave itself. */
    fun file(context: Context, name: String): File? =
        if (isWallpaperName(name)) File(File(context.filesDir, FOLDER), name) else null

    private fun thumb(context: Context, name: String): File? = file(context, name)?.let { File(it.parentFile, it.name.removeSuffix(".jpg") + "-t.jpg") }

    /**
     * Decodes [uri] at most [maxEdge] pixels on its long side (turned upright where Android knows how) and keeps it as a
     * private JPEG with a thumbnail. Returns the new name.
     */
    fun import(context: Context, uri: Uri, maxEdge: Int): String {
        val bitmap = decode(context, uri, maxEdge.coerceIn(720, 3072))
        try {
            val folder = File(context.filesDir, FOLDER).apply { mkdirs() }
            val name = "wall-${System.currentTimeMillis()}.jpg"
            write(bitmap, File(folder, name))
            val s = minOf(1f, THUMB_EDGE.toFloat() / max(bitmap.width, bitmap.height))
            val small = Bitmap.createScaledBitmap(bitmap, (bitmap.width * s).roundToInt().coerceAtLeast(1), (bitmap.height * s).roundToInt().coerceAtLeast(1), true)
            try { thumb(context, name)?.let { write(small, it) } } finally { if (small !== bitmap) small.recycle() }
            return name
        } finally {
            bitmap.recycle()
        }
    }

    private fun write(bitmap: Bitmap, target: File) {
        val partial = File(target.parentFile, target.name + ".part")
        partial.outputStream().use { out -> check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)) }
        check(partial.renameTo(target))
    }

    private fun decode(context: Context, uri: Uri, maxEdge: Int): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val w = info.size.width; val h = info.size.height
                val s = minOf(1f, maxEdge.toFloat() / max(w, h).coerceAtLeast(1))
                decoder.setTargetSize((w * s).roundToInt().coerceAtLeast(1), (h * s).roundToInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("unreadable picture")
        val s = minOf(1f, maxEdge.toFloat() / max(decoded.width, decoded.height))
        if (s >= 1f) return decoded
        return Bitmap.createScaledBitmap(decoded, (decoded.width * s).roundToInt(), (decoded.height * s).roundToInt(), true)
            .also { if (it !== decoded) decoded.recycle() }
    }

    fun load(context: Context, name: String): ImageBitmap? = runCatching {
        file(context, name)?.takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }
    }.getOrNull()

    /** The small picture for the chooser (the full one, sampled down, where an older copy has none). */
    fun loadThumbnail(context: Context, name: String): ImageBitmap? = runCatching {
        thumb(context, name)?.takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }
            ?: file(context, name)?.takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path, BitmapFactory.Options().apply { inSampleSize = 8 })?.asImageBitmap() }
    }.getOrNull()

    fun delete(context: Context, name: String?) {
        if (name == null) return
        file(context, name)?.delete()
        thumb(context, name)?.delete()
    }
}
