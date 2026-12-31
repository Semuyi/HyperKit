package io.github.semuyi.hyperkit.config

import io.github.semuyi.hyperkit.config.LayoutTarget.*
import org.junit.Assert.*
import org.junit.Test

class ElementLayoutTest {
    @Test fun defaultsAndBoundsRoundTripForEveryItem() {
        assertEquals(Placement(50, 15), BRIGHTNESS.defaults.normal)
        assertEquals(Placement(50, 50), VOLUME.defaults.horizontal)
        assertEquals(3, READINGS.defaults.normal.x)
        assertEquals(LayoutTarget.entries.size, LayoutTarget.entries.map { it.key }.distinct().size)
        for (item in LayoutTarget.entries) {
            assertEquals("", item.encode(item.defaults))
            assertEquals(item.defaults, item.parse(null))
            assertEquals(item.defaults, item.parse(""))
            val low = Placement(item.xRange.first, item.yRange.first, item.scaleRange.first)
            val high = Placement(item.xRange.last, item.yRange.last, item.scaleRange.last)
            for (p in listOf(low, high)) {
                val layout = ElementLayout(p, if (item.slider) high else null, item == READINGS)
                assertEquals(layout, item.parse(item.encode(layout)))
            }
            assertNull(item.parse("1.0,0,100"))
            assertNull(item.parse("1,".repeat(50)))
            assertThrows(IllegalArgumentException::class.java) {
                item.encode(item.defaults.copy(normal = high.copy(scale = high.scale + 1)))
            }
        }
        assertNull(READINGS.parse("3,0,100,2"))
        assertNull(WIFI_BADGE.parse("-99,0,100"))
        assertNull(BRIGHTNESS.parse("50,10,100"))
        assertNull(VOLUME.parse("50,10,100,50,101,100"))
        assertNull(CLOCK.parse("0,0,100,0"))
    }

    @Test fun movementUsesDensityOrSliderPercentAndNeverDriftsDuringRotation() {
        val origin = Placement(1, -2, 130)
        fun moved(target: LayoutTarget, after: Boolean = false) =
            target.drag(origin, 20f, 10f, 80, 100, 2f, after)
        assertEquals(Placement(11, 3, 130), moved(CLOCK))
        assertEquals(Placement(0, 3, 130), moved(READINGS))
        assertEquals(Placement(11, 3, 130), moved(READINGS, true))
        assertEquals(Placement(26, 8, 130), moved(BRIGHTNESS))
        assertEquals(Placement(-12, 10, 130), WIFI_BADGE.drag(origin, -200f, 100f, 60, 80, 2f, false))
        val wideOnly = VOLUME.defaults.withPosition(true, Placement(90, 12, 125))
        assertEquals(VOLUME.defaults.normal, wideOnly.normal)
        val portrait = wideOnly.withPosition(false, Placement(10, 18, 75))
        assertEquals(wideOnly.horizontal, VOLUME.parse(VOLUME.encode(portrait))?.horizontal)
    }

    @Test fun edgeClampingAndTextContrastUseTheVisibleLabelCenter() {
        for (span in listOf(40, 201, 620)) {
            for (width in 1..span step 7) for (percent in 0..100) {
                val start = labelOffset(span, width, percent)
                assertTrue(start >= 0 && start + width <= span)
            }
        }
        assertEquals(10, labelOffset(200, 40, 15))
        assertEquals(0, labelOffset(22, 54, 60))
        assertFalse(overFill(84, 10, 40, 200, true))
        assertTrue(overFill(85, 10, 40, 200, true))
        assertTrue(overFill(15, 10, 40, 200, false))
        assertFalse(overFill(14, 10, 40, 200, false))
        assertFalse(overFill(0, 0, 0, 100, false))
    }

    @Test fun roundedCornersCannotCropThePercentageAtAnyEdge() {
        for ((w, h) in listOf(197 to 431, 431 to 197, 710 to 88, 95 to 210)) {
            val r = sliderRadius(w, h)
            for (tw in listOf(48, 90, minOf(170, w * 9 / 10))) {
                for (th in listOf(24, 54, 72)) {
                    for (x in 0..100 step 5) for (y in 0..100 step 5) {
                        val start = sliderPoint(w, h, tw, th, Placement(x, y))
                        val dx = (r - minOf(start.x, w - start.x - tw)).coerceAtLeast(0f)
                        val dy = (r - minOf(start.y, h - start.y - th)).coerceAtLeast(0f)
                        assertTrue(dx * dx + dy * dy <= r * r)
                        if (x == 50 && y == 50) assertEquals(LabelPoint((w - tw) / 2, (h - th) / 2), start)
                    }
                }
            }
        }
        assertEquals(LabelPoint(60, 45), sliderPoint(196, 430, 76, 40, BRIGHTNESS.defaults.normal))
    }
}
