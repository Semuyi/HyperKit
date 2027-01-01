package io.github.semuyi.hyperkit.config

import android.content.SharedPreferences

/** Settings shared between the settings app (read/write) and the hooked process (read-only). */
object Config {
    const val GROUP = "config"
    const val BARRAGE_PACKAGE = "com.xiaomi.barrage"
    const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    const val SECURITY_PACKAGE = "com.miui.securitycenter"

    const val KEY_DATA_SIM_ONLY = "status_bar_data_sim_only"
    const val KEY_FULL_TEXT = "full_text"
    const val KEY_LIMIT_LENGTH = "limit_length"
    const val KEY_MAX_PORTRAIT = "max_portrait"
    const val KEY_MAX_LANDSCAPE = "max_landscape"
    const val KEY_STEADY_SPEED = "steady_speed"
    const val KEY_EXTRA_APPS = "extra_apps"
    const val KEY_CLICK_BARRAGE = "barrage_click_window"
    const val KEY_PRIVATE_RECORDING = "barrage_private_recording"
    const val KEY_PORTRAIT_AREA = "barrage_area_portrait"
    const val KEY_LANDSCAPE_AREA = "barrage_area_landscape"
    const val KEY_AUTO_PAUSE = "auto_pause_faults"
    const val KEY_RETRY = "retry_fault"
    const val KEY_PAUSED = "paused_features"

    // Security center: home cards, blur preview, SIM prompt and Network Assistant.
    const val KEY_CLEAN_HOME = "sc_clean_home"
    const val KEY_MANUAL_BLUR = "sc_manual_blur"
    const val KEY_SUPPRESS_SIM_SUCCESS = "sc_suppress_sim_success"
    const val KEY_DISABLE_OFFLINE_CONFIG = "sc_disable_offline_config"

    // Security center: battery readings and power saving behavior.
    const val KEY_BATTERY_TEMPERATURE = "sc_battery_temperature"
    const val KEY_TEMPERATURE_DECIMALS = "sc_temperature_decimals"
    const val KEY_TEMPERATURE_INTERVAL = "sc_temperature_interval"
    const val DEFAULT_TEMPERATURE_DECIMALS = 1
    const val DEFAULT_TEMPERATURE_INTERVAL = 1
    val TEMPERATURE_INTERVAL_MS = longArrayOf(1_000L, 2_000L, 5_000L, 10_000L)

    const val KEY_MORE_BATTERY_INFO = "sc_more_battery_info"
    const val KEY_INFO_CYCLE_COUNT = "sc_info_cycle_count"
    const val KEY_INFO_DESIGN_CAPACITY = "sc_info_design_capacity"
    const val KEY_INFO_FULL_CAPACITY = "sc_info_full_capacity"
    const val KEY_INFO_CURRENT = "sc_info_current"
    const val KEY_INFO_VOLTAGE = "sc_info_voltage"
    const val KEY_INFO_HEALTH = "sc_info_health"
    val MORE_INFO_KEYS = listOf(
        KEY_INFO_CYCLE_COUNT, KEY_INFO_DESIGN_CAPACITY, KEY_INFO_FULL_CAPACITY, KEY_INFO_HEALTH,
        KEY_INFO_CURRENT, KEY_INFO_VOLTAGE,
    )

    const val KEY_DETAILED_USAGE = "sc_detailed_usage"
    const val KEY_WIRELESS_TOP_SPEED = "sc_wireless_top_speed"
    const val KEY_SAVER_KEEP_HAPTIC = "sc_saver_keep_haptic"
    const val KEY_SAVER_KEEP_REFRESH = "sc_saver_keep_refresh"

    // Portal (传送门): link opening, global search, copy, recommendation cards and gestures.
    const val PORTAL_PACKAGE = "com.miui.contentextension"
    const val KEY_PORTAL_BROWSER_MODE = "portal_browser_mode"
    const val KEY_PORTAL_SEARCH_ENGINE = "portal_search_engine"
    const val KEY_PORTAL_SEARCH_URL = "portal_search_url"
    const val KEY_PORTAL_COPY_TRIM = "portal_copy_trim"
    const val KEY_PORTAL_HIDE_COMMERCIAL = "portal_hide_commercial"
    const val KEY_PORTAL_DOUBLE_PRESS = "portal_double_press"
    const val KEY_PORTAL_CLIPBOARD_MODE = "portal_clipboard_mode"
    const val KEY_PORTAL_TEXT_EASY = "portal_text_easy"
    const val KEY_PORTAL_LONG_PRESS = "portal_long_press"
    const val KEY_PORTAL_STATION = "portal_station"

    /** Replacement templates for the portal global-search button; null keeps the stock intent. */
    val PORTAL_SEARCH_TEMPLATES = listOf(
        null,
        "https://www.bing.com/search?q=%s",
        "https://www.google.com/search?q=%s",
        "https://www.baidu.com/s?wd=%s",
    )

