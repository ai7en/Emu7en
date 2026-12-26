package com.ai7en.emu7en.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Сдвиги групп кнопок в dp и режим их перетаскивания. */
data class LayoutEditor(
    val editing: Boolean = false,
    val offsets: Map<String, Pair<Float, Float>> = emptyMap(),
    val onMove: (String, Float, Float) -> Unit = { _, _, _ -> },
)

private val groupNames = mapOf(
    "dpad" to "Крестовина",
    "face" to "Кнопки действий",
    "l" to "L",
    "r" to "R",
    "system" to "Select и Start",
)

/** Группа кнопок на своём месте плюс сохранённый сдвиг, не дальше краёв экрана. */
@Composable
fun BoxScope.Movable(group: String, alignment: Alignment, editor: LayoutEditor, content: @Composable () -> Unit) {
    val density = LocalDensity.current.density
    var base by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var parent by remember { mutableStateOf(IntSize.Zero) }

    fun clamp(x: Float, y: Float): Offset = if (parent == IntSize.Zero) {
        Offset(x, y)
    } else {
        Offset(
            x.coerceIn(-base.x, maxOf(-base.x, parent.width - base.x - size.width)),
            y.coerceIn(-base.y, maxOf(-base.y, parent.height - base.y - size.height)),
        )
    }

    val saved = editor.offsets[group] ?: (0f to 0f)
    val shift = clamp(saved.first * density, saved.second * density)
    val current by rememberUpdatedState(shift)
    val move by rememberUpdatedState(editor.onMove)

    fun moveBy(dx: Float, dy: Float, from: Offset): Offset {
        val next = clamp(from.x + dx, from.y + dy)
        move(group, next.x / density, next.y / density)
        return next
    }

    Box(
        Modifier
            .align(alignment)
            .onPlaced {
                base = it.positionInParent()
                size = it.size
                parent = it.parentLayoutCoordinates?.size ?: IntSize.Zero
            }
            .offset { IntOffset(shift.x.roundToInt(), shift.y.roundToInt()) },
    ) {
        content()
        if (editor.editing) {
            val frame = RoundedCornerShape(20.dp)
            val name = groupNames[group] ?: group
            val step = 16 * density
            Box(
                Modifier
                    .matchParentSize()
                    .background(Color(0x407C4DFF), frame)
                    .border(2.dp, Color(0xFFB39DFF), frame)
                    .semantics {
                        contentDescription = name
                        customActions = listOf(
                            CustomAccessibilityAction("Левее") { moveBy(-step, 0f, current); true },
                            CustomAccessibilityAction("Правее") { moveBy(step, 0f, current); true },
                            CustomAccessibilityAction("Выше") { moveBy(0f, -step, current); true },
                            CustomAccessibilityAction("Ниже") { moveBy(0f, step, current); true },
                        )
                    }
                    .pointerInput(group, base, parent) {
                        var at = Offset.Zero
                        detectDragGestures(onDragStart = { at = current }) { change, amount ->
                            change.consume()
                            at = moveBy(amount.x, amount.y, at)
                        }
                    },
            )
        }
    }
}
