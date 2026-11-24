package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LayoutWidthTests {
    @Test
    fun widthsFallIntoThreeSteps() {
        assertEquals(LayoutWidth.NARROW, LayoutWidth.fromWidth(0.0))
        assertEquals(LayoutWidth.NARROW, LayoutWidth.fromWidth(320.0))
        assertEquals(LayoutWidth.NARROW, LayoutWidth.fromWidth(430.0))
        assertEquals(LayoutWidth.NARROW, LayoutWidth.fromWidth(639.5))
        assertEquals(LayoutWidth.MEDIUM, LayoutWidth.fromWidth(640.0))
        assertEquals(LayoutWidth.MEDIUM, LayoutWidth.fromWidth(744.0))
        assertEquals(LayoutWidth.MEDIUM, LayoutWidth.fromWidth(999.9))
        assertEquals(LayoutWidth.WIDE, LayoutWidth.fromWidth(1000.0))
        assertEquals(LayoutWidth.WIDE, LayoutWidth.fromWidth(1376.0))
    }

    @Test
    fun theStepsAreOrdered() {
        assertTrue(LayoutWidth.NARROW < LayoutWidth.MEDIUM)
        assertTrue(LayoutWidth.MEDIUM < LayoutWidth.WIDE)
        assertFalse(LayoutWidth.NARROW.hasTwoPanes)
        assertTrue(LayoutWidth.MEDIUM.hasTwoPanes)
        assertTrue(LayoutWidth.WIDE.hasTwoPanes)
    }

    @Test
    fun aPaneNeverGoesBackwardsWhenItGrows() {
        var last = LayoutWidth.NARROW
        var width = 0.0
        while (width <= 2000.0) {
            val step = LayoutWidth.fromWidth(width)
            assertTrue(step >= last)
            last = step
            width += 10.0
        }
    }
}
