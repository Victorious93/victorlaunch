package com.victorious.launch.core

import com.victorious.launch.core.github.DevicePoll
import com.victorious.launch.core.github.GitHubDeviceFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubDeviceFlowTest {
    @Test
    fun deviceCodeIsReadAndOnlyGitHubPagesAreOpened() {
        val ok = GitHubDeviceFlow.parseDeviceCode("""{"device_code":"d","user_code":"ABCD-1234","verification_uri":"https://github.com/login/device","expires_in":899,"interval":5}""")!!
        assertEquals("ABCD-1234", ok.userCode)
        assertEquals(5, ok.intervalSec)
        val evil = GitHubDeviceFlow.parseDeviceCode("""{"device_code":"d","user_code":"X","verification_uri":"https://evil.example/login"}""")!!
        assertEquals(GitHubDeviceFlow.VERIFY_URL, evil.verificationUri)
        assertNull(GitHubDeviceFlow.parseDeviceCode("""{"error":"bad"}"""))
    }

    @Test
    fun pollAnswersMapToStates() {
        assertEquals(DevicePoll.Token("gho_abc", "repo"), GitHubDeviceFlow.parsePoll("""{"access_token":"gho_abc","scope":"repo"}""", 5))
        assertEquals(DevicePoll.Pending(5), GitHubDeviceFlow.parsePoll("""{"error":"authorization_pending"}""", 5))
        assertEquals(DevicePoll.Pending(10), GitHubDeviceFlow.parsePoll("""{"error":"slow_down"}""", 5))
        assertEquals(DevicePoll.Pending(15), GitHubDeviceFlow.parsePoll("""{"error":"slow_down","interval":15}""", 5))
        assertEquals(DevicePoll.Expired, GitHubDeviceFlow.parsePoll("""{"error":"expired_token"}""", 5))
        assertEquals(DevicePoll.Denied, GitHubDeviceFlow.parsePoll("""{"error":"access_denied"}""", 5))
        assertTrue(GitHubDeviceFlow.parsePoll("nonsense", 5) is DevicePoll.Failed)
    }

    @Test
    fun bodiesClientIdsAndUrls() {
        assertTrue(GitHubDeviceFlow.codeRequestBody("Ov23liABCDEFGHIJ1234").startsWith("client_id=Ov23liABCDEFGHIJ1234&scope=repo+read%3Auser"))
        assertTrue(GitHubDeviceFlow.isValidClientId("Ov23liABCDEFGHIJ1234"))
        assertFalse(GitHubDeviceFlow.isValidClientId("short"))
        assertFalse(GitHubDeviceFlow.isValidClientId("has spaces in it 123456"))
        assertTrue(GitHubDeviceFlow.isAllowedPostUrl(GitHubDeviceFlow.TOKEN_URL))
        assertFalse(GitHubDeviceFlow.isAllowedPostUrl("https://github.com/login/oauth/authorize"))
    }

    @Test
    fun loginAndRepos() {
        assertEquals("Victorious93", GitHubDeviceFlow.parseLogin("""{"login":"Victorious93"}"""))
        assertNull(GitHubDeviceFlow.parseLogin("""{"login":"bad name"}"""))
        val repos = GitHubDeviceFlow.parseRepos("""[{"full_name":"a/b","private":true,"description":"x"},{"full_name":"not a slug"},{"nope":1}]""")
        assertEquals(1, repos.size)
        assertEquals("a/b", repos[0].slug.full)
        assertTrue(repos[0].isPrivate)
    }
}
