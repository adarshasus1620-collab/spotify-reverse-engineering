package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.domain.library.PlaylistRules
import java.util.Collections

private const val MAX_PLAYLISTS = 10_000
private const val MAX_REFERENCES = 150_000

// Revision zero is exclusively the in-memory representation of the legacy array.
internal typealias PlaylistDocument = JsonDocument<Playlist>

internal object PlaylistJsonCodec : DocumentCodec<Playlist> {
    override fun decode(bytes: ByteArray): PlaylistDocument {
        val reader = strictReader(bytes)
        val result = if (reader.peek() == '[') {
            PlaylistDocument(0, reader.playlists())
        } else {
            val envelope = reader.envelope("playlists", maxVersion = 2)
            val playlists = envelope.payload.playlists(envelope.version)
            envelope.payload.end()
            PlaylistDocument(envelope.revision, playlists)
        }
        reader.end()
        return result
    }

    override fun encode(document: PlaylistDocument): ByteArray {
        if (document.revision < 1 || document.entries.size > MAX_PLAYLISTS) limit()
        val out = StringBuilder()
        out.append("{\"schemaVersion\":2,\"revision\":").append(document.revision).append(",\"playlists\":[")
        var count = 0
        document.entries.forEachIndexed { index, playlist ->
            if (index > 0) out.append(',')
            out.append("{\"id\":").quoted(playlist.id)
            out.append(",\"name\":").quoted(playlist.name)
            if (playlist.description.isNotEmpty()) out.append(",\"description\":").quoted(playlist.description)
            out.append(",\"createdAtEpochMs\":").append(playlist.createdAtEpochMs)
            out.append(",\"trackIds\":[")
            playlist.trackIds.forEachIndexed { i, id ->
                if (++count > MAX_REFERENCES) limit()
                if (i > 0) out.append(',')
                out.quoted(id)
            }
            out.append("]}")
        }
        out.append("]}")
        val bytes = out.toString().toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_DOCUMENT_BYTES) limit()
        return bytes
    }

    private fun JsonCursor.playlists(version: Int = 0): List<Playlist> {
        val result = ArrayList<Playlist>()
        val ids = HashSet<String>()
        var count = 0
        expect('[')
        if (!take(']')) {
            do {
                if (result.size >= MAX_PLAYLISTS) limit()
                val fields = fields()
                if (fields.keys.any { it !in playlistKeys && !(version == 2 && it == "description") }) unsupported()
                val description = fields["description"]?.fieldString().orEmpty()
                if (description.length > PlaylistRules.MAX_DESCRIPTION_LENGTH) limit()
                val id = fields["id"]?.fieldString() ?: invalid()
                val name = fields["name"]?.fieldString() ?: invalid()
                if (id.isBlank() || !ids.add(id) || name.isBlank() || name.length > PlaylistRules.MAX_NAME_LENGTH) invalid()
                val created = fields["createdAtEpochMs"]?.number() ?: invalid()
                val tracks = fields["trackIds"] ?: invalid()
                val references = ArrayList<String>()
                tracks.expect('[')
                if (!tracks.take(']')) {
                    do {
                        if (++count > MAX_REFERENCES) limit()
                        val reference = tracks.string()
                        if (reference.isBlank()) invalid()
                        references.add(reference)
                    } while (tracks.take(','))
                    tracks.expect(']')
                }
                tracks.end()
                result.add(Playlist(id, name, Collections.unmodifiableList(references), created, description))
            } while (take(','))
            expect(']')
        }
        return Collections.unmodifiableList(result)
    }

    private val playlistKeys = setOf("id", "name", "createdAtEpochMs", "trackIds")
}
