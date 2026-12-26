package com.ai7en.emu7en.data

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class SaveBackupTest {
    @Test
    fun archivePathsStayInsideFolder() {
        val root = File("/tmp/saves")
        assertNotNull(SaveBackup.inside(root, "gba/Game.srm"))
        assertNull(SaveBackup.inside(root, "../shared_prefs/x.xml"))
        assertNull(SaveBackup.inside(root, ""))
    }
}
