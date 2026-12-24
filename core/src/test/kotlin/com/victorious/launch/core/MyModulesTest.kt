package com.victorious.launch.core

import com.victorious.launch.mods.ModuleFacts
import com.victorious.launch.mods.MyModules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MyModulesTest {
    private fun m(pkg: String, label: String) = ModuleFacts(pkg, label, null, emptyList())

    @Test
    fun yoursComeFirst() {
        val list = listOf(m("org.other", "Alpha"), m("com.victorious.hook", "Zeta"), m("ai.victorious.x", "Beta"))
        assertEquals(listOf("Beta", "Zeta", "Alpha"), MyModules.order(list, yoursOnly = false).map { it.label })
        assertEquals(listOf("Beta", "Zeta"), MyModules.order(list, yoursOnly = true).map { it.label })
    }

    @Test
    fun rootListingParsesFolderNames() {
        assertEquals(listOf("zygisk_vector", "zygisksu"), MyModules.parseRootModules(true, "zygisksu\nzygisk_vector\n"))
    }

    @Test
    fun refusedListingIsNull() {
        assertNull(MyModules.parseRootModules(false, "Shizuku off"))
        assertNull(MyModules.parseRootModules(true, "ls: /data/adb/modules: Permission denied"))
        assertTrue(MyModules.parseRootModules(true, "")!!.isEmpty())
    }
}
