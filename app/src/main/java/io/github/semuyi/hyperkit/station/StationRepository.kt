package io.github.semuyi.hyperkit.station

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

@Serializable
private data class StationIndex(val version: Int = 1, val items: List<StationItem> = emptyList())

/**
 * App-private station storage shared by the provider (portal capture) and the station page.
 * Every access is serialized by a process-wide lock and metadata is replaced atomically.
 */
internal class StationRepository(
    private val root: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val indexFile = File(root, "index.json")
    private val images = File(root, "images")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun list(): List<StationItem> = synchronized(LOCK) {
        val (items, dirty) = loadValid(clock())
        if (dirty) write(items)
        items
    }

    fun addText(text: String): StationItem {
        require(text.isNotBlank()) { "empty_text" }
        require(text.length <= MAX_TEXT_CHARS) { "text_too_long" }
        synchronized(LOCK) {
            val now = clock()
            val (current, _) = loadValid(now)
            val item = StationItem(
                id = newId(),
                kind = StationItem.KIND_TEXT,
                createdAt = now,
                text = text,
                size = text.toByteArray(Charsets.UTF_8).size.toLong(),
            )
            val next = (listOf(item) + current).take(MAX_ITEMS)
            write(next)
            removeDroppedFiles(current, next)
            return item
        }
    }

    /** Moves a validated JPEG into station storage. The source file is removed afterwards. */
    fun addImage(source: File, width: Int, height: Int): StationItem {
        require(StationImageRules.validate(width, height) == null) { "invalid_image" }
        require(source.isFile) { "missing_image" }
        val size = source.length()
        require(size in 1..MAX_IMAGE_BYTES.toLong()) { "image_too_large" }
        synchronized(LOCK) {
            images.mkdirs()
            val now = clock()
            val (current, _) = loadValid(now)
            val id = newId()
            val dest = File(images, "$id.jpg")
            try {
                source.inputStream().use { input -> FileOutputStream(dest).use { input.copyTo(it) } }
            } catch (error: Throwable) {
                dest.delete()
                throw error
            }
            val item = StationItem(
                id = id,
                kind = StationItem.KIND_IMAGE,
                createdAt = now,
                width = width,
                height = height,
                size = size,
            )
            val next = (listOf(item) + current).take(MAX_ITEMS)
            try {
                write(next)
            } catch (error: Throwable) {
                dest.delete()
                throw error
            }
            removeDroppedFiles(current, next)
            source.delete()
            return item
        }
    }

    fun delete(id: String): Boolean = synchronized(LOCK) {
        val (current, _) = loadValid(clock())
        val target = current.firstOrNull { it.id == id } ?: return false
        val next = current.filterNot { it.id == id }
        write(next)
        removeDroppedFiles(current, next)
        true
    }

    fun clear() = synchronized(LOCK) {
        write(emptyList())
        images.listFiles()?.forEach { it.delete() }
    }

    /** The JPEG backing an image item; the file lives under `files/station/images`. */
    fun imageFile(item: StationItem): File = File(images, "${item.id}.jpg")

    private fun newId(): String = UUID.randomUUID().toString()

    private fun loadValid(now: Long): Pair<List<StationItem>, Boolean> {
        // A damaged or unreadable index must not make every image look like an orphan.
        val raw = readIndex() ?: return Pair(emptyList(), false)
        var dirty = false
        val kept = mutableListOf<StationItem>()
        val seen = mutableSetOf<String>()
        for (item in raw) {
            if (!ID_PATTERN.matches(item.id) || !seen.add(item.id)) {
                dirty = true
                continue
            }
            if (now - item.createdAt > RETENTION_MS) {
                dirty = true
                continue
            }
            if (!item.isImage && !item.isText) {
                dirty = true
                continue
            }
            if (item.isImage && (!imageFile(item).isFile || item.width <= 0 || item.height <= 0)) {
                dirty = true
                continue
            }
            kept += item
        }
        val limited = kept.sortedByDescending { it.createdAt }.take(MAX_ITEMS)
        if (limited.size != kept.size) dirty = true
        val referenced = limited.filter { it.isImage }.map { imageFile(it).name }.toSet()
        images.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in referenced) file.delete()
        }
        return limited to dirty
    }

    private fun readIndex(): List<StationItem>? {
        if (!indexFile.isFile) return emptyList()
        return runCatching { json.decodeFromString<StationIndex>(indexFile.readText()).items }.getOrNull()
    }

    private fun write(items: List<StationItem>) {
        root.mkdirs()
        images.mkdirs()
        val tmp = File(root, "index.json.tmp")
        val bytes = json.encodeToString(StationIndex(version = 1, items = items)).toByteArray(Charsets.UTF_8)
        FileOutputStream(tmp).use { out ->
            out.write(bytes)
            out.fd.sync()
        }
        try {
            Files.move(
                tmp.toPath(), indexFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: Exception) {
            Files.move(tmp.toPath(), indexFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun removeDroppedFiles(current: List<StationItem>, next: List<StationItem>) {
        val kept = next.mapTo(mutableSetOf()) { it.id }
        for (item in current) {
            if (item.id !in kept && item.isImage) imageFile(item).delete()
        }
    }

    companion object {
        const val MAX_ITEMS = 99
        const val RETENTION_MS = 30L * 24 * 60 * 60 * 1000
        const val MAX_IMAGE_BYTES = 20 * 1024 * 1024
        const val MAX_TEXT_CHARS = 100_000
        private val ID_PATTERN = Regex("[A-Za-z0-9-]{1,64}")
        private val LOCK = Any()

        fun forContext(context: Context): StationRepository =
            StationRepository(File(context.filesDir, "station"))
    }
}

/** Guards against decompression bombs before a captured image is stored. */
internal object StationImageRules {
    const val MAX_DIMENSION = 16_384
    const val MAX_PIXELS = 100_000_000L

    fun validate(width: Int, height: Int): String? = when {
        width <= 0 || height <= 0 -> "invalid_image"
        width > MAX_DIMENSION || height > MAX_DIMENSION -> "invalid_image"
        width.toLong() * height > MAX_PIXELS -> "invalid_image"
        else -> null
    }
}
