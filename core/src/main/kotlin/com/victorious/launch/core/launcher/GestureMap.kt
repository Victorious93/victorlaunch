package com.victorious.launch.core.launcher

import kotlin.math.abs

/**
 * Nova-style home gestures. Every gesture in [GestureMap.ASSIGNABLE] can be
 * bound by the user to a [GestureBinding]; swipe left/right stay page turns.
 */
enum class HomeGesture(val label: String) {
    SWIPE_UP("Swipe up"),
    SWIPE_DOWN("Swipe down"),
    SWIPE_LEFT("Swipe left"),
    SWIPE_RIGHT("Swipe right"),
    PINCH_IN("Pinch in"),
    PINCH_OUT("Pinch out"),
    DOUBLE_TAP("Double-tap"),
    TWO_FINGER_SWIPE_UP("Two-finger swipe up"),
    TWO_FINGER_SWIPE_DOWN("Two-finger swipe down"),
    HEADSET_CONNECTED("Headset connected"),
    HEADSET_DISCONNECTED("Headset disconnected"),
    HEADSET_DOUBLE_PRESS("Headset button: double press"),
    HEADSET_TRIPLE_PRESS("Headset button: triple press"),
    HEADSET_LONG_PRESS("Headset button: long press"),
    /** Home pressed while already on the main home page (see [HomeButton]). */
    HOME_BUTTON("Home button, again on home"),
}

enum class GestureAction(val label: String) {
    NOOP("None"),
    OPEN_DRAWER("Open app drawer"),
    EXPAND_NOTIFICATIONS("Expand notifications"),
    OPEN_SEARCH("Open search"),
    OPEN_FLEET_TRAY("Open fleet tray"),
    LAUNCH_APP("Launch app"),
    LOCK_SCREEN("Lock screen (accessibility, opt-in)"),
    OPEN_RECENTS("Recent apps (accessibility, opt-in)"),
    OPEN_TERMINAL("Open VictorSuite terminal"),
    OPEN_TOOLBOX("Open DroidCommand toolbox"),
    ASK_DROIDCOMMAND("Ask DroidCommand"),
    GO_TO_MAIN_PAGE("Go to the main page"),
    EXPAND_QUICK_SETTINGS("Expand quick settings"),
    TOGGLE_DOCK("Show or hide the dock"),
    /** Goes to one pager page, kept in [GestureBinding.packageName] as its number (0 = Fleet dashboard). */
    JUMP_TO_PAGE("Jump to a page"),
    /** Opens one shortcut an app publishes; the target is `package/shortcutId` (see [GestureMap.shortcutOf]). */
    APP_SHORTCUT("Open an app shortcut"),
    PAGE_OVERVIEW("Page overview"),
    NEXT_PAGE("Next page"),
    PREV_PAGE("Previous page"),
}

/**
 * A resolved assignment. [packageName] is the app for [GestureAction.LAUNCH_APP], and the pager
 * page number for [GestureAction.JUMP_TO_PAGE] (see [GestureMap.pageOf]); null for the rest.
 */
data class GestureBinding(val action: GestureAction, val packageName: String? = null) {
    companion object {
        val NONE = GestureBinding(GestureAction.NOOP)
    }
}

object GestureMap {
    val ASSIGNABLE: List<HomeGesture> =
        listOf(
            HomeGesture.SWIPE_UP,
            HomeGesture.SWIPE_DOWN,
            HomeGesture.DOUBLE_TAP,
            HomeGesture.PINCH_IN,
            HomeGesture.PINCH_OUT,
            HomeGesture.TWO_FINGER_SWIPE_UP,
            HomeGesture.TWO_FINGER_SWIPE_DOWN,
            HomeGesture.HOME_BUTTON,
        )

    /** Actions offered in the settings picker. */
    val USER_ACTIONS: List<GestureAction> =
        listOf(
            GestureAction.NOOP,
            GestureAction.OPEN_DRAWER,
            GestureAction.EXPAND_NOTIFICATIONS,
            GestureAction.OPEN_SEARCH,
            GestureAction.OPEN_FLEET_TRAY,
            GestureAction.LAUNCH_APP,
            GestureAction.LOCK_SCREEN,
            GestureAction.OPEN_RECENTS,
            GestureAction.OPEN_TERMINAL,
            GestureAction.OPEN_TOOLBOX,
            GestureAction.ASK_DROIDCOMMAND,
            GestureAction.GO_TO_MAIN_PAGE,
            GestureAction.EXPAND_QUICK_SETTINGS,
            GestureAction.TOGGLE_DOCK,
            GestureAction.JUMP_TO_PAGE,
            GestureAction.APP_SHORTCUT,
            GestureAction.PAGE_OVERVIEW,
        )

    /** Highest pager page a jump may name: the Fleet dashboard (0) plus up to 20 home pages. */
    const val MAX_JUMP_PAGE = 20

    /** Actions that carry a target after a colon when stored. */
    val TARGETED: Set<GestureAction> = setOf(GestureAction.LAUNCH_APP, GestureAction.JUMP_TO_PAGE, GestureAction.APP_SHORTCUT)

