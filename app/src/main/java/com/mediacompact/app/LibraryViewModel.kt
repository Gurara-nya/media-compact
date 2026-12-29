package com.mediacompact.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.PowerManager
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class TransferKind { Import, Export, Backup, Restore }

internal data class TransferProgress(
    val kind: TransferKind,
    val title: String,
    val fileName: String? = null,
    val sizeLabel: String? = null,
    val fraction: Float? = null,
    val cancellable: Boolean = false,
)

internal data class LibraryState(
    val filter: MediaFilter = MediaFilter.All,
    val sort: MediaSort = MediaSort.Newest,
    val reverseSort: Boolean = false,
    val query: String = "",
    val selectedTag: MediaTag? = null,
    val inProgressOnly: Boolean = false,
    val withLinkOnly: Boolean = false,
    val untaggedOnly: Boolean = false,
    /** Show the library in collapsible sections, one per tag, with favourites first. */
    val grouped: Boolean = false,
    val collapsed: Set<String> = emptySet(),
    val catalogTags: List<MediaTag> = emptyList(),
    val items: List<MediaEntry> = emptyList(),
    val count: Int = 0,
    val bytes: Long = 0,
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val busy: String? = null,
    val progress: Float? = null,
    val transfer: TransferProgress? = null,
    val message: String? = null,
    val batchMoveIds: List<String> = emptyList(),
    val opened: MediaEntry? = null,
    /**
     * Section the viewer was opened from when the library is grouped; it pages through that section only. It stays
     * set while the viewer closes, so the closing page still flies back to the tile in that section.
     */
    val openedSection: String? = null,
    /** Bumped each time the viewer opens from closed; section membership is fixed per viewer session. */
    val viewerSession: Int = 0,
)

/** Progress and result of the duplicate search. */
internal sealed interface DuplicateScan {
    data object Idle : DuplicateScan
    data class Scanning(val done: Int, val total: Int) : DuplicateScan
    data class Found(val groups: List<List<MediaEntry>>) : DuplicateScan
    data object Failed : DuplicateScan
}

/**
 * Turns what the user typed into a link that can be opened: web addresses (a missing `https://` is added),
 * Telegram `tg:` links and magnet links. Null when it is none of those.
 */
internal fun normalizeLink(input: String): String? {
    val text = input.trim()
    if (text.isEmpty() || text.length > 2_048 || text.any { it.isWhitespace() || it.isISOControl() }) return null
    val scheme = linkScheme(text)
    val full = when {
        scheme in LinkSchemes -> text
        // No scheme ("t.me/…"), or a host with a port ("example.com:8080/…"): a web address.
        scheme == null || text.substringAfter(':').firstOrNull()?.isDigit() == true -> "https://$text"
        else -> return null
    }
    val uri = runCatching { Uri.parse(full).normalizeScheme() }.getOrNull() ?: return null
    return when (uri.scheme) {
        "http", "https" -> uri.toString().takeIf { !uri.host.isNullOrBlank() }
        "tg", "magnet" -> uri.toString()
        else -> null
    }
}

private val LinkSchemes = setOf("http", "https", "tg", "magnet")

/** The scheme of [text] as RFC 3986 defines it (a letter, then letters, digits, `+`, `-` or `.`), lower-cased. */
private fun linkScheme(text: String): String? {
    val colon = text.indexOf(':')
    if (colon <= 0) return null
    val candidate = text.substring(0, colon)
    if (!candidate.first().isLetter() || candidate.any { !(it.isLetterOrDigit() || it == '+' || it == '-' || it == '.') }) return null
    return candidate.lowercase(java.util.Locale.ROOT)
}

/** Files opened from the device while locked: kept in memory only, never added to the vault. */
internal data class LocalState(
    val items: List<MediaEntry> = emptyList(),
    val opened: MediaEntry? = null,
    val loading: Boolean = false,
    val message: String? = null,
)

internal data class SettingsState(
    val storage: LibraryStorage? = null,
    val sources: List<SourceEntry> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
    val removal: SourceRemoval? = null,
    val batchRemoval: List<SourceRemoval> = emptyList(),
    val lookupPermission: MediaEntry? = null,
    val findingSource: Boolean = false,
    val update: UpdateResult = UpdateResult.Idle,
    val lastBackupAt: Long = 0,
    val autoLock: Boolean = false,
    val biometricAvailable: Boolean = false,
    val biometricUnlock: Boolean = false,
    val pinLength: Int = PrivacyLock.DEFAULT_PIN.length,
    val defaultPin: Boolean = true,
    /** Keep a playing video's sound going when the app is left. */
    val backgroundVideo: Boolean = true,
    /** Shrink a playing video into a floating window when the app is left. */
    val autoPip: Boolean = false,
    /** The system lets the app keep running in the background (battery optimisation is off for it). */
    val unrestricted: Boolean = false,
    /** Keep videos muted, with a warning, while no headphones are connected. */
    val muteWithoutHeadphones: Boolean = false,
    /** Length of the unlock PIN a restored backup carried, while it waits for the user to confirm it. */
    val backupPin: Int? = null,
)

