package com.mediacompact.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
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
    val query: String = "",
    val items: List<MediaEntry> = emptyList(),
    val count: Int = 0,
    val bytes: Long = 0,
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val busy: String? = null,
    val message: String? = null,
    val opened: MediaEntry? = null,
)

internal data class SettingsState(
    val storage: LibraryStorage? = null,
    val sources: List<SourceEntry> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
    val removal: SourceRemoval? = null,
    val update: UpdateResult = UpdateResult.Idle,
    val lastBackupAt: Long = 0,
)

internal class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    val library = MediaLibrary(application)
    private val mutableState = MutableStateFlow(LibraryState())
    val state = mutableState.asStateFlow()
    private val preferences = application.getSharedPreferences("media_compact_settings", Context.MODE_PRIVATE)
    private val mutableSettings = MutableStateFlow(SettingsState(lastBackupAt = preferences.getLong("last_backup_at", 0)))
    val settings = mutableSettings.asStateFlow()
    private val previewIo = Dispatchers.IO.limitedParallelism(3)
    private val playbackIo = Dispatchers.IO.limitedParallelism(1)
    private val playbackPositions = mutableMapOf<String, Long>()
    private val catalogSetup = Mutex()
    private var catalogReady = false
    private var pageJob: Job? = null
    private var writeJob: Job? = null
    private var settingsJob: Job? = null
    private var prepareSourceJob: Job? = null
    private var pendingBackupPassword: CharArray? = null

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

    fun refresh(debounce: Boolean = false) {
        pageJob?.cancel()
        mutableState.update { it.copy(loading = true, loadFailed = false) }
        val selected = state.value
        pageJob = viewModelScope.launch {
            try {
                if (debounce) delay(160)
                val result = withContext(Dispatchers.IO) {
                    prepareCatalog()
                    library.page(selected.filter, selected.query, 0, PAGE_SIZE, count = true)
                }
                mutableState.update {
                    it.copy(items = result.entries, count = result.total, bytes = result.bytes, loading = false)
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
        if (current.loading || pageJob?.isActive == true || writeJob?.isActive == true || current.items.size >= current.count) return
        pageJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    library.page(current.filter, current.query, current.items.size, PAGE_SIZE, count = false)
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
            uris.forEachIndexed { index, uri ->
                mutableState.update { it.copy(busy = "正在添加 ${index + 1} / ${uris.size}") }
                try {
                    withContext(Dispatchers.IO) {
                        prepareCatalog()
                        library.add(uri, grantFlags)
                    }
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
                it.copy(busy = null, message = message)
            }
            refresh()
        }
    }

    fun open(entry: MediaEntry?) = mutableState.update { it.copy(opened = entry) }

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

    fun delete(entry: MediaEntry) {
        if (writeJob?.isActive == true) return
        pageJob?.cancel()
        open(null)
        writeJob = viewModelScope.launch {
            mutableState.update { it.copy(busy = "正在删除") }
            val message = try {
                withContext(Dispatchers.IO) { library.delete(entry) }
                "已从媒体库删除"
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                "删除未完成，重新打开媒体库后可重试"
            }
            mutableState.update { it.copy(busy = null, message = message) }
            refresh()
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
                val removal = withContext(Dispatchers.IO) { library.prepareSourceRemoval(id) }
                mutableSettings.update { it.copy(removal = removal) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: SourceMismatchException) {
                notify("所选文件与库内副本不一致，源文件已保留")
            } catch (_: Exception) {
                notify("暂时无法移出这项原件，可在设置的原件管理中查看授权")
            }
        }
    }

    fun bindSource(id: String, uri: Uri, grantFlags: Int) {
        if (writeJob?.isActive == true) return
        writeJob = viewModelScope.launch {
            mutableState.update { it.copy(busy = "正在核对原件") }
            val message = try {
                withContext(Dispatchers.IO) { library.bindSource(id, uri, grantFlags) }
                "原件已绑定，可以直接移出"
            } catch (error: CancellationException) {
                throw error
            } catch (_: SourceMismatchException) {
                "所选文件与库内副本的内容不一致"
            } catch (_: VaultVerificationException) {
                "库内副本校验失败，无法绑定原件"
            } catch (_: Exception) {
                "系统未授予此文件可保留的读写权限"
            }
            mutableState.update { it.copy(busy = null, message = message) }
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
                "已移出原件"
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
        super.onCleared()
    }

    fun notify(message: String) = mutableState.update { it.copy(message = message) }

    suspend fun thumbnail(entry: MediaEntry): Bitmap? = loadBitmap { library.thumbnail(entry) }

    suspend fun picture(entry: MediaEntry): Bitmap? = loadBitmap { library.image(entry, 2304) }

    private suspend fun loadBitmap(decode: () -> Bitmap?) = withContext(previewIo) {
        try {
            decode()
        } catch (_: Exception) {
            null
        }
    }

    fun clearMessage(message: String) {
        mutableState.update { if (it.message == message) it.copy(message = null) else it }
    }

    private companion object { const val PAGE_SIZE = 60 }
}
