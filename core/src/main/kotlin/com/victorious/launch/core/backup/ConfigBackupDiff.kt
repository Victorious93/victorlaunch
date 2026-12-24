package com.victorious.launch.core.backup

data class BackupDiffLine(
    val field: String,
    val summary: String,
    val changed: Boolean,
)

/** Human-readable preview of what an import would change. Launcher prefs only. */
object ConfigBackupDiff {
    fun of(live: LauncherPreferences, wouldApply: LauncherPreferences): List<BackupDiffLine> {
        val tabs =
            if (live.drawerTabs == null && wouldApply.drawerTabs == null) {
                emptyList()
            } else {
                listOf(
                    listChange(
                        "Drawer tabs",
                        live.drawerTabs.orEmpty().map { it.title },
                        wouldApply.drawerTabs.orEmpty().map { it.title },
                    ),
                )
            }
        val icons =
            if (live.iconOverrides == null && wouldApply.iconOverrides == null) {
                emptyList()
            } else {
                listOf(mapChange("App icon and name edits", live.iconOverrides.orEmpty(), wouldApply.iconOverrides.orEmpty()))
            }
        val swipes =
            if (live.iconSwipes == null && wouldApply.iconSwipes == null) {
                emptyList()
            } else {
                listOf(mapChange("Icon swipe actions", live.iconSwipes.orEmpty(), wouldApply.iconSwipes.orEmpty()))
            }
        val gestures =
            if (live.gestures == null && wouldApply.gestures == null) {
                emptyList()
            } else {
                listOf(
                    mapChange(
                        "Gestures",
                        live.gestures.orEmpty().mapKeys { it.key.label },
                        wouldApply.gestures.orEmpty().mapKeys { it.key.label },
                    ),
                )
            }
        val shortcuts =
            if (live.customShortcuts == null && wouldApply.customShortcuts == null) {
                emptyList()
            } else {
                listOf(
                    mapChange(
                        "Your search shortcuts",
                        live.customShortcuts.orEmpty().associate { it.name to it.link },
                        wouldApply.customShortcuts.orEmpty().associate { it.name to it.link },
                    ),
                )
            }
        val categories =
            if (live.categoryOverrides == null && wouldApply.categoryOverrides == null) {
                emptyList()
            } else {
                listOf(
                    mapChange(
                        "Drawer category picks",
                        live.categoryOverrides.orEmpty().mapValues { it.value.name },
                        wouldApply.categoryOverrides.orEmpty().mapValues { it.value.name },
                    ),
                )
            }
        val look =
            if (live.homeLook == null && wouldApply.homeLook == null) {
                emptyList()
            } else {
                listOf(lookChange(live.homeLook, wouldApply.homeLook))
            }
        return listOf(
            listChange("Dock", live.dock, wouldApply.dock),
            itemsChange("Workspace", live.workspace.map { it.itemId() }, wouldApply.workspace.map { it.itemId() }),
            listChange("Hidden apps", live.hiddenPackages, wouldApply.hiddenPackages),
            listChange("Locked apps", live.lockedPackages, wouldApply.lockedPackages),
            listChange("Locked folders", live.lockedFolders, wouldApply.lockedFolders),
            scalar("Island tab lock", yn(live.islandTabLocked), yn(wouldApply.islandTabLocked)),
            scalar("Grid columns", live.gridColumns.toString(), wouldApply.gridColumns.toString()),
            scalar(
                "External control",
                "off (never enabled by backup)",
                "off (never enabled by backup)",
            ).copy(changed = false, summary = "stays off (backup cannot enable remote.command)"),
        ) + tabs + icons + swipes + gestures + shortcuts + categories + look
    }

    /** Which home look settings would change, by name. */
    private fun lookChange(
        before: com.victorious.launch.core.launcher.HomeLayoutConfig?,
        after: com.victorious.launch.core.launcher.HomeLayoutConfig?,
    ): BackupDiffLine {
        fun pairs(c: com.victorious.launch.core.launcher.HomeLayoutConfig?) =
            c?.clamped()?.encode()?.split(';')?.associate { it.substringBefore('=') to it.substringAfter('=') }.orEmpty()
        val a = pairs(before)
        val b = pairs(after)
        val changed = b.keys.filter { a[it] != b[it] }
        return if (changed.isEmpty()) {
            BackupDiffLine("Home look", "unchanged", false)
        } else {
            BackupDiffLine("Home look", "changes ${changed.joinToString(", ") { "$it ${a[it] ?: "-"} → ${b[it]}" }}", true)
        }
    }

    /** Apps added, removed or changed between two per-app maps. */
    private fun <V> mapChange(field: String, before: Map<String, V>, after: Map<String, V>): BackupDiffLine {
        if (before == after) return BackupDiffLine(field, "unchanged (${before.size})", false)
        val added = after.keys.filterNot { it in before }
        val removed = before.keys.filterNot { it in after }
        val changed = after.keys.filter { it in before && before[it] != after[it] }
        val bits = mutableListOf("${before.size} → ${after.size}")
        if (added.isNotEmpty()) bits += "added ${added.joinToString(", ")}"
        if (changed.isNotEmpty()) bits += "changed ${changed.joinToString(", ")}"
        if (removed.isNotEmpty()) bits += "removed ${removed.joinToString(", ")}"
        return BackupDiffLine(field, bits.joinToString("; "), true)
    }

    fun render(lines: List<BackupDiffLine>, notes: List<String> = emptyList()): String {
        val body = lines.joinToString("\n") { line ->
            val mark = if (line.changed) "•" else "○"
            "$mark ${line.field}: ${line.summary}"
        }
        val extra = notes.filter { it.isNotBlank() && it != "dryRun: no write" && !it.startsWith("conflictPolicy=") }
        return if (extra.isEmpty()) body else body + "\n\n" + extra.joinToString("\n")
    }

    private fun yn(v: Boolean) = if (v) "on" else "off"

    private fun scalar(field: String, before: String, after: String): BackupDiffLine =
        if (before == after) BackupDiffLine(field, "unchanged ($before)", false)
        else BackupDiffLine(field, "$before → $after", true)

    private fun listChange(field: String, before: List<String>, after: List<String>): BackupDiffLine {
        if (before == after) return BackupDiffLine(field, "unchanged (${before.size})", false)
        val added = after.filterNot { it in before }
        val removed = before.filterNot { it in after }
        val bits = mutableListOf("${before.size} → ${after.size}")
        if (added.isNotEmpty()) bits += "added ${added.joinToString(", ")}"
        if (removed.isNotEmpty()) bits += "removed ${removed.joinToString(", ")}"
        return BackupDiffLine(field, bits.joinToString("; "), true)
    }

    private fun itemsChange(field: String, before: List<String>, after: List<String>): BackupDiffLine =
        listChange(field, before, after)
}
