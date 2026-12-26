package com.tgknight.privatemusic.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tgknight.privatemusic.domain.player.PlaybackCheckpoint
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.resumeDataStore by preferencesDataStore(name = "playback_resume")
private val versionKey = intPreferencesKey("version")
private val trackKey = stringPreferencesKey("track_id")
private val positionKey = longPreferencesKey("position_ms")
private const val VERSION = 1

internal fun Preferences.playbackCheckpoint(): PlaybackCheckpoint? {
    val fields = asMap()
    if (fields.isEmpty()) return null
    if (fields[versionKey] != VERSION) throw IOException("Unsupported playback checkpoint")
    return PlaybackCheckpoint.from(fields[trackKey] as? String, fields[positionKey] as? Long)
        ?: throw IOException("Invalid playback checkpoint")
}

/**
 * One writer per application. A lifecycle save survives cancellation of the activity ViewModel.
 * At most one newer selection waits behind a write. Always write the ID and position together.
 */
internal class PlaybackCheckpointStore(
    private val store: DataStore<Preferences>,
    scope: CoroutineScope
) {
    constructor(context: Context) : this(
        context.applicationContext.resumeDataStore, CoroutineScope(SupervisorJob() + Dispatchers.IO)
    )

    private val updates = Channel<PlaybackCheckpoint>(Channel.CONFLATED)
    private val failed = MutableStateFlow(false)
    val writeFailed = failed.asStateFlow()
    @Volatile private var latest: PlaybackCheckpoint? = null

    init {
        scope.launch {
            var committed: PlaybackCheckpoint? = null
            for (point in updates) {
                if (point == committed) {
                    failed.value = false
                    continue
                }
                try {
                    store.edit { fields ->
                        if (fields.asMap().isNotEmpty() && fields.asMap()[versionKey] != VERSION) {
                            throw IOException("Unsupported playback checkpoint")
                        }
                        fields[versionKey] = VERSION
                        fields[trackKey] = point.trackId
                        fields[positionKey] = point.positionMs
                    }
                    committed = point
                    failed.value = false
                } catch (_: IOException) {
                    failed.value = true
                }
            }
        }
    }

    suspend fun read(): PlaybackCheckpoint? {
        // Reopening an activity in the same process may race the last onStop write.
        latest?.let { return it }
        val fields = store.data.first()
        return latest ?: fields.playbackCheckpoint()
    }

    fun save(point: PlaybackCheckpoint) {
        latest = point
        updates.trySend(point)
    }
}
