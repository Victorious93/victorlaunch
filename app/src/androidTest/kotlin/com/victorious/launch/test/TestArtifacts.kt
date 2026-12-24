package com.victorious.launch.test

import android.content.Context
import java.io.File

/**
 * Folder the device tests write screenshots, StrictMode logs and notes to:
 * `/sdcard/Android/data/com.victorious.launch/files/test-artifacts`. CI pulls it after the run.
 */
object TestArtifacts {
    @Volatile
    var dir: File? = null
        private set

    fun init(context: Context) {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        dir = File(base, "test-artifacts").apply { mkdirs() }
    }

    fun file(name: String): File? = dir?.let { File(it, name) }

    fun note(line: String) {
        runCatching { file("notes.txt")?.appendText(line + "\n") }
    }
}
