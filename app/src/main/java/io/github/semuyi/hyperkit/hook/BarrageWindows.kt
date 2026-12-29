package io.github.semuyi.hyperkit.hook

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import io.github.semuyi.hyperkit.config.BarrageArea
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.hook.systemui.call
import io.github.semuyi.hyperkit.hook.systemui.read
import java.lang.ref.WeakReference

/** Owns only the scrolling window. Leave the reply panel, floating ball and settings preview alone. */
internal class BarrageWindows(
    private val prefs: SharedPreferences,
    private val guard: FeatureGuard,
    private val report: (Throwable) -> Unit,
) : DisplayManager.DisplayListener {
    private val main = Handler(Looper.getMainLooper())
    private var current = WeakReference<Any>(null)
    private var original: Placement? = null
    private var overridden = false
    private var displays: DisplayManager? = null
    private var recording = false
    @Volatile private var stopped = false

    private class Placement(params: WindowManager.LayoutParams) {
        val x = params.x
        var y = params.y
        val width = params.width
        val height = params.height
        val gravity = params.gravity

        fun restore(params: WindowManager.LayoutParams) {
            params.gravity = gravity
            params.x = x
            params.y = y
            params.width = width
            params.height = height
        }
    }

    private val changes = SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
        val key = guard.changed(changed)
        main.post {
            val window = current.get() ?: return@post
            if (stopped) return@post
            runCatching {
                if (key == null || key == Config.KEY_PRIVATE_RECORDING) monitor(window)
                if (key == null || key == Config.KEY_PORTRAIT_AREA || key == Config.KEY_LANDSCAPE_AREA) {
                    layout(window)
                }
            }.onFailure(report)
        }
    }

    fun install(type: Class<*>, hooks: MutableList<HookSpec>) {
        fun hook(name: String, vararg args: Class<*>, after: (Any) -> Unit) {
            runCatching {
                val target = type.getDeclaredMethod(name, *args)
                hooks += HookSpec("barrage.$name", target) { chain ->
                    val result = chain.proceed()
                    val window = chain.thisObject
                    if (!stopped && window != null) runCatching { after(window) }.onFailure(report)
                    result
                }
            }.onFailure(report)
        }
        hook("addView") { window ->
            val view = window.read("mView") as? View ?: return@hook
            if (view.isAttachedToWindow) attach(window) else view.post {
                if (!stopped) runCatching {
                    if (window.read("mView") === view && view.isAttachedToWindow) attach(window)
                }.onFailure(report)
            }
        }
        hook("updateBarrageViewWindowParams", Int::class.java) { window ->
            if (current.get() !== window) return@hook
            // Capture the stock offset the host just calculated for the new orientation.
            val params = window.read("mWindowParams") as? WindowManager.LayoutParams ?: return@hook
            if (original?.gravity == Gravity.TOP) original?.y = params.y
            layout(window)
        }
        hook("removeAllWindow") { if (current.get() === it) forget() }
        prefs.registerOnSharedPreferenceChangeListener(changes)
    }

    fun attach(window: Any) {
        if (current.get() === window || stopped || window.read("initFrom") != 0) return
        val params = window.read("mWindowParams") as? WindowManager.LayoutParams ?: return
        if ((window.read("mView") as? View)?.isAttachedToWindow != true) return
        if (current.get() != null) forget()
        current = WeakReference(window)
        original = Placement(params)
        overridden = false
        monitor(window)
        layout(window)
    }

    private fun layout(window: Any, restore: Boolean = false) {
        val view = window.read("mView") as? View ?: return
        if (!view.isAttachedToWindow) return
        val params = window.read("mWindowParams") as? WindowManager.LayoutParams ?: return
        val wm = window.read("mWindowManager") as WindowManager
        val landscape = window.read("currentOrientation") == Configuration.ORIENTATION_LANDSCAPE
        val key = BarrageArea.key(landscape)
        val area = if (restore || guard.paused(key)) null else BarrageArea.parse(prefs.getString(key, null))
        if (area == null && !overridden) return
        val previous = Placement(params)
        val base = original ?: return
        fun applyPlacement() {
            if (area == null) {
                base.restore(params)
            } else {
                val bounds = wm.currentWindowMetrics.bounds
                val size = area.pixels(bounds.width(), bounds.height())
                if (size[2] < 1 || size[3] < 1) return
                // Regions are measured from the physical left edge in both layout directions.
                params.gravity = Gravity.TOP or Gravity.LEFT
                params.x = size[0]
                params.y = size[1]
                params.width = size[2]
                params.height = size[3]
            }
            try {
                if (previous.gravity != params.gravity || previous.width != params.width ||
                    previous.height != params.height || previous.x != params.x || previous.y != params.y
                ) wm.updateViewLayout(view, params)
                overridden = area != null
            } catch (error: Throwable) {
                previous.restore(params)
                throw error
            }
        }
        if (area == null) applyPlacement()
        else if (!guard.run(key) { applyPlacement() } && guard.paused(key) && overridden) {
            layout(window, restore = true)
        }
    }

    private fun monitor(window: Any) {
        val enabled = prefs.getBoolean(Config.KEY_PRIVATE_RECORDING, false)
        if (enabled && displays == null) {
            val context = window.read("mContext") as Context
            val manager = context.getSystemService(DisplayManager::class.java)
            manager.registerDisplayListener(this, main)
            displays = manager
        } else if (!enabled) {
            displays?.unregisterDisplayListener(this)
            displays = null
            recording = false
        }
        updateRecording()
    }

    override fun onDisplayAdded(displayId: Int) = updateRecording()
    override fun onDisplayRemoved(displayId: Int) = updateRecording()
    override fun onDisplayChanged(displayId: Int) = Unit

    private fun updateRecording() {
        if (stopped || displays == null) return
        val window = current.get() ?: return
        runCatching {
            val active = privateMessage(window)
            if (active && !recording) {
                window.call("hideReplyWindow")
                window.call("removeBarrgaeOnScreen")
            }
            recording = active
        }.onFailure(report)
    }

    /** Query only whether a projection exists. An unknown state must not expose a message. */
    fun privateMessage(window: Any): Boolean {
        if (!prefs.getBoolean(Config.KEY_PRIVATE_RECORDING, false)) return false
        var hide = true
        guard.run(Config.KEY_PRIVATE_RECORDING, "${Config.KEY_PRIVATE_RECORDING}/read") {
            val context = window.read("mContext") as Context
            val manager = context.getSystemService(MediaProjectionManager::class.java)
            hide = manager.call("getActiveProjectionInfo") != null
        }
        return hide
    }

    private fun forget() {
        current.clear()
        original = null
        overridden = false
        displays?.unregisterDisplayListener(this)
        displays = null
        recording = false
    }

    fun detach(): Any? {
        stopped = true
        prefs.unregisterOnSharedPreferenceChangeListener(changes)
        main.removeCallbacksAndMessages(null)
        val window = current.get()
        val cleanup = Runnable {
            if (window != null) runCatching { layout(window, restore = true) }.onFailure(report)
            runCatching { forget() }.onFailure(report)
        }
        if (main.looper.isCurrentThread) cleanup.run() else main.postAtFrontOfQueue(cleanup)
        return window
    }

    fun restore(window: Any?) {
        if (window != null) main.post { runCatching { attach(window) }.onFailure(report) }
    }
}
