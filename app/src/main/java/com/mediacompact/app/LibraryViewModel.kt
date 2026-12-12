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

internal data class LibraryState(
    val filter: MediaFilter = MediaFilter.All,
    val sort: MediaSort = MediaSort.Newest,
    val query: String = "",
    val selectedTag: MediaTag? = null,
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
    val message: String? = null,
    val batchMoveIds: List<String> = emptyList(),
    val opened: MediaEntry? = null,
    /** Section the viewer was opened from when the library is grouped; it pages through that section only. */
    val openedSection: String? = null,
)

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
)

internal class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    val library = MediaLibrary.shared(application)
    private val preferences = application.getSharedPreferences("media_compact_settings", Context.MODE_PRIVATE)
    private val mutableState = MutableStateFlow(
        LibraryState(
            sort = MediaSort.entries.firstOrNull { it.name == preferences.getString("sort", null) } ?: MediaSort.Newest,
            grouped = preferences.getBoolean("grouped", false),
            collapsed = preferences.getStringSet("collapsed_sections", null).orEmpty().toSet(),
        ),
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
            pinLength = privacy.pinLength,
            defaultPin = privacy.usingDefaultPin,
            backgroundVideo = preferences.getBoolean("background_video", true),
            autoPip = preferences.getBoolean("auto_pip", false),
            muteWithoutHeadphones = preferences.getBoolean("mute_without_headphones", false),
            unrestricted = unrestricted(application),
        ),
    )
    val settings = mutableSettings.asStateFlow()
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
        mutableState.update { it.copy(selectedTag = tag) }
        refresh()
    }

    fun sort(value: MediaSort) {
        if (value == state.value.sort) return
        preferences.edit().putString("sort", value.name).apply()
        mutableState.update { it.copy(sort = value) }
        refresh()
    }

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
                    val result = library.page(selected.filter, selected.query, 0, limit, count = true,
                        tag = activeTag?.key, sort = selected.sort)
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
                    library.page(current.filter, current.query, current.items.size, PAGE_SIZE, count = false,
                        tag = current.selectedTag?.key, sort = current.sort)
                }
                mutableState.update { it.copy(items = it.items + result.entries) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mutableState.update { it.copy(message = "无法加载更多媒体") }
            }
        }
    }

    fun add(uris: List<Uri>, grantFlags: Int = 0) {
        if (uris.isEmpty() || writeJob?.isActive == true) return
        pageJob?.cancel()
        writeJob = viewModelScope.launch {
            var imported = 0
            val movable = mutableListOf<String>()
            uris.forEachIndexed { index, uri ->
                mutableState.update {
                    it.copy(busy = "正在添加 ${index + 1} / ${uris.size}", progress = index / uris.size.toFloat())
                }
                try {
                    val authorized = withContext(Dispatchers.IO) {
                        prepareCatalog()
                        val id = library.add(uri, grantFlags)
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
            }
            val failed = uris.size - imported
            mutableState.update {
                val message = when {
                    failed == 0 -> "已添加 $imported 项"
                    imported == 0 -> "添加失败，请检查媒体读取权限和可用空间"
                    else -> "已添加 $imported 项，$failed 项添加失败"
                }
                it.copy(busy = null, progress = null, message = message, batchMoveIds = movable)
            }
            refresh()
        }
    }

    fun open(entry: MediaEntry?, section: String? = state.value.openedSection) =
        mutableState.update { it.copy(opened = entry, openedSection = if (entry == null) null else section) }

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
                    library.page(MediaFilter.Audio, current.query, 0, MAX_QUEUE, count = false,
                        tag = current.selectedTag?.key, markedOnly = current.filter.favorites, sort = current.sort).entries
                }.getOrDefault(emptyList())
            }.let { if (it.any { item -> item.id == entry.id }) it else listOf(entry) + it }
            if (locked.value) return@launch
            music.play(queue, queue.indexOfFirst { it.id == entry.id })
        }
    }

    /** Opens files picked from the device without importing them; they live in memory until the app is closed. */
    fun openLocal(uris: List<Uri>) {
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
                opened.isEmpty() -> localMessage("无法打开所选文件")
                opened.size < uris.size -> localMessage("已打开 ${opened.size} 项，${uris.size - opened.size} 项不是可播放的媒体")
                opened.size == 1 -> showLocal(opened.single())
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

    fun lockNow() {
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

    /** Re-reads whether battery optimisation is off for the app, e.g. after returning from the system screen. */
    fun refreshUnrestricted() = mutableSettings.update { it.copy(unrestricted = unrestricted(getApplication())) }

    fun lockWait(): Int = privacy.waitSeconds()

    fun setAutoLock(enabled: Boolean) {
        privacy.setAutoLock(enabled)
        mutableSettings.update { it.copy(autoLock = enabled) }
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
        if (playbackPositions.put(entry.id, positionMs) == positionMs) return
        viewModelScope.launch(playbackIo) {
            runCatching { library.saveVideoPosition(entry.id, positionMs) }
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
            mutableState.update { it.copy(busy = "正在导出原件") }
            val message = try {
                withContext(Dispatchers.IO) { library.export(entry, uri) }
                "已导出原件"
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                "无法完成导出，请检查选定位置的访问权限和可用空间"
            }
            mutableState.update { it.copy(busy = null, message = message) }
        }
    }

    fun backup(uri: Uri, password: CharArray, restore: Boolean) {
        if (writeJob?.isActive == true) {
            password.fill('\u0000')
            return
        }
        pageJob?.cancel()
        writeJob = viewModelScope.launch {
            mutableState.update { it.copy(busy = if (restore) "正在恢复备份" else "正在加密备份") }
            val message = try {
                withContext(Dispatchers.IO) {
                    prepareCatalog()
                    if (restore) {
                        val count = library.restore(uri, password)
                        "已从备份恢复 $count 项"
                    } else {
                        library.backup(uri, password)
                        val now = System.currentTimeMillis()
                        preferences.edit().putLong("last_backup_at", now).apply()
                        mutableSettings.update { it.copy(lastBackupAt = now) }
                        "加密备份已保存"
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (restore) "恢复失败，请检查密码、备份文件和可用空间" else "备份失败，请检查保存位置和可用空间"
            } finally {
                password.fill('\u0000')
            }
            mutableState.update { it.copy(busy = null, message = message) }
            if (restore) refresh()
            refreshSettings()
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

    /** Thumbnail already decoded in memory, so a tile or the viewer can draw it in the first frame. */
    fun cachedThumbnail(entry: MediaEntry): Bitmap? = library.cachedThumbnail(entry.id)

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
        const val EXTERNAL_GRACE_MS = 60_000L
    }
}
