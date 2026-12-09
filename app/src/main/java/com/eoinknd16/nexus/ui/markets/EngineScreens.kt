package com.eoinknd16.nexus.ui.markets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eoinknd16.nexus.markets.RiskSettings
import com.eoinknd16.nexus.markets.ScanStatus
import com.eoinknd16.nexus.markets.SignalScore
import com.eoinknd16.nexus.ui.appContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun whenText(epoch: Double?): String? = epoch?.let {
    val d = Date((it * 1000).toLong())
    val today = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    if (SimpleDateFormat("yyyyMMdd", Locale.US).format(d) == today) "Today " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(d)
    else SimpleDateFormat("EEE d MMM HH:mm", Locale.getDefault()).format(d)
}

private fun dur(s: Int?): String? = s?.let { if (it < 90) "${it}s" else if (it < 5400) "${(it + 30) / 60} min" else "%dh %02dm".format(it / 3600, (it % 3600) / 60) }

private fun inText(epoch: Double?): String? = epoch?.let {
    val s = ((it * 1000 - System.currentTimeMillis()) / 1000).toLong()
    if (s <= 60) "starting now" else "in " + if (s < 3600) "${s / 60} min" else "%dh %02dm".format(s / 3600, (s % 3600) / 60)
}

// ---- picks engine: nightly scan ---------------------------------------------------------------------------

@Composable
internal fun EngineTab(reload: Int) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    var bump by remember { mutableIntStateOf(0) }
    val (st0, err, busy) = loader("scan:$reload:$bump") { m.scan() }
    var st by remember(st0) { mutableStateOf(st0) }
    var msg by remember { mutableStateOf<String?>(null) }
    var confirmForce by remember { mutableStateOf(false) }
    val running = st?.progress?.running == true || st?.picksProgress?.running == true
    LaunchedEffect(running) {
        while (running) { delay(3000); runCatching { m.scan() }.onSuccess { st = it; if (!it.progress.running && !it.picksProgress.running) bump++ } }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (st == null && busy) item { Loading() }
        err?.let { item { ErrorText(it) } }
        st?.let { s ->
            item {
                DeckPanel(Modifier.fillMaxWidth(), strong = true) {
                    Hud("Nightly full scan · every US stock on T212", color = Mk.Cyan)
                    Spacer(Modifier.height(10.dp))
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text("Last scan", color = Mk.Muted, fontSize = 11.sp)
                            Text(whenText(s.last.finishedAt) ?: "Not yet", color = Mk.Text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(listOfNotNull(s.last.count?.let { "%,d stocks".format(it) }, dur(s.last.tookS)?.let { "took $it" }).joinToString(" · "),
                                color = Mk.Muted, fontSize = 12.sp)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Next scan", color = Mk.Muted, fontSize = 11.sp)
                            Text(whenText(s.nextAt) ?: "–", color = Mk.Text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(inText(s.nextAt) ?: "", color = Mk.Muted, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Banner("Picks for every style ready by ${s.readyBy}", Mk.Lime)
                }
            }
            if (running) item { ScanProgressPanel(s) }
            item {
                DeckPanel(Modifier.fillMaxWidth()) {
                    Hud("Schedule")
                    Spacer(Modifier.height(8.dp))
                    Text("Have picks ready by", color = Mk.Text, fontSize = 14.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("06:00", "07:00", "07:30", "08:00", "09:00", "13:00").forEach { t ->
                            Chip(t, s.readyBy == t) { scope.launch { runCatching { m.setReadyBy(t) }.onSuccess { st = it }.onFailure { msg = it.message } } }
                        }
                    }
                    Text("The scan starts ${s.startHoursBefore} hours before, so a slow source doesn't make it late.", color = Mk.Muted, fontSize = 12.sp)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        BigButton("Recalculate picks", filled = false, enabled = !running) {
                            scope.launch { runCatching { m.rebuildPicks(); m.scan() }.onSuccess { st = it }.onFailure { msg = it.message } }
                        }
                        Text("About 2 minutes", color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp).align(Alignment.CenterHorizontally))
                    }
                    Column(Modifier.weight(1f)) {
                        BigButton("Force full scan", color = Mk.Amber, filled = false, enabled = !running) { confirmForce = true }
                        Text("About ${dur(s.last.tookS) ?: "2 hours"}", color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp).align(Alignment.CenterHorizontally))
                    }
                }
            }
            item {
                DeckPanel(Modifier.fillMaxWidth()) {
                    Hud("Data sources")
                    SourceRow("Finnhub (company numbers)", s.sources.finnhub, if (s.sources.finnhub) "OK" else "add FINNHUB_API_KEY")
                    SourceRow("SEC (insiders, filings)", s.sources.sec, if (s.sources.sec) "OK" else "set SEC_USER_AGENT")
                    SourceRow("Trading 212 instruments", s.sources.t212Instruments > 0, if (s.sources.t212Instruments > 0) "%,d".format(s.sources.t212Instruments) else "no key")
                    SourceRow("Trading 212 orders", s.sources.t212Trading, if (s.sources.t212Trading) "trading on" else "off")
                    s.last.missing?.takeIf { it > 0 }?.let { Text("$it stocks had no numbers last scan (usually new listings or funds).", color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)) }
                }
            }
            msg?.let { item { Banner(it, Mk.Danger) } }
        }
    }
    if (confirmForce) AlertDialog(
        onDismissRequest = { confirmForce = false },
        title = { Text("Run a full scan now?") },
        text = { Text("Scores every US stock on Trading 212 again. It takes about ${dur(st?.last?.tookS) ?: "2 hours"}; the app keeps working and today's picks stay until it finishes.") },
        confirmButton = { TextButton(onClick = { confirmForce = false; scope.launch { runCatching { m.forceScan() }.onSuccess { st = it }.onFailure { msg = it.message } } }) { Text("Start scan") } },
        dismissButton = { TextButton(onClick = { confirmForce = false }) { Text("Cancel") } },
    )
}

