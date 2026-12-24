package com.victorious.launch.core

import com.victorious.launch.mods.ModsCatalog
import org.junit.Assert.assertTrue
import org.junit.Test

class ModsDescriptionsTest {
    @Test
    fun everyToolSaysWhatItDoesWhatItIsForAndWhatItNeeds() {
        ModsCatalog.ALL.forEach { spec ->
            assertTrue("${spec.tool} about", spec.about.length > 80)
            assertTrue("${spec.tool} goodFor", spec.goodFor.isNotEmpty())
            assertTrue("${spec.tool} needs", spec.needs.isNotBlank())
        }
    }
}
