package com.tgknight.privatemusic.data.library

import com.tgknight.privatemusic.core.model.TrackAvailability
import com.tgknight.privatemusic.core.storage.MAX_TRACKS
import com.tgknight.privatemusic.core.storage.fail
import com.tgknight.privatemusic.data.local.Discovered
import com.tgknight.privatemusic.domain.library.CatalogEntry
import com.tgknight.privatemusic.domain.library.CatalogSnapshot
import com.tgknight.privatemusic.domain.library.Location
import com.tgknight.privatemusic.domain.library.MusicSource
import com.tgknight.privatemusic.domain.library.StorageProblem
import com.tgknight.privatemusic.domain.library.TrackAlias

// A MediaStore Files item and an Audio item can be two views of the same row.
// The volume is part of its identity. Never join on a bare numeric ID.
private val mediaRow = Regex("content://media/([^/]+)/(?:file|audio/media)/([0-9]+)")
internal fun Location.rowKey(): String {
    val match = mediaRow.matchEntire(identity) ?: return identity
    val (volume, id) = match.destructured
    if (volume == "external") return identity
    return "media:$volume:$id"
}

internal fun Location.sameRecording(other: Location): Boolean {
    val sample = stamp.substringAfter('|')
    if (sample.isEmpty() || sample != other.stamp.substringAfter('|')) return false
    val bytes = stamp.substringBefore(':').toLongOrNull()
    val otherBytes = other.stamp.substringBefore(':').toLongOrNull()
    if (bytes != null && otherBytes != null && bytes != otherBytes) return false
    if (fileKey.isNotEmpty() && other.fileKey.isNotEmpty() && fileKey == other.fileKey) return true
    if (identity.isBlank() || rowKey() != other.rowKey()) return false
    return uri == other.uri || fileKey.isEmpty() || other.fileKey.isEmpty()
}

internal fun Location.refreshAccess(
    denied: TrackAvailability?,
    possibleOverlap: Boolean,
    verify: (Location) -> Location
): Location = when {
    status == TrackAvailability.UNVERIFIED -> this
    denied != null -> copy(status = denied)
    status == TrackAvailability.PERMISSION_REQUIRED || status == TrackAvailability.STORAGE_UNAVAILABLE ||
        (fileKey.isEmpty() && possibleOverlap) -> verify(this)
    else -> this
}

// Collapse only confirmed aliases. Retain the first imported row, including its
// artwork revision and tags. Old IDs remain addressable in the same transaction.
internal fun CatalogSnapshot.repairDuplicates(): CatalogSnapshot {
    val owners = mutableMapOf<String, Int>()
    val kept = ArrayList<CatalogEntry>()
    fun keys(link: Location) = listOfNotNull(
        link.rowKey().takeIf { it.isNotBlank() },
        link.fileKey.takeIf { it.isNotEmpty() }?.let { "file:$it" }
    )
    for (row in entries) {
        val links = row.locations.filter { it.status != TrackAvailability.UNVERIFIED }
        val matches = links.flatMap { keys(it).mapNotNull(owners::get) }.distinct().filter { index ->
            kept[index].locations.any { old ->
                old.status != TrackAvailability.UNVERIFIED && links.any(old::sameRecording)
            }
        }
        val owner = matches.singleOrNull()
        if (owner == null) {
            for (link in links) for (key in keys(link)) owners.putIfAbsent(key, kept.size)
            kept.add(row)
            continue
        }
        val original = kept[owner]
        val alias = TrackAlias(row.track.copy(availability = TrackAvailability.AVAILABLE), row.mime)
        kept[owner] = original.copy(aliases = original.aliases + alias + row.aliases)
            .withLocations(original.locations + row.locations)
        for (link in links) for (key in keys(link)) owners[key] = owner
    }
    return if (kept.size == entries.size) this else copy(entries = kept)
}

internal data class Scan(
    val source: MusicSource,
    val found: List<Discovered>,
    val failures: Map<String, TrackAvailability> = emptyMap(),
    val complete: Boolean = true
)

