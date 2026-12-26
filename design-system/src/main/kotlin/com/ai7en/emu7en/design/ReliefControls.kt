package com.ai7en.emu7en.design

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp

/** Включена ли одна из тем «Рельеф». */
@Composable
fun isRelief(): Boolean = LocalMode.current.let { it == ThemeMode.Relief || it == ThemeMode.ReliefNight }

/** Вдавленная поверхность: тени падают внутрь. */
private fun Modifier.reliefInset(shape: Shape, dark: Boolean, fill: Color): Modifier = drawWithContent {
    drawContent()
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return@drawWithContent
    val outline = shape.createOutline(size, layoutDirection, this)
    val inner = Path().apply { addOutline(outline) }
    val ring = Path().apply {
        addRect(Rect(-size.width, -size.height, size.width * 2, size.height * 2))
        addOutline(outline)
        fillType = PathFillType.EvenOdd
    }
    val radius = 5.dp.toPx()
    val shift = 3.dp.toPx()
    val light = if (dark) 0xFF30343C.toInt() else 0xFFFFFFFF.toInt()
    val shade = if (dark) 0xFF15171B.toInt() else 0xFFB4B9C6.toInt()
    clipPath(inner) {
        drawIntoCanvas { canvas ->
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = fill.toArgb() }
            paint.setShadowLayer(radius, shift, shift, shade)
            canvas.nativeCanvas.drawPath(ring.asAndroidPath(), paint)
            paint.setShadowLayer(radius, -shift, -shift, light)
            canvas.nativeCanvas.drawPath(ring.asAndroidPath(), paint)
        }
    }
}

/** Выпуклая (или вдавленная при нажатии и выборе) поверхность; вне тем «Рельеф» ничего не меняет. */
@Composable
fun Modifier.reliefSurface(shape: Shape, pressed: Boolean = false): Modifier {
    val mode = LocalMode.current
    if (mode != ThemeMode.Relief && mode != ThemeMode.ReliefNight) return this
    val background = MaterialTheme.colorScheme.background
    val dark = mode == ThemeMode.ReliefNight
    return if (pressed) {
        clip(shape).background(background).reliefInset(shape, dark, background)
    } else {
        reliefShadow(shape, background, dark, small = true).clip(shape).background(background)
    }
}

private val Pill = RoundedCornerShape(50)

@Composable
private fun buttonColors(): androidx.compose.material3.ButtonColors {
    val content = MaterialTheme.colorScheme.onSurface
    return ButtonDefaults.buttonColors(
        containerColor = Color.Transparent,
        contentColor = content,
        disabledContainerColor = Color.Transparent,
        disabledContentColor = content.copy(alpha = 0.38f),
    )
}

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    if (!isRelief()) {
        if (shape != null) {
            androidx.compose.material3.Button(onClick, modifier, enabled, shape = shape, contentPadding = contentPadding, content = content)
        } else {
            androidx.compose.material3.Button(onClick, modifier, enabled, contentPadding = contentPadding, content = content)
        }
        return
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val form = shape ?: Pill
    androidx.compose.material3.Button(
        onClick,
        modifier.reliefSurface(form, pressed),
        enabled,
        shape = form,
        colors = buttonColors(),
        elevation = null,
        contentPadding = contentPadding,
        interactionSource = source,
        content = content,
    )
}

@Composable
fun FilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    if (!isRelief()) {
        if (shape != null) {
            androidx.compose.material3.FilledTonalButton(onClick, modifier, enabled, shape = shape, contentPadding = contentPadding, content = content)
        } else {
            androidx.compose.material3.FilledTonalButton(onClick, modifier, enabled, contentPadding = contentPadding, content = content)
        }
        return
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val form = shape ?: Pill
    androidx.compose.material3.FilledTonalButton(
        onClick,
        modifier.reliefSurface(form, pressed),
        enabled,
        shape = form,
        colors = buttonColors(),
        elevation = null,
        contentPadding = contentPadding,
        interactionSource = source,
        content = content,
    )
}

@Composable
fun IconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    if (!isRelief()) {
        androidx.compose.material3.IconButton(onClick, modifier, enabled, content = content)
        return
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    androidx.compose.material3.IconButton(
        onClick,
        modifier.reliefSurface(CircleShape, pressed),
        enabled,
        interactionSource = source,
        content = content,
    )
}

@Composable
fun FilledTonalIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    if (!isRelief()) {
        androidx.compose.material3.FilledTonalIconButton(onClick, modifier, enabled, content = content)
        return
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    androidx.compose.material3.FilledTonalIconButton(
        onClick,
        modifier.reliefSurface(CircleShape, pressed),
        enabled,
        shape = CircleShape,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        interactionSource = source,
        content = content,
    )
}

@Composable
fun FilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = Pill,
) {
    if (!isRelief()) {
        androidx.compose.material3.FilterChip(selected, onClick, label, modifier, shape = shape)
        return
    }
    val content = MaterialTheme.colorScheme.onSurface
    androidx.compose.material3.FilterChip(
        selected,
        onClick,
        label,
        modifier.reliefSurface(shape, selected),
        shape = shape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.Transparent,
            selectedContainerColor = Color.Transparent,
            labelColor = content,
            selectedLabelColor = content,
        ),
        border = null as BorderStroke?,
    )
}

