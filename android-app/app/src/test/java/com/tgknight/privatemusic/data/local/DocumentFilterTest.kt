package com.tgknight.privatemusic.data.local

import org.junit.Assert.*
import org.junit.Test

class DocumentFilterTest {
    @Test fun handlesGenericMimeAndCase() {
        for (ext in listOf("MP3", "flac", "wav", "aac", "M4A", "ogg", "opus")) {
            assertTrue(audioCandidate("application/octet-stream", "fixture.$ext"))
        }
    }
    @Test fun skipsUnrelatedFiles() = assertFalse(audioCandidate("text/plain", "file.mp3.txt"))
    @Test fun audioMimeAllowsExtensionlessFiles() = assertTrue(audioCandidate("audio/mpeg", "fixture"))
}
