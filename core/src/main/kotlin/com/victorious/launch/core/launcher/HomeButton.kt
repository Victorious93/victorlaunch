package com.victorious.launch.core.launcher

/**
 * What a Home press does while VictorLaunch is already in front (Nova's "home button action").
 * A press that brings home back from another app is not a home-button press and goes nowhere here.
 */
object HomeButton {
    enum class Press {
        /** A panel (drawer, search, Settings and so on) is open: close it. */
        CLOSE_PANEL,

        /** Home is showing another page: go back to the main page. */
        GO_TO_MAIN_PAGE,

        /** Already on the main page with nothing open: run the action picked for [HomeGesture.HOME_BUTTON]. */
        RUN_ACTION,

        /** Already on the main page and no action is picked. */
        NOTHING,
    }

    fun decide(panelOpen: Boolean, currentPage: Int, mainPage: Int, binding: GestureBinding): Press =
        when {
            panelOpen -> Press.CLOSE_PANEL
            currentPage != mainPage -> Press.GO_TO_MAIN_PAGE
            binding.action == GestureAction.NOOP -> Press.NOTHING
            else -> Press.RUN_ACTION
        }

    /**
     * True when a HOME intent reached an activity that was already showing, the way Launcher3 tells:
     * it had window focus and the intent did not bring it to the front from behind another app.
     */
    fun isPressWhileShowing(hadWindowFocus: Boolean, broughtToFront: Boolean): Boolean = hadWindowFocus && !broughtToFront

    /** What a HOME intent that reached VictorLaunch means. */
    enum class Arrival {
        /** Home was already in front: a real Home press, handled by [decide]. */
        PRESS_WHILE_SHOWING,

        /**
         * Home came back from another app. The app drawer closes on this one press, as in Launcher3,
         * so a person who opened an app from the drawer lands on home and not back in the drawer.
         * Before 2026-12-24 the drawer stayed open and needed a second Home press.
         */
        RETURN_FROM_APP,
    }

    fun arrival(hadWindowFocus: Boolean, broughtToFront: Boolean): Arrival =
        if (isPressWhileShowing(hadWindowFocus, broughtToFront)) Arrival.PRESS_WHILE_SHOWING else Arrival.RETURN_FROM_APP
}
