package com.eoinknd16.nexus.ui.markets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eoinknd16.nexus.markets.Pick
import com.eoinknd16.nexus.markets.Portfolio
import com.eoinknd16.nexus.ui.appContainer
import java.time.LocalDate

/** Sections that open as their own screen from the dashboard. */
internal enum class Section(val label: String, val hint: String) {
    Picks("All picks", "Today's list, settings and track record"),
    Portfolio("Portfolio", "Your T212 account, positions, open orders"),
    Exits("When to sell", "Checks every stock you hold"),
    Paper("Paper account", "Practice money: reset, cash, stats"),
    Groups("Groups", "Baskets of stocks, like pies"),
    Engine("Picks engine", "Full stock scan: timer, force a rescan"),
    Scorecard("Signal scorecard", "Which signals actually work"),
    Risk("Risk rules", "Trade size, limits, market weather"),
    Watch("Watchlist", "Scores and alerts"),
    Orders("Orders", "Open and recent T212 orders"),
    Feed("Signals feed", "Politicians, insiders, funds"),
    Hot("Hot stocks", "Most-bought this week"),
    Journal("My trades", "Paper, real and skipped"),
    Learn("Learn", "What's working for you"),
}

private val RANGES = listOf("1W", "1M", "3M", "1Y", "ALL")

private fun cutoff(range: String): String? = when (range) {
    "1W" -> LocalDate.now().minusWeeks(1); "1M" -> LocalDate.now().minusMonths(1)
    "3M" -> LocalDate.now().minusMonths(3); "1Y" -> LocalDate.now().minusYears(1); else -> null
}?.toString()

@Composable
internal fun Dashboard(reload: Int, onTicker: (String) -> Unit, onSection: (Section) -> Unit) {
    val openPaper = { onSection(Section.Paper) }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item { PortfolioHero(reload, onTicker, openPaper) }
        item { ExitsCard(reload, onTicker) { onSection(Section.Exits) } }
        item { PicksStrip(reload, onTicker) { onSection(Section.Picks) } }
        item { WatchCard(reload, onTicker) { onSection(Section.Watch) } }
        item { SignalsCard(reload, onTicker) { onSection(Section.Feed) } }
        item { SectionGrid(onSection) }
        item { Text(DISCLAIMER, color = Mk.Muted, fontSize = 11.sp) }
    }
}

@Composable
private fun PortfolioHero(reload: Int, onTicker: (String) -> Unit, onPaper: () -> Unit) {
    val m = appContainer().markets
    var kind by rememberSaveable { mutableStateOf("real") }
    var range by rememberSaveable { mutableStateOf("3M") }
    val (p, err, busy) = loader("pf:$kind:$reload") { m.portfolio(kind) }
    DeckPanel(Modifier.fillMaxWidth(), strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Hud("Portfolio", Modifier.weight(1f))
            Segmented(listOf("real" to "Real · T212", "paper" to "Paper"), kind) { kind = it }
        }
        Spacer(Modifier.height(12.dp))
        when {
            p == null && busy -> Loading()
            p == null && err != null -> Text(err, color = Mk.Danger, fontSize = 13.sp)
            p?.error != null -> Text(p.error, color = Mk.Amber, fontSize = 13.sp)
            p != null -> HeroBody(p, range) { range = it }
        }
        if (kind == "paper") Text("Open paper account →", color = Mk.Cyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onPaper).padding(vertical = 10.dp))
    }
}

