package io.github.semuyi.hyperkit.station

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import io.github.semuyi.hyperkit.config.Config
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/** Receives station items from the portal process and from the station page itself. */
class StationProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val context = context ?: return result(false, error = "no_context")
        if (!callerAllowed(context)) return result(false, error = "forbidden")
        return try {
            when (method) {
                StationContract.METHOD_SAVE_TEXT -> saveText(context, extras)
                StationContract.METHOD_SAVE_IMAGE -> saveImage(context, extras)
                else -> result(false, error = "unknown_method")
            }
        } catch (error: Throwable) {
            result(false, error = error.message ?: error.javaClass.simpleName)
        }
    }

    private fun saveText(context: Context, extras: Bundle?): Bundle {
        val text = extras?.getString(StationContract.EXTRA_TEXT).orEmpty()
        if (text.isBlank()) return result(false, error = "empty_text")
        val item = StationRepository.forContext(context).addText(text)
        return result(true, id = item.id)
    }

    private fun saveImage(context: Context, extras: Bundle?): Bundle {
        val descriptor = extras?.getParcelable(StationContract.EXTRA_PFD, ParcelFileDescriptor::class.java)
            ?: return result(false, error = "missing_pfd")
        val temp = File.createTempFile("station-", ".jpg", context.cacheDir)
        try {
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
                copyLimited(input, temp, StationRepository.MAX_IMAGE_BYTES)
            }
            if (!hasJpegSignature(temp)) return result(false, error = "invalid_image")
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.absolutePath, options)
            StationImageRules.validate(options.outWidth, options.outHeight)?.let {
                return result(false, error = it)
            }
            val item = StationRepository.forContext(context).addImage(temp, options.outWidth, options.outHeight)
            return result(true, id = item.id)
        } finally {
            temp.delete()
        }
    }

    private fun hasJpegSignature(file: File): Boolean = runCatching {
        file.inputStream().use { input ->
            val header = ByteArray(3)
            input.read(header) == 3 &&
                header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
        }
    }.getOrDefault(false)

    private fun copyLimited(input: InputStream, target: File, limit: Int) {
        var total = 0L
        val buffer = ByteArray(64 * 1024)
        FileOutputStream(target).use { out ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                require(total <= limit) { "image_too_large" }
                out.write(buffer, 0, read)
            }
        }
        require(total > 0L) { "empty_image" }
    }

    private fun callerAllowed(context: Context): Boolean {
        val portalUid = runCatching {
            context.packageManager.getApplicationInfo(Config.PORTAL_PACKAGE, 0).uid
        }.getOrNull()
        return isAllowedStationCaller(Binder.getCallingUid(), Process.myUid(), portalUid)
    }

    private fun result(ok: Boolean, id: String? = null, error: String? = null) = Bundle().apply {
        putBoolean(StationContract.RESULT_OK, ok)
        if (id != null) putString(StationContract.RESULT_ID, id)
        if (error != null) putString(StationContract.RESULT_ERROR, error)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}

internal fun isAllowedStationCaller(callingUid: Int, selfUid: Int, portalUid: Int?): Boolean =
    callingUid == selfUid || (portalUid != null && callingUid == portalUid)
