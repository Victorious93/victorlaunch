package com.victorious.launch.core.launcher

/** How an app opens from home, the dock or the drawer (Nova's app open animation). */
enum class OpenAnimation(val title: String) {
    /** Whatever the phone does by default. */
    SYSTEM("System"),
    ZOOM("Zoom"),
    FADE("Fade"),
    SLIDE_UP("Slide up"),
    /** Opens at once, with no animation. */
    NONE("None"),
    ;

    companion object {
        val DEFAULT = SYSTEM

        fun fromName(name: String?): OpenAnimation = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}