@Composable
private fun HeroBody(p: Portfolio, range: String, onRange: (String) -> Unit) {
    val cur = p.currency
    val hist = p.history
    val from = cutoff(range)
    val shown = if (from == null) hist else hist.filter { it.day >= from }
    val first = shown.firstOrNull()?.value
    val change = if (first != null && p.totalValue != null) p.totalValue - first else null
    val changePct = if (change != null && first != null && first != 0.0) change / first * 100 else null
    Heading(cash(p.totalValue, cur), size = 40.sp)
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (change != null) Text("${if (change >= 0) "▲" else "▼"} ${signedCash(change, cur)} (${pct(changePct)}) · $range",
            color = pctColor(change), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        p.totalReturnPct?.let { Text("${pct(it)} all time", color = Mk.Muted, fontSize = 13.sp) }
    }
    Spacer(Modifier.height(10.dp))
    if (shown.size >= 2) {
        AreaChart(shown.map { it.value.toFloat() }, if ((change ?: 0.0) >= 0) Mk.Cyan else Mk.Danger, Modifier.fillMaxWidth().height(110.dp))
    } else {
        Box(Modifier.fillMaxWidth().height(70.dp), contentAlignment = Alignment.Center) {
            Text("The chart fills in day by day.", color = Mk.Muted, fontSize = 13.sp)
        }
    }
    Spacer(Modifier.height(10.dp))
    RangeRow(RANGES, range, onRange)
    Spacer(Modifier.height(12.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Mk.Line))
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth()) {
        MiniStat("Cash", cash(p.cash, cur, 0), Modifier.weight(1f))
        MiniStat("Invested", cash(p.investedValue, cur, 0), Modifier.weight(1f))
        MiniStat("Open P/L", signedCash(p.unrealizedPl, cur, 0), Modifier.weight(1f), pctColor(p.unrealizedPl))
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier, color: androidx.compose.ui.graphics.Color = Mk.Text) {
    Column(modifier) {
        Hud(label, size = 10.sp)
        Text(value, color = color, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun SectionTitle(hud: String, title: String?, action: String?, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Hud(hud)
            title?.let { Heading(it, size = 19.sp, weight = FontWeight.SemiBold) }
        }
        action?.let {
            Text(it, color = Mk.Cyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).padding(horizontal = 6.dp, vertical = 10.dp))
        }
    }
}

@Composable
private fun PicksStrip(reload: Int, onTicker: (String) -> Unit, onAll: () -> Unit) {
    val m = appContainer().markets
    var bump by remember { mutableIntStateOf(0) }
    val (r, err, busy) = loader("picks:$reload:$bump") { m.loadPicks(track = false) }
    val today = r?.today
    val n = today?.picks?.size ?: 0
    LaunchedEffect(today?.picks?.map { it.ticker }) { today?.picks?.map { it.ticker }?.let { if (it.isNotEmpty()) m.prefetch(it) } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(
            "Today's picks" + (today?.styleLabel?.let { " · $it" } ?: ""),
            when { today == null -> null; n == 0 -> "Nothing cleared every check today"; n == 1 -> "1 cleared every check"; else -> "$n cleared every check" },
            "All picks", onAll,
        )
        if (r?.progress?.running == true) PicksRebuildBar(r.progress) { bump++ }
        when {
            r == null && busy -> Loading()
            r == null && err != null -> Text(err, color = Mk.Danger, fontSize = 13.sp)
            today?.pending == true && n == 0 -> Text("Today's list is still being built.", color = Mk.Muted, fontSize = 13.sp)
            n == 0 -> Text("No stock scored high enough today. That's normal: the bar is high on purpose.", color = Mk.Muted, fontSize = 13.sp)
            else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(today!!.picks, key = { it.ticker }) { p -> PickCard(p) { onTicker(p.ticker) } }
            }
        }
    }
}

