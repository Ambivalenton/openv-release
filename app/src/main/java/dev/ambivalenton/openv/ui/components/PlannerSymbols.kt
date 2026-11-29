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

/*
 * Build 137 · one family of map symbols, each role with its own shape (so they are told apart without colour too):
 * the start a ring around a core, a stop a soft square with its number, the destination a soft diamond standing on
 * its point with a diamond core (the start's ring, turned). All sit in a light rim with a soft shadow below.
 */

/** How far above its point the destination's diamond is centred (dp at scale 1). */
internal const val DESTINATION_HEAD_LIFT = 11f

/** The start: a ring in the role's colour around a core, with a soft halo. [halo] is the strength of the glow. */
internal fun DrawScope.drawPlannerStart(at: Offset, tone: PlannerRoleTone, ring: Color, scale: Float = 1f, halo: Float = 1f) {
    if (scale <= .01f) return
    val d = density * scale
    drawCircle(tone.mark.copy(alpha = .2f * halo), 15.5f * d, at)
    drawCircle(Color.Black.copy(alpha = .16f), 9.8f * d, at + Offset(0f, 1.3f * density))
    drawCircle(ring, 9.8f * d, at)
    drawCircle(tone.mark, 7.6f * d, at)
    drawCircle(ring, 4.4f * d, at)
    drawCircle(tone.mark, 2.5f * d, at)
}

/** A soft square, [side] wide with corners of [corner], centred on [at] and turned by [turn] degrees. */
private fun softSquare(at: Offset, side: Float, corner: Float, turn: Float = 0f) = Path().apply {
    addRoundRect(androidx.compose.ui.geometry.RoundRect(at.x - side / 2f, at.y - side / 2f, at.x + side / 2f, at.y + side / 2f,
        androidx.compose.ui.geometry.CornerRadius(corner, corner)))
    if (turn != 0f) transform(androidx.compose.ui.graphics.Matrix().apply {
        translate(at.x, at.y); rotateZ(turn); translate(-at.x, -at.y) })
}

/** A stop: a soft square in the role's colour with its number. */
internal fun DrawScope.drawPlannerStop(at: Offset, tone: PlannerRoleTone, ring: Color, number: Int, measurer: TextMeasurer,
    scale: Float = 1f) {
    if (scale <= .01f) return
    val d = density * scale
    drawPath(softSquare(at + Offset(0f, 1.3f * density), 19.6f * d, 6.6f * d), Color.Black.copy(alpha = .15f))
    drawPath(softSquare(at, 19.6f * d, 6.6f * d), ring)
    drawPath(softSquare(at, 15.6f * d, 4.8f * d), tone.mark)
    if (number > 0 && scale > .4f) {
        val text = measurer.measure(number.toString(), TextStyle(color = tone.onMark, fontSize = (10.5f * scale).sp, fontWeight = FontWeight.Bold))
        drawText(text, topLeft = at - Offset(text.size.width / 2f, text.size.height / 2f))
    }
}

/**
 * The destination: a soft diamond standing on its point at [at] – the start's ring and core, turned into a diamond –
 * with a small shadow on the ground. It grows from its point.
 */
internal fun DrawScope.drawPlannerDestination(at: Offset, tone: PlannerRoleTone, ring: Color, scale: Float = 1f) {
    if (scale <= .01f) return
    val d = density * scale
    val head = at - Offset(0f, DESTINATION_HEAD_LIFT * d)
    drawOval(Color.Black.copy(alpha = .2f), Offset(at.x - 5.5f * d, at.y - 1.6f * d), androidx.compose.ui.geometry.Size(11f * d, 3.4f * d))
    drawPath(softSquare(head, 19.4f * d, 5.6f * d, 45f), ring)
    drawPath(softSquare(head, 15.4f * d, 4f * d, 45f), tone.mark)
    drawPath(softSquare(head, 8.2f * d, 2.2f * d, 45f), ring)
    drawPath(softSquare(head, 4.4f * d, 1.2f * d, 45f), tone.mark)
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
            PlannerRole.DESTINATION -> drawPlannerDestination(c + Offset(0f, DESTINATION_HEAD_LIFT * density * .9f), colors.destination, ring, scale = .9f)
        }
    }
}

/** The swap glyph of the turn-around knob: two arrows, up and down. */
internal fun DrawScope.drawSwapGlyph(at: Offset, size: Float, ink: Color) {
    // Build 137: slimmer strokes and shorter heads – plain and calm.
    val h = size * .46f; val tip = h * .48f; val gap = size * .24f; val w = 1.6f * density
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
