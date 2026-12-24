package com.victorious.launch.core.lockdown

/**
 * What the fingerprint or PIN prompt in front of a locked app or the Island tab says when it
 * ends with an error. Before 2026-12-24 every error was silent, so a prompt that Android closed
 * on its own (hardware busy, too many tries, a prompt still closing) left the tap doing nothing.
 */
object UnlockErrors {
    // androidx.biometric.BiometricPrompt error codes.
    const val ERROR_CANCELED = 5
    const val ERROR_LOCKOUT = 7
    const val ERROR_LOCKOUT_PERMANENT = 9
    const val ERROR_USER_CANCELED = 10
    const val ERROR_NEGATIVE_BUTTON = 13

    /** False only when the person closed the prompt themselves; everything else gets a message. */
    fun shouldTell(errorCode: Int): Boolean = errorCode != ERROR_USER_CANCELED && errorCode != ERROR_NEGATIVE_BUTTON

    fun message(title: String, errorCode: Int, errString: String): String {
        val why =
            when (errorCode) {
                ERROR_LOCKOUT -> "too many tries, wait a moment and tap again"
                ERROR_LOCKOUT_PERMANENT -> "fingerprint is locked, unlock the phone with your PIN first"
                ERROR_CANCELED -> "Android closed the prompt, tap again"
                else -> errString.trim().trimEnd('.').ifBlank { "error $errorCode" }
            }
        return "$title didn't finish: $why."
    }
}
