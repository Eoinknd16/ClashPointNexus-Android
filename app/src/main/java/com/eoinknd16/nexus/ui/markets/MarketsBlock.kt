package com.eoinknd16.nexus.ui.markets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eoinknd16.nexus.look.HomeBlock
import com.eoinknd16.nexus.look.LookState
import com.eoinknd16.nexus.markets.SOURCE_LABELS
import com.eoinknd16.nexus.ui.LocalNav
import com.eoinknd16.nexus.ui.Routes
import com.eoinknd16.nexus.ui.appContainer
import com.eoinknd16.nexus.ui.fx.HudLabel
import com.eoinknd16.nexus.ui.fx.holoPanel
import com.eoinknd16.nexus.ui.theme.Nx

/** Home block: the strongest recent signals, tap through to Markets. */
@Composable
fun MarketsBlockView(block: HomeBlock.Markets) {
    val c = appContainer()
    val nav = LocalNav.current
    val prefs by c.markets.prefs.state.collectAsStateWithLifecycle()
    val summary by c.markets.summary.collectAsStateWithLifecycle()
    val error by c.markets.error.collectAsStateWithLifecycle()
    val quotes by c.markets.quotes.collectAsStateWithLifecycle()
    val picks by c.markets.picks.collectAsStateWithLifecycle()
    LaunchedEffect(prefs.serverUrl, prefs.token, block.showPicks) {
        if (prefs.ready && block.showPicks && picks == null) runCatching { c.markets.loadPicks(track = false) }
    }
    LaunchedEffect(prefs.serverUrl, prefs.token) {
        if (prefs.ready && summary == null) runCatching { c.markets.loadSummary() }.onFailure { c.markets.error.value = it.message }
    }
    val symbols = block.watchlist.split(',', ' ').map { it.trim().uppercase() }.filter { it.isNotBlank() }
    // Prices: refresh every 5 minutes while the home screen is showing.
    LaunchedEffect(prefs.serverUrl, prefs.token, block.watchlist, block.includeHoldings, block.includeWatchlist, block.showWatchlist) {
        if (!prefs.ready || !block.showWatchlist) return@LaunchedEffect
        while (true) {
            runCatching { c.markets.loadQuotes(symbols, block.includeHoldings, block.includeWatchlist) }
            kotlinx.coroutines.delay(5 * 60_000L)
        }
    }
    val open = { nav.navigate(Routes.MARKETS) }
    val openStock = { sym: String -> c.markets.openTicker.value = sym; nav.navigate(Routes.MARKETS) }
    val inner: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().clickable { open() }) {
            if (LookState.look.home.showHeadings && block.title.isNotBlank()) {
                HudLabel(block.title)
                Spacer(Modifier.height(8.dp))
            }
            val todays = picks?.today?.picks.orEmpty()
            if (prefs.ready && block.showPicks && todays.isNotEmpty()) {
                Text("Today's picks", color = Nx.Muted, fontSize = 12.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    todays.forEach { pk -> Chip("${pk.ticker} ${pk.score}", true, scoreColor(pk.score)) { openStock(pk.ticker) } }
                }
                Spacer(Modifier.height(6.dp))
            }
            if (prefs.ready && block.showWatchlist && quotes.isNotEmpty()) {
                quotes.forEach { q ->
                    Row(Modifier.fillMaxWidth().clickable { openStock(q.symbol) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(q.symbol, color = Nx.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(64.dp), maxLines = 1)
                        MiniSpark(q.spark, Modifier.weight(1f).height(26.dp).padding(horizontal = 8.dp))
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(84.dp)) {
                            Text(price(q.price), color = Nx.Text, fontSize = 14.sp)
                            Text(pct(q.changePct), color = pctColor(q.changePct), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (block.showSignals) Spacer(Modifier.height(8.dp))
            }
            val s = summary
            if (block.showSignals || !prefs.ready) when {
                !prefs.ready -> Text("Tap to connect your NexusMarkets server", color = Nx.Muted, fontSize = 14.sp)
                s == null && error != null -> Text(error ?: "", color = Nx.Danger, fontSize = 13.sp)
                s == null -> Text("Loading signals…", color = Nx.Muted, fontSize = 14.sp)
                s.top.isEmpty() -> Text("No signals yet this week", color = Nx.Muted, fontSize = 14.sp)
                else -> {
                    s.top.take(block.maxItems).forEach { e ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            ScorePill(e.score)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.title, color = Nx.Text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(SOURCE_LABELS[e.source], e.disclosedOn, e.t212?.takeIf { it.available }?.let { "on T212" }).joinToString(" · "),
                                    color = Nx.Muted, fontSize = 11.sp,
                                )
                            }
                            if (block.showPerf) e.sinceDisclosed?.changePct?.let {
                                Spacer(Modifier.width(6.dp))
                                Text(pct(it), color = pctColor(it), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (block.showHot && s.hot.any { it.sources > 1 }) {
                        // tap a hot ticker to open its page
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Hot:", color = Nx.Muted, fontSize = 12.sp)
                            s.hot.filter { it.sources > 1 }.forEach { h -> Chip(h.ticker, true, Nx.Magenta) { openStock(h.ticker) } }
                        }
                    }
                }
            }
        }
    }
    if (block.framed) Box(Modifier.fillMaxWidth().holoPanel().padding(14.dp)) { inner() } else inner()
}
