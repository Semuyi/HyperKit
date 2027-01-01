package io.github.semuyi.hyperkit.hook.portal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.RelativeLayout
import android.widget.TextView
import android.widget.Toast
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.hook.securitycenter.ModuleResources
import io.github.semuyi.hyperkit.hook.securitycenter.ScFlags
import io.github.semuyi.hyperkit.hook.securitycenter.callMethodIfPresent
import io.github.semuyi.hyperkit.hook.securitycenter.fieldValue
import io.github.semuyi.hyperkit.hook.securitycenter.invokeStaticMethod
import io.github.semuyi.hyperkit.hook.securitycenter.optionalHook
import io.github.semuyi.hyperkit.hook.systemui.UiRuntime
import io.github.semuyi.hyperkit.station.StationContract
import java.io.File
import java.io.FileOutputStream
import java.util.WeakHashMap
import java.util.concurrent.Executors
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Adds a compact Station action to the expanded image and text recognition cards.
 *
 * The image card already lays out an invisible shopping action; its slot is reclaimed while the
 * feature is on and restored exactly when it is switched off. The text card gets a fifth action
 * inserted after Translate, falling back to an icon-only button when the row is too narrow.
 */
internal class PortalStationHooks(
    private val loader: ClassLoader,
    private val ui: UiRuntime,
    private val flags: ScFlags,
) {
    private class ImageSlot(
        val button: TextView,
        val visibility: Int,
        val enabled: Boolean,
        val alpha: Float,
        val text: CharSequence,
        val drawables: Array<Drawable?>,
        val description: CharSequence?,
    )

    private class TextState(
        var operationsEnabled: Boolean = true,
        var hasSegments: Boolean = false,
    )

    private class TextSlot(
        val button: TextView,
        val parent: RelativeLayout,
        val translate: TextView,
        val selectAll: TextView?,
        val label: String,
        val icon: Drawable?,
        val marginStart: Int,
        var expanded: Boolean = false,
        var layoutListener: View.OnLayoutChangeListener? = null,
    )

    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "HyperKit-Station").apply { isDaemon = true }
    }
    private val imageSlots = WeakHashMap<View, ImageSlot>()
    private val imageEnabled = WeakHashMap<View, Boolean>()
    private val textStates = WeakHashMap<View, TextState>()
    private val textSlots = WeakHashMap<View, TextSlot>()

    private var overlay: View? = null
    private var dismissOverlay: Runnable? = null
    private var closed = false

    init {
        ui.onDispose { close() }
        ui.onChange { key ->
            if (key == null || key == Config.KEY_PORTAL_STATION) refreshVisibility()
        }
    }

    /** Reconciles every live card after the switch or the fault guard changes. */
    private fun refreshVisibility() {
        if (closed) return
        ui.safely {
            if (flags.on(Config.KEY_PORTAL_STATION)) {
                imageEnabled.keys.toList().forEach { card ->
                    if (flags.on(Config.KEY_PORTAL_STATION)) {
                        flags.run(Config.KEY_PORTAL_STATION) { syncImage(card) }
                    }
                }
                textStates.keys.toList().forEach { card ->
                    val state = textStates[card] ?: return@forEach
                    if (flags.on(Config.KEY_PORTAL_STATION)) {
                        flags.run(Config.KEY_PORTAL_STATION) { syncText(card, state) }
                    }
                }
            } else {
                imageSlots.keys.toList().forEach { restoreImage(it) }
                textSlots.keys.toList().forEach { restoreText(it) }
            }
        }
    }

    fun install() {
        ui.optionalHook(loader, PortalTargets.IMAGE_CARD, PortalTargets.REFRESH, 0) { chain ->
            val result = chain.proceed()
            stationFor(chain.thisObject as? View) { card -> onImageRefresh(card) }
            result
        }
        ui.optionalHook(loader, PortalTargets.IMAGE_CARD, PortalTargets.ENABLE_OPERATIONS, 1) { chain ->
            val result = chain.proceed()
            val enabled = chain.getArg(0) as? Boolean ?: true
            stationFor(chain.thisObject as? View) { card -> onImageEnableOperations(card, enabled) }
            result
        }
        ui.optionalHook(loader, PortalTargets.TEXT_CARD, PortalTargets.UPDATE_SEGMENTS, 2) { chain ->
            val result = chain.proceed()
            val hasSegments = (chain.getArg(0) as? List<*>)?.isNotEmpty() == true
            stationFor(chain.thisObject as? View) { card -> onTextSegments(card, hasSegments) }
            result
        }
        ui.optionalHook(loader, PortalTargets.TEXT_CARD, PortalTargets.ENABLE_OPERATIONS, 1) { chain ->
            val result = chain.proceed()
            val enabled = chain.getArg(0) as? Boolean ?: true
            stationFor(chain.thisObject as? View) { card -> onTextEnableOperations(card, enabled) }
            result
        }
    }

    private fun stationFor(card: View?, action: (View) -> Unit) {
        if (card == null || closed) return
        if (flags.on(Config.KEY_PORTAL_STATION)) flags.run(Config.KEY_PORTAL_STATION) { action(card) }
        else ui.safely { restoreDisabled(card) }
    }

    private fun restoreDisabled(card: View) {
        restoreImage(card)
        restoreText(card)
    }

    // Image card: reclaim the invisible stock shopping slot.

    private fun onImageEnableOperations(card: View, enabled: Boolean) {
        imageEnabled[card] = enabled
        stationFor(card) { syncImage(card) }
    }

    private fun onImageRefresh(card: View) {
        if (!imageEnabled.containsKey(card)) {
            val button = card.fieldValue("mShopping") as? TextView
            if (button != null) imageEnabled[card] = button.isEnabled
        }
        stationFor(card) { syncImage(card) }
    }

    private fun syncImage(card: View) {
        val button = card.fieldValue("mShopping") as? TextView ?: return
        if (imageSlots[card] == null) injectImage(card, button)
        val enabled = imageEnabled[card] ?: button.isEnabled
        button.visibility = View.VISIBLE
        button.isEnabled = enabled
        button.alpha = if (enabled) 1f else 0.4f
    }

    private fun injectImage(card: View, button: TextView) {
        val context = button.context
        val label = stationString(context, R.string.station_action, "Station")
        val description = stationString(context, R.string.station_action_description, label)
        val slot = ImageSlot(
            button = button,
            visibility = button.visibility,
            enabled = button.isEnabled,
            alpha = button.alpha,
            text = button.text,
            drawables = button.compoundDrawablesRelative,
            description = button.contentDescription,
        )
        button.text = label
        button.contentDescription = description
        val icon = stationIcon(context, button.currentTextColor)
        if (icon != null) {
            button.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
        }
        button.setOnClickListener {
            if (!closed && flags.on(Config.KEY_PORTAL_STATION)) {
                flags.run(Config.KEY_PORTAL_STATION) { saveImage(card) }
            }
        }
        button.visibility = View.VISIBLE
        imageSlots[card] = slot
    }

    private fun restoreImage(card: View) {
        val slot = imageSlots.remove(card) ?: return
        val button = slot.button
        button.setText(slot.text)
        button.contentDescription = slot.description
        button.setCompoundDrawablesRelative(
            slot.drawables.getOrNull(0),
            slot.drawables.getOrNull(1),
            slot.drawables.getOrNull(2),
            slot.drawables.getOrNull(3),
        )
        button.visibility = slot.visibility
        val state = imageEnabled[card]
        val enabled = state ?: slot.enabled
        button.isEnabled = enabled
        button.alpha = if (state == null) slot.alpha else if (enabled) 1f else 0.4f
        // Portable image cards implement View.OnClickListener themselves (stock sets it on mShopping).
        button.setOnClickListener(card as? View.OnClickListener)
    }

    private fun saveImage(card: View) {
        val portalContext = card.context
        val appContext = portalContext.applicationContext ?: portalContext
        val bitmap = stationBitmap() ?: run {
            showFailure(appContext)
            return
        }
        val copy = runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: run {
            showFailure(appContext)
            return
        }
        cancelPortal(portalContext, "newimage")
        val task = Runnable {
            var temp: File? = null
            try {
                temp = File.createTempFile("station-", ".jpg", appContext.cacheDir)
                val compressed = FileOutputStream(temp).use { output ->
                    copy.compress(Bitmap.CompressFormat.JPEG, 90, output)
                }
                if (!compressed) throw IllegalStateException("compress_failed")
                val descriptor = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
                val extras = Bundle().apply { putParcelable(StationContract.EXTRA_PFD, descriptor) }
                val ok = try {
                    callProvider(appContext, StationContract.METHOD_SAVE_IMAGE, extras)
                } finally {
                    try {
                        descriptor.close()
                    } catch (_: Throwable) {
                    }
                }
                main.post { if (!closed) reportSave(appContext, ok) }
            } catch (_: Throwable) {
                main.post { if (!closed) reportSave(appContext, false) }
            } finally {
                temp?.delete()
                copy.recycle()
            }
        }
        submit(task, appContext)
    }

    private fun stationBitmap(): Bitmap? = runCatching {
        val service = loader.loadClass(PortalTargets.CONTENT_SERVICE)
        (service.invokeStaticMethod("getBitmap") as? Bitmap)?.takeIf { !it.isRecycled }
    }.getOrNull()

    // Text card: insert a fifth action after Translate and keep the stock buttons intact.

    private fun onTextSegments(card: View, hasSegments: Boolean) {
        val state = textStates.getOrPut(card) { TextState() }
        state.hasSegments = hasSegments
        stationFor(card) { syncText(card, state) }
    }

    private fun onTextEnableOperations(card: View, enabled: Boolean) {
        val state = textStates.getOrPut(card) { TextState() }
        state.operationsEnabled = enabled
        stationFor(card) { syncText(card, state) }
    }

    private fun syncText(card: View, state: TextState) {
        if (!state.hasSegments) {
            val existing = textSlots[card]
            if (existing != null) {
                existing.button.visibility = View.GONE
                existing.button.isEnabled = false
                existing.button.alpha = 0.3f
            }
            return
        }
        val slot = textSlots[card] ?: injectText(card, state) ?: return
        slot.button.visibility = View.VISIBLE
        val enabled = state.operationsEnabled
        slot.button.isEnabled = enabled
        slot.button.alpha = if (enabled) 1f else 0.3f
        scheduleFit(card, slot)
    }

    private fun injectText(card: View, state: TextState): TextSlot? {
        val translate = card.fieldValue("mTranslate") as? TextView ?: return null
        val parent = translate.parent as? RelativeLayout ?: return null
        val context = parent.context
        val label = stationString(context, R.string.station_action, "Station")
        val description = stationString(context, R.string.station_action_description, label)
        val spacing = stockActionSpacing(card)
        val button = TextView(context).apply {
            id = View.generateViewId()
            setTextSize(TypedValue.COMPLEX_UNIT_PX, translate.textSize)
            typeface = translate.typeface ?: Typeface.DEFAULT
            setTextColor(translate.textColors)
            gravity = translate.gravity
            includeFontPadding = translate.includeFontPadding
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            compoundDrawablePadding = translate.compoundDrawablePadding
            minimumWidth = translate.minimumWidth
            minimumHeight = translate.minimumHeight
            setPadding(translate.paddingLeft, translate.paddingTop, translate.paddingRight, translate.paddingBottom)
            contentDescription = description
            isClickable = true
            isFocusable = true
            text = ""
        }
        val icon = stationIcon(context, translate.currentTextColor)
        if (icon != null) {
            button.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
        }
        val params = RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            addRule(RelativeLayout.END_OF, translate.id)
            addRule(RelativeLayout.CENTER_VERTICAL)
            marginStart = spacing
        }
        val index = (parent.indexOfChild(translate) + 1).coerceIn(0, parent.childCount)
        parent.addView(button, index, params)
        val slot = TextSlot(
            button = button,
            parent = parent,
            translate = translate,
            selectAll = card.fieldValue("mSelectAll") as? TextView,
            label = label,
            icon = icon,
            marginStart = spacing,
        )
        val listener = View.OnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (left != oldLeft || top != oldTop || right != oldRight || bottom != oldBottom) {
                scheduleFit(card, slot)
            }
        }
        slot.layoutListener = listener
        parent.addOnLayoutChangeListener(listener)
        button.addOnLayoutChangeListener(listener)
        slot.selectAll?.addOnLayoutChangeListener(listener)
        button.setOnClickListener {
            if (!closed && flags.on(Config.KEY_PORTAL_STATION)) {
                flags.run(Config.KEY_PORTAL_STATION) { saveText(card) }
            }
        }
        button.visibility = View.VISIBLE
        button.isEnabled = state.operationsEnabled
        button.alpha = if (state.operationsEnabled) 1f else 0.3f
        textSlots[card] = slot
        scheduleFit(card, slot)
        return slot
    }

    private fun scheduleFit(card: View, slot: TextSlot) {
        slot.button.post { updateTextFit(card) }
    }

    private fun updateTextFit(card: View) {
        if (closed || !flags.on(Config.KEY_PORTAL_STATION)) return
        val slot = textSlots[card] ?: return
        val button = slot.button
        if (button.parent == null) return
        val parent = slot.parent
        val parentWidth = parent.width
        val rightLimit = slot.selectAll?.left?.takeIf { it > 0 } ?: (parentWidth - parent.paddingRight)
        val textWidth = ceil(button.paint.measureText(slot.label)).toInt()
        val iconWidth = slot.icon?.let { it.intrinsicWidth + button.compoundDrawablePadding } ?: 0
        val desired = button.paddingLeft + iconWidth + textWidth + button.paddingRight
        val baseLeft = slot.translate.right + slot.marginStart
        val fits = parentWidth > 0 && rightLimit > 0 &&
            (slot.icon == null || baseLeft + desired <= rightLimit)
        if (fits == slot.expanded) return
        slot.expanded = fits
        button.text = if (fits) slot.label else ""
    }

    private fun restoreText(card: View) {
        val slot = textSlots.remove(card) ?: return
        slot.layoutListener?.let {
            slot.parent.removeOnLayoutChangeListener(it)
            slot.button.removeOnLayoutChangeListener(it)
            slot.selectAll?.removeOnLayoutChangeListener(it)
        }
        (slot.button.parent as? ViewGroup)?.removeView(slot.button)
    }

    private fun saveText(card: View) {
        val adapter = card.fieldValue("mSegmentAdapter") ?: return
        val selectedCount = (adapter.callMethodIfPresent("getSelectedCount") as? Int) ?: 0
        var text = if (selectedCount > 0) {
            (adapter.callMethodIfPresent("getSelectedWords") as? String).orEmpty()
        } else {
            ""
        }
        if (text.isBlank()) text = allSegmentText(adapter)
        if (text.isBlank()) return
        val portalContext = card.context
        val appContext = portalContext.applicationContext ?: portalContext
        cancelPortal(portalContext, "nerwords")
        val payload = text
        val task = Runnable {
            var ok = false
            try {
                val extras = Bundle().apply { putString(StationContract.EXTRA_TEXT, payload) }
                ok = callProvider(appContext, StationContract.METHOD_SAVE_TEXT, extras)
            } catch (_: Throwable) {
                ok = false
            }
            main.post { if (!closed) reportSave(appContext, ok) }
        }
        submit(task, appContext)
    }

    private fun allSegmentText(adapter: Any): String = adapterAllText(adapter)

    // Shared capture helpers.

    private fun submit(task: Runnable, context: Context) {
        try {
            executor.execute(task)
        } catch (_: Throwable) {
            main.post { if (!closed) reportSave(context, false) }
        }
    }

    private fun callProvider(context: Context, method: String, extras: Bundle): Boolean {
        val result = context.contentResolver.call(StationContract.stationUri(), method, null, extras)
        return result?.getBoolean(StationContract.RESULT_OK, false) == true
    }

    private fun cancelPortal(context: Context, moduleType: String) {
        try {
            val eventClass = loader.loadClass(PortalTargets.SERVICE_CANCEL_EVENT)
            val constructor = eventClass.getConstructor(
                Boolean::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java,
                String::class.java,
            )
            val event = constructor.newInstance(true, context.hashCode(), "station", moduleType)
            val busClass = loader.loadClass(PortalTargets.EVENT_BUS)
            val bus = busClass.getMethod("getDefault").invoke(null)
            busClass.getMethod("post", Any::class.java).invoke(bus, event)
        } catch (_: Throwable) {
        }
    }

    private fun stockActionSpacing(card: View): Int {
        val search = card.fieldValue("mSearch") as? TextView
        val params = search?.layoutParams as? RelativeLayout.LayoutParams
        val spacing = params?.marginEnd ?: 0
        if (spacing > 0) return spacing
        return (18 * card.resources.displayMetrics.density).roundToInt()
    }

    private fun stationString(context: Context, id: Int, fallback: String): String {
        val resources = ModuleResources.get(context)
        if (resources != null) {
            runCatching { resources.getString(id) }.getOrNull()?.let { return it }
        }
        if (!context.resources.configuration.locales[0].language.equals("zh", ignoreCase = true)) return fallback
        return when (id) {
            R.string.station_action -> "中转站"
            R.string.station_action_description -> "存入中转站"
            R.string.station_saved_feedback -> "已存入中转站 · 查看"
            R.string.station_save_failed -> "未能存入中转站"
            else -> fallback
        }
    }

    private fun stationIcon(context: Context, tint: Int): Drawable? {
        val resources = ModuleResources.get(context) ?: return null
        return runCatching {
            resources.getDrawable(R.drawable.ic_station_action, null)?.mutate()?.apply { setTint(tint) }
        }.getOrNull()
    }

    // Feedback pill and failure toast.

    private fun reportSave(context: Context, ok: Boolean) {
        if (ok) showSaved(context) else showFailure(context)
    }

    private fun showFailure(context: Context) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { if (!closed) showFailure(context) }
            return
        }
        val message = stationString(context, R.string.station_save_failed, "Could not save to Station")
        try {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {
        }
    }

    private fun showSaved(context: Context) {
        if (closed) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { if (!closed) showSaved(context) }
            return
        }
        removeOverlay()
        val app = context.applicationContext ?: context
        val label = stationString(app, R.string.station_saved_feedback, "Saved to Station · View")
        val density = app.resources.displayMetrics.density
        val view = TextView(app).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(density, 18), dp(density, 10), dp(density, 18), dp(density, 10))
            background = GradientDrawable().apply {
                setColor(0xE6212121.toInt())
                cornerRadius = dp(density, 24).toFloat()
            }
            elevation = dp(density, 8).toFloat()
            isClickable = true
            isFocusable = true
            contentDescription = label
            setOnClickListener {
                removeOverlay()
                try {
                    app.startActivity(StationContract.openStationIntent())
                } catch (_: Throwable) {
                }
            }
        }
        val added = addOverlay(app, view, density)
        if (!added) {
            try {
                Toast.makeText(app, label, Toast.LENGTH_SHORT).show()
            } catch (_: Throwable) {
            }
            return
        }
        overlay = view
        val dismiss = Runnable { removeOverlay() }
        dismissOverlay = dismiss
        main.postDelayed(dismiss, 4_000L)
    }

    @Suppress("DEPRECATION")
    private fun addOverlay(context: Context, view: View, density: Float): Boolean {
        val manager = context.getSystemService(WindowManager::class.java) ?: return false
        val y = dp(density, 84)
        val types = intArrayOf(
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.TYPE_PHONE,
        )
        for (type in types) {
            val params = WindowManager.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                this.y = y
            }
            if (runCatching { manager.addView(view, params) }.isSuccess) return true
        }
        return false
    }

    private fun removeOverlay() {
        dismissOverlay?.let { main.removeCallbacks(it) }
        dismissOverlay = null
        val view = overlay ?: return
        overlay = null
        try {
            view.context.getSystemService(WindowManager::class.java)?.removeView(view)
        } catch (_: Throwable) {
        }
    }

    private fun dp(density: Float, value: Int): Int = (value * density).roundToInt()

    fun close() {
        if (closed) return
        closed = true
        main.removeCallbacksAndMessages(null)
        removeOverlay()
        imageSlots.keys.toList().forEach { card -> ui.safely { restoreImage(card) } }
        textSlots.keys.toList().forEach { card -> ui.safely { restoreText(card) } }
        imageSlots.clear()
        imageEnabled.clear()
        textSlots.clear()
        textStates.clear()
        executor.shutdown()
    }
}
