package com.mediacompact.app

import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.google.crypto.tink.streamingaead.PredefinedStreamingAeadParameters
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-protected backup of the whole library. Version 3 also carries each item's link, its cover bindings and
 * the app's settings; versions 1 and 2 are still read.
 */
internal object VaultBackup {
    private val legacyMagic = "MCVAULT1".encodeToByteArray()
    private val labelledMagic = "MCVAULT2".encodeToByteArray()
    private val magic = "MCVAULT3".encodeToByteArray()
    private const val MAX_SETTINGS = 256
    private const val SALT_SIZE = 16
    private const val MAX_KEYSET = 64 * 1024
    private const val MAX_STRING = 64 * 1024
    private const val MAX_RECORDS = 1_000_000

    suspend fun write(
        destination: OutputStream,
        password: CharArray,
        settings: Map<String, String>,
        media: List<MediaEntry>,
        markers: (MediaEntry) -> List<TimeMarker>,
        onProgress: ((index: Int, total: Int, name: String, writtenBytes: Long, totalBytes: Long) -> Unit)? = null,
        open: (MediaEntry) -> InputStream,
    ) {
        require(media.size <= MAX_RECORDS && settings.size <= MAX_SETTINGS)
        StreamingAeadConfig.register()
        val salt = ByteArray(SALT_SIZE).also(SecureRandom()::nextBytes)
        val context = magic + salt
        val keyset = KeysetHandle.generateNew(PredefinedStreamingAeadParameters.AES128_GCM_HKDF_1MB)
        val wrapped = TinkProtoKeysetFormat.serializeEncryptedKeyset(keyset, passwordAead(password, salt), context)
        val coroutine = currentCoroutineContext()
        val buffer = ByteArray(256 * 1024)
        val totalBytes = media.sumOf { it.bytes.coerceAtLeast(0L) }
        var writtenBytes = 0L
        DataOutputStream(BufferedOutputStream(destination)).use { outer ->
            outer.write(context)
            outer.writeInt(wrapped.size)
            outer.write(wrapped)
            val primitive = keyset.getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
            DataOutputStream(primitive.newEncryptingStream(outer, context)).use { output ->
                output.writeInt(settings.size)
                settings.forEach { (key, value) ->
                    output.writeString(key)
                    output.writeString(value)
                }
                output.writeInt(media.size)
                media.forEachIndexed { idx, item ->
                    coroutine.ensureActive()
                    onProgress?.invoke(idx + 1, media.size, item.name, writtenBytes, totalBytes)
                    output.writeString(item.name)
                    output.writeString(item.mime)
                    output.writeLong(item.bytes)
                    output.writeAnnotations(
                        MediaAnnotations(item.marked, item.tags, markers(item), link = item.link, key = item.id, covers = item.covers),
                    )
                    open(item).use { input ->
                        var remaining = item.bytes
                        while (remaining > 0) {
                            coroutine.ensureActive()
                            val size = input.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                            if (size < 0) throw EOFException("Media ended during backup")
                            output.write(buffer, 0, size)
                            remaining -= size
                            writtenBytes += size
                            onProgress?.invoke(idx + 1, media.size, item.name, writtenBytes, totalBytes)
                        }
                        if (input.read() != -1) throw IOException("Unexpected media length")
                    }
                }
            }
        }
    }

    suspend fun read(
        source: InputStream,
        password: CharArray,
        onSettings: (Map<String, String>) -> Unit,
        onRecord: ((index: Int, total: Int, name: String, bytes: Long) -> Unit)? = null,
        restore: suspend (String, String, MediaAnnotations, InputStream) -> Unit,
    ) {
        StreamingAeadConfig.register()
        val coroutine = currentCoroutineContext()
        DataInputStream(BufferedInputStream(source)).use { outer ->
            val signature = outer.readField(magic.size)
            val legacy = signature.contentEquals(legacyMagic)
            val current = signature.contentEquals(magic)
            if (!legacy && !current && !signature.contentEquals(labelledMagic)) throw IOException("Unrecognized media backup")
            val salt = outer.readField(SALT_SIZE)
            val context = signature + salt
            val keyLength = outer.readInt()
            if (keyLength !in 1..MAX_KEYSET) throw IOException("Invalid backup keyset length")
            val keyset = TinkProtoKeysetFormat.parseEncryptedKeyset(outer.readField(keyLength), passwordAead(password, salt), context)
            val primitive = keyset.getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
            DataInputStream(BufferedInputStream(primitive.newDecryptingStream(outer, context))).use { input ->
                if (current) {
                    val settingCount = input.readInt()
                    if (settingCount !in 0..MAX_SETTINGS) throw IOException("Invalid settings count")
                    onSettings(buildMap { repeat(settingCount) { put(input.readString(), input.readString()) } })
                }
                val count = input.readInt()
                if (count !in 0..MAX_RECORDS) throw IOException("Invalid backup item count")
                repeat(count) { idx ->
                    coroutine.ensureActive()
                    val name = input.readString()
                    val mime = input.readString()
                    val bytes = input.readLong()
                    if (bytes <= 0 || !supportedMime(mime)) {
                        throw IOException("Invalid media record")
                    }
                    val annotations = if (legacy) MediaAnnotations() else input.readAnnotations(mime.startsWith("video/"), current)
                    onRecord?.invoke(idx + 1, count, name, bytes)
                    restore(name, mime, annotations, RecordInput(input, bytes))
                }
                if (input.read() != -1) throw IOException("Unexpected data at the end of the backup")
            }
        }
    }

