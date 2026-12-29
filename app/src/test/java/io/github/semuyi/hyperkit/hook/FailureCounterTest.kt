package io.github.semuyi.hyperkit.hook

import org.junit.Assert.*
import org.junit.Test

class FailureCounterTest {
    @Test fun requiresThreeMatchingConsecutiveFailuresWithinThirtySeconds() {
        val counter = FailureCounter()
        assertFalse(counter.failed("a", "first", 0))
        assertFalse(counter.failed("a", "first", 100))
        assertFalse(counter.failed("a", "second", 200))
        assertFalse(counter.failed("a", "second", 400))
        counter.success("a")
        assertFalse(counter.failed("a", "second", 500))
        assertFalse(counter.failed("a", "second", 1000))
        assertFalse(counter.failed("a", "second", 31_000))
        assertFalse(counter.failed("a", "second", 32_000))
        assertTrue(counter.failed("a", "second", 33_000))
        assertFalse(counter.failed("a", "second", 34_000))
    }

    @Test fun pausesAndRestoresOnlyTheFailingFeature() {
        val counter = FailureCounter()
        repeat(3) { i ->
            counter.success("privacy/read")
            counter.failed("privacy", "format", i.toLong(), "privacy/format")
        }
        assertTrue(counter.paused("privacy"))
        assertFalse(counter.paused("click"))
        repeat(3) { counter.failed("click", "send", it.toLong()) }
        counter.retry("privacy")
        assertFalse(counter.paused("privacy"))
        assertTrue(counter.paused("click"))
        counter.retry(null)
        assertFalse(counter.paused("click"))
    }
}
