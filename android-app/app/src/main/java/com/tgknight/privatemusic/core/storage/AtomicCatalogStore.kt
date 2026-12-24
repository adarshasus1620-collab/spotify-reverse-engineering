package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.model.TrackAvailability
import com.tgknight.privatemusic.core.model.TrackOrigin
import com.tgknight.privatemusic.domain.library.CatalogEntry
import com.tgknight.privatemusic.domain.library.CatalogSnapshot
import com.tgknight.privatemusic.domain.library.Location
import com.tgknight.privatemusic.domain.library.MusicCatalogRepository
import com.tgknight.privatemusic.domain.library.MusicSource
import com.tgknight.privatemusic.domain.library.SourceKind
import com.tgknight.privatemusic.domain.library.StorageProblem
import com.tgknight.privatemusic.domain.library.TrackAlias
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal const val MAX_TRACKS = 10_000
private const val MAX_SOURCES = 512
private const val MAX_BYTES = 12 * 1024 * 1024
private const val PAGE = 250
private val spec = StorageDocumentSpec.CATALOG

internal class AtomicCatalogStore(private val files: StorageFiles) : MusicCatalogRepository {
    private val codec = CatalogCodec(files)
    private val store = AtomicJsonDocumentStore(files, spec, codec)
    private val lock = Mutex()
    override val state get() = store.state

    override suspend fun load(confirm: Boolean) = lock.withLock { store.load(confirm) }

    override suspend fun update(transform: (CatalogSnapshot) -> CatalogSnapshot) = withContext(Dispatchers.IO) {
        lock.withLock {
            // Collection and segment creation share the same owner as manifest publication.
            if (state.value is com.tgknight.privatemusic.domain.library.DocumentState.Ready) collectUnreferenced()
            store.mutate { listOf(transform(it.singleOrNull() ?: CatalogSnapshot())) }
        }
    }

    private fun collectUnreferenced() {
        val names = files.names().filter(spec::owns)
        val protected = mutableSetOf<String>()
        for (name in names) {
            if (!name.startsWith(spec.primary)) continue
            try {
                protected.addAll(codec.pages(files.read(name) ?: return))
            } catch (_: IOException) {
                // Never guess reachability through an unreadable manifest.
                if (names.size > 256) fail(StorageProblem.LIMIT)
                return
            }
        }
        for (name in names) {
            if (StorageDocumentSpec.segmentStage.matches(name) ||
                (StorageDocumentSpec.segmentName.matches(name) && name !in protected)
            ) {
                if (!files.discardSegment(name) && names.size > 256) fail(StorageProblem.LIMIT)
            }
        }
    }
}

private fun JsonCursor.record(vararg keys: String): Map<String, JsonCursor> {
    val fields = fields()
    if (fields.keys.any { it !in keys }) unsupported()
    if (fields.size != keys.size) invalid()
    return fields
}

private fun <T> JsonCursor.array(max: Int, read: JsonCursor.() -> T): List<T> {
    val values = ArrayList<T>()
    expect('[')
    if (!take(']')) {
        do {
            if (values.size >= max) limit()
            values.add(read())
        } while (take(','))
        expect(']')
    }
    end()
    return values
}

private fun Map<String, JsonCursor>.text(key: String) = getValue(key).fieldString()
private fun Map<String, JsonCursor>.long(key: String) = getValue(key).number()
private fun String.contentUri() = takeIf { startsWith("content://") && length > 10 } ?: invalid()

private fun pageName(bytes: ByteArray): String {
    val digits = "0123456789abcdef"
    return buildString {
        append("segment-")
        for (byte in MessageDigest.getInstance("SHA-256").digest(bytes)) {
            append(digits[(byte.toInt() ushr 4) and 15])
            append(digits[byte.toInt() and 15])
        }
        append(".json")
    }
}

// The manifest is the sole commit point. A page is immutable and shared by revisions
// with identical contents. No provider-supplied string is ever used as a path.
private class CatalogCodec(private val files: StorageFiles) : DocumentCodec<CatalogSnapshot> {
    override fun isEmpty(document: JsonDocument<CatalogSnapshot>) = document.entries.single().entries.isEmpty()

    private fun manifest(bytes: ByteArray): Triple<Long, List<MusicSource>, List<String>> {
        val envelope = strictReader(bytes).envelope("catalog", 2)
        val data = envelope.payload.record("sources", "segments")
        envelope.payload.end()
        val sources = data.getValue("sources").array(MAX_SOURCES) {
            val row = record("kind", "root")
            val token = row.text("kind")
            val kind = SourceKind.entries.firstOrNull { it.name == token } ?: unsupported()
            val root = row.text("root")
            if (kind == SourceKind.DEVICE) {
                if (root != "device") invalid()
            } else root.contentUri()
            MusicSource(kind, root)
        }
        val pages = data.getValue("segments").array(MAX_TRACKS / PAGE) {
            string().also { if (!StorageDocumentSpec.segmentName.matches(it)) invalid() }
        }
        if (sources.distinct().size != sources.size || pages.distinct().size != pages.size) invalid()
        return Triple(envelope.revision, sources, pages)
    }

    fun pages(bytes: ByteArray) = manifest(bytes).third

