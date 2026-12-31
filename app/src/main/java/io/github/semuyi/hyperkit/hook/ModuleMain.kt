package io.github.semuyi.hyperkit.hook

import android.util.Log
import io.github.semuyi.hyperkit.config.Config
import io.github.libxposed.api.XposedInterface.HookHandle
import io.github.libxposed.api.XposedInterface.Hooker
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.HotReloadedParam
import io.github.libxposed.api.XposedModuleInterface.HotReloadingParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam
import java.lang.reflect.Executable

internal class HookSpec(val id: String, val target: Executable, val hooker: Hooker)

class ModuleMain : XposedModule() {
    private var systemUi: SystemUiHooks? = null
    private var barrage: BarrageHooks? = null
    private var backRegion: BackRegionHooks? = null
    private var securityCenter: SecurityCenterHooks? = null
    private var portal: PortalHooks? = null

    override fun onSystemServerStarting(param: SystemServerStartingParam) {
        install(SYSTEM_SERVER, param.classLoader, emptyList())
    }

    override fun onPackageReady(param: PackageReadyParam) {
        when (param.packageName) {
            Config.BARRAGE_PACKAGE -> install(param.packageName, param.classLoader, emptyList())
            Config.SYSTEM_UI_PACKAGE -> if (android.app.Application.getProcessName() == Config.SYSTEM_UI_PACKAGE) {
                install(param.packageName, param.classLoader, emptyList())
            }
            Config.SECURITY_PACKAGE -> install(param.packageName, param.classLoader, emptyList())
            Config.PORTAL_PACKAGE -> install(param.packageName, param.classLoader, emptyList())
        }
    }

    override fun onHotReloading(param: HotReloadingParam): Boolean {
        backRegion?.detach()
        systemUi?.detach()?.let(param::setSavedInstanceState)
        barrage?.detach()?.let(param::setSavedInstanceState)
        securityCenter?.detach()
        portal?.detach()
        return true
    }

    override fun onHotReloaded(param: HotReloadedParam) {
        val old = param.oldHookHandles
        val target = when {
            param.isSystemServer -> SYSTEM_SERVER
            param.processName == Config.SYSTEM_UI_PACKAGE -> Config.SYSTEM_UI_PACKAGE
            param.processName.substringBefore(':') == Config.BARRAGE_PACKAGE -> Config.BARRAGE_PACKAGE
            param.processName.substringBefore(':') == Config.SECURITY_PACKAGE -> Config.SECURITY_PACKAGE
            param.processName.substringBefore(':') == Config.PORTAL_PACKAGE -> Config.PORTAL_PACKAGE
            else -> return
        }
        val loader = old.firstOrNull { it.executable.declaringClass.name.startsWith("$target.") }
            ?.executable?.declaringClass?.classLoader ?: old.firstOrNull()?.executable?.declaringClass?.classLoader ?: return
        install(target, loader, old, param.savedInstanceState)
    }

    /** Installs all hooks, atomically replacing those left by a previous module generation. */
    private fun install(target: String, loader: ClassLoader, old: List<HookHandle>, state: Any? = null) {
        val remaining = old.toMutableList()
        try {
            val prefs = getRemotePreferences(Config.GROUP)
            val specs = when (target) {
                SYSTEM_SERVER -> BackRegionHooks(loader, prefs).also { backRegion = it }.specs()
                Config.SYSTEM_UI_PACKAGE -> {
                    val hooks = SystemUiHooks(loader, prefs, ::installLateHook) {
                        log(Log.WARN, TAG, "SystemUI update failed", it)
                    }
                    systemUi = hooks
                    hooks.specs()
                }
                Config.BARRAGE_PACKAGE -> BarrageHooks(loader, prefs) {
                    log(Log.ERROR, TAG, "Failed to show a danmaku", it)
                }.also { barrage = it }.specs()
                Config.SECURITY_PACKAGE -> SecurityCenterHooks(loader, prefs) {
                    log(Log.WARN, TAG, "Security center hook failed", it)
                    Log.w(TAG, "Security center hook failed", it)
                }.also { securityCenter = it }.specs()
                Config.PORTAL_PACKAGE -> PortalHooks(loader, prefs) {
                    log(Log.WARN, TAG, "Portal hook failed", it)
                }.also { portal = it }.specs()
                else -> return
            }
            for (spec in specs) {
                try {
                    val previous = remaining.find { it.id == spec.id && it.executable == spec.target }
                    if (previous != null) {
                        previous.replaceHook(spec.hooker)
                        remaining -= previous
                    } else {
                        hook(spec.target).setId(spec.id).intercept(spec.hooker)
                    }
                } catch (t: Throwable) {
                    log(Log.WARN, TAG, "Could not install ${spec.id}", t)
                }
            }
            systemUi?.restore(state)
            barrage?.restore(state)
            log(Log.INFO, TAG, "Hooks installed for $target (${specs.size})")
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "Failed to install hooks, unsupported $target version?", t)
        } finally {
            remaining.forEach { it.unhook() }
        }
    }

    private fun installLateHook(spec: HookSpec) {
        hook(spec.target).setId(spec.id).intercept(spec.hooker)
    }

    private companion object {
        const val TAG = "HyperKit"
        const val SYSTEM_SERVER = "system"
    }
}
