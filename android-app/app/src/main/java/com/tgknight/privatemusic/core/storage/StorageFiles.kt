package com.tgknight.privatemusic.core.storage

import android.content.Context
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem
import java.io.File
import java.io.FileInputStream
import java.io.IOException

// Only the transaction owner generates names. Null means confirmed ENOENT.
internal interface StorageFiles {
    fun names(): List<String>
    fun read(name: String): ByteArray?
    fun createSynced(name: String, bytes: ByteArray)
    fun replace(stage: String, destination: String)
    fun syncDirectory()
    fun discardSegment(name: String) = false
    fun discardOwnStage(name: String): Boolean
}

internal class AndroidStorageFiles(
    private val app: Context,
    private val spec: StorageDocumentSpec = StorageDocumentSpec.PLAYLISTS
) : StorageFiles {
    private val root by lazy {
        val base = app.filesDir ?: fail(StorageProblem.INACCESSIBLE)
        if (spec != StorageDocumentSpec.CATALOG) base else access {
            val dir = File(base, "catalog")
            if (!dir.isDirectory && !dir.mkdir()) fail(StorageProblem.INACCESSIBLE)
            if (!OsConstants.S_ISDIR(Os.lstat(dir.path).st_mode)) fail(StorageProblem.INACCESSIBLE)
            val fd = Os.open(base.path, OsConstants.O_RDONLY, 0)
            try { Os.fsync(fd) } finally { Os.close(fd) }
            dir
        }
    }

    override fun discardSegment(name: String): Boolean = access {
        require(spec == StorageDocumentSpec.CATALOG &&
            (StorageDocumentSpec.segmentName.matches(name) || StorageDocumentSpec.segmentStage.matches(name)))
        file(name).delete()
    }

    private fun file(name: String): File {
        require(spec.owns(name))
        return File(root, name)
    }

    private inline fun <T> access(block: () -> T): T = try {
        block()
    } catch (error: ErrnoException) {
        val reason = when (error.errno) {
            OsConstants.ENOSPC, OsConstants.EDQUOT -> StorageProblem.FULL
            OsConstants.EACCES, OsConstants.EPERM, OsConstants.EROFS -> StorageProblem.INACCESSIBLE
            else -> StorageProblem.WRITE_FAILED
        }
        throw StorageException(reason)
    } catch (_: SecurityException) {
        throw StorageException(StorageProblem.INACCESSIBLE)
    }

    override fun names(): List<String> = access {
        root.list()?.filter(spec::owns)
            ?: throw StorageException(StorageProblem.INACCESSIBLE)
    }

    override fun read(name: String): ByteArray? = access {
        val target = file(name)
        val stat = try {
            Os.lstat(target.path)
        } catch (error: ErrnoException) {
            if (error.errno == OsConstants.ENOENT) return@access null
            throw StorageException(StorageProblem.INACCESSIBLE)
        }
        if (!OsConstants.S_ISREG(stat.st_mode)) throw StorageException(StorageProblem.INACCESSIBLE)
        if (stat.st_size !in 0L..MAX_DOCUMENT_BYTES.toLong()) throw StorageException(StorageProblem.LIMIT)
        try {
            FileInputStream(target).use { input ->
                val bytes = ByteArray(stat.st_size.toInt())
                var offset = 0
                while (offset < bytes.size) {
                    val count = input.read(bytes, offset, bytes.size - offset)
                    if (count <= 0) throw IOException()
                    offset += count
                }
                if (input.read() != -1) throw IOException()
                bytes
            }
        } catch (_: IOException) {
            // A failed open or a short read is not evidence of a corrupt file.
            throw StorageException(StorageProblem.INACCESSIBLE)
        }
    }

    override fun createSynced(name: String, bytes: ByteArray) = access {
        val flags = OsConstants.O_CREAT or OsConstants.O_EXCL or OsConstants.O_WRONLY
        val target = file(name)
        val fd = Os.open(target.path, flags, 0x180) // 0600, exclusive ownership
        var synced = false
        try {
            try {
                var offset = 0
                while (offset < bytes.size) {
                    val count = Os.write(fd, bytes, offset, bytes.size - offset)
                    if (count <= 0) throw IOException()
                    offset += count
                }
                Os.fsync(fd)
            } finally {
                Os.close(fd)
            }
            synced = true
        } finally {
            // Never remove an earlier file. O_EXCL above must have succeeded.
            // Any leftover from a failed cleanup is counted by the retention cap.
            if (!synced) target.delete()
        }
    }

    override fun replace(stage: String, destination: String) = access {
        Os.rename(file(stage).path, file(destination).path)
    }

    override fun syncDirectory() = access {
        val fd = Os.open(root.path, OsConstants.O_RDONLY, 0)
        try {
            if (!OsConstants.S_ISDIR(Os.fstat(fd).st_mode)) throw IOException()
            Os.fsync(fd)
        } finally {
            Os.close(fd)
        }
    }

    override fun discardOwnStage(name: String): Boolean = access {
        require(name.startsWith(spec.stagePrefix))
        file(name).delete()
    }
}
