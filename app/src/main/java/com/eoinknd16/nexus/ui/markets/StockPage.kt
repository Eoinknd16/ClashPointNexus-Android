package com.eoinknd16.nexus.ui.markets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.eoinknd16.nexus.markets.CompanyInfo
import com.eoinknd16.nexus.markets.MarketEvent
import com.eoinknd16.nexus.markets.TickerInfo
import com.eoinknd16.nexus.ui.appContainer
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

// ---- formatting ------------------------------------------------------------------------------------

fun money(v: Double?, cur: String? = "USD"): String {
    if (v == null) return "–"
    val sign = if (v < 0) "-" else ""
    val a = abs(v)
    val sym = when (cur) { "EUR" -> "€"; "GBP" -> "£"; "USD", null -> "$"; else -> "" }
    return sign + sym + when {
        a >= 1e12 -> "%.2fT".format(a / 1e12)
        a >= 1e9 -> "%.1fB".format(a / 1e9)
        a >= 1e6 -> "%.0fM".format(a / 1e6)
        a >= 1e3 -> "%.0fK".format(a / 1e3)
        else -> "%.2f".format(a)
    }
}

fun price(v: Double?): String = when {
    v == null -> "–"
    v >= 1000 -> "%,.2f".format(v)
    v >= 1 -> "%.2f".format(v)
    else -> "%.4f".format(v)
}

fun levelColor(level: String): Color = when (level) {
    "warn" -> Mk.Danger
    "watch" -> Mk.Amber
    "good" -> Mk.Lime
    else -> Mk.Cyan
}

// ---- interactive price chart -------------------------------------------------------------------------

data class ChartMarker(val date: String, val buy: Boolean)

private val RANGES = listOf("1W" to 7L, "1M" to 30L, "3M" to 91L, "6M" to 182L, "YTD" to -1L, "1Y" to 365L, "5Y" to 1830L)

/**
 * Price chart with range chips. Drag sideways to read any day's price. Dots mark when
 * politicians, insiders or funds disclosed buys (green) or sells (red).
 */
