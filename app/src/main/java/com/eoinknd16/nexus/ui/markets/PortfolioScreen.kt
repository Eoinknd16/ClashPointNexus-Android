package com.eoinknd16.nexus.ui.markets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eoinknd16.nexus.markets.OpenOrder
import com.eoinknd16.nexus.markets.PortfolioPosition
import com.eoinknd16.nexus.ui.appContainer
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Portfolio: your real Trading 212 account first (value, positions, open orders), with Paper one tap away. */
@Composable
internal fun PortfolioTab(reload: Int, onTicker: (String) -> Unit, onGroup: (Long) -> Unit) {
    var kind by remember { mutableStateOf("real") }
    Column {
        Segmented(listOf("real" to "Real · Trading 212", "paper" to "Paper"), kind, Modifier.padding(horizontal = 16.dp).padding(bottom = 6.dp)) { kind = it }
        if (kind == "paper") PaperAccountTab(reload, onTicker, onGroup) else RealPortfolio(reload, onTicker)
    }
}

@Composable
private fun RealPortfolio(reload: Int, onTicker: (String) -> Unit) {
    val m = appContainer().markets
    var bump by remember { mutableIntStateOf(0) }
    val (p, err, busy) = loader("real-pf:$reload:$bump") { m.portfolio("real") }
    val (o, oErr, _) = loader("real-orders:$reload:$bump") { m.orders() }
    val (spy, _, _) = loader("spy-candles") { closesByDay(m.phoneCandles("SPY", "5y")) }
    var sort by remember { mutableStateOf("value") }
    LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (p == null && busy) item { Loading() }
        err?.let { if (p == null) item { ErrorText(it) } }
        p?.error?.let { item { Banner(it, Mk.Amber) } }
        p?.takeIf { it.error == null }?.let { pf ->
            val cur = pf.currency
            item {
                DeckPanel(Modifier.fillMaxWidth(), strong = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Hud("Account value", Modifier.weight(1f))
                        Tag("Real · T212", Mk.Cyan)
                    }
                    Spacer(Modifier.height(6.dp))
                    Heading(cash(pf.totalValue, cur), size = 38.sp)
                    Text("${signedCash(pf.unrealizedPl, cur)} open P/L" + (pf.totalReturnPct?.let { " · ${pct(it)} all time" } ?: ""),
                        color = pctColor(pf.unrealizedPl), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    CompareChart(
                        listOfNotNull(ChartLine("Account", Mk.Cyan, pf.history.map { it.day to it.value }),
                            spy?.let { ChartLine("S&P", Mk.Amber, it, dashed = true) }),
                        emptyList(), cur, pctView = false, showMarkers = false, height = 130,
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatBox("Cash", cash(pf.cash, cur), Modifier.weight(1f))
                    StatBox("Invested", cash(pf.investedValue, cur), Modifier.weight(1f))
                }
            }
            item { OpenOrdersCard(o?.open, o?.error ?: oErr, onTicker, onChanged = { bump++ }, enabled = o?.enabled == true) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Hud("Positions · ${pf.positions.size}", Modifier.weight(1f))
                    Segmented(listOf("value" to "Value", "pl" to "P/L %", "az" to "A–Z"), sort) { sort = it }
                }
            }
            if (pf.positions.isEmpty()) item { Text("No open positions on Trading 212.", color = Mk.Muted, fontSize = 13.sp) }
            val sorted = when (sort) {
                "pl" -> pf.positions.sortedByDescending { it.profitLossPct ?: -999.0 }
                "az" -> pf.positions.sortedBy { it.ticker }
                else -> pf.positions.sortedByDescending { it.value ?: 0.0 }
            }
            items(sorted, key = { "pos-" + it.ticker }) { ps -> PositionRow(ps, cur, pf.totalValue) { onTicker(ps.ticker) } }
        }
    }
}

