package io.github.semuyi.hyperkit.station

import android.content.Intent
import android.net.Uri
import io.github.semuyi.hyperkit.BuildConfig

/** Constants shared between the HyperKit app and the portal process hooks. */
internal object StationContract {
    const val ACTION_OPEN_STATION = "io.github.semuyi.hyperkit.action.OPEN_STATION"
    const val MAIN_ACTIVITY = "io.github.semuyi.hyperkit.ui.MainActivity"
    const val AUTHORITY_SUFFIX = ".station"
    const val FILE_AUTHORITY_SUFFIX = ".files"

    const val METHOD_SAVE_IMAGE = "save_image"
    const val METHOD_SAVE_TEXT = "save_text"
    const val EXTRA_PFD = "pfd"
    const val EXTRA_TEXT = "text"
    const val RESULT_OK = "ok"
    const val RESULT_ID = "id"
    const val RESULT_ERROR = "error"

    val authority: String get() = BuildConfig.APPLICATION_ID + AUTHORITY_SUFFIX
    val fileAuthority: String get() = BuildConfig.APPLICATION_ID + FILE_AUTHORITY_SUFFIX

    fun stationUri(): Uri = Uri.Builder().scheme("content").authority(authority).build()

    fun openStationIntent(): Intent = Intent(ACTION_OPEN_STATION)
        .setClassName(BuildConfig.APPLICATION_ID, MAIN_ACTIVITY)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
}
