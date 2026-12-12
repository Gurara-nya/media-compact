package com.mediacompact.app

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.core.content.ContextCompat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal object DeviceMediaSources {
    val supported: Boolean get() = Build.VERSION.SDK_INT >= 30

    fun permissions(mime: String): Array<String> {
        val audio = mime.startsWith("audio/")
        val media = when {
            Build.VERSION.SDK_INT < 33 -> Manifest.permission.READ_EXTERNAL_STORAGE
            mime.startsWith("video/") -> Manifest.permission.READ_MEDIA_VIDEO
            audio -> Manifest.permission.READ_MEDIA_AUDIO
            else -> Manifest.permission.READ_MEDIA_IMAGES
        }
        // Partial "selected photos" access only exists for pictures and videos.
        return if (Build.VERSION.SDK_INT >= 34 && !audio) {
            arrayOf(media, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        } else {
            arrayOf(media)
        }
    }

    fun canRead(context: Context, mime: String) = permissions(mime).any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun equivalent(context: Context, document: Uri?): Uri? {
        if (!supported || document == null || !DocumentsContract.isDocumentUri(context, document)) return null
        return runCatching { MediaStore.getMediaUri(context, document) }.getOrNull()
    }

    fun inspect(resolver: ContentResolver, uri: Uri): SourceDocument {
        if (!supported || uri.authority != MediaStore.AUTHORITY) throw SourceUnavailableException()
        val columns = arrayOf(MediaColumns.DISPLAY_NAME, MediaColumns.SIZE, MediaColumns.DATE_MODIFIED, MediaColumns.RELATIVE_PATH)
        return resolver.query(uri, columns, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val name = cursor.getString(0) ?: return@use null
            SourceDocument(name, cursor.getLong(1), cursor.getLong(2), cursor.getString(3)?.let { "$it$name" } ?: name)
        } ?: throw SourceUnavailableException()
    }

    suspend fun find(context: Context, entry: MediaEntry, matches: suspend (Uri) -> Boolean): Uri {
        if (!supported || !canRead(context, entry.mime)) throw SourceUnavailableException()
        val resolver = context.contentResolver
        val coroutine = currentCoroutineContext()
        val columns = arrayOf(MediaColumns._ID, MediaColumns.VOLUME_NAME)
        var match: Uri? = null
        resolver.query(
            collection(entry.mime, MediaStore.VOLUME_EXTERNAL), columns,
            "${MediaColumns.SIZE} = ?", arrayOf(entry.bytes.toString()), null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                coroutine.ensureActive()
                val volume = cursor.getString(1) ?: continue
                val uri = ContentUris.withAppendedId(collection(entry.mime, volume), cursor.getLong(0))
                if (matches(uri)) {
                    if (match != null) throw AmbiguousSourceException()
                    match = uri
                }
            }
        }
        return match ?: throw SourceMismatchException()
    }

    private fun collection(mime: String, volume: String) = when {
        mime.startsWith("video/") -> MediaStore.Video.Media.getContentUri(volume)
        mime.startsWith("audio/") -> MediaStore.Audio.Media.getContentUri(volume)
        else -> MediaStore.Images.Media.getContentUri(volume)
    }
}
