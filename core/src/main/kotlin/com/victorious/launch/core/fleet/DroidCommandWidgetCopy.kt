package com.victorious.launch.core.fleet

/**
 * What the DroidCommand AI widget shows. Ready shows the Ask box and quick buttons; when it can't
 * work yet it shows one card with one button that says what to do, never faint buttons that lead
 * nowhere.
 */
object DroidCommandWidgetCopy {
    enum class State { READY, NOT_INSTALLED, ADDON_OFF }

    /** One row tall: below this height the compact layout shows. */
    const val COMPACT_BELOW_DP = 110

    /** The buttons the two-row layout shows under the Ask box, in order. */
    val FULL_BUTTONS =
        listOf(
            DroidCommandQuickAction.CHAT,
            DroidCommandQuickAction.TOOLBOX,
            DroidCommandQuickAction.NOTES,
            DroidCommandQuickAction.AUTOMATION,
        )

    /** The buttons the one-row layout keeps beside the Ask box. */
    val COMPACT_BUTTONS = listOf(DroidCommandQuickAction.CHAT, DroidCommandQuickAction.TOOLBOX)

    /**
     * A missing or untrusted DroidCommand comes first: switching the add-on on would not help
     * until it is installed from the fleet.
     */
    fun state(installedTrusted: Boolean, addOnOn: Boolean): State =
        when {
            !installedTrusted -> State.NOT_INSTALLED
            !addOnOn -> State.ADDON_OFF
            else -> State.READY
        }

    fun compact(heightDp: Int): Boolean = heightDp in 1 until COMPACT_BELOW_DP

    /** Short labels that fit a quarter of a 4-cell widget. */
    fun buttonLabel(action: DroidCommandQuickAction): String =
        if (action == DroidCommandQuickAction.AUTOMATION) "Automate" else action.label

    fun statusLine(state: State): String =
        when (state) {
            State.READY -> "Ready"
            State.NOT_INSTALLED -> "Not on this phone yet"
            State.ADDON_OFF -> "Switched off in Add-ons"
        }

    /** The one button on a card that can't work yet, or null when ready. */
    fun fixButton(state: State): String? =
        when (state) {
            State.READY -> null
            State.NOT_INSTALLED -> "Get it"
            State.ADDON_OFF -> "Turn on"
        }

    const val ASK_HINT = "Ask DroidCommand…"
    const val ASK_HINT_SHORT = "Ask…"
}
