package io.github.semuyi.hyperkit.hook.systemui

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class ReadingsTest {
    @Test fun alarmIconTracksTheSelectedWindowAndIgnoresPastAlarms() {
        val now = 100_000L
        val twoHours = now + 120 * 60_000L
        assertEquals(0L, alarmIconDelay(0, null, now))
        assertNull(alarmIconDelay(4, null, now))
        assertNull(alarmIconDelay(4, now - 1, now))
        assertEquals(0L, alarmIconDelay(4, twoHours, now))
        assertEquals(1L, alarmIconDelay(4, twoHours + 1, now))
        assertEquals(60 * 60_000L, alarmIconDelay(3, twoHours, now))
        assertEquals(0L, alarmIconDelay(99, twoHours, now))
    }

    @Test fun clockRestoresLocaleAndPortraitDate() {
        val at = LocalDateTime.of(2026, 12, 29, 17, 58, 3)
        fun display(chinese: Boolean, landscape: Int = 0, compact: Boolean = false): String {
            val pattern = clockPattern(true, true, true, true, 3, landscape, compact, chinese)
            return at.format(DateTimeFormatter.ofPattern(pattern, if (chinese) Locale.CHINA else Locale.US))
        }
        assertEquals("下午 05:58:03 12月29日 周二", display(true))
        assertEquals("05:58:03 PM Dec 29 Tue", display(false))
        assertEquals("下午 05:58", display(true, landscape = 1))
        assertEquals("05:58:03 PM", display(false, landscape = 2))
        assertEquals("05:58 PM Tue", display(false, landscape = 3))
        assertEquals("5:58", display(true, compact = true))
    }

    @Test fun midnightsAndNoonRespectTheHourCycle() {
        val midnight = LocalDateTime.of(2026, 1, 1, 0, 5)
        fun clock(hour24: Boolean) = DateTimeFormatter.ofPattern(
            clockPattern(hour24, false, true, false, 0, 0, false), Locale.US,
        )
        assertEquals("00:05", midnight.format(clock(true)))
        assertEquals("12:05", midnight.format(clock(false)))
        assertEquals("12:05", midnight.plusHours(12).format(clock(true)))
    }

    @Test fun batteryUsesMicroampsAndMillivoltsAndOmitsMissingSensors() {
        val reading = BatteryReading(true, 4000, 345, 2500000)
        assertEquals("10.0W\n34.5℃", reading.format(true, 2, 0, true))
        assertEquals("+2500mA", reading.format(false, 0, 1, false))
        assertEquals("", reading.copy(charging = false).format(true, 2, 2, true))
        assertEquals("-1250mA", reading.copy(charging = false, currentUa = -1250000).format(true, 2, 1, false))
        assertEquals("", reading.copy(currentUa = Int.MIN_VALUE).format(true, 0, 1, false))
        assertEquals("", BatteryReading(true, null, null, null).format(true, 1, 1, true))
    }

    @Test fun networkRatesIgnoreAResetAndHandleDifferentSampleIntervals() {
        val previous = Traffic(1000, 150, 830)
        assertNull(previous.speedsSince(previous))
        assertNull(Traffic(2000, 100, 1000).speedsSince(previous))
        assertNull(Traffic(2000, 150, 1100).speedsSince(Traffic(1500, -1, -1)))
        assertEquals("↑1.0K/s" to "↓1.0M/s", Traffic(1500, 662, 525118).speedsSince(previous))
        assertEquals("0K/s", rate(0.0))
        assertEquals("1.0G/s", rate(1073741824.0))
    }

    @Test fun percentCapsulesDismissOnCompletionOrInvalidProgress() {
        assertEquals(37, progressPercent(37, 100, false))
        assertEquals(83, progressPercent(10, 12, false))
        assertEquals(99, progressPercent(Int.MAX_VALUE - 1, Int.MAX_VALUE, false))
        assertNull(progressPercent(100, 100, false))
        assertNull(progressPercent(42, 100, true))
        assertNull(progressPercent(-1, 200, false))
        assertNull(progressPercent(0, 0, false))
    }

    @Test fun slidersClampValuesAndCountActualVolumeSteps() {
        assertNull(sliderPercentage(20, 20, 20, false))
        assertEquals(0, sliderPercentage(4, 254, 1, false))
        assertEquals(74, sliderPercentage(4, 254, 189, false))
        assertEquals(100, sliderPercentage(4, 254, 255, false))
        assertEquals(0, sliderPercentage(0, 15000, 0, true))
        assertEquals(80, sliderPercentage(0, 15000, 12000, true))
        assertEquals(100, sliderPercentage(0, 15000, 15000, true))
    }

    @Test fun contrastDoesNotFlickerAroundTheMiddle() {
        assertFalse(darkIconsForLuma(false, .48f))
        assertTrue(darkIconsForLuma(true, .48f))
        assertFalse(darkIconsForLuma(true, .39f))
        assertTrue(darkIconsForLuma(false, .55f))
    }
}