internal class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    val library = MediaLibrary.shared(application)
    private val preferences = application.getSharedPreferences("media_compact_settings", Context.MODE_PRIVATE)
    private val mutableState = MutableStateFlow(
        run {
            val storedSort = MediaSort.entries.firstOrNull { it.name == preferences.getString("sort", null) } ?: MediaSort.Newest
            val normalizedSort = if (storedSort == MediaSort.Oldest) MediaSort.Newest else storedSort
            val storedReverse = preferences.getBoolean("reverse_sort", storedSort == MediaSort.Oldest)
            LibraryState(
                sort = normalizedSort,
                reverseSort = storedReverse,
                grouped = preferences.getBoolean("grouped", false),
                collapsed = preferences.getStringSet("collapsed_sections", null).orEmpty().toSet(),
            )
        },
    )
    val state = mutableState.asStateFlow()
    private val mutableLocal = MutableStateFlow(LocalState())
    val local = mutableLocal.asStateFlow()
    private val privacy = PrivacyLock(application)
    val locked = privacy.locked
    val music = MusicPlayer.shared(application, library)
    private val mutableSettings = MutableStateFlow(
        SettingsState(
            lastBackupAt = preferences.getLong("last_backup_at", 0),
            autoLock = privacy.autoLock,
            biometricAvailable = privacy.canUseBiometric(application),
            biometricUnlock = privacy.biometricUnlock,
            pinLength = privacy.pinLength,
            defaultPin = privacy.usingDefaultPin,
            backgroundVideo = preferences.getBoolean("background_video", true),
            autoPip = preferences.getBoolean("auto_pip", false),
            muteWithoutHeadphones = preferences.getBoolean("mute_without_headphones", false),
            unrestricted = unrestricted(application),
        ),
    )
    val settings = mutableSettings.asStateFlow()
    private val mutableTheme = MutableStateFlow(
        ThemePreferences(
            mode = ThemeMode.entries.firstOrNull { it.name == preferences.getString("theme_mode", null) } ?: ThemeMode.System,
            palette = AccentPalette.entries.firstOrNull { it.name == preferences.getString("theme_palette", null) && it.available }
                ?: AccentPalette.Indigo,
            pureBlack = preferences.getBoolean("pure_black", false),
            tintedSurfaces = preferences.getBoolean("tinted_surfaces", false),
        ),
    )
    val theme = mutableTheme.asStateFlow()
    private var externalTasks = 0
    private var externalSince = 0L
    private val previewIo = Dispatchers.IO.limitedParallelism(3)
    private val playbackIo = Dispatchers.IO.limitedParallelism(1)
    private val playbackPositions = mutableMapOf<String, Long>()
    private val catalogSetup = Mutex()
    private var catalogReady = false
    private var pageJob: Job? = null
    private var writeJob: Job? = null
    private var settingsJob: Job? = null
    private var prepareSourceJob: Job? = null
    private var pendingLookup: MediaEntry? = null
    private var pendingWrite: SourceRemoval? = null
    private var pendingBackupPassword: CharArray? = null
    private var localJob: Job? = null
    private val labelEdits = Mutex()
    private val mutableDuplicates = MutableStateFlow<DuplicateScan>(DuplicateScan.Idle)
    val duplicates = mutableDuplicates.asStateFlow()
    private val mutableIncoming = MutableStateFlow<IncomingPayload?>(null)
    val incoming = mutableIncoming.asStateFlow()
    private var duplicateJob: Job? = null
    @Volatile private var duplicateRun = 0
    private var pendingPin: String? = null
    private var pendingView: Map<String, String>? = null

    init {
        refresh()
    }

    private suspend fun prepareCatalog() = catalogSetup.withLock {
        if (!catalogReady) {
            library.recover()
            catalogReady = true
        }
    }

    fun query(value: String) {
        mutableState.update { it.copy(query = value) }
        refresh(debounce = true)
    }

    fun filter(value: MediaFilter) {
        if (value == state.value.filter) return
        mutableState.update { it.copy(filter = value) }
        refresh()
    }

    fun filterTag(tag: MediaTag?) {
        if (tag?.key == state.value.selectedTag?.key) return
        mutableState.update { it.copy(selectedTag = tag, untaggedOnly = if (tag != null) false else it.untaggedOnly) }
        refresh()
    }

    fun toggleInProgressOnly() {
        mutableState.update { it.copy(inProgressOnly = !it.inProgressOnly) }
        refresh()
    }

    fun toggleWithLinkOnly() {
        mutableState.update { it.copy(withLinkOnly = !it.withLinkOnly) }
        refresh()
    }

    fun toggleUntaggedOnly() {
        mutableState.update {
            val next = !it.untaggedOnly
            it.copy(untaggedOnly = next, selectedTag = if (next) null else it.selectedTag)
        }
        refresh()
    }

    fun clearAllFilters() {
        mutableState.update {
            it.copy(
                query = "",
                filter = MediaFilter.All,
                selectedTag = null,
                inProgressOnly = false,
                withLinkOnly = false,
                untaggedOnly = false,
            )
        }
        refresh()
    }

    fun sort(value: MediaSort, reverse: Boolean = state.value.reverseSort) {
        val normalized = if (value == MediaSort.Oldest) MediaSort.Newest else value
        val rev = if (value == MediaSort.Oldest) true else reverse
        if (normalized == state.value.sort && rev == state.value.reverseSort) return
        preferences.edit().putString("sort", normalized.name).putBoolean("reverse_sort", rev).apply()
        mutableState.update { it.copy(sort = normalized, reverseSort = rev) }
        refresh()
    }

    fun toggleSortDirection() = sort(state.value.sort, !state.value.reverseSort)

    fun setGrouped(grouped: Boolean) {
        if (grouped == state.value.grouped) return
        preferences.edit().putBoolean("grouped", grouped).apply()
        mutableState.update { it.copy(grouped = grouped) }
        refresh()
    }

    /** Folds a section of the grouped library away or opens it again; remembered across launches. */
    fun toggleSection(key: String) {
        val collapsed = state.value.collapsed.let { if (key in it) it - key else it + key }
        preferences.edit().putStringSet("collapsed_sections", collapsed).apply()
        mutableState.update { it.copy(collapsed = collapsed) }
    }

    fun refresh(debounce: Boolean = false, keepLoaded: Boolean = false) {
        pageJob?.cancel()
        mutableState.update { it.copy(loading = true, loadFailed = false) }
        val selected = state.value
        // Keep what is already on screen after an edit so the grid and the open viewer do not jump. Sections need
        // everything at once, since any item may belong to any of them.
        val limit = when {
            selected.grouped -> MAX_GROUPED
            keepLoaded -> selected.items.size.coerceIn(PAGE_SIZE, MAX_KEPT)
            else -> PAGE_SIZE
        }
        pageJob = viewModelScope.launch {
            try {
                if (debounce) delay(160)
                val (result, tags, activeTag) = withContext(Dispatchers.IO) {
                    prepareCatalog()
                    val tags = library.tags()
                    val activeTag = tags.firstOrNull { it.key == selected.selectedTag?.key }
                    val result = library.page(
                        filter = selected.filter,
                        query = selected.query,
                        offset = 0,
                        limit = limit,
                        count = true,
                        tag = activeTag?.key,
                        sort = selected.sort,
                        reverseSort = selected.reverseSort,
                        inProgressOnly = selected.inProgressOnly,
                        withLinkOnly = selected.withLinkOnly,
                        untaggedOnly = selected.untaggedOnly,
                    )
                    Triple(result, tags, activeTag)
                }
                mutableState.update {
                    it.copy(items = result.entries, count = result.total, bytes = result.bytes, loading = false,
                        catalogTags = tags, selectedTag = activeTag)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableState.update { it.copy(loading = false, loadFailed = true) }
            }
        }
    }

    fun loadMore() {
        val current = state.value
        if (current.grouped) return
        if (current.loading || pageJob?.isActive == true || writeJob?.isActive == true || current.items.size >= current.count) return
        pageJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    library.page(
                        filter = current.filter,
                        query = current.query,
                        offset = current.items.size,
                        limit = PAGE_SIZE,
                        count = false,
                        tag = current.selectedTag?.key,
                        sort = current.sort,
                        reverseSort = current.reverseSort,
                        inProgressOnly = current.inProgressOnly,
                        withLinkOnly = current.withLinkOnly,
                        untaggedOnly = current.untaggedOnly,
                    )
                }
                mutableState.update { it.copy(items = it.items + result.entries) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableState.update { it.copy(message = "无法加载更多媒体") }
            }
        }
    }

    private fun formatBytePair(done: Long, total: Long): String {
        val app = getApplication<Application>()
        val doneStr = android.text.format.Formatter.formatShortFileSize(app, done.coerceAtLeast(0L))
        return if (total > 0L) {
            "$doneStr / ${android.text.format.Formatter.formatShortFileSize(app, total.coerceAtLeast(done))}"
        } else {
            doneStr
        }
    }

    fun cancelTransfer() {
        if (state.value.transfer?.cancellable == true) {
            writeJob?.cancel()
        }
    }

    fun add(
        uris: List<Uri>,
        grantFlags: Int = 0,
        initialMarked: Boolean = false,
        initialTags: List<MediaTag> = emptyList(),
        initialLink: String? = null,
    ) {
        if (uris.isEmpty() || writeJob?.isActive == true) return
        pageJob?.cancel()
        val validLink = initialLink?.let(::normalizeLink)
        writeJob = viewModelScope.launch {
            var imported = 0
            val movable = mutableListOf<String>()
            try {
                val metas = withContext(Dispatchers.IO) { uris.map(library::inspectSourceMeta) }
                val totalBytes = metas.sumOf { it.second.coerceAtLeast(0L) }
                var completedBytes = 0L
                var lastEmitAt = 0L

                uris.forEachIndexed { index, uri ->
                    val (fileName, expectedFileBytes) = metas[index]
                    val title = if (uris.size == 1) "正在导入媒体" else "正在导入 ${index + 1} / ${uris.size}"

                    fun publishImportProgress(fileDone: Long, force: Boolean = false) {
                        val now = SystemClock.uptimeMillis()
                        if (!force && now - lastEmitAt < 32L) return
                        lastEmitAt = now
                        val totalDone = completedBytes + fileDone.coerceAtLeast(0L)
                        val fraction = when {
                            totalBytes > 0L -> (totalDone.toFloat() / totalBytes.coerceAtLeast(totalDone)).coerceIn(0f, 0.995f)
                            expectedFileBytes > 0L -> ((index + (fileDone.toFloat() / expectedFileBytes).coerceIn(0f, 1f)) / uris.size).coerceIn(0f, 0.995f)
                            else -> (index.toFloat() / uris.size).coerceIn(0f, 0.99f)
                        }
                        mutableState.update {
                            it.copy(
                                busy = title,
                                progress = fraction,
                                transfer = TransferProgress(
                                    kind = TransferKind.Import,
                                    title = title,
                                    fileName = fileName,
                                    sizeLabel = formatBytePair(totalDone, totalBytes),
                                    fraction = fraction,
                                    cancellable = true,
                                ),
                            )
                        }
                    }

                    publishImportProgress(0L, force = true)
                    var actualWritten = 0L
                    try {
                        val authorized = withContext(Dispatchers.IO) {
                            prepareCatalog()
                            val id = library.add(uri, grantFlags) { written ->
                                actualWritten = written
                                publishImportProgress(written)
                            }
                            if (initialMarked || initialTags.isNotEmpty()) {
                                runCatching { library.updateLabels(id, marked = if (initialMarked) true else null, tags = initialTags.takeIf { it.isNotEmpty() }) }
                            }
                            if (validLink != null) runCatching { library.setLink(id, validLink) }
                            runCatching { library.authorizedRemoval(id) }.getOrNull()
                                ?.takeIf { it.access == SourceAccess.Document }
                        }
                        authorized?.let { movable += it.media.id }
                        imported++
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        // Keep importing the other selections if one URI is unreadable.
                    }
                    completedBytes += maxOf(expectedFileBytes, actualWritten)
                    publishImportProgress(0L, force = true)
                }
                val failed = uris.size - imported
                mutableState.update {
                    val message = when {
                        failed == 0 -> "已添加 $imported 项"
                        imported == 0 -> "添加失败，请检查媒体读取权限和可用空间"
                        else -> "已添加 $imported 项，$failed 项添加失败"
                    }
                    it.copy(busy = null, progress = null, transfer = null, message = message, batchMoveIds = movable)
                }
                refresh()
            } catch (error: CancellationException) {
                val msg = if (imported > 0) "已停止导入（已完成 $imported 项）" else "已取消导入"
                mutableState.update { it.copy(busy = null, progress = null, transfer = null, message = msg, batchMoveIds = movable) }
                if (imported > 0) refresh()
                throw error
            }
        }
    }

    fun renameMedia(entry: MediaEntry, rawName: String): Boolean {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return false
        viewModelScope.launch {
            labelEdits.withLock {
                try {
                    val updated = withContext(Dispatchers.IO) { library.rename(entry.id, trimmed) }
                    replaceEdited(listOf(updated))
                    notify("已重命名为「${updated.name}」")
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    notify("无法重命名此文件")
                }
            }
            refresh(keepLoaded = true)
        }
        return true
    }

    fun batchRenameMedia(entries: List<MediaEntry>, rawPrefix: String, startNumber: Int = 1): Boolean {
        val trimmed = rawPrefix.trim()
        if (trimmed.isEmpty() || entries.isEmpty()) return false
        val ids = entries.map { it.id }
        viewModelScope.launch {
            labelEdits.withLock {
                try {
                    val updated = withContext(Dispatchers.IO) { library.batchRename(ids, trimmed, startNumber) }
                    replaceEdited(updated)
                    notify("已批量重命名 ${updated.size} 项")
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    notify("批量重命名失败")
                }
            }
            refresh(keepLoaded = true)
        }
        return true
    }

    fun captureVideoFrameAt(video: MediaEntry, positionMs: Long, asCover: Boolean) {
        if (writeJob?.isActive == true) {
            notify("当前有文件任务正在进行，请稍后再试")
            return
        }
        val base = video.name.substringBeforeLast('.', video.name).ifBlank { "frame" }
        val stamp = System.currentTimeMillis() % 100_000
        val fileName = "${base}_${durationLabel(positionMs).replace(':', '-')}_$stamp.jpg"
        viewModelScope.launch {
            labelEdits.withLock {
                try {
                    val edited = withContext(Dispatchers.IO) {
                        prepareCatalog()
                        val bitmap = library.extractVideoFrame(video, positionMs)
                            ?: throw java.io.IOException("Frame extraction returned null")
                        val frameId = try {
                            library.addBitmap(fileName, bitmap)
                        } finally {
                            bitmap.recycle()
                        }
                        if (asCover && !video.local) {
                            library.addCovers(video.id, listOf(frameId))
                            library.promoteCover(video.id, frameId)
                            library.entries(listOf(video.id))
                        } else emptyList()
                    }
                    if (edited.isNotEmpty()) replaceEdited(edited)
                    notify(if (asCover && !video.local) "已截取当前画面并设为视频封面" else "已截取当前画面并加密存入媒体库")
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    notify("无法截取当前视频画面")
                }
            }
            refresh(keepLoaded = true)
        }
    }

    fun exportBatch(entries: List<MediaEntry>, treeUri: Uri) {
        val vaultEntries = entries.filterNot { it.local }
        if (vaultEntries.isEmpty() || writeJob?.isActive == true) return
        writeJob = viewModelScope.launch {
            val usedNames = HashSet<String>()
            var exported = 0
            val totalBytes = vaultEntries.sumOf { it.bytes.coerceAtLeast(0L) }
            var completedBytes = 0L
            var lastEmitAt = 0L
            try {
                vaultEntries.forEachIndexed { index, entry ->
                    val title = if (vaultEntries.size == 1) "正在导出媒体" else "正在导出 ${index + 1} / ${vaultEntries.size}"

                    fun publishExportProgress(fileDone: Long, force: Boolean = false) {
                        val now = SystemClock.uptimeMillis()
                        if (!force && now - lastEmitAt < 32L) return
                        lastEmitAt = now
                        val totalDone = completedBytes + fileDone.coerceAtLeast(0L)
                        val fraction = if (totalBytes > 0L) {
                            (totalDone.toFloat() / totalBytes.coerceAtLeast(totalDone)).coerceIn(0f, 1f)
                        } else {
                            ((index + 1f) / vaultEntries.size).coerceIn(0f, 1f)
                        }
                        mutableState.update {
                            it.copy(
                                busy = title,
                                progress = fraction,
                                transfer = TransferProgress(
                                    kind = TransferKind.Export,
                                    title = title,
                                    fileName = entry.name,
                                    sizeLabel = formatBytePair(totalDone, totalBytes),
                                    fraction = fraction,
                                    cancellable = true,
                                ),
                            )
                        }
                    }

                    publishExportProgress(0L, force = true)
                    try {
                        withContext(Dispatchers.IO) {
                            library.exportToDirectory(entry, treeUri, usedNames) { written ->
                                publishExportProgress(written)
                            }
                        }
                        exported++
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        // Continue exporting remaining items.
                    }
                    completedBytes += entry.bytes.coerceAtLeast(0L)
                    publishExportProgress(0L, force = true)
                }
                val failed = vaultEntries.size - exported
                val msg = when {
                    failed == 0 -> "已导出 $exported 项到所选文件夹"
                    exported == 0 -> "导出失败，请检查所选文件夹的写入权限和空间"
                    else -> "已导出 $exported 项，$failed 项未完成"
                }
                mutableState.update { it.copy(busy = null, progress = null, transfer = null, message = msg) }
            } catch (error: CancellationException) {
                val msg = if (exported > 0) "已停止导出（已导出 $exported 项）" else "已取消导出"
                mutableState.update { it.copy(busy = null, progress = null, transfer = null, message = msg) }
                throw error
            }
        }
    }

    fun open(entry: MediaEntry?, section: String? = state.value.openedSection) {
        mutableState.update {
            when {
                entry == null -> it.copy(opened = null)
                it.opened == null -> it.copy(opened = entry, openedSection = section, viewerSession = it.viewerSession + 1)
                else -> it.copy(opened = entry, openedSection = section)
            }
        }
        // Layout settings restored while the viewer was open apply once its closing animation is over.
        if (entry == null && pendingView != null) {
            viewModelScope.launch {
                delay(VIEWER_CLOSE_MS)
                if (state.value.opened == null) pendingView?.let { values ->
                    pendingView = null
                    applyViewSettings(values)
                    refresh()
                }
            }
        }
    }

    fun toggleMarked(entry: MediaEntry) = toggleMarked(listOf(entry))

    /**
     * Favourites every entry, or takes them all out of favourites when each already is one. Whether to add or
     * remove is read from the catalog inside the edit queue, so a quick second tap undoes the first one even
     * before the screen has caught up.
     */
    fun toggleMarked(entries: List<MediaEntry>) {
        if (entries.isEmpty()) return
        val ids = entries.map { it.id }
        viewModelScope.launch {
            labelEdits.withLock {
                try {
                    val (marked, edited) = withContext(Dispatchers.IO) {
                        val current = library.entries(ids)
                        val marked = current.any { !it.marked }
                        library.setMarked(current.map { it.id }, marked)
                        marked to library.entries(ids)
                    }
                    replaceEdited(edited)
                    notify(
                        when {
                            ids.size == 1 && marked -> "已加入收藏"
                            ids.size == 1 -> "已取消收藏"
                            marked -> "已收藏 ${ids.size} 项"
                            else -> "已取消 ${ids.size} 项的收藏"
                        },
                    )
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    notify("无法保存收藏")
                }
            }
            refresh(keepLoaded = true)
        }
    }

    /**
     * One tap on a tag: adds [tag] to every entry, or takes it off them all when each already has it. Like
     * favourites, the choice is made from the catalog inside the edit queue rather than from what was on screen.
     */
    fun toggleTag(entries: List<MediaEntry>, tag: MediaTag) = editTag(entries, tag, add = null)

    private fun editTag(entries: List<MediaEntry>, tag: MediaTag, add: Boolean?) {
        if (entries.isEmpty()) return
        val ids = entries.map { it.id }
        viewModelScope.launch {
            labelEdits.withLock {
                try {
                    val (added, edited) = withContext(Dispatchers.IO) {
                        val adding = add ?: library.entries(ids).any { entry -> entry.tags.none { it.key == tag.key } }
                        adding to library.editTags(
                            ids, if (adding) listOf(tag) else emptyList(), if (adding) emptyList() else listOf(tag.key),
                        )
                    }
                    replaceEdited(edited)
                    val suffix = if (ids.size > 1) "（${ids.size} 项）" else ""
                    notify(if (added) "已添加标签「${tag.name}」$suffix" else "已移除标签「${tag.name}」$suffix")
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    notify("无法保存标签")
                }
            }
            refresh(keepLoaded = true)
        }
    }

    /** Saves [input] as the item's link, or removes the link when blank; false when it is not a usable address. */
    fun setLink(entry: MediaEntry, input: String): Boolean {
        val link = if (input.isBlank()) null else normalizeLink(input) ?: return false
        viewModelScope.launch {
            labelEdits.withLock {
                try {
                    val edited = withContext(Dispatchers.IO) {
                        library.setLink(entry.id, link)
                        library.entries(listOf(entry.id))
                    }
                    replaceEdited(edited)
                    notify(if (link == null) "已移除链接" else "链接已保存")
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    notify("无法保存链接")
                }
            }
        }
        return true
    }

    /** Stacks [images] onto [video] as its covers; they leave the grid and show up in the video's stack. */
    fun bindCovers(video: MediaEntry, images: List<MediaEntry>, putOnTop: Boolean = false) = editCovers(
        when {
            putOnTop && images.size == 1 -> "已叠为视频封面"
            images.size == 1 -> "已设为视频封面"
            else -> "已把 ${images.size} 张图片设为视频封面"
        },
    ) { library.addCovers(video.id, images.map { it.id }, putOnTop = putOnTop); listOf(video.id) }

    /** Takes one picture off a video's stack; it returns to the grid as an ordinary picture. */
    fun removeCover(video: MediaEntry, image: String) =
        editCovers("已取消这张封面，图片回到媒体库") { library.removeCover(video.id, image); listOf(video.id) }

    /** Puts one cover on top of the stack, so it becomes the picture shown for the video. */
    fun promoteCover(video: MediaEntry, image: String) =
        editCovers("已设为首张封面") { library.promoteCover(video.id, image); listOf(video.id) }

    /** Persists a new cover order for a stacked video (index 0 becomes the front cover). */
    fun reorderCovers(video: MediaEntry, orderedImageIds: List<String>) {
        if (orderedImageIds.isEmpty()) return
        viewModelScope.launch {
            labelEdits.withLock {
                try {
                    val edited = withContext(Dispatchers.IO) {
                        library.reorderCovers(video.id, orderedImageIds)
                        library.entries(listOf(video.id))
                    }
                    replaceEdited(edited)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    notify("无法调整封面顺序")
                }
            }
            refresh(keepLoaded = true)
        }
    }

    private fun editCovers(message: String, edit: () -> List<String>) {
        viewModelScope.launch {
            labelEdits.withLock {
                try {
                    val edited = withContext(Dispatchers.IO) { library.entries(edit()) }
                    replaceEdited(edited)
                    notify(message)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    notify("无法更新封面")
                }
            }
            refresh(keepLoaded = true)
        }
    }

    /** The covers of a stacked video, top one first. */
    suspend fun coverEntries(video: MediaEntry): List<MediaEntry> = withContext(previewIo) {
        val byId = runCatching { library.entries(video.covers) }.getOrDefault(emptyList()).associateBy { it.id }
        video.covers.mapNotNull(byId::get)
    }

    /** Looks for items with identical content; hashes missing from older imports are computed on the way. */
    fun scanDuplicates() {
        duplicateJob?.cancel()
        val run = ++duplicateRun
        mutableDuplicates.value = DuplicateScan.Scanning(0, 0)
        duplicateJob = viewModelScope.launch {
            try {
                val groups = withContext(Dispatchers.IO) {
                    prepareCatalog()
                    library.duplicates { done, total ->
                        mutableDuplicates.update { if (run == duplicateRun) DuplicateScan.Scanning(done, total) else it }
                    }
                }
                mutableDuplicates.update { if (run == duplicateRun) DuplicateScan.Found(groups) else it }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableDuplicates.update { if (run == duplicateRun) DuplicateScan.Failed else it }
            }
        }
    }

    fun cancelDuplicateScan() {
        duplicateRun++
        duplicateJob?.cancel()
        mutableDuplicates.value = DuplicateScan.Idle
    }

    /**
     * Deletes the chosen copies of each group. Their favourite, tags, link, time markers and cover bindings are
     * carried over to the copy that stays first; a group whose merge fails is left untouched.
     */
    fun removeDuplicates(plan: List<Pair<MediaEntry, List<MediaEntry>>>) {
        val work = plan.filter { it.second.isNotEmpty() }
        val total = work.sumOf { it.second.size }
        if (total == 0) return
        if (writeJob?.isActive == true) {
            notify("文件操作完成后再删除")
            return
        }
        pageJob?.cancel()
        music.remove(work.flatMap { group -> group.second.map { it.id } }.toSet())
        writeJob = viewModelScope.launch {
            val removed = mutableSetOf<String>()
            var freed = 0L
            var step = 0
            work.forEach { (keep, drops) ->
                labelEdits.withLock {
                    val copies = try {
                        withContext(Dispatchers.IO) { library.mergeInto(keep.id, drops.map { it.id }) }.toSet()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        emptySet()
                    }
                    drops.forEach { entry ->
                        step++
                        mutableState.update { it.copy(busy = "正在删除重复文件 $step / $total", progress = (step - 1) / total.toFloat()) }
                        if (entry.id in copies) {
                            try {
                                withContext(Dispatchers.IO) { library.delete(entry) }
                                removed += entry.id
                                freed += entry.bytes
                            } catch (error: CancellationException) {
                                throw error
                            } catch (_: Exception) {
                                // Leave it; the next search will show it again.
                            }
                        }
                    }
                }
            }
            val failed = total - removed.size
            val size = android.text.format.Formatter.formatShortFileSize(getApplication(), freed)
            mutableState.update {
                it.copy(
                    busy = null, progress = null, batchMoveIds = emptyList(),
                    message = if (failed == 0) "已删除 ${removed.size} 个重复文件，释放 $size" else "已删除 ${removed.size} 个，$failed 个未完成",
                )
            }
            mutableDuplicates.update { scan ->
                if (scan !is DuplicateScan.Found) scan else DuplicateScan.Found(
                    scan.groups.mapNotNull { group -> group.filterNot { it.id in removed }.takeIf { it.size > 1 } },
                )
            }
            refresh(keepLoaded = true)
            refreshSettings()
        }
    }

    /** Creates a tag from what the user typed and puts it on [entries]; false when the name is not usable. */
    fun createTag(entries: List<MediaEntry>, name: String): Boolean {
        val tag = mediaTag(name) ?: return false
        editTag(entries, tag, add = true)
        return true
    }

    fun renameTag(tag: MediaTag, name: String): Boolean {
        val target = mediaTag(name) ?: return false
        viewModelScope.launch {
            labelEdits.withLock {
                try {
                    val renamed = withContext(Dispatchers.IO) { library.renameTag(tag.key, target.name) }
                    mutableState.update { current ->
                        val collapsed = if (sectionKey(tag) in current.collapsed && renamed.key != tag.key) {
                            current.collapsed - sectionKey(tag) + sectionKey(renamed)
                        } else current.collapsed
                        preferences.edit().putStringSet("collapsed_sections", collapsed).apply()
                        current.copy(
                            selectedTag = if (current.selectedTag?.key == tag.key) renamed else current.selectedTag,
                            collapsed = collapsed,
                        )
                    }
                    notify("已重命名为「${renamed.name}」")
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    notify("无法重命名标签")
                }
            }
            refresh(keepLoaded = true)
            reloadOpened()
        }
        return true
    }

    fun deleteTag(tag: MediaTag) {
        viewModelScope.launch {
            labelEdits.withLock {
                try {
                    withContext(Dispatchers.IO) { library.deleteTag(tag.key) }
                    mutableState.update { current ->
                        current.copy(selectedTag = if (current.selectedTag?.key == tag.key) null else current.selectedTag)
                    }
                    notify("已删除标签「${tag.name}」，文件不受影响")
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    notify("无法删除标签")
                }
            }
            refresh(keepLoaded = true)
            reloadOpened()
        }
    }

    /** Swaps freshly saved copies into the list, the open viewer and the music queue. */
    private fun replaceEdited(edited: List<MediaEntry>) {
        if (edited.isEmpty()) return
        val byId = edited.associateBy { it.id }
        mutableState.update { current ->
            current.copy(
                items = current.items.map { byId[it.id] ?: it },
                opened = current.opened?.let { byId[it.id] ?: it },
            )
        }
        edited.forEach(music::replace)
    }

    private suspend fun reloadOpened() {
        val opened = state.value.opened ?: return
        val fresh = withContext(Dispatchers.IO) { runCatching { library.mediaEntry(opened.id) }.getOrNull() } ?: return
        replaceEdited(listOf(fresh))
    }

    /**
     * Starts the audio list the gallery currently shows (same filters and order) at [entry], or [section] when
     * the tap came from one section of the grouped library.
     */
    fun playAudio(entry: MediaEntry, section: List<MediaEntry>? = null) {
        val current = state.value
        viewModelScope.launch {
            val queue = section?.filter { it.audio } ?: withContext(Dispatchers.IO) {
                runCatching {
                    library.page(
                        filter = MediaFilter.Audio,
                        query = current.query,
                        offset = 0,
                        limit = MAX_QUEUE,
                        count = false,
                        tag = current.selectedTag?.key,
                        markedOnly = current.filter.favorites,
                        sort = current.sort,
                        reverseSort = current.reverseSort,
                        inProgressOnly = current.inProgressOnly,
                        withLinkOnly = current.withLinkOnly,
                        untaggedOnly = current.untaggedOnly,
                    ).entries
                }.getOrDefault(emptyList())
            }.let { if (it.any { item -> item.id == entry.id }) it else listOf(entry) + it }
            if (locked.value) return@launch
            music.play(queue, queue.indexOfFirst { it.id == entry.id })
        }
    }

    /** Plays a chosen list of audio or video tracks directly in the background audio player. */
    fun playQueue(entries: List<MediaEntry>, startIndex: Int = 0, shuffle: Boolean = false) {
        val playable = entries.filter { it.audio || it.video }
        if (playable.isEmpty() || locked.value) return
        val ordered = if (shuffle) playable.shuffled() else playable
        music.play(ordered, if (shuffle) 0 else startIndex.coerceIn(0, ordered.lastIndex))
        if (shuffle) music.setShuffle(true)
    }

    /** Opens files picked from the device without importing them; they live in memory until the app is closed. */
    fun openLocal(uris: List<Uri>, autoOpenFirst: Boolean = false) {
        if (uris.isEmpty()) return
        localJob?.cancel()
        mutableLocal.update { it.copy(loading = true) }
        localJob = viewModelScope.launch {
            val files = LocalFiles(getApplication())
            val opened = withContext(Dispatchers.IO) { uris.mapNotNull { uri -> runCatching { files.describe(uri) }.getOrNull() } }
            mutableLocal.update { current ->
                val fresh = opened.map { it.id }.toSet()
                current.copy(items = opened + current.items.filterNot { it.id in fresh }, loading = false)
            }
            when {
                opened.isEmpty() -> {
                    val msg = "无法打开所选文件"
                    if (locked.value) localMessage(msg) else notify(msg)
                }
                opened.size < uris.size -> {
                    val msg = "已打开 ${opened.size} 项，${uris.size - opened.size} 项不是可播放的媒体"
                    if (locked.value) localMessage(msg) else notify(msg)
                    if (autoOpenFirst) showLocal(opened.first())
                }
                opened.size == 1 || autoOpenFirst -> showLocal(opened.first())
            }
        }
    }

    /** Opens an opened device file: sounds start playing, pictures and videos go to the viewer. */
    fun showLocal(entry: MediaEntry?) {
        if (entry?.audio == true) {
            val queue = local.value.items.filter { it.audio }
            music.play(queue, queue.indexOfFirst { it.id == entry.id }.coerceAtLeast(0))
        } else {
            mutableLocal.update { it.copy(opened = entry) }
        }
    }

    /** Whether [entry] is the item on screen right now: in the library viewer, or among the opened device files. */
    fun showing(entry: MediaEntry): Boolean =
        if (entry.local) local.value.opened?.id == entry.id else !locked.value && state.value.opened?.id == entry.id

    fun forgetLocal() {
        if (music.state.value.current?.local == true) music.stop()
        mutableLocal.value = LocalState(message = "已清空打开记录")
    }

    private fun localMessage(message: String) = mutableLocal.update { it.copy(message = message) }

    fun clearLocalMessage(message: String) = mutableLocal.update { if (it.message == message) it.copy(message = null) else it }

    suspend fun details(entry: MediaEntry): MediaDetails? = withContext(previewIo) {
        runCatching { library.details(entry) }.getOrNull()
    }

    /** Large cover art for the full-screen player, falling back to the stored thumbnail. */
    suspend fun albumArt(entry: MediaEntry): Bitmap? = withContext(previewIo) {
        runCatching { library.albumArt(entry, 1080) }.getOrNull() ?: runCatching { library.thumbnail(entry) }.getOrNull()
    }

    fun dismissIncoming() {
        mutableIncoming.value = null
    }

    /** Handles external VIEW or SEND intents while preserving vault stealth when locked. */
    fun receiveIncoming(payload: IncomingPayload) {
        if (payload.viewOnly || locked.value) {
            openLocal(payload.uris)
        } else {
            mutableIncoming.value = payload
        }
    }

    fun lockNow() {
        mutableIncoming.value = null
        VaultShareProvider.revokeAll()
        library.clearMemoryPictures()
        // Files opened from the device are not private; only vault playback stops with the lock.
        if (music.state.value.hasVault) music.stop()
        open(null)
        privacy.lock()
    }

    suspend fun unlock(pin: CharArray): UnlockResult {
        val result = withContext(Dispatchers.Default) { privacy.attempt(pin) }
        if (result == UnlockResult.Success) mutableLocal.update { it.copy(opened = null) }
        return result
    }

    val biometricActive: Boolean
        get() = privacy.biometricUnlock && privacy.canUseBiometric(getApplication())

    fun unlockWithBiometric(): UnlockResult {
        val result = privacy.unlockByBiometric()
        if (result == UnlockResult.Success) mutableLocal.update { it.copy(opened = null) }
        return result
    }

    fun setBackgroundVideo(enabled: Boolean) {
        preferences.edit().putBoolean("background_video", enabled).apply()
        mutableSettings.update { it.copy(backgroundVideo = enabled) }
    }

    fun setMuteWithoutHeadphones(enabled: Boolean) {
        preferences.edit().putBoolean("mute_without_headphones", enabled).apply()
        mutableSettings.update { it.copy(muteWithoutHeadphones = enabled) }
    }

    fun setAutoPip(enabled: Boolean) {
        preferences.edit().putBoolean("auto_pip", enabled).apply()
        mutableSettings.update { it.copy(autoPip = enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        preferences.edit().putString("theme_mode", mode.name).apply()
        mutableTheme.update { it.copy(mode = mode) }
    }

    fun setAccentPalette(palette: AccentPalette) {
        if (!palette.available) return
        preferences.edit().putString("theme_palette", palette.name).apply()
        mutableTheme.update { it.copy(palette = palette) }
    }

    fun setPureBlack(enabled: Boolean) {
        preferences.edit().putBoolean("pure_black", enabled).apply()
        mutableTheme.update { it.copy(pureBlack = enabled) }
    }

    fun setTintedSurfaces(enabled: Boolean) {
        preferences.edit().putBoolean("tinted_surfaces", enabled).apply()
        mutableTheme.update { it.copy(tintedSurfaces = enabled) }
    }

    /** Re-reads whether battery optimisation is off for the app, e.g. after returning from the system screen. */
    fun refreshUnrestricted() = mutableSettings.update {
        val app = getApplication<Application>()
        it.copy(
            unrestricted = unrestricted(app),
            biometricAvailable = privacy.canUseBiometric(app),
            biometricUnlock = privacy.biometricUnlock,
        )
    }

    fun lockWait(): Int = privacy.waitSeconds()

    fun setAutoLock(enabled: Boolean) {
        privacy.setAutoLock(enabled)
        mutableSettings.update { it.copy(autoLock = enabled) }
    }

    fun setBiometricUnlock(enabled: Boolean) {
        privacy.setBiometricUnlock(enabled)
        mutableSettings.update { it.copy(biometricUnlock = enabled) }
    }

    fun changePin(current: CharArray, next: CharArray) {
        viewModelScope.launch {
            val changed = withContext(Dispatchers.Default) { privacy.change(current, next) }
            if (changed) mutableSettings.update { it.copy(pinLength = privacy.pinLength, defaultPin = false) }
            notify(if (changed) "解锁密码已更新" else "当前密码不正确，密码未修改")
        }
    }

    /** Pickers and system screens send the app to the background; they must not trigger the auto lock. */
    fun beginExternal() {
        if (externalTasks++ == 0) externalSince = SystemClock.elapsedRealtime()
    }

    fun endExternal() {
        externalTasks = (externalTasks - 1).coerceAtLeast(0)
        // A picker left open while the user went elsewhere: the app never saw a second ON_STOP, so lock now.
        if (externalTasks == 0 && SystemClock.elapsedRealtime() - externalSince > EXTERNAL_GRACE_MS) autoLockNow()
    }

    /** One of the app's own pickers or system screens is on top; leaving for it is not the user leaving the app. */
    val externalPending: Boolean get() = externalTasks > 0

    fun onAppHidden() {
        if (externalTasks == 0) autoLockNow()
    }

    /**
     * The floating video window was expanded back to the full app. It may have floated over other apps for any
     * length of time, so it counts like returning from the background.
     */
    fun onFloatingEnded() = autoLockNow()

    /** The screen going dark always counts, even with one of the app's pickers on top. */
    fun onScreenOff() = autoLockNow()

    // Auto lock hides the library but leaves background music alone; manual locking stops it.
    private fun autoLockNow() {
        if (privacy.autoLock && !locked.value) {
            mutableIncoming.value = null
            VaultShareProvider.revokeAll()
            library.clearMemoryPictures()
            open(null)
            privacy.lock()
        }
    }

    private fun unrestricted(context: Context): Boolean =
        (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isIgnoringBatteryOptimizations(context.packageName) == true

    fun saveTimeMarker(
        entry: MediaEntry,
        marker: TimeMarker?,
        timeMs: Long,
        label: String,
        onUpdated: (List<TimeMarker>) -> Unit,
    ): Boolean = editVideoMarkers(entry, if (marker == null) "已添加时间标记" else "已更新时间标记", onUpdated) {
        if (marker == null) library.addVideoMarker(entry.id, timeMs, label)
        else library.renameVideoMarker(entry.id, marker.id, label)
    }

    fun deleteTimeMarker(entry: MediaEntry, marker: TimeMarker, onUpdated: (List<TimeMarker>) -> Unit): Boolean =
        editVideoMarkers(entry, "已删除时间标记", onUpdated) { library.deleteVideoMarker(entry.id, marker.id) }

    private fun editVideoMarkers(
        entry: MediaEntry,
        message: String,
        onUpdated: (List<TimeMarker>) -> Unit,
        edit: () -> Unit,
    ): Boolean {
        if (writeJob?.isActive == true) {
            notify("文件操作完成后即可修改时间标记")
            return false
        }
        writeJob = viewModelScope.launch {
            try {
                val markers = withContext(Dispatchers.IO) {
                    edit()
                    library.videoMarkers(entry.id)
                }
                if (state.value.opened?.id == entry.id) {
                    onUpdated(markers)
                    notify(message)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                notify("无法更新这段视频的时间标记")
            }
        }
        return true
    }

    suspend fun videoStart(entry: MediaEntry): VideoStart {
        val info = try {
            withContext(playbackIo) { library.videoStart(entry) }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            VideoStart(0, null, null)
        }
        return info.copy(positionMs = playbackPositions[entry.id] ?: info.positionMs)
    }

    fun saveVideoPosition(entry: MediaEntry, positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0)
        if (playbackPositions.put(entry.id, clamped) == clamped) return
        mutableState.update { current ->
            if (current.items.none { it.id == entry.id } && current.opened?.id != entry.id) current
            else current.copy(
                items = current.items.map { if (it.id == entry.id) it.copy(playedMs = clamped) else it },
                opened = current.opened?.let { if (it.id == entry.id) it.copy(playedMs = clamped) else it },
            )
        }
        viewModelScope.launch(playbackIo) {
            runCatching { library.saveVideoPosition(entry.id, clamped) }
        }
    }

    fun delete(entry: MediaEntry) = delete(listOf(entry))

    /** Removes the entries from the visible list at once, then deletes them; the viewer stays open on the next item. */
    fun delete(entries: List<MediaEntry>) {
        if (entries.isEmpty()) return
        if (writeJob?.isActive == true) {
            notify("文件操作完成后再删除")
            return
        }
        pageJob?.cancel()
        val ids = entries.mapTo(HashSet()) { it.id }
        mutableState.update { current ->
            current.copy(
                items = current.items.filterNot { it.id in ids },
                count = (current.count - entries.size).coerceAtLeast(0),
                bytes = (current.bytes - entries.sumOf { it.bytes }).coerceAtLeast(0),
            )
        }
        music.remove(ids)
        writeJob = viewModelScope.launch {
            var deleted = 0
            entries.forEachIndexed { index, entry ->
                mutableState.update {
                    if (entries.size == 1) it.copy(busy = "正在删除")
                    else it.copy(busy = "正在删除 ${index + 1} / ${entries.size}", progress = index / entries.size.toFloat())
                }
                try {
                    withContext(Dispatchers.IO) { library.delete(entry) }
                    deleted++
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // Keep deleting the rest; the refresh below restores anything that is still in the library.
                }
            }
            val failed = entries.size - deleted
            val message = when {
                failed == 0 && deleted == 1 -> "已从媒体库删除"
                failed == 0 -> "已从媒体库删除 $deleted 项"
                deleted == 0 -> "删除未完成，重新打开媒体库后可重试"
                else -> "已删除 $deleted 项，$failed 项未完成"
            }
            mutableState.update { it.copy(busy = null, progress = null, message = message, batchMoveIds = emptyList()) }
            refresh(keepLoaded = true)
        }
    }

    fun refreshSettings(includeSources: Boolean = false) {
        settingsJob?.cancel()
        mutableSettings.update { it.copy(loading = true, failed = false) }
        settingsJob = viewModelScope.launch {
            try {
                val (storage, sources) = withContext(Dispatchers.IO) {
                    prepareCatalog()
                    library.storage() to if (includeSources) library.sources(0, PAGE_SIZE) else null
                }
                mutableSettings.update { it.copy(storage = storage, sources = sources ?: it.sources, loading = false) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableSettings.update { it.copy(loading = false, failed = true) }
            }
        }
    }

    fun moreSources() {
        val current = settings.value
        if (settingsJob?.isActive == true || writeJob?.isActive == true ||
            current.sources.size >= (current.storage?.pendingSources ?: 0)
        ) return
        settingsJob = viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) { library.sources(current.sources.size, PAGE_SIZE) }
                mutableSettings.update { it.copy(sources = it.sources + page) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                notify("无法载入更多源文件")
            }
        }
    }

    fun prepareSourceRemoval(id: String) {
        if (writeJob?.isActive == true) return
        prepareSourceJob?.cancel()
        prepareSourceJob = viewModelScope.launch {
            try {
                val (entry, removal) = withContext(Dispatchers.IO) { library.pendingMedia(id) to library.authorizedRemoval(id) }
                when {
                    removal != null -> mutableSettings.update { it.copy(removal = removal) }
                    !DeviceMediaSources.supported -> notify("这项原件的旧授权已失效。系统相册定位需要 Android 11 或更新版本")
                    DeviceMediaSources.canRead(getApplication<Application>(), entry.mime) -> lookUpSource(entry)
                    else -> mutableSettings.update { it.copy(lookupPermission = entry) }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: SourceMismatchException) {
                notify("原件与库内副本不一致，系统文件已保留")
            } catch (_: Exception) {
                notify("这项媒体暂无可移出的原件")
            }
        }
    }

    fun askForLookupPermission(entry: MediaEntry) {
        pendingLookup = entry
        dismissLookupPermission()
    }

    fun dismissLookupPermission() = mutableSettings.update { it.copy(lookupPermission = null) }

    fun finishLookupPermission() {
        val entry = pendingLookup ?: return
        pendingLookup = null
        if (!DeviceMediaSources.canRead(getApplication<Application>(), entry.mime)) {
            notify("系统未授予读取权限，查找已取消")
            return
        }
        prepareSourceJob?.cancel()
        prepareSourceJob = viewModelScope.launch { lookUpSource(entry) }
    }

    private suspend fun lookUpSource(entry: MediaEntry) {
        mutableSettings.update { it.copy(findingSource = true) }
        try {
            val removal = withContext(Dispatchers.IO) { library.findDeviceRemoval(entry.id) }
            mutableSettings.update { it.copy(removal = removal) }
        } catch (error: CancellationException) {
            throw error
        } catch (_: AmbiguousSourceException) {
            notify("找到多份内容相同的系统文件，已保留全部文件")
        } catch (_: SourceMismatchException) {
            notify("授权范围内未找到内容一致的本机文件")
        } catch (_: VaultVerificationException) {
            notify("库内副本校验失败，系统文件已保留")
        } catch (_: Exception) {
            notify("无法查找本机文件，请检查系统相册权限")
        } finally {
            mutableSettings.update { it.copy(findingSource = false) }
        }
    }

    fun cancelSourceLookup() {
        prepareSourceJob?.cancel()
        mutableSettings.update { it.copy(findingSource = false) }
    }

    fun awaitWritePermission(removal: SourceRemoval) {
        pendingWrite = removal
        dismissSourceRemoval()
    }

    fun finishWritePermission(granted: Boolean) {
        val removal = pendingWrite ?: return
        pendingWrite = null
        if (granted) removeSource(removal) else notify("已取消移出")
    }

    fun prepareBatchMove(ids: List<String>) {
        if (writeJob?.isActive == true) return
        prepareSourceJob?.cancel()
        prepareSourceJob = viewModelScope.launch {
            val removals = withContext(Dispatchers.IO) {
                ids.mapNotNull { runCatching { library.authorizedRemoval(it) }.getOrNull() }
                    .filter { it.access == SourceAccess.Document }.distinctBy { it.uri }
            }
            if (removals.isEmpty()) notify("这批媒体暂无可移出的原件")
            else mutableSettings.update { it.copy(batchRemoval = removals) }
        }
    }

    fun dismissBatchMove() = mutableSettings.update { it.copy(batchRemoval = emptyList()) }

    fun moveBatch(removals: List<SourceRemoval>) {
        if (writeJob?.isActive == true || removals.isEmpty()) return
        dismissBatchMove()
        writeJob = viewModelScope.launch {
            var moved = 0
            removals.forEachIndexed { index, removal ->
                mutableState.update {
                    it.copy(busy = "正在核对并移出 ${index + 1} / ${removals.size}", progress = index / removals.size.toFloat())
                }
                try {
                    withContext(Dispatchers.IO) { library.removeSource(removal) }
                    moved++
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // Continue with the remaining explicitly confirmed sources.
                }
            }
            val retained = removals.size - moved
            val message = if (retained == 0) "已移出 $moved 项原件" else "已移出 $moved 项，保留 $retained 项待核对"
            mutableState.update { it.copy(busy = null, progress = null, message = message, batchMoveIds = emptyList()) }
            refreshSettings(includeSources = true)
        }
    }

    fun dismissSourceRemoval() = mutableSettings.update { it.copy(removal = null) }

    fun removeSource(removal: SourceRemoval) {
        if (writeJob?.isActive == true) return
        dismissSourceRemoval()
        settingsJob?.cancel()
        writeJob = viewModelScope.launch {
            mutableState.update { it.copy(busy = "正在校验并清理源文件") }
            val message = try {
                withContext(Dispatchers.IO) { library.removeSource(removal) }
                if (removal.access == SourceAccess.MediaStore) "已将匹配文件移入系统回收站" else "已移出原件"
            } catch (error: CancellationException) {
                throw error
            } catch (_: SourceMismatchException) {
                "所选文件与库内副本不一致，源文件已保留"
            } catch (_: VaultVerificationException) {
                "库内副本校验失败，源文件已保留"
            } catch (_: Exception) {
                "无法清理源文件，请在系统文件管理器确认文件状态"
            }
            mutableState.update { it.copy(busy = null, message = message) }
            refreshSettings(includeSources = true)
        }
    }

    fun checkUpdates() {
        if (settings.value.update == UpdateResult.Checking) return
        mutableSettings.update { it.copy(update = UpdateResult.Checking) }
        viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.IO) { ReleaseUpdates.check(BuildConfig.VERSION_NAME) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                UpdateResult.Failed
            }
            mutableSettings.update { it.copy(update = result) }
        }
    }

    fun export(entry: MediaEntry, uri: Uri) {
        if (writeJob?.isActive == true) return
        writeJob = viewModelScope.launch {
            val totalBytes = entry.bytes.coerceAtLeast(0L)
            var lastEmitAt = 0L

            fun publishProgress(done: Long, force: Boolean = false) {
                val now = SystemClock.uptimeMillis()
                if (!force && now - lastEmitAt < 32L) return
                lastEmitAt = now
                val fraction = if (totalBytes > 0L) {
                    (done.toFloat() / totalBytes.coerceAtLeast(done)).coerceIn(0f, 1f)
                } else null
                mutableState.update {
                    it.copy(
                        busy = "正在导出原件",
                        progress = fraction,
                        transfer = TransferProgress(
                            kind = TransferKind.Export,
                            title = "正在导出原件",
                            fileName = entry.name,
                            sizeLabel = formatBytePair(done, totalBytes),
                            fraction = fraction,
                            cancellable = true,
                        ),
                    )
                }
            }

            publishProgress(0L, force = true)
            try {
                val message = try {
                    withContext(Dispatchers.IO) {
                        library.export(entry, uri) { written -> publishProgress(written) }
                    }
                    publishProgress(totalBytes, force = true)
                    "已导出原件"
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    "无法完成导出，请检查选定位置的访问权限和可用空间"
                }
                mutableState.update { it.copy(busy = null, progress = null, transfer = null, message = message) }
            } catch (error: CancellationException) {
                mutableState.update { it.copy(busy = null, progress = null, transfer = null, message = "已取消导出") }
                throw error
            }
        }
    }

    fun backup(uri: Uri, password: CharArray, restore: Boolean) {
        if (writeJob?.isActive == true) {
            password.fill('\u0000')
            return
        }
        pageJob?.cancel()
        writeJob = viewModelScope.launch {
            val baseTitle = if (restore) "正在恢复备份" else "正在加密备份"
            val kind = if (restore) TransferKind.Restore else TransferKind.Backup
            var lastEmitAt = 0L
            mutableState.update {
                it.copy(
                    busy = baseTitle,
                    progress = null,
                    transfer = TransferProgress(
                        kind = kind,
                        title = baseTitle,
                        fileName = if (restore) "正在校验密码与解密流…" else "正在派生加密密钥…",
                        fraction = null,
                        cancellable = true,
                    ),
                )
            }
            try {
                val message = try {
                    val restored = withContext(Dispatchers.IO) {
                        prepareCatalog()
                        if (restore) {
                            library.restore(uri, password) { idx, total, name, itemDone, itemTotal ->
                                val now = SystemClock.uptimeMillis()
                                if (now - lastEmitAt >= 32L || itemDone == 0L || itemDone >= itemTotal) {
                                    lastEmitAt = now
                                    val sub = if (itemTotal > 0L) (itemDone.toFloat() / itemTotal).coerceIn(0f, 1f) else 0f
                                    val fraction = if (total > 0) (((idx - 1) + sub) / total).coerceIn(0f, 0.995f) else null
                                    val title = if (total > 0) "正在恢复备份 $idx / $total" else baseTitle
                                    mutableState.update {
                                        it.copy(
                                            busy = title,
                                            progress = fraction,
                                            transfer = TransferProgress(
                                                kind = TransferKind.Restore,
                                                title = title,
                                                fileName = name,
                                                sizeLabel = formatBytePair(itemDone, itemTotal),
                                                fraction = fraction,
                                                cancellable = true,
                                            ),
                                        )
                                    }
                                }
                            }
                        } else {
                            library.backup(uri, password, backupSettings()) { idx, total, name, writtenBytes, totalBytes ->
                                val now = SystemClock.uptimeMillis()
                                if (now - lastEmitAt >= 32L || writtenBytes == 0L || writtenBytes >= totalBytes) {
                                    lastEmitAt = now
                                    val fraction = when {
                                        totalBytes > 0L -> (writtenBytes.toFloat() / totalBytes.coerceAtLeast(writtenBytes)).coerceIn(0f, 1f)
                                        total > 0 -> (idx.toFloat() / total).coerceIn(0f, 1f)
                                        else -> null
                                    }
                                    val title = if (total > 0) "正在加密备份 $idx / $total" else baseTitle
                                    mutableState.update {
                                        it.copy(
                                            busy = title,
                                            progress = fraction,
                                            transfer = TransferProgress(
                                                kind = TransferKind.Backup,
                                                title = title,
                                                fileName = name,
                                                sizeLabel = formatBytePair(writtenBytes, totalBytes),
                                                fraction = fraction,
                                                cancellable = true,
                                            ),
                                        )
                                    }
                                }
                            }
                            null
                        }
                    }
                    if (restored != null) {
                        applyBackupSettings(restored.settings)
                        if (restored.settings.isEmpty()) "已从备份恢复 ${restored.count} 项" else "已从备份恢复 ${restored.count} 项和设置"
                    } else {
                        val now = System.currentTimeMillis()
                        preferences.edit().putLong("last_backup_at", now).apply()
                        mutableSettings.update { it.copy(lastBackupAt = now) }
                        "加密备份已保存"
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    if (restore) "恢复失败，请检查密码、备份文件和可用空间" else "备份失败，请检查保存位置和可用空间"
                } finally {
                    password.fill('\u0000')
                }
                mutableState.update { it.copy(busy = null, progress = null, transfer = null, message = message) }
                if (restore) refresh()
                refreshSettings()
            } catch (error: CancellationException) {
                val msg = if (restore) "已取消恢复备份" else "已取消加密备份"
                mutableState.update { it.copy(busy = null, progress = null, transfer = null, message = msg) }
                refreshSettings()
                throw error
            }
        }
    }

    /** App settings that travel with a backup; the unlock PIN only when the user has set their own. */
    private fun backupSettings(): Map<String, String> = buildMap {
        val current = state.value
        val options = settings.value
        val appearance = theme.value
        put("sort", current.sort.name)
        put("reverse_sort", current.reverseSort.toString())
        put("grouped", current.grouped.toString())
        put("collapsed_sections", current.collapsed.joinToString("\n"))
        put("background_video", options.backgroundVideo.toString())
        put("auto_pip", options.autoPip.toString())
        put("mute_without_headphones", options.muteWithoutHeadphones.toString())
        put("auto_lock", privacy.autoLock.toString())
        put("biometric_unlock", privacy.biometricUnlock.toString())
        put("theme_mode", appearance.mode.name)
        put("theme_palette", appearance.palette.name)
        put("pure_black", appearance.pureBlack.toString())
        put("tinted_surfaces", appearance.tintedSurfaces.toString())
        privacy.exportPin()?.let { (hash, length) ->
            put("pin", hash)
            put("pin_length", length.toString())
        }
    }

    /**
     * Applies the settings a backup carried; unknown keys from newer versions are ignored. A PIN is never switched
     * silently: while this phone still uses the default PIN, the backup's PIN waits until the user types it once.
     */
    private fun applyBackupSettings(values: Map<String, String>) {
        if (values.isEmpty()) return
        fun flag(key: String) = values[key]?.toBooleanStrictOrNull()
        if (state.value.opened == null) applyViewSettings(values) else pendingView = values
        flag("background_video")?.let(::setBackgroundVideo)
        flag("auto_pip")?.let(::setAutoPip)
        flag("mute_without_headphones")?.let(::setMuteWithoutHeadphones)
        flag("auto_lock")?.let(::setAutoLock)
        flag("biometric_unlock")?.let(::setBiometricUnlock)
        values["theme_mode"]?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }?.let(::setThemeMode)
        values["theme_palette"]?.let { name -> AccentPalette.entries.firstOrNull { it.name == name && it.available } }
            ?.let(::setAccentPalette)
        flag("pure_black")?.let(::setPureBlack)
        flag("tinted_surfaces")?.let(::setTintedSurfaces)
        val pin = values["pin"]
        val length = values["pin_length"]?.toIntOrNull()
        if (pin != null && length != null && privacy.usingDefaultPin && privacy.validStoredPin(pin, length)) {
            pendingPin = pin
            mutableSettings.update { it.copy(backupPin = length) }
        }
    }

    /** Checks [pin] against the restored backup's PIN and switches to it when it matches. Clears [pin]. */
    suspend fun confirmBackupPin(pin: CharArray): Boolean {
        val stored = pendingPin
        val length = settings.value.backupPin
        if (stored == null || length == null) {
            pin.fill('\u0000')
            return false
        }
        val adopted = withContext(Dispatchers.Default) { privacy.importPin(stored, length, pin) }
        if (adopted) {
            pendingPin = null
            mutableSettings.update { it.copy(backupPin = null, pinLength = privacy.pinLength, defaultPin = false) }
            notify("解锁密码已改为备份时的密码")
        }
        return adopted
    }

    fun skipBackupPin() {
        pendingPin = null
        mutableSettings.update { it.copy(backupPin = null) }
    }

    /** Sort order, sections and folded sections from a backup. */
    private fun applyViewSettings(values: Map<String, String>) {
        fun flag(key: String) = values[key]?.toBooleanStrictOrNull()
        values["sort"]?.let { name -> MediaSort.entries.firstOrNull { it.name == name } }?.let { sort ->
            val normalized = if (sort == MediaSort.Oldest) MediaSort.Newest else sort
            val reverse = flag("reverse_sort") ?: (sort == MediaSort.Oldest)
            preferences.edit().putString("sort", normalized.name).putBoolean("reverse_sort", reverse).apply()
            mutableState.update { it.copy(sort = normalized, reverseSort = reverse) }
        }
        flag("grouped")?.let { grouped ->
            preferences.edit().putBoolean("grouped", grouped).apply()
            mutableState.update { it.copy(grouped = grouped) }
        }
        values["collapsed_sections"]?.let { text ->
            val collapsed = text.split('\n').filter { it.isNotBlank() }.toSet()
            preferences.edit().putStringSet("collapsed_sections", collapsed).apply()
            mutableState.update { it.copy(collapsed = collapsed) }
        }
    }

    fun chooseBackupDestination(password: CharArray) {
        pendingBackupPassword?.fill('\u0000')
        pendingBackupPassword = password
    }

    fun backupDestinationSelected(uri: Uri?) {
        val password = pendingBackupPassword ?: return
        pendingBackupPassword = null
        if (uri == null) password.fill('\u0000') else backup(uri, password, restore = false)
    }

    override fun onCleared() {
        pendingBackupPassword?.fill('\u0000')
        // Read access to files picked from the device ends with the activity that picked them.
        if (music.state.value.queue.any { it.local }) music.stop()
        music.detachIfIdle()
        super.onCleared()
    }

    fun notify(message: String) = mutableState.update { it.copy(message = message, batchMoveIds = emptyList()) }

    suspend fun thumbnail(entry: MediaEntry): Bitmap? = loadBitmap { library.thumbnail(entry) }

    /** Thumbnail already decoded in memory, so a tile can draw it in the first frame; a stack shows its top cover. */
    fun cachedThumbnail(entry: MediaEntry): Bitmap? = library.cachedThumbnail(entry.cover ?: entry.id)

    fun cachedThumbnailById(id: String): Bitmap? = library.cachedThumbnail(id)

    suspend fun thumbnailById(id: String): Bitmap? = loadBitmap { library.storedThumbnail(id) }

    /** The item's own picture, a frame for videos even when they have covers; the viewer and player use it. */
    suspend fun frame(entry: MediaEntry): Bitmap? = loadBitmap { library.frame(entry) }

    fun cachedFrame(entry: MediaEntry): Bitmap? = library.cachedThumbnail(entry.id)

    fun cachedPicture(entry: MediaEntry): Bitmap? = library.cachedPicture(entry.id)

    suspend fun picture(entry: MediaEntry): Bitmap? = loadBitmap { library.image(entry, 2304) }

    private suspend fun loadBitmap(decode: () -> Bitmap?) = withContext(previewIo) {
        try {
            decode()
        } catch (_: Exception) {
            null
        }
    }

    fun clearMessage(message: String, batch: List<String>) {
        mutableState.update {
            if (it.message == message && it.batchMoveIds == batch) it.copy(message = null, batchMoveIds = emptyList()) else it
        }
    }

    private companion object {
        const val PAGE_SIZE = 60
        const val MAX_KEPT = 600
        const val MAX_QUEUE = 2_000
        const val MAX_GROUPED = 5_000
        const val VIEWER_CLOSE_MS = 700L
        const val EXTERNAL_GRACE_MS = 60_000L
    }
}
