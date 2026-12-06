// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.rendering.*
import dev.ambivalenton.openv.ui.components.DeparturesFooter
import dev.ambivalenton.openv.ui.components.boardBezel
import dev.ambivalenton.openv.ui.components.boardScale
import dev.ambivalenton.openv.ui.components.glidePose
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val T = 1_800_000_000_000L
private val bochum = Location("Bochum Hbf", "de:05911:5334", 51.4787, 7.2232, "VRR", LocationKind.STOP)

private fun row(id: String, line: String, destination: String, planned: Long, time: Long = planned, delay: DelayInfo = DelayInfo(),
    type: LineType = LineType.SUBWAY) = Departure(id, bochum, line, type, destination, planned, time, delay, id)

/** Build 160 · pure rules of the board's motions, rows and frame. */
class Build160RulesTest {
    @Test fun aRollsignWindsItsFilmAndStopsOnTheMark() {
        val height = 30f; val travel = height * (1f + ROLL_GAP)
        assertEquals(0f, rollPosition(0f, travel, height), .001f)
        assertEquals("ends on the next destination", travel, rollPosition(1f, travel, height), .01f)
        // The motor only runs forward until it slows down at the mark.
        var last = 0f
        for (i in 1..80) { val at = rollPosition(i / 100f, travel, height); assertTrue("$i", at >= last - .001f); last = at }
        // It overshoots a little and settles back, never more than a few pixels.
        val most = (0..100).maxOf { rollPosition(it / 100f, travel, height) }
        assertTrue(most > travel && most <= travel + height * .05f + .01f)
        // Fast in the middle, slow at both ends.
        val start = rollPosition(.02f, travel, height) - rollPosition(0f, travel, height)
        val middle = rollPosition(.4f, travel, height) - rollPosition(.38f, travel, height)
        assertTrue(middle > start * 3)
    }

    @Test fun aGlidingRowFadesOutAndSettles() {
        val first = glidePose(0f, 40f)
        assertEquals(1f, first.oldAlpha, .001f); assertEquals(0f, first.newAlpha, .001f)
        val last = glidePose(1_500f, 40f)
        assertEquals(0f, last.oldAlpha, .001f); assertEquals(1f, last.newAlpha, .001f)
        assertEquals("the new row comes to rest in its place", 0f, last.newShift, .3f)
        // The text moves a third of the row at most: the row stays a calm frame.
        assertTrue((0..60).all { kotlin.math.abs(glidePose(it * 20f, 40f).newShift) <= 40f * .34f + .01f })
    }

    @Test fun keptRowsChangeTogetherAndNewOnesFollow() {
        val slots = RowSlots(100f, 50f, 2, 4)
        assertEquals(0, slots.slot(102f, 148f)); assertEquals(3, slots.slot(255f, 295f))
        assertEquals("the heading is no row", -1, slots.slot(10f, 40f))
        assertEquals("below the last row", -1, slots.slot(320f, 340f))
        assertEquals("a row shown before changes in place", -1, slots.arrival(1))
        assertEquals(0, slots.arrival(2)); assertEquals(1, slots.arrival(3))
        assertEquals(listOf(100, 150, 200, 250), slots.borders(90, 300))
        assertEquals(emptyList<Int>(), RowSlots(0f, 0f, 1, 1).borders(0, 100))
    }

    @Test fun thePictureIsScaledOnlyWhenItsSizeDiffers() {
        assertEquals(1f, boardScale(300f, 300), 0f)
        assertEquals("a pixel of rounding is no scale", 1f, boardScale(301.5f, 300), 0f)
        assertEquals(2f, boardScale(600f, 300), .001f)
        assertEquals(1f, boardScale(100f, 0), 0f)
    }

    @Test fun theHousingStandsApartFromThePage() {
        val dark = boardBezel(Color(0xff101214), Color(0xff1c1f22), Color(0xff4fc3f7), Color(0xff050505))
        assertTrue(dark.body.luminance() > Color(0xff101214).luminance())
        val light = boardBezel(Color(0xfff4f4f0), Color(0xffffffff), Color(0xff2a6f97), Color(0xffe8e6dc))
        assertTrue(light.body.luminance() < Color(0xfff4f4f0).luminance())
        // The lip around the glass is always a shade of the screen.
        assertTrue(light.lip.luminance() < Color(0xffe8e6dc).luminance())
    }

