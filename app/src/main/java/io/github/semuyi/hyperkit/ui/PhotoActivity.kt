package io.github.semuyi.hyperkit.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.preference.CheckboxLocation
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

class PhotoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val photos = runCatching { sharedPhotos(intent) }.getOrDefault(emptyList())
        setKitContent(ModuleSettings(applicationContext)) {
            PageHost(Modifier) { PhotoPage(photos, ::finish) }
        }
    }
}

/** Accept only the one or two selected URIs. Never resolve file paths or scan the media library. */
internal fun sharedPhotos(intent: Intent): List<Uri> {
    if (intent.type?.startsWith("image/") != true) return emptyList()
    val media = when (intent.action) {
        Intent.ACTION_SEND -> intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)?.let { listOf(it) }
        Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else -> return emptyList()
    } ?: intent.clipData?.let { clip ->
        if (clip.itemCount !in 1..2) return emptyList()
        List(clip.itemCount) { clip.getItemAt(it).uri ?: return emptyList() }
    }.orEmpty()
    return media.takeIf { list ->
        list.size in 1..2 && list.distinct().size == list.size &&
            list.all { it.scheme == "content" && !it.authority.isNullOrBlank() }
    }.orEmpty()
}

private data class PhotoData(val bitmaps: List<ImageBitmap>, val fields: List<CameraValue>)

@Composable
private fun PhotoPage(uris: List<Uri>, back: () -> Unit) {
    val context = LocalContext.current
    val loading by produceState<Result<PhotoData>?>(null, uris) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                require(uris.size in 1..2)
                val images = uris.map { context.readPhoto(it, preview = uris.size == 1) }
                val fields = if (uris.size == 1) context.cameraValues(uris.first()) else emptyList()
                PhotoData(images, fields)
            }.onFailure { if (it is CancellationException) throw it }
        }
    }
    val data = loading?.getOrNull()
    if (data != null && data.bitmaps.size == 2) {
        PhotoComparison(data.bitmaps, back)
        return
    }
    val title = when (uris.size) {
        1 -> R.string.photo_exif
        2 -> R.string.photo_compare
        else -> R.string.gallery
    }
    PreferenceScreen(stringResource(title), back) {
        when {
            loading == null -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
            data == null -> BasicComponent(title = stringResource(if (uris.isEmpty()) R.string.photo_limit else R.string.photo_bad))
            else -> {
                GlassCard(Modifier.padding(12.dp).fillMaxWidth()) {
                    Image(data.bitmaps.single(), contentDescription = null, modifier = Modifier.fillMaxWidth().heightIn(max = 235.dp))
                }
                PhotoFields(data.fields)
            }
        }
    }
}

private fun Context.readPhoto(uri: Uri, preview: Boolean): ImageBitmap {
    require(checkUriPermission(uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION) ==
        PackageManager.PERMISSION_GRANTED)
    val source = ImageDecoder.createSource(contentResolver, uri)
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val (w, h) = info.size.run { width to height }
        require(w > 0 && h > 0 && info.mimeType.startsWith("image/"))
        val budget = if (preview) 1_000_000.0 else 4_200_000.0
        val scale = minOf(1.0, sqrt(budget / w / h), 4096.0 / maxOf(w, h))
        if (scale < 1.0) decoder.setTargetSize((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }.asImageBitmap()
}

internal data class CameraValue(val label: Int, val value: String)

private fun Context.cameraValues(uri: Uri) = runCatching {
    checkNotNull(contentResolver.openInputStream(uri)).use { stream ->
        val exif = ExifInterface(stream)
        fun value(tag: String) = exif.getAttributeDouble(tag, Double.NaN)
        cameraValues(
            value(ExifInterface.TAG_FOCAL_LENGTH), value(ExifInterface.TAG_F_NUMBER),
            value(ExifInterface.TAG_EXPOSURE_TIME), exif.getAttributeInt(ExifInterface.TAG_ISO_SPEED_RATINGS, 0),
        )
    }
}.getOrDefault(emptyList())

internal fun cameraValues(focal: Double, aperture: Double, exposure: Double, iso: Int) = buildList {
    fun Double.valid() = isFinite() && this > 0
    fun Double.number() = BigDecimal.valueOf(this).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    if (focal.valid()) add(CameraValue(R.string.photo_focal, "${focal.number()} mm"))
    if (aperture.valid()) add(CameraValue(R.string.photo_fnumber, "f/${aperture.number()}"))
    if (exposure.valid()) {
        val reciprocal = 1 / exposure
        val nearest = reciprocal.roundToInt()
        val speed = if (nearest > 1 && abs(reciprocal - nearest) < .01) "1/$nearest" else exposure.number()
        add(CameraValue(R.string.photo_time, "$speed s"))
    }
    if (iso > 0) add(CameraValue(R.string.photo_iso, "ISO $iso"))
}

internal fun selectedCameraText(values: List<CameraValue>, selected: Int): String =
    values.filterIndexed { index, _ -> selected and (1 shl index) != 0 }.joinToString("  ·  ") { it.value }

@Composable
private fun PhotoFields(values: List<CameraValue>) {
    if (values.isEmpty()) {
        BasicComponent(title = stringResource(R.string.photo_empty))
        return
    }
    val context = LocalContext.current
    val label = stringResource(R.string.photo_meta)
    var selected by rememberSaveable { mutableIntStateOf((1 shl values.size) - 1) }
    fun checked(i: Int) = selected and (1 shl i) != 0
    Section(label, 0.dp) {
        values.forEachIndexed { i, field ->
            val bit = 1 shl i
            CheckboxPreference(
                title = stringResource(field.label), summary = field.value, checked = checked(i),
                checkboxLocation = CheckboxLocation.End,
                onCheckedChange = { selected = if (it) selected or bit else selected and bit.inv() },
            )
        }
    }
    TextButton(
        stringResource(R.string.photo_copy),
        modifier = Modifier.padding(12.dp).fillMaxWidth(),
        enabled = selected != 0,
        colors = ButtonDefaults.textButtonColors(
            color = MiuixTheme.colorScheme.primary, textColor = MiuixTheme.colorScheme.onPrimary,
        ),
        onClick = {
            val content = selectedCameraText(values, selected)
            if (content.isNotEmpty()) context.getSystemService(ClipboardManager::class.java).setPrimaryClip(
                ClipData.newPlainText(label, content),
            )
        },
    )
}
