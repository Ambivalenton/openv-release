// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.PlatformChange
import dev.ambivalenton.openv.localization.tr

/*
 * Build 154 · how a changed platform looks: the amber of the notice band (never the red of delays), a small switch-track
 * symbol and the words. In the bar a compact plaque ("⇄ 5"), in the timeline and at transfers a tag ("Gleiswechsel ·
 * statt 3"). TalkBack always hears the whole sentence ("Gleiswechsel bei der Abfahrt: jetzt Gleis 5 statt 3").
 */

/** Dark ink on the amber of [NOTICE_MARK_COLOR] (contrast above 7:1). */
internal val PLATFORM_CHANGE_INK = Color(0xFF2A1800)

/** "⇄": one arrow over to the new platform, one back from the old one – readable even at 12 dp. */
@Composable fun PlatformSwitchGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height; val stroke = (w * .12f).coerceAtLeast(1.3f); val head = w * .24f
        val top = h * .32f; val bottom = h * .7f
        drawLine(color, Offset(w * .1f, top), Offset(w * .88f, top), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * .88f, top), Offset(w * .88f - head, top - head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * .88f, top), Offset(w * .88f - head, top + head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * .9f, bottom), Offset(w * .12f, bottom), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * .12f, bottom), Offset(w * .12f + head, bottom - head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * .12f, bottom), Offset(w * .12f + head, bottom + head), stroke, StrokeCap.Round)
    }
}

/** The plaque on a bar: switch symbol and the new platform's value, e.g. "⇄ 5". Decorative for TalkBack (the bar says it). */
@Composable fun PlatformChangeBadge(change: PlatformChange, modifier: Modifier = Modifier, height: Dp = 18.dp) {
    Row(modifier.clearAndSetSemantics {}.testTag("platform-change-badge-${change.segmentIndex}-${change.call.name.lowercase()}")
        .background(NOTICE_MARK_COLOR, RoundedCornerShape(50)).padding(horizontal = 5.dp).height(height),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        PlatformSwitchGlyph(PLATFORM_CHANGE_INK, Modifier.size(height * .62f))
        Text(dev.ambivalenton.openv.data.model.platformValue(change.now), color = PLATFORM_CHANGE_INK, maxLines = 1,
            overflow = TextOverflow.Clip, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

/** The tag in the timeline and at transfers: "Gleiswechsel · statt 3". */
@Composable fun PlatformChangeTag(change: PlatformChange, modifier: Modifier = Modifier) {
    Row(modifier.semantics { contentDescription = change.sentence }.testTag("platform-change-${change.segmentIndex}-${change.call.name.lowercase()}")
        .background(NOTICE_MARK_COLOR, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PlatformSwitchGlyph(PLATFORM_CHANGE_INK, Modifier.size(14.dp))
        Text(tr("Gleiswechsel · statt %1\$s", change.shownBefore), color = PLATFORM_CHANGE_INK,
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.clearAndSetSemantics {})
    }
}
