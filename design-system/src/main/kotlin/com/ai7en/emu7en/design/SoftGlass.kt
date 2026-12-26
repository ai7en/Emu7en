package com.ai7en.emu7en.design

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import android.view.View
import android.view.Window
import android.view.WindowInsetsController
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeSourceRetention
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

private val LocalHaze = staticCompositionLocalOf<HazeState?> { null }

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Suppress("DEPRECATION")
private fun setLightBars(window: Window, light: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (light) mask else 0, mask)
    } else {
        val mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val flags = window.decorView.systemUiVisibility
        window.decorView.systemUiVisibility = if (light) flags or mask else flags and mask.inv()
    }
}

enum class ThemeMode { System, Light, Dark, Amoled, Relief, ReliefNight }

internal val LocalMode = staticCompositionLocalOf { ThemeMode.System }

private val ReliefLight = lightColorScheme(
    primary = Color(0xFF1B1B1F), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE0E8), onPrimaryContainer = Color(0xFF1B1B1F),
    secondary = Color(0xFF4A4E5A), secondaryContainer = Color(0xFFDDE0E8), onSecondaryContainer = Color(0xFF1B1B1F),
    tertiary = Color(0xFF3B6FD8),
    background = Color(0xFFE9EAEE), onBackground = Color(0xFF1B1B1F),
    surface = Color(0xFFE9EAEE), onSurface = Color(0xFF1B1B1F),
    surfaceVariant = Color(0xFFDDE0E8), onSurfaceVariant = Color(0xFF4A4E5A),
    surfaceDim = Color(0xFFE9EAEE), surfaceBright = Color(0xFFE9EAEE),
    surfaceContainerLowest = Color(0xFFE9EAEE), surfaceContainerLow = Color(0xFFE9EAEE), surfaceContainer = Color(0xFFE9EAEE),
    surfaceContainerHigh = Color(0xFFE9EAEE), surfaceContainerHighest = Color(0xFFE9EAEE),
    outline = Color(0xFF7A7F8C),
)

private val ReliefDark = darkColorScheme(
    primary = Color(0xFFE6E8EE), onPrimary = Color(0xFF1B1D22),
    primaryContainer = Color(0xFF2E323A), onPrimaryContainer = Color(0xFFE6E8EE),
    secondary = Color(0xFFB4B8C4), secondaryContainer = Color(0xFF2E323A), onSecondaryContainer = Color(0xFFE6E8EE),
    tertiary = Color(0xFF8FB0FF),
    background = Color(0xFF23262C), onBackground = Color(0xFFE6E8EE),
    surface = Color(0xFF23262C), onSurface = Color(0xFFE6E8EE),
    surfaceVariant = Color(0xFF2E323A), onSurfaceVariant = Color(0xFFB4B8C4),
    surfaceDim = Color(0xFF23262C), surfaceBright = Color(0xFF23262C),
    surfaceContainerLowest = Color(0xFF23262C), surfaceContainerLow = Color(0xFF23262C), surfaceContainer = Color(0xFF23262C),
    surfaceContainerHigh = Color(0xFF23262C), surfaceContainerHighest = Color(0xFF23262C),
    outline = Color(0xFF8A8F9C),
)

/** Выпуклая поверхность: светлая тень сверху слева и тёмная снизу справа. */
internal fun Modifier.reliefShadow(shape: Shape, fill: Color, dark: Boolean, small: Boolean = false): Modifier = drawBehind {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return@drawBehind
    val path = androidx.compose.ui.graphics.Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
    val radius = (if (small) 6.dp else 12.dp).toPx()
    val shift = (if (small) 3.dp else 6.dp).toPx()
    val light = if (dark) 0xFF30343C.toInt() else 0xFFFFFFFF.toInt()
    val shade = if (dark) 0xFF15171B.toInt() else 0xFFB4B9C6.toInt()
    drawIntoCanvas { canvas ->
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = fill.toArgb() }
        paint.setShadowLayer(radius, shift, shift, shade)
        canvas.nativeCanvas.drawPath(path.asAndroidPath(), paint)
        paint.setShadowLayer(radius, -shift, -shift, light)
        canvas.nativeCanvas.drawPath(path.asAndroidPath(), paint)
    }
}

