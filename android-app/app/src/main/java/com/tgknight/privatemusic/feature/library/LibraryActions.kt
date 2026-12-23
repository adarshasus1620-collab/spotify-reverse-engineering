package com.tgknight.privatemusic.feature.library

import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.components.MusicGlyph
import com.tgknight.privatemusic.core.designsystem.components.MusicIcon
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.domain.library.DocumentState
import com.tgknight.privatemusic.domain.library.StorageProblem
import com.tgknight.privatemusic.feature.navigation.messageId

internal data class LibraryActions(
    val dates: Map<String, Long> = emptyMap(),
    val pending: Set<String> = emptySet(),
    val favorites: DocumentState<*> = DocumentState.Ready(emptyList<String>(), 0),
    val playlists: DocumentState<*> = DocumentState.Ready(emptyList<String>(), 0),
    val setFavorite: (String, Boolean) -> Unit = { _, _ -> },
    val showDialog: (PlaylistDialogState?) -> Unit = {},
    val retry: (Boolean, Boolean) -> Unit = { _, _ -> }
) {
    fun enabled(id: String) = favorites is DocumentState.Ready && id !in pending
}

internal val LocalLibrary = compositionLocalOf { LibraryActions() }

@Composable
internal fun FavoriteButton(track: Track) = FavoriteButton(track.id, track.title)

@Composable
internal fun FavoriteButton(id: String, title: String) {
    val library = LocalLibrary.current
    val marked = id in library.dates
    IconButton(
        onClick = { library.setFavorite(id, !marked) },
        modifier = Modifier.semantics { selected = marked },
        enabled = library.enabled(id)
    ) {
        MusicIcon(
            if (marked) MusicGlyph.Heart else MusicGlyph.HeartOutline,
            tint = LocalContentColor.current,
            description = stringResource(if (marked) R.string.unfavorite_track else R.string.favorite_track, title)
        )
    }
}

internal val StorageProblem.confirmRestore get() =
    this == StorageProblem.RECOVERY_REQUIRED || this == StorageProblem.EMPTY_RECOVERY

internal fun StorageProblem.favoriteMessage(): Int = when (this) {
    StorageProblem.EMPTY_RECOVERY -> R.string.favorite_empty_copy
    StorageProblem.RECOVERY_REQUIRED -> R.string.favorite_copy
    StorageProblem.UNSUPPORTED -> R.string.favorite_unsupported
    StorageProblem.CORRUPT -> R.string.favorite_corrupt
    StorageProblem.UNCERTAIN -> R.string.favorite_uncertain
    StorageProblem.FULL -> R.string.storage_full
    StorageProblem.LIMIT -> R.string.favorite_limit
    StorageProblem.CONFLICT -> R.string.favorite_conflict
    else -> R.string.favorite_failed
}

@Composable
internal fun StorageNotice(favorites: Boolean) {
    val library = LocalLibrary.current
    when (val status = if (favorites) library.favorites else library.playlists) {
        DocumentState.Loading -> Text(stringResource(if (favorites) R.string.loading_favorites else R.string.loading_playlists))
        is DocumentState.Blocked -> {
            val issue = status.problem
            Text(stringResource(if (favorites) issue.favoriteMessage() else issue.messageId()))
            TextButton(onClick = { library.retry(favorites, issue.confirmRestore) }) {
                Text(stringResource(if (issue.confirmRestore) R.string.storage_restore else R.string.storage_retry))
            }
        }
        is DocumentState.Ready -> Unit
    }
}
