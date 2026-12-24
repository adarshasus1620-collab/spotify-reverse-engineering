package com.tgknight.privatemusic.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.feature.discovery.LocalCatalog

// Original offsets are stable occurrence keys, even for repeated unresolved IDs.
internal fun List<Int>.moveOccurrence(from: Int, to: Int): List<Int> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

internal fun edgeScroll(y: Float, height: Int, band: Float): Float {
    val edge = minOf(band, height / 3f)
    if (edge <= 0) return 0f
    return when {
        y < edge -> (y - edge).coerceAtLeast(-edge)
        y > height - edge -> (y - height + edge).coerceAtMost(edge)
        else -> 0f
    } / edge
}

@Composable
internal fun PlaylistReorder(
    state: PlaylistDialogState,
    onChange: (PlaylistDialogState?) -> Unit,
    onConfirm: () -> Unit
) {
    val playlist = checkNotNull(state.editing)
    val positions = checkNotNull(state.positions)
    val latest by rememberUpdatedState(state)
    val list = rememberLazyListState()
    var dragged by remember { mutableStateOf<Int?>(null) }
    var pointerY by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current.density
    fun move(from: Int, to: Int) {
        val draft = latest
        val order = draft.positions ?: return
        val updated = order.moveOccurrence(from, to)
        if (!draft.saving && updated !== order) {
            // Pin the viewport if the first visible key is the one moving.
            if (from == list.firstVisibleItemIndex || to == list.firstVisibleItemIndex) {
                list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
            }
            onChange(draft.copy(positions = updated, error = null))
        }
    }

    // Only active while dragging. Scroll speed is time-based, independent of refresh rate.
    LaunchedEffect(dragged) {
        val occurrence = dragged ?: return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (dragged == occurrence) {
            val now = withFrameNanos { it }
            if (dragged != occurrence) break
            val elapsed = (now - previous).coerceAtMost(50_000_000L) / 1_000_000_000f
            previous = now
            val info = list.layoutInfo
            val speed = edgeScroll(pointerY, info.viewportSize.height, 44f * density)
            if (speed != 0f) list.scrollBy(speed * 520f * density * elapsed)
            val y = pointerY.coerceIn(0f, (info.viewportSize.height - 1).coerceAtLeast(0).toFloat())
            val row = info.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size } ?: continue
            val order = latest.positions ?: break
            if (row.key == occurrence) continue
            val from = order.indexOf(occurrence)
            val middle = row.offset + row.size / 2f
            if ((row.index > from && y >= middle) || (row.index < from && y <= middle)) move(from, row.index)
        }
    }

    val heading = stringResource(R.string.reorder_tracks)
    Dialog(onDismissRequest = { if (!state.saving) onChange(null) }) {
        Surface(
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth().fillMaxHeight(0.9f)
                .semantics { paneTitle = heading },
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            BoxWithConstraints(Modifier.padding(14.dp)) {
                val compact = maxHeight < 320.dp * LocalDensity.current.fontScale
                Column {
                    if (!compact) {
                        Text(heading, style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.drag_track), style = MaterialTheme.typography.bodySmall)
                    }
                    LazyColumn(
                        state = list,
                        modifier = Modifier.weight(1f).pointerInput(state.saving) {
                            if (!state.saving) detectDragGesturesAfterLongPress(
                                onDragStart = { offset ->
                                    pointerY = offset.y
                                    dragged = list.layoutInfo.visibleItemsInfo.firstOrNull {
                                        offset.y >= it.offset && offset.y < it.offset + it.size
                                    }?.key as? Int
                                },
                                onDragEnd = { dragged = null },
                                onDragCancel = { dragged = null },
                                onDrag = { change, _ ->
                                    change.consume()
                                    pointerY = change.position.y
                                }
                            )
                        }
                    ) {
                        itemsIndexed(positions, key = { _, occurrence -> occurrence }) { index, original ->
                            val title = LocalCatalog.current.resolve(playlist.trackIds[original])?.title
                                ?: stringResource(R.string.track_unavailable)
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                    .background(if (dragged == original) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MusicIcon(MusicGlyph.Queue)
                                Text(stringResource(R.string.track_position, index + 1, title),
                                    Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.bodyMedium)
                                for (step in listOf(-1, 1)) {
                                    IconButton(
                                        onClick = { move(index, index + step) },
                                        enabled = !state.saving && dragged == null && index + step in positions.indices
                                    ) {
                                        MusicIcon(MusicGlyph.Minimize, Modifier.rotate(if (step < 0) 180f else 0f),
                                            description = stringResource(
                                                if (step < 0) R.string.move_up else R.string.move_down, title, index + 1
                                            ))
                                    }
                                }
                            }
                        }
                    }
                    state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton({ onChange(null) }, enabled = !state.saving) { Text(stringResource(android.R.string.cancel)) }
                        TextButton(onConfirm, enabled = !state.saving && dragged == null) { Text(stringResource(R.string.save_changes)) }
                    }
                }
            }
        }
    }
}
