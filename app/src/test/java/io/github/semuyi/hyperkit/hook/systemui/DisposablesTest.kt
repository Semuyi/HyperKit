package io.github.semuyi.hyperkit.hook.systemui

import org.junit.Assert.assertEquals
import org.junit.Test

class DisposablesTest {
    @Test fun cleanupMayRegisterMoreCleanup() {
        val cleanup = Disposables()
        val order = mutableListOf<Int>()
        cleanup.add { order += 1 }
        cleanup.add {
            order += 2
            cleanup.add { order += 3 }
        }
        cleanup.close()
        cleanup.close()
        cleanup.add { order += 4 }
        assertEquals(listOf(2, 3, 1, 4), order)
    }
}
