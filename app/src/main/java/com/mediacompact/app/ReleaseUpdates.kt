package com.mediacompact.app

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal sealed interface UpdateResult {
    data object Idle : UpdateResult
    data object Checking : UpdateResult
    data class Current(val latest: String) : UpdateResult
    data class Available(val version: String, val download: String) : UpdateResult
    data object Failed : UpdateResult
}

internal object ReleaseUpdates {
    private const val REPOSITORY = "Gurara-nya/media-compact"
    private const val MAX_RESPONSE = 512 * 1024
    const val PROJECT = "https://github.com/$REPOSITORY"
    private val versionPattern = Regex("v?(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})")

    fun check(installed: String): UpdateResult {
        val connection = URL("https://api.github.com/repos/$REPOSITORY/releases/latest")
            .openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 7_000
            connection.readTimeout = 7_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2026-03-10")
            connection.setRequestProperty("User-Agent", "MediaCompact/$installed")
            if (connection.responseCode != 200) throw IOException("Release metadata request failed")
            val bytes = connection.inputStream.use { input ->
                val result = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count == -1) break
                    if (result.size() + count > MAX_RESPONSE) throw IOException("Release metadata exceeds the size limit")
                    result.write(buffer, 0, count)
                }
                result.toByteArray()
            }
            return resolve(installed, JSONObject(bytes.decodeToString()))
        } finally {
            connection.disconnect()
        }
    }

    internal fun resolve(installed: String, response: JSONObject): UpdateResult {
        if (response.optBoolean("draft") || response.optBoolean("prerelease")) return UpdateResult.Failed
        val current = parse(installed) ?: return UpdateResult.Failed
        val tag = response.optString("tag_name")
        val newest = parse(tag) ?: return UpdateResult.Failed
        if (newest <= current) return UpdateResult.Current(tag.removePrefix("v"))
        val expected = "$PROJECT/releases/download/$tag/MediaCompact.apk"
        val assets = response.optJSONArray("assets") ?: return UpdateResult.Failed
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            if (asset.optString("name") == "MediaCompact.apk" && asset.optString("browser_download_url") == expected) {
                return UpdateResult.Available(tag.removePrefix("v"), expected)
            }
        }
        return UpdateResult.Failed
    }

    private fun parse(value: String): Version? {
        val parts = versionPattern.matchEntire(value)?.groupValues ?: return null
        return Version(parts[1].toInt(), parts[2].toInt(), parts[3].toInt())
    }

    private data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
        override fun compareTo(other: Version) = compareValuesBy(this, other, Version::major, Version::minor, Version::patch)
    }
}
