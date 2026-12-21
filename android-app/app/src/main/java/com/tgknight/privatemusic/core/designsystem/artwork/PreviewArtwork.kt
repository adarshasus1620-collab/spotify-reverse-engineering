package com.tgknight.privatemusic.core.designsystem.artwork

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.tgknight.privatemusic.R

@Immutable
data class ArtworkPalette(
    val dominant: Color,
    val secondary: Color,
    val base: Color,
    val highlight: Color,
    val foreground: Color = Color.White
)

// Hand-picked from the covers. No pixel analysis or persistence on the render path.
enum class PreviewArtwork(
    val trackId: String,
    @param:DrawableRes val resource: Int,
    val palette: ArtworkPalette
) {
    CURRENT(
        "preview-1", R.drawable.cover_quiet_current,
        ArtworkPalette(Color(0xFF075841), Color(0xFF44382D), Color(0xFF031C1A), Color(0xFFFFBA77))
    ),
    SATELLITES(
        "preview-2", R.drawable.cover_paper_satellites,
        ArtworkPalette(Color(0xFF61317A), Color(0xFF402354), Color(0xFF1E0B29), Color(0xFFE8B7F7))
    ),
    RAIN(
        "preview-3", R.drawable.cover_after_the_rain,
        ArtworkPalette(Color(0xFF711126), Color(0xFF54241E), Color(0xFF260812), Color(0xFFFF9486))
    ),
    ORBIT(
        "preview-4", R.drawable.cover_slow_orbit,
        ArtworkPalette(Color(0xFF153777), Color(0xFF172449), Color(0xFF03091F), Color(0xFF96D3FF))
    ),
    HOURGLASS(
        "preview-5", R.drawable.cover_golden_hourglass,
        ArtworkPalette(Color(0xFF863D0A), Color(0xFF552008), Color(0xFF210C04), Color(0xFFFFCE72))
    );

    companion object {
        private val byTrack = entries.associateBy { it.trackId }
        fun forTrack(id: String): PreviewArtwork? = byTrack[id]
    }
}
