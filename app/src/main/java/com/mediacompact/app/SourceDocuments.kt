package com.mediacompact.app

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.IOException

internal data class SourceEntry(val media: MediaEntry, val uri: Uri?, val writable: Boolean)

internal data class SourceDocument(val name: String, val bytes: Long?, val modified: Long?, val path: String? = null)

internal enum class SourceAccess { Document, MediaStore }

internal data class SourceRemoval(
    val media: MediaEntry,
    val uri: Uri,
    val sourceName: String,
    val access: SourceAccess = SourceAccess.Document,
    val path: String? = null,
)

internal class SourceUnavailableException : IOException()
internal class SourceMismatchException : IOException()
internal class AmbiguousSourceException : IOException()
internal class VaultVerificationException(cause: Exception) : IOException(cause)

internal object SourceDocuments {
    private const val READ_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    fun picker(multiple: Boolean) = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "*/*"
        putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*", "audio/*"))
        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple)
        putExtra(Intent.EXTRA_LOCAL_ONLY, true)
        addFlags(READ_WRITE or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
    }

    fun selection(result: Intent?) = buildList {
        result?.data?.let(::add)
        result?.clipData?.let { clip ->
            for (index in 0 until clip.itemCount) clip.getItemAt(index).uri?.let(::add)
        }
    }.distinct()

    fun retain(context: Context, uri: Uri, flags: Int): Boolean {
        if (!DocumentsContract.isDocumentUri(context, uri)) return false
        if (flags and READ_WRITE == READ_WRITE) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, READ_WRITE) }
        }
        return hasWriteGrant(context.contentResolver, uri)
    }

    fun hasWriteGrant(resolver: ContentResolver, uri: Uri) = resolver.persistedUriPermissions.any {
        it.uri == uri && it.isReadPermission && it.isWritePermission
    }

    fun release(resolver: ContentResolver, uri: Uri) {
        val grant = resolver.persistedUriPermissions.find { it.uri == uri } ?: return
        val flags = (if (grant.isReadPermission) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0) or
            (if (grant.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
        if (flags != 0) runCatching { resolver.releasePersistableUriPermission(uri, flags) }
    }

    fun inspect(context: Context, uri: Uri): SourceDocument {
        if (!DocumentsContract.isDocumentUri(context, uri) ||
            context.checkUriPermission(uri, Process.myPid(), Process.myUid(), READ_WRITE) != PackageManager.PERMISSION_GRANTED
        ) throw SourceUnavailableException()

        val columns = arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS)
        return context.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst() || cursor.getInt(3) and Document.FLAG_SUPPORTS_DELETE == 0) {
                throw SourceUnavailableException()
            }
            SourceDocument(
                name = cursor.getString(0) ?: "原文件",
                bytes = if (cursor.isNull(1)) null else cursor.getLong(1),
                modified = if (cursor.isNull(2)) null else cursor.getLong(2),
            )
        } ?: throw SourceUnavailableException()
    }
}
