package com.victorious.launch.lockdown

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.biometric.BiometricManager
import com.victorious.launch.core.lockdown.UnlockErrors
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

class BiometricGate(private val activity: FragmentActivity) {
    fun canAuthenticate(): Boolean {
        val mgr = BiometricManager.from(activity)
        val ready =
            mgr.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
        return ready == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun prompt(title: String, onOk: () -> Unit, onFail: () -> Unit = {}) {
        if (!canAuthenticate()) {
            onOk()
            return
        }
        val prompt =
            BiometricPrompt(
                activity,
                ContextCompat.getMainExecutor(activity),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        Handler(Looper.getMainLooper()).post { onOk() }
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        Handler(Looper.getMainLooper()).post {
                            // Only a prompt the person closed stays quiet; any other end says why.
                            if (UnlockErrors.shouldTell(errorCode)) {
                                tell(UnlockErrors.message(title, errorCode, errString.toString()))
                            }
                            onFail()
                        }
                    }

                    // A finger that didn't match: the prompt stays open for another try.
                    override fun onAuthenticationFailed() = Unit
                },
            )
        try {
            prompt.authenticate(
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setSubtitle("Unlock this VictorLaunch item")
                    .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                    )
                    .build(),
            )
        } catch (e: Exception) {
            // A prompt Android won't show must not leave the tap doing nothing.
            tell(UnlockErrors.message(title, -1, e.message ?: "the prompt couldn't open"))
            onFail()
        }
    }

    private fun tell(msg: String) {
        runCatching { Toast.makeText(activity, msg, Toast.LENGTH_LONG).show() }
    }
}
