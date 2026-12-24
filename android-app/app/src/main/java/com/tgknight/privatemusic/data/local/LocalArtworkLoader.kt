package com.tgknight.privatemusic.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Size
import androidx.core.net.toUri
import com.tgknight.privatemusic.domain.library.CatalogEntry
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException

internal fun artworkBucket(px: Int, lightweight: Boolean) = when {
    px <= 160 -> 160
    px <= 384 -> 384
    lightweight -> 640
    else -> 1024
}

internal fun artworkSample(width: Int, height: Int, target: Int): Int? {
    if (width !in 1..16384 || height !in 1..16384 || target !in 1..1024) return null
    var sample = 1
    while (maxOf(width, height) / sample > target) sample *= 2
    return sample
}

private const val DISK_BUDGET = 32L * 1024 * 1024
private const val MAX_IMAGE = 6 * 1024 * 1024

// Called under the shared decode mutex, on IO. Only derived thumbnails are persisted.
internal class LocalArtworkLoader(private val context: Context) {
    private val directory by lazy { File(context.cacheDir, "local-covers") }

    fun load(entry: CatalogEntry, edge: Int): Bitmap? {
        val id = entry.track.id.removePrefix("local:")
        if (!id.matches(Regex("[a-fA-F0-9-]{36}")) || entry.accessible.isEmpty()) return null
        val target = File(directory, id + "-" + entry.track.artworkRevision + "-" + edge + ".jpg")
        for (track in listOf(entry.track) + entry.aliases.map { it.track }) {
            val key = track.id.removePrefix("local:")
            if (!key.matches(Regex("[a-fA-F0-9-]{36}"))) continue
            val cached = File(directory, key + "-" + track.artworkRevision + "-" + edge + ".jpg")
            if (cached.length() in 1..MAX_IMAGE.toLong()) {
                try { decode(cached.readBytes(), edge)?.let { return it } } catch (_: IOException) { /* cache miss */ }
            }
        }
        for (link in entry.accessible) {
            val uri = link.uri.toUri()
            val bitmap = bestEffort {
                if (Build.VERSION.SDK_INT >= 29) {
                    context.contentResolver.loadThumbnail(uri, Size(edge, edge), null)
                        .takeIf { it.width <= edge && it.height <= edge }
                } else null
            } ?: bestEffort {
                context.withRetriever(uri) { reader -> reader.embeddedPicture?.let { decode(it, edge) } }
            } ?: continue
            if (edge <= 384) bestEffort { save(target, bitmap) }
            return bitmap
        }
        return null
    }

    private fun decode(bytes: ByteArray, edge: Int): Bitmap? {
        if (bytes.size !in 1..MAX_IMAGE) return null
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        options.inSampleSize = artworkSample(options.outWidth, options.outHeight, edge) ?: return null
        options.inJustDecodeBounds = false
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun save(target: File, bitmap: Bitmap) {
        if (!directory.isDirectory && !directory.mkdir()) return
        val files = directory.listFiles() ?: return
        var total = files.sumOf(File::length)
        var count = files.size
        if (total > DISK_BUDGET - 1024 * 1024 || files.size >= 512) {
            for (file in files.sortedBy(File::lastModified)) {
                val bytes = file.length()
                if (file.delete()) {
                    total -= bytes
                    count--
                }
                if (total <= DISK_BUDGET - 1024 * 1024 && count < 512) break
            }
        }
        if (total > DISK_BUDGET - 1024 * 1024 || count >= 512) return
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        if (target.length() > 1024 * 1024) target.delete()
    }

    private inline fun <T> bestEffort(action: () -> T): T? = try {
        action()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        null // Missing provider artwork is optional.
    }
}
