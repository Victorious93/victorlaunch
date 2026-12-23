package com.victorious.launch.core.setup

/**
 * First-run setup guide: the order of the steps, when the guide opens by itself,
 * and how far along it is. The Android checks and the screens live in :app
 * (`setup/SetupChecks.kt`, `setup/SetupScreen.kt`); this file holds the rules
 * so they can be unit-tested.
 *
 * Victorious Framework
 */
enum class SetupStep(
    val key: String,
    /** Recommended for every install. The others only matter for the features they unlock. */
    val recommended: Boolean,
) {
    HOME("home", recommended = true),
    NOTIFICATIONS("notifications", recommended = false),
    USAGE_ACCESS("usage_access", recommended = false),
    INSTALL_APPS("install_apps", recommended = false),
    HIDE_AND_LOCK("hide_and_lock", recommended = true),
    DROIDCOMMAND("droidcommand", recommended = false),
    WORK_PROFILE("work_profile", recommended = false),
    SHIZUKU("shizuku", recommended = false),
    ACCESSIBILITY("accessibility", recommended = false),
    ;

    companion object {
        fun fromKey(key: String): SetupStep? = entries.firstOrNull { it.key == key }
    }
}

/** What one step looks like right now. */
enum class StepState {
    /** The phone already has what this step asks for. */
    DONE,

    /** Not set yet. */
    TODO,

    /** Not set, and the user tapped Skip on it. */
    SKIPPED,

    /** This phone can't do it (for example no work profile support). */
    UNAVAILABLE,
}

object SetupGuide {
    /** Stored guide states. A missing value means VictorLaunch has not decided yet. */
    const val STATE_PENDING = "pending"
    const val STATE_FINISHED = "finished"
    const val STATE_SKIPPED = "skipped"

    /** An install that was already in use before the guide existed. It never opens by itself. */
    const val STATE_EXISTING = "existing_install"

    private val KNOWN = setOf(STATE_PENDING, STATE_FINISHED, STATE_SKIPPED, STATE_EXISTING)

    val steps: List<SetupStep> = SetupStep.entries.toList()

    /**
     * Decides the guide's state the first time it is asked, and keeps whatever was stored after that.
     *
     * A fresh install opens the guide. So does an update on a phone where VictorLaunch is not the
     * Home app yet (it was installed but never set up). An install that is already the Home app is
     * left alone; its owner can open the guide from Settings.
     */
    fun resolve(stored: String?, freshInstall: Boolean, isDefaultHome: Boolean): String {
        if (stored != null && stored in KNOWN) return stored
        return if (freshInstall || !isDefaultHome) STATE_PENDING else STATE_EXISTING
    }

    /** Only a pending guide opens on its own. Finished or skipped guides open from Settings. */
    fun shouldAutoOpen(state: String): Boolean = state == STATE_PENDING

    /** Done and Unavailable count as handled; Skipped counts too, since the user chose it. */
    fun isHandled(state: StepState): Boolean = state != StepState.TODO

    fun stateOf(step: SetupStep, done: Set<SetupStep>, unavailable: Set<SetupStep>, skipped: Set<SetupStep>): StepState =
        when {
            step in done -> StepState.DONE
            step in unavailable -> StepState.UNAVAILABLE
            step in skipped -> StepState.SKIPPED
            else -> StepState.TODO
        }

    fun states(done: Set<SetupStep>, unavailable: Set<SetupStep>, skipped: Set<SetupStep>): Map<SetupStep, StepState> =
        steps.associateWith { stateOf(it, done, unavailable, skipped) }

    /** Counts of steps done out of the steps this phone can do. */
    fun progress(states: Map<SetupStep, StepState>): Pair<Int, Int> {
        val possible = states.values.count { it != StepState.UNAVAILABLE }
        val done = states.values.count { it == StepState.DONE }
        return done to possible
    }

    /** Index of the first step still to do after [from], or null when the rest are handled. */
    fun nextTodo(states: Map<SetupStep, StepState>, from: Int): Int? {
        for (i in (from + 1) until steps.size) {
            if (states[steps[i]] == StepState.TODO) return i
        }
        return null
    }

    /** Recommended steps that are still to do, for the summary page. */
    fun recommendedLeft(states: Map<SetupStep, StepState>): List<SetupStep> =
        steps.filter { it.recommended && states[it] == StepState.TODO }

    /** Stored form of the skipped set: step keys, comma separated. Unknown keys are dropped. */
    fun encodeSkipped(skipped: Set<SetupStep>): String = steps.filter { it in skipped }.joinToString(",") { it.key }

    fun decodeSkipped(raw: String?): Set<SetupStep> =
        raw.orEmpty().split(',').mapNotNull { SetupStep.fromKey(it.trim()) }.toSet()
}