/** Переключатель: вдавленная дорожка и выпуклый бегунок; вне «Рельефа» — обычный Material. */
@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (!isRelief()) {
        androidx.compose.material3.Switch(checked, onCheckedChange, modifier, enabled = enabled)
        return
    }
    val mode = LocalMode.current
    val dark = mode == ThemeMode.ReliefNight
    val background = MaterialTheme.colorScheme.background
    val thumbColor = if (checked) MaterialTheme.colorScheme.primary else background
    val offset by animateDpAsState(if (checked) 22.dp else 0.dp, label = "thumb")
    val toggle = if (onCheckedChange != null) {
        Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
    } else {
        Modifier
    }
    Box(
        modifier
            .then(toggle)
            .size(52.dp, 30.dp)
            .reliefSurface(RoundedCornerShape(50), pressed = true),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = 4.dp + offset)
                .size(22.dp)
                .reliefShadow(CircleShape, thumbColor, dark, small = true)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}

/** Ползунок: вдавленная дорожка с заливкой и выпуклый бегунок. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun Slider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    if (!isRelief()) {
        androidx.compose.material3.Slider(value, onValueChange, modifier, valueRange = valueRange, steps = steps, onValueChangeFinished = onValueChangeFinished)
        return
    }
    val dark = LocalMode.current == ThemeMode.ReliefNight
    val background = MaterialTheme.colorScheme.background
    val accent = MaterialTheme.colorScheme.primary
    androidx.compose.material3.Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        thumb = {
            Box(
                Modifier
                    .size(28.dp)
                    .reliefShadow(CircleShape, background, dark, small = true)
                    .clip(CircleShape)
                    .background(background),
            )
        },
        track = { state ->
            val span = state.valueRange.endInclusive - state.valueRange.start
            val fraction = if (span > 0f) ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f) else 0f
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .reliefSurface(RoundedCornerShape(50), pressed = true),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .height(6.dp)
                        .padding(start = 3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accent),
                )
            }
        },
    )
}

/** Поле ввода: вдавленное в теме «Рельеф», иначе обычное контурное. */
@Composable
fun OutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
    singleLine: Boolean = false,
    shape: Shape = RoundedCornerShape(16.dp),
) {
    if (!isRelief()) {
        androidx.compose.material3.OutlinedTextField(
            value, onValueChange, modifier, enabled = enabled, label = label, supportingText = supportingText,
            visualTransformation = visualTransformation, keyboardOptions = keyboardOptions, singleLine = singleLine, shape = shape,
        )
        return
    }
    val clear = Color.Transparent
    Box(Modifier.reliefSurface(shape, pressed = true)) {
        androidx.compose.material3.TextField(
            value, onValueChange, modifier, enabled = enabled, label = label, supportingText = supportingText,
            visualTransformation = visualTransformation, keyboardOptions = keyboardOptions, singleLine = singleLine, shape = shape,
            colors = androidx.compose.material3.TextFieldDefaults.colors(
                focusedContainerColor = clear, unfocusedContainerColor = clear, disabledContainerColor = clear,
                focusedIndicatorColor = clear, unfocusedIndicatorColor = clear, disabledIndicatorColor = clear,
            ),
        )
    }
}

/** Выпадающее меню: в теме «Рельеф» цвета фона и крупная тень. */
@Composable
fun DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    if (!isRelief()) {
        androidx.compose.material3.DropdownMenu(expanded, onDismissRequest, modifier, shape = shape, content = content)
        return
    }
    androidx.compose.material3.DropdownMenu(
        expanded, onDismissRequest, modifier,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.background,
        shadowElevation = 14.dp,
        tonalElevation = 0.dp,
        content = content,
    )
}

/** Пункт меню: в «Рельефе» — выпуклая плашка. */
@Composable
fun DropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    if (!isRelief()) {
        androidx.compose.material3.DropdownMenuItem(text, onClick, modifier, leadingIcon = leadingIcon, trailingIcon = trailingIcon)
        return
    }
    androidx.compose.material3.DropdownMenuItem(
        text, onClick,
        modifier.padding(horizontal = 10.dp, vertical = 6.dp).reliefSurface(RoundedCornerShape(18.dp)),
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
    )
}

/** Диалог: в теме «Рельеф» цвета фона и крупное скругление. */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = RoundedCornerShape(28.dp),
) {
    if (!isRelief()) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest, confirmButton, modifier, dismissButton = dismissButton, title = title, text = text, shape = shape,
        )
        return
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest, confirmButton, modifier, dismissButton = dismissButton, title = title, text = text,
        shape = RoundedCornerShape(32.dp),
        containerColor = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp,
    )
}

/** Текстовая кнопка: в «Рельефе» мягко выпуклая таблетка. */
@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    if (!isRelief()) {
        androidx.compose.material3.TextButton(onClick, modifier, enabled = enabled, content = content)
        return
    }
    androidx.compose.material3.TextButton(
        onClick,
        modifier.padding(4.dp).reliefSurface(Pill),
        enabled = enabled,
        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        content = content,
    )
}
