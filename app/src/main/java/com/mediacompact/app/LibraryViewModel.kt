package com.mediacompact.app

import android.app.Application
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

internal class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    val library = MediaLibrary(application)
    private val mutableState = MutableStateFlow(LibraryState())
    val state = mutableState.asStateFlow()
    private val previewIo = Dispatchers.IO.limitedParallelism(3)
    private val catalogSetup = Mutex()
    private var catalogReady = false
    private var pageJob: Job? = null
    private var writeJob: Job? = null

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

    fun add(uris: List<Uri>) {
        if (uris.isEmpty() || writeJob?.isActive == true) return
        pageJob?.cancel()
        writeJob = viewModelScope.launch {
            var imported = 0
            uris.forEachIndexed { index, uri ->
                mutableState.update { it.copy(busy = "正在添加 ${index + 1} / ${uris.size}") }
                try {
                    withContext(Dispatchers.IO) {
                        prepareCatalog()
                        library.add(uri)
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
