package com.victorious.launch

import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.UserHandle
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLauncherApps
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Test-only: lets a test hold the installed-app scan until it has looked at the first frame. */
@Implements(LauncherApps::class)
class ShadowLauncherAppsGate : ShadowLauncherApps() {
    @Implementation
    override fun getActivityList(packageName: String?, user: UserHandle): List<LauncherActivityInfo> {
        gate?.await(10, TimeUnit.SECONDS)
        return super.getActivityList(packageName, user)
    }

    companion object {
        @Volatile
        var gate: CountDownLatch? = null
    }
}
