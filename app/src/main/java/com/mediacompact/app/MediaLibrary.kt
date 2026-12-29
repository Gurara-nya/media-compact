package com.mediacompact.app

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.LruCache
import android.webkit.MimeTypeMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.UUID
import java.security.MessageDigest

internal enum class MediaFilter(val label: String, val mime: String?, val favorites: Boolean = false) {
    All("全部", null), Images("图片", "image/%"), Videos("视频", "video/%"), Audio("音频", "audio/%"),
    Favorites("收藏", null, favorites = true),
}

internal enum class MediaSort(
    val label: String,
    val order: String,
    val reversedLabel: String = label,
    val reversedOrder: String = order,
    val primaryOption: Boolean = true,
) {
    Newest("最新导入", "imported DESC, id DESC", "最早导入", "imported ASC, id ASC"),
    Oldest("最早导入", "imported ASC, id ASC", "最新导入", "imported DESC, id DESC", primaryOption = false),
    Name("名称", "name COLLATE NOCASE ASC, id ASC", "名称 (Z→A)", "name COLLATE NOCASE DESC, id DESC"),
    Largest("文件大小", "bytes DESC, id DESC", "文件最小", "bytes ASC, id ASC"),
    Duration(
        "媒体时长",
        "duration DESC, bytes DESC, id DESC",
        "时长最短",
        "CASE WHEN duration > 0 THEN 0 ELSE 1 END, duration ASC, bytes ASC, id ASC",
    );

    fun orderFor(reversed: Boolean): String = if (reversed) reversedOrder else order
    fun labelFor(reversed: Boolean): String = if (reversed) reversedLabel else label
}

internal data class MediaEntry(
    val id: String,
    val name: String,
    val mime: String,
    val bytes: Long,
    val duration: Long,
    val thumbnail: Boolean,
    val marked: Boolean = false,
    val tags: List<MediaTag> = emptyList(),
    val imported: Long = 0,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    /** Content URI of a file opened straight from the device; null for everything in the vault. */
    val source: String? = null,
    /** Web or Telegram address the user attached, e.g. where the file was downloaded from. */
    val link: String? = null,
    /** Pictures bound to this video as its covers, first one on top; they are shown stacked with the video. */
    val covers: List<String> = emptyList(),
    /** Saved playback position in milliseconds for videos and long audio recordings. */
    val playedMs: Long = 0,
) {
    val video get() = mime.startsWith("video/")
    val audio get() = mime.startsWith("audio/")
    val local get() = source != null

    /** The picture shown for a stacked video: its first cover. */
    val cover: String? get() = covers.firstOrNull()

    /** Whether there is any picture to show in a tile: a stored thumbnail or a cover. */
    val previewable: Boolean get() = thumbnail || covers.isNotEmpty()

    /** Playback progress fraction in `(0, 1)` when partially watched, or `0f` when unstarted or nearly done. */
    val progressFraction: Float
        get() = if (duration > 3_000L && playedMs > 1_200L && playedMs < duration - 1_500L) {
            (playedMs.toFloat() / duration).coerceIn(0.03f, 0.98f)
        } else 0f

    /** Track title from the file's tags, or the file name without its extension. */
    val displayTitle: String
        get() = title?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.').ifBlank { name }
}

/** Facts read from the encrypted original on demand for the details sheet. */
internal data class MediaDetails(val width: Int? = null, val height: Int? = null, val bitrate: Int? = null)

private const val COLUMNS = "id, name, mime, bytes, duration, thumbnail, marked, imported, title, artist, album, link, played_ms"

internal data class MediaPage(val entries: List<MediaEntry>, val total: Int, val bytes: Long)

internal data class VideoStart(
    val positionMs: Long,
    val previous: MediaEntry?,
    val next: MediaEntry?,
    val markers: List<TimeMarker> = emptyList(),
)

internal data class LibraryStorage(
    val mediaBytes: Long,
    val thumbnailBytes: Long,
    val indexBytes: Long,
    val freeBytes: Long,
    val pendingSources: Int,
) {
    val totalBytes get() = mediaBytes + thumbnailBytes + indexBytes
}

internal fun supportedMime(mime: String) =
    mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/")

internal class MediaLibrary(private val context: Context) {
    companion object {
        @Volatile private var shared: MediaLibrary? = null

        /** One library per process, shared by the UI and the background playback service. */
        fun shared(context: Context): MediaLibrary =
            shared ?: synchronized(this) { shared ?: MediaLibrary(context.applicationContext).also { shared = it } }
    }

