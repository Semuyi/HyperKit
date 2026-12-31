package io.github.semuyi.hyperkit.hook.securitycenter

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Resources
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.hook.systemui.UiRuntime
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Battery protection page: live Celsius temperature and optional extra battery readings.
 * All values come from the platform (battery broadcast, BatteryManager or battery sysfs);
 * nothing is estimated and missing readings are omitted.
 */
internal class BatteryHooks(
    private val loader: ClassLoader,
    private val ui: UiRuntime,
    private val flags: ScFlags,
    private val report: (Throwable) -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val tickers = ConcurrentHashMap<Any, Runnable>()

    private class InfoRow(
        val toggle: String,
        val id: String,
        val title: Int,
        /** Fixed preference order; rows insert sorted, so this pins the row position. */
        val order: Int,
        val read: (Context, Resources) -> String?,
    )

    private val infoRows = listOf(
        InfoRow(Config.KEY_INFO_DESIGN_CAPACITY, "design_capacity", R.string.info_design_capacity, 4) { _, res ->
            readCapacity(ScTargets.DESIGN_CAPACITY_FILES)?.let { res.getString(R.string.sc_value_mah, it) }
        },
        InfoRow(Config.KEY_INFO_FULL_CAPACITY, "full_capacity", R.string.info_full_capacity, 5) { _, res ->
            readCapacity(ScTargets.FULL_CAPACITY_FILES)?.let { res.getString(R.string.sc_value_mah, it) }
        },
        InfoRow(Config.KEY_INFO_HEALTH, "health", R.string.info_health, ScTargets.ORDER_HEALTH_DETAIL) { context, res ->
            readHealth(context)?.let { res.getString(R.string.sc_value_percent, it) }
        },
        InfoRow(Config.KEY_INFO_CYCLE_COUNT, "cycle_count", R.string.info_cycle_count, 6) { context, res ->
            readCycleCount(context)?.let { res.getString(R.string.sc_value_cycle, it) }
        },
        InfoRow(Config.KEY_INFO_CURRENT, "current", R.string.info_current, 7) { context, res ->
            readCurrent(context)?.let { res.getString(R.string.sc_value_ma, it) }
        },
        InfoRow(Config.KEY_INFO_VOLTAGE, "voltage", R.string.info_voltage, 8) { context, res ->
            readVoltage(context)?.let { res.getString(R.string.sc_value_mv, it) }
        },
    )

    fun install() {
        temperatureResult()
        preferencePage()
    }

    private fun temperatureResult() {
        ui.optionalHook(loader, ScTargets.CHARGE_PROTECT_FRAGMENT, "O0", 1) { chain ->
            replaceWithTemperature(chain.getArg(0) as? Context, chain.proceed())
        }
        // Legacy battery fragment on older pages.
        ui.optionalHook(loader, ScTargets.BATTERY_FRAGMENT, "Q0", 1) { chain ->
            replaceWithTemperature(chain.getArg(0) as? Context, chain.proceed())
        }
    }

    private fun replaceWithTemperature(context: Context?, original: Any?): Any? {
        if (context == null || original !is String || !flags.on(Config.KEY_BATTERY_TEMPERATURE)) return original
        var text: String? = null
        flags.run(Config.KEY_BATTERY_TEMPERATURE) { text = temperatureText(context) }
        return text ?: original
    }

    private fun preferencePage() {
        ui.optionalHook(loader, ScTargets.CHARGE_PROTECT_FRAGMENT, "onCreatePreferences", 2) { chain ->
            val result = chain.proceed()
            val fragment = chain.thisObject
            if (fragment != null) {
                ui.safely { refreshRows(fragment) }
                startTicker(fragment)
            }
            result
        }
        ui.optionalHook(loader, ScTargets.CHARGE_PROTECT_FRAGMENT, "onDestroy", 0) { chain ->
            stopTicker(chain.thisObject)
            chain.proceed()
        }
    }

    private fun startTicker(fragment: Any) {
        stopTicker(fragment)
        val runnable = Runnable {
            val current = fragment.callMethodIfPresent("getContext") as? Context
            if (current == null) {
                tickers.remove(fragment)
                return@Runnable
            }
            ui.safely { refreshRows(fragment) }
            handler.postDelayed(tickers[fragment] ?: return@Runnable, nextTickDelay())
        }
        tickers[fragment] = runnable
        handler.postDelayed(runnable, nextTickDelay())
    }

    private fun stopTicker(fragment: Any?) {
        tickers.remove(fragment)?.let { handler.removeCallbacks(it) }
    }

    private fun nextTickDelay(): Long {
        if (!flags.on(Config.KEY_BATTERY_TEMPERATURE) && !flags.on(Config.KEY_MORE_BATTERY_INFO)) return ScTargets.DEFAULT_TICK_MS
        val index = flags.int(Config.KEY_TEMPERATURE_INTERVAL, Config.DEFAULT_TEMPERATURE_INTERVAL)
            .coerceIn(Config.TEMPERATURE_INTERVAL_MS.indices)
        return Config.TEMPERATURE_INTERVAL_MS[index]
    }

    private fun refreshRows(fragment: Any) {
        val context = fragment.callMethodIfPresent("getContext") as? Context ?: return
        val res = ModuleResources.get(context) ?: return

        if (flags.on(Config.KEY_BATTERY_TEMPERATURE)) {
            val preference = fragment.callMethodIfPresent("findPreference", ScTargets.PREF_CURRENT_TEMP)
            if (preference != null) {
                var text: String? = null
                flags.run(Config.KEY_BATTERY_TEMPERATURE) { text = temperatureText(context) }
                if (text != null) ui.safely { preference.callMethod("setText", text) }
            }
        }

        val category = fragment.callMethodIfPresent("findPreference", ScTargets.PREF_CATEGORY_BATTERY_INFO) ?: return
        val masterOn = flags.on(Config.KEY_MORE_BATTERY_INFO)
        for (row in infoRows) {
            val preferenceKey = ScTargets.PREF_INFO_PREFIX + row.id
            val existing = fragment.callMethodIfPresent("findPreference", preferenceKey)
            if (!masterOn || !flags.on(row.toggle)) {
                if (existing != null) ui.safely { category.callMethod("removePreference", existing) }
                continue
            }
            var text: String? = null
            flags.run(row.toggle) { text = row.read(context, res) }
            if (text == null) {
                if (existing != null) ui.safely { category.callMethod("removePreference", existing) }
                continue
            }
            val preference = existing ?: createTextPreference(context, category, preferenceKey, res.getString(row.title), row.order)
            if (preference != null) {
                ui.safely { preference.callMethod("setText", text) }
            }
        }
    }

    /**
     * Creates a TextPreference row. The order must be set before addPreference: the group
     * inserts by binarySearch over Preference.compareTo at add time and never re-sorts,
     * so the value decides where the row lands among the native ones.
     */
    private fun createTextPreference(context: Context, category: Any, key: String, title: String, order: Int): Any? =
        runCatching {
            val type = loader.loadClass(ScTargets.TEXT_PREFERENCE)
            val preference = runCatching { type.getConstructor(Context::class.java).newInstance(context) }
                .getOrElse { type.getConstructor(Context::class.java, android.util.AttributeSet::class.java).newInstance(context, null) }
            setIfPossible(preference, "setKey", key)
            setIfPossible(preference, "setTitle", title)
            setIfPossible(preference, "setOrder", order)
            setIfPossible(preference, "setSelectable", false)
            setIfPossible(preference, "setClickable", false)
            setIfPossible(preference, "setTouchAnimationEnable", false)
            category.callMethod("addPreference", preference)
            preference
        }.onFailure { report(it) }.getOrNull()

    private fun setIfPossible(target: Any, method: String, value: Any) {
        runCatching { target.callMethod(method, value) }
            .onFailure { report(it) }
    }

    // ---- readings -------------------------------------------------------------------------

    private fun temperatureText(context: Context): String? {
        val celsius = readTemperatureCelsius(context) ?: return null
        val res = ModuleResources.get(context) ?: return null
        val decimals = flags.int(Config.KEY_TEMPERATURE_DECIMALS, Config.DEFAULT_TEMPERATURE_DECIMALS).coerceIn(0, 1)
        val pattern = if (decimals == 0) "%.0f" else "%.1f"
        val number = String.format(Locale.getDefault(), pattern, celsius)
        return res.getString(R.string.sc_temperature_format, number)
    }

    private fun readTemperatureCelsius(context: Context): Float? {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tenths = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        if (tenths != Int.MIN_VALUE) return tenths / 10f
        for (path in ScTargets.TEMPERATURE_FILES) {
            val raw = readNumber(path) ?: continue
            if (raw != 0L) return raw / 1000f
        }
        return null
    }

    private fun readCycleCount(context: Context): Int? {
        for (path in ScTargets.CYCLE_COUNT_FILES) readNumber(path)?.let { return it.toInt() }
        if (Build.VERSION.SDK_INT >= 34) {
            val value = runCatching {
                (context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)
                    ?.getIntProperty(ScTargets.BATTERY_PROPERTY_CYCLE_COUNT)
            }.getOrNull()
            if (value != null && value >= 0) return value
        }
        return null
    }

    private fun readCapacity(paths: List<String>): Long? {
        val microAmpHours = paths.firstNotNullOfOrNull { readNumber(it) } ?: return null
        if (microAmpHours <= 0L) return null
        return microAmpHours / 1000L
    }

    /**
     * Health as a percentage. The framework fuel-gauge property wins when the device
     * provides it; otherwise it is derived from full-charge vs design capacity, matching
     * how the kernel BMS reports wear.
     */
    private fun readHealth(context: Context): Int? {
        if (Build.VERSION.SDK_INT >= 34) {
            val value = runCatching {
                (context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)
                    ?.getIntProperty(ScTargets.BATTERY_PROPERTY_STATE_OF_HEALTH)
            }.getOrNull()
            if (value != null && value in 1..100) return value
        }
        val full = readCapacity(ScTargets.FULL_CAPACITY_FILES) ?: return null
        val design = readCapacity(ScTargets.DESIGN_CAPACITY_FILES) ?: return null
        if (design <= 0L) return null
        return ((full * 100 + design / 2) / design).toInt().coerceIn(1, 100)
    }

    private fun readCurrent(context: Context): Int? {
        val manager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        var microAmps = runCatching { manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) }
            .getOrNull()?.takeIf { it != Int.MIN_VALUE && it != 0 }
        if (microAmps == null) {
            microAmps = ScTargets.CURRENT_FILES.firstNotNullOfOrNull { path -> readNumber(path)?.toInt() }
                ?.takeIf { it != Int.MIN_VALUE }
        }
        if (microAmps == null) return null
        return if (abs(microAmps) >= 10_000) microAmps / 1000 else microAmps
    }

    private fun readVoltage(context: Context): Int? {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val millivolts = battery?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        if (millivolts > 0) return millivolts
        val microvolts = ScTargets.VOLTAGE_FILES.firstNotNullOfOrNull { readNumber(it) } ?: return null
        if (microvolts <= 0L) return null
        return (if (microvolts > 100_000L) microvolts / 1000L else microvolts).toInt()
    }

    private fun readNumber(path: String): Long? = runCatching {
        File(path).readText().trim().toLongOrNull()
    }.getOrNull()
}
