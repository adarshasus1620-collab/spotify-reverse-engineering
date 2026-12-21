package com.tgknight.privatemusic.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.glass.LiquidGlassSurface

@Composable
fun GroupedSettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val spacing = LocalMusicLayout.current.spacing
    LiquidGlassSurface(modifier.fillMaxWidth(), shape = RoundedCornerShape(spacing.groupRadius)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = spacing.gridGap, vertical = 6.dp),
            content = content
        )
    }
}

@Composable
fun SettingsSeparator(startInset: Dp = 0.dp) {
    Spacer(
        Modifier.fillMaxWidth().padding(start = startInset)
            .height(with(LocalDensity.current) { 1.toDp() })
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}
