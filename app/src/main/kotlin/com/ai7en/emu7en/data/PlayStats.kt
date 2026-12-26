package com.ai7en.emu7en.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

object Streak {
    /** Дней подряд, оканчивая сегодня (или вчера, если сегодня ещё не играли). */
    fun of(days: Set<Long>, today: Long): Int {
        var day = if (today in days) today else today - 1
        var count = 0
        while (day in days) { count++; day-- }
        return count
    }
}

/** Время игры по дням и консолям. */
@Singleton
class PlayStats @Inject constructor(@ApplicationContext context: Context) {
    private val preferences = context.getSharedPreferences("stats", Context.MODE_PRIVATE)

    fun add(console: Console, seconds: Long, today: Long = LocalDate.now().toEpochDay()) {
        if (seconds <= 0) return
        preferences.edit()
            .putLong("d_$today", preferences.getLong("d_$today", 0) + seconds)
            .putLong("c_${console.name}", preferences.getLong("c_${console.name}", 0) + seconds)
            .apply()
    }

    /** Секунды за последние [count] дней, от старых к новым. */
    fun lastDays(count: Int, today: Long = LocalDate.now().toEpochDay()): List<Pair<Long, Long>> =
        (today - count + 1..today).map { it to preferences.getLong("d_$it", 0) }

    fun streak(today: Long = LocalDate.now().toEpochDay()): Int = Streak.of(
        preferences.all.keys.filter { it.startsWith("d_") && preferences.getLong(it, 0) > 0 }
            .mapNotNull { it.removePrefix("d_").toLongOrNull() }.toSet(),
        today,
    )

    fun byConsole(): List<Pair<Console, Long>> = Console.entries
        .map { it to preferences.getLong("c_${it.name}", 0) }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
}
