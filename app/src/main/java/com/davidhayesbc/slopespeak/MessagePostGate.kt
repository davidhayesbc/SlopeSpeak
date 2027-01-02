package com.davidhayesbc.slopespeak

/** Structural prefilter only. An accepted category still MUST pass ranking, conversation
 * policy and explicit fresh MessagingStyle extraction. Never use title/body fallbacks.
 */
internal object MessagePostGate {
    fun reject(category: String?, secret: Boolean, summary: Boolean, ongoing: Boolean): String? = when {
        secret -> "Secret notification ignored"
        summary -> "Group summary notification ignored"
        ongoing -> "Ongoing notification ignored"
        // Native category is optional. Social/null may be a real chat, but never suffice alone.
        category == null || category == "msg" || category == "social" -> null
        else -> "Unsupported notification category ignored"
    }
}
