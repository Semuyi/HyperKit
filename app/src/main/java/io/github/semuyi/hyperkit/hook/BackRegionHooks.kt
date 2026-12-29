package io.github.semuyi.hyperkit.hook

import android.content.SharedPreferences
import android.graphics.Region
import android.view.WindowManager
import io.github.semuyi.hyperkit.config.SystemOption.BACK_EDGE
import io.github.semuyi.hyperkit.config.get

/** Optional system-server scope. The window manager owns this region on the OS4 Rust launcher.
 * Keep the window-manager path free of IPC, settings reads, and changes to window geometry. */
internal class BackRegionHooks(private val loader: ClassLoader, private val prefs: SharedPreferences) {
    @Volatile private var selection = 0
    private val change = SharedPreferences.OnSharedPreferenceChangeListener { source, key ->
        if (key == null || key == BACK_EDGE.key) selection = runCatching { source[BACK_EDGE] }.getOrDefault(0)
    }

    fun specs(): List<HookSpec> {
        val method = loader.loadClass("com.android.server.wm.WindowState").getDeclaredMethod(
            "getSurfaceTouchableRegion", Region::class.java, WindowManager.LayoutParams::class.java,
        )
        prefs.registerOnSharedPreferenceChangeListener(change)
        selection = runCatching { prefs[BACK_EDGE] }.getOrDefault(0)
        return listOf(HookSpec("system.backGestureRegion", method) { chain ->
            val result = chain.proceed()
            val choice = selection
            if (choice != 0) {
                val params = chain.getArg(1) as? WindowManager.LayoutParams
                val region = chain.getArg(0) as? Region
                if (params != null && region != null && params.packageName == "com.miui.home") {
                    val slice = backRegion(params.packageName, params.title, params.width, choice)
                    if (slice != null && !region.isEmpty) {
                        val bounds = region.bounds
                        if (bounds.left >= 0 && bounds.right <= params.width &&
                            slice.right > bounds.left && slice.left < bounds.right
                        ) {
                            region.op(slice.left, bounds.top, slice.right, bounds.bottom, Region.Op.INTERSECT)
                        }
                    }
                }
            }
            result
        })
    }

    fun detach() {
        selection = 0
        try {
            prefs.unregisterOnSharedPreferenceChangeListener(change)
        } catch (_: RuntimeException) {
            // The remote preference service may already be gone during a reload.
        }
    }
}
