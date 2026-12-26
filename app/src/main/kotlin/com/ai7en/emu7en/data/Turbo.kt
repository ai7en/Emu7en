package com.ai7en.emu7en.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Кнопки с автоповтором для каждой игры. */
@Singleton
class TurboStore @Inject constructor(@ApplicationContext context: Context) {
    private val preferences = context.getSharedPreferences("turbo", Context.MODE_PRIVATE)

    fun mask(gameId: Long): Int = preferences.getInt("$gameId", 0)

    fun set(gameId: Long, mask: Int) {
        preferences.edit().apply { if (mask == 0) remove("$gameId") else putInt("$gameId", mask) }.apply()
    }
}
