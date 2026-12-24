package com.tgknight.privatemusic.data.local

import android.content.Context
import androidx.core.net.toUri
import com.tgknight.privatemusic.core.model.TrackAvailability
import com.tgknight.privatemusic.data.library.sameRecording
import com.tgknight.privatemusic.domain.library.*
import java.io.FileNotFoundException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Read-only preflight for a future playback adapter. A successful check is not a decoder guarantee.
internal class LocalAudioSourceResolver(
    private val context: Context, private val catalog: MusicCatalogRepository
) : AudioSourceResolver {
    override suspend fun resolve(id: String): SourceResolution = withContext(Dispatchers.IO) {
        if (id.startsWith("preview-")) return@withContext SourceResolution.PreviewOnly
        val current = catalog.state.value as? DocumentState.Ready
            ?: return@withContext SourceResolution.Unavailable(TrackAvailability.UNVERIFIED)
        val entry = current.entries.singleOrNull()?.byId?.get(id)
            ?: return@withContext SourceResolution.Unavailable(TrackAvailability.MISSING)
        var status = entry.track.availability
        for (link in entry.accessible) {
            val uri = link.uri.toUri()
            try {
                if (link.source.kind == SourceKind.DEVICE) {
                    if (!context.canScan()) throw SecurityException()
                    if (uri.pathSegments.firstOrNull() !in volumes(context)) {
                        status = TrackAvailability.STORAGE_UNAVAILABLE
                        continue
                    }
                } else if (link.source.root !in context.contentResolver.grants()) throw SecurityException()
                if (context.checkedLocation(link).status != TrackAvailability.AVAILABLE) {
                    status = TrackAvailability.UNVERIFIED
                    continue
                }
                if (catalog.state.value !== current) return@withContext SourceResolution.Unavailable(TrackAvailability.UNVERIFIED)
                return@withContext SourceResolution.Authorized(link)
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

// Reopen only a URI we have permission to read. A restored runtime grant alone
// does not establish that a recycled provider ID still holds the same recording.
internal fun Context.checkedLocation(link: Location): Location {
    val uri = link.uri.toUri()
    val proof = evidence(uri)
    val current = link.copy(identity = identityFor(link.source, uri), fileKey = proof.key,
        stamp = link.stamp.substringBefore('|') + "|" + proof.sample, status = TrackAvailability.AVAILABLE)
    val mappedDocument = link.source.kind != SourceKind.DEVICE && link.fileKey.isEmpty() &&
        link.identity.startsWith("content://") && !link.identity.startsWith("content://media/") &&
        proof.sample == link.stamp.substringAfter('|')
    return if (mappedDocument || link.sameRecording(current)) current
        else link.copy(status = TrackAvailability.UNVERIFIED)
}
