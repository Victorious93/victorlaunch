package com.victorious.launch.core.fleet

/**
 * The bundled copy of the public fleet download catalog, and the privacy rule for every fleet list.
 *
 * The snapshot (fleet-catalog.json next to this file) is generated from the live feed published by
 * Victorious93/fleet-manifest by scripts/refresh-fleet-catalog.py, which keeps only apps whose
 * GitHub repo is confirmed public. It is used only while no feed has been saved on the phone yet,
 * so the Fleet page and Install / Update know what can be downloaded before the first feed read.
 * Once a feed is saved, the saved feed wins, as before.
 *
 * Privacy: a private repo's app is never listed. Team Victorious is always left out, and so is any
 * app whose repo is in [PRIVATE_REPOS]. The feed itself is published from public repos only; this
 * is a second guard for an older saved feed.
 */
object FleetCatalog {
    const val RESOURCE = "/com/victorious/launch/core/fleet/fleet-catalog.json"
    const val TEAM_VICTORIOUS_REPO = "TeamVictorious"
    const val TEAM_VICTORIOUS_PACKAGE = "com.victorious.teamvictorious"

    /**
     * Repos behind apps in [KnownFleetApps] that were private on GitHub on Dec 27, 2026 (checked
     * with the GitHub API), plus Team Victorious. Compared case-insensitively, by repo name.
     */
    val PRIVATE_REPOS: Set<String> =
        setOf(
            TEAM_VICTORIOUS_REPO,
            "Fleet-Guide",
            "KYC-AuditLab",
            "VictorBase",
            "VictorSignal",
            "VictorMindMap",
            "victortrade",
            "VictorCharge",
            "VictorBreach",
        ).map { it.lowercase() }.toSet()

    private fun repoName(repo: String?): String? {
        val r = repo?.trim().orEmpty()
        if (r.isEmpty()) return null
        return r.substringAfter('/', r).takeIf { it.isNotEmpty() }
    }

    private val privatePackages: Set<String> by lazy {
        setOf(TEAM_VICTORIOUS_PACKAGE) +
            KnownFleetApps.ALL
                .filter { repoName(it.repo)?.lowercase() in PRIVATE_REPOS }
                .flatMap { it.packages }
    }

    /** True when this repo or package belongs to a private app, which must not be listed. */
    fun isPrivate(repo: String?, packages: Collection<String>): Boolean {
        val name = repoName(repo)?.lowercase()
        if (name != null && name in PRIVATE_REPOS) return true
        if (packages.any { it == TEAM_VICTORIOUS_PACKAGE || it.startsWith(TEAM_VICTORIOUS_PACKAGE + ".") }) return true
        return packages.any { it in privatePackages }
    }

    /** The manifest without private apps. */
    fun publicOnly(manifest: FleetManifest): FleetManifest =
        manifest.copy(apps = manifest.apps.filterNot { isPrivate(it.repo, listOf(it.applicationId)) })

    /** The bundled snapshot text, or null when it isn't packaged. */
    fun bundledText(): String? =
        try {
            FleetCatalog::class.java.getResourceAsStream(RESOURCE)?.bufferedReader()?.use { it.readText() }
        } catch (_: Exception) {
            null
        }

    /** The bundled snapshot, public apps only, or null when missing or unreadable. */
    fun bundled(): FleetManifest? {
        val text = bundledText() ?: return null
        return try {
            publicOnly(FleetManifestCodec.parse(text))
        } catch (_: Exception) {
            null
        }
    }

    /**
     * The feed to show: the saved one when there is one, else the bundled snapshot.
     * [saved] is the parsed saved feed, or null when none is saved or it can't be read.
     */
    fun effective(saved: FleetManifest?, bundled: FleetManifest? = bundled()): FleetManifest? =
        saved?.let { publicOnly(it) } ?: bundled
}
