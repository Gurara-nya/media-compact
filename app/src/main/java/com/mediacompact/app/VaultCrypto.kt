package com.mediacompact.app

import android.util.AtomicFile
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.google.crypto.tink.integration.android.AndroidKeystoreKmsClient
import com.google.crypto.tink.streamingaead.PredefinedStreamingAeadParameters
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.OutputStream
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.channels.SeekableByteChannel
import java.nio.file.StandardOpenOption

internal class VaultCrypto(private val root: File) {
    private val streamAead by lazy {
        StreamingAeadConfig.register()
        val keyFile = AtomicFile(File(root, "library.keyset"))
        val keyUri = "android-keystore://media-compact-library-v1"
        val keyContext = "com.mediacompact.app/library/v1".encodeToByteArray()
        val handle = if (keyFile.baseFile.exists()) {
            val masterKey = AndroidKeystoreKmsClient().getAead(keyUri)
            TinkProtoKeysetFormat.parseEncryptedKeyset(keyFile.readFully(), masterKey, keyContext)
        } else {
            check(File(root, "media").list().isNullOrEmpty()) { "The media keyset is missing" }
            val masterKey = AndroidKeystoreKmsClient.getOrGenerateNewAeadKey(keyUri)
            val newKey = KeysetHandle.generateNew(PredefinedStreamingAeadParameters.AES128_GCM_HKDF_1MB)
            val encrypted = TinkProtoKeysetFormat.serializeEncryptedKeyset(newKey, masterKey, keyContext)
            val output = keyFile.startWrite()
            try {
                output.write(encrypted)
                keyFile.finishWrite(output)
            } catch (error: Exception) {
                keyFile.failWrite(output)
                throw error
            }
            newKey
        }
        handle.getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
    }

    fun write(file: File, id: String, thumbnail: Boolean = false, block: (OutputStream) -> Unit) {
        val primitive = streamAead
        FileOutputStream(file).use { raw ->
            val openUntilSync = object : FilterOutputStream(raw) {
                override fun write(buffer: ByteArray, offset: Int, length: Int) {
                    raw.write(buffer, offset, length)
                }

                override fun close() = flush()
            }
            primitive.newEncryptingStream(openUntilSync, context(id, thumbnail)).use(block)
            raw.fd.sync()
        }
    }

    fun channel(file: File, id: String, thumbnail: Boolean = false): SeekableByteChannel {
        val primitive = streamAead
        val source = FileChannel.open(file.toPath(), StandardOpenOption.READ)
        return try {
            primitive.newSeekableDecryptingChannel(source, context(id, thumbnail))
        } catch (error: Exception) {
            source.close()
            throw error
        }
    }

    fun input(file: File, id: String, thumbnail: Boolean = false) =
        Channels.newInputStream(channel(file, id, thumbnail))

    private fun context(id: String, thumbnail: Boolean) =
        "media-compact/v1/${if (thumbnail) "thumbnail" else "original"}/$id".encodeToByteArray()
}
