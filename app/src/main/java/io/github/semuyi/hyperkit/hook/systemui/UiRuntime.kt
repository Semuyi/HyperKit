package io.github.semuyi.hyperkit.hook.systemui

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import io.github.semuyi.hyperkit.config.ElementLayout
import io.github.semuyi.hyperkit.config.LayoutTarget
import io.github.semuyi.hyperkit.config.SystemOption
import io.github.semuyi.hyperkit.config.get
import io.github.semuyi.hyperkit.hook.FeatureGuard
import io.github.semuyi.hyperkit.hook.HookSpec
import io.github.libxposed.api.XposedInterface.Chain
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.EnumMap
import java.util.concurrent.ConcurrentHashMap

internal const val UI = "com.android.systemui"
internal const val SB = "$UI.statusbar"
internal const val NOTIF = "$SB.notification"

/** One instance per module generation. Only SystemUI objects survive a hot reload. */
internal class UiRuntime(
    val loader: ClassLoader,
    val prefs: SharedPreferences,
    private val report: (Throwable) -> Unit,
) {
    val hooks = mutableListOf<HookSpec>()
    val main = Handler(Looper.getMainLooper())
    private val changes = mutableListOf<(String?) -> Unit>()
    private val layouts = EnumMap<LayoutTarget, ElementLayout>(LayoutTarget::class.java)
    private val cleanup = Disposables()
    private val failures = ConcurrentHashMap.newKeySet<String>()
    val guard = FeatureGuard(prefs, ::logOnce) { key -> main.post { refresh(key) } }
    @Volatile var detached = false
        private set

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        main.post { if (!detached) safely { refresh(guard.changed(key)) } }
    }

    operator fun get(option: SystemOption) = if (detached || guard.paused(option.key)) 0 else prefs[option]
    fun on(option: SystemOption) = this[option] != 0

    /** All layout callbacks run on the main thread. Never parse a preference during drawing. */
    operator fun get(target: LayoutTarget) = if (detached) target.defaults else layouts[target] ?: target.defaults

    private fun logOnce(error: Throwable) {
        val cause = error.cause ?: error
        // A broken ROM-specific binding must not flood logcat on every frame.
        if (failures.add("${cause.javaClass.name}:${cause.stackTrace.firstOrNull()}")) {
            try {
                report(error)
            } catch (_: Throwable) {
                // The module can be unloaded before the last frame callback.
            }
        }
    }

    fun safely(option: SystemOption, action: () -> Unit) {
        if (!detached) guard.run(option.key, action = action)
    }

    fun safely(action: () -> Unit) {
        try {
            action()
        } catch (e: Throwable) {
            logOnce(e)
        }
    }

    fun watch(vararg options: SystemOption, layouts: Set<LayoutTarget> = emptySet(), action: () -> Unit) {
        val keys = options.map { it.key } + layouts.map { it.key }
        onChange {
            if (it == null || it in keys) {
                val option = options.singleOrNull()
                // Restoring stock state must run even when the feature is paused.
                if (option != null && on(option)) safely(option, action) else action()
            }
        }
    }

    fun onChange(action: (String?) -> Unit) { changes += action }
    fun onDispose(action: () -> Unit) = cleanup.add {
        if (main.looper.isCurrentThread) safely(action) else main.post { safely(action) }
    }

    fun start() {
        prefs.registerOnSharedPreferenceChangeListener(listener)
        main.post { refresh(null) }
    }

    private fun refresh(key: String?) {
        if (detached) return
        for (target in LayoutTarget.entries) {
            if (key != null && key != target.key) continue
            layouts.remove(target)
            guard.run(target.key, site = "${target.key}/load") { layouts[target] = target.read(prefs) }
        }
        changes.forEach { safely { it(key) } }
    }

    fun stop() {
        detached = true
        safely { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        main.removeCallbacksAndMessages(null)
        val dispose = Runnable { safely { cleanup.close() } }
        if (main.looper.isCurrentThread) dispose.run() else main.postAtFrontOfQueue(dispose)
    }

    fun method(type: String, name: String, count: Int? = null): Method =
        loader.loadClass(type).declaredMethods.single {
            it.name == name && (count == null || it.parameterCount == count)
        }.apply { isAccessible = true }

    /** Resolves a target if this ROM build provides it, without throwing for renamed or removed classes. */
    fun methodOrNull(type: String, name: String, count: Int? = null): Method? {
        val clazz = runCatching { loader.loadClass(type) }.getOrNull() ?: return null
        return clazz.declaredMethods.firstOrNull {
            it.name == name && (count == null || it.parameterCount == count)
        }?.apply { isAccessible = true }
    }

    fun hookIfPresent(type: String, name: String, count: Int? = null, action: (Chain) -> Any?): Boolean {
        val target = methodOrNull(type, name, count) ?: return false
        hook(target, action)
        return true
    }

    fun afterIfPresent(type: String, name: String, count: Int? = null, action: (Chain) -> Unit): Boolean {
        val target = methodOrNull(type, name, count) ?: return false
        after(target, action)
        return true
    }

    /** Calls the first no-argument method that exists on [target]; returns false when none are present. */
    fun invokeAny(target: Any, vararg names: String): Boolean {
        for (name in names) {
            var type: Class<*>? = target.javaClass
            while (type != null) {
                val method = type.declaredMethods.firstOrNull { it.name == name && it.parameterCount == 0 }
                if (method != null) {
                    method.isAccessible = true
                    method.invoke(target)
                    return true
                }
                type = type.superclass
            }
        }
        return false
    }

    /** Reports a feature whose alternative ROM targets are all unavailable, once per install. */
    fun missing(feature: String, vararg targets: String) {
        android.util.Log.w("HyperKit", "Hook targets unavailable for $feature: ${targets.joinToString()}")
    }

    fun spec(target: Method, action: (Chain) -> Any?): HookSpec {
        val key = "systemui.${target.declaringClass.name}.${target.name}.${target.parameterCount}"
        return HookSpec(key, target) { chain ->
            if (detached) chain.proceed() else action(chain)
        }
    }

    fun hook(target: Method, action: (Chain) -> Any?) { hooks += spec(target, action) }

    fun hook(type: String, name: String, count: Int? = null, action: (Chain) -> Any?) {
        safely { hook(method(type, name, count), action) }
    }

    fun after(target: Method, action: (Chain) -> Unit) {
        hook(target) { chain ->
            val result = chain.proceed()
            safely { action(chain) }
            result
        }
    }

    fun after(type: String, name: String, count: Int? = null, action: (Chain) -> Unit) {
        hook(type, name, count) { chain ->
            val result = chain.proceed()
            safely { action(chain) }
            result
        }
    }
}

private val fields = ConcurrentHashMap<Pair<Class<*>, String>, Field>()
private fun Any.field(name: String): Field = fields.getOrPut(javaClass to name) {
    var type: Class<*>? = javaClass
    while (type != null) {
        try {
            return@getOrPut type.getDeclaredField(name).apply { isAccessible = true }
        } catch (_: NoSuchFieldException) {
            type = type.superclass
        }
    }
    throw NoSuchFieldException("${javaClass.name}.$name")
}

internal fun Any.read(name: String): Any? = field(name).get(this)
internal fun Any.write(name: String, value: Any?) = field(name).set(this, value)
internal fun Any.call(name: String): Any? = javaClass.getMethod(name).apply { isAccessible = true }.invoke(this)
