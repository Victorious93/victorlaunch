package com.victorious.launch

import android.app.Application
import android.content.ComponentName
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Widget providers have to be exported, so any app can send them an explicit intent. Refresh
 * (GitHub calls with the user's token, controller pulls, device reads) must only be reachable
 * through these private receivers, which the widgets' own refresh buttons target.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WidgetRefreshGuardTest {
    private val pm get() = RuntimeEnvironment.getApplication().packageManager
    private val pkg = "com.victorious.launch"

    @Test
    fun refreshReceiversAreNotExported() {
        listOf("widgets.WidgetRefreshReceiver", "widgets.GitHubRefreshReceiver", "widgets.DeviceRefreshReceiver").forEach { name ->
            val info = pm.getReceiverInfo(ComponentName(pkg, "$pkg.$name"), 0)
            assertFalse("$name must not be exported", info.exported)
        }
    }
}