    private val resolver = context.contentResolver
    private val root = File(context.noBackupFilesDir, "library")
    private val originals = File(root, "media").apply { mkdirs() }
    private val thumbnails = File(root, "thumbnails").apply { mkdirs() }
    private val database = Catalog(context, File(root, "catalog.db"))
    private val local = LocalFiles(context)
    private val crypto = VaultCrypto(root)
    private val memoryThumbnails = object : LruCache<String, Bitmap>(20 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val memoryPictures = object : LruCache<String, Bitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    fun recover() {
        val db = database.writableDatabase
        val unfinished = db.rawQuery("SELECT id FROM media WHERE state != 'ready'", null).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
        unfinished.forEach { id ->
            runCatching { purge(id) }.onSuccess { db.delete("media", "id = ?", arrayOf(id)) }
        }
    }

    fun page(
        filter: MediaFilter,
        query: String,
        offset: Int,
        limit: Int,
        count: Boolean,
        tag: String? = null,
        markedOnly: Boolean = false,
        sort: MediaSort = MediaSort.Newest,
        reverseSort: Boolean = false,
        inProgressOnly: Boolean = false,
        withLinkOnly: Boolean = false,
        untaggedOnly: Boolean = false,
    ): MediaPage {
        val db = database.readableDatabase
        // Pictures bound as covers are shown in their video's stack, not as tiles of their own.
        val conditions = mutableListOf("state = 'ready'", "NOT EXISTS (SELECT 1 FROM media_covers WHERE image_id = media.id)")
        val args = mutableListOf<String>()
        filter.mime?.let {
            conditions += "mime LIKE ?"
            args += it
        }
        if (markedOnly || filter.favorites) conditions += "marked = 1"
        if (inProgressOnly) conditions += "duration > 3000 AND played_ms > 1200 AND played_ms < duration - 1500"
        if (withLinkOnly) conditions += "link IS NOT NULL AND link != ''"
        if (untaggedOnly) conditions += "NOT EXISTS (SELECT 1 FROM media_tags WHERE media_id = media.id)"
        if (tag != null) {
            conditions += "EXISTS (SELECT 1 FROM media_tags WHERE media_id = media.id AND tag_key = ?)"
            args += tag
        }
        val term = query.trim()
        if (term.isNotEmpty()) {
            val key = tagKey(term)
            val pattern = likePattern(term)
            val nameFilter = "(name LIKE ? ESCAPE '\\' OR link LIKE ? ESCAPE '\\' OR title LIKE ? ESCAPE '\\' " +
                "OR artist LIKE ? ESCAPE '\\' OR album LIKE ? ESCAPE '\\')"
            repeat(5) { args += pattern }
            conditions += if (key.isEmpty()) nameFilter else {
                args += likePattern(key)
                "($nameFilter OR EXISTS (SELECT 1 FROM media_tags WHERE media_id = media.id AND tag_key LIKE ? ESCAPE '\\'))"
            }
        }
        val where = conditions.joinToString(" AND ")
        val summary = if (count) {
            db.rawQuery("SELECT COUNT(*), COALESCE(SUM(bytes), 0) FROM media WHERE $where", args.toTypedArray()).use {
                it.moveToFirst()
                it.getInt(0) to it.getLong(1)
            }
        } else 0 to 0L
        val rows = db.rawQuery(
            "SELECT $COLUMNS FROM media WHERE $where ORDER BY ${sort.orderFor(reverseSort)} LIMIT ? OFFSET ?",
            (args + listOf(limit.toString(), offset.toString())).toTypedArray(),
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.entry()) } }
        return MediaPage(withTags(db, rows), summary.first, summary.second)
    }

    private fun likePattern(value: String) = "%${value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")}%"

    fun tags(): List<MediaTag> = database.readableDatabase.rawQuery(
        "SELECT tag_key, MIN(label) FROM media_tags JOIN media ON media.id = media_tags.media_id " +
            "WHERE media.state = 'ready' GROUP BY tag_key ORDER BY MIN(label) COLLATE NOCASE, tag_key",
        null,
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(MediaTag(cursor.getString(0), cursor.getString(1))) } }

    private fun withTags(db: SQLiteDatabase, entries: List<MediaEntry>): List<MediaEntry> {
        val metadata = mutableMapOf<String, MutableList<MediaTag>>()
        entries.chunked(500).forEach { group ->
            val ids = group.map { it.id }.toTypedArray()
            val placeholders = ids.joinToString(", ") { "?" }
            db.rawQuery(
                "SELECT media_id, tag_key, label FROM media_tags WHERE media_id IN ($placeholders) " +
                    "ORDER BY media_id, label COLLATE NOCASE, tag_key",
                ids,
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    metadata.getOrPut(cursor.getString(0)) { mutableListOf() }
                        .add(MediaTag(cursor.getString(1), cursor.getString(2)))
                }
            }
        }
        val covers = mutableMapOf<String, MutableList<String>>()
        entries.filter { it.video }.chunked(500).forEach { group ->
            val ids = group.map { it.id }.toTypedArray()
            val placeholders = ids.joinToString(", ") { "?" }
            db.rawQuery(
                "SELECT video_id, image_id FROM media_covers JOIN media ON media.id = media_covers.image_id " +
                    "WHERE media.state = 'ready' AND video_id IN ($placeholders) ORDER BY video_id, position, image_id",
                ids,
            ).use { cursor ->
                while (cursor.moveToNext()) covers.getOrPut(cursor.getString(0)) { mutableListOf() }.add(cursor.getString(1))
            }
        }
        return entries.map { entry -> entry.copy(tags = metadata[entry.id].orEmpty(), covers = covers[entry.id].orEmpty()) }
    }

    /** Attaches a web or Telegram address to an item, or removes it with null. */
    fun setLink(id: String, link: String?) {
        database.writableDatabase.update("media", ContentValues().apply { put("link", link) }, "id = ?", arrayOf(id))
    }

    /** Sanitizes a user-supplied file name and preserves the original extension when none is typed. */
    private fun sanitizeFileName(raw: String, fallbackOldName: String): String? {
        val cleaned = raw.trim().replace(Regex("""[/\\:\u0000-\u001F]"""), "_").trim('.')
        if (cleaned.isEmpty() || cleaned.length > 240) return null
        val oldExt = fallbackOldName.substringAfterLast('.', "").takeIf { it.isNotBlank() && it.length <= 12 }
        return if (oldExt != null && '.' !in cleaned) "$cleaned.$oldExt" else cleaned
    }

    fun rename(id: String, rawName: String): MediaEntry {
        val current = mediaEntry(id) ?: throw IOException("Media no longer exists")
        val target = sanitizeFileName(rawName, current.name) ?: throw IOException("Invalid file name")
        database.writableDatabase.update("media", ContentValues().apply { put("name", target) }, "id = ?", arrayOf(id))
        return mediaEntry(id) ?: current.copy(name = target)
    }

    fun batchRename(ids: List<String>, rawPrefix: String, startNumber: Int = 1): List<MediaEntry> {
        val base = rawPrefix.trim().replace(Regex("""[/\\:\u0000-\u001F]"""), "_").trim('.')
        if (base.isEmpty() || base.length > 180 || ids.isEmpty()) throw IOException("Invalid prefix")
        val byId = entries(ids).associateBy { it.id }
        val ordered = ids.mapNotNull(byId::get)
        if (ordered.isEmpty()) return emptyList()
        val digits = maxOf(2, (startNumber + ordered.size - 1).toString().length)
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            ordered.forEachIndexed { index, entry ->
                val ext = entry.name.substringAfterLast('.', "").takeIf { it.isNotBlank() && it.length <= 12 }
                val num = (startNumber + index).toString().padStart(digits, '0')
                val nextName = if (ext != null) "${base}_$num.$ext" else "${base}_$num"
                db.update("media", ContentValues().apply { put("name", nextName) }, "id = ?", arrayOf(entry.id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return entries(ids)
    }

    /** Encrypts and stores an in-memory [Bitmap] (such as a captured video frame) directly into the vault. */
    suspend fun addBitmap(name: String, bitmap: Bitmap): String {
        val bytes = java.io.ByteArrayOutputStream().use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)) throw IOException("Frame encoding failed")
            out.toByteArray()
        }
        val id = bytes.inputStream().use { stage(name, "image/jpeg", it, null) }
        try {
            publishStaged(listOf(id))
            return id
        } catch (error: Exception) {
            discardStaged(listOf(id))
            throw error
        }
    }

    /** Opens a decrypted read stream for an item verified as ready in the catalog (used by zero-disk share). */
    fun openDecryptedStream(id: String): InputStream {
        val exists = database.readableDatabase.rawQuery(
            "SELECT 1 FROM media WHERE id = ? AND state = 'ready'",
            arrayOf(id),
        ).use { it.moveToFirst() }
        if (!exists) throw IOException("Media not found")
        return crypto.input(original(id), id)
    }

    /**
     * Binds [images] to [video] as covers. When [putOnTop] is true (e.g. HyperOS drag-to-stack), the newly stacked
     * images land at the front of the stack so the dropped card immediately becomes the hero cover.
     */
    fun addCovers(video: String, images: List<String>, putOnTop: Boolean = false) {
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            val clean = images.distinct().filter { it != video }
            if (putOnTop) {
                var position = db.rawQuery("SELECT COALESCE(MIN(position), 0) FROM media_covers WHERE video_id = ?", arrayOf(video))
                    .use { if (it.moveToFirst()) it.getInt(0) else 0 }
                clean.asReversed().forEach { image ->
                    db.delete("media_covers", "image_id = ?", arrayOf(image))
                    db.insertOrThrow("media_covers", null, ContentValues().apply {
                        put("video_id", video)
                        put("image_id", image)
                        put("position", --position)
                    })
                }
            } else {
                var position = db.rawQuery("SELECT COALESCE(MAX(position), -1) FROM media_covers WHERE video_id = ?", arrayOf(video))
                    .use { if (it.moveToFirst()) it.getInt(0) else -1 }
                clean.forEach { image ->
                    db.delete("media_covers", "image_id = ?", arrayOf(image))
                    db.insertOrThrow("media_covers", null, ContentValues().apply {
                        put("video_id", video)
                        put("image_id", image)
                        put("position", ++position)
                    })
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Releases a cover; the picture goes back to being an ordinary item of the library. */
    fun removeCover(video: String, image: String) {
        database.writableDatabase.delete("media_covers", "video_id = ? AND image_id = ?", arrayOf(video, image))
    }

    /** Puts one cover on top of its video's stack. */
    fun promoteCover(video: String, image: String) {
        database.writableDatabase.execSQL(
            "UPDATE media_covers SET position = (SELECT COALESCE(MIN(position), 0) - 1 FROM media_covers WHERE video_id = ?) " +
                "WHERE video_id = ? AND image_id = ?",
            arrayOf(video, video, image),
        )
    }

    /** Persists an explicit cover stack order for [video]; position 0 becomes the front hero cover. */
    fun reorderCovers(video: String, orderedImageIds: List<String>) {
        if (orderedImageIds.isEmpty()) return
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            orderedImageIds.distinct().forEachIndexed { idx, imageId ->
                db.update(
                    "media_covers",
                    ContentValues().apply { put("position", idx) },
                    "video_id = ? AND image_id = ?",
                    arrayOf(video, imageId),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** The stored thumbnail of an item known only by id, such as a cover of a stacked video. */
    fun storedThumbnail(id: String): Bitmap? {
        memoryThumbnails.get(id)?.takeUnless { it.isRecycled }?.let { return it }
        val file = thumbnailFile(id)
        if (!file.exists()) return null
        val image = crypto.input(file, id, thumbnail = true).use { BitmapFactory.decodeStream(it) }
        if (image != null) memoryThumbnails.put(id, image)
        return image
    }

    /**
     * Groups of items with identical content: the same size and the same SHA-256. Hashes missing from items
     * imported before hashes were kept are computed now (only for items that share their size with another one)
     * and stored for next time. [progress] reports hashed / to hash.
     */
    suspend fun duplicates(progress: (Int, Int) -> Unit): List<List<MediaEntry>> {
        val db = database.writableDatabase
        data class Candidate(val id: String, val bytes: Long, val hash: String?)
        val candidates = db.rawQuery(
            "SELECT id, bytes, sha256 FROM media WHERE state = 'ready' AND bytes > 0 AND bytes IN " +
                "(SELECT bytes FROM media WHERE state = 'ready' AND bytes > 0 GROUP BY bytes HAVING COUNT(*) > 1)",
            null,
        ).use { cursor ->
            buildList { while (cursor.moveToNext()) add(Candidate(cursor.getString(0), cursor.getLong(1), cursor.getString(2))) }
        }
        val hashes = HashMap<String, String>()
        candidates.forEach { candidate -> candidate.hash?.let { hashes[candidate.id] = it } }
        val missing = candidates.filter { it.hash == null }
        progress(0, missing.size)
        missing.forEachIndexed { index, candidate ->
            currentCoroutineContext().ensureActive()
            val hex = try {
                digest(crypto.input(original(candidate.id), candidate.id), candidate.bytes).toHex()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            if (hex != null) {
                hashes[candidate.id] = hex
                db.update("media", ContentValues().apply { put("sha256", hex) }, "id = ?", arrayOf(candidate.id))
            }
            progress(index + 1, missing.size)
        }
        val groups = candidates.filter { it.id in hashes }
            .groupBy { it.bytes to hashes.getValue(it.id) }
            .values.filter { it.size > 1 }
        val byId = entries(groups.flatten().map { it.id }).associateBy { it.id }
        return groups.map { group -> group.mapNotNull { byId[it.id] }.sortedWith(compareBy({ it.imported }, { it.id })) }
            .filter { it.size > 1 }
            .sortedByDescending { group -> group.first().bytes * (group.size - 1) }
    }

    /**
     * Before duplicates are deleted, carries what the user added to them over to the copy that stays: favourite,
     * tags, link, time markers and cover bindings. Returns the ids among [drop] that really are copies of [keep]
     * (same size and hash, both still in the library); only those may be deleted. Nothing is merged when [keep]
     * itself is gone, so a stale list can never remove the last copy.
     */
    fun mergeInto(keep: String, drop: List<String>): List<String> {
        if (drop.isEmpty()) return emptyList()
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            val original = db.rawQuery("SELECT bytes, sha256 FROM media WHERE id = ? AND state = 'ready'", arrayOf(keep))
                .use { if (it.moveToFirst() && !it.isNull(1)) it.getLong(0) to it.getString(1) else null }
                ?: return emptyList()
            val copies = drop.distinct().filter { id ->
                id != keep && db.rawQuery(
                    "SELECT 1 FROM media WHERE id = ? AND state = 'ready' AND bytes = ? AND sha256 = ?",
                    arrayOf(id, original.first.toString(), original.second),
                ).use { it.moveToFirst() }
            }
            if (copies.isEmpty()) return emptyList()
            val placeholders = copies.joinToString(", ") { "?" }
            val dropped = copies.toTypedArray()
            val favourite = db.rawQuery("SELECT 1 FROM media WHERE marked = 1 AND id IN ($placeholders) LIMIT 1", dropped)
                .use { it.moveToFirst() }
            if (favourite) db.update("media", ContentValues().apply { put("marked", 1) }, "id = ?", arrayOf(keep))
            db.execSQL(
                "UPDATE media SET link = (SELECT link FROM media WHERE id IN ($placeholders) AND link IS NOT NULL LIMIT 1) " +
                    "WHERE id = ? AND link IS NULL",
                arrayOf<Any>(*dropped, keep),
            )
            db.execSQL(
                "INSERT OR IGNORE INTO media_tags (media_id, tag_key, label) SELECT ?, tag_key, label FROM media_tags " +
                    "WHERE media_id IN ($placeholders)",
                arrayOf<Any>(keep, *dropped),
            )
            // Time markers the kept copy does not have yet move over; identical ones are not doubled.
            val markers = HashSet<Pair<Long, String>>()
            db.rawQuery("SELECT time_ms, label FROM video_markers WHERE media_id = ?", arrayOf(keep)).use {
                while (it.moveToNext()) markers += it.getLong(0) to it.getString(1)
            }
            db.rawQuery("SELECT id, time_ms, label FROM video_markers WHERE media_id IN ($placeholders) ORDER BY time_ms, id", dropped).use {
                while (it.moveToNext()) {
                    if (markers.add(it.getLong(1) to it.getString(2))) {
                        db.update("video_markers", ContentValues().apply { put("media_id", keep) }, "id = ?", arrayOf(it.getString(0)))
                    }
                }
            }
            // Covers of a removed copy of a video join the kept video's stack, after its own covers.
            val after = db.rawQuery("SELECT COALESCE(MAX(position), -1) + 1 FROM media_covers WHERE video_id = ?", arrayOf(keep))
                .use { if (it.moveToFirst()) it.getInt(0) else 0 }
            db.execSQL(
                "UPDATE OR IGNORE media_covers SET video_id = ?, position = position + ? WHERE video_id IN ($placeholders)",
                arrayOf<Any>(keep, after, *dropped),
            )
            db.execSQL("UPDATE OR IGNORE media_covers SET image_id = ? WHERE image_id IN ($placeholders)", arrayOf<Any>(keep, *dropped))
            db.setTransactionSuccessful()
            return copies
        } finally {
            db.endTransaction()
        }
    }

    fun updateLabels(id: String, marked: Boolean? = null, tags: List<MediaTag>? = null): MediaEntry {
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            val entry = db.rawQuery("SELECT $COLUMNS FROM media WHERE id = ? AND state = 'ready'", arrayOf(id))
                .use { if (it.moveToFirst()) it.entry() else throw IOException("Media no longer exists") }
            writeLabels(db, id, marked, tags)
            val updated = withTags(db, listOf(entry.copy(marked = marked ?: entry.marked))).single()
            db.setTransactionSuccessful()
            return updated
        } finally {
            db.endTransaction()
        }
    }

    private fun writeLabels(db: SQLiteDatabase, id: String, marked: Boolean?, tags: List<MediaTag>?) {
        if (marked != null) {
            db.update("media", ContentValues().apply { put("marked", if (marked) 1 else 0) }, "id = ?", arrayOf(id))
        }
        if (tags != null) {
            db.delete("media_tags", "media_id = ?", arrayOf(id))
            tags.distinctBy { it.key }.forEach { tag ->
                db.insertOrThrow("media_tags", null, ContentValues().apply {
                    put("media_id", id)
                    put("tag_key", tag.key)
                    put("label", tag.name)
                })
            }
        }
    }

    fun mediaEntry(id: String): MediaEntry? {
        val db = database.readableDatabase
        val entry = db.rawQuery("SELECT $COLUMNS FROM media WHERE id = ? AND state = 'ready'", arrayOf(id))
            .use { if (it.moveToFirst()) it.entry() else null } ?: return null
        return withTags(db, listOf(entry)).single()
    }

    /** Marks or unmarks several items in one transaction. */
    fun setMarked(ids: Collection<String>, marked: Boolean) {
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            ids.forEach { writeLabels(db, it, marked, null) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** The current copies of [ids] that are still in the library, in no particular order. */
    fun entries(ids: Collection<String>): List<MediaEntry> {
        val db = database.readableDatabase
        val rows = ids.distinct().chunked(500).flatMap { group ->
            val placeholders = group.joinToString(", ") { "?" }
            db.rawQuery("SELECT $COLUMNS FROM media WHERE state = 'ready' AND id IN ($placeholders)", group.toTypedArray())
                .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.entry()) } }
        }
        return withTags(db, rows)
    }

    /**
     * Adds [add] to and drops the [remove] tag keys from every one of [ids] in one transaction, then returns the
     * updated entries. Items deleted meanwhile are skipped.
     */
    fun editTags(ids: Collection<String>, add: List<MediaTag>, remove: Collection<String>): List<MediaEntry> {
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            val present = entries(ids).map { it.id }
            present.forEach { id ->
                remove.forEach { key -> db.delete("media_tags", "media_id = ? AND tag_key = ?", arrayOf(id, key)) }
                add.distinctBy { it.key }.forEach { tag ->
                    db.insertWithOnConflict("media_tags", null, ContentValues().apply {
                        put("media_id", id)
                        put("tag_key", tag.key)
                        put("label", tag.name)
                    }, SQLiteDatabase.CONFLICT_IGNORE)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return entries(ids)
    }

    /** Renames a tag everywhere; renaming onto an existing tag merges the two. */
    fun renameTag(key: String, name: String): MediaTag {
        val tag = mediaTag(name) ?: throw IOException("Invalid tag name")
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            if (tag.key != key) {
                db.execSQL(
                    "INSERT OR IGNORE INTO media_tags (media_id, tag_key, label) SELECT media_id, ?, ? FROM media_tags WHERE tag_key = ?",
                    arrayOf(tag.key, tag.name, key),
                )
                db.delete("media_tags", "tag_key = ?", arrayOf(key))
            }
            db.update("media_tags", ContentValues().apply { put("label", tag.name) }, "tag_key = ?", arrayOf(tag.key))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return tag
    }

    /** Takes a tag off every item; the items themselves stay. */
    fun deleteTag(key: String) {
        database.writableDatabase.delete("media_tags", "tag_key = ?", arrayOf(key))
    }

    fun videoMarkers(id: String): List<TimeMarker> = database.readableDatabase.rawQuery(
        "SELECT id, time_ms, label FROM video_markers WHERE media_id = ? ORDER BY time_ms, id",
        arrayOf(id),
    ).use { cursor ->
        buildList { while (cursor.moveToNext()) add(TimeMarker(cursor.getString(0), cursor.getLong(1), cursor.getString(2))) }
    }

    fun addVideoMarker(id: String, timeMs: Long, label: String) {
        val db = database.writableDatabase
        val ready = db.rawQuery("SELECT 1 FROM media WHERE id = ? AND state = 'ready' AND mime LIKE 'video/%'", arrayOf(id))
            .use { it.moveToFirst() }
        if (!ready) throw IOException("Video no longer exists")
        insertMarker(db, id, TimeMarker(UUID.randomUUID().toString(), timeMs.coerceAtLeast(0), label.trim()))
    }

    private fun insertMarker(db: SQLiteDatabase, mediaId: String, marker: TimeMarker) {
        db.insertOrThrow("video_markers", null, ContentValues().apply {
            put("id", marker.id)
            put("media_id", mediaId)
            put("time_ms", marker.timeMs)
            put("label", marker.label)
        })
    }

    fun renameVideoMarker(id: String, markerId: String, label: String) {
        database.writableDatabase.update("video_markers", ContentValues().apply { put("label", label.trim()) },
            "media_id = ? AND id = ?", arrayOf(id, markerId))
    }

    fun deleteVideoMarker(id: String, markerId: String) {
        database.writableDatabase.delete("video_markers", "media_id = ? AND id = ?", arrayOf(id, markerId))
    }

    fun inspectSourceMeta(uri: Uri): Pair<String, Long> {
        var name: String? = null
        var bytes = 0L
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    if (!cursor.isNull(0)) name = cursor.getString(0)
                    if (!cursor.isNull(1)) bytes = cursor.getLong(1).coerceAtLeast(0L)
                }
            }
        }
        return (name?.takeIf { it.isNotBlank() } ?: "未命名媒体") to bytes
    }

    suspend fun add(uri: Uri, grantFlags: Int = 0, onBytesWritten: ((Long) -> Unit)? = null): String {
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }?.takeIf { it.isNotBlank() } ?: "未命名媒体"
        val reportedMime = resolver.getType(uri)
        val mime = reportedMime?.takeIf(::supportedMime)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase(Locale.ROOT))
        if (mime == null || !supportedMime(mime)) throw IOException("Unsupported media type")
        val source = resolver.openInputStream(uri) ?: throw IOException("Media could not be opened")
        val id = source.use { stage(name, mime, it, uri, onBytesWritten) }
        try {
            SourceDocuments.retain(context, uri, grantFlags)
            publishStaged(listOf(id))
            return id
        } catch (error: Exception) {
            discardStaged(listOf(id))
            throw error
        }
    }

    private suspend fun stage(
        name: String,
        mime: String,
        input: InputStream,
        sourceUri: Uri?,
        onBytesWritten: ((Long) -> Unit)? = null,
    ): String {

        val id = UUID.randomUUID().toString()
        val db = database.writableDatabase
        db.insertOrThrow("media", null, ContentValues().apply {
            put("id", id)
            put("name", name)
            put("mime", mime)
            put("imported", System.currentTimeMillis())
            put("state", "importing")
        })

        try {
            val job = currentCoroutineContext()
            var size = 0L
            val hash = MessageDigest.getInstance("SHA-256")
            crypto.write(originalPart(id), id) { output ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    job.ensureActive()
                    val length = input.read(buffer)
                    if (length == -1) break
                    output.write(buffer, 0, length)
                    hash.update(buffer, 0, length)
                    size += length
                    onBytesWritten?.invoke(size)
                }
            }
            if (size == 0L) throw IOException("Empty media")
            job.ensureActive()
            publish(originalPart(id), original(id))
            val entry = MediaEntry(id, name, mime, size, 0, false)
            val preview = createPreview(entry)
            job.ensureActive()
            db.update("media", ContentValues().apply {
                put("bytes", size)
                put("duration", preview.duration)
                put("thumbnail", if (preview.thumbnail) 1 else 0)
                put("title", preview.title)
                put("artist", preview.artist)
                put("album", preview.album)
                put("source_uri", sourceUri?.toString())
                put("source_pending", if (sourceUri == null) 0 else 1)
                put("sha256", hash.digest().toHex())
            }, "id = ?", arrayOf(id))
            return id
        } catch (error: Exception) {
            discardStaged(listOf(id))
            throw error
        }
    }

    private fun publishStaged(ids: List<String>) {
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            ids.forEach { id ->
                db.update("media", ContentValues().apply { put("state", "ready") }, "id = ?", arrayOf(id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun discardStaged(ids: List<String>) {
        ids.forEach { id ->
            runCatching {
                purge(id)
                database.writableDatabase.delete("media", "id = ?", arrayOf(id))
            }
        }
    }

    /**
     * Writes every item, including pictures stacked as covers (which the grid hides), with favourite, tags, time
     * markers, link and cover bindings, plus the app [settings].
     */
    suspend fun backup(
        uri: Uri,
        password: CharArray,
        settings: Map<String, String>,
        onProgress: ((index: Int, total: Int, name: String, writtenBytes: Long, totalBytes: Long) -> Unit)? = null,
    ) {
        val destination = resolver.openOutputStream(uri, "wt") ?: throw IOException("Unable to open backup target")
        destination.use { output ->
            val db = database.readableDatabase
            val media = withTags(
                db,
                db.rawQuery("SELECT $COLUMNS FROM media WHERE state = 'ready' ORDER BY imported, id", null)
                    .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.entry()) } },
            )
            VaultBackup.write(
                destination = output,
                password = password,
                settings = settings,
                media = media,
                markers = { if (it.video) videoMarkers(it.id) else emptyList() },
                onProgress = onProgress,
            ) {
                crypto.input(original(it.id), it.id)
            }
        }
    }

    /** What a restore added: how many items, and the settings the backup carried (empty for older backups). */
    data class Restored(val count: Int, val settings: Map<String, String>)

    suspend fun restore(
        uri: Uri,
        password: CharArray,
        onProgress: ((index: Int, total: Int, name: String, itemDoneBytes: Long, itemTotalBytes: Long) -> Unit)? = null,
    ): Restored {
        val input = resolver.openInputStream(uri) ?: throw IOException("Unable to open backup")
        val staged = mutableListOf<String>()
        // Covers point at items by their id in the backed-up library; ids are new here, so bind once all are in.
        val restoredIds = HashMap<String, String>()
        val stacks = mutableListOf<Pair<String, List<String>>>()
        var settings = emptyMap<String, String>()
        var currentIndex = 0
        var totalRecords = 0
        var currentRecordBytes = 0L
        try {
            input.use { source ->
                VaultBackup.read(
                    source = source,
                    password = password,
                    onSettings = { settings = it },
                    onRecord = { idx, total, recName, recBytes ->
                        currentIndex = idx
                        totalRecords = total
                        currentRecordBytes = recBytes
                        onProgress?.invoke(idx, total, recName, 0L, recBytes)
                    },
                ) { name, mime, annotations, payload ->
                    val id = stage(name, mime, payload, null) { written ->
                        onProgress?.invoke(currentIndex, totalRecords, name, written, currentRecordBytes)
                    }
                    staged += id
                    annotations.key?.let { restoredIds[it] = id }
                    if (annotations.covers.isNotEmpty()) stacks += id to annotations.covers
                    restoreAnnotations(id, annotations)
                }
            }
            currentCoroutineContext().ensureActive()
            stacks.forEach { (video, covers) ->
                val images = covers.mapNotNull(restoredIds::get).filter { it != video }
                if (images.isNotEmpty()) addCovers(video, images)
            }
            publishStaged(staged)
            return Restored(staged.size, settings)
        } catch (error: Exception) {
            discardStaged(staged)
            throw error
        }
    }

    private fun restoreAnnotations(id: String, annotations: MediaAnnotations) {
        if (!annotations.marked && annotations.tags.isEmpty() && annotations.markers.isEmpty() && annotations.link == null) return
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            writeLabels(db, id, annotations.marked, annotations.tags)
            annotations.markers.forEach { insertMarker(db, id, it) }
            annotations.link?.let { link -> db.update("media", ContentValues().apply { put("link", link) }, "id = ?", arrayOf(id)) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun delete(entry: MediaEntry) {
        val db = database.writableDatabase
        db.update("media", ContentValues().apply { put("state", "deleting") }, "id = ?", arrayOf(entry.id))
        purge(entry.id)
        val sourceUri = db.rawQuery("SELECT source_uri FROM media WHERE id = ?", arrayOf(entry.id)).use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        db.delete("media", "id = ?", arrayOf(entry.id))
        if (sourceUri != null) {
            val stillUsed = db.rawQuery("SELECT 1 FROM media WHERE source_uri = ? LIMIT 1", arrayOf(sourceUri)).use {
                it.moveToFirst()
            }
            if (!stillUsed) SourceDocuments.release(resolver, Uri.parse(sourceUri))
        }
    }

    fun storage(): LibraryStorage {
        val pending = database.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM media WHERE state = 'ready' AND source_pending = 1", null,
        ).use { cursor -> cursor.moveToFirst(); cursor.getInt(0) }
        return LibraryStorage(
            mediaBytes = bytesIn(originals),
            thumbnailBytes = bytesIn(thumbnails),
            indexBytes = bytesIn(root),
            freeBytes = StatFs(root.absolutePath).availableBytes,
            pendingSources = pending,
        )
    }

    fun sources(offset: Int, limit: Int): List<SourceEntry> {
        val writable = resolver.persistedUriPermissions.filter { it.isReadPermission && it.isWritePermission }.map { it.uri }.toSet()
        return database.readableDatabase.rawQuery(
            "SELECT $COLUMNS, source_uri FROM media " +
                "WHERE state = 'ready' AND source_pending = 1 ORDER BY imported DESC, id DESC LIMIT ? OFFSET ?",
            arrayOf(limit.toString(), offset.toString()),
        ).use { cursor ->
            val sourceColumn = cursor.getColumnIndexOrThrow("source_uri")
            buildList {
                while (cursor.moveToNext()) {
                    val uri = cursor.getString(sourceColumn)?.let(Uri::parse)
                    add(SourceEntry(cursor.entry(), uri, uri in writable))
                }
            }
        }
    }

    private fun source(id: String): SourceEntry? {
        return database.readableDatabase.rawQuery(
            "SELECT $COLUMNS, source_uri FROM media WHERE id = ? AND state = 'ready' AND source_pending = 1",
            arrayOf(id),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val uri = cursor.getString(cursor.getColumnIndexOrThrow("source_uri"))?.let(Uri::parse)
            SourceEntry(cursor.entry(), uri, uri != null && SourceDocuments.hasWriteGrant(resolver, uri))
        }
    }

    fun pendingMedia(id: String): MediaEntry = source(id)?.media ?: throw SourceUnavailableException()

    fun authorizedRemoval(id: String): SourceRemoval? {
        val source = source(id) ?: throw SourceUnavailableException()
        val uri = source.uri ?: return null
        if (source.writable) {
            val document = runCatching { SourceDocuments.inspect(context, uri) }.getOrNull()
            if (document != null) {
                if (document.bytes != null && document.bytes != source.media.bytes) throw SourceMismatchException()
                return SourceRemoval(source.media, uri, document.name)
            }
        }
        val equivalent = DeviceMediaSources.equivalent(context, uri) ?: return null
        val document = runCatching { DeviceMediaSources.inspect(resolver, equivalent) }.getOrNull() ?: return null
        if (document.bytes != source.media.bytes) throw SourceMismatchException()
        return SourceRemoval(source.media, equivalent, document.name, SourceAccess.MediaStore, document.path)
    }

    suspend fun findDeviceRemoval(id: String): SourceRemoval {
        val entry = pendingMedia(id)
        val copyHash = verifiedCopyHash(entry)
        val uri = DeviceMediaSources.find(context, entry) { candidate ->
            try {
                val input = resolver.openInputStream(candidate) ?: throw SourceUnavailableException()
                MessageDigest.isEqual(copyHash, digest(input, entry.bytes))
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                false
            }
        }
        val document = DeviceMediaSources.inspect(resolver, uri)
        return SourceRemoval(entry, uri, document.name, SourceAccess.MediaStore, document.path)
    }

    suspend fun removeSource(removal: SourceRemoval) {
        val source = source(removal.media.id) ?: throw SourceUnavailableException()
        if (removal.access == SourceAccess.Document && (source.uri != removal.uri || !source.writable)) {
            throw SourceUnavailableException()
        }
        verifySource(source.media, removal)
        currentCoroutineContext().ensureActive()
        when (removal.access) {
            SourceAccess.Document -> {
                if (!DocumentsContract.deleteDocument(resolver, removal.uri)) throw SourceUnavailableException()
            }
            SourceAccess.MediaStore -> {
                if (!DeviceMediaSources.supported) throw SourceUnavailableException()
                val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, 1) }
                if (resolver.update(removal.uri, values, null, null) != 1) throw SourceUnavailableException()
            }
        }
        database.writableDatabase.update("media", ContentValues().apply {
            put("source_pending", 0)
            putNull("source_uri")
        }, "id = ? OR source_uri = ?", arrayOf(source.media.id, removal.uri.toString()))
        if (removal.access == SourceAccess.Document) SourceDocuments.release(resolver, removal.uri)
    }

    private suspend fun verifiedCopyHash(entry: MediaEntry): ByteArray = try {
        digest(crypto.input(original(entry.id), entry.id), entry.bytes)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        throw VaultVerificationException(error)
    }

    private suspend fun verifySource(entry: MediaEntry, removal: SourceRemoval) {
        fun inspect(): SourceDocument = when (removal.access) {
            SourceAccess.Document -> SourceDocuments.inspect(context, removal.uri)
            SourceAccess.MediaStore -> DeviceMediaSources.inspect(resolver, removal.uri)
        }
        val snapshot = inspect()
        if ((snapshot.bytes != null && snapshot.bytes != entry.bytes) || snapshot.name != removal.sourceName || snapshot.path != removal.path) {
            throw SourceMismatchException()
        }
        val copyHash = verifiedCopyHash(entry)
        val originalStream = resolver.openInputStream(removal.uri) ?: throw SourceUnavailableException()
        val originalHash = digest(originalStream, entry.bytes)
        if (!MessageDigest.isEqual(copyHash, originalHash) || inspect() != snapshot) {
            throw SourceMismatchException()
        }
    }

    fun videoStart(entry: MediaEntry): VideoStart {
        val db = database.readableDatabase
        val record = db.rawQuery(
            "SELECT imported, played_ms FROM media WHERE id = ? AND state = 'ready'", arrayOf(entry.id),
        ).use { if (it.moveToFirst()) it.getLong(0) to it.getLong(1) else null }
            ?: return VideoStart(0, null, null)

        fun adjacent(newer: Boolean): MediaEntry? {
            val comparison = if (newer) ">" else "<"
            val order = if (newer) "ASC" else "DESC"
            return db.rawQuery(
                "SELECT $COLUMNS FROM media WHERE state = 'ready' AND mime LIKE 'video/%' " +
                    "AND (imported $comparison ? OR (imported = ? AND id $comparison ?)) " +
                    "ORDER BY imported $order, id $order LIMIT 1",
                arrayOf(record.first.toString(), record.first.toString(), entry.id),
            ).use { if (it.moveToFirst()) it.entry() else null }?.let { withTags(db, listOf(it)).single() }
        }
        return VideoStart(record.second, adjacent(newer = true), adjacent(newer = false), videoMarkers(entry.id))
    }

    fun saveVideoPosition(id: String, positionMs: Long) {
        database.writableDatabase.update("media", ContentValues().apply {
            put("played_ms", positionMs.coerceAtLeast(0))
        }, "id = ? AND state = 'ready' AND (mime LIKE 'video/%' OR mime LIKE 'audio/%')", arrayOf(id))
    }

    fun playedPosition(id: String): Long = database.readableDatabase.rawQuery(
        "SELECT played_ms FROM media WHERE id = ? AND state = 'ready'", arrayOf(id),
    ).use { if (it.moveToFirst()) it.getLong(0) else 0L }

    suspend fun export(entry: MediaEntry, uri: Uri, onBytesWritten: ((Long) -> Unit)? = null) {
        val job = currentCoroutineContext()
        val destination = resolver.openOutputStream(uri, "wt") ?: throw IOException("Unable to open export target")
        destination.use { output ->
            crypto.input(original(entry.id), entry.id).use { input ->
                val buffer = ByteArray(256 * 1024)
                var written = 0L
                while (true) {
                    job.ensureActive()
                    val size = input.read(buffer)
                    if (size == -1) break
                    output.write(buffer, 0, size)
                    written += size
                    onBytesWritten?.invoke(written)
                }
            }
        }
    }

    suspend fun exportToDirectory(
        entry: MediaEntry,
        treeUri: Uri,
        usedNames: MutableSet<String>,
        onBytesWritten: ((Long) -> Unit)? = null,
    ) {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val stem = entry.name.substringBeforeLast('.', entry.name).ifBlank { "media" }
        val ext = entry.name.substringAfterLast('.', "").takeIf { it.isNotBlank() && '.' in entry.name }
        var candidate = if (ext != null) "$stem.$ext" else stem
        var counter = 1
        while (!usedNames.add(candidate.lowercase(Locale.ROOT))) {
            candidate = if (ext != null) "$stem ($counter).$ext" else "$stem ($counter)"
            counter++
        }
        val target = DocumentsContract.createDocument(resolver, parentUri, entry.mime, candidate)
            ?: throw IOException("Unable to create document in folder")
        export(entry, target, onBytesWritten)
    }

    private suspend fun digest(source: InputStream, expected: Long): ByteArray = source.use { input ->
        val coroutine = currentCoroutineContext()
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(256 * 1024)
        var total = 0L
        while (true) {
            coroutine.ensureActive()
            val size = input.read(buffer)
            if (size == -1) break
            total += size
            if (total > expected) throw SourceMismatchException()
            hash.update(buffer, 0, size)
        }
        if (total != expected) throw SourceMismatchException()
        hash.digest()
    }

    private fun bytesIn(directory: File) = directory.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0

    fun channel(entry: MediaEntry) = crypto.channel(original(entry.id), entry.id)

    fun cachedThumbnail(id: String): Bitmap? = memoryThumbnails.get(id)?.takeUnless { it.isRecycled }

    fun cachedPicture(id: String): Bitmap? = memoryPictures.get(id)?.takeUnless { it.isRecycled }

    fun clearMemoryPictures() = memoryPictures.evictAll()

    /** The picture the grid shows for an item: a stacked video shows its top cover. */
    fun thumbnail(entry: MediaEntry): Bitmap? = entry.cover?.let(::storedThumbnail) ?: frame(entry)

    /** The item's own thumbnail (for a video, one of its frames), whatever covers it may have. */
    fun frame(entry: MediaEntry): Bitmap? {
        if (!entry.thumbnail) return null
        memoryThumbnails.get(entry.id)?.let { return it }
        if (entry.local) return local.thumbnail(entry)?.also { memoryThumbnails.put(entry.id, it) }
        val image = crypto.input(thumbnailFile(entry.id), entry.id, thumbnail = true).use {
            BitmapFactory.decodeStream(it)
        }
        if (image != null) memoryThumbnails.put(entry.id, image)
        return image
    }

    fun image(entry: MediaEntry, maxSize: Int): Bitmap? {
        if (maxSize == 2304) {
            memoryPictures.get(entry.id)?.takeUnless { it.isRecycled }?.let { return it }
        }
        val decoded = if (entry.local) local.image(entry, maxSize) else decodeOriented({ crypto.input(original(entry.id), entry.id) }, maxSize)
        if (decoded != null && maxSize == 2304) memoryPictures.put(entry.id, decoded)
        return decoded
    }

    /** Duration, tags and a stored thumbnail for a freshly staged original; never throws. */
    private fun createPreview(entry: MediaEntry): Preview {
        val capture = try {
            when {
                entry.video -> videoFrame(entry)
                entry.audio -> audioCapture(entry)
                else -> image(entry, 480)?.let { Capture(it, 0) }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        val stored = capture?.image?.let { storeThumbnail(entry.id, it) } ?: false
        return Preview(capture?.duration ?: 0, stored, capture?.title, capture?.artist, capture?.album)
    }

    private fun storeThumbnail(id: String, image: Bitmap): Boolean {
        val temp = thumbnailPart(id)
        return try {
            crypto.write(temp, id, thumbnail = true) { stream ->
                val format = if (image.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                if (!image.compress(format, 85, stream)) throw IOException("Thumbnail encoding failed")
            }
            publish(temp, thumbnailFile(id))
            true
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            temp.delete()
            false
        } finally {
            image.recycle()
        }
    }

    private fun audioCapture(entry: MediaEntry): Capture = withRetriever(entry) { retriever ->
        fun text(key: Int) = retriever.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
        Capture(
            image = retriever.embeddedPicture?.let { decodeScaled(it, 480) },
            duration = text(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0,
            title = text(MediaMetadataRetriever.METADATA_KEY_TITLE),
            artist = text(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: text(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
            album = text(MediaMetadataRetriever.METADATA_KEY_ALBUM),
        )
    }

    /** Embedded cover art at a size fit for the full-screen player; null when the file has none. */
    fun albumArt(entry: MediaEntry, maxSize: Int): Bitmap? = if (entry.local) {
        local.albumArt(entry, maxSize)
    } else {
        withRetriever(entry) { retriever -> retriever.embeddedPicture?.let { decodeScaled(it, maxSize) } }
    }

    fun details(entry: MediaEntry): MediaDetails = when {
        entry.local -> local.details(entry)
        entry.video || entry.audio -> withRetriever(entry, ::retrieverDetails)
        else -> imageDetails { crypto.input(original(entry.id), entry.id) }
    }

    /** Extracts a full-resolution frame at [positionMs] from either an encrypted vault video or a local URI. */
    fun extractVideoFrame(entry: MediaEntry, positionMs: Long): Bitmap? {
        val timeUs = positionMs.coerceAtLeast(0L) * 1_000L
        return if (entry.local) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, LocalFiles.uri(entry))
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } finally {
                runCatching { retriever.release() }
            }
        } else {
            withRetriever(entry) { retriever ->
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        }
    }

    private fun <T> withRetriever(entry: MediaEntry, read: (MediaMetadataRetriever) -> T): T {
        val retriever = MediaMetadataRetriever()
        val source = VideoSource(channel(entry), entry.bytes)
        try {
            retriever.setDataSource(source)
            return read(retriever)
        } finally {
            try { retriever.release() } finally { source.close() }
        }
    }

    private fun videoFrame(entry: MediaEntry): Capture? {
        val retriever = MediaMetadataRetriever()
        val source = VideoSource(channel(entry), entry.bytes)
        try {
            retriever.setDataSource(source)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            val frame = if (Build.VERSION.SDK_INT >= 27) {
                retriever.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 480)
            } else {
                retriever.getFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { full ->
                    val scale = minOf(1.0, 480.0 / maxOf(full.width, full.height))
                    Bitmap.createScaledBitmap(full, (full.width * scale).toInt().coerceAtLeast(1),
                        (full.height * scale).toInt().coerceAtLeast(1), true).also {
                        if (it !== full) full.recycle()
                    }
                }
            }
            return frame?.let { Capture(it, duration) }
        } finally {
            try { retriever.release() } finally { source.close() }
        }
    }

    private fun purge(id: String) {
        memoryThumbnails.remove(id)
        memoryPictures.remove(id)
        listOf(original(id), originalPart(id), thumbnailFile(id), thumbnailPart(id)).forEach {
            Files.deleteIfExists(it.toPath())
        }
    }

    private fun publish(from: File, to: File) {
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE)
    }

    private fun original(id: String) = File(originals, "$id.bin")
    private fun originalPart(id: String) = File(originals, "$id.part")
    private fun thumbnailFile(id: String) = File(thumbnails, "$id.bin")
    private fun thumbnailPart(id: String) = File(thumbnails, "$id.part")

    private fun Cursor.entry(): MediaEntry {
        fun column(name: String) = getColumnIndex(name).takeIf { it >= 0 && !isNull(it) }
        return MediaEntry(
            id = getString(0), name = getString(1), mime = getString(2), bytes = getLong(3), duration = getLong(4),
            thumbnail = getInt(5) != 0,
            marked = column("marked")?.let { getInt(it) != 0 } ?: false,
            imported = column("imported")?.let { getLong(it) } ?: 0,
            title = column("title")?.let { getString(it) },
            artist = column("artist")?.let { getString(it) },
            album = column("album")?.let { getString(it) },
            link = column("link")?.let { getString(it) },
            playedMs = column("played_ms")?.let { getLong(it) } ?: 0L,
        )
    }

    private data class Capture(
        val image: Bitmap?,
        val duration: Long,
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
    )

    private data class Preview(
        val duration: Long,
        val thumbnail: Boolean,
        val title: String?,
        val artist: String?,
        val album: String?,
    )

    private class VideoSource(private val input: SeekableByteChannel, private val length: Long) : MediaDataSource() {
        @Synchronized
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (size == 0) return 0
            if (position >= length) return -1
            input.position(position)
            return input.read(ByteBuffer.wrap(buffer, offset, minOf(size.toLong(), length - position).toInt()))
        }

        override fun getSize() = length

        @Synchronized
        override fun close() = input.close()
    }

    private class Catalog(context: Context, file: File) : SQLiteOpenHelper(context, file.absolutePath, null, 6) {
        init { setWriteAheadLoggingEnabled(true) }

        override fun onConfigure(db: SQLiteDatabase) {
            db.setForeignKeyConstraintsEnabled(true)
        }

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE media (
                    id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, mime TEXT NOT NULL,
                    imported INTEGER NOT NULL, state TEXT NOT NULL, bytes INTEGER NOT NULL DEFAULT 0,
                    duration INTEGER NOT NULL DEFAULT 0, thumbnail INTEGER NOT NULL DEFAULT 0,
                    source_uri TEXT, source_pending INTEGER NOT NULL DEFAULT 1, played_ms INTEGER NOT NULL DEFAULT 0,
                    marked INTEGER NOT NULL DEFAULT 0, title TEXT, artist TEXT, album TEXT,
                    link TEXT, sha256 TEXT
                )""".trimIndent(),
            )
            db.execSQL("CREATE INDEX media_recent ON media(state, imported DESC, id DESC)")
            createAnnotationTables(db)
            createCoverTable(db)
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                db.execSQL("ALTER TABLE media ADD COLUMN source_uri TEXT")
                db.execSQL("ALTER TABLE media ADD COLUMN source_pending INTEGER NOT NULL DEFAULT 1")
            }
            if (oldVersion < 3) db.execSQL("ALTER TABLE media ADD COLUMN played_ms INTEGER NOT NULL DEFAULT 0")
            if (oldVersion < 4) {
                db.execSQL("ALTER TABLE media ADD COLUMN marked INTEGER NOT NULL DEFAULT 0")
                createAnnotationTables(db)
            }
            if (oldVersion < 5) {
                db.execSQL("ALTER TABLE media ADD COLUMN title TEXT")
                db.execSQL("ALTER TABLE media ADD COLUMN artist TEXT")
                db.execSQL("ALTER TABLE media ADD COLUMN album TEXT")
            }
            if (oldVersion < 6) {
                db.execSQL("ALTER TABLE media ADD COLUMN link TEXT")
                db.execSQL("ALTER TABLE media ADD COLUMN sha256 TEXT")
                createCoverTable(db)
            }
        }

        /** Pictures bound to a video as its covers; each picture covers at most one video. */
        private fun createCoverTable(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE media_covers (
                    video_id TEXT NOT NULL REFERENCES media(id) ON DELETE CASCADE,
                    image_id TEXT NOT NULL REFERENCES media(id) ON DELETE CASCADE,
                    position INTEGER NOT NULL,
                    PRIMARY KEY (video_id, image_id)
                )""".trimIndent(),
            )
            db.execSQL("CREATE UNIQUE INDEX media_cover_image ON media_covers(image_id)")
        }

        private fun createAnnotationTables(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE media_tags (
                    media_id TEXT NOT NULL REFERENCES media(id) ON DELETE CASCADE,
                    tag_key TEXT NOT NULL, label TEXT NOT NULL,
                    PRIMARY KEY (media_id, tag_key)
                )""".trimIndent(),
            )
            db.execSQL("CREATE INDEX media_tag_lookup ON media_tags(tag_key, media_id)")
            db.execSQL(
                """CREATE TABLE video_markers (
                    id TEXT PRIMARY KEY NOT NULL,
                    media_id TEXT NOT NULL REFERENCES media(id) ON DELETE CASCADE,
                    time_ms INTEGER NOT NULL, label TEXT NOT NULL
                )""".trimIndent(),
            )
            db.execSQL("CREATE INDEX video_marker_order ON video_markers(media_id, time_ms, id)")
        }
    }
}

/** Scales embedded cover art down to [maxSize] on its longer side. */
internal fun decodeScaled(bytes: ByteArray, maxSize: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSize) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: return null
    val scale = minOf(1f, maxSize / maxOf(decoded.width, decoded.height).toFloat())
    if (scale >= 1f) return decoded
    return Bitmap.createScaledBitmap(
        decoded, (decoded.width * scale).toInt().coerceAtLeast(1), (decoded.height * scale).toInt().coerceAtLeast(1), true,
    ).also { if (it !== decoded) decoded.recycle() }
}

/**
 * Decodes a picture no larger than about [maxSize] and turns it upright from its EXIF orientation. [open] is called
 * once per pass (bounds, pixels, orientation), each time returning a fresh stream.
 */
internal fun decodeOriented(open: () -> InputStream, maxSize: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSize) sample *= 2
    val bitmap = open().use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val orientation = try {
        open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
    } catch (_: IOException) {
        ExifInterface.ORIENTATION_NORMAL
    }
    val matrix = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(-90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-90f)
        }
    }
    if (matrix.isIdentity) return bitmap
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
        if (it !== bitmap) bitmap.recycle()
    }
}

/** Pixel size of a picture as it is shown, that is after its EXIF rotation. */
internal fun imageDetails(open: () -> InputStream): MediaDetails {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, bounds) }
    val orientation = runCatching {
        open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val turned = orientation in setOf(
        ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_ROTATE_270,
        ExifInterface.ORIENTATION_TRANSPOSE, ExifInterface.ORIENTATION_TRANSVERSE,
    )
    val width = bounds.outWidth.takeIf { it > 0 }
    val height = bounds.outHeight.takeIf { it > 0 }
    return MediaDetails(width = if (turned) height else width, height = if (turned) width else height)
}

/** Display size and bit rate of a video or audio file, as shown upright. */
internal fun retrieverDetails(retriever: MediaMetadataRetriever): MediaDetails {
    fun number(key: Int) = retriever.extractMetadata(key)?.trim()?.toIntOrNull()
    val rotation = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) ?: 0
    val width = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
    val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
    val turned = rotation == 90 || rotation == 270
    return MediaDetails(
        width = if (turned) height else width,
        height = if (turned) width else height,
        bitrate = number(MediaMetadataRetriever.METADATA_KEY_BITRATE),
    )
}

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
