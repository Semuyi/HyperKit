package io.github.semuyi.hyperkit.config

import android.content.SharedPreferences

/** Settings shared between the settings app (read/write) and the hooked process (read-only). */
object Config {
    const val GROUP = "config"
    const val BARRAGE_PACKAGE = "com.xiaomi.barrage"
    const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    const val GALLERY_PACKAGE = "com.miui.gallery"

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