@Composable
fun PriceChart(points: List<Pair<String, Float>>, markers: List<ChartMarker>, currency: String?) {
    var range by remember { mutableStateOf("1Y") }
    var scrub by remember { mutableStateOf<Int?>(null) }
    if (points.size < 10) {
        val last = points.lastOrNull()
        if (last != null) Text(price(last.second.toDouble()) + " " + (currency ?: ""), color = Mk.Text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text("Loading price history…", color = Mk.Muted, fontSize = 13.sp)
        return
    }
    val last = LocalDate.parse(points.last().first)
    val cutoff = when (val days = RANGES.first { it.first == range }.second) {
        -1L -> LocalDate.of(last.year, 1, 1)
        else -> last.minusDays(days)
    }.toString()
    val pts = points.filter { it.first >= cutoff }.ifEmpty { points.takeLast(2) }.let { if (it.size < 2) points.takeLast(2) else it }
    val first = pts.first().second
    val shown = scrub?.coerceIn(0, pts.lastIndex)?.let { pts[it] } ?: pts.last()
    val change = (shown.second / first - 1) * 100
    val col = if (pts.last().second >= first) Mk.Lime else Mk.Danger

    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(price(shown.second.toDouble()) + " " + (currency ?: ""), color = Mk.Text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            Text(pct(change.toDouble()), color = pctColor(change.toDouble()), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text(if (scrub != null) shown.first else "over $range", color = Mk.Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        val markerIdx = remember(pts, markers) {
            markers.mapNotNull { m -> pts.indexOfFirst { it.first >= m.date }.takeIf { it >= 0 }?.let { it to m.buy } }
        }
        Canvas(
            Modifier.fillMaxWidth().height(180.dp)
                .pointerInput(pts) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> scrub = (o.x / size.width * pts.lastIndex).roundToInt() },
                        onDragEnd = { scrub = null },
                        onDragCancel = { scrub = null },
                        onHorizontalDrag = { change, _ -> scrub = (change.position.x / size.width * pts.lastIndex).roundToInt() },
                    )
                }
                .pointerInput(pts) {
                    detectTapGestures(
                        onPress = { o ->
                            scrub = (o.x / size.width * pts.lastIndex).roundToInt()
                            tryAwaitRelease()
                            scrub = null
                        },
                    )
                },
        ) {
            val min = pts.minOf { it.second }
            val max = pts.maxOf { it.second }
            val span = (max - min).takeIf { it > 0f } ?: 1f
            fun x(i: Int) = size.width * i / pts.lastIndex
            fun y(v: Float) = size.height * 0.92f - (v - min) / span * size.height * 0.84f
            val line = Path()
            pts.forEachIndexed { i, p -> if (i == 0) line.moveTo(x(i), y(p.second)) else line.lineTo(x(i), y(p.second)) }
            val fill = Path().apply {
                addPath(line)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(fill, Brush.verticalGradient(listOf(col.copy(alpha = 0.28f), Color.Transparent)))
            // Starting price, dashed.
            drawLine(Mk.Muted.copy(alpha = 0.5f), Offset(0f, y(first)), Offset(size.width, y(first)), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            drawPath(line, col, style = Stroke(2.dp.toPx()))
            markerIdx.forEach { (i, buy) ->
                val c = if (buy) Mk.Lime else Mk.Danger
                drawCircle(Mk.Void, 5.dp.toPx(), Offset(x(i), y(pts[i].second)))
                drawCircle(c, 3.5.dp.toPx(), Offset(x(i), y(pts[i].second)))
            }
            scrub?.coerceIn(0, pts.lastIndex)?.let { i ->
                drawLine(Mk.Text.copy(alpha = 0.6f), Offset(x(i), 0f), Offset(x(i), size.height), 1.dp.toPx())
                drawCircle(col, 5.dp.toPx(), Offset(x(i), y(pts[i].second)))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RANGES.forEach { (r, _) -> Chip(r, range == r) { range = r; scrub = null } }
        }
        if (markerIdx.isNotEmpty()) Text("● dots: disclosed buys (green) and sells (red) by politicians, insiders and funds", color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

// ---- small blocks ------------------------------------------------------------------------------------

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier, color: Color = Mk.Text) {
    Column(modifier.padding(vertical = 5.dp)) {
        Text(label, color = Mk.Muted, fontSize = 11.sp)
        Text(value, color = if (color == Color.Unspecified) Mk.Text else color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StatRow(vararg items: Triple<String, String, Color>) {
    Row(Modifier.fillMaxWidth()) {
        items.forEach { (l, v, c) -> Stat(l, v, Modifier.weight(1f), c) }
    }
}

private fun t(label: String, value: String, color: Color = Color.Unspecified) = Triple(label, value, color)

@Composable
private fun RangeBar(low: Double, high: Double, now: Double) {
    val f = if (high > low) ((now - low) / (high - low)).toFloat().coerceIn(0f, 1f) else 0.5f
    Column(Modifier.padding(vertical = 6.dp)) {
        Text("52-week range", color = Mk.Muted, fontSize = 11.sp)
        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Mk.Line)) {
            Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(Brush.horizontalGradient(listOf(Mk.Danger.copy(alpha = 0.6f), Mk.Lime.copy(alpha = 0.8f)))))
        }
        Row(Modifier.fillMaxWidth()) {
            Text(price(low), color = Mk.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("now ${price(now)}", color = Mk.Text, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(price(high), color = Mk.Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun QuarterBars(rows: List<com.eoinknd16.nexus.markets.QuarterRow>) {
    val revs = rows.mapNotNull { it.revenue }
    if (revs.size < 2) return
    val max = revs.maxOrNull() ?: return
    Column(Modifier.padding(top = 8.dp)) {
        Text("Revenue by quarter (bar) · profit or loss (dot)", color = Mk.Muted, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        Canvas(Modifier.fillMaxWidth().height(70.dp)) {
            val n = rows.size
            val w = size.width / n
            rows.forEachIndexed { i, r ->
                val h = ((r.revenue ?: 0.0) / max).toFloat() * size.height * 0.85f
                drawRect(Mk.Cyan.copy(alpha = 0.55f), topLeft = Offset(i * w + w * 0.15f, size.height - h), size = androidx.compose.ui.geometry.Size(w * 0.7f, h))
                r.netIncome?.let { ni -> drawCircle(if (ni >= 0) Mk.Lime else Mk.Danger, 3.dp.toPx(), Offset(i * w + w / 2, size.height - h - 6.dp.toPx())) }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(rows.first().q.removePrefix("CY"), color = Mk.Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
            Text(rows.last().q.removePrefix("CY"), color = Mk.Muted, fontSize = 10.sp)
        }
    }
}

// ---- the page ------------------------------------------------------------------------------------------

@Composable
fun StockPage(symbol: String, onClose: () -> Unit, onLog: (TradeDraft) -> Unit) {
    val m = appContainer().markets
    val uri = LocalUriHandler.current
    val (info, err, busy) = loader(symbol) { m.ticker(symbol) }
    val (co, coErr, coBusy) = loader("co:$symbol") { m.company(symbol) }
    val todaysPicks by m.picks.collectAsStateWithLifecycle()
    var order by remember(symbol) { mutableStateOf<OrderStart?>(null) }
    var fullChart by remember(symbol) { mutableStateOf(false) }
    val (myTrades, _, _) = loader("mytrades:$symbol") { m.journal(null).trades.filter { it.ticker.equals(symbol, true) } }
    fun startOrder(side: String) {
        val now = info?.quote?.price ?: co?.quote?.price
        val plan = todaysPicks?.today?.picks?.firstOrNull { it.ticker.equals(symbol, true) }?.plan
        order = OrderStart(
            symbol = symbol, side = side, price = now, currency = info?.quote?.currency ?: co?.quote?.currency,
            stop = plan?.stop ?: now?.let { Math.round(it * 0.92 * 100) / 100.0 }, target = plan?.target,
            thingsToKnow = co?.flags?.filter { it.level != "info" }?.map { it.text }.orEmpty(),
            style = if (plan != null) todaysPicks?.today?.style else null,
        )
    }
    androidx.activity.compose.BackHandler(enabled = order == null) { onClose() }
    MarketsBackdrop {
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 104.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBtn(Icons.AutoMirrored.Filled.ArrowBack) { onClose() }
                        Spacer(Modifier.width(12.dp))
                        co?.logo?.let { AsyncImage(it, null, Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(Color.White)); Spacer(Modifier.width(10.dp)) }
                        Column(Modifier.weight(1f)) {
                            Heading(symbol, size = 26.sp)
                            val sub = listOfNotNull(co?.name ?: info?.quote?.name, co?.exchange).joinToString(" · ")
                            if (sub.isNotBlank()) Text(sub, color = Mk.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        WatchButton(symbol)
                    }
                }
                if (busy && info == null) item { Loading() }
                err?.let { item { ErrorText(it) } }
                info?.let { t ->
                    item {
                        HoloPanel(Modifier.fillMaxWidth()) {
                            val serverPts = remember(t) {
                                t.series.mapNotNull { a ->
                                    val d = (a.getOrNull(0) as? JsonPrimitive)?.content
                                    val v = (a.getOrNull(1) as? JsonPrimitive)?.content?.toFloatOrNull()
                                    if (d != null && v != null) d to v else null
                                }
                            }
                            // Server has no history (Yahoo blocks cloud servers): fetch it from the phone instead.
                            var phonePts by remember(symbol) { mutableStateOf<List<Pair<String, Float>>?>(null) }
                            if (serverPts.size < 10) LaunchedEffect(symbol) {
                                phonePts = runCatching { m.phoneHistory(symbol) }.getOrNull()
                            }
                            val pts = remember(serverPts, phonePts) {
                                val ph = phonePts
                                if (serverPts.size >= 10 || ph == null || ph.size < 10) serverPts
                                else {
                                    // Keep the server's live price as the latest point.
                                    val live = serverPts.lastOrNull()
                                    if (live != null && live.first > ph.last().first) ph + live
                                    else if (live != null && live.first == ph.last().first) ph.dropLast(1) + live
                                    else ph
                                }
                            }
                            val markers = remember(t) {
                                t.events.filter { it.side in setOf("buy", "sell", "new", "add", "exit", "trim") }.mapNotNull { e ->
                                    (e.disclosedOn ?: e.tradedOn)?.let { ChartMarker(it, e.side in setOf("buy", "new", "add")) }
                                }
                            }
                            val now = t.quote?.price
                            val prev = t.quote?.prevClose
                            val day = if (now != null && prev != null && prev != 0.0) (now / prev - 1) * 100 else null
                            Text("Today ${pct(day)}", color = pctColor(day), fontSize = 13.sp)
                            Spacer(Modifier.height(4.dp))
                            PriceChart(pts, markers, t.quote?.currency)
                            Text("Open full chart ⤢", color = Mk.Cyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { fullChart = true }.padding(vertical = 10.dp))
                            Spacer(Modifier.height(10.dp))
                            when {
                                t.t212 == null -> Text("Add a T212 key on the server to see if it's on Trading 212.", color = Mk.Muted, fontSize = 12.sp)
                                t.t212.available -> Text("On Trading 212 as ${t.t212.ticker}", color = Mk.Lime, fontSize = 13.sp)
                                else -> Text("Not found on Trading 212", color = Mk.Amber, fontSize = 13.sp)
                            }
                            Spacer(Modifier.height(8.dp))
                            NexusButton("Log a trade in $symbol", accent = Mk.Lime) {
                                onClose(); onLog(TradeDraft(ticker = symbol, price = now?.toString().orEmpty(), currency = t.quote?.currency ?: "USD"))
                            }
                        }
                    }
                }
                item { YourPositionCard(symbol) {} }
                item { ReviewPanel(symbol, info?.quote?.price, info?.quote?.currency, onClose, onLog) }
                if (coBusy && co == null) item { Text("Loading company details…", color = Mk.Muted, fontSize = 13.sp) }
                coErr?.let { item { Text("Company details: $it", color = Mk.Muted, fontSize = 12.sp) } }
                co?.let { companySections(it, uri) }
                info?.let { t -> activitySections(t, uri) }
                item { Text(DISCLAIMER, color = Mk.Muted, fontSize = 11.sp) }
            }
            // Buy / Sell, pinned above the navigation buttons.
            val onT212 = info?.t212?.available != false && co?.t212?.available != false
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Mk.Void, Mk.Void)))
                    .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BigButton("Sell", Modifier.weight(1f), enabled = onT212, color = Mk.Danger, filled = false) { startOrder("sell") }
                BigButton(if (onT212) "Buy $symbol" else "Not on T212", Modifier.weight(2f), enabled = onT212) { startOrder("buy") }
            }
        }
    }
    order?.let { o -> OrderFlow(o) { order = null } }
    if (fullChart) {
        val plan = todaysPicks?.today?.picks?.firstOrNull { it.ticker.equals(symbol, true) }?.plan
        FullChart(
            symbol, info?.quote?.currency,
            myTrades.orEmpty().map { ChartTrade(it.tradedOn, it.side == "buy", it.price, "${it.kind} ${it.side}") },
            plan?.stop, plan?.target,
            info?.events.orEmpty().mapNotNull { e -> (e.disclosedOn ?: e.tradedOn)?.let { it to (e.side in setOf("buy", "new", "add")) } },
        ) { fullChart = false }
    }
}

private fun LazyListScope.companySections(c: CompanyInfo, uri: UriHandler) {
    if (c.flags.isNotEmpty()) item {
        HoloPanel(Modifier.fillMaxWidth(), accent = if (c.flags.any { it.level == "warn" }) Mk.Danger else Mk.Amber) {
            HudLabel("Things to know before trading", color = if (c.flags.any { it.level == "warn" }) Mk.Danger else Mk.Amber)
            Spacer(Modifier.height(6.dp))
            c.flags.forEach { f ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(levelColor(f.level)))
                    Spacer(Modifier.width(10.dp))
                    Text(f.text, color = Mk.Text, fontSize = 14.sp)
                }
            }
        }
    }
    item {
        HoloPanel(Modifier.fillMaxWidth()) {
            HudLabel("Key numbers")
            val s = c.stats
            val f = c.fundamentals
            StatRow(t("Market value", money(c.marketCap)), t("P/E", c.pe?.let { "%.1f".format(it) } ?: if ((f?.epsTtm ?: 0.0) < 0) "loss" else "–"), t("EPS (12m)", f?.epsTtm?.let { "%.2f".format(it) } ?: "–"))
            StatRow(
                t("Revenue (12m)", money(f?.revenueTtm)),
                t("Growth y/y", pct(f?.revenueGrowth), pctColor(f?.revenueGrowth)),
                t("Profit (12m)", money(f?.netIncomeTtm), if ((f?.netIncomeTtm ?: 0.0) < 0) Mk.Danger else Color.Unspecified),
            )
            StatRow(t("Margin", f?.margin?.let { "%.1f%%".format(it) } ?: "–"), t("Cash", money(f?.cash)), t("Long-term debt", money(f?.debt)))
            StatRow(
                t("Dividend", c.dividendYield?.let { "%.2f%%".format(it) } ?: if (c.finnhub) "none" else "–"),
                t("Volatility", s?.volatility?.let { "%.0f%%/yr".format(it) } ?: "–"),
                t("Beta", s?.beta?.let { "%.2f".format(it) } ?: "–"),
            )
            val now = c.quote?.price
            val lo = s?.low52
            val hi = s?.high52
            if (lo != null && hi != null && now != null) RangeBar(lo, hi, now)
            if (s != null) {
                StatRow(t("1 week", pct(s.w1), pctColor(s.w1)), t("1 month", pct(s.m1), pctColor(s.m1)), t("3 months", pct(s.m3), pctColor(s.m3)))
                StatRow(t("YTD", pct(s.ytd), pctColor(s.ytd)), t("1 year", pct(s.y1), pctColor(s.y1)), t("vs S&P 1y", pct(s.vsSpy1y), pctColor(s.vsSpy1y)))
            }
            f?.quarters?.let { QuarterBars(it) }
            if (!c.finnhub) Text("Add a free Finnhub key on the server for confirmed earnings dates, analyst ratings, dividends and logos.", color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
    if (c.earnings?.date != null || c.analysts != null) item {
        HoloPanel(Modifier.fillMaxWidth()) {
            HudLabel("Coming up")
            val e = c.earnings
            if (e?.date != null) {
                val est = e.epsEstimate?.let { " · EPS forecast %.2f".format(it) } ?: ""
                val time = when (e.time) { "bmo" -> " · before the open"; "amc" -> " · after the close"; else -> "" }
                Text("Next results: ${e.date}${if (e.confirmed) "" else " (estimate)"}$time$est", color = Mk.Text, fontSize = 14.sp)
            }
            c.analysts?.takeIf { it.total > 0 }?.let { a ->
                Spacer(Modifier.height(8.dp))
                Text("Analysts (${a.period ?: "latest"})", color = Mk.Muted, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(10.dp).clip(RoundedCornerShape(5.dp))) {
                    if (a.buy > 0) Box(Modifier.weight(a.buy.toFloat()).fillMaxHeight().background(Mk.Lime))
                    if (a.hold > 0) Box(Modifier.weight(a.hold.toFloat()).fillMaxHeight().background(Mk.Amber))
                    if (a.sell > 0) Box(Modifier.weight(a.sell.toFloat()).fillMaxHeight().background(Mk.Danger))
                }
                Text("${a.buy} buy · ${a.hold} hold · ${a.sell} sell", color = Mk.Text, fontSize = 13.sp)
            }
        }
    }
    if (c.about?.text != null || c.industry != null) item {
        HoloPanel(Modifier.fillMaxWidth()) {
            HudLabel("About")
            val meta = listOfNotNull(c.industry, c.country).joinToString(" · ")
            if (meta.isNotBlank()) Text(meta, color = Mk.Cyan, fontSize = 13.sp)
            val ab = c.about
            val abText = ab?.text
            if (ab != null && abText != null) {
                var more by remember { mutableStateOf(false) }
                Text(abText, color = Mk.Text, fontSize = 14.sp, maxLines = if (more) 40 else 5, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp).clickable { more = !more })
                Text("From Wikipedia", color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.clickable { ab.url?.let { u -> runCatching { uri.openUri(u) } } })
            }
            c.website?.let { w ->
                val url = if (w.startsWith("http")) w else "https://$w"
                Text(w.removePrefix("https://").removePrefix("http://"), color = Mk.Cyan, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp).clickable { runCatching { uri.openUri(url) } })
            }
        }
    }
    if (c.filings.isNotEmpty()) item {
        HoloPanel(Modifier.fillMaxWidth()) {
            HudLabel("Official company filings · last 4 months")
            c.filings.forEach { f ->
                Row(Modifier.fillMaxWidth().clickable { f.url?.let { runCatching { uri.openUri(it) } } }.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.padding(top = 6.dp).size(7.dp).clip(CircleShape).background(levelColor(f.level)))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.what, color = Mk.Text, fontSize = 14.sp)
                        Text("${f.filed} · ${f.form}", color = Mk.Muted, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.activitySections(t: TickerInfo, uri: UriHandler) {
    if (t.events.isNotEmpty()) {
        item { HudLabel("Who's been trading it") }
        items(t.events, key = { it.id }) { e -> TradeLine(e, uri) }
    }
    if (t.news.isNotEmpty()) {
        item { HudLabel("Headlines") }
        items(t.news) { n ->
            Column(Modifier.fillMaxWidth().clickable { n.url?.let { runCatching { uri.openUri(it) } } }.padding(vertical = 4.dp)) {
                Text(n.title.orEmpty(), color = Mk.Text, fontSize = 14.sp)
                Text(listOfNotNull(n.source, n.published?.take(10)).joinToString(" · "), color = Mk.Muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun TradeLine(e: MarketEvent, uri: UriHandler) {
    Column(Modifier.fillMaxWidth().clickable { e.url?.let { runCatching { uri.openUri(it) } } }.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScorePill(e.score); Spacer(Modifier.width(8.dp))
            Text(e.title, color = Mk.Text, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(listOfNotNull(e.disclosedOn?.let { "disclosed $it" }, e.sinceDisclosed?.changePct?.let { "${pct(it)} since" }).joinToString(" · "), color = Mk.Muted, fontSize = 12.sp)
    }
}

/** Little line chart for watchlist rows. */
@Composable
fun MiniSpark(values: List<Double>, modifier: Modifier = Modifier) {
    if (values.size < 2) return
    val col = if (values.last() >= values.first()) Mk.Lime else Mk.Danger
    Canvas(modifier) {
        val min = values.min(); val max = values.max(); val span = (max - min).takeIf { it > 0 } ?: 1.0
        val p = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1)
            val y = (size.height - (v - min) / span * size.height).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, col, style = Stroke(1.5.dp.toPx()))
    }
}


/** Nexus's own score for this stock, with every point explained, plus paper-trade / skip buttons. */
@Composable
private fun ReviewPanel(symbol: String, price: Double?, currency: String?, onClose: () -> Unit, onLog: (TradeDraft) -> Unit) {
    val m = appContainer().markets
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var fresh by remember(symbol) { mutableIntStateOf(0) }
    val (rv, err, busy) = loader("review:$symbol:$fresh") { m.review(symbol, fresh > 0) }
    var skipped by remember(symbol) { mutableStateOf<String?>(null) }
    var open by remember(symbol) { mutableStateOf(true) }
    val col = rv?.let { scoreColor(it.score) } ?: Mk.Cyan
    HoloPanel(Modifier.fillMaxWidth(), accent = col) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { open = !open }) {
            rv?.let { ScoreRing(it.score, 68.dp, 6.dp); Spacer(Modifier.width(14.dp)) }
            Column(Modifier.weight(1f)) {
                Hud("Nexus review", color = col)
                rv?.let { Heading(it.verdict, size = 17.sp, weight = FontWeight.SemiBold) }
            }
        }
        when {
            busy && rv == null -> Text("Scoring $symbol…", color = Mk.Muted, fontSize = 13.sp)
            err != null && rv == null -> Text("Couldn't review: $err", color = Mk.Muted, fontSize = 12.sp)
        }
        rv?.let { r ->
            r.scoredAt?.let { at ->
                val t = java.text.SimpleDateFormat("EEE HH:mm", java.util.Locale.getDefault()).format(java.util.Date((at * 1000).toLong()))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    Text("Scored $t" + (if (r.pick != null && fresh == 0) " with today's picks" else ""), color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Text(if (busy && fresh > 0) "Re-scoring…" else "Re-score now", color = Mk.Cyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !busy) { fresh++ }.padding(horizontal = 6.dp, vertical = 10.dp))
                }
            }
            r.pick?.let { pk ->
                if (pk.score != r.score) {
                    val at = pk.builtAt?.let { java.text.SimpleDateFormat("EEE d MMM HH:mm", java.util.Locale.getDefault()).format(java.util.Date((it * 1000).toLong())) } ?: pk.day
                    Text("In today's picks at ${pk.score} (scored $at). It's ${r.score} now because prices and news have moved since; the list re-scores on its next run.",
                        color = Mk.Amber, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (r.signals90d == 0) Text("No politician, insider or fund trades in the last 90 days: this rests on the company itself.", color = Mk.Muted, fontSize = 12.sp)
            if (open) {
                Spacer(Modifier.height(6.dp))
                r.breakdown.forEach { line ->
                    val neg = line.startsWith("−") || line.startsWith("-")
                    Text(line, color = if (neg) Mk.Danger.copy(alpha = 0.9f) else Mk.Text, fontSize = 13.sp, modifier = Modifier.padding(vertical = 1.dp))
                }
                r.note?.let { Text(it, color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)) }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NexusButton("Paper trade", accent = Mk.Magenta) {
                    val pl = m.picks.value?.today?.picks?.firstOrNull { it.ticker.equals(symbol, true) }?.plan
                    onClose(); onLog(TradeDraft(ticker = symbol, price = price?.toString().orEmpty(), currency = currency ?: "USD", kind = "paper",
                        note = "Nexus review ${r.score}: ${r.verdict}", stop = pl?.stop?.toString().orEmpty(), target = pl?.target?.toString().orEmpty()))
                }
                NexusButton(skipped ?: "Would skip", accent = Mk.Amber, enabled = skipped == null) {
                    skipped = "Saving…"
                    scope.launch {
                        skipped = runCatching { m.addSkip(com.eoinknd16.nexus.markets.SkipIn(symbol, price, null, r.score, r.verdict)); "Skipped ✓" }.getOrElse { "Failed" }
                    }
                }
            }
        }
    }
}


/** Star-style toggle: add this stock to / remove it from your watchlist. */
@Composable
private fun WatchButton(symbol: String) {
    val m = appContainer().markets
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val watched by m.watched.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (watched.isEmpty()) runCatching { m.watchlist() } }
    val on = symbol.uppercase() in watched
    NexusButton(if (busy) "…" else if (on) "Watching ✓" else "Watch", accent = if (on) Mk.Lime else Mk.Cyan, enabled = !busy) {
        busy = true
        scope.launch { runCatching { if (on) m.removeWatch(symbol) else m.addWatch(symbol) }; busy = false }
    }
}
