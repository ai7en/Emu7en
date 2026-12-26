package com.ai7en.emu7en.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Пропорции, режим масштаба и увеличение. */
data class DisplayChoice(val aspect: Aspect, val zoom: Zoom, val percent: Int)

enum class DisplayScope { Global, Console, Game }

/** Настройки экрана: для игры, для консоли или общие (из [Settings]). */
@Singleton
class DisplayRepository @Inject constructor(@ApplicationContext context: Context) {
    private val preferences = context.getSharedPreferences("display", Context.MODE_PRIVATE)

    private fun key(scope: DisplayScope, console: Console, gameId: Long) =
        if (scope == DisplayScope.Game) "g_$gameId" else "c_${console.name}"

    private fun read(key: String): DisplayChoice? = preferences.getString(key, null)?.split('|')?.let { p ->
        if (p.size < 3) return null
        DisplayChoice(
            Aspect.entries.getOrElse(p[0].toIntOrNull() ?: 0) { Aspect.Core },
            Zoom.entries.getOrElse(p[1].toIntOrNull() ?: 0) { Zoom.Fit },
            (p[2].toIntOrNull() ?: 100).coerceIn(100, 200),
        )
    }

    fun scope(console: Console, gameId: Long): DisplayScope = when {
        preferences.contains("g_$gameId") -> DisplayScope.Game
        preferences.contains("c_${console.name}") -> DisplayScope.Console
        else -> DisplayScope.Global
    }

    fun resolve(console: Console, gameId: Long, global: Settings): DisplayChoice =
        read("g_$gameId") ?: read("c_${console.name}") ?: DisplayChoice(global.aspect, global.zoom, global.zoomPercent)

    fun save(scope: DisplayScope, console: Console, gameId: Long, choice: DisplayChoice) {
        if (scope == DisplayScope.Global) return
        preferences.edit().putString(key(scope, console, gameId), "${choice.aspect.ordinal}|${choice.zoom.ordinal}|${choice.percent}").apply()
    }

    /** Делает [scope] действующим: более частные настройки убираются, нужная создаётся из текущих значений. */
    fun activate(scope: DisplayScope, console: Console, gameId: Long, current: DisplayChoice) {
        preferences.edit().apply {
            when (scope) {
                DisplayScope.Global -> { remove("g_$gameId"); remove("c_${console.name}") }
                DisplayScope.Console -> { remove("g_$gameId"); putString("c_${console.name}", encode(current)) }
                DisplayScope.Game -> putString("g_$gameId", encode(current))
            }
        }.apply()
    }

    fun forgetGame(gameId: Long) = preferences.edit().remove("g_$gameId").apply()

    private fun encode(c: DisplayChoice) = "${c.aspect.ordinal}|${c.zoom.ordinal}|${c.percent}"
}
