package com.ai7en.emu7en.data

data class ShaderParam(
    val name: String,
    val label: String,
    val default: Float,
    val min: Float,
    val max: Float,
    val step: Float,
) {
    /** В .frag из сообщества параметр с нулевым диапазоном служит заголовком раздела. */
    val isHeader: Boolean get() = max - min <= 0.0011f
}

/** Разбор однопроходного фрагментного шейдера GLSL ES 1.00 без зависимостей от Android. */
object ShaderSource {
    private val pragma = Regex(
        """^\s*#pragma\s+parameter\s+(\w+)\s+"([^"]*)"\s+(\S+)\s+(\S+)\s+(\S+)(?:\s+(\S+))?""",
        RegexOption.MULTILINE,
    )
    private val version = Regex("""^\s*#version\s+(\d+).*$""", RegexOption.MULTILINE)

    private val declarations = listOf(
        "u_tex" to "uniform sampler2D u_tex;",
        "u_resolution" to "uniform vec2 u_resolution;",
        "u_native_resolution" to "uniform vec2 u_native_resolution;",
        "u_time" to "uniform float u_time;",
        "v_uv" to "varying vec2 v_uv;",
    )

    fun params(source: String): List<ShaderParam> = pragma.findAll(source).mapNotNull { match ->
        val (name, label, default, min, max, step) = match.destructured
        ShaderParam(
            name = name,
            label = label,
            default = default.toFloatOrNull() ?: return@mapNotNull null,
            min = min.toFloatOrNull() ?: return@mapNotNull null,
            max = max.toFloatOrNull() ?: return@mapNotNull null,
            step = step.toFloatOrNull() ?: 0f,
        )
    }.distinctBy { it.name }.toList()

    /**
     * Добавляет то, что обещает хост: точность и объявления uniform, которых нет в самом файле.
     * Возвращает null для шейдеров другой версии GLSL.
     */
    fun prepare(source: String): String? {
        val declared = version.find(source)
        if (declared != null && declared.groupValues[1] != "100") return null
        val body = source.removePrefix("\uFEFF").replace(version, "")
        val header = buildString {
            appendLine("#version 100")
            appendLine("#ifdef GL_FRAGMENT_PRECISION_HIGH")
            appendLine("precision highp float;")
            appendLine("#else")
            appendLine("precision mediump float;")
            appendLine("#endif")
            declarations.forEach { (name, declaration) ->
                val own = Regex("""\b(uniform|varying)\s+(\w+\s+){1,2}$name\b""")
                if (!own.containsMatchIn(body)) appendLine(declaration)
            }
        }
        return header + body
    }

    fun encode(values: Map<String, Float>): String = values.entries.joinToString(";") { "${it.key}=${it.value}" }

    fun decode(text: String): Map<String, Float> = text.split(';').mapNotNull {
        val value = it.substringAfter('=', "").toFloatOrNull() ?: return@mapNotNull null
        it.substringBefore('=') to value
    }.toMap()
}
