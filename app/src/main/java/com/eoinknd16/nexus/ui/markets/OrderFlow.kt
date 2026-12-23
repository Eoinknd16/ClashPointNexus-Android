package com.eoinknd16.nexus.ui.markets

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eoinknd16.nexus.markets.OrderIn
import com.eoinknd16.nexus.markets.OrderPreview
import com.eoinknd16.nexus.markets.OrderResult
import com.eoinknd16.nexus.markets.OrdersStatus
import com.eoinknd16.nexus.ui.appContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the stock page knows when you tap Buy or Sell. */
data class OrderStart(
    val symbol: String,
    val side: String,
    val price: Double?,
    val currency: String?,
    /** Suggested stop-loss (the pick's plan, else 8% below). */
    val stop: Double?,
    val target: Double? = null,
    val thingsToKnow: List<String> = emptyList(),
    /** Pick style when it came from a pick (high-risk bets get a smaller size). */
    val style: String? = null,
)

private enum class Step { Ticket, Review, Sending, Done }

@Composable
fun OrderFlow(start: OrderStart, onClose: () -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    val confirmUser = rememberConfirmUser()

    var side by remember { mutableStateOf(start.side) }
    var unit by remember { mutableStateOf("value") }
    var amount by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("market") }
    var limit by remember { mutableStateOf(start.price?.let { "%.2f".format(it) }.orEmpty()) }
    var useStop by remember { mutableStateOf(start.stop != null) }
    var stop by remember { mutableStateOf(start.stop?.let { "%.2f".format(it) }.orEmpty()) }
    var step by remember { mutableStateOf(Step.Ticket) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<OrderPreview?>(null) }
    var result by remember { mutableStateOf<OrderResult?>(null) }
    var previewAt by remember { mutableLongStateOf(0L) }
    val (status, statusErr, _) = loader("ostatus") { m.ordersStatus() }
    // How many shares you hold on T212, for the All / Half / Quarter buttons when selling.
    val (held, _, _) = loader("held:${start.symbol}") {
        m.portfolio("real").positions.firstOrNull { it.ticker.equals(start.symbol, true) }?.quantity
    }

    fun review() {
        error = null
        val amt = amount.replace(",", ".").toDoubleOrNull()
        if (amt == null || amt <= 0) { error = "Enter an amount."; return }
        val lp = limit.replace(",", ".").toDoubleOrNull()
        if (type != "market" && (lp == null || lp <= 0)) { error = "Enter a ${if (type == "limit") "limit" else "stop"} price."; return }
        val sl = if (side == "buy" && useStop) stop.replace(",", ".").toDoubleOrNull() else null
        if (side == "buy" && useStop && sl == null) { error = "Enter a stop-loss price, or switch it off."; return }
        busy = true
        scope.launch {
            runCatching {
                m.previewOrder(OrderIn(
                    ticker = start.symbol, side = side, type = type, amount = amt, amountKind = unit,
                    limitPrice = lp.takeIf { type == "limit" }, stopPrice = lp.takeIf { type == "stop" }, stopLoss = sl,
                    goodTillCancel = type != "market", thingsToKnow = start.thingsToKnow.take(3),
                ))
            }.onSuccess { preview = it; previewAt = System.currentTimeMillis(); step = Step.Review }
                .onFailure { error = it.message }
            busy = false
        }
    }

    fun send() {
        val p = preview ?: return
        if (System.currentTimeMillis() - previewAt > (p.expiresIn - 5) * 1000L) {
            error = "Prices may have moved: review the order again."; step = Step.Ticket; return
        }
        val what = "${if (p.side == "buy") "Buy" else "Sell"} ${qty(p.quantity)} ${p.ticker}"
        confirmUser(what, "≈ ${cash(p.estValueAccount, p.accountCurrency)} on Trading 212") { ok, why ->
            if (!ok) { why?.let { error = it }; return@confirmUser }
            step = Step.Sending; error = null
            scope.launch {
                runCatching { m.confirmOrder(p.previewId) }
                    .onSuccess { result = it; step = Step.Done }
                    .onFailure { error = it.message; step = Step.Review }
            }
        }
    }

    androidx.activity.compose.BackHandler {
        when (step) { Step.Review -> { step = Step.Ticket; error = null }; Step.Sending -> Unit; else -> onClose() }
    }
    MarketsBackdrop {
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            when (step) {
                Step.Ticket -> Ticket(
                    start, held, status, statusErr, side, { side = it }, unit, { unit = it; amount = "" }, amount, { amount = it },
                    type, { type = it }, limit, { limit = it }, useStop, { useStop = it }, stop, { stop = it },
                    busy, error, onClose, ::review,
                )
                Step.Review, Step.Sending -> preview?.let { p ->
                    Review(p, previewAt, step == Step.Sending, error, onBack = { step = Step.Ticket; error = null }, onConfirm = ::send)
                }
                Step.Done -> result?.let { Done(it, onClose) }
            }
        }
    }
}

