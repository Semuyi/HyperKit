package io.github.semuyi.hyperkit.hook

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.core.content.edit
import io.github.libxposed.api.XposedInterface.Chain
import io.github.semuyi.hyperkit.config.BarrageArea
import io.github.semuyi.hyperkit.config.Config
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config as Device
import java.lang.reflect.Proxy

/** A synthetic host window. No notifications, projection or installed Xiaomi apps are needed. */
@RunWith(RobolectricTestRunner::class)
@Device(sdk = [33])
class BarrageWindowsTest {
    private class Host(activity: Activity) {
        val initFrom = 0
        var currentOrientation = Configuration.ORIENTATION_PORTRAIT
        val mView: View = activity.window.decorView
        val mWindowParams = WindowManager.LayoutParams().apply {
            gravity = Gravity.TOP
            width = -1
            height = 113
            x = 0
            y = 49
        }
        var updates = 0
        var reject = false
        val mWindowManager = object : WindowManager by activity.windowManager {
            override fun getCurrentWindowMetrics() = activity.windowManager.currentWindowMetrics

            override fun updateViewLayout(view: View, params: ViewGroup.LayoutParams) {
                assertSame(mView, view)
                assertSame(mWindowParams, params)
                if (reject) error("window rejected")
                updates++
            }
        }
        fun addView() = Unit
        fun removeAllWindow() = Unit
        fun updateBarrageViewWindowParams(orientation: Int) {
            currentOrientation = orientation
            mWindowParams.y = if (orientation == Configuration.ORIENTATION_LANDSCAPE) 17 else 49
        }
        fun placement() = with(mWindowParams) { listOf(x, y, width, height, gravity) }
    }

    @Test fun takesTheHostsRotatedOffsetAndRestoresOnDisableAndReload() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup().visible()
        val activity = controller.get()
        val host = Host(activity)
        val prefs = activity.getSharedPreferences("areas", Context.MODE_PRIVATE)
        val failures = mutableListOf<Throwable>()
        val guard = FeatureGuard(prefs, { failures.add(it) })
        val windows = BarrageWindows(prefs, guard) { failures.add(it) }
        val specs = mutableListOf<HookSpec>()
        windows.install(Host::class.java, specs)
        assertTrue(failures.toString(), failures.isEmpty())
        fun invoke(name: String, vararg args: Any) {
            val spec = specs.single { it.target.name == name }
            var calls = 0
            val chain = Proxy.newProxyInstance(Chain::class.java.classLoader, arrayOf(Chain::class.java)) { _, method, _ ->
                when (method.name) {
                    "getThisObject" -> host
                    "proceed" -> {
                        calls++
                        (spec.target as java.lang.reflect.Method).apply { isAccessible = true }.invoke(host, *args)
                    }
                    else -> error(method.name)
                }
            } as Chain
            spec.hooker.intercept(chain)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, calls)
        }
        fun change(landscape: Boolean, area: BarrageArea?) {
            prefs.edit { putString(BarrageArea.key(landscape), area?.encode()) }
            shadowOf(Looper.getMainLooper()).idle()
        }
        fun expect(area: BarrageArea) {
            val screen = host.mWindowManager.currentWindowMetrics.bounds
            val size = area.pixels(screen.width(), screen.height())
            assertEquals(size.toList() + (Gravity.TOP or Gravity.LEFT), host.placement())
        }
        try {
            invoke("addView")
            assertEquals(0, host.updates)
            val portrait = BarrageArea(4, 6, 88, 22)
            val landscape = BarrageArea(20, 32, 83, 64)
            change(false, portrait)
            expect(portrait)
            change(true, landscape)
            expect(portrait)
            invoke("updateBarrageViewWindowParams", Configuration.ORIENTATION_LANDSCAPE)
            expect(landscape)
            change(true, null)
            assertEquals(listOf(0, 17, -1, 113, Gravity.TOP), host.placement())
            host.reject = true
            change(true, landscape)
            assertEquals(listOf(0, 17, -1, 113, Gravity.TOP), host.placement())
            assertEquals("window rejected", failures.single().message)
            host.reject = false
            invoke("updateBarrageViewWindowParams", Configuration.ORIENTATION_PORTRAIT)
            expect(portrait)
            assertSame(host, windows.detach())
            assertEquals(listOf(0, 49, -1, 113, Gravity.TOP), host.placement())
            change(false, null)
            assertEquals(49, host.mWindowParams.y)
        } finally {
            windows.detach()
            controller.pause().stop().destroy()
        }
    }

    @Test fun aMissingRecordingStateDoesNotRevealMessagesOrPauseUnrelatedOptions() {
        val prefs = org.robolectric.RuntimeEnvironment.getApplication()
            .getSharedPreferences("recording", Context.MODE_PRIVATE)
        val guard = FeatureGuard(prefs, {})
        val windows = BarrageWindows(prefs, guard) {}
        val hostWithoutProjectionService = Any()
        assertFalse(windows.privateMessage(hostWithoutProjectionService))
        prefs.edit { putBoolean(Config.KEY_PRIVATE_RECORDING, true) }
        repeat(3) {
            assertTrue(windows.privateMessage(hostWithoutProjectionService))
            guard.run(Config.KEY_PRIVATE_RECORDING) { recordingMessage("App", 1, false) }
        }
        assertTrue(guard.paused(Config.KEY_PRIVATE_RECORDING))
        assertFalse(guard.paused(Config.KEY_CLICK_BARRAGE))
        assertTrue(windows.privateMessage(hostWithoutProjectionService))
    }
}
