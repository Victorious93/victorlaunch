package com.victorious.launch.theme

import android.app.Application
import android.content.ContentValues
import android.net.Uri
import com.victorious.launch.core.theme.FleetThemeContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The provider object itself. A direct call has no Binder caller, so
 * [FleetThemeProvider.query] must refuse it before reading any settings.
 * Package and certificate checks are covered in ExportedCallerGateTest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FleetThemeProviderTest {
    private val provider =
        Robolectric.buildContentProvider(FleetThemeProvider::class.java)
            .create(FleetThemeContract.AUTHORITY)
            .get()
    private val current = Uri.parse(FleetThemeContract.contentUri())
    private val unknown = Uri.parse("content://${FleetThemeContract.AUTHORITY}/other")

    @Test
    fun queryWithoutCallingPackageIsRefused() {
        val e = assertThrows(SecurityException::class.java) { provider.query(current, null, null, null, null) }
        assertEquals("missing calling package", e.message)
    }

    @Test
    fun unknownUriIsRejectedBeforeAuth() {
        assertThrows(IllegalArgumentException::class.java) { provider.query(unknown, null, null, null, null) }
        assertNull(provider.getType(unknown))
    }

    @Test
    fun typeOfCurrentRow() {
        assertEquals("vnd.android.cursor.item/vnd.${FleetThemeContract.AUTHORITY}.current", provider.getType(current))
    }

    @Test
    fun writesAreRefused() {
        assertThrows(SecurityException::class.java) { provider.insert(current, ContentValues()) }
        assertThrows(SecurityException::class.java) { provider.update(current, ContentValues(), null, null) }
        assertThrows(SecurityException::class.java) { provider.delete(current, null, null) }
    }
}
