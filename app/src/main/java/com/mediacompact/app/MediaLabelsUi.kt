package com.mediacompact.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun LabelFilters(state: LibraryState, model: LibraryViewModel) {
    var tagsOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(
            selected = state.markedOnly,
            onClick = model::filterMarked,
            label = { Text("已标记") },
            leadingIcon = { Mark(Glyph.Bookmark, if (state.markedOnly) colors.primary else colors.onSurfaceVariant, 16.dp) },
            shape = CircleShape,
        )
        Box(Modifier.weight(1f)) {
            FilterChip(
                selected = state.selectedTag != null,
                enabled = state.catalogTags.isNotEmpty(),
                onClick = { tagsOpen = true },
                label = {
                    Text(state.selectedTag?.let { "标签 · ${it.name}" } ?: "标签", maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                leadingIcon = { Mark(Glyph.Tag, colors.onSurfaceVariant, 16.dp) },
                shape = CircleShape,
            )
            DropdownMenu(tagsOpen, { tagsOpen = false }, modifier = Modifier.heightIn(max = 350.dp)) {
                DropdownMenuItem(text = { Text("全部标签") }, onClick = {
                    tagsOpen = false
                    model.filterTag(null)
                })
                state.catalogTags.forEach { tag ->
                    DropdownMenuItem(text = { Text(tag.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }, onClick = {
                        tagsOpen = false
                        model.filterTag(tag)
                    })
                }
            }
        }
    }
}

@Composable
internal fun TagLine(tags: List<MediaTag>, color: Color, modifier: Modifier = Modifier) {
    if (tags.isNotEmpty()) {
        Text(tags.joinToString("  ") { "#${it.name}" }, modifier, color = color,
            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditMediaTags(entry: MediaEntry, catalog: List<MediaTag>, onDismiss: () -> Unit, onSave: (List<MediaTag>) -> Boolean) {
    var selected by remember(entry.id) { mutableStateOf(entry.tags) }
    var input by remember(entry.id) { mutableStateOf("") }
    val typed = mediaTag(input)
    val invalid = input.isNotBlank() && typed == null
    val colors = MaterialTheme.colorScheme
    val suggestionKey = tagKey(input)
    val suggestions = catalog.filter { tag ->
        tag.key.contains(suggestionKey) && selected.none { it.key == tag.key }
    }.take(8)

    fun add(tag: MediaTag) {
        if (selected.none { it.key == tag.key }) selected = selected + tag
        input = ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(30.dp),
        title = { Text("编辑标签") },
        text = {
            Column(Modifier.heightIn(max = 390.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(entry.name, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (selected.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    selected.forEach { tag ->
                        InputChip(
                            selected = true,
                            onClick = { selected = selected.filterNot { it.key == tag.key } },
                            label = { Text(tag.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = { Mark(Glyph.Close, colors.onSurfaceVariant, 13.dp, "移除标签 ${tag.name}") },
                            modifier = Modifier.widthIn(max = 225.dp),
                        )
                    }
                }
                OutlinedTextField(
                    value = input, onValueChange = { input = it }, label = { Text("新标签") },
                    singleLine = true, isError = invalid, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { typed?.let(::add) }),
                    trailingIcon = {
                        IconButton(onClick = { typed?.let(::add) }, enabled = typed != null) {
                            Mark(Glyph.Add, if (typed != null) colors.primary else colors.onSurfaceVariant, 19.dp, "添加标签")
                        }
                    },
                    supportingText = if (invalid) {{ Text("请输入 1–64 个字符的标签") }} else null,
                )
                if (suggestions.isNotEmpty()) {
                    Text("已有标签", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        suggestions.forEach { tag ->
                            SuggestionChip(onClick = { add(tag) }, label = { Text(tag.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.widthIn(max = 225.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !invalid, onClick = {
                val tags = (selected + listOfNotNull(typed)).distinctBy { it.key }
                if (onSave(tags)) onDismiss()
            }) { Text("保存标签") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
internal fun EditTimeMarker(marker: TimeMarker?, timeMs: Long, onDismiss: () -> Unit, onSave: (String) -> Boolean) {
    var label by remember(marker?.id, timeMs) { mutableStateOf(marker?.label.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(if (marker == null) "添加时间标记" else "编辑时间标记") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(durationLabel(timeMs), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = label, onValueChange = { label = it.take(256) },
                    label = { Text("标记名称（可选）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { if (onSave(label)) onDismiss() }) { Text("保存标记") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
internal fun TimeMarkerList(
    markers: List<TimeMarker>,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onSeek: (TimeMarker) -> Unit,
    onEdit: (TimeMarker) -> Unit,
    onDelete: (TimeMarker) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("时间标记") },
        text = {
            Column(Modifier.heightIn(max = 350.dp).verticalScroll(rememberScrollState())) {
                if (markers.isEmpty()) Text("还没有时间标记", color = colors.onSurfaceVariant)
                markers.forEach { marker ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable(role = Role.Button, onClick = { onSeek(marker) }).padding(vertical = 8.dp)) {
                            Text(durationLabel(marker.timeMs), color = colors.primary, style = MaterialTheme.typography.labelLarge)
                            if (marker.label.isNotBlank()) Text(marker.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onEdit(marker) }) { Mark(Glyph.Edit, colors.onSurfaceVariant, 18.dp, "编辑时间标记") }
                        IconButton(onClick = { onDelete(marker) }) { Mark(Glyph.Trash, colors.error, 18.dp, "删除时间标记") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onAdd) { Text("添加当前位置") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}
