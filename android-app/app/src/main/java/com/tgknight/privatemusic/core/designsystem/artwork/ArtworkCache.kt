package com.tgknight.privatemusic.core.designsystem.artwork

import com.tgknight.privatemusic.data.local.LocalArtworkLoader
import com.tgknight.privatemusic.domain.library.CatalogEntry
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal val LocalSongs = staticCompositionLocalOf<com.tgknight.privatemusic.domain.library.CatalogSnapshot?> { null }

internal val LocalArtworkCache = staticCompositionLocalOf<ArtworkCache?> { null }

// All five nodpi JPEGs have the same source size. Use native JPEG sample levels
// so adjacent sizes share a bitmap and no intermediate scaled copy is needed.
internal const val COVER_EDGE = 1254

internal fun sampleFor(edgePx: Int, lightweight: Boolean): Int {
    var sample = if (lightweight) 2 else 1
    // Allow a small rounding margin near a bucket boundary (e.g. 157 px for 160 px).
    while (sample < 16 && edgePx <= (COVER_EDGE / (sample * 2)) * 1.03f) sample *= 2
    return sample
}

internal fun cacheBytes(heapBytes: Long): Int =
    (heapBytes / 16).coerceIn(1L, 12L * 1024 * 1024).toInt()

internal class ArtworkCache(private val resources: Resources, budget: Int) : ComponentCallbacks2 {
    private data class Key(val resource: Int, val sample: Int, val localId: String? = null, val version: Long = 0)

    private val bitmaps = object : LruCache<Key, Bitmap>(budget) {
        override fun sizeOf(key: Key, value: Bitmap) = value.allocationByteCount
    }
    private val decodeLock = Mutex()

    suspend fun local(loader: LocalArtworkLoader, entry: CatalogEntry, edge: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            if (entry.accessible.isEmpty()) return@withContext null
            val key = Key(0, edge, entry.track.id, entry.track.artworkRevision)
            decodeLock.withLock {
                bitmaps.get(key)?.let { return@withLock it }
                val image = loader.load(entry, edge)
                ensureActive()
                if (image != null) bitmaps.put(key, image)
                image
            }
        }

    fun cached(art: PreviewArtwork, sample: Int): Bitmap? = bitmaps.get(Key(art.resource, sample))

    suspend fun load(art: PreviewArtwork, sample: Int): Bitmap? = withContext(Dispatchers.IO) {
        // Serialize misses, including requests from overlapping transition layers.
        decodeLock.withLock {
            cached(art, sample)?.let { return@withLock it }
            val options = BitmapFactory.Options().apply {
                inScaled = false
                inSampleSize = sample
            }
            val bitmap = BitmapFactory.decodeResource(resources, art.resource, options)
            ensureActive()
            if (bitmap != null) bitmaps.put(Key(art.resource, sample), bitmap)
            bitmap
        }
    }

    // A visible Image may still reference an evicted bitmap. Never recycle it here.
    override fun onTrimMemory(level: Int) = bitmaps.evictAll()
    @Deprecated("Legacy memory callback on older Android versions")
    override fun onLowMemory() = bitmaps.evictAll()
    override fun onConfigurationChanged(newConfig: Configuration) = Unit
}

@Composable
internal fun rememberArtworkCache(): ArtworkCache {
    val app = LocalContext.current.applicationContext
    val cache = remember(app) {
        ArtworkCache(app.resources, cacheBytes(Runtime.getRuntime().maxMemory()))
    }
    DisposableEffect(app, cache) {
        app.registerComponentCallbacks(cache)
        onDispose { app.unregisterComponentCallbacks(cache) }
    }
    return cache
}
