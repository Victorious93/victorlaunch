package com.victorious.launch.core.launcher

import com.victorious.launch.core.launcher.SpacePanel.*
import org.junit.Test

class VictorSpacesTest {
    private val layouts = mapOf(
        VictorSpaces.PERSONAL to setOf(SEARCH),
        "dev" to setOf(DEVELOPER_TOOLS, FLEET),
    )
    private val all = SpacePanel.entries.toSet()

    @Test fun switchingKeepsPreferencesSeparate() {
        check(VictorSpaces.resolve("dev", layouts, all).panels == setOf(DEVELOPER_TOOLS, FLEET))
        check(VictorSpaces.resolve("personal", layouts, all).panels == setOf(SEARCH))
    }

    @Test fun staleSelectionFallsBack() {
        for (id in listOf(null, " ", "removed")) {
            check(VictorSpaces.resolve(id, layouts, all) == SpaceView("personal", setOf(SEARCH)))
        }
    }

    @Test fun noLayoutsStillGivesHome() {
        check(VictorSpaces.resolve("dev", emptyMap(), all) == SpaceView("personal", emptySet()))
    }

    @Test fun unavailablePanelReturnsOnlyWhenAvailable() {
        check(VictorSpaces.resolve("dev", layouts, all - FLEET).panels == setOf(DEVELOPER_TOOLS))
        check(FLEET in VictorSpaces.resolve("dev", layouts, all).panels)
    }

    @Test fun recoverySuppressesEvenPersonalPanels() {
        check(VictorSpaces.resolve("dev", layouts, all, safeMode = true) == SpaceView("personal", emptySet()))
    }
}
