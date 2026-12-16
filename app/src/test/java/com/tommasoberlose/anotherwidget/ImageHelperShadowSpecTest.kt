package com.tommasoberlose.anotherwidget

import com.tommasoberlose.anotherwidget.helpers.ImageHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageHelperShadowSpecTest {
    @Test
    fun shadowLevelZeroIsDisabled() {
        val spec = ImageHelper.computeShadowSpec(shadowLevel = 0, factor = 1f, density = 3f)
        assertFalse(spec.isEnabled)
        assertEquals(0f, spec.blurRadiusPx, 0.001f)
        assertEquals(0, spec.alphaInt)
    }

    @Test
    fun shadowLevelOneMatchesLegacyElevationAlphaAndRadius() {
        val spec = ImageHelper.computeShadowSpec(shadowLevel = 1, factor = 1f, density = 3f)
        assertTrue(spec.isEnabled)
        assertEquals(24f, spec.elevationPx, 0.001f)
        assertEquals(25f * (8f / 24f), spec.blurRadiusPx, 0.001f)
        assertEquals(0.8f, spec.alphaScale, 0.001f)
        assertEquals(204, spec.alphaInt)
    }

    @Test
    fun shadowLevelTwoWithArrowFactorScalesAlphaAndRadius() {
        val spec = ImageHelper.computeShadowSpec(shadowLevel = 2, factor = 0.6f, density = 2f)
        assertTrue(spec.isEnabled)
        assertEquals(16f * 0.6f * 2f, spec.elevationPx, 0.001f)
        assertEquals(25f * ((16f * 0.6f) / 24f), spec.blurRadiusPx, 0.001f)
        assertEquals(0.6f, spec.alphaScale, 0.001f)
        assertEquals(153, spec.alphaInt)
    }

    @Test
    fun blurRadiusClampsAtLegacyMaxTwentyFive() {
        val spec = ImageHelper.computeShadowSpec(shadowLevel = 2, factor = 3f, density = 4f)
        assertEquals(25f, spec.blurRadiusPx, 0.001f)
        assertEquals(1f, spec.alphaScale, 0.001f)
        assertEquals(255, spec.alphaInt)
    }
}
