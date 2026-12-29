package io.github.semuyi.hyperkit.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import top.yukonga.miuix.kmp.preference.ArrowPreference

@Composable
internal fun GalleryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val single = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) context.openPhotos(listOf(uri))
    }
    val pair = rememberLauncherForActivityResult(PickMultipleVisualMedia(2)) { photos ->
        if (photos.isEmpty()) return@rememberLauncherForActivityResult
        if (photos.distinct().size != 2 || photos.size != 2) {
            Toast.makeText(context, R.string.photo_pick_pair, Toast.LENGTH_SHORT).show()
        } else context.openPhotos(photos)
    }
    PreferenceScreen(stringResource(R.string.gallery), onBack) {
        Section(stringResource(R.string.section_features), 0.dp) {
            ArrowPreference(
                modifier = searchAnchor(R.string.photo_compare),
                title = stringResource(R.string.photo_compare),
                summary = stringResource(R.string.photo_compare_select),
                onClick = { pair.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
            )
            ArrowPreference(
                modifier = searchAnchor(R.string.photo_exif),
                title = stringResource(R.string.photo_exif),
                onClick = { single.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
            )
        }
    }
}

private fun Context.openPhotos(photos: List<Uri>) {
    val intent = Intent(this, PhotoActivity::class.java).apply {
        action = if (photos.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE
        type = "image/*"
        clipData = ClipData.newRawUri(null, photos.first()).apply {
            photos.drop(1).forEach { addItem(ClipData.Item(it)) }
        }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(intent)
}
