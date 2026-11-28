// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ambivalenton.openv.color.utilities.Hct
import dev.ambivalenton.openv.data.model.PlannerRole
import dev.ambivalenton.openv.ui.theme.harmonizeColor
import dev.ambivalenton.openv.ui.theme.localColorRoles

/** Build 134 · one role's colours: the mark itself, what is drawn on it, and a light tint for its field. */
@Immutable data class PlannerRoleTone(val mark: Color, val onMark: Color, val tint: Color)

/** Build 134 · start, stops and destination of the planner, alike in the fields and on the map. */
@Immutable data class PlannerRoleColors(val start: PlannerRoleTone, val stop: PlannerRoleTone, val destination: PlannerRoleTone) {
    fun of(role: PlannerRole) = when (role) { PlannerRole.START -> start; PlannerRole.STOP -> stop; PlannerRole.DESTINATION -> destination }
}

/** Fresh green and warm coral, turned a little towards the design's own hue. */
private const val START_SEED = 0xFF2E9E5B.toInt()
private const val DESTINATION_SEED = 0xFFE4573D.toInt()

/**
 * Start in green, destination in coral, both harmonised with the design's primary colour and toned for light and dark;
 * stops in the design's secondary colour. A design without colour (black and white, e-ink) keeps them grey; the
 * symbols still tell them apart by shape.
 */
@Composable fun plannerRoleColors(): PlannerRoleColors {
    val scheme = MaterialTheme.colorScheme
    val light = scheme.background.luminance() > .45f
    val primary = scheme.primary.toArgb()
    return remember(primary, light, scheme.secondary, scheme.onSecondary, scheme.surface) {
        val colourless = Hct.fromInt(primary).chroma < 6.0
        fun tone(seed: Int): PlannerRoleTone {
            val harmonised = harmonizeColor(seed, primary)
            val source = if (colourless) Hct.fromInt(harmonised).apply { setChroma(0.0) }.toInt() else harmonised
            val roles = localColorRoles(source, light)
            return PlannerRoleTone(Color(roles.accent), Color(roles.onAccent), Color(roles.accentContainer))
        }
        PlannerRoleColors(tone(START_SEED), PlannerRoleTone(scheme.secondary, scheme.onSecondary, scheme.secondaryContainer), tone(DESTINATION_SEED))
    }
}

/**
 * The start: a filled dot in a light ring with a soft halo. [scale] grows it in (with overshoot), [halo] is the
 * strength of the outer glow. Centred on [at].
 */
internal fun DrawScope.drawPlannerStart(at: Offset, tone: PlannerRoleTone, ring: Color, scale: Float = 1f, halo: Float = 1f) {
    if (scale <= .01f) return
    val d = density
    drawCircle(tone.mark.copy(alpha = .22f * halo), 15f * d * scale, at)
    drawCircle(Color.Black.copy(alpha = .18f), 9.6f * d * scale, at + Offset(0f, 1.2f * d))
    drawCircle(ring, 9.6f * d * scale, at)
    drawCircle(tone.mark, 7f * d * scale, at)
    drawCircle(tone.onMark, 2.6f * d * scale, at)
}

/** A stop: a smaller numbered dot in a light ring. */
internal fun DrawScope.drawPlannerStop(at: Offset, tone: PlannerRoleTone, ring: Color, number: Int, measurer: TextMeasurer,
    scale: Float = 1f) {
    if (scale <= .01f) return
    val d = density
    drawCircle(Color.Black.copy(alpha = .16f), 10.2f * d * scale, at + Offset(0f, 1.2f * d))
    drawCircle(ring, 10.2f * d * scale, at)
    drawCircle(tone.mark, 8.2f * d * scale, at)
    if (number > 0 && scale > .4f) {
        val text = measurer.measure(number.toString(), TextStyle(color = tone.onMark, fontSize = (10.5f * scale).sp, fontWeight = FontWeight.Bold))
        drawText(text, topLeft = at - Offset(text.size.width / 2f, text.size.height / 2f))
    }
}

