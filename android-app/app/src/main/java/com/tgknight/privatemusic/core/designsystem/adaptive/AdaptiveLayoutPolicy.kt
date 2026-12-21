package com.tgknight.privatemusic.core.designsystem.adaptive

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class WindowWidth { COMPACT, MEDIUM, EXPANDED, LARGE, EXTRA_LARGE }
enum class WindowHeight { COMPACT, MEDIUM, EXPANDED }
enum class NavigationLayout { FLOATING, SIDEBAR }
enum class PlayerLayout { STACKED, SIDE_BY_SIDE }

@Immutable
data class MusicSpacing(
    val contentMargin: Dp,
    val gridGap: Dp,
    val artworkGap: Dp,
    val artworkRadius: Dp,
    val groupRadius: Dp,
    val miniPlayerHeight: Dp,
    val touchTarget: Dp = 48.dp
)

@Immutable
data class AdaptiveLayoutInfo(
    val widthClass: WindowWidth,
    val heightClass: WindowHeight,
    val spacing: MusicSpacing,
    val sidebarWidth: Dp,
    val showLibraryDetail: Boolean,
    val player: PlayerLayout,
    val showQueuePanel: Boolean,
    val searchColumns: Int,
    val playlistColumns: Int
) {
    val navigation: NavigationLayout
        get() = if (sidebarWidth > 0.dp) NavigationLayout.SIDEBAR else NavigationLayout.FLOATING
}

object AdaptiveLayoutPolicy {
    fun widthClass(width: Dp): WindowWidth = when {
        width < 600.dp -> WindowWidth.COMPACT
        width < 840.dp -> WindowWidth.MEDIUM
        width < 1200.dp -> WindowWidth.EXPANDED
        width < 1600.dp -> WindowWidth.LARGE
        else -> WindowWidth.EXTRA_LARGE
    }

    fun heightClass(height: Dp): WindowHeight = when {
        height < 480.dp -> WindowHeight.COMPACT
        height < 900.dp -> WindowHeight.MEDIUM
        else -> WindowHeight.EXPANDED
    }

    // Classify the window itself. Size panes against the unobstructed region, excluding
    // persistent insets but not the IME, so focusing Search does not change navigation.
    fun resolve(
        width: Dp,
        height: Dp,
        fontScale: Float = 1f,
        horizontalInsets: Dp = 0.dp,
        verticalInsets: Dp = 0.dp
    ): AdaptiveLayoutInfo {
        val w = (width - horizontalInsets).coerceAtLeast(0.dp)
        val h = (height - verticalInsets).coerceAtLeast(0.dp)
        val scale = fontScale.coerceAtLeast(1f)
        val spacing = spacingFor(w)
        val sidebar = when {
            w < 840.dp || h < 480.dp -> 0.dp
            w < 1200.dp -> 220.dp
            w < 1600.dp -> 252.dp
            else -> 280.dp
        }
        val content = (w - sidebar - spacing.contentMargin * 2).coerceAtLeast(0.dp)
        val detail = sidebar > 0.dp && content >= 640.dp * scale + spacing.gridGap
        val library = if (detail) (content - spacing.gridGap) / 2 else content

        // The immersive player can use the full window, including the sidebar region.
        val controls = 300.dp * scale
        val splitPlayer = w > h && w >= 240.dp + controls && h >= 240.dp
        val queuePanel = splitPlayer && h >= 480.dp && w >= 320.dp + controls + 300.dp * scale
        val maxSearch = when {
            w < 600.dp -> 2
            w < 840.dp -> 4
            else -> 6
        }
        val maxPlaylists = when {
            w < 600.dp -> 3
            w < 840.dp -> 5
            else -> 7
        }
        fun columns(space: Dp, minimum: Dp, limit: Int): Int {
            val count = (space + spacing.gridGap) / (minimum * scale + spacing.gridGap)
            return count.toInt().coerceIn(1, limit)
        }
        return AdaptiveLayoutInfo(
            widthClass = widthClass(width),
            heightClass = heightClass(height),
            spacing = spacing,
            sidebarWidth = sidebar,
            showLibraryDetail = detail,
            player = if (splitPlayer) PlayerLayout.SIDE_BY_SIDE else PlayerLayout.STACKED,
            showQueuePanel = queuePanel,
            searchColumns = columns(content, 132.dp, maxSearch),
            playlistColumns = columns(library, 96.dp, maxPlaylists)
        )
    }

    private fun spacingFor(width: Dp): MusicSpacing = when {
        width < 360.dp -> MusicSpacing(16.dp, 10.dp, 10.dp, 8.dp, 18.dp, 58.dp)
        width < 600.dp -> MusicSpacing(20.dp, 12.dp, 12.dp, 10.dp, 20.dp, 62.dp)
        width < 840.dp -> MusicSpacing(24.dp, 14.dp, 16.dp, 12.dp, 22.dp, 66.dp)
        width < 1200.dp -> MusicSpacing(28.dp, 16.dp, 18.dp, 12.dp, 22.dp, 68.dp)
        width < 1600.dp -> MusicSpacing(36.dp, 18.dp, 20.dp, 14.dp, 24.dp, 72.dp)
        else -> MusicSpacing(48.dp, 20.dp, 24.dp, 16.dp, 26.dp, 76.dp)
    }
}
