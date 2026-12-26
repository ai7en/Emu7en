package com.ai7en.emu7en.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DuplicatesTest {
    @Test
    fun keepsOnePerGame() {
        val games = listOf(
            Game(1, "Sonic (USA).md", "/a"),
            Game(2, "Sonic (Europe) (Rev A).md", "/b", playSeconds = 50),
            Game(3, "Sonic.gg", "/c"),
            Game(4, "Tetris.gb", "/d"),
        )
        assertEquals(setOf(1L), Duplicates.extra(games))
    }
}
