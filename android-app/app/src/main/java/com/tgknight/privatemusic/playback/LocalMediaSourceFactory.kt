package com.tgknight.privatemusic.playback

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.tgknight.privatemusic.core.model.TrackAvailability
import com.tgknight.privatemusic.data.local.accessStatus
import com.tgknight.privatemusic.data.local.checkedLocation
import com.tgknight.privatemusic.data.local.fileEvidence
import com.tgknight.privatemusic.domain.library.DocumentState
import com.tgknight.privatemusic.domain.library.Location
import com.tgknight.privatemusic.domain.library.MusicCatalogRepository
import com.tgknight.privatemusic.domain.player.PlaybackFailure
import com.tgknight.privatemusic.domain.player.failure
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

internal class LocalReadFailure(val failure: PlaybackFailure) : IOException(failure.name)

internal class LocalStream(val input: InputStream, val length: Long)

internal fun interface LocalOpener {
    fun open(id: String, location: Location): LocalStream
}

/** ExoPlayer loader thread only. Validate the descriptor actually read, including on range reopens. */
internal class CatalogOpener(private val context: Context, private val catalog: MusicCatalogRepository) : LocalOpener {
    override fun open(id: String, location: Location): LocalStream {
        fun checkGrant() {
            val snapshot = (catalog.state.value as? DocumentState.Ready)?.entries?.singleOrNull()
            if (snapshot?.byId?.get(id)?.accessible?.contains(location) != true) {
                throw LocalReadFailure(PlaybackFailure.UNVERIFIED)
            }
            val status = context.accessStatus(location)
            if (status != TrackAvailability.AVAILABLE) throw LocalReadFailure(status.failure())
        }
        checkGrant()
        val asset = context.contentResolver.openAssetFileDescriptor(location.uri.toUri(), "r")
            ?: throw LocalReadFailure(PlaybackFailure.PROVIDER)
        try {
            // createInputStream owns the asset and respects a provider's slice and start offset.
            val input = asset.createInputStream().buffered(16 * 1024)
            input.mark(8192)
            val verified = context.checkedLocation(location, fileEvidence(asset, input))
            if (verified.status != TrackAvailability.AVAILABLE) throw LocalReadFailure(PlaybackFailure.UNVERIFIED)
            input.reset()
            checkGrant()
            return LocalStream(input, asset.length)
        } catch (failure: Throwable) {
            asset.close()
            throw failure
        }
    }
}

// Neither the item nor loader errors expose a personal URI to Media3 diagnostics or logs.
@UnstableApi
internal fun localMediaSource(id: String, location: Location, opener: LocalOpener): ProgressiveMediaSource {
    val token = "content://com.tgknight.privatemusic/playback".toUri()
    val item = MediaItem.Builder().setMediaId(id).setUri(token).build()
    return ProgressiveMediaSource.Factory { LocalSource(token) { opener.open(id, location) } }
        .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(0))
        .createMediaSource(item)
}

private inline fun <T> sanitizedRead(read: () -> T): T = try {
    read()
} catch (failure: LocalReadFailure) {
    throw failure
} catch (_: SecurityException) {
    throw LocalReadFailure(PlaybackFailure.PERMISSION)
} catch (_: FileNotFoundException) {
    throw LocalReadFailure(PlaybackFailure.MISSING)
} catch (_: IOException) {
    throw LocalReadFailure(PlaybackFailure.UNREADABLE)
} catch (_: RuntimeException) {
    throw LocalReadFailure(PlaybackFailure.PROVIDER)
}

@UnstableApi
private class LocalSource(private val token: Uri, private val openStream: () -> LocalStream) : BaseDataSource(false) {
    private var input: InputStream? = null
    private var remaining = C.LENGTH_UNSET.toLong()

    override fun getUri(): Uri? = token.takeIf { input != null }

    override fun open(dataSpec: DataSpec): Long = sanitizedRead {
        if (dataSpec.uri != token || dataSpec.httpMethod != DataSpec.HTTP_METHOD_GET) throw SecurityException()
        transferInitializing(dataSpec)
        val stream = openStream()
        try {
            val length = stream.length
            if (length >= 0 && dataSpec.position > length) throw IOException()
            var skip = dataSpec.position
            while (skip > 0) {
                if (Thread.currentThread().isInterrupted) throw IOException()
                val skipped = stream.input.skip(skip)
                if (skipped > 0) skip -= skipped
                else if (stream.input.read() >= 0) skip-- else throw IOException()
            }
            remaining = if (length >= 0) length - dataSpec.position else C.LENGTH_UNSET.toLong()
            if (dataSpec.length >= 0) remaining = if (remaining < 0) dataSpec.length else minOf(remaining, dataSpec.length)
        } catch (failure: Throwable) {
            stream.input.close()
            throw failure
        }
        input = stream.input
        transferStarted(dataSpec)
        remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = sanitizedRead {
        if (length == 0) return@sanitizedRead 0
        if (remaining == 0L) return@sanitizedRead C.RESULT_END_OF_INPUT
        val requested = if (remaining < 0) length else minOf(remaining, length.toLong()).toInt()
        val count = checkNotNull(input).read(buffer, offset, requested)
        if (count < 0 && remaining > 0) throw IOException()
        if (count > 0) {
            if (remaining > 0) remaining -= count
            bytesTransferred(count)
        }
        count
    }

    override fun close() {
        val open = input ?: return
        input = null
        try { sanitizedRead { open.close() } } finally { transferEnded() }
    }
}
