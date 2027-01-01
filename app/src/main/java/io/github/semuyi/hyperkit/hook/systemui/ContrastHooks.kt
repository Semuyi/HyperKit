package io.github.semuyi.hyperkit.hook.systemui

import android.content.Intent
import android.graphics.Rect
import android.view.Display
import android.view.SurfaceControl
import android.view.View
import io.github.semuyi.hyperkit.config.SystemOption.CONTRAST
import java.util.concurrent.Executor
import java.util.function.Consumer

/** Use the ROM's composition sampler. Only two median brightness values leave the compositor. */
internal class ContrastHooks(private val ui: UiRuntime, private val bar: PhoneBar) {
    private val listenerType by lazy { runCatching { ui.loader.loadClass("com.miui.systemui.plugin.view.PluginCompositionSamplingListener") }.getOrNull() }
    private val intensity by lazy { ui.methodOrNull(DISPATCHER, "applyDarkIntensity", 1) }
    private val areas by lazy { ui.methodOrNull(DISPATCHER, "setIconsDarkArea", 1) }
    private val samplers = mutableListOf<Any>()
    private var host: View? = null
    private var dispatcher: Any? = null
    private var stockAreas = arrayListOf<Rect>()
    private var stockIntensity = 0f
    private var updating = false
    private var generation = 0
    private var region = Rect()
    private var registered = false
    private val sides = arrayOfNulls<Boolean>(2)
    private val ready get() = sides.all { it != null }
    private val layout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> schedule() }
    private val attachment = object : View.OnAttachStateChangeListener {
        override fun onViewDetachedFromWindow(v: View) = stop()
        override fun onViewAttachedToWindow(v: View) = schedule()
    }
    private val update = Runnable { ui.safely { sample() } }

    fun install() {
        val intensityMethod = intensity
        val areasMethod = areas
        if (intensityMethod == null || areasMethod == null) {
            ui.missing(
                "adaptive status bar contrast",
                "$DISPATCHER#applyDarkIntensity/1",
                "$DISPATCHER#setIconsDarkArea/1",
            )
        } else {
            ui.hook(intensityMethod) { chain ->
                if (updating || dispatcher == null || dispatcher !== chain.thisObject) return@hook chain.proceed()
                stockIntensity = chain.getArg(0) as Float
                if (ready) chain.proceed(arrayOf(tint())) else chain.proceed()
            }
            ui.hook(areasMethod) { chain ->
                if (updating || dispatcher == null || dispatcher !== chain.thisObject) return@hook chain.proceed()
                stockAreas = copyAreas(chain.getArg(0))
                if (ready) chain.proceed(arrayOf(tintAreas())) else chain.proceed()
            }
        }
        bar.observe { if (ui.on(CONTRAST)) bind(it) }
        ui.afterIfPresent(BAR, "setDarkIconDispatcher", 1) { if (ui.on(CONTRAST)) schedule() }
        ui.watch(CONTRAST) { bind(bar.view?.takeIf { ui.on(CONTRAST) }) }
        ui.onDispose { bind(null) }
    }

    private fun copyAreas(value: Any?) = (value as? List<*>)?.filterIsInstance<Rect>()
        ?.mapTo(arrayListOf()) { Rect(it) } ?: arrayListOf()

    private fun bind(view: View?) {
        host?.removeOnLayoutChangeListener(layout)
        host?.removeOnAttachStateChangeListener(attachment)
        stop()
        host = view ?: return
        if (!registered) {
            registered = true
            ui.receive(view.context.applicationContext, Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF) {
                if (it.action == Intent.ACTION_SCREEN_OFF) stop() else schedule()
            }
        }
        view.addOnLayoutChangeListener(layout)
        view.addOnAttachStateChangeListener(attachment)
        schedule()
    }

    private fun schedule() {
        if (host == null || !ui.on(CONTRAST)) return
        ui.main.removeCallbacks(update)
        ui.main.postDelayed(update, 64L)
    }

    private fun sample() {
        val view = host ?: return
        if (!ui.on(CONTRAST) || !view.isAttachedToWindow || view.display?.state != Display.STATE_ON) return stop()
        val dark = dispatcherOf(view) ?: return stop()
        val type = listenerType ?: run {
            ui.missing("adaptive status bar contrast", "com.miui.systemui.plugin.view.PluginCompositionSamplingListener")
            stop()
            return
        }
        val bounds = Rect()
        if (!view.getGlobalVisibleRect(bounds) || bounds.width() < 8) return stop()
        if (dispatcher === dark && bounds == region) return
        stop()
        val surface = view.rootView.call("getViewRootImpl")?.call("getSurfaceControl") as? SurfaceControl ?: return
        if (!surface.isValid) return
        val ctor = type.getConstructor(Executor::class.java, Consumer::class.java)
        val register = type.getMethod("register", type, Int::class.javaPrimitiveType,
            SurfaceControl::class.java, Rect::class.java)
        stockAreas = copyAreas(dark.read("mTintAreas"))
        stockIntensity = dark.read("mDarkIntensity") as Float
        region = bounds
        dispatcher = dark
        val current = generation
        try {
            for (side in sides.indices) {
                val part = Rect(bounds)
                if (side == 0) part.right -= bounds.width() * 2 / 3 else part.left += bounds.width() * 2 / 3
                val listener = ctor.newInstance(view.context.mainExecutor, Consumer<Float> { luma ->
                    if (current == generation && !ui.detached) ui.safely { onSample(side, luma) }
                })
                samplers.add(listener)
                register.invoke(null, listener, Display.DEFAULT_DISPLAY, surface, part)
            }
        } catch (e: Throwable) {
            stop()
            throw e
        }
    }

    private fun onSample(side: Int, brightness: Float) {
        if (brightness !in 0f..1f) return
        val dark = darkIconsForLuma(sides[side], brightness)
        if (dark == sides[side]) return
        sides[side] = dark
        if (ready) apply(tintAreas(), tint())
    }

    private fun tint() = if (sides.contains(true)) 1f else 0f

    private fun tintAreas(): ArrayList<Rect> {
        if (sides[0] == sides[1]) return arrayListOf()
        val half = Rect(region).apply {
            if (sides[0] == true) right = centerX() else left = centerX()
        }
        return arrayListOf(half)
    }

    private fun dispatcherOf(view: View): Any? {
        (runCatching { view.read("mDarkIconDispatcher") }.getOrNull())?.let { return it }
        val manager = runCatching { view.read("mDarkIconManager") }.getOrNull() ?: return null
        return runCatching { manager.read("mDarkIconDispatcher") }.getOrNull()
    }

    private fun apply(bounds: ArrayList<Rect>, value: Float) {
        val current = dispatcher ?: return
        val areasMethod = areas ?: return
        val intensityMethod = intensity ?: return
        updating = true
        try {
            areasMethod.invoke(current, bounds)
            intensityMethod.invoke(current, value)
        } finally {
            updating = false
        }
    }

    private fun stop() {
        ui.main.removeCallbacks(update)
        generation++
        for (listener in samplers) {
            listenerType?.let { type ->
                ui.safely { type.getMethod("unregister", type).invoke(null, listener) }
            }
            ui.safely { listener.call("destroy") }
        }
        samplers.clear()
        if (ready) ui.safely { apply(stockAreas, stockIntensity) }
        sides.fill(null)
        dispatcher = null
    }

    private companion object { const val DISPATCHER = "$SB.phone.DarkIconDispatcherImpl" }
}

internal fun darkIconsForLuma(previous: Boolean?, brightness: Float): Boolean =
    brightness >= when (previous) { true -> .40f; false -> .52f; null -> .46f }
