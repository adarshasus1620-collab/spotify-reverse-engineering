package com.tgknight.privatemusic.data.library

import android.content.Context
import androidx.core.net.toUri
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.model.TrackAvailability
import com.tgknight.privatemusic.core.storage.MAX_TRACKS
import com.tgknight.privatemusic.core.storage.fail
import com.tgknight.privatemusic.data.local.*
import com.tgknight.privatemusic.domain.library.*
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class ImportProgress(
    val message: Int = 0,
    val examined: Int = 0,
    val imported: Int = 0,
    val existing: Int = 0,
    val failed: Int = 0,
    val busy: Boolean = false
)

// Count committed IDs touched by this run. Overlapping sources can return the
// same recording, and unrelated unavailable entries belong to earlier scans.
internal fun scanResult(before: CatalogSnapshot, after: CatalogSnapshot, scans: List<Scan>): ImportProgress {
    val hits = scans.flatMap { it.found }.mapTo(hashSetOf()) { it.link }
    var imported = 0
    var existing = 0
    for (entry in after.entries) {
        val remaining = hits.size
        entry.locations.forEach { hits.remove(it) }
        if (hits.size == remaining) continue
        if (entry.track.id in before.byId) existing++ else imported++
    }
    val failed = hits.size + scans.sumOf { if (it.complete) it.failures.size else 1 }
    return ImportProgress(
        message = when {
            failed > 0 -> R.string.import_partial
            imported + existing == 0 -> R.string.import_empty
            else -> R.string.import_finished
        },
        imported = imported, existing = existing, failed = failed
    )
}

