// Adapted for Nexus from peppicry/Spectra (Apache-2.0). Expressive only.
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package app.nexus.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath



// Keep Material's normal weight for supporting text. The system can still
// increase font weight and scale, independently of the card titles.
internal val controlTitle @Composable get() =
    MaterialTheme.typography.titleMedium

internal val detailStyle @Composable get() = MaterialTheme.typography.bodySmall.let {
    it.copy(fontWeight=FontWeight.Normal,letterSpacing=MaterialTheme.typography.bodyMedium.letterSpacing)
}

// Only change theme values. Keep a single composition tree so that drafts, routes
// and focus survive a preview, a cancellation or a change of window size.
@Composable
internal fun NexusStyle(content: @Composable () -> Unit) {
    val type = MaterialTheme.typography
    val shapes = MaterialTheme.shapes
    val base = cs
    val styledType = remember(type) {
        type.copy(
            headlineMedium = type.headlineMedium.copy(fontWeight = FontWeight.Bold),
            headlineSmall = type.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            titleLarge = type.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            titleMedium = type.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            labelLarge = type.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            displaySmall = type.displaySmall.copy(fontWeight = FontWeight.SemiBold))
    }
    val styledShapes = remember(shapes) {
        shapes.copy(
            small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp))
    }
    val colors = remember(base) { expressiveScheme(base) }
    MaterialTheme(colorScheme = colors, shapes = styledShapes, typography = styledType,
        motionScheme = MaterialTheme.motionScheme, content = content)
}

// Tint surfaces very lightly. Leave the background (including pure black) alone.
internal fun expressiveScheme(base: ColorScheme): ColorScheme {
    val low = lerp(base.surfaceContainer,base.primary,.014f)
    val high = lerp(base.surfaceContainerHigh,base.primary,.024f)
    val primary = legible(base.primary,high)
    return base.copy(surfaceContainer=low,surfaceContainerHigh=high,
        surface=lerp(base.surface,primary,.02f),primary=primary,onPrimary=ink(primary),
        onSurfaceVariant=legible(base.onSurfaceVariant,high),outline=legible(base.outline,high,3f))
}

// The angular offsets follow the prism around the color wheel. These tones
// only decorate the interface, never the saved color or the reference image.
internal enum class Facet(val offset: Float) {
    PALETTE(0f), GENERAL(-28f), ACCESS(60f), DIAGNOSTICS(48f), LAB(236f),
    AUTOMATION(131f), UPDATES(-48f), DATA(-58f), ABOUT(30f);

    // The mapping between the two outlines is immutable. Reuse it across
    // destinations and list items, keeping the drawing path local to each icon.
    val morph by lazy { Morph(MaterialShapes.Circle, polygon) }
}

internal data class Tones(val surface: Color, val text: Color, val detail: Color, val accent: Color)

internal fun facetColors(seed: Color, dark: Boolean, facet: Facet): Tones {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seed.toArgb(), hsl)
    val hue = ((if (hsl[1] < .05f) 78f else hsl[0]) + facet.offset + 360f) % 360f
    val chroma = .31f + .18f * hsl[1]
    val surface = Color.hsl(hue, chroma, if (dark) .195f else .912f)
    val text = Color.hsl(hue, .65f, if (dark) .94f else .115f)
    val accent = legible(Color.hsl(hue, .86f, if (dark) .775f else .305f), surface)
    return Tones(surface, legible(text, surface), legible(lerp(text, surface, .23f), surface), accent)
}

@Composable
internal fun tones(facet: Facet): Tones {
    val seed = cs.primary
    val dark = cs.background.luminance() < .18f
    return remember(seed,dark,facet) { facetColors(seed,dark,facet) }
}

internal val Facet.polygon get() = when (this) {
    Facet.PALETTE -> MaterialShapes.Flower
    Facet.GENERAL -> MaterialShapes.Cookie9Sided
    Facet.ACCESS -> MaterialShapes.Gem
    Facet.DIAGNOSTICS -> MaterialShapes.SoftBurst
    Facet.LAB -> MaterialShapes.Clover4Leaf
    Facet.AUTOMATION -> MaterialShapes.Cookie6Sided
    Facet.UPDATES -> MaterialShapes.Sunny
    Facet.DATA -> MaterialShapes.PuffyDiamond
    Facet.ABOUT -> MaterialShapes.Triangle
}

@Composable
internal fun Modifier.pressMotion(source: MutableInteractionSource): Modifier {
    if (!LocalOptions.current.motion) return this
    val down by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (down) .975f else 1f,
        MaterialTheme.motionScheme.fastSpatialSpec(),label="press")
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

// MaterialShapes coordinates are normalized. Interpolate only the background,
// keeping the icon and the touch target still. No clock runs at rest.
@Composable
internal fun Modifier.facetBackground(facet: Facet, color: Color, formed: Boolean = true): Modifier {
    val polygon = remember(facet) { facet.polygon }
    if (!LocalOptions.current.motion) return background(color,if (formed) polygon.toShape() else CircleShape)
    val morph = facet.morph
    val progress = animateFloatAsState(if (formed) 1f else 0f,
        MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "facet")
    val matrix = remember { android.graphics.Matrix() }
    val path = remember { android.graphics.Path() }
    val outline = remember { path.asComposePath() }
    return drawWithCache {
        matrix.setScale(size.width, size.height)
        morph.toPath(progress.value.coerceIn(0f,1f), path)
        path.transform(matrix)
        onDrawBehind { drawPath(outline,color) }
    }
}

@Composable
internal fun FacetIcon(icon: Int, facet: Facet, expanded: Boolean = true) {
    val t = tones(facet)
    Box(Modifier.size(42.dp).facetBackground(facet,t.surface,expanded),
        contentAlignment=Alignment.Center) { Glyph(icon,tint=t.accent,modifier=Modifier.size(22.dp)) }
}