    @Test fun everyDisplayIsBuiltLikeItsHardware() {
        // Every design apart from the app-integrated one is a real display: a dot grid, segments, e-paper, mechanics or
        // a screen with its own glass.
        val mechanical = setOf(BoardDesign.SPLIT_FLAP, BoardDesign.NIXIE)
        supportedBoardDesigns.filter { it != BoardDesign.APP_INTEGRATED && it != BoardDesign.APP_THEME }.forEach { design ->
            assertTrue(design.name, dotStyle(design) != null || design in hardwareBoardDesigns || screenFinish(design) != null || design in mechanical)
        }
        assertEquals(DotStyle.DISC, dotStyle(BoardDesign.FLIP_DOT))
        assertEquals(DotStyle.LCD, dotStyle(BoardDesign.RETRO_LCD))
        assertEquals(ScreenFinish.CRT, screenFinish(BoardDesign.DOS))
        assertEquals(ScreenFinish.ROLL_FILM, screenFinish(BoardDesign.TRAM_ROLLSIGN))
    }

    @Test fun eachTechnologyChangesLikeTheRealOne() {
        assertEquals(BoardMotion.VFD, technologyMotion(BoardDisplayTechnology.PLASMA))
        assertEquals(BoardMotion.LED_ROLL, technologyMotion(BoardDisplayTechnology.LED_MATRIX))
        assertEquals(BoardMotion.LCD, technologyMotion(BoardDisplayTechnology.REFLECTIVE_LCD))
        assertEquals(1_000f, motionMillis(BoardMotion.ROLL), 30f)
    }
}

