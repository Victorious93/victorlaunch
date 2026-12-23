package com.victorious.launch.core.github

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder

/** The code GitHub shows the user, and how often to ask whether they entered it. */
data class DeviceCode(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val expiresInSec: Int,
    val intervalSec: Int,
)

sealed class DevicePoll {
    data class Token(val accessToken: String, val scope: String) : DevicePoll()

    /** Not entered yet: ask again after [intervalSec]. */
    data class Pending(val intervalSec: Int) : DevicePoll()

    object Expired : DevicePoll()

    object Denied : DevicePoll()

    data class Failed(val message: String) : DevicePoll()
}

/** One of the user's repositories, for the picker. */
data class UserRepo(val slug: RepoSlug, val isPrivate: Boolean, val description: String?)

/**
 * GitHub's device flow (RFC 8628): VictorLaunch asks github.com for a short code, the user
 * enters it at github.com/login/device and approves, and VictorLaunch gets a token. No password
 * or client secret is in the app; only the public client ID of the user's own OAuth app.
 */
object GitHubDeviceFlow {
    const val DEVICE_CODE_URL = "https://github.com/login/device/code"
    const val TOKEN_URL = "https://github.com/login/oauth/access_token"
    const val VERIFY_URL = "https://github.com/login/device"
    const val GRANT = "urn:ietf:params:oauth:grant-type:device_code"

    /** Read access to private repos needs the classic `repo` scope; the widgets only read. */
    const val SCOPE = "repo read:user"
    const val USER_URL = "${GitHubApi.ORIGIN}/user"
    const val REPOS_URL = "${GitHubApi.ORIGIN}/user/repos?per_page=100&sort=pushed&affiliation=owner,collaborator,organization_member"

    private val CLIENT_ID = Regex("^[A-Za-z0-9.]{16,40}$")
    private val json = Json { ignoreUnknownKeys = true }

    fun isValidClientId(raw: String?): Boolean = raw != null && CLIENT_ID.matches(raw.trim())

    /** Only the two github.com sign-in endpoints are ever posted to. */
    fun isAllowedPostUrl(url: String): Boolean = url == DEVICE_CODE_URL || url == TOKEN_URL

    fun codeRequestBody(clientId: String): String = form("client_id" to clientId.trim(), "scope" to SCOPE)

    fun tokenRequestBody(clientId: String, deviceCode: String): String =
        form("client_id" to clientId.trim(), "device_code" to deviceCode, "grant_type" to GRANT)

    private fun form(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") { (k, v) -> URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8") }

    fun parseDeviceCode(body: String): DeviceCode? {
        val o = obj(body) ?: return null
        val device = o.str("device_code") ?: return null
        val user = o.str("user_code") ?: return null
        val uri = o.str("verification_uri") ?: VERIFY_URL
        // Never send the user anywhere but GitHub's own page, whatever the answer says.
        val safeUri = if (uri.startsWith("https://github.com/")) uri else VERIFY_URL
        return DeviceCode(device, user, safeUri, o.int("expires_in") ?: 900, (o.int("interval") ?: 5).coerceIn(1, 60))
    }

    /** Reads one poll answer. [currentInterval] grows by 5 s when GitHub says to slow down. */
    fun parsePoll(body: String, currentInterval: Int): DevicePoll {
        val o = obj(body) ?: return DevicePoll.Failed("GitHub sent an answer VictorLaunch can't read")
        o.str("access_token")?.let { return DevicePoll.Token(it, o.str("scope").orEmpty()) }
        return when (o.str("error")) {
            "authorization_pending" -> DevicePoll.Pending(currentInterval)
            "slow_down" -> DevicePoll.Pending((o.int("interval") ?: (currentInterval + 5)).coerceIn(1, 120))
            "expired_token" -> DevicePoll.Expired
            "access_denied" -> DevicePoll.Denied
            "device_flow_disabled" -> DevicePoll.Failed("Device flow is off for this OAuth app. Turn on \"Enable Device Flow\" in its GitHub settings.")
            "incorrect_client_credentials" -> DevicePoll.Failed("GitHub doesn't know this client ID.")
            null -> DevicePoll.Failed("GitHub sent no token")
            else -> DevicePoll.Failed(GitHubApi.redact(o.str("error_description") ?: o.str("error") ?: "Sign-in failed"))
        }
    }

    fun parseLogin(body: String): String? = obj(body)?.str("login")?.takeIf { it.matches(Regex("^[A-Za-z0-9-]{1,39}$")) }

    fun parseRepos(body: String): List<UserRepo> {
        val arr = try {
            json.parseToJsonElement(body) as? JsonArray
        } catch (_: Exception) {
            null
        } ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val slug = o.str("full_name")?.let { GitHubApi.parseRepo(it) } ?: return@mapNotNull null
            val private = (o["private"]?.jsonPrimitive?.booleanOrNull) ?: false
            UserRepo(slug, private, o.str("description"))
        }
    }

    private fun obj(body: String): JsonObject? =
        try {
            json.parseToJsonElement(body) as? JsonObject
        } catch (_: Exception) {
            null
        }

    private fun JsonObject.str(key: String): String? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.int(key: String): Int? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull
}
