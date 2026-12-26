package com.ai7en.emu7en.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SkinTest {
    private val json = """
        {"name":"Test","identifier":"t","gameTypeIdentifier":"com.rileytestut.delta.game.gbc",
         "representations":{"iphone":{"edgeToEdge":{"portrait":{
           "mappingSize":{"width":375,"height":812},
           "extendedEdges":{"top":5,"bottom":5,"left":5,"right":5},
           "items":[{"inputs":["a"],"frame":{"x":10,"y":20,"width":30,"height":40},"extendedEdges":{"left":0}}]
         }}}}}
    """.trimIndent()

    @Test
    fun parsesLayout() {
        val skin = Skin.parse(json)!!
        assertEquals(setOf(Console.GB, Console.GBC), skin.consoles)
        val item = skin.layout(portrait = true, aspect = 0.5f)!!.items.single()
        assertEquals(SkinFrame(10f, 15f, 35f, 50f), item.touchArea)
        assertNull(skin.layout(portrait = false, aspect = 2f))
    }

    @Test
    fun rejectsUnknownSystem() {
        assertNull(Skin.parse(json.replace(".gbc\"", ".n64\"")))
    }
}
