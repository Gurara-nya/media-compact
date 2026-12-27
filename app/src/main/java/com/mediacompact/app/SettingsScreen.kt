package com.mediacompact.app

import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

@Composable
internal fun SettingsScreen(
    state: SettingsState,
    theme: ThemePreferences,
    busy: String?,
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onPaletteChange: (AccentPalette) -> Unit,
    onPureBlackChange: (Boolean) -> Unit,
    onTintedSurfacesChange: (Boolean) -> Unit,
    onCleanup: () -> Unit,
    onDuplicates: () -> Unit,
    onCreateBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenLink: (String) -> Unit,
    onRefresh: () -> Unit,
    onLockNow: () -> Unit,
    onAutoLockChange: (Boolean) -> Unit,
    onBiometricUnlockChange: (Boolean) -> Unit,
    onChangePin: () -> Unit,
    pipSupported: Boolean,
    onBackgroundVideoChange: (Boolean) -> Unit,
    onAutoPipChange: (Boolean) -> Unit,
    onUnrestricted: () -> Unit,
    onMuteWithoutHeadphonesChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val metrics = LocalWindowMetrics.current
    val twoColumns = metrics.useTwoColumnSettings

    val librarySection: @Composable () -> Unit = {
        SettingsGroup {
            SettingsRow(
                Glyph.Copy, "查找重复文件", "找出内容完全相同的文件，删除多余的副本", onDuplicates,
                showDivider = true,
                trailing = { Mark(Glyph.ChevronRight, colors.onSurfaceVariant, 20.dp) },
            )
            SettingsRow(
                Glyph.Folder, "原件管理", "查看和移出已导入媒体的原件", onCleanup,
                trailing = {
                    state.storage?.pendingSources?.takeIf { it > 0 }?.let { CountBadge("$it 项") }
                    Spacer(Modifier.width(4.dp))
                    Mark(Glyph.ChevronRight, colors.onSurfaceVariant, 20.dp)
                },
            )
        }
    }

    val playbackSection: @Composable () -> Unit = {
        Column {
            SettingsGroup {
                SettingsRow(
                    Glyph.Sound, "后台播放", "离开应用或锁屏后，视频继续播放声音",
                    onClick = { onBackgroundVideoChange(!state.backgroundVideo) },
                    showDivider = true,
                    trailing = { PrismSwitch(checked = state.backgroundVideo, onCheckedChange = onBackgroundVideoChange) },
                )
                SettingsRow(
                    Glyph.Muted, "未连接耳机时视频静音", "没有耳机就不从扬声器外放，并在画面上提醒",
                    onClick = { onMuteWithoutHeadphonesChange(!state.muteWithoutHeadphones) },
                    showDivider = true,
                    trailing = { PrismSwitch(checked = state.muteWithoutHeadphones, onCheckedChange = onMuteWithoutHeadphonesChange) },
                )
                if (pipSupported) {
                    SettingsRow(
                        Glyph.Pip, "自动小窗", "播放视频时回到桌面，画面缩成悬浮小窗",
                        onClick = { onAutoPipChange(!state.autoPip) },
                        showDivider = true,
                        trailing = { PrismSwitch(checked = state.autoPip, onCheckedChange = onAutoPipChange) },
                    )
                }
                SettingsRow(
                    Glyph.Battery, "不限制后台运行",
                    if (state.unrestricted) "已允许，系统不会在后台停止播放" else "部分手机会在后台停止播放，点按去允许",
                    onUnrestricted,
                    trailing = {
                        if (state.unrestricted) Mark(Glyph.Check, colors.primary, 20.dp) else Mark(Glyph.ChevronRight, colors.onSurfaceVariant, 20.dp)
                    },
                )
            }
            Text(
                "播放视频时也可以点按播放栏里的小窗按钮。部分系统还需要在应用设置里允许「后台运行」或「自启动」。",
                Modifier.padding(start = 8.dp, top = 8.dp),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    val privacySection: @Composable () -> Unit = {
        Column {
            SettingsGroup {
                SettingsRow(Glyph.Lock, "立即锁定", "锁定后只显示空白首页，仍可打开本机文件播放", onLockNow, showDivider = true)
                SettingsRow(
                    Glyph.Shield, "离开应用时自动锁定", "切到其他应用或锁屏后锁定，后台音乐继续播放",
                    onClick = { onAutoLockChange(!state.autoLock) },
                    showDivider = true,
                    trailing = { PrismSwitch(checked = state.autoLock, onCheckedChange = onAutoLockChange) },
                )
                if (state.biometricAvailable) {
                    SettingsRow(
                        Glyph.Fingerprint, "生物识别解锁", "唤出密码盘后可用指纹或面容解锁，不暴露空白首页",
                        onClick = { onBiometricUnlockChange(!state.biometricUnlock) },
                        showDivider = true,
                        trailing = { PrismSwitch(checked = state.biometricUnlock, onCheckedChange = onBiometricUnlockChange) },
                    )
                }
                SettingsRow(
                    Glyph.Edit, "修改解锁密码",
                    if (state.defaultPin) "正在使用默认密码 ${PrivacyLock.DEFAULT_PIN}" else "${state.pinLength} 位数字密码",
                    onChangePin,
                )
            }
            Text(
                "解锁方法：在空白首页长按「媒体库」标题约 1 秒，再输入密码。锁定会停止媒体库里的播放，本机文件不受影响。",
                Modifier.padding(start = 8.dp, top = 8.dp),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    val backupSection: @Composable () -> Unit = {
        Column {
            BusyBanner(busy)
            SettingsGroup {
                SettingsRow(
                    Glyph.Shield, "备份媒体库", lastBackupLabel(state.lastBackupAt), onCreateBackup,
                    enabled = busy == null && (state.storage?.mediaBytes ?: 0) > 0,
                    showDivider = true,
                )
                SettingsRow(
                    Glyph.Restore, "恢复备份", "把备份里的媒体追加到当前库", onRestoreBackup,
                    enabled = busy == null,
                )
            }
            Text(
                "备份包含全部媒体及收藏、标签、封面、链接、时间标记和设置，用密码保护，可在另一部手机上恢复。",
                Modifier.padding(start = 8.dp, top = 8.dp),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    val aboutSection: @Composable () -> Unit = {
        SettingsGroup {
            UpdateRow(state.update, onCheckUpdates, onOpenLink, showDivider = true)
            SettingsRow(
                Glyph.External, "GitHub", "查看源代码和全部发行版",
                { onOpenLink("${ReleaseUpdates.PROJECT}/releases") },
            )
        }
    }

    SettingsScaffold(
        title = "设置",
        subtitle = null,
        onBack = onBack,
        list = rememberLazyListState(),
        maxContentWidth = if (twoColumns) 1160.dp else 720.dp,
    ) {
        if (twoColumns) {
            item(key = "tablet-bento") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(Modifier.weight(0.96f)) {
                        StorageCard(state.storage, state.loading, state.failed, onRefresh)
                        SectionTitle("外观与主题")
                        AppearanceCard(
                            theme = theme,
                            onModeChange = onThemeModeChange,
                            onPaletteChange = onPaletteChange,
                            onPureBlackChange = onPureBlackChange,
                            onTintedSurfacesChange = onTintedSurfacesChange,
                        )
                        SectionTitle("隐私锁")
                        privacySection()
                    }
                    Column(Modifier.weight(1.04f)) {
                        SectionTitle("媒体库", Modifier.padding(top = 0.dp))
                        librarySection()
                        SectionTitle("播放")
                        playbackSection()
                        SectionTitle("备份与恢复")
                        backupSection()
                        SectionTitle("关于")
                        aboutSection()
                    }
                }
            }
        } else {
            item(key = "storage") { StorageCard(state.storage, state.loading, state.failed, onRefresh) }
            item(key = "appearance-title") { SectionTitle("外观与主题") }
            item(key = "appearance") {
                AppearanceCard(
                    theme = theme,
                    onModeChange = onThemeModeChange,
                    onPaletteChange = onPaletteChange,
                    onPureBlackChange = onPureBlackChange,
                    onTintedSurfacesChange = onTintedSurfacesChange,
                )
            }
            item(key = "library-title") { SectionTitle("媒体库") }
            item(key = "library") { librarySection() }
            item(key = "playback-title") { SectionTitle("播放") }
            item(key = "playback") { playbackSection() }
            item(key = "privacy-title") { SectionTitle("隐私锁") }
            item(key = "privacy") { privacySection() }
            item(key = "backup-title") { SectionTitle("备份与恢复") }
            item(key = "backup") { backupSection() }
            item(key = "about-title") { SectionTitle("关于") }
            item(key = "about") { aboutSection() }
        }
    }
}

@Composable
private fun AppearanceCard(
    theme: ThemePreferences,
    onModeChange: (ThemeMode) -> Unit,
    onPaletteChange: (AccentPalette) -> Unit,
    onPureBlackChange: (Boolean) -> Unit,
    onTintedSurfacesChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val palettes = remember { AccentPalette.entries.filter { it.available } }
    SettingsGroup {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphBadge(Glyph.Palette, colors.primary)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("深浅外观与主题色", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${theme.mode.label} · ${theme.palette.label}",
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            SegmentedTabs(
                labels = ThemeMode.entries.map { it.label },
                selected = theme.mode.ordinal,
                onSelect = { onModeChange(ThemeMode.entries[it]) },
            )
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                palettes.forEach { palette ->
                    val active = theme.palette == palette
                    Column(
                        Modifier
                            .clip(SquircleShape(14.dp))
                            .elasticPress(maxScale = 1.08f, pull = 2.dp)
                            .clickable(role = Role.RadioButton) {
                                if (!active) {
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onPaletteChange(palette)
                                }
                            }
                            .semantics {
                                selected = active
                                contentDescription = palette.label
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (palette == AccentPalette.Dynamic) colors.primary else palette.swatch)
                                .border(
                                    width = if (active) 2.5.dp else 1.dp,
                                    color = if (active) colors.onSurface else colors.hairlineDivider,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = active,
                                enter = scaleIn(spring(dampingRatio = 0.45f, stiffness = 680f), initialScale = 0.2f) + fadeIn(),
                                exit = scaleOut(tween(110), targetScale = 0.2f) + fadeOut(),
                            ) {
                                Mark(Glyph.Check, Color.White, 18.dp)
                            }
                            if (!active && palette == AccentPalette.Dynamic) {
                                Mark(Glyph.Sparkle, Color.White.copy(alpha = 0.9f), 16.dp)
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            palette.label,
                            color = if (active) colors.primary else colors.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        SettingsGroupDivider(insetStart = 16.dp)
        SettingsRow(
            Glyph.Moon,
            "纯黑深色背景",
            "深色模式下使用 OLED 纯黑底色，层次对比更鲜明",
            onClick = { onPureBlackChange(!theme.pureBlack) },
            showDivider = true,
            trailing = { PrismSwitch(checked = theme.pureBlack, onCheckedChange = onPureBlackChange) },
        )
        SettingsRow(
            Glyph.Sparkle,
            "主题色微染表面",
            "将页面与卡片底色融入轻微的主题色调",
            onClick = { onTintedSurfacesChange(!theme.tintedSurfaces) },
            enabled = theme.palette != AccentPalette.Monochrome,
            trailing = {
                PrismSwitch(
                    checked = theme.tintedSurfaces,
                    onCheckedChange = onTintedSurfacesChange,
                    enabled = theme.palette != AccentPalette.Monochrome,
                )
            },
        )
    }
}

internal fun lastBackupLabel(at: Long): String {
    if (at == 0L) return "还没有备份记录"
    val formatted = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at))
    return "上次备份 $formatted"
}

/** Shared frame for the settings pages: collapsing title, edge-to-edge list, centred on wide screens. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SettingsScaffold(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    list: LazyListState,
    maxContentWidth: androidx.compose.ui.unit.Dp = 820.dp,
    content: LazyListScope.() -> Unit,
) {
    val metrics = LocalWindowMetrics.current
    val hPad = metrics.pagePadding.coerceAtLeast(16.dp)
    val header = rememberTopAppBarState()
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(header)
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 } }
    val bottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(
                WindowInsets.navigationBarsIgnoringVisibility.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
            )
            .nestedScroll(behavior.nestedScrollConnection),
    ) {
        CollapsingHeader(
            state = header,
            title = title,
            subtitle = subtitle,
            elevated = scrolled,
            hasNavigation = true,
            pinned = {
                Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconAction(Glyph.Back, "返回", onBack)
                }
            },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                modifier = Modifier.fillMaxHeight().widthIn(max = maxContentWidth).fillMaxWidth().align(Alignment.TopCenter),
                state = list,
                contentPadding = PaddingValues(start = hPad, end = hPad, top = 6.dp, bottom = bottom + 32.dp),
                content = content,
            )
            FloatingListScrollbar(state = list, bottomPadding = bottom + 16.dp)
        }
    }
}

@Composable
private fun StorageCard(storage: LibraryStorage?, loading: Boolean, failed: Boolean, onRefresh: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    Surface(color = colors.groupContainer, shape = SquircleShape(PrismCorner.Xxl), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphBadge(Glyph.Storage, colors.primary, size = 36.dp, iconSize = 20.dp)
                Spacer(Modifier.width(12.dp))
                Text("存储占用", style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
            }
            if (storage == null) {
                Box(Modifier.fillMaxWidth().height(132.dp), contentAlignment = Alignment.Center) {
                    when {
                        failed -> PrismTonalButton(onClick = onRefresh) { Text("重试") }
                        loading -> LoadingIndicator(Modifier.size(44.dp))
                    }
                }
                return@Column
            }
            Text(size(storage.totalBytes), Modifier.padding(top = 14.dp), style = MaterialTheme.typography.displaySmall)
            val parts = listOf(
                Triple("媒体文件", storage.mediaBytes, colors.primary),
                Triple("缩略图", storage.thumbnailBytes, colors.tertiary),
                Triple("索引与密钥", storage.indexBytes, Color(0xFF2E9C94)),
            )
            val grow = remember { Animatable(0f) }
            LaunchedEffect(Unit) { grow.animateTo(1f, tween(900, easing = Motion.EmphasizedDecelerate)) }
            val track = colors.surfaceContainerHighest
            Canvas(Modifier.fillMaxWidth().padding(vertical = 16.dp).height(12.dp)) {
                val radius = CornerRadius(size.height / 2f)
                drawRoundRect(track, cornerRadius = radius)
                val total = storage.totalBytes.toFloat().coerceAtLeast(1f)
                val gap = 3.dp.toPx()
                var x = 0f
                parts.forEach { (_, bytes, color) ->
                    val width = size.width * bytes / total * grow.value
                    if (width >= 1f) {
                        drawRoundRect(color, Offset(x, 0f), Size((width - gap).coerceAtLeast(size.height.coerceAtMost(width)), size.height), radius)
                        x += width
                    }
                }
            }
            parts.forEach { (label, bytes, color) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                    Text(label, Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium)
                    Text(size(bytes), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = colors.outlineVariant)
            Text("设备剩余 ${size(storage.freeBytes)}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun UpdateRow(update: UpdateResult, onCheck: () -> Unit, onOpenLink: (String) -> Unit, showDivider: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val available = update as? UpdateResult.Available
    SettingsRow(
        glyph = if (available != null) Glyph.Sparkle else Glyph.Refresh,
        title = "版本与更新",
        subtitle = null,
        onClick = null,
        tint = if (available != null) colors.tertiary else colors.primary,
        showDivider = showDivider,
        subtitleContent = {
            Column {
                Text("当前版本 ${BuildConfig.VERSION_NAME}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                AnimatedContent(
                    targetState = update,
                    transitionSpec = { fadeIn(tween(220, 80)) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false) },
                    label = "updateStatus",
                ) { result ->
                    val status = when (result) {
                        UpdateResult.Idle -> null
                        UpdateResult.Checking -> "正在查询 GitHub 发行版"
                        is UpdateResult.Current -> "暂无可用更新 · 最新发行版 ${result.latest}"
                        is UpdateResult.Available -> "发现新版本 ${result.version}"
                        UpdateResult.Failed -> "无法读取发行版，稍后重试或打开 GitHub"
                    }
                    if (status != null) {
                        Text(
                            status,
                            color = if (result is UpdateResult.Available) colors.tertiary else colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        },
        trailing = {
            val stage = when (update) {
                UpdateResult.Checking -> 1
                is UpdateResult.Available -> 2
                else -> 0
            }
            AnimatedContent(
                targetState = stage,
                transitionSpec = {
                    (scaleIn(spring(dampingRatio = 0.6f, stiffness = 500f), initialScale = 0.7f) + fadeIn()) togetherWith
                        (scaleOut(tween(120), targetScale = 0.7f) + fadeOut(tween(120))) using SizeTransform(clip = false)
                },
                contentAlignment = Alignment.CenterEnd,
                label = "updateAction",
            ) { current ->
                when (current) {
                    1 -> LoadingIndicator(Modifier.size(40.dp))
                    2 -> PrismButton(onClick = { available?.let { onOpenLink(it.download) } }) { Text("下载更新") }
                    else -> PrismTonalButton(onClick = onCheck) { Text("检查更新") }
                }
            }
        },
    )
}

@Composable
private fun BusyBanner(busy: String?) {
    val colors = MaterialTheme.colorScheme
    val last = remember { arrayOf(busy.orEmpty()) }
    if (busy != null) last[0] = busy
    AnimatedVisibility(
        visible = busy != null,
        enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 500f)) + fadeIn(),
        exit = shrinkVertically(tween(220)) + fadeOut(tween(160)),
    ) {
        Surface(
            color = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
            shape = SquircleShape(20.dp),
            modifier = Modifier.padding(bottom = 10.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp, color = colors.onSecondaryContainer)
                Spacer(Modifier.width(12.dp))
                Text(last[0], style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun CountBadge(text: String) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.clip(CircleShape).background(colors.primary).padding(horizontal = 9.dp, vertical = 3.dp)) {
        Text(text, color = colors.onPrimary, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun SourceCleanupScreen(
    state: SettingsState,
    busy: String?,
    thumbnail: suspend (MediaEntry) -> Bitmap?,
    cachedThumbnail: (MediaEntry) -> Bitmap?,
    onBack: () -> Unit,
    onMoveSource: (SourceEntry) -> Unit,
    onMore: () -> Unit,
    onRefresh: () -> Unit,
) {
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
    SettingsScaffold(
        title = "原件管理",
        subtitle = if (pending > 0) "$pending 项待处理" else null,
        onBack = onBack,
        list = list,
    ) {
        item(key = "intro") {
            Surface(
                color = colors.secondaryContainer.copy(alpha = 0.55f),
                shape = SquircleShape(22.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    AnimatedContent(busy != null, label = "sourceIntroIcon") { working ->
                        if (working) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp, color = colors.onSecondaryContainer)
                        } else {
                            Mark(Glyph.Info, colors.onSecondaryContainer, 20.dp)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        busy ?: "已授权的原件可直接移出。旧记录可在本机查找内容一致的文件。",
                        color = colors.onSecondaryContainer,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        if (state.sources.isEmpty()) item(key = "empty") { EmptySources(state, onRefresh) }
        itemsIndexed(state.sources, key = { _, source -> source.media.id }) { index, source ->
            SourceRow(
                source = source,
                enabled = busy == null,
                shape = groupShape(index, state.sources.size),
                thumbnail = thumbnail,
                cachedThumbnail = cachedThumbnail,
                onMove = onMoveSource,
                modifier = Modifier.animateItem(),
            )
        }
    }
}

private fun groupShape(index: Int, count: Int): Shape {
    val outer = PrismCorner.ListGroup
    val inner = 6.dp
    return SquircleShape(
        topStart = if (index == 0) outer else inner,
        topEnd = if (index == 0) outer else inner,
        bottomEnd = if (index == count - 1) outer else inner,
        bottomStart = if (index == count - 1) outer else inner,
    )
}

@Composable
private fun EmptySources(state: SettingsState, onRefresh: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.groupContainer, shape = SquircleShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(horizontal = 24.dp, vertical = 36.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                state.failed -> {
                    Text("无法载入原件列表", style = MaterialTheme.typography.titleMedium)
                    PrismTonalButton(onClick = onRefresh) { Text("重新载入") }
                }
                state.loading -> LoadingIndicator(Modifier.size(48.dp))
                else -> {
                    GlyphBadge(Glyph.Check, colors.primary, size = 64.dp, iconSize = 32.dp)
                    Text("没有待清理的源文件", style = MaterialTheme.typography.titleMedium)
                    Text("库内媒体的原件都已处理。", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun SourceRow(
    source: SourceEntry,
    enabled: Boolean,
    shape: Shape,
    thumbnail: suspend (MediaEntry) -> Bitmap?,
    cachedThumbnail: (MediaEntry) -> Bitmap?,
    onMove: (SourceEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val media = source.media
    val image by produceState(remember(media.id) { cachedThumbnail(media) }, media.id) {
        if (value == null) value = thumbnail(media)
    }
    Surface(color = colors.groupContainer, shape = shape, modifier = modifier.fillMaxWidth().padding(bottom = 2.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(52.dp).clip(SquircleShape(14.dp)).background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                val bitmap = image
                if (bitmap != null) {
                    Image(remember(bitmap) { bitmap.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Mark(
                        when {
                            media.video -> Glyph.Video
                            media.audio -> Glyph.Music
                            else -> Glyph.Image
                        },
                        colors.onSurfaceVariant, 22.dp,
                    )
                }
                if (media.video && bitmap != null) {
                    Box(
                        Modifier.align(Alignment.BottomEnd).padding(4.dp).size(16.dp)
                            .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Mark(Glyph.Play, Color.White, 9.dp) }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(media.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val detail = Formatter.formatShortFileSize(context, media.bytes)
                val status = if (source.writable) "已授权" else "待查找原件"
                Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(if (source.writable) colors.primary else colors.tertiary))
                    Spacer(Modifier.width(6.dp))
                    Text("$detail · $status", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.width(8.dp))
            if (source.writable) {
                PrismTonalButton(
                    onClick = { onMove(source) },
                    enabled = enabled,
                    destructive = true,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                ) { Text("移出原件") }
            } else {
                PrismOutlinedButton(
                    onClick = { onMove(source) },
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                ) { Text("查找原件") }
            }
        }
    }
}

/** The copy a duplicate group keeps by default: the one the user did the most with, else the earliest import. */
private fun preferredKeep(group: List<MediaEntry>): MediaEntry = group.maxWith(
    compareBy<MediaEntry>(
        { (if (it.marked) 1 else 0) + it.tags.size + (if (it.link != null) 1 else 0) + it.covers.size },
        { -it.imported },
    ),
)

/**
 * Finds files whose content is identical and removes the extra copies. Each group keeps one copy (tap another to
 * keep that one instead); what the user added to the removed copies is carried over to the one that stays.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DuplicatesScreen(
    scan: DuplicateScan,
    busy: String?,
    thumbnail: suspend (MediaEntry) -> Bitmap?,
    cachedThumbnail: (MediaEntry) -> Bitmap?,
    onBack: () -> Unit,
    onScan: () -> Unit,
    onCancel: () -> Unit,
    onRemove: (List<Pair<MediaEntry, List<MediaEntry>>>) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val groups = (scan as? DuplicateScan.Found)?.groups.orEmpty()
    var keeps by remember(groups) { mutableStateOf(groups.associate { it.first().id to preferredKeep(it).id }) }
    var confirm by remember { mutableStateOf(false) }
    // Always a fresh search when the page opens: the library may have changed since the last one.
    LaunchedEffect(Unit) { onScan() }
    val plan = remember(groups, keeps) {
        groups.map { group ->
            val keep = group.firstOrNull { it.id == keeps[group.first().id] } ?: group.first()
            keep to group.filterNot { it.id == keep.id }
        }
    }
    val removeCount = plan.sumOf { it.second.size }
    val freed = plan.sumOf { group -> group.second.sumOf { it.bytes } }
    Box(Modifier.fillMaxSize()) {
        SettingsScaffold(
            title = "重复文件",
            subtitle = when {
                scan is DuplicateScan.Found && groups.isNotEmpty() ->
                    "${groups.size} 组 · 可释放 ${Formatter.formatShortFileSize(context, freed)}"
                else -> null
            },
            onBack = onBack,
            list = rememberLazyListState(),
        ) {
            when (scan) {
                DuplicateScan.Idle -> item(key = "idle") {
                    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        GlyphBadge(Glyph.Copy, colors.primary, size = 72.dp, iconSize = 34.dp)
                        Spacer(Modifier.height(20.dp))
                        Text("查找内容完全相同的文件", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(16.dp))
                        PrismTonalButton(onClick = onScan) { Text("开始查找") }
                    }
                }
                is DuplicateScan.Scanning -> item(key = "scanning") {
                    val progress = scan
                    Column(
                        Modifier.fillMaxWidth().padding(top = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LoadingIndicator(Modifier.size(64.dp))
                        Spacer(Modifier.height(20.dp))
                        Text("正在比对文件内容", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (progress.total > 0) "已核对 ${progress.done} / ${progress.total} 个大小相同的文件" else "先按大小找出可能重复的文件",
                            Modifier.padding(top = 6.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(20.dp))
                        PrismOutlinedButton(onClick = onCancel) { Text("停止") }
                    }
                }
                DuplicateScan.Failed -> item(key = "failed") {
                    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        GlyphBadge(Glyph.Copy, colors.error, size = 72.dp, iconSize = 34.dp)
                        Spacer(Modifier.height(20.dp))
                        Text("暂时无法完成查找", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(16.dp))
                        PrismTonalButton(onClick = onScan) { Text("重试") }
                    }
                }
                is DuplicateScan.Found -> if (groups.isEmpty()) {
                    item(key = "none") {
                        Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            GlyphBadge(Glyph.Check, colors.primary, size = 72.dp, iconSize = 34.dp)
                            Spacer(Modifier.height(20.dp))
                            Text("没有重复的文件", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "媒体库里每个文件的内容都不相同。", Modifier.padding(top = 6.dp),
                                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(16.dp))
                            PrismOutlinedButton(onClick = onScan) { Text("重新查找") }
                        }
                    }
                } else {
                    item(key = "hint") {
                        Text(
                            "内容完全相同的文件放在一组。点按要保留的那份，其余的会删除；它们的收藏、标签、链接和封面会合并到保留的文件上。",
                            Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 12.dp),
                            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    groups.forEach { group ->
                        val groupKey = group.first().id
                        item(key = "group-$groupKey") {
                            Column(Modifier.padding(bottom = 16.dp)) {
                                Text(
                                    "${group.size} 份相同的文件 · 每份 ${Formatter.formatShortFileSize(context, group.first().bytes)}",
                                    Modifier.padding(start = 8.dp, bottom = 8.dp),
                                    style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant,
                                )
                                SettingsGroup {
                                    group.forEach { entry ->
                                        DuplicateRow(
                                            entry = entry,
                                            keep = keeps[groupKey] == entry.id,
                                            enabled = busy == null,
                                            thumbnail = thumbnail,
                                            cachedThumbnail = cachedThumbnail,
                                            onKeep = { keeps = keeps + (groupKey to entry.id) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item(key = "space") { Spacer(Modifier.height(96.dp)) }
                }
            }
        }
        AnimatedVisibility(
            visible = removeCount > 0,
            modifier = Modifier.align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility.only(WindowInsetsSides.Bottom))
                .padding(16.dp),
            enter = fadeIn() + scaleIn(spring(dampingRatio = 0.7f, stiffness = 500f), initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
        ) {
            PrismButton(
                onClick = { confirm = true },
                enabled = busy == null,
                destructive = true,
                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().height(52.dp),
            ) {
                Mark(Glyph.Trash, Color.White, 18.dp)
                Spacer(Modifier.width(8.dp))
                Text("删除 $removeCount 个重复项 · 释放 ${Formatter.formatShortFileSize(context, freed)}")
            }
        }
    }
    if (confirm) {
        ConfirmDialog(
            glyph = Glyph.Trash,
            title = "删除 $removeCount 个重复项？",
            text = "每组保留一份。被删除副本的收藏、标签、链接、时间标记和封面会合并到保留的文件上。库内的加密副本删除后无法恢复。",
            confirm = "删除",
            destructive = true,
            confirmEnabled = busy == null,
            onConfirm = {
                confirm = false
                onRemove(plan)
            },
            onDismiss = { confirm = false },
        )
    }
}

@Composable
private fun DuplicateRow(
    entry: MediaEntry,
    keep: Boolean,
    enabled: Boolean,
    thumbnail: suspend (MediaEntry) -> Bitmap?,
    cachedThumbnail: (MediaEntry) -> Bitmap?,
    onKeep: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val image by produceState(remember(entry.id) { cachedThumbnail(entry) }, entry.id) {
        if (value == null) value = thumbnail(entry)
    }
    val rowBg by androidx.compose.animation.animateColorAsState(
        if (keep) colors.secondaryContainer else colors.groupContainer,
        tween(180),
        label = "dupRowBg",
    )
    Surface(
        onClick = onKeep,
        enabled = enabled && !keep,
        color = rowBg,
        modifier = Modifier.fillMaxWidth().elasticPress(enabled = enabled && !keep, maxScale = 1.015f, pull = 2.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(52.dp).clip(SquircleShape(14.dp)).background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                val bitmap = image
                if (bitmap != null) {
                    Image(remember(bitmap) { bitmap.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Mark(
                        when {
                            entry.video -> Glyph.Video
                            entry.audio -> Glyph.Music
                            else -> Glyph.Image
                        },
                        colors.onSurfaceVariant, 22.dp,
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val extras = buildList {
                    if (entry.imported > 0) add(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(entry.imported)) + " 导入")
                    if (entry.marked) add("已收藏")
                    if (entry.tags.isNotEmpty()) add("${entry.tags.size} 个标签")
                    if (entry.link != null) add("有链接")
                    if (entry.covers.isNotEmpty()) add("${entry.covers.size} 张封面")
                }
                Text(
                    extras.joinToString(" · "), Modifier.padding(top = 3.dp),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            AnimatedContent(
                targetState = keep,
                transitionSpec = {
                    (fadeIn(tween(160)) + scaleIn(spring(dampingRatio = 0.6f, stiffness = 600f), initialScale = 0.7f)) togetherWith
                        (fadeOut(tween(100)) + scaleOut(targetScale = 0.7f))
                },
                label = "duplicateKeep",
            ) { kept ->
                Text(
                    if (kept) "保留" else "删除",
                    Modifier.background(if (kept) colors.primary else colors.errorContainer, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    color = if (kept) colors.onPrimary else colors.onErrorContainer,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