    /** Custom template index into [PORTAL_SEARCH_TEMPLATES]; the URL itself is [KEY_PORTAL_SEARCH_URL]. */
    val PORTAL_SEARCH_CUSTOM = PORTAL_SEARCH_TEMPLATES.size

    /** A custom search template must be an http(s) URL holding one %s placeholder. */
    val SEARCH_TEMPLATE = Regex("""^https?://\S*%s\S*$""")

    /** Security center switches whose default is on. */
    val SECURITY_TRUE_BY_DEFAULT = setOf(
        KEY_INFO_CYCLE_COUNT, KEY_INFO_DESIGN_CAPACITY, KEY_INFO_FULL_CAPACITY, KEY_INFO_HEALTH,
        KEY_INFO_CURRENT, KEY_INFO_VOLTAGE,
    )

    /** Security center switch and choice keys, excluding the text keys backed by [PORTAL_TEXT_KEYS]. */
    val SECURITY_KEYS = setOf(
        KEY_CLEAN_HOME, KEY_MANUAL_BLUR, KEY_SUPPRESS_SIM_SUCCESS, KEY_DISABLE_OFFLINE_CONFIG,
        KEY_BATTERY_TEMPERATURE, KEY_TEMPERATURE_DECIMALS, KEY_TEMPERATURE_INTERVAL, KEY_MORE_BATTERY_INFO,
        KEY_DETAILED_USAGE, KEY_WIRELESS_TOP_SPEED, KEY_SAVER_KEEP_HAPTIC, KEY_SAVER_KEEP_REFRESH,
    ) + MORE_INFO_KEYS

    val PORTAL_TEXT_KEYS = setOf(KEY_PORTAL_SEARCH_URL)
    val PORTAL_KEYS = setOf(
        KEY_PORTAL_BROWSER_MODE, KEY_PORTAL_SEARCH_ENGINE, KEY_PORTAL_COPY_TRIM,
        KEY_PORTAL_HIDE_COMMERCIAL, KEY_PORTAL_DOUBLE_PRESS, KEY_PORTAL_CLIPBOARD_MODE,
        KEY_PORTAL_TEXT_EASY, KEY_PORTAL_LONG_PRESS, KEY_PORTAL_STATION,
    )
    val PORTAL_CHOICE_KEYS = setOf(KEY_PORTAL_BROWSER_MODE, KEY_PORTAL_SEARCH_ENGINE, KEY_PORTAL_CLIPBOARD_MODE)
    val PORTAL_BOOLEAN_KEYS = PORTAL_KEYS - PORTAL_CHOICE_KEYS

    fun booleanDefault(key: String): Boolean = key in SECURITY_TRUE_BY_DEFAULT || key == KEY_PORTAL_STATION

    val SECURITY_CHOICE_KEYS = setOf(KEY_TEMPERATURE_DECIMALS, KEY_TEMPERATURE_INTERVAL)
    val SECURITY_BOOLEAN_KEYS = SECURITY_KEYS - SECURITY_CHOICE_KEYS

    fun intDefault(key: String): Int = when (key) {
        KEY_TEMPERATURE_DECIMALS -> DEFAULT_TEMPERATURE_DECIMALS
        KEY_TEMPERATURE_INTERVAL -> DEFAULT_TEMPERATURE_INTERVAL
        else -> 0
    }

    const val DEFAULT_MAX_PORTRAIT = 50
    const val DEFAULT_MAX_LANDSCAPE = 100
    val LENGTH_RANGE = 10..200

    /** Packages the stock app already supports (R.array.support_barrage_notification_packages). */
    val STOCK_APPS = setOf(
        "com.android.server.telecom",
        "com.android.mms",
        "com.tencent.mm",
        "com.tencent.mobileqq",
        "com.sina.weibo",
        "com.tencent.wework",
        "com.alibaba.android.rimet",
        "com.eg.android.AlipayGphone",
        "com.taobao.taobao",
        "com.ss.android.lark.saxmsa667",
        "com.ss.android.lark.kami",
        "com.ss.android.lark",
        "com.google.android.apps.messaging",
        "com.whatsapp",
        "com.tencent.tim",
    )
}

val SharedPreferences.dataSimOnly get() = getBoolean(Config.KEY_DATA_SIM_ONLY, false)
val SharedPreferences.fullText get() = getBoolean(Config.KEY_FULL_TEXT, true)
val SharedPreferences.limitLength get() = getBoolean(Config.KEY_LIMIT_LENGTH, false)
val SharedPreferences.maxPortrait get() = getInt(Config.KEY_MAX_PORTRAIT, Config.DEFAULT_MAX_PORTRAIT)
val SharedPreferences.maxLandscape get() = getInt(Config.KEY_MAX_LANDSCAPE, Config.DEFAULT_MAX_LANDSCAPE)
val SharedPreferences.steadySpeed get() = getBoolean(Config.KEY_STEADY_SPEED, true)
val SharedPreferences.extraApps: Set<String> get() = getStringSet(Config.KEY_EXTRA_APPS, null).orEmpty()
