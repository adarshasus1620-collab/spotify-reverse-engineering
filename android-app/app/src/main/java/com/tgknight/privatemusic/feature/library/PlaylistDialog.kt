package com.tgknight.privatemusic.feature.library

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.textAccent
import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.domain.library.PlaylistRules
import com.tgknight.privatemusic.feature.discovery.CollectionDialog

data class PlaylistDialogState(
    val name: String = "",
    val deleteTarget: Playlist? = null,
    val saving: Boolean = false,
    @param:StringRes val error: Int? = null
) {
    val normalizedName: String? get() = PlaylistRules.normalizedName(name)

    val nameError: Int?
        get() = when {
            normalizedName != null -> null
            name.isBlank() -> R.string.playlist_name_required
            else -> R.string.playlist_name_too_long
        }

    fun edit(input: String): PlaylistDialogState {
        val edited = copy(name = input, error = null)
        return if (error == null) edited else edited.copy(error = edited.nameError)
    }
}

@Composable
internal fun PlaylistDialog(
    state: PlaylistDialogState,
    onChange: (PlaylistDialogState?) -> Unit,
    onConfirm: () -> Unit
) {
    val target = state.deleteTarget
    val action = when {
        target != null && state.saving -> R.string.playlist_deleting
        target != null -> R.string.playlist_delete_confirm
        state.saving -> R.string.playlist_creating
        else -> R.string.playlist_create
    }
    val error = state.error?.let {
        if (it == R.string.playlist_name_too_long) stringResource(it, PlaylistRules.MAX_NAME_LENGTH)
        else stringResource(it)
    }
    val colors = MaterialTheme.colorScheme
    CollectionDialog({ if (!state.saving) onChange(null) }) {
        Text(
            stringResource(if (target == null) R.string.playlist_new else R.string.playlist_delete),
            Modifier.padding(bottom = 16.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge
        )
        if (target == null) {
            val label = stringResource(R.string.playlist_name)
            BasicTextField(
                value = state.name,
                onValueChange = { onChange(state.edit(it)) },
                enabled = !state.saving,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (!state.saving) onConfirm() }),
                modifier = Modifier.fillMaxWidth()
                    .background(colors.surfaceVariant, RoundedCornerShape(14.dp))
                    .semantics { contentDescription = label },
                decorationBox = { editor ->
                    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(14.dp), contentAlignment = Alignment.CenterStart) {
                        if (state.name.isEmpty()) Text(label, color = colors.onSurfaceVariant)
                        editor()
                    }
                }
            )
        } else {
            Text(stringResource(R.string.playlist_delete_prompt, target.name))
        }
        if (error != null) {
            Text(
                error, Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                color = colors.error, style = MaterialTheme.typography.bodyMedium
            )
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton({ onChange(null) }, enabled = !state.saving) {
                Text(stringResource(android.R.string.cancel), color = colors.onSurfaceVariant)
            }
            TextButton(onConfirm, enabled = !state.saving) {
                Text(stringResource(action), color = if (target == null) colors.textAccent else colors.error)
            }
        }
    }
}
