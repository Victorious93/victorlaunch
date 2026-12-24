package com.victorious.launch.core

import com.victorious.launch.mods.ModsCatalog
import com.victorious.launch.mods.ModsDownloads
import com.victorious.launch.mods.ModsScanLabel
import com.victorious.launch.mods.ModsSummary
import com.victorious.launch.mods.RootModuleKind
import com.victorious.launch.mods.ModsTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModsCardStateTest {
    @Test
    fun vectorManagerCountsAsInstalled() {
        // Vector (and the Vector-V fork) ships its manager as org.matrix.vector.manager.
        assertTrue(ModsCatalog.detectInstalled(ModsTool.LSPOSED, setOf("org.matrix.vector.manager")))
    }

    @Test
    fun scanPillNamesEachState() {
        assertEquals("Checking modules", ModsScanLabel.pill(null, failed = false))
        assertEquals("Module check failed", ModsScanLabel.pill(null, failed = true))
        assertEquals("1 module", ModsScanLabel.pill(1, failed = false))
        assertEquals("3 modules", ModsScanLabel.pill(3, failed = false))
    }

    @Test
    fun defaultSourcesSayTheForksHaveNoReleaseYet() {
        assertTrue(ModsDownloads.sources(ModsTool.LSPATCH).first().label.contains("LSPatch-V"))
        assertTrue(ModsDownloads.sources(ModsTool.LSPOSED).first().label.contains("Vector-V"))
    }

    @Test
    fun summaryLines() {
        assertEquals("2 of 4 tools installed", ModsSummary.installedLine(2, 4))
        assertEquals("KernelSU found", ModsSummary.rootLine(RootModuleKind.KERNELSU))
        assertEquals("No root manager app", ModsSummary.rootLine(null))
    }
}
