package com.victorious.launch

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import com.victorious.launch.core.island.InactivityWipeSettings
import com.victorious.launch.core.island.WipeClock
import com.victorious.launch.island.wipe.InactivityWipeController
import com.victorious.launch.island.wipe.InactivityWipeStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The inactivity wipe's Android side: what is exported, what the store keeps, and what a check does with no work profile. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class InactivityWipeWiringTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val pkg = "com.victorious.launch"
    private val longAgo = WipeClock(wallMs = 0L, elapsedMs = 0L, bootCount = 99)

    @Test
    fun onlyTheBootReceiverIsExported() {
        val pm = app.packageManager
        assertFalse(pm.getReceiverInfo(ComponentName(pkg, "$pkg.island.wipe.InactivityWipeAlarmReceiver"), PackageManager.GET_META_DATA).exported)
        assertTrue(pm.getReceiverInfo(ComponentName(pkg, "$pkg.island.wipe.InactivityWipeBootReceiver"), PackageManager.GET_META_DATA).exported)
    }

    @Test
    fun offByDefaultAndTurningItOnStartsAFullCountdown() {
        val store = InactivityWipeStore(app)
        assertFalse(store.settings().enabled)
        assertNull(store.lastUnlock())
        val now = InactivityWipeStore.now(app)
        store.setSettings(InactivityWipeSettings(enabled = true), now)
        assertEquals(now, store.lastUnlock()?.let { WipeClock(it.wallMs, it.elapsedMs, it.bootCount) })
        store.setSettings(InactivityWipeSettings(enabled = false), now)
        assertNull(store.lastUnlock())
    }

    @Test
    fun anUnlockBeforeTheDeadlineResetsTheCountdown() {
        val store = InactivityWipeStore(app)
        val earlier = InactivityWipeStore.now(app).let { it.copy(wallMs = it.wallMs - InactivityWipeSettings.HOUR_MS, bootCount = 99) }
        store.setSettings(InactivityWipeSettings(enabled = true), earlier)
        InactivityWipeController.onUnlock(app)
        val mark = store.lastUnlock() ?: throw AssertionError("no unlock recorded")
        assertNotEquals(99, mark.bootCount)
        assertTrue(store.settings().enabled)
    }

    @Test
    fun anOverdueCheckWithNoWorkProfileErasesNothingAndTurnsItselfOff() {
        val store = InactivityWipeStore(app)
        store.setSettings(InactivityWipeSettings(enabled = true), longAgo)
        InactivityWipeController.check(app)
        assertFalse(store.settings().enabled)
        assertNull(store.lastUnlock())
    }

    @Test
    fun anUnlockAfterTheDeadlineDoesNotResetIt() {
        val store = InactivityWipeStore(app)
        store.setSettings(InactivityWipeSettings(enabled = true), longAgo)
        InactivityWipeController.onUnlock(app)
        // With no work profile there is nothing to erase, so it turns off instead of recording the late unlock.
        assertFalse(store.settings().enabled)
        assertNull(store.lastUnlock())
    }

    @Test
    fun theRemoteWipeIsOffByDefaultAndStartsNothingWithNoWorkProfile() {
        val store = InactivityWipeStore(app)
        assertFalse(store.remoteWipeEnabled())
        store.setRemoteWipeEnabled(true)
        assertEquals(InactivityWipeController.RemoteWipeStart.NO_ISLAND, InactivityWipeController.remoteWipe(app, "w-0123456789"))
        assertNull(store.remoteWipeId())
        assertTrue(store.remoteWipeEnabled())
    }

    @Test
    fun anAcceptedRemoteWipeIsSeenDoneOnceIslandIsGoneAndTurnsBothSwitchesOff() {
        val store = InactivityWipeStore(app)
        store.setRemoteWipeEnabled(true)
        store.setSettings(InactivityWipeSettings(enabled = false), InactivityWipeStore.now(app))
        store.markRemoteWipe("w-0123456789", 1L)
        // A second request while one is under way starts nothing new.
        assertEquals(InactivityWipeController.RemoteWipeStart.ALREADY_UNDER_WAY, InactivityWipeController.remoteWipe(app, "w-other-id-99"))
        InactivityWipeController.check(app)
        assertNull(store.remoteWipeId())
        assertFalse(store.remoteWipeEnabled())
        assertFalse(store.settings().enabled)
    }
}
