package com.ai7en.emu7en.player

import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ai7en.emu7en.core.Pad
import com.ai7en.emu7en.data.Console
import com.ai7en.emu7en.data.PadKey
import com.ai7en.emu7en.data.SkinFrame
import com.ai7en.emu7en.data.SkinImages
import com.ai7en.emu7en.data.SkinItem
import com.ai7en.emu7en.data.SkinLayout
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Где лежит скин на экране: масштаб и левый верхний угол в пикселях. */
data class SkinPlacement(val scale: Float, val left: Float, val top: Float) {
    companion object {
        /** Вписывает макет целиком, по центру и прижимая вниз — под большой палец. */
        fun fit(layout: SkinLayout, width: Float, height: Float): SkinPlacement {
            val scale = minOf(width / layout.width, height / layout.height)
            return SkinPlacement(scale, (width - layout.width * scale) / 2, height - layout.height * scale)
        }
    }
}

@Composable
fun SkinBox(frame: SkinFrame, placement: SkinPlacement): Modifier {
    val density = LocalDensity.current
    return with(density) {
        Modifier
            .offset {
                IntOffset(
                    (placement.left + frame.x * placement.scale).roundToInt(),
                    (placement.top + frame.y * placement.scale).roundToInt(),
                )
            }
            .size((frame.width * placement.scale).toDp(), (frame.height * placement.scale).toDp())
    }
}

@Composable
fun SkinPicture(bitmap: Bitmap?, frame: SkinFrame, placement: SkinPlacement) {
    if (bitmap == null) return
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    Image(image, null, SkinBox(frame, placement), contentScale = ContentScale.FillBounds)
}

private fun mask(input: String, console: Console): Int {
    // Genesis Plus GX: A, B, C и X, Y, Z соответствуют Y, B, A и L, X, R в RetroPad.
    if (console == Console.MD) {
        when (input) {
            "a" -> return Pad.Y
            "b" -> return Pad.B
            "c" -> return Pad.A
            "x" -> return Pad.L
            "y" -> return Pad.X
            "z" -> return Pad.R
        }
    }
    return when (input) {
        "a" -> Pad.A
        "b" -> Pad.B
        "x" -> Pad.X
        "y" -> Pad.Y
        "l", "l1" -> Pad.L
        "r", "r1" -> Pad.R
        "start" -> Pad.START
        "select", "mode" -> Pad.SELECT
        "up" -> Pad.UP
        "down" -> Pad.DOWN
        "left" -> Pad.LEFT
        "right" -> Pad.RIGHT
        else -> 0
    }
}

private fun itemMask(item: SkinItem, x: Float, y: Float, console: Console): Int {
    if (!item.directional) return item.inputs.fold(0) { all, input -> all or mask(input, console) }
    val dx = (x - item.frame.x) / item.frame.width - 0.5f
    val dy = (y - item.frame.y) / item.frame.height - 0.5f
    var result = 0
    if (abs(dx) > 0.1f && abs(dx) > abs(dy) * 0.45f) result = if (dx < 0) Pad.LEFT else Pad.RIGHT
    if (abs(dy) > 0.1f && abs(dy) > abs(dx) * 0.45f) result = result or if (dy < 0) Pad.UP else Pad.DOWN
    return result
}

/** Кнопки скина: все касания разбираются вместе, палец можно вести с кнопки на кнопку. */
@Composable
fun SkinControls(
    input: InputState,
    console: Console,
    layout: SkinLayout,
    images: SkinImages,
    placement: SkinPlacement,
    vibration: Boolean,
    onMenu: () -> Unit,
    onFastForward: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(emptySet<Int>()) }
    val menu by rememberUpdatedState(onMenu)
    val fast by rememberUpdatedState(onFastForward)

    fun special(item: SkinItem) = when {
        "menu" in item.inputs -> menu
        item.inputs.any { it.endsWith("fastForward", ignoreCase = true) } -> fast
        else -> null
    }

    Box(
        modifier.pointerInput(layout, placement, vibration) {
            awaitEachGesture {
                var held = emptySet<Int>()
                var buttons = 0
                try {
                    do {
                        val event = awaitPointerEvent()
                        var next = 0
                        val hit = mutableSetOf<Int>()
                        event.changes.filter { it.pressed }.forEach { change ->
                            val x = (change.position.x - placement.left) / placement.scale
                            val y = (change.position.y - placement.top) / placement.scale
                            layout.items.forEachIndexed { index, item ->
                                if (item.touchArea.contains(x, y)) {
                                    hit += index
                                    next = next or itemMask(item, x, y, console)
                                }
                            }
                            change.consume()
                        }
                        val added = hit - held
                        if (vibration && (added.isNotEmpty() || next and buttons.inv() != 0)) {
                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        }
                        input.setTouch(next)
                        buttons = next
                        held = hit
                        pressed = hit
                        added.forEach { special(layout.items[it])?.invoke() }
                    } while (event.changes.any { it.pressed })
                } finally {
                    input.setTouch(0)
                    pressed = emptySet()
                }
            }
        },
    ) {
        layout.items.forEachIndexed { index, item ->
            SkinPicture(images.items[index], item.frame, placement)
            val description = if (item.directional) "Крестовина" else item.inputs.joinToString().uppercase()
            fun tap(bits: Int) {
                scope.launch {
                    input.setTouch(bits)
                    delay(150)
                    input.setTouch(0)
                }
            }
            Box(
                SkinBox(item.frame, placement)
                    .background(
                        if (index in pressed) Color.White.copy(alpha = 0.18f) else Color.Transparent,
                        RoundedCornerShape(50),
                    )
                    .semantics {
                        contentDescription = description
                        if (item.directional) {
                            customActions = listOf(PadKey.Up, PadKey.Down, PadKey.Left, PadKey.Right).map { key ->
                                CustomAccessibilityAction(key.label) { tap(key.mask); true }
                            }
                        } else {
                            onClick {
                                special(item)?.invoke() ?: tap(item.inputs.fold(0) { all, i -> all or mask(i, console) })
                                true
                            }
                        }
                    },
            )
        }
    }
}
