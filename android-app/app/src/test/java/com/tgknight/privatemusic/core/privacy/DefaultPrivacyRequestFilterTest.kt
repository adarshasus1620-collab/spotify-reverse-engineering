package com.tgknight.privatemusic.core.privacy

import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultPrivacyRequestFilterTest {
    private val filter = DefaultPrivacyRequestFilter()

    @Test
    fun allowsHttpsDestinationWithoutEmbeddedCredentials() {
        assertEquals(
            PrivacyDecision.Allowed,
            filter.evaluate(URI("https://music.example/search"))
        )
    }

    @Test
    fun blocksHttpAndEmbeddedCredentials() {
        assertEquals(
            PrivacyDecision.Blocked("Only encrypted HTTPS requests are allowed"),
            filter.evaluate(URI("http://music.example/search"))
        )
        assertEquals(
            PrivacyDecision.Blocked("The request destination is invalid"),
            filter.evaluate(URI("https://user:secret@music.example/search"))
        )
    }
}
