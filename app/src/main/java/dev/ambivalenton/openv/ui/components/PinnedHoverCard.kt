// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.appCorner

/**
 * Without the navigation pill the pinned journey floats in its place: the
 * next step, its stop, its time and the progress in one compact card. A tap opens the companion,
 * the cross ends it (after the usual question). Times come from the same state as the companion.
 *
 * Build 137 · [docked]: the overview is hidden in the "App-Baukasten" while the pill is there. The card then rests
 * on top of the pill, exactly as high as the pill's own box (one line each for the step and the stop), and floats
 * with it; the pill below keeps clear of the system bar.
 */
@Composable fun PinnedHoverCard(state: PinnedJourneyState, onOpen: () -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier,
    docked: Boolean = false) {
    val session = state.session ?: return
    val now = rememberJourneyNow(); val t = MaterialTheme.typography; val scheme = MaterialTheme.colorScheme
    val focus = assistantDisplayFocus(state, now) ?: return
    val (nextPlace, railName) = pinnedStopLabel(focus, session.trip)
    val outer = if (docked) modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 6.dp)
        else modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 10.dp, vertical = PillNavigationPadding)
    Box(outer) {
        AppCard(onClick = onOpen, modifier = Modifier.fillMaxWidth()
            .then(if (docked) Modifier.height(PillNavigationBox) else Modifier.heightIn(min = PillNavigationBox)).testTag("pinned-hover-card"),
            shape = appCorner(42.dp), colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)) {
            Row(Modifier.fillMaxWidth().then(if (docked) Modifier.fillMaxHeight() else Modifier.heightIn(min = PillNavigationBox))
                .padding(start = 22.dp, end = 6.dp, top = if (docked) 6.dp else 8.dp, bottom = if (docked) 6.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = if (docked) Arrangement.Center else Arrangement.Top) {
                    PinnedTextSlot(focus.heading(), t.titleSmall.copy(fontWeight = FontWeight.SemiBold), tag = "hover-action", grow = !docked)
                    PinnedTextSlot(nextPlace, if (docked) t.bodySmall else t.bodyMedium, tag = "hover-next-place",
                        grow = !railName && !docked, fitRail = railName)
                    val alert = state.alert?.takeIf { state.status != PinnedTrackingStatus.PAUSED }
                    val brief = remember(session, focus, now / 10_000, alert) { pinnedJourneyBrief(session, focus, now, alert) }
                    JourneyWave(focus.progress, pinnedWaveMood(session, focus, brief, state.status, alert != null, now),
                        Modifier.fillMaxWidth().padding(top = if (docked) 2.dp else 4.dp).then(if (docked) Modifier.height(12.dp) else Modifier)
                            .semantics { contentDescription = tr("Reisefortschritt") })
                }
                Column(Modifier.width(76.dp).padding(start = 8.dp), horizontalAlignment = Alignment.End) {
                    PinnedTextSlot(clockTime(focus.nextTime), t.titleLarge.copy(fontWeight = FontWeight.Bold), color = scheme.primary, tag = "hover-time")
                    PinnedTextSlot(focus.delay.orEmpty(), t.labelSmall, color = scheme.error, tag = "hover-delay")
                }
                IconButton(onRemove, Modifier.size(44.dp).testTag("hover-remove")) { AppIcon(R.drawable.ic_close, tr("Reisebegleiter beenden")) }
            }
        }
    }
}
