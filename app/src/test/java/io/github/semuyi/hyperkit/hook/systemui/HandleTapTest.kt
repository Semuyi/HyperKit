package io.github.semuyi.hyperkit.hook.systemui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HandleTapTest {
    private val tap = HandleTap()

    @Test fun shortTapIsConsumedExactlyOnce() {
        tap.start(540f, 2370f, 120, 24)
        assertTrue(tap.end(545f, 2372f, 219))
        assertFalse(tap.end(545f, 2372f, 220))
    }

    @Test fun swipesCannotTurnIntoBackWhenReturningToOrigin() {
        tap.start(540f, 2370f, 120, 24)
        tap.move(540f, 2340f)
        assertFalse(tap.end(540f, 2370f, 220))
        tap.start(540f, 2370f, 120, 24)
        assertFalse(tap.end(565f, 2370f, 160))
    }

    @Test fun longPressOrCancelDoesNothing() {
        tap.start(540f, 2370f, 120, 24)
        assertFalse(tap.end(540f, 2370f, 440))
        tap.start(540f, 2370f, 120, 24)
        tap.cancel()
        assertFalse(tap.end(540f, 2370f, 160))
    }
}
