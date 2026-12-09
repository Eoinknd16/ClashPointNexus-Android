package com.eoinknd16.nexus.ui.markets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eoinknd16.nexus.markets.Candle
import com.eoinknd16.nexus.ui.appContainer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.min

/** A trade or level to draw on the chart. */
data class ChartTrade(val day: String, val buy: Boolean, val price: Double?, val label: String)

private val RANGE_DAYS = listOf("1D" to 1L, "1W" to 7L, "1M" to 30L, "3M" to 91L, "6M" to 182L, "1Y" to 365L, "5Y" to 1830L)
private val OVERLAY_COLORS = listOf(Color(0xFFFFB23C), Color(0xFFFF3CAC), Color(0xFF7CFF6B), Color(0xFF9AF8FF))

private fun dayOf(t: Long): String = Instant.ofEpochSecond(t).atZone(ZoneOffset.UTC).toLocalDate().toString()

/**
 * Full-screen chart: candles / line / % change, volume, compare with the S&P 500 or other stocks, your trades,
 * stop and target lines, any date range, pinch to zoom, drag to pan, hold to read a day.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullChart(
    symbol: String,
    currency: String?,
    trades: List<ChartTrade>,
    stop: Double?,
    target: Double?,
    signalDays: List<Pair<String, Boolean>> = emptyList(),
    onClose: () -> Unit,
) {
    val m = appContainer().markets
    BackHandler { onClose() }
    var range by remember { mutableStateOf("6M") }
    var mode by remember { mutableStateOf("candles") }
    var showVolume by remember { mutableStateOf(true) }
    var showTrades by remember { mutableStateOf(true) }
    var showLevels by remember { mutableStateOf(true) }
    var showSignals by remember { mutableStateOf(false) }
    val overlays = remember { mutableStateListOf("SPY") }
    var addingOverlay by remember { mutableStateOf(false) }
    var pickRange by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf<Pair<LocalDate, LocalDate>?>(null) }

    val daily = remember(symbol) { mutableStateOf<List<Candle>?>(null) }
    val intraday = remember(symbol) { mutableStateOf<List<Candle>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(symbol) {
        runCatching { m.phoneCandles(symbol) }.onSuccess { daily.value = it }.onFailure {
            // Phone can't reach Yahoo: fall back to the server's closing prices.
            runCatching { m.ticker(symbol) }.onSuccess { t ->
                daily.value = t.series.mapNotNull { a ->
                    val d = (a.getOrNull(0) as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                    val v = (a.getOrNull(1) as? kotlinx.serialization.json.JsonPrimitive)?.content?.toFloatOrNull() ?: return@mapNotNull null
                    val ts = LocalDate.parse(d).atStartOfDay(ZoneOffset.UTC).toEpochSecond()
                    Candle(ts, v, v, v, v, 0f)
                }
                mode = "line"
            }.onFailure { e -> err = e.message }
        }
    }
    LaunchedEffect(range, symbol) {
        if (range == "1D" && intraday.value == null) intraday.value = runCatching { m.phoneCandles(symbol, "1d", "5m") }.getOrNull()
    }
    val overlayData = remember { mutableStateMapOf<String, List<Candle>>() }
    LaunchedEffect(overlays.toList()) {
        overlays.filter { it !in overlayData }.forEach { s -> runCatching { m.phoneCandles(s) }.onSuccess { overlayData[s] = it } }
    }

    val all = if (range == "1D") intraday.value.orEmpty() else daily.value.orEmpty()
    // The visible window: set by a range button or custom dates, then pinch/drag adjusts it.
    var winStart by remember(all.size, range, custom) { mutableFloatStateOf(0f) }
    var winEnd by remember(all.size, range, custom) { mutableFloatStateOf(0f) }
    LaunchedEffect(all.size, range, custom) {
        if (all.isEmpty()) return@LaunchedEffect
        val lastDay = LocalDate.parse(dayOf(all.last().t))
        val (from, to) = custom ?: ((if (range == "1D") lastDay else lastDay.minusDays(RANGE_DAYS.first { it.first == range }.second)) to lastDay)
        val i0 = all.indexOfFirst { dayOf(it.t) >= from.toString() }.coerceAtLeast(0)
        val i1 = all.indexOfLast { dayOf(it.t) <= to.toString() }.let { if (it < 0) all.lastIndex else it }
        winStart = i0.toFloat()
        winEnd = max(i1.toFloat(), i0 + 2f)
    }
    var scrub by remember { mutableStateOf<Int?>(null) }

    MarketsBackdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Icons.AutoMirrored.Filled.ArrowBack) { onClose() }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Hud("Full chart")
                    val lastC = all.lastOrNull()
                    val firstC = all.getOrNull(winStart.toInt())
                    val chg = if (lastC != null && firstC != null && firstC.close != 0f) (lastC.close / firstC.close - 1) * 100.0 else null
                    Row(verticalAlignment = Alignment.Bottom) {
                        Heading(symbol, size = 24.sp)
                        Spacer(Modifier.width(8.dp))
                        lastC?.let { Text(price(it.close.toDouble()) + " " + (currency ?: ""), color = Mk.Text, fontSize = 16.sp) }
                        Spacer(Modifier.width(6.dp))
                        chg?.let { Text(pct(it), color = pctColor(it), fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
            Segmented(listOf("candles" to "Candles", "line" to "Line", "pct" to "% change"), mode) { mode = it }

            val vis = if (all.isEmpty()) emptyList() else all.subList(winStart.toInt().coerceIn(0, all.lastIndex), (winEnd.toInt() + 1).coerceIn(1, all.size))
            val sel = scrub?.let { vis.getOrNull(it) } ?: vis.lastOrNull()
            sel?.let { c ->
                val d = if (range == "1D") Instant.ofEpochSecond(c.t).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
                else LocalDate.parse(dayOf(c.t)).format(DateTimeFormatter.ofPattern("d MMM yyyy"))
                Text("$d · O ${price(c.open.toDouble())}  H ${price(c.high.toDouble())}  L ${price(c.low.toDouble())}  C ${price(c.close.toDouble())}" +
                    (if (c.volume > 0) "  Vol ${volume(c.volume)}" else ""),
                    color = Mk.Text, fontSize = 12.sp, fontFamily = Mk.Mono,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Mk.Panel).border(1.dp, Mk.Line, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
            }
            when {
                err != null && all.isEmpty() -> ErrorText(err!!)
                all.isEmpty() -> Loading()
                else -> {
                    val tradesVis = if (showTrades) trades else emptyList()
                    PriceCanvas(
                        vis, mode, overlays.mapIndexedNotNull { i, s -> overlayData[s]?.let { Triple(s, it, OVERLAY_COLORS[i % OVERLAY_COLORS.size]) } },
                        tradesVis, if (showLevels) stop else null, if (showLevels) target else null,
                        if (showSignals) signalDays else emptyList(), scrub,
                        Modifier.fillMaxWidth().height(280.dp)
                            .semantics { contentDescription = "Price chart for $symbol. Pinch to zoom, drag to move, hold to read a day." }
                            .pointerInput(all.size, range) {
                                detectTransformGestures { centroid, pan, zoom, _ ->
                                    val span = winEnd - winStart
                                    val newSpan = (span / zoom).coerceIn(5f, all.size.toFloat())
                                    val anchor = winStart + span * (centroid.x / size.width)
                                    var s0 = anchor - newSpan * (centroid.x / size.width)
                                    s0 -= pan.x / size.width * newSpan
                                    s0 = s0.coerceIn(0f, max(0f, all.lastIndex - newSpan))
                                    winStart = s0
                                    winEnd = min(all.lastIndex.toFloat(), s0 + newSpan)
                                    scrub = null
                                }
                            }
                            .pointerInput(vis.size) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { o -> scrub = ((o.x / size.width) * (vis.size - 1)).toInt().coerceIn(0, vis.lastIndex) },
                                    onDrag = { ch, _ -> scrub = ((ch.position.x / size.width) * (vis.size - 1)).toInt().coerceIn(0, vis.lastIndex) },
                                    onDragEnd = { scrub = null }, onDragCancel = { scrub = null },
                                )
                            },
                    )
                    if (showLevels && (stop != null || target != null)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(target?.let { "TARGET ${price(it)}" } ?: "", color = Mk.Lime, fontSize = 11.sp, fontFamily = Mk.Mono)
                        Text(stop?.let { "STOP ${price(it)}" } ?: "", color = Mk.Danger, fontSize = 11.sp, fontFamily = Mk.Mono)
                    }
                    if (showVolume && vis.any { it.volume > 0 }) VolumeCanvas(vis, scrub, Modifier.fillMaxWidth().height(64.dp))
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RANGE_DAYS.forEach { (r, _) -> Chip(r, custom == null && range == r) { custom = null; range = r } }
                Chip(custom?.let { "${it.first.format(DateTimeFormatter.ofPattern("d MMM"))} → ${it.second.format(DateTimeFormatter.ofPattern("d MMM"))}" } ?: "Custom…",
                    custom != null) { pickRange = true }
            }
            Hud("Compare & overlays")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("SPY" to "S&P 500", "QQQ" to "Nasdaq 100").forEach { (s, l) ->
                    Chip(l, s in overlays, OVERLAY_COLORS[0]) { if (s in overlays) overlays.remove(s) else overlays.add(s) }
                }
                overlays.filter { it != "SPY" && it != "QQQ" }.forEach { s -> Chip("$s ✕", true, Mk.Magenta) { overlays.remove(s) } }
                Chip("+ Add stock", false) { addingOverlay = true }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("My trades", showTrades) { showTrades = !showTrades }
                Chip("Stop / target", showLevels) { showLevels = !showLevels }
                Chip("Signals", showSignals) { showSignals = !showSignals }
                Chip("Volume", showVolume) { showVolume = !showVolume }
            }
            if (overlays.isNotEmpty() && mode != "pct") Text("Compared stocks are shown as % change, scaled to this chart.", color = Mk.Muted, fontSize = 11.sp)
            Text("Pinch to zoom · drag to move · hold and slide to read any day", color = Mk.Muted, fontSize = 12.sp)
        }
    }

    if (pickRange) {
        val st = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { pickRange = false },
            confirmButton = {
                TextButton(onClick = {
                    val a = st.selectedStartDateMillis; val b = st.selectedEndDateMillis
                    if (a != null) {
                        val from = Instant.ofEpochMilli(a).atZone(ZoneOffset.UTC).toLocalDate()
                        val to = b?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() } ?: LocalDate.now()
                        custom = from to to
                        if (range == "1D") range = "1Y"
                    }
                    pickRange = false
                }) { Text("Show") }
            },
            dismissButton = { TextButton(onClick = { pickRange = false }) { Text("Cancel") } },
        ) { DateRangePicker(st, Modifier.height(480.dp)) }
    }
    if (addingOverlay) {
        var q by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addingOverlay = false },
            title = { Text("Compare with") },
            text = {
                BasicTextField(q, { q = it.uppercase().filter { c -> c.isLetterOrDigit() || c == '.' || c == '-' }.take(10) }, singleLine = true,
                    textStyle = TextStyle(color = Mk.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier.fillMaxWidth().border(1.dp, Mk.Line, RoundedCornerShape(10.dp)).padding(12.dp)
                        .semantics { contentDescription = "Ticker to compare" },
                    decorationBox = { inner -> Box { if (q.isEmpty()) Text("e.g. NVDA", color = Mk.Muted, fontSize = 20.sp); inner() } })
            },
            confirmButton = { TextButton(onClick = { if (q.isNotBlank() && q !in overlays) overlays.add(q); addingOverlay = false }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { addingOverlay = false }) { Text("Cancel") } },
        )
    }
}

private fun volume(v: Float): String = when {
    v >= 1e9f -> "%.2fB".format(v / 1e9f)
    v >= 1e6f -> "%.2fM".format(v / 1e6f)
    v >= 1e3f -> "%.1fK".format(v / 1e3f)
    else -> "%.0f".format(v)
}

@Composable
private fun PriceCanvas(
    vis: List<Candle>, mode: String, overlays: List<Triple<String, List<Candle>, Color>>, trades: List<ChartTrade>,
    stop: Double?, target: Double?, signals: List<Pair<String, Boolean>>, scrub: Int?, modifier: Modifier,
) {
    val up = Mk.Lime; val down = Mk.Danger; val line = Mk.Cyan
    Canvas(modifier) {
        if (vis.size < 2) return@Canvas
        val base = vis.first().close
        val pctMode = mode == "pct"
        fun v(c: Float) = if (pctMode) (c / base - 1) * 100 else c
        // Overlays as % change from the window's first day, drawn on the same scale.
        val firstDay = dayOf(vis.first().t)
        val ov = overlays.map { (s, data, col) ->
            val byDay = data.associateBy { dayOf(it.t) }
            val b0 = byDay[firstDay]?.close ?: data.firstOrNull { dayOf(it.t) >= firstDay }?.close
            Triple(s, vis.map { c -> byDay[dayOf(c.t)]?.close?.let { x -> if (b0 != null && b0 != 0f) (x / b0 - 1) * 100 else null } }, col)
        }
        var lo = vis.minOf { v(if (mode == "candles") it.low else it.close) }
        var hi = vis.maxOf { v(if (mode == "candles") it.high else it.close) }
        val asPrice: (Float) -> Float = { p -> if (pctMode) p else base * (1 + p / 100) }
        ov.forEach { (_, pts, _) -> pts.filterNotNull().forEach { p -> lo = min(lo, asPrice(p)); hi = max(hi, asPrice(p)) } }
        if (!pctMode) {
            stop?.let { lo = min(lo, it.toFloat()); hi = max(hi, it.toFloat()) }
            target?.let { lo = min(lo, it.toFloat()); hi = max(hi, it.toFloat()) }
        }
        val pad = (hi - lo).coerceAtLeast(0.01f) * 0.06f
        lo -= pad; hi += pad
        val w = size.width; val h = size.height
        val step = w / vis.size
        fun x(i: Int) = i * step + step / 2
        fun y(p: Float) = h - (p - lo) / (hi - lo) * h
        // grid
        for (k in 1..3) drawLine(Mk.Line.copy(alpha = 0.25f), Offset(0f, h * k / 4), Offset(w, h * k / 4), 1f)
        // levels
        if (!pctMode) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
            stop?.let { drawLine(down, Offset(0f, y(it.toFloat())), Offset(w, y(it.toFloat())), 2f, pathEffect = dash) }
            target?.let { drawLine(up, Offset(0f, y(it.toFloat())), Offset(w, y(it.toFloat())), 2f, pathEffect = dash) }
        }
        when (mode) {
            "candles" -> vis.forEachIndexed { i, c ->
                val col = if (c.close >= c.open) up else down
                drawLine(col, Offset(x(i), y(v(c.high))), Offset(x(i), y(v(c.low))), max(1f, step * 0.08f))
                val top = y(v(max(c.open, c.close))); val bot = y(v(min(c.open, c.close)))
                drawRect(col, Offset(x(i) - step * 0.32f, top), Size(step * 0.64f, max(2f, bot - top)))
            }
            else -> {
                val p = Path()
                vis.forEachIndexed { i, c -> if (i == 0) p.moveTo(x(i), y(v(c.close))) else p.lineTo(x(i), y(v(c.close))) }
                drawPath(p, line, style = Stroke(2.4.dp.toPx()))
            }
        }
        ov.forEach { (_, pts, col) ->
            val p = Path(); var started = false
            pts.forEachIndexed { i, q ->
                if (q == null) return@forEachIndexed
                val yy = y(asPrice(q))
                if (!started) { p.moveTo(x(i), yy); started = true } else p.lineTo(x(i), yy)
            }
            drawPath(p, col, style = Stroke(1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))))
        }
        val idx = vis.withIndex().associate { (i, c) -> dayOf(c.t) to i }
        signals.forEach { (d, buy) ->
            idx[d]?.let { i -> drawCircle(if (buy) up else down, 4.dp.toPx(), Offset(x(i), h - 6.dp.toPx())) }
        }
        trades.forEach { t ->
            val i = idx[t.day] ?: return@forEach
            val py = t.price?.toFloat()?.let { if (pctMode) (it / base - 1) * 100 else it } ?: v(vis[i].close)
            val cy = y(py)
            drawCircle(if (t.buy) up else down, 8.dp.toPx(), Offset(x(i), cy))
            drawCircle(Mk.Void, 3.dp.toPx(), Offset(x(i), cy))
        }
        scrub?.let { i -> drawLine(Mk.Text.copy(alpha = 0.6f), Offset(x(i), 0f), Offset(x(i), h), 1.5f) }
    }
}

@Composable
private fun VolumeCanvas(vis: List<Candle>, scrub: Int?, modifier: Modifier) {
    val up = Mk.Lime; val down = Mk.Danger
    Canvas(modifier) {
        val mx = vis.maxOf { it.volume }.takeIf { it > 0 } ?: return@Canvas
        val step = size.width / vis.size
        vis.forEachIndexed { i, c ->
            val hh = c.volume / mx * size.height
            val col = (if (c.close >= c.open) up else down).copy(alpha = if (scrub == null || scrub == i) 0.55f else 0.3f)
            drawRect(col, Offset(i * step + step * 0.18f, size.height - hh), Size(step * 0.64f, hh))
        }
    }
}
