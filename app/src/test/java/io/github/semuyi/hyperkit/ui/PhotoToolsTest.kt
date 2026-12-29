package io.github.semuyi.hyperkit.ui

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PhotoToolsTest {
    @Test fun acceptsOnlyOneOrTwoDistinctSharedContentImages() {
        val first = Uri.parse("content://fixture/1")
        val second = Uri.parse("content://fixture/2")
        fun intent(vararg uri: Uri) = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/jpeg"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uri.toList()))
        }
        assertEquals(listOf(first, second), sharedPhotos(intent(first, second)))
        assertEquals(listOf(first), sharedPhotos(Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            clipData = ClipData.newRawUri(null, first)
        }))
        assertTrue(sharedPhotos(intent(first, first)).isEmpty())
        assertTrue(sharedPhotos(intent(first, second, Uri.parse("content://fixture/3"))).isEmpty())
        assertTrue(sharedPhotos(intent(Uri.parse("file:///fake.jpg"))).isEmpty())
        assertTrue(sharedPhotos(intent(first).setType("text/plain")).isEmpty())
        assertTrue(sharedPhotos(intent(first).setAction(Intent.ACTION_VIEW)).isEmpty())
    }

    @Test fun copyingFollowsOnlyTheCheckedAndPresentExifValues() {
        val values = cameraValues(50.0, 1.8, .008, 200)
        assertEquals("50 mm  ·  f/1.8  ·  1/125 s  ·  ISO 200", selectedCameraText(values, 15))
        assertEquals("f/1.8  ·  ISO 200", selectedCameraText(values, 10))
        assertEquals("", selectedCameraText(values, 0))
        assertEquals("1.5 s", selectedCameraText(cameraValues(Double.NaN, 0.0, 1.5, -1), 1))
        assertTrue(cameraValues(-1.0, Double.POSITIVE_INFINITY, 0.0, 0).isEmpty())
    }

    @Test fun synchronizesTheSameContentAcrossDifferentResolutions() {
        val image = IntSize(1200, 800)
        val bigger = IntSize(3000, 2000)
        val pane = IntSize(600, 400)
        val center = Offset(300f, 200f)
        val shared = PhotoTransform().drag(image, pane, center, Offset.Zero, 2f)
            .drag(bigger, pane, center, Offset(90f, -30f), 1f)
        assertEquals(IntOffset(-210, -230) to IntSize(1200, 800), shared.destination(image, pane))
        assertEquals(shared.destination(image, pane), shared.destination(bigger, pane))
        assertEquals(PhotoTransform(), shared.drag(image, pane, center, Offset.Zero, .1f))
        val bounded = shared.drag(image, pane, center, Offset(30000f, -30000f), 20f)
        assertEquals(8f, bounded.zoom, 0f)
        assertEquals(IntOffset(0, -2800), bounded.destination(bigger, pane).first)
        val fit = PhotoTransform().destination(IntSize(400, 800), pane)
        assertEquals(IntOffset(200, 0) to IntSize(200, 400), fit)
    }
}
