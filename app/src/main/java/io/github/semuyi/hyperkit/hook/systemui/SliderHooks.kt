package io.github.semuyi.hyperkit.hook.systemui

import android.graphics.Color
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.SeekBar
import android.widget.TextView
import io.github.semuyi.hyperkit.config.SystemOption
import io.github.semuyi.hyperkit.config.SystemOption.BRIGHTNESS
import io.github.semuyi.hyperkit.config.SystemOption.VOLUME
import java.util.WeakHashMap
import kotlin.math.roundToInt

/** Draw over the slider's container rather than its rotated SeekBar or the whole panel. */
internal class SliderHooks(private val ui: UiRuntime, private val plugin: PluginHooks) {
    private val known = WeakHashMap<SeekBar, SystemOption>()
    private val labels = mutableMapOf<SeekBar, SliderLabel>()

    fun install() {
        for ((owner, option) in listOf("$MAIN.brightness.BrightnessSliderController" to BRIGHTNESS,
            "$MAIN.volume.VolumeSliderController" to VOLUME)
        ) {
            plugin.hook(owner, "getSlider", 0) { chain ->
                val slider = chain.proceed()
                if (slider is SeekBar && ui.main.looper.isCurrentThread) ui.safely { bind(slider, option) }
                slider
            }
        }
        plugin.after(VOLUME_BAR, "onAttachedToWindow", 0) { bind(it.thisObject as SeekBar, VOLUME) }
        plugin.after(BRIGHTNESS_WINDOW, "onAttachedToWindow", 0) { findWindowSlider(it.thisObject as View) }
        plugin.after("$CENTER.widget.VerticalSeekBar", "onAttachedToWindow", 0) {
            val bar = it.thisObject as SeekBar
            known[bar]?.let { option -> bind(bar, option) }
        }
        ui.watch(BRIGHTNESS, VOLUME) {
            clear()
            if (!ui.on(BRIGHTNESS) && !ui.on(VOLUME)) return@watch
            known.entries.toList().forEach { (bar, option) -> bind(bar, option) }
            ui.windows().forEach { root ->
                root.childrenOfType(VOLUME_BAR).forEach { bind(it as SeekBar, VOLUME) }
                root.childrenOfType(BRIGHTNESS_WINDOW).forEach(::findWindowSlider)
                root.childrenOfType("$CENTER.widget.VerticalSeekBar").forEach { slider ->
                    if (slider !in known) findOwner(slider as SeekBar)
                }
            }
        }
        ui.onDispose { clear() }
    }

    private fun findOwner(slider: SeekBar) {
        val recycler = generateSequence(slider.parent) { it.parent }
            .find { it.javaClass.name == "$CENTER.widget.MainPanelRecyclerView" } ?: return
        val holder = recycler.javaClass.getMethod("findContainingViewHolder", View::class.java).invoke(recycler, slider) ?: return
        when (holder.call("getOwner")?.javaClass?.name) {
            "$MAIN.brightness.BrightnessSliderController" -> bind(slider, BRIGHTNESS)
            "$MAIN.volume.VolumeSliderController" -> bind(slider, VOLUME)
        }
    }

    private fun findWindowSlider(root: View) {
        val bar = root.childrenOfType("$CENTER.widget.HorizontalSeekBar").firstOrNull() as? SeekBar ?: return
        bind(bar, BRIGHTNESS)
    }

    private fun bind(slider: SeekBar, option: SystemOption) {
        if (labels[slider]?.option == option) return
        known[slider] = option
        labels.remove(slider)?.remove()
        if (!ui.on(option) || !slider.isAttachedToWindow) return
        val parent = slider.parent as? ViewGroup ?: return
        ui.safely(option) {
            val label = SliderLabel(slider, parent, option)
            labels[slider] = label
            parent.overlay.add(label.text)
            slider.addOnAttachStateChangeListener(label)
            slider.viewTreeObserver.addOnPreDrawListener(label)
        }
    }

    private fun clear() {
        labels.values.toList().forEach { it.remove() }
        labels.clear()
    }

    private inner class SliderLabel(
        val slider: SeekBar,
        val host: ViewGroup,
        val option: SystemOption,
    ) : View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
        val text = TextView(host.context).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            includeFontPadding = false
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setSingleLine()
            setTextColor(Color.WHITE)
            setShadowLayer(4f, 0f, 1f, 0x99000000.toInt())
        }
        private var last = -1
        override fun onPreDraw(): Boolean {
            ui.safely(option) {
                val value = sliderPercentage(slider.min, slider.max, slider.progress, option == VOLUME)
                val visible = slider.isShown && slider.alpha > 0f && value != null
                text.visibility = if (visible) View.VISIBLE else View.INVISIBLE
                if (!visible) return@safely
                if (value != last) {
                    last = value
                    text.text = "$value%"
                    text.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
                }
                val x = (host.width - text.measuredWidth) / 2
                val y = if (host.width > host.height) (host.height - text.measuredHeight) / 2
                    else (host.height * .15f - text.measuredHeight / 2).roundToInt().coerceAtLeast(0)
                if (text.isLayoutRequested || text.left != x || text.top != y || text.width != text.measuredWidth || text.height != text.measuredHeight) {
                    text.layout(x, y, x + text.measuredWidth, y + text.measuredHeight)
                }
                val lightFill = if (host.width > host.height) value >= 50 else value >= 85
                val color = if (lightFill) Color.DKGRAY else Color.WHITE
                if (color != text.currentTextColor) text.setTextColor(color)
            }
            return true
        }

        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) { labels.remove(slider)?.remove() }

        fun remove() {
            if (slider.viewTreeObserver.isAlive) slider.viewTreeObserver.removeOnPreDrawListener(this)
            slider.removeOnAttachStateChangeListener(this)
            host.overlay.remove(text)
        }
    }

    private companion object {
        const val CENTER = "miui.systemui.controlcenter"
        const val MAIN = "$CENTER.panel.main"
        const val VOLUME_BAR = "com.android.systemui.miui.volume.MiuiVolumeSeekBar"
        const val BRIGHTNESS_WINDOW = "miui.systemui.plugin.brightness.slider.BrightnessWindowSliderView"
    }
}

internal fun sliderPercentage(min: Int, max: Int, value: Int, volume: Boolean): Int? {
    if (max <= min) return null
    val position = value.coerceIn(min, max)
    if (volume && max >= 1000 && max % 1000 == 0) {
        // HyperOS uses 1000 units per step and reserves the two ends for mute and maximum.
        val steps = max / 1000
        val level = when (position) {
            0 -> 0
            max -> steps
            else -> 1 + (position.toLong() * (steps - 1) / max).toInt()
        }
        return (level * 100.0 / steps).roundToInt()
    }
    return ((position.toLong() - min) * 100.0 / (max.toLong() - min)).roundToInt()
}
