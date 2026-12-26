package com.ai7en.emu7en

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import com.ai7en.emu7en.data.Game
import com.ai7en.emu7en.player.PlayerActivity

/** Ярлыки последних игр на значке приложения. */
fun publishShortcuts(context: Context, games: List<Game>) {
    val manager = context.getSystemService(ShortcutManager::class.java) ?: return
    val recent = games.filter { it.lastPlayed > 0 }.sortedByDescending { it.lastPlayed }.take(3)
    val shortcuts = recent.map { game ->
        ShortcutInfo.Builder(context, "game-${game.id}")
            .setShortLabel(game.title.ifBlank { game.fileName })
            .setIcon(Icon.createWithResource(context, R.drawable.ic_launcher))
            .setIntent(PlayerActivity.intent(context, game.id).setAction(Intent.ACTION_VIEW))
            .build()
    }
    // Пустой список до загрузки базы тоже допустим: он заменится следующим.
    runCatching { manager.dynamicShortcuts = shortcuts }
}
