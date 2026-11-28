// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.components.TimeRollers
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/**
 * Build 131 · "Jetzt abfahren" after changing only the hour: the minute roller ran through all minutes of the
 * difference. Now every roller turns only its own way back; an unchanged minute only rocks like a clockwork.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build131RewindTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** The minute values the roller shows, frame by frame, while it returns from [chosen] to now. */
    private fun minutesDuringRewind(chosen: (Long) -> Long): Pair<List<Int>, Int> {
        var time by mutableStateOf<Long?>(null)
        compose.setContent {
            OpenVTheme(AppSettings()) { Surface(Modifier.fillMaxSize()) { Column(Modifier.padding(16.dp)) { TimeRollers(time, { time = it }, {}, {}) } } }
        }
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        val now = System.currentTimeMillis()
        compose.runOnIdle { time = chosen(now) }
        compose.mainClock.advanceTimeBy(3_000); compose.waitForIdle()
        fun shown() = compose.onNodeWithTag("roller-minute").fetchSemanticsNode().config[SemanticsProperties.StateDescription].toInt()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { time = null }
        val seen = mutableListOf<Int>()
        repeat(120) { compose.mainClock.advanceTimeByFrame(); seen += shown() }
        compose.mainClock.autoAdvance = true
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        val nowMinute = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(transitZone).minute
        assertEquals("the minute ends on now", nowMinute, shown())
        return seen to nowMinute
    }

    @Test fun anUnchangedMinuteDoesNotRunThroughTheMinutes() {
        // Only the hour was turned (five hours later); the minute stays where it is and only rocks.
        val (seen, minute) = minutesDuringRewind { now -> now + 5 * 3_600_000L }
        assertTrue("minute values seen: ${seen.distinct()}", seen.all { Math.floorMod(it - minute, 60) <= 1 || Math.floorMod(minute - it, 60) <= 1 })
    }

    @Test fun aChangedMinuteTurnsOnlyItsOwnWayBack() {
        // Seven minutes and three hours later: the minute turns back seven values, not 187.
        val (seen, minute) = minutesDuringRewind { now -> now + 3 * 3_600_000L + 7 * 60_000L }
        val distance = seen.distinct().maxOf { minOf(Math.floorMod(it - minute, 60), Math.floorMod(minute - it, 60)) }
        assertTrue("minute values seen: ${seen.distinct()}", distance <= 8)
        assertTrue("it does turn back", seen.distinct().size >= 3)
    }
}
