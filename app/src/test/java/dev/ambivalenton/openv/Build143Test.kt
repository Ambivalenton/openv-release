// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Build 143 · reported: a new softness of the photo only showed after the veil had been moved. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build143Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun aNewSoftnessOfThePhotoShowsAtOnce() {
        val name = "wall-1.jpg"
        val folder = File(compose.activity.filesDir, "wallpaper").apply { mkdirs() }
        File(folder, name).outputStream().use { out ->
            Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3366CC.toInt()) }.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        var paper by mutableStateOf(WallpaperSettings().showingPicture(name))
        lateinit var stage: WallpaperStage
        compose.setContent { stage = rememberWallpaperStage(paper, quiet = true) }
        compose.waitUntil(5_000) { (stage.current as? WallpaperLook.Picture) != null }
        val sharp = (stage.current as WallpaperLook.Picture).bitmap
        assertEquals(400, sharp.width)
        // Only the softness changes – the same picture, the same veil.
        compose.runOnIdle { paper = paper.copy(pictureBlur = .6f) }
        // The picture is softened off the main thread; give it a few frames.
        repeat(20) {
            if ((stage.current as? WallpaperLook.Picture)?.bitmap?.let { it !== sharp } == true) return@repeat
            compose.mainClock.advanceTimeBy(250); compose.waitForIdle(); Thread.sleep(50)
        }
        assertTrue((stage.current as WallpaperLook.Picture).bitmap.width < 400)
        assertEquals(1f, stage.progress.value)
    }
}
