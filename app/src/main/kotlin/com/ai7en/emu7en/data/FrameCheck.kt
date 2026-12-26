package com.ai7en.emu7en.data

import android.graphics.Bitmap

/** Пустой (однотонный) кадр не годится в картинки игры. */
object FrameCheck {
    fun isBlank(bitmap: Bitmap): Boolean {
        val points = IntArray(16 * 16) { index ->
            bitmap.getPixel((index % 16) * (bitmap.width - 1) / 15, (index / 16) * (bitmap.height - 1) / 15)
        }
        return isUniform(points)
    }

    /** true, если почти все точки одного цвета. */
    fun isUniform(colors: IntArray): Boolean {
        val common = colors.toList().groupingBy { it and 0xF0F0F0 }.eachCount().values.maxOrNull() ?: return true
        return common >= colors.size * 0.98
    }
}
