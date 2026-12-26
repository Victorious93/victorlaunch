package com.victorious.launch.core.launcher

/** Display preferences only. No permissions, commands or executable plug-ins. */
enum class SpacePanel { SEARCH, SHELF, DEVELOPER_TOOLS, FLEET, AI }

data class SpaceView(val id: String, val panels: Set<SpacePanel>)

object VictorSpaces {
    const val PERSONAL = "personal"

    /** The caller supplies loaded layouts and independently verified panel availability. */
    fun resolve(
        selected: String?,
        layouts: Map<String, Set<SpacePanel>>,
        available: Set<SpacePanel>,
        safeMode: Boolean = false,
    ): SpaceView {
        if (safeMode) return SpaceView(PERSONAL, emptySet())
        val id = selected?.takeIf { it.isNotBlank() && it in layouts } ?: PERSONAL
        return SpaceView(id, layouts[id].orEmpty().intersect(available))
    }
}