@Composable
private fun SourceRow(label: String, ok: Boolean, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(label, color = Mk.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = if (ok) Mk.Lime else Mk.Amber, fontSize = 13.sp)
    }
}

@Composable
private fun ScanProgressPanel(s: ScanStatus) {
    val p = s.progress
    val pp = s.picksProgress
    DeckPanel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(Mk.Cyan))
            Spacer(Modifier.width(10.dp))
            Text(if (p.running) "Scanning now" + (if (p.forced) " (forced)" else "") else "Recalculating picks", color = Mk.Text, fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp, modifier = Modifier.weight(1f))
            (if (p.running) p.etaS else pp.etaS)?.let { Text("~${dur(it)} left", color = Mk.Muted, fontSize = 12.sp) }
        }
        Spacer(Modifier.height(10.dp))
        val frac = when {
            p.running && p.stage == "numbers" && p.total > 0 -> 0.05f + 0.85f * p.done / p.total
            p.running && p.stage == "review" -> 0.9f + 0.1f * (if (pp.total > 0) pp.done.toFloat() / pp.total else 0f)
            !p.running && pp.total > 0 -> pp.done.toFloat() / pp.total
            else -> 0.03f
        }
        LinearProgressIndicator(progress = { frac }, color = Mk.Cyan, trackColor = Mk.Cyan.copy(alpha = 0.12f),
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
        if (p.running) {
            val stages = listOf("list" to "T212 stock list", "numbers" to "Company numbers (Finnhub)", "score" to "Score 4 styles", "review" to "Review top picks per style")
            val cur = stages.indexOfFirst { it.first == p.stage }
            Spacer(Modifier.height(8.dp))
            stages.forEachIndexed { i, (k, l) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text((if (i < cur) "✓ " else if (i == cur) "● " else "○ ") + l, color = if (i < cur) Mk.Lime else if (i == cur) Mk.Cyan else Mk.Muted,
                        fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(when {
                        k == "numbers" && p.total > 0 && i <= cur -> "%,d / %,d".format(p.done, p.total)
                        k == "review" && i == cur && pp.total > 0 -> "${pp.done} / ${pp.total}"
                        i > cur -> "waiting"
                        else -> ""
                    }, color = Mk.Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

// ---- signal scorecard ---------------------------------------------------------------------------------------

@Composable
internal fun ScorecardTab(reload: Int) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    var horizon by remember { mutableIntStateOf(90) }
    var bump by remember { mutableIntStateOf(0) }
    val (c, err, busy) = loader("card:$horizon:$reload:$bump") { m.scorecard(horizon) }
    var showChanges by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(30 to "30 days after", 90 to "90 days after", 180 to "180 days after").forEach { (h, l) -> Chip(l, horizon == h) { horizon = h } }
            }
        }
        if (c == null && busy) item { Loading() }
        err?.let { item { ErrorText(it) } }
        c?.let { card ->
            item {
                DeckPanel(Modifier.fillMaxWidth(), strong = true) {
                    Hud("Overall · ${card.overall.n} judged picks")
                    if (card.overall.n == 0) Text("Nothing to judge yet: picks need at least a week. Every style's picks are logged daily, so this fills up fast.",
                        color = Mk.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    else {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Heading(pct(card.overall.avgExcess), size = 32.sp, color = pctColor(card.overall.avgExcess))
                            Spacer(Modifier.width(10.dp))
                            Text("vs the S&P per pick (${card.horizon} days)", color = Mk.Muted, fontSize = 13.sp)
                        }
                        Row(Modifier.padding(top = 8.dp)) {
                            MiniCol("Beat S&P", card.overall.beatPct?.let { "$it%" } ?: "–", Modifier.weight(1f))
                            MiniCol("Avg win / loss", "${card.overall.avgWin?.let { "+%.1f%%".format(it) } ?: "–"} / ${card.overall.avgLoss?.let { "%.1f%%".format(it) } ?: "–"}", Modifier.weight(1f))
                            MiniCol("Worst", card.overall.worst?.let { "%.1f%%".format(it) } ?: "–", Modifier.weight(1f))
                        }
                    }
                }
            }
            if (card.signals.isNotEmpty()) item {
                DeckPanel(Modifier.fillMaxWidth()) {
                    Hud("By signal · return vs S&P")
                    val maxAbs = card.signals.mapNotNull { it.avgExcess?.let(Math::abs) }.maxOrNull()?.takeIf { it > 0 } ?: 1.0
                    card.signals.forEach { s -> SignalRow(s, maxAbs, card.weights[s.tag]) }
                }
            }
            if (card.styles.isNotEmpty()) item {
                DeckPanel(Modifier.fillMaxWidth()) {
                    Hud("By pick style")
                    card.styles.forEach { s ->
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            Text(mapOf("spec" to "High-risk bets", "swing" to "Swing", "growth" to "Growth", "quality" to "Long-term")[s.style] ?: (s.style ?: ""),
                                color = Mk.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text("${pct(s.avgExcess)} · n=${s.n}", color = pctColor(s.avgExcess), fontSize = 13.sp)
                        }
                    }
                }
            }
            item {
                DeckPanel(Modifier.fillMaxWidth()) {
                    SwitchRow("Auto-tune signal weights", card.autotune) { on -> scope.launch { runCatching { m.setAutotune(on) }; bump++ } }
                    Text("Once a signal has 20+ judged picks, Nexus nudges its points by at most 2 a month (8 in total), so one lucky run can't swing the scores.",
                        color = Mk.Muted, fontSize = 12.sp)
                    if (card.changes.isNotEmpty()) Text(if (showChanges) "Hide changes" else "See every change it has made (${card.changes.size})", color = Mk.Cyan,
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { showChanges = !showChanges }.padding(vertical = 10.dp))
                    if (showChanges) card.changes.reversed().forEach { ch ->
                        Text("${SimpleDateFormat("d MMM", Locale.getDefault()).format(Date((ch.at * 1000).toLong()))} · ${ch.label}: ${ch.from} → ${ch.to} pts · ${ch.why}",
                            color = Mk.Text, fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniCol(label: String, value: String, modifier: Modifier) {
    Column(modifier) { Text(label, color = Mk.Muted, fontSize = 11.sp); Text(value, color = Mk.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
}

@Composable
private fun SignalRow(s: SignalScore, maxAbs: Double, weight: Int?) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row {
            Text(s.label, color = Mk.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(pct(s.avgExcess), color = pctColor(s.avgExcess), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF1B2A44))) {
                val f = ((s.avgExcess ?: 0.0) / maxAbs).toFloat().coerceIn(-1f, 1f)
                Row(Modifier.fillMaxSize()) {
                    if (f < 0) { Spacer(Modifier.weight(0.5f + 0.5f * f + 0.0001f)); Box(Modifier.weight(-0.5f * f + 0.0001f).fillMaxHeight().background(Mk.Danger)); Spacer(Modifier.weight(0.5f)) }
                    else { Spacer(Modifier.weight(0.5f)); Box(Modifier.weight(0.5f * f + 0.0001f).fillMaxHeight().background(Mk.Lime)); Spacer(Modifier.weight(0.5f - 0.5f * f + 0.0001f)) }
                }
            }
            Spacer(Modifier.width(8.dp))
            Text("n=${s.n}" + (s.beatPct?.let { " · $it%" } ?: ""), color = Mk.Muted, fontSize = 11.sp)
        }
        if (!s.enough) Text("Too few results to trust yet", color = Mk.Amber, fontSize = 11.sp)
        weight?.takeIf { it != 0 }?.let { Text("Auto-tune: ${if (it > 0) "+" else ""}$it pts", color = Mk.Muted, fontSize = 11.sp) }
    }
}

// ---- risk rules ---------------------------------------------------------------------------------------------

@Composable
internal fun RiskTab(reload: Int) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    val (r, err, busy) = loader("risk:$reload") { m.risk() }
    var s by remember(r) { mutableStateOf(r?.settings) }
    var saved by remember { mutableStateOf<String?>(null) }
    val (acct, _, _) = loader("acct-val:$reload") { m.portfolio("real").totalValue ?: m.portfolio("paper").totalValue }
    fun save(n: RiskSettings) {
        s = n
        scope.launch { runCatching { m.saveRisk(n) }.onSuccess { saved = "Saved" }.onFailure { saved = it.message } }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (r == null && busy) item { Loading() }
        err?.let { item { ErrorText(it) } }
        r?.let { info ->
            item {
                val up = info.weather.state == "up"
                val col = when (info.weather.state) { "up" -> Mk.Lime; "down" -> Mk.Danger; else -> Mk.Muted }
                DeckPanel(Modifier.fillMaxWidth(), accent = col, strong = true) {
                    Hud("Market weather", color = col)
                    Heading(when (info.weather.state) { "up" -> "Uptrend · buying allowed"; "down" -> "Downtrend · sizes halved"; else -> "Unknown" }, size = 18.sp, color = col)
                    Text(info.weather.text, color = Mk.Muted, fontSize = 13.sp)
                    Text(if (up) "In a downtrend, Nexus warns on every buy and halves suggested sizes (you can still go ahead)."
                        else "Below the 200-day average the worst falls have tended to happen. Suggested sizes are halved.", color = Mk.Muted, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp))
                }
            }
            s?.let { cur ->
                item {
                    DeckPanel(Modifier.fillMaxWidth()) {
                        Hud("How big each trade is")
                        Row(Modifier.padding(top = 8.dp)) {
                            Text("Risk per trade", color = Mk.Text, modifier = Modifier.weight(1f))
                            Heading("%.2f%%".format(cur.riskPct), size = 18.sp, color = Mk.Cyan)
                        }
                        Slider(cur.riskPct.toFloat(), { s = cur.copy(riskPct = (Math.round(it * 4) / 4.0).coerceIn(0.25, 4.0)) }, valueRange = 0.25f..4f,
                            onValueChangeFinished = { s?.let { save(it) } }, colors = SliderDefaults.colors(thumbColor = Mk.Text, activeTrackColor = Mk.Cyan))
                        val a = acct
                        if (a != null) {
                            val risk = a * cur.riskPct / 100
                            Text("With ${cash(a, "EUR")} and a stop 8% below the price, ${"%.2f".format(cur.riskPct)}% risk (${cash(risk, "EUR")}) means a position of about " +
                                "${cash(risk / 0.08, "EUR")}. If the stop hits you lose ${cash(risk, "EUR")}, not more.", color = Mk.Text, fontSize = 13.sp,
                                modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).background(Mk.Void).padding(12.dp))
                        }
                    }
                }
                item {
                    DeckPanel(Modifier.fillMaxWidth()) {
                        Hud("Limits")
                        Stepper("Max open trades", "${cur.maxOpen}") { d -> save(cur.copy(maxOpen = (cur.maxOpen + d).coerceIn(1, 50))) }
                        Stepper("Max in one stock", "%.0f%%".format(cur.maxStockPct)) { d -> save(cur.copy(maxStockPct = (cur.maxStockPct + 5 * d).coerceIn(5.0, 100.0))) }
                        Stepper("Max in one sector", "%.0f%%".format(cur.maxSectorPct)) { d -> save(cur.copy(maxSectorPct = (cur.maxSectorPct + 5 * d).coerceIn(10.0, 100.0))) }
                        Stepper("High-risk bets, total", "%.0f%%".format(cur.specTotalPct)) { d -> save(cur.copy(specTotalPct = (cur.specTotalPct + 5 * d).coerceIn(0.0, 100.0))) }
                        Stepper("Max order (real money)", if (cur.maxOrder > 0) cash(cur.maxOrder, "EUR") else "no limit") { d ->
                            save(cur.copy(maxOrder = (cur.maxOrder + 250 * d).coerceAtLeast(0.0)))
                        }
                        SwitchRow("Always add a stop-loss", cur.alwaysStop) { save(cur.copy(alwaysStop = it)) }
                        SwitchRow("Use the market weather filter", cur.weatherFilter) { save(cur.copy(weatherFilter = it)) }
                        saved?.let { Text(it, color = if (it == "Saved") Mk.Lime else Mk.Danger, fontSize = 12.sp) }
                    }
                }
                item { Text("The order ticket uses these to suggest a size and warns when a buy would break a limit.", color = Mk.Muted, fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: String, onStep: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Mk.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        StepBtn("−", "Less $label") { onStep(-1) }
        Text(value, color = Mk.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.widthIn(min = 84.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        StepBtn("+", "More $label") { onStep(1) }
    }
}

@Composable
private fun StepBtn(t: String, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Mk.Cyan.copy(alpha = 0.1f)).clickable(onClick = onClick)
        .semantics { contentDescription = desc }, contentAlignment = Alignment.Center) { Text(t, color = Mk.Cyan, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}


/** Compact full-scan card for the picks page: last/next scan, live progress, and Force full scan. */
@Composable
internal fun FullScanCard(reload: Int) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    val (st0, _, _) = loader("scan-card:$reload") { m.scan() }
    var st by remember(st0) { mutableStateOf(st0) }
    var confirm by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    val running = st?.progress?.running == true
    LaunchedEffect(running) { while (running) { delay(4000); runCatching { m.scan() }.onSuccess { st = it } } }
    val s = st ?: return
    DeckPanel(Modifier.fillMaxWidth(), accent = Mk.Amber, padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Full stock scan", color = Mk.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(
                    if (running) "Running: ${"%,d".format(s.progress.done)} of ${"%,d".format(s.progress.total)} stocks" + (s.progress.etaS?.let { " · ~${dur(it)} left" } ?: "")
                    else listOfNotNull(whenText(s.last.finishedAt)?.let { "Last $it" }, s.last.count?.let { "%,d stocks".format(it) },
                        whenText(s.nextAt)?.let { "next $it" }).joinToString(" · ").ifEmpty { "Every US stock on T212, nightly" },
                    color = Mk.Muted, fontSize = 12.sp,
                )
            }
            NexusButton(if (running) "Running" else "Force", accent = Mk.Amber, enabled = !running) { confirm = true }
        }
        if (running) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { if (s.progress.total > 0) s.progress.done.toFloat() / s.progress.total else 0.02f },
                color = Mk.Amber, trackColor = Mk.Amber.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
        }
        msg?.let { Text(it, color = Mk.Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Rebuild the full stock list now?") },
        text = { Text("Re-scans every US stock on Trading 212 with fresh numbers, then rebuilds every style's picks. It takes about ${dur(s.last.tookS) ?: "2 hours"}; today's picks stay until it finishes.") },
        confirmButton = { TextButton(onClick = { confirm = false; scope.launch { runCatching { m.forceScan() }.onSuccess { st = it }.onFailure { msg = it.message } } }) { Text("Start full scan") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}
