package com.ai7en.emu7en.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class Cheat(val name: String, val code: String, val enabled: Boolean = true) {
    companion object {
        fun encode(list: List<Cheat>): String = list.joinToString("\n") {
            "${if (it.enabled) 1 else 0}\t${clean(it.name)}\t${clean(it.code)}"
        }

        fun decode(text: String): List<Cheat> = text.lines().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size == 3) Cheat(parts[1], parts[2], parts[0] == "1") else null
        }

        private fun clean(value: String) = value.replace('\t', ' ').replace('\n', ' ').trim()
    }
}

/** Чит-коды каждой игры. */
@Singleton
class CheatStore @Inject constructor(@ApplicationContext context: Context) {
    private val preferences = context.getSharedPreferences("cheats", Context.MODE_PRIVATE)

    fun list(gameId: Long): List<Cheat> = Cheat.decode(preferences.getString("$gameId", "").orEmpty())

    fun save(gameId: Long, list: List<Cheat>) {
        preferences.edit().putString("$gameId", Cheat.encode(list)).apply()
    }

    fun enabled(gameId: Long): Array<String> = list(gameId).filter { it.enabled }.map { it.code }.toTypedArray()

    fun forget(gameId: Long) {
        preferences.edit().remove("$gameId").apply()
    }
}
