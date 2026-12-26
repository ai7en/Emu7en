package com.ai7en.emu7en.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameAndTitleTest {
    @Test
    fun blackFrameIsBlank() {
        assertTrue(FrameCheck.isUniform(IntArray(256)))
        assertFalse(FrameCheck.isUniform(IntArray(256) { if (it % 3 == 0) 0xFFFFFF else 0 }))
    }

    @Test
    fun titleHasNoStrayBrackets() {
        assertEquals("Aladdin", RomNames.title("Aladdin].md"))
        assertEquals("Aladdin", RomNames.title("Aladdin [t1 [a]] (USA).md"))
        assertEquals("Sonic", RomNames.title("Sonic (Rev (A)) [!].md"))
    }
}
