package com.victorious.launch.core.launcher

import com.victorious.launch.core.command.CommandCodec

/**
 * Shortcuts into fleet apps' own screens, opened through their public launch intents only.
 * VictorLaunch runs nothing itself: the terminal and the toolbox ask for anything risky in their own apps.
 */
enum class FleetShortcut(
    val title: String,
    val appName: String,
    val packageName: String,
    /** Null opens the app's launcher screen. */
    val intentAction: String?,
    val keywords: List<String>,
) {
    TERMINAL(
        title = "Terminal",
        appName = "VictorSuite",
        packageName = "com.termux",
        intentAction = null,
        keywords = listOf("terminal", "shell", "console", "command line", "termux", "victorsuite", "adb"),
    ),
    TOOLBOX(
        title = "Toolbox",
        appName = "DroidCommand",
        packageName = "ai.droidcommand.app",
        intentAction = "ai.droidcommand.app.action.OPEN_TOOLBOX",
        keywords = listOf("toolbox", "commands", "droidcommand", "shizuku", "adb", "shell"),
    ),
    ASSISTANT(
        title = "Chat",
        appName = "DroidCommand",
        packageName = "ai.droidcommand.app",
        intentAction = "ai.droidcommand.app.action.OPEN_CHAT",
        keywords = listOf("assistant", "ask", "chat", "droidcommand", "ai"),
    ),
    NOTES(
        title = "Notes",
        appName = "DroidCommand",
        packageName = "ai.droidcommand.app",
        intentAction = "ai.droidcommand.app.action.OPEN_NOTES",
        keywords = listOf("notes", "note", "memo", "droidcommand"),
    ),
    ;

    val label: String get() = "$appName $title"
}

object FleetShortcuts {
    const val MIN_QUERY = 2

    fun forAction(action: GestureAction): FleetShortcut? =
        when (action) {
            GestureAction.OPEN_TERMINAL -> FleetShortcut.TERMINAL
            GestureAction.OPEN_TOOLBOX -> FleetShortcut.TOOLBOX
            GestureAction.ASK_DROIDCOMMAND -> FleetShortcut.ASSISTANT
            else -> null
        }

    /** Shortcuts whose name or a keyword starts with a word of [query]; "> ..." stays with the command palette. */
    fun search(query: String): List<FleetShortcut> {
        val q = query.trim().lowercase()
        if (q.length < MIN_QUERY || CommandCodec.paletteQuery(q) != null) return emptyList()
        return FleetShortcut.entries.filter { s ->
            val words = s.keywords + s.title.lowercase() + s.appName.lowercase()
            words.any { w -> w.startsWith(q) || w.split(' ').any { it.startsWith(q) } }
        }
    }
}
