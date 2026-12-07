// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.compose.ui.geometry.Rect
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.englishStrings
import dev.ambivalenton.openv.ui.components.reshuffles
import dev.ambivalenton.openv.ui.components.titleKey
import dev.ambivalenton.openv.ui.screens.PREVIEW_ZOOM_HOLD_MS
import dev.ambivalenton.openv.ui.screens.previewZoomScale
import dev.ambivalenton.openv.ui.theme.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sqrt

/** Build 167: the split blend slider, the flowing colour field, its textures, grain and strength, and the preview zoom. */
class Build167Test {
    private val spots = listOf(
        WallpaperDot(0, 0, 0xFFE4572E), WallpaperDot(5, 3, 0xFF29335C), WallpaperDot(2, 7, 0xFFF3A712),
        WallpaperDot(4, 10, 0xFF17BEBB), WallpaperDot(1, 10, 0xFF8F2D56))

    private fun meanDistance(a: IntArray, b: IntArray): Float {
        assertEquals(a.size, b.size)
        var sum = 0.0
        for (i in a.indices step 7) sum += oklabDistance(a[i], b[i])
        return (sum / (a.size / 7)).toFloat()
    }

    private fun chroma(pixels: IntArray): Float {
        var sum = 0.0
        for (i in pixels.indices step 7) { val c = argbToOklab(pixels[i]); sum += sqrt(c[1] * c[1] + c[2] * c[2]) }
        return (sum / (pixels.size / 7)).toFloat()
    }

    @Test fun theSliderStartsInTheMiddleAtAQuarterOnBothSides() {
        assertEquals(FIELD_BLEND_START to 0f, fieldBlendValues(0f))
        assertEquals(1f to 0f, fieldBlendValues(1f))
        assertEquals(FIELD_BLEND_START to 1f, fieldBlendValues(-1f))
        val half = fieldBlendValues(-.5f); assertEquals(FIELD_BLEND_START, half.first); assertEquals(.625f, half.second, 1e-6f)
        // And back: softness alone lies right of the middle, flowing left of it.
        assertEquals(0f, fieldBlendPosition(FIELD_BLEND_START, 0f), 1e-6f)
        assertEquals(1f, fieldBlendPosition(1f, 0f), 1e-6f)
        assertEquals(-1f, fieldBlendPosition(FIELD_BLEND_START, 1f), 1e-6f)
        listOf(-1f, -.6f, -.1f, 0f, .3f, .8f, 1f).forEach { p ->
            val (soft, flow) = fieldBlendValues(p); assertEquals(p, fieldBlendPosition(soft, flow), 1e-5f)
        }
        // An older, crisper softness than 25 % stands in the middle (and stays as it is until the slider is moved).
        assertEquals(0f, fieldBlendPosition(.1f, 0f), 1e-6f)
        assertEquals("Flow %1\$s %%", englishStrings["Fließen %1\$s %%"]); assertEquals("Soft %1\$s %%", englishStrings["Weich %1\$s %%"])
    }

    @Test fun flowingStartsExactlyWhereSoftnessStartsAndThenRunsFreely() {
        val quarter = styledFieldPixels(spots, FIELD_BLEND_START, FieldStyle(), perCell = 8)
        val calm = styledFieldPixels(spots, FIELD_BLEND_START, FieldStyle(flow = FIELD_BLEND_START), perCell = 8)
        assertArrayEquals("both halves meet in the middle", quarter, calm)
        val wild = styledFieldPixels(spots, FIELD_BLEND_START, FieldStyle(flow = 1f), perCell = 8)
        val half = styledFieldPixels(spots, FIELD_BLEND_START, FieldStyle(flow = .6f), perCell = 8)
        assertTrue(meanDistance(quarter, half) > .01f)
        assertTrue(meanDistance(quarter, wild) > meanDistance(quarter, half))
        // Flowing is not a blur: the softest blur is far smoother than the full flow.
        val soft = styledFieldPixels(spots, 1f, FieldStyle(), perCell = 8)
        assertTrue(roughness(wild, 6 * 8) > roughness(soft, 6 * 8) * 1.5f)
    }

    /** Mean colour step between neighbouring pixels in a row. */
    private fun roughness(pixels: IntArray, width: Int): Float {
        var sum = 0.0; var n = 0
        for (i in pixels.indices) if ((i + 1) % width != 0) { sum += oklabDistance(pixels[i], pixels[i + 1]); n++ }
        return (sum / n).toFloat()
    }