    private val PACKAGE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    /** Longest shortcut id kept; real ones are short. */
    const val MAX_SHORTCUT_ID = 200

    /** Target text for an [GestureAction.APP_SHORTCUT] binding. */
    fun shortcutTarget(packageName: String, shortcutId: String): String = "$packageName/$shortcutId"

    /** Package and shortcut id of an [GestureAction.APP_SHORTCUT] binding, or null if malformed. */
    fun shortcutOf(b: GestureBinding): Pair<String, String>? {
        if (b.action != GestureAction.APP_SHORTCUT) return null
        val t = b.packageName ?: return null
        val slash = t.indexOf('/')
        if (slash <= 0) return null
        val pkg = t.substring(0, slash)
        val id = t.substring(slash + 1)
        if (!PACKAGE.matches(pkg) || id.isBlank() || id.length > MAX_SHORTCUT_ID || id.any { it == '\n' || it == '\r' }) return null
        return pkg to id
    }

    /** The page a [GestureAction.JUMP_TO_PAGE] binding goes to, or null if it names none. */
    fun pageOf(b: GestureBinding): Int? =
        if (b.action != GestureAction.JUMP_TO_PAGE) null else b.packageName?.trim()?.toIntOrNull()?.takeIf { it in 0..MAX_JUMP_PAGE }

    /** Keeps a stored target only where the action uses one and it is well formed. */
    fun withTarget(action: GestureAction, target: String?): GestureBinding? =
        when (action) {
            GestureAction.LAUNCH_APP -> target?.takeIf { it.isNotBlank() }?.let { GestureBinding(action, it) }
            GestureAction.JUMP_TO_PAGE -> GestureBinding(action, target).takeIf { pageOf(it) != null }?.let { GestureBinding(action, pageOf(it).toString()) }
            GestureAction.APP_SHORTCUT -> GestureBinding(action, target).takeIf { shortcutOf(it) != null }
            else -> GestureBinding(action)
        }

    /** Headset events, shown in their own section of the gesture settings. */
    val HEADSET_TRIGGERS: List<HomeGesture> =
        listOf(
            HomeGesture.HEADSET_CONNECTED,
            HomeGesture.HEADSET_DISCONNECTED,
            HomeGesture.HEADSET_DOUBLE_PRESS,
            HomeGesture.HEADSET_TRIPLE_PRESS,
            HomeGesture.HEADSET_LONG_PRESS,
        )

    /**
     * Actions offered for headset triggers. A headset can connect while another app is in front,
     * so only actions that make sense from anywhere, plus drawer and search (home only), are offered.
     */
    val TRIGGER_ACTIONS: List<GestureAction> =
        listOf(
            GestureAction.NOOP,
            GestureAction.LAUNCH_APP,
            GestureAction.EXPAND_NOTIFICATIONS,
            GestureAction.EXPAND_QUICK_SETTINGS,
            GestureAction.LOCK_SCREEN,
            GestureAction.OPEN_RECENTS,
            GestureAction.OPEN_DRAWER,
            GestureAction.OPEN_SEARCH,
        )

    fun actionsFor(gesture: HomeGesture): List<GestureAction> =
        if (gesture in HEADSET_TRIGGERS) TRIGGER_ACTIONS else USER_ACTIONS

    /**
     * True for actions that need the home screen in front: they are skipped when a headset
     * trigger fires while another app is open. Android also blocks a launcher's background
     * activity starts, so LAUNCH_APP counts here too.
     */
    fun needsHomeInFront(action: GestureAction): Boolean =
        when (action) {
            GestureAction.NOOP, GestureAction.EXPAND_NOTIFICATIONS, GestureAction.LOCK_SCREEN, GestureAction.OPEN_RECENTS,
            GestureAction.EXPAND_QUICK_SETTINGS,
            -> false
            else -> true
        }

    val DEFAULT: Map<HomeGesture, GestureAction> =
        mapOf(
            HomeGesture.SWIPE_UP to GestureAction.OPEN_DRAWER,
            HomeGesture.SWIPE_DOWN to GestureAction.OPEN_SEARCH,
            HomeGesture.SWIPE_LEFT to GestureAction.NEXT_PAGE,
            HomeGesture.SWIPE_RIGHT to GestureAction.PREV_PAGE,
            HomeGesture.PINCH_IN to GestureAction.OPEN_DRAWER,
            HomeGesture.PINCH_OUT to GestureAction.NOOP,
            HomeGesture.DOUBLE_TAP to GestureAction.NOOP,
            HomeGesture.TWO_FINGER_SWIPE_UP to GestureAction.NOOP,
            HomeGesture.TWO_FINGER_SWIPE_DOWN to GestureAction.EXPAND_NOTIFICATIONS,
            HomeGesture.HEADSET_CONNECTED to GestureAction.NOOP,
            HomeGesture.HEADSET_DISCONNECTED to GestureAction.NOOP,
            HomeGesture.HEADSET_DOUBLE_PRESS to GestureAction.NOOP,
            HomeGesture.HEADSET_TRIPLE_PRESS to GestureAction.NOOP,
            HomeGesture.HEADSET_LONG_PRESS to GestureAction.NOOP,
            HomeGesture.HOME_BUTTON to GestureAction.NOOP,
        )

