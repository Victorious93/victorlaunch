package com.victorious.launch

import com.victorious.launch.launcher.badgeDescription
import com.victorious.launch.launcher.iconDescription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What TalkBack reads for an app icon and its notification badge. */
class AppCellSpeechTest {
    @Test
    fun nameIsSpokenOnce() {
        // Label shown: the label text is read, so the icon adds nothing (or only "Island").
        assertNull(iconDescription("Chrome", labelShown = true, workProfile = false))
        assertEquals("Island", iconDescription("Chrome", labelShown = true, workProfile = true))
        // Labels off: the icon carries the name.
        assertEquals("Chrome", iconDescription("Chrome", labelShown = false, workProfile = false))
        assertEquals("Chrome, Island", iconDescription("Chrome", labelShown = false, workProfile = true))
    }

    @Test
    fun badgeIsSpokenAsNotifications() {
        assertEquals("1 notification", badgeDescription(1))
        assertEquals("12 notifications", badgeDescription(12))
        assertEquals("New notifications", badgeDescription(0))
    }
}
