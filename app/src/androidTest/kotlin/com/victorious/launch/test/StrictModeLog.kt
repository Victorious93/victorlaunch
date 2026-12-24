package com.victorious.launch.test

import android.os.strictmode.Violation
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Collects StrictMode violations seen while the device tests run.
 *
 * Each distinct violation (kind plus the first app frames of its stack) is written once to
 * `strictmode.txt`, with a running count in `strictmode-counts.txt`. Report-only: CI shows the
 * numbers, and a VM leak (a receiver or service connection never released) is also listed in the
 * job summary because that kind of leak can build up while the phone sleeps.
 */
object StrictModeLog {
    private val counts = linkedMapOf<String, Int>()

    @Synchronized
    fun record(
        policy: String,
        violation: Violation,
    ) {
        val stack = StringWriter().also { violation.printStackTrace(PrintWriter(it)) }.toString()
        val appFrames =
            stack.lineSequence()
                .filter { it.contains("com.victorious.launch") && !it.contains("com.victorious.launch.test") }
                .take(3)
                .joinToString(" | ") { it.trim() }
        val key = "$policy ${violation.javaClass.simpleName} ${appFrames.ifEmpty { "(no VictorLaunch frame)" }}"
        val seen = counts[key] ?: 0
        counts[key] = seen + 1
        val dir = TestArtifacts.dir ?: return
        runCatching {
            if (seen == 0) {
                File(dir, "strictmode.txt").appendText("=== $key\n$stack\n")
            }
            File(dir, "strictmode-counts.txt").writeText(
                counts.entries.joinToString("\n", postfix = "\n") { (k, n) -> "$n\t$k" },
            )
        }
    }
}
