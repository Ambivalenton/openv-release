// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.AppContrast
import dev.ambivalenton.openv.data.model.BriefStepKind
import dev.ambivalenton.openv.data.model.PinnedJourneyBrief
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.data.model.clockTime
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.HIGH_CONTRAST_TEXT_RATIO
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.appCorner
import dev.ambivalenton.openv.ui.theme.readableForeground
import kotlinx.coroutines.delay

private data class PinnedTime(val time: Long, val delayMinutes: Int = 0)

/** Give bursts of new estimates time to agree, with a bound on how long a changing estimate may be held. */
@Composable
private fun rememberPinnedTime(time: Long, delayMinutes: Int = 0): PinnedTime {
    val estimate = PinnedTime(Math.floorDiv(time, 60_000L) * 60_000L, delayMinutes)
    var shown by remember { mutableStateOf(estimate) }
    val latest by rememberUpdatedState(estimate)
    LaunchedEffect(estimate) {
        if (estimate != shown) {
            delay(2_400)
            shown = estimate
        }
    }
    LaunchedEffect(estimate != shown) {
        if (estimate != shown) {
            delay(12_000)
            shown = latest
        }
    }
    return shown
}

/** Uncertainty is shown promptly. A momentary exact forecast doesn't remove the marker. */
@Composable
private fun rememberPinnedApproximate(estimate: Boolean, now: Long): Boolean {
    var shown by remember { mutableStateOf(estimate) }
    var exactSince by remember { mutableStateOf<Long?>(null) }
    val start = if (estimate) null else exactSince?.coerceAtMost(now) ?: now
    val current = estimate || (shown && now - (start ?: now) < 8_000L)
    SideEffect {
        exactSince = start
        shown = current
    }
    return current
}

@Composable
internal fun ExpandedPinnedJourneyBrief(
    brief: PinnedJourneyBrief,
    accent: Color,
    arrivalColor: Color,
    now: Long,
) {
    val type = MaterialTheme.typography
    val scheme = MaterialTheme.colorScheme
    val departure = brief.kind == BriefStepKind.BOARD || brief.kind == BriefStepKind.WALK
    val action = when (brief.kind) {
        BriefStepKind.BOARD -> tr("Einsteigen")
        BriefStepKind.WALK -> tr("Zu Fuß zu")
        BriefStepKind.ALIGHT -> if (brief.next == null) tr("Aussteigen") else tr("Nächster Umstieg")
        BriefStepKind.ARRIVE -> tr("Ankunft")
    }
    val detail = listOfNotNull(
        brief.line.takeIf { it.isNotBlank() && brief.kind != BriefStepKind.WALK }?.let { line ->
            if (departure && brief.direction != null) tr("%1\$s Richtung %2\$s", line, brief.direction) else line
        },
        stopsLeft(brief),
        brief.finalWalkMinutes?.takeIf { brief.kind == BriefStepKind.ARRIVE }?.let { tr("dann %1\$s Min. zu Fuß", it) },
    )
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        brief.alert?.let { alert ->
            Surface(color = scheme.errorContainer, contentColor = scheme.onErrorContainer, shape = appCorner(12.dp)) {
                FittedText(alert, Modifier.padding(horizontal = 12.dp, vertical = 7.dp).testTag("card-alert"),
                    style = type.labelLarge, maxLines = 2)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(action, Modifier.testTag("card-action"), style = type.titleMedium, color = scheme.onSurfaceVariant)
            FittedText(brief.place, Modifier.fillMaxWidth().testTag("card-next-place"), style = type.headlineLarge,
                fontWeight = FontWeight.SemiBold, maxLines = 3)
            if (detail.isNotEmpty()) Text(detail.joinToString(" · "), Modifier.testTag("card-step-detail"),
                style = type.bodyMedium, color = scheme.onSurfaceVariant)
            if (brief.kind == BriefStepKind.BOARD) brief.platform?.let { platform ->
                FittedText(platform, Modifier.testTag("card-platform"), style = type.titleLarge, fontWeight = FontWeight.Bold,
                    color = scheme.primary)
            }
        }
        ExpandedPinnedClock(brief, departure, accent, now)
        brief.next?.let { OnwardBox(it, accent, expanded = true) }
        if (brief.kind != BriefStepKind.ARRIVE) {
            val arrival = rememberPinnedTime(brief.arrival, brief.arrivalChange)
            val approximate = rememberPinnedApproximate(brief.arrivalApproximate, now)
            FinalArrival(brief.copy(arrival = arrival.time, arrivalChange = arrival.delayMinutes, arrivalApproximate = approximate),
                arrivalColor, expanded = true)
        }
    }
}

@Composable
private fun ExpandedPinnedClock(brief: PinnedJourneyBrief, departure: Boolean, accent: Color, now: Long) {
    val estimate = rememberPinnedTime(brief.time, brief.delayMinutes)
    val approximate = rememberPinnedApproximate(brief.approximate, now)
    val settings = LocalAppSettings.current
    val calm = settings.reduceMotion
    val markerOpacity by animateFloatAsState(if (approximate) 1f else 0f,
        if (calm) snap() else tween(360), label = "arrival-confidence")
    val type = MaterialTheme.typography
    val scheme = MaterialTheme.colorScheme
    val ground = scheme.surfaceContainerHighest
    val minimumContrast = if (settings.readability.contrast == AppContrast.HIGH) HIGH_CONTRAST_TEXT_RATIO else 4.5
    val ink = Color(readableForeground(accent.toArgb().toLong(), ground.toArgb().toLong(), minimumContrast).toInt())
    val note = if (estimate.delayMinutes > 0) tr("+%1\$s Min.", estimate.delayMinutes)
        else if (departure) countdown(estimate.time, now).orEmpty() else ""
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("pinned-expanded-clock"),
        color = ground,
        shape = appCorner(20.dp),
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            // Reserve the confidence marker's space and expose it to TalkBack only when it applies.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                FittedText(if (departure) tr("Abfahrtszeit") else tr("Ankunftszeit"), Modifier.weight(1f),
                    color = scheme.onSurfaceVariant, style = type.labelLarge)
                val marker = if (approximate) Modifier.testTag("card-time-estimate") else Modifier.clearAndSetSemantics {}
                Text(tr("ca."), marker.graphicsLayer { alpha = markerOpacity },
                    style = type.labelLarge, color = scheme.onSurfaceVariant)
            }
            FittedText(clockTime(estimate.time), Modifier.fillMaxWidth().testTag("card-time"),
                style = type.displayLarge.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
            Text(note.ifEmpty { " " }, Modifier.testTag(if (estimate.delayMinutes > 0) "card-delay" else "card-time-note"),
                style = type.labelLarge, color = if (estimate.delayMinutes > 0) scheme.error else scheme.onSurfaceVariant)
        }
    }
}