// One writer across activity recreation. Provider traversal never holds the storage mutex.
internal class MusicImportCoordinator(private val app: Context, private val repo: MusicCatalogRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val resolver get() = app.contentResolver
    private val progress = MutableStateFlow(ImportProgress())
    val state = progress.asStateFlow()
    private var job: Job? = null
    private var refreshing = false

    private fun snapshot(): CatalogSnapshot {
        val ready = repo.state.value as? DocumentState.Ready ?: fail(StorageProblem.INACCESSIBLE)
        return ready.entries.singleOrNull() ?: CatalogSnapshot()
    }

    @Synchronized
    private fun start(refresh: Boolean = false, action: suspend () -> ImportProgress) {
        val previous = job?.takeUnless { it.isCompleted }
        // A picker result can arrive while onResume is checking grants.
        if (previous != null && (refresh || !refreshing)) return
        refreshing = refresh
        progress.value = ImportProgress(R.string.import_reading, busy = true)
        job = scope.launch {
            progress.value = try {
                previous?.join()
                if (previous != null) progress.value = ImportProgress(R.string.import_reading, busy = true)
                action()
            } catch (c: CancellationException) {
                progress.value = ImportProgress(R.string.import_canceled)
                throw c
            } catch (_: SecurityException) {
                ImportProgress(R.string.import_denied)
            } catch (e: StorageException) {
                ImportProgress(when (e.problem) {
                    StorageProblem.CONFLICT -> R.string.import_conflict
                    StorageProblem.LIMIT -> R.string.import_limit
                    else -> R.string.import_failed
                })
            } catch (_: Exception) {
                ImportProgress(R.string.import_failed)
            }
        }
    }

    @Synchronized fun cancel() { job?.cancel() }
    fun denied() { if (!state.value.busy) progress.value = ImportProgress(R.string.import_denied) }

    fun refresh(retry: Boolean = false, confirm: Boolean = false) {
        val last = progress.value
        if (!retry && repo.state.value is DocumentState.Blocked) return
        start(refresh = true) {
            if (retry || repo.state.value == DocumentState.Loading) repo.load(confirm)
            val current = snapshot()
            val recovered = repo.state.value.visible?.recovered == true
            if (current.entries.isNotEmpty()) {
                val grants = resolver.grants()
                val allowed = app.canScan()
                val mounted = if (allowed) volumes(app) else emptySet()
                // A common prefix only schedules verification. It is never a merge key.
                val possibleOverlap = current.entries.asSequence().flatMap { it.locations.asSequence() }
                    .groupingBy { it.stamp.substringAfter('|') }.eachCount()
                val checked = current.entries.map { entry ->
                    currentCoroutineContext().ensureActive()
                    entry.withLocations(entry.locations.map { link ->
                        val denied = when {
                            link.source.kind != SourceKind.DEVICE ->
                                if (link.source.root !in grants) TrackAvailability.PERMISSION_REQUIRED else null
                            !allowed -> TrackAvailability.PERMISSION_REQUIRED
                            volume(link) !in mounted -> TrackAvailability.STORAGE_UNAVAILABLE
                            else -> null
                        }
                        link.refreshAccess(denied, possibleOverlap.getValue(link.stamp.substringAfter('|')) > 1) {
                            try {
                                app.checkedLocation(it)
                            } catch (c: CancellationException) {
                                throw c
                            } catch (error: Exception) {
                                link.copy(status = issue(error))
                            }
                        }
                    })
                }
                val repaired = current.copy(entries = checked).repairDuplicates()
                if (repaired != current) repo.update {
                    if (it != current) fail(StorageProblem.CONFLICT)
                    repaired
                }
            }
            when {
                recovered -> ImportProgress(R.string.import_recovered)
                retry || last.busy -> ImportProgress()
                else -> last
            }
        }
    }

    fun disconnect(source: MusicSource) = start {
        repo.update { it.disconnect(source) }
        val retained = snapshot().sources.any { it.root == source.root }
        val result = try {
            if (!retained) resolver.release(source)
            R.string.import_removed
        } catch (_: Exception) { R.string.import_release_problem }
        ImportProgress(result)
    }

    fun remove(id: String) = start {
        repo.update { current ->
            val songs = current.entries.map { if (it.track.id == id) it.withLocations(emptyList()) else it }
            current.copy(entries = songs)
        }
        ImportProgress(R.string.import_removed)
    }

    fun scan(sources: List<MusicSource>, relink: CatalogEntry? = null, picked: Boolean = false) = start {
        if (sources.isEmpty() || sources.size > 512) fail(StorageProblem.LIMIT)
        val before = snapshot()
        val held = resolver.grants()
        val retained = mutableListOf<MusicSource>()
        try {
            if (picked) for (source in sources.distinct()) {
                if (source.root !in held) {
                    resolver.retain(source)
                    retained.add(source)
                }
            }
            runScan(sources.distinct(), before, relink)
        } finally {
            // A failed/uncertain commit may still reference a new grant. Keep it until reconciled.
            if (repo.state.value is DocumentState.Ready) {
                val needed = snapshot().sources.mapTo(hashSetOf()) { it.root }
                for (source in retained) if (source.root !in needed) {
                    try { resolver.release(source) } catch (_: SecurityException) { /* Already revoked. */ }
                }
            }
        }
    }

    private suspend fun runScan(
        sources: List<MusicSource>, before: CatalogSnapshot, relink: CatalogEntry?
    ): ImportProgress {
        val prior = before.entries.flatMap { it.locations }.associateBy { it.uri }
        val now = System.currentTimeMillis()
        var examined = 0
        val scans = mutableListOf<Scan>()
        var mounted = emptySet<String>()
        for (source in sources) {
            val found = ArrayList<Discovered>()
            val failures = mutableMapOf<String, TrackAvailability>()
            val visitor: suspend (Candidate) -> Unit = { file ->
                currentCoroutineContext().ensureActive()
                if (++examined > MAX_TRACKS * 2) fail(StorageProblem.LIMIT)
                if (examined % 20 == 0) progress.value = ImportProgress(R.string.import_reading, examined, busy = true)
                val uri = file.uri.toString()
                try {
                    found.add(app.readAudio(source, file, prior[uri], now))
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    failures[uri] = issue(e)
                }
            }
            try {
                if (source.kind == SourceKind.DEVICE) mounted = scanDevice(app, visitor)
                else resolver.walkAudio(source, visitor)
                scans.add(Scan(source, found, failures))
            } catch (c: CancellationException) {
                throw c
            } catch (e: StorageException) {
                throw e
            } catch (e: Exception) {
                if (source !in before.sources) throw e
                val affected = prior.values.filter { it.source == source }.associate { it.uri to issue(e) }
                scans.add(Scan(source, emptyList(), affected, complete = false))
            }
        }
        currentCoroutineContext().ensureActive()
        progress.value = ImportProgress(R.string.import_saving, busy = true)
        repo.update { current ->
            if (current != before) fail(StorageProblem.CONFLICT)
            current.reconcile(scans, relink) { link ->
                if (link.source.kind == SourceKind.DEVICE && volume(link) !in mounted)
                    TrackAvailability.STORAGE_UNAVAILABLE else TrackAvailability.MISSING
            }
        }
        return scanResult(before, snapshot(), scans)
    }

    private fun volume(link: Location) = link.uri.toUri().pathSegments.firstOrNull().orEmpty()

    private fun issue(error: Exception) = when (error) {
        is SecurityException -> TrackAvailability.PERMISSION_REQUIRED
        is FileNotFoundException -> TrackAvailability.MISSING
        is IOException -> TrackAvailability.UNREADABLE
        else -> TrackAvailability.PROVIDER_UNAVAILABLE
    }
}
