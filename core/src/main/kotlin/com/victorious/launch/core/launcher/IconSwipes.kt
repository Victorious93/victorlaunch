package com.victorious.launch.core.launcher

import kotlin.math.abs

/**
 * Per-icon swipe-up actions, Nova style: tap opens the app as usual, a swipe up on the same home
 * icon runs a second action. Stored as `package=ACTION[:target package]` lines. Icons without a
 * binding never react to swipes, so the home screen's own swipe-up keeps working over them.
 */
object IconSwipes {
    /** Actions offered for an icon swipe; NOOP means "no swipe action". */
    /**
     * Home gesture actions, minus Jump to a page and app shortcuts (they need pickers the icon
     * dialog doesn't have) and Page overview (a gesture on home, not on one icon).
     */
    val ACTIONS: List<GestureAction> =
        GestureMap.USER_ACTIONS - GestureAction.JUMP_TO_PAGE - GestureAction.APP_SHORTCUT - GestureAction.PAGE_OVERVIEW

    fun encode(bindings: Map<String, GestureBinding>): String =
        bindings.entries
            .filter { (pkg, b) -> pkg.isNotBlank() && isUsable(b) }
            .sortedBy { it.key }
            .joinToString("\n") { (pkg, b) ->
                val suffix = if (b.action == GestureAction.LAUNCH_APP) ":${b.packageName}" else ""
                "$pkg=${b.action.name}$suffix"
            }

    /** Tolerant: unknown actions, blank packages and LAUNCH_APP without a target are skipped. */
    fun decode(raw: String?): Map<String, GestureBinding> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, GestureBinding>()
        raw.lineSequence().forEach { line ->
            val eq = line.indexOf('=')
            if (eq <= 0) return@forEach
            val pkg = line.substring(0, eq).trim()
            if (pkg.isEmpty() || pkg.any { it.isWhitespace() }) return@forEach
            val rhs = line.substring(eq + 1).trim()
            val colon = rhs.indexOf(':')
            val name = if (colon >= 0) rhs.substring(0, colon) else rhs
            val action = ACTIONS.firstOrNull { it.name == name } ?: return@forEach
            val target = if (colon >= 0) rhs.substring(colon + 1).trim().ifBlank { null } else null
            val b = GestureBinding(action, if (action == GestureAction.LAUNCH_APP) target else null)
            if (isUsable(b)) out[pkg] = b
        }
        return out
    }

    /** Sets or clears (NOOP) the swipe action for [pkg]. */
    fun set(bindings: Map<String, GestureBinding>, pkg: String, binding: GestureBinding): Map<String, GestureBinding> =
        if (!isUsable(binding)) bindings - pkg else bindings + (pkg to binding)

    fun isUsable(b: GestureBinding): Boolean =
        b.action != GestureAction.NOOP && b.action in ACTIONS &&
            (b.action != GestureAction.LAUNCH_APP || !b.packageName.isNullOrBlank())

    /** An upward drag past [threshold] that is mostly vertical. */
    fun isSwipeUp(dx: Float, dy: Float, threshold: Float): Boolean = dy < -threshold && abs(dy) > abs(dx) * 1.2f
}
