package io.github.semuyi.hyperkit.hook.systemui

import android.content.Context
import android.os.Looper
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.config.ElementLayout
import io.github.semuyi.hyperkit.config.LayoutTarget
import io.github.semuyi.hyperkit.config.Placement
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [33])
class RuntimeLayoutTest {
    @Test fun realTimeUpdatesPauseRetryAndResetStayLocalToTheirTarget() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("layout_runtime", Context.MODE_PRIVATE)
        val errors = mutableListOf<Throwable>()
        val ui = UiRuntime(javaClass.classLoader!!, prefs) { errors.add(it) }
        val speed = LayoutTarget.SPEED
        val clock = LayoutTarget.CLOCK
        val initial = ElementLayout(Placement(-4, 1, 115))
        val changed = ElementLayout(Placement(11, -3, 110))
        val events = mutableListOf<ElementLayout>()
        fun flush() = shadowOf(Looper.getMainLooper()).idle()
        prefs.edit().putString(clock.key, clock.encode(initial)).apply()
        ui.watch(layouts = setOf(clock)) { events.add(ui[clock]) }
        ui.start()
        flush()
        assertEquals(listOf(initial), events)
        prefs.edit().putString(speed.key, speed.encode(changed)).apply()
        flush()
        assertEquals(changed, ui[speed])
        assertEquals(listOf(initial), events)
        prefs.edit().putString(clock.key, clock.encode(changed)).apply()
        flush()
        assertEquals(listOf(initial, changed), events)
        prefs.edit().putStringSet(Config.KEY_PAUSED, setOf(clock.key)).apply()
        flush()
        assertEquals(clock.defaults, ui[clock])
        assertEquals(changed, ui[speed])
        prefs.edit().remove(Config.KEY_PAUSED).apply()
        flush()
        assertEquals(changed, ui[clock])
        prefs.edit().remove(clock.key).apply()
        flush()
        assertEquals(clock.defaults, ui[clock])
        assertEquals(changed, ui[speed])
        ui.stop()
        val count = events.size
        prefs.edit().putString(clock.key, clock.encode(initial)).apply()
        flush()
        assertEquals(count, events.size)
        assertEquals(speed.defaults, ui[speed])
        assertTrue(errors.toString(), errors.isEmpty())
    }
}
