package com.ai7en.emu7en.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ShaderSourceTest {
    @Test
    fun parsesParameters() {
        val params = ShaderSource.params(
            """
            #pragma parameter head "--- Grid ---" 0.0 0.0 0.001 0.001
            #pragma parameter sharpness "Sharpness" 1.0 0.0 2.0 0.1
            """.trimIndent(),
        )
        assertTrue(params[0].isHeader)
        assertEquals(ShaderParam("sharpness", "Sharpness", 1f, 0f, 2f, 0.1f), params[1])
    }

    @Test
    fun addsOnlyMissingDeclarations() {
        val prepared = ShaderSource.prepare("uniform sampler2D u_tex;\nvoid main() {}")!!
        assertEquals(1, Regex("uniform sampler2D u_tex").findAll(prepared).count())
        assertTrue("varying vec2 v_uv;" in prepared)
    }

    @Test
    fun rejectsOtherGlslVersions() {
        assertNull(ShaderSource.prepare("#version 300 es\nvoid main() {}"))
        assertNotNull(ShaderSource.prepare("#version 100\nvoid main() {}"))
    }

    @Test
    fun valuesSurviveEncoding() {
        val values = mapOf("a" to 1.5f, "b" to 0f)
        assertEquals(values, ShaderSource.decode(ShaderSource.encode(values)))
    }

    /** Складывает готовые исходники в build/, где CI проверяет их компилятором glslang. */
    @Test
    fun preparesShadersForCompilerCheck() {
        val out = File("build/shaders-check").apply { deleteRecursively(); mkdirs() }
        val files = listOf("src/main/assets/shaders", "src/main/assets/examples/shaders")
            .flatMap { File(it).walkTopDown().filter { file -> file.extension == "frag" }.toList() }
        assertTrue(files.isNotEmpty())
        files.forEach { File(out, it.name).writeText(ShaderSource.prepare(it.readText())!!) }
    }
}
