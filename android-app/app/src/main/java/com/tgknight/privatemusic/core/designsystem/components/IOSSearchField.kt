package com.tgknight.privatemusic.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout

@Composable
fun IOSSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalMusicLayout.current.spacing
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val label = stringResource(R.string.search_catalog)
    val fieldShape = RoundedCornerShape(20.dp)
    Row(
        modifier.fillMaxWidth().heightIn(min = spacing.touchTarget)
            .background(colors.surfaceVariant, fieldShape)
            .border(0.75.dp, colors.onSurface.copy(alpha = 0.12f), fieldShape)
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MusicIcon(MusicGlyph.Search, Modifier.size(22.dp), colors.onSurface)
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
            decorationBox = { editor ->
                Box(
                    Modifier.fillMaxWidth().heightIn(min = spacing.touchTarget).padding(8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (query.isEmpty()) {
                        Text(
                            label, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    editor()
                }
            }
        )
        if (query.isNotEmpty()) {
            Box(
                Modifier.size(spacing.touchTarget).clip(CircleShape)
                    .clickable(role = Role.Button) { onQueryChange("") },
                contentAlignment = Alignment.Center
            ) {
                MusicIcon(
                    MusicGlyph.Clear, Modifier.size(20.dp).background(colors.onSurfaceVariant, CircleShape).padding(2.dp),
                    colors.surface, stringResource(R.string.clear_search)
                )
            }
        }
    }
}
