package io.github.semuyi.hyperkit.hook.systemui

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.StatusBarNotification
import android.text.TextPaint
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.ScaleAnimation
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.semuyi.hyperkit.config.SystemOption.*
import io.github.libxposed.api.XposedInterface.Chain
import org.json.JSONObject
import kotlin.math.roundToInt

/** Additional presentation of existing notifications. Leave ranking, removal and focus permissions to SystemUI. */
internal class IslandHooks(private val ui: UiRuntime, private val bar: PhoneBar, private val plugin: PluginHooks) {
    private val dataType by lazy { ui.loader.loadClass("$ISLAND.DynamicIslandData") }
    private val getContent by lazy { ui.loader.loadClass("$NOTIF.DynamicIslandPluginController")
        .declaredMethods.single { it.parameterCount == 0 && it.returnType.name == "$ISLAND.DynamicIslandContent" } }
    private val add by lazy { ui.method("$ISLAND.DynamicIslandContent", "addDynamicIslandView", 2) }
    private val update by lazy { ui.method("$ISLAND.DynamicIslandContent", "updateDynamicIslandView", 2) }
    private val remove by lazy { ui.method("$ISLAND.DynamicIslandContent", "removeDynamicIslandView", 1) }
    private val shown = mutableMapOf<String, Card>()
    private var coordinator: Any? = null
    private var registered = false
    private val enabled get() = ui.on(ISLAND_PROGRESS) || ui.on(ISLAND_APPS)
    private val refresh = Runnable { ui.safely { refreshActive() } }

    fun install() {
        val listener = LISTENERS.firstOrNull { ui.methodOrNull(it, "onEntryAdded", 1) != null }
        if (listener == null) {
            ui.missing("island notifications", *LISTENERS.map { "$it#onEntryAdded/1" }.toTypedArray())
        } else {
            ui.after(listener, "onEntryAdded", 1, ::onEntry)
            ui.afterIfPresent(listener, "onEntryUpdated", 2, ::onEntry)
            ui.afterIfPresent(listener, "onEntryRemoved", 2) { chain ->
                if (shown.isNotEmpty()) {
                    val entry = chain.getArg(0) ?: return@afterIfPresent
                    val key = runCatching { entry.read("key") as? String }.getOrNull()
                        ?: runCatching { entry.read("mKey") as? String }.getOrNull() ?: return@afterIfPresent
                    dismiss(key)
                }
            }
        }
        // Focus templates are inflated asynchronously. Refresh from the current collection
        // after the ROM accepts a template, even when inflation outlasts the fallback delay.
        val inflation = "$NOTIF.focus.FocusCoordinator\$\$ExternalSyntheticLambda1"
        if (!ui.afterIfPresent(inflation, "onFocusInflationFinished", 1) {
                if (ui.on(ISLAND_APPS)) {
                    ui.main.removeCallbacks(refresh)
                    ui.main.post(refresh)
                }
            }
        ) ui.missing("focus inflation refresh", "$inflation#onFocusInflationFinished/1")
        plugin.hook("miui.systemui.dynamicisland.window.content.DynamicIslandContentView", "onIslandClick", 0) { chain ->
            if (ui.on(ISLAND_FEEDBACK)) ui.safely(ISLAND_FEEDBACK) {
                val view = chain.thisObject as View
                val state = view.call("getState")?.javaClass?.simpleName
                if (state == "BigIsland" || state == "SmallIsland" || state == "ShowOnceBigIsland") {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    // Use a transient animation matrix so the OS retains ownership of the expansion transform.
                    if (view.animation == null) {
                        view.startAnimation(ScaleAnimation(1f, .94f, 1f, .94f,
                            ScaleAnimation.RELATIVE_TO_SELF, .5f, ScaleAnimation.RELATIVE_TO_SELF, .5f).apply {
                            duration = 88L
                            repeatMode = ScaleAnimation.REVERSE
                            repeatCount = 1
                        })
                    }
                }
            }
            chain.proceed()
        }
        bar.observe { view ->
            if (!registered) {
                registered = true
                ui.receive(view.context.applicationContext, Intent.ACTION_SCREEN_OFF, Intent.ACTION_USER_PRESENT) {
                    if (it.action == Intent.ACTION_SCREEN_OFF) clear() else if (enabled) refreshActive()
                }
            }
        }
        ui.watch(ISLAND_PROGRESS, ISLAND_APPS) {
            clear()
            if (enabled) refreshActive()
        }
        ui.onDispose { clear() }
    }

