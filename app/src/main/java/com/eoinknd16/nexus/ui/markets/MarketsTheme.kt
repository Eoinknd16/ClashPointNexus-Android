package com.eoinknd16.nexus.ui.markets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eoinknd16.nexus.look.BundledFonts
import kotlin.random.Random

/**
 * Markets has its own fixed look (the "refined sci-fi" mockups), independent of the Nexus theme, so it
 * reads like a standalone investing app. The home-screen block keeps following the Nexus theme.
 */
object Mk {
    val Void = Color(0xFF05070D)
    val Deep = Color(0xFF0A1222)
    val Panel = Color(0xFF0D1526)
    val PanelSolid = Color(0xFF0D1526)
    val PanelHi = Color(0xFF0F1C33)
    val Cyan = Color(0xFF3CF2FF)
    val Magenta = Color(0xFFFF3CAC)
    val Amber = Color(0xFFFFB23C)
    val Lime = Color(0xFF7CFF6B)
    val Danger = Color(0xFFFF4D6D)
    val Text = Color(0xFFE6F7FF)
    val Muted = Color(0xFF8FA6BD)
    val Line = Color(0x2E3CF2FF)

    val Heading: FontFamily get() = BundledFonts.spaceGrotesk
    val Body: FontFamily get() = BundledFonts.inter
    val Mono: FontFamily get() = BundledFonts.jetbrains
}

@Composable
fun MarketsTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = Mk.Cyan, onPrimary = Mk.Void, secondary = Mk.Magenta, onSecondary = Mk.Void, tertiary = Mk.Amber,
        background = Mk.Void, onBackground = Mk.Text, surface = Mk.Panel, onSurface = Mk.Text,
        surfaceVariant = Mk.Deep, onSurfaceVariant = Mk.Muted, surfaceContainer = Mk.Panel, surfaceContainerHigh = Mk.PanelHi,
        surfaceContainerHighest = Mk.PanelHi, outline = Mk.Line, error = Mk.Danger,
    )
    val h = Mk.Heading; val b = Mk.Body; val m = Mk.Mono
    val type = Typography(
        displaySmall = TextStyle(fontFamily = h, fontWeight = FontWeight.Bold, fontSize = 36.sp),
        headlineSmall = TextStyle(fontFamily = h, fontWeight = FontWeight.Bold, fontSize = 22.sp),
        titleLarge = TextStyle(fontFamily = h, fontWeight = FontWeight.Bold, fontSize = 20.sp),
        titleMedium = TextStyle(fontFamily = h, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
        bodyLarge = TextStyle(fontFamily = b, fontSize = 16.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontFamily = b, fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontFamily = b, fontSize = 12.sp, lineHeight = 16.sp),
        labelSmall = TextStyle(fontFamily = m, fontSize = 11.sp, letterSpacing = 1.8.sp),
        labelMedium = TextStyle(fontFamily = m, fontSize = 12.sp, letterSpacing = 1.2.sp),
        labelLarge = TextStyle(fontFamily = b, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    )
    MaterialTheme(colorScheme = colors, typography = type) {
        // Plain Text() picks up Inter by default.
        androidx.compose.material3.ProvideTextStyle(TextStyle(fontFamily = b, color = Mk.Text), content)
    }
}

/** Opaque deep-space background with a faint star field and a soft glow at the top. */
@Composable
fun MarketsBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val stars = remember {
        val r = Random(7)
        List(70) { Triple(r.nextFloat(), r.nextFloat(), 0.6f + r.nextFloat() * 1.2f) }
    }
    Box(modifier.fillMaxSize().background(Mk.Void).blockTouches()) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.radialGradient(listOf(Mk.Cyan.copy(alpha = 0.07f), Color.Transparent),
                center = Offset(size.width * 0.8f, 0f), radius = size.width * 0.9f))
            stars.forEachIndexed { i, (x, y, rad) ->
                drawCircle(if (i % 9 == 0) Mk.Cyan.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.22f), rad.dp.toPx() / 2f,
                    Offset(x * size.width, y * size.height))
            }
        }
        content()
    }
}

/** Stops taps falling through a full-screen overlay to whatever is underneath. */
fun Modifier.blockTouches(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Final)
        e.changes.forEach { it.consume() }
    }
}

// ---- Markets versions of the Nexus fx pieces, so the older screens pick up this look too ----

@Composable
fun HoloPanel(modifier: Modifier = Modifier, accent: Color = Mk.Cyan, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) =
    DeckPanel(modifier, accent = accent, padding = PaddingValues(padding), content = content)

@Composable
fun HudLabel(text: String, modifier: Modifier = Modifier, color: Color = Mk.Cyan) = Hud(text, modifier, color = color)

@Composable
fun NexusButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = Mk.Cyan,
    filled: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val a = if (enabled) accent else Mk.Muted
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier.heightIn(min = 44.dp).clip(shape).background(if (filled) a else a.copy(alpha = 0.1f))
            .border(1.dp, a.copy(alpha = if (filled) 0f else 0.5f), shape)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        icon?.let { Icon(it, null, tint = if (filled) Mk.Void else a, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text, color = if (filled) Mk.Void else a, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = Mk.Body)
    }
}
