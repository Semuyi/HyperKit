package io.github.semuyi.hyperkit.ui

import android.app.Application
import io.github.semuyi.hyperkit.config.SystemOption
import io.github.semuyi.hyperkit.config.SystemOption.BACK_EDGE
import io.github.semuyi.hyperkit.config.SystemOption.HIDE_SLOT
import io.github.semuyi.hyperkit.config.SystemOption.SWAP_NETWORK
import io.github.semuyi.hyperkit.config.defaultIcons
import io.github.semuyi.hyperkit.config.orderedIcons
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SettingsTest {
    private fun storage() = RuntimeEnvironment.getApplication()
        .getSharedPreferences("settings_test", Application.MODE_PRIVATE)

    @Test
    fun systemUiHooksAreOptInIncludingFramework() {
        val settings = Settings(storage())
        assertFalse(settings.dataSimOnly)
        for (option in SystemOption.entries) assertEquals(option.name, 0, settings[option])
        assertTrue(settings.fullText)
        assertTrue(settings.steadySpeed)
    }

    @Test
    fun selectingASlotAndFollowingDataSimAreMutuallyExclusiveAfterReopening() {
        val prefs = storage()
        val settings = Settings(prefs)
        settings.updateDataSimOnly(true)
        settings.update(HIDE_SLOT, 2)
        assertFalse(settings.dataSimOnly)
        val reopened = Settings(prefs)
        assertFalse(reopened.dataSimOnly)
        assertEquals(2, reopened[HIDE_SLOT])
        reopened.updateDataSimOnly(true)
        val restored = Settings(prefs)
        assertEquals(0, restored[HIDE_SLOT])
        assertTrue(restored.dataSimOnly)
        assertEquals(0, restored[BACK_EDGE])
    }

    @Test
    fun manualOrderClearsTheQuickSwapOnlyOnce() {
        val prefs = storage()
        val settings = Settings(prefs)
        settings.update(SWAP_NETWORK, 1)
        val swapped = orderedIcons("", true)
        assertNotEquals(defaultIcons, swapped)
        settings.saveOrder(swapped)
        assertEquals(0, Settings(prefs)[SWAP_NETWORK])
        assertEquals(swapped, Settings(prefs).iconOrder)
    }
}