    private fun onEntry(chain: Chain) {
        coordinator = chain.thisObject?.read("this\$0")
        if (!enabled) return
        val entry = chain.getArg(0) ?: return
        val sbn = entry.read("mSbn") as? StatusBarNotification ?: return
        // Fallback for versions that route the completion callback through another class.
        if (ui.on(ISLAND_APPS) && (sbn.read("mIsFocusNotification") == true ||
                sbn.notification.extras.containsKey("miui.focus.param"))) {
            ui.main.removeCallbacks(refresh)
            ui.main.postDelayed(refresh, 350L)
        } else render(entry, sbn)
    }

    private fun refreshActive() {
        if (!enabled) return
        val entries = coordinator?.read("mPipeline")?.call("getAllNotifs") as? Collection<*> ?: return
        entries.filterNotNull().forEach { entry ->
            val sbn = entry.read("mSbn") as? StatusBarNotification ?: return@forEach
            ui.safely { render(entry, sbn) }
        }
    }

    private fun render(entry: Any, sbn: StatusBarNotification) {
        val key = sbn.key
        val notification = sbn.notification
        val extras = notification.extras
        val percent = if (ui.on(ISLAND_PROGRESS)) progressPercent(
            extras.getInt(Notification.EXTRA_PROGRESS, -1), extras.getInt(Notification.EXTRA_PROGRESS_MAX),
            extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)
        ) else null
        if (percent == null && !ui.on(ISLAND_APPS)) return dismiss(key)
        val context = bar.view?.context?.applicationContext ?: return
        val ranking = entry.read("mRanking") as? Ranking
        if (sbn.user != Process.myUserHandle() || sbn.uid < Process.FIRST_APPLICATION_UID ||
            !extras.getString("miui.ticker.data").isNullOrBlank() || extras.getBoolean("miui.focus.isPromoted") ||
            extras.getBoolean("filterWhenNoPermission") ||
            notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 || notification.visibility == Notification.VISIBILITY_SECRET ||
            ranking?.matchesInterruptionFilter() == false || ranking?.importance == NotificationManager.IMPORTANCE_NONE ||
            context.getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
            !context.getSystemService(PowerManager::class.java).isInteractive
        ) return dismiss(key)
        val userPrefs = context.getSharedPreferences("app_notification", Context.MODE_PRIVATE)
        val focusKey = sbn.packageName + "_focus"
        val allowed = try { userPrefs.getInt(focusKey, -1) != 0 }
            catch (_: ClassCastException) { userPrefs.getBoolean(focusKey, true) }
        if (!allowed) return dismiss(key)

        val template = extras.getString("miui.focus.param")
        val hasFocusView = sbn.read("mIsFocusNotification") == true && sbn.read("focusContent") != null
        if (!islandContentAllowed(template, hasFocusView, sbn.isOngoing, percent != null)) return dismiss(key)

