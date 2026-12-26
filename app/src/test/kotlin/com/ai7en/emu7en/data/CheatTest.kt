package com.ai7en.emu7en.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CheatTest {
    @Test
    fun survivesStorage() {
        val list = listOf(Cheat("Жизни", "ABC-123", true), Cheat("Деньги", "01FF+02FF", false))
        assertEquals(list, Cheat.decode(Cheat.encode(list)))
        assertEquals(emptyList<Cheat>(), Cheat.decode(""))
    }
}
