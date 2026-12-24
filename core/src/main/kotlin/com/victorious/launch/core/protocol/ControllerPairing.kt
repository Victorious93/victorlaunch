package com.victorious.launch.core.protocol

/**
 * What the "Pair DroidCommand AI" card should say and do, from the signing certificates
 * Android reports for the installed controller. Pure so it can be tested; the card shows
 * the seen key next to the pinned one so a failed pair says why.
 */
sealed class ControllerPairCheck {
    data object NotInstalled : ControllerPairCheck()

    /** Installed but Android returned no signer, or more than one. Never trusted. */
    data class UnreadableSigner(val signerCount: Int) : ControllerPairCheck()

    /** Signed with the pinned debug key. Trusted with no pairing row. */
    data class Pinned(val seen: String) : ControllerPairCheck()

    /** Not the pinned key, but the owner already trusted this exact key on this phone. */
    data class PairedOnDevice(val seen: String) : ControllerPairCheck()

    /** Not the pinned key and not trusted yet. Pairing needs the owner's confirmation. */
    data class Unpinned(val seen: String, val expected: String, val pairedButChanged: String?) : ControllerPairCheck()
}

object ControllerPairing {
    fun check(installed: Boolean, seenCerts: List<String>, extraPairing: Pair<String, String>?): ControllerPairCheck {
        if (!installed) return ControllerPairCheck.NotInstalled
        val distinct = seenCerts.map { TrustedPeers.normalize(it) }.distinct()
        if (distinct.size != 1) return ControllerPairCheck.UnreadableSigner(distinct.size)
        val seen = seenCerts.first { TrustedPeers.normalize(it) == distinct.single() }
        if (TrustedPeers.isTrusted(TrustedPeers.CONTROLLER_PACKAGE, listOf(seen))) return ControllerPairCheck.Pinned(seen)
        val row = extraPairing?.takeIf { it.first == TrustedPeers.CONTROLLER_PACKAGE && TrustedPeers.isPinnedCert(it.second) }
        if (row != null && TrustedPeers.normalize(row.second) == distinct.single()) return ControllerPairCheck.PairedOnDevice(seen)
        return ControllerPairCheck.Unpinned(
            seen = seen,
            expected = TrustedPeers.CONTROLLER_DEBUG_CERT_SHA256,
            pairedButChanged = row?.second,
        )
    }

    /** One plain sentence for the card. */
    fun describe(check: ControllerPairCheck): String =
        when (check) {
            ControllerPairCheck.NotInstalled -> "DroidCommand AI isn't installed."
            is ControllerPairCheck.UnreadableSigner ->
                if (check.signerCount == 0) {
                    "Android didn't report a signing key for DroidCommand AI, so it can't be trusted."
                } else {
                    "DroidCommand AI is signed by ${check.signerCount} keys. Only a single-key build can be trusted."
                }
            is ControllerPairCheck.Pinned -> "Trusted: DroidCommand AI is signed with the pinned key, so no pairing is needed."
            is ControllerPairCheck.PairedOnDevice -> "Trusted: you paired this DroidCommand AI's key on this phone."
            is ControllerPairCheck.Unpinned ->
                if (check.pairedButChanged != null) {
                    "Not trusted: DroidCommand AI's key changed since you paired it. Pair again only if you installed this build yourself."
                } else {
                    "Not trusted yet: DroidCommand AI is signed with a different key than the pinned one."
                }
        }
}
