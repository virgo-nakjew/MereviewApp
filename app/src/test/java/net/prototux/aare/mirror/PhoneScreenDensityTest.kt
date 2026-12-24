package net.prototux.aare.mirror

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneScreenDensityTest {
    @Test fun referenceDisplayKeeps160Dpi() =
        assertEquals(160, scaledPhoneScreenDpi(800))

    @Test fun wider1280DisplayScalesTo260Dpi() =
        assertEquals(260, scaledPhoneScreenDpi(1280))

    @Test fun landscapeUsesSwappedPanelSizeAndQuarterTurn() {
        val geometry = phoneScreenDisplayGeometry(1280, 720)
        assertEquals("720x1280", geometry.wmSize)
        assertEquals(1, geometry.rotation)
        assertTrue(geometry.landscape)
    }

    @Test fun portraitKeepsPanelSizeAndNaturalRotation() {
        val geometry = phoneScreenDisplayGeometry(720, 1280)
        assertEquals("720x1280", geometry.wmSize)
        assertEquals(0, geometry.rotation)
        assertFalse(geometry.landscape)
    }

    @Test fun portraitAndLandscapeKeepComparableLogicalWidth() {
        val portraitWidthDp = 720f * 160f / scaledPhoneScreenDpi(720)
        val landscapeWidthDp = 1280f * 160f / scaledPhoneScreenDpi(1280)
        assertTrue(kotlin.math.abs(portraitWidthDp - landscapeWidthDp) < 50f)
    }
}