    fun action(gesture: HomeGesture, overrides: Map<HomeGesture, GestureAction> = emptyMap()): GestureAction =
        overrides[gesture] ?: DEFAULT[gesture] ?: GestureAction.NOOP

    /** User bindings win; a LAUNCH_APP without a package degrades to NOOP. */
    fun resolve(gesture: HomeGesture, bindings: Map<HomeGesture, GestureBinding>): GestureBinding {
        val b = bindings[gesture] ?: GestureBinding(action(gesture))
        if (b.action == GestureAction.LAUNCH_APP && b.packageName.isNullOrBlank()) return GestureBinding.NONE
        if (b.action == GestureAction.JUMP_TO_PAGE && pageOf(b) == null) return GestureBinding.NONE
        if (b.action == GestureAction.APP_SHORTCUT && shortcutOf(b) == null) return GestureBinding.NONE
        return b
    }

    /** True when some home gesture (swipe up by default) still opens the app drawer. */
    fun drawerReachable(bindings: Map<HomeGesture, GestureBinding>): Boolean =
        HomeGesture.entries.any { resolve(it, bindings).action == GestureAction.OPEN_DRAWER }

    /**
     * The drawer button at the end of the dock: hidden once apps are pinned there, but kept when
     * the dock is empty or when no gesture opens the drawer, so the drawer is never unreachable.
     */
    fun showDockDrawerButton(pinnedCount: Int, bindings: Map<HomeGesture, GestureBinding>): Boolean =
        pinnedCount == 0 || !drawerReachable(bindings)

    /** Encodes bindings as `GESTURE=ACTION[:package]` lines. */
    fun encode(bindings: Map<HomeGesture, GestureBinding>): String =
        bindings.entries.joinToString("\n") { (g, b) ->
            val suffix = if (b.action in TARGETED && !b.packageName.isNullOrBlank()) ":${b.packageName}" else ""
            "${g.name}=${b.action.name}$suffix"
        }

    /** Tolerant decoder: unknown gestures/actions and malformed lines are skipped. */
    fun decode(raw: String?): Map<HomeGesture, GestureBinding> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<HomeGesture, GestureBinding>()
        raw.lineSequence().forEach { line ->
            val eq = line.indexOf('=')
            if (eq <= 0) return@forEach
            val gesture = HomeGesture.entries.firstOrNull { it.name == line.substring(0, eq).trim() } ?: return@forEach
            val rhs = line.substring(eq + 1).trim()
            val colon = rhs.indexOf(':')
            val actionName = if (colon >= 0) rhs.substring(0, colon) else rhs
            val action = GestureAction.entries.firstOrNull { it.name == actionName } ?: return@forEach
            val pkg = if (colon >= 0) rhs.substring(colon + 1).trim().ifBlank { null } else null
            out[gesture] = withTarget(action, pkg) ?: return@forEach
        }
        return out
    }

    fun classifyDrag(dx: Float, dy: Float, threshold: Float): HomeGesture? {
        if (dx * dx + dy * dy < threshold * threshold) return null
        return if (abs(dy) >= abs(dx)) {
            if (dy < 0) HomeGesture.SWIPE_UP else HomeGesture.SWIPE_DOWN
        } else {
            if (dx < 0) HomeGesture.SWIPE_LEFT else HomeGesture.SWIPE_RIGHT
        }
    }

    /**
     * Classifies a gesture that had two or more pointers down. A span change of
     * more than [pinchRatio] wins over centroid travel; otherwise vertical
     * centroid travel beyond [threshold] is a two-finger swipe.
     */
    fun classifyMultiTouch(
        startSpan: Float,
        endSpan: Float,
        centroidDy: Float,
        threshold: Float,
        pinchRatio: Float = 0.25f,
    ): HomeGesture? {
        if (startSpan > 0f) {
            val ratio = endSpan / startSpan
            if (ratio < 1f - pinchRatio) return HomeGesture.PINCH_IN
            if (ratio > 1f + pinchRatio) return HomeGesture.PINCH_OUT
        }
        if (abs(centroidDy) < threshold) return null
        return if (centroidDy < 0) HomeGesture.TWO_FINGER_SWIPE_UP else HomeGesture.TWO_FINGER_SWIPE_DOWN
    }

    /** True when two taps are close enough in time and space to be a double-tap. */
    fun isDoubleTap(
        prevUpMs: Long,
        downMs: Long,
        dx: Float,
        dy: Float,
        timeoutMs: Long = 300L,
        slop: Float = 100f,
    ): Boolean = prevUpMs > 0 && downMs - prevUpMs in 0..timeoutMs && dx * dx + dy * dy <= slop * slop
}
