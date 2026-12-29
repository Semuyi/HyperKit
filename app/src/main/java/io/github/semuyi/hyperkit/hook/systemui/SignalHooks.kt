package io.github.semuyi.hyperkit.hook.systemui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.net.wifi.WifiManager
import android.view.View
import android.view.ViewTreeObserver
import android.widget.ImageView
import android.widget.TextView
import io.github.semuyi.hyperkit.config.SystemOption.*

/** Change presentation only. SystemUI remains the source of signal, roaming and call state. */
internal class SignalHooks(private val ui: UiRuntime, private val bar: PhoneBar) {
    private val options = arrayOf(HIDE_HD, HIDE_VOLTE, HIDE_VONR, HIDE_VOWIFI, ROAMING, WIFI_STYLE, WIFI_STANDARD)
    private var root: View? = null
    private val badges = mutableListOf<Badge>()
    private var wifi: Wifi? = null
    private val rescan = Runnable { ui.safely { attach() } }
    private val preDraw = ViewTreeObserver.OnPreDrawListener {
        if (!ui.detached) ui.safely {
            badges.forEach { it.apply() }
            wifi?.apply()
        }
        true
    }

    fun install() {
        bar.observe { attach() }
        ui.watch(*options) { attach() }
        ui.after("$VIEWS.MiuiStatusIconContainer", "onViewAdded", 1) { chain ->
            if (root != null && (chain.thisObject as View).hasParent(BAR)) {
                ui.main.removeCallbacks(rescan)
                ui.main.post(rescan)
            }
        }
        ui.onDispose { clear() }
    }

    private fun clear() {
        root?.viewTreeObserver?.let { if (it.isAlive) it.removeOnPreDrawListener(preDraw) }
        root = null
        badges.forEach { it.restore() }
        badges.clear()
        wifi?.restore()
        wifi = null
    }

    private fun attach() {
        clear()
        if (options.none(ui::on)) return
        val view = bar.view ?: return
        root = view
        for (mobile in view.childrenOfType("$SB.pipeline.mobile.ui.view.ModernStatusBarMobileView")) {
            for (name in listOf("mobile_speech_hd", "mobile_volte", "mobile_volte_no_service", "mobile_vowifi",
                "mobile_roaming", "mobile_small_roam")) {
                val badge = mobile.named(name) ?: continue
                badges += Badge(badge, name)
            }
        }
        val image = view.named("wifi_signal") as? ImageView
        val standard = view.named("wifi_standard") as? TextView
        if ((ui.on(WIFI_STYLE) || ui.on(WIFI_STANDARD)) && image != null && standard != null) {
            wifi = Wifi(image, standard)
        }
        view.viewTreeObserver.addOnPreDrawListener(preDraw)
        view.invalidate()
    }

    private inner class Badge(val view: View, val name: String) {
        private val width = view.layoutParams.width
        private val scaleX = view.scaleX
        private val scaleY = view.scaleY
        private var applied = 1f
        private var tag: Any? = null
        private var resource = ""

        fun apply() {
            if (view.tag != tag) {
                tag = view.tag
                resource = view.iconName()
            }
            val hide = when (name) {
                "mobile_speech_hd" -> ui.on(HIDE_HD)
                "mobile_volte", "mobile_volte_no_service" -> when {
                    "vonr" in resource -> ui.on(HIDE_VONR)
                    "hd_voice" in resource -> ui.on(HIDE_HD)
                    else -> ui.on(HIDE_VOLTE)
                }
                "mobile_vowifi" -> ui.on(HIDE_VOWIFI)
                else -> false
            }
            val scale = when {
                hide -> 0f
                ui.on(ROAMING) && "roam" in name -> .72f
                else -> 1f
            }
            if (scale == applied) return
            // Never overwrite visibility. If the radio changes state while hidden the live value survives.
            if (applied == 0f || scale == 0f) {
                view.layoutParams = view.layoutParams.apply { this.width = if (hide) 0 else this@Badge.width }
            }
            view.scaleX = scaleX * scale
            view.scaleY = scaleY * scale
            applied = scale
        }

        fun restore() {
            if (applied == 1f) return
            view.scaleX = scaleX
            view.scaleY = scaleY
            if (applied == 0f) view.layoutParams = view.layoutParams.apply { this.width = this@Badge.width }
        }
    }

