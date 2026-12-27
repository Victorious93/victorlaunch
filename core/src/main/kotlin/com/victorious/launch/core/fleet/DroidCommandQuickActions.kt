package com.victorious.launch.core.fleet

/**
 * The DroidCommand AI widget's buttons. Four open DroidCommand's own screens through the actions
 * its launcher shortcuts already use; Ask opens VictorLaunch's Ask DroidCommand box, which sends a
 * question only after DroidCommand asks you to allow it on the phone. Nothing here runs a command.
 */
enum class DroidCommandQuickAction(
    /** The intent action DroidCommand's MainActivity takes, or null for Ask. */
    val action: String?,
    val label: String,
) {
    CHAT("ai.droidcommand.app.action.OPEN_CHAT", "Chat"),
    TOOLBOX("ai.droidcommand.app.action.OPEN_TOOLBOX", "Toolbox"),
    NOTES("ai.droidcommand.app.action.OPEN_NOTES", "Notes"),
    AUTOMATION("ai.droidcommand.app.action.OPEN_AUTOMATION", "Automation"),
    ASK(null, "Ask"),
    ;

    companion object {
        /** Reads the name a widget button carries; anything else gives null, so nothing opens. */
        fun fromName(name: String?): DroidCommandQuickAction? = entries.firstOrNull { it.name == name }

        /** What the widget says under its title. */
        fun subtitle(ready: Boolean): String =
            if (ready) "Ask asks you on the phone before anything is sent" else "Install DroidCommand AI from the fleet, or switch its add-on on"
    }
}
