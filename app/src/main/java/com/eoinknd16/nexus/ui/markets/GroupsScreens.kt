package com.eoinknd16.nexus.ui.markets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eoinknd16.nexus.markets.BatchPreview
import com.eoinknd16.nexus.markets.BatchResult
import com.eoinknd16.nexus.markets.GroupCandidate
import com.eoinknd16.nexus.markets.GroupDetail
import com.eoinknd16.nexus.markets.GroupPlan
import com.eoinknd16.nexus.markets.GroupSummary
import com.eoinknd16.nexus.markets.OrderIn
import com.eoinknd16.nexus.ui.appContainer
import kotlinx.coroutines.launch

// ---- list ---------------------------------------------------------------------------------------------

@Composable
internal fun GroupsTab(reload: Int, onOpen: (Long) -> Unit, onNew: () -> Unit) {
    val m = appContainer().markets
    var kind by remember { mutableStateOf("all") }
    val (g, err, busy) = loader("groups:$reload") { m.groups() }
    LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Segmented(listOf("all" to "All", "paper" to "Paper", "real" to "Real"), kind, Modifier.weight(1f, fill = false)) { kind = it }
                Spacer(Modifier.weight(1f))
                NexusButton("+ New", filled = true) { onNew() }
            }
        }
        if (g == null && busy) item { Loading() }
        err?.let { item { ErrorText(it) } }
        val list = g?.groups.orEmpty().filter { kind == "all" || it.kind == kind }
        items(list, key = { it.id }) { gr -> GroupCard(gr) { onOpen(gr.id) } }
        if (g != null) item {
            Column(
                Modifier.fillMaxWidth().clip(cutShape()).border(1.dp, Mk.Cyan.copy(alpha = 0.35f), cutShape()).clickable { onNew() }.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Heading("Let Nexus build a group", size = 16.sp, color = Mk.Cyan)
                Text("From today's picks, a style, insider buys, earnings beats, analyst upgrades or your watchlist", color = Mk.Muted, fontSize = 13.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable
private fun GroupCard(g: GroupSummary, onClick: () -> Unit) {
    DeckPanel(Modifier.fillMaxWidth(), accent = if (g.kind == "paper") Mk.Magenta else Mk.Cyan, strong = true, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Donut(List(g.count.coerceAtLeast(1)) { 1.0 }, Modifier.size(48.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Heading(g.name, size = 18.sp)
                Text("${g.count} stocks · ${g.sourceLabel ?: "hand-picked"} · ${g.startedOn}", color = Mk.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Tag(if (g.kind == "paper") "Paper" else if (g.pieId != null) "Real · T212 pie" else "Real", if (g.kind == "paper") Mk.Magenta else Mk.Cyan)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Heading(cash(g.value, g.currency), size = 22.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(pct(g.returnPct), color = pctColor(g.returnPct), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    g.spyPct?.let { Text("vs S&P ${pct(it)}", color = Mk.Muted, fontSize = 13.sp) }
                }
            }
            if (g.spark.size > 1) MiniSpark(g.spark, Modifier.width(110.dp).height(36.dp))
        }
    }
}

@Composable
internal fun Donut(values: List<Double>, modifier: Modifier) {
    Canvas(modifier) {
        val t = values.sum().takeIf { it > 0 } ?: return@Canvas
        var a = -90f
        values.forEachIndexed { i, v ->
            val sw = (v / t * 360).toFloat()
            drawArc(SLICE_COLORS[i % SLICE_COLORS.size], a, sw - 2f, false, Offset(6f, 6f), Size(size.width - 12f, size.height - 12f), style = Stroke(12f))
            a += sw
        }
    }
}

// ---- detail ---------------------------------------------------------------------------------------------

@Composable
internal fun GroupScreen(id: Long, onClose: () -> Unit, onTicker: (String) -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    BackHandler { onClose() }
    var bump by remember { mutableIntStateOf(0) }
    val (g, err, busy) = loader("group:$id:$bump") { m.group(id) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var plan by remember { mutableStateOf<GroupPlan?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    fun doPlan(action: String, amount: Double = 0.0) {
        msg = null
        scope.launch {
            runCatching { m.planGroup(id, action, amount) }
                .onSuccess { if (it.orders.isEmpty()) msg = "Nothing to do: already on target." else plan = it }
                .onFailure { msg = it.message }
        }
    }
    MarketsBackdrop {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(Icons.AutoMirrored.Filled.ArrowBack) { onClose() }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Hud("Group · ${g?.kind ?: ""}")
                        Heading(g?.name ?: "…", size = 24.sp)
                    }
                    NexusButton("Rename") { dialog = "rename" }
                }
            }
            if (g == null && busy) item { Loading() }
            err?.let { item { ErrorText(it) } }
            g?.let { gr ->
                item {
                    DeckPanel(Modifier.fillMaxWidth(), accent = if (gr.kind == "paper") Mk.Magenta else Mk.Cyan, strong = true) {
                        Heading(cash(gr.value, gr.currency), size = 34.sp)
                        Text("${signedCash(gr.value?.let { v -> gr.cost?.let { v - it } }, gr.currency)} (${pct(gr.returnPct)}) · invested ${cash(gr.cost, gr.currency)}" +
                            (gr.spyPct?.let { " · S&P ${pct(it)}" } ?: ""), color = pctColor(gr.returnPct), fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        val lines = buildList {
                            add(ChartLine(gr.name, if (gr.kind == "paper") Mk.Magenta else Mk.Cyan, gr.history.map { it.day to (100 + it.pct) }))
                            add(ChartLine("S&P", Mk.Amber, gr.spy.map { it.day to (100 + it.pct) }, dashed = true))
                        }
                        CompareChart(lines, emptyList(), gr.currency, pctView = true, showMarkers = false, height = 120)
                        gr.pieId?.let { Text("Also a Trading 212 pie (#$it): add money to it in the T212 app.", color = Mk.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                    }
                }
                item { Holdings(gr, onTicker) }
                if (gr.alerts.isNotEmpty()) item {
                    DeckPanel(Modifier.fillMaxWidth()) {
                        Hud("What Nexus is watching")
                        gr.alerts.forEach { a -> Text(a.text, color = if (a.level == "warn") Mk.Amber else Mk.Text, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            BigButton("Add money", Modifier.weight(1f)) { dialog = "add" }
                            BigButton("Rebalance", Modifier.weight(1f), filled = false) { doPlan("rebalance") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            BigButton("Edit stocks", Modifier.weight(1f), filled = false) { dialog = "edit" }
                            BigButton("Sell all", Modifier.weight(1f), color = Mk.Danger, filled = false) { doPlan("sell_all") }
                        }
                        Text(if (gr.kind == "real") "Real groups: every buy or sell goes through one review screen listing all the orders, then your fingerprint."
                            else "Paper groups trade at today's prices straight away.", color = Mk.Muted, fontSize = 12.sp)
                        TextButton(onClick = { dialog = "close" }) { Text("Stop tracking this group", color = Mk.Danger) }
                        msg?.let { Banner(it, Mk.Danger) }
                    }
                }
            }
        }
    }
    when (dialog) {
        "add" -> AmountDialog("Add money to ${g?.name ?: "group"}", "Spread across the stocks by their target weights.", onDismiss = { dialog = null }) { v ->
            dialog = null; doPlan("add", v)
        }
        "rename" -> TextDialog("Rename group", g?.name ?: "", onDismiss = { dialog = null }) { n ->
            dialog = null; scope.launch { runCatching { m.editGroup(id, n, null) }.onSuccess { bump++ }.onFailure { msg = it.message } }
        }
        "edit" -> g?.let { gr ->
            EditTargets(gr, onDismiss = { dialog = null }) { t ->
                dialog = null; scope.launch { runCatching { m.editGroup(id, null, t) }.onSuccess { bump++; msg = "Targets saved. Tap Rebalance to move the money." }.onFailure { msg = it.message } }
            }
        }
        "close" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Stop tracking this group?") },
            text = { Text("The stocks stay in your account; they just won't show as a group. Nothing is sold.") },
            confirmButton = { TextButton(onClick = { dialog = null; scope.launch { runCatching { m.closeGroup(id) }; onClose() } }) { Text("Stop tracking", color = Mk.Danger) } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
        )
    }
    plan?.let { pl ->
        if (pl.kind == "paper") PaperPlanDialog(pl, onDismiss = { plan = null }) {
            scope.launch {
                runCatching { m.executePaperPlan(id, pl.orders) }.onSuccess { bump++; plan = null }.onFailure { msg = it.message; plan = null }
            }
        } else BatchOrderFlow(
            pl.orders.map { OrderIn(it.ticker, it.side, "market", it.shares, "shares") }, id,
            onClose = { plan = null; bump++ },
        )
    }
}

@Composable
private fun Holdings(g: GroupDetail, onTicker: (String) -> Unit) {
    DeckPanel(Modifier.fillMaxWidth()) {
        Row {
            Hud("Holdings · target vs now", Modifier.weight(1f))
            if (g.driftPct >= 5) Text("Drifted ${"%.1f".format(g.driftPct)}% · rebalance?", color = Mk.Amber, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
            g.holdings.forEachIndexed { i, h -> if (h.weight > 0) Box(Modifier.weight(h.weight.toFloat()).fillMaxHeight().background(SLICE_COLORS[i % SLICE_COLORS.size])) }
        }
        g.holdings.forEachIndexed { i, h ->
            Row(Modifier.fillMaxWidth().clickable { onTicker(h.ticker) }.heightIn(min = 50.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(SLICE_COLORS[i % SLICE_COLORS.size]))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Heading(h.ticker, size = 15.sp)
                    Text("target ${"%.1f".format(h.targetWeight * 100)}% · now ${"%.1f".format(h.weight * 100)}% · ${qty(h.quantity)} sh", color = Mk.Muted, fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(cash(h.value, g.currency), color = Mk.Text, fontWeight = FontWeight.SemiBold)
                    Text(pct(h.profitLossPct), color = pctColor(h.profitLossPct), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun PaperPlanDialog(pl: GroupPlan, onDismiss: () -> Unit, onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(when (pl.action) { "add" -> "Add money"; "rebalance" -> "Rebalance"; else -> "Sell all" } + " (paper)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                pl.orders.forEach { o ->
                    Row {
                        Text("${o.side.replaceFirstChar { it.uppercase() }} ${o.ticker}", color = if (o.side == "buy") Mk.Lime else Mk.Danger, modifier = Modifier.weight(1f))
                        Text("${qty(o.shares)} sh · ${cash(o.amount, pl.currency)}", color = Mk.Text)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onOk) { Text("Do it") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun TextDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var v by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            BasicTextField(v, { v = it.take(40) }, singleLine = true, textStyle = TextStyle(color = Mk.Text, fontSize = 18.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Mk.Cyan),
                modifier = Modifier.fillMaxWidth().border(1.dp, Mk.Line, RoundedCornerShape(10.dp)).padding(12.dp).semantics { contentDescription = title })
        },
        confirmButton = { TextButton(onClick = { if (v.isNotBlank()) onOk(v.trim()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EditTargets(g: GroupDetail, onDismiss: () -> Unit, onSave: (Map<String, Double>) -> Unit) {
    val w = remember { mutableStateMapOf<String, Float>().apply { g.holdings.forEach { put(it.ticker, (it.targetWeight * 100).toFloat()) } } }
    var adding by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit stocks and weights") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Weights are rescaled to add up to 100%. Set one to 0 to drop it.", color = Mk.Muted, fontSize = 12.sp)
                w.keys.sorted().forEach { t ->
                    Text("$t · ${"%.0f".format(w[t] ?: 0f)}%", color = Mk.Text, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                    Slider(w[t] ?: 0f, { w[t] = it }, valueRange = 0f..60f, colors = SliderDefaults.colors(thumbColor = Mk.Cyan, activeTrackColor = Mk.Cyan))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(adding, { adding = it.uppercase().filter { c -> c.isLetterOrDigit() || c == '.' }.take(10) }, singleLine = true,
                        textStyle = TextStyle(color = Mk.Text, fontSize = 16.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(Mk.Cyan),
                        modifier = Modifier.weight(1f).border(1.dp, Mk.Line, RoundedCornerShape(8.dp)).padding(10.dp).semantics { contentDescription = "Add a ticker" },
                        decorationBox = { inner -> Box { if (adding.isEmpty()) Text("Add ticker", color = Mk.Muted); inner() } })
                    TextButton(onClick = { if (adding.isNotBlank()) { w[adding] = 10f; adding = "" } }) { Text("Add") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(w.filterValues { it > 0 }.mapValues { it.value.toDouble() }) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---- builder ----------------------------------------------------------------------------------------------

@Composable
internal fun GroupBuilder(onClose: () -> Unit, onCreated: (Long) -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    BackHandler { onClose() }
    val sources = listOf(
        Triple("insider_clusters", "Insider clusters", "2+ insiders bought, 90 days"),
        Triple("picks", "Today's picks", "Current style's list"),
        Triple("style:swing", "Top swing trades", "Best of the swing screen"),
        Triple("style:spec", "Top high-risk bets", "Small, cheap, moving"),
        Triple("style:growth", "Top growth", "Fast growers"),
        Triple("style:quality", "Top long-term", "Steady businesses"),
        Triple("earnings", "Earnings beats", "Beat + still drifting"),
        Triple("analyst", "Analyst upgrades", "Turning more positive"),
        Triple("watchlist", "My watchlist", "Best-scoring ones"),
    )
    var source by remember { mutableStateOf("insider_clusters") }
    var n by remember { mutableFloatStateOf(5f) }
    var weighting by remember { mutableStateOf("equal") }
    var perSector by remember { mutableStateOf(true) }
    var minScore by remember { mutableIntStateOf(60) }
    var kind by remember { mutableStateOf("paper") }
    var amount by remember { mutableStateOf("1000") }
    var alsoPie by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("Insider clusters") }
    val excluded = remember { mutableStateListOf<String>() }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var realPlan by remember { mutableStateOf<Pair<Long, GroupPlan>?>(null) }
    val amt = amount.replace(",", "").toDoubleOrNull() ?: 0.0
    val key = "$source|${n.toInt()}|$weighting|$perSector|$minScore|${excluded.joinToString()}"
    var preview by remember { mutableStateOf<com.eoinknd16.nexus.markets.GroupPreview?>(null) }
    var loading by remember { mutableStateOf(false) }
    LaunchedEffect(key) {
        loading = true
        runCatching { m.previewGroup(source, n.toInt() + excluded.size, weighting, minScore, if (perSector) 2 else null, 0.0) }
            .onSuccess { pv ->
                val keep = pv.items.filter { it.ticker !in excluded }.take(n.toInt())
                val tot = keep.sumOf { it.weight }.takeIf { it > 0 } ?: 1.0
                preview = pv.copy(items = keep.map { it.copy(weight = it.weight / tot) })
                msg = null
            }.onFailure { msg = it.message }
        loading = false
    }
    val items = preview?.items.orEmpty().map { it.copy(amount = amt * it.weight) }

    MarketsBackdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(Icons.Filled.Close) { onClose() }
                    Spacer(Modifier.width(12.dp))
                    Column { Hud("Build a group"); Heading("Let Nexus pick", size = 24.sp) }
                }
                DeckPanel(Modifier.fillMaxWidth()) {
                    Hud("1 · Build it from")
                    Spacer(Modifier.height(8.dp))
                    sources.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                            row.forEach { (k, l, h) ->
                                val on = k == source
                                Column(
                                    Modifier.weight(1f).heightIn(min = 60.dp).clip(RoundedCornerShape(10.dp))
                                        .background(if (on) Mk.Cyan.copy(alpha = 0.08f) else Color.Transparent)
                                        .border(1.dp, if (on) Mk.Cyan else Mk.Line, RoundedCornerShape(10.dp))
                                        .clickable { source = k; name = l; excluded.clear() }.padding(10.dp),
                                ) {
                                    Text(l, color = Mk.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text(h, color = Mk.Muted, fontSize = 11.sp)
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                DeckPanel(Modifier.fillMaxWidth()) {
                    Hud("2 · Shape")
                    Row(Modifier.padding(top = 8.dp)) { Text("How many stocks", color = Mk.Text, modifier = Modifier.weight(1f)); Text("${n.toInt()}", color = Mk.Text, fontWeight = FontWeight.Bold) }
                    Slider(n, { n = it }, valueRange = 2f..12f, steps = 9, colors = SliderDefaults.colors(thumbColor = Mk.Text, activeTrackColor = Mk.Cyan))
                    Text("Weighting", color = Mk.Muted, fontSize = 12.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("Equal", weighting == "equal") { weighting = "equal" }
                        Chip("By score", weighting == "score") { weighting = "score" }
                        Chip("By risk (calmer = more)", weighting == "risk") { weighting = "risk" }
                    }
                    Text("Limits", color = Mk.Muted, fontSize = 12.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("Max 2 per sector", perSector) { perSector = !perSector }
                        listOf(0, 50, 60, 70).forEach { s -> Chip(if (s == 0) "Any score" else "Score $s+", minScore == s) { minScore = s } }
                    }
                }
                DeckPanel(Modifier.fillMaxWidth()) {
                    Hud("3 · Money")
                    Spacer(Modifier.height(8.dp))
                    Segmented(listOf("paper" to "Paper", "real" to "Real · T212"), kind, Modifier.fillMaxWidth()) { kind = it; if (it == "paper") alsoPie = false }
                    Spacer(Modifier.height(8.dp))
                    Text("Amount (account currency)", color = Mk.Muted, fontSize = 12.sp)
                    MoneyField(amount, { amount = it }, "Amount to invest")
                    if (kind == "real") SwitchRow("Also create as a T212 pie (fund it in T212)", alsoPie) { alsoPie = it }
                    if (kind == "real" && alsoPie) Text("T212's pie API is old and may stop working; Nexus still buys and tracks the stocks itself.", color = Mk.Muted, fontSize = 11.sp)
                }
                DeckPanel(Modifier.fillMaxWidth(), strong = true) {
                    Row {
                        Hud("Preview", Modifier.weight(1f), color = Mk.Cyan)
                        preview?.let { pv -> Text("Avg score ${pv.avgScore ?: "–"} · ${pv.sectors} sectors · ${pv.considered} looked at", color = Mk.Muted, fontSize = 11.sp) }
                    }
                    if (loading) Loading()
                    if (!loading && items.isEmpty()) Text("Nothing from this source cleared the limits right now. Try another source or a lower score.", color = Mk.Muted, fontSize = 13.sp,
                        modifier = Modifier.padding(top = 8.dp))
                    items.forEach { c ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            ScorePill(c.score)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Heading(c.ticker, size = 14.sp)
                                Text(c.reasons.firstOrNull()?.substringAfter(" · ") ?: (c.sector ?: ""), color = Mk.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(cash(c.amount, "EUR"), color = Mk.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text("%.1f%%".format(c.weight * 100), color = Mk.Muted, fontSize = 11.sp)
                            }
                            Box(Modifier.size(40.dp).clickable { excluded.add(c.ticker) }.semantics { contentDescription = "Swap out ${c.ticker}" }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Close, null, tint = Mk.Muted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    if (excluded.isNotEmpty()) Text("Swapped out: ${excluded.joinToString()} · tap to bring back", color = Mk.Muted, fontSize = 11.sp,
                        modifier = Modifier.clickable { excluded.clear() }.padding(top = 6.dp))
                }
                Text("Name", color = Mk.Muted, fontSize = 12.sp)
                BasicTextField(name, { name = it.take(40) }, singleLine = true, textStyle = TextStyle(color = Mk.Text, fontSize = 16.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Mk.Cyan),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Mk.Panel).border(1.dp, Mk.Line, RoundedCornerShape(10.dp))
                        .padding(14.dp).semantics { contentDescription = "Group name" })
                msg?.let { Banner(it, Mk.Danger) }
            }
            Box(Modifier.padding(16.dp)) {
                BigButton(if (busy) "Creating…" else if (kind == "paper") "Create paper group" else "Review real orders", enabled = !busy && items.isNotEmpty() && amt > 0) {
                    busy = true; msg = null
                    scope.launch {
                        runCatching { m.createGroup(name.ifBlank { "My group" }, kind, source, items, amt, alsoPie) }
                            .onSuccess { r ->
                                if (kind == "paper") onCreated(r.id)
                                else r.plan?.let { realPlan = r.id to it } ?: onCreated(r.id)
                                r.pie?.takeIf { !it.ok }?.let { msg = it.error }
                            }.onFailure { msg = it.message }
                        busy = false
                    }
                }
            }
        }
    }
    realPlan?.let { (gid, pl) ->
        BatchOrderFlow(pl.orders.map { OrderIn(it.ticker, it.side, "market", it.shares, "shares") }, gid, onClose = { realPlan = null; onCreated(gid) })
    }
}

// ---- several real orders: one review, one fingerprint ------------------------------------------------------

@Composable
internal fun BatchOrderFlow(items: List<OrderIn>, groupId: Long?, onClose: () -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    val confirmUser = rememberConfirmUser()
    BackHandler { onClose() }
    var preview by remember { mutableStateOf<BatchPreview?>(null) }
    var result by remember { mutableStateOf<BatchResult?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { m.previewBatch(items, groupId) }.onSuccess { preview = it }.onFailure { err = it.message } }
    MarketsBackdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Icons.Filled.Close) { onClose() }
                Spacer(Modifier.width(12.dp))
                Column { Hud("Review before sending"); Heading(if (result != null) "Orders sent" else "Check ${items.size} orders", size = 22.sp) }
            }
            Spacer(Modifier.height(14.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                err?.let { Banner(it, Mk.Danger) }
                if (preview == null && err == null) Loading()
                result?.let { r ->
                    Banner("${r.sent} sent to Trading 212" + (if (r.failed > 0) ", ${r.failed} refused" else ""), if (r.failed > 0) Mk.Amber else Mk.Lime)
                    r.results.filter { !it.ok }.forEach { Text(it.error ?: "", color = Mk.Danger, fontSize = 12.sp) }
                    Text("Filled orders are logged in My trades and linked to the group.", color = Mk.Muted, fontSize = 12.sp)
                }
                preview?.takeIf { result == null }?.let { pv ->
                    DeckPanel(Modifier.fillMaxWidth(), strong = true) {
                        pv.previews.forEach { p ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                Text("${if (p.side == "buy") "Buy" else "Sell"} ${p.ticker}", color = if (p.side == "buy") Mk.Cyan else Mk.Danger,
                                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text("${qty(p.quantity)} sh · ${cash(p.estValueAccount, p.accountCurrency)}", color = Mk.Text)
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Mk.Line))
                        Row(Modifier.padding(top = 8.dp)) {
                            Text("Buys / sells", color = Mk.Muted, modifier = Modifier.weight(1f))
                            Text("${cash(pv.buyTotal, pv.currency)} / ${cash(pv.sellTotal, pv.currency)}", color = Mk.Text, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    pv.errors.forEach { Banner("${it.ticker}: ${it.error}", Mk.Danger) }
                    (pv.warnings + pv.previews.flatMap { it.warnings }.distinct()).forEach { Banner(it, Mk.Amber) }
                }
            }
            val ready = preview?.takeIf { it.previews.isNotEmpty() && result == null }
            if (ready == null) BigButton("Done", onClick = onClose)
            ready?.let { pv ->
                DeckPanel(Modifier.fillMaxWidth(), strong = true) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Hud("Confirm with fingerprint or PIN", color = Mk.Cyan)
                        Spacer(Modifier.height(12.dp))
                        Box(
                            Modifier.size(80.dp).clip(CircleShape).background(Mk.Cyan.copy(alpha = 0.12f)).border(2.dp, Mk.Cyan, CircleShape)
                                .clickable(enabled = !sending) {
                                    confirmUser("Send ${pv.previews.size} orders", "Buys ${cash(pv.buyTotal, pv.currency)} · sells ${cash(pv.sellTotal, pv.currency)}") { ok, why ->
                                        if (!ok) { why?.let { err = it }; return@confirmUser }
                                        sending = true
                                        scope.launch { runCatching { m.confirmBatch(pv.batchId) }.onSuccess { result = it }.onFailure { err = it.message }; sending = false }
                                    }
                                }.semantics { contentDescription = "Confirm all orders with fingerprint or PIN" },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (sending) CircularProgressIndicator(color = Mk.Cyan, strokeWidth = 2.dp, modifier = Modifier.size(32.dp))
                            else Icon(Icons.Filled.Fingerprint, null, tint = Mk.Cyan, modifier = Modifier.size(44.dp))
                        }
                        Text("One check for all ${pv.previews.size} orders", color = Mk.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}
