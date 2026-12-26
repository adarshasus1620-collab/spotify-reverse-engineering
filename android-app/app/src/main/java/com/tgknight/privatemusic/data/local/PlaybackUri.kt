package com.tgknight.privatemusic.data.local

import com.tgknight.privatemusic.domain.library.Location
import com.tgknight.privatemusic.domain.library.SourceKind
import java.net.URI

private val audioRow = Regex("/[^/]+/audio/media/[0-9]+")

// Check the exact granted root. Android's DocumentsProvider also enforces tree ancestry on open.
internal fun Location.validPlaybackUri(): Boolean {
    val parsed = try { URI(uri) } catch (_: java.net.URISyntaxException) { return false }
    if (parsed.scheme != "content" || parsed.rawAuthority.isNullOrBlank() || parsed.rawUserInfo != null ||
        parsed.rawPath.isNullOrBlank() || parsed.rawFragment != null) return false
    return when (source.kind) {
        SourceKind.DEVICE -> source.root == "device" && parsed.rawAuthority == "media" &&
            audioRow.matches(parsed.rawPath) && parsed.rawQuery == null
        SourceKind.FILE -> source.root == uri
        SourceKind.TREE -> uri.startsWith(source.root.trimEnd('/') + "/document/") &&
            parsed.rawPath.matches(Regex("/tree/[^/]+/document/[^/]+"))
    }
}
