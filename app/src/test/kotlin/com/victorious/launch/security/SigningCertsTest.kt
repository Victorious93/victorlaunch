package com.victorious.launch.security

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// SDK 27 takes the GET_SIGNATURES path, SDK 34 the GET_SIGNING_CERTIFICATES path.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27, 34], application = Application::class)
class SigningCertsTest {
    private val pm = ApplicationProvider.getApplicationContext<Application>().packageManager

    @Test
    fun returnsUppercaseColonSha256OfTheSigner() {
        TestPackages.install(pm, "com.example.signed", TestPackages.CERT_A)

        val certs = SigningCerts.forPackage(pm, "com.example.signed")

        assertEquals(listOf(TestPackages.sha256Colon(TestPackages.CERT_A)), certs)
        assertTrue(Regex("([0-9A-F]{2}:){31}[0-9A-F]{2}").matches(certs.single()))
    }

    @Test
    fun packageThatIsNotInstalledHasNoCerts() {
        assertEquals(emptyList<String>(), SigningCerts.forPackage(pm, "com.example.missing"))
    }
}
