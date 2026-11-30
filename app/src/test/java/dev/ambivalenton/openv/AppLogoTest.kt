// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import dev.ambivalenton.openv.data.model.AppLogo
import dev.ambivalenton.openv.data.model.availableAppLogos
import dev.ambivalenton.openv.data.model.currentReplacement
import dev.ambivalenton.openv.launcher.LauncherEntryActivity
import dev.ambivalenton.openv.launcher.LauncherIconBackend
import dev.ambivalenton.openv.launcher.LauncherIconManager
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppLogoTest {
    @Test fun eachSelectableLogoDrawsUnderTheSystemMaskAndHasAThemedMark() {
        val context = RuntimeEnvironment.getApplication()
        assertEquals(30, availableAppLogos.size)
        assertEquals(availableAppLogos.size, availableAppLogos.map { it.launcher }.toSet().size)
        for (logo in availableAppLogos) {
            val icon = requireNotNull(context.getDrawable(logo.launcher)) as AdaptiveIconDrawable
            val image = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
            icon.setBounds(0, 0, 48, 48)
            icon.draw(Canvas(image))
            assertEquals(logo.name, 255, Color.alpha(image.getPixel(24, 24)))

            val pixels = IntArray(48 * 48)
            image.getPixels(pixels, 0, 48, 0, 0, 48, 48)
            assertTrue(logo.name, pixels.filter { Color.alpha(it) == 255 }.toSet().size >= 2)

            val monochrome = requireNotNull(icon.monochrome) { logo.name }
            image.eraseColor(Color.TRANSPARENT)
            monochrome.setBounds(0, 0, 48, 48)
            monochrome.draw(Canvas(image))
            image.getPixels(pixels, 0, 48, 0, 0, 48, 48)
            val inkArea = pixels.sumOf { Color.alpha(it) } / 255
            assertTrue("${logo.name}: ${inkArea}px of monochrome ink", inkArea in 25..750)
            image.recycle()
        }
    }

    @Suppress("DEPRECATION") // Robolectric 4.16 implements only the integer flag overload.
    @Test fun legacyAliasesAndSavedNamesResolveToSelectableArtwork() {
        val context = RuntimeEnvironment.getApplication()
        val retired = AppLogo.entries - availableAppLogos.toSet()
        assertEquals(19, retired.size)
        for (logo in AppLogo.entries) {
            val info = context.packageManager.getActivityInfo(
                ComponentName(context.packageName, logo.alias),
                PackageManager.MATCH_DISABLED_COMPONENTS,
            )
            assertEquals(logo.name, LauncherEntryActivity::class.java.name, info.targetActivity)
            assertEquals(logo.name, logo.launcher, info.icon)
            assertEquals(logo.name, logo == AppLogo.ORIGINAL, info.enabled)
        }
        for (legacy in retired) {
            val saved = Json.decodeFromString<AppLogo>("\"${legacy.name}\"")
            val replacement = saved.currentReplacement()
            assertEquals(legacy, saved)
            assertTrue(legacy.name, replacement in availableAppLogos)

            val backend = LegacyLauncher(legacy)
            val icons = LauncherIconManager(backend, { legacy.name }, {})
            assertEquals(legacy, icons.current())
            assertEquals(legacy.name, replacement, icons.repair().getOrThrow())
            assertEquals(listOf(replacement), icons.active())
        }
    }

    private class LegacyLauncher(legacy: AppLogo) : LauncherIconBackend {
        private val states = mutableMapOf(
            AppLogo.ORIGINAL to PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            legacy to PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
        )

        override val atomic = false
        override fun state(logo: AppLogo) = states[logo] ?: PackageManager.COMPONENT_ENABLED_STATE_DEFAULT

        override fun set(logo: AppLogo, state: Int) {
            states[logo] = state
            assertTrue(states.values.any { it == PackageManager.COMPONENT_ENABLED_STATE_ENABLED })
        }

        override fun batch(states: Map<AppLogo, Int>) = error("Older Android switches aliases individually")
    }
}
