package com.eoinknd16.nexus.ui.markets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eoinknd16.nexus.markets.ExitCheck
import com.eoinknd16.nexus.markets.ExitItem
import com.eoinknd16.nexus.ui.appContainer
import kotlinx.coroutines.launch

internal fun exitColor(action: String): Color = when (action) {
    "sell" -> Mk.Danger
    "profit" -> Mk.Lime
    "watch" -> Mk.Amber
    else -> Mk.Muted
}

private fun levelText(v: Double?, from: String): String = when {
    v == null -> "none"
    from == "auto" -> "${price(v)} (auto)"
    from == "t212" -> "${price(v)} (T212 order)"
    else -> price(v)
}

/** When to sell: every stock you hold, judged against the plan for its kind of trade. */
@Composable
internal fun ExitsTab(reload: Int, onTicker: (String) -> Unit) {
    val m = appContainer().markets
    val (loaded, err, busy) = loader("exits:$reload") { m.exits() }
    var changed by remember(loaded) { mutableStateOf<ExitCheck?>(null) }
    val r = changed ?: loaded
    var kind by remember { mutableStateOf("all") }
    LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (r == null && busy) item { Loading() }
        err?.let { if (r == null) item { ErrorText(it) } }
        r?.let { x ->
            items(x.errors) { Banner(it, Mk.Amber) }
            if (x.items.any { it.kind == "real" } && x.items.any { it.kind == "paper" }) item {
                Segmented(listOf("all" to "All", "real" to "Real", "paper" to "Paper"), kind) { kind = it }
            }
            val shown = x.items.filter { kind == "all" || it.kind == kind }
            if (x.items.isEmpty()) item {
                Text("You don't hold any stocks yet. Once you do, real or paper, each one is checked here every 15 minutes.", color = Mk.Muted, fontSize = 13.sp)
            }
            items(shown, key = { it.kind + it.ticker }) { it2 -> ExitCard(it2, x.styles, onClick = { onTicker(it2.ticker) }) { changed = it } }
            item {
                Text("These are rules of thumb, not advice, and nothing is sold on Trading 212 for you. Alerts can reach your phone late, so keep a stop-loss order on real trades.",
                    color = Mk.Muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
internal fun ExitCard(e: ExitItem, styles: Map<String, String>, onClick: (() -> Unit)?, onChanged: (ExitCheck) -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    var edit by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var selling by remember { mutableStateOf(false) }
    val col = if (e.kept) Mk.Muted else exitColor(e.action)
    DeckPanel(Modifier.fillMaxWidth(), accent = if (e.action == "hold" || e.kept) Mk.Cyan else col, strong = e.urgent, padding = PaddingValues(14.dp)) {
        Row(
            Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                if (onClick != null) Heading(e.ticker, size = 18.sp) else Hud("When to sell")
                Text(listOfNotNull(if (e.kind == "paper") "Paper" else "Real", e.styleLabel.substringBefore(" ("), e.days?.let { if (it == 1) "1 day" else "$it days" })
                    .joinToString(" · "), color = Mk.Muted, fontSize = 12.sp)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Tag(if (e.kept) "Keeping" else e.label, col)
                Text(pct(e.returnPct), color = pctColor(e.returnPct), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (e.reasons.isEmpty()) Text("Nothing says sell right now.", color = Mk.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        e.reasons.forEach { r ->
            Row(Modifier.padding(top = 8.dp)) {
                Box(Modifier.padding(top = 6.dp).size(7.dp).clip(CircleShape).background(if (r.weight >= 100) col else if (r.weight >= 30) Mk.Amber else Mk.Muted))
                Spacer(Modifier.width(10.dp))
                Text(r.text, color = Mk.Text, fontSize = 13.sp)
            }
        }
        Text("Now ${price(e.price)} · stop ${levelText(e.stop, e.stopFrom)} · target ${levelText(e.target, e.targetFrom)}", color = Mk.Muted, fontSize = 12.sp,
            modifier = Modifier.padding(top = 10.dp))
        if (e.autoSell.isNotEmpty()) Text("Sells itself at the ${e.autoSell.joinToString(" or ")}.", color = Mk.Muted, fontSize = 12.sp)
        if (e.kept) Text("You chose to keep holding. A new reason will still alert you.", color = Mk.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        msg?.let { Text(it, color = Mk.Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
        Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (e.kind == "paper" && (e.quantity ?: 0.0) > 0) NexusButton("Sell", accent = Mk.Danger) { selling = true }
            if (!e.kept && e.action in setOf("sell", "profit", "watch")) NexusButton("Keep holding", enabled = !busy) {
                busy = true
                scope.launch { runCatching { m.keepHolding(e.kind, e.ticker) }.onSuccess { msg = null; onChanged(it) }.onFailure { msg = it.message }; busy = false }
            }
            NexusButton("Change plan", accent = Mk.Muted) { edit = true }
        }
    }
    if (selling) PaperSellDialog(PaperSale(e.ticker, e.quantity ?: 0.0, e.averagePrice, e.price, e.currency), onClose = { selling = false }) {
        selling = false
        scope.launch { runCatching { m.exits() }.onSuccess(onChanged) }
    }
    if (edit) ExitPlanDialog(e, styles, onClose = { edit = false }) { edit = false; onChanged(it) }
}

@Composable
private fun ExitPlanDialog(e: ExitItem, styles: Map<String, String>, onClose: () -> Unit, onSaved: (ExitCheck) -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    val stop0 = remember { e.stop?.let { "%.2f".format(java.util.Locale.US, it) }.orEmpty() }
    val target0 = remember { e.target?.let { "%.2f".format(java.util.Locale.US, it) }.orEmpty() }
    var style by remember { mutableStateOf(e.style) }
    var stop by remember { mutableStateOf(stop0) }
    var target by remember { mutableStateOf(target0) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun send(automatic: Boolean) {
        // Only what was changed is sent, so automatic levels stay automatic when just the style changes.
        fun level(text: String): Double? = if (text.isBlank()) 0.0 else text.replace(",", ".").toDoubleOrNull()
        val s = level(stop); val t = level(target)
        if (!automatic && (s == null || t == null)) { err = "Enter a price, or leave it empty for none."; return }
        busy = true
        scope.launch {
            runCatching {
                if (automatic) m.setExitPlan(e.kind, e.ticker, style, stop = null, target = null, setStop = true, setTarget = true)
                else m.setExitPlan(e.kind, e.ticker, style, s, t, setStop = stop != stop0, setTarget = target != target0)
            }.onSuccess(onSaved).onFailure { err = it.message }
            busy = false
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Plan for ${e.ticker}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("What kind of trade is it?", color = Mk.Muted, fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    styles.forEach { (k, l) -> Chip(l.substringBefore(" ("), style == k) { style = k } }
                }
                if (e.styleFrom == "pick") Text("Set from the list it was picked on.", color = Mk.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                Text("Stop: alert at or below", color = Mk.Muted, fontSize = 12.sp)
                MoneyField(stop, { stop = it }, "Stop price")
                Spacer(Modifier.height(8.dp))
                Text("Target: alert at or above", color = Mk.Muted, fontSize = 12.sp)
                MoneyField(target, { target = it }, "Target price")
                Text("In ${e.currency ?: "the stock's currency"}. Leave one empty for none. " +
                    if (e.kind == "real") "This only changes your alerts, not orders on Trading 212." else "Paper trades can sell themselves at these prices (Paper account, Account settings).",
                    color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                Text("Use automatic stop and target", color = Mk.Cyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = !busy) { send(true) }.padding(vertical = 12.dp))
                err?.let { Text(it, color = Mk.Danger, fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton(onClick = { send(false) }, enabled = !busy) { Text("Save") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

/** Dashboard: the positions that need a look, or one line saying none do. Hidden when you hold nothing. */
@Composable
internal fun ExitsCard(reload: Int, onTicker: (String) -> Unit, onAll: () -> Unit) {
    val m = appContainer().markets
    val (r, _, _) = loader("exits-card:$reload") { m.exits() }
    val all = r?.items.orEmpty()
    if (all.isEmpty()) return
    val need = all.filter { !it.kept && it.action != "hold" }
    DeckPanel(Modifier.fillMaxWidth(), accent = if (need.any { it.urgent }) exitColor(need.first { it.urgent }.action) else Mk.Cyan, strong = need.any { it.urgent },
        padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Hud("When to sell", Modifier.weight(1f))
            Text("All positions", color = Mk.Cyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAll).padding(horizontal = 6.dp, vertical = 10.dp))
        }
        if (need.isEmpty()) Text(if (all.size == 1) "1 position checked, no reason to sell." else "${all.size} positions checked, no reason to sell.", color = Mk.Muted, fontSize = 13.sp)
        need.take(4).forEach { e ->
            Row(Modifier.fillMaxWidth().clickable { onTicker(e.ticker) }.heightIn(min = 52.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Heading(e.ticker + if (e.kind == "paper") " · paper" else "", size = 15.sp)
                    e.reasons.firstOrNull()?.let { Text(it.text, color = Mk.Muted, fontSize = 12.sp, maxLines = 2) }
                }
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Tag(e.label, exitColor(e.action))
                    Text(pct(e.returnPct), color = pctColor(e.returnPct), fontSize = 12.sp)
                }
            }
        }
    }
}
