package io.github.semuyi.hyperkit.hook.systemui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.View
import android.view.ViewGroup
import java.lang.ref.WeakReference

internal const val BAR = "$SB.phone.MiuiPhoneStatusBarView"
internal const val VIEWS = "$SB.views"

internal fun View.named(name: String): View? {
    val id = resources.getIdentifier(name, "id", context.packageName).takeIf { it != 0 }
        ?: resources.getIdentifier(name, "id", UI)
    return if (id == 0) null else findViewById(id)
}

internal fun View.hasParent(type: String) = generateSequence(parent) { it.parent }.any { it.javaClass.name == type }

internal fun View.childrenOfType(type: String): Sequence<View> = sequence {
    if (this@childrenOfType.javaClass.name == type) yield(this@childrenOfType)
    if (this@childrenOfType is ViewGroup) {
        for (i in 0 until childCount) getChildAt(i)?.let { yieldAll(it.childrenOfType(type)) }
    }
}

internal fun UiRuntime.windows(): List<View> {
    val global = loader.loadClass("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)!!
    return (global.call("getWindowViews") as List<*>).filterIsInstance<View>().filter { it.isAttachedToWindow }
}

internal fun UiRuntime.receive(context: Context, vararg actions: String, action: (Intent) -> Unit) {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!detached) safely { action(intent) }
        }
    }
    val filter = IntentFilter().apply { actions.forEach(::addAction) }
    context.registerReceiver(receiver, filter, null, main, Context.RECEIVER_EXPORTED)
    onDispose { context.unregisterReceiver(receiver) }
}

/** A hot reload does not reinflate the bar. Locate its existing view once, then follow attachment. */
internal class PhoneBar(private val ui: UiRuntime) {
    private var reference: WeakReference<View>? = null
    val view: View? get() = reference?.get()?.takeIf { it.isAttachedToWindow }
    private val observers = mutableListOf<(View) -> Unit>()

    fun observe(action: (View) -> Unit) { observers.add(action) }

    fun fromChild(child: View) {
        if (view != null) return
        val parent = generateSequence(child.parent) { it.parent }.find { it.javaClass.name == BAR }
        if (parent is View) attach(parent)
    }

    private fun attach(bar: View) {
        if (ui.detached || reference?.get() === bar || bar.display?.displayId != 0) return
        reference = WeakReference(bar)
        observers.forEach { ui.safely { it(bar) } }
    }

    fun install() {
        ui.after(BAR, "onAttachedToWindow", 0) { attach(it.thisObject as View) }
        ui.onChange { key ->
            if (key == null && view == null) {
                ui.windows().filter { it.display?.displayId == 0 }
                    .firstNotNullOfOrNull { it.childrenOfType(BAR).firstOrNull { b -> b.isAttachedToWindow } }?.let(::attach)
            }
        }
    }
}
