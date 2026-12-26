package com.tgknight.privatemusic

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.tgknight.privatemusic.core.designsystem.PrivateMusicTheme
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.model.TrackOrigin
import com.tgknight.privatemusic.domain.library.*
import com.tgknight.privatemusic.domain.player.PlaybackFailure
import com.tgknight.privatemusic.domain.player.PlaybackStatus
import com.tgknight.privatemusic.domain.settings.AccentColor
import com.tgknight.privatemusic.feature.player.GlassMiniPlayer
import com.tgknight.privatemusic.feature.player.LocalPlayback
import com.tgknight.privatemusic.playback.*
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

// The Compose test activity hosts the real decoder. No PrivateMusic repositories, file
// operations, external providers, grants, audio recordings or personal tracks are used.
class PlaybackDeviceTest {
    @get:Rule val compose = createComposeRule()
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private val track = Track("local:fixture", "Silence", "", "", 6000, 0, TrackOrigin.LOCAL)
    private val uri = "content://fixture/document/silence"
    private val location = Location(MusicSource(SourceKind.FILE, uri), uri, "fixture", "stamp")
    private val catalog = CatalogSnapshot(entries = listOf(CatalogEntry(track, "audio/wav", listOf(location))))
    private lateinit var player: PlaybackCoordinator

    private fun start(bytes: ByteArray) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.runOnIdle {
            val engine = Media3PlaybackEngine(context) { id, candidate ->
                check(id == track.id && candidate == location)
                LocalStream(ByteArrayInputStream(bytes), bytes.size.toLong())
            }
            player = PlaybackCoordinator(scope, engine, { _, _ -> SourceResolution.Authorized(location) },
                { catalog }, { true })
            player.foreground()
            player.select(track, listOf(track.id))
        }
    }

    @After fun close() {
        compose.runOnIdle {
            if (::player.isInitialized) player.background()
            scope.cancel()
        }
    }

    @Test fun realDecoderAdvancesPausesAndSeeksWhilePaused() {
        start(silentWav())
        compose.waitUntil(10000) { player.state.value.transport.isPlaying }
        compose.waitUntil(4000) { compose.runOnIdle { player.position() >= 150 } }
        compose.runOnIdle {
            assertTrue(player.state.value.transport.canSeek)
            player.toggle()
            player.seek(3000)
        }
        compose.waitUntil(5000) { compose.runOnIdle { player.position() in 2900L..3100L } }
        compose.runOnIdle {
            assertFalse(player.state.value.transport.isPlaying)
            player.seek(5700)
            player.toggle()
        }
        compose.waitUntil(5000) { player.state.value.transport.status == PlaybackStatus.ENDED }
    }

    @Test fun miniPlayerControlsTheRealDecoder() {
        start(silentWav())
        compose.setContent {
            PrivateMusicTheme(false, AccentColor.RED) {
                CompositionLocalProvider(LocalPlayback provides player) {
                    GlassMiniPlayer(track, {}, Modifier.requiredWidth(320.dp))
                }
            }
        }
        compose.waitUntil(10000) { player.state.value.transport.isPlaying }
        compose.onNodeWithContentDescription("Pause").assertIsEnabled().performClick()
        compose.onNodeWithContentDescription("Play").assertIsEnabled().performClick()
        compose.waitUntil(5000) { player.state.value.transport.isPlaying }
    }

    @Test fun badInputStopsWithoutAdvancing() {
        start(ByteArray(1024))
        compose.waitUntil(10000) { player.state.value.transport.status == PlaybackStatus.FAILED }
        assertFalse(player.state.value.transport.isPlaying)
        assertTrue(player.state.value.transport.failure in
            setOf(PlaybackFailure.UNSUPPORTED, PlaybackFailure.MALFORMED, PlaybackFailure.UNREADABLE))
    }

    @Test fun releaseDuringPreparationRequiresExplicitRestart() {
        start(silentWav())
        compose.runOnIdle {
            player.background()
            player.foreground()
            assertFalse(player.state.value.transport.playWhenReady)
            player.toggle()
        }
        compose.waitUntil(10000) { player.state.value.transport.isPlaying }
    }

    // Six seconds of zero-valued PCM for transport timing, with no assets or music.
    private fun silentWav(): ByteArray {
        val size = 8000 * 2 * 6
        return ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + size)
            put("WAVEfmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(8000)
            putInt(16000)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(size)
        }.array()
    }
}