@Composable
private fun PickCard(p: Pick, onClick: () -> Unit) {
    DeckPanel(Modifier.width(260.dp), accent = scoreColor(p.score), strong = p.score >= 75, padding = PaddingValues(14.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScoreRing(p.score)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Heading(p.ticker, size = 20.sp)
                Text(p.name.orEmpty(), color = Mk.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(price(p.price), color = Mk.Text, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        Text(p.reasons.firstOrNull()?.substringAfter(" · ") ?: p.verdict, color = Mk.Text.copy(alpha = 0.85f), fontSize = 13.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.heightIn(min = 36.dp))
        p.plan?.let { pl ->
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pl.stop?.let { Tag("Stop ${price(it)}", Mk.Danger) }
                pl.target?.let { Tag("Target ${price(it)}", Mk.Lime) }
            }
        }
    }
}

@Composable
private fun WatchCard(reload: Int, onTicker: (String) -> Unit, onManage: () -> Unit) {
    val m = appContainer().markets
    val (w, err, busy) = loader("watch:$reload") { m.watchlist() }
    val (q, _, _) = loader("wq:$reload") { m.loadQuotes(emptyList(), holdings = false, watch = true) }
    val quotes = remember(q) { q.orEmpty().associateBy { it.symbol.uppercase() } }
    LaunchedEffect(w?.items?.map { it.ticker }) { w?.items?.take(5)?.map { it.ticker }?.let { if (it.isNotEmpty()) m.prefetch(it) } }
    DeckPanel(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        SectionTitle("Watchlist", null, "Manage", onManage)
        when {
            w == null && busy -> Loading()
            w == null && err != null -> Text(err, color = Mk.Danger, fontSize = 13.sp)
            w != null && w.items.isEmpty() -> Text("Tap Watch on any stock page to follow it here.", color = Mk.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
            w != null -> {
                w.items.take(5).forEach { wi ->
                    val qt = quotes[wi.ticker.uppercase()]
                    val day = qt?.changePct ?: wi.dayPct
                    Row(
                        Modifier.fillMaxWidth().clickable { onTicker(wi.ticker) }.heightIn(min = 48.dp).padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Heading(wi.ticker, size = 15.sp, modifier = Modifier.width(68.dp))
                        if ((qt?.spark?.size ?: 0) > 1) MiniSpark(qt!!.spark, Modifier.width(70.dp).height(24.dp)) else Spacer(Modifier.width(70.dp))
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text(price(qt?.price ?: wi.price), color = Mk.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(pct(day), color = pctColor(day), fontSize = 12.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        wi.score?.let { ScorePill(it) } ?: Spacer(Modifier.width(32.dp))
                    }
                }
                val alert = w.items.flatMap { i -> i.alerts }.maxByOrNull { it.at }
                alert?.let { a ->
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Filled.Warning, null, tint = Mk.Amber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("${a.ticker}: ${a.text}", color = Mk.Amber, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalsCard(reload: Int, onTicker: (String) -> Unit, onFeed: () -> Unit) {
    val m = appContainer().markets
    val (f, err, busy) = loader("sig:$reload") { m.feed(minScore = 50, limit = 3) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("Latest signals", null, "Full feed", onFeed)
        when {
            f == null && busy -> Loading()
            f == null && err != null -> Text(err, color = Mk.Danger, fontSize = 13.sp)
            f != null && f.items.isEmpty() -> Text("No strong signals this week.", color = Mk.Muted, fontSize = 13.sp)
            f != null -> f.items.forEach { e ->
                DeckPanel(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    onClick = e.ticker?.let { t -> { onTicker(t) } }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ScorePill(e.score)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.title, color = Mk.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(com.eoinknd16.nexus.markets.SOURCE_LABELS[e.source], e.disclosedOn?.let { "disclosed $it" }).joinToString(" · "),
                                color = Mk.Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionGrid(onSection: (Section) -> Unit) {
    val items = listOf(Section.Portfolio, Section.Exits, Section.Paper, Section.Groups, Section.Orders, Section.Journal, Section.Engine, Section.Scorecard, Section.Risk, Section.Hot, Section.Learn)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { s ->
                    DeckPanel(Modifier.weight(1f).heightIn(min = 72.dp), padding = PaddingValues(14.dp), onClick = { onSection(s) }) {
                        Hud(s.label, size = 10.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(s.hint, color = Mk.Text, fontSize = 13.sp, maxLines = 2)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

