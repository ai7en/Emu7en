package com.ai7en.emu7en.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ai7en.emu7en.data.Console
import com.ai7en.emu7en.data.FrameCheck
import com.ai7en.emu7en.data.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Свой цвет у каждой консоли: полки, заглушки, подписи. */
val Console.color: Color
    get() = when (this) {
        Console.GB -> Color(0xFF6E8B3D)
        Console.GBC -> Color(0xFF00897B)
        Console.GBA -> Color(0xFF5E35B1)
        Console.NES -> Color(0xFFC62828)
        Console.SNES -> Color(0xFF7E57C2)
        Console.MD -> Color(0xFF1565C0)
        Console.SMS -> Color(0xFFD84315)
        Console.GG -> Color(0xFF00838F)
        Console.PCE -> Color(0xFFAD1457)
        Console.PICO8 -> Color(0xFF7E2553)
    }

/** Ширина к высоте типичной коробки. */
val Console.boxRatio: Float
    get() = when (this) {
        Console.GB, Console.GBC, Console.GBA, Console.PCE, Console.PICO8 -> 1f
        Console.SNES -> 1.3f
        Console.NES, Console.MD, Console.SMS, Console.GG -> 0.72f
    }

private class Picture(val bitmap: Bitmap, val isCover: Boolean)

@Composable
private fun rememberPicture(game: Game): Picture? {
    val picture by produceState<Picture?>(null, game.coverPath, game.screenshotPath, game.artVersion) {
        value = withContext(Dispatchers.IO) {
            game.coverPath?.let { decodeSampled(it, 768) }?.let { Picture(it, true) }
                ?: game.screenshotPath?.let { decodeSampled(it, 768) }
                    ?.takeUnless { FrameCheck.isBlank(it) }
                    ?.let { Picture(it, false) }
        }
    }
    return picture
}

/**
 * Обложка без пустых полей: картинка сохраняет свои пропорции и прижата к низу
 * отведённого места. Кадр из игры обрезается по месту, без картинки — заглушка.
 */
@Composable
fun GameArt(game: Game, description: String, modifier: Modifier, small: Boolean = false) {
    val picture = rememberPicture(game)
    val shape = RoundedCornerShape(16.dp)
    Box(modifier.semantics { contentDescription = description }, contentAlignment = Alignment.BottomCenter) {
        when {
            picture == null -> Placeholder(game, small, Modifier.fillMaxSize().shadow(4.dp, shape).clip(shape))
            picture.isCover -> {
                val bitmap = picture.bitmap
                Image(
                    bitmap.asImageBitmap(),
                    null,
                    Modifier
                        .aspectRatio(bitmap.width.toFloat() / bitmap.height)
                        .shadow(6.dp, shape)
                        .clip(shape),
                    contentScale = ContentScale.Crop,
                )
            }
            else -> Image(
                picture.bitmap.asImageBitmap(),
                null,
                Modifier.fillMaxSize().shadow(4.dp, shape).clip(shape),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun Placeholder(game: Game, small: Boolean, modifier: Modifier) {
    val color = game.console.color
    Column(
        modifier
            .background(Brush.linearGradient(listOf(color, androidx.compose.ui.graphics.lerp(color, Color.Black, 0.35f))))
            .padding(8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Название нужно всегда: без обложки иначе не понять, какая это игра.
        Text(
            game.title,
            color = Color.White,
            style = if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
            maxLines = if (small) 5 else 4,
            overflow = TextOverflow.Ellipsis,
        )
        Text(game.console.label, color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/** Размытый фон под каруселью. */
@Composable
fun BackdropArt(game: Game, modifier: Modifier) {
    val picture = rememberPicture(game) ?: return
    Image(picture.bitmap.asImageBitmap(), null, modifier, contentScale = ContentScale.Crop)
}

fun decodeSampled(path: String, maxSide: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}
