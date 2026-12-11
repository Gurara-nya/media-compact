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

internal enum class MediaFilter(val label: String, val mime: String?) {
    All("全部", null), Images("图片", "image/%"), Videos("视频", "video/%")
}

internal data class MediaEntry(
    val id: String,
    val name: String,
    val mime: String,
    val bytes: Long,
    val duration: Long,
    val thumbnail: Boolean,
) {
    val video get() = mime.startsWith("video/")
}

internal data class MediaPage(val entries: List<MediaEntry>, val total: Int, val bytes: Long)

internal data class VideoStart(val positionMs: Long, val previous: MediaEntry?, val next: MediaEntry?)

internal data class LibraryStorage(
    val mediaBytes: Long,
    val thumbnailBytes: Long,
    val indexBytes: Long,
    val freeBytes: Long,
    val pendingSources: Int,
) {
    val totalBytes get() = mediaBytes + thumbnailBytes + indexBytes
}

internal class MediaLibrary(private val context: Context) {
    private val resolver = context.contentResolver
    private val root = File(context.noBackupFilesDir, "library")
    private val originals = File(root, "media").apply { mkdirs() }
    private val thumbnails = File(root, "thumbnails").apply { mkdirs() }
    private val database = Catalog(context, File(root, "catalog.db"))
    private val crypto = VaultCrypto(root)
    private val memoryThumbnails = object : LruCache<String, Bitmap>(20 * 1024 * 1024) {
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

    fun page(filter: MediaFilter, query: String, offset: Int, limit: Int, count: Boolean): MediaPage {
        val db = database.readableDatabase
        val conditions = mutableListOf("state = 'ready'")
        val args = mutableListOf<String>()
        filter.mime?.let {
            conditions += "mime LIKE ?"
            args += it
        }
        val term = query.trim()
        if (term.isNotEmpty()) {
            conditions += "name LIKE ? ESCAPE '\\'"
            args += "%${term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")}%"
        }
        val where = conditions.joinToString(" AND ")
        val summary = if (count) {
            db.rawQuery("SELECT COUNT(*), COALESCE(SUM(bytes), 0) FROM media WHERE $where", args.toTypedArray()).use {
                it.moveToFirst()
                it.getInt(0) to it.getLong(1)
            }
        } else 0 to 0L
        val rows = db.rawQuery(
            "SELECT id, name, mime, bytes, duration, thumbnail FROM media WHERE $where " +
                "ORDER BY imported DESC, id DESC LIMIT ? OFFSET ?",
            (args + listOf(limit.toString(), offset.toString())).toTypedArray(),
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.entry()) } }
        return MediaPage(rows, summary.first, summary.second)
    }

    suspend fun add(uri: Uri, grantFlags: Int = 0): String {
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }?.takeIf { it.isNotBlank() } ?: "未命名媒体"
        val reportedMime = resolver.getType(uri)
        val mime = reportedMime?.takeIf { it.startsWith("image/") || it.startsWith("video/") }
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase(Locale.ROOT))
        if (mime == null || !(mime.startsWith("image/") || mime.startsWith("video/"))) {
            throw IOException("Unsupported media type")
        }
        val source = resolver.openInputStream(uri) ?: throw IOException("Media could not be opened")
        val id = source.use { stage(name, mime, it, uri) }
        try {
            SourceDocuments.retain(context, uri, grantFlags)
            publishStaged(listOf(id))
            return id
        } catch (error: Exception) {
            discardStaged(listOf(id))
            throw error
        }
    }

    private suspend fun stage(name: String, mime: String, input: InputStream, sourceUri: Uri?): String {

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
            crypto.write(originalPart(id), id) { output ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    job.ensureActive()
                    val length = input.read(buffer)
                    if (length == -1) break
                    output.write(buffer, 0, length)
                    size += length
                }
            }
            if (size == 0L) throw IOException("Empty media")
            job.ensureActive()
            publish(originalPart(id), original(id))
            val entry = MediaEntry(id, name, mime, size, 0, false)
            val preview = createThumbnail(entry)
            job.ensureActive()
            db.update("media", ContentValues().apply {
                put("bytes", size)
                put("duration", preview?.duration ?: 0)
                put("thumbnail", if (preview != null) 1 else 0)
                put("source_uri", sourceUri?.toString())
                put("source_pending", if (sourceUri == null) 0 else 1)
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

    suspend fun backup(uri: Uri, password: CharArray) {
        val destination = resolver.openOutputStream(uri, "wt") ?: throw IOException("Unable to open backup target")
        destination.use { output ->
            val media = page(MediaFilter.All, "", 0, Int.MAX_VALUE, count = false).entries
            VaultBackup.write(output, password, media) { crypto.input(original(it.id), it.id) }
        }
    }

    suspend fun restore(uri: Uri, password: CharArray): Int {
        val input = resolver.openInputStream(uri) ?: throw IOException("Unable to open backup")
        val staged = mutableListOf<String>()
        try {
            input.use { source ->
                VaultBackup.read(source, password) { name, mime, payload -> staged += stage(name, mime, payload, null) }
            }
            currentCoroutineContext().ensureActive()
            publishStaged(staged)
            return staged.size
        } catch (error: Exception) {
            discardStaged(staged)
            throw error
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
            "SELECT id, name, mime, bytes, duration, thumbnail, source_uri FROM media " +
                "WHERE state = 'ready' AND source_pending = 1 ORDER BY imported DESC, id DESC LIMIT ? OFFSET ?",
            arrayOf(limit.toString(), offset.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val uri = cursor.getString(6)?.let(Uri::parse)
                    add(SourceEntry(cursor.entry(), uri, uri in writable))
                }
            }
        }
    }

    private fun source(id: String): SourceEntry? {
        return database.readableDatabase.rawQuery(
            "SELECT id, name, mime, bytes, duration, thumbnail, source_uri FROM media " +
                "WHERE id = ? AND state = 'ready' AND source_pending = 1",
            arrayOf(id),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val uri = cursor.getString(6)?.let(Uri::parse)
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
                "SELECT id, name, mime, bytes, duration, thumbnail FROM media WHERE state = 'ready' AND mime LIKE 'video/%' " +
                    "AND (imported $comparison ? OR (imported = ? AND id $comparison ?)) " +
                    "ORDER BY imported $order, id $order LIMIT 1",
                arrayOf(record.first.toString(), record.first.toString(), entry.id),
            ).use { if (it.moveToFirst()) it.entry() else null }
        }
        return VideoStart(record.second, adjacent(newer = true), adjacent(newer = false))
    }

    fun saveVideoPosition(id: String, positionMs: Long) {
        database.writableDatabase.update("media", ContentValues().apply {
            put("played_ms", positionMs.coerceAtLeast(0))
        }, "id = ? AND state = 'ready' AND mime LIKE 'video/%'", arrayOf(id))
    }

    suspend fun export(entry: MediaEntry, uri: Uri) {
        val job = currentCoroutineContext()
        val destination = resolver.openOutputStream(uri, "wt") ?: throw IOException("Unable to open export target")
        destination.use { output ->
            crypto.input(original(entry.id), entry.id).use { input ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    job.ensureActive()
                    val size = input.read(buffer)
                    if (size == -1) break
                    output.write(buffer, 0, size)
                }
            }
        }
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

    fun thumbnail(entry: MediaEntry): Bitmap? {
        if (!entry.thumbnail) return null
        memoryThumbnails.get(entry.id)?.let { return it }
        val image = crypto.input(thumbnailFile(entry.id), entry.id, thumbnail = true).use {
            BitmapFactory.decodeStream(it)
        }
        if (image != null) memoryThumbnails.put(entry.id, image)
        return image
    }

    fun image(entry: MediaEntry, maxSize: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        crypto.input(original(entry.id), entry.id).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSize) sample *= 2
        val bitmap = crypto.input(original(entry.id), entry.id).use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val orientation = try {
            crypto.input(original(entry.id), entry.id).use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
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

    private fun createThumbnail(entry: MediaEntry): VideoFrame? {
        val temp = thumbnailPart(entry.id)
        val output = thumbnailFile(entry.id)
        return try {
            val frame = if (entry.video) videoFrame(entry) else image(entry, 480)?.let { VideoFrame(it, 0) }
            frame?.also {
                try {
                    crypto.write(temp, entry.id, thumbnail = true) { stream ->
                        val format = if (it.image.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                        if (!it.image.compress(format, 85, stream)) throw IOException("Thumbnail encoding failed")
                    }
                    publish(temp, output)
                } finally {
                    it.image.recycle()
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            temp.delete()
            null
        }
    }

    private fun videoFrame(entry: MediaEntry): VideoFrame? {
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
            return frame?.let { VideoFrame(it, duration) }
        } finally {
            try { retriever.release() } finally { source.close() }
        }
    }

    private fun purge(id: String) {
        memoryThumbnails.remove(id)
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

    private fun Cursor.entry() = MediaEntry(getString(0), getString(1), getString(2), getLong(3), getLong(4), getInt(5) != 0)

    private data class VideoFrame(val image: Bitmap, val duration: Long)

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

    private class Catalog(context: Context, file: File) : SQLiteOpenHelper(context, file.absolutePath, null, 3) {
        init { setWriteAheadLoggingEnabled(true) }

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE media (
                    id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, mime TEXT NOT NULL,
                    imported INTEGER NOT NULL, state TEXT NOT NULL, bytes INTEGER NOT NULL DEFAULT 0,
                    duration INTEGER NOT NULL DEFAULT 0, thumbnail INTEGER NOT NULL DEFAULT 0,
                    source_uri TEXT, source_pending INTEGER NOT NULL DEFAULT 1, played_ms INTEGER NOT NULL DEFAULT 0
                )""".trimIndent(),
            )
            db.execSQL("CREATE INDEX media_recent ON media(state, imported DESC, id DESC)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                db.execSQL("ALTER TABLE media ADD COLUMN source_uri TEXT")
                db.execSQL("ALTER TABLE media ADD COLUMN source_pending INTEGER NOT NULL DEFAULT 1")
            }
            if (oldVersion < 3) db.execSQL("ALTER TABLE media ADD COLUMN played_ms INTEGER NOT NULL DEFAULT 0")
        }
    }
}
