package io.github.semuyi.hyperkit.hook

import org.junit.Assert.assertEquals
import org.junit.Test

class MobileSignalTest {
    @Test
    fun switchesDataSimAndRestoresOriginalOrderWhenDisabled() {
        val ids = listOf(7, 1)
        assertEquals(listOf(1), visibleMobileSubscriptions(ids, 1))
        assertEquals(listOf(7), visibleMobileSubscriptions(ids, 7))
        assertEquals(listOf(7, 1), visibleMobileSubscriptions(ids, null))
    }

    @Test
    fun preservesSystemVisibilityWhenNoDataSimMatches() {
        val ids = listOf(1, 7)
        for (id in listOf(-1, 2, Int.MAX_VALUE)) {
            assertEquals(ids, visibleMobileSubscriptions(ids, id))
        }
        assertEquals(listOf(1), visibleMobileSubscriptions(listOf(1), 7))
        assertEquals(emptyList<Int>(), visibleMobileSubscriptions(emptyList(), 7))
    }
}
