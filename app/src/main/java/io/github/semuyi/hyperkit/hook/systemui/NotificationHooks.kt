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
        installClicks()
        val slides = listOf("$NOTIF.policy.AppMiniWindowManagerImpl", "$NOTIF.policy.AppMiniWindowManager")
        var installedSlide = 0
        for (type in slides) {
            if (ui.hookIfPresent(type, "canNotificationSlide", 2, ::slide)) installedSlide++
        }
        if (installedSlide == 0) ui.missing("notification slide", *slides.toTypedArray())
        val clear = ui.hookIfPresent(
            "$UI.shade.NotificationDismissViewController",
            "updateAppearance\$1",
            0,
        ) { chain ->
            val instance = chain.thisObject
            if (instance == null) return@hookIfPresent chain.proceed()
            dismiss = WeakReference(instance)
            if (!ui.on(HIDE_CLEAR)) return@hookIfPresent chain.proceed()
            var original: Any? = null
            val hidden = ui.guard.run(HIDE_CLEAR.key) {
                original = instance.read("show")
                instance.write("show", false)
            }
            if (!hidden) return@hookIfPresent chain.proceed()
            try {
                chain.proceed()
            } finally {
                // Keep the stock field intact so disabling the feature restores the button.
                ui.safely { instance.write("show", original) }
            }
        }
        if (!clear) ui.missing(
            "clear-all button",
            "$UI.shade.NotificationDismissViewController#updateAppearance\$1/0",
        )
        ui.watch(HIDE_CLEAR) { restoreDismiss() }
        ui.onDispose { restoreDismiss() }
    }

    private fun installClicks() {
        val starter = "$SB.phone.StatusBarNotificationActivityStarter"
        val modernClick = ui.methodOrNull("$NOTIF.collection.NotificationEntryAdapter", "onEntryClicked", 1)
        if (modernClick != null) {
            installModernClicks(modernClick, starter)
        } else {
            installLegacyClicks(starter)
        }
        ui.watch(CLICK_WINDOW) { clicks.clear() }
        ui.onDispose { clicks.clear() }
    }

    /** HyperOS 4: the entry adapter prepares clicks and an injected task carries the options bundle. */
    private fun installModernClicks(click: java.lang.reflect.Method, starter: String) {
        val start = ui.methodOrNull(starter, "startNotificationIntentPublic", 7)
        val send = ui.methodOrNull("${starter}InjectorImpl\$startNotificationIntentInjected\$1", "run", 0)
        ui.hook(click) { chain ->
            if (ui.on(CLICK_WINDOW)) ui.safely(CLICK_WINDOW) {
                val adapter = chain.thisObject ?: return@safely
                val entry = adapter.read("entry") ?: return@safely
                clicks.remove(entry)
                val row = chain.getArg(0) as? View ?: return@safely
                val window = adapter.read("notificationActivityStarter")
                    ?.read("mNotificationShadeWindowController")
                prepare(entry, row, window)
            }
            chain.proceed()
        }
        if (start == null || send == null) {
            ui.missing(
                "notification click send",
                "$starter#startNotificationIntentPublic/7",
                "${starter}InjectorImpl\$startNotificationIntentInjected\$1#run/0",
            )
            return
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
    }

    /** HyperOS 3: clicks go directly through the activity starter and PendingIntentSender. */
    private fun installLegacyClicks(starter: String) {
        val click = ui.methodOrNull(starter, "onNotificationClicked", 2)
        val start = ui.methodOrNull(starter, "startNotificationIntent", 7)
        val sendSync = ui.methodOrNull("$SB.phone.PendingIntentSender", "invokeSendSync", 4)
        val sendAsync = ui.methodOrNull("$SB.phone.PendingIntentSender", "invokeWithMethodHandle", 4)
        if (click == null) {
            ui.missing(
                "notification click",
                "$NOTIF.collection.NotificationEntryAdapter#onEntryClicked/1",
                "$starter#onNotificationClicked/2",
            )
            return
        }
        ui.hook(click) { chain ->
            if (ui.on(CLICK_WINDOW)) ui.safely(CLICK_WINDOW) {
                val instance = chain.thisObject ?: return@safely
                val entry = chain.getArg(0) ?: return@safely
                clicks.remove(entry)
                val row = chain.getArg(1) as? View ?: return@safely
                val window = instance.read("mNotificationShadeWindowController")
                prepare(entry, row, window)
            }
            chain.proceed()
        }
        if (start == null || (sendSync == null && sendAsync == null)) {
            ui.missing(
                "notification click send",
                "$starter#startNotificationIntent/7",
                "$SB.phone.PendingIntentSender#invokeSendSync/4",
                "$SB.phone.PendingIntentSender#invokeWithMethodHandle/4",
            )
            return
        }
        ui.hook(start) { chain ->
            val match = find(chain.getArg(2), chain.getArg(0))
            if (match == null) chain.proceed()
            else {
                val args = chain.args.toTypedArray()
                if (args.size > 4) args[4] = false
                chain.proceed(args)
            }
        }
        if (sendSync != null) ui.hook(sendSync) { chain ->
            if (clicks.isNotEmpty()) ui.safely(CLICK_WINDOW) {
                val entry = chain.getArg(3)
                val match = find(entry, chain.getArg(0)) ?: return@safely
                clicks.remove(entry)
                (chain.getArg(2) as? Bundle)?.putAll(match.options)
            }
            chain.proceed()
        }
        if (sendAsync != null) ui.hook(sendAsync) { chain ->
            if (clicks.isNotEmpty()) ui.safely(CLICK_WINDOW) {
                val pending = chain.getArg(0) as? PendingIntent ?: return@safely
                val match = take(pending) ?: return@safely
                (chain.getArg(2) as? Bundle)?.putAll(match.options)
            }
            chain.proceed()
        }
    }

    private fun prepare(entry: Any, row: View, window: Any?) {
        val context = row.context
        if (row.display?.displayId != Display.DEFAULT_DISPLAY ||
            context.getSystemService(KeyguardManager::class.java).isKeyguardLocked
        ) return
        if (window?.read("mCurrentState")?.read("shadeOrQsExpanded") != true) return
        val sbn = entry.read("mSbn") as? StatusBarNotification ?: return
        val intent = sbn.notification.contentIntent ?: return
        if (!intent.isActivity || entry.call("isBubble") == true || !hasForegroundApp(context)) return
        val target = intent.creatorPackage ?: return
        val options = freeformOptions(ui.loader, context, target).toBundle()
        clicks[entry] = Click(intent, options, SystemClock.elapsedRealtime())
    }

    private fun find(entry: Any?, intent: Any?): Click? {
        if (entry == null || !ui.on(CLICK_WINDOW)) return null
        val click = clicks[entry] ?: return null
        return click.takeIf { it.intent == intent && SystemClock.elapsedRealtime() - it.time < 4000L }
    }

    private fun take(intent: PendingIntent): Click? {
        val now = SystemClock.elapsedRealtime()
        synchronized(clicks) {
            var key: Any? = null
            var found: Click? = null
            for ((entry, click) in clicks) {
                if (click.intent == intent && now - click.time < 4000L &&
                    (found == null || click.time > found.time)
                ) {
                    key = entry
                    found = click
                }
            }
            if (key != null) clicks.remove(key)
            return found
        }
    }

    private fun restoreDismiss() {
        val instance = dismiss?.get() ?: return
        ui.safely { ui.invokeAny(instance, "updateShow", "updateAppearance\$1") }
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
        val manager = chain.thisObject?.let { instance ->
            runCatching { instance.read("notificationSettingsManager") }.getOrNull()
                ?: runCatching { instance.read("mNotificationSettingsManager") }.getOrNull()
        } ?: return chain.proceed()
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
