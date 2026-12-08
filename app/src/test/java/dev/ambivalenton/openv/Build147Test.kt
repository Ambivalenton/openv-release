// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.StateSerializer
import dev.ambivalenton.openv.ui.AppUiState
import dev.ambivalenton.openv.ui.AppViewModel
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.screens.*
import dev.ambivalenton.openv.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Build 147 · the still footprint trail, the settings' pictures, the overview's boxes and the liquid stay capsule. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build147LogicTest {
    /** The pace slider ends in the still trail; a new installation starts with it, saved settings keep their pace. */
    @Test fun theStillTrailIsTheLastStopAndTheFirstStart() {
        assertTrue(AppSettings().footprints.still)
        assertTrue(AppSettings().footprints.enabled)
        assertEquals(FOOTPRINT_STILL_STOP, AppSettings().footprints.sliderValue)
        // Settings saved by 1.2.2.4 have no "still": they keep the pace they had.
        val saved = StateSerializer.json.decodeFromString(AppSettings.serializer(), """{"footprints":{"speed":1.5,"path":"RANDOM","style":"SHOE","barScale":1.0}}""")
        assertFalse(saved.footprints.still)
        assertEquals(1.5f, saved.footprints.speed)
        // Every stop of the slider: dotted line, pace, still trail – and 200 % stays a pace.
        val p = FootprintPreferences(speed = .75f)
        assertEquals(0f, p.atSlider(0f).speed); assertFalse(p.atSlider(0f).enabled)
        assertEquals(2f, p.atSlider(2f).speed); assertFalse(p.atSlider(2f).still)
        assertTrue(p.atSlider(FOOTPRINT_STILL_STOP).still)
        assertEquals(.75f, p.atSlider(FOOTPRINT_STILL_STOP).speed)
        assertEquals(1.25f, p.atSlider(FOOTPRINT_STILL_STOP).atSlider(1.25f).speed)
        // Quiet mode keeps its own dotted line.
        assertFalse(initialQuietAppearance().footprints.enabled)
    }

    /** A coloured place or time stays on one line; a very long name may still break. */
    @Test fun colouredWordsStayTogether() {
        val part = AnnotatedString("Dortmund Hbf", listOf(AnnotatedString.Range(SpanStyle(color = Color.Red), 0, 12)))
        val kept = keptTogether(part)
        assertEquals("Dortmund Hbf", kept.text)
        assertEquals(part.spanStyles, kept.spanStyles)
        val long = AnnotatedString("Essen Hauptbahnhof Bussteig Süd 3")
        assertEquals(long.text, keptTogether(long).text)
    }

    /** The stay capsule is a plain capsule at rest and swells at both ends when open. */
    @Test fun theStayCapsuleSwellsAtItsEnds() {
        fun bounds(left: Float, right: Float) = stayCapsulePath(200f, 46f, 34f, left, right).getBounds()
        val rest = bounds(0f, 0f)
        assertEquals(6f, rest.top, .5f); assertEquals(40f, rest.bottom, .5f)
        val open = bounds(1f, 1f)
        // One end squeezed in by a tap: only that end shrinks back towards the body.
        assertEquals(0f, bounds(0f, 1f).top, .5f)
        assertEquals(0f, open.top, .5f); assertEquals(46f, open.bottom, .5f)
        assertEquals(0f, open.left, .5f); assertEquals(200f, open.right, .5f)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build147UiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun snapshot(): Bitmap {
        lateinit var bitmap: Bitmap
        compose.runOnUiThread {
            val v = compose.activity.window.decorView
            bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(bitmap))
        }
        return bitmap
    }
    private fun save(name: String) {
        if (System.getenv("OPENV_SHOTS") == null) return
        val f = File("../audit/b147/$name.png"); f.parentFile!!.mkdirs(); f.outputStream().use { snapshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun settle(ms: Long = 1_600) { repeat((ms / 400).toInt()) { compose.mainClock.advanceTimeBy(400); compose.waitForIdle() } }

    /** Every menu tile has its picture; the design page leaves more air between its frames. */
    @Test fun settingsMenusShowTheirPictures() {
        compose.mainClock.autoAdvance = false
        val vm = (RuntimeEnvironment.getApplication() as OpenVApp).koin.get<AppViewModel>()
        var theme by mutableStateOf(AppTheme.CLASSIC_LIGHT)
        val navigation = SettingsNavigationState()
        compose.setContent {
            val settings = AppSettings(appTheme = theme)
            val state = AppUiState(store = StoredState(settings = settings), ready = true)
            OpenVTheme(settings) { Surface { SettingsScreen(state, vm, navigation) } }
        }
        settle()
        for (page in SettingsPage.ROOT.children)
            compose.onNodeWithTag("settings-glyph-${page.name}", useUnmergedTree = true).assertExists()
        save("settings-root-light")
        // Build 170: the builder and the gestures live under "Bedienung & Modi".
        compose.runOnIdle { navigation.open(SettingsPage.MODES) }; settle()
        for (page in listOf(SettingsPage.BUILDER, SettingsPage.MODES_MORE))
            compose.onNodeWithTag("settings-glyph-${page.name}", useUnmergedTree = true).assertExists()
        compose.runOnIdle { navigation.open(SettingsPage.ROOT) }; settle()
        for (next in listOf(AppTheme.NORDIC_ICE, AppTheme.TRAIL_NIGHT)) { compose.runOnIdle { theme = next }; settle(); save("settings-root-${next.name.lowercase()}") }
        compose.runOnIdle { navigation.open(SettingsPage.TRAVEL) }; settle()
        for (page in listOf(SettingsPage.SEARCH, SettingsPage.SEARCH_PRIORITY, SettingsPage.WALKING))
            compose.onNodeWithTag("settings-glyph-${page.name}", useUnmergedTree = true).assertExists()
        save("settings-travel")
        compose.runOnIdle { navigation.open(SettingsPage.DESIGN) }; settle()
        save("settings-design")
        // Midway through the loop the pictures have moved on – and with quiet mode they stand still.
        compose.runOnIdle { navigation.open(SettingsPage.ROOT) }; settle(); compose.mainClock.advanceTimeBy(2_400); compose.waitForIdle()
        save("settings-root-later")
    }

    /** The overview's sentences lie in boxes like its cards; the coloured words stay together. */
    @Test fun overviewSentencesLieInBoxes() {
        compose.mainClock.autoAdvance = false
        var theme by mutableStateOf(AppTheme.CLASSIC_LIGHT)
        val story = listOf(OverviewTextPart("Nächste Fahrt auf deinem Heimweg: ab "),
            OverviewTextPart("Dortmund Hbf", OverviewEmphasis.PLACE, OverviewTextRole.ORIGIN_PLACE), OverviewTextPart(" um "),
            OverviewTextPart("13:18 Uhr", OverviewEmphasis.TIME, OverviewTextRole.DEPARTURE_TIME), OverviewTextPart(" nach "),
            OverviewTextPart("Hause", OverviewEmphasis.PLACE), OverviewTextPart(", Ankunft "),
            OverviewTextPart("14:00 Uhr", OverviewEmphasis.TIME), OverviewTextPart(". Du steigst an "),
            OverviewTextPart("Gleis 6", OverviewEmphasis.VALUE, OverviewTextRole.BOARDING_PLATFORM), OverviewTextPart(" ein."))
        val short = listOf(OverviewTextPart("Zur "), OverviewTextPart("Arbeit", OverviewEmphasis.PLACE), OverviewTextPart(" fährst du um "),
            OverviewTextPart("7:42 Uhr", OverviewEmphasis.TIME), OverviewTextPart(" ab "), OverviewTextPart("Recklinghausen Hbf", OverviewEmphasis.PLACE),
            OverviewTextPart(" und bist um "), OverviewTextPart("8:15 Uhr", OverviewEmphasis.TIME), OverviewTextPart(" da."))
        compose.setContent {
            OpenVTheme(AppSettings(appTheme = theme)) {
                Box(Modifier.fillMaxSize().appThemeBackground()) {
                    Column(Modifier.padding(24.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        for ((i, parts) in listOf(story, short).withIndex()) OverviewStoryBox(Modifier.testTag("box-$i")) { ground ->
                            OverviewStoryText(overviewAnnotatedString(parts, Color(0xFF2E7D6B), mutedAccent = Color(0xFF6D8F86)), parts,
                                MaterialTheme.typography.bodyLarge.copy(fontSize = OVERVIEW_BODY_SIZE, lineHeight = OVERVIEW_LINE_HEIGHT),
                                MaterialTheme.colorScheme.onSurface, Modifier.fillMaxWidth().testTag("story-$i"), sweep = false, ground = ground, boxed = true)
                        }
                    }
                }
            }
        }
        for (next in listOf(AppTheme.CLASSIC_LIGHT, AppTheme.CLASSIC_DARK, AppTheme.NORDIC_ICE, AppTheme.TRAIL_NIGHT)) {
            compose.runOnIdle { theme = next }; settle(1_200)
            compose.onNodeWithTag("box-0").assertExists()
            assertEquals(1, compose.onAllNodesWithText("13:18 Uhr", substring = true).fetchSemanticsNodes().size)
            save("overview-${next.name.lowercase()}")
        }
    }

    /** The pace preview shows the same wave as the timeline when its footprints are off. */
    @Test fun footprintsLieStillByDefault() {
        compose.mainClock.autoAdvance = false
        var prints by mutableStateOf(AppSettings().footprints)
        compose.setContent {
            OpenVTheme(AppSettings(footprints = prints)) { Surface { Column(Modifier.padding(16.dp)) {
                Box(Modifier.size(60.dp, 260.dp)) { WalkingFootprintTrack(MaterialTheme.colorScheme.primary, Modifier.fillMaxSize(), "test") }
                FootprintControls(AppSettings(footprints = prints)) { change -> prints = change(AppSettings(footprints = prints)).footprints }
            } } }
        }
        settle(800)
        // The track and the slider's own preview.
        compose.onAllNodesWithTag("walking-still-trail", useUnmergedTree = true).assertCountEquals(2)
        compose.onNodeWithTag("footprint-speed-label", useUnmergedTree = true).assertTextEquals("Feste Spur · ohne Bewegung")
        save("footprints-still")
        compose.runOnIdle { prints = prints.atSlider(0f) }; settle(800)
        compose.onAllNodesWithTag("walking-static-dots", useUnmergedTree = true).assertCountEquals(1)
        compose.onAllNodesWithTag("footprint-wave-preview", useUnmergedTree = true).assertCountEquals(1)
        compose.runOnIdle { prints = prints.atSlider(1f) }; settle(800)
        compose.onAllNodesWithTag("walking-still-trail", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithTag("walking-static-dots", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithTag("footprint-wave-preview", useUnmergedTree = true).assertCountEquals(0)
    }

    /** The stay capsule sits in the middle; open, its "−" and "+" swell its ends and a tap squeezes them. */
    @Test fun theStayCapsuleIsCentredAndSwells() {
        compose.mainClock.autoAdvance = false
        val essen = Location("Essen Hbf", "de:05113:9289", 51.4513, 7.0135, "VRR", LocationKind.STOP)
        val herne = Location("Herne Bf", "de:05916:7501", 51.5432, 7.2193, "VRR", LocationKind.STOP)
        val bochum = Location("Bochum Hbf", "de:05911:5212", 51.4785, 7.2232, "VRR", LocationKind.STOP)
        var route by mutableStateOf(listOf(PlannerPlace(1, essen), PlannerPlace(3, herne), PlannerPlace(2, bochum)))
        val requesters = mutableMapOf<Long, FocusRequester>()
        compose.setContent {
            OpenVTheme(AppSettings(quietMode = false)) { Surface { Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                PlannerRouteEditor(route, { route = it }, { 9L }, { _, id -> requesters.getOrPut(id) { FocusRequester() } },
                    optimized = { it },
                    field = { slot, m ->
                        Surface(m.height(64.dp).focusRequester(slot.focusRequester).focusable(), shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Box(Modifier.padding(16.dp)) { Text(slot.entry.place?.name ?: "Ziel") }
                        }
                    })
            } } }
        }
        settle()
        val field = compose.onNodeWithText("Herne Bf").fetchSemanticsNode().boundsInRoot
        val capsule = compose.onNodeWithTag("planner-stay-1").fetchSemanticsNode().boundsInRoot
        // Centred like the plus buttons on the seams between the fields.
        val seam = compose.onAllNodesWithContentDescription("Zwischenstopp hier einfügen").fetchSemanticsNodes().first().boundsInRoot
        assertEquals(seam.center.x, capsule.center.x, 2f)
        assertTrue(capsule.top < field.bottom + 40f)
        save("stay-closed")
        compose.onNodeWithTag("planner-stay-1").performClick(); settle(800)
        save("stay-open")
        compose.onNodeWithTag("planner-stay-more-1").performClick()
        compose.mainClock.advanceTimeBy(48); compose.waitForIdle()
        save("stay-squeezed")
        settle(800)
        assertEquals(5f, route[1].stayMinutes)
        save("stay-five")
    }
}