        val controller = coordinator?.read("mNotificationDynamicIslandPluginController") ?: return
        val content = getContent.invoke(controller) ?: return
        val old = shown[key]
        if (old != null && old.content === content && old.percent == percent && old.intent == notification.contentIntent) return
        if (old != null && old.content !== content) dismiss(key)
        val app = context.packageManager.getApplicationInfo(sbn.packageName, 0)
        val label = app.loadLabel(context.packageManager).toString().lineSequence().first().trim()
        val icon = if (app.icon != 0) Icon.createWithResource(app.packageName, app.icon)
            else notification.smallIcon ?: Icon.createWithResource("android", android.R.drawable.sym_def_app_icon)
        val text = if (percent == null) {
            // Measure glyphs instead of consuming one full character slot for every space or Latin letter.
            val paint = TextPaint().apply { textSize = 32f }
            TextUtils.ellipsize(label, paint, 6f * paint.textSize, TextUtils.TruncateAt.END).toString()
        } else "$percent%"
        val identifier = shown[key]?.identifier ?: "HyperKit.${sbn.uid}.${sbn.id}.${key.hashCode()}"
        val data = dataType.getConstructor().newInstance()
        data.write("key", identifier)
        data.write("tickerData", ticker(text))
        data.write("extras", Bundle().apply {
            putString("miui.pkg.name", sbn.packageName)
            putString("miui.source.pkg", sbn.packageName)
            putInt("miui.user.id", sbn.user.call("getIdentifier") as Int)
            putParcelable("miui.sbn", sbn)
            putBundle("miui.focus.pics", Bundle().apply { putParcelable(ICON, icon) })
        })
        data.write("view", expanded(context, label, icon, percent))
        data.write("fakeView", expanded(context, label, icon, percent))
        (if (shown.containsKey(key)) update else add).invoke(content, data, false)
        shown[key] = Card(identifier, content, percent, notification.contentIntent)
    }

    private fun ticker(text: String): String {
        val pic = JSONObject().put("type", 3).put("pic", ICON)
        val left = JSONObject().put("type", 1).put("picInfo", pic).put("textInfo", JSONObject().put("title", ""))
        val right = JSONObject().put("type", 2).put("textInfo", JSONObject().put("title", text))
        return JSONObject().put("islandProperty", 2).put("islandPriority", 1)
            .put("bigIslandArea", JSONObject().put("imageTextInfoLeft", left).put("imageTextInfoRight", right))
            .put("smallIslandArea", JSONObject().put("picInfo", pic)).toString()
    }

    private fun expanded(context: Context, label: String, icon: Icon, percent: Int?): View {
        fun dp(value: Int) = (value * context.resources.displayMetrics.density).roundToInt()
        return LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
            addView(ImageView(context).apply { setImageIcon(icon) }, dp(36), dp(36))
            addView(TextView(context).apply {
                setPaddingRelative(dp(12), 0, dp(8), 0)
                text = label
                textSize = 16f
                setTextColor(Color.WHITE)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, -2, 1f))
            if (percent != null) addView(TextView(context).apply {
                text = "$percent%"
                textSize = 18f
                setTextColor(Color.WHITE)
            })
        }
    }

    private fun dismiss(key: String) {
        val card = shown.remove(key) ?: return
        ui.safely { remove.invoke(card.content, card.identifier) }
    }

    private fun clear() {
        ui.main.removeCallbacks(refresh)
        shown.keys.toList().forEach(::dismiss)
    }

    private class Card(val identifier: String, val content: Any, val percent: Int?, val intent: android.app.PendingIntent?)
    private companion object {
        val LISTENERS = listOf(
            "$NOTIF.focus.FocusCoordinator\$4",
            "$NOTIF.focus.FocusCoordinator\$3",
        )
        const val ISLAND = "$UI.plugins.miui.dynamicisland"
        const val ICON = "miui.focus.pic_hyperkit"
    }
}

/** Completed and indeterminate notifications should not occupy the island. */
internal fun progressPercent(progress: Int, maximum: Int, indeterminate: Boolean): Int? =
    if (indeterminate || progress < 0 || progress >= maximum) null else (progress * 100L / maximum).toInt()

/** Some OS4 builds retain a standard V2 template without inflating a separate focus view.
 * Only ongoing, explicitly typed cards qualify. Never copy the notification's text to the island. */
internal fun islandContentAllowed(template: String?, focusView: Boolean, ongoing: Boolean, progress: Boolean): Boolean {
    if (template.isNullOrBlank()) return progress || focusView
    if (template.length > 65_536) return false
    val root = runCatching { JSONObject(template) }.getOrNull() ?: return false
    val param = root.optJSONObject("param_v2")
    if (root.has("param_island") || param?.has("param_island") == true ||
        root.optBoolean("cancel") || param?.optBoolean("cancel") == true
    ) return false
    if (progress || focusView) return true
    if (!ongoing || param == null || !param.optBoolean("isShowNotification", true)) return false
    val info = param.optJSONObject("baseInfo") ?: return false
    return info.optInt("type") in 1..2 && (info.opt("title") as? String)?.isNotBlank() == true
}
