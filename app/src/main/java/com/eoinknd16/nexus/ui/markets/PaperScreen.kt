package com.eoinknd16.nexus.ui.markets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eoinknd16.nexus.markets.Portfolio
import com.eoinknd16.nexus.ui.appContainer
import kotlinx.coroutines.launch

val SLICE_COLORS = listOf(Color(0xFF3CF2FF), Color(0xFFFF3CAC), Color(0xFF7CFF6B), Color(0xFFFFB23C), Color(0xFF9A7CFF), Color(0xFF4DA3FF))

/** The paper (practice) account: value vs the S&P, stats, allocation, positions and account controls. */
@Composable
internal fun PaperAccountTab(reload: Int, onTicker: (String) -> Unit, onGroup: (Long) -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    var bump by remember { mutableIntStateOf(0) }
    val (p, err, busy) = loader("paper:$reload:$bump") { m.portfolio("paper") }
    val (spy, _, _) = loader("spy-candles") { closesByDay(m.phoneCandles("SPY", "5y")) }
    val (real, _, _) = loader("real-hist:$reload") { m.portfolio("real").history.map { it.day to it.value } }
    val (trades, _, _) = loader("paper-trades:$reload:$bump") { m.journal("paper").trades }
    val (groups, _, _) = loader("groups-mini:$reload:$bump") { m.groups().groups.filter { it.kind == "paper" } }
    var vsSpy by remember { mutableStateOf(true) }
    var vsReal by remember { mutableStateOf(false) }
    var markers by remember { mutableStateOf(true) }
    var pctView by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    var selling by remember { mutableStateOf<PaperSale?>(null) }
    fun apply(block: suspend () -> Portfolio) {
        scope.launch { runCatching { block() }.onSuccess { bump++; msg = null }.onFailure { msg = it.message } }
    }

    LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (p == null && busy) item { Loading() }
        err?.let { item { ErrorText(it) } }
        p?.let { pf ->
            val cur = pf.currency
            item {
                DeckPanel(Modifier.fillMaxWidth(), strong = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Hud("Paper account · run ${pf.settings?.run ?: 1}", Modifier.weight(1f))
                        Tag("Paper", Mk.Magenta)
                    }
                    Spacer(Modifier.height(8.dp))
                    Heading(cash(pf.totalValue, cur), size = 38.sp)
                    val base = (pf.startCash ?: 0.0) + (pf.cashAdded ?: 0.0)
                    val gain = pf.totalValue?.let { it - base }
                    val spyPct = spy?.let { s ->
                        val start = pf.settings?.started ?: pf.history.firstOrNull()?.day
                        val a = s.firstOrNull { it.first >= (start ?: "") }?.second
                        val z = s.lastOrNull()?.second
                        if (a != null && z != null) (z / a - 1) * 100 else null
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("${signedCash(gain, cur)} (${pct(pf.totalReturnPct)})", color = pctColor(gain), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("since ${pf.settings?.started ?: "start"}" + (spyPct?.let { " · S&P ${pct(it)}" } ?: ""), color = Mk.Muted, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(12.dp))
                    val lines = buildList {
                        add(ChartLine("Paper", Mk.Cyan, pf.history.map { it.day to it.value }))
                        if (vsSpy && spy != null) add(ChartLine("S&P", Mk.Amber, spy, dashed = true))
                        if (vsReal && real != null) add(ChartLine("Real", Mk.Magenta, real, dashed = true))
                    }
                    CompareChart(lines, trades.orEmpty().map { it.tradedOn to (it.side == "buy") }, cur, pctView, markers)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("vs S&P 500", vsSpy, Mk.Amber) { vsSpy = !vsSpy }
                        Chip("vs Real", vsReal, Mk.Magenta) { vsReal = !vsReal }
                        Chip("Trade markers", markers) { markers = !markers }
                        Chip("% view", pctView) { pctView = !pctView }
                    }
                }
            }
            item {
                val st = pf.stats
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatBox("Cash", cash(pf.cash, cur), Modifier.weight(1f))
                        StatBox("Invested", cash(pf.investedValue, cur), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatBox("Win rate", st?.winRate?.let { "${st.wins} of ${st.closed} · $it%" } ?: "no closed trades", Modifier.weight(1f))
                        StatBox("Worst drop", st?.maxDrawdownPct?.let { "%.2f%%".format(it) } ?: "–", Modifier.weight(1f),
                            if ((st?.maxDrawdownPct ?: 0.0) < 0) Mk.Danger else Mk.Text)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatBox("Open P/L", signedCash(pf.unrealizedPl, cur), Modifier.weight(1f), pctColor(pf.unrealizedPl))
                        StatBox("FX fees paid", cash(st?.fxFees, cur), Modifier.weight(1f))
                    }
                }
            }
            item { Allocation(pf, groups.orEmpty().associate { it.id to it.name }) }
            item {
                DeckPanel(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                    Hud("Positions")
                    if (pf.positions.isEmpty()) Text("No open paper trades. Use Paper trade on any stock, or build a group.", color = Mk.Muted, fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 8.dp))
                    pf.positions.forEach { ps ->
                        Row(Modifier.fillMaxWidth().clickable { onTicker(ps.ticker) }.heightIn(min = 52.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Heading(ps.ticker, size = 15.sp)
                                Text(listOfNotNull(ps.quantity?.let { "${qty(it)} sh" },
                                    ps.averagePrice?.let { "avg ${price(it)}" }, ps.stop?.let { "stop ${price(it)}" }, ps.target?.let { "target ${price(it)}" })
                                    .joinToString(" · "), color = Mk.Muted, fontSize = 12.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(cash(ps.value, cur), color = Mk.Text, fontWeight = FontWeight.SemiBold)
                                Text(pct(ps.profitLossPct), color = pctColor(ps.profitLossPct), fontSize = 12.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                            NexusButton("Sell", accent = Mk.Danger) {
                                selling = PaperSale(ps.ticker, ps.quantity ?: 0.0, ps.averagePrice, ps.currentPrice, ps.priceCurrency)
                            }
                        }
                    }
                }
            }
            item {
                val ss = pf.settings
                DeckPanel(Modifier.fillMaxWidth(), accent = Mk.Magenta) {
                    Hud("Account settings", color = Mk.Magenta)
                    Spacer(Modifier.height(10.dp))
                    var start by remember(ss?.startCash) { mutableStateOf(ss?.startCash?.let { "%.2f".format(it) } ?: "10000.00") }
                    var curSel by remember(ss?.currency) { mutableStateOf(ss?.currency ?: "EUR") }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Text("Starting cash", color = Mk.Muted, fontSize = 12.sp)
                            MoneyField(start, { start = it }, "Starting cash")
                        }
                        Spacer(Modifier.width(10.dp))
                        Segmented(listOf("EUR" to "EUR", "USD" to "USD", "GBP" to "GBP"), curSel) { curSel = it }
                    }
                    Spacer(Modifier.height(8.dp))
                    NexusButton("Save starting cash") {
                        val v = start.replace(",", "").toDoubleOrNull()
                        if (v == null || v <= 0) msg = "Enter an amount above zero" else apply { m.paperSettings(startCash = v, currency = curSel) }
                    }
                    Text("Changes the starting point of this run. To start over from scratch, use Reset.", color = Mk.Muted, fontSize = 11.sp,
                        modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(10.dp))
                    SwitchRow("Charge T212's 0.15% currency fee", ss?.fxFee ?: true) { v -> apply { m.paperSettings(fxFee = v) } }
                    SwitchRow("Auto-sell at stop-loss / target", ss?.autoStop ?: true) { v -> apply { m.paperSettings(autoStop = v) } }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NexusButton("Add / remove cash", Modifier.weight(1f)) { dialog = "cash" }
                        NexusButton("Reset account…", Modifier.weight(1f), accent = Mk.Danger) { dialog = "reset" }
                    }
                    Text("Reset keeps this run in history so you can compare runs.", color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                    msg?.let { Text(it, color = Mk.Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                }
            }
            if (pf.runs.isNotEmpty()) item {
                DeckPanel(Modifier.fillMaxWidth()) {
                    Hud("Past runs")
                    pf.runs.reversed().forEach { r ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text("Run ${r.run} · ${r.started ?: "?"} → ${r.ended ?: "?"}", color = Mk.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text("${cash(r.finalValue, r.currency)} (${pct(r.returnPct)})", color = pctColor(r.returnPct), fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
    selling?.let { s -> PaperSellDialog(s, onClose = { selling = null }) { selling = null; bump++ } }
    when (dialog) {
        "cash" -> AmountDialog("Add or remove paper cash", "Use a minus sign to take cash out, e.g. -500", allowNegative = true,
            onDismiss = { dialog = null }) { v -> dialog = null; apply { m.movePaperCash(v) } }
        "reset" -> AmountDialog("Reset paper account?",
            "Sells nothing for real: archives this run (kept in Past runs) and starts again with this much cash.",
            initial = p?.settings?.startCash?.let { "%.2f".format(it) } ?: "10000.00", confirm = "Reset", danger = true,
            onDismiss = { dialog = null }) { v -> dialog = null; apply { m.resetPaper(v, null) } }
    }
}

@Composable
internal fun StatBox(label: String, value: String, modifier: Modifier, color: Color = Mk.Text) {
    DeckPanel(modifier, padding = PaddingValues(14.dp)) {
        Hud(label, size = 10.sp)
        Text(value, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
internal fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Mk.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Mk.Cyan, checkedThumbColor = Mk.Void))
    }
}

@Composable
internal fun MoneyField(value: String, onChange: (String) -> Unit, label: String, allowNegative: Boolean = false) {
    BasicTextField(
        value, { v -> onChange(v.filter { it.isDigit() || it == '.' || it == ',' || (allowNegative && it == '-') }.take(14)) }, singleLine = true,
        textStyle = TextStyle(color = Mk.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
        keyboardOptions = KeyboardOptions(keyboardType = if (allowNegative) KeyboardType.Text else KeyboardType.Decimal),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(Mk.Cyan),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).background(Mk.Void)
            .border(1.dp, Mk.Line, RoundedCornerShape(10.dp)).padding(12.dp).semantics { contentDescription = label },
    )
}

@Composable
internal fun AmountDialog(
    title: String, text: String, initial: String = "", confirm: String = "OK", danger: Boolean = false, allowNegative: Boolean = false,
    onDismiss: () -> Unit, onOk: (Double) -> Unit,
) {
    var v by remember { mutableStateOf(initial) }
    var bad by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(text, color = Mk.Muted, fontSize = 13.sp)
                MoneyField(v, { v = it; bad = false }, title, allowNegative)
                if (bad) Text("Enter a valid amount", color = Mk.Danger, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val d = v.replace(",", "").toDoubleOrNull()
                if (d == null || (!allowNegative && d <= 0) || d == 0.0) bad = true else onOk(d)
            }) { Text(confirm, color = if (danger) Mk.Danger else Mk.Cyan) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Allocation(p: Portfolio, groupNames: Map<Long, String>) {
    val cur = p.currency
    val slices = buildList {
        val byGroup = p.positions.groupBy { it.groupId }
        byGroup[null]?.let { add("Single stocks" to it.sumOf { x -> x.value ?: x.cost ?: 0.0 }) }
        byGroup.filterKeys { it != null }.forEach { (g, ps) -> add((groupNames[g] ?: "Group") to ps.sumOf { x -> x.value ?: x.cost ?: 0.0 }) }
        add("Cash" to (p.cash ?: 0.0).coerceAtLeast(0.0))
    }.filter { it.second > 0 }
    val total = slices.sumOf { it.second }.takeIf { it > 0 } ?: return
    DeckPanel(Modifier.fillMaxWidth()) {
        Hud("Allocation")
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(104.dp).semantics { contentDescription = "Allocation: " + slices.joinToString { "${it.first} ${"%.0f".format(it.second / total * 100)}%" } }) {
                var a = -90f
                slices.forEachIndexed { i, (_, v) ->
                    val sweep = (v / total * 360).toFloat()
                    val col = if (i == slices.lastIndex) Mk.Muted else SLICE_COLORS[i % SLICE_COLORS.size]
                    drawArc(col, a, sweep - 1.5f, false, Offset(10f, 10f), Size(size.width - 20f, size.height - 20f), style = Stroke(22f))
                    a += sweep
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                slices.forEachIndexed { i, (n, v) ->
                    Row {
                        Box(Modifier.padding(top = 4.dp).size(10.dp).background(if (i == slices.lastIndex) Mk.Muted else SLICE_COLORS[i % SLICE_COLORS.size]))
                        Spacer(Modifier.width(8.dp))
                        Text(n, color = Mk.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text("%.1f%%".format(v / total * 100), color = Mk.Text, fontSize = 13.sp)
                    }
                    Text(cash(v, cur), color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(start = 18.dp))
                }
            }
        }
    }
}
