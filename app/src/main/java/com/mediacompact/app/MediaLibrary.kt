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
import android.provider.OpenableColumns
import android.util.LruCache
import android.webkit.MimeTypeMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.UUID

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

internal class MediaLibrary(context: Context) {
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

    suspend fun add(uri: Uri) {
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }?.takeIf { it.isNotBlank() } ?: "未命名媒体"
        val reportedMime = resolver.getType(uri)
        val mime = reportedMime?.takeIf { it.startsWith("image/") || it.startsWith("video/") }
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase(Locale.ROOT))
        if (mime == null || !(mime.startsWith("image/") || mime.startsWith("video/"))) {
            throw IOException("Unsupported media type")
        }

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
            val source = resolver.openInputStream(uri) ?: throw IOException("Media could not be opened")
            source.use { input ->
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
                put("state", "ready")
            }, "id = ?", arrayOf(id))
        } catch (error: Exception) {
            runCatching {
                purge(id)
                db.delete("media", "id = ?", arrayOf(id))
            }
            throw error
        }
    }

    fun delete(entry: MediaEntry) {
        val db = database.writableDatabase
        db.update("media", ContentValues().apply { put("state", "deleting") }, "id = ?", arrayOf(entry.id))
        purge(entry.id)
        db.delete("media", "id = ?", arrayOf(entry.id))
    }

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

    private class Catalog(context: Context, file: File) : SQLiteOpenHelper(context, file.absolutePath, null, 1) {
        init { setWriteAheadLoggingEnabled(true) }

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE media (
                    id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, mime TEXT NOT NULL,
                    imported INTEGER NOT NULL, state TEXT NOT NULL, bytes INTEGER NOT NULL DEFAULT 0,
                    duration INTEGER NOT NULL DEFAULT 0, thumbnail INTEGER NOT NULL DEFAULT 0
                )""".trimIndent(),
            )
            db.execSQL("CREATE INDEX media_recent ON media(state, imported DESC, id DESC)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }
}
