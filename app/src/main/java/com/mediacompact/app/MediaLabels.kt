package com.mediacompact.app

import java.text.Normalizer
import java.util.Locale

internal data class MediaTag(val key: String, val name: String)

internal data class TimeMarker(val id: String, val timeMs: Long, val label: String)

internal data class MediaAnnotations(
    val marked: Boolean = false,
    val tags: List<MediaTag> = emptyList(),
    val markers: List<TimeMarker> = emptyList(),
)

internal fun tagKey(value: String): String =
    Normalizer.normalize(value.trim().removePrefix("#").trim().lowercase(Locale.ROOT), Normalizer.Form.NFKC)

internal fun mediaTag(value: String): MediaTag? {
    val name = value.trim().removePrefix("#").trim()
    if (name.isEmpty() || name.any { it.isISOControl() } || name.length > 64) return null
    return MediaTag(tagKey(name), name)
}
