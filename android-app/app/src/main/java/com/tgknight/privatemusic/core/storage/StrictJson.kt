package com.tgknight.privatemusic.core.storage

import com.tgknight.privatemusic.domain.library.StorageException
import com.tgknight.privatemusic.domain.library.StorageProblem
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

internal const val MAX_DOCUMENT_BYTES = 4 * 1024 * 1024
private const val MAX_FIELD = 4096

internal fun invalid(): Nothing = throw StorageException(StorageProblem.CORRUPT)
internal fun limit(): Nothing = throw StorageException(StorageProblem.LIMIT)
internal fun unsupported(): Nothing = throw StorageException(StorageProblem.UNSUPPORTED)

internal fun strictReader(bytes: ByteArray): JsonCursor {
    if (bytes.size > MAX_DOCUMENT_BYTES) limit()
    return try {
        JsonCursor(Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString())
    } catch (_: CharacterCodingException) {
        invalid()
    }
}

internal fun StringBuilder.quoted(value: String) {
    if (value.length > MAX_FIELD || length > MAX_DOCUMENT_BYTES) limit()
    append('"')
    for (c in value) {
        when {
            c == '"' || c == '\\' -> append('\\').append(c)
            c < ' ' -> append("\\u").append(c.code.toString(16).padStart(4, '0'))
            else -> append(c)
        }
    }
    append('"')
}

// Small, schema-specific JSON grammar shared by Android and the JVM. No
// coercion, recursive tree building, comments, replacement characters or trailing tokens.
internal class JsonCursor(private val text: String, private var index: Int = 0, private val stop: Int = text.length) {
    private fun next(): Char = if (index < stop) text[index++] else invalid()

    fun peek(): Char? {
        while (index < stop && text[index] in " \r\n\t") index++
        return if (index < stop) text[index] else null
    }

    fun end() {
        if (peek() != null) invalid()
    }

    fun take(c: Char): Boolean {
        if (peek() != c) return false
        index++
        return true
    }

    fun expect(c: Char) {
        if (!take(c)) invalid()
    }

    fun string(): String {
        expect('"')
        val value = StringBuilder()
        var needsLow = false
        while (true) {
            val raw = next()
            if (raw == '"') break
            if (raw < ' ') invalid()
            val c = if (raw != '\\') raw else when (val esc = next()) {
                '"', '/', '\\' -> esc
                'n' -> '\n'
                'b' -> '\b'
                'r' -> '\r'
                't' -> '\t'
                'f' -> '\u000c'
                'u' -> {
                    var code = 0
                    repeat(4) {
                        val hex = next()
                        if (hex !in "0123456789abcdefABCDEF") invalid()
                        code = code * 16 + hex.digitToInt(16)
                    }
                    code.toChar()
                }
                else -> invalid()
            }
            if (needsLow != c.isLowSurrogate()) invalid()
            needsLow = c.isHighSurrogate()
            if (value.length >= MAX_FIELD) limit()
            value.append(c)
        }
        if (needsLow) invalid()
        return value.toString()
    }

    fun fieldString(): String = string().also { end() }

    fun number(): Long {
        peek()
        val start = index
        while (index < stop && text[index] in '0'..'9') {
            if (index - start == 19) invalid()
            index++
        }
        val digits = text.substring(start, index)
        end()
        if (digits.isEmpty() || (digits.length > 1 && digits.first() == '0')) invalid()
        return digits.toLongOrNull() ?: invalid()
    }

    private fun version(maxVersion: Int): Int {
        val start = peek() ?: unsupported()
        if (start !in '1'..'9' || start.digitToInt() > maxVersion) unsupported()
        index++
        if (peek() != null) unsupported()
        return start.digitToInt()
    }

    // Fail as soon as a future version is seen, even if the payload is truncated.
    fun envelope(key: String, maxVersion: Int): JsonEnvelope {
        val fields = fields(maxVersion)
        end()
        val version = fields["schemaVersion"]?.version(maxVersion) ?: unsupported()
        if (fields.keys.any { it != "schemaVersion" && it != "revision" && it != key }) unsupported()
        val revision = fields["revision"]?.number() ?: invalid()
        if (revision < 1) invalid()
        return JsonEnvelope(version, revision, fields[key] ?: invalid())
    }

    // Slice object values first. Every accepted slice is consumed by a typed reader.
    // This lets a future envelope protect its payload even if its shape has changed.
    fun fields(maxVersion: Int = 0): Map<String, JsonCursor> {
        expect('{')
        val result = mutableMapOf<String, JsonCursor>()
        if (take('}')) return result
        do {
            val key = string()
            if (key in result) invalid()
            if (result.size >= 8) unsupported()
            expect(':')
            val start = index
            var depth = 0
            while (index < stop) {
                val c = text[index]
                if (depth == 0 && (c == ',' || c == '}')) break
                index++
                when (c) {
                    '"' -> {
                        while (true) {
                            when (next()) {
                                '\\' -> next()
                                '"' -> break
                            }
                        }
                    }
                    '[', '{' -> if (++depth > 8) limit()
                    ']', '}' -> if (--depth < 0) invalid()
                }
            }
            val field = JsonCursor(text, start, index)
            if (key == "schemaVersion") JsonCursor(text, start, index).version(maxVersion)
            result[key] = field
        } while (take(','))
        expect('}')
        return result
    }
}

internal data class JsonEnvelope(val version: Int, val revision: Long, val payload: JsonCursor)
