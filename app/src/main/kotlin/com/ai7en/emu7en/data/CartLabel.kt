package com.ai7en.emu7en.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

/** Этикетка картриджа PICO-8: квадрат 128×128 внутри картинки .p8.png. */
object CartLabel {
    private const val SIDE = 128
    private const val SCALE = 4

    fun png(cart: ByteArray): ByteArray? {
        val picture = BitmapFactory.decodeByteArray(cart, 0, cart.size) ?: return null
        if (picture.width != 160 || picture.height != 205) return null
        val label = Bitmap.createBitmap(picture, 16, 24, SIDE, SIDE)
        // Увеличение без сглаживания: пиксели остаются чёткими на крупной плашке.
        val scaled = Bitmap.createScaledBitmap(label, SIDE * SCALE, SIDE * SCALE, false)
        return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }
}
