package com.mediacompact.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** The favourite heart: one fixed red, so it reads the same over pictures, the player and the plain background. */
internal val FavoriteRed = Color(0xFFFF4D67)

/** How many of the selected items carry a tag (or are favourites). */
internal enum class Coverage { None, Some, All }

internal fun coverage(count: Int, total: Int) = when {
    count == 0 || total == 0 -> Coverage.None
    count >= total -> Coverage.All
    else -> Coverage.Some
}

@Composable
internal fun LabelFilters(
    state: LibraryState,
    model: LibraryViewModel,
    onRenameTag: (MediaTag) -> Unit,
    onDeleteTag: (MediaTag) -> Unit,
) {
    var tagsOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = colors.secondaryContainer,
        selectedLabelColor = colors.onSecondaryContainer,
    )
    val scrollState = rememberScrollState()
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val fadePx = 20.dp.toPx()
                if (scrollState.canScrollBackward && size.width > fadePx * 2f) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.Black),
                            startX = 0f,
                            endX = fadePx,
                        ),
                        size = androidx.compose.ui.geometry.Size(fadePx, size.height),
                        blendMode = BlendMode.DstIn,
                    )
                }
                if (scrollState.canScrollForward && size.width > fadePx * 2f) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Black, Color.Transparent),
                            startX = size.width - fadePx,
                            endX = size.width,
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(size.width - fadePx, 0f),
                        size = androidx.compose.ui.geometry.Size(fadePx, size.height),
                        blendMode = BlendMode.DstIn,
                    )
                }
            }
            .horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = state.grouped,
            onClick = {
                haptics.performHapticFeedback(if (state.grouped) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                model.setGrouped(!state.grouped)
            },
            label = { Text("分区") },
            leadingIcon = {
                Mark(Glyph.Sections, if (state.grouped) colors.onSecondaryContainer else colors.onSurfaceVariant, 16.dp)
            },
            shape = CircleShape,
            colors = chipColors,
            modifier = Modifier.elasticPress(maxScale = 1.05f, pull = 2.dp)
                .semantics { stateDescription = if (state.grouped) "按标签分区" else "不分区" },
        )
        Box {
            val tagged = state.selectedTag != null
            FilterChip(
                selected = tagged,
                enabled = state.catalogTags.isNotEmpty(),
                onClick = { tagsOpen = true },
                label = {
                    Text(state.selectedTag?.let { "标签 · ${it.name}" } ?: "标签", maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                leadingIcon = { Mark(Glyph.Tag, if (tagged) colors.onSecondaryContainer else colors.onSurfaceVariant, 16.dp) },
                trailingIcon = { Mark(Glyph.ChevronDown, if (tagged) colors.onSecondaryContainer else colors.onSurfaceVariant, 16.dp) },
                shape = CircleShape,
                colors = chipColors,
                modifier = Modifier.elasticPress(enabled = state.catalogTags.isNotEmpty(), maxScale = 1.05f, pull = 2.dp),
            )
            val entries = buildList {
                add(
                    PopupEntry.Item(
                        label = "全部标签",
                        glyph = Glyph.Tag,
                        selected = state.selectedTag == null,
                        onClick = { model.filterTag(null) },
                    ),
                )
                state.catalogTags.forEach { tag ->
                    add(
                        PopupEntry.Item(
                            label = tag.name,
                            glyph = Glyph.Tag,
                            selected = tag.key == state.selectedTag?.key,
                            onClick = { model.filterTag(tag) },
                        ),
                    )
                }
                state.selectedTag?.let { tag ->
                    add(PopupEntry.Divider)
                    add(
                        PopupEntry.Item(
                            label = "重命名「${tag.name}」",
                            glyph = Glyph.Edit,
                            onClick = { onRenameTag(tag) },
                        ),
                    )
                    add(
                        PopupEntry.Item(
                            label = "删除这个标签",
                            glyph = Glyph.Trash,
                            destructive = true,
                            onClick = { onDeleteTag(tag) },
                        ),
                    )
                }
            }
            AnchoredPopupMenu(
                expanded = tagsOpen,
                onDismissRequest = { tagsOpen = false },
                entries = entries,
            )
        }
        FilterChip(
            selected = state.inProgressOnly,
            onClick = {
                haptics.performHapticFeedback(if (state.inProgressOnly) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                model.toggleInProgressOnly()
            },
            label = { Text("继续播放") },
            leadingIcon = {
                Mark(Glyph.Play, if (state.inProgressOnly) colors.onSecondaryContainer else colors.onSurfaceVariant, 14.dp)
            },
            shape = CircleShape,
            colors = chipColors,
            modifier = Modifier.elasticPress(maxScale = 1.05f, pull = 2.dp),
        )
        FilterChip(
            selected = state.withLinkOnly,
            onClick = {
                haptics.performHapticFeedback(if (state.withLinkOnly) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                model.toggleWithLinkOnly()
            },
            label = { Text("带链接") },
            leadingIcon = {
                Mark(Glyph.Link, if (state.withLinkOnly) colors.onSecondaryContainer else colors.onSurfaceVariant, 15.dp)
            },
            shape = CircleShape,
            colors = chipColors,
            modifier = Modifier.elasticPress(maxScale = 1.05f, pull = 2.dp),
        )
    }
}

@Composable
internal fun TagLine(tags: List<MediaTag>, color: Color, modifier: Modifier = Modifier) {
    if (tags.isNotEmpty()) {
        Text(tags.joinToString("  ") { "#${it.name}" }, modifier, color = color,
            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Floating tray shown while items are selected: the heart and every tag as one-tap toggles that apply to the whole
 * selection. A tag on all selected items is checked, on some of them shows a dash.
 */
@Composable
internal fun QuickTagBar(
    selected: List<MediaEntry>,
    catalog: List<MediaTag>,
    onCovers: (() -> Unit)?,
    onFavorite: () -> Unit,
    onTag: (MediaTag) -> Unit,
    onNewTag: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val favorites = coverage(selected.count { it.marked }, selected.size)
    Surface(
        modifier = modifier.fillMaxWidth().widthIn(max = 680.dp),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerHigh,
        shadowElevation = 10.dp,
    ) {
        Column(Modifier.padding(top = 12.dp, bottom = 12.dp)) {
            Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Mark(Glyph.Tag, colors.primary, 16.dp)
                Spacer(Modifier.width(6.dp))
                Text("一键设置 · ${selected.size} 项", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.weight(1f))
                Text("再点一次即移除", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.size(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onCovers != null) {
                    item(key = "covers") { CoverChip(selected.size - 1, onCovers) }
                }
                item(key = "favorite") {
                    TagToggle("收藏", Glyph.Heart, favorites, accent = FavoriteRed, onClick = onFavorite)
                }
                items(catalog, key = { it.key }) { tag ->
                    val cover = coverage(selected.count { entry -> entry.tags.any { it.key == tag.key } }, selected.size)
                    TagToggle(tag.name, Glyph.Tag, cover) { onTag(tag) }
                }
                item(key = "new") { NewTagChip(onNewTag) }
            }
        }
    }
}

/** A tag that toggles with one tap, with a little pop when it lands on everything selected. */
@Composable
internal fun TagToggle(
    label: String,
    glyph: Glyph,
    coverage: Coverage,
    accent: Color? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.6f, stiffness = 700f), label = "tagPress")
    val pop = remember { Animatable(1f) }
    val previous = remember { arrayOf(coverage) }
    LaunchedEffect(coverage) {
        if (coverage == Coverage.All && previous[0] != Coverage.All) {
            pop.snapTo(0.82f)
            pop.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 650f))
        }
        previous[0] = coverage
    }
    val tone = accent ?: colors.primary
    val container by animateColorAsState(
        when (coverage) {
            Coverage.All -> if (accent != null) accent.copy(alpha = 0.18f) else colors.primaryContainer
            Coverage.Some -> colors.secondaryContainer
            Coverage.None -> colors.surfaceContainerLowest
        },
        tween(200), label = "tagContainer",
    )
    val content by animateColorAsState(
        when (coverage) {
            Coverage.All -> if (accent != null) accent else colors.onPrimaryContainer
            Coverage.Some -> colors.onSecondaryContainer
            Coverage.None -> colors.onSurface
        },
        tween(200), label = "tagContent",
    )
    val edge by animateColorAsState(if (coverage == Coverage.None) colors.outlineVariant else Color.Transparent, tween(200), label = "tagEdge")
    Row(
        Modifier
            .graphicsLayer {
                val scale = press * pop.value
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(container)
            .border(1.dp, edge, CircleShape)
            .triStateToggleable(
                state = when (coverage) {
                    Coverage.All -> ToggleableState.On
                    Coverage.Some -> ToggleableState.Indeterminate
                    Coverage.None -> ToggleableState.Off
                },
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Checkbox,
            ) {
                haptics.performHapticFeedback(if (coverage == Coverage.All) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                onClick()
            }
            .padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            targetState = coverage,
            transitionSpec = {
                (scaleIn(spring(dampingRatio = 0.45f, stiffness = 650f), initialScale = 0.4f) + fadeIn(tween(120))) togetherWith
                    (scaleOut(tween(100), targetScale = 0.4f) + fadeOut(tween(90)))
            },
            label = "tagMark",
        ) { state ->
            val mark = when {
                state == Coverage.Some -> Glyph.Minus
                state == Coverage.All && glyph == Glyph.Heart -> Glyph.HeartFilled
                state == Coverage.All -> Glyph.Check
                else -> glyph
            }
            Mark(mark, if (state == Coverage.None) tone else content, 16.dp)
        }
        Spacer(Modifier.width(6.dp))
        Text(label, Modifier.widthIn(max = 168.dp), color = content, style = MaterialTheme.typography.labelLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Shown when one video and some pictures are selected: stacks the pictures onto the video as its covers. */
@Composable
private fun CoverChip(pictures: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.clip(CircleShape)
            .background(colors.tertiaryContainer)
            .clickable(role = Role.Button, onClickLabel = "把所选图片设为视频封面") {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            }
            .padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mark(Glyph.Stack, colors.onTertiaryContainer, 16.dp)
        Spacer(Modifier.width(6.dp))
        Text("设为封面 · $pictures 张", color = colors.onTertiaryContainer, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun NewTagChip(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.clip(CircleShape)
            .border(1.dp, colors.primary.copy(alpha = 0.5f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mark(Glyph.Add, colors.primary, 16.dp)
        Spacer(Modifier.width(6.dp))
        Text("新标签", color = colors.primary, style = MaterialTheme.typography.labelLarge)
    }
}

/** Asks for a tag name: a new tag, or a new name for an existing one. [onConfirm] returns false for unusable names. */
@Composable
internal fun TagNameDialog(
    title: String,
    detail: String?,
    initial: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Boolean,
) {
    val colors = MaterialTheme.colorScheme
    var input by remember { mutableStateOf(initial) }
    val tag = mediaTag(input)
    val invalid = input.isNotBlank() && tag == null
    val changed = tag != null && tag.name != initial.trim()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(30.dp),
        containerColor = colors.surfaceContainerHigh,
        icon = { GlyphBadge(Glyph.Tag, colors.primary, size = 52.dp, iconSize = 26.dp) },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (detail != null) Text(detail, color = colors.onSurfaceVariant)
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(64) },
                    label = { Text("标签名称") },
                    singleLine = true,
                    isError = invalid,
                    supportingText = if (invalid) {{ Text("请输入 1–64 个字符的标签") }} else null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (changed) onConfirm(input) }),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = { TextButton(enabled = changed, onClick = { onConfirm(input) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/**
 * Labels of one item in the viewer: the heart and every tag apply the moment they are tapped, and a new tag can be
 * typed in place.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TagSheet(
    entry: MediaEntry,
    catalog: List<MediaTag>,
    onFavorite: () -> Unit,
    onTag: (MediaTag) -> Unit,
    onCreate: (String) -> Boolean,
    onLink: (String) -> Boolean,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var input by remember(entry.id) { mutableStateOf("") }
    val typed = mediaTag(input)
    val invalid = input.isNotBlank() && typed == null
    val tags = remember(catalog, entry.tags) { (catalog + entry.tags).distinctBy { it.key } }
    fun create() {
        if (typed != null && onCreate(input)) input = ""
    }
    var linkInput by remember(entry.id, entry.link) { mutableStateOf(entry.link.orEmpty()) }
    val linkValid = linkInput.isBlank() || normalizeLink(linkInput) != null
    val linkChanged = linkInput.trim() != entry.link.orEmpty()
    fun saveLink() {
        if (linkValid && linkChanged) onLink(linkInput)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceContainerLow) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().heightIn(max = 560.dp).verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                Text("收藏、标签与链接", style = MaterialTheme.typography.titleLarge)
                Text(
                    entry.name, Modifier.padding(top = 2.dp), color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TagToggle("收藏", Glyph.Heart, if (entry.marked) Coverage.All else Coverage.None, accent = FavoriteRed, onClick = onFavorite)
                tags.forEach { tag ->
                    val has = entry.tags.any { it.key == tag.key }
                    TagToggle(tag.name, Glyph.Tag, if (has) Coverage.All else Coverage.None) { onTag(tag) }
                }
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(64) },
                label = { Text("新建标签") },
                singleLine = true,
                isError = invalid,
                supportingText = if (invalid) {{ Text("请输入 1–64 个字符的标签") }} else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { create() }),
                trailingIcon = {
                    IconButton(onClick = ::create, enabled = typed != null) {
                        Mark(Glyph.Add, if (typed != null) colors.primary else colors.onSurfaceVariant, 20.dp, "添加标签")
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = linkInput,
                onValueChange = { linkInput = it.take(2_048) },
                label = { Text("链接") },
                placeholder = { Text("例如 Telegram 消息地址") },
                leadingIcon = { Mark(Glyph.Link, colors.onSurfaceVariant, 18.dp) },
                singleLine = true,
                isError = !linkValid,
                supportingText = if (!linkValid) {{ Text("请输入网址、tg: 或 magnet: 链接") }} else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { saveLink() }),
                trailingIcon = {
                    IconButton(onClick = ::saveLink, enabled = linkValid && linkChanged) {
                        Mark(Glyph.Check, if (linkValid && linkChanged) colors.primary else colors.onSurfaceVariant, 20.dp, "保存链接")
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun EditTimeMarker(marker: TimeMarker?, timeMs: Long, onDismiss: () -> Unit, onSave: (String) -> Boolean) {
    val colors = MaterialTheme.colorScheme
    var label by remember(marker?.id, timeMs) { mutableStateOf(marker?.label.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.elasticPress(maxScale = 1.015f, pull = 3.dp),
        shape = SquircleShape(PrismCorner.Alert),
        containerColor = colors.floatingContainer,
        icon = { GlyphBadge(Glyph.Flag, colors.primary, size = 50.dp, iconSize = 24.dp) },
        title = { Text(if (marker == null) "添加时间标记" else "编辑时间标记") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    durationLabel(timeMs),
                    color = colors.primary,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(256) },
                    label = { Text("标记说明（可选）") },
                    singleLine = true,
                    shape = SquircleShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.Button(
                onClick = { if (onSave(label)) onDismiss() },
                shape = CircleShape,
            ) { Text("保存标记") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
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
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GlyphBadge(Glyph.Flag, colors.primary, size = 42.dp, iconSize = 20.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("时间书签", style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (markers.isEmpty()) "记录精彩片段，随时点按直达" else "共 ${markers.size} 个时间点，点按即可跳转",
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                androidx.compose.material3.FilledTonalButton(
                    onClick = onAdd,
                    shape = CircleShape,
                ) {
                    Mark(Glyph.Add, colors.onSecondaryContainer, 17.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("记当前点")
                }
            }
            if (markers.isNotEmpty()) {
                SettingsGroup {
                    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                        markers.forEachIndexed { idx, marker ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button, onClick = { onSeek(marker) })
                                    .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    durationLabel(marker.timeMs),
                                    Modifier
                                        .background(colors.primaryContainer, CircleShape)
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    color = colors.onPrimaryContainer,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    marker.label.ifBlank { "书签 ${idx + 1}" },
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(onClick = { onEdit(marker) }) {
                                    Mark(Glyph.Edit, colors.onSurfaceVariant, 18.dp, "编辑时间标记")
                                }
                                IconButton(onClick = { onDelete(marker) }) {
                                    Mark(Glyph.Trash, colors.destructive, 18.dp, "删除时间标记")
                                }
                            }
                            if (idx < markers.lastIndex) {
                                SettingsGroupDivider(insetStart = 16.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}