@Composable
private fun PositionRow(ps: PortfolioPosition, cur: String?, total: Double?, onClick: () -> Unit) {
    DeckPanel(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Heading(ps.ticker, size = 16.sp)
                Text(ps.name ?: "", color = Mk.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(cash(ps.value, cur), color = Mk.Text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text("${signedCash(ps.profitLoss, cur)} (${pct(ps.profitLossPct)})", color = pctColor(ps.profitLoss), fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row {
            Text(listOfNotNull(ps.quantity?.let { "${qty(it)} sh" }, ps.averagePrice?.let { "avg ${price(it)}" },
                ps.currentPrice?.let { "now ${price(it)}" + (ps.priceCurrency?.let { c -> " $c" } ?: "") }).joinToString(" · "),
                color = Mk.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            if (total != null && total > 0 && ps.value != null) Text("%.1f%% of account".format(ps.value / total * 100), color = Mk.Muted, fontSize = 12.sp)
        }
    }
}

/** Open (pending) orders on Trading 212, including ones placed in the T212 app, with Cancel. */
@Composable
internal fun OpenOrdersCard(orders: List<OpenOrder>?, error: String?, onTicker: (String) -> Unit, onChanged: () -> Unit, enabled: Boolean, title: String = "Open orders") {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    var cancel by remember { mutableStateOf<OpenOrder?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    DeckPanel(Modifier.fillMaxWidth(), accent = Mk.Amber) {
        Hud("$title · ${orders?.size ?: 0}", color = Mk.Amber)
        error?.let { Text(it, color = Mk.Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
        if (orders != null && orders.isEmpty() && error == null) Text("No orders waiting to fill.", color = Mk.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        orders.orEmpty().forEach { o ->
            val sell = (o.side ?: "").uppercase() == "SELL" || (o.quantity ?: 0.0) < 0
            Row(Modifier.fillMaxWidth().clickable { onTicker(o.ticker) }.heightIn(min = 52.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${if (sell) "Sell" else "Buy"} ${o.ticker}", color = if (sell) Mk.Danger else Mk.Cyan, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(listOfNotNull(o.type?.lowercase()?.replace('_', ' '), o.quantity?.let { "${qty(abs(it))} sh" } ?: o.value?.let { cash(it, null) },
                        o.limitPrice?.let { "limit ${price(it)}" }, o.stopPrice?.let { "stop ${price(it)}" }, o.status?.lowercase()?.replace('_', ' '))
                        .joinToString(" · "), color = Mk.Muted, fontSize = 12.sp)
                }
                if (enabled && o.t212Id != null) NexusButton("Cancel", accent = Mk.Danger) { cancel = o }
            }
        }
        if (!enabled && !orders.isNullOrEmpty()) Text("Cancel from here once trading is switched on (TRADING_ENABLED).", color = Mk.Muted, fontSize = 11.sp,
            modifier = Modifier.padding(top = 6.dp))
        msg?.let { Text(it, color = Mk.Amber, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
    }
    cancel?.let { o ->
        AlertDialog(
            onDismissRequest = { cancel = null },
            title = { Text("Cancel this order?") },
            text = { Text("${o.type?.lowercase()?.replace('_', ' ') ?: "Order"} for ${o.ticker}" + (o.quantity?.let { ", ${qty(abs(it))} shares" } ?: "") + ". Trading 212 will cancel it if it hasn't filled yet.") },
            confirmButton = {
                TextButton(onClick = {
                    cancel = null
                    scope.launch { msg = runCatching { m.cancelOrder(o.t212Id!!); "Cancel sent for ${o.ticker}." }.getOrElse { it.message }; onChanged() }
                }) { Text("Cancel order", color = Mk.Danger) }
            },
            dismissButton = { TextButton(onClick = { cancel = null }) { Text("Keep it") } },
        )
    }
}

/** On a stock page: what you hold of it (real and paper) and its open orders. */
@Composable
internal fun YourPositionCard(symbol: String, onChanged: () -> Unit) {
    val m = appContainer().markets
    var bump by remember { mutableIntStateOf(0) }
    val (real, _, _) = loader("pos-real:$symbol:$bump") { m.portfolio("real") }
    val (paper, _, _) = loader("pos-paper:$symbol:$bump") { m.portfolio("paper") }
    val (o, _, _) = loader("pos-orders:$symbol:$bump") { m.orders() }
    val (ex, _, _) = loader("pos-exits:$symbol:$bump") { m.exits() }
    var changed by remember(ex) { mutableStateOf<com.eoinknd16.nexus.markets.ExitCheck?>(null) }
    val check = changed ?: ex
    var selling by remember { mutableStateOf<PaperSale?>(null) }
    val r = real?.positions?.firstOrNull { it.ticker.equals(symbol, true) }
    val pp = paper?.positions?.firstOrNull { it.ticker.equals(symbol, true) }
    val open = o?.open.orEmpty().filter { it.ticker.equals(symbol, true) }
    if (r == null && pp == null && open.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOfNotNull(r?.let { Triple("Your position · real", it, real?.currency) }, pp?.let { Triple("Your position · paper", it, paper?.currency) })
            .forEach { (label, ps, cur) ->
                DeckPanel(Modifier.fillMaxWidth(), accent = if (label.endsWith("paper")) Mk.Magenta else Mk.Cyan, strong = true) {
                    Hud(label, color = if (label.endsWith("paper")) Mk.Magenta else Mk.Cyan)
                    Row(Modifier.padding(top = 8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(cash(ps.value, cur), color = Mk.Text, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            Text("${ps.quantity?.let { qty(it) } ?: "–"} shares · avg ${price(ps.averagePrice)}", color = Mk.Muted, fontSize = 12.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(signedCash(ps.profitLoss, cur), color = pctColor(ps.profitLoss), fontWeight = FontWeight.SemiBold)
                            Text(pct(ps.profitLossPct), color = pctColor(ps.profitLossPct), fontSize = 12.sp)
                        }
                    }
                    if (label.endsWith("paper")) NexusButton("Sell paper shares", Modifier.padding(top = 10.dp), accent = Mk.Danger) {
                        selling = PaperSale(ps.ticker, ps.quantity ?: 0.0, ps.averagePrice, ps.currentPrice, ps.priceCurrency)
                    }
                    if (ps.stop != null || ps.target != null) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ps.stop?.let { Tag("Stop ${price(it)}", Mk.Danger) }
                        ps.target?.let { Tag("Target ${price(it)}", Mk.Lime) }
                    }
                }
                check?.items?.firstOrNull { it.ticker.equals(symbol, true) && (it.kind == "paper") == label.endsWith("paper") }
                    ?.let { e -> ExitCard(e, check.styles, onClick = null) { changed = it } }
            }
        selling?.let { s -> PaperSellDialog(s, onClose = { selling = null }) { selling = null; bump++; onChanged() } }
        if (open.isNotEmpty()) OpenOrdersCard(open, null, {}, onChanged = { bump++; onChanged() }, enabled = o?.enabled == true, title = "Open orders for $symbol")
    }
}
