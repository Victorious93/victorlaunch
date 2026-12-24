package com.victorious.launch.core.island

/**
 * The runtime ("dangerous") permissions DroidCommand AI may set for an app inside Island. These are the ones Android
 * itself asks about with Allow / Don't allow, so setting one does only what the owner could do in Island's Settings.
 * Everything else (WRITE_SECURE_SETTINGS, READ_LOGS, ...) is refused. Same list as droidcommand-AI's
 * `RuntimePermissions.ALLOWED`.
 */
object IslandPermissions {
    val ALLOWED: Set<String> =
        setOf(
            "READ_CALENDAR", "WRITE_CALENDAR",
            "CAMERA",
            "READ_CONTACTS", "WRITE_CONTACTS", "GET_ACCOUNTS",
            "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION", "ACCESS_MEDIA_LOCATION",
            "RECORD_AUDIO",
            "READ_PHONE_STATE", "READ_PHONE_NUMBERS", "CALL_PHONE", "ANSWER_PHONE_CALLS", "USE_SIP", "ACCEPT_HANDOVER",
            "READ_CALL_LOG", "WRITE_CALL_LOG",
            "BODY_SENSORS", "BODY_SENSORS_BACKGROUND", "ACTIVITY_RECOGNITION",
            "SEND_SMS", "RECEIVE_SMS", "READ_SMS", "RECEIVE_WAP_PUSH", "RECEIVE_MMS",
            "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE",
            "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_AUDIO", "READ_MEDIA_VISUAL_USER_SELECTED",
            "POST_NOTIFICATIONS",
            "NEARBY_WIFI_DEVICES", "BLUETOOTH_SCAN", "BLUETOOTH_CONNECT", "BLUETOOTH_ADVERTISE", "UWB_RANGING",
        ).mapTo(LinkedHashSet()) { "android.permission.$it" }

    /** granted / denied fix the permission so the app can't change it; default hands it back to the app's own prompt. */
    val STATES: Set<String> = setOf("granted", "denied", "default")
}

/** One Island app change asked over the bridge, checked and ready for the work-profile copy. */
data class IslandAppChange(
    val packageName: String,
    val command: IslandCommand,
    val permission: String = "",
    val grantState: String = "",
) {
    /** What the owner reads on the Allow screen. */
    fun summary(): String =
        when (command) {
            IslandCommand.FREEZE -> "Freeze $packageName in Island: it can't open or run until you unfreeze it."
            IslandCommand.UNFREEZE -> "Unfreeze $packageName in Island."
            IslandCommand.HIDE -> "Hide $packageName in Island: it disappears from Island's apps and can't run until you unhide it."
            IslandCommand.UNHIDE -> "Unhide $packageName in Island."
            IslandCommand.PERMISSION ->
                when (grantState) {
                    "granted" -> "Grant ${permission.removePrefix("android.permission.")} to $packageName in Island, and lock it on."
                    "denied" -> "Deny ${permission.removePrefix("android.permission.")} to $packageName in Island, and lock it off."
                    else -> "Give ${permission.removePrefix("android.permission.")} for $packageName in Island back to the app's own prompt."
                }
            else -> "${command.wire} $packageName in Island"
        }

    fun toRequest(): IslandRequest = IslandRequest(command, packageName, permission = permission, grantState = grantState)
}

object IslandAppControl {
    /** The actions `island.app.set` takes. Clone and the profile-wide commands stay in VictorLaunch's own Island screen. */
    val ACTIONS: Map<String, IslandCommand> =
        mapOf(
            "freeze" to IslandCommand.FREEZE,
            "unfreeze" to IslandCommand.UNFREEZE,
            "hide" to IslandCommand.HIDE,
            "unhide" to IslandCommand.UNHIDE,
        )

    /** `island.app.set`: `package` and `action`, nothing else. A [Result.failure] carries the reason. */
    fun appSet(params: Map<String, String?>): Result<IslandAppChange> {
        (params.keys - setOf("package", "action")).firstOrNull()?.let { return fail("unknown parameter $it") }
        val pkg = params["package"] ?: return fail("package is required")
        val cmd = ACTIONS[params["action"]] ?: return fail("action must be freeze, unfreeze, hide or unhide")
        return check(IslandAppChange(pkg, cmd))
    }

    /** `island.app.permission`: `package`, `permission` (full android.permission name) and `state`, nothing else. */
    fun permission(params: Map<String, String?>): Result<IslandAppChange> {
        (params.keys - setOf("package", "permission", "state")).firstOrNull()?.let { return fail("unknown parameter $it") }
        val pkg = params["package"] ?: return fail("package is required")
        return check(IslandAppChange(pkg, IslandCommand.PERMISSION, params["permission"].orEmpty(), params["state"].orEmpty()))
    }

    private fun check(c: IslandAppChange): Result<IslandAppChange> {
        if (c.packageName == "com.victorious.launch") return fail("VictorLaunch's own Island copy can't be changed this way")
        IslandCommands.check(c.toRequest())?.let { return fail(it) }
        return Result.success(c)
    }

    private fun fail(why: String): Result<IslandAppChange> = Result.failure(IllegalArgumentException(why))
}
