package com.ai7en.emu7en.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "games", indices = [Index(value = ["fileName"], unique = true)])
data class Game(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val path: String,
    val coverPath: String? = null,
    val screenshotPath: String? = null,
    /** Картинки, выбранные пользователем, не заменяются автоматически. */
    val customCover: Boolean = false,
    val customScreenshot: Boolean = false,
    /** Меняется при замене картинки, чтобы интерфейс перечитал файл. */
    val artVersion: Long = 0,
    val lastPlayed: Long = 0,
    @ColumnInfo(defaultValue = "0") val favorite: Boolean = false,
    @ColumnInfo(defaultValue = "0") val playSeconds: Long = 0,
    /** Название, заданное пользователем. */
    val customTitle: String? = null,
    @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
) {
    val title: String get() = customTitle ?: RomNames.title(fileName)
    val console: Console get() = RomNames.console(fileName) ?: Console.GB
}

@Dao
interface GameDao {
    @Query("SELECT * FROM games ORDER BY fileName COLLATE NOCASE")
    fun observe(): Flow<List<Game>>

    @Query("SELECT * FROM games")
    suspend fun all(): List<Game>

    @Query("SELECT * FROM games WHERE id = :id")
    suspend fun byId(id: Long): Game?

    @Query("SELECT * FROM games WHERE fileName = :fileName")
    suspend fun byFileName(fileName: String): Game?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(game: Game): Long

    @Query("UPDATE games SET coverPath = :path, customCover = :custom, artVersion = :version WHERE id = :id")
    suspend fun setCover(id: Long, path: String, custom: Boolean, version: Long)

    @Query("UPDATE games SET screenshotPath = :path, customScreenshot = :custom, artVersion = :version WHERE id = :id")
    suspend fun setScreenshot(id: Long, path: String, custom: Boolean, version: Long)

    @Query("UPDATE games SET path = :path WHERE id = :id")
    suspend fun setPath(id: Long, path: String)

    @Query("UPDATE games SET lastPlayed = :time WHERE id = :id")
    suspend fun touch(id: Long, time: Long)

    @Query("UPDATE games SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE games SET playSeconds = playSeconds + :seconds WHERE id = :id")
    suspend fun addPlayTime(id: Long, seconds: Long)

    @Query("UPDATE games SET customTitle = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String?)

    @Query("UPDATE games SET favorite = :favorite WHERE id IN (:ids)")
    suspend fun setFavorites(ids: List<Long>, favorite: Boolean)

    @Query("UPDATE games SET hidden = :hidden WHERE id IN (:ids)")
    suspend fun setHidden(ids: List<Long>, hidden: Boolean)

    @Query("DELETE FROM games WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(entities = [Game::class], version = 3, exportSchema = false)
abstract class GameDatabase : RoomDatabase() {
    abstract fun games(): GameDao
}
