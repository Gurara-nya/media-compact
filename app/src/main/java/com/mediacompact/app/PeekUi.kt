package com.mediacompact.app

import android.graphics.Bitmap
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

/**
 * What a long, still press on a tile opens: the item rises out of its tile into a card with its covers, file
 * facts, tags and link. Tapping the picture plays or opens the item; tapping outside or going back closes it.
 */
@Composable
internal fun MediaPeek(
    entry: MediaEntry,
    origin: Rect?,
    model: LibraryViewModel,
    gone: Boolean,
    onDismiss: () -> Unit,
    onOpen: (MediaEntry) -> Unit,
    onFavorite: () -> Unit,
    onEditTags: () -> Unit,
    onEditLink: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onEnqueueNext: (() -> Unit)? = null,
    onOpenLink: (String) -> Unit,
    onPromoteCover: (String) -> Unit,
    onRemoveCover: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val metrics = LocalWindowMetrics.current
    val wideLayout = metrics.isLandscapeWide || metrics.width >= 760.dp
    val scope = rememberCoroutineScope()
    val appear = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf(false) }
    var card by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 360f)) }

    fun close() {
        if (leaving) return
        leaving = true
        scope.launch {
            appear.animateTo(0f, tween(190, easing = Motion.EmphasizedAccelerate))
            onDismiss()
        }
    }

    // The viewer or player opens at once, above the card, which fades out underneath it.
    fun open() {
        if (leaving) return
        onOpen(entry)
        close()
    }

    BackHandler { close() }
    // The item left the list on screen (say it was taken out of favourites while viewing them): fold away.
    LaunchedEffect(gone) { if (gone) close() }
    val details by produceState<MediaDetails?>(null, entry.id) { value = model.details(entry) }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = appear.value.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() }
                .clearAndSetSemantics { },
        )
        Surface(
            modifier = Modifier.align(Alignment.Center)
                .padding(horizontal = 22.dp, vertical = 18.dp)
                .widthIn(max = if (wideLayout) 700.dp else 420.dp)
                .fillMaxWidth()
                .wrapContentHeight()
                .onPlaced { card = it.boundsInRoot() }
                .graphicsLayer {
                    val progress = appear.value
                    val bounds = card
                    if (origin != null && bounds != null && bounds.width > 0f) {
                        // Grow out of the tile: start at its width and centre, end in the middle of the screen.
                        val start = (origin.width / bounds.width).coerceIn(0.15f, 1f)
                        val scale = start + (1f - start) * progress
                        scaleX = scale
                        scaleY = scale
                        translationX = (origin.center.x - bounds.center.x) * (1f - progress)
                        translationY = (origin.center.y - bounds.center.y) * (1f - progress)
                    } else {
                        val scale = 0.86f + 0.14f * progress
                        scaleX = scale
                        scaleY = scale
                    }
                    alpha = (progress * 2.4f).coerceIn(0f, 1f)
                }
                .elasticPress(enabled = !leaving, maxScale = 1.015f, pull = 3.dp),
            shape = SquircleShape(30.dp),
            color = colors.floatingContainer,
            shadowElevation = 20.dp,
        ) {
            val mediaBox: @Composable (Modifier) -> Unit = { boxMod ->
                Box(boxMod.background(Color.Black)) {
                    if (entry.video && entry.covers.isNotEmpty()) {
                        CoverPager(entry, model, onOpen = { open() }, onPromote = onPromoteCover, onRemove = onRemoveCover)
                    } else {
                        PeekPicture(entry, model, Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = "打开") {
                            open()
                        })
                    }
                    if (entry.video || entry.audio) {
                        Box(
                            Modifier.align(Alignment.Center).size(64.dp)
                                .elasticPress(maxScale = 1.12f, pull = 2.dp)
                                .background(Color.Black.copy(alpha = 0.48f), CircleShape)
                                .clickable(role = Role.Button, onClickLabel = "播放") {
                                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                    open()
                                },
                            contentAlignment = Alignment.Center,
                        ) { Mark(Glyph.Play, Color.White, 30.dp, "播放") }
                    }
                }
            }

            val infoPane: @Composable (Modifier) -> Unit = { paneMod ->
                Column(paneMod.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 18.dp)) {
                    Text(
                        if (entry.audio) entry.displayTitle else entry.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val facts = buildList {
                        add(
                            when {
                                entry.video -> "视频"
                                entry.audio -> "音频"
                                else -> "图片"
                            },
                        )
                        add(Formatter.formatShortFileSize(context, entry.bytes))
                        if (entry.duration > 0) add(durationLabel(entry.duration))
                        details?.let { info -> if (info.width != null && info.height != null) add("${info.width} × ${info.height}") }
                        if (entry.imported > 0) add(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(entry.imported)) + " 导入")
                    }
                    Text(
                        facts.joinToString(" · "),
                        Modifier.padding(top = 4.dp),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (entry.tags.isNotEmpty()) TagLine(entry.tags, colors.primary, Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(12.dp))
                    val link = entry.link
                    if (link != null) {
                        Surface(
                            onClick = { onOpenLink(link) },
                            shape = SquircleShape(16.dp),
                            color = colors.surfaceContainerHigh,
                            modifier = Modifier.elasticPress(maxScale = 1.025f, pull = 2.dp),
                        ) {
                            Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Mark(Glyph.Link, colors.primary, 18.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(linkTitle(link), color = colors.primary, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(link, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconAction(Glyph.Edit, "编辑链接", onEditLink, tint = colors.onSurfaceVariant, size = 40.dp, iconSize = 18.dp)
                            }
                        }
                    } else if (entry.video && entry.covers.isEmpty()) {
                        Text(
                            "多选这个视频和几张图片，点「设为封面」就能把它们叠在一起。",
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (wideLayout) Spacer(Modifier.weight(1f, fill = false))
                    Spacer(Modifier.height(14.dp))
                    var moreMenu by remember { mutableStateOf(false) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrismButton(
                            onClick = { open() },
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier.weight(1f).height(44.dp),
                        ) {
                            Mark(if (entry.video || entry.audio) Glyph.Play else Glyph.Image, colors.onPrimary, 18.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(if (entry.video || entry.audio) "播放" else "查看", maxLines = 1)
                        }
                        PrismTonalIconButton(
                            glyph = if (entry.marked) Glyph.HeartFilled else Glyph.Heart,
                            description = if (entry.marked) "取消收藏" else "收藏",
                            active = entry.marked,
                            accentTint = if (entry.marked) FavoriteRed else null,
                            onClick = {
                                haptics.performHapticFeedback(if (entry.marked) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                                onFavorite()
                            },
                        )
                        PrismTonalIconButton(
                            glyph = Glyph.Tag,
                            description = "收藏与标签",
                            onClick = onEditTags,
                        )
                        PrismTonalIconButton(
                            glyph = Glyph.Share,
                            description = "分享",
                            onClick = {
                                close()
                                onShare()
                            },
                        )
                        Box {
                            PrismTonalIconButton(
                                glyph = Glyph.More,
                                description = "更多操作",
                                onClick = { moreMenu = true },
                            )
                            val peekActions = buildList {
                                if ((entry.audio || entry.video) && onEnqueueNext != null) {
                                    add(
                                        PopupEntry.Item(
                                            label = "加入下一首播放",
                                            glyph = Glyph.QueueAdd,
                                            onClick = {
                                                onEnqueueNext()
                                                close()
                                            },
                                        ),
                                    )
                                }
                                add(
                                    PopupEntry.Item(
                                        label = if (entry.link == null) "添加来源链接" else "编辑来源链接",
                                        glyph = Glyph.Link,
                                        onClick = onEditLink,
                                    ),
                                )
                                if (!entry.local) {
                                    add(
                                        PopupEntry.Item(
                                            label = "重命名文件",
                                            glyph = Glyph.Edit,
                                            onClick = onRename,
                                        ),
                                    )
                                }
                            }
                            AnchoredPopupMenu(moreMenu, { moreMenu = false }, peekActions)
                        }
                    }
                }
            }

            if (wideLayout) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    mediaBox(
                        Modifier
                            .weight(1.08f)
                            .aspectRatio(1.18f)
                            .clip(SquircleShape(topStart = 30.dp, topEnd = 0.dp, bottomEnd = 0.dp, bottomStart = 30.dp)),
                    )
                    infoPane(Modifier.weight(1f))
                }
            } else {
                Column {
                    mediaBox(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .clip(SquircleShape(topStart = 30.dp, topEnd = 30.dp, bottomEnd = 0.dp, bottomStart = 0.dp)),
                    )
                    infoPane(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** The item's own picture: a thumbnail at once, then the sharp image for pictures. */
@Composable
private fun PeekPicture(entry: MediaEntry, model: LibraryViewModel, modifier: Modifier) = key(entry.id, entry.cover) {
    val thumbnail by produceState(remember(entry.id, entry.cover) { model.cachedThumbnail(entry) }, entry.id, entry.cover) {
        if (value == null && entry.previewable) value = model.thumbnail(entry)
    }
    val sharp by produceState<Bitmap?>(null, entry.id) {
        if (!entry.video && !entry.audio) value = model.picture(entry)
    }
    Box(modifier) {
        if (entry.audio) {
            AlbumArt(entry, thumbnail, Modifier.fillMaxSize(), glyphSize = 56.dp)
        } else {
            PeekBitmap(sharp ?: thumbnail)
        }
    }
}

@Composable
private fun BoxScope.PeekBitmap(bitmap: Bitmap?) {
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    if (image != null) {
        Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    } else {
        Mark(Glyph.Image, Color.White.copy(alpha = 0.4f), 40.dp, modifier = Modifier.align(Alignment.Center))
    }
}

/** Covers of a stacked video, side by side; each can be put on top or taken off the stack. */
@Composable
private fun CoverPager(
    video: MediaEntry,
    model: LibraryViewModel,
    onOpen: () -> Unit,
    onPromote: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    val covers by produceState(emptyList<MediaEntry>(), video.covers) { value = model.coverEntries(video) }
    val pager = rememberPagerState { covers.size }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { covers.getOrNull(it)?.id ?: it }) { page ->
            val cover = covers.getOrNull(page) ?: return@HorizontalPager
            val thumbnail by produceState(remember(cover.id) { model.cachedThumbnail(cover) }, cover.id) {
                if (value == null) value = model.thumbnail(cover)
            }
            val sharp by produceState<Bitmap?>(null, cover.id, pager.settledPage == page) {
                if (pager.settledPage == page && value == null) value = model.picture(cover)
            }
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        // Neighbouring covers tilt away a little, like cards fanned from a stack.
                        val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                        rotationZ = offset * -6f
                        val depth = 1f - 0.12f * abs(offset).coerceIn(0f, 1f)
                        scaleX = depth
                        scaleY = depth
                    }
                    .clickable(role = Role.Button, onClickLabel = "播放视频", onClick = onOpen),
            ) { PeekBitmap(sharp ?: thumbnail) }
        }
        Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().height(64.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent))),
        )
        val current = covers.getOrNull(pager.currentPage)
        Row(
            Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 12.dp)
                .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Mark(Glyph.Stack, Color.White, 14.dp)
            Spacer(Modifier.width(6.dp))
            Text(
                if (covers.isEmpty()) "封面" else "封面 ${pager.currentPage + 1} / ${covers.size}",
                color = Color.White, style = MaterialTheme.typography.labelMedium,
            )
        }
        if (current != null) {
            var menu by remember { mutableStateOf(false) }
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                IconAction(Glyph.More, "封面操作", { menu = true }, tint = Color.White)
                val coverActions = buildList {
                    if (pager.currentPage > 0) {
                        add(
                            PopupEntry.Item(
                                label = "设为首张封面",
                                glyph = Glyph.Stack,
                                onClick = { onPromote(current.id) },
                            ),
                        )
                    }
                    add(
                        PopupEntry.Item(
                            label = "取消这张封面",
                            glyph = Glyph.Close,
                            destructive = true,
                            onClick = { onRemove(current.id) },
                        ),
                    )
                }
                AnchoredPopupMenu(menu, { menu = false }, coverActions)
            }
        }
        if (covers.size > 1) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(covers.size) { index ->
                    Box(
                        Modifier.size(if (index == pager.currentPage) 8.dp else 6.dp)
                            .background(Color.White.copy(alpha = if (index == pager.currentPage) 0.95f else 0.5f), CircleShape),
                    )
                }
            }
        }
    }
}

