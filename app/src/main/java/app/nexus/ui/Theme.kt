// Adapted for Nexus from peppicry/Spectra (Apache-2.0). Expressive only.
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package app.nexus.ui

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.animation.core.snap
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import app.nexus.core.*

fun rgb(hex: Int) = Color(hex or 0xff000000.toInt())
fun ink(bg: Color) = if (bg.luminance() > .179f) Color.Black else Color.White
fun legible(color: Color, surface: Color, target: Float = 4.6f): Color {
    var c = color
    val y = surface.luminance()
    val foreground = if (y > .179f) Color.Black else Color.White
    repeat(24) {
        val x = c.luminance()
        if ((maxOf(x, y) + .05f) / (minOf(x, y) + .05f) >= target) return c
        c = lerp(c, foreground, .1f)
    }
    return foreground
}

data class UiOptions(val motion: Boolean = true, val haptics: Boolean = true)
val LocalOptions = compositionLocalOf { UiOptions() }
private val baseDark by lazy { darkColorScheme() }
private val baseLight by lazy { lightColorScheme() }
private object Instant : MotionScheme {
    override fun <T> defaultSpatialSpec() = snap<T>()
    override fun <T> fastSpatialSpec() = snap<T>()
    override fun <T> slowSpatialSpec() = snap<T>()
    override fun <T> defaultEffectsSpec() = snap<T>()
    override fun <T> fastEffectsSpec() = snap<T>()
    override fun <T> slowEffectsSpec() = snap<T>()
}

@SuppressLint("NewApi", "DiscouragedApi")
fun supportsDynamic(context: Context) =
    context.resources.getIdentifier("system_accent1_500", "color", "android") != 0

@SuppressLint("NewApi")
fun scheme(context: Context, p: Options, dark: Boolean): ColorScheme {
    val amoled = p.theme == Theme.AMOLED
    val dynamic = if (p.dynamic && supportsDynamic(context)) runCatching {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }.getOrNull() else null
    if (dynamic != null && !amoled) return dynamic
    val base = if (dark) baseDark else baseLight
    val bg = if (amoled) Color.Black else rgb(if (dark) 0x090E19 else 0xF1F5FC)
    val fg = rgb(if (dark) 0xF3F6FF else 0x121E33)
    val surface = rgb(if (amoled) 0x100F13 else if (dark) 0x101827 else 0xFFFFFF)
    val high = rgb(if (amoled) 0x27272A else if (dark) 0x27354B else 0xDAE5F7)
    val primary = legible(dynamic?.primary ?: if (dark && p.accent == BLUE) rgb(0x91BCFF) else rgb(p.accent), high)
    val secondary = legible(dynamic?.secondary ?: if (p.accent == BLUE) rgb(0x32D6EC)
        else lerp(primary, fg, .32f), high)
    val pc = lerp(bg, primary, if (dark) .22f else .15f)
    val sc = lerp(high, primary, if (dark) .18f else .12f)
    val secondaryText = rgb(if (amoled) 0xB9B9C1 else if (dark) 0xAFBED6 else 0x4C607B)
    return base.copy(primary = primary, onPrimary = ink(primary), primaryContainer = pc,
        onPrimaryContainer = legible(primary, pc), secondary = secondary, onSecondary = ink(secondary),
        secondaryContainer = sc, onSecondaryContainer = legible(primary, sc),
        tertiary = secondary, onTertiary = ink(secondary), tertiaryContainer = pc, onTertiaryContainer = ink(pc),
        background = bg, onBackground = fg, surface = surface, onSurface = fg, surfaceTint = primary,
        surfaceVariant = high, onSurfaceVariant = secondaryText, surfaceDim = bg, surfaceBright = high,
        surfaceContainerLowest = bg, surfaceContainerLow = surface,
        surfaceContainer = rgb(if (amoled) 0x141416 else if(dark) 0x141E2E else 0xFFFFFF),
        surfaceContainerHigh = rgb(if (amoled) 0x1D1D21 else if(dark) 0x1D2A40 else 0xE5EDFA),
        surfaceContainerHighest = high, outline = lerp(bg, fg, .49f), outlineVariant = lerp(bg, fg, .18f),
        inverseSurface = fg, inverseOnSurface = bg, inversePrimary = legible(primary, fg))
}

@Composable
fun NexusTheme(p: Options, content: @Composable () -> Unit) {
    val dark = when (p.theme) {
        Theme.SYSTEM -> isSystemInDarkTheme()
        Theme.LIGHT -> false
        else -> true
    }
    val ctx = LocalContext.current
    val colors = remember(ctx, p.theme, p.accent, p.dynamic, dark) { scheme(ctx, p, dark) }
    val motion = remember(p.motion) { if (p.motion) MotionScheme.expressive() else Instant }
    val options = remember(p.motion,p.haptics) {
        UiOptions(p.motion,p.haptics)
    }
    CompositionLocalProvider(LocalOptions provides options,LocalBoard provides p.board) {
        MaterialExpressiveTheme(colorScheme = colors, motionScheme = motion) {
            NexusStyle(content)
        }
    }
}
