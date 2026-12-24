package com.tgknight.privatemusic.data.local

import org.junit.Assert.*
import org.junit.Test

class MetadataTest {
    @Test fun missingTagsUseFallbacks() {
        assertNull(cleanTag(" <unknown> "))
        assertNull(cleanTag("   "))
        assertEquals("Title", cleanTag("  Title "))
    }

    @Test fun limitsProviderTagLength() = assertEquals(512, cleanTag("a".repeat(10000))!!.length)

    @Test fun artworkLimits() {
        assertNull(artworkSample(99999, 1, 160))
        assertNull(artworkSample(-1, -1, 160))
        assertEquals(16, artworkSample(2048, 960, 160))
        assertEquals(640, artworkBucket(1200, true))
        assertEquals(1024, artworkBucket(1200, false))
    }
}
