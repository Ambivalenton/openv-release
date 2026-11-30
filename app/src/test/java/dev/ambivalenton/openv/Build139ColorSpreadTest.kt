// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.ambivalenton.openv.color.utilities.Hct
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.components.AppThemePaletteDialog
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Build 139 · the colours of one palette carried over to the other designs ("Überall"). */
class Build139ColorSpreadTest {
    private val navy = 0xFF14213DL; private val amber = 0xFFFCA311L; private val cream = 0xFFF5EBDCL

    @Test fun aBoardsColoursBecomeAWholeAppDesign() {
        val base = AppTheme.BLUE_HOUR.defaultColors()
        val app = ColorEssence(amber, navy, text = cream).toAppColors(base)
        assertEquals(navy, app.background); assertEquals(amber, app.accent); assertEquals(cream, app.text)
        // The missing surface lies a touch towards the text, the second accent a little around the colour wheel.
        assertNotEquals(navy, app.surface)
        assertTrue(spreadLuminance(app.surface) > spreadLuminance(navy))
        val turned = Hct.fromInt(app.secondary.toInt()).hue - Hct.fromInt(amber.toInt()).hue
        assertTrue("hue turned by $turned", ((turned + 360) % 360) in 25.0..50.0)
    }

    @Test fun withoutABackgroundOnlyTheAccentsTravel() {
        val essence = ColorEssence.fromLineColors(listOf(0xFF9E9E9EL, 0xFFE53935L, 0xFF1E88E5L, 0xFFBDBDBDL))!!
        assertEquals("the most colourful line leads", 0xFFE53935L, essence.accent)
        assertEquals("the most different hue is the second accent", 0xFF1E88E5L, essence.secondary)
        val base = AppTheme.NORDIC_ICE.defaultColors()
        val app = essence.toAppColors(base)
        assertEquals(base.background, app.background); assertEquals(base.surface, app.surface); assertEquals(base.text, app.text)
        assertEquals(0xFFE53935L, app.accent)
        // A dark board background gets a light text when the source has none.
        assertEquals(0xFFF3F2EEL, ColorEssence(amber, navy).toBoardColors(BoardColors(0xFF000000, 0xFFFFFFFF, 0xFF00FF00)).foreground)
    }

    @Test fun onlyTheChosenTargetsOfTheCurrentSelectionChange() {
        val settings = AppSettings(appTheme = AppTheme.BLUE_HOUR)
        val boardBase = BoardColors(0xFFFFFFFF, 0xFF000000, 0xFFFFCC00)
        val essence = ColorEssence(amber, navy, text = cream)
        val all = settings.withSpreadColors(essence, SpreadTarget.entries.toSet(), boardBase)
        assertEquals(navy, all.appThemeColors[AppTheme.BLUE_HOUR]?.background)
        assertEquals(BoardColors(cream, navy, amber), all.board.customColors[settings.board.design])
        assertEquals(amber, all.timelinePalette().seed)
        val boardOnly = settings.withSpreadColors(essence, setOf(SpreadTarget.BOARD), boardBase)
        assertTrue(boardOnly.appThemeColors.isEmpty()); assertNull(boardOnly.timelinePalette().seed)
        // Without a chosen app design there is none to colour.
        assertTrue(AppSettings().withSpreadColors(essence, setOf(SpreadTarget.APP_THEME), boardBase).appThemeColors.isEmpty())
    }
}

/** The "Überall" well in the app design's palette opens the choice and carries the colours to the board. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build139ColorSpreadUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun theSpreadWellCarriesTheColoursOver() {
        var settings by mutableStateOf(AppSettings(appTheme = AppTheme.BLUE_HOUR, quietMode = true))
        compose.setContent { OpenVTheme(settings) { Surface {
            AppThemePaletteDialog(settings, AppTheme.BLUE_HOUR, {}, { change -> settings = change(settings) })
        } } }
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        compose.onNodeWithTag("palette-spread").assertExists().assertHasClickAction()
        compose.onNodeWithContentDescription("Diese Farben überall verwenden").assertExists()
        if (System.getenv("OPENV_SHOTS") != null) compose.runOnIdle {
            val v = android.view.inspector.WindowInspector.getGlobalWindowViews().lastOrNull { it.isShown && it.width > 0 } ?: compose.activity.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b))
            val f = File("../audit/b139/palette-spread.png"); f.parentFile!!.mkdirs(); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        compose.onNodeWithTag("palette-spread").performClick()
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        compose.onNodeWithTag("color-spread-dialog").assertExists()
        compose.onNodeWithTag("color-spread-BOARD").assertExists()
        compose.onNodeWithTag("color-spread-TIMELINE").performClick()
        compose.onNodeWithTag("color-spread-apply").performClick()
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        val colors = AppTheme.BLUE_HOUR.defaultColors()
        assertEquals(BoardColors(colors.text, colors.background, colors.accent), settings.board.customColors[settings.board.design])
        assertNull("the timeline was left out", settings.timelinePalette().seed)
    }
}
