package com.eoinknd16.nexus.ui.markets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Panel with two cut corners (top-left, bottom-right): the Markets "deck" look. */
fun cutShape(cut: Dp = 12.dp): Shape = CutShape(cut)

class CutShape(private val cut: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val k = with(density) { cut.toPx() }.coerceAtMost(size.minDimension / 3)
        return Outline.Generic(Path().apply {
            moveTo(k, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height - k)
            lineTo(size.width - k, size.height); lineTo(0f, size.height); lineTo(0f, k); close()
        })
    }
}

@Composable
fun DeckPanel(
    modifier: Modifier = Modifier,
    accent: Color = Mk.Cyan,
    strong: Boolean = false,
    padding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = remember { cutShape() }
    Column(
        modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(Mk.PanelSolid, Mk.Deep)))
            .border(1.dp, accent.copy(alpha = if (strong) 0.45f else 0.2f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** "// LABEL" in the label font. */
@Composable
fun Hud(text: String, modifier: Modifier = Modifier, color: Color = Mk.Muted, size: TextUnit = 11.sp) {
    Text("// ${text.uppercase()}", modifier = modifier, color = color, fontSize = size, letterSpacing = 1.8.sp,
        fontFamily = MaterialTheme.typography.labelSmall.fontFamily)
}

@Composable
fun Heading(text: String, size: TextUnit = 20.sp, color: Color = Mk.Text, weight: FontWeight = FontWeight.Bold, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, color = color, fontSize = size, fontWeight = weight, fontFamily = MaterialTheme.typography.headlineSmall.fontFamily)
}

@Composable
fun ScoreRing(score: Int, size: Dp = 52.dp, stroke: Dp = 5.dp) {
    val col = scoreColor(score)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val s = Size(this.size.width - w, this.size.height - w)
            val o = Offset(w / 2, w / 2)
            drawArc(col.copy(alpha = 0.15f), 0f, 360f, false, o, s, style = Stroke(w))
            drawArc(col, -90f, 360f * score.coerceIn(0, 100) / 100f, false, o, s, style = Stroke(w, cap = StrokeCap.Round))
        }
        Heading("$score", size = (size.value * 0.32f).sp, color = col)
    }
}

/** Small rounded tag, e.g. "STOP $77.40". */
@Composable
fun Tag(text: String, color: Color) {
    Text(text.uppercase(), color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp,
        fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
        modifier = Modifier.background(color.copy(alpha = 0.12f), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
}

/** Row of range buttons (1W, 1M…). */
@Composable
fun RangeRow(options: List<String>, selected: String, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { o ->
            val on = o == selected
            Box(
                Modifier.weight(1f).heightIn(min = 34.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (on) Mk.Cyan.copy(alpha = 0.12f) else Color.Transparent)
                    .border(1.dp, if (on) Mk.Cyan else Mk.Line, RoundedCornerShape(8.dp))
                    .clickable { onPick(o) },
                contentAlignment = Alignment.Center,
            ) { Text(o, color = if (on) Mk.Cyan else Mk.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = MaterialTheme.typography.labelSmall.fontFamily) }
        }
    }
}

/** Area chart for a list of values (oldest first). */
@Composable
fun AreaChart(values: List<Float>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val lo = values.min(); val hi = values.max()
        val span = (hi - lo).takeIf { it > 0f } ?: 1f
        val pad = 6.dp.toPx()
        fun x(i: Int) = i * size.width / (values.size - 1)
        fun y(v: Float) = pad + (1 - (v - lo) / span) * (size.height - pad * 2)
        val line = Path().apply { values.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) } }
        val area = Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.32f), Color.Transparent)))
        drawPath(line, color, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(color, 4.dp.toPx(), Offset(size.width, y(values.last())))
    }
}

/** Two-way pill toggle. */
@Composable
fun Segmented(options: List<Pair<String, String>>, selected: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    Row(modifier.clip(RoundedCornerShape(50)).background(Mk.Void.copy(alpha = 0.6f)).border(1.dp, Mk.Line, RoundedCornerShape(50)).padding(3.dp)) {
        options.forEach { (key, label) ->
            val on = key == selected
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (on) Mk.Cyan.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { onPick(key) }.heightIn(min = 34.dp).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (on) Mk.Cyan else Mk.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** Money with a currency symbol when we know it. */
/** Money, always exact to the cent (never shortened to "10k"). [decimals] is kept for old callers and ignored. */
@Suppress("UNUSED_PARAMETER")
fun cash(v: Double?, cur: String?, decimals: Int = 2): String {
    if (v == null) return "–"
    val sym = when (cur?.uppercase()) { "EUR" -> "€"; "USD" -> "$"; "GBP" -> "£"; null -> ""; else -> "" }
    val body = "%,.2f".format(kotlin.math.abs(v))
    val sign = if (v < 0) "−" else ""
    return if (sym.isNotEmpty()) "$sign$sym$body" else "$sign$body ${cur.orEmpty()}".trim()
}

fun signedCash(v: Double?, cur: String?, decimals: Int = 2): String =
    if (v == null) "–" else (if (v >= 0) "+" else "") + cash(v, cur, decimals)