internal fun qty(q: Double): String = if (q % 1.0 == 0.0) q.toLong().toString() else "%.6f".format(q).trimEnd('0').trimEnd('.')

@Composable
private fun TopBar(hud: String, title: String, right: String?, rightColor: Color = Mk.Text, back: Boolean = false, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Mk.PanelSolid).border(1.dp, Mk.Line, RoundedCornerShape(12.dp))
                .clickable(onClick = onBack).semantics { contentDescription = if (back) "Back" else "Close" },
            contentAlignment = Alignment.Center,
        ) { Icon(if (back) Icons.AutoMirrored.Filled.ArrowBack else Icons.Filled.Close, null, tint = Mk.Cyan) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Hud(hud); Heading(title, size = 22.sp) }
        right?.let { Text(it, color = rightColor, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun Ticket(
    s: OrderStart, held: Double?, status: OrdersStatus?, statusErr: String?,
    side: String, onSide: (String) -> Unit, unit: String, onUnit: (String) -> Unit, amount: String, onAmount: (String) -> Unit,
    type: String, onType: (String) -> Unit, limit: String, onLimit: (String) -> Unit,
    useStop: Boolean, onUseStop: (Boolean) -> Unit, stop: String, onStop: (String) -> Unit,
    busy: Boolean, error: String?, onClose: () -> Unit, onReview: () -> Unit,
) {
    val demo = status?.env == "demo"
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TopBar(if (demo) "New order · T212 practice" else "New order · real money",
                "${if (side == "buy") "Buy" else "Sell"} ${s.symbol}", price(s.price), onBack = onClose)
            if (status != null && !status.enabled) Banner(
                if (!status.hasKey) "Add your Trading 212 key on the server to trade from here."
                else "Trading is switched off on the server. Set TRADING_ENABLED=true in its .env and restart it.", Mk.Amber)
            statusErr?.let { Banner("Couldn't reach the server: $it", Mk.Danger) }

            Segmented(listOf("buy" to "Buy", "sell" to "Sell"), side, Modifier.fillMaxWidth()) { onSide(it) }
            if (side == "buy") SizeHint(s, if (useStop) stop.replace(",", ".").toDoubleOrNull() else null) { v -> onUnit("value"); onAmount("%.2f".format(java.util.Locale.US, v)) }

            DeckPanel(Modifier.fillMaxWidth(), strong = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Hud("Amount", Modifier.weight(1f))
                    Segmented(listOf("value" to "€ / money", "shares" to "Shares"), unit) { onUnit(it) }
                }
                Spacer(Modifier.height(8.dp))
                BasicTextField(
                    amount, { v -> onAmount(v.filter { it.isDigit() || it == '.' || it == ',' }.take(12)) },
                    singleLine = true,
                    textStyle = TextStyle(color = Mk.Text, fontSize = 38.sp, fontWeight = FontWeight.Bold),
                    cursorBrush = SolidColor(Mk.Cyan),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Amount" },
                    decorationBox = { inner ->
                        Column {
                            Box { if (amount.isEmpty()) Text(if (unit == "value") "0.00" else "0", color = Mk.Muted, fontSize = 38.sp, fontWeight = FontWeight.Bold); inner() }
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.fillMaxWidth().height(2.dp).background(Mk.Cyan))
                        }
                    },
                )
                if (side == "sell" && held != null && held > 0) {
                    Spacer(Modifier.height(10.dp))
                    Text("You hold ${qty(held)} shares", color = Mk.Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("All" to 1.0, "Half" to 0.5, "Quarter" to 0.25).forEach { (l, f) ->
                            val v = qty(Math.floor(held * f * 1000) / 1000)
                            QuickBtn(l, unit == "shares" && amount == v, Modifier.weight(1f)) { onUnit("shares"); onAmount(v) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val amt = amount.replace(",", ".").toDoubleOrNull()
                val hint = when {
                    amt == null || s.price == null -> "Your T212 account currency. Shares are worked out for you."
                    unit == "shares" -> "≈ ${cash(amt * s.price, s.currency)} at today's price"
                    else -> "Converted at today's rate; shares are rounded down"
                }
                Text(hint, color = Mk.Muted, fontSize = 13.sp)
                if (unit == "value") {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("100", "250", "500", "1000").forEach { v ->
                            QuickBtn(if (v == "1000") "1k" else v, amount == v, Modifier.weight(1f)) { onAmount(v) }
                        }
                    }
                }
            }

            DeckPanel(Modifier.fillMaxWidth()) {
                Hud("Order type")
                Spacer(Modifier.height(8.dp))
                val types = buildList {
                    add(Triple("market", "Market", "Fills now at the live price"))
                    add(Triple("limit", "Limit", "Only at your price or better"))
                    if (side == "sell") add(Triple("stop", "Stop", "Sells if it falls to your price"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    types.forEach { (k, l, h) -> TypeBtn(l, h, type == k, Modifier.weight(1f)) { onType(k) } }
                }
                if (type != "market") {
                    Spacer(Modifier.height(10.dp))
                    PriceField(if (type == "limit") "Limit price" else "Stop price", limit, onLimit)
                    Text("Stays open until it fills or you cancel it in Orders.", color = Mk.Muted, fontSize = 12.sp)
                }
            }

            if (side == "buy") DeckPanel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Add a stop-loss", color = Mk.Text, fontWeight = FontWeight.SemiBold)
                        Text("Sells automatically if it falls to this price", color = Mk.Muted, fontSize = 12.sp)
                    }
                    Switch(useStop, onUseStop, colors = SwitchDefaults.colors(checkedTrackColor = Mk.Cyan, checkedThumbColor = Mk.Void))
                }
                if (useStop) {
                    Spacer(Modifier.height(8.dp))
                    PriceField("Stop-loss price", stop, onStop)
                    val sl = stop.replace(",", ".").toDoubleOrNull()
                    val amt = amount.replace(",", ".").toDoubleOrNull()
                    if (sl != null && s.price != null && s.price > 0) {
                        val lossPct = (1 - sl / s.price) * 100
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Tag("−%.1f%%".format(lossPct) + (if (amt != null && unit == "value") " ≈ ${cash(amt * lossPct / 100, "EUR", 0)}" else ""), Mk.Danger)
                            s.target?.let { Tag("Target ${price(it)}", Mk.Lime) }
                        }
                    }
                }
            }
            error?.let { Banner(it, Mk.Danger) }
        }
        Spacer(Modifier.height(10.dp))
        BigButton(if (busy) "Checking…" else "Review order", enabled = !busy && status?.enabled != false, onClick = onReview)
        Text("Nothing is sent until you confirm on the next screen.", color = Mk.Muted, fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun Review(p: OrderPreview, at: Long, sending: Boolean, error: String?, onBack: () -> Unit, onConfirm: () -> Unit) {
    var left by remember(at) { mutableIntStateOf(p.expiresIn) }
    LaunchedEffect(at) { while (left > 0) { delay(1000); left = (p.expiresIn - ((System.currentTimeMillis() - at) / 1000)).toInt().coerceAtLeast(0) } }
    val verb = if (p.side == "buy") "Buy" else "Sell"
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TopBar("Review before sending", "Check your order", null, back = true, onBack = onBack)
            if (p.env == "demo") Banner("This goes to your Trading 212 practice account.", Mk.Cyan)
            DeckPanel(Modifier.fillMaxWidth(), strong = true, padding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                Line("Action", "$verb · ${p.type.replaceFirstChar { it.uppercase() }}", if (p.side == "buy") Mk.Cyan else Mk.Danger)
                Line("Stock", listOfNotNull(p.ticker, p.name).joinToString(" · "))
                Line("Shares", qty(p.quantity))
                Line("Price now", price(p.price) + (p.currency?.let { " $it" } ?: ""))
                p.limitPrice?.let { Line("Limit", price(it)) }
                p.stopPrice?.let { Line("Stop", price(it)) }
                Line("Est. total", cash(p.estValueAccount, p.accountCurrency) + (if (p.currency != p.accountCurrency) " (${cash(p.estValue, p.currency)})" else ""))
                p.stopLoss?.let { Line("Stop-loss", price(it) + (p.maxLossAccount?.let { l -> " · max loss ≈ ${cash(l, p.accountCurrency, 0)}" } ?: ""), Mk.Danger) }
                Line("Cash now", cash(p.cash, p.accountCurrency), last = true)
            }
            p.warnings.forEach { Banner(it, Mk.Amber) }
            if (p.stopLoss != null) Text("The stop-loss is placed as its own order on T212 once the buy fills (if the market's shut, that's after it opens).",
                color = Mk.Muted, fontSize = 12.sp)
            error?.let { Banner(it, Mk.Danger) }
        }
        DeckPanel(Modifier.fillMaxWidth(), strong = true) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Hud("Confirm with fingerprint or PIN", color = Mk.Cyan)
                Spacer(Modifier.height(8.dp))
                Heading("$verb ${cash(p.estValueAccount, p.accountCurrency)} of ${p.ticker}", size = 22.sp)
                Spacer(Modifier.height(14.dp))
                val live = left > 0 && !sending
                Box(
                    Modifier.size(88.dp).clip(CircleShape).background(Mk.Cyan.copy(alpha = 0.12f)).border(2.dp, if (live) Mk.Cyan else Mk.Line, CircleShape)
                        .clickable(enabled = live, onClick = onConfirm).semantics { contentDescription = "Confirm order with fingerprint or PIN" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (sending) CircularProgressIndicator(color = Mk.Cyan, strokeWidth = 2.dp, modifier = Modifier.size(36.dp))
                    else Icon(Icons.Filled.Fingerprint, null, tint = if (live) Mk.Cyan else Mk.Muted, modifier = Modifier.size(48.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    when { sending -> "Sending to Trading 212…"; left > 0 -> "Tap, then use your fingerprint or PIN · ${left}s"; else -> "Review expired: go back and review again" },
                    color = if (left > 0) Mk.Text else Mk.Amber, fontSize = 13.sp,
                )
                Spacer(Modifier.height(12.dp))
                Text("Cancel", color = Mk.Muted, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = !sending, onClick = onBack).padding(horizontal = 24.dp, vertical = 12.dp))
            }
        }
    }
}