/** Build 160 · the boards drawn like their hardware, and their transitions. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build160BoardTest {
    private val rows = listOf(
        row("1", "RE 1", "Aachen Hbf", T + 240_000, type = LineType.REGIONAL),
        row("2", "U35", "Herne Schloß Strünkede", T + 420_000, T + 720_000, DelayInfo(300, 300)),
        row("3", "SB 20", "Wanne-Eickel Hbf", T + 600_000, type = LineType.BUS),
        row("4", "S 1", "Dortmund Hbf", T + 780_000, delay = DelayInfo(cancelled = true), type = LineType.SUBURBAN),
    )

    private fun model(design: BoardDesign, shown: List<Departure> = rows, settings: AppSettings = AppSettings(board = BoardSettings(design = design))) =
        boardPresentation(StoredState(settings = settings), lightColorScheme(), inApp = true, now = T)
            .copy(title = "Bochum Hbf", rows = shown, caption = "Stand 14:28", emptyMessage = "–")

    private fun frame(model: BoardPresentation): BoardFrame {
        val (picture, cells) = BoardCellRecorder.capture { BoardRenderer.render(model, 340f, 240f, 1f) }
        return BoardFrame(picture, cells, boardMotion(model), listOf(model.design), model.colors.foreground.toInt(), model.colors.background.toInt())
    }

    @Test fun everyDisplayDrawsTheSamePictureAgainInEveryLayout() {
        val designs = supportedBoardDesigns.filter { it != BoardDesign.APP_INTEGRATED && it != BoardDesign.APP_THEME }
        for (design in designs) {
            for ((w, h) in listOf(340f to 240f, 160f to 260f, 300f to 70f)) {
                val m = model(design)
                val a = BoardRenderer.render(m, w, h, 1f, density = 2f); val b = BoardRenderer.render(m, w, h, 1f, density = 2f)
                assertTrue("$design $w×$h is deterministic", a.sameAs(b))
                a.recycle(); b.recycle()
            }
            val preview = BoardRenderer.render(model(design).copy(isDesignPreview = true), 300f, 56f, 1f, clipCorners = false)
            assertTrue(design.name, preview.width > 0); preview.recycle()
            BoardRenderer.render(model(design, emptyList()), 340f, 240f, 1f).recycle()
        }
    }

    @Test fun dotTextStaysInItsField() {
        val panel = DotPanel(DotStyle.LENS, 0f, 0f, 120, 20, 2f, 0xffff9900.toInt(), 0xff000000.toInt())
        assertTrue(panel.text("Herne Schloß Strünkede", 2, 0, 30, 0xffff9900.toInt()) <= 30)
        assertEquals("nothing to write", 0, panel.text("   ", 2, 0, 30, 0xffff9900.toInt()))
        assertEquals(0, panel.text("U35", 2, 0, 0, 0xffff9900.toInt()))
        assertTrue(panel.text("U35", 2, 0, 30, 0xffff9900.toInt(), HardwareText.END) == panel.width("U35"))
    }

    @Test fun theScreenIsShownUnlessTheBoardIsPartOfTheApp() {
        assertTrue(model(BoardDesign.DB).physicalScreen)
        // Build 162: "Standard Material Design erzwingen" is gone; an older stored choice no longer replaces the design.
        val forced = AppSettings(board = BoardSettings(design = BoardDesign.DB, forceMaterialInApp = true))
        assertTrue("an old forced Material is ignored", model(BoardDesign.DB, settings = forced).physicalScreen)
        assertEquals(BoardDesign.DB, model(BoardDesign.DB, settings = forced).design)
        val contrast = AppSettings(board = BoardSettings(design = BoardDesign.DB), readability = AppReadability(contrast = AppContrast.HIGH))
        assertFalse("high contrast keeps the plain picture", model(BoardDesign.DB, settings = contrast).physicalScreen)
        // The glass changes the picture, never the clipped corners.
        val glass = BoardRenderer.render(model(BoardDesign.MATERIAL), 340f, 240f, 1f)
        val plain = BoardRenderer.render(model(BoardDesign.MATERIAL).copy(physicalScreen = false), 340f, 240f, 1f)
        assertFalse(glass.sameAs(plain))
        assertEquals(0, glass.getPixel(0, 0) ushr 24)
        glass.recycle(); plain.recycle()
    }

    @Test fun aRollsignRollsAndLiquidCrystalFades() {
        val changed = rows.toMutableList().also { it[0] = it[0].copy(destination = "Hamm (Westf) Hbf") }
        val roll = planBoardTransition(frame(model(BoardDesign.TRAM_ROLLSIGN)), frame(model(BoardDesign.TRAM_ROLLSIGN, changed)))!!
        assertTrue(roll.units.any { it.motion == BoardMotion.ROLL })
        assertNotNull("the film runs over the screen itself", roll.plate)

        val later = rows.toMutableList().also { it[2] = it[2].copy(time = T + 900_000, delay = DelayInfo(300, 300)) }
        val lcd = planBoardTransition(frame(model(BoardDesign.RETRO_LCD)), frame(model(BoardDesign.RETRO_LCD, later)))!!
        assertTrue(lcd.units.any { it.motion == BoardMotion.LCD })
        assertTrue(lcd.units.none { it.motion == BoardMotion.LED_ROLL })

        val plasma = planBoardTransition(frame(model(BoardDesign.PLASMA)), frame(model(BoardDesign.PLASMA, later)))!!
        assertTrue("gas cells glow up in place", plasma.units.any { it.motion == BoardMotion.VFD })
        assertTrue(plasma.total <= BOARD_TRANSITION_MAX_MILLIS + 1f)
    }

    @Test fun flipDiscsAndBulbsShowOneLinePerDeparture() {
        // Coarse cells: the rows are recorded as one band of dots each (no second text line).
        for (design in listOf(BoardDesign.FLIP_DOT, BoardDesign.LAMP_MATRIX)) {
            val cells = frame(model(design)).cells.filter { it.kind == BoardCellKind.DOTS }
            val pitch = cells.map { it.pitch }.distinct()
            assertEquals("$design has one grid", 1, pitch.size)
            assertTrue(design.name, cells.all { (it.bottom - it.top) <= pitch[0] * 11f })
        }
    }

    @Test fun shopThemesGetTheirOwnDisplays() {
        val cafes = AppTheme.entries.filter { appThemeGroup(it) == AppThemeGroup.CAFE }.map { themeDisplayDesign(it) }
        assertTrue("$cafes", cafes.distinct().size >= 5)
    }
}


/** Build 160 · the board's footer: the pencil opens "Liste bearbeiten" and "Design", the switch chooses the source. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w411dp-h891dp-420dpi")
class Build160FooterTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun thePencilOpensTheToolsAndTheSwitchChoosesTheSource() {
        var nearest by mutableStateOf(false)
        var stops = 0; var designs = 0
        compose.setContent {
            OpenVTheme(AppSettings(quietMode = true)) { Surface {
                DeparturesFooter({ stops++ }, { designs++ }, nearest, { nearest = !nearest })
            } }
        }
        compose.onNodeWithTag("board-source").assertIsDisplayed()
        compose.onNodeWithTag("board-source-nearest").performClick()
        compose.runOnIdle { assertTrue("the switch shows the nearest stop", nearest) }
        compose.onNodeWithTag("board-source-list").performClick()
        compose.runOnIdle { assertFalse(nearest) }
        // The pencil unfolds the bar with both tools and the check.
        compose.onNodeWithTag("board-edit").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("board-edit-bar").assertExists()
        compose.onNodeWithTag("board-edit-list").performClick()
        compose.onNodeWithTag("board-edit-design").performClick()
        compose.runOnIdle { assertEquals(1, stops); assertEquals(1, designs) }
        compose.onNodeWithTag("board-edit-done").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("board-edit").assertExists()
        compose.onNodeWithTag("board-edit-bar").assertDoesNotExist()
    }
}
