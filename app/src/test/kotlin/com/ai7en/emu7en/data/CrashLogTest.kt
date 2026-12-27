package com.ai7en.emu7en.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CrashLogTest {
    @Test
    fun hidesAddressParameters() {
        assertEquals(
            "fail https://example.org/api?… end",
            CrashLog.redact("fail https://example.org/api?user=a&token=b end"),
        )
        assertEquals("https://example.org/file.zip", CrashLog.redact("https://example.org/file.zip"))
    }

    @Test
    fun keepsWholeEntriesAtTheEnd() {
        val log = "=== one\naaaaaaaaaa\n=== two\nbb\n"
        assertEquals("=== two\nbb\n", CrashLog.trim(log, 16))
        assertEquals(log, CrashLog.trim(log, 100))
    }
}
