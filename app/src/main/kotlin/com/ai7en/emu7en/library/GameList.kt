package com.ai7en.emu7en.library

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.ai7en.emu7en.data.Meta
import com.ai7en.emu7en.data.GameMeta
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ai7en.emu7en.R
import com.ai7en.emu7en.data.Game
import com.ai7en.emu7en.data.ListPlate
import com.ai7en.emu7en.design.FilledTonalButton
import com.ai7en.emu7en.design.isRelief
import com.ai7en.emu7en.design.reliefSurface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Собственные оценки игр в звёздах (0 — без оценки). */
object Ratings {
    private var preferences: android.content.SharedPreferences? = null
    private val state = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val ratings: StateFlow<Map<Long, Int>> = state.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences("ratings", Context.MODE_PRIVATE)
        preferences = prefs
        state.value = prefs.all.mapNotNull { (key, value) ->
            val id = key.toLongOrNull() ?: return@mapNotNull null
            (value as? Int)?.let { id to it }
        }.toMap()
    }

    fun set(gameId: Long, stars: Int) {
        val value = stars.coerceIn(0, 5)
        preferences?.edit()?.apply { if (value == 0) remove(gameId.toString()) else putInt(gameId.toString(), value) }?.apply()
        state.value = if (value == 0) state.value - gameId else state.value + (gameId to value)
    }
}

/**
 * Строка списка. Обычная игра: стандартная иконка и название.
 * Выбранная: плашка, иконка вдвое больше, справа имя файла и сведения.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GameListRow(
    game: Game,
    selected: Boolean,
    plate: ListPlate,
    scale: Float,
    rating: Int,
    marked: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlay: () -> Unit,
    onRate: (Int) -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    if (!selected) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(if (marked) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier)
                .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
                .heightIn(min = 56.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GameArt(game, game.title, Modifier.size(48.dp * scale), small = true)
            Column(Modifier.weight(1f)) {
                Text(
                    (if (game.favorite) "★ " else "") + game.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(game.console.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (rating > 0) {
                Text("★$rating", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
        return
    }

    val surface = MaterialTheme.colorScheme.surface
    val consoleColor = consoleColor(game.console)
    val container = when (plate) {
        ListPlate.Soft -> Modifier.clip(shape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
        ListPlate.Relief ->
            if (isRelief()) {
                Modifier.reliefSurface(shape)
            } else {
                Modifier.shadow(8.dp, shape).clip(shape).background(surface)
            }
        ListPlate.Console -> Modifier.clip(shape).background(consoleColor.copy(alpha = 0.22f))
        ListPlate.Glass -> Modifier.clip(shape).background(surface.copy(alpha = 0.5f))
    }
    Box(Modifier.fillMaxWidth().animateContentSize().padding(horizontal = 4.dp, vertical = 10.dp).then(container)) {
        if (plate == ListPlate.Glass) {
            GameArt(game, "", Modifier.matchParentSize().blur(24.dp).alpha(0.55f))
            Box(Modifier.matchParentSize().background(surface.copy(alpha = 0.45f)))
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Шире 160 dp не растим: справа должно остаться место для названия.
                GameArt(game, game.title, Modifier.size((96.dp * scale).coerceAtMost(160.dp)), small = true)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(game.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(
                        game.console.label + " · " + playTime(game.playSeconds),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    val context = LocalContext.current
                    val meta by produceState<Meta?>(null, game.id) {
                        value = withContext(Dispatchers.IO) { GameMeta.of(context, game) }
                    }
                    meta?.let { m ->
                        val line = listOfNotNull(m.year, m.genre?.let(GameMeta::genreLabel), m.players?.let(GameMeta::playersLabel))
                            .joinToString(" · ")
                        if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        if (game.lastPlayed > 0) {
                            stringResource(R.string.last_played, DateUtils.getRelativeTimeSpanString(game.lastPlayed).toString())
                        } else {
                            stringResource(R.string.never_played)
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                for (star in 1..5) {
                    val label = stringResource(R.string.rate_stars, star)
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .combinedClickable(role = Role.Button, onClick = { onRate(if (rating == star) 0 else star) })
                            .semantics { contentDescription = label },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (star <= rating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            null,
                            tint = if (star <= rating) Color(0xFFEF9F27) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            FilledTonalButton(onClick = onPlay, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Rounded.PlayArrow, null)
                Text(stringResource(R.string.play), Modifier.padding(start = 4.dp))
            }
        }
    }
}

private fun playTime(seconds: Long): String {
    val minutes = seconds / 60
    return if (minutes >= 60) "${minutes / 60} ч ${minutes % 60} мин" else "$minutes мин"
}

private fun consoleColor(console: com.ai7en.emu7en.data.Console): Color = when (console) {
    com.ai7en.emu7en.data.Console.GB -> Color(0xFF6E8B3D)
    com.ai7en.emu7en.data.Console.GBC -> Color(0xFF00897B)
    com.ai7en.emu7en.data.Console.GBA -> Color(0xFF5E35B1)
    com.ai7en.emu7en.data.Console.NES -> Color(0xFFC62828)
    com.ai7en.emu7en.data.Console.SNES -> Color(0xFF7E57C2)
    com.ai7en.emu7en.data.Console.MD -> Color(0xFF1565C0)
    com.ai7en.emu7en.data.Console.SMS -> Color(0xFFD84315)
    com.ai7en.emu7en.data.Console.GG -> Color(0xFF00838F)
    com.ai7en.emu7en.data.Console.PCE -> Color(0xFFAD1457)
    com.ai7en.emu7en.data.Console.PICO8 -> Color(0xFF7E2553)
}
