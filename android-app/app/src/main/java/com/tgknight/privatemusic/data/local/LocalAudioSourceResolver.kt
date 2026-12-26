package com.tgknight.privatemusic.data.local

import android.content.Context
import androidx.core.net.toUri
import com.tgknight.privatemusic.core.model.TrackAvailability
import com.tgknight.privatemusic.data.library.sameRecording
import com.tgknight.privatemusic.domain.library.*
import java.io.FileNotFoundException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// Preflight chooses a candidate. Each actual open (including a seek) checks the active grant again.
internal class LocalAudioSourceResolver(
    private val context: Context, private val catalog: MusicCatalogRepository
) : AudioSourceResolver {
    override suspend fun resolve(id: String, excluded: Set<Location>): SourceResolution = withContext(Dispatchers.IO) {
        if (id.startsWith("preview-")) return@withContext SourceResolution.PreviewOnly
        val current = catalog.state.value as? DocumentState.Ready
            ?: return@withContext SourceResolution.Unavailable(TrackAvailability.UNVERIFIED)
        val entry = current.entries.singleOrNull()?.byId?.get(id)
            ?: return@withContext SourceResolution.Unavailable(TrackAvailability.MISSING)
        var status = entry.track.availability
        val rejected = mutableSetOf<Location>()
        for (link in entry.accessible) {
            currentCoroutineContext().ensureActive()
            if (link in excluded) continue
            rejected.add(link)
            try {
                val access = context.accessStatus(link)
                if (access != TrackAvailability.AVAILABLE) {
                    status = access
                    continue
                }
                if (context.checkedLocation(link).status != TrackAvailability.AVAILABLE) {
                    status = TrackAvailability.UNVERIFIED
                    continue
                }
                if (catalog.state.value !== current) return@withContext SourceResolution.Unavailable(TrackAvailability.UNVERIFIED)
                rejected.remove(link)
                return@withContext SourceResolution.Authorized(link, rejected)
            } catch (c: CancellationException) {
                throw c
            } catch (_: FileNotFoundException) {
                status = TrackAvailability.MISSING
            } catch (_: SecurityException) {
                status = TrackAvailability.PERMISSION_REQUIRED
            } catch (_: Exception) {
                status = TrackAvailability.PROVIDER_UNAVAILABLE
            }
        }
        SourceResolution.Unavailable(status)
    }
}

internal fun Context.accessStatus(link: Location): TrackAvailability {
    if (!link.validPlaybackUri()) return TrackAvailability.UNVERIFIED
    return when {
        link.source.kind != SourceKind.DEVICE -> if (link.source.root in contentResolver.grants())
            TrackAvailability.AVAILABLE else TrackAvailability.PERMISSION_REQUIRED
        !canScan() -> TrackAvailability.PERMISSION_REQUIRED
        link.uri.toUri().pathSegments.firstOrNull() !in volumes(this) -> TrackAvailability.STORAGE_UNAVAILABLE
        else -> TrackAvailability.AVAILABLE
    }
}

// Reopen only a URI we have permission to read. A restored runtime grant alone
// does not establish that a recycled provider ID still holds the same recording.
internal fun Context.checkedLocation(link: Location, proof: FileEvidence = evidence(link.uri.toUri())): Location {
    val uri = link.uri.toUri()
    val current = link.copy(identity = identityFor(link.source, uri), fileKey = proof.key,
        stamp = link.stamp.substringBefore('|') + "|" + proof.sample, status = TrackAvailability.AVAILABLE)
    val mappedDocument = link.source.kind != SourceKind.DEVICE && link.fileKey.isEmpty() &&
        link.identity.startsWith("content://") && !link.identity.startsWith("content://media/") &&
        proof.sample == link.stamp.substringAfter('|')
    return if (mappedDocument || link.sameRecording(current)) current
        else link.copy(status = TrackAvailability.UNVERIFIED)
}
