package io.github.semuyi.hyperkit.hook.systemui

import android.app.KeyguardManager
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityNodeInfo
import io.github.semuyi.hyperkit.config.SystemOption.HANDLE_BACK
import kotlin.math.roundToInt

internal class GestureHooks(private val ui: UiRuntime) {
    private val tap = HandleTap()
    private var viewType = "$UI.navigationbar.views.NavigationBarView"

    fun install() {
        // Keep the system's own buttons and gesture exclusions. Only the visible pill is added
        // to the navigation window's touchable region, never the full bottom edge.
        val navigationBars = NAV_PACKAGES.map { "$it.NavigationBar" }
        val navType = navigationBars.firstOrNull { ui.methodOrNull(it, "getButtonLocations", 2) != null }
        if (navType == null) {
            ui.missing("gesture handle bounds", *navigationBars.map { "$it#getButtonLocations/2" }.toTypedArray())
            return
        }
        viewType = "${navType}View"
        val frameType = "${navType}Frame"
        ui.hookIfPresent(navType, "getButtonLocations", 2) { chain ->
            val region = chain.proceed()
            if (ui.on(HANDLE_BACK) && region is Region && chain.getArg(0) == false && chain.getArg(1) == false) {
                ui.safely(HANDLE_BACK) {
                    val nav = chain.thisObject!!.read("mView") as View
                    bounds(nav)?.let { region.op(it, Region.Op.UNION) }
                }
            }
            region
        }
        if (!ui.hookIfPresent(frameType, "dispatchTouchEvent", 1) { chain ->
                val consumed = chain.proceed()
                if (!ui.on(HANDLE_BACK)) return@hookIfPresent consumed
                val frame = chain.thisObject as View
                val event = chain.getArg(0) as MotionEvent
                var handled = false
                ui.safely(HANDLE_BACK) {
                    if (event.actionMasked == MotionEvent.ACTION_DOWN || tap.tracking) {
                        val nav = frame.childrenOfType(viewType).firstOrNull { it.isShown }
                        if (nav != null) handled = touch(nav, event) else tap.cancel()
                    }
                }
                handled || consumed == true
            }
        ) ui.missing("gesture handle touch", "$frameType#dispatchTouchEvent/1")
        ui.watch(HANDLE_BACK) { reset() }
        ui.onDispose { reset() }
    }

    private fun bounds(nav: View): Rect? {
        if (nav.display?.displayId != 0 || !nav.isShown || nav.read("mNavBarMode") != 2) return null
        val handle = nav.call("getHomeHandle")?.read("mCurrentView") as? View ?: return null
        if (!handle.isShown || handle.alpha < .1f || handle.width <= 0) return null
        val pill = pillRect(handle) ?: return null
        if (pill.isEmpty) return null
        val xy = IntArray(2)
        handle.getLocationInWindow(xy)
        val rect = Rect()
        pill.roundOut(rect)
        rect.inset(0, -(handle.resources.displayMetrics.density * 7).roundToInt())
        rect.offset(xy[0], xy[1])
        return rect.takeIf { it.intersect(0, 0, nav.rootView.width, nav.rootView.height) }
    }

    /** Newer builds expose the drawn pill directly; older ones only keep its radius and bottom inset. */
    private fun pillRect(handle: View): RectF? {
        runCatching { handle.call("getPillRect") as? RectF }.getOrNull()?.let { return it }
        val radius = runCatching { handle.read("mRadius") as? Float }.getOrNull() ?: return null
        val bottom = runCatching { handle.read("mBottom") as? Float }.getOrNull() ?: return null
        val height = radius * 2f
        val bottomY = handle.height - bottom
        return RectF(0f, bottomY - height, handle.width.toFloat(), bottomY)
    }

    private fun touch(nav: View, event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            tap.cancel()
            if (!hit(nav, event)) return false
            tap.start(event.rawX, event.rawY, event.eventTime, ViewConfiguration.get(nav.context).scaledTouchSlop)
            return true
        }
        if (!tap.tracking) return false
        if (event.pointerCount != 1) {
            tap.cancel()
            return false
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> tap.move(event.rawX, event.rawY)
            MotionEvent.ACTION_UP -> if (tap.end(event.rawX, event.rawY, event.eventTime) && hit(nav, event)) {
                // Reuse SystemUI's own Back key dispatch and the active display.
                val button = nav.call("getBackButton")?.read("mCurrentView") as? View
                if (button?.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null) != true) {
                    sendBack()
                }
            }
            else -> tap.cancel()
        }
        return true
    }

    // Some gesture-only layouts do not inflate a Back button at all.
    private fun sendBack() {
        val type = ui.loader.loadClass("android.hardware.input.InputManagerGlobal")
        val input = type.getMethod("getInstance").invoke(null) ?: return
        val send = type.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
        val now = SystemClock.uptimeMillis()
        for (action in KeyEvent.ACTION_DOWN..KeyEvent.ACTION_UP) {
            val key = KeyEvent(
                now, SystemClock.uptimeMillis(), action, KeyEvent.KEYCODE_BACK, 0, 0,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM or KeyEvent.FLAG_VIRTUAL_HARD_KEY,
                InputDevice.SOURCE_KEYBOARD,
            )
            send.invoke(input, key, 0)
        }
    }

    private fun hit(nav: View, event: MotionEvent): Boolean {
        if (nav.context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false) return false
        val rect = bounds(nav) ?: return false
        val origin = IntArray(2)
        nav.rootView.getLocationOnScreen(origin)
        return rect.contains(event.rawX.toInt() - origin[0], event.rawY.toInt() - origin[1])
    }

    private fun reset() {
        tap.cancel()
        ui.windows().forEach { window ->
            window.childrenOfType(viewType).forEach { it.requestLayout() }
        }
    }

    private companion object {
        val NAV_PACKAGES = listOf("$UI.navigationbar.views", "$UI.navigationbar")
    }
}
