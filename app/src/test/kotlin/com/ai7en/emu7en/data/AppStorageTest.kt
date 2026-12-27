package com.ai7en.emu7en.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File
import java.nio.file.Files

class AppStorageTest {
    private fun File.put(name: String, text: String, time: Long) = File(this, name).apply {
        parentFile?.mkdirs()
        writeText(text)
        setLastModified(time)
    }

    @Test
    fun replaceUpdatesExampleAndKeepsOldCopy() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        val target = File(folder, "a.emuskin")
        AppStorage.replace("one".toByteArray(), target)
        AppStorage.replace("one".toByteArray(), target)
        assertFalse(File(folder, "a.emuskin.bak").exists())
        AppStorage.replace("two".toByteArray(), target)
        assertEquals("two", target.readText())
        assertEquals("one", File(folder, "a.emuskin.bak").readText())
        folder.deleteRecursively()
    }

    @Test
    fun mergeKeepsNewerAndBacksUpReplaced() {
        val from = Files.createTempDirectory("from").toFile()
        val to = Files.createTempDirectory("to").toFile()
        from.put("a.srm", "new", 2_000_000_000_000)
        to.put("a.srm", "old", 1_000_000_000_000)
        from.put("b.srm", "stale", 1_000_000_000_000)
        to.put("b.srm", "fresh", 2_000_000_000_000)
        from.put("sub/c.state", "c", 1_500_000_000_000)

        AppStorage.merge(from, to)

        assertEquals("new", File(to, "a.srm").readText())
        assertEquals("old", File(to, "a.srm.bak").readText())
        assertEquals("fresh", File(to, "b.srm").readText())
        assertFalse(File(to, "b.srm.bak").exists())
        assertEquals("c", File(to, "sub/c.state").readText())
    }
}
