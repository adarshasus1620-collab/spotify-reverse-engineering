package com.tgknight.privatemusic.core.storage

import android.content.Context
import com.tgknight.privatemusic.core.model.Playlist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.io.File

class JsonPlaylistDataSource(context: Context) {
    // The first filesDir lookup can create a directory. Keep it on the IO dispatcher.
    private val app = context.applicationContext
    private val file by lazy { File(app.filesDir, "playlists.json") }

    suspend fun read(): List<Playlist> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        try {
            val json = JSONArray(file.readText())
            buildList {
                for (index in 0 until json.length()) {
                    val item = json.getJSONObject(index)
                    val trackIds = item.getJSONArray("trackIds")
                    add(
                        Playlist(
                            id = item.getString("id"),
                            name = item.getString("name"),
                            trackIds = List(trackIds.length()) { trackIds.getString(it) },
                            createdAtEpochMs = item.getLong("createdAtEpochMs")
                        )
                    )
                }
            }
        } catch (exception: JSONException) {
            throw IOException("Stored playlist file is invalid", exception)
        }
    }

    suspend fun write(playlists: List<Playlist>) = withContext(Dispatchers.IO) {
        val json = JSONArray()
        playlists.forEach { playlist ->
            json.put(
                JSONObject()
                    .put("id", playlist.id)
                    .put("name", playlist.name)
                    .put("trackIds", JSONArray(playlist.trackIds))
                    .put("createdAtEpochMs", playlist.createdAtEpochMs)
            )
        }
        val temporaryFile = File(file.parentFile, "${file.name}.tmp")
        temporaryFile.writeText(json.toString())
        if (!temporaryFile.renameTo(file)) {
            temporaryFile.copyTo(file, overwrite = true)
            temporaryFile.delete()
        }
    }
}
