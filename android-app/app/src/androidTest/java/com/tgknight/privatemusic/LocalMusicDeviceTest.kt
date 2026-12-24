package com.tgknight.privatemusic

import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.tgknight.privatemusic.core.designsystem.PrivateMusicTheme
import com.tgknight.privatemusic.core.designsystem.components.MusicTrackRow
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.model.TrackAvailability
import com.tgknight.privatemusic.core.model.TrackOrigin
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.data.local.audioPicker
import com.tgknight.privatemusic.feature.importmusic.ImportLink
import com.tgknight.privatemusic.feature.importmusic.LocalImport
import com.tgknight.privatemusic.feature.player.QueueScreen
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

// Compose-only fixtures. No activity result launch, repository or real media access.
class LocalMusicDeviceTest {
    @get:Rule val compose = createComposeRule()
    private val song = Track("local:fixture", "Fixture", "Artist", "Album", 0, 0xFF364653, TrackOrigin.LOCAL)

    @Test fun pickerSupportsMixedMimeTypesWithOnlyReadAccess() {
        val intent = audioPicker(folder = false, multiple = true)
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
        assertTrue(intent.hasCategory(Intent.CATEGORY_OPENABLE))
        assertEquals("*/*", intent.type)
        val types = intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES).orEmpty()
        assertTrue("audio/*" in types && "application/octet-stream" in types)
        assertTrue(intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))
        assertTrue(intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false))
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION, intent.flags)
    }

    @Test fun localQueueDoesNotSuggestPreviewPlayback() {
        compose.setContent {
            PrivateMusicTheme(false, AccentColor.RED) { QueueScreen(song, {}, {}) }
        }
        compose.onNodeWithText("Fixture").assertExists()
        compose.onNodeWithText("Next in preview queue").assertDoesNotExist()
        compose.onNodeWithText("Local track · Playback unavailable").assertExists()
    }

    @Test fun unavailableRowIsLabeled() {
        compose.setContent {
            PrivateMusicTheme(true, AccentColor.RED) {
                MusicTrackRow(song.copy(availability = TrackAvailability.PERMISSION_REQUIRED), {})
            }
        }
        compose.onNodeWithText("Read access required", substring = true).assertExists()
    }

    @Test fun importEntryUsesInjectedAction() {
        var clicked = false
        compose.setContent {
            PrivateMusicTheme(true, AccentColor.RED) {
                CompositionLocalProvider(LocalImport provides { clicked = true }) { ImportLink() }
            }
        }
        compose.onNodeWithText("Import music").performClick()
        compose.runOnIdle { assertTrue(clicked) }
    }
}
