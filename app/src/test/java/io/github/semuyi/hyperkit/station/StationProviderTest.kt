package io.github.semuyi.hyperkit.station

import android.graphics.Bitmap
import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import io.github.semuyi.hyperkit.config.Config
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as DeviceConfig

@RunWith(RobolectricTestRunner::class)
@DeviceConfig(sdk = [33], qualifiers = "zh-rCN")
class StationProviderTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val repository get() = StationRepository.forContext(context)
    private lateinit var provider: StationProvider

    @Before
    fun setUp() {
        repository.clear()
        provider = Robolectric.buildContentProvider(StationProvider::class.java)
            .create(StationContract.authority)
            .get()
    }

    @Test
    fun textCallsAreValidatedAndStored() {
        val ok = provider.call(
            StationContract.METHOD_SAVE_TEXT,
            null,
            Bundle().apply { putString(StationContract.EXTRA_TEXT, "识屏文字") },
        )
        assertTrue(ok.getBoolean(StationContract.RESULT_OK))
        assertTrue(ok.getString(StationContract.RESULT_ID).isNullOrEmpty().not())
        assertEquals(listOf("识屏文字"), repository.list().map { it.text })

        val blank = provider.call(
            StationContract.METHOD_SAVE_TEXT,
            null,
            Bundle().apply { putString(StationContract.EXTRA_TEXT, "   ") },
        )
        assertFalse(blank.getBoolean(StationContract.RESULT_OK))
        assertEquals("empty_text", blank.getString(StationContract.RESULT_ERROR))

        val missing = provider.call(StationContract.METHOD_SAVE_TEXT, null, null)
        assertFalse(missing.getBoolean(StationContract.RESULT_OK))

        val unknown = provider.call("unknown", null, null)
        assertFalse(unknown.getBoolean(StationContract.RESULT_OK))
        assertEquals(1, repository.list().size)
    }

    @Test
    fun imageCallsRequirePfdAndRejectInvalidContent() {
        val missing = provider.call(StationContract.METHOD_SAVE_IMAGE, null, Bundle())
        assertFalse(missing.getBoolean(StationContract.RESULT_OK))
        assertEquals("missing_pfd", missing.getString(StationContract.RESULT_ERROR))

        val temp = File(context.cacheDir, "invalid-image.jpg").apply { writeText("not an image") }
        try {
            ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                val extras = Bundle().apply { putParcelable(StationContract.EXTRA_PFD, descriptor) }
                val response = provider.call(StationContract.METHOD_SAVE_IMAGE, null, extras)
                assertFalse(response.getBoolean(StationContract.RESULT_OK))
            }
        } finally {
            temp.delete()
        }
        assertTrue(repository.list().isEmpty())
    }

    @Test
    fun validJpegIsAcceptedAndStoredAsImage() {
        val bitmap = Bitmap.createBitmap(6, 4, Bitmap.Config.ARGB_8888)
        val temp = File(context.cacheDir, "valid-image.jpg")
        temp.outputStream().use { out ->
            assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out))
        }
        try {
            ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                val extras = Bundle().apply { putParcelable(StationContract.EXTRA_PFD, descriptor) }
                val response = provider.call(StationContract.METHOD_SAVE_IMAGE, null, extras)
                assertTrue(response.getString(StationContract.RESULT_ERROR), response.getBoolean(StationContract.RESULT_OK))
            }
            val item = repository.list().single()
            assertEquals(StationItem.KIND_IMAGE, item.kind)
            assertEquals(6, item.width)
            assertEquals(4, item.height)
            assertTrue(repository.imageFile(item).isFile)
        } finally {
            temp.delete()
        }
    }

    @Test
    fun stationConfigDefaultsOnAndIsBackedUp() {
        assertTrue(Config.booleanDefault(Config.KEY_PORTAL_STATION))
        assertTrue(Config.KEY_PORTAL_STATION in Config.PORTAL_KEYS)
        assertTrue(Config.KEY_PORTAL_STATION in Config.PORTAL_BOOLEAN_KEYS)
        assertFalse(Config.KEY_PORTAL_STATION in Config.PORTAL_CHOICE_KEYS)
        assertEquals("io.github.semuyi.hyperkit.station", StationContract.stationUri().authority)
        assertEquals("io.github.semuyi.hyperkit.files", StationContract.fileAuthority)
        val open = StationContract.openStationIntent()
        assertEquals(StationContract.ACTION_OPEN_STATION, open.action)
        assertEquals("io.github.semuyi.hyperkit.ui.MainActivity", open.component?.className)
    }
}
