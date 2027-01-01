package io.github.semuyi.hyperkit.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Environment
import android.provider.MediaStore
import android.view.ViewTreeObserver
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.station.StationContract
import io.github.semuyi.hyperkit.station.StationItem
import io.github.semuyi.hyperkit.station.StationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Clear
import top.yukonga.miuix.kmp.icon.symbol.NoContent
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Station page shared by the Portal entry, quick settings tile, launcher shortcut and capture pill.
 * It works without an active module connection because the repository lives in app storage.
 */
@Composable
internal fun StationScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val stationLabel = stringResource(R.string.station)
    val shareLabel = stringResource(R.string.station_share)
    val repository = remember(context) { StationRepository.forContext(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<StationItem>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var previewId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var showClear by rememberSaveable { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            val next = withContext(Dispatchers.IO) {
                runCatching { repository.list() }.getOrDefault(emptyList())
            }
            items = next
            loaded = true
            if (previewId != null && next.none { it.id == previewId }) previewId = null
            if (deleteId != null && next.none { it.id == deleteId }) deleteId = null
        }
    }

    LaunchedEffect(Unit) { reload() }
    DisposableEffect(view) {
        val listener = ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            if (focused) reload()
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose {
            try {
                view.viewTreeObserver.removeOnWindowFocusChangeListener(listener)
            } catch (_: Throwable) {
            }
        }
    }

    fun deleteItem(item: StationItem) {
        deleteId = null
        if (previewId == item.id) previewId = null
        scope.launch {
            val next = withContext(Dispatchers.IO) {
                try {
                    repository.delete(item.id)
                } catch (_: Throwable) {
                }
                runCatching { repository.list() }.getOrDefault(emptyList())
            }
            items = next
        }
    }

    fun clearAll() {
        showClear = false
        previewId = null
        deleteId = null
        scope.launch {
            val next = withContext(Dispatchers.IO) {
                try {
                    repository.clear()
                } catch (_: Throwable) {
                }
                runCatching { repository.list() }.getOrDefault(emptyList())
            }
            items = next
        }
    }

    fun copyText(item: StationItem) {
        val ok = runCatching {
            val clipboard = context.getSystemService(ClipboardManager::class.java) ?: error("no_clipboard")
            clipboard.setPrimaryClip(ClipData.newPlainText(stationLabel, item.text))
        }.isSuccess
        Toast.makeText(
            context,
            if (ok) R.string.station_copied else R.string.station_copy_failed,
            Toast.LENGTH_SHORT,
        ).show()
    }

    fun shareImage(item: StationItem) {
        val started = runCatching {
            val file = repository.imageFile(item)
            if (!file.isFile) error("missing_image")
            val uri = FileProvider.getUriForFile(context, StationContract.fileAuthority, file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(send, shareLabel).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
        }.isSuccess
        if (!started) Toast.makeText(context, R.string.station_share_failed, Toast.LENGTH_SHORT).show()
    }

    fun shareText(item: StationItem) {
        val started = runCatching {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, item.text)
            }
            context.startActivity(Intent.createChooser(send, shareLabel))
        }.isSuccess
        if (!started) Toast.makeText(context, R.string.station_share_failed, Toast.LENGTH_SHORT).show()
    }

    fun exportImage(item: StationItem) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { exportStationImage(context, repository.imageFile(item), item) }.isSuccess
            }
            Toast.makeText(
                context,
                if (ok) R.string.station_export_done else R.string.station_export_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val images = remember(items) { items.filter { it.isImage } }
    val imageRows = remember(images) { images.chunked(2) }
    val texts = remember(items) { items.filter { it.isText } }
    val preview = previewId?.let { id -> items.firstOrNull { it.id == id && it.isImage } }
    val pendingDelete = deleteId?.let { id -> items.firstOrNull { it.id == id } }

    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberLayerBackdrop()

    Scaffold(
        contentWindowInsets = safeInsets,
        topBar = {
            GlassTopAppBar(
                title = stringResource(R.string.station),
                isContentScrolled = listState.canScrollBackward,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                progressiveBlur = true,
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (items.isNotEmpty()) {
                        BarButton(MiuixIcons.Symbol.Clear, stringResource(R.string.station_clear)) {
                            showClear = true
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.surface)
                .pageScroll(scrollBehavior)
                .consumeWindowInsets(padding),
            contentPadding = padding.pagePadding(top = 8.dp),
            overscrollEffect = null,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "tabs") {
                TabRow(
                    tabs = listOf(
                        stringResource(R.string.station_tab_images),
                        stringResource(R.string.station_tab_texts),
                    ),
                    selectedTabIndex = tab,
                    onTabSelected = { tab = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }
            item(key = "meta") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)) {
                    Text(
                        text = pluralStringResource(R.plurals.station_count, items.size, items.size),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        text = stringResource(R.string.station_retention_hint),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            if (loaded && items.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 72.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.NoContent),
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Text(
                            text = stringResource(R.string.station_empty),
                            style = MiuixTheme.textStyles.headline2,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.station_empty_hint),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else if (tab == 0) {
                if (images.isEmpty()) {
                    if (loaded) {
                        item(key = "no_images") { EmptyTabMessage(stringResource(R.string.station_no_images)) }
                    }
                } else {
                    items(imageRows, key = { row -> "img-" + row.joinToString("-") { it.id } }) { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            row.forEach { item ->
                                ImageCard(
                                    item = item,
                                    file = repository.imageFile(item),
                                    modifier = Modifier.weight(1f),
                                    onClick = { previewId = item.id },
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            } else {
                if (texts.isEmpty()) {
                    if (loaded) {
                        item(key = "no_texts") { EmptyTabMessage(stringResource(R.string.station_no_texts)) }
                    }
                } else {
                    items(texts, key = { "text-" + it.id }) { item ->
                        TextCard(
                            item = item,
                            modifier = Modifier.padding(horizontal = 12.dp),
                            onCopy = { copyText(item) },
                            onShare = { shareText(item) },
                            onDelete = { deleteId = item.id },
                        )
                    }
                }
            }
        }
    }

    GlassDialog(
        show = preview != null,
        onDismissRequest = { previewId = null },
        onDismissFinished = { },
        backdrop = LocalPageBackdrop.current,
        title = stringResource(R.string.station_preview),
    ) {
        val item = preview ?: return@GlassDialog
        val bitmap by produceState<ImageBitmap?>(null, item.id) {
            value = withContext(Dispatchers.IO) {
                decodeStationBitmap(repository.imageFile(item), 1600)
            }
        }
        val description = stringResource(R.string.station_image_desc, formatStationTime(item.createdAt))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier.fillMaxWidth().height(240.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap!!,
                        contentDescription = description,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.station_image_missing),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassDialogButton(
                    onClick = { shareImage(item) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.station_share), style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    onClick = { exportImage(item) },
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Primary,
                ) {
                    Text(stringResource(R.string.station_export), style = MiuixTheme.textStyles.button)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassDialogButton(
                    onClick = {
                        previewId = null
                        deleteId = item.id
                    },
                    modifier = Modifier.weight(1f),
                    role = GlassDialogButtonRole.Destructive,
                ) {
                    Text(stringResource(R.string.station_delete), style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    onClick = { previewId = null },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.station_close), style = MiuixTheme.textStyles.button)
                }
            }
        }
    }

    GlassDialog(
        show = pendingDelete != null,
        onDismissRequest = { deleteId = null },
        onDismissFinished = { },
        backdrop = LocalPageBackdrop.current,
        title = stringResource(R.string.station_delete_confirm_title),
        summary = stringResource(R.string.station_delete_confirm_summary),
    ) {
        val item = pendingDelete ?: return@GlassDialog
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassDialogButton(
                onClick = { deleteId = null },
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.cancel), style = MiuixTheme.textStyles.button)
            }
            GlassDialogButton(
                onClick = { deleteItem(item) },
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Destructive,
            ) {
                Text(stringResource(R.string.station_delete), style = MiuixTheme.textStyles.button)
            }
        }
    }

    GlassDialog(
        show = showClear,
        onDismissRequest = { showClear = false },
        onDismissFinished = { },
        backdrop = LocalPageBackdrop.current,
        title = stringResource(R.string.station_clear_confirm_title),
        summary = pluralStringResource(R.plurals.station_clear_confirm_summary, items.size, items.size),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassDialogButton(
                onClick = { showClear = false },
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.cancel), style = MiuixTheme.textStyles.button)
            }
            GlassDialogButton(
                onClick = { clearAll() },
                modifier = Modifier.weight(1f),
                role = GlassDialogButtonRole.Destructive,
            ) {
                Text(stringResource(R.string.station_clear_confirm_action), style = MiuixTheme.textStyles.button)
            }
        }
    }
}