    @Test fun everyTextureChangesThePictureAndTheSeedChangesThePattern() {
        val smooth = styledFieldPixels(spots, .4f, FieldStyle(), perCell = 8)
        FieldTexture.entries.filter { it != FieldTexture.SMOOTH }.forEach { t ->
            val textured = styledFieldPixels(spots, .4f, FieldStyle(texture = t), perCell = 8)
            assertTrue(t.name, meanDistance(smooth, textured) > .004f)
            assertNotNull(t.name, englishStrings[t.titleKey])
        }
        // The same settings always give the same picture; another seed another pattern of the same spots.
        val a = styledFieldPixels(spots, .4f, FieldStyle(flow = .8f, texture = FieldTexture.FACETS, seed = 3), perCell = 8)
        val again = styledFieldPixels(spots, .4f, FieldStyle(flow = .8f, texture = FieldTexture.FACETS, seed = 3), perCell = 8)
        val other = styledFieldPixels(spots, .4f, FieldStyle(flow = .8f, texture = FieldTexture.FACETS, seed = 4), perCell = 8)
        assertArrayEquals(a, again)
        assertTrue(meanDistance(a, other) > .01f)
        assertTrue(FieldStyle(flow = .5f).reshuffles); assertTrue(FieldStyle(texture = FieldTexture.SILK).reshuffles)
        assertFalse(FieldStyle(texture = FieldTexture.FLUTED).reshuffles); assertFalse(FieldStyle().reshuffles)
    }

    @Test fun colourStrengthTurnsChromaUpAndDown() {
        val normal = chroma(styledFieldPixels(spots, .5f, FieldStyle(), perCell = 6))
        assertTrue(chroma(styledFieldPixels(spots, .5f, FieldStyle(vibrance = 1.4f), perCell = 6)) > normal * 1.15f)
        assertTrue(chroma(styledFieldPixels(spots, .5f, FieldStyle(vibrance = .6f), perCell = 6)) < normal * .75f)
        // Out of range values are held to it.
        assertEquals(FIELD_VIBRANCE_MAX, FieldStyle(vibrance = 9f).shown.vibrance)
        assertEquals(FIELD_BLEND_START, FieldStyle(flow = .05f).shown.flow)
        assertEquals(0f, FieldStyle(grain = -1f).shown.grain)
    }

    @Test fun theOklabRoundTripIsExact() {
        listOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFE4572E.toInt(), 0xFF17BEBB.toInt(), 0xFF29335C.toInt()).forEach { c ->
            val lab = argbToOklab(c)
            assertEquals(Integer.toHexString(c), c, oklabToArgb(lab[0], lab[1], lab[2]))
        }
    }

    @Test fun olderSettingsKeepTheirFieldAndNewOnesRememberTheStyle() {
        // A stored background without a style reads as before: plain, same signature, same picture.
        val json = Json { ignoreUnknownKeys = true }
        val old = json.decodeFromString(WallpaperSettings.serializer(), """{"kind":"COLOR","dots":[{"column":1,"row":2,"color":4282664004}],"softness":0.4}""")
        assertEquals(FieldStyle(), old.style); assertTrue(old.style.plain)
        assertEquals(fieldSignature(old.field, old.softness), fieldSignature(old.field, old.softness, old.style))
        // Styled: the signature changes with flow, texture, strength and seed, but not with grain (drawn on top).
        val styled = old.showingField(old.field, .25f, FieldStyle(flow = .7f, texture = FieldTexture.SILK, grain = .4f, vibrance = 1.2f, seed = 2))
        assertEquals(FieldTexture.SILK, styled.style.texture); assertEquals(.4f, styled.style.grain)
        val back = json.decodeFromString(WallpaperSettings.serializer(), json.encodeToString(WallpaperSettings.serializer(), styled))
        assertEquals(styled.style, back.style)
        val signature = fieldSignature(styled.field, styled.softness, styled.style)
        assertNotEquals(fieldSignature(styled.field, styled.softness), signature)
        assertEquals(signature, fieldSignature(styled.field, styled.softness, styled.style.copy(grain = .9f)))
        assertNotEquals(signature, fieldSignature(styled.field, styled.softness, styled.style.copy(seed = 3)))
        // Choosing the field again from the window keeps the style.
        assertEquals(styled.style, styled.showingField(styled.field, styled.softness).style)
    }

    @Test fun thePreviewGrowsIntoTheMiddleWithinThePage() {
        val page = Rect(0f, 0f, 400f, 800f)
        val preview = Rect(260f, 10f, 380f, 226f)
        val grow = previewZoomScale(preview, page)
        assertEquals(minOf(400f * .88f / 120f, 800f * .62f / 216f), grow, 1e-4f)
        assertTrue(preview.width * grow <= page.width * .88f + .01f && preview.height * grow <= page.height * .62f + .01f)
        assertEquals(1f, previewZoomScale(Rect(0f, 0f, 0f, 0f), page))
        assertEquals(2000L, PREVIEW_ZOOM_HOLD_MS)
        assertEquals("Tap to enlarge", englishStrings["Zum Vergrößern antippen"])
    }
}