    private inner class Wifi(val image: ImageView, val label: TextView) {
        private val binder = ui.loader.loadClass("$SB.pipeline.wifi.ui.binder.MiuiWifiViewBinder")
        private val stockVisible = binder.getField("lastWifiStandardVisible")
        private val stockLabel = binder.getField("lastWifiStandardText")
        private val alpha = image.imageAlpha
        private val arcs = WifiArcs()
        private var drawing = false
        private var tag: Any? = null
        private var level: Int? = null
        private var generation = 0

        @Suppress("DEPRECATION")
        fun apply() {
            if (tag != image.tag) {
                tag = image.tag
                level = image.iconName().removePrefix("stat_sys_wifi_signal_").toIntOrNull()?.takeIf { it in 0..3 }
                if (ui[WIFI_STANDARD] == 1) {
                    generation = wifiGeneration(image.context.getSystemService(WifiManager::class.java).connectionInfo?.wifiStandard ?: 0)
                }
            }
            when (ui[WIFI_STANDARD]) {
                1 -> {
                    val value = stockLabel.get(null)?.toString()?.toIntOrNull()?.takeIf { it in 5..7 } ?: generation
                    if (value > 0 && !label.text.contentEquals(value.toString())) label.text = value.toString()
                    val visibility = if (value > 0) View.VISIBLE else View.GONE
                    if (label.visibility != visibility) label.visibility = visibility
                }
                2 -> if (label.visibility != View.GONE) label.visibility = View.GONE
            }
            val style = ui[WIFI_STYLE]
            val strength = level
            if (style <= 0 || strength == null) {
                if (drawing) removeDrawing()
                return
            }
            if (!drawing) {
                image.overlay.add(arcs)
                image.imageAlpha = 0
                drawing = true
            }
            arcs.update(image.width, image.height, strength, style, label.currentTextColor)
        }

        private fun removeDrawing() {
            image.overlay.remove(arcs)
            image.imageAlpha = alpha
            drawing = false
        }

        fun restore() {
            if (drawing) removeDrawing()
            label.visibility = if (stockVisible.getBoolean(null)) View.VISIBLE else View.GONE
            label.text = stockLabel.get(null) as? String
        }
    }
}

private fun View.iconName(): String {
    val id = tag as? Int ?: return ""
    return if (id == 0) "" else runCatching { resources.getResourceEntryName(id) }.getOrDefault("")
}

private class WifiArcs : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private var strength = 0
    private var style = 0
    private var tint = 0

    fun update(width: Int, height: Int, strength: Int, style: Int, tint: Int) {
        if (bounds.width() == width && bounds.height() == height &&
            this.strength == strength && this.style == style && this.tint == tint
        ) return
        setBounds(0, 0, width, height)
        this.strength = strength
        this.style = style
        this.tint = tint
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val width = bounds.width().toFloat()
        val size = minOf(width, bounds.height() * 1.25f) * if (style == 1) .79f else 1f
        val x = width * .5f
        val y = bounds.exactCenterY() + size * .34f
        paint.color = tint
        paint.style = Paint.Style.FILL
        canvas.drawCircle(x, y, size * .071f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = size * when (style) { 2 -> .068f; 3 -> .135f; else -> .096f }
        for (i in 1..3) {
            val r = size * .188f * i
            paint.alpha = if (i <= strength) tint ushr 24 else (tint ushr 24) / 4
            canvas.drawArc(x - r, y - r, x + r, y + r, 222f, 96f, false, paint)
        }
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter }
    @Deprecated("Deprecated by Android")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