@Composable
private fun EmptyTabMessage(text: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = text, style = MiuixTheme.textStyles.body1, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable
private fun ImageCard(
    item: StationItem,
    file: File,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val description = stringResource(R.string.station_image_desc, formatStationTime(item.createdAt))
    val bitmap by produceState<ImageBitmap?>(null, file.absolutePath) {
        value = withContext(Dispatchers.IO) { decodeStationBitmap(file, 600) }
    }
    Card(
        modifier = modifier,
        insideMargin = PaddingValues(0.dp),
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(MiuixTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = description,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.NoContent),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        text = stringResource(R.string.station_image_missing),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = formatStationTime(item.createdAt),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${item.width} × ${item.height}",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TextCard(
    item: StationItem,
    modifier: Modifier = Modifier,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = modifier,
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = item.text,
            style = MiuixTheme.textStyles.body1,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 6,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = formatStationTime(item.createdAt),
            modifier = Modifier.padding(top = 6.dp),
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TextButton(text = stringResource(R.string.station_copy), onClick = onCopy, modifier = Modifier.weight(1f))
            TextButton(text = stringResource(R.string.station_share), onClick = onShare, modifier = Modifier.weight(1f))
            TextButton(text = stringResource(R.string.station_delete), onClick = onDelete, modifier = Modifier.weight(1f))
        }
    }
}

private fun decodeStationBitmap(file: File, maxSize: Int): ImageBitmap? = runCatching {
    if (!file.isFile) return@runCatching null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxSize || bounds.outHeight / (sample * 2) >= maxSize) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    BitmapFactory.decodeFile(file.absolutePath, options)?.asImageBitmap()
}.getOrNull()

private fun exportStationImage(context: Context, file: File, item: StationItem) {
    if (!file.isFile) error("missing_image")
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "HyperKit_${item.id.take(8)}_${System.currentTimeMillis()}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/HyperKit")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("insert_failed")
    try {
        val output = resolver.openOutputStream(uri) ?: error("open_failed")
        output.use { target ->
            file.inputStream().use { input -> input.copyTo(target) }
        }
        val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        resolver.update(uri, done, null, null)
    } catch (error: Throwable) {
        try {
            resolver.delete(uri, null, null)
        } catch (_: Throwable) {
        }
        throw error
    }
}

private fun formatStationTime(time: Long): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(time))
