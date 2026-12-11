package com.mediacompact.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private enum class LibraryDestination { Gallery, Settings, Sources }

@Composable
internal fun MediaCompactApp(model: LibraryViewModel) {
    val state by model.state.collectAsState()
    val settings by model.settings.collectAsState()
    val context = LocalContext.current
    var destination by rememberSaveable { mutableStateOf(LibraryDestination.Gallery) }
    var remove by remember { mutableStateOf<MediaEntry?>(null) }
    var tagsFor by rememberSaveable { mutableStateOf<String?>(null) }
    var createBackup by remember { mutableStateOf(false) }
    var restoreUri by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) model.add(SourceDocuments.selection(result.data), result.data?.flags ?: 0)
    }
    val readPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        model.finishLookupPermission()
    }
    val writePermission = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        model.finishWritePermission(it.resultCode == Activity.RESULT_OK)
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        val entry = model.state.value.opened
        if (result.resultCode == Activity.RESULT_OK && entry != null && uri != null) model.export(entry, uri)
    }
    val backupDestination = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        model.backupDestinationSelected(uri)
    }
    val backupSource = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        restoreUri = uri?.toString()
    }

    LaunchedEffect(destination) {
        if (destination != LibraryDestination.Gallery) {
            model.refreshSettings(includeSources = destination == LibraryDestination.Sources)
        }
    }

    LaunchedEffect(state.message, state.batchMoveIds) {
        state.message?.let {
            val batch = state.batchMoveIds
            val result = snackbar.showSnackbar(it, actionLabel = if (batch.isEmpty()) null else "移出这批",
                duration = if (batch.isEmpty()) SnackbarDuration.Short else SnackbarDuration.Long)
            model.clearMessage(it, batch)
            if (result == SnackbarResult.ActionPerformed) model.prepareBatchMove(batch)
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val opened = state.opened
        when {
            opened != null -> MediaPreview(
                entry = opened,
                model = model,
                onClose = { model.open(null) },
                onRemove = { remove = opened },
                onMove = { model.prepareSourceRemoval(opened.id) },
                onEditTags = { tagsFor = opened.id },
                onExport = {
                    if (state.busy == null) exportPicker.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = opened.mime
                        putExtra(Intent.EXTRA_TITLE, opened.name)
                    })
                },
            )
            destination == LibraryDestination.Settings -> SettingsScreen(
                state = settings,
                busy = state.busy,
                onBack = { destination = LibraryDestination.Gallery },
                onCleanup = { destination = LibraryDestination.Sources },
                onCreateBackup = { createBackup = true },
                onRestoreBackup = { backupSource.launch(arrayOf("application/*")) },
                onCheckUpdates = model::checkUpdates,
                onOpenLink = { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        .onFailure { model.notify("无法打开浏览器") }
                },
                onRefresh = { model.refreshSettings() },
            )
            destination == LibraryDestination.Sources -> SourceCleanupScreen(
                state = settings,
                busy = state.busy,
                onBack = { destination = LibraryDestination.Settings },
                onMoveSource = { source -> model.prepareSourceRemoval(source.media.id) },
                onMore = model::moreSources,
                onRefresh = { model.refreshSettings(includeSources = true) },
            )
            else -> Gallery(
                state = state,
                model = model,
                onSettings = { destination = LibraryDestination.Settings },
                onAdd = { documents.launch(SourceDocuments.picker(multiple = true)) },
                onRemove = { remove = it },
            )
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = if (destination == LibraryDestination.Gallery) 86.dp else 16.dp),
        )
    }

    state.opened?.takeIf { it.id == tagsFor }?.let { entry ->
        EditMediaTags(entry, state.catalogTags, onDismiss = { tagsFor = null }, onSave = { model.saveTags(entry, it) })
    }

    remove?.let { entry ->
        AlertDialog(
            onDismissRequest = { remove = null },
            shape = RoundedCornerShape(30.dp),
            title = { Text("从媒体库删除？") },
            text = { Text(entry.name, maxLines = 4, overflow = TextOverflow.Ellipsis) },
            confirmButton = {
                TextButton(enabled = state.busy == null, onClick = {
                    remove = null
                    model.delete(entry)
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("取消") } },
        )
    }

    settings.removal?.let { removal ->
        val mediaStore = removal.access == SourceAccess.MediaStore
        AlertDialog(
            onDismissRequest = model::dismissSourceRemoval,
            shape = RoundedCornerShape(30.dp),
            title = { Text("移出原件？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (mediaStore) {
                        Text("找到内容一致的本机文件。确认位置后，应用会请求系统写入权限，再核对内容并移入回收站。")
                        Text(removal.path ?: removal.sourceName, style = MaterialTheme.typography.labelLarge)
                    } else {
                        Text("应用会先核对「${removal.sourceName}」和库内副本，再从系统存储删除这份原件。系统删除可能无法恢复。")
                    }
                    Text(lastBackupLabel(settings.lastBackupAt), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(enabled = state.busy == null, onClick = {
                    if (mediaStore && Build.VERSION.SDK_INT >= 30) {
                        runCatching {
                            val request = MediaStore.createWriteRequest(context.contentResolver, listOf(removal.uri))
                            model.awaitWritePermission(removal)
                            writePermission.launch(IntentSenderRequest.Builder(request.intentSender).build())
                        }.onFailure {
                            model.finishWritePermission(false)
                            model.notify("无法打开系统授权")
                        }
                    } else if (!mediaStore) model.removeSource(removal)
                }) {
                    Text(if (mediaStore) "确认找回的文件" else "确认移出", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = model::dismissSourceRemoval) { Text("取消") } },
        )
    }

    settings.lookupPermission?.let { entry ->
        AlertDialog(
            onDismissRequest = model::dismissLookupPermission,
            title = { Text("查找本机原件") },
            text = { Text("授权后，应用会在系统开放的范围内查找与库内副本内容一致的文件。找到后会显示文件位置供你确认。") },
            confirmButton = {
                TextButton(onClick = {
                    model.askForLookupPermission(entry)
                    readPermission.launch(DeviceMediaSources.permissions(entry.video))
                }) { Text("授权并查找") }
            },
            dismissButton = { TextButton(onClick = model::dismissLookupPermission) { Text("取消") } },
        )
    }

    if (settings.findingSource) {
        AlertDialog(
            onDismissRequest = model::cancelSourceLookup,
            title = { Text("正在查找原件") },
            text = { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) },
            confirmButton = { TextButton(onClick = model::cancelSourceLookup) { Text("取消") } },
        )
    }

    val batch = settings.batchRemoval
    if (batch.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = model::dismissBatchMove,
            title = { Text("移出这批 ${batch.size} 项原件？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("应用会逐项核对内容，再删除核对一致的系统文件。")
                    Column(Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
                        batch.forEach { Text(it.sourceName, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = state.busy == null, onClick = { model.moveBatch(batch) }) {
                    Text("确认移出", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = model::dismissBatchMove) { Text("取消") } },
        )
    }

    if (createBackup || restoreUri != null) {
        val target = restoreUri
        BackupPasswordDialog(restore = target != null, onDismiss = {
            createBackup = false
            restoreUri = null
        }, onConfirm = { password ->
            createBackup = false
            restoreUri = null
            if (target != null) {
                model.backup(Uri.parse(target), password, restore = true)
            } else {
                model.chooseBackupDestination(password)
                backupDestination.launch("MediaCompact-backup.mcv")
            }
        })
    }
}

@Composable
private fun BackupPasswordDialog(restore: Boolean, onDismiss: () -> Unit, onConfirm: (CharArray) -> Unit) {
    var password by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    val valid = if (restore) password.isNotEmpty() else password.length >= 8 && password == repeated
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(30.dp),
        title = { Text(if (restore) "恢复加密备份" else "为备份设置密码") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (restore) "恢复会把备份里的媒体添加到当前库。" else "请牢记备份密码，换机恢复时需要它。")
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text("备份密码") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    supportingText = if (restore) null else {{ Text("至少 8 个字符") }},
                )
                if (!restore) OutlinedTextField(
                    value = repeated, onValueChange = { repeated = it },
                    label = { Text("再输一次密码") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                val secret = password.toCharArray()
                password = ""
                repeated = ""
                onConfirm(secret)
            }) { Text(if (restore) "确认恢复" else "选择保存位置") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun Gallery(
    state: LibraryState,
    model: LibraryViewModel,
    onSettings: () -> Unit,
    onAdd: () -> Unit,
    onRemove: (MediaEntry) -> Unit,
) {
    val grid = rememberLazyGridState()
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(state.filter, state.query, state.markedOnly, state.selectedTag?.key) { grid.scrollToItem(0) }
    LaunchedEffect(state.items.size, state.count, state.loading) {
        if (!state.loading && state.items.isNotEmpty() && state.items.size < state.count) {
            snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { index ->
                if (index >= state.items.size - 6) model.loadMore()
            }
        }
    }

    Box(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 148.dp),
            modifier = Modifier.widthIn(max = 920.dp).fillMaxSize(),
            state = grid,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 132.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                LibraryHeader(state, model, onSettings)
            }
            when {
                state.loadFailed -> item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyCard("媒体库暂时无法打开", "", Glyph.Image) {
                        TextButton(onClick = { model.refresh() }) { Text("重试") }
                    }
                }
                state.loading && state.items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().height(206.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    }
                }
                state.items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                    if (state.query.isNotBlank() || state.filter != MediaFilter.All || state.markedOnly || state.selectedTag != null) {
                        EmptyCard("没有匹配的媒体", "试试其他关键词或筛选条件。", Glyph.Search)
                    } else {
                        EmptyCard("还没有媒体", "添加本机的图片和视频，加密保存在媒体库。", Glyph.Image)
                    }
                }
                else -> items(state.items, key = { it.id }) { entry ->
                    MediaTile(entry, model, onOpen = { model.open(entry) }, onRemove = { onRemove(entry) })
                }
            }
        }

        if (!keyboard) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 19.dp),
                shape = CircleShape,
                color = colors.surface.copy(alpha = 0.96f),
                shadowElevation = 9.dp,
            ) {
                Button(
                    onClick = onAdd,
                    enabled = state.busy == null && !state.loading && !state.loadFailed,
                    modifier = Modifier.padding(6.dp).height(50.dp).widthIn(min = 156.dp),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 22.dp),
                    colors = ButtonDefaults.buttonColors(disabledContainerColor = colors.surfaceContainerHigh),
                ) {
                    if (state.busy == null) {
                        Mark(Glyph.Add, MaterialTheme.colorScheme.onPrimary, 20.dp)
                    } else {
                        CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
                    }
                    Spacer(Modifier.width(9.dp))
                    Text(state.busy ?: "添加媒体", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun LibraryHeader(state: LibraryState, model: LibraryViewModel, onSettings: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    Column(Modifier.padding(bottom = 4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("媒体库", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "${state.count} 项 · ${Formatter.formatShortFileSize(context, state.bytes)}",
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            Surface(onClick = onSettings, shape = CircleShape, color = colors.primaryContainer) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mark(Glyph.Settings, colors.onPrimaryContainer, 16.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("设置", color = colors.onPrimaryContainer, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        TextField(
            value = state.query,
            onValueChange = model::query,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            textStyle = MaterialTheme.typography.bodyMedium,
            placeholder = { Text("搜索文件名或标签", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) },
            leadingIcon = { Mark(Glyph.Search, colors.onSurfaceVariant, 19.dp) },
            trailingIcon = if (state.query.isBlank()) null else {{
                IconButton(onClick = { model.query("") }) { Mark(Glyph.Close, colors.onSurfaceVariant, 18.dp, "清除搜索") }
            }},
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = colors.surface, unfocusedContainerColor = colors.surface,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().clip(CircleShape).background(colors.surfaceContainer)
                .padding(4.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            MediaFilter.entries.forEach { filter ->
                val selected = state.filter == filter
                Box(
                    Modifier.weight(1f).height(42.dp).clip(CircleShape)
                        .background(if (selected) colors.surface else Color.Transparent)
                        .selectable(selected, role = Role.Tab, onClick = { model.filter(filter) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(filter.label, color = if (selected) colors.primary else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        LabelFilters(state, model)
    }
}

@Composable
private fun EmptyCard(title: String, detail: String, glyph: Glyph, action: @Composable () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surface, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(76.dp).clip(RoundedCornerShape(26.dp)).background(
                    Brush.linearGradient(listOf(colors.primaryContainer, colors.surfaceContainer)),
                ),
                contentAlignment = Alignment.Center,
            ) { Mark(glyph, colors.primary, 32.dp) }
            Spacer(Modifier.height(18.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            if (detail.isNotBlank()) {
                Text(detail, Modifier.padding(top = 6.dp), color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
            action()
        }
    }
}

@Composable
private fun MediaTile(entry: MediaEntry, model: LibraryViewModel, onOpen: () -> Unit, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, entry.id, entry.thumbnail) { value = model.thumbnail(entry) }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.surface,
        modifier = Modifier.clip(RoundedCornerShape(22.dp)).combinedClickable(
            role = Role.Button, onClickLabel = "预览", onLongClickLabel = "删除", onClick = onOpen, onLongClick = onRemove,
        ),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(1.18f).background(colors.primaryContainer)) {
                val image = bitmap
                if (image != null) {
                    Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Mark(if (entry.video) Glyph.Video else Glyph.Image, colors.onPrimaryContainer, 31.dp)
                    }
                }
                if (entry.video) {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                        shape = CircleShape, color = Color(0xBB121624),
                    ) {
                        Row(Modifier.padding(horizontal = 7.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Mark(Glyph.Play, Color.White, 12.dp)
                            if (entry.duration > 0) {
                                Spacer(Modifier.width(4.dp))
                                Text(durationLabel(entry.duration), color = Color.White, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                if (entry.marked) {
                    Surface(modifier = Modifier.align(Alignment.TopStart).padding(8.dp), shape = CircleShape, color = Color(0xBB121624)) {
                        Box(Modifier.padding(6.dp)) { Mark(Glyph.Bookmark, Color(0xFFE2D5FF), 16.dp, "已标记文件") }
                    }
                }
            }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 11.dp)) {
                Text(entry.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TagLine(entry.tags, colors.primary, Modifier.padding(top = 2.dp))
                Text(Formatter.formatShortFileSize(context, entry.bytes), Modifier.padding(top = 2.dp),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

internal fun durationLabel(ms: Long): String {
    val seconds = ms / 1000
    return if (seconds >= 3600) {
        String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    }
}

internal enum class Glyph {
    Add, Search, Image, Video, Play, Settings, Close, Back, Trash, Folder, Export, More, Bookmark, Tag, Edit,
    Pause, Rewind, Forward, Previous, Next, Muted, Sound, Display, Fullscreen, ExitFullscreen,
}

@Composable
internal fun Mark(glyph: Glyph, color: Color, size: Dp, description: String? = null) {
    val semantics = if (description == null) Modifier else Modifier.semantics { contentDescription = description }
    Canvas(Modifier.size(size).then(semantics)) {
        scale(this.size.width / 24f, this.size.height / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(1.75f, cap = StrokeCap.Round)
            fun line(x: Float, y: Float, endX: Float, endY: Float) =
                drawLine(color, Offset(x, y), Offset(endX, endY), 1.75f, StrokeCap.Round)
            fun polygon(vararg points: Pair<Float, Float>) = drawPath(Path().apply {
                moveTo(points.first().first, points.first().second)
                points.drop(1).forEach { (x, y) -> lineTo(x, y) }
                close()
            }, color)
            when (glyph) {
                Glyph.Add -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
                Glyph.Search -> {
                    drawCircle(color, 5.8f, Offset(10.5f, 10.5f), style = stroke)
                    line(15f, 15f, 20f, 20f)
                }
                Glyph.Image -> {
                    drawRoundRect(color, Offset(3f, 4f), Size(18f, 16f), CornerRadius(4f), style = stroke)
                    drawCircle(color, 1.5f, Offset(8.3f, 9f))
                    line(4f, 17f, 10f, 13f)
                    line(10f, 13f, 13f, 16f)
                    line(13f, 16f, 17f, 12f)
                    line(17f, 12f, 20f, 15f)
                }
                Glyph.Video -> {
                    drawRoundRect(color, Offset(2.8f, 5f), Size(18.4f, 14f), CornerRadius(4f), style = stroke)
                    drawPath(Path().apply { moveTo(10f, 9f); lineTo(15.8f, 12f); lineTo(10f, 15f); close() }, color)
                }
                Glyph.Play -> drawPath(Path().apply { moveTo(7f, 4f); lineTo(20f, 12f); lineTo(7f, 20f); close() }, color)
                Glyph.Settings -> {
                    drawCircle(color, 7f, Offset(12f, 12f), style = stroke)
                    drawCircle(color, 2.3f, Offset(12f, 12f), style = stroke)
                    for (step in 0 until 8) {
                        val angle = step * Math.PI / 4
                        val x = cos(angle).toFloat()
                        val y = sin(angle).toFloat()
                        line(12f + x * 7f, 12f + y * 7f, 12f + x * 9.5f, 12f + y * 9.5f)
                    }
                }
                Glyph.Close -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
                Glyph.Back -> { line(5f, 12f, 19f, 12f); line(5f, 12f, 11f, 6f); line(5f, 12f, 11f, 18f) }
                Glyph.Trash -> {
                    drawRoundRect(color, Offset(6.5f, 7.5f), Size(11f, 13f), CornerRadius(2f), style = stroke)
                    line(4.5f, 7.5f, 19.5f, 7.5f); line(9.5f, 4.5f, 14.5f, 4.5f)
                    line(10f, 11f, 10f, 17f); line(14f, 11f, 14f, 17f)
                }
                Glyph.Folder -> drawPath(Path().apply {
                    moveTo(4f, 5f)
                    lineTo(9f, 5f)
                    lineTo(11f, 7.5f)
                    lineTo(19f, 7.5f)
                    quadraticTo(21f, 7.5f, 21f, 9.5f)
                    lineTo(21f, 17.5f)
                    quadraticTo(21f, 19.5f, 19f, 19.5f)
                    lineTo(5f, 19.5f)
                    quadraticTo(3f, 19.5f, 3f, 17.5f)
                    lineTo(3f, 6.5f)
                    quadraticTo(3f, 5f, 4f, 5f)
                    close()
                }, color, style = stroke)
                Glyph.Export -> {
                    line(12f, 3f, 12f, 15f)
                    line(8f, 11f, 12f, 15f)
                    line(16f, 11f, 12f, 15f)
                    line(5f, 14f, 5f, 19f)
                    line(5f, 19f, 19f, 19f)
                    line(19f, 19f, 19f, 14f)
                }
                Glyph.More -> {
                    drawCircle(color, 1.65f, Offset(5.5f, 12f))
                    drawCircle(color, 1.65f, Offset(12f, 12f))
                    drawCircle(color, 1.65f, Offset(18.5f, 12f))
                }
                Glyph.Bookmark -> drawPath(Path().apply {
                    moveTo(6f, 4f)
                    lineTo(18f, 4f)
                    lineTo(18f, 20f)
                    lineTo(12f, 16f)
                    lineTo(6f, 20f)
                    close()
                }, color, style = stroke)
                Glyph.Tag -> {
                    drawPath(Path().apply {
                        moveTo(3.8f, 4.5f)
                        lineTo(12.3f, 4.5f)
                        lineTo(20.5f, 12.7f)
                        lineTo(12.7f, 20.5f)
                        lineTo(3.8f, 11.6f)
                        close()
                    }, color, style = stroke)
                    drawCircle(color, 1.3f, Offset(8f, 8.6f))
                }
                Glyph.Edit -> {
                    line(5f, 19f, 8.8f, 19f)
                    line(5f, 19f, 5f, 15.2f)
                    line(5f, 15.2f, 15.5f, 4.7f)
                    line(8.8f, 19f, 19.3f, 8.5f)
                    line(15.5f, 4.7f, 19.3f, 8.5f)
                }
                Glyph.Pause -> {
                    drawRoundRect(color, Offset(5.4f, 4.2f), Size(4.5f, 15.6f), CornerRadius(1.2f))
                    drawRoundRect(color, Offset(14.1f, 4.2f), Size(4.5f, 15.6f), CornerRadius(1.2f))
                }
                Glyph.Rewind -> {
                    drawArc(color, -90f, 295f, false, Offset(4.7f, 6.5f), Size(15f, 15f), style = stroke)
                    line(12.2f, 6.5f, 8.3f, 3.5f); line(12.2f, 6.5f, 8.3f, 9.3f)
                }
                Glyph.Forward -> {
                    drawArc(color, -90f, -295f, false, Offset(4.3f, 6.5f), Size(15f, 15f), style = stroke)
                    line(11.8f, 6.5f, 15.7f, 3.5f); line(11.8f, 6.5f, 15.7f, 9.3f)
                }
                Glyph.Previous -> {
                    line(5.5f, 5.9f, 5.5f, 18.1f)
                    polygon(18f to 5f, 7.5f to 12f, 18f to 19f)
                }
                Glyph.Next -> {
                    line(18.5f, 5.9f, 18.5f, 18.1f)
                    polygon(6f to 5f, 16.5f to 12f, 6f to 19f)
                }
                Glyph.Sound, Glyph.Muted -> {
                    polygon(3f to 9f, 7f to 9f, 12f to 5f, 12f to 19f, 7f to 15f, 3f to 15f)
                    if (glyph == Glyph.Sound) {
                        drawArc(color, -45f, 90f, false, Offset(8.5f, 7.3f), Size(9.4f, 9.4f), style = stroke)
                        drawArc(color, -43f, 86f, false, Offset(5.8f, 4.6f), Size(14.8f, 14.8f), style = stroke)
                    } else {
                        line(15.5f, 9.3f, 20.9f, 14.7f); line(20.9f, 9.3f, 15.5f, 14.7f)
                    }
                }
                Glyph.Display -> {
                    drawRoundRect(color, Offset(3.3f, 5.5f), Size(17.4f, 13f), CornerRadius(2.5f), style = stroke)
                    line(7.2f, 10.0f, 7.2f, 14f); line(16.8f, 10.0f, 16.8f, 14f)
                }
                Glyph.Fullscreen, Glyph.ExitFullscreen -> {
                    val outer = if (glyph == Glyph.Fullscreen) 4.8f else 9.1f
                    val inner = if (glyph == Glyph.Fullscreen) 9.4f else 4.5f
                    line(outer, outer, inner, outer); line(outer, outer, outer, inner)
                    line(24f - outer, outer, 24f - inner, outer); line(24f - outer, outer, 24f - outer, inner)
                    line(outer, 24f - outer, inner, 24f - outer); line(outer, 24f - outer, outer, 24f - inner)
                    line(24f - outer, 24f - outer, 24f - inner, 24f - outer)
                    line(24f - outer, 24f - outer, 24f - outer, 24f - inner)
                }
            }
        }
    }
}