    private fun metadata(row: Map<String, JsonCursor>, ids: MutableSet<String>): TrackAlias {
        val id = row.text("id")
        if (!id.startsWith("local:") || id.length <= 6 || !ids.add(id)) invalid()
        if (ids.size > MAX_TRACKS) limit()
        val tags = row.getValue("tags").record("title", "artist", "album", "duration", "mime")
        row.getValue("tags").end()
        val track = Track(
            id, tags.text("title"), tags.text("artist"), tags.text("album"),
            tags.long("duration"), 0xFF364653, TrackOrigin.LOCAL,
            artworkRevision = row.long("version"), importedAt = row.long("added")
        )
        if (track.title.isBlank()) invalid()
        return TrackAlias(track, tags.text("mime"))
    }

    override fun decode(bytes: ByteArray): JsonDocument<CatalogSnapshot> {
        val (revision, sources, pages) = manifest(bytes)
        val ids = HashSet<String>()
        val refs = HashSet<Pair<MusicSource, String>>()
        var total = 0
        val rows = pages.flatMap { name ->
            val page = files.read(name) ?: invalid()
            total += page.size
            if (total > MAX_BYTES) limit()
            if (pageName(page) != name) invalid()
            val envelope = strictReader(page).envelope("tracks", 2)
            val legacy = envelope.version == 1
            envelope.payload.array(PAGE) {
                val row = if (legacy) record("id", "tags", "added", "version", "locations")
                    else record("id", "tags", "added", "version", "locations", "aliases")
                val song = metadata(row, ids)
                val aliases = row["aliases"]?.array(MAX_TRACKS) {
                    metadata(record("id", "tags", "added", "version"), ids)
                }.orEmpty()
                val links = row.getValue("locations").array(32) {
                    val link = if (legacy) record("source", "uri", "key", "stamp", "status")
                        else record("source", "uri", "key", "stamp", "status", "fileKey")
                    val index = link.long("source")
                    if (index >= sources.size) invalid()
                    val source = sources[index.toInt()]
                    val uri = link.text("uri").contentUri()
                    if (!refs.add(source to uri)) invalid()
                    val status = link.text("status")
                    Location(source, uri, link.text("key"), link.text("stamp"),
                        TrackAvailability.entries.firstOrNull { it.name == status } ?: unsupported(),
                        link["fileKey"]?.fieldString().orEmpty())
                }
                CatalogEntry(song.track, song.mime, links, aliases).withLocations(links)
            }
        }
        return JsonDocument(revision, listOf(CatalogSnapshot(sources, rows)))
    }

    private fun StringBuilder.metadata(track: Track, mime: String) {
        append("{\"id\":").quoted(track.id)
        append(",\"tags\":{\"title\":").quoted(track.title)
        append(",\"artist\":").quoted(track.artist)
        append(",\"album\":").quoted(track.album)
        append(",\"duration\":").append(track.durationMs)
        append(",\"mime\":").quoted(mime)
        append("},\"added\":").append(track.importedAt ?: invalid())
        append(",\"version\":").append(track.artworkRevision)
    }

    override fun encode(document: JsonDocument<CatalogSnapshot>): ByteArray {
        val catalog = document.entries.single()
        if (catalog.sources.size > MAX_SOURCES || catalog.entries.size > MAX_TRACKS) limit()
        val indexes = catalog.sources.withIndex().associate { it.value to it.index }
        var total = 0
        val pages = catalog.entries.chunked(PAGE).map { group ->
            val page = buildString {
                append("{\"schemaVersion\":2,\"revision\":1,\"tracks\":[")
                group.forEachIndexed { index, row ->
                    if (index > 0) append(',')
                    metadata(row.track, row.mime)
                    append(",\"aliases\":[")
                    row.aliases.forEachIndexed { i, alias ->
                        if (i > 0) append(',')
                        metadata(alias.track, alias.mime)
                        append('}')
                    }
                    append("],\"locations\":[")
                    row.locations.forEachIndexed { i, link ->
                        if (i > 0) append(',')
                        append("{\"source\":").append(indexes[link.source] ?: invalid())
                        append(",\"uri\":").quoted(link.uri)
                        append(",\"key\":").quoted(link.identity)
                        append(",\"stamp\":").quoted(link.stamp)
                        append(",\"fileKey\":").quoted(link.fileKey)
                        append(",\"status\":").quoted(link.status.name)
                        append('}')
                    }
                    append("]}")
                }
                append("]}")
            }.toByteArray()
            total += page.size
            if (total > MAX_BYTES || page.size > MAX_DOCUMENT_BYTES) limit()
            val name = pageName(page)
            val existing = files.read(name)
            if (existing == null) {
                val stage = "segment-" + UUID.randomUUID() + ".tmp"
                files.createSynced(stage, page)
                if (!page.contentEquals(files.read(stage))) fail(StorageProblem.WRITE_FAILED)
                files.replace(stage, name)
            } else if (!page.contentEquals(existing)) fail(StorageProblem.CORRUPT)
            name
        }
        files.syncDirectory()
        return buildString {
            append("{\"schemaVersion\":2,\"revision\":").append(document.revision)
            append(",\"catalog\":{\"sources\":[")
            catalog.sources.forEachIndexed { i, source ->
                if (i > 0) append(',')
                append("{\"kind\":").quoted(source.kind.name)
                append(",\"root\":").quoted(source.root)
                append('}')
            }
            append("],\"segments\":[")
            pages.forEachIndexed { i, name ->
                if (i > 0) append(',')
                quoted(name)
            }
            append("]}}")
        }.toByteArray()
    }
}
