package com.victorious.launch.core.status

import java.util.concurrent.atomic.AtomicInteger

/**
 * Limits on pulling `node.status.get` from the controller (DroidCommand AI).
 *
 * Every pull binds the controller's bridge service. [gate] lets only one pull run at a time in
 * the whole app, and [TIMEOUT_MS] ends a pull the controller never answers, so a slow or silent
 * controller can never leave more than one binding open.
 *
 * Victorious Framework
 */
object ControllerPull {
    /** A pull that gets no answer in this time ends as unreachable, and its binding is closed. */
    const val TIMEOUT_MS: Long = 10_000L

    /**
     * How often the fleet-widget alarm refreshes widgets while home is not on screen. Home pulls
     * every [StatusFreshness.PULL_INTERVAL_MS] while it is shown; with the screen off nothing is
     * looking, so the alarm runs rarely, and only while a fleet widget is placed.
     */
    const val WIDGET_ALARM_MS: Long = 15L * 60L * 1000L

    /** The alarm runs only while at least one fleet widget exists. */
    fun widgetAlarmNeeded(placedFleetWidgets: Int): Boolean = placedFleetWidgets > 0

    val gate = PullGate()
}

/** One-at-a-time gate. [tryEnter] is false while another pull holds it. */
class PullGate {
    private val open = AtomicInteger(0)

    fun tryEnter(): Boolean = open.compareAndSet(0, 1)

    fun leave() {
        open.set(0)
    }

    fun busy(): Boolean = open.get() != 0
}
