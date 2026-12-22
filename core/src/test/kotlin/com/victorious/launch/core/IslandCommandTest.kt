package com.victorious.launch.core

import com.victorious.launch.core.island.IslandCommand
import com.victorious.launch.core.island.IslandCommands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandCommandTest {
    private val pkg = "com.android.settings"

    @Test
    fun packageCommandsRoundTripThroughExtras() {
        val commands =
            listOf(
                IslandCommand.Clone(pkg),
                IslandCommand.Freeze(pkg),
                IslandCommand.Unfreeze(pkg),
                IslandCommand.Hide(pkg),
                IslandCommand.Unhide(pkg),
            )
        commands.forEach { command ->
            val extras = IslandCommands.extras(command)
            assertEquals(command.wire, extras[IslandCommands.EXTRA_CMD])
            assertEquals(pkg, extras[IslandCommands.EXTRA_PACKAGE])
            assertFalse(extras.containsKey(IslandCommands.EXTRA_CONFIRMED))
            assertEquals(command, parse(extras))
        }
    }

    @Test
    fun offlineCarriesItsSwitch() {
        listOf(true, false).forEach { on ->
            val extras = IslandCommands.extras(IslandCommand.Offline(on))
            assertEquals(mapOf(IslandCommands.EXTRA_CMD to "offline", IslandCommands.EXTRA_ENABLED to on), extras)
            assertEquals(IslandCommand.Offline(on), parse(extras))
        }
    }

    @Test
    fun wipeNeedsAConfirmToBeBuiltOrRead() {
        assertNull(IslandCommands.wipe(confirmed = false))
        assertEquals(IslandCommand.Wipe, IslandCommands.wipe(confirmed = true))
        val extras = IslandCommands.extras(IslandCommand.Wipe)
        assertEquals(true, extras[IslandCommands.EXTRA_CONFIRMED])
        assertEquals(IslandCommand.Wipe, parse(extras))
        assertNull(IslandCommands.parse("wipe", null, enabled = false, confirmed = false))
        assertNull(IslandCommands.parse("wipe", pkg, enabled = true, confirmed = false))
    }

    @Test
    fun unknownOrMissingCommandsAreIgnored() {
        assertNull(IslandCommands.parse(null, pkg, enabled = false, confirmed = true))
        assertNull(IslandCommands.parse("reboot", pkg, enabled = false, confirmed = true))
        assertNull(IslandCommands.parse("FREEZE", pkg, enabled = false, confirmed = false))
        assertNull(IslandCommands.parse("freeze", null, enabled = false, confirmed = false))
    }

    @Test
    fun malformedPackagesAreRefused() {
        val bad =
            listOf(
                "",
                "settings",
                ".com.android",
                "com..android",
                "com.android.",
                "1com.android",
                "com.9android",
                "com.android settings",
                "com.android;reboot",
                "com.android/../x",
                "com.a" + "b".repeat(300),
            )
        bad.forEach { name ->
            assertFalse(name, IslandCommands.isValidPackage(name))
            assertNull(name, IslandCommands.forPackage("freeze", name))
            assertNull(name, IslandCommands.parse("clone", name, enabled = false, confirmed = false))
        }
        assertFalse(IslandCommands.isValidPackage(null))
    }

    @Test
    fun realPackageIdsAreAccepted() {
        listOf("com.android.settings", "org.fdroid.fdroid", "com.victorious.launch", "a.b", "com.x_y.Z9")
            .forEach { assertTrue(it, IslandCommands.isValidPackage(it)) }
    }

    @Test
    fun freezeHelperPicksTheRightDirection() {
        assertEquals(IslandCommand.Freeze(pkg), IslandCommands.freeze(pkg, frozen = true))
        assertEquals(IslandCommand.Unfreeze(pkg), IslandCommands.freeze(pkg, frozen = false))
        assertNull(IslandCommands.freeze("bad", frozen = true))
    }

    @Test
    fun wireNamesStayStable() {
        // The work-profile copy may run an older build; these strings are the contract.
        assertEquals("com.victorious.launch.action.ISLAND_CMD", IslandCommands.ACTION)
        assertEquals(
            listOf("clone", "freeze", "unfreeze", "hide", "unhide", "offline", "wipe"),
            listOf(
                IslandCommand.Clone(pkg).wire,
                IslandCommand.Freeze(pkg).wire,
                IslandCommand.Unfreeze(pkg).wire,
                IslandCommand.Hide(pkg).wire,
                IslandCommand.Unhide(pkg).wire,
                IslandCommand.Offline(true).wire,
                IslandCommand.Wipe.wire,
            ),
        )
    }

    private fun parse(extras: Map<String, Any>): IslandCommand? =
        IslandCommands.parse(
            extras[IslandCommands.EXTRA_CMD] as? String,
            extras[IslandCommands.EXTRA_PACKAGE] as? String,
            extras[IslandCommands.EXTRA_ENABLED] as? Boolean ?: false,
            extras[IslandCommands.EXTRA_CONFIRMED] as? Boolean ?: false,
        )
}
