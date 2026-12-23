package com.victorious.launch.github

import android.content.Context
import com.victorious.launch.BuildConfig
import com.victorious.launch.core.github.DeviceCode
import com.victorious.launch.core.github.DevicePoll
import com.victorious.launch.core.github.GitHubDeviceFlow
import com.victorious.launch.core.github.UserRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Network side of "Sign in with GitHub". Posts only to github.com's two device-flow endpoints,
 * never follows redirects, never logs the token. The token goes straight into [GitHubTokenStore].
 */
object GitHubDeviceAuth {
    /** The client ID to use: one typed in Settings, else the one built in, else none. */
    fun clientId(context: Context): String? {
        val typed = GitHubPrefs(context).clientIdOverride()
        if (GitHubDeviceFlow.isValidClientId(typed)) return typed!!.trim()
        val built = BuildConfig.GITHUB_OAUTH_CLIENT_ID
        return if (GitHubDeviceFlow.isValidClientId(built)) built else null
    }

    suspend fun start(clientId: String): DeviceCode =
        withContext(Dispatchers.IO) {
            val body = post(GitHubDeviceFlow.DEVICE_CODE_URL, GitHubDeviceFlow.codeRequestBody(clientId))
            GitHubDeviceFlow.parseDeviceCode(body)
                ?: throw IOException(
                    com.victorious.launch.core.github.GitHubParse.message(body).ifBlank { "GitHub didn't send a sign-in code" },
                )
        }

    /** Asks until the user approves, denies or the code runs out. */
    suspend fun waitForToken(clientId: String, code: DeviceCode): DevicePoll {
        var interval = code.intervalSec
        val deadline = System.currentTimeMillis() + code.expiresInSec * 1000L
        while (System.currentTimeMillis() < deadline) {
            delay(interval * 1000L)
            val answer =
                try {
                    withContext(Dispatchers.IO) { post(GitHubDeviceFlow.TOKEN_URL, GitHubDeviceFlow.tokenRequestBody(clientId, code.deviceCode)) }
                } catch (_: IOException) {
                    continue // a dropped connection: try again on the next tick
                }
            when (val poll = GitHubDeviceFlow.parsePoll(answer, interval)) {
                is DevicePoll.Pending -> interval = poll.intervalSec
                else -> return poll
            }
        }
        return DevicePoll.Expired
    }

    suspend fun login(token: String): String? =
        withContext(Dispatchers.IO) {
            (GitHubClient(token).get(GitHubDeviceFlow.USER_URL) as? GitHubClient.Result.Ok)?.let { GitHubDeviceFlow.parseLogin(it.response.body) }
        }

    suspend fun repos(token: String): List<UserRepo> =
        withContext(Dispatchers.IO) {
            when (val r = GitHubClient(token).get(GitHubDeviceFlow.REPOS_URL)) {
                is GitHubClient.Result.Ok -> GitHubDeviceFlow.parseRepos(r.response.body)
                is GitHubClient.Result.Err -> throw IOException(r.error.message)
            }
        }

    private fun post(url: String, form: String): String {
        if (!GitHubDeviceFlow.isAllowedPostUrl(url)) throw IOException("Blocked: not a GitHub sign-in address")
        val conn = URL(url).openConnection() as? HttpsURLConnection ?: throw IOException("Blocked: not https")
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.useCaches = false
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.setRequestProperty("User-Agent", "VictorLaunch")
            conn.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299 && text.isBlank()) throw IOException("GitHub answered $status")
            return text
        } finally {
            conn.disconnect()
        }
    }
}
