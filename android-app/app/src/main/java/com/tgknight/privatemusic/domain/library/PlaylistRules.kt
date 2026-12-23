package com.tgknight.privatemusic.domain.library

object PlaylistRules {
    const val MAX_DESCRIPTION_LENGTH = 500
    const val MAX_NAME_LENGTH = 40

    fun normalizedName(name: String): String? =
        name.trim().takeIf { it.isNotEmpty() && it.length <= MAX_NAME_LENGTH }
}
