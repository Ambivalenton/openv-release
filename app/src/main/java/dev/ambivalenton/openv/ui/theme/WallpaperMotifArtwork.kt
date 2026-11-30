// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.theme

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.LayoutDirection
import dev.ambivalenton.openv.data.model.AppThemeGroup
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin

internal typealias MotifLayer = DrawScope.() -> Unit

internal class WallpaperMotifArtwork(
    private val ground: Color,
    private val backdrop: MotifLayer,
    private val air: MotifLayer,
    private val subject: MotifLayer,
    private val detail: MotifLayer,
) {
    fun draw(scope: DrawScope, pageOffset: Float, veil: Float = 0f) = with(scope) {
        // With three tabs, -1…1 puts the neutral composition on the middle page.
        // Only the artwork moves. The ground always covers the entire viewport.
        val direction = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
        val drift = pageOffset.coerceIn(-1f, 1f) * minOf(size.width, size.height * .8f) * direction
        backdrop()
        translate(left = -.027f * drift, top = .006f * drift, block = air)
        translate(left = -.072f * drift, top = -.010f * drift, block = subject)
        translate(left = -.120f * drift, top = -.018f * drift, block = detail)
        if (veil > 0f) drawRect(ground.copy(alpha = veil))
    }
}

internal fun createWallpaperMotifArtwork(
    motif: WallpaperMotif,
    size: Size,
    foreground: Color = motif.previewInk,
): WallpaperMotifArtwork = MotifArtboard(motif, size, foreground).build()

