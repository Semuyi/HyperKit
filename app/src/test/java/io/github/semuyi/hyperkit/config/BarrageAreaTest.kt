package io.github.semuyi.hyperkit.config

import org.junit.Assert.*
import org.junit.Test

class BarrageAreaTest {
    @Test fun translatesIndependentOfAspectAndKeepsDimensionsAtEdges() {
        val area = BarrageArea(10, 5, 90, 25)
        assertEquals(BarrageArea(0, 80, 80, 100), area.adjust(0, 0, -30, 120))
        assertArrayEquals(intArrayOf(108, 120, 864, 480), area.pixels(1080, 2400))
        assertArrayEquals(intArrayOf(240, 54, 1920, 216), area.pixels(2400, 1080))
        assertEquals(area, BarrageArea.parse(area.encode()))
        assertNotEquals(BarrageArea.key(false), BarrageArea.key(true))
    }

    @Test fun cornerResizeCannotInvertOrLeaveDisplay() {
        val area = BarrageArea(10, 10, 90, 90)
        assertEquals(BarrageArea(65, 75, 90, 90), area.adjust(-1, -1, 180, 150))
        assertEquals(BarrageArea(10, 10, 35, 25), area.adjust(1, 1, -110, -140))
        assertEquals(BarrageArea(0, 10, 90, 100), area.adjust(-1, 1, -35, 89))
        assertEquals(BarrageArea(10, 0, 100, 90), area.adjust(1, -1, 90, -43))
        assertEquals(BarrageArea(10, 10, 53, 90), area.adjust(1, 0, -37, 73))
    }

    @Test fun invalidOrMissingValuesDoNotOverrideVendorPlacement() {
        for (raw in listOf(null, "", "1,2,3", "-1,0,95,80", "0,0,24,99", "0,0,25,14", "20,15,40,120", "?,0,96,55")) {
            assertNull(BarrageArea.parse(raw))
        }
    }
}
