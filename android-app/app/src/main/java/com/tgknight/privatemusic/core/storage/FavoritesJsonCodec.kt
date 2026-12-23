package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.domain.library.Favorite
import java.util.Collections

internal object FavoritesJsonCodec : DocumentCodec<Favorite> {
    private const val MAX_FAVORITES = 50_000

    override fun decode(bytes: ByteArray): JsonDocument<Favorite> {
        val envelope = strictReader(bytes).envelope("favorites", maxVersion = 1)
        val entries = ArrayList<Favorite>()
        val ids = HashSet<String>()
        with(envelope.payload) {
            expect('[')
            if (!take(']')) {
                do {
                    if (entries.size >= MAX_FAVORITES) limit()
                    val fields = fields()
                    if (fields.keys.any { it != "trackId" && it != "addedAtEpochMs" }) unsupported()
                    val id = fields["trackId"]?.fieldString() ?: invalid()
                    if (id.isBlank() || !ids.add(id)) invalid()
                    entries.add(Favorite(id, fields["addedAtEpochMs"]?.number() ?: invalid()))
                } while (take(','))
                expect(']')
            }
            end()
        }
        return JsonDocument(envelope.revision, Collections.unmodifiableList(entries))
    }

    override fun encode(document: JsonDocument<Favorite>): ByteArray {
        if (document.entries.size > MAX_FAVORITES) limit()
        val json = buildString {
            append("{\"schemaVersion\":1,\"revision\":").append(document.revision).append(",\"favorites\":[")
            document.entries.forEachIndexed { index, favorite ->
                if (index > 0) append(',')
                append("{\"trackId\":").quoted(favorite.trackId)
                append(",\"addedAtEpochMs\":").append(favorite.addedAtEpochMs).append('}')
            }
            append("]}")
        }
        return json.toByteArray(Charsets.UTF_8).also { if (it.size > MAX_DOCUMENT_BYTES) limit() }
    }
}

internal class JsonFavoritesDataSource(files: StorageFiles) :
    AtomicJsonDocumentStore<Favorite>(files, StorageDocumentSpec.FAVORITES, FavoritesJsonCodec)
