package com.mediacompact.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import java.io.EOFException
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel

@Composable
internal fun MediaPreview(
    entry: MediaEntry,
    model: LibraryViewModel,
    onClose: () -> Unit,
    onMove: () -> Unit,
    onRemove: () -> Unit,
    onExport: () -> Unit,
    onEditTags: () -> Unit,
) {
    if (entry.video) {
        VideoPreview(entry, model, onClose, onMove, onRemove, onExport, onEditTags)
        return
    }
    BackHandler(onBack = onClose)
    PreviewSystemBars()
    Column(
        Modifier.fillMaxSize().background(Color(0xFF10121A)).windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Mark(Glyph.Back, Color.White, 23.dp, "返回媒体库") }
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(entry.name, color = Color.White, style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                TagLine(entry.tags, Color(0xFFD2C7F8))
            }
            MediaActions(entry, { model.toggleMarked(entry) }, onEditTags, onMove, onExport, onRemove)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            PicturePreview(entry, model)
        }
    }
}

@Composable
internal fun MediaActions(
    entry: MediaEntry,
    onMark: () -> Unit,
    onEditTags: () -> Unit,
    onMove: () -> Unit,
    onExport: () -> Unit,
    onRemove: () -> Unit,
    onMenuChange: (Boolean) -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    fun setMenu(visible: Boolean) {
        expanded = visible
        onMenuChange(visible)
    }
    Box {
        IconButton(onClick = { setMenu(true) }) { Mark(Glyph.More, Color.White, 23.dp, "媒体操作") }
        DropdownMenu(expanded, { setMenu(false) }) {
            DropdownMenuItem(text = { Text(if (entry.marked) "取消文件标记" else "标记文件") },
                leadingIcon = { Mark(Glyph.Bookmark, MaterialTheme.colorScheme.onSurfaceVariant, 21.dp) },
                onClick = { setMenu(false); onMark() })
            DropdownMenuItem(text = { Text("编辑标签") },
                leadingIcon = { Mark(Glyph.Tag, MaterialTheme.colorScheme.onSurfaceVariant, 21.dp) },
                onClick = { setMenu(false); onEditTags() })
            DropdownMenuItem(text = { Text("移出原件") },
                leadingIcon = { Mark(Glyph.Folder, MaterialTheme.colorScheme.onSurfaceVariant, 21.dp) },
                onClick = { setMenu(false); onMove() })
            DropdownMenuItem(text = { Text("导出原件") },
                leadingIcon = { Mark(Glyph.Export, MaterialTheme.colorScheme.onSurfaceVariant, 21.dp) },
                onClick = { setMenu(false); onExport() })
            DropdownMenuItem(text = { Text("从媒体库删除", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Mark(Glyph.Trash, MaterialTheme.colorScheme.error, 21.dp) }, onClick = {
                    setMenu(false)
                    onRemove()
                })
        }
    }
}

@Composable
private fun PicturePreview(entry: MediaEntry, model: LibraryViewModel) {
    val result by produceState<ImageResult>(ImageResult.Loading, entry.id) {
        val decoded = model.picture(entry)
        value = if (decoded == null) ImageResult.Failed else ImageResult.Ready(decoded)
    }
    when (val image = result) {
        ImageResult.Loading -> CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 3.dp)
        ImageResult.Failed -> Text("无法预览这张图片", color = Color.White)
        is ImageResult.Ready -> {
            var zoom by remember(entry.id) { mutableStateOf(1f) }
            var pan by remember(entry.id) { mutableStateOf(Offset.Zero) }
            var bounds by remember(entry.id) { mutableStateOf(IntSize.Zero) }
            val transform = rememberTransformableState { _, change, delta, _ ->
                zoom = (zoom * change).coerceIn(1f, 5f)
                val maxX = bounds.width * (zoom - 1f) / 2f
                val maxY = bounds.height * (zoom - 1f) / 2f
                pan = Offset((pan.x + delta.x).coerceIn(-maxX, maxX), (pan.y + delta.y).coerceIn(-maxY, maxY))
            }
            Box(Modifier.fillMaxSize().onSizeChanged { bounds = it }.clipToBounds().transformable(transform)) {
                Image(
                    image.bitmap.asImageBitmap(), entry.name,
                    Modifier.fillMaxSize().graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = pan.x
                        translationY = pan.y
                    },
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}

private sealed interface ImageResult {
    data object Loading : ImageResult
    data object Failed : ImageResult
    data class Ready(val bitmap: Bitmap) : ImageResult
}

@OptIn(UnstableApi::class)
internal class VaultDataSource(private val library: MediaLibrary, private val entry: MediaEntry) : BaseDataSource(false) {
    private var source: SeekableByteChannel? = null
    private var currentUri: Uri? = null
    private var remaining = 0L

    override fun open(spec: DataSpec): Long {
        transferInitializing(spec)
        if (spec.position > entry.bytes) {
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }
        try {
            source = library.channel(entry)
            source?.position(spec.position)
            val available = entry.bytes - spec.position
            remaining = if (spec.length == C.LENGTH_UNSET.toLong()) available else minOf(available, spec.length)
            currentUri = spec.uri
            transferStarted(spec)
            return if (spec.length == C.LENGTH_UNSET.toLong()) remaining else spec.length
        } catch (error: Exception) {
            close()
            throw IOException("Cannot open the private media stream", error)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val input = source ?: throw IOException("The private media stream is closed")
        val count = input.read(ByteBuffer.wrap(buffer, offset, minOf(remaining, length.toLong()).toInt()))
        if (count < 0) throw EOFException("The private media stream ended early")
        remaining -= count
        bytesTransferred(count)
        return count
    }

    override fun getUri() = currentUri

    override fun close() {
        try {
            source?.close()
        } finally {
            source = null
            remaining = 0L
            if (currentUri != null) {
                currentUri = null
                transferEnded()
            }
        }
    }
}