/** A short, readable name for a link: its site, or the app it opens. */
internal fun linkTitle(link: String): String {
    val uri = runCatching { Uri.parse(link) }.getOrNull()
    return when (uri?.scheme?.lowercase()) {
        "tg" -> "Telegram"
        "magnet" -> "磁力链接"
        else -> uri?.host?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: "链接"
    }
}

/** Adds, changes or removes an item's link. [onSave] gets the text as typed and returns false if it is unusable. */
@Composable
internal fun LinkDialog(initial: String?, onDismiss: () -> Unit, onSave: (String) -> Boolean) {
    val colors = MaterialTheme.colorScheme
    var input by remember { mutableStateOf(initial.orEmpty()) }
    val valid = input.isBlank() || normalizeLink(input) != null
    val changed = input.trim() != initial.orEmpty()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 460.dp).elasticPress(maxScale = 1.015f, pull = 3.dp),
        shape = SquircleShape(PrismCorner.Alert),
        containerColor = colors.floatingContainer,
        icon = { GlyphBadge(Glyph.Link, colors.primary, size = 52.dp, iconSize = 26.dp) },
        title = { Text(if (initial == null) "添加链接" else "编辑链接") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("例如 Telegram 消息、网页或下载页的地址。", color = colors.onSurfaceVariant)
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(2_048) },
                    label = { Text("链接") },
                    placeholder = { Text("https://t.me/…") },
                    singleLine = true,
                    isError = !valid,
                    supportingText = if (!valid) {{ Text("请输入网址、tg: 或 magnet: 链接") }} else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (valid && changed && onSave(input)) onDismiss() }),
                    shape = SquircleShape(16.dp),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = {
            PrismButton(
                enabled = valid && changed,
                destructive = input.isBlank() && initial != null,
                onClick = { if (onSave(input)) onDismiss() },
            ) {
                Text(if (input.isBlank() && initial != null) "移除链接" else "保存")
            }
        },
        dismissButton = { PrismTonalButton(onClick = onDismiss) { Text("取消") } },
    )
}
