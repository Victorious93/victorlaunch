package com.victorious.launch.core.fleet

/**
 * The GitHub page behind a fleet app's Open on GitHub menu item. Only repos under
 * [FleetDirectInstall.OWNER] get a link, so a bad feed entry can't point the menu at another site.
 * A private repo's page opens only for someone signed in to GitHub with access to it.
 */
object FleetRepoLinks {
    private val NAME = Regex("^[A-Za-z0-9_.-]{1,100}$")

    /** `https://github.com/Victorious93/<name>` for an owner/name or bare name, else null. */
    fun url(repo: String?): String? {
        val r = repo?.trim().orEmpty()
        if (r.isEmpty()) return null
        val parts = r.split('/')
        val (owner, name) =
            when (parts.size) {
                1 -> FleetDirectInstall.OWNER to parts[0]
                2 -> parts[0] to parts[1]
                else -> return null
            }
        if (!owner.equals(FleetDirectInstall.OWNER, ignoreCase = true)) return null
        if (!NAME.matches(name) || name == "." || name == ".." || name.contains("..")) return null
        return "https://github.com/${FleetDirectInstall.OWNER}/$name"
    }
}
