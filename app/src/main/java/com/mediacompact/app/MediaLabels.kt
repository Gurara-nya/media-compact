package com.mediacompact.app

import java.text.Normalizer
import java.util.Locale

internal data class MediaTag(val key: String, val name: String)

internal data class TimeMarker(val id: String, val timeMs: Long, val label: String)

internal data class MediaAnnotations(
    val marked: Boolean = false,
    val tags: List<MediaTag> = emptyList(),
    val markers: List<TimeMarker> = emptyList(),
    /** The item's link, if it has one. */
    val link: String? = null,
    /** The item's id in the library it was backed up from, so cover bindings can be rebuilt on restore. */
    val key: String? = null,
    /** For a video: ids (as in [key]) of the pictures stacked on it as covers, top one first. */
    val covers: List<String> = emptyList(),
)

internal fun tagKey(value: String): String =
    Normalizer.normalize(value.trim().removePrefix("#").trim().lowercase(Locale.ROOT), Normalizer.Form.NFKC)

internal fun mediaTag(value: String): MediaTag? {
    val name = value.trim().removePrefix("#").trim()
    if (name.isEmpty() || name.any { it.isISOControl() } || name.length > 64) return null
    return MediaTag(tagKey(name), name)
}

/** Section keys of the grouped library: favourites first, then one per tag, then everything without a tag. */
internal const val FavoritesSection = "fav"
internal const val UntaggedSection = "untagged"

internal fun sectionKey(tag: MediaTag) = "tag:${tag.key}"

/** Grid and shared-element key of one tile; an item shown in several sections gets one per section. */
internal fun tileKey(section: String?, id: String) = if (section == null) id else "$section/$id"
