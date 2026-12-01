// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.screens.*
import dev.ambivalenton.openv.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Build 153 · "Nachtadel", backgrounds per half in saved themes, a scrollable "Tag & Nacht" and free colour drops. */
class Build153LogicTest {
    private val houses = listOf(AppTheme.NOCTURNE_ROSE, AppTheme.NOCTURNE_SALON, AppTheme.NOCTURNE_CROWN, AppTheme.NOCTURNE_SIGIL,
        AppTheme.NOCTURNE_MIRROR, AppTheme.NOCTURNE_UNDERCITY, AppTheme.NOCTURNE_BARRICADE, AppTheme.NOCTURNE_WOLF,
        AppTheme.NOCTURNE_ABYSS, AppTheme.NOCTURNE_ASYLUM)

    private fun contrast(a: Long, b: Long): Double {
        val la = spreadLuminance(a and 0xffffffffL); val lb = spreadLuminance(b and 0xffffffffL)
        return (maxOf(la, lb) + .05) / (minOf(la, lb) + .05)
    }

    /** Ten houses at the very end of "Prunk & Feste", each with a language, a font and colours of its own. */
    @Test fun theNightNobilityIsTheLastCollection() {
        val grouped = groupedAppThemes()
        assertEquals(AppThemeGroup.NOCTURNE, grouped.last().first)
        assertEquals(DesignSection.SPLENDID, AppThemeGroup.NOCTURNE.section)
        assertEquals(houses, grouped.last().second)
        assertTrue(houses.any { it.dark } && houses.any { !it.dark })
        assertTrue("several building styles", houses.map { it.language }.distinct().size >= 7)
        assertEquals(houses.size, houses.map { it.defaultColors() }.distinct().size)
        assertEquals(houses.size, houses.map { it.headFont to it.bodyFont }.distinct().size)
        houses.forEach {
            assertNotNull(it.name, dev.ambivalenton.openv.localization.englishStrings[it.titleKey])
            assertNotNull(it.name, dev.ambivalenton.openv.localization.englishStrings[it.detailKey])
            assertTrue(it.name, contrast(it.accent, it.surface) >= 4.5)
            assertTrue(it.name, contrast(it.secondary, it.surface) >= 4.5)
            assertEquals(10, appColorFamily(it).colors.size)
        }
        // No term of the universe it is drawn from appears in a name or description.
        val words = houses.flatMap { listOf(it.titleKey, it.detailKey) } + AppThemeGroup.NOCTURNE.titleKey + AppThemeGroup.NOCTURNE.description
        listOf("Vampir", "Maskerade", "Masquerade", "Camarilla", "Sabbat", "Toreador", "Ventrue", "Tremere", "Malkav", "Nosferatu",
            "Brujah", "Gangrel", "Lasombra", "Elysium", "Kainskind", "Kindred").forEach { term ->
            assertTrue(term, words.none { it.contains(term, ignoreCase = true) })
        }
        // The broken mirror lies over shards of light; the collection brings its own motifs.
        assertEquals(GlassField.SHARDS, AppTheme.NOCTURNE_MIRROR.glassField)
        assertTrue(featuredWallpaperMotifs(AppThemeGroup.NOCTURNE).first().group == AppThemeGroup.NOCTURNE)
        // Day and night find their counterpart inside the collection.
        assertEquals(AppTheme.NOCTURNE_SALON, counterpartTheme(AppTheme.NOCTURNE_ROSE, night = false))
        assertEquals(AppTheme.NOCTURNE_ROSE, counterpartTheme(AppTheme.NOCTURNE_SALON, night = true))
    }

