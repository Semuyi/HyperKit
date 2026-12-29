package io.github.semuyi.hyperkit.config

import org.junit.Assert.assertEquals
import org.junit.Test

class IconOrderTest {
    @Test fun partialOrdersPreserveUnknownIconsAndSecondarySubscriptions() {
        val names = listOf("wifi", "oem", "mobile", "mobile", "unknown", "alarm_clock")
        val order = listOf("mobile", "mobile", "missing", "wifi")
        assertEquals(listOf(2, 1, 0, 3, 4, 5), slotOrder(names, order))
    }

    @Test fun savedOrderToleratesUnknownAndDuplicateNames() {
        val custom = orderedIcons("wifi,invalid,wifi,mobile,", false)
        assertEquals(defaultIcons.toSet(), custom.toSet())
        assertEquals(defaultIcons.size, custom.size)
        assertEquals(listOf("wifi", "mobile"), custom.take(2))
        assertEquals(listOf("mobile", "wifi"), orderedIcons(custom.joinToString(","), true).take(2))
    }
}