// A scan never edits playlists or favorites. Partial enumeration cannot establish absence.
internal fun CatalogSnapshot.reconcile(
    scans: List<Scan>,
    relink: CatalogEntry? = null,
    missingStatus: (Location) -> TrackAvailability = { TrackAvailability.MISSING }
): CatalogSnapshot {
    val rows = entries.toMutableList()
    val direct = mutableMapOf<String, Int>()
    val keys = mutableMapOf<String, Int>()
    val files = mutableMapOf<String, Int>()
    val sourcesNow = sources.toMutableSet()
    fun register(link: Location, index: Int) {
        direct[link.uri] = index
        keys[link.rowKey()] = index
        if (link.fileKey.isNotEmpty()) files[link.fileKey] = index
    }
    rows.forEachIndexed { i, row -> row.locations.forEach { register(it, i) } }
    val target = if (relink == null) -1 else rows.indexOf(relink).also {
        if (it < 0 || relink.accessible.isNotEmpty() || scans.singleOrNull()?.found?.size != 1)
            fail(StorageProblem.CONFLICT)
    }
    val results = scans.associateBy(Scan::source)
    val seen = HashSet<Pair<MusicSource, String>>()
    for (scan in scans) {
        if (scan.found.isNotEmpty() || scan.failures.isEmpty()) sourcesNow.add(scan.source)
        for (hit in scan.found) {
            val link = hit.link
            if (!seen.add(link.source to link.uri)) continue
            val exact = direct[link.uri]
            val equivalent = keys[link.rowKey()] ?: files[link.fileKey]
            // A revalidated URI may now identify an existing second row. Keep the
            // exact owner until both rows can be reconciled atomically below.
            if (exact != null && equivalent != null && exact != equivalent &&
                rows[equivalent].locations.none { it.sameRecording(link) }) fail(StorageProblem.CONFLICT)
            val owner = exact ?: equivalent
            if (target >= 0 && owner != null && owner != target) fail(StorageProblem.CONFLICT)
            val index = if (target >= 0) target else owner
            if (index == null) {
                if (rows.size >= MAX_TRACKS) fail(StorageProblem.LIMIT)
                register(link, rows.size)
                rows.add(CatalogEntry(hit.track, hit.mime, listOf(link)))
                continue
            }
            val old = rows[index]
            val prior = old.locations.firstOrNull { it.source == link.source && it.uri == link.uri } ?:
                old.locations.firstOrNull { it.uri == link.uri } ?:
                old.locations.firstOrNull { it.sameRecording(link) }
            // Never silently reassign a recycled row/document ID to an unrelated recording.
            if (target < 0 && (prior == null || !prior.sameRecording(link))) {
                if (prior == null) fail(StorageProblem.CONFLICT)
                rows[index] = old.withLocations(old.locations.map {
                    if (it == prior) it.copy(status = TrackAvailability.UNVERIFIED) else it
                })
                continue
            }
            val locations = if (target >= 0) listOf(link) else old.locations.toMutableList().apply {
                val same = indexOfFirst { it.source == link.source && (it.uri == link.uri || it.sameRecording(link)) }
                if (same >= 0) set(same, link) else add(link)
            }
            val primary = old.locations.firstOrNull()
            val replaceMetadata = target >= 0 || (primary?.source == link.source && primary.stamp != link.stamp)
            val updated = if (replaceMetadata) old.copy(
                track = hit.track.copy(id = old.track.id, importedAt = old.track.importedAt,
                    artworkRevision = old.track.artworkRevision + 1),
                mime = hit.mime
            ) else old
            rows[index] = updated.withLocations(locations)
            register(link, index)
        }
    }
    val merged = rows.map { row ->
        row.withLocations(row.locations.map { link ->
            val scan = results[link.source]
            val failure = scan?.failures?.get(link.uri)
            when {
                failure != null -> link.copy(status = failure)
                scan == null || !scan.complete || (link.source to link.uri) in seen -> link
                else -> link.copy(status = missingStatus(link))
            }
        })
    }
    return CatalogSnapshot(sourcesNow.toList(), merged).repairDuplicates()
}

internal fun CatalogSnapshot.disconnect(source: MusicSource) = CatalogSnapshot(
    sources - source, entries.map { row -> row.withLocations(row.locations.filterNot { it.source == source }) }
)
