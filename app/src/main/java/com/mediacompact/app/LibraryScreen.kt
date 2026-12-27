package com.mediacompact.app

import android.app.Activity
import android.graphics.Bitmap
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

internal enum class Destination(val depth: Int) {
    Gallery(0), Settings(1), Sources(2), Duplicates(2);

    val parent: Destination?
        get() = when (this) {
            Gallery -> null
            Settings -> Gallery
            Sources, Duplicates -> Settings
        }
}

/** A tile held long enough to open its peek, and where it sat on screen. */
private data class PeekTarget(val entry: MediaEntry, val section: String?, val origin: Rect?)

/** Lets gallery tiles and the viewer share element transitions without threading the scope through every call. */
@OptIn(ExperimentalSharedTransitionApi::class)
internal val LocalSharedTransition = compositionLocalOf<SharedTransitionScope?> { null }

private val SelectionSaver = Saver<Set<String>, ArrayList<String>>(save = { ArrayList(it) }, restore = { it.toSet() })

/**
 * Root: the private library, or — while locked — the empty decoy home. Locking shrinks the library into a circle
 * at the lock button; unlocking grows it back out of the PIN dots.
 */
@Composable
internal fun MediaCompactApp(model: LibraryViewModel) {
    val locked = model.locked.collectAsState()
    val settings by model.settings.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val reveal = remember { Animatable(if (locked.value) 0f else 1f) }
    var origin by remember { mutableStateOf(Offset.Unspecified) }
    LaunchedEffect(locked.value) {
        when {
            // Locked while in the background: never let the library flash on the way back.
            locked.value && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) -> reveal.snapTo(0f)
            locked.value -> reveal.animateTo(0f, tween(560, easing = Motion.EmphasizedAccelerate))
            else -> reveal.animateTo(1f, tween(820, easing = Motion.EmphasizedDecelerate))
        }
    }
    val showDecoy by remember { derivedStateOf { locked.value || reveal.value < 1f } }
    val showLibrary by remember { derivedStateOf { !locked.value || reveal.value > 0f } }
    // Before Android 13 the recents card is a snapshot of the last frame. With auto lock on, that frame could be
    // the library even though the app relocks in the background, so keep the window secure while it is shown.
    val activity = LocalActivity.current
    DisposableEffect(activity, showLibrary, settings.autoLock) {
        val window = activity?.window
        val secure = Build.VERSION.SDK_INT < 33 && settings.autoLock && showLibrary
        if (secure) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (secure) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    Box(Modifier.fillMaxSize()) {
        if (showDecoy) {
            DecoyHome(
                model = model,
                pinLength = settings.pinLength,
                waitSeconds = model::lockWait,
                onUnlock = model::unlock,
                onOrigin = { origin = it },
            )
        }
        if (showLibrary) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    if (reveal.value < 1f) {
                        clip = true
                        shape = CircularRevealShape(reveal.value, origin)
                    }
                },
            ) {
                LibraryApp(model, onLock = { point ->
                    origin = point
                    model.lockNow()
                })
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun LibraryApp(model: LibraryViewModel, onLock: (Offset) -> Unit) {
    val state by model.state.collectAsState()
    val local by model.local.collectAsState()
    val settings by model.settings.collectAsState()
    val theme by model.theme.collectAsState()
    val incoming by model.incoming.collectAsState()
    val music by model.music.state.collectAsState()
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val pip = LocalPip.current
    var destination by rememberSaveable { mutableStateOf(Destination.Gallery) }
    var pendingDelete by remember { mutableStateOf<List<MediaEntry>?>(null) }
    var tagsFor by rememberSaveable { mutableStateOf<String?>(null) }
    var renameFor by remember { mutableStateOf<String?>(null) }
    var batchRenameEntries by remember { mutableStateOf<List<MediaEntry>?>(null) }
    var pendingBatchExport by remember { mutableStateOf<List<MediaEntry>?>(null) }
    var createBackup by remember { mutableStateOf(false) }
    var restoreUri by rememberSaveable { mutableStateOf<String?>(null) }
    var selection by rememberSaveable(stateSaver = SelectionSaver) { mutableStateOf(emptySet<String>()) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var columns by rememberSaveable { mutableIntStateOf(0) }
    var changePin by remember { mutableStateOf(false) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var peek by remember { mutableStateOf<PeekTarget?>(null) }
    var linkFor by remember { mutableStateOf<String?>(null) }
    val duplicates by model.duplicates.collectAsState()
    val grid = rememberLazyGridState()
    val galleryHeader = rememberTopAppBarState()
    val snackbar = remember { SnackbarHostState() }
    val track = music.current
    LaunchedEffect(track == null) { if (track == null) playerOpen = false }
    val trackArt by produceState<Bitmap?>(null, track?.id) { value = track?.let { model.thumbnail(it) } }
    val palette by produceState(ArtPalette.Neutral, track?.id, trackArt) {
        val art = trackArt
        value = withContext(Dispatchers.Default) { art?.let(::extractPalette) ?: coverPalette(track?.id.orEmpty()) }
    }

    // Every result below balances a model.beginExternal() made right before its launch, so that the trip to the
    // system picker does not count as leaving the app for the auto lock.
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        model.endExternal()
        if (result.resultCode == Activity.RESULT_OK) model.add(SourceDocuments.selection(result.data), result.data?.flags ?: 0)
    }
    val readPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        model.finishLookupPermission()
    }
    val writePermission = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        model.finishWritePermission(it.resultCode == Activity.RESULT_OK)
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        model.endExternal()
        val uri = result.data?.data
        val entry = model.state.value.opened
        if (result.resultCode == Activity.RESULT_OK && entry != null && uri != null) model.export(entry, uri)
    }
    val folderExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        model.endExternal()
        val batch = pendingBatchExport
        pendingBatchExport = null
        if (treeUri != null && !batch.isNullOrEmpty()) model.exportBatch(batch, treeUri)
    }
    val shareLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        model.endExternal()
    }
    val backupDestination = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        model.endExternal()
        model.backupDestinationSelected(uri)
    }
    val backupSource = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        model.endExternal()
        restoreUri = uri?.toString()
    }
    val batterySettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        model.endExternal()
        model.refreshUnrestricted()
    }

    LaunchedEffect(destination) {
        if (destination != Destination.Gallery) {
            model.refreshSettings(includeSources = destination == Destination.Sources)
            model.refreshUnrestricted()
        }
    }

    var messageOnTop by remember { mutableStateOf(false) }
    LaunchedEffect(state.message, state.batchMoveIds) {
        state.message?.let {
            messageOnTop = model.state.value.opened != null
            val batch = state.batchMoveIds
            val result = snackbar.showSnackbar(
                it, actionLabel = if (batch.isEmpty()) null else "移出这批",
                duration = if (batch.isEmpty()) SnackbarDuration.Short else SnackbarDuration.Long,
            )
            model.clearMessage(it, batch)
            if (result == SnackbarResult.ActionPerformed) model.prepareBatchMove(batch)
        }
    }

    // A new filter or search starts from the top with the header expanded; selections do not carry over.
    val filterKey = listOf(
        state.filter, state.query, state.selectedTag?.key, state.sort,
        state.reverseSort, state.inProgressOnly, state.withLinkOnly, state.untaggedOnly, state.grouped,
    )
    val appliedFilter = remember { arrayOf<Any?>(filterKey) }
    LaunchedEffect(filterKey) {
        if (appliedFilter[0] == filterKey) return@LaunchedEffect
        appliedFilter[0] = filterKey
        selection = emptySet()
        galleryHeader.heightOffset = 0f
        grid.scrollToItem(0)
    }

    // Settings and source cleanup slide over the gallery, which stays composed underneath: going back only has to
    // move the page away, never rebuild the grid. The back gesture shrinks the page into a card that follows it.
    val settingsLayer = rememberPageLayer(destination.depth >= Destination.Settings.depth)
    val sourcesLayer = rememberPageLayer(destination == Destination.Sources)
    val duplicatesLayer = rememberPageLayer(destination == Destination.Duplicates)
    val backScope = rememberCoroutineScope()
    PredictiveBackHandler(enabled = destination != Destination.Gallery && state.opened == null && local.opened == null && !playerOpen) { events ->
        val layer = when (destination) {
            Destination.Sources -> sourcesLayer
            Destination.Duplicates -> duplicatesLayer
            else -> settingsLayer
        }
        try {
            events.collect { layer.drag(it) }
            destination.parent?.let { destination = it }
        } catch (error: CancellationException) {
            backScope.launch { layer.cancelDrag() }
            throw error
        }
    }

    fun openLink(link: String) {
        val uri = Uri.parse(link)
        val opened = listOf(
            Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE),
            Intent(Intent.ACTION_VIEW, uri),
        ).any { intent -> runCatching { context.startActivity(intent) }.isSuccess }
        if (!opened) model.notify("没有可以打开这个链接的应用")
    }

    fun shareEntries(entries: List<MediaEntry>) {
        val chooser = VaultShareProvider.shareIntent(context, entries) ?: return
        model.beginExternal()
        val launched = runCatching { shareLauncher.launch(chooser) }.isSuccess
        if (!launched) {
            model.endExternal()
            model.notify("无法打开系统分享面板")
        }
    }

    fun randomPick() {
        val pool = state.items
        if (pool.isEmpty()) return
        if (state.filter == MediaFilter.Audio || pool.all { it.audio }) {
            model.playQueue(pool, shuffle = true)
            playerOpen = true
        } else {
            val pick = pool.random()
            if (pick.audio) {
                model.playAudio(pick)
                playerOpen = true
            } else {
                model.open(pick, null)
            }
        }
    }

    // A viewer opened from one section of the grouped library pages through that section only. The section's
    // members are fixed when the viewer opens, so tagging or un-hearting the open item does not push it out of
    // its own section (and the viewer on to the next item); deleted items still drop out.
    val frozenSection = remember(state.viewerSession, state.openedSection, state.grouped) {
        val section = state.openedSection
        if (!state.grouped || section == null) {
            null
        } else {
            val all = gallerySections(state)
            all.indexOfFirst { it.key == section }.takeIf { it >= 0 }?.let { FrozenSection(all[it], it) }
        }
    }
    val viewerItems = remember(state.items, frozenSection) {
        if (frozenSection == null) {
            state.items
        } else {
            val byId = state.items.associateBy { it.id }
            frozenSection.section.items.mapNotNull { byId[it.id] }
        }
    }
    // Open or still closing: the grid keeps the viewer's section as it was until the page is back on its tile.
    val viewerVisibility = remember { MutableTransitionState(state.opened != null) }
    viewerVisibility.targetState = state.opened != null
    val viewerActive = viewerVisibility.currentState || viewerVisibility.targetState
    val tempViewerVisibility = remember { MutableTransitionState(local.opened != null) }
    tempViewerVisibility.targetState = state.opened == null && local.opened != null
    // The label sheet belongs to the item it was opened for; moving on in the viewer closes it for good.
    val previousOpenedId = remember { arrayOf<String?>(null) }
    LaunchedEffect(state.opened?.id) {
        val currentId = state.opened?.id
        if (previousOpenedId[0] != null && previousOpenedId[0] != currentId && tagsFor != null) tagsFor = null
        previousOpenedId[0] = currentId
    }

    SharedTransitionLayout(Modifier.fillMaxSize().background(colors.background)) {
        CompositionLocalProvider(LocalSharedTransition provides this) {
            Box(Modifier.fillMaxSize()) {
                val viewerOpen = state.opened != null || local.opened != null
                val onGallery = destination == Destination.Gallery && !viewerOpen
                val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                val miniVisible = track != null && !playerOpen && !viewerOpen && !typing && selection.isEmpty()

                val peekBlur by animateDpAsState(if (peek != null) 14.dp else 0.dp, tween(260), label = "peekBlur")
                Box(
                    Modifier.fillMaxSize().pageBeneath(settingsLayer).blur(peekBlur)
                        .then(if (destination != Destination.Gallery || peek != null) Modifier.clearAndSetSemantics { } else Modifier),
                ) {
                    Gallery(
                        state = state,
                        model = model,
                        grid = grid,
                        header = galleryHeader,
                        active = destination == Destination.Gallery,
                        selection = selection,
                        onSelectionChange = { selection = it },
                        searching = searching,
                        onSearchingChange = { searching = it },
                        columns = columns,
                        onColumnsChange = { columns = it },
                        onSettings = { destination = Destination.Settings },
                        onAdd = {
                            model.beginExternal()
                            documents.launch(SourceDocuments.picker(multiple = true))
                        },
                        onDelete = { pendingDelete = it },
                        onMoveSources = { ids -> model.prepareBatchMove(ids) },
                        onShare = ::shareEntries,
                        onBatchExport = { entries ->
                            val vaultOnly = entries.filterNot { it.local }
                            if (vaultOnly.isNotEmpty() && model.state.value.busy == null) {
                                pendingBatchExport = vaultOnly
                                model.beginExternal()
                                val launched = runCatching { folderExportPicker.launch(null) }.isSuccess
                                if (!launched) {
                                    pendingBatchExport = null
                                    model.endExternal()
                                    model.notify("无法打开文件夹选择器")
                                }
                            }
                        },
                        onBatchRename = { entries ->
                            val vaultOnly = entries.filterNot { it.local }
                            if (vaultOnly.isNotEmpty()) batchRenameEntries = vaultOnly
                        },
                        onPlaySelection = { entries ->
                            model.playQueue(entries)
                            playerOpen = true
                        },
                        onRandom = ::randomPick,
                        onLock = onLock,
                        onPlayAudio = { entry, section ->
                            model.playAudio(entry, section)
                            playerOpen = true
                        },
                        onPeek = { entry, section, origin -> peek = PeekTarget(entry, section, origin) },
                        frozen = frozenSection?.takeIf { viewerActive },
                        playingId = track?.id,
                        playing = music.playing,
                        miniPlayer = track != null,
                    )
                    // The mini player belongs to the gallery: pushed pages simply cover it.
                    val railGallery = LocalWindowMetrics.current.useNavigationRail
                    AnimatedVisibility(
                        visible = miniVisible,
                        modifier = Modifier
                            .align(if (railGallery) Alignment.BottomEnd else Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                            .padding(
                                start = 12.dp,
                                end = if (railGallery) 24.dp else 12.dp,
                                bottom = if (railGallery) 16.dp else 10.dp,
                            )
                            .then(if (railGallery) Modifier.widthIn(max = 400.dp) else Modifier),
                        enter = fadeIn(tween(220)) + scaleIn(spring(dampingRatio = 0.8f, stiffness = 420f), initialScale = 0.92f),
                        exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.92f),
                        label = "miniPlayer",
                    ) {
                        MiniPlayer(
                            visibility = this,
                            music = music,
                            art = trackArt,
                            palette = palette,
                            onExpand = { playerOpen = true },
                            onToggle = model.music::toggle,
                            onNext = model.music::next,
                            onPrevious = model.music::previous,
                        )
                    }
                }
                PageLayerHost(
                    layer = settingsLayer,
                    visible = destination.depth >= Destination.Settings.depth,
                    onBack = if (destination == Destination.Settings) ({ destination = Destination.Gallery }) else null,
                ) {
                    Box(
                        Modifier.fillMaxSize().pageBeneath(sourcesLayer).pageBeneath(duplicatesLayer)
                            .then(if (destination.depth > Destination.Settings.depth) Modifier.clearAndSetSemantics { } else Modifier),
                    ) {
                        SettingsScreen(
                            state = settings,
                            theme = theme,
                            busy = state.busy,
                            onBack = { destination = Destination.Gallery },
                            onThemeModeChange = model::setThemeMode,
                            onPaletteChange = model::setAccentPalette,
                            onPureBlackChange = model::setPureBlack,
                            onTintedSurfacesChange = model::setTintedSurfaces,
                            onCleanup = { destination = Destination.Sources },
                            onDuplicates = { destination = Destination.Duplicates },
                            onCreateBackup = { createBackup = true },
                            onRestoreBackup = {
                                model.beginExternal()
                                backupSource.launch(arrayOf("application/*"))
                            },
                            onCheckUpdates = model::checkUpdates,
                            onOpenLink = { url ->
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                    .onFailure { model.notify("无法打开浏览器") }
                            },
                            onRefresh = { model.refreshSettings() },
                            onLockNow = { onLock(Offset.Unspecified) },
                            onAutoLockChange = model::setAutoLock,
                            onBiometricUnlockChange = model::setBiometricUnlock,
                            onChangePin = { changePin = true },
                            pipSupported = pip?.supported == true,
                            onBackgroundVideoChange = model::setBackgroundVideo,
                            onAutoPipChange = model::setAutoPip,
                            onMuteWithoutHeadphonesChange = model::setMuteWithoutHeadphones,
                            onUnrestricted = {
                                val request = Intent(
                                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.fromParts("package", context.packageName, null),
                                )
                                val list = Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                model.beginExternal()
                                val opened = (if (settings.unrestricted) listOf(list) else listOf(request, list)).any { intent ->
                                    runCatching { batterySettings.launch(intent) }.isSuccess
                                }
                                if (!opened) {
                                    model.endExternal()
                                    model.notify("无法打开系统的电池设置")
                                }
                            },
                        )
                    }
                }
                PageLayerHost(
                    layer = sourcesLayer,
                    visible = destination == Destination.Sources,
                    onBack = { destination = Destination.Settings },
                ) {
                    SourceCleanupScreen(
                        state = settings,
                        busy = state.busy,
                        thumbnail = model::thumbnail,
                        cachedThumbnail = model::cachedThumbnail,
                        onBack = { destination = Destination.Settings },
                        onMoveSource = { source -> model.prepareSourceRemoval(source.media.id) },
                        onMore = model::moreSources,
                        onRefresh = { model.refreshSettings(includeSources = true) },
                    )
                }
                PageLayerHost(
                    layer = duplicatesLayer,
                    visible = destination == Destination.Duplicates,
                    onBack = { destination = Destination.Settings },
                ) {
                    DuplicatesScreen(
                        scan = duplicates,
                        busy = state.busy,
                        thumbnail = model::frame,
                        cachedThumbnail = model::cachedFrame,
                        onBack = { destination = Destination.Settings },
                        onScan = model::scanDuplicates,
                        onCancel = model::cancelDuplicateScan,
                        onRemove = model::removeDuplicates,
                    )
                }

                // Peek of a tile held still: above the pages, below the viewer and player it can open.
                peek?.let { target ->
                    val live = state.items.firstOrNull { it.id == target.entry.id }
                    val current = live ?: target.entry
                    key(target.entry.id) {
                        MediaPeek(
                            entry = current,
                            origin = target.origin,
                            model = model,
                            gone = live == null && !state.loading,
                            onDismiss = { if (peek == target) peek = null },
                            onOpen = { item ->
                                // The viewer pages through a section that really holds the item: the one it was
                                // peeked from if it is still there, else the first that has it.
                                val sections = if (state.grouped) gallerySections(state) else emptyList()
                                fun GallerySection.holds() = items.any { it.id == item.id }
                                val section = sections.firstOrNull { it.key == target.section && it.holds() }
                                    ?: sections.firstOrNull { it.key !in state.collapsed && it.holds() }
                                    ?: sections.firstOrNull { it.holds() }
                                if (item.audio) {
                                    model.playAudio(item, section?.items)
                                    playerOpen = true
                                } else {
                                    model.open(item, section?.key)
                                }
                            },
                            onFavorite = { model.toggleMarked(current) },
                            onEditTags = { tagsFor = current.id },
                            onEditLink = { linkFor = current.id },
                            onRename = { renameFor = current.id },
                            onShare = { shareEntries(listOf(current)) },
                            onEnqueueNext = if (current.audio || current.video) {
                                {
                                    model.music.playNext(current)
                                    model.notify("已加入下一首播放")
                                }
                            } else null,
                            onOpenLink = ::openLink,
                            onPromoteCover = { image -> model.promoteCover(current, image) },
                            onRemoveCover = { image -> model.removeCover(current, image) },
                        )
                    }
                }

                AnimatedVisibility(
                    visibleState = viewerVisibility,
                    enter = EnterTransition.None,
                    exit = ExitTransition.None,
                    label = "viewer",
                ) {
                    MediaViewer(
                        visibility = this,
                        opened = state.opened,
                        items = viewerItems,
                        section = state.openedSection,
                        canLoadMore = state.items.size < state.count,
                        busy = state.busy != null,
                        model = model,
                        onOpen = { model.open(it) },
                        onClose = { model.open(null) },
                        onMove = { model.prepareSourceRemoval(it.id) },
                        onRemove = { pendingDelete = listOf(it) },
                        onExport = { entry ->
                            if (model.state.value.busy == null) {
                                model.beginExternal()
                                exportPicker.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                    // Not the user leaving: a playing video must not shrink into a floating window.
                                    addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    type = entry.mime
                                    putExtra(Intent.EXTRA_TITLE, entry.name)
                                })
                            }
                        },
                        onEditTags = { tagsFor = it.id },
                        onRename = { renameFor = it.id },
                        onShare = { shareEntries(listOf(it)) },
                        onOpenLink = ::openLink,
                        onPlayAsAudio = { entry, positionMs, speed ->
                            model.open(null)
                            model.music.play(listOf(entry), 0)
                            model.music.setSpeed(speed)
                            model.music.seekTo(positionMs)
                        },
                    )
                }

                AnimatedVisibility(
                    visibleState = tempViewerVisibility,
                    enter = EnterTransition.None,
                    exit = ExitTransition.None,
                    label = "tempViewer",
                ) {
                    val localVisuals = remember(local.items) { local.items.filterNot { it.audio } }
                    MediaViewer(
                        visibility = this,
                        opened = local.opened,
                        items = localVisuals,
                        section = null,
                        canLoadMore = false,
                        busy = false,
                        model = model,
                        onOpen = model::showLocal,
                        onClose = { model.showLocal(null) },
                        onMove = {},
                        onRemove = {},
                        onExport = {},
                        onEditTags = {},
                        onShare = { shareEntries(listOf(it)) },
                        onPlayAsAudio = { entry, positionMs, speed ->
                            model.showLocal(null)
                            model.music.play(listOf(entry), 0)
                            model.music.setSpeed(speed)
                            model.music.seekTo(positionMs)
                        },
                    )
                }

                AnimatedVisibility(
                    visible = playerOpen && track != null,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(220, delayMillis = 60)),
                    label = "nowPlaying",
                ) {
                    NowPlaying(
                        visibility = this,
                        music = music,
                        model = model,
                        palette = palette,
                        onCollapse = { playerOpen = false },
                        onShare = { shareEntries(listOf(it)) },
                    )
                }

                val miniLift = when {
                    !onGallery -> 0.dp
                    selection.isNotEmpty() -> 44.dp
                    track != null -> 80.dp
                    else -> 0.dp
                }
                // Like messages, the progress pill stays where it appeared, through its exit too.
                val busyPlacement = remember { booleanArrayOf(false, false) }
                if (state.busy != null && !busyPlacement[0]) busyPlacement[1] = state.opened != null
                busyPlacement[0] = state.busy != null
                val busyOnTop = busyPlacement[1]
                BusyPill(
                    busy = state.busy,
                    progress = state.progress,
                    modifier = Modifier.align(if (busyOnTop) Alignment.TopCenter else Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(top = if (busyOnTop) 64.dp else 0.dp, bottom = if (busyOnTop) 0.dp else 20.dp + miniLift),
                )
                SnackbarHost(
                    hostState = snackbar,
                    modifier = Modifier.align(if (messageOnTop) Alignment.TopCenter else Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(
                            top = if (messageOnTop) 64.dp else 0.dp,
                            bottom = when {
                                messageOnTop -> 0.dp
                                onGallery -> 88.dp + miniLift
                                else -> 16.dp
                            },
                        ),
                ) { MessageSnackbar(it) }
            }
        }
    }

    settings.backupPin?.let { length ->
        RestorePinDialog(length = length, onConfirm = model::confirmBackupPin, onSkip = model::skipBackupPin)
    }

    if (changePin) {
        ChangePinDialog(onDismiss = { changePin = false }, onConfirm = { current, next ->
            changePin = false
            model.changePin(current, next)
        })
    }

    tagsFor?.let { id ->
        val entry = state.opened?.takeIf { it.id == id } ?: state.items.firstOrNull { it.id == id }
        if (entry == null) {
            LaunchedEffect(id) { tagsFor = null }
        } else {
            TagSheet(
                entry = entry,
                catalog = state.catalogTags,
                onFavorite = { model.toggleMarked(entry) },
                onTag = { tag -> model.toggleTag(listOf(entry), tag) },
                onCreate = { name -> model.createTag(listOf(entry), name) },
                onLink = { link -> model.setLink(entry, link) },
                onDismiss = { tagsFor = null },
            )
        }
    }

    renameFor?.let { id ->
        val entry = state.opened?.takeIf { it.id == id } ?: state.items.firstOrNull { it.id == id }
        if (entry == null) {
            LaunchedEffect(id) { renameFor = null }
        } else {
            RenameMediaDialog(
                entry = entry,
                onDismiss = { renameFor = null },
                onConfirm = { newName -> model.renameMedia(entry, newName) },
            )
        }
    }

    batchRenameEntries?.let { entries ->
        BatchRenameDialog(
            entries = entries,
            onDismiss = { batchRenameEntries = null },
            onConfirm = { prefix, startNumber ->
                model.batchRenameMedia(entries, prefix, startNumber).also {
                    if (it) {
                        batchRenameEntries = null
                        selection = emptySet()
                    }
                }
            },
        )
    }

    incoming?.let { payload ->
        IncomingShareSheet(
            payload = payload,
            catalogTags = state.catalogTags,
            onImport = { marked, tags, link ->
                model.dismissIncoming()
                model.add(
                    uris = payload.uris,
                    initialMarked = marked,
                    initialTags = tags,
                    initialLink = link,
                )
            },
            onPlayOnly = {
                model.dismissIncoming()
                model.openLocal(payload.uris, autoOpenFirst = true)
            },
            onDismiss = model::dismissIncoming,
        )
    }

    linkFor?.let { id ->
        val entry = state.items.firstOrNull { it.id == id } ?: state.opened?.takeIf { it.id == id }
        if (entry == null) {
            LaunchedEffect(id) { linkFor = null }
        } else {
            LinkDialog(entry.link, onDismiss = { linkFor = null }, onSave = { model.setLink(entry, it) })
        }
    }

    pendingDelete?.let { entries ->
        val single = entries.singleOrNull()
        ConfirmDialog(
            glyph = Glyph.Trash,
            title = if (single != null) "从媒体库删除？" else "从媒体库删除 ${entries.size} 项？",
            text = "库内的加密副本会被删除，此操作无法撤销。" +
                if (entries.any { it.covers.isNotEmpty() }) "视频绑定的封面图片会保留为普通图片。" else "",
            confirm = "删除",
            destructive = true,
            confirmEnabled = state.busy == null,
            onConfirm = {
                pendingDelete = null
                selection = emptySet()
                model.delete(entries)
            },
            onDismiss = { pendingDelete = null },
            extra = single?.let { entry ->
                {
                    Surface(color = colors.surfaceContainerHighest, shape = RoundedCornerShape(14.dp)) {
                        Text(
                            entry.name, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.labelLarge, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
        )
    }

    settings.removal?.let { removal ->
        val mediaStore = removal.access == SourceAccess.MediaStore
        ConfirmDialog(
            glyph = Glyph.Folder,
            title = "移出原件？",
            text = if (mediaStore) {
                "找到内容一致的本机文件。确认位置后，应用会请求系统写入权限，再核对内容并移入回收站。"
            } else {
                "应用会先核对「${removal.sourceName}」和库内副本，再从系统存储删除这份原件。系统删除可能无法恢复。"
            },
            confirm = if (mediaStore) "确认找回的文件" else "确认移出",
            destructive = true,
            confirmEnabled = state.busy == null,
            onConfirm = {
                if (mediaStore && Build.VERSION.SDK_INT >= 30) {
                    runCatching {
                        val request = MediaStore.createWriteRequest(context.contentResolver, listOf(removal.uri))
                        model.awaitWritePermission(removal)
                        writePermission.launch(IntentSenderRequest.Builder(request.intentSender).build())
                    }.onFailure {
                        model.finishWritePermission(false)
                        model.notify("无法打开系统授权")
                    }
                } else if (!mediaStore) {
                    model.removeSource(removal)
                }
            },
            onDismiss = model::dismissSourceRemoval,
            extra = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (mediaStore) {
                        Surface(color = colors.surfaceContainerHighest, shape = RoundedCornerShape(14.dp)) {
                            Text(
                                removal.path ?: removal.sourceName,
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                    Text(
                        lastBackupLabel(settings.lastBackupAt), color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
        )
    }

    settings.lookupPermission?.let { entry ->
        ConfirmDialog(
            glyph = Glyph.Search,
            title = "查找本机原件",
            text = "授权后，应用会在系统开放的范围内查找与库内副本内容一致的文件。找到后会显示文件位置供你确认。",
            confirm = "授权并查找",
            onConfirm = {
                model.askForLookupPermission(entry)
                readPermission.launch(DeviceMediaSources.permissions(entry.mime))
            },
            onDismiss = model::dismissLookupPermission,
        )
    }

    if (settings.findingSource) {
        AlertDialog(
            onDismissRequest = model::cancelSourceLookup,
            modifier = Modifier.widthIn(max = 420.dp).elasticPress(maxScale = 1.015f, pull = 3.dp),
            icon = { LoadingIndicator(Modifier.size(52.dp)) },
            title = { Text("正在查找原件", textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall) },
            text = { Text("正在核对系统相册中内容一致的文件。", color = colors.onSurfaceVariant) },
            confirmButton = { PrismTonalButton(onClick = model::cancelSourceLookup) { Text("取消") } },
            shape = SquircleShape(PrismCorner.Alert),
            containerColor = colors.floatingContainer,
        )
    }

    val batch = settings.batchRemoval
    if (batch.isNotEmpty()) {
        ConfirmDialog(
            glyph = Glyph.Folder,
            title = "移出这批 ${batch.size} 项原件？",
            text = "应用会逐项核对内容，再删除核对一致的系统文件。",
            confirm = "确认移出",
            destructive = true,
            confirmEnabled = state.busy == null,
            onConfirm = {
                selection = emptySet()
                model.moveBatch(batch)
            },
            onDismiss = model::dismissBatchMove,
            extra = {
                Surface(color = colors.surfaceContainerHighest, shape = RoundedCornerShape(14.dp)) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 168.dp).verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        batch.forEach { Text(it.sourceName, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            },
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
                model.beginExternal()
                backupDestination.launch("MediaCompact-backup.mcv")
            }
        })
    }
}

@Composable
private fun BackupPasswordDialog(restore: Boolean, onDismiss: () -> Unit, onConfirm: (CharArray) -> Unit) {
    var password by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }
    val mismatch = !restore && repeated.isNotEmpty() && repeated != password
    val valid = if (restore) password.isNotEmpty() else password.length >= 8 && password == repeated
    val colors = MaterialTheme.colorScheme
    val transformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation()
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 460.dp).elasticPress(maxScale = 1.015f, pull = 3.dp),
        icon = { GlyphBadge(if (restore) Glyph.Restore else Glyph.Shield, colors.primary, size = 56.dp, iconSize = 28.dp) },
        title = {
            Text(
                if (restore) "恢复加密备份" else "为备份设置密码",
                textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (restore) {
                        "备份里的媒体会连同收藏、标签、封面和链接添加到当前库，设置也会恢复为备份时的样子。"
                    } else {
                        "备份包含收藏、标签、封面、链接和设置。请牢记备份密码，换机恢复时需要它。"
                    },
                    color = colors.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text("备份密码") }, singleLine = true,
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconAction(
                            if (reveal) Glyph.EyeOff else Glyph.Eye, if (reveal) "隐藏密码" else "显示密码",
                            { reveal = !reveal }, tint = colors.onSurfaceVariant, size = 40.dp, iconSize = 20.dp,
                        )
                    },
                    supportingText = if (restore) null else {{ Text("至少 8 个字符") }},
                    shape = SquircleShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!restore) {
                    OutlinedTextField(
                        value = repeated, onValueChange = { repeated = it },
                        label = { Text("再输一次密码") }, singleLine = true,
                        visualTransformation = transformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = mismatch,
                        supportingText = if (mismatch) {{ Text("两次输入的密码不一致") }} else null,
                        shape = SquircleShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            PrismButton(enabled = valid, onClick = {
                val secret = password.toCharArray()
                password = ""
                repeated = ""
                onConfirm(secret)
            }) { Text(if (restore) "确认恢复" else "选择保存位置") }
        },
        dismissButton = { PrismTonalButton(onClick = onDismiss) { Text("取消") } },
        shape = SquircleShape(PrismCorner.Alert),
        containerColor = colors.floatingContainer,
    )
}

internal fun durationLabel(ms: Long): String {
    val seconds = ms / 1000
    return if (seconds >= 3600) {
        String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    }
}
