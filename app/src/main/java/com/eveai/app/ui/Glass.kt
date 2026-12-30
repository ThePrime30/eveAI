package com.eveai.app.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

val blurSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** BAR = bars that float over the chat (follow the Glass style setting). PANEL = drawers/sheets with lots of text. */
enum class GlassKind { BAR, PANEL }

/**
 * NymBrows glass surface. Bars follow the user's Glass style:
 *  - Clear (0): no blur, a tiny tint and a thin highlight rim, so the chat shows through.
 *  - Light frost (1): light backdrop blur, low tint.
 *  - Frosted (2): heavy frosted glass.
 * Real blur uses RenderEffect via Haze on Android 12+; older versions get a translucent tint instead.
 * Purely a draw effect: it never changes the size or position of anything.
 */
@Composable
fun Modifier.glass(state: HazeState, shape: Shape, strength: Float = 1f, kind: GlassKind = GlassKind.BAR): Modifier {
    val g = LocalGlass.current
    val cs = MaterialTheme.colorScheme
    val i = (g.intensity * strength).coerceIn(0f, 1f)
    val base = cs.surfaceContainer
    // Panels (the drawer) never go below a light frost so their text stays readable.
    val style = if (kind == GlassKind.PANEL && g.style == 0) 1 else g.style
    val rimTop = if (g.dark) Color.White.copy(alpha = 0.16f + 0.10f * i) else Color.White.copy(alpha = 0.70f + 0.2f * i)
    val rimLow = if (g.dark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.08f)

    if (style == 0) {
        val tint = base.copy(alpha = (if (g.dark) 0.10f else 0.08f) + 0.22f * i)
        val sheen = Color.White.copy(alpha = if (g.dark) 0.05f + 0.05f * i else 0.12f + 0.10f * i)
        return this
            .clip(shape)
            .background(tint, shape)
            .background(Brush.verticalGradient(listOf(sheen, Color.Transparent, Color.Transparent)), shape)
            .border(0.8.dp, Brush.verticalGradient(listOf(rimTop, rimLow)), shape)
    }

    val light = style == 1
    val panel = kind == GlassKind.PANEL
    val tintAlpha = when {
        light && panel -> if (blurSupported) 0.42f + 0.28f * i else 0.82f + 0.1f * i
        light -> if (blurSupported) 0.10f + 0.22f * i else 0.45f + 0.30f * i
        else -> if (blurSupported) 0.30f + 0.35f * (1f - i) else 0.80f + 0.12f * (1f - i)
    }
    val blur = when {
        light && panel -> 10f + 16f * i
        light -> 3f + 9f * i
        else -> 8f + 32f * i
    }
    val fallback = base.copy(alpha = if (light && !panel) 0.6f + 0.25f * i else 0.90f)
    val hz = HazeStyle(
        backgroundColor = cs.surface,
        tint = HazeTint(base.copy(alpha = tintAlpha)),
        blurRadius = blur.dp,
        noiseFactor = if (light) 0f else 0.08f * i,
        fallbackTint = HazeTint(fallback),
    )
    val sheen = if (g.dark) Color.White.copy(alpha = 0.06f * (0.5f + i)) else Color.White.copy(alpha = (if (light) 0.15f else 0.25f) * (0.5f + i))
    return this
        .clip(shape)
        .then(if (!blurSupported) Modifier.background(fallback, shape) else Modifier.hazeChild(state, hz))
        .background(Brush.verticalGradient(listOf(sheen, Color.Transparent)), shape)
        .border(0.8.dp, Brush.verticalGradient(listOf(rimTop, rimLow)), shape)
}

/** A floating glass piece with the NymBrows soft shadow and light rim. */
@Composable
fun Modifier.glassPiece(state: HazeState, shape: Shape, kind: GlassKind = GlassKind.BAR): Modifier {
    val dark = LocalGlass.current.dark
    val rim = if (dark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.85f)
    return this
        .shadow(8.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.22f))
        .glass(state, shape, 1.3f, kind)
        .border(1.dp, Brush.verticalGradient(listOf(rim, rim.copy(alpha = rim.alpha * 0.25f))), shape)
}

@Composable
fun glassShape(scale: Float = 1f): RoundedCornerShape = RoundedCornerShape((LocalGlass.current.radius * scale).dp)
