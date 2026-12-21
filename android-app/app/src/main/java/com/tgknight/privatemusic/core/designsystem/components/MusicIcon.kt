package com.tgknight.privatemusic.core.designsystem.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// Original paths on a 24-unit grid. Build only the glyphs actually used.
enum class MusicGlyph(
    private val path: String,
    private val filled: Boolean = false,
    private val mirrored: Boolean = false,
    private val strokeWidth: Float = 2f
) {
    HomeOutline(
        "M3 10Q3 9 4 8.3L10.8 2.9Q12 2 13.2 2.9L20 8.3Q21 9 21 10V20Q21 21 20 21H15V16Q15 15 14 15H10Q9 15 9 16V21H4Q3 21 3 20Z",
        strokeWidth = 1.65f
    ),
    Collection(COLLECTION_PATH, strokeWidth = 1.7f),
    CollectionSelected(COLLECTION_PATH, strokeWidth = 2.6f),
    Adjustments(ADJUSTMENTS_PATH, strokeWidth = 1.9f),
    AdjustmentsSelected(ADJUSTMENTS_PATH, strokeWidth = 2.8f),
    SearchSelected(SEARCH_PATH, strokeWidth = 3.4f),
    Heart("M12 21L4 13C-2 7 5 0 10 4L12 6L14 4C19 0 26 7 20 13Z", true),
    HeartOutline("M12 21L4 13C-2 7 5 0 10 4L12 6L14 4C19 0 26 7 20 13Z", strokeWidth = 1.7f),
    Grid("M3 3H10V10H3ZM14 3H21V10H14ZM3 14H10V21H3ZM14 14H21V21H14Z", strokeWidth = 1.7f),
    Sort("M3 5H16M3 10H12M3 15H8M17 10V21M13 17L17 21L21 17"),
    Back("M21 12H3M11 4L3 12L11 20", mirrored = true),
    More("M12 4V4.2M12 12V12.2M12 20V20.2", strokeWidth = 3.2f),
    Home("M2 10.4Q2 9.6 3 8.8L10.5 2.6Q12 1.4 13.5 2.6L21 8.8Q22 9.6 22 10.4V20Q22 22 20 22H15V15Q15 14 14 14H10Q9 14 9 15V22H4Q2 22 2 20Z", true),
    Library("M7 2H17M5 5H19M5 8H19Q21 8 21 10V20Q21 22 19 22H5Q3 22 3 20V10Q3 8 5 8ZM10 18V13L15 12V17M9 18H10M14 17H15"),
    Search(SEARCH_PATH),
    Settings(
        "M10 2H14L14.7 4.5L17 5.8L19.5 5.2L21.6 8.7L19.7 10.6V13.4L21.6 15.3L19.5 18.8L17 18.2L14.7 19.5L14 22H10L9.3 19.5L7 18.2L4.5 18.8L2.4 15.3L4.3 13.4V10.6L2.4 8.7L4.5 5.2L7 5.8L9.3 4.5ZM15.5 12A3.5 3.5 0 1 1 8.5 12A3.5 3.5 0 1 1 15.5 12"
    ),
    Sidebar("M5 4H19Q22 4 22 7V17Q22 20 19 20H5Q2 20 2 17V7Q2 4 5 4ZM9 4V20M5 8H6M5 12H6", mirrored = true),
    Play("M5 4Q5 1.4 7.4 2.8L21 10.7Q23 12 21 13.3L7.4 21.2Q5 22.6 5 20Z", true),
    Pause("M5 3H9V21H5ZM15 3H19V21H15Z", true),
    Next("M1 5Q1 3 3 4.3L12 11V5Q12 3 14 4.3L23 11Q24 12 23 13L14 19.7Q12 21 12 19V13L3 19.7Q1 21 1 19Z", true),
    Previous("M23 5Q23 3 21 4.3L12 11V5Q12 3 10 4.3L1 11Q0 12 1 13L10 19.7Q12 21 12 19V13L21 19.7Q23 21 23 19Z", true),
    Favorite(STAR_PATH),
    Favorited(STAR_PATH, true),
    Queue("M3 5H4M3 12H4M3 19H4M9 5H21M9 12H21M9 19H21"),
    Shuffle("M2 6H5C10 6 13 18 18 18H22M2 18H5Q7 18 9.4 14.7M14.6 9.3Q17 6 18 6H22M19 3L22 6L19 9M19 15L22 18L19 21"),
    Repeat("M3 13V10Q3 6 7 6H20L17 3M20 6L17 9M21 11V14Q21 18 17 18H4L7 21M4 18L7 15"),
    Autoplay("M12 12C9 8 8 7 6 7C0 7 0 17 6 17C10 17 14 7 18 7C24 7 24 17 18 17C16 17 15 16 12 12Z"),
    Volume("M2 9H6L11 5V19L6 15H2ZM15 9Q18 12 15 15M18 6Q24 12 18 18"),
    Overflow("M4 12H5M11.5 12H12.5M19 12H20", strokeWidth = 3f),
    Chevron("M9 5L16 12L9 19", mirrored = true),
    Minimize("M5 9L12 16L19 9"),
    Playlist("M2 5H11M2 10H11M2 15H9M16 18V4L22 3V6L16 7M16 18C16 21 10 22 10 19C10 16 16 15 16 18Z"),
    Album("M22 12A10 10 0 1 1 2 12A10 10 0 1 1 22 12M15 12A3 3 0 1 1 9 12A3 3 0 1 1 15 12M5.5 11Q6 7 10 5.5"),
    Artist("M16 7A4 4 0 1 1 8 7A4 4 0 1 1 16 7M4 21C4 11 20 11 20 21Z"),
    Add("M4 12H20M12 4V20"),
    Delete("M3 6H21M9 6V3H15V6M6 7L7 21H17L18 7M10 10V17M14 10V17"),
    Privacy("M12 2L21 6C21 15 18 19 12 22C6 19 3 15 3 6ZM8 12L11 15L16 9"),
    Device("M7 2H17Q19 2 19 4V20Q19 22 17 22H7Q5 22 5 20V4Q5 2 7 2ZM10 18H14"),
    Network("M22 12A10 10 0 1 1 2 12A10 10 0 1 1 22 12M2 12H22M12 2C6 6 6 18 12 22C18 18 18 6 12 2Z", strokeWidth = 1.7f),
    Palette("M12 2C6 2 2 7 2 12C2 19 8 22 12 22C17 22 12 16 17 16C24 16 24 2 12 2ZM7 11V11.5M11 7V7.5M16 8V8.5"),
    Motion("M3 8H10M2 12H7M4 16H9M21 12A5 5 0 1 1 11 12A5 5 0 1 1 21 12"),
    Filter("M3 4H21V7L14 14V20L10 22V14L3 7Z"),
    Theme("M22 12A10 10 0 1 1 2 12A10 10 0 1 1 22 12ZM12 4A8 8 0 0 0 12 20Z", true),
    Reorder("M4 7H20M4 12H20M4 17H20"),
    Clear("M6 6L18 18M6 18L18 6"),
    Check("M3 13L9 19L21 5");

    val vector: ImageVector by lazy {
        val ink = SolidColor(Color.Black)
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirrored)
            .addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                pathFillType = PathFillType.EvenOdd,
                fill = if (filled) ink else null,
                stroke = if (filled) null else ink,
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ).build()
    }
}

private const val COLLECTION_PATH =
    "M5 7V4Q5 3 6 3H18Q19 3 19 4V7M5 7H19Q21 7 21 9V19Q21 21 19 21H5Q3 21 3 19V9Q3 7 5 7ZM11 11H13"
private const val ADJUSTMENTS_PATH =
    "M5 12V20M12 4V20M19 12V20M4 15H6M11 9H13M18 17H20"
private const val SEARCH_PATH =
    "M17.5 10.2A7.3 7.3 0 1 1 2.9 10.2A7.3 7.3 0 1 1 17.5 10.2M15.6 15.6L21.5 21.5"
private const val STAR_PATH =
    "M12 2L15.1 8.6L22 9.5L17 14.5L18.2 21.5L12 18.1L5.8 21.5L7 14.5L2 9.5L8.9 8.6Z"

@Composable
fun MusicIcon(
    glyph: MusicGlyph,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    description: String? = null
) {
    Icon(glyph.vector, description, modifier.size(24.dp), tint)
}