    private fun DataOutputStream.writeAnnotations(annotations: MediaAnnotations) {
        if (annotations.tags.size > MAX_RECORDS || annotations.markers.size > MAX_RECORDS) {
            throw IOException("Too many media annotations")
        }
        writeBoolean(annotations.marked)
        writeInt(annotations.tags.size)
        annotations.tags.forEach { writeString(it.name) }
        writeInt(annotations.markers.size)
        annotations.markers.forEach { marker ->
            writeLong(marker.timeMs)
            writeString(marker.label)
        }
        if (annotations.covers.size > MAX_RECORDS) throw IOException("Too many covers")
        writeString(annotations.key.orEmpty())
        writeBoolean(annotations.link != null)
        annotations.link?.let { writeString(it) }
        writeInt(annotations.covers.size)
        annotations.covers.forEach { writeString(it) }
    }

    private suspend fun DataInputStream.readAnnotations(video: Boolean, extended: Boolean): MediaAnnotations {
        val coroutine = currentCoroutineContext()
        val marked = readBoolean()
        val tagCount = readInt()
        if (tagCount !in 0..MAX_RECORDS) throw IOException("Invalid tag count")
        val tags = buildList {
            repeat(tagCount) {
                coroutine.ensureActive()
                add(mediaTag(readString()) ?: throw IOException("Invalid media tag"))
            }
        }
        val markerCount = readInt()
        if (markerCount !in 0..MAX_RECORDS || (!video && markerCount != 0)) throw IOException("Invalid marker count")
        val markers = buildList {
            repeat(markerCount) {
                coroutine.ensureActive()
                val time = readLong()
                if (time < 0) throw IOException("Invalid marker position")
                add(TimeMarker(UUID.randomUUID().toString(), time, readString()))
            }
        }
        if (!extended) return MediaAnnotations(marked, tags, markers)
        val key = readString().takeIf { it.isNotEmpty() }
        // A link that no longer looks valid is dropped rather than failing the whole restore.
        val link = if (readBoolean()) normalizeLink(readString()) else null
        val coverCount = readInt()
        if (coverCount !in 0..MAX_RECORDS) throw IOException("Invalid cover count")
        val covers = buildList {
            repeat(coverCount) {
                coroutine.ensureActive()
                add(readString())
            }
        }
        return MediaAnnotations(marked, tags, markers, link = link, key = key, covers = if (video) covers else emptyList())
    }

    private fun DataOutputStream.writeString(value: String) {
        val encoded = value.encodeToByteArray()
        if (encoded.size > MAX_STRING) throw IOException("Backup metadata is too long")
        writeInt(encoded.size)
        write(encoded)
    }

    private fun DataInputStream.readString(): String {
        val length = readInt()
        if (length !in 0..MAX_STRING) throw IOException("Invalid backup metadata length")
        return readField(length).decodeToString()
    }

    private fun DataInputStream.readField(size: Int) = ByteArray(size).also(::readFully)

    private fun passwordAead(password: CharArray, salt: ByteArray): Aead {
        val spec = PBEKeySpec(password, salt, 600_000, 256)
        val material = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        val key = SecretKeySpec(material, "AES")
        material.fill(0)
        return object : Aead {
            override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key)
                check(cipher.iv.size == 12)
                cipher.updateAAD(associatedData)
                return cipher.iv + cipher.doFinal(plaintext)
            }

            override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray {
                if (ciphertext.size < 28) throw IOException("Truncated backup keyset")
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, ciphertext, 0, 12))
                cipher.updateAAD(associatedData)
                return cipher.doFinal(ciphertext, 12, ciphertext.size - 12)
            }
        }
    }

    private class RecordInput(private val input: InputStream, private var remaining: Long) : InputStream() {
        override fun read(buffer: ByteArray, offset: Int, size: Int): Int {
            if (size == 0) return 0
            if (remaining == 0L) return -1
            val count = input.read(buffer, offset, minOf(remaining, size.toLong()).toInt())
            if (count < 0) throw EOFException("Media record is truncated")
            remaining -= count
            return count
        }

        override fun read(): Int {
            if (remaining == 0L) return -1
            val byte = input.read()
            if (byte < 0) throw EOFException("Media record is truncated")
            remaining--
            return byte
        }
    }
}