    /** A saved theme keeps the day and the night background; older themes keep the backgrounds shown now. */
    @Test fun savedThemesCarryBothBackgrounds() {
        val day = WallpaperSettings().showingMotif("paper-moon")
        val night = WallpaperSettings().showingMotif("blood-moon")
        val settings = AppSettings().withWallpaper(false) { day }.withWallpaper(true) { night }
        val design = settings.personalDesign(AppLogo.ORIGINAL)
        assertEquals(day, design.dayNight!!.dayWallpaper); assertEquals(night, design.dayNight!!.nightWallpaper)
        // Applied elsewhere, both come back, each in its own half.
        val other = AppSettings().withWallpaper(false) { WallpaperSettings().showingPlain() }
        val applied = other.withPersonalDesign(design)
        assertEquals(day, applied.wallpaperFor(false)); assertEquals(night, applied.wallpaperFor(true))
        assertTrue(design.matches(applied.personalDesign(AppLogo.ORIGINAL)))
        // A theme saved before Build 153 has no backgrounds: the current ones stay, and it still counts as shown.
        val older = design.copy(dayNight = design.dayNight!!.copy(dayWallpaper = null, nightWallpaper = null))
        val kept = other.withPersonalDesign(older)
        assertEquals(other.wallpaperFor(false), kept.wallpaperFor(false))
        assertTrue(older.matches(kept.personalDesign(AppLogo.ORIGINAL)))
        // Pictures a theme still shows are known, so they are not deleted while the theme exists.
        val photo = AppSettings().withWallpaper(true) { it.showingPicture("wall-7.jpg") }.personalDesign(AppLogo.ORIGINAL)
        assertEquals(setOf("wall-7.jpg"), photo.wallpaperPictureNames())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build153UiTest {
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
        val f = File("../audit/b153/$name.png"); f.parentFile!!.mkdirs(); f.outputStream().use { snapshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun settle(ms: Long = 1_200) { repeat((ms / 400).toInt()) { compose.mainClock.advanceTimeBy(400); compose.waitForIdle() } }

    private val story = listOf(OverviewTextPart("Heimwärts: Um "), OverviewTextPart("23:31 Uhr", OverviewEmphasis.TIME, OverviewTextRole.DEPARTURE_TIME),
        OverviewTextPart(" fährt deine Verbindung ab "), OverviewTextPart("Düsseldorf Hbf", OverviewEmphasis.PLACE, OverviewTextRole.ORIGIN_PLACE),
        OverviewTextPart(" nach "), OverviewTextPart("Hause", OverviewEmphasis.PLACE), OverviewTextPart(". Du steigst an "),
        OverviewTextPart("Gleis 13", OverviewEmphasis.VALUE, OverviewTextRole.BOARDING_PLATFORM), OverviewTextPart(" ein."))

    /** Every house of "Nachtadel" renders: its ground, a boxed sentence, a card, buttons and the navigation pill. */
    @Test fun theTenHousesRender() {
        compose.mainClock.autoAdvance = false
        var theme by mutableStateOf(AppTheme.NOCTURNE_ROSE)
        compose.setContent {
            OpenVTheme(AppSettings(appTheme = theme)) {
                val frost = rememberFrostSource(remember { mutableFloatStateOf(0f) })
                CompositionLocalProvider(LocalFrostSource provides frost) {
                    Box(Modifier.fillMaxSize().appThemeBackground(capture = true)) {
                        Column(Modifier.padding(22.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            Text(theme.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag("title"))
                            Text(theme.description, style = MaterialTheme.typography.bodyMedium)
                            OverviewStoryBox { ground ->
                                OverviewStoryText(overviewAnnotatedString(story, MaterialTheme.colorScheme.primary, mutedAccent = MaterialTheme.colorScheme.secondary), story,
                                    MaterialTheme.typography.bodyLarge.copy(fontSize = OVERVIEW_BODY_SIZE, lineHeight = OVERVIEW_LINE_HEIGHT),
                                    MaterialTheme.colorScheme.onSurface, Modifier.fillMaxWidth(), sweep = false, ground = ground, boxed = true)
                            }
                            AppCard(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(20.dp)) {
                                    Text("S1 · Dortmund Hbf", style = MaterialTheme.typography.titleMedium)
                                    Text("23:14 · Gleis 8", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ThemedButton({}) { Text("Suchen") }
                                ThemedOutlinedButton({}) { Text("Abfahrten") }
                            }
                        }
                        Box(Modifier.align(Alignment.BottomCenter)) {
                            CompositionLocalProvider(LocalFrostAbove provides true) {
                                FrostedLayer(pane = .84f) {
                                    val pager = androidx.compose.foundation.pager.rememberPagerState { 3 }
                                    ExpressivePillNavigation(pager, listOf(PillDestination("Suchen", R.drawable.ic_search),
                                        PillDestination("Abfahrten", R.drawable.ic_train), PillDestination("Übersicht", R.drawable.ic_overview)), null) {}
                                }
                            }
                        }
                    }
                }
            }
        }
        for (next in AppTheme.entries.filter { appThemeGroup(it) == AppThemeGroup.NOCTURNE }) {
            compose.runOnIdle { theme = next }
            settle()
            compose.onNodeWithTag("title").assertTextEquals(next.title)
            // The sentence stays one readable text for TalkBack.
            assertEquals(1, compose.onAllNodesWithText("23:31 Uhr", substring = true).fetchSemanticsNodes().size)
            save("house-${next.name.lowercase()}")
        }
    }

    /** With the sun deciding, "Tag ab" and "Nacht ab" are disabled – and a swipe that starts on them scrolls the page. */
    @Test fun aSwipeOnTheDayAndNightTimesScrolls() {
        var settings by mutableStateOf(AppSettings(dayNight = DayNightSettings(schedule = DayNightSchedule.SUN)))
        val place = Location("Bochum Hbf", "de:05911:5212", 51.4785, 7.2232, "VRR", LocationKind.STOP)
        compose.setContent {
            OpenVTheme(settings) { Surface {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).testTag("page")) {
                    Spacer(Modifier.height(500.dp))
                    DayNightFrame(settings, { change -> settings = change(settings) }, place)
                    Spacer(Modifier.height(1200.dp))
                }
            } }
        }
        compose.onNodeWithTag("day-night-day-start").performScrollTo().assertIsNotEnabled()
        val before = compose.onNodeWithTag("day-night-day-start").fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithTag("day-night-day-start").performTouchInput { swipeUp(startY = centerY, endY = centerY - 300f, durationMillis = 300) }
        compose.waitForIdle()
        val after = compose.onNodeWithTag("day-night-day-start").fetchSemanticsNode().boundsInRoot.top
        assertTrue("page scrolled ($before → $after)", after < before - 100f)
        // Times apply: the buttons are active again, and a swipe still scrolls instead of opening the clock.
        compose.runOnIdle { settings = settings.copy(dayNight = settings.dayNight.copy(schedule = DayNightSchedule.TIMES)) }
        compose.onNodeWithTag("day-night-night-start").performScrollTo().assertIsEnabled()
        val top = compose.onNodeWithTag("day-night-night-start").fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithTag("day-night-night-start").performTouchInput { swipeUp(startY = centerY, endY = centerY - 300f, durationMillis = 300) }
        compose.waitForIdle()
        assertTrue(compose.onNodeWithTag("day-night-night-start").fetchSemanticsNode().boundsInRoot.top < top - 100f)
        compose.onAllNodes(isDialog()).assertCountEquals(0)
    }

    /** The background frame has no day/night switch of its own; the colour drops of the studio are never cut off. */
    @Test fun theBackgroundFrameFollowsTheHalfShownAndTheDropsFit() {
        compose.mainClock.autoAdvance = false
        var settings by mutableStateOf(AppSettings(appTheme = AppTheme.NOCTURNE_ASYLUM))
        compose.setContent {
            OpenVTheme(settings) {
                CompositionLocalProvider(LocalAppOverlay provides remember { AppOverlayState() }) {
                    AppOverlayHost(LocalAppOverlay.current!!, Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().appThemeBackground()) {
                            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                                WallpaperFrame(settings) { target, change -> settings = settings.withWallpaper(target, change) }
                            }
                        }
                    }
                }
            }
        }
        settle()
        compose.onNodeWithTag("wallpaper-phase").assertTextEquals("Nacht-Design")
        compose.onAllNodesWithTag("wallpaper-phase-day").assertCountEquals(0)
        compose.onNodeWithTag("wallpaper-tab-colors").performClick(); settle()
        compose.onNodeWithTag("wallpaper-field-open").performClick(); settle()
        save("studio")
        val strip = compose.onNodeWithTag("studio-brushes").fetchSemanticsNode().boundsInRoot
        val first = compose.onAllNodes(hasTestTag("studio-brushes")).onFirst().onChildren().onFirst().fetchSemanticsNode().boundsInRoot
        // The chosen (lifted) first drop keeps clear of the strip's left edge.
        assertTrue("first drop $first inside $strip", first.left - strip.left >= 8f)
    }
}
