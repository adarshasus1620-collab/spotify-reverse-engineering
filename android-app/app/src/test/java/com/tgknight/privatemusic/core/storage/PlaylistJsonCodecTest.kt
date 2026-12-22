package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.core.model.Playlist
import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

internal val legacy = """
    [
        {"id":"p2","name":"夜 🎧","trackIds":["preview-3","unknown","unknown"],"createdAtEpochMs":42},
        {"name":"Other","trackIds":[],"createdAtEpochMs":0,"id":"p1"}
    ]
""".trimIndent().toByteArray()

class PlaylistJsonCodecTest {
    private fun rejected(text: String, reason: StorageProblem = StorageProblem.CORRUPT) {
        val error = assertThrows(StorageException::class.java) { PlaylistJsonCodec.decode(text.toByteArray()) }
        assertEquals(reason, error.problem)
    }

    @Test
    fun legacyImportIsLosslessAndRepeatedVersionedDecodingIsStable() {
        val source = PlaylistJsonCodec.decode(legacy)
        assertEquals(0L, source.revision)
        assertEquals(listOf(
            Playlist("p2", "夜 🎧", listOf("preview-3", "unknown", "unknown"), 42L),
            Playlist("p1", "Other", emptyList(), 0L)
        ), source.playlists)
        val migrated = source.copy(revision = 1)
        val first = PlaylistJsonCodec.encode(migrated)
        assertEquals(migrated, PlaylistJsonCodec.decode(first))
        assertEquals(first.toList(), PlaylistJsonCodec.encode(PlaylistJsonCodec.decode(first)).toList())
    }

    @Test
    fun quotesControlsDelimitersAndEscapedSurrogatePairsRoundTrip() {
        val document = PlaylistDocument(12, listOf(Playlist(
            "source:abc", "a\"b\\c\nd", listOf("one},{[", "\t\b\r\u000c\u0000", "😀"), Long.MAX_VALUE
        )))
        assertEquals(document, PlaylistJsonCodec.decode(PlaylistJsonCodec.encode(document)))
        val escaped = String(legacy, Charsets.UTF_8).replace("🎧", "\\ud83c\\udfa7")
        assertEquals(PlaylistJsonCodec.decode(legacy), PlaylistJsonCodec.decode(escaped.toByteArray()))
    }

    @Test
    fun rejectsMalformedUtf8InvalidEscapesAndTrailingData() {
        assertThrows(StorageException::class.java) { PlaylistJsonCodec.decode(byteArrayOf(0xc3.toByte(), 40)) }
        for (text in listOf("", " ", "[", "[null]", "[{},]", "[]x", "[] []", "[/*comment*/]", "[1]")) {
            rejected(text)
        }
        val source = String(legacy, Charsets.UTF_8)
        for (replacement in listOf("\\ud800", "\\udc00", "\\uZZ00", "\\x14", "\n")) {
            rejected(source.replace("Other", replacement))
        }
    }

    @Test
    fun refusesCoercionDuplicateIdsInvalidNamesAndInvalidTimestamps() {
        val source = String(legacy, Charsets.UTF_8)
        for (id in listOf("1", "true", "null", "\" \"", "\"p2\"")) rejected(source.replace("\"p1\"", id))
        for (timestamp in listOf("01", "1e3", "-1", "1.5", "\"42\"", "9223372036854775808")) {
            rejected(source.replace("42", timestamp))
        }
        rejected(source.replace("Other", "a".repeat(41)))
        rejected(source.replace("\"p1\"", "\"p1\",\"id\":\"another\""))
        rejected(source.replace("\"preview-3\"", "null"))
        rejected(source.replace("\"trackIds\":[],", ""))
        rejected(source.replace("\"unknown\"", "\"\""))
    }

    @Test
    fun envelopeOrderingAndUnknownVersionsAreHandledExplicitly() {
        val valid = """{"playlists":[],"revision":7,"schemaVersion":1}"""
        assertEquals(7L, PlaylistJsonCodec.decode(valid.toByteArray()).revision)
        rejected(valid.replace(":7", ":0"))
        rejected(valid.replace(":1", ":2"), StorageProblem.UNSUPPORTED)
        rejected("""{"playlists":{"changed":true},"schemaVersion":42}""", StorageProblem.UNSUPPORTED)
        rejected(valid.replace("[]", "[],\"extra\":1"), StorageProblem.UNSUPPORTED)
        rejected(valid.replace(":7", ":7,\"revision\":8"))
        rejected(valid.replace(":1", ":\"1\""), StorageProblem.UNSUPPORTED)
    }

    @Test
    fun oversizedInputAndExcessNestingFailClosed() {
        rejected(" ".repeat(MAX_DOCUMENT_BYTES + 1), StorageProblem.LIMIT)
        rejected("""{"playlists":[[[[[[[[[[[]]]]]]]]]]],"schemaVersion":1}""", StorageProblem.LIMIT)
        rejected(String(legacy, Charsets.UTF_8).replace("Other", "x".repeat(4097)), StorageProblem.LIMIT)
    }
}