@Composable
fun Emu7enTheme(
    mode: ThemeMode = ThemeMode.System,
    wallpaperColors: Boolean = true,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light, ThemeMode.Relief -> false
        ThemeMode.Dark, ThemeMode.Amoled, ThemeMode.ReliefNight -> true
    }
    val context = LocalContext.current
    val base = when {
        mode == ThemeMode.Relief -> ReliefLight
        mode == ThemeMode.ReliefNight -> ReliefDark
        wallpaperColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = Color(0xFFB8C3FF), background = Color(0xFF12142A))
        else -> lightColorScheme(primary = Color(0xFF3B4BB0), background = Color(0xFFE9ECFF))
    }
    val colors = if (mode == ThemeMode.Amoled) base.copy(background = Color.Black, surface = Color.Black) else base
    // Значки системных панелей должны быть видны и при теме, отличной от системной.
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        setLightBars(window, !dark)
    }
    CompositionLocalProvider(LocalMode provides mode) {
        MaterialTheme(colorScheme = colors, shapes = AppShapes, content = content)
    }
}

/** Фон с цветными пятнами; служит источником размытия для стеклянных панелей. */
@Composable
fun GlassBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val haze = rememberHazeState()
    val scheme = MaterialTheme.colorScheme
    val blobs = listOf(scheme.primary, scheme.tertiary, scheme.secondary)
    val relief = LocalMode.current.let { it == ThemeMode.Relief || it == ThemeMode.ReliefNight }
    Box(modifier.fillMaxSize().background(scheme.background)) {
        Box(
            Modifier
                .fillMaxSize()
                .hazeSource(haze)
                .background(scheme.background)
                .drawBehind {
                    if (relief) return@drawBehind
                    val centers = listOf(
                        Offset(size.width * 0.1f, size.height * 0.08f),
                        Offset(size.width * 0.95f, size.height * 0.4f),
                        Offset(size.width * 0.2f, size.height * 0.9f),
                    )
                    // На AMOLED пятна почти гаснут: фон остаётся чёрным.
                    val strength = if (scheme.background == Color.Black) 0.16f else 0.45f
                    centers.zip(blobs).forEach { (center, color) ->
                        val radius = size.maxDimension * 0.42f
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(color.copy(alpha = strength), Color.Transparent),
                                center = center,
                                radius = radius,
                            ),
                            radius = radius,
                            center = center,
                        )
                    }
                },
        )
        CompositionLocalProvider(LocalHaze provides haze) {
            CompositionLocalProvider(LocalContentColor provides scheme.onBackground) { content() }
        }
    }
}

/** Стеклянная поверхность: размытие на Android 12+, ниже — плотная полупрозрачная заливка. */
@Composable
fun Modifier.glass(shape: Shape = RoundedCornerShape(24.dp)): Modifier {
    val haze = LocalHaze.current
    val background = MaterialTheme.colorScheme.background
    val mode = LocalMode.current
    if (mode == ThemeMode.Relief || mode == ThemeMode.ReliefNight) {
        return reliefShadow(shape, background, mode == ThemeMode.ReliefNight).clip(shape).background(background)
    }
    val light = background.luminance() > 0.5f
    val tint = Color.White.copy(alpha = if (light) 0.62f else 0.12f)
    val edge = Brush.linearGradient(
        listOf(Color.White.copy(alpha = if (light) 0.95f else 0.40f), Color.White.copy(alpha = 0.08f)),
    )
    var result = shadow(if (light) 4.dp else 0.dp, shape, clip = false, spotColor = Color(0x402A3A7A))
        .clip(shape)
    result = if (haze != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        result.hazeBlur(
            input = HazeInput.Sources(state = haze, retention = HazeSourceRetention.ClearWhenUnavailable),
            style = HazeBlurStyle {
                backgroundColor(background)
                colorEffects(listOf(HazeColorEffect.tint(tint)))
                blurRadius(24.dp)
                noiseFactor(0.04f)
            },
        )
    } else {
        result.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
    }
    return result.border(1.dp, edge, shape)
}