/** Builds paths, brushes and marks once per viewport and palette. Blur comes from graduated light falloffs. */
private class MotifArtboard(
    private val motif: WallpaperMotif,
    size: Size,
    private val foreground: Color,
) {
    private val ground = motif.ground
    private val width = size.width
    private val height = size.height
    private val unit = minOf(width, height * .78f).coerceAtLeast(1f)
    private val focus = Offset(width * motif.focus.x, height * motif.focus.y)
    private val lean = motif.lean
    private val dark = motif.dark
    private val groundContrast = contrast(ground, foreground)
    private val air = mutableListOf<MotifLayer>()
    private val subject = mutableListOf<MotifLayer>()
    private val detail = mutableListOf<MotifLayer>()

    fun build(): WallpaperMotifArtwork {
        val backdrop = Brush.linearGradient(
            0f to tone(motif.accent, .065f),
            .44f to ground,
            1f to tone(motif.color, .14f),
            start = Offset(if (lean > 0) width else 0f, 0f),
            end = Offset(if (lean > 0) 0f else width, height),
        )
        val offside = Offset(width * (1f - motif.focus.x), height * (.20f + (1f - motif.focus.y) * .28f))
        air += glow(focus, 1.22f, 1.20f, tone(motif.color, .42f), .92f)
        air += glow(offside, .88f, 1.35f, tone(motif.accent, .32f), .74f)
        when (motif.form) {
            MotifForm.HAZE -> haze()
            MotifForm.CONTOURS -> contours()
            MotifForm.FOLD -> folds()
            MotifForm.LENS -> lenses()
            MotifForm.RIBBON -> ribbons()
            MotifForm.FACET -> facets()
            MotifForm.ROUTES -> routes()
            MotifForm.TERRACES -> terraces()
            MotifForm.BLOCKS -> blocks(pixel = false)
            MotifForm.WEAVE -> weave()
            MotifForm.FAN -> fan()
            MotifForm.PIXEL -> blocks(pixel = true)
            MotifForm.ORBITS -> orbits()
        }
        // List iteration in drawing needs neither geometry construction nor a temporary layer bitmap.
        return WallpaperMotifArtwork(
            ground,
            { drawRect(backdrop) },
            { for (index in air.indices) air[index]() },
            { for (index in subject.indices) subject[index]() },
            { for (index in detail.indices) detail[index]() },
        )
    }

    private fun contrast(a: Color, b: Color): Float {
        val light = a.luminance()
        val dark = b.luminance()
        return (maxOf(light, dark) + .05f) / (minOf(light, dark) + .05f)
    }

    private fun tone(pigment: Color, strength: Float): Color {
        val amount = (strength * motif.intensity).coerceIn(0f, 1f)
        val requested = lerp(ground, pigment, amount)
        // A small margin absorbs 8-bit channel rounding and interpolated paint at layer edges.
        val floor = minOf(4.6f, groundContrast)
        if (contrast(requested, foreground) >= floor) return requested
        var low = 0f
        var high = amount
        repeat(9) {
            val middle = (low + high) / 2f
            if (contrast(lerp(ground, pigment, middle), foreground) >= floor) low = middle else high = middle
        }
        return lerp(ground, pigment, low)
    }

    private fun point(x: Float, y: Float) = focus + Offset(x * unit, y * unit)
    private val side get() = if (motif.focus.x >= .5f) 1f else -1f
    private val edgeLight get() = if (dark) Color.White else Color(0xFFFAFCFF)

    private fun glow(center: Offset, radius: Float, stretch: Float, ink: Color, opacity: Float): MotifLayer {
        val reach = unit * radius
        val brush = Brush.radialGradient(
            0f to ink.copy(alpha = opacity),
            .34f to ink.copy(alpha = opacity * .67f),
            .71f to ink.copy(alpha = opacity * .15f),
            1f to ink.copy(alpha = 0f),
            center = center,
            radius = reach,
        )
        return { scale(1f, stretch, pivot = center) { drawCircle(brush, reach, center) } }
    }

    private fun wash(pigment: Color, strength: Float, from: Offset, to: Offset): Brush = Brush.linearGradient(
        0f to tone(pigment, strength * .40f).copy(alpha = .14f),
        .42f to tone(pigment, strength).copy(alpha = .90f),
        1f to tone(motif.accent, strength * .72f).copy(alpha = .45f),
        start = from, end = to,
    )

    private fun path(block: Path.() -> Unit) = Path().apply(block)

    private fun Path.move(p: Offset) = moveTo(p.x, p.y)
    private fun Path.line(p: Offset) = lineTo(p.x, p.y)
    private fun Path.curve(a: Offset, b: Offset, c: Offset) = cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)

    private fun ink(path: Path, brush: Brush): MotifLayer = { drawPath(path, brush) }

    private fun rim(path: Path, color: Color, width: Float = .0019f): MotifLayer {
        val stroke = Stroke(unit * width, cap = StrokeCap.Round)
        return { drawPath(path, color, style = stroke) }
    }

    private fun haze() {
        subject += glow(point(-side * .19f, .29f), .63f, .56f, tone(motif.color, .63f), .84f)
        val highlight = point(side * .18f, lean * .3f)
        subject += glow(highlight, .49f, .86f, tone(motif.accent, .48f), .77f)
        detail += glow(point(-side * .43f, -.34f), .35f, .69f, tone(motif.accent, .58f), .80f)
        detail += glow(highlight + Offset(-unit * .08f, unit * .12f), .30f, .45f, tone(edgeLight, .38f), .42f)
    }

    private fun folds() {
        repeat(3) { index ->
            val y = (index - 1) * .27f
            val top = path {
                move(point(-1.65f, y - lean * .30f))
                curve(point(-.61f, y + .65f), point(-.15f, y - .78f), point(.60f, y - .28f))
                curve(point(.94f, y - .06f), point(1.11f, y + .20f), point(1.65f, y - .17f + lean * .30f))
            }
            val sheet = path {
                addPath(top)
                line(point(1.65f, y + 1.15f))
                line(point(-1.65f, y + 1.15f))
                close()
            }
            val layer = if (index < 2) subject else detail
            layer += ink(sheet, wash(if (index == 1) motif.accent else motif.color, .47f + index * .07f,
                point(0f, y - .42f), point(.22f * lean, y + .92f)))
            layer += rim(top, tone(edgeLight, .28f).copy(alpha = .48f), .0027f)
        }
    }

    private fun contours() {
        repeat(8) { index ->
            val radius = .31f + index * .088f
            val outer = path {
                fun anchor(x: Float, y: Float) = point(x * radius, (y + lean * x * .26f) * radius)
                move(anchor(-.99f, -.22f))
                curve(anchor(-1.13f, -.84f), anchor(-.26f, -1.02f), anchor(.33f, -.83f))
                curve(anchor(1.32f, -.51f), anchor(1.02f, .13f), anchor(.66f, .65f))
                curve(anchor(.16f, 1.48f), anchor(-.71f, .83f), anchor(-.88f, .26f))
                curve(anchor(-.94f, .01f), anchor(-.97f, -.10f), anchor(-.99f, -.22f))
                close()
            }
            val layer = if (index % 3 == 0) detail else subject
            val color = tone(if (index % 3 == 0) motif.accent else motif.color, .61f)
            if (index == 2 || index == 6) layer += ink(outer, wash(motif.color, .21f, point(-.3f, -.5f), point(.4f, .8f)))
            layer += rim(outer, color.copy(alpha = if (index % 3 == 0) .83f else .62f), if (index == 3) .004f else .0022f)
        }
        if (motif.group == AppThemeGroup.PETS) {
            val at = point(-side * .15f, -.38f)
            val pawColor = tone(motif.accent, .68f)
            detail += {
                drawOval(pawColor, at + Offset(-unit * .029f, unit * .013f), Size(unit * .058f, unit * .041f))
                for (toe in -1..1) {
                    drawCircle(pawColor, unit * .011f, at + Offset(toe * unit * .028f, if (toe == 0) -unit * .014f else 0f))
                }
            }
        }
    }

    private fun lenses() {
        fun lens(center: Offset, r: Float, stretch: Float, hue: Color): MotifLayer {
            val radius = r * unit
            val fill = Brush.radialGradient(
                0f to tone(edgeLight, .35f).copy(alpha = .86f),
                .44f to tone(hue, .45f),
                .78f to tone(hue, .56f),
                .97f to tone(motif.accent, .66f),
                center = center - Offset(radius * .31f, radius * .44f), radius = radius * 1.52f,
            )
            val edge = Brush.linearGradient(
                listOf(tone(edgeLight, .52f), tone(hue, .29f), tone(hue, .67f)),
                center - Offset(radius, radius), center + Offset(radius, radius),
            )
            val stroke = Stroke(unit * .0032f)
            val glass = motif.group == AppThemeGroup.GLASS
            val rimBounds = Size(radius * 1.86f, radius * 1.86f)
            val rimStart = center - Offset(radius * .93f, radius * .93f)
            val rimGlint = Brush.linearGradient(
                listOf(tone(edgeLight, .82f), tone(motif.accent, .85f).copy(alpha = 0f)),
                start = center - Offset(radius, radius), end = center + Offset(radius, radius * .3f),
            )
            return {
                scale(1f, stretch, pivot = center) {
                    drawCircle(fill, radius, center, alpha = .84f)
                    drawCircle(edge, radius, center, alpha = .83f, style = stroke)
                    if (glass) drawArc(rimGlint, 194f, 144f, false, rimStart, rimBounds, style = stroke)
                }
            }
        }
        subject += glow(point(.10f * side, .27f), .70f, .55f, tone(motif.color, .45f), .88f)
        if (motif.group == AppThemeGroup.SOFT_RELIEF || motif.group == AppThemeGroup.CLAY) {
            val shadow = tone(if (dark) Color.Black else Color(0xFF826A63), .48f)
            subject += glow(point(.22f * side, .42f), .70f, .43f, shadow, .67f)
            air += glow(point(-.30f * side, -.40f), .54f, .96f, tone(edgeLight, .82f), .68f)
        }
        subject += lens(point(.13f * side, -.05f), .54f, 1f + .24f * lean, motif.color)
        detail += lens(point(-.40f * side, .41f + .14f * lean), if (motif.group == AppThemeGroup.PLAY) .29f else .20f, 1.06f, motif.accent)
        detail += glow(point(.55f * side, -.64f), .28f, .89f, tone(motif.accent, .52f), .75f)
    }

    private fun ribbons() {
        val tilt = lean * .46f
        repeat(3) { index ->
            val y = (index - 1) * .185f
            val line = path {
                move(point(-1.65f, y + .70f - tilt))
                curve(point(-.89f, y + .50f), point(-.48f, y - .72f), point(.12f, y - .43f))
                curve(point(.67f, y - .20f), point(.83f, y + .20f), point(1.65f, y - .62f + tilt))
            }
            val body = path {
                addPath(line)
                curve(point(.89f, y + .38f + tilt), point(.66f, y + .17f), point(.13f, y - .24f))
                curve(point(-.30f, y - .62f), point(-.70f, y + .68f), point(-1.65f, y + .74f - tilt))
                close()
            }
            val layer = if (index == 2) detail else subject
            val hue = if (index == 1) motif.accent else motif.color
            layer += ink(body, wash(hue, if (index == 1) .78f else .58f, point(-.8f, y - .6f), point(.65f, y + .38f)))
            layer += rim(line, tone(hue, .75f).copy(alpha = .79f), if (index == 1) .005f else .0021f)
        }
    }

    private fun facets() {
        repeat(4) { index ->
            val x = (.30f * index - .56f) * side
            val y = (index - 1) * .08f
            val top = point(x + side * (.10f + lean * .22f), y - .83f)
            val foot = point(x - side * .14f, y + .85f)
            val crest = point(x + side * (.21f + .04f * index), y + .19f)
            val outside = point(x + side * (.62f + .06f * index), y - .22f)
            val panel = path { move(top); line(outside); line(foot); line(crest); close() }
            val face = path { move(top); line(crest); line(foot); close() }
            val edge = path { move(top); line(crest); line(foot) }
            val layer = if (index == 2) detail else subject
            val hue = if (index % 2 == 0) motif.color else motif.accent
            layer += ink(panel, wash(hue, .60f, top, foot))
            layer += ink(face, wash(hue, .73f, foot, outside))
            layer += rim(edge, tone(edgeLight, .44f).copy(alpha = .78f))
        }
    }

    private fun routes() {
        repeat(3) { index ->
            val y = (index - 1) * .20f
            val bend = lean * .45f
            val line = path {
                move(point(-1.7f, y + .42f))
                line(point(-.65f, y + .42f))
                curve(point(-.30f, y + .42f), point(-.34f, y - .25f - bend), point(.12f, y - .25f - bend))
                line(point(1.7f, y - .25f - bend))
            }
            val rgb = if (index == 1) motif.accent else motif.color
            val layer = if (index == 1) detail else subject
            layer += rim(line, tone(rgb, .53f).copy(alpha = .48f), if (index == 1) .055f else .029f)
            layer += rim(line, tone(rgb, .81f).copy(alpha = .90f), if (index == 1) .007f else .0035f)
            val node = if (index == 1) point(.55f, y - .25f - bend) else point(-.82f - index * .14f, y + .42f)
            val outline = tone(rgb, .85f)
            val center = tone(edgeLight, .40f)
            if (motif.group == AppThemeGroup.TRAILS) {
                val bloom = glow(node, .21f, .84f, outline, .62f)
                layer += bloom
            }
            layer += {
                drawCircle(outline, unit * if (index == 1) .018f else .012f, node)
                drawCircle(center, unit * if (index == 1) .010f else .006f, node)
            }
        }
    }

    private fun terraces() {
        val architectural = motif.group == AppThemeGroup.ARCHITECTURE || motif.group == AppThemeGroup.CITY
        repeat(4) { index ->
            val y = (index - 1) * .17f
            val height = (.27f - .027f * index) * (1f + lean * .27f)
            val ridge = path {
                move(point(-1.7f, y + .24f))
                if (architectural) {
                    line(point(-side * .22f, y + .24f))
                    line(point(side * .15f, y - height))
                    line(point(1.7f, y - height))
                } else {
                    curve(point(-.79f, y + .22f), point(-.53f, y - height), point(.13f, y - height))
                    curve(point(.80f, y - height), point(1.18f, y + .35f), point(1.7f, y + .17f))
                }
            }
            val plane = path { addPath(ridge); line(point(1.7f, y + .74f)); line(point(-1.7f, y + .74f)); close() }
            val layer = if (index > 1) detail else subject
            val hue = if (index % 2 == 0) motif.color else motif.accent
            layer += ink(plane, wash(hue, .34f + index * .062f, point(-.3f, y - .24f), point(.5f, y + .62f)))
            layer += rim(ridge, tone(edgeLight, .33f).copy(alpha = if (architectural) .78f else .50f))
        }
    }

    private fun blocks(pixel: Boolean) {
        repeat(if (pixel) 14 else 6) { index ->
            val columns = if (pixel) 4 else 3
            val col = index % columns
            val row = index / columns
            val step = if (pixel) .205f else .32f
            val x = (col - (columns - 1) / 2f) * step + row * lean * .13f
            val y = (row - .8f) * step + (if (col % 2 == 0) .09f else -.09f)
            val top = point(x, y)
            val w = unit * (step - if (pixel) .020f else .036f)
            val h = if (!pixel && col == 1) w * 1.30f else w
            val cardSize = Size(w, h)
            val round = CornerRadius(if (pixel) unit * .003f else w * .27f)
            val hue = if ((row + col) % 3 == 1) motif.accent else motif.color
            val fill = wash(hue, if (index % 5 == 0) .67f else .38f, top, top + Offset(w, h))
            val border = tone(hue, .57f).copy(alpha = .63f)
            val stroke = Stroke(unit * if (pixel) .0015f else .0022f)
            val layer = if (index % 4 == 0) detail else subject
            layer += {
                drawRoundRect(fill, top, cardSize, round)
                drawRoundRect(border, top, cardSize, round, style = stroke)
            }
        }
    }

    private fun weave() {
        repeat(12) { index ->
            val offset = (index - 5) * .074f
            val cross = path {
                move(point(-1.27f, offset - .30f * lean))
                curve(point(-.49f, offset + .65f), point(.35f, offset - .62f), point(1.24f, offset + .20f))
            }
            val lengthwise = path {
                move(point(offset - .27f, -1.3f))
                curve(point(offset - .74f, -.47f), point(offset + .69f, .35f), point(offset - .13f, 1.24f))
            }
            subject += rim(lengthwise, tone(motif.color, .61f).copy(alpha = .61f), if (index % 3 == 0) .010f else .002f)
            detail += rim(cross, tone(motif.accent, .67f).copy(alpha = .78f), if (index % 4 == 0) .008f else .0025f)
        }
    }

    private fun fan() {
        val deco = motif.group == AppThemeGroup.ART || motif.group == AppThemeGroup.ORNATE
        val angle = -85f + 36f * lean
        val center = point(side * .05f, .22f)
        repeat(7) { index ->
            val radius = unit * (.25f + index * .104f)
            val left = center - Offset(radius, radius * .91f)
            val oval = Size(radius * 2f, radius * 1.82f)
            val brushed = tone(if (index % 3 == 0) motif.accent else motif.color, .58f + index * .022f)
            val width = unit * if (index == 2 || index == 5) .044f else .003f
            val stroke = Stroke(width, cap = StrokeCap.Round)
            val halo = Stroke(width * 1.42f, cap = StrokeCap.Round)
            val layer = if (index % 3 == 0) detail else subject
            layer += {
                drawArc(brushed.copy(alpha = .26f), angle - 87f, if (deco) 192f else 210f, false, left, oval, style = halo)
                drawArc(brushed.copy(alpha = if (width > unit * .02f) .64f else .89f),
                    angle - 90f, if (deco) 180f else 215f, false, left, oval, style = stroke)
            }
        }
        detail += glow(center + Offset(-side * unit * .34f, -unit * .30f), .48f, .55f, tone(motif.accent, .63f), .76f)
        if (motif.group == AppThemeGroup.ORNATE) {
            val reach = .65f * unit
            val edge = Brush.linearGradient(
                listOf(tone(motif.color, .8f).copy(alpha = 0f), tone(motif.accent, .85f), tone(edgeLight, .73f).copy(alpha = 0f)),
                start = center - Offset(reach, reach), end = center + Offset(reach, -reach * .2f),
            )
            val top = center - Offset(reach, reach * .91f)
            val frame = Size(reach * 2f, reach * 1.82f)
            val stroke = Stroke(unit * .0045f, cap = StrokeCap.Round)
            detail += { drawArc(edge, angle - 77f, 117f, false, top, frame, style = stroke) }
        }
    }

    private fun orbits() {
        val center = point(.02f * side, .05f)
        val tilt = atan(lean * 1.7f)
        repeat(4) { index ->
            val radius = unit * (.26f + index * .137f)
            val flattening = .63f + index * .045f
            val curve = path {
                repeat(65) { frame ->
                    val theta = frame * Math.PI * 2 / 64
                    val x = cos(theta).toFloat() * radius
                    val y = sin(theta).toFloat() * radius * flattening
                    val at = center + Offset(x * cos(tilt) - y * sin(tilt), x * sin(tilt) + y * cos(tilt))
                    if (frame == 0) move(at) else line(at)
                }
                close()
            }
            val color = tone(if (index % 2 == 0) motif.color else motif.accent, .69f)
            val layer = if (index % 2 == 0) subject else detail
            layer += rim(curve, color.copy(alpha = .80f), if (index == 2) .0065f else .0023f)
        }
        subject += glow(center, .33f, 1f, tone(motif.color, .70f), .85f)
        if (motif.group == AppThemeGroup.COSMOS) {
            val horizon = point(.05f * side, .39f)
            val radius = .43f * unit
            val dusk = Brush.linearGradient(
                listOf(tone(motif.accent, .74f), tone(motif.color, .52f), ground),
                start = horizon - Offset(radius, radius), end = horizon + Offset(radius, radius * .9f),
            )
            val rim = tone(motif.accent, .68f).copy(alpha = .73f)
            val edge = Stroke(unit * .0028f)
            detail += {
                drawCircle(dusk, radius, horizon)
                drawArc(rim, 192f, 136f, false, horizon - Offset(radius, radius), Size(radius * 2f, radius * 2f), style = edge)
            }
        }
        val planet = point(-side * .31f, -.31f)
        val spark = tone(motif.accent, .77f)
        detail += glow(planet, .143f, .93f, spark, .78f)
        detail += { drawCircle(spark, .018f * unit, planet) }
    }
}
