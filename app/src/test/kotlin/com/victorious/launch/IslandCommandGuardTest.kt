package com.victorious.launch

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Island commands can freeze, hide or wipe apps in the work profile. The one exported entry
 * point must need VictorLaunch's own signature permission, and the receiver must stay private.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class IslandCommandGuardTest {
    private val pm get() = RuntimeEnvironment.getApplication().packageManager
    private val pkg = "com.victorious.launch"
    private val permission = "com.victorious.launch.permission.ISLAND_COMMAND"

    @Test
    fun exportedIslandActivityNeedsSignaturePermission() {
        val info = pm.getActivityInfo(ComponentName(pkg, "$pkg.island.IslandActionActivity"), 0)
        assertEquals(permission, info.permission)
        val perm = pm.getPermissionInfo(permission, 0)
        assertEquals(PermissionInfo.PROTECTION_SIGNATURE, perm.protection)
    }

    @Test
    fun islandReceiverIsNotExported() {
        val info = pm.getReceiverInfo(ComponentName(pkg, "$pkg.island.IslandCommandReceiver"), PackageManager.GET_META_DATA)
        assertFalse(info.exported)
    }

    @Test
    fun vaultScreenIsPrivateAndItsShareTargetStartsOff() {
        val screen = pm.getActivityInfo(ComponentName(pkg, "$pkg.island.vault.IslandVaultActivity"), 0)
        assertFalse(screen.exported)
        val share = ComponentName(pkg, "$pkg.island.vault.SaveToIslandVault")
        // Only Island's copy turns it on; the personal profile never offers it.
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, pm.getComponentEnabledSetting(share))
        assertFalse(pm.getActivityInfo(share, PackageManager.MATCH_DISABLED_COMPONENTS).enabled)
    }

    @Test
    fun islandFirewallIsPrivateAndOnlyTheSystemCanBindItsVpn() {
        val screen = pm.getActivityInfo(ComponentName(pkg, "$pkg.island.firewall.IslandFirewallActivity"), 0)
        assertFalse(screen.exported)
        val vpn = pm.getServiceInfo(ComponentName(pkg, "$pkg.island.firewall.IslandFirewallVpnService"), 0)
        assertFalse(vpn.exported)
        assertEquals("android.permission.BIND_VPN_SERVICE", vpn.permission)
    }

    @Test
    fun vaultFilesProviderIsNotExported() {
        val info = pm.getProviderInfo(ComponentName(pkg, "androidx.core.content.FileProvider"), 0)
        assertFalse(info.exported)
    }
}
