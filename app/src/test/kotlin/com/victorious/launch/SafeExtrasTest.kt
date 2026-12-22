package com.victorious.launch

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.os.Parcel
import android.os.Parcelable
import com.victorious.launch.security.SafeExtras
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Another app's Bundle with a class VictorLaunch doesn't have must not crash the home screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = Application::class)
class SafeExtrasTest {
    class Probe : Parcelable {
        override fun describeContents() = 0

        override fun writeToParcel(dest: Parcel, flags: Int) {
            dest.writeInt(7)
        }

        companion object {
            @JvmField
            val CREATOR =
                object : Parcelable.Creator<Probe> {
                    override fun createFromParcel(source: Parcel) = Probe().also { source.readInt() }

                    override fun newArray(size: Int) = arrayOfNulls<Probe>(size)
                }
        }
    }

    /** A Bundle as it arrives from another process, holding a Parcelable whose class is missing here. */
    private fun bundleWithUnknownClass(): Bundle {
        val out = Parcel.obtain()
        out.writeBundle(Bundle().apply { putString("request", "{}"); putParcelable("x", Probe()) })
        val bytes = out.marshall()
        out.recycle()
        val known = Probe::class.java.name
        val missing = known.replace("Probe", "Qrobe")
        val patched = String(bytes, Charsets.ISO_8859_1)
            .replace(utf16(known), utf16(missing))
            .replace(known, missing)
            .toByteArray(Charsets.ISO_8859_1)
        val inp = Parcel.obtain()
        inp.unmarshall(patched, 0, patched.size)
        inp.setDataPosition(0)
        return inp.readBundle(javaClass.classLoader)!!.also { inp.recycle() }
    }

    private fun utf16(s: String) = String(s.toByteArray(Charsets.UTF_16LE), Charsets.ISO_8859_1)

    @Test
    fun readsNormalValues() {
        assertEquals("v", SafeExtras.string(Bundle().apply { putString("k", "v") }, "k"))
        assertEquals("v", SafeExtras.string(Intent().putExtra("k", "v"), "k"))
        assertNull(SafeExtras.string(null as Bundle?, "k"))
        assertNull(SafeExtras.string(Bundle(), "k"))
    }

    @Test
    fun unreadableBundleReadsAsNoValue() {
        val raw = bundleWithUnknownClass()
        try {
            raw.getString("request")
            fail("the test Bundle should not unparcel; the probe class name was not replaced")
        } catch (_: RuntimeException) {
            // expected: this is the crash SafeExtras prevents
        }
        assertNull(SafeExtras.string(bundleWithUnknownClass(), "request"))
    }
}
