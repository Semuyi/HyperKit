package io.github.semuyi.hyperkit.hook.systemui

import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.view.Display
import android.view.View
import io.github.semuyi.hyperkit.config.SystemOption.CLICK_WINDOW
import io.github.semuyi.hyperkit.config.SystemOption.HIDE_CLEAR
import io.github.semuyi.hyperkit.config.SystemOption.SLIDE_WINDOW
import io.github.semuyi.hyperkit.hook.freeformOptions
import io.github.libxposed.api.XposedInterface.Chain
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap

/** Leave keyguard dismissal, profile checks, click accounting and the actual send to SystemUI. */
internal class NotificationHooks(private val ui: UiRuntime) {
    private data class Click(val intent: PendingIntent, val options: Bundle, val time: Long)
    private val clicks = Collections.synchronizedMap(WeakHashMap<Any, Click>())
    private var dismiss: WeakReference<Any>? = null

    fun install() {
        ui.safely { installClicks() }
        ui.hook("$NOTIF.policy.AppMiniWindowManagerImpl", "canNotificationSlide", 2, ::slide)
        ui.hook("$UI.shade.NotificationDismissViewController", "updateAppearance\$1", 0) { chain ->
            chain.thisObject?.let {
                dismiss = WeakReference(it)
                if (ui.on(HIDE_CLEAR)) ui.safely(HIDE_CLEAR) { it.write("show", false) }
            }
            chain.proceed()
        }
        ui.watch(HIDE_CLEAR) { dismiss?.get()?.call("updateShow") }
        ui.onDispose { dismiss?.get()?.call("updateShow") }
    }

    private fun installClicks() {
        val starter = "$SB.phone.StatusBarNotificationActivityStarter"
        val click = ui.method("$NOTIF.collection.NotificationEntryAdapter", "onEntryClicked", 1)
        val start = ui.method(starter, "startNotificationIntentPublic", 7)
        val send = ui.method("${starter}InjectorImpl\$startNotificationIntentInjected\$1", "run", 0)
        ui.hook(click) { chain ->
            if (ui.on(CLICK_WINDOW)) ui.safely(CLICK_WINDOW) { prepare(chain) }
            chain.proceed()
        }
        ui.hook(start) { chain ->
            val match = find(chain.getArg(2), chain.getArg(0))
            if (match == null) chain.proceed()
            else {
                // Use HyperOS's injected launch path instead of its full-screen animation.
                val args = chain.args.toTypedArray()
                args[6] = false
                chain.proceed(args)
            }
        }
        ui.hook(send) { chain ->
            val task = chain.thisObject
            if (task != null && clicks.isNotEmpty()) ui.safely(CLICK_WINDOW) {
                val entry = task.read("\$entry")
                val match = find(entry, task.read("\$intent")) ?: return@safely
                clicks.remove(entry)
                // Keep the original extras, attribution and PendingIntent background-start policy.
                (task.read("\$bundle") as Bundle).putAll(match.options)
            }
            chain.proceed()
        }
        ui.watch(CLICK_WINDOW) { clicks.clear() }
        ui.onDispose { clicks.clear() }
    }

    private fun find(entry: Any?, intent: Any?): Click? {
        if (entry == null || !ui.on(CLICK_WINDOW)) return null
        val click = clicks[entry] ?: return null
        return click.takeIf { it.intent == intent && SystemClock.elapsedRealtime() - it.time < 4000L }
    }

    private fun prepare(chain: Chain) {
        val adapter = chain.thisObject ?: return
        val entry = adapter.read("entry") ?: return
        clicks.remove(entry)
        val row = chain.getArg(0) as? View ?: return
        val context = row.context
        if (row.display?.displayId != Display.DEFAULT_DISPLAY ||
            context.getSystemService(KeyguardManager::class.java).isKeyguardLocked
        ) return
        val window = adapter.read("notificationActivityStarter")?.read("mNotificationShadeWindowController")
        if (window?.read("mCurrentState")?.read("shadeOrQsExpanded") != true) return
        val sbn = entry.read("mSbn") as? StatusBarNotification ?: return
        val intent = sbn.notification.contentIntent ?: return
        if (!intent.isActivity || entry.call("isBubble") == true || !hasForegroundApp(context)) return
        val target = intent.creatorPackage ?: return
        val options = freeformOptions(ui.loader, context, target).toBundle()
        clicks[entry] = Click(intent, options, SystemClock.elapsedRealtime())
    }

    @Suppress("DEPRECATION")
    private fun hasForegroundApp(context: Context): Boolean {
        val task = context.getSystemService(ActivityManager::class.java).getRunningTasks(1).firstOrNull()
            ?: return false
        val top = task.topActivity ?: return false
        // ACTIVITY_TYPE_STANDARD excludes home, recents, assistant and dreams, including third-party launchers.
        return task.call("getActivityType") == 1 && top.packageName != UI && top.packageName != "com.miui.home"
    }

    private fun slide(chain: Chain): Any? {
        if (!ui.on(SLIDE_WINDOW)) return chain.proceed()
        val pkg = chain.getArg(0) as? String ?: return chain.proceed()
        val intent = chain.getArg(1) as? PendingIntent ?: return chain.proceed()
        if (!intent.isActivity) return chain.proceed()
        val manager = chain.thisObject?.read("notificationSettingsManager") ?: return chain.proceed()
        val field = if (manager.read("mDisableCloudData") == true) "mAllowNotificationSlideLocal" else "mAllowNotificationSlide"
        // Only extend this lookup. Stock split-screen, desktop-mode and pinned-window checks still run.
        synchronized(manager) {
            val original = manager.read(field) as? List<*> ?: return chain.proceed()
            if (pkg in original) return chain.proceed()
            val extended = original + pkg
            manager.write(field, extended)
            try {
                return chain.proceed()
            } finally {
                if (manager.read(field) === extended) manager.write(field, original)
            }
        }
    }
}
