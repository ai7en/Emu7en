package com.ai7en.emu7en

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ai7en.emu7en.core.Achievements
import com.ai7en.emu7en.core.Network
import com.ai7en.emu7en.data.GameDao
import com.ai7en.emu7en.data.GameDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Избранное, время в игре и своё название. */
private val addLibraryFields = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE games ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE games ADD COLUMN playSeconds INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE games ADD COLUMN customTitle TEXT")
    }
}

private val addHidden = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE games ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
    }
}

@HiltAndroidApp
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        com.ai7en.emu7en.data.CrashLog.init(this)
        Network.init(this)
        com.ai7en.emu7en.library.Ratings.init(this)
        Achievements.init(this)
        kotlin.concurrent.thread {
            com.ai7en.emu7en.data.AppStorage.collectLeftovers(this)
            com.ai7en.emu7en.data.AppStorage.installExamples(this)
            com.ai7en.emu7en.data.CrashLog.collectExits(this)
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): GameDatabase =
        Room.databaseBuilder(context, GameDatabase::class.java, "library.db").addMigrations(addLibraryFields, addHidden).build()

    @Provides
    fun games(database: GameDatabase): GameDao = database.games()
}
