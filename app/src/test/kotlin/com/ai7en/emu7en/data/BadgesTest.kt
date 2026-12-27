package com.ai7en.emu7en.data

import com.ai7en.emu7en.player.Badges
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BadgesTest {
    @Test
    fun cacheNameOnlyForSafePictures() {
        assertEquals("123_lock.png", Badges.fileName("https://media.retroachievements.org/Badge/123_lock.png"))
        assertNull(Badges.fileName("http://media.retroachievements.org/Badge/123.png"))
        assertNull(Badges.fileName("https://example.org/Badge/..png"))
        assertNull(Badges.fileName(""))
    }
}
