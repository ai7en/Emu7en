package com.ai7en.emu7en.player

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ai7en.emu7en.R
import com.ai7en.emu7en.core.Pad
import com.ai7en.emu7en.data.Console
import com.ai7en.emu7en.data.PadKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import kotlin.math.abs

data class ControlStyle(val scale: Float, val opacity: Float, val vibration: Boolean)

private val Fill = Color(0x33FFFFFF)
private val Edge = Color(0x80FFFFFF)

private data class FaceButton(
    val label: String,
    val mask: Int,
    val alignment: Alignment,
    val size: Int,
    val glyph: List<String>? = null,
)

/** Значки кнопок из шрифта PICO-8 (CC0): такими же игры пишут подсказки. */
private val Pico8O = listOf(".XXXXX.", "XX...XX", "XX.X.XX", "XX...XX", ".XXXXX.")
private val Pico8X = listOf(".XXXXX.", "XX.X.XX", "XXX.XXX", "XX.X.XX", ".XXXXX.")

/** Расположение кнопок повторяет геймпад консоли. */
private fun faceButtons(console: Console): List<FaceButton> = when (console) {
    Console.SNES -> listOf(
        FaceButton("X", Pad.X, Alignment.TopCenter, 56),
        FaceButton("Y", Pad.Y, Alignment.CenterStart, 56),
        FaceButton("A", Pad.A, Alignment.CenterEnd, 56),
        FaceButton("B", Pad.B, Alignment.BottomCenter, 56),
    )
    Console.PCE -> listOf(
        FaceButton("II", Pad.B, Alignment.BottomStart, 72),
        FaceButton("I", Pad.A, Alignment.TopEnd, 72),
    )
    Console.PICO8 -> listOf(
        FaceButton("O", Pad.B, Alignment.BottomStart, 72, Pico8O),
        FaceButton("X", Pad.A, Alignment.TopEnd, 72, Pico8X),
    )
    else -> listOf(
        FaceButton("B", Pad.B, Alignment.BottomStart, 72),
        FaceButton("A", Pad.A, Alignment.TopEnd, 72),
    )
}

@Composable
fun TouchControls(
    input: InputState,
    console: Console,
    style: ControlStyle,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    editor: LayoutEditor = LayoutEditor(),
) {
    // topInset — над кнопками: туда их тоже можно перетащить.
    BoxWithConstraints(modifier.graphicsLayer { alpha = style.opacity }.padding(16.dp).padding(top = topInset)) {
        // Крестовине и шести кнопкам Mega Drive нужно 328 dp по ширине: на узком экране не растягиваем.
        val scale = if (console == Console.MD) minOf(style.scale, maxOf(1f, maxWidth / 328.dp)) else style.scale
        // Меньше 48 dp кнопки не становятся при любом масштабе.
        fun scaled(size: Int) = maxOf(48.dp, (size * scale).dp)
        val pill = RoundedCornerShape(50)
        Movable("dpad", Alignment.CenterStart, editor) { DPad(input, scale, style.vibration, Modifier) }
        Movable("face", Alignment.CenterEnd, editor) {
            if (console == Console.MD) {
                SixButtons(input, scale, style.vibration, Modifier)
            } else {
                Box(Modifier.size((156 * scale).dp)) {
                    faceButtons(console).forEach {
                        PadButton(
                            it.label, it.mask, input, style.vibration, CircleShape,
                            Modifier.align(it.alignment).size(scaled(it.size)), it.glyph,
                        )
                    }
                }
            }
        }
        if (console == Console.GBA || console == Console.SNES) {
            Movable("l", Alignment.TopStart, editor) {
                PadButton("L", Pad.L, input, style.vibration, pill, Modifier.size(scaled(96), scaled(48)))
            }
            Movable("r", Alignment.TopEnd, editor) {
                PadButton("R", Pad.R, input, style.vibration, pill, Modifier.size(scaled(96), scaled(48)))
            }
        }
        Movable("system", Alignment.BottomCenter, editor) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                // У PICO-8 кнопки Select нет, а Start открывает паузу.
                if (console != Console.PICO8) {
                    PadButton("SELECT", Pad.SELECT, input, style.vibration, pill, Modifier.size(scaled(84), scaled(48)))
                }
                val start = when (console) {
                    Console.PCE -> "RUN"
                    Console.PICO8 -> "PAUSE"
                    else -> "START"
                }
                PadButton(start, Pad.START, input, style.vibration, pill, Modifier.size(scaled(84), scaled(48)))
            }
        }
    }
}

