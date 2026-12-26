package com.ai7en.emu7en.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Свои коллекции игр: название → номера игр. */
@Singleton
class CollectionStore @Inject constructor(@ApplicationContext context: Context) {
    private val preferences = context.getSharedPreferences("collections", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val collections: StateFlow<Map<String, Set<Long>>> = state.asStateFlow()

    private fun load(): Map<String, Set<Long>> = preferences.all.mapNotNull { (name, value) ->
        (value as? String)?.let { name to it.split(',').mapNotNull(String::toLongOrNull).toSet() }
    }.toMap()

    private fun save(map: Map<String, Set<Long>>) {
        preferences.edit().clear().apply {
            map.forEach { (name, ids) -> putString(name, ids.joinToString(",")) }
        }.apply()
        state.value = map
    }

    fun add(name: String, ids: Collection<Long>) {
        val clean = name.trim().take(40)
        if (clean.isEmpty()) return
        save(state.value + (clean to (state.value[clean].orEmpty() + ids)))
    }

    fun remove(name: String, ids: Collection<Long>) {
        val rest = state.value[name].orEmpty() - ids.toSet()
        save(if (rest.isEmpty()) state.value - name else state.value + (name to rest))
    }

    fun delete(name: String) = save(state.value - name)

    fun forget(gameId: Long) = save(
        state.value.mapValues { it.value - gameId }.filterValues { it.isNotEmpty() },
    )
}

/** Одна игра из нескольких изданий: лишние можно скрыть. */
object Duplicates {
    /** Номера игр, которые лишние: остаётся избранное, потом самая игранная, потом с короткой подписью. */
    fun extra(games: List<Game>): Set<Long> =
        games.groupBy { it.console to CoverIndex.key(RomNames.baseName(it.fileName)) }
            .filterKeys { it.second.isNotEmpty() }
            .values
            .filter { it.size > 1 }
            .flatMap { group ->
                val keep = group.maxWith(
                    compareBy<Game>({ it.favorite }, { it.playSeconds }, { -it.fileName.length }),
                )
                group.filter { it.id != keep.id }
            }
            .map { it.id }
            .toSet()
}
