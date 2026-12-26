package com.ai7en.emu7en.player

import android.view.KeyEvent
import android.view.MotionEvent
import com.ai7en.emu7en.core.NativeBridge
import com.ai7en.emu7en.core.Pad
import com.ai7en.emu7en.data.PadKey

/** Объединяет экранные кнопки, клавиши геймпада и крестовину-«шляпу». */
class InputState {
    private var touch = 0
    private var keys = 0
    private var hat = 0
    private var mapping: Map<Int, Int> = emptyMap()
    private var turbo = 0
    private var phase = true

    fun setTurbo(mask: Int) {
        turbo = mask
        publish()
    }

    /** Вызывается ~30 раз в секунду: кнопки с автоповтором «моргают». */
    fun tick() {
        if (turbo == 0) return
        phase = !phase
        if ((touch or keys) and turbo != 0) publish()
    }

    fun map(keys: Map<PadKey, Int>) {
        mapping = keys.entries.associate { it.value to it.key.mask }
        reset()
    }

    fun touch(mask: Int, pressed: Boolean) {
        touch = if (pressed) touch or mask else touch and mask.inv()
        publish()
    }

    /** Все нажатые на экране кнопки разом. */
    fun setTouch(mask: Int) {
        touch = mask
        publish()
    }

    fun key(event: KeyEvent): Boolean {
        val mask = mapping[event.keyCode] ?: return false
        keys = if (event.action == KeyEvent.ACTION_DOWN) keys or mask else keys and mask.inv()
        publish()
        return true
    }

    fun motion(event: MotionEvent) {
        val x = event.getAxisValue(MotionEvent.AXIS_HAT_X) + event.getAxisValue(MotionEvent.AXIS_X)
        val y = event.getAxisValue(MotionEvent.AXIS_HAT_Y) + event.getAxisValue(MotionEvent.AXIS_Y)
        hat = 0
        if (x < -0.5f) hat = hat or Pad.LEFT
        if (x > 0.5f) hat = hat or Pad.RIGHT
        if (y < -0.5f) hat = hat or Pad.UP
        if (y > 0.5f) hat = hat or Pad.DOWN
        publish()
    }

    fun reset() {
        touch = 0
        keys = 0
        hat = 0
        publish()
    }

    private fun publish() {
        val all = touch or keys or hat
        NativeBridge.setButtons(if (phase) all else all and turbo.inv())
    }
}
