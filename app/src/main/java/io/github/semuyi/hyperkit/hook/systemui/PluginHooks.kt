package io.github.semuyi.hyperkit.hook.systemui

import android.content.pm.ApplicationInfo
import io.github.semuyi.hyperkit.hook.HookSpec
import io.github.libxposed.api.XposedInterface.Chain

/** SystemUI loads the Control Center, volume panel and island from miui.systemui.plugin. */
internal class PluginHooks(private val ui: UiRuntime, private val installLate: (HookSpec) -> Unit) {
    private val registrations = mutableListOf<(ClassLoader) -> HookSpec>()
    private var loaded: ClassLoader? = null

    fun hook(type: String, method: String, count: Int, action: (Chain) -> Any?) {
        registrations += { loader ->
            val target = loader.loadClass(type).declaredMethods.single {
                !it.isBridge && it.name == method && it.parameterCount == count
            }.apply { isAccessible = true }
            ui.spec(target, action)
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
        ui.hook("$UI.shared.plugins.PluginInstance\$PluginFactory", "createClassLoader", 0) { chain ->
            val loader = chain.proceed()
            ui.safely {
                val info = chain.thisObject?.read("pluginAppInfo") as? ApplicationInfo
                if (info?.packageName == PACKAGE && loader is ClassLoader) bind(loader, installLate)
            }
            loader
        }
        // On a module hot reload the factory has already run.
        val registry = ui.loader.loadClass("com.miui.systemui.plugin.PluginInstanceInjector")
        val loaders = registry.getDeclaredField("sClassLoaders").get(null) as Map<*, *>
        (loaders[PACKAGE] as? ClassLoader)?.let { bind(it) { spec -> ui.hooks += spec } }
    }

    @Synchronized
    private fun bind(loader: ClassLoader, install: (HookSpec) -> Unit) {
        if (ui.detached || loaded === loader) return
        loaded = loader
        registrations.forEach { registration -> ui.safely { install(registration(loader)) } }
    }

    private companion object { const val PACKAGE = "miui.systemui.plugin" }
}
