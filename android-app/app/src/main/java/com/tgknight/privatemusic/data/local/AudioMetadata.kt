package com.tgknight.privatemusic.data.local

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.system.Os
import android.system.OsConstants
import com.tgknight.privatemusic.core.model.Track
import com.tgknight.privatemusic.core.model.TrackOrigin
import com.tgknight.privatemusic.domain.library.Location
import com.tgknight.privatemusic.domain.library.MusicSource
import com.tgknight.privatemusic.domain.library.SourceKind
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

internal data class Discovered(val track: Track, val mime: String, val link: Location)

internal fun cleanTag(value: String?): String? {
    val text = value?.trim()?.take(512)?.trimEnd { it.isHighSurrogate() }
    return text?.takeUnless { it.isBlank() || it.equals("<unknown>", true) }
}

internal fun Context.identityFor(source: MusicSource, uri: Uri): String {
    if (source.kind == SourceKind.DEVICE) return uri.toString()
    if (Build.VERSION.SDK_INT >= 29) {
        try {
            MediaStore.getMediaUri(this, uri)?.let { mapped ->
                // "external" is a merged view. Never infer a physical volume from a row ID.
                if (mapped.authority == MediaStore.AUTHORITY && mapped.pathSegments.firstOrNull() == "external") {
                    contentResolver.query(mapped, arrayOf(MediaStore.MediaColumns.VOLUME_NAME), null, null, null)
                        ?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val volume = cursor.text(MediaStore.MediaColumns.VOLUME_NAME)
                                if (!volume.isNullOrBlank() && volume != "external") {
                                    return mapped.buildUpon().path(null).appendPath(volume).apply {
                                        mapped.pathSegments.drop(1).forEach { appendPath(it) }
                                    }.build().toString()
                                }
                            }
                        }
                }
                return mapped.toString()
            }
        } catch (_: RuntimeException) {
            // Non-media providers can still have stable document IDs.
        }
    }
    if (!DocumentsContract.isDocumentUri(this, uri)) return uri.toString()
    return DocumentsContract.buildDocumentUri(uri.authority ?: throw IOException(),
        DocumentsContract.getDocumentId(uri)).toString()
}

internal inline fun <T> Context.withRetriever(uri: Uri, block: (MediaMetadataRetriever) -> T): T {
    if (uri.scheme != "content") throw IOException()
    val descriptor = contentResolver.openAssetFileDescriptor(uri, "r") ?: throw IOException()
    descriptor.use {
        val reader = MediaMetadataRetriever()
        try {
            if (it.declaredLength < 0) reader.setDataSource(it.fileDescriptor)
            else reader.setDataSource(it.fileDescriptor, it.startOffset, it.declaredLength)
            return block(reader)
        } finally {
            reader.release()
        }
    }
}

// This bounded sample detects common replacements at a reused URI. It is never
// evidence for merging different locations. No audio bytes are saved.
internal data class FileEvidence(val sample: String, val key: String) {
    override fun toString() = "File evidence"
}

internal fun Context.evidence(uri: Uri): FileEvidence {
    val descriptor = contentResolver.openAssetFileDescriptor(uri, "r") ?: throw IOException()
    return descriptor.use { fileEvidence(it, it.createInputStream()) }
}

internal fun fileEvidence(asset: android.content.res.AssetFileDescriptor, stream: java.io.InputStream): FileEvidence {
    val bytes = ByteArray(8192)
    // Compare only whole regular files. Pipe IDs and slices of shared files are unsafe.
    val stat = try { Os.fstat(asset.fileDescriptor) } catch (_: android.system.ErrnoException) { null }
    val key = if (stat != null && OsConstants.S_ISREG(stat.st_mode) && stat.st_ino > 0 &&
        stat.st_dev != 0L && stat.st_size > 0 && asset.startOffset == 0L &&
        (asset.declaredLength < 0 || asset.declaredLength == stat.st_size)
    ) listOf(stat.st_dev, stat.st_ino, stat.st_size, stat.st_mtime).joinToString(":") else ""
    var count = 0
    while (count < bytes.size) {
        val read = stream.read(bytes, count, bytes.size - count)
        if (read <= 0) break
        count += read
    }
    if (count == 0) throw IOException()
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(bytes, 0, count)
    return FileEvidence(android.util.Base64.encodeToString(digest.digest(), android.util.Base64.NO_WRAP), key)
}

internal fun Context.readAudio(
    source: MusicSource, file: Candidate, previous: Location?, now: Long
): Discovered {
    if (file.size == 0L) throw IOException()
    val key = identityFor(source, file.uri)
    val attributes = listOf(file.size, file.modified, file.generation).joinToString(":")
    val proof = if (previous?.identity == key && previous.fileKey.isNotEmpty() && file.size != null && file.modified != null &&
        previous.stamp.substringBefore('|') == attributes && file.generation != null
    ) FileEvidence(previous.stamp.substringAfter('|'), previous.fileKey) else evidence(file.uri)
    val link = Location(source, file.uri.toString(), key, attributes + "|" + proof.sample, fileKey = proof.key)
    var title = cleanTag(file.title)
    var artist = cleanTag(file.artist)
    var album = cleanTag(file.album)
    var duration = file.duration?.takeIf { it > 0 }
    var mime = file.mime
    if (source.kind != SourceKind.DEVICE || title == null || artist == null || album == null ||
        duration == null || !mime.startsWith("audio/")
    ) {
        withRetriever(file.uri) { reader ->
            fun tag(id: Int) = cleanTag(reader.extractMetadata(id))
            if (tag(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != "yes" ||
                tag(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes") throw IOException()
            title = title ?: tag(MediaMetadataRetriever.METADATA_KEY_TITLE)
            artist = artist ?: tag(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            album = album ?: tag(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            duration = duration ?: tag(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 }
            mime = tag(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: mime
        }
    }
    val song = Track(
        "local:" + UUID.randomUUID(), title ?: cleanTag(file.name.substringBeforeLast('.')) ?: getString(
            com.tgknight.privatemusic.R.string.import_untitled),
        artist ?: getString(com.tgknight.privatemusic.R.string.import_artist),
        album ?: getString(com.tgknight.privatemusic.R.string.import_album), duration ?: 0, 0xFF364653,
        TrackOrigin.LOCAL, artworkRevision = 1, importedAt = now
    )
    return Discovered(song, cleanTag(mime).orEmpty(), link)
}
