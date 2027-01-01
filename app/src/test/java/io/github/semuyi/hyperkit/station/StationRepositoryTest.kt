package io.github.semuyi.hyperkit.station

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StationRepositoryTest {
    @get:Rule val temp = TemporaryFolder()

    private lateinit var root: File
    private var now = System.currentTimeMillis()

    private fun repository() = StationRepository(root) { now }

    private fun sourceFile(name: String = "source.jpg", bytes: ByteArray = byteArrayOf(1, 2, 3, 4)): File =
        File(temp.root, name).apply { writeBytes(bytes) }

    @Before
    fun setUp() {
        root = temp.newFolder("station-root")
    }

    @Test
    fun textItemsAreNewestFirstAndPersistAcrossInstances() {
        val repository = repository()
        val first = repository.addText("第一条")
        now += 1_000
        val second = repository.addText("第二条")
        assertEquals(listOf(second.id, first.id), repository.list().map { it.id })
        assertEquals(StationItem.KIND_TEXT, second.kind)
        assertEquals("第二条", second.text)
        assertEquals(second.text.toByteArray(Charsets.UTF_8).size.toLong(), second.size)

        val reopened = repository()
        assertEquals(listOf(second, first), reopened.list())
    }

    @Test
    fun emptyOrOversizedTextIsRejected() {
        val repository = repository()
        assertThrows(IllegalArgumentException::class.java) { repository.addText("  ") }
        assertThrows(IllegalArgumentException::class.java) {
            repository.addText("x".repeat(StationRepository.MAX_TEXT_CHARS + 1))
        }
        assertTrue(repository.list().isEmpty())
    }

    @Test
    fun imageIsMovedValidatedAndCleanedUpOnDeleteAndClear() {
        val repository = repository()
        val source = sourceFile()
        val image = repository.addImage(source, 320, 240)
        assertEquals(StationItem.KIND_IMAGE, image.kind)
        assertEquals(320, image.width)
        assertEquals(240, image.height)
        assertEquals(4L, image.size)
        assertFalse("source must be consumed", source.exists())
        assertTrue(repository.imageFile(image).isFile)
        assertEquals(4L, repository.imageFile(image).length())

        assertTrue(repository.delete(image.id))
        assertFalse(repository.imageFile(image).isFile)
        assertFalse(repository.delete(image.id))
        assertFalse(repository.delete("missing"))

        val second = repository.addImage(sourceFile("second.jpg"), 10, 20)
        repository.addText("keep")
        repository.clear()
        assertTrue(repository.list().isEmpty())
        assertFalse(repository.imageFile(second).isFile)
    }

    @Test
    fun invalidImageDimensionsAndMissingFilesAreRejected() {
        val repository = repository()
        val source = sourceFile()
        assertThrows(IllegalArgumentException::class.java) { repository.addImage(source, 0, 100) }
        assertThrows(IllegalArgumentException::class.java) { repository.addImage(source, 16_385, 100) }
        assertThrows(IllegalArgumentException::class.java) { repository.addImage(source, 10_000, 10_001) }
        assertTrue("rejected image must leave its source untouched", source.exists())
        assertThrows(IllegalArgumentException::class.java) { repository.addImage(File(temp.root, "gone.jpg"), 10, 10) }
        assertTrue(repository.list().isEmpty())
    }

    @Test
    fun retentionRemovesExpiredItemsAndTheirImages() {
        val repository = repository()
        val oldImage = repository.addImage(sourceFile(), 8, 8)
        val oldText = repository.addText("expired")
        val oldFile = repository.imageFile(oldImage)
        assertTrue(oldFile.isFile)

        now += StationRepository.RETENTION_MS + 1
        val fresh = repository.addText("fresh")
        assertEquals(listOf(fresh.id), repository.list().map { it.id })
        assertFalse(oldFile.exists())
        assertNull(repository.list().firstOrNull { it.id == oldText.id })

        now += StationRepository.RETENTION_MS
        assertEquals("exactly 30 days is still kept", listOf(fresh.id), repository.list().map { it.id })
        now += 1
        assertTrue(repository.list().isEmpty())
    }

    @Test
    fun itemCapDropsOldestEntriesAndImageFiles() {
        val repository = repository()
        val oldestImage = repository.addImage(sourceFile(), 16, 16)
        val oldestFile = repository.imageFile(oldestImage)
        repeat(StationRepository.MAX_ITEMS) { index ->
            now += 1
            repository.addText("item-$index")
        }
        val items = repository.list()
        assertEquals(StationRepository.MAX_ITEMS, items.size)
        assertNull(items.firstOrNull { it.id == oldestImage.id })
        assertFalse(oldestFile.exists())
        assertEquals("item-98", items.first().text)
        assertTrue(items.any { it.text == "item-0" })
    }

    @Test
    fun listRemovesOrphanFilesAndEntriesWhoseImageDisappeared() {
        val repository = repository()
        val image = repository.addImage(sourceFile(), 10, 10)
        val orphan = File(root, "images/orphan.jpg").apply { writeBytes(byteArrayOf(9)) }
        assertTrue(orphan.isFile)
        assertEquals(listOf(image.id), repository.list().map { it.id })
        assertFalse("orphan file must be removed", orphan.exists())

        assertTrue(repository.imageFile(image).delete())
        assertTrue(repository.list().isEmpty())
        assertTrue("stale metadata must be rewritten", repository.list().isEmpty())
    }

    @Test
    fun corruptIndexIsTreatedAsEmptyAndOverwritten() {
        root.mkdirs()
        File(root, "index.json").writeText("{not json")
        val image = File(root, "images/keep.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3))
        }
        val repository = repository()
        assertTrue(repository.list().isEmpty())
        assertTrue("reading a corrupt index must not delete stored images", image.isFile)
        val item = repository.addText("recovered")
        assertEquals(listOf(item.id), repository.list().map { it.id })
    }

    @Test
    fun invalidStoredEntriesAreDropped() {
        root.mkdirs()
        File(root, "index.json").writeText(
            """{"version":1,"items":[{"id":"bad/id","kind":"text","createdAt":$now,"text":"x"},""" +
                """{"id":"badkind","kind":"unknown","createdAt":$now},{"id":"ok","kind":"text","createdAt":$now,"text":"valid"}]}""",
        )
        val repository = repository()
        assertEquals(listOf("valid"), repository.list().map { it.text })
    }

    @Test
    fun wordJoiningMatchesPortalSpacingRules() {
        assertEquals("", joinStationWords(emptyList()))
        assertEquals("a b", joinStationWords(listOf(StationWord("a", false), StationWord("b", false))))
        assertEquals("1 2", joinStationWords(listOf(StationWord("1", false), StationWord("2", false))))
        assertEquals("中a", joinStationWords(listOf(StationWord("中", false), StationWord("a", false))))
        assertEquals("a中", joinStationWords(listOf(StationWord("a", false), StationWord("中", false))))
        assertEquals("中文", joinStationWords(listOf(StationWord("中", false), StationWord("文", false))))
        assertEquals(
            "中 文",
            joinStationWords(listOf(StationWord("中", true), StationWord("文", false))),
        )
        assertEquals(
            "word next",
            joinStationWords(listOf(StationWord("word", true), StationWord("next", false))),
        )
        assertEquals(
            "abcd",
            joinStationWords(listOf(StationWord("ab", false), StationWord("cd", false))),
        )
        assertEquals(
            "a c",
            joinStationWords(
                listOf(StationWord("a", false), StationWord("b", false), StationWord("c", false)),
                booleanArrayOf(true, false, true),
            ),
        )
        assertEquals(
            "",
            joinStationWords(
                listOf(StationWord("a", false)),
                booleanArrayOf(false),
            ),
        )
    }

    @Test
    fun providerAllowlistAcceptsOnlySelfAndPortal() {
        assertTrue(isAllowedStationCaller(10_001, 10_001, null))
        assertTrue(isAllowedStationCaller(10_002, 10_001, 10_002))
        assertFalse(isAllowedStationCaller(10_003, 10_001, 10_002))
        assertFalse(isAllowedStationCaller(10_002, 10_001, null))
    }
}
