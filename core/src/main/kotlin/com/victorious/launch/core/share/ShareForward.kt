package com.victorious.launch.core.share

/**
 * Rules for what Share to fleet passes on. The share sheet is exported, so the incoming intent
 * can come from any app with any action, flags and URIs. Only a plain share is forwarded, and
 * only content another app owns: VictorLaunch must not hand its own providers' URIs, or local
 * files, to a fleet app on someone else's behalf.
 */
object ShareForward {
    const val ACTION_SEND = "android.intent.action.SEND"
    const val ACTION_SEND_MULTIPLE = "android.intent.action.SEND_MULTIPLE"

    /** Extras copied as plain text. Everything else in the incoming intent is dropped. */
    val TEXT_EXTRAS: List<String> =
        listOf("android.intent.extra.TEXT", "android.intent.extra.SUBJECT", "android.intent.extra.HTML_TEXT", "android.intent.extra.TITLE")

    fun isShareAction(action: String?): Boolean = action == ACTION_SEND || action == ACTION_SEND_MULTIPLE

    /**
     * A shared stream may be forwarded only if it is a `content://` URI from a provider that
     * isn't VictorLaunch's own ([ownPackage] and anything under it, e.g. `.shizuku`).
     */
    fun isForwardableStream(scheme: String?, authority: String?, ownPackage: String, ownAuthorities: Collection<String> = emptyList()): Boolean {
        if (!scheme.equals("content", ignoreCase = true)) return false
        val auth = authority?.substringAfterLast('@')?.lowercase()?.takeIf { it.isNotBlank() } ?: return false
        val own = ownPackage.lowercase()
        if (auth == own || auth.startsWith("$own.")) return false
        return ownAuthorities.none { it.equals(auth, ignoreCase = true) }
    }
}
