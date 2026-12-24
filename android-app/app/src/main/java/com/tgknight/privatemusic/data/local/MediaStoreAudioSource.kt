package com.tgknight.privatemusic.data.local

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.annotation.ChecksSdkIntAtLeast
import com.tgknight.privatemusic.domain.library.MusicSource
import com.tgknight.privatemusic.domain.library.SourceKind
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

// Production callers use the device SDK. Host tests supply the compatibility matrix.
@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
private fun usesGranularAudioPermission(api: Int) = api >= Build.VERSION_CODES.TIRAMISU

internal fun audioPermission(api: Int = Build.VERSION.SDK_INT): String =
    if (usesGranularAudioPermission(api)) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

internal fun Context.canScan() =
    checkSelfPermission(audioPermission()) == PackageManager.PERMISSION_GRANTED

internal val deviceSource = MusicSource(SourceKind.DEVICE, "device")

internal data class Candidate(
    val uri: Uri, val name: String, val mime: String, val size: Long?, val modified: Long?,
    val title: String? = null, val artist: String? = null, val album: String? = null, val duration: Long? = null,
    val generation: Long? = null
) {
    override fun toString() = "Audio candidate"
}

internal fun Cursor.text(column: String): String? =
    getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getString)

internal fun Cursor.number(column: String) = text(column)?.toLongOrNull()?.takeIf { it >= 0 }

internal fun volumes(context: Context): Set<String> =
    if (Build.VERSION.SDK_INT >= 29) MediaStore.getExternalVolumeNames(context) else setOf("external")

internal suspend fun scanDevice(context: Context, visit: suspend (Candidate) -> Unit): Set<String> {
    if (!context.canScan()) throw SecurityException()
    val mounted = volumes(context)
    if (mounted.isEmpty()) throw IOException()
    val columns = mutableListOf("_id", "_display_name", "mime_type", "_size", "date_modified",
        "title", "artist", "album", "duration")
    if (Build.VERSION.SDK_INT >= 30) columns.add("generation_modified")
    val filter = buildString {
        append("is_music != 0")
        if (Build.VERSION.SDK_INT >= 29) append(" AND is_pending = 0")
        if (Build.VERSION.SDK_INT >= 30) append(" AND is_trashed = 0")
    }
    for (volume in mounted.sorted()) {
        val collection = MediaStore.Audio.Media.getContentUri(volume)
        val before = if (Build.VERSION.SDK_INT >= 30) MediaStore.getVersion(context, volume) else null
        val cursor = context.contentResolver.query(collection, columns.toTypedArray(), filter, null, "_id ASC")
            ?: throw IOException()
        cursor.use {
            while (it.moveToNext()) {
                currentCoroutineContext().ensureActive()
                val id = it.number("_id") ?: throw IOException()
                visit(Candidate(
                    ContentUris.withAppendedId(collection, id), it.text("_display_name").orEmpty(),
                    it.text("mime_type").orEmpty(), it.number("_size"), it.number("date_modified"),
                    it.text("title"), it.text("artist"), it.text("album"), it.number("duration"),
                    it.number("generation_modified")
                ))
            }
        }
        if (Build.VERSION.SDK_INT >= 30 && before != MediaStore.getVersion(context, volume)) throw IOException()
    }
    if (!context.canScan()) throw SecurityException()
    if (mounted != volumes(context)) throw IOException()
    return mounted
}
