package io.github.semuyi.hyperkit.hook.systemui

import android.content.pm.ApplicationInfo
import io.github.semuyi.hyperkit.hook.HookSpec
import io.github.libxposed.api.XposedInterface.Chain

/** SystemUI loads the Control Center, volume panel and island from miui.systemui.plugin. */
internal class PluginHooks(private val ui: UiRuntime, private val installLate: (HookSpec) -> Unit) {
    private val registrations = mutableListOf<(ClassLoader) -> HookSpec?>()
    private var loaded: ClassLoader? = null

    fun hook(type: String, method: String, count: Int, action: (Chain) -> Any?) {
        registrations += { loader ->
            val target = runCatching { loader.loadClass(type) }.getOrNull()
                ?.declaredMethods
                ?.firstOrNull { !it.isBridge && it.name == method && it.parameterCount == count }
                ?.apply { isAccessible = true }
            if (target == null) {
                ui.missing("plugin $method", "$type#$method/$count")
                null
            } else {
                ui.spec(target, action)
            }
        }
    }

    fun after(type: String, method: String, count: Int, action: (Chain) -> Unit) {
        hook(type, method, count) { chain ->
            val result = chain.proceed()
            ui.safely { action(chain) }
            result
        }
    }

    fun install() {
        if (registrations.isEmpty()) return
        // HyperOS 4 creates the plugin class loader in PluginFactory.createClassLoader().
        val factory = "$UI.shared.plugins.PluginInstance\$PluginFactory"
        val modern = ui.hookIfPresent(factory, "createClassLoader", 0) { chain ->
            val loader = chain.proceed()
            ui.safely {
                val info = chain.thisObject?.read("pluginAppInfo") as? ApplicationInfo
                if (info?.packageName == PACKAGE && loader is ClassLoader) bind(loader, installLate)
            }
            loader
        }
        // HyperOS 3 uses a Supplier and populates PluginInstance.sClassLoaders when loading.
        val legacy = ui.afterIfPresent(factory, "createPluginContext", 0) {
            ui.safely { loadFromStatic(installLate) }
        }
        // On a module hot reload the plugin has already been loaded.
        val existing = loadFromStatic { spec -> ui.hooks += spec }
        if (!modern && !legacy && !existing) {
            ui.missing(
                "plugin class loaders",
                "$factory#createClassLoader/0",
                "$factory#createPluginContext/0",
                "$UI.shared.plugins.PluginInstance#sClassLoaders",
                "com.miui.systemui.plugin.PluginInstanceInjector#sClassLoaders",
            )
        }
    }

    private fun loadFromStatic(install: (HookSpec) -> Unit): Boolean {
        val holders = listOf(
            "$UI.shared.plugins.PluginInstance",
            "com.miui.systemui.plugin.PluginInstanceInjector",
        )
        for (type in holders) {
            val value = runCatching {
                val clazz = ui.loader.loadClass(type)
                clazz.getDeclaredField("sClassLoaders").apply { isAccessible = true }.get(null)
            }.getOrNull() as? Map<*, *> ?: continue
            val loader = value[PACKAGE] as? ClassLoader ?: continue
            bind(loader, install)
            return true
        }
        return false
    }

    @Synchronized
    private fun bind(loader: ClassLoader, install: (HookSpec) -> Unit) {
        if (ui.detached || loaded === loader) return
        loaded = loader
        registrations.forEach { registration ->
            ui.safely { registration(loader)?.let(install) }
        }
    }

    private companion object { const val PACKAGE = "miui.systemui.plugin" }
}
