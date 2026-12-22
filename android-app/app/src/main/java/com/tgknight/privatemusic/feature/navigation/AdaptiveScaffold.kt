package com.tgknight.privatemusic.feature.navigation

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tgknight.privatemusic.core.designsystem.LocalMusicMotion
import com.tgknight.privatemusic.core.designsystem.adaptive.LocalMusicLayout
import com.tgknight.privatemusic.core.designsystem.adaptive.NavigationLayout
import com.tgknight.privatemusic.core.designsystem.glass.DockTier
import com.tgknight.privatemusic.core.designsystem.glass.LocalDockBackdrop
import com.tgknight.privatemusic.core.designsystem.glass.LocalReflection
import com.tgknight.privatemusic.core.designsystem.glass.dockSource
import com.tgknight.privatemusic.core.designsystem.glass.rememberDockBackdrop
import com.tgknight.privatemusic.core.designsystem.glass.rememberReflection
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.navigation.AppDestination
import com.tgknight.privatemusic.feature.player.GlassMiniPlayer

@Composable
internal fun AdaptiveScaffold(
    state: AppUiState,
    snackbar: SnackbarHostState,
    onSelect: (AppDestination) -> Unit,
    onPlaylist: (String) -> Unit,
    onTrack: (Track) -> Unit,
    onOpen: () -> Unit,
    onCreate: () -> Unit,
    content: @Composable (AppDestination, PaddingValues) -> Unit
) {
    val layout = LocalMusicLayout.current
    val sidebar = layout.navigation == NavigationLayout.SIDEBAR
    val sidebarScroll = rememberLazyListState()
    val screens = rememberSaveableStateHolder()
    val playlists = rememberUpdatedState(state.playlists)
    val motion = LocalMusicMotion.current
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val typing by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    val backdrop = rememberDockBackdrop(visible = !typing)

    // Safe drawing includes the IME, cutout and system bars. Consume them once, outside
    // the scaffold. The measured bottom slot is then only the floating controls.
    Scaffold(
        modifier = Modifier.background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (!typing) {
                CompositionLocalProvider(
                    LocalDockBackdrop provides backdrop,
                    LocalReflection provides if (backdrop?.plan?.tier == DockTier.ADVANCED) {
                        rememberReflection(state.selectedPreviewTrack.id)
                    } else null
                ) {
                    FloatingControls(state.selectedPreviewTrack, state.activeTab, sidebar, onSelect, onOpen, onCreate)
                }
            }
        }
    ) { measured ->
        // Let the list draw behind the dock. Only its trailing scroll space needs
        // the full measured height, including text growth and landscape changes.
        val clearance = measured.calculateBottomPadding()
        Box(Modifier.fillMaxSize().dockSource(backdrop)) {
            Crossfade(
                state.browsingDestination, Modifier.fillMaxSize(),
                animationSpec = motion.navigationFade, label = "navigation"
            ) { screen ->
                if (screen is AppDestination.PlaylistDetails) {
                    // A successful deletion can leave a details screen fading out.
                    // Discard its saved position only when the playlist is gone.
                    DisposableEffect(screen.playlistId) {
                        onDispose {
                            if (playlists.value.none { it.id == screen.playlistId }) {
                                screens.removeState(screen.scrollKey)
                            }
                        }
                    }
                }
                val start = layout.sidebarWidth
                val padding = PaddingValues(top = 16.dp, bottom = clearance + 16.dp)
                // Only the incoming destination should participate in TalkBack traversal.
                val semantics = if (screen == state.browsingDestination) {
                    Modifier.semantics { isTraversalGroup = true }
                } else Modifier.clearAndSetSemantics {}
                Box(Modifier.fillMaxSize().padding(start = start).then(semantics)) {
                    screens.SaveableStateProvider(screen.scrollKey) { content(screen, padding) }
                }
            }
            if (sidebar) {
                MusicSidebar(
                    state, sidebarScroll, onSelect, onPlaylist, onTrack, onCreate,
                    Modifier.width(layout.sidebarWidth).fillMaxHeight()
                        .padding(start = 12.dp, top = 12.dp, bottom = clearance + 8.dp)
                )
            }
        }
    }
}

@Composable
internal fun FloatingControls(
    track: Track,
    active: MusicTab,
    sidebar: Boolean,
    onSelect: (AppDestination) -> Unit,
    onOpen: () -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ground = MaterialTheme.colorScheme.background
    var miniHeight by remember { mutableIntStateOf(0) }
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        val edge = (maxWidth * 0.034f).coerceIn(8.dp, 20.dp)
        val metrics = dockMetrics(maxWidth - edge * 2, maxHeight)
        val gap = if (metrics.compact) 4.dp else 7.dp
        Column(
            Modifier.padding(horizontal = edge, vertical = gap).widthIn(max = 760.dp).fillMaxWidth()
                .drawWithCache {
                    // Cover only the gap and adjacent rounded corners. The source
                    // lives on the scaffold body, outside this overlay.
                    val start = miniHeight.toFloat()
                    if (sidebar || start == 0f) return@drawWithCache onDrawBehind {}
                    val fade = 18.dp.toPx()
                    val end = start + gap.toPx()
                    val depth = end - start + 2 * fade
                    val clear = ground.copy(alpha = 0f)
                    val mask = Brush.verticalGradient(
                        0f to clear, fade / depth to ground, 1f - fade / depth to ground, 1f to clear,
                        startY = start - fade, endY = end + fade
                    )
                    onDrawBehind { drawRect(mask, Offset(0f, start - fade), Size(size.width, depth)) }
                }
                .pointerInput(Unit) {} // No click-through to a covered row between the controls.
                .semantics { isTraversalGroup = true },
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            GlassMiniPlayer(
                track, onOpen, Modifier.fillMaxWidth().onSizeChanged { miniHeight = it.height },
                height = metrics.miniHeight
            )
            if (!sidebar) FloatingTabBar(active, metrics.barHeight, onSelect, onCreate)
        }
    }
}
