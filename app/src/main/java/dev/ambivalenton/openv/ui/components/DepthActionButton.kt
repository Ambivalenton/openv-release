// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.theme.LocalAppSettings

@Composable
internal fun DepthActionButton(onClick: () -> Unit, icon: Int, label: String) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val quiet = LocalAppSettings.current.reduceMotion
    val compression by animateFloatAsState(if (pressed) .88f else 1f,
        if (quiet) snap() else spring(dampingRatio = .54f, stiffness = 520f), label = "action-press")
    val tap = rememberIconTap(IconTapMotion.WIGGLE)
    Box(Modifier.size(48.dp).clip(CircleShape)
        .clickable(interaction, ripple(), role = Role.Button, onClickLabel = label) { tap.play(); onClick() }
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(44.dp).graphicsLayer { scaleX = compression; scaleY = compression }
            .background(scheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            DepthActionGlyph(icon, Modifier.iconTap(tap))
        }
    }
}

/** The same upper-left light and shaded depth as the swap arrow, using each glyph's existing silhouette. */
@Composable
internal fun DepthActionGlyph(icon: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    val dark = scheme.background.luminance() < .4f
    val glyph = painterResource(icon)
    Canvas(modifier.size(24.dp).drawWithCache {
        val shadow = ColorFilter.tint(lerp(accent, Color.Black, .68f).copy(alpha = if (dark) .48f else .26f))
        val base = ColorFilter.tint(lerp(accent, Color.Black, .39f))
        val mask = Paint()
        val light = Brush.linearGradient(
            listOf(lerp(accent, Color.White, .38f), accent, lerp(accent, Color.Black, .24f)),
            start = Offset.Zero, end = Offset(size.width, size.height))
        val face = Size(size.width, size.height)
        onDrawBehind {
            translate(.65.dp.toPx(), 1.65.dp.toPx()) { with(glyph) { draw(face, colorFilter = shadow) } }
            translate(.38.dp.toPx(), .85.dp.toPx()) { with(glyph) { draw(face, colorFilter = base) } }
            drawIntoCanvas { canvas ->
                canvas.saveLayer(Rect(Offset.Zero, face), mask)
                with(glyph) { draw(face) }
                drawRect(light, blendMode = BlendMode.SrcIn)
                canvas.restore()
            }
        }
    }) {}
}
