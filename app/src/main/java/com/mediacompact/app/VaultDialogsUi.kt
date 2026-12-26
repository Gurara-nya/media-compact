package com.mediacompact.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Renames a single vault item, pre-selecting the stem while keeping the file extension safe. */
@Composable
internal fun RenameMediaDialog(
    entry: MediaEntry,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val hasDot = '.' in entry.name && entry.name.substringAfterLast('.').length in 1..12
    val stem = if (hasDot) entry.name.substringBeforeLast('.') else entry.name
    val ext = if (hasDot) entry.name.substringAfterLast('.') else null
    var field by remember(entry.id) {
        mutableStateOf(TextFieldValue(stem, selection = TextRange(0, stem.length)))
    }
    val candidate = field.text.trim()
    val fullName = when {
        candidate.isEmpty() -> ""
        ext != null && '.' !in candidate -> "$candidate.$ext"
        else -> candidate
    }
    val valid = candidate.isNotEmpty() && candidate.length <= 220 && fullName != entry.name
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.elasticPress(maxScale = 1.015f, pull = 3.dp),
        shape = SquircleShape(PrismCorner.Alert),
        containerColor = colors.floatingContainer,
        icon = { GlyphBadge(Glyph.Edit, colors.primary, size = 52.dp, iconSize = 25.dp) },
        title = { Text("重命名文件", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = field,
                    onValueChange = { if (it.text.length <= 220) field = it },
                    label = { Text("文件名称") },
                    singleLine = true,
                    suffix = if (ext != null && '.' !in field.text) {
                        { Text(".$ext", color = colors.onSurfaceVariant) }
                    } else null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (valid && onConfirm(fullName)) onDismiss() }),
                    shape = SquircleShape(16.dp),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = { if (onConfirm(fullName)) onDismiss() },
                shape = CircleShape,
                modifier = Modifier.height(44.dp),
            ) { Text("保存") }
        },
        dismissButton = {
            FilledTonalButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier.height(44.dp),
            ) { Text("取消") }
        },
    )
}

/** Batch-renames selected vault items in their current display order with a common prefix and padded index. */
@Composable
internal fun BatchRenameDialog(
    entries: List<MediaEntry>,
    onDismiss: () -> Unit,
    onConfirm: (prefix: String, startNumber: Int) -> Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val initialPrefix = remember(entries) {
        entries.firstOrNull()?.name?.substringBeforeLast('.')?.replace(Regex("""[_-]?\d+$"""), "")?.take(32)?.ifBlank { "媒体" } ?: "媒体"
    }
    var prefix by remember { mutableStateOf(initialPrefix) }
    var startText by remember { mutableStateOf("1") }
    val startNum = startText.toIntOrNull()?.coerceIn(0, 99_999) ?: 1
    val trimmed = prefix.trim()
    val valid = trimmed.isNotEmpty() && trimmed.length <= 160 && entries.isNotEmpty()
    val digits = maxOf(2, (startNum + entries.size - 1).toString().length)
    val firstExt = entries.firstOrNull()?.name?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() && it.length <= 12 }
    val lastExt = entries.lastOrNull()?.name?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() && it.length <= 12 }
    val firstSample = "${trimmed.ifEmpty { "前缀" }}_${startNum.toString().padStart(digits, '0')}" + (firstExt?.let { ".$it" } ?: "")
    val lastSample = "${trimmed.ifEmpty { "前缀" }}_${(startNum + entries.size - 1).toString().padStart(digits, '0')}" + (lastExt?.let { ".$it" } ?: "")
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.elasticPress(maxScale = 1.015f, pull = 3.dp),
        shape = SquircleShape(PrismCorner.Alert),
        containerColor = colors.floatingContainer,
        icon = { GlyphBadge(Glyph.Edit, colors.primary, size = 52.dp, iconSize = 25.dp) },
        title = { Text("批量重命名 ${entries.size} 项", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("按当前排列顺序依次编号，自动保留每个文件原有的扩展名。", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = prefix,
                        onValueChange = { prefix = it.take(160) },
                        label = { Text("名称前缀") },
                        singleLine = true,
                        shape = SquircleShape(16.dp),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                    )
                    OutlinedTextField(
                        value = startText,
                        onValueChange = { startText = it.filter(Char::isDigit).take(5) },
                        label = { Text("起始号") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (valid && onConfirm(trimmed, startNum)) onDismiss() }),
                        shape = SquircleShape(16.dp),
                        modifier = Modifier.width(92.dp),
                    )
                }
                Surface(color = colors.surfaceContainerHigh, shape = SquircleShape(14.dp)) {
                    Text(
                        if (entries.size == 1) "预览：$firstSample" else "预览：$firstSample  →  $lastSample",
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                        color = colors.primary,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = { if (onConfirm(trimmed, startNum)) onDismiss() },
                shape = CircleShape,
                modifier = Modifier.height(44.dp),
            ) { Text("批量重命名") }
        },
        dismissButton = {
            FilledTonalButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier.height(44.dp),
            ) { Text("取消") }
        },
    )
}

