package com.victorious.launch.core.fleet

/**
 * Icons for fleet apps that are not installed yet, so the Install / Update list shows each app's
 * real icon instead of a letter. The feed has no icon field, so the icon is read from the app's
 * own repo at the exact release tag the feed names, from a few standard places, then the store
 * icon on the repo's default branch ([DEFAULT_BRANCH_PATH] at `HEAD`), so an icon added after the
 * last release still shows. Only
 * raw.githubusercontent.com is contacted, only for repos under [FleetDirectInstall.OWNER],
 * redirects are not followed, and results (hits and misses) are cached.
 */
object FleetIcons {
    const val HOST = "raw.githubusercontent.com"
    const val MAX_BYTES = 512L * 1024
    const val HIT_TTL_MS = 7L * 24 * 60 * 60 * 1000
    const val MISS_TTL_MS = 24L * 60 * 60 * 1000

    /**
     * Where Android projects usually keep a PNG or WebP launcher icon, best first. The app's own
     * launcher icon comes first because it is the icon the app installs with; a fork's store icon
     * can still be the upstream one (VictorSuite's fastlane icon was Termux's on Dec 24, 2026).
     */
    val CANDIDATE_PATHS: List<String> =
        listOf(
            "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png",
            "app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp",
            "app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png",
            "fastlane/metadata/android/en-US/images/icon.png",
        )

    /** Tried on the default branch after the release tag's paths: the launcher icon, then the store icon. */
    const val DEFAULT_BRANCH_LAUNCHER_PATH = "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"

    /** Tried last, on the default branch: the fastlane store icon that each fleet repo carries. */
    const val DEFAULT_BRANCH_PATH = "fastlane/metadata/android/en-US/images/icon.png"

    private val NAME = Regex("^[A-Za-z0-9_.-]+$")

    /** The icon URLs to try for [app], or none when its repo or tag doesn't look safe. */
    fun urls(app: FleetApp): List<String> {
        val owner = if ('/' in app.repo) app.repo.substringBefore('/') else FleetDirectInstall.OWNER
        val name = app.repo.substringAfter('/', app.repo)
        if (!owner.equals(FleetDirectInstall.OWNER, ignoreCase = true)) return emptyList()
        if (!NAME.matches(name) || !NAME.matches(app.releaseTag) || ".." in name || ".." in app.releaseTag) return emptyList()
        val base = "https://$HOST/${FleetDirectInstall.OWNER}/$name"
        return CANDIDATE_PATHS.map { "$base/${app.releaseTag}/$it" } +
            "$base/HEAD/$DEFAULT_BRANCH_LAUNCHER_PATH" +
            "$base/HEAD/$DEFAULT_BRANCH_PATH"
    }

    fun isAllowedIconUrl(url: String): Boolean =
        url.startsWith("https://$HOST/${FleetDirectInstall.OWNER}/") && ".." !in url && '?' !in url && '#' !in url

    /** PNG or WebP by their first bytes; anything else is refused before decoding. */
    fun looksLikeImage(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val png = bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() && bytes[2] == 'N'.code.toByte() && bytes[3] == 'G'.code.toByte()
        val webp = String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP"
        return png || webp
    }

    /** Whether a cached hit or miss written at [savedAtMs] is still good at [nowMs]. */
    fun fresh(savedAtMs: Long, nowMs: Long, hit: Boolean): Boolean =
        nowMs - savedAtMs in 0..(if (hit) HIT_TTL_MS else MISS_TTL_MS)

    /** A safe file name for the cache: the application id, plus the tag so a new release refreshes it. */
    fun cacheName(app: FleetApp): String? {
        val id = app.applicationId
        if (!NAME.matches(id) || !NAME.matches(app.releaseTag)) return null
        // "v2": icons cached before the launcher icon came first are fetched again.
        return "v2-$id@${app.releaseTag}"
    }
}
