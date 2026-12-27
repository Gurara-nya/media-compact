package com.mediacompact.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import java.util.Locale

private data class TrackChoice(val group: Tracks.Group, val index: Int, val name: String)

@Composable
internal fun VideoTracksDialog(player: Player, onDismiss: () -> Unit) {
    var tracks by remember(player) { mutableStateOf(player.currentTracks) }
    var parameters by remember(player) { mutableStateOf(player.trackSelectionParameters) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                tracks = player.currentTracks
                parameters = player.trackSelectionParameters
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    fun select(type: Int, choice: TrackChoice?) {
        val builder = player.trackSelectionParameters.buildUpon().clearOverridesOfType(type)
            .setTrackTypeDisabled(type, type == C.TRACK_TYPE_TEXT && choice == null)
        if (choice != null) builder.setOverrideForType(TrackSelectionOverride(choice.group.mediaTrackGroup, choice.index))
        player.trackSelectionParameters = builder.build()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 460.dp).elasticPress(maxScale = 1.015f, pull = 3.dp),
        shape = SquircleShape(PrismCorner.Alert),
        containerColor = MaterialTheme.colorScheme.floatingContainer,
        title = { Text("音轨与字幕") },
        text = {
            Column(Modifier.heightIn(max = 350.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                for (type in listOf(C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_TEXT)) {
                    val text = type == C.TRACK_TYPE_TEXT
                    val title = if (text) "字幕" else "音轨"
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    val choices = tracks.choices(type, title)
                    if (choices.isEmpty()) {
                        Text(if (text) "此视频没有内嵌字幕" else "此视频没有可用音轨", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        val overridden = parameters.overrides.values.any { it.mediaTrackGroup.type == type }
                        val disabled = type in parameters.disabledTrackTypes
                        TrackOption(if (text) "关闭字幕" else "自动选择", if (text) disabled else !overridden) { select(type, null) }
                        choices.forEach { choice ->
                            TrackOption(choice.name, choice.group.isTrackSelected(choice.index) && (text || overridden)) {
                                select(type, choice)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { PrismButton(onClick = onDismiss) { Text("完成") } },
    )
}

private fun Tracks.choices(type: Int, title: String): List<TrackChoice> = buildList {
    for (group in groups) {
        if (group.type != type) continue
        for (index in 0 until group.length) {
            if (!group.isTrackSupported(index)) continue
            val format = group.getTrackFormat(index)
            val language = format.language?.takeUnless { it == "und" }?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.SIMPLIFIED_CHINESE) }
            val detail = format.label?.takeIf { it.isNotBlank() } ?: language
            val label = "$title ${size + 1}" + if (detail.isNullOrBlank()) "" else " · $detail"
            add(TrackChoice(group, index, label))
        }
    }
}

@Composable
private fun TrackOption(label: String, selected: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .elasticPress(maxScale = 1.025f, pull = 2.dp)
            .clip(SquircleShape(14.dp))
            .background(if (selected) colors.primaryContainer.copy(alpha = 0.45f) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PrismRadioDot(selected = selected)
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            color = if (selected) colors.primary else colors.onSurface,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
