package io.github.semuyi.hyperkit.ui

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.squircle.squircleClip

private const val ICON_SIZE_DP = 40

@Composable
internal fun AppIcon(packageName: String) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) { loadIcon(context, packageName) }
    }
    Box(Modifier.padding(end = 4.dp).size(ICON_SIZE_DP.dp)) {
        icon?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize().squircleClip(10.dp)) }
    }
}

private fun loadIcon(context: Context, packageName: String): ImageBitmap? = runCatching {
    val size = (ICON_SIZE_DP * context.resources.displayMetrics.density).toInt()
    val drawable = try {
        context.packageManager.getApplicationIcon(packageName)
    } catch (_: PackageManager.NameNotFoundException) {
        context.packageManager.defaultActivityIcon
    }
    val bitmap = createBitmap(size, size)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(Canvas(bitmap))
    bitmap.asImageBitmap()
}.getOrNull()
