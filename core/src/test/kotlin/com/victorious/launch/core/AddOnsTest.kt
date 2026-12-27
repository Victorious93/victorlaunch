package com.victorious.launch.core

import com.victorious.launch.core.addons.AddOnCatalog
import com.victorious.launch.core.addons.AddOnId
import com.victorious.launch.core.addons.AddOnReadiness
import com.victorious.launch.core.addons.AddOnWidget
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class AddOnsTest {
    @Test
    fun everyAddOnIsListedOnce() {
        assertEquals(AddOnId.entries.toSet(), AddOnCatalog.ALL.map { it.id }.toSet())
        assertEquals(AddOnCatalog.ALL.size, AddOnId.entries.size)
    }

    @Test
    fun whatWasAlwaysOnStaysOnUntilSwitchedOff() {
        assertTrue(AddOnCatalog.isOn(AddOnId.ASSISTANT, emptyMap()))
        assertTrue(AddOnCatalog.isOn(AddOnId.ROUTER_VPN, emptyMap()))
        assertFalse(AddOnCatalog.isOn(AddOnId.NETWORK_MONITOR, emptyMap()))
        assertFalse(AddOnCatalog.isOn(AddOnId.ASSISTANT, mapOf(AddOnId.ASSISTANT to false)))
        assertTrue(AddOnCatalog.isOn(AddOnId.NETWORK_MONITOR, mapOf(AddOnId.NETWORK_MONITOR to true)))
    }

    @Test
    fun anAddOnThatNeedsAnAppWaitsForATrustedOne() {
        val pyra = AddOnCatalog.get(AddOnId.PYRA_CLAW)
        assertEquals(AddOnReadiness.NeedsApp("Pyra Claw"), AddOnCatalog.readiness(pyra, emptySet()))
        assertEquals(AddOnReadiness.Ready, AddOnCatalog.readiness(pyra, setOf(AddOnCatalog.PYRA_CLAW)))
        val vpn = AddOnCatalog.get(AddOnId.ROUTER_VPN)
        assertEquals(AddOnReadiness.Ready, AddOnCatalog.readiness(vpn, setOf(AddOnCatalog.MANGO)))
        assertEquals(AddOnReadiness.Ready, AddOnCatalog.readiness(AddOnCatalog.get(AddOnId.FLEET_STATUS), emptySet()))
    }

    @Test
    fun activeNeedsBothTheSwitchAndTheApp() {
        val trusted = setOf(AddOnCatalog.DROIDCOMMAND)
        assertTrue(AddOnCatalog.active(AddOnId.ASSISTANT, emptyMap(), trusted))
        assertFalse(AddOnCatalog.active(AddOnId.ASSISTANT, emptyMap(), emptySet()))
        assertFalse(AddOnCatalog.active(AddOnId.ASSISTANT, mapOf(AddOnId.ASSISTANT to false), trusted))
    }

    @Test
    fun pyraClawsWidgetComesFromItsOwnApp() {
        val w = AddOnCatalog.get(AddOnId.PYRA_CLAW).widget
        assertEquals(AddOnWidget.FleetApp(AddOnCatalog.PYRA_CLAW, "com.victorious.pyraclaw.widget.HubWidgetProvider"), w)
    }

    @Test
    fun savedChoicesRoundTripAndBadEntriesAreDropped() {
        val saved = mapOf(AddOnId.ASSISTANT to false, AddOnId.NETWORK_MONITOR to true)
        assertEquals(saved, AddOnCatalog.decode(AddOnCatalog.encode(saved)))
        assertEquals(mapOf(AddOnId.PC_INPUT to false), AddOnCatalog.decode("PC_INPUT=0,GONE=1,ASSISTANT=yes,junk"))
        assertEquals(emptyMap<AddOnId, Boolean>(), AddOnCatalog.decode(null))
    }

    @Test
    fun ownWidgetsBelongToOneAddOnEach() {
        val all = AddOnCatalog.ALL.flatMap { it.providers }
        assertEquals(all.size, all.toSet().size)
        AddOnCatalog.ALL.forEach { a ->
            val w = a.widget
            if (w is AddOnWidget.Own && a.switchHere) assertTrue(a.id.name, w.providerClass in a.providers)
        }
        assertFalse(AddOnCatalog.get(AddOnId.NETWORK_MONITOR).switchHere)
    }

    @Test
    fun recentsAndRootModulesOpenTheirOwnScreens() {
        listOf(AddOnId.RECENTS, AddOnId.ROOT_MODULES).forEach { id ->
            val a = AddOnCatalog.get(id)
            assertFalse(a.switchHere)
            assertTrue(a.needsAnyOf.isEmpty())
            assertTrue(a.providers.isEmpty())
        }
    }

    @Test
    fun assistantOwnsTheDroidCommandWidget() {
        val a = AddOnCatalog.get(AddOnId.ASSISTANT)
        assertEquals(AddOnWidget.Own(".widgets.DroidCommandWidget"), a.widget)
        assertTrue(".widgets.DroidCommandWidget" in a.providers)
    }
}
