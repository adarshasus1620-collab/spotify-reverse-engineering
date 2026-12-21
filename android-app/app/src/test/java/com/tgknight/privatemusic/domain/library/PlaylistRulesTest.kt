package com.tgknight.privatemusic.domain.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistRulesTest {
    @Test
    fun trimsValidNameAndRejectsEmptyOrOverlongNames() {
        assertEquals("Road home", PlaylistRules.normalizedName("  Road home  "))
        assertNull(PlaylistRules.normalizedName("  "))
        assertNull(PlaylistRules.normalizedName("x".repeat(PlaylistRules.MAX_NAME_LENGTH + 1)))
    }
}
