package com.victorious.launch.core

import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.GestureMap
import com.victorious.launch.core.launcher.HomeButton
import com.victorious.launch.core.launcher.HomeButton.Press
import com.victorious.launch.core.launcher.HomeGesture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeButtonTest {
    private val drawer = GestureBinding(GestureAction.OPEN_DRAWER)

    @Test
    fun closesAPanelFirstThenGoesToTheMainPageThenRunsTheAction() {
        assertEquals(Press.CLOSE_PANEL, HomeButton.decide(panelOpen = true, currentPage = 3, mainPage = 1, binding = drawer))
        assertEquals(Press.GO_TO_MAIN_PAGE, HomeButton.decide(panelOpen = false, currentPage = 3, mainPage = 1, binding = drawer))
        assertEquals(Press.GO_TO_MAIN_PAGE, HomeButton.decide(panelOpen = false, currentPage = 0, mainPage = 1, binding = drawer))
        assertEquals(Press.RUN_ACTION, HomeButton.decide(panelOpen = false, currentPage = 1, mainPage = 1, binding = drawer))
        assertEquals(Press.NOTHING, HomeButton.decide(false, 1, 1, GestureBinding.NONE))
    }

    @Test
    fun offIsTheDefaultAndOnlyHomeActionsAreOffered() {
        assertEquals(GestureBinding.NONE, GestureMap.resolve(HomeGesture.HOME_BUTTON, emptyMap()))
        assertTrue(HomeGesture.HOME_BUTTON in GestureMap.ASSIGNABLE)
        assertEquals(GestureMap.USER_ACTIONS, GestureMap.actionsFor(HomeGesture.HOME_BUTTON))
    }

    @Test
    fun onlyAPressWhileShowingCounts() {
        assertTrue(HomeButton.isPressWhileShowing(hadWindowFocus = true, broughtToFront = false))
        assertFalse(HomeButton.isPressWhileShowing(hadWindowFocus = false, broughtToFront = false))
        assertFalse(HomeButton.isPressWhileShowing(hadWindowFocus = true, broughtToFront = true))
    }

    @Test
    fun homeBroughtBackFromAnotherAppIsAReturnNotAPress() {
        assertEquals(HomeButton.Arrival.PRESS_WHILE_SHOWING, HomeButton.arrival(hadWindowFocus = true, broughtToFront = false))
        assertEquals(HomeButton.Arrival.RETURN_FROM_APP, HomeButton.arrival(hadWindowFocus = false, broughtToFront = false))
        assertEquals(HomeButton.Arrival.RETURN_FROM_APP, HomeButton.arrival(hadWindowFocus = true, broughtToFront = true))
        assertEquals(HomeButton.Arrival.RETURN_FROM_APP, HomeButton.arrival(hadWindowFocus = false, broughtToFront = true))
    }

    @Test
    fun bindingSurvivesEncodeAndDecode() {
        val m = mapOf(HomeGesture.HOME_BUTTON to GestureBinding(GestureAction.OPEN_SEARCH))
        assertEquals(m, GestureMap.decode(GestureMap.encode(m)))
    }
}
