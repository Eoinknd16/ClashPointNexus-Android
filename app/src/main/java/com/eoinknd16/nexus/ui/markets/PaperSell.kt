package com.eoinknd16.nexus.ui.markets

import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eoinknd16.nexus.markets.TradeIn
import com.eoinknd16.nexus.ui.appContainer
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

/** What's needed to sell a paper position. */
data class PaperSale(val ticker: String, val held: Double, val averagePrice: Double?, val price: Double?, val currency: String?)

/** Sell some or all of a paper position at today's price. Logged straight into the paper account. */
@Composable
fun PaperSellDialog(sale: PaperSale, onClose: () -> Unit, onSold: () -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    // The latest price, so a stale one from the portfolio page isn't used.
    val (fresh, _, loading) = loader("paper-sell-price:${sale.ticker}") { m.ticker(sale.ticker).quote?.price }
    fun fmt(v: Double) = "%.4f".format(Locale.US, v).trimEnd('0').trimEnd('.')
    var shares by remember { mutableStateOf(qty(sale.held)) }
    var priceText by remember { mutableStateOf(sale.price?.let(::fmt).orEmpty()) }
    var edited by remember { mutableStateOf(false) }
    LaunchedEffect(fresh) { if (fresh != null && !edited) priceText = fmt(fresh) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val q = shares.replace(",", ".").toDoubleOrNull()
    val p = priceText.replace(",", ".").toDoubleOrNull()
    val gain = if (q != null && p != null && sale.averagePrice != null) (p - sale.averagePrice) * q else null
    val gainPct = if (p != null && sale.averagePrice != null && sale.averagePrice > 0) (p / sale.averagePrice - 1) * 100 else null

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Sell ${sale.ticker} (paper)") },
        text = {
            Column {
                Text("You hold ${qty(sale.held)} shares" + (sale.averagePrice?.let { ", bought at ${price(it)} on average" } ?: "") + ".",
                    color = Mk.Muted, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Text("Shares to sell", color = Mk.Muted, fontSize = 12.sp)
                MoneyField(shares, { shares = it; err = null }, "Shares to sell")
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("All", q == sale.held) { shares = qty(sale.held) }
                    Chip("Half", q != null && q != sale.held && q == sale.held / 2) { shares = qty(sale.held / 2) }
                }
                Spacer(Modifier.height(10.dp))
                Text("Price each" + (sale.currency?.let { " ($it)" } ?: ""), color = Mk.Muted, fontSize = 12.sp)
                MoneyField(priceText, { priceText = it; edited = true; err = null }, "Sell price")
                Text(if (loading && fresh == null && !edited) "Getting the latest price…" else "Today's price. Change it if you want a different one.",
                    color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                if (q != null && p != null) {
                    Spacer(Modifier.height(10.dp))
                    Text("You get ${cash(q * p, sale.currency)}", color = Mk.Text, fontWeight = FontWeight.SemiBold)
                    gain?.let { Text("${signedCash(it, sale.currency)} (${pct(gainPct)}) on these shares", color = pctColor(it), fontSize = 13.sp) }
                }
                err?.let { Text(it, color = Mk.Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                when {
                    q == null || q <= 0 -> err = "Enter how many shares to sell."
                    q > sale.held + 1e-9 -> err = "You only hold ${qty(sale.held)} shares."
                    p == null || p <= 0 -> err = "Enter a price."
                    else -> {
                        busy = true
                        scope.launch {
                            runCatching {
                                m.addTrade(TradeIn(ticker = sale.ticker, side = "sell", qty = q, price = p, currency = sale.currency,
                                    tradedOn = LocalDate.now().toString(), kind = "paper", note = "Sold from Nexus"))
                            }.onSuccess { onSold() }.onFailure { err = it.message }
                            busy = false
                        }
                    }
                }
            }) { Text("Sell", color = Mk.Danger) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
