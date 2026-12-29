package io.github.semuyi.hyperkit.hook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackRegionTest {
    private val owner = "com.miui.home"

    @Test fun defaultAndUnexpectedWindowsPassThrough() {
        assertNull(backRegion(owner, "GestureStubLeft", 63, 0))
        assertNull(backRegion(owner, "GestureStubRight", 57, 4))
        assertNull(backRegion(owner, "GestureStubLeft", -1, 1))
        assertNull(backRegion(owner, "GestureStubLeft", 1080, 1))
        assertNull(backRegion(owner, "GestureStubLeftOverlay", 57, 1))
        assertNull(backRegion(owner, "NavigationBar0", 57, 1))
        assertNull(backRegion("other", "GestureStubLeft", 63, 2))
    }

    @Test fun bothHandsetsKeepTheOuterEdge() {
        assertEquals(EdgeSlice(0, 50), backRegion(owner, "GestureStubLeft", 63, 1))
        assertEquals(EdgeSlice(13, 63), backRegion(owner, "GestureStubRight", 63, 1))
        assertEquals(EdgeSlice(0, 34), backRegion(owner, "GestureStubLeft", 57, 2))
        assertEquals(EdgeSlice(34, 57), backRegion(owner, "GestureStubRight", 57, 3))
    }

    @Test fun neverExpandsOrRemovesTheWholeRegion() {
        for (width in 2..512) for (option in 1..3) {
            val left = backRegion(owner, "GestureStubLeft", width, option)!!
            val right = backRegion(owner, "GestureStubRight", width, option)!!
            assertEquals(0, left.left)
            assertEquals(width, right.right)
            assertEquals(left.right, width - right.left)
            check(left.right in 1..width)
        }
    }
}
