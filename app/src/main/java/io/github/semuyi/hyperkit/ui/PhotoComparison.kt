package io.github.semuyi.hyperkit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/** A normalized focal point is shared even when the two files have different resolutions. */
internal data class PhotoTransform(val zoom: Float = 1f, val x: Float = .5f, val y: Float = .5f) {
    private fun fit(image: IntSize, view: IntSize) =
        minOf(view.width.toFloat() / image.width, view.height.toFloat() / image.height)

    private fun constrain(center: Float, viewport: Int, extent: Float): Float {
        val half = minOf(.5f, viewport / (2f * extent))
        return center.coerceIn(half, 1 - half)
    }

    fun drag(image: IntSize, view: IntSize, point: Offset, pan: Offset, factor: Float): PhotoTransform {
        val next = (zoom * factor).coerceIn(1f, 8f)
        if (next == 1f) return PhotoTransform()
        val fit = fit(image, view)
        fun axis(center: Float, screen: Int, length: Int, anchor: Float, move: Float): Float {
            val before = length * fit * zoom
            val after = length * fit * next
            val relative = anchor - screen * .5f
            val pixel = constrain(center, screen, before) + relative / before
            return constrain(pixel - (relative + move) / after, screen, after)
        }
        return PhotoTransform(
            next,
            axis(x, view.width, image.width, point.x, pan.x),
            axis(y, view.height, image.height, point.y, pan.y),
        )
    }

    fun destination(image: IntSize, view: IntSize): Pair<IntOffset, IntSize> {
        val scale = fit(image, view) * zoom
        val width = image.width * scale
        val height = image.height * scale
        val offset = IntOffset(
            (view.width * .5f - constrain(x, view.width, width) * width).roundToInt(),
            (view.height * .5f - constrain(y, view.height, height) * height).roundToInt(),
        )
        return offset to IntSize(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1))
    }
}

@Composable
internal fun PhotoComparison(images: List<ImageBitmap>, back: () -> Unit) {
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var x by rememberSaveable { mutableFloatStateOf(.5f) }
    var y by rememberSaveable { mutableFloatStateOf(.5f) }
    val current = PhotoTransform(zoom, x, y)
    val backdrop = rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
    fun update(next: PhotoTransform) { zoom = next.zoom; x = next.x; y = next.y }
    Scaffold(
        contentWindowInsets = safeInsets,
        topBar = {
            GlassTopAppBar(
                title = stringResource(R.string.photo_compare),
                navigationIcon = { BackButton(back) }, expandable = false,
                backdrop = backdrop, isContentScrolled = false,
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().layerBackdrop(backdrop).background(MiuixTheme.colorScheme.surface)
                .padding(padding).consumeWindowInsets(padding),
        ) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                if (maxWidth > maxHeight) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        images.forEachIndexed { i, image ->
                            PhotoPane(i, image, current, ::update, Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        images.forEachIndexed { i, image ->
                            PhotoPane(i, image, current, ::update, Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                }
            }
            TextButton(
                text = stringResource(R.string.photo_reset) + "  ·  ${(zoom * 100).roundToInt()}%",
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                enabled = zoom != 1f, onClick = { update(PhotoTransform()) },
            )
        }
    }
}

@Composable
private fun PhotoPane(index: Int, image: ImageBitmap, state: PhotoTransform, update: (PhotoTransform) -> Unit, modifier: Modifier) {
    val latest by rememberUpdatedState(state)
    val dimensions = IntSize(image.width, image.height)
    val description = stringResource(R.string.photo_number, index + 1)
    val zoomIn = stringResource(R.string.photo_zoom_in)
    val zoomOut = stringResource(R.string.photo_zoom_out)
    Canvas(
        modifier.clipToBounds()
            .semantics {
                contentDescription = description
                customActions = listOf(
                    CustomAccessibilityAction(zoomIn) { update(state.copy(zoom = (state.zoom * 2).coerceAtMost(8f))); true },
                    CustomAccessibilityAction(zoomOut) {
                        update(if (state.zoom <= 2f) PhotoTransform() else state.copy(zoom = state.zoom / 2))
                        true
                    },
                )
            }
            .pointerInput(image) {
                detectTapGestures(onDoubleTap = { point ->
                    update(if (latest.zoom > 1f) PhotoTransform() else latest.drag(dimensions, size, point, Offset.Zero, 2.5f))
                })
            }
            .pointerInput(image) {
                detectTransformGestures { point, pan, factor, _ ->
                    update(latest.drag(dimensions, size, point, pan, factor))
                }
            },
    ) {
        val (offset, extent) = state.destination(dimensions, IntSize(size.width.roundToInt(), size.height.roundToInt()))
        drawImage(image, dstOffset = offset, dstSize = extent, filterQuality = FilterQuality.Medium)
    }
}
