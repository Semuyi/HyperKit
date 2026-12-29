package io.github.semuyi.hyperkit.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TileRequestsTest {
    @Test fun neverAppliesBeforeReloadFutureOrExpiredActions() {
        val requests = TileRequests(2_000)
        for (stamp in listOf(0L, -1L, -1_999L, 2_000L, 6_001L, 2_001L, Long.MIN_VALUE)) {
            assertNull(requests.consume(TileAction.FIVE_G, stamp, 6_000L))
        }
    }

    @Test fun consumesAnExplicitStateOncePerTile() {
        val actions = TileRequests(100)
        assertEquals(false, actions.consume(TileAction.FIVE_G, -180, 209))
        assertNull(actions.consume(TileAction.FIVE_G, -180, 211))
        assertNull(actions.consume(TileAction.FIVE_G, 179, 300))
        assertEquals(true, actions.consume(TileAction.SUNLIGHT, 180, 210))
        assertEquals(true, actions.consume(TileAction.FIVE_G, 230, 310))
    }
}
