// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.screens.OverviewStoryText
import dev.ambivalenton.openv.ui.screens.overviewAnnotatedString
import dev.ambivalenton.openv.ui.screens.overviewMarks
import dev.ambivalenton.openv.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Build 141 · backgrounds of one's own, "Lichtspuren", the overview's sentences and the favourites' symbol size. */
class Build141LogicTest {
    private val trails = listOf(AppTheme.TRAIL_NIGHT, AppTheme.TRAIL_TUNNEL, AppTheme.TRAIL_STAGE, AppTheme.TRAIL_MORNING,
        AppTheme.TRAIL_HALL, AppTheme.TRAIL_SUN)

    private fun contrast(a: Color, b: Color): Double {
        val la = spreadLuminance(a.toArgb().toLong() and 0xffffffffL); val lb = spreadLuminance(b.toArgb().toLong() and 0xffffffffL)
        return (maxOf(la, lb) + .05) / (minOf(la, lb) + .05)
    }

    @Test fun lightTrailsAreAGlassCollectionOfItsOwn() {
        val shown = groupedAppThemes().first { it.first == AppThemeGroup.TRAILS }.second
        assertEquals(trails, shown)
        shown.forEach {
            assertEquals(it.name, DesignLanguage.GLASS, it.language)
            assertTrue(it.name, it.glassField.lit && it.glassField.drifts && it.frostedCards)
            assertNotNull(it.name, dev.ambivalenton.openv.localization.englishStrings[it.titleKey])
            assertNotNull(it.name, dev.ambivalenton.openv.localization.englishStrings[it.detailKey])
            assertTrue(it.name, contrast(Color(it.accent), Color(it.surface)) >= 4.5)
        }
        assertEquals(setOf(GlassField.TRAILS, GlassField.TUNNEL, GlassField.BEAMS), shown.map { it.glassField }.toSet())
        assertEquals(3, shown.count { it.dark })
        val modern = DesignSection.MODERN.groups
        assertEquals(modern.indexOf(AppThemeGroup.FROST) + 1, modern.indexOf(AppThemeGroup.TRAILS))
        // The earlier glass follows the pages too now, but keeps its plain edges.
        assertTrue(AppTheme.NORDIC_ICE.glassField.drifts)
        assertFalse(AppTheme.NORDIC_ICE.glassField.lit)
    }

    @Test fun backgroundsSwitchAndForgetOldPictures() {
        var paper = WallpaperSettings()
        assertFalse(paper.active)
        for (i in 1..8) paper = paper.showingPicture("wall-$i.jpg")
        assertEquals(WALLPAPER_MAX_PICTURES, paper.gallery.size)
        assertEquals("wall-8.jpg", paper.image); assertTrue(paper.hasImage)
        // Switching to a gradient keeps the picture one tap away.
        val gradient = paper.showingGradient(wallpaperGradients.first().colors)
        assertEquals(WallpaperKind.GRADIENT, gradient.kind); assertTrue(gradient.active); assertFalse(gradient.hasImage)
        assertEquals("wall-8.jpg", gradient.image)
        // Removing the picture on show brings the next one; the last one gone, the design's backdrop returns.
        assertEquals("wall-7.jpg", paper.withoutPicture("wall-8.jpg").image)
        var single = WallpaperSettings().showingPicture("wall-1.jpg").withoutPicture("wall-1.jpg")
        assertEquals(WallpaperKind.DESIGN, single.kind); assertNull(single.image)
        // Pictures that fall out of the list are deleted.
        val full = (1..6).fold(WallpaperSettings()) { p, i -> p.showingPicture("wall-$i.jpg") }
        assertEquals(setOf("wall-1.jpg"), full.droppedBy(full.showingPicture("wall-7.jpg")))
        // A restored backup can never point outside the app's own folder.
        listOf("../wall-1.jpg", "/data/x.jpg", "wall-1.png", "wall-.jpg", "wall-1.jpg/../a").forEach { assertFalse(it, isWallpaperName(it)) }
        single = WallpaperSettings(kind = WallpaperKind.PICTURE, image = "../../etc/passwd")
        assertFalse(single.hasImage); assertFalse(single.active)
    }

