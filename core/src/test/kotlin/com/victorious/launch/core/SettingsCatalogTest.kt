package com.victorious.launch.core

import com.victorious.launch.core.settings.SettingsCatalog
import com.victorious.launch.core.settings.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCatalogTest {
    @Test
    fun everyPageHasSectionsAndKeysAreUnique() {
        SettingsPage.entries.forEach { assertTrue(it.name, SettingsCatalog.sections(it).isNotEmpty()) }
        assertEquals(SettingsCatalog.SECTIONS.size, SettingsCatalog.SECTIONS.map { it.key }.toSet().size)
    }

    @Test
    fun searchMatchesTitlesKeywordsAndPagesWithAllWords() {
        val github = SettingsCatalog.section("GitHub widgets")
        assertTrue(SettingsCatalog.matches(github, "github"))
        assertTrue(SettingsCatalog.matches(github, "sign in"))
        assertTrue(SettingsCatalog.matches(github, "ACCOUNT widget"))
        assertFalse(SettingsCatalog.matches(github, "github lsposed"))
        assertFalse(SettingsCatalog.matches(github, "   "))
    }

    @Test
    fun aSectionShowsOnItsPageOrInSearchOnly() {
        val theme = SettingsCatalog.section("Fleet theme")
        assertTrue(SettingsCatalog.shows(theme, SettingsPage.LOOK, ""))
        assertFalse(SettingsCatalog.shows(theme, null, ""))
        assertFalse(SettingsCatalog.shows(theme, SettingsPage.FLEET, ""))
        assertTrue(SettingsCatalog.shows(theme, null, "neon"))
    }

    @Test
    fun unknownBlocksLandInHelpSoTheyAreNotLost() {
        assertEquals(SettingsPage.HELP, SettingsCatalog.section("Something new").page)
    }
}