/**
 * The destination: a drop standing on its point at [at], with a small flag in its head and a shadow on the ground.
 * It grows from its point.
 */
internal fun DrawScope.drawPlannerDestination(at: Offset, tone: PlannerRoleTone, ring: Color, scale: Float = 1f) {
    if (scale <= .01f) return
    val d = density * scale
    val r = 10.5f * d
    val head = at - Offset(0f, 18f * d)
    fun drop(radius: Float) = Path().apply {
        // From the point up to the head's sides, round over the top, back down.
        moveTo(at.x, at.y)
        cubicTo(at.x - radius * .35f, at.y - radius * .9f, head.x - radius, head.y + radius * .75f, head.x - radius, head.y)
        cubicTo(head.x - radius, head.y - radius * 1.33f, head.x + radius, head.y - radius * 1.33f, head.x + radius, head.y)
        cubicTo(head.x + radius, head.y + radius * .75f, at.x + radius * .35f, at.y - radius * .9f, at.x, at.y)
        close()
    }
    drawOval(Color.Black.copy(alpha = .22f), Offset(at.x - 6f * d, at.y - 2f * d), androidx.compose.ui.geometry.Size(12f * d, 4f * d))
    drawPath(drop(r + 2f * d), ring)
    drawPath(drop(r), tone.mark)
    // The flag: a pole and a small waving cloth.
    val pole = head + Offset(-3.4f * d, 5.2f * d)
    val top = head + Offset(-3.4f * d, -5.6f * d)
    drawLine(tone.onMark, pole, top, 1.6f * d, StrokeCap.Round)
    drawPath(Path().apply {
        moveTo(top.x, top.y)
        quadraticTo(top.x + 4f * d, top.y - 1.4f * d, top.x + 7.6f * d, top.y + .6f * d)
        lineTo(top.x + 6.6f * d, top.y + 3.4f * d)
        quadraticTo(top.x + 3.6f * d, top.y + 2.2f * d, top.x, top.y + 4.6f * d)
        close()
    }, tone.onMark)
}

/** The role's symbol in front of a planner field, the same as on the map (smaller). */
@Composable internal fun PlannerRoleSymbol(role: PlannerRole, number: Int, colors: PlannerRoleColors, modifier: Modifier = Modifier, size: Dp = 28.dp) {
    val measurer = rememberTextMeasurer()
    val ring = MaterialTheme.colorScheme.surface
    Canvas(modifier.size(size)) {
        val c = center
        when (role) {
            PlannerRole.START -> drawPlannerStart(c, colors.start, ring, scale = .92f, halo = .7f)
            PlannerRole.STOP -> drawPlannerStop(c, colors.stop, ring, number, measurer, scale = 1f)
            PlannerRole.DESTINATION -> drawPlannerDestination(c + Offset(0f, 12f * density), colors.destination, ring, scale = .86f)
        }
    }
}

/** The swap glyph of the turn-around knob: two arrows, up and down. */
internal fun DrawScope.drawSwapGlyph(at: Offset, size: Float, ink: Color) {
    val h = size * .5f; val tip = h * .55f; val gap = size * .26f; val w = 2f * density
    for ((x, up) in listOf(at.x - gap to true, at.x + gap to false)) {
        val from = if (up) at.y + h else at.y - h; val to = if (up) at.y - h else at.y + h
        val back = if (up) tip else -tip
        drawLine(ink, Offset(x, from), Offset(x, to), w, StrokeCap.Round)
        drawLine(ink, Offset(x, to), Offset(x - tip * .8f, to + back), w, StrokeCap.Round)
        drawLine(ink, Offset(x, to), Offset(x + tip * .8f, to + back), w, StrokeCap.Round)
    }
}

/** Used by tests: whether two colours are told apart by hue (not only by lightness). */
internal fun plannerHueDistance(a: Color, b: Color): Double {
    val ha = Hct.fromInt(a.toArgb()).hue; val hb = Hct.fromInt(b.toArgb()).hue
    val diff = kotlin.math.abs(ha - hb) % 360.0
    return minOf(diff, 360.0 - diff)
}
