package io.github.semuyi.hyperkit.ui

import android.content.SharedPreferences
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.config.BarrageArea
import io.github.semuyi.hyperkit.config.ICON_ORDER
import io.github.semuyi.hyperkit.config.orderedIcons
import io.github.semuyi.hyperkit.config.SystemOption
import io.github.semuyi.hyperkit.config.get
import io.github.semuyi.hyperkit.config.dataSimOnly
import io.github.semuyi.hyperkit.config.extraApps
import io.github.semuyi.hyperkit.config.fullText
import io.github.semuyi.hyperkit.config.limitLength
import io.github.semuyi.hyperkit.config.maxLandscape
import io.github.semuyi.hyperkit.config.maxPortrait
import io.github.semuyi.hyperkit.config.steadySpeed

/** Observable view of the module settings; [prefs] is null while the module is not active. */
@Stable
class Settings(internal val prefs: SharedPreferences?) {
    val available get() = prefs != null
    internal var autoPause by mutableStateOf(prefs?.getBoolean(Config.KEY_AUTO_PAUSE, true) != false)
        private set

    internal fun updateAutoPause(enabled: Boolean) {
        if (prefs == null) return
        autoPause = enabled
        prefs.edit { putBoolean(Config.KEY_AUTO_PAUSE, enabled) }
    }
    private val options = mutableStateMapOf<SystemOption, Int>().apply {
        for (option in SystemOption.entries) put(option, prefs?.get(option) ?: 0)
    }

    internal operator fun get(option: SystemOption) = options.getValue(option)

    private var storedOrder by mutableStateOf(prefs?.getString(ICON_ORDER, null).orEmpty())
    internal val iconOrder get() = orderedIcons(storedOrder, this[SystemOption.SWAP_NETWORK] != 0)

    internal fun saveOrder(slots: List<String>) {
        if (prefs == null) return
        storedOrder = slots.joinToString(",")
        options[SystemOption.SWAP_NETWORK] = 0
        prefs.edit {
            putString(ICON_ORDER, storedOrder)
            remove(SystemOption.SWAP_NETWORK.key)
        }
    }

    internal fun update(option: SystemOption, value: Int) {
        if (prefs == null || options[option] == value) return
        options[option] = value
        prefs.edit {
            putInt(option.key, value)
            if (option == SystemOption.HIDE_SLOT && value != 0) {
                dataSimOnly = false
                putBoolean(Config.KEY_DATA_SIM_ONLY, false)
            }
        }
    }

    var dataSimOnly by mutableStateOf(prefs?.dataSimOnly ?: false)
        private set
    var fullText by mutableStateOf(prefs?.fullText ?: true)
        private set
    var limitLength by mutableStateOf(prefs?.limitLength ?: false)
        private set
    var maxPortrait by mutableStateOf(prefs?.maxPortrait ?: Config.DEFAULT_MAX_PORTRAIT)
        private set
    var maxLandscape by mutableStateOf(prefs?.maxLandscape ?: Config.DEFAULT_MAX_LANDSCAPE)
        private set
    var steadySpeed by mutableStateOf(prefs?.steadySpeed ?: true)
        private set
    var extraApps by mutableStateOf(prefs?.extraApps.orEmpty())
        private set
    var clickBarrage by mutableStateOf(prefs?.getBoolean(Config.KEY_CLICK_BARRAGE, false) == true)
        private set
    var privateRecording by mutableStateOf(prefs?.getBoolean(Config.KEY_PRIVATE_RECORDING, false) == true)
        private set
    private val areas = mutableStateMapOf<Boolean, BarrageArea?>().apply {
        for (landscape in listOf(false, true)) {
            put(landscape, BarrageArea.parse(prefs?.getString(BarrageArea.key(landscape), null)))
        }
    }

    fun updateClickBarrage(enabled: Boolean) {
        clickBarrage = enabled
        prefs?.edit { putBoolean(Config.KEY_CLICK_BARRAGE, enabled) }
    }

    fun updatePrivateRecording(enabled: Boolean) {
        privateRecording = enabled
        prefs?.edit { putBoolean(Config.KEY_PRIVATE_RECORDING, enabled) }
    }

    internal fun area(landscape: Boolean) = areas[landscape]

    internal fun setArea(landscape: Boolean, area: BarrageArea?) {
        if (prefs == null || areas[landscape] == area) return
        areas[landscape] = area
        prefs.edit {
            val key = BarrageArea.key(landscape)
            if (area == null) remove(key) else putString(key, area.encode())
        }
    }

    fun updateDataSimOnly(value: Boolean) {
        dataSimOnly = value
        prefs?.edit {
            putBoolean(Config.KEY_DATA_SIM_ONLY, value)
            if (value) {
                options[SystemOption.HIDE_SLOT] = 0
                remove(SystemOption.HIDE_SLOT.key)
            }
        }
    }

    fun updateFullText(value: Boolean) {
        fullText = value
        prefs?.edit { putBoolean(Config.KEY_FULL_TEXT, value) }
    }

    fun updateLimitLength(value: Boolean) {
        limitLength = value
        prefs?.edit { putBoolean(Config.KEY_LIMIT_LENGTH, value) }
    }

    fun updateMaxPortrait(value: Int) {
        maxPortrait = value
        prefs?.edit { putInt(Config.KEY_MAX_PORTRAIT, value) }
    }

    fun updateMaxLandscape(value: Int) {
        maxLandscape = value
        prefs?.edit { putInt(Config.KEY_MAX_LANDSCAPE, value) }
    }

    fun updateSteadySpeed(value: Boolean) {
        steadySpeed = value
        prefs?.edit { putBoolean(Config.KEY_STEADY_SPEED, value) }
    }

    fun setExtraApp(packageName: String, enabled: Boolean) {
        extraApps = if (enabled) extraApps + packageName else extraApps - packageName
        prefs?.edit { putStringSet(Config.KEY_EXTRA_APPS, HashSet(extraApps)) }
    }
}
