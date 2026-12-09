package com.eoinknd16.nexus.ui.markets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** One line on a comparison chart: (day "yyyy-MM-dd", value) oldest first. */
data class ChartLine(val label: String, val color: Color, val points: List<Pair<String, Double>>, val dashed: Boolean = false)

private val CMP_RANGES = listOf("1W" to 7L, "1M" to 30L, "3M" to 91L, "1Y" to 365L, "ALL" to 100_000L)

/**
 * Portfolio-style chart: your value against benchmarks, with buy/sell dots, range buttons, custom dates,
 * % or value view and hold-to-read. Benchmarks are scaled to start where the first line starts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareChart(
    lines: List<ChartLine>,
    markers: List<Pair<String, Boolean>>,
    currency: String?,
    pctView: Boolean,
    showMarkers: Boolean = true,
    height: Int = 150,
) {
    var range by remember { mutableStateOf("ALL") }
    var custom by remember { mutableStateOf<Pair<LocalDate, LocalDate>?>(null) }
    var pick by remember { mutableStateOf(false) }
    var scrub by remember { mutableStateOf<Int?>(null) }
    val main = lines.firstOrNull()?.points.orEmpty()
    if (main.size < 2) {
        Box(Modifier.fillMaxWidth().height(70.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Text("The chart fills in day by day.", color = Mk.Muted, fontSize = 13.sp)
        }
        return
    }
    val last = LocalDate.parse(main.last().first)
    val (from, to) = custom ?: (last.minusDays(CMP_RANGES.first { it.first == range }.second) to last)
    val days = main.map { it.first }.filter { it >= from.toString() && it <= to.toString() }
    val shown = lines.map { l ->
        val by = l.points.toMap()
        // carry the last known value forward so lines with gaps (weekends, holidays) still join up
        var lastV: Double? = null
        val pts = days.map { d -> (by[d] ?: lastV).also { if (it != null) lastV = it } }
        l to pts
    }
    val firstMain = shown.first().second.firstOrNull { it != null }
    Column {
        val sel = scrub ?: (days.size - 1)
        if (days.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(LocalDate.parse(days[sel.coerceIn(0, days.lastIndex)]).format(DateTimeFormatter.ofPattern("d MMM yyyy")), color = Mk.Muted, fontSize = 12.sp)
            shown.forEach { (l, pts) ->
                val v = pts.getOrNull(sel)
                val f = pts.firstOrNull { it != null }
                if (v != null && f != null) Text("${l.label} " + if (pctView || l != shown.first().first) pct((v / f - 1) * 100) else cash(v, currency),
                    color = l.color, fontSize = 12.sp)
            }
        }
        Canvas(
            Modifier.fillMaxWidth().height(height.dp).padding(top = 6.dp)
                .semantics { contentDescription = lines.joinToString { it.label } + " over time" }
                .pointerInput(days.size) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { o -> scrub = ((o.x / size.width) * (days.size - 1)).toInt().coerceIn(0, days.lastIndex) },
                        onDrag = { c, _ -> scrub = ((c.position.x / size.width) * (days.size - 1)).toInt().coerceIn(0, days.lastIndex) },
                        onDragEnd = { scrub = null }, onDragCancel = { scrub = null },
                    )
                },
        ) {
            if (days.size < 2 || firstMain == null) return@Canvas
            // Every line as % from its own first value; value view rescales to the main line's start value.
            val series = shown.map { (l, pts) ->
                val f = pts.firstOrNull { it != null }
                l to pts.map { v -> if (v == null || f == null || f == 0.0) null else (v / f - 1) * 100 }
            }
            val all = series.flatMap { it.second.filterNotNull() }
            var lo = all.minOrNull() ?: 0.0; var hi = all.maxOrNull() ?: 1.0
            if (hi - lo < 0.5) { hi += 0.25; lo -= 0.25 }
            val w = size.width; val h = size.height
            fun x(i: Int) = i * w / (days.size - 1)
            fun y(p: Double) = (h - (p - lo) / (hi - lo) * h).toFloat()
            if (lo < 0 && hi > 0) drawLine(Mk.Muted.copy(alpha = 0.35f), Offset(0f, y(0.0)), Offset(w, y(0.0)), 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
            series.forEach { (l, pts) ->
                val p = Path(); var started = false
                pts.forEachIndexed { i, v -> if (v != null) { if (!started) { p.moveTo(x(i), y(v)); started = true } else p.lineTo(x(i), y(v)) } }
                drawPath(p, l.color, style = Stroke(if (l.dashed) 1.6.dp.toPx() else 2.4.dp.toPx(),
                    pathEffect = if (l.dashed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null))
            }
            if (showMarkers) {
                val idx = days.withIndex().associate { (i, d) -> d to i }
                val mainPts = series.first().second
                markers.forEach { (d, buy) ->
                    val i = idx[d] ?: return@forEach
                    val v = mainPts.getOrNull(i) ?: return@forEach
                    drawCircle(if (buy) Mk.Lime else Mk.Danger, 5.dp.toPx(), Offset(x(i), y(v)))
                }
            }
            scrub?.let { i -> drawLine(Mk.Text.copy(alpha = 0.5f), Offset(x(i), 0f), Offset(x(i), h), 1.5f) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CMP_RANGES.forEach { (r, _) -> Chip(r, custom == null && range == r) { custom = null; range = r } }
            Chip(custom?.let { "${it.first.format(DateTimeFormatter.ofPattern("d MMM"))} → ${it.second.format(DateTimeFormatter.ofPattern("d MMM"))}" } ?: "Custom…",
                custom != null) { pick = true }
        }
    }
    if (pick) {
        val st = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { pick = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedStartDateMillis?.let { a ->
                        val f = Instant.ofEpochMilli(a).atZone(ZoneOffset.UTC).toLocalDate()
                        val t = st.selectedEndDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() } ?: LocalDate.now()
                        custom = f to t
                    }
                    pick = false
                }) { Text("Show") }
            },
            dismissButton = { TextButton(onClick = { pick = false }) { Text("Cancel") } },
        ) { DateRangePicker(st, Modifier.height(480.dp)) }
    }
}

/** Closing prices by day from phone candles. */
fun closesByDay(c: List<com.eoinknd16.nexus.markets.Candle>): List<Pair<String, Double>> =
    c.map { Instant.ofEpochSecond(it.t).atZone(ZoneOffset.UTC).toLocalDate().toString() to it.close.toDouble() }
