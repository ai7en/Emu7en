package com.ai7en.emu7en.data

import org.json.JSONObject
import kotlin.math.abs

/** Прямоугольник в координатах макета скина (mappingSize). */
data class SkinFrame(val x: Float, val y: Float, val width: Float, val height: Float) {
    fun expand(e: SkinEdges) = SkinFrame(x - e.left, y - e.top, width + e.left + e.right, height + e.top + e.bottom)

    fun contains(px: Float, py: Float) = px >= x && px < x + width && py >= y && py < y + height
}

data class SkinEdges(val top: Float = 0f, val bottom: Float = 0f, val left: Float = 0f, val right: Float = 0f)

data class SkinItem(
    val inputs: List<String>,
    val directional: Boolean,
    val frame: SkinFrame,
    val touchArea: SkinFrame,
    val asset: String?,
)

data class SkinLayout(
    val width: Float,
    val height: Float,
    val background: String?,
    val screen: SkinFrame?,
    val items: List<SkinItem>,
)

/** Скин формата .deltaskin / .manicskin (раздел iphone файла info.json). */
data class Skin(
    val name: String,
    val consoles: Set<Console>,
    private val layouts: List<Pair<Boolean, SkinLayout>>, // первая часть — портрет
) {
    /** Макет нужной ориентации с пропорциями, ближайшими к экрану. */
    fun layout(portrait: Boolean, aspect: Float): SkinLayout? =
        layouts.filter { it.first == portrait }.map { it.second }.minByOrNull { abs(it.width / it.height - aspect) }

    companion object {
        fun parse(text: String): Skin? = runCatching {
            val root = JSONObject(text)
            val consoles = when (root.getString("gameTypeIdentifier").substringAfterLast('.').lowercase()) {
                "gb" -> setOf(Console.GB)
                "gbc" -> setOf(Console.GB, Console.GBC)
                "gba" -> setOf(Console.GBA)
                "nes" -> setOf(Console.NES)
                "snes" -> setOf(Console.SNES)
                "md", "genesis" -> setOf(Console.MD)
                "ms" -> setOf(Console.SMS)
                "gg" -> setOf(Console.GG)
                "pce" -> setOf(Console.PCE)
                "pico8" -> setOf(Console.PICO8)
                else -> return null
            }
            val iphone = root.getJSONObject("representations").getJSONObject("iphone")
            val layouts = iphone.keys().asSequence().toList().flatMap { display ->
                val orientations = iphone.getJSONObject(display)
                listOf("portrait", "landscape").mapNotNull { orientation ->
                    orientations.optJSONObject(orientation)?.let { (orientation == "portrait") to layoutOf(it) }
                }
            }
            if (layouts.isEmpty()) null else Skin(root.getString("name"), consoles, layouts)
        }.getOrNull()

        private fun layoutOf(json: JSONObject): SkinLayout {
            val size = json.getJSONObject("mappingSize")
            val assets = json.optJSONObject("assets")
            val defaultEdges = edges(json.optJSONObject("extendedEdges"), SkinEdges())
            val items = json.getJSONArray("items")
            return SkinLayout(
                width = size.getDouble("width").toFloat(),
                height = size.getDouble("height").toFloat(),
                background = listOf("resizable", "large", "medium", "small")
                    .firstNotNullOfOrNull { assets?.optString(it)?.takeIf(String::isNotEmpty) },
                screen = json.optJSONArray("screens")?.optJSONObject(0)?.optJSONObject("outputFrame")?.let(::frame)
                    ?: json.optJSONObject("gameScreenFrame")?.let(::frame),
                items = (0 until items.length()).map { itemOf(items.getJSONObject(it), defaultEdges) },
            )
        }

        private fun itemOf(json: JSONObject, defaultEdges: SkinEdges): SkinItem {
            val array = json.optJSONArray("inputs")
            val map = json.optJSONObject("inputs")
            val inputs = when {
                array != null -> (0 until array.length()).map { array.getString(it) }
                map != null -> map.keys().asSequence().map { map.getString(it) }.toList()
                else -> listOfNotNull(json.optString("inputs").takeIf(String::isNotEmpty))
            }
            val frame = frame(json.getJSONObject("frame"))
            return SkinItem(
                inputs = inputs,
                directional = map != null && map.has("up"),
                frame = frame,
                touchArea = frame.expand(edges(json.optJSONObject("extendedEdges"), defaultEdges)),
                asset = json.optJSONObject("asset")?.optString("normal")?.takeIf(String::isNotEmpty),
            )
        }

        private fun frame(json: JSONObject) = SkinFrame(
            json.getDouble("x").toFloat(),
            json.getDouble("y").toFloat(),
            json.getDouble("width").toFloat(),
            json.getDouble("height").toFloat(),
        )

        private fun edges(json: JSONObject?, base: SkinEdges): SkinEdges {
            if (json == null) return base
            fun side(name: String, default: Float) = json.optDouble(name, default.toDouble()).toFloat()
            return SkinEdges(
                side("top", base.top),
                side("bottom", base.bottom),
                side("left", base.left),
                side("right", base.right),
            )
        }
    }
}
