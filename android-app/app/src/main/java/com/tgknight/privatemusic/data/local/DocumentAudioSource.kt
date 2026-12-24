package com.tgknight.privatemusic.data.local

import android.content.ContentResolver
import android.content.Intent
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import com.tgknight.privatemusic.domain.library.MusicSource
import com.tgknight.privatemusic.domain.library.SourceKind
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val READ = Intent.FLAG_GRANT_READ_URI_PERMISSION

internal fun audioPicker(folder: Boolean, multiple: Boolean): Intent =
    Intent(if (folder) Intent.ACTION_OPEN_DOCUMENT_TREE else Intent.ACTION_OPEN_DOCUMENT).apply {
        addFlags(READ or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        putExtra(Intent.EXTRA_LOCAL_ONLY, true)
        if (!folder) {
            addCategory(Intent.CATEGORY_OPENABLE)
            // ACTION_OPEN_DOCUMENT requires */* when EXTRA_MIME_TYPES spans families.
            // Some providers expose audio as generic binary. readAudio verifies the stream.
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple)
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "audio/*", "application/ogg", "application/flac", "application/x-flac",
                "application/octet-stream", "video/mp4"
            ))
        }
    }

internal fun ContentResolver.grants() = persistedUriPermissions.filter { it.isReadPermission }
    .mapTo(hashSetOf()) { it.uri.toString() }

internal fun ContentResolver.retain(source: MusicSource) {
    val uri = source.root.toUri()
    if (uri.scheme != "content" || uri.authority.isNullOrBlank()) throw SecurityException()
    takePersistableUriPermission(uri, READ)
    if (source.root !in grants()) throw SecurityException()
}

internal fun ContentResolver.release(source: MusicSource) {
    if (source.kind != SourceKind.DEVICE && source.root in grants()) {
        releasePersistableUriPermission(source.root.toUri(), READ)
    }
}

internal fun audioCandidate(mime: String, name: String): Boolean =
    mime.startsWith("audio/", ignoreCase = true) ||
        name.substringAfterLast('.', "").lowercase() in audioExtensions

private val audioExtensions = setOf(
    "mp3", "flac", "wav", "wave", "aac", "m4a", "ogg", "oga", "opus", "mp4", "3gp", "3ga", "amr", "webm"
)

internal suspend fun ContentResolver.walkAudio(source: MusicSource, visit: suspend (Candidate) -> Unit) {
    if (source.root !in grants()) throw SecurityException()
    val root = source.root.toUri()
    val tree = source.kind == SourceKind.TREE
    val pending = ArrayDeque<Pair<String, Int>>()
    val visited = HashSet<String>()
    val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
        Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
    pending.add((if (tree) DocumentsContract.getTreeDocumentId(root) else "") to 0)
    while (pending.isNotEmpty()) {
        currentCoroutineContext().ensureActive()
        val (parent, depth) = pending.removeFirst()
        if (depth > 64) throw IOException()
        val queryUri = if (tree) DocumentsContract.buildChildDocumentsUriUsingTree(root, parent) else root
        val cursor = query(queryUri, columns, null, null, null) ?: throw IOException()
        cursor.use {
            while (it.moveToNext()) {
                currentCoroutineContext().ensureActive()
                // An individually granted URI can be opened directly, even when a
                // provider omits the document ID. Tree traversal still requires one.
                val id = if (tree) it.text(Document.COLUMN_DOCUMENT_ID) ?: throw IOException() else source.root
                if (!visited.add(id)) continue
                if (visited.size > 50_000) throw IOException()
                val mime = it.text(Document.COLUMN_MIME_TYPE).orEmpty()
                val name = it.text(Document.COLUMN_DISPLAY_NAME).orEmpty()
                if (tree && mime == Document.MIME_TYPE_DIR) {
                    pending.add(id to depth + 1)
                } else if (!tree || audioCandidate(mime, name)) {
                    val uri = if (tree) DocumentsContract.buildDocumentUriUsingTree(root, id) else root
                    visit(Candidate(uri, name, mime, it.number(Document.COLUMN_SIZE), it.number(Document.COLUMN_LAST_MODIFIED)))
                }
            }
            if (it.extras.getBoolean(DocumentsContract.EXTRA_LOADING) ||
                it.extras.containsKey(DocumentsContract.EXTRA_ERROR) || (!tree && visited.size != 1)
            ) throw IOException()
        }
    }
    if (source.root !in grants()) throw SecurityException()
}
