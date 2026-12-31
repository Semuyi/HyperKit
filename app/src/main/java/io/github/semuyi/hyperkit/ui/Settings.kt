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
import io.github.semuyi.hyperkit.config.ElementLayout
import io.github.semuyi.hyperkit.config.LayoutTarget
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

    private val layouts = mutableStateMapOf<LayoutTarget, ElementLayout>().apply {
        for (target in LayoutTarget.entries) put(target, target.read(prefs))
    }

    internal operator fun get(target: LayoutTarget) = layouts.getValue(target)

    internal fun setLayout(target: LayoutTarget, value: ElementLayout) {
        if (prefs == null || layouts[target] == value) return
        val encoded = target.encode(value)
        layouts[target] = value
        prefs.edit {
            if (encoded.isEmpty()) remove(target.key) else putString(target.key, encoded)
        }
    }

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

    private val securityFlags = mutableStateMapOf<String, Boolean>().apply {
        for (key in Config.SECURITY_BOOLEAN_KEYS + Config.PORTAL_BOOLEAN_KEYS) {
            put(key, prefs?.getBoolean(key, Config.booleanDefault(key)) ?: Config.booleanDefault(key))
        }
    }

    private val securityChoices = mutableStateMapOf<String, Int>().apply {
        for (key in Config.SECURITY_CHOICE_KEYS + Config.PORTAL_CHOICE_KEYS) {
            put(key, prefs?.getInt(key, Config.intDefault(key)) ?: Config.intDefault(key))
        }
    }

    private val portalText = mutableStateMapOf<String, String>().apply {
        for (key in Config.PORTAL_TEXT_KEYS) put(key, prefs?.getString(key, null).orEmpty())
    }

    fun flag(key: String): Boolean = securityFlags.getValue(key)

    fun setFlag(key: String, value: Boolean) {
        if (prefs == null || securityFlags[key] == value) return
        securityFlags[key] = value
        prefs.edit { putBoolean(key, value) }
    }

    fun choice(key: String): Int = securityChoices.getValue(key)

    fun setChoice(key: String, value: Int) {
        if (prefs == null || securityChoices[key] == value) return
        securityChoices[key] = value
        prefs.edit { putInt(key, value) }
    }

    fun text(key: String): String = portalText.getValue(key)

    fun setText(key: String, value: String) {
        if (prefs == null || portalText[key] == value) return
        portalText[key] = value
        prefs.edit { if (value.isEmpty()) remove(key) else putString(key, value) }
    }
}
