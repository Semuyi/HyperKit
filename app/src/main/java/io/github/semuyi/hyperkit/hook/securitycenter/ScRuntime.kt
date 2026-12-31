package io.github.semuyi.hyperkit.hook.securitycenter

import android.content.Context
import android.content.res.Resources
import io.github.semuyi.hyperkit.BuildConfig
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.hook.FeatureGuard
import io.github.semuyi.hyperkit.hook.systemui.UiRuntime
import io.github.libxposed.api.XposedInterface.Chain
import java.lang.reflect.Method

/** Calls an instance method, including inherited and non-public ones. */
internal fun Any.callMethod(name: String, vararg args: Any?): Any? {
    val method = findMethod(javaClass, name, args) ?: throw NoSuchMethodException("${javaClass.name}.$name")
    method.isAccessible = true
    return method.invoke(this, *args)
}

internal fun Any.callMethodIfPresent(name: String, vararg args: Any?): Any? =
    runCatching { callMethod(name, *args) }.getOrNull()

/** Reads an instance field, including inherited and non-public ones. */
internal fun Any.fieldValue(name: String): Any? {
    var type: Class<*>? = javaClass
    while (type != null) {
        val field = runCatching { type.getDeclaredField(name) }.getOrNull()
        if (field != null) {
            field.isAccessible = true
            return field.get(this)
        }
        type = type.superclass
    }
    return null
}

internal fun Class<*>.invokeStaticMethod(name: String, vararg args: Any?): Any? {
    val method = findMethod(this, name, args) ?: throw NoSuchMethodException(name)
    method.isAccessible = true
    return method.invoke(null, *args)
}

private fun findMethod(type: Class<*>, name: String, args: Array<out Any?>): Method? {
    var current: Class<*>? = type
    while (current != null) {
        current.declaredMethods.firstOrNull { it.name == name && matches(it.parameterTypes, args) }?.let { return it }
        current = current.superclass
    }
    return null
}

private fun matches(params: Array<Class<*>>, args: Array<out Any?>): Boolean {
    if (params.size != args.size) return false
    for (index in params.indices) {
        val parameter = params[index]
        val argument = args[index]
        if (argument == null) {
            if (parameter.isPrimitive) return false
            continue
        }
        if (parameter.isPrimitive) {
            val boxed = when (parameter) {
                Boolean::class.javaPrimitiveType -> Boolean::class.java
                Int::class.javaPrimitiveType -> Int::class.java
                Long::class.javaPrimitiveType -> Long::class.java
                Float::class.javaPrimitiveType -> Float::class.java
                Double::class.javaPrimitiveType -> Double::class.java
                else -> parameter
            }
            if (!boxed.isInstance(argument)) return false
        } else if (!parameter.isInstance(argument)) {
            return false
        }
    }
    return true
}

/** Resolves strings from the HyperKit APK while running inside another process. */
internal object ModuleResources {
    @Volatile private var cached: Resources? = null

    fun get(context: Context): Resources? = cached ?: runCatching {
        context.createPackageContext(BuildConfig.APPLICATION_ID, Context.CONTEXT_IGNORE_SECURITY).resources
    }.getOrNull()?.also { cached = it }
}

/** Reads shared feature switches and routes failures through the module's fault guard. */
internal class ScFlags(private val prefs: android.content.SharedPreferences, val guard: FeatureGuard) {
    fun on(key: String): Boolean =
        prefs.getBoolean(key, Config.booleanDefault(key)) && !guard.paused(key)

    fun int(key: String, default: Int): Int = prefs.getInt(key, default)

    /** Selected choice value that falls back to default while the fault guard has paused the feature. */
    fun selected(key: String, default: Int): Int = if (guard.paused(key)) default else prefs.getInt(key, default)

    fun run(key: String, action: () -> Unit): Boolean = guard.run(key, action = action)
}

/**
 * Installs [action] on a declared method when the class and method exist in this process.
 * Missing targets are ignored so one renamed component cannot break the remaining hooks.
 */
internal fun UiRuntime.optionalHook(
    loader: ClassLoader,
    type: String,
    name: String,
    parameterCount: Int? = null,
    action: (Chain) -> Any?,
) {
    val clazz = runCatching { loader.loadClass(type) }.getOrNull()
    if (clazz == null) {
        android.util.Log.w("HyperKit", "Hook class not found: $type#$name/$parameterCount")
        return
    }
    val method = clazz.declaredMethods.singleOrNull { candidate ->
        candidate.name == name && (parameterCount == null || candidate.parameterCount == parameterCount)
    }
    if (method == null) {
        android.util.Log.w("HyperKit", "Hook target not found: $type#$name/$parameterCount")
        return
    }
    method.isAccessible = true
    hook(method, action)
}