/** Шесть кнопок Mega Drive двумя наклонными рядами, как на геймпаде, с зазорами между ними. */
@Composable
private fun SixButtons(input: InputState, scale: Float, vibration: Boolean, modifier: Modifier) {
    // Ниже 1 расстояния не сжимаются: кнопки остаются 48 dp и не должны соприкасаться.
    val k = maxOf(1f, scale)
    val size = (48 * k).dp
    val pitch = (56 * k).dp
    val rise = (18 * k).dp
    val rowGap = (58 * k).dp
    // Genesis Plus GX: A, B, C и X, Y, Z соответствуют Y, B, A и L, X, R в RetroPad.
    val bottom = listOf("A" to Pad.Y, "B" to Pad.B, "C" to Pad.A)
    val top = listOf("X" to Pad.L, "Y" to Pad.X, "Z" to Pad.R)
    val height = size + rowGap + rise * 2
    Box(modifier.size(size + pitch * 2, height)) {
        listOf(bottom to 0.dp, top to rowGap).forEach { (row, lift) ->
            row.forEachIndexed { index, (label, mask) ->
                PadButton(
                    label,
                    mask,
                    input,
                    vibration,
                    CircleShape,
                    Modifier.offset(x = pitch * index, y = height - size - rise * index - lift).size(size),
                )
            }
        }
    }
}

@Composable
private fun PadButton(
    label: String,
    mask: Int,
    input: InputState,
    vibration: Boolean,
    shape: Shape,
    modifier: Modifier,
    glyph: List<String>? = null,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    Box(
        modifier
            .clip(shape)
            .background(Fill)
            .border(1.dp, Edge, shape)
            .semantics {
                contentDescription = label
                // Для TalkBack: активация даёт короткое нажатие.
                onClick {
                    scope.launch {
                        input.touch(mask, true)
                        delay(100)
                        input.touch(mask, false)
                    }
                    true
                }
            }
            .pointerInput(mask, vibration) {
                awaitEachGesture {
                    awaitFirstDown()
                    if (vibration) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    input.touch(mask, true)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        input.touch(mask, false)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (glyph == null) {
            Text(label, color = Color.White)
        } else {
            // TalkBack читает label из contentDescription, здесь только рисунок.
            Canvas(Modifier.size(28.dp, 20.dp)) {
                val cell = size.width / glyph.first().length
                glyph.forEachIndexed { row, line ->
                    line.forEachIndexed { column, dot ->
                        if (dot == 'X') drawRect(Color.White, Offset(column * cell, row * cell), Size(cell, cell))
                    }
                }
            }
        }
    }
}

/** Крестовина одним элементом: палец можно вести между направлениями и диагоналями. */
@Composable
private fun DPad(input: InputState, scale: Float, vibration: Boolean, modifier: Modifier) {
    val view = LocalView.current
    val description = stringResource(R.string.dpad)
    val all = Pad.UP or Pad.DOWN or Pad.LEFT or Pad.RIGHT
    val scope = rememberCoroutineScope()
    // Для TalkBack направления доступны как действия элемента.
    val actions = listOf(PadKey.Up, PadKey.Down, PadKey.Left, PadKey.Right).map { direction ->
        CustomAccessibilityAction(direction.label) {
            scope.launch {
                input.touch(direction.mask, true)
                delay(200)
                input.touch(direction.mask, false)
            }
            true
        }
    }
    val side = (160 * scale).dp
    val thickness = (56 * scale).dp
    val reach = (52 * scale).toInt()
    Box(
        modifier
            .size(side)
            .semantics {
                contentDescription = description
                customActions = actions
            }
            .pointerInput(vibration) {
                awaitEachGesture {
                    var change = awaitFirstDown()
                    var current = 0
                    try {
                        while (change.pressed) {
                            val x = change.position.x / size.width - 0.5f
                            val y = change.position.y / size.height - 0.5f
                            var next = 0
                            // Ось срабатывает, если она не слишком мала относительно другой.
                            if (abs(x) > 0.1f && abs(x) > abs(y) * 0.45f) next = if (x < 0) Pad.LEFT else Pad.RIGHT
                            if (abs(y) > 0.1f && abs(y) > abs(x) * 0.45f) {
                                next = next or if (y < 0) Pad.UP else Pad.DOWN
                            }
                            if (next != current) {
                                if (vibration) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                input.touch(all, false)
                                input.touch(next, true)
                                current = next
                            }
                            change.consume()
                            change = awaitPointerEvent().changes.firstOrNull { it.id == change.id } ?: break
                        }
                    } finally {
                        input.touch(all, false)
                    }
                }
            },
    ) {
        val bar = RoundedCornerShape(18.dp)
        Box(Modifier.align(Alignment.Center).size(side, thickness).clip(bar).background(Fill).border(1.dp, Edge, bar))
        Box(Modifier.align(Alignment.Center).size(thickness, side).clip(bar).background(Fill).border(1.dp, Edge, bar))
        listOf("▲" to (0 to -reach), "▼" to (0 to reach), "◀" to (-reach to 0), "▶" to (reach to 0)).forEach { (arrow, at) ->
            Text(arrow, Modifier.align(Alignment.Center).offset(at.first.dp, at.second.dp), color = Color.White)
        }
    }
}
