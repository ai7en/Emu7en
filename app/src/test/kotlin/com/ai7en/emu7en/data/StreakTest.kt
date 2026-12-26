package com.ai7en.emu7en.data

import org.junit.Assert.assertEquals
import org.junit.Test

class StreakTest {
    @Test
    fun countsConsecutiveDays() {
        assertEquals(3, Streak.of(setOf(8, 9, 10), 10))
        assertEquals(2, Streak.of(setOf(8, 9), 10))
        assertEquals(0, Streak.of(setOf(7, 8), 10))
        assertEquals(1, Streak.of(setOf(3, 10), 10))
    }
}
