package com.victorious.launch.core

import com.victorious.launch.core.backup.ConfigBackupCodec
import com.victorious.launch.core.backup.ForbiddenBackupContentException
import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.backup.WorkspaceItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupScanTest {
    private fun refused(text: String): Boolean =
        try {
            ConfigBackupCodec.scan(text)
            false
        } catch (_: ForbiddenBackupContentException) {
            true
        }

    @Test
    fun appsAndTitlesWithSecretSoundingWordsExportAndImport() {
        val prefs =
            LauncherPreferences(
                dock = listOf("com.agilebits.onepassword", "com.example.tokenwallet"),
                workspace =
                    listOf(
                        WorkspaceItem("", 0, 0, kind = WorkspaceItem.KIND_FOLDER, folderId = "f", title = "Secret stuff", children = listOf("a.b")),
                    ),
            )
        val json = ConfigBackupCodec.exportJson(prefs)
        val back = ConfigBackupCodec.decode(json)
        assertEquals(prefs.dock, back.dock)
        assertEquals("Secret stuff", back.workspace.single().title)
    }

    @Test
    fun secretFieldNamesAreStillRefused() {
        assertTrue(refused("""{"schemaVersion":1,"password":"nope"}"""))
        assertTrue(refused("""{"schemaVersion":1,"githubToken":"x"}"""))
        assertTrue(refused("""{"schemaVersion":1,"nested":{"apiKey":"x"}}"""))
    }

    @Test
    fun tokenShapedValuesAreRefusedWhereverTheySit() {
        assertTrue(refused("""{"schemaVersion":1,"dock":["ghp_abcdefghijklmnop"]}"""))
        assertTrue(refused("""{"schemaVersion":1,"note":"github_pat_11ABCDEFG_xyz"}"""))
        assertTrue(refused("""{"schemaVersion":1,"k":"-----BEGIN RSA PRIVATE KEY-----"}"""))
    }

    @Test
    fun textThatIsNotJsonIsCheckedWhole() {
        assertTrue(refused("""not json but has a password in it"""))
    }
}