/**
 * Sheet shown when external apps (Telegram, browsers, system gallery) share media into Media Compact while
 * unlocked: lets the user attach favourite, tags and any auto-extracted link before encrypting into the vault,
 * or play temporarily without importing.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun IncomingShareSheet(
    payload: IncomingPayload,
    catalogTags: List<MediaTag>,
    onImport: (marked: Boolean, tags: List<MediaTag>, link: String?) -> Unit,
    onPlayOnly: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var marked by remember { mutableStateOf(false) }
    val selectedTags = remember { mutableStateListOf<MediaTag>() }
    val customTags = remember { mutableStateListOf<MediaTag>() }
    var newTagInput by remember { mutableStateOf("") }
    var linkInput by remember(payload.link) { mutableStateOf(payload.link.orEmpty()) }
    val linkValid = linkInput.isBlank() || normalizeLink(linkInput) != null
    val allTags = remember(catalogTags, customTags.size) { (catalogTags + customTags).distinctBy { it.key } }

    fun addNewTag() {
        val tag = mediaTag(newTagInput) ?: return
        if (customTags.none { it.key == tag.key } && catalogTags.none { it.key == tag.key }) customTags += tag
        if (selectedTags.none { it.key == tag.key }) selectedTags += tag
        newTagInput = ""
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = SquircleShape(topStart = 30.dp, topEnd = 30.dp, bottomEnd = 0.dp, bottomStart = 0.dp),
        containerColor = colors.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphBadge(Glyph.Download, colors.primary, size = 46.dp, iconSize = 23.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("收到 ${payload.uris.size} 项外部媒体", style = MaterialTheme.typography.titleLarge)
                    Text("可加密存入媒体库并预设标签，或仅临时打开播放", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TagToggle(
                    label = "收藏",
                    glyph = Glyph.Heart,
                    coverage = if (marked) Coverage.All else Coverage.None,
                    accent = FavoriteRed,
                    onClick = { marked = !marked },
                )
                allTags.forEach { tag ->
                    val chosen = selectedTags.any { it.key == tag.key }
                    TagToggle(
                        label = tag.name,
                        glyph = Glyph.Tag,
                        coverage = if (chosen) Coverage.All else Coverage.None,
                        onClick = {
                            if (chosen) selectedTags.removeAll { it.key == tag.key } else selectedTags += tag
                        },
                    )
                }
            }

            OutlinedTextField(
                value = newTagInput,
                onValueChange = { newTagInput = it.take(64) },
                label = { Text("添加新标签（可选）") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { addNewTag() }),
                trailingIcon = {
                    val ready = mediaTag(newTagInput) != null
                    IconButton(onClick = ::addNewTag, enabled = ready) {
                        Mark(Glyph.Add, if (ready) colors.primary else colors.onSurfaceVariant, 20.dp, "添加标签")
                    }
                },
                shape = SquircleShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = linkInput,
                onValueChange = { linkInput = it.take(2_048) },
                label = { Text("附加来源链接（可选）") },
                placeholder = { Text("https://t.me/…") },
                leadingIcon = { Mark(Glyph.Link, colors.onSurfaceVariant, 18.dp) },
                singleLine = true,
                isError = !linkValid,
                supportingText = if (!linkValid) {{ Text("请输入有效网址、tg: 或 magnet: 链接") }} else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                shape = SquircleShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(
                    onClick = onPlayOnly,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Mark(Glyph.Play, colors.onSecondaryContainer, 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("仅临时播放")
                }
                Button(
                    enabled = linkValid,
                    onClick = {
                        onImport(marked, selectedTags.toList(), linkInput.takeIf { it.isNotBlank() })
                    },
                    shape = CircleShape,
                    modifier = Modifier.weight(1.25f).height(48.dp),
                ) {
                    Mark(Glyph.Shield, colors.onPrimary, 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("加密导入")
                }
            }
        }
    }
}