    @Test fun theOverviewMarksItsColouredWords() {
        val parts = listOf(OverviewTextPart("Ab "), OverviewTextPart("Dortmund Hbf ", OverviewEmphasis.PLACE, OverviewTextRole.ORIGIN_PLACE),
            OverviewTextPart("um "), OverviewTextPart("13:18 Uhr", OverviewEmphasis.TIME, OverviewTextRole.DEPARTURE_TIME), OverviewTextPart("."))
        val text = overviewAnnotatedString(parts, Color(0xFFE0A040))
        val marks = overviewMarks(parts, text)
        assertEquals(2, marks.size)
        assertEquals("Dortmund Hbf", text.text.substring(marks[0].start, marks[0].end))
        assertFalse(marks[0].capsule)
        assertEquals("13:18 Uhr", text.text.substring(marks[1].start, marks[1].end))
        assertTrue(marks[1].capsule)
    }

    @Test fun favouriteSymbolsKeepToTheirSteps() {
        assertEquals(1f, AppSettings().shownFavoriteIconScale)
        assertEquals(favoriteIconScales.last(), AppSettings(favoriteIconScale = 9f).shownFavoriteIconScale)
        assertEquals(favoriteIconScales.first(), AppSettings(favoriteIconScale = 0f).shownFavoriteIconScale)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build141UiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun snapshot(): Bitmap {
        lateinit var bitmap: Bitmap
        compose.runOnUiThread {
            val v = compose.activity.window.decorView
            bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(bitmap))
        }
        return bitmap
    }
    private fun save(bitmap: Bitmap, name: String) {
        if (System.getenv("OPENV_SHOTS") == null) return
        val f = File("../audit/b141/$name.png"); f.parentFile!!.mkdirs(); f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val story = listOf(OverviewTextPart("Nächste Fahrt auf deinem Heimweg: ab "),
        OverviewTextPart("Dortmund Hbf", OverviewEmphasis.PLACE, OverviewTextRole.ORIGIN_PLACE), OverviewTextPart(" um "),
        OverviewTextPart("13:18 Uhr", OverviewEmphasis.TIME, OverviewTextRole.DEPARTURE_TIME), OverviewTextPart(" nach "),
        OverviewTextPart("Hause", OverviewEmphasis.PLACE), OverviewTextPart(", Ankunft "),
        OverviewTextPart("14:00 Uhr", OverviewEmphasis.TIME), OverviewTextPart(". Du steigst an "),
        OverviewTextPart("Gleis 6", OverviewEmphasis.VALUE, OverviewTextRole.BOARDING_PLATFORM), OverviewTextPart(" ein."))

    /** Every light-trail design, the overview's sentence on its busy backdrop, a glass card with its edge of light. */
    @Test fun lightTrailsAndTheOverviewSentenceRender() {
        compose.mainClock.autoAdvance = false
        var theme by mutableStateOf(AppTheme.TRAIL_NIGHT)
        compose.setContent {
            OpenVTheme(AppSettings(appTheme = theme)) {
                val frost = rememberFrostSource(remember { mutableFloatStateOf(0f) })
                CompositionLocalProvider(LocalFrostSource provides frost) {
                    Box(Modifier.fillMaxSize().appThemeBackground(capture = true)) {
                        Column(Modifier.padding(20.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(theme.title, style = MaterialTheme.typography.headlineSmall)
                            val accent = Color(theme.accent)
                            val text = overviewAnnotatedString(story, accent, mutedAccent = Color(theme.secondary))
                            OverviewStoryText(text, story, MaterialTheme.typography.bodyLarge.copy(fontSize = dev.ambivalenton.openv.ui.screens.OVERVIEW_BODY_SIZE,
                                lineHeight = dev.ambivalenton.openv.ui.screens.OVERVIEW_LINE_HEIGHT), MaterialTheme.colorScheme.onSurface,
                                Modifier.fillMaxWidth().testTag("story"), sweep = false)
                            AppCard(Modifier.fillMaxWidth()) { Text("S1 · 12:04 · Gleis 3", Modifier.padding(20.dp)) }
                        }
                        Box(Modifier.align(Alignment.BottomCenter)) {
                            CompositionLocalProvider(LocalFrostAbove provides true) {
                                FrostedLayer(pane = .84f) {
                                    val pager = rememberPagerState { 3 }
                                    ExpressivePillNavigation(pager, listOf(PillDestination("Übersicht", R.drawable.ic_overview),
                                        PillDestination("Suchen", R.drawable.ic_search), PillDestination("Abfahrten", R.drawable.ic_train)), null) {}
                                }
                            }
                        }
                    }
                }
            }
        }
        for (next in listOf(AppTheme.TRAIL_NIGHT, AppTheme.TRAIL_TUNNEL, AppTheme.TRAIL_STAGE, AppTheme.TRAIL_MORNING, AppTheme.TRAIL_HALL,
            AppTheme.TRAIL_SUN, AppTheme.SATIN_EMBER, AppTheme.NORDIC_ICE)) {
            compose.runOnIdle { theme = next }
            repeat(3) { compose.mainClock.advanceTimeBy(1_200); compose.waitForIdle() }
            // One readable text: halo and contour are hidden from TalkBack.
            assertEquals(1, compose.onAllNodesWithText("13:18 Uhr", substring = true).fetchSemanticsNodes().size)
            save(snapshot(), "trail-${next.name.lowercase()}")
        }
    }

    /** The background chooser: tiles for the design, plain, colours, gradients and pictures; a gradient is chosen. */
    @Test fun theBackgroundChooserSwitchesBackgrounds() {
        compose.mainClock.autoAdvance = false
        var settings by mutableStateOf(AppSettings(appTheme = AppTheme.SATIN_DAWN))
        compose.setContent {
            OpenVTheme(settings) {
                val stage = rememberWallpaperStage(settings.wallpaper, false)
                CompositionLocalProvider(LocalWallpaperStage provides stage) {
                    Box(Modifier.fillMaxSize().appThemeBackground(capture = true)) {
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                            WallpaperFrame(settings) { change -> settings = change(settings) }
                            Spacer(Modifier.height(12.dp))
                            dev.ambivalenton.openv.ui.screens.FavoriteSettingsContent(StoredState(settings = settings), {}, {}, { change -> settings = change(settings) }, { _, _ -> })
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        compose.onNodeWithTag("wallpaper-design").assertIsSelected()
        compose.onNodeWithTag("wallpaper-pick").assertExists()
        save(snapshot(), "chooser-design")
        compose.onNodeWithTag("wallpaper-gradient-Abendhimmel").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(16); compose.waitForIdle()
        assertEquals(WallpaperKind.GRADIENT, settings.wallpaper.kind)
        assertEquals(wallpaperGradients.first { it.nameKey == "Abendhimmel" }.colors, settings.wallpaper.gradient)
        // Mid-way the new background spreads like a liquid …
        compose.mainClock.advanceTimeBy(260); compose.waitForIdle()
        save(snapshot(), "chooser-spreading")
        // … and fills the screen when it has settled; the veil appears for it.
        repeat(4) { compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }
        compose.onNodeWithTag("wallpaper-veil").assertExists()
        compose.onNodeWithTag("wallpaper-gradient-Abendhimmel").assertIsSelected()
        save(snapshot(), "chooser-gradient")
        compose.onNodeWithTag("wallpaper-plain").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        repeat(4) { compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }
        assertEquals(WallpaperKind.PLAIN, settings.wallpaper.kind)
        // The favourites' symbol size is the last frame of the favourites' settings.
        compose.onNodeWithTag("favorite-icon-size").assertExists()
        compose.onNodeWithTag("favorite-icon-size-slider").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(4f) }
        repeat(2) { compose.mainClock.advanceTimeBy(800); compose.waitForIdle() }
        compose.runOnIdle { assertEquals(favoriteIconScales.last(), settings.favoriteIconScale) }
    }
}