@Composable
private fun Done(r: OrderResult, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Filled.CheckCircle, null, tint = Mk.Lime, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(16.dp))
        Heading("Order sent", size = 26.sp)
        Spacer(Modifier.height(8.dp))
        Text("${if (r.side == "buy") "Buy" else "Sell"} ${qty(r.quantity)} ${r.ticker} · T212 says ${r.status?.lowercase() ?: "received"}",
            color = Mk.Text, fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            "When it fills it's logged in My trades as a real trade" + (r.stopLoss?.let { " and the stop-loss at ${price(it)} is placed." } ?: "."),
            color = Mk.Muted, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        BigButton("Done", onClick = onClose)
    }
}

// ---- pieces ----

/** Suggested size from the Risk rules (risk % per trade, stop distance, limits, market weather). */
@Composable
private fun SizeHint(s: OrderStart, stop: Double?, onUse: (Double) -> Unit) {
    val m = appContainer().markets
    val price = s.price ?: return
    var sz by remember { mutableStateOf<com.eoinknd16.nexus.markets.SizeSuggestion?>(null) }
    LaunchedEffect(stop) {
        delay(300)
        sz = runCatching { m.sizeFor(s.symbol, price, stop, "real", s.style) }.getOrNull()
    }
    val z = sz ?: return
    if (z.error != null || z.value == null) return
    DeckPanel(Modifier.fillMaxWidth(), accent = Mk.Amber, onClick = { onUse(z.value) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Hud("Suggested size · tap to use", color = Mk.Amber)
                Heading(cash(z.value, z.currency) + (z.shares?.let { " · ${qty(it)} sh" } ?: ""), size = 18.sp)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            z.riskAmount?.let { Tag("Risk ${cash(it, z.currency)} · ${"%.2f".format(z.riskPct ?: 0.0)}%", Mk.Lime) }
            z.warnings.forEach { Tag(it, Mk.Amber) }
        }
        z.notes.lastOrNull()?.let { Text(it, color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)) }
    }
}

