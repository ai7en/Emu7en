package com.ai7en.emu7en.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanReportTest {
    @Test
    fun countsGamesAndOtherFiles() {
        val log = ScanLog()
        assertTrue(log.accepts("Sonic.md"))
        assertTrue(log.accepts("pack.ZIP"))
        assertFalse(log.accepts("Sonic.bin"))
        assertFalse(log.accepts("a.BIN"))
        assertFalse(log.accepts("readme"))
        assertFalse(log.accepts(".nomedia"))
        log.game(Console.MD, new = true)
        log.game(Console.GB, new = false)
        log.skip(SkipReason.NotSega, "notes.md")
        val report = log.report()
        assertEquals(1, report.added)
        assertEquals(1, report.known)
        assertEquals(listOf(Console.GB, Console.MD), report.consoles.keys.toList())
        assertEquals(mapOf("bin" to 2, "" to 1), report.other)
        assertEquals(listOf("notes.md"), report.skipped[SkipReason.NotSega])
        assertTrue(report.hasProblems)
    }

    @Test
    fun cleanScanHasNoProblems() {
        val log = ScanLog()
        log.game(Console.NES, new = true)
        assertFalse(log.report().hasProblems)
    }
}
