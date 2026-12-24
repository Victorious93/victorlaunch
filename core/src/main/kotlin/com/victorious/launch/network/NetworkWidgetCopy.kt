package com.victorious.launch.network

import com.victorious.launch.core.status.WidgetAccent

/** The two lines of the Network home widget. Pure, so the wording is unit-tested. */
data class NetworkWidgetText(val title: String, val line1: String, val line2: String, val accent: WidgetAccent)

object NetworkWidgetCopy {
    /** How long a reading stays current before the widget calls it old. */
    const val STALE_MS = 5 * 60_000L

    fun ratLabel(rat: NetworkRat): String =
        when (rat) {
            NetworkRat.NONE -> "No service"
            NetworkRat.GSM -> "2G GSM"
            NetworkRat.GPRS -> "2G GPRS"
            NetworkRat.EDGE -> "2G EDGE"
            NetworkRat.CDMA -> "CDMA"
            NetworkRat.UMTS -> "3G"
            NetworkRat.HSPA -> "3G HSPA"
            NetworkRat.LTE -> "4G LTE"
            NetworkRat.LTE_CA -> "4G LTE+"
            NetworkRat.NR_NSA -> "5G NSA"
            NetworkRat.NR -> "5G SA"
            NetworkRat.UNKNOWN -> "Unknown"
        }

    /** Rough LTE/NR RSRP bands in dBm. A heuristic for one glance, not a measurement grade. */
    fun signalWord(rsrp: Int?): String? =
        when {
            rsrp == null -> null
            rsrp >= -90 -> "strong"
            rsrp >= -105 -> "good"
            rsrp >= -115 -> "weak"
            else -> "very weak"
        }

    fun alertLabel(kind: NetworkAlertKind): String =
        when (kind) {
            NetworkAlertKind.DOWNGRADE -> "Dropped to a slower network"
            NetworkAlertKind.UNEXPECTED_2G -> "Unexpected 2G"
            NetworkAlertKind.SUDDEN_CELL_CHANGE -> "Sudden cell change"
            NetworkAlertKind.SIGNAL_DROP -> "Signal drop"
        }

    fun ago(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return when {
            s < 60 -> "just now"
            s < 3600 -> "${s / 60} min ago"
            s < 86_400 -> "${s / 3600} h ago"
            else -> "${s / 86_400} d ago"
        }
    }

    fun of(enabled: Boolean, sample: NetworkSample?, latestAlert: NetworkAlert?, nowMs: Long): NetworkWidgetText {
        if (!enabled) return NetworkWidgetText("Network", "Monitor is off", "Tap to open Network Monitor", WidgetAccent.UNKNOWN)
        if (sample == null) return NetworkWidgetText("Network", "Waiting for a reading…", "Needs phone and location permission", WidgetAccent.UNKNOWN)
        val signal = signalWord(sample.rsrp)?.let { " · ${sample.rsrp} dBm $it" }.orEmpty()
        val line1 = ratLabel(sample.rat) + signal
        val old = nowMs - sample.atMs > STALE_MS
        val recentAlert = latestAlert?.takeIf { nowMs - it.atMs < 30 * 60_000L }
        val line2 =
            when {
                recentAlert != null -> "${alertLabel(recentAlert.kind)} · ${ago(nowMs - recentAlert.atMs)}"
                old -> "Last reading ${ago(nowMs - sample.atMs)}"
                else -> "No alerts" + (sample.cellId?.let { " · cell $it" } ?: "")
            }
        val accent =
            when {
                recentAlert?.kind == NetworkAlertKind.UNEXPECTED_2G || sample.rat == NetworkRat.NONE -> WidgetAccent.DOWN
                recentAlert != null || old -> WidgetAccent.STALE
                else -> WidgetAccent.OK
            }
        return NetworkWidgetText("Network", line1, line2, accent)
    }
}