@Composable
private fun Line(k: String, v: String, color: Color = Mk.Text, last: Boolean = false) {
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            Text(k, color = Mk.Muted, fontSize = 14.sp, modifier = Modifier.width(100.dp))
            Text(v, color = color, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(Mk.Line.copy(alpha = 0.5f)))
    }
}

@Composable
fun Banner(text: String, color: Color) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.1f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(10.dp)).padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Filled.Warning, null, tint = color, modifier = Modifier.size(16.dp).padding(top = 1.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = color, fontSize = 13.sp)
    }
}

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = Mk.Cyan, filled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(14.dp))
            .background(if (filled) (if (enabled) color else color.copy(alpha = 0.3f)) else color.copy(alpha = 0.1f))
            .border(1.dp, color.copy(alpha = if (filled) 0f else 0.55f), RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Heading(text, size = 16.sp, color = if (filled) Mk.Void else color) }
}

@Composable
private fun QuickBtn(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(8.dp)).background(if (on) Mk.Cyan.copy(alpha = 0.1f) else Color.Transparent)
            .border(1.dp, if (on) Mk.Cyan else Mk.Line, RoundedCornerShape(8.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (on) Mk.Cyan else Mk.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun TypeBtn(label: String, hint: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.heightIn(min = 64.dp).clip(RoundedCornerShape(10.dp)).background(if (on) Mk.Cyan.copy(alpha = 0.08f) else Color.Transparent)
            .border(1.dp, if (on) Mk.Cyan else Mk.Line, RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(10.dp),
    ) {
        Text(label, color = Mk.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text(hint, color = Mk.Muted, fontSize = 11.sp)
    }
}

@Composable
private fun PriceField(label: String, value: String, onChange: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, Mk.Line, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Mk.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text("$", color = Mk.Muted, fontSize = 16.sp)
        BasicTextField(
            value, { v -> onChange(v.filter { it.isDigit() || it == '.' || it == ',' }.take(10)) }, singleLine = true,
            textStyle = TextStyle(color = Mk.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.End),
            cursorBrush = SolidColor(Mk.Cyan), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.width(110.dp).semantics { contentDescription = label },
        )
    }
}

// ---- fingerprint / PIN ----

/**
 * Returns a function that asks the phone's own lock (fingerprint, face or PIN) to confirm it's you.
 * The answer comes back on the main thread: (true, null) when confirmed; (false, reason?) otherwise
 * (reason is null when you just cancelled).
 */
@Composable
fun rememberConfirmUser(): (title: String, subtitle: String, (Boolean, String?) -> Unit) -> Unit {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<((Boolean, String?) -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        pending?.invoke(res.resultCode == Activity.RESULT_OK, null); pending = null
    }
    return remember(ctx) {
        { title: String, subtitle: String, cb: (Boolean, String?) -> Unit ->
            val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            if (!km.isDeviceSecure) {
                cb(false, "Set a screen lock (PIN, fingerprint or face) on this phone to place orders.")
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val b = BiometricPrompt.Builder(ctx).setTitle(title).setSubtitle(subtitle)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                } else {
                    @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) b.setConfirmationRequired(true)
                b.build().authenticate(CancellationSignal(), ctx.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = cb(true, null)
                    override fun onAuthenticationError(code: Int, msg: CharSequence) {
                        val cancelled = code == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED || code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        cb(false, if (cancelled) null else msg.toString())
                    }
                })
            } else {
                @Suppress("DEPRECATION")
                val intent = km.createConfirmDeviceCredentialIntent(title, subtitle)
                if (intent == null) cb(false, "Couldn't open the phone's lock screen.") else { pending = cb; launcher.launch(intent) }
            }
        }
    }
}
