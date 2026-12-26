package com.mediacompact.app

import android.content.ClipData
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.OpenableColumns
import java.io.FileNotFoundException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Zero-disk decrypted sharing: streams encrypted vault media directly over a kernel pipe to the chosen
 * share target without ever writing an unencrypted temporary file to flash storage. Tokens expire on a
 * short lease and are wiped immediately whenever the privacy lock engages.
 */
class VaultShareProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String? = resolve(uri)?.entry?.mime

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val grant = resolve(uri) ?: return null
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val cursor = MatrixCursor(columns, 1)
        val row = cursor.newRow()
        for (column in columns) {
            when (column) {
                OpenableColumns.DISPLAY_NAME -> row.add(grant.entry.name)
                OpenableColumns.SIZE -> row.add(grant.entry.bytes)
                else -> row.add(null)
            }
        }
        return cursor
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("Read-only share stream")
        val grant = resolve(uri) ?: throw FileNotFoundException("Share link expired")
        val appContext = context?.applicationContext ?: throw FileNotFoundException("No context")
        val library = MediaLibrary.shared(appContext)
        return openPipeHelper(uri, grant.entry.mime, null, grant.entry.id) { output, _, _, _, mediaId ->
            val id = mediaId ?: return@openPipeHelper
            ParcelFileDescriptor.AutoCloseOutputStream(output).use { sink ->
                library.openDecryptedStream(id).use { source ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        val read = source.read(buffer)
                        if (read == -1) break
                        sink.write(buffer, 0, read)
                    }
                }
            }
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private fun resolve(uri: Uri): ShareGrant? {
        val token = uri.pathSegments.firstOrNull() ?: return null
        val grant = grants[token] ?: return null
        if (SystemClock.elapsedRealtime() > grant.expiresAt) {
            grants.remove(token)
            return null
        }
        return grant
    }

    internal data class ShareGrant(val entry: MediaEntry, val expiresAt: Long)

    internal companion object {
        private const val LEASE_MS = 15 * 60_000L
        private val grants = ConcurrentHashMap<String, ShareGrant>()

        fun revokeAll() = grants.clear()

        private fun authority(context: Context) = "${context.packageName}.share"

        private fun issueUri(context: Context, entry: MediaEntry): Uri {
            // Sweep expired grants first so long sessions accumulate nothing.
            val now = SystemClock.elapsedRealtime()
            grants.entries.removeIf { it.value.expiresAt < now }
            if (entry.local) return LocalFiles.uri(entry)
            val token = UUID.randomUUID().toString()
            grants[token] = ShareGrant(entry, now + LEASE_MS)
            val safeName = entry.name.ifBlank { "media" }
            return Uri.Builder()
                .scheme("content")
                .authority(authority(context))
                .appendPath(token)
                .appendPath(safeName)
                .build()
        }

        fun shareIntent(context: Context, entries: List<MediaEntry>): Intent? {
            if (entries.isEmpty()) return null
            val uris = ArrayList(entries.map { issueUri(context, it) })
            val mime = commonMime(entries)
            val send = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uris.single())
                    clipData = ClipData.newRawUri(entries.single().name, uris.single())
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = mime
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    val clip = ClipData.newRawUri(entries.first().name, uris.first())
                    for (index in 1 until uris.size) clip.addItem(ClipData.Item(uris[index]))
                    clipData = clip
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            return Intent.createChooser(send, if (uris.size == 1) "分享媒体" else "分享 ${uris.size} 项媒体").apply {
                addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            }
        }

        private fun commonMime(entries: List<MediaEntry>): String {
            val first = entries.first().mime
            if (entries.all { it.mime == first }) return first
            val prefix = first.substringBefore('/', "")
            if (prefix.isNotEmpty() && entries.all { it.mime.startsWith("$prefix/") }) return "$prefix/*"
            return "*/*"
        }
    }
}

/** Parsed external media URIs and optional URL shared or opened into Media Compact from another app. */
internal data class IncomingPayload(
    val uris: List<Uri>,
    val link: String?,
    val viewOnly: Boolean,
)

internal object IncomingIntents {
    private val urlPattern = Regex("""(?:https?://|tg://|magnet:\?)[^\s<>"]+""", RegexOption.IGNORE_CASE)

    fun parse(context: Context, intent: Intent?): IncomingPayload? {
        if (intent == null) return null
        val action = intent.action ?: return null
        if (action != Intent.ACTION_VIEW && action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) {
            return null
        }
        val ownShareAuthority = "${context.packageName}.share"
        val rawUris = mutableListOf<Uri>()
        when (action) {
            Intent.ACTION_VIEW -> intent.data?.let(rawUris::add)
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                (intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri)?.let(rawUris::add)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let(rawUris::addAll)
            }
        }
        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let(rawUris::add)
        }
        val safeUris = rawUris.distinct().filter { uri ->
            uri.scheme == "content" && uri.authority != ownShareAuthority
        }
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        val link = urlPattern.find(text)?.value?.let(::normalizeLink)
        if (safeUris.isEmpty()) return null
        return IncomingPayload(
            uris = safeUris,
            link = link,
            viewOnly = action == Intent.ACTION_VIEW,
        )
    }
}
