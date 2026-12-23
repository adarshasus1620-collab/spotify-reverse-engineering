package com.tgknight.privatemusic.domain.library

import com.tgknight.privatemusic.core.model.Playlist

// Positions always refer to the complete committed list, including unavailable and repeated IDs.
sealed interface PlaylistEdit {
    data class Metadata(val name: String, val description: String) : PlaylistEdit
    data class Remove(val index: Int, val trackId: String) : PlaylistEdit
    data class Reorder(val positions: List<Int>) : PlaylistEdit
}

internal fun Playlist.edited(edit: PlaylistEdit): Playlist {
    fun invalid(): Nothing = throw StorageException(StorageProblem.INVALID)
    return when (edit) {
        is PlaylistEdit.Metadata -> {
            if (edit.description.length > PlaylistRules.MAX_DESCRIPTION_LENGTH) invalid()
            val title = if (edit.name == name) name else PlaylistRules.normalizedName(edit.name) ?: invalid()
            copy(name = title, description = edit.description)
        }
        is PlaylistEdit.Remove -> {
            if (trackIds.getOrNull(edit.index) != edit.trackId) invalid()
            copy(trackIds = trackIds.toMutableList().apply { removeAt(edit.index) })
        }
        is PlaylistEdit.Reorder -> {
            if (edit.positions.size != trackIds.size) invalid()
            val used = BooleanArray(trackIds.size)
            copy(trackIds = edit.positions.map { index ->
                if (index !in trackIds.indices || used[index]) invalid()
                used[index] = true
                trackIds[index]
            })
        }
    }
}
