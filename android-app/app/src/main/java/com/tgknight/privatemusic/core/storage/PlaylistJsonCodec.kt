package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.domain.library.PlaylistRules
import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.util.Collections

internal const val MAX_DOCUMENT_BYTES = 4 * 1024 * 1024
private const val MAX_PLAYLISTS = 10_000
private const val MAX_REFERENCES = 150_000
private const val MAX_FIELD = 4096

// Revision zero is exclusively the in-memory representation of the legacy array.
internal data class PlaylistDocument(val revision: Long, val playlists: List<Playlist>)

private fun invalid(): Nothing = throw StorageException(StorageProblem.CORRUPT)
private fun limit(): Nothing = throw StorageException(StorageProblem.LIMIT)
private fun unsupported(): Nothing = throw StorageException(StorageProblem.UNSUPPORTED)

internal object PlaylistJsonCodec {
    fun decode(bytes: ByteArray): PlaylistDocument {
        if (bytes.size > MAX_DOCUMENT_BYTES) limit()
        val text = try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            invalid()
        }
        val reader = Cursor(text)
        val result = if (reader.peek() == '[') {
            PlaylistDocument(0, reader.playlists())
        } else {
            // Identify the version before interpreting any payload, regardless of key order.
            val fields = reader.fields()
            if ("schemaVersion" !in fields) unsupported()
            if (fields.keys.any { it != "schemaVersion" && it != "revision" && it != "playlists" }) unsupported()
            val revision = fields["revision"]?.number() ?: invalid()
            if (revision < 1) invalid()
            val payload = fields["playlists"] ?: invalid()
            val playlists = payload.playlists()
            payload.end()
            PlaylistDocument(revision, playlists)
        }
        reader.end()
        return result
    }

    fun encode(document: PlaylistDocument): ByteArray {
        if (document.revision < 1 || document.playlists.size > MAX_PLAYLISTS) limit()
        val out = StringBuilder()
        out.append("{\"schemaVersion\":1,\"revision\":").append(document.revision).append(",\"playlists\":[")
        var count = 0
        document.playlists.forEachIndexed { index, playlist ->
            if (index > 0) out.append(',')
            out.append("{\"id\":").quoted(playlist.id)
            out.append(",\"name\":").quoted(playlist.name)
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

    private fun StringBuilder.quoted(value: String) {
        if (value.length > MAX_FIELD || length > MAX_DOCUMENT_BYTES) limit()
        append('"')
        for (c in value) {
            when {
                c == '"' || c == '\\' -> append('\\').append(c)
                c < ' ' -> append("\\u").append(c.code.toString(16).padStart(4, '0'))
                else -> append(c)
            }
        }
        append('"')
    }
}

// Small, schema-specific JSON grammar shared by Android and the JVM. No
// coercion, recursive tree building, comments, replacement characters or trailing tokens.
private class Cursor(private val text: String, private var index: Int = 0, private val stop: Int = text.length) {
    private fun next(): Char = if (index < stop) text[index++] else invalid()

    fun peek(): Char? {
        while (index < stop && text[index] in " \r\n\t") index++
        return if (index < stop) text[index] else null
    }

    fun end() {
        if (peek() != null) invalid()
    }

    private fun take(c: Char): Boolean {
        if (peek() != c) return false
        index++
        return true
    }

    private fun expect(c: Char) {
        if (!take(c)) invalid()
    }

    private fun string(): String {
        expect('"')
        val value = StringBuilder()
        var needsLow = false
        while (true) {
            val raw = next()
            if (raw == '"') break
            if (raw < ' ') invalid()
            val c = if (raw != '\\') raw else when (val esc = next()) {
                '"', '/', '\\' -> esc
                'n' -> '\n'
                'b' -> '\b'
                'r' -> '\r'
                't' -> '\t'
                'f' -> '\u000c'
                'u' -> {
                    var code = 0
                    repeat(4) {
                        val hex = next()
                        if (hex !in "0123456789abcdefABCDEF") invalid()
                        code = code * 16 + hex.digitToInt(16)
                    }
                    code.toChar()
                }
                else -> invalid()
            }
            if (needsLow != c.isLowSurrogate()) invalid()
            needsLow = c.isHighSurrogate()
            if (value.length >= MAX_FIELD) limit()
            value.append(c)
        }
        if (needsLow) invalid()
        return value.toString()
    }

    private fun fieldString(): String = string().also { end() }

    fun number(): Long {
        peek()
        val start = index
        while (index < stop && text[index] in '0'..'9') {
            if (index - start == 19) invalid()
            index++
        }
        val digits = text.substring(start, index)
        end()
        if (digits.isEmpty() || (digits.length > 1 && digits.first() == '0')) invalid()
        return digits.toLongOrNull() ?: invalid()
    }

    fun isVersionOne(): Boolean = take('1') && peek() == null

    // Slice object values first. Every accepted slice is consumed by a typed reader.
    // This lets a future envelope protect its payload even if its shape has changed.
    fun fields(): Map<String, Cursor> {
        expect('{')
        val result = mutableMapOf<String, Cursor>()
        if (take('}')) return result
        do {
            val key = string()
            if (key in result) invalid()
            if (result.size >= 8) unsupported()
            expect(':')
            val start = index
            var depth = 0
            while (index < stop) {
                val c = text[index]
                if (depth == 0 && (c == ',' || c == '}')) break
                index++
                when (c) {
                    '"' -> {
                        while (true) {
                            when (next()) {
                                '\\' -> next()
                                '"' -> break
                            }
                        }
                    }
                    '[', '{' -> if (++depth > 8) limit()
                    ']', '}' -> if (--depth < 0) invalid()
                }
            }
            val field = Cursor(text, start, index)
            if (key == "schemaVersion" && !field.isVersionOne()) unsupported()
            result[key] = field
        } while (take(','))
        expect('}')
        return result
    }

    fun playlists(): List<Playlist> {
        val result = ArrayList<Playlist>()
        val ids = HashSet<String>()
        var count = 0
        expect('[')
        if (!take(']')) {
            do {
                if (result.size >= MAX_PLAYLISTS) limit()
                val fields = fields()
                if (fields.keys.any { it !in playlistKeys }) unsupported()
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
                result.add(Playlist(id, name, Collections.unmodifiableList(references), created))
            } while (take(','))
            expect(']')
        }
        return Collections.unmodifiableList(result)
    }

    companion object {
        private val playlistKeys = setOf("id", "name", "createdAtEpochMs", "trackIds")
    }
}
