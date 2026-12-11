package com.mediacompact.app

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

@Composable
internal fun SettingsScreen(
    state: SettingsState,
    busy: String?,
    onBack: () -> Unit,
    onCleanup: () -> Unit,
    onCreateBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenLink: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val colors = MaterialTheme.colorScheme
    SettingsPage {
        item { SettingsHeader("设置", onBack) }
        item { StorageCard(state.storage, state.loading, state.failed, onRefresh) }
        item {
            Surface(onClick = onCleanup, shape = RoundedCornerShape(24.dp), color = colors.surface) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mark(Glyph.Trash, colors.primary, 21.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("原件管理", style = MaterialTheme.typography.titleMedium)
                        Text("查看和移出已导入媒体的原件", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    state.storage?.let {
                        Text("${it.pendingSources} 项", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        item {
            Surface(color = colors.surface, shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text("备份与恢复", style = MaterialTheme.typography.titleMedium)
                    Text(busy ?: "用密码保护备份包，可在另一部手机上恢复。", Modifier.padding(top = 4.dp),
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    Text(lastBackupLabel(state.lastBackupAt), Modifier.padding(top = 6.dp),
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onCreateBackup, enabled = busy == null && (state.storage?.mediaBytes ?: 0) > 0) {
                            Text("备份媒体库")
                        }
                        TextButton(onClick = onRestoreBackup, enabled = busy == null) { Text("恢复备份") }
                    }
                }
            }
        }
        item { UpdatesCard(state.update, onCheckUpdates, onOpenLink) }
    }
}

internal fun lastBackupLabel(at: Long): String {
    if (at == 0L) return "还没有备份记录"
    val formatted = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at))
    return "上次备份 $formatted"
}

@Composable
private fun StorageCard(storage: LibraryStorage?, loading: Boolean, failed: Boolean, onRefresh: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    Surface(color = colors.surface, shape = RoundedCornerShape(26.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text("存储占用", style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
            if (storage == null) {
                when {
                    failed -> TextButton(onClick = onRefresh) { Text("重试") }
                    loading -> CircularProgressIndicator(Modifier.padding(top = 12.dp).size(24.dp), strokeWidth = 2.dp)
                }
                return@Column
            }
            Text(size(storage.totalBytes), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.headlineLarge)
            val parts = listOf(
                Triple("媒体文件", storage.mediaBytes, colors.primary),
                Triple("缩略图", storage.thumbnailBytes, Color(0xFF8E83E6)),
                Triple("索引与密钥", storage.indexBytes, Color(0xFF38A7A0)),
            )
            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp).height(7.dp).clip(CircleShape).background(colors.surfaceContainer)) {
                if (storage.totalBytes > 0) parts.forEach { (_, bytes, color) ->
                    if (bytes > 0) Box(Modifier.weight(bytes.toFloat()).height(7.dp).background(color))
                }
            }
            parts.forEach { (label, bytes, color) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(color))
                    Text(label, Modifier.weight(1f).padding(start = 9.dp), style = MaterialTheme.typography.bodyMedium)
                    Text(size(bytes), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = colors.outlineVariant)
            Text("设备剩余 ${size(storage.freeBytes)}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun UpdatesCard(update: UpdateResult, onCheck: () -> Unit, onOpenLink: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surface, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("版本与更新", style = MaterialTheme.typography.titleMedium)
            Text("当前版本 ${BuildConfig.VERSION_NAME}", Modifier.padding(top = 4.dp), color = colors.onSurfaceVariant)
            when (update) {
                UpdateResult.Idle -> Unit
                UpdateResult.Checking -> Text("正在查询 GitHub 发行版", Modifier.padding(top = 8.dp), color = colors.onSurfaceVariant)
                is UpdateResult.Current -> Text("暂无可用更新 · 最新发行版 ${update.latest}", Modifier.padding(top = 8.dp), color = colors.onSurfaceVariant)
                is UpdateResult.Available -> Text("发现新版本 ${update.version}", Modifier.padding(top = 8.dp), color = colors.primary)
                UpdateResult.Failed -> Text("无法读取发行版，稍后重试或打开 GitHub", Modifier.padding(top = 8.dp), color = colors.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (update is UpdateResult.Available) {
                    Button(onClick = { onOpenLink(update.download) }) { Text("下载更新") }
                } else {
                    Button(onClick = onCheck, enabled = update != UpdateResult.Checking) { Text("检查更新") }
                }
                TextButton(onClick = { onOpenLink("${ReleaseUpdates.PROJECT}/releases") }) { Text("GitHub") }
            }
        }
    }
}

@Composable
internal fun SourceCleanupScreen(
    state: SettingsState,
    busy: String?,
    onBack: () -> Unit,
    onMoveSource: (SourceEntry) -> Unit,
    onBindSource: (SourceEntry) -> Unit,
    onMore: () -> Unit,
    onRefresh: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val colors = MaterialTheme.colorScheme
    val list = rememberLazyListState()
    val pending = state.storage?.pendingSources ?: 0
    LaunchedEffect(state.sources.size, pending, busy, state.loading) {
        if (!state.loading && busy == null && state.sources.isNotEmpty() && state.sources.size < pending) {
            snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect {
                if (it >= state.sources.size - 6) onMore()
            }
        }
    }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(), state = list,
            contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SettingsHeader("原件管理", onBack) }
            item {
                Text(
                    busy ?: "选择「移出原件」后，应用会核对库内副本和已授权的原件。",
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            if (state.sources.isEmpty()) item {
                Surface(color = colors.surface, shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp)) {
                        when {
                            state.failed -> TextButton(onClick = onRefresh) { Text("重新载入") }
                            state.loading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            else -> Text("没有待清理的源文件")
                        }
                    }
                }
            }
            items(state.sources, key = { it.media.id }) { source ->
                SourceCard(source, busy == null, onMoveSource, onBindSource)
            }
        }
    }
}

@Composable
private fun SourceCard(source: SourceEntry, enabled: Boolean, onMove: (SourceEntry) -> Unit, onBind: (SourceEntry) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    Surface(color = colors.surface, shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mark(if (source.media.video) Glyph.Video else Glyph.Image, colors.primary, 21.dp)
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(source.media.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val detail = Formatter.formatShortFileSize(context, source.media.bytes)
                    val status = if (source.writable) "已授权" else "待绑定原件"
                    Text("$detail · $status", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(Modifier.align(Alignment.End)) {
                if (source.writable) {
                    TextButton(onClick = { onMove(source) }, enabled = enabled) { Text("移出原件", color = colors.error) }
                } else {
                    TextButton(onClick = { onBind(source) }, enabled = enabled) { Text("绑定原件") }
                }
            }
        }
    }
}

@Composable
private fun SettingsPage(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
            contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
private fun SettingsHeader(title: String, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Surface(color = colors.surface, shape = CircleShape) {
            IconButton(onClick = onBack) { Mark(Glyph.Back, colors.onSurface, 22.dp, "返回") }
        }
        Text(title, modifier = Modifier.padding(top = 14.dp), style = MaterialTheme.typography.headlineLarge)
    }
}
