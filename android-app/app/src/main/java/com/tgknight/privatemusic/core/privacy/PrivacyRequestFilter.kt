package com.tgknight.privatemusic.core.privacy

import java.net.URI

sealed interface PrivacyDecision {
    data object Allowed : PrivacyDecision
    data class Blocked(val reason: String) : PrivacyDecision
}

fun interface PrivacyRequestFilter {
    fun evaluate(uri: URI): PrivacyDecision
}

class DefaultPrivacyRequestFilter : PrivacyRequestFilter {
    override fun evaluate(uri: URI): PrivacyDecision {
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return PrivacyDecision.Blocked("Only encrypted HTTPS requests are allowed")
        }
        if (uri.host.isNullOrBlank() || uri.userInfo != null) {
            return PrivacyDecision.Blocked("The request destination is invalid")
        }
        return PrivacyDecision.Allowed
    }
}
