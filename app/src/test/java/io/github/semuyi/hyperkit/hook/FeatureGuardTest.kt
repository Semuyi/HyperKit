package io.github.semuyi.hyperkit.hook

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.config.FaultReceiver
import io.github.semuyi.hyperkit.config.SystemOption
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config as Device

@RunWith(RobolectricTestRunner::class)
@Device(sdk = [33])
class FeatureGuardTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("test_faults", Context.MODE_PRIVATE)
    private val privacy = Config.KEY_PRIVATE_RECORDING

    @Test fun threeRepeatedReadsPauseOnlyThatFeatureAndRetryRestoresIt() {
        val pauses = mutableListOf<String>()
        val guard = FeatureGuard(prefs, { throw IllegalStateException("logger unavailable") }) { pauses.add(it) }
        repeat(3) {
            assertFalse(guard.run(privacy, "$privacy/read") { error("projection unavailable") })
            if (it < 2) assertTrue(guard.run(privacy, "$privacy/format") {})
        }
        assertEquals(listOf(privacy), pauses)
        assertTrue(guard.paused(privacy))
        var calls = 0
        assertFalse(guard.run(privacy) { calls++ })
        assertTrue(guard.run(Config.KEY_CLICK_BARRAGE) { calls++ })
        assertEquals(1, calls)
        FaultReceiver.sync(context, prefs, privacy)
        assertEquals(privacy, guard.changed(Config.KEY_RETRY))
        assertTrue(guard.run(privacy) { calls++ })
        assertEquals(2, calls)
    }

    @Test fun receiverIgnoresUnknownAndOnlyRetriesTheChosenFeature() {
        val receiver = FaultReceiver()
        val click = SystemOption.CLICK_WINDOW.key
        listOf(privacy, click, "unknown", Config.KEY_RETRY).forEach { key ->
            receiver.onReceive(context, Intent().putExtra(FaultReceiver.KEY, key))
        }
        FaultReceiver.sync(context, prefs)
        assertEquals(setOf(privacy, click), prefs.getStringSet(Config.KEY_PAUSED, null))
        val guard = FeatureGuard(prefs, {})
        assertTrue(guard.paused(privacy))
        assertTrue(guard.paused(click))
        FaultReceiver.sync(context, prefs, click)
        guard.changed(Config.KEY_PAUSED)
        guard.changed(Config.KEY_RETRY)
        assertTrue(guard.paused(privacy))
        assertFalse(guard.paused(click))
        prefs.edit { putBoolean(Config.KEY_AUTO_PAUSE, false) }
        assertFalse(FeatureGuard(prefs, {}).paused(privacy))
        FaultReceiver.sync(context, prefs)
        guard.changed(Config.KEY_AUTO_PAUSE)
        assertTrue(FaultReceiver.store(context).all.isEmpty())
        repeat(5) { assertFalse(guard.run(privacy) { error("disabled") }) }
        assertFalse(guard.paused(privacy))
    }
}
