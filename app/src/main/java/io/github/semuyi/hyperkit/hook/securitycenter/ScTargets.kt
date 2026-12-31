package io.github.semuyi.hyperkit.hook.securitycenter

/**
 * Hook targets inside `com.miui.securitycenter`.
 *
 * Security center ships obfuscated code, so every class or method name lives here with the
 * meaning it has for HyperKit. Hooks tolerate missing targets: a renamed component disables
 * that one feature and is reported in the log instead of crashing the host process.
 */
internal object ScTargets {
    // Home page cards (template 1601 and the function banner card).
    const val CARD_ADAPTER = "com.miui.common.card.CardViewRvAdapter"
    val HOME_CARDS_TO_HIDE = setOf(
        "com.miui.common.card.models.FuncListBannerCardModel",
        "com.miui.common.card.models.PopularActionCardModel",
    )

    // Recents blur preview list.
    const val THUMBNAIL_BLUR_UTILS = "com.miui.permcenter.privacyblur.ThumbnailBlurUtils"
    const val BLUR_SETTINGS_CLASS = "PrivacyThumbnailBlurSettings"
    /** Overloads (Context, String, boolean) that update the blur allowlist. */
    val BLUR_WRITERS = listOf("c", "d")

    // SIM lock success prompt.
    const val SIM_SUCCESS_DIALOG = "com.miui.simlock.activity.SuccessDialogActivity"

    // Network Assistant offline operator configuration.
    const val OFFLINE_BASE_DATA = "com.miui.networkassistant.ui.bean.OffLineData\$BaseData"
    const val SIM_USER_INFO = "com.miui.networkassistant.config.SimUserInfo"

    // Battery protection page.
    const val CHARGE_PROTECT_FRAGMENT = "com.miui.powercenter.nightcharge.ChargeProtectFragment"
    const val BATTERY_FRAGMENT = "com.miui.powercenter.BatteryFragment"
    const val TEXT_PREFERENCE = "miuix.preference.TextPreference"
    const val PREF_CATEGORY_BATTERY_INFO = "preference_key_category_battery_info"
    const val PREF_CURRENT_TEMP = "reference_current_temp"
    /**
     * Order for our detailed health row. The group inserts by order via binarySearch at
     * add time; native rows occupy 0..2 (health, temp, charge time), so 1 lands the row
     * directly below the native health reading.
     */
    const val ORDER_HEALTH_DETAIL = 1
    const val PREF_INFO_PREFIX = "hk_battery_info_"

    // Power usage ranking.
    const val USAGE_ITEM = "com.miui.powercenter.batteryhistory.i0"
    const val POWER_RANK_HELPER = "com.miui.powercenter.batteryhistory.B"
    const val RANK_HELPER = "com.miui.powercenter.legacypowerrank.g"
    const val DRAIN_TYPE_SCREEN = 5

    // Charging options and power saving policies.
    const val CHARGE_FEATURE_FRAGMENT = "com.miui.powercenter.charge.ChargeFeatureFragment"
    const val MI_CHARGE_CLASS = "miui.util.IMiCharge"
    val WIRELESS_SUPPLY_DIRS = listOf("/sys/class/power_supply/wireless", "/sys/class/power_supply/wireless_charging")

    /** Power saver haptic controller; its entry and exit handlers both take a Context. */
    const val SAVER_HAPTIC = "x7.f"
    val SAVER_HAPTIC_METHODS = listOf("a", "b")

    /** Setting policy that also turns touch feedback and vibration off while saving power. */
    const val SETTING_POLICY = "W8.m"
    val SETTING_POLICY_HAPTIC_METHODS = listOf("V", "W")

    /**
     * Power saver refresh rate writer; private void apply(Context, fps).
     * Power save forces [POWER_SAVE_FPS] when entering.
     */
    const val SAVER_REFRESH_WRITER = "x7.h"
    const val SAVER_REFRESH_WRITER_METHOD = "k"
    const val POWER_SAVE_FPS = 60

    // System battery readings.
    val TEMPERATURE_FILES = listOf(
        "/sys/class/power_supply/battery/temp",
        "/sys/class/thermal/thermal_message/board_sensor_temp",
    )
    val CYCLE_COUNT_FILES = listOf(
        "/sys/class/power_supply/battery/cycle_count",
        "/sys/class/power_supply/bms/cycle_count",
        "/sys/class/power_supply/battery/battery_cycle",
    )
    val DESIGN_CAPACITY_FILES = listOf(
        "/sys/class/power_supply/battery/charge_full_design",
        "/sys/class/power_supply/bms/charge_full_design",
    )
    val FULL_CAPACITY_FILES = listOf(
        "/sys/class/power_supply/battery/charge_full",
        "/sys/class/power_supply/bms/charge_full",
    )
    val CURRENT_FILES = listOf(
        "/sys/class/power_supply/battery/current_now",
        "/sys/class/power_supply/bms/current_now",
    )
    val VOLTAGE_FILES = listOf(
        "/sys/class/power_supply/battery/voltage_now",
        "/sys/class/power_supply/bms/voltage_now",
    )

    /**
     * BatteryManager property id for the charge cycle counter. The framework constant is
     * hidden from the SDK, the value matches `BATTERY_PROPERTY_CYCLE_COUNT` on Android 14+.
     */
    const val BATTERY_PROPERTY_CYCLE_COUNT = 10

    /**
     * BatteryManager property id for the state-of-health percentage (Android 14+). The
     * constant is hidden from the SDK; devices without fuel-gauge health support return
     * Int.MIN_VALUE, which callers treat as missing.
     */
    const val BATTERY_PROPERTY_STATE_OF_HEALTH = 9

    /** Fallback refresh period when only extra battery readings are visible. */
    const val DEFAULT_TICK_MS = 2_000L
}
