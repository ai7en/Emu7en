package com.ai7en.emu7en.core

import android.view.Surface

/** Биты кнопок в порядке RETRO_DEVICE_ID_JOYPAD_*. */
object Pad {
    const val B = 1 shl 0
    const val Y = 1 shl 1
    const val SELECT = 1 shl 2
    const val START = 1 shl 3
    const val UP = 1 shl 4
    const val DOWN = 1 shl 5
    const val LEFT = 1 shl 6
    const val RIGHT = 1 shl 7
    const val A = 1 shl 8
    const val X = 1 shl 9
    const val L = 1 shl 10
    const val R = 1 shl 11
}

object NativeBridge {
    init {
        System.loadLibrary("emu7en")
    }

    /** Возвращает null при успехе, иначе текст ошибки. */
    external fun start(
        core: String,
        rom: String,
        systemDir: String,
        saveDir: String,
        sramPath: String,
        rtcPath: String,
        options: Array<String>,
    ): String?

    external fun stop()
    external fun setSurface(surface: Surface?)
    external fun setPaused(paused: Boolean)
    external fun setButtons(mask: Int)
    external fun saveState(path: String): Boolean
    external fun loadState(path: String): Boolean
    external fun flushSaves()

    /** [ширина, высота, пиксели ARGB…] или null, если кадра ещё нет. */
    external fun screenshot(): IntArray?

    external fun reset()

    /** Включённые чит-коды; пустой массив выключает всё. */
    external fun setCheats(codes: Array<String>)

    /** Копить ли снимки для перемотки. */
    external fun setRewind(enabled: Boolean)

    /** Пока true, игра идёт назад. */
    external fun setRewinding(active: Boolean)

    /** 1 — обычная скорость, до 4. */
    external fun setSpeed(speed: Int)
    external fun setVideo(aspect: Int, integerScale: Boolean, smooth: Boolean, zoomMode: Int, zoomPercent: Int)

    /** Пустой [source] отключает шейдер. Возвращает текст ошибки компиляции или null. */
    external fun setShader(source: String, names: Array<String>, values: FloatArray): String?
    external fun setShaderParam(name: String, value: Float)

    /** Строки «ключ, название, значение, варианты через |», разделённые U+001F. */
    external fun coreOptions(): Array<String>
    external fun setCoreOption(key: String, value: String)

    external fun raInit()
    external fun raConfigure(console: Int)
    external fun raLogin(user: String, secret: String, token: Boolean)
    external fun raLogout()
    external fun raLoggedIn(): Boolean
    external fun raRespond(id: Long, status: Int, body: ByteArray)

    /** Строки «id\u001fполучено\u001fочки\u001fназвание\u001fописание», по одной в строке. */
    external fun raList(): ByteArray
}
