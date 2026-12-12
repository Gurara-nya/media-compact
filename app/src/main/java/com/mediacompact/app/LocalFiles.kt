package com.mediacompact.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Size
import android.webkit.MimeTypeMap
import java.io.IOException
import java.util.Locale

/**
 * Files opened straight from the device rather than imported: they are read through the system's content resolver,
 * never copied into the vault, and only remembered for as long as the app process lives.
 */
internal class LocalFiles(private val context: Context) {
    private val resolver = context.contentResolver

    /** Reads what the gallery needs to show and play a picked file; null when it is not a picture, video or sound. */
    fun describe(uri: Uri): MediaEntry? {
        if (uri.scheme != "content") return null
        var name: String? = null
        var size = 0L
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst()) {
                    name = if (it.isNull(0)) null else it.getString(0)
                    size = if (it.isNull(1)) 0L else it.getLong(1)
                }
            }
        }
        val label = name?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "未命名文件"
        val extension = label.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mime = runCatching { resolver.getType(uri) }.getOrNull()?.takeIf(::supportedMime)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)?.takeIf(::supportedMime)
            ?: return null
        var duration = 0L
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        if (!mime.startsWith("image/")) {
            runCatching {
                withRetriever(uri) { retriever ->
                    fun text(key: Int) = retriever.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
                    duration = text(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
                    if (mime.startsWith("audio/")) {
                        title = text(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        artist = text(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                            ?: text(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                        album = text(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    }
                }
            }
        }
        return MediaEntry(
            id = PREFIX + uri, name = label, mime = mime, bytes = size, duration = duration, thumbnail = true,
            title = title, artist = artist, album = album, source = uri.toString(),
        )
    }

    fun thumbnail(entry: MediaEntry): Bitmap? {
        if (entry.audio) return albumArt(entry, THUMBNAIL)
        val uri = uri(entry)
        if (Build.VERSION.SDK_INT >= 29) {
            runCatching { resolver.loadThumbnail(uri, Size(THUMBNAIL, THUMBNAIL), null) }.getOrNull()?.let { return it }
        }
        return runCatching {
            if (entry.video) {
                withRetriever(uri) { retriever ->
                    retriever.getFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { scaleDown(it, THUMBNAIL) }
                }
            } else {
                image(entry, THUMBNAIL)
            }
        }.getOrNull()
    }

    fun image(entry: MediaEntry, maxSize: Int): Bitmap? = runCatching {
        val uri = uri(entry)
        decodeOriented({ resolver.openInputStream(uri) ?: throw IOException("The file could not be opened") }, maxSize)
    }.getOrNull()

    fun albumArt(entry: MediaEntry, maxSize: Int): Bitmap? = runCatching {
        withRetriever(uri(entry)) { retriever -> retriever.embeddedPicture?.let { decodeScaled(it, maxSize) } }
    }.getOrNull()

    fun details(entry: MediaEntry): MediaDetails {
        val uri = uri(entry)
        return if (entry.video || entry.audio) {
            withRetriever(uri, ::retrieverDetails)
        } else {
            imageDetails { resolver.openInputStream(uri) ?: throw IOException("The file could not be opened") }
        }
    }

    private fun <T> withRetriever(uri: Uri, read: (MediaMetadataRetriever) -> T): T {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            return read(retriever)
        } finally {
            retriever.release()
        }
    }

    private fun scaleDown(frame: Bitmap, maxSize: Int): Bitmap {
        val scale = minOf(1f, maxSize / maxOf(frame.width, frame.height).toFloat())
        if (scale >= 1f) return frame
        return Bitmap.createScaledBitmap(
            frame, (frame.width * scale).toInt().coerceAtLeast(1), (frame.height * scale).toInt().coerceAtLeast(1), true,
        ).also { if (it !== frame) frame.recycle() }
    }

    companion object {
        /** Media ids of opened files start with this, followed by their content URI. */
        const val PREFIX = "local:"
        private const val THUMBNAIL = 480

        fun uri(entry: MediaEntry): Uri = Uri.parse(entry.source ?: entry.id.removePrefix(PREFIX))

        /** The content URI behind a media id, or null when the id belongs to the vault. */
        fun uri(id: String): Uri? = if (id.startsWith(PREFIX)) Uri.parse(id.removePrefix(PREFIX)).takeIf { it.scheme == "content" } else null

        /** System picker for pictures, videos and sounds to open without importing them. */
        fun picker(): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "video/*", "image/*"))
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
