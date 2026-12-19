@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.eoinknd16.nexus.ui.markets

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eoinknd16.nexus.core.Http
import com.eoinknd16.nexus.core.HttpException
import com.eoinknd16.nexus.core.describe
import com.eoinknd16.nexus.markets.JournalReport
import com.eoinknd16.nexus.markets.MarketEvent
import com.eoinknd16.nexus.markets.MarketsPrefs
import com.eoinknd16.nexus.markets.Position
import com.eoinknd16.nexus.markets.SOURCE_LABELS
import com.eoinknd16.nexus.markets.SignalBacktest
import com.eoinknd16.nexus.markets.SignalStats
import com.eoinknd16.nexus.markets.SourceBacktest
import com.eoinknd16.nexus.markets.TickerInfo
import com.eoinknd16.nexus.markets.Trade
import com.eoinknd16.nexus.markets.TradeIn
import com.eoinknd16.nexus.ui.ScreenHeader
import com.eoinknd16.nexus.ui.appContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.text.SimpleDateFormat
import kotlin.math.abs
import java.util.Date
import java.util.Locale


const val DISCLAIMER = "Info only, not financial advice. Every trade here was disclosed after it happened, often weeks later."

/** Draft for the add/edit trade dialog. */
data class TradeDraft(
    val id: Long? = null,
    val ticker: String = "",
    val side: String = "buy",
    val qty: String = "",
    val price: String = "",
    val currency: String = "USD",
    val fees: String = "0",
    val date: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
    val signal: String = "own",
    val eventId: String? = null,
    val note: String = "",
    val kind: String = "paper",
    val stop: String = "",
    val target: String = "",
) {
    companion object {
        fun from(t: Trade) = TradeDraft(t.id, t.ticker, t.side, t.qty.clean(), t.price.clean(), t.currency ?: "USD",
            t.fees.clean(), t.tradedOn, t.signal, t.eventId, t.note.orEmpty(), t.kind)

        fun fromEvent(e: MarketEvent) = TradeDraft(ticker = e.ticker.orEmpty(), signal = e.source.takeIf { it in SOURCE_LABELS } ?: "other",
            eventId = e.id, price = e.sinceDisclosed?.price?.clean().orEmpty(), currency = e.sinceDisclosed?.currency ?: "USD")
    }
}

private fun Double.clean(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()
fun pct(v: Double?): String = if (v == null) "–" else (if (v >= 0) "+" else "") + "%.1f%%".format(v)
fun pctColor(v: Double?): Color = when { v == null -> Mk.Muted; v > 0 -> Mk.Lime; v < 0 -> Mk.Danger; else -> Mk.Muted }
fun scoreColor(s: Int): Color = when { s >= 75 -> Mk.Magenta; s >= 50 -> Mk.Cyan; else -> Mk.Muted }

@Composable
fun MarketsScreen() = MarketsTheme { Box(Modifier.fillMaxSize()) { MarketsContent() } }

@Composable
private fun MarketsContent() {
    val c = appContainer()
    val m = c.markets
    val prefs by m.prefs.state.collectAsStateWithLifecycle()
    var section by rememberSaveable { mutableStateOf<Section?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var openTicker by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf<TradeDraft?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var openGroup by remember { mutableStateOf<Long?>(null) }
    var building by remember { mutableStateOf(false) }

    val uiScope = rememberCoroutineScope()
    val drawer = androidx.compose.material3.rememberDrawerState(androidx.compose.material3.DrawerValue.Closed)
    BackHandler(enabled = drawer.isOpen) { uiScope.launch { drawer.close() } }
    BackHandler(enabled = section != null && !drawer.isOpen) { section = null }

    androidx.compose.material3.ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            MarketsMenu(section, onPick = { sec -> section = sec; uiScope.launch { drawer.close() } },
                onSearch = { showSearch = true; uiScope.launch { drawer.close() } },
                onSettings = { showSettings = true; uiScope.launch { drawer.close() } })
        },
    ) {
    MarketsBackdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            DeckHeader(
                hud = if (section == null) "Command deck" else "Markets",
                title = section?.label ?: "Markets",
                onMenu = { uiScope.launch { drawer.open() } },
            ) {
                if (prefs.ready) IconBtn(Icons.Filled.Search) { showSearch = true }
                IconBtn(Icons.Filled.Refresh) {
                    // On the picks page, refresh means "recalculate the picks" (progress shows in the list).
                    if (section == Section.Picks) uiScope.launch { runCatching { m.rebuildPicks() }; reload++ } else reload++
                }
            }
            if (!prefs.ready) {
                SetupPanel(prefs) { showSettings = true }
                return@Column
            }
            var refreshing by remember { mutableStateOf(false) }
            LaunchedEffect(reload) { if (refreshing) { kotlinx.coroutines.delay(900); refreshing = false } }
            androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                isRefreshing = refreshing, onRefresh = { refreshing = true; reload++ }, modifier = Modifier.weight(1f),
            ) {
                when (section) {
                    Section.Portfolio -> PortfolioTab(reload, onTicker = { openTicker = it }, onGroup = { openGroup = it })
                    null -> Dashboard(reload, onTicker = { openTicker = it }, onSection = { section = it })
                    Section.Picks -> PicksTab(reload, onTicker = { openTicker = it }, onLog = { draft = it })
                    Section.Watch -> WatchTab(reload, onTicker = { openTicker = it })
                    Section.Orders -> OrdersTab(reload, onTicker = { openTicker = it })
                    Section.Feed -> FeedTab(reload, onTicker = { openTicker = it }, onLog = { draft = TradeDraft.fromEvent(it) })
                    Section.Hot -> HotTab(reload, onTicker = { openTicker = it }, onLog = { draft = TradeDraft.fromEvent(it) })
                    Section.Journal -> JournalTab(reload, onTicker = { openTicker = it }, onEdit = { draft = it })
                    Section.Learn -> LearnTab(reload)
                    Section.Paper -> PaperAccountTab(reload, onTicker = { openTicker = it }, onGroup = { openGroup = it })
                    Section.Exits -> ExitsTab(reload, onTicker = { openTicker = it })
                    Section.Groups -> GroupsTab(reload, onOpen = { openGroup = it }, onNew = { building = true })
                    Section.Engine -> EngineTab(reload)
                    Section.Scorecard -> ScorecardTab(reload)
                    Section.Risk -> RiskTab(reload)
                }
            }
            BottomBar(section, onPick = { section = it }, onMenu = { uiScope.launch { drawer.open() } })
        }
    }
    }
    if (showSettings) SettingsDialog(prefs) { showSettings = false; reload++ }
    if (showSearch) SearchDialog(onClose = { showSearch = false }) { sym -> showSearch = false; openTicker = sym }
    // The home block can ask for a stock page to open.
    val requested by m.openTicker.collectAsStateWithLifecycle()
    LaunchedEffect(requested) { requested?.let { openTicker = it; m.openTicker.value = null } }
    openGroup?.let { gid -> GroupScreen(gid, onClose = { openGroup = null; reload++ }, onTicker = { openTicker = it }) }
    if (building) GroupBuilder(onClose = { building = false }, onCreated = { id -> building = false; reload++; section = Section.Groups; openGroup = id })
    openTicker?.let { sym -> StockPage(sym, onClose = { openTicker = null; reload++ }, onLog = { draft = it }) }
    draft?.let { d -> TradeDialog(d, onDone = { saved -> draft = null; if (saved) { reload++; section = Section.Journal } }) }
}

@Composable
private fun DeckHeader(hud: String, title: String, onMenu: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Mk.Panel).border(1.dp, Mk.Cyan.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                .clickable(onClick = onMenu).semantics { contentDescription = "Open menu" },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Menu, null, tint = Mk.Cyan, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Hud(hud)
            Heading(title, size = 26.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = actions)
    }
}

/** Bottom navigation, like a trading app: the pages you use most, plus the full menu. */
@Composable
private fun BottomBar(current: Section?, onPick: (Section?) -> Unit, onMenu: () -> Unit) {
    val tabs = listOf(
        Triple(null as Section?, "Home", Icons.Filled.Home),
        Triple(Section.Picks, "Picks", Icons.Filled.AutoAwesome),
        Triple(Section.Portfolio, "Portfolio", Icons.Filled.PieChart),
        Triple(Section.Orders, "Orders", Icons.AutoMirrored.Filled.ReceiptLong),
    )
    Row(
        Modifier.fillMaxWidth().background(Mk.Deep).border(1.dp, Mk.Line).padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        tabs.forEach { (sec, label, icon) ->
            val on = current == sec
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onPick(sec) }.heightIn(min = 56.dp).padding(vertical = 6.dp)
                    .semantics { contentDescription = label },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(icon, null, tint = if (on) Mk.Cyan else Mk.Muted, modifier = Modifier.size(22.dp))
                Text(label, color = if (on) Mk.Cyan else Mk.Muted, fontSize = 11.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onMenu).heightIn(min = 56.dp).padding(vertical = 6.dp)
                .semantics { contentDescription = "More pages" },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.Menu, null, tint = Mk.Muted, modifier = Modifier.size(22.dp))
            Text("More", color = Mk.Muted, fontSize = 11.sp)
        }
    }
}

/** The full navigation: every Markets page, grouped, plus search and server settings. */
@Composable
private fun MarketsMenu(current: Section?, onPick: (Section?) -> Unit, onSearch: () -> Unit, onSettings: () -> Unit) {
    val groups = listOf(
        "Trade" to listOf(Section.Picks, Section.Watch, Section.Groups, Section.Orders),
        "Accounts" to listOf(Section.Portfolio, Section.Exits, Section.Paper, Section.Journal),
        "Signals" to listOf(Section.Feed, Section.Hot),
        "Learn" to listOf(Section.Scorecard, Section.Learn),
        "Settings" to listOf(Section.Engine, Section.Risk),
    )
    androidx.compose.material3.ModalDrawerSheet(drawerContainerColor = Mk.Deep, drawerContentColor = Mk.Text, modifier = Modifier.width(300.dp)) {
        Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(vertical = 16.dp)) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Hud("Nexus", color = Mk.Cyan)
                Heading("Markets", size = 26.sp)
            }
            Spacer(Modifier.height(12.dp))
            MenuItem("Dashboard", "Portfolio, picks, watchlist", current == null) { onPick(null) }
            MenuItem("Search stocks", "Look up and score any ticker", false, onSearch)
            groups.forEach { (title, items) ->
                Hud(title, Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp), size = 10.sp)
                items.forEach { sec -> MenuItem(sec.label, sec.hint, current == sec) { onPick(sec) } }
            }
            Hud("Server", Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp), size = 10.sp)
            MenuItem("Server & notifications", "Address, token, alerts", false, onSettings)
        }
    }
}

@Composable
private fun MenuItem(label: String, hint: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp).clip(RoundedCornerShape(12.dp))
            .background(if (on) Mk.Cyan.copy(alpha = 0.12f) else Color.Transparent).clickable(onClick = onClick)
            .heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(28.dp).background(if (on) Mk.Cyan else Color.Transparent))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(label, color = if (on) Mk.Cyan else Mk.Text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(hint, color = Mk.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Open and recent orders placed from Nexus, with Cancel for ones still waiting. */
@Composable
private fun OrdersTab(reload: Int, onTicker: (String) -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    var bump by remember { mutableIntStateOf(0) }
    val (o, err, busy) = loader("orders:$reload:$bump") { m.orders() }
    var msg by remember { mutableStateOf<String?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (o == null && busy) item { Loading() }
        err?.let { item { ErrorText(it) } }
        o?.let { list ->
            if (!list.enabled) item { Banner("Trading from Nexus is off on the server (TRADING_ENABLED in .env).", Mk.Amber) }
            if (list.env == "demo") item { Banner("Connected to your Trading 212 practice account.", Mk.Cyan) }
            list.error?.let { item { Banner("Couldn't read open orders from T212: $it", Mk.Danger) } }
            msg?.let { item { Banner(it, Mk.Amber) } }
            item { Hud("Waiting to fill · ${list.open.size}") }
            if (list.open.isEmpty()) item { Text("No open orders.", color = Mk.Muted, fontSize = 13.sp) }
            items(list.open, key = { "o${it.t212Id}" }) { oo ->
                DeckPanel(Modifier.fillMaxWidth(), onClick = { onTicker(oo.ticker) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Heading("${oo.side?.lowercase()?.replaceFirstChar { it.uppercase() } ?: ""} ${oo.ticker}", size = 17.sp)
                            Text(listOfNotNull(oo.type?.lowercase(), oo.quantity?.let { "%.3f".format(abs(it)).trimEnd('0').trimEnd('.') + " sh" },
                                oo.limitPrice?.let { "limit ${price(it)}" }, oo.stopPrice?.let { "stop ${price(it)}" }).joinToString(" · "),
                                color = Mk.Muted, fontSize = 12.sp)
                        }
                        oo.t212Id?.let { id ->
                            NexusButton("Cancel", accent = Mk.Danger) {
                                scope.launch { msg = runCatching { m.cancelOrder(id); "Cancel sent for ${oo.ticker}." }.getOrElse { it.message }; bump++ }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(6.dp)); Hud("Placed from Nexus") }
            if (list.recent.isEmpty()) item { Text("Orders you place from a stock page show up here.", color = Mk.Muted, fontSize = 13.sp) }
            items(list.recent, key = { "r${it.id}" }) { r ->
                Row(Modifier.fillMaxWidth().clickable { onTicker(r.ticker) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${r.side.replaceFirstChar { it.uppercase() }} ${r.ticker} · ${r.type}", color = Mk.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date((r.createdAt * 1000).toLong())) +
                            (r.fillPrice?.let { " · filled at ${price(it)}" } ?: ""), color = Mk.Muted, fontSize = 12.sp)
                        r.error?.let { Text(it, color = Mk.Danger, fontSize = 12.sp) }
                    }
                    Text(r.status.lowercase(), color = when (r.status) { "FILLED" -> Mk.Lime; "REJECTED", "CANCELLED" -> Mk.Danger; else -> Mk.Amber }, fontSize = 12.sp)
                }
            }
        }
    }
}

// ---- small pieces ------------------------------------------------------------------------------

@Composable
fun Chip(label: String, selected: Boolean, color: Color = Mk.Cyan, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape).background(if (selected) color.copy(alpha = 0.22f) else Color.Transparent)
            .border(1.dp, if (selected) color else Mk.Line, shape).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) { Text(label, color = if (selected) color else Mk.Muted, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) }
}

@Composable
internal fun IconBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.size(44.dp).clip(shape).background(Mk.Panel).border(1.dp, Mk.Cyan.copy(alpha = 0.2f), shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Mk.Cyan, modifier = Modifier.size(20.dp)) }
}

@Composable
fun ScorePill(score: Int) {
    val col = scoreColor(score)
    Box(Modifier.background(col.copy(alpha = 0.18f), RoundedCornerShape(6.dp)).border(1.dp, col.copy(alpha = 0.6f), RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp)) {
        Text("$score", color = col, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Badge(text: String, color: Color = Mk.Muted) {
    Text(text, color = color, fontSize = 11.sp, modifier = Modifier.border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp))
}

@Composable
internal fun Loading() = Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    // Skeleton placeholders (like real trading apps) instead of a lone spinner.
    val t = rememberInfiniteTransition(label = "skeleton")
    val a by t.animateFloat(0.05f, 0.14f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
    repeat(3) { i ->
        Column(Modifier.fillMaxWidth().clip(cutShape()).background(Mk.Panel).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth(if (i == 0) 0.4f else 0.3f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(Mk.Cyan.copy(alpha = a)))
            Box(Modifier.fillMaxWidth(0.8f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(Mk.Text.copy(alpha = a)))
            Box(Modifier.fillMaxWidth(0.6f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(Mk.Text.copy(alpha = a)))
        }
    }
}

@Composable
internal fun ErrorText(msg: String) = Row(
    Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(12.dp)).background(Mk.Danger.copy(alpha = 0.08f))
        .border(1.dp, Mk.Danger.copy(alpha = 0.35f), RoundedCornerShape(12.dp)).padding(14.dp),
) {
    Column {
        Text(if (msg.contains("timeout", true) || msg.contains("failed to connect", true) || msg.contains("Unable to resolve", true))
            "Couldn't reach your server (it may be busy). Pull down to try again." else msg, color = Mk.Danger, fontSize = 13.sp)
        Text("Pull down to retry", color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Last result of each loader (per call site and key), so pages open instantly with what they showed last time. */
private val loaderCache = java.util.concurrent.ConcurrentHashMap<String, Any>()

/**
 * Loads [load] whenever [key] changes; shows a spinner only when there's nothing to show yet.
 * A page you've opened before appears at once from its last result, then refreshes in the background.
 */
@Composable
internal fun <T> loader(key: Any, load: suspend () -> T): Triple<T?, String?, Boolean> {
    val id = load.javaClass.name + "|" + key
    @Suppress("UNCHECKED_CAST")
    var data by remember { mutableStateOf(loaderCache[id] as T?) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(true) }
    LaunchedEffect(key) {
        busy = true
        @Suppress("UNCHECKED_CAST")
        (loaderCache[id] as T?)?.let { data = it }
        runCatching { load() }
            .onSuccess { data = it; err = null; if (it != null) loaderCache[id] = it }
            .onFailure { err = it.message ?: it.describe() }
        busy = false
    }
    return Triple(data, err, busy)
}

/** Recalculate-picks button with a live progress bar. Calls [onDone] when a rebuild finishes. */
@Composable
internal fun PicksRebuildBar(start: com.eoinknd16.nexus.markets.PicksProgress?, onDone: () -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    var pr by remember(start) { mutableStateOf(start) }
    var err by remember { mutableStateOf<String?>(null) }
    val running = pr?.running == true
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        while (true) {
            delay(1500)
            val now = runCatching { m.picksProgress() }.getOrNull() ?: continue
            pr = now
            if (!now.running) { onDone(); break }
        }
    }
    DeckPanel(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        if (running) {
            val p = pr!!
            val frac = if (p.total > 0) p.done.toFloat() / p.total else 0f
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = Mk.Cyan, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    if (p.total == 0) "Starting…" else "Reviewing the shortlist: ${p.done} of ${p.total}" + (p.style?.let { " · $it" } ?: ""),
                    color = Mk.Text, fontSize = 13.sp, modifier = Modifier.weight(1f),
                )
                p.etaS?.let { Text(if (it < 60) "~${it}s left" else "~${(it + 30) / 60} min left", color = Mk.Muted, fontSize = 12.sp) }
            }
            Spacer(Modifier.height(10.dp))
            androidx.compose.material3.LinearProgressIndicator(
                progress = { frac }, color = Mk.Cyan, trackColor = Mk.Cyan.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            )
            Text("These are the best stocks from the nightly full scan of every US stock on T212, reviewed in depth for all four styles " +
                "(so switching style afterwards is instant). The full scan itself is in Picks engine.", color = Mk.Muted, fontSize = 11.sp,
                modifier = Modifier.padding(top = 8.dp))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Recalculate picks now", color = Mk.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    val last = pr?.finishedAt?.let { SimpleDateFormat("EEE HH:mm", Locale.getDefault()).format(Date((it * 1000).toLong())) }
                    Text(listOfNotNull(last?.let { "Last run $it" }, pr?.tookS?.let { "took ${if (it < 90) "${it}s" else "${(it + 30) / 60} min"}" }).joinToString(" · ")
                        .ifEmpty { "Re-scores every style with the latest prices" }, color = Mk.Muted, fontSize = 12.sp)
                }
                NexusButton("Run", icon = Icons.Filled.Refresh) {
                    err = null
                    scope.launch { runCatching { m.rebuildPicks() }.onSuccess { pr = it }.onFailure { err = it.message } }
                }
            }
        }
        err?.let { Text(it, color = Mk.Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
    }
}

@Composable
fun EventCard(e: MarketEvent, onTicker: (String) -> Unit, onLog: (MarketEvent) -> Unit) {
    var open by remember(e.id) { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    HoloPanel(Modifier.fillMaxWidth().clickable { open = !open }, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScorePill(e.score)
            Spacer(Modifier.width(8.dp))
            Badge(SOURCE_LABELS[e.source] ?: e.source)
            Spacer(Modifier.width(6.dp))
            e.t212?.let { Badge(if (it.available) "on T212" else "not on T212", if (it.available) Mk.Lime else Mk.Muted) }
            Spacer(Modifier.weight(1f))
            e.sinceDisclosed?.changePct?.let { Text(pct(it), color = pctColor(it), fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        }
        Spacer(Modifier.height(6.dp))
        Text(e.title, color = Mk.Text, fontSize = 15.sp, maxLines = if (open) 6 else 2, overflow = TextOverflow.Ellipsis)
        Text(
            listOfNotNull(e.tradedOn?.let { "traded $it" }, e.disclosedOn?.let { "disclosed $it" }).joinToString(" · "),
            color = Mk.Muted, fontSize = 12.sp,
        )
        if (open) {
            Spacer(Modifier.height(6.dp))
            e.reasons.forEach { Text("• $it", color = Mk.Text.copy(alpha = 0.85f), fontSize = 13.sp) }
            e.sinceDisclosed?.let { p ->
                if (p.fromPrice != null && p.price != null) Text("${p.fromPrice} → ${p.price} ${p.currency.orEmpty()} since it was disclosed", color = Mk.Muted, fontSize = 12.sp)
            }
            e.d("credit")?.let { Text(it, color = Mk.Muted, fontSize = 11.sp) }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                e.ticker?.let { t -> NexusButton(t) { onTicker(t) } }
                if (e.ticker != null) NexusButton("Log trade", accent = Mk.Lime) { onLog(e) }
                if (e.ticker != null) {
                    val m = appContainer().markets
                    val scope = rememberCoroutineScope()
                    var skipped by remember(e.id) { mutableStateOf<String?>(null) }
                    NexusButton(skipped ?: "Would skip", accent = Mk.Amber, enabled = skipped == null) {
                        skipped = "Saving…"
                        scope.launch {
                            skipped = runCatching {
                                m.addSkip(com.eoinknd16.nexus.markets.SkipIn(e.ticker, e.sinceDisclosed?.price, e.id, e.score))
                                "Skipped ✓"
                            }.getOrElse { "Failed" }
                        }
                    }
                }
                e.url?.let { u -> NexusButton("Filing", accent = Mk.Muted) { runCatching { uri.openUri(u) } } }
            }
        }
    }
}

// ---- tabs ----------------------------------------------------------------------------------------

@Composable
private fun FeedTab(reload: Int, onTicker: (String) -> Unit, onLog: (MarketEvent) -> Unit) {
    val m = appContainer().markets
    var source by remember { mutableStateOf<String?>(null) }
    var minScore by remember { mutableIntStateOf(0) }
    val (feed, err, busy) = loader(Triple(reload, source, minScore)) { m.feed(source, minScore) }
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("All", source == null) { source = null }
                listOf("congress", "insider", "fund", "trump").forEach { s -> Chip(SOURCE_LABELS[s]!!, source == s) { source = s } }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Any score", 50 to "50+", 70 to "70+", 85 to "85+").forEach { (v, l) -> Chip(l, minScore == v, Mk.Magenta) { minScore = v } }
            }
            // Bargo's free licence asks for a visible credit near the top wherever its data is shown.
            Text(feed?.credit ?: "Congress data: Bargo (bargo.ai/free-apis/congress)", color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (busy && feed == null) item { Loading() }
        err?.let { item { ErrorText(it) } }
        feed?.let { f ->
            if (f.items.isEmpty()) item { Text("Nothing yet. The server fills up over the first few hours.", color = Mk.Muted) }
            items(f.items, key = { it.id }) { e -> EventCard(e, onTicker, onLog) }
            item { Text(DISCLAIMER, color = Mk.Muted, fontSize = 11.sp) }
        }
    }
}

@Composable
private fun HotTab(reload: Int, onTicker: (String) -> Unit, onLog: (MarketEvent) -> Unit) {
    val m = appContainer().markets
    val (s, err, busy) = loader(reload) { m.loadSummary() }
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (busy && s == null) item { Loading() }
        err?.let { item { ErrorText(it) } }
        s?.let { sum ->
            item { HudLabel("Bought by more than one group · 30 days") }
            item {
                if (sum.hot.isEmpty()) Text("No overlaps yet.", color = Mk.Muted)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sum.hot.forEach { h ->
                        HoloPanel(Modifier.width(110.dp).clickable { onTicker(h.ticker) }, padding = 10.dp, accent = if (h.sources > 1) Mk.Magenta else Mk.Cyan) {
                            Text(h.ticker, color = Mk.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text("${h.sources} group${if (h.sources > 1) "s" else ""} · ${h.n} buys", color = Mk.Muted, fontSize = 11.sp)
                        }
                    }
                }
            }
            item { HudLabel("Top this week") }
            items(sum.top, key = { it.id }) { e -> EventCard(e, onTicker, onLog) }
            item {
                val counts = sum.counts.entries.joinToString(" · ") { "${SOURCE_LABELS[it.key] ?: it.key}: ${it.value}" }
                Text("This week: $counts", color = Mk.Muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun StatsRow(label: String, s: SignalStats) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Mk.Text, fontWeight = FontWeight.SemiBold)
            Text("${s.positions} positions · ${s.winRatePct.toInt()}% winners · ${s.avgDaysHeld.toInt()} days avg", color = Mk.Muted, fontSize = 12.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(pct(s.avgReturnPct), color = pctColor(s.avgReturnPct), fontWeight = FontWeight.Bold)
            s.avgVsSpyPct?.let { Text("${pct(it)} vs S&P", color = pctColor(it), fontSize = 11.sp) }
        }
    }
}

@Composable
private fun PositionRow(p: Position, onTicker: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onTicker(p.ticker) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${p.ticker} · ${p.qty.clean()} @ ${p.entryPrice?.clean() ?: "?"}", color = Mk.Text, fontWeight = FontWeight.SemiBold)
            val tail = if (p.status == "open") "open ${p.days} days" else "sold ${p.closed} at ${p.exit?.clean()} after ${p.days} days"
            Text("${SOURCE_LABELS[p.signal] ?: p.signal} · $tail", color = Mk.Muted, fontSize = 12.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(pct(p.returnPct), color = pctColor(p.returnPct), fontWeight = FontWeight.Bold)
            p.vsSpyPct?.let { Text("${pct(it)} vs S&P", color = pctColor(it), fontSize = 11.sp) }
        }
    }
}

@Composable
private fun JournalTab(reload: Int, onTicker: (String) -> Unit, onEdit: (TradeDraft) -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    var local by remember { mutableIntStateOf(0) }
    var view by remember { mutableStateOf("paper") }
    val (r, err, busy) = loader(Triple(reload, local, view)) { if (view == "skipped") null else m.journal(view) }
    val (sk, skErr, skBusy) = loader(Triple(reload, local, view)) { if (view == "skipped") m.skips() else null }
    var confirmDelete by remember { mutableStateOf<Trade?>(null) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 90.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Paper", view == "paper", Mk.Magenta) { view = "paper" }
                    Chip("Real", view == "real") { view = "real" }
                    Chip("Skipped", view == "skipped", Mk.Amber) { view = "skipped" }
                }
            }
            if (view == "skipped") {
                if (skBusy && sk == null) item { Loading() }
                skErr?.let { item { ErrorText(it) } }
                sk?.let { rep -> skippedItems(rep, onTicker) { id -> scope.launch { runCatching { m.deleteSkip(id) }; local++ } } }
            }
            if (view != "skipped") item { PortfolioPanel(view, reload + local, onTicker) }
            if (view != "skipped" && busy && r == null) item { Loading() }
            err?.let { item { ErrorText(it) } }
            r?.let { rep ->
                if (rep.trades.isEmpty()) item {
                    HoloPanel(Modifier.fillMaxWidth()) {
                        Text(if (view == "paper") "No paper trades yet" else "No real trades logged", color = Mk.Text, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (view == "paper") "Paper trades are practice: log what you would buy, at today's price, and Nexus tracks it against the S&P 500 as if you had. Use \"Log trade\" on a feed item or a stock page to link it to the signal behind it."
                            else "Log the trades you actually make on Trading 212, with the price you got.",
                            color = Mk.Muted, fontSize = 13.sp,
                        )
                    }
                }
                rep.overall?.let { o -> item { HoloPanel(Modifier.fillMaxWidth()) { HudLabel("Overall"); StatsRow("All my trades", o); Text("P/L ${"%.2f".format(o.pnl)} (mixed currencies)", color = Mk.Muted, fontSize = 11.sp) } } }
                rep.warnings.forEach { w -> item { Text(w, color = Mk.Amber, fontSize = 13.sp) } }
                if (rep.open.isNotEmpty()) item { HoloPanel(Modifier.fillMaxWidth()) { HudLabel("Open"); rep.open.forEach { PositionRow(it, onTicker) } } }
                if (rep.closed.isNotEmpty()) item { HoloPanel(Modifier.fillMaxWidth()) { HudLabel("Closed"); rep.closed.reversed().forEach { PositionRow(it, onTicker) } } }
                if (rep.trades.isNotEmpty()) item {
                    HoloPanel(Modifier.fillMaxWidth()) {
                        HudLabel("Trade log")
                        rep.trades.reversed().forEach { t ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${t.tradedOn} · ${t.side.uppercase()} ${t.qty.clean()} ${t.ticker} @ ${t.price.clean()} ${t.currency.orEmpty()}", color = Mk.Text, fontSize = 14.sp)
                                    val sub = listOfNotNull(SOURCE_LABELS[t.signal], t.note?.takeIf { it.isNotBlank() }).joinToString(" · ")
                                    if (sub.isNotBlank()) Text(sub, color = Mk.Muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                IconBtn(Icons.Filled.Edit) { onEdit(TradeDraft.from(t)) }
                                Spacer(Modifier.width(6.dp))
                                IconBtn(Icons.Filled.Delete) { confirmDelete = t }
                            }
                        }
                    }
                }
                rep.note?.let { item { Text(it, color = Mk.Muted, fontSize = 11.sp) } }
            }
        }
        if (view != "skipped") NexusButton(if (view == "paper") "Paper trade" else "Add trade", Modifier.align(Alignment.BottomEnd).padding(16.dp), icon = Icons.Filled.Add, filled = true) {
            onEdit(TradeDraft(kind = view))
        }
    }
    confirmDelete?.let { t ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this trade?") },
            text = { Text("${t.side} ${t.qty.clean()} ${t.ticker} on ${t.tradedOn}") },
            confirmButton = { TextButton({ scope.launch { runCatching { m.deleteTrade(t.id) }; local++ }; confirmDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun BacktestRow(label: String, b: SourceBacktest) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Mk.Text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${b.n} signals · beat the S&P ${b.beatSpyPct90?.toInt() ?: "–"}% of the time (90 days)", color = Mk.Muted, fontSize = 12.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("30d ${pct(b.avgExcess30)}", color = pctColor(b.avgExcess30), fontSize = 13.sp)
            Text("90d ${pct(b.avgExcess90)}", color = pctColor(b.avgExcess90), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LearnTab(reload: Int) {
    val c = appContainer()
    val m = c.markets
    val ai by c.aiPrefs.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val (data, err, busy) = loader(reload) { m.journal() to runCatching { m.signalStats() }.getOrNull() }
    var review by remember { mutableStateOf<String?>(null) }
    var reviewing by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (busy && data == null) item { Loading() }
        err?.let { item { ErrorText(it) } }
        data?.let { (rep, sig) ->
            item {
                HoloPanel(Modifier.fillMaxWidth()) {
                    HudLabel("What your trades say")
                    rep.insights.forEach { Text("• $it", color = Mk.Text, fontSize = 14.sp, modifier = Modifier.padding(vertical = 3.dp)) }
                }
            }
            if (rep.bySignal.isNotEmpty()) item {
                HoloPanel(Modifier.fillMaxWidth()) {
                    HudLabel("Your results by signal")
                    rep.bySignal.entries.sortedByDescending { it.value.avgReturnPct }.forEach { (k, v) -> StatsRow(SOURCE_LABELS[k] ?: k, v) }
                }
            }
            item {
                HoloPanel(Modifier.fillMaxWidth(), accent = Mk.Magenta) {
                    HudLabel("Coach review", color = Mk.Magenta)
                    when {
                        !ai.claudeReady -> Text("Add your Claude API key in Nexus Settings > Ask Nexus to get a written review of your trading.", color = Mk.Muted, fontSize = 13.sp)
                        reviewing -> Loading()
                        review != null -> Text(review!!, color = Mk.Text, fontSize = 14.sp)
                        else -> Text("Claude reads your journal stats and the signal results below and points out patterns: what's working, what to stop doing, what to track next.", color = Mk.Muted, fontSize = 13.sp)
                    }
                    if (ai.claudeReady && !reviewing) {
                        Spacer(Modifier.height(8.dp))
                        NexusButton(if (review == null) "Review my trading" else "Review again", accent = Mk.Magenta) {
                            reviewing = true
                            scope.launch {
                                review = runCatching { coachReview(ai.apiKey, ai.model, rep, sig) }.getOrElse { "Couldn't get a review: ${it.message}" }
                                reviewing = false
                            }
                        }
                    }
                }
            }
            item {
                HoloPanel(Modifier.fillMaxWidth()) {
                    HudLabel("How the signals themselves did")
                    if (sig == null || sig.pending || sig.bySource.isEmpty()) {
                        Text("Worked out on the server twice a day once there's enough history. Check back tomorrow.", color = Mk.Muted, fontSize = 13.sp)
                    } else {
                        Text("Move after disclosure, minus the S&P 500 over the same days.", color = Mk.Muted, fontSize = 12.sp)
                        sig.bySource.forEach { (k, v) -> BacktestRow(SOURCE_LABELS[k] ?: k, v) }
                        Spacer(Modifier.height(6.dp)); HudLabel("By score")
                        listOf("70+", "40-69", "under 40").forEach { k -> sig.byScore[k]?.let { BacktestRow("Score $k", it) } }
                        if (sig.topActors.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp)); HudLabel("Best track records")
                            sig.topActors.forEach { BacktestRow(it.actor ?: "?", it) }
                        }
                        sig.updated?.let { Text("Updated $it", color = Mk.Muted, fontSize = 11.sp) }
                    }
                }
            }
            item { Text(DISCLAIMER + " Past results don't predict future ones.", color = Mk.Muted, fontSize = 11.sp) }
        }
    }
}

/** Ask Claude (your own key) for a short, honest review of the journal. */
private suspend fun coachReview(apiKey: String, model: String, rep: JournalReport, sig: SignalBacktest?): String {
    val facts = buildJsonObject {
        put("overall", Http.json.encodeToJsonElement(SignalStats.serializer(), rep.overall ?: SignalStats()))
        put("by_signal", Http.json.encodeToJsonElement(MapSerializer(String.serializer(), SignalStats.serializer()), rep.bySignal))
        put("open", Http.json.encodeToJsonElement(ListSerializer(Position.serializer()), rep.open))
        put("closed", Http.json.encodeToJsonElement(ListSerializer(Position.serializer()), rep.closed.takeLast(40)))
        put("insights", Http.json.encodeToJsonElement(ListSerializer(String.serializer()), rep.insights))
        if (sig != null) put("signal_backtest", Http.json.encodeToJsonElement(SignalBacktest.serializer(), sig))
    }
    val body = buildJsonObject {
        put("model", model)
        put("max_tokens", 700)
        put("system", "You review a retail investor's trade journal. They copy trades disclosed by US politicians, company insiders, big funds and Trump, " +
            "and log their own trades. Be direct and specific, use their numbers, and flag small samples. Give 4-6 short bullet points: " +
            "what's working, what isn't, habits to change, and what to track next. Don't recommend specific stocks to buy or sell, and don't promise returns.")
        putJsonArray("messages") { add(buildJsonObject { put("role", "user"); put("content", "My journal data:\n$facts") }) }
    }
    val raw = try {
        Http.postJson("https://api.anthropic.com/v1/messages", body.toString(),
            mapOf("x-api-key" to apiKey.trim(), "anthropic-version" to "2023-06-01"), timeoutMs = 60_000)
    } catch (e: HttpException) {
        throw IllegalStateException(if (e.code == 401) "API key rejected" else "Claude error ${e.code}")
    }
    val content = Http.json.parseToJsonElement(raw).jsonObject["content"] as? JsonArray ?: return "No reply."
    return content.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }.joinToString("\n").ifBlank { "No reply." }
}

// ---- setup + settings ------------------------------------------------------------------------------

@Composable
private fun SetupPanel(prefs: MarketsPrefs, onSetup: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        HoloPanel(Modifier.fillMaxWidth()) {
            Text("Connect your NexusMarkets server", color = Mk.Text, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text("Markets reads from the small server you run on your Oracle VPS. Enter its address (e.g. http://130.162.188.190:8787) and the API_TOKEN from its .env file.", color = Mk.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            NexusButton("Set up", filled = true) { onSetup() }
        }
        Spacer(Modifier.height(10.dp))
        Text(DISCLAIMER, color = Mk.Muted, fontSize = 11.sp)
    }
}

@Composable
private fun SettingsDialog(prefs: MarketsPrefs, onClose: () -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var url by remember { mutableStateOf(prefs.serverUrl) }
    var token by remember { mutableStateOf(prefs.token) }
    var ip by remember { mutableStateOf(prefs.serverIp) }
    var notify by remember { mutableIntStateOf(prefs.notifyMinScore) }
    var every by remember { mutableIntStateOf(prefs.pollMinutes) }
    var exits by remember { mutableStateOf(prefs.notifyExits) }
    var test by remember { mutableStateOf<String?>(null) }
    val askPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun save(then: () -> Unit = {}) = scope.launch {
        m.prefs.update { it.copy(serverUrl = url.trim(), token = token.trim(), serverIp = ip.trim(), notifyMinScore = notify, pollMinutes = every, notifyExits = exits) }
        then()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Markets settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(url, { url = it }, label = { Text("Server address") }, placeholder = { Text("http://130.162.188.190:8787") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(token, { token = it }, label = { Text("API token") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(ip, { ip = it.trim() }, label = { Text("Server IP (optional)") }, placeholder = { Text("130.162.188.190") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Fill this in if your phone keeps landing on the wrong server (\"chain validation failed\"). Nexus then goes straight to this IP; the HTTPS certificate is still checked.", color = Mk.Muted, fontSize = 11.sp)
                Spacer(Modifier.height(12.dp))
                Text("Notify me about new signals scoring", color = Mk.Muted, fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Off", 60 to "60+", 70 to "70+", 80 to "80+", 90 to "90+").forEach { (v, l) ->
                        Chip(l, notify == v) {
                            notify = v
                            if (v > 0 && Build.VERSION.SDK_INT >= 33) askPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Alerts about stocks you hold", color = Mk.Muted, fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("off" to "Off", "sell" to "Time to sell", "all" to "Getting close too").forEach { (v, l) ->
                        Chip(l, exits == v) {
                            exits = v
                            if (v != "off" && Build.VERSION.SDK_INT >= 33) askPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Check every", color = Mk.Muted, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 60, 120).forEach { v -> Chip("${v}m", every == v) { every = v } }
                }
                Spacer(Modifier.height(12.dp))
                NexusButton("Test connection", accent = Mk.Muted) {
                    test = "Testing…"
                    save { scope.launch { test = runCatching { m.health(); "Connected ✓" }.getOrElse { "Failed: ${it.message ?: it.describe()}" } } }
                }
                test?.let { Text(it, color = if (it.startsWith("Connected")) Mk.Lime else Mk.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = { TextButton({ save { onClose() } }) { Text("Save") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}

// ---- trade dialog ------------------------------------------------------------------------------------

@Composable
fun TradeDialog(start: TradeDraft, onDone: (saved: Boolean) -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf(start) }
    var err by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val num = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    AlertDialog(
        onDismissRequest = { onDone(false) },
        title = { Text(if (d.id == null) "Log a trade" else "Edit trade") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Buy", d.side == "buy", Mk.Lime) { d = d.copy(side = "buy") }
                    Chip("Sell", d.side == "sell", Mk.Danger) { d = d.copy(side = "sell") }
                    Spacer(Modifier.width(10.dp))
                    Chip("Paper", d.kind == "paper", Mk.Magenta) { d = d.copy(kind = "paper") }
                    Chip("Real", d.kind == "real", Mk.Cyan) { d = d.copy(kind = "real") }
                }
                OutlinedTextField(d.ticker, { d = d.copy(ticker = it.uppercase().trim()) }, label = { Text("Ticker (e.g. NVDA)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(d.qty, { d = d.copy(qty = it) }, label = { Text("Shares") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(d.price, { d = d.copy(price = it) }, label = { Text("Price each") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                Text("Price in the stock's own currency (what T212 shows on the order).", color = Mk.Muted, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                    listOf("USD", "EUR", "GBP").forEach { cur -> Chip(cur, d.currency == cur) { d = d.copy(currency = cur) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(d.date, { d = d.copy(date = it) }, label = { Text("Date (yyyy-mm-dd)") }, singleLine = true, modifier = Modifier.weight(1.4f))
                    OutlinedTextField(d.fees, { d = d.copy(fees = it) }, label = { Text("Fees") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                Text("What made you take it?", color = Mk.Muted, fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("congress", "insider", "fund", "trump", "news", "own", "other").forEach { s ->
                        Chip(SOURCE_LABELS[s]!!, d.signal == s, Mk.Magenta) { d = d.copy(signal = s, eventId = if (s == start.signal) start.eventId else null) }
                    }
                }
                if (d.eventId != null) Text("Linked to the feed item you logged it from.", color = Mk.Muted, fontSize = 11.sp)
                if (d.side == "buy") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(d.stop, { d = d.copy(stop = it) }, label = { Text("Stop-loss (optional)") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(d.target, { d = d.copy(target = it) }, label = { Text("Target (optional)") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(d.note, { d = d.copy(note = it) }, label = { Text("Why / plan (optional)") }, modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp))
                err?.let { Text(it, color = Mk.Danger, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                val qty = d.qty.replace(',', '.').toDoubleOrNull()
                val price = d.price.replace(',', '.').toDoubleOrNull()
                val fees = d.fees.replace(',', '.').ifBlank { "0" }.toDoubleOrNull()
                err = when {
                    d.ticker.isBlank() -> "Enter a ticker"
                    qty == null || qty <= 0 -> "Enter how many shares"
                    price == null || price <= 0 -> "Enter the price"
                    fees == null || fees < 0 -> "Fees should be a number"
                    !Regex("""\d{4}-\d{2}-\d{2}""").matches(d.date.trim()) -> "Date as yyyy-mm-dd"
                    else -> null
                }
                if (err != null) return@TextButton
                val t = TradeIn(d.ticker, d.side, qty!!, price!!, d.currency, fees!!, d.date.trim(), d.signal, d.eventId, d.note.ifBlank { null }, d.kind,
                    d.stop.replace(",", ".").toDoubleOrNull(), d.target.replace(",", ".").toDoubleOrNull())
                saving = true
                scope.launch {
                    runCatching { if (d.id == null) m.addTrade(t) else m.editTrade(d.id!!, t) }
                        .onSuccess { onDone(true) }
                        .onFailure { err = it.message ?: it.describe(); saving = false }
                }
            }) { Text(if (saving) "Saving…" else "Save") }
        },
        dismissButton = { TextButton({ onDone(false) }) { Text("Cancel") } },
    )
}

// ---- ticker detail ---------------------------------------------------------------------------------

@Composable
fun Sparkline(values: List<Float>, modifier: Modifier = Modifier) {
    if (values.size < 2) return
    val up = values.last() >= values.first()
    val col = if (up) Mk.Lime else Mk.Danger
    Canvas(modifier) {
        val min = values.min(); val max = values.max(); val span = (max - min).takeIf { it > 0 } ?: 1f
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1)
            val y = size.height - (v - min) / span * size.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, col, style = Stroke(2.dp.toPx()))
        drawCircle(col, 3.dp.toPx(), Offset(size.width, size.height - (values.last() - min) / span * size.height))
    }
}


// ---- skipped list ------------------------------------------------------------------------------------

private fun androidx.compose.foundation.lazy.LazyListScope.skippedItems(
    rep: com.eoinknd16.nexus.markets.SkipsReport, onTicker: (String) -> Unit, onDelete: (Long) -> Unit,
) {
    item {
        HoloPanel(Modifier.fillMaxWidth()) {
            HudLabel("Stocks you passed on")
            Text(
                if (rep.judged == 0) "Tap \"Would skip\" on a feed item or stock page. Nexus then checks whether passing was right, compared with the S&P 500."
                else "${rep.good} of ${rep.judged} skips were right (the stock did worse than the S&P 500).",
                color = Mk.Muted, fontSize = 13.sp,
            )
        }
    }
    items(rep.skips, key = { "skip" + it.id }) { k ->
        Row(Modifier.fillMaxWidth().clickable { onTicker(k.ticker) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${k.ticker} · skipped ${k.decidedOn}" + (k.score?.let { " · score $it" } ?: ""), color = Mk.Text, fontWeight = FontWeight.SemiBold)
                Text(k.verdict, color = when {
                    k.verdict.startsWith("Good") -> Mk.Lime
                    k.verdict.startsWith("Missed") -> Mk.Danger
                    else -> Mk.Muted
                }, fontSize = 12.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(pct(k.returnPct), color = pctColor(k.returnPct), fontWeight = FontWeight.Bold)
                k.spyPct?.let { Text("S&P ${pct(it)}", color = Mk.Muted, fontSize = 11.sp) }
            }
            Spacer(Modifier.width(6.dp))
            IconBtn(Icons.Filled.Delete) { onDelete(k.id) }
        }
    }
}

// ---- search ------------------------------------------------------------------------------------------

@Composable
private fun SearchDialog(onClose: () -> Unit, onPick: (String) -> Unit) {
    val m = appContainer().markets
    var q by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<com.eoinknd16.nexus.markets.SearchHit>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(q) {
        if (q.isBlank()) { hits = emptyList(); return@LaunchedEffect }
        kotlinx.coroutines.delay(300)
        runCatching { m.search(q) }.onSuccess { hits = it; err = null }.onFailure { err = it.message }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Look up a stock") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, label = { Text("Ticker or company name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                err?.let { Text(it, color = Mk.Danger, fontSize = 12.sp) }
                Spacer(Modifier.height(6.dp))
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    hits.forEach { h ->
                        Row(Modifier.fillMaxWidth().clickable { onPick(h.symbol) }.padding(vertical = 8.dp)) {
                            Text(h.symbol, color = Mk.Text, fontWeight = FontWeight.Bold, modifier = Modifier.width(72.dp))
                            Text(h.name.orEmpty(), color = Mk.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = q.isNotBlank(), onClick = { onPick(q.trim().uppercase()) }) { Text("Open ${q.trim().uppercase()}") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}


// ---- daily picks ---------------------------------------------------------------------------------------

@Composable
private fun PickSettingsPanel(st: com.eoinknd16.nexus.markets.PicksSettings, scope: kotlinx.coroutines.CoroutineScope, m: com.eoinknd16.nexus.markets.Markets, onChanged: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    var style by remember(st.style) { mutableStateOf(st.style) }
    var count by remember(st.maxPicks) { mutableIntStateOf(st.maxPicks) }
    var floor by remember(st.minScore) { mutableIntStateOf(st.minScore) }
    var every by remember(st.interval) { mutableStateOf(st.interval) }
    var nextAt by remember(st.nextAt) { mutableStateOf(st.nextAt) }
    var msg by remember { mutableStateOf<String?>(null) }
    val rebuilt: String? = null
    val styles = listOf(
        "spec" to "High-risk bets", "swing" to "Swing trades", "growth" to "Growth", "quality" to "Long-term holds",
    )
    DeckPanel(Modifier.fillMaxWidth(), strong = true, onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Hud("Pick settings")
                Heading(styles.firstOrNull { it.first == style }?.second ?: style, size = 18.sp, weight = FontWeight.SemiBold)
                Text("Up to $count picks · score $floor+ · ${st.options[every] ?: every}", color = Mk.Muted, fontSize = 12.sp)
            }
            Text(if (open) "Close" else "Change", color = Mk.Cyan, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        if (open) {
            Spacer(Modifier.height(14.dp))
            Hud("What kind of picks", size = 10.sp)
            Spacer(Modifier.height(6.dp))
            styles.forEach { (k, l) ->
                val on = style == k
                val accent = if (k == "spec") Mk.Magenta else Mk.Cyan
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (on) accent.copy(alpha = 0.1f) else Color.Transparent)
                        .border(1.dp, if (on) accent else Mk.Line, RoundedCornerShape(10.dp))
                        .clickable {
                            if (!on) { style = k; msg = rebuilt; scope.launch { runCatching { m.setPicksStyle(k) }.onSuccess { onChanged() }.onFailure { msg = it.message } } }
                        }.padding(12.dp),
                ) {
                    Text((st.styles[k] ?: l), color = if (on) accent else Mk.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    st.styleHints[k]?.let { Text(it, color = Mk.Muted, fontSize = 12.sp) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Hud("How many picks at most", size = 10.sp)
            Row(Modifier.padding(vertical = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1, 3, 5, 8, 10).forEach { n ->
                    Chip("$n", count == n) { if (count != n) { count = n; msg = rebuilt; scope.launch { runCatching { m.setPicksLimits(maxPicks = n) }.onSuccess { onChanged() }.onFailure { msg = it.message } } } }
                }
            }
            Hud("Minimum score", size = 10.sp)
            Row(Modifier.padding(vertical = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(50, 55, 60, 65, 70, 75).forEach { n ->
                    Chip("$n+", floor == n) { if (floor != n) { floor = n; msg = rebuilt; scope.launch { runCatching { m.setPicksLimits(minScore = n) }.onSuccess { onChanged() }.onFailure { msg = it.message } } } }
                }
            }
            Text("Lower lets more through but weaker; higher means fewer, stronger picks (sometimes none).", color = Mk.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))
            Hud("Refresh the list", size = 10.sp)
            Row(Modifier.padding(vertical = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("hourly" to "Hourly", "4h" to "Every 4h", "daily" to "Daily", "weekly" to "Weekly").forEach { (k, l) ->
                    Chip(l, every == k) { every = k; scope.launch { runCatching { m.setPicksInterval(k) }.onSuccess { nextAt = it.nextAt } } }
                }
            }
            val next = nextAt?.let { java.text.SimpleDateFormat("EEE HH:mm", java.util.Locale.getDefault()).format(java.util.Date((it * 1000).toLong())) }
            Text(listOfNotNull(st.options[every], next?.let { "next around $it" }).joinToString(" · "), color = Mk.Muted, fontSize = 12.sp)
            if (every == "hourly" || every == "4h") Text("Hourly and 4-hourly only run on weekdays while the US market is open.", color = Mk.Muted, fontSize = 11.sp)
        }
        msg?.let { Text(it, color = Mk.Amber, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

@Composable
private fun PicksTab(reload: Int, onTicker: (String) -> Unit, onLog: (TradeDraft) -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    var bump by remember { mutableIntStateOf(0) }
    val (p, err, busy) = loader("$reload:$bump") { m.loadPicks() }
    var showRejected by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (busy && p == null) item { Loading() }
        err?.let { item { ErrorText(it) } }
        p?.let { resp ->
            val t = resp.today
            item { PickSettingsPanel(resp.settings, scope, m) { bump++ } }
            item { PicksRebuildBar(resp.progress) { bump++ } }
            item { FullScanCard(reload) }
            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    when {
                        t.day == null -> "The first list is built at the next refresh time. Check back then."
                        t.picks.isEmpty() -> "Nothing cleared every check on ${t.day}. That's a normal answer: no list beats a weak list."
                        else -> "${t.day} · ${t.styleLabel ?: ""} · ${t.picks.size} of ${t.considered} stocks cleared every check" +
                            (if (t.fromScreen > 0) " (${t.fromScreen} from the market-wide screen, ${t.fromSignals} from trade signals)" else "") +
                            ". Paper-trade them first."
                    },
                    color = Mk.Muted, fontSize = 13.sp,
                )
            }
            items(t.picks, key = { "pick" + it.ticker }) { pk ->
                HoloPanel(Modifier.fillMaxWidth().clickable { onTicker(pk.ticker) }, padding = 12.dp, accent = scoreColor(pk.score)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ScorePill(pk.score)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pk.ticker, color = Mk.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            pk.name?.let { Text(it, color = Mk.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                        pk.price?.let { Text("$" + "%.2f".format(it), color = Mk.Text, fontSize = 15.sp) }
                    }
                    Text(pk.verdict, color = Mk.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    pk.origin?.let { o ->
                        Text(
                            when (o) {
                                "screen" -> "Found by the market-wide screen (momentum and quality)"
                                "both" -> "Strong on the screen and has recent insider/politician buying"
                                else -> "Found through insider, politician or fund buying"
                            },
                            color = Mk.Cyan, fontSize = 12.sp,
                        )
                    }
                    pk.reasons.forEach { r ->
                        Text(r, color = if (r.startsWith("−")) Mk.Danger.copy(alpha = 0.9f) else Mk.Text.copy(alpha = 0.85f), fontSize = 12.sp)
                    }
                    pk.plan?.let { pl ->
                        Spacer(Modifier.height(6.dp))
                        if (pl.stop != null && pl.target != null) {
                            Row(Modifier.fillMaxWidth()) {
                                Column(Modifier.weight(1f)) { Text("Stop-loss", color = Mk.Muted, fontSize = 11.sp); Text("$" + "%.2f".format(pl.stop) + " (${"%.0f".format(pl.stopPct ?: 0.0)}%)", color = Mk.Danger, fontSize = 13.sp) }
                                Column(Modifier.weight(1f)) { Text("Target", color = Mk.Muted, fontSize = 11.sp); Text("$" + "%.2f".format(pl.target) + " (+${"%.0f".format(pl.targetPct ?: 0.0)}%)", color = Mk.Lime, fontSize = 13.sp) }
                                Column(Modifier.weight(1f)) { Text("Give it", color = Mk.Muted, fontSize = 11.sp); Text(pl.horizon.orEmpty(), color = Mk.Text, fontSize = 13.sp) }
                            }
                            Text("Practice plan: sell if it hits either level, or reassess when the time's up.", color = Mk.Muted, fontSize = 10.sp)
                        } else pl.horizon?.let { Text("Hold for $it", color = Mk.Muted, fontSize = 12.sp) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexusButton("Paper trade", accent = Mk.Magenta) {
                            onLog(TradeDraft(ticker = pk.ticker, price = pk.price?.toString().orEmpty(), kind = "paper", signal = "other",
                                note = "Daily pick ${t.day}, score ${pk.score}" + (pk.plan?.let { pl ->
                                    if (pl.stop != null && pl.target != null) ". Plan: stop ${"%.2f".format(pl.stop)}, target ${"%.2f".format(pl.target)}, ${pl.horizon}" else ""
                                } ?: "")))
                        }
                        var skipped by remember(pk.ticker) { mutableStateOf<String?>(null) }
                        NexusButton(skipped ?: "Would skip", accent = Mk.Amber, enabled = skipped == null) {
                            skipped = "Saving…"
                            scope.launch {
                                skipped = runCatching { m.addSkip(com.eoinknd16.nexus.markets.SkipIn(pk.ticker, pk.price, null, pk.score, "Daily pick ${t.day}")); "Skipped ✓" }.getOrElse { "Failed" }
                            }
                        }
                    }
                }
            }
            if (t.rejected.isNotEmpty()) item {
                Text((if (showRejected) "Hide" else "Show") + " the ${t.rejected.size} that didn't make it", color = Mk.Cyan, fontSize = 13.sp,
                    modifier = Modifier.clickable { showRejected = !showRejected }.padding(vertical = 4.dp))
                if (showRejected) t.rejected.forEach { r ->
                    Row(Modifier.fillMaxWidth().clickable { onTicker(r.ticker) }.padding(vertical = 3.dp)) {
                        Text(r.ticker, color = Mk.Text, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(70.dp))
                        Text("${r.score} · ${r.why}", color = Mk.Muted, fontSize = 12.sp)
                    }
                }
            }
            item {
                val tr = resp.track
                HoloPanel(Modifier.fillMaxWidth()) {
                    HudLabel("How past picks did")
                    if (tr.judged == 0) Text("Results show up a week after the first picks. This is the real test of whether the picks are any good.", color = Mk.Muted, fontSize = 13.sp)
                    else {
                        Text("${tr.beatSpy} of ${tr.judged} beat the S&P 500 since they were picked", color = Mk.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("Average ${pct(tr.avgReturnPct)} vs S&P 500 ${pct(tr.avgSpyPct)}", color = Mk.Muted, fontSize = 13.sp)
                    }
                    tr.history.take(15).forEach { h ->
                        Row(Modifier.fillMaxWidth().clickable { onTicker(h.ticker) }.padding(vertical = 3.dp)) {
                            Text("${h.day.substring(5)} ${h.ticker}", color = Mk.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(pct(h.returnPct), color = pctColor(h.returnPct), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("  S&P ${pct(h.spyPct)}", color = Mk.Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
            item { Text(DISCLAIMER, color = Mk.Muted, fontSize = 11.sp) }
        }
    }
}


// ---- watchlist -------------------------------------------------------------------------------------------

@Composable
private fun WatchTab(reload: Int, onTicker: (String) -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    var local by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var addErr by remember { mutableStateOf<String?>(null) }
    val (w, err, busy) = loader(reload to local) { m.watchlist() }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 90.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (busy && w == null) item { Loading() }
            err?.let { item { ErrorText(it) } }
            addErr?.let { item { ErrorText(it) } }
            w?.let { list ->
                if (list.items.isEmpty()) item {
                    HoloPanel(Modifier.fillMaxWidth()) {
                        Text("Track the companies you're interested in", color = Mk.Text, fontWeight = FontWeight.SemiBold)
                        Text("Add a stock here or tap Watch on any stock page. Nexus scores it every day so you can see the trend, and alerts you when insiders, politicians or funds trade it, when it files something important, before its results and when it moves 8%+ in a day.", color = Mk.Muted, fontSize = 13.sp)
                    }
                }
                items(list.items, key = { "w" + it.ticker }) { it2 -> WatchRow(it2, onTicker) { scope.launch { runCatching { m.removeWatch(it2.ticker) }; local++ } } }
            }
        }
        NexusButton("Add stock", Modifier.align(Alignment.BottomEnd).padding(16.dp), icon = Icons.Filled.Add, filled = true) { adding = true }
    }
    if (adding) SearchDialog(onClose = { adding = false }) { sym ->
        adding = false
        scope.launch {
            runCatching { m.addWatch(sym) }.onSuccess { addErr = null }.onFailure { addErr = "Couldn't add $sym: ${it.message}" }
            local++
        }
    }
}

@Composable
private fun WatchRow(w: com.eoinknd16.nexus.markets.WatchItem, onTicker: (String) -> Unit, onRemove: () -> Unit) {
    var open by remember(w.ticker) { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    HoloPanel(Modifier.fillMaxWidth().clickable { open = !open }, padding = 12.dp, accent = w.score?.let { scoreColor(it) } ?: Mk.Cyan) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(w.ticker, color = Mk.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("${price(w.price)} · today ${pct(w.dayPct)}", color = Mk.Muted, fontSize = 12.sp)
            }
            if (w.scoreHistory.size >= 2) MiniSpark(w.scoreHistory.map { it.score.toDouble() }, Modifier.width(70.dp).height(26.dp).padding(horizontal = 6.dp))
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    w.scoreChange?.takeIf { it != 0 }?.let { d ->
                        Text((if (d > 0) "▲" else "▼") + abs(d), color = if (d > 0) Mk.Lime else Mk.Danger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                    }
                    w.score?.let { ScorePill(it) } ?: Text("scoring…", color = Mk.Muted, fontSize = 12.sp)
                }
                Text("${pct(w.sinceAddedPct)} since added", color = pctColor(w.sinceAddedPct), fontSize = 11.sp)
            }
        }
        w.alerts.firstOrNull()?.let { a ->
            Text(a.text, color = levelColor(a.level), fontSize = 13.sp, maxLines = if (open) 4 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        }
        if (open) {
            w.verdict?.let { Text(it, color = Mk.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp)) }
            w.breakdown.forEach { Text(it, color = if (it.startsWith("−")) Mk.Danger.copy(alpha = 0.9f) else Mk.Text.copy(alpha = 0.85f), fontSize = 12.sp) }
            if (w.scoreHistory.size >= 2) {
                Text("Score over time", color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                MiniSpark(w.scoreHistory.map { it.score.toDouble() }, Modifier.fillMaxWidth().height(50.dp))
                Row(Modifier.fillMaxWidth()) {
                    Text(w.scoreHistory.first().day.substring(5), color = Mk.Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                    Text("${w.scoreHistory.minOf { it.score }}–${w.scoreHistory.maxOf { it.score }}", color = Mk.Muted, fontSize = 10.sp)
                    Spacer(Modifier.weight(1f))
                    Text(w.scoreHistory.last().day.substring(5), color = Mk.Muted, fontSize = 10.sp)
                }
            }
            if (w.alerts.size > 1) {
                Text("Recent updates", color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                w.alerts.forEach { a ->
                    val day = java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date((a.at * 1000).toLong()))
                    Text("$day · ${a.text}", color = levelColor(a.level), fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 1.dp).clickable(enabled = a.url != null) { a.url?.let { u -> runCatching { uri.openUri(u) } } })
                }
            }
            Text("Watching since ${w.addedOn}" + (w.addedPrice?.let { " at ${price(it)}" } ?: ""), color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NexusButton("Open ${w.ticker}") { onTicker(w.ticker) }
                NexusButton("Remove", accent = Mk.Danger) { confirm = true }
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Stop watching ${w.ticker}?") },
        text = { Text("Its score history and updates are removed too.") },
        confirmButton = { TextButton({ confirm = false; onRemove() }) { Text("Remove") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } },
    )
}


// ---- portfolio value -------------------------------------------------------------------------------------

@Composable
private fun PortfolioPanel(kind: String, reloadKey: Int, onTicker: (String) -> Unit) {
    val m = appContainer().markets
    val scope = rememberCoroutineScope()
    var bump by remember { mutableIntStateOf(0) }
    val (pf, err, busy) = loader(Triple(kind, reloadKey, bump)) { m.portfolio(kind) }
    var editStart by remember { mutableStateOf(false) }
    var showPositions by remember(kind) { mutableStateOf(false) }
    HoloPanel(Modifier.fillMaxWidth(), accent = if (kind == "paper") Mk.Magenta else Mk.Cyan) {
        HudLabel(if (kind == "paper") "Paper portfolio" else "Trading 212 portfolio", color = if (kind == "paper") Mk.Magenta else Mk.Cyan)
        if (busy && pf == null) Loading()
        err?.let { Text(it, color = Mk.Danger, fontSize = 13.sp) }
        pf?.let { p ->
            p.error?.let { Text(it, color = Mk.Amber, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
            if (p.error == null) {
                val cur = p.currency
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
                    Text(cash(p.totalValue, cur), color = Mk.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    val pl = p.unrealizedPl
                    if (p.totalReturnPct != null) Text("${pct(p.totalReturnPct)} overall", color = pctColor(p.totalReturnPct), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    else if (pl != null) Text((if (pl >= 0) "+" else "") + cash(pl, cur) + " open P/L", color = pctColor(pl), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Column(Modifier.weight(1f)) { Text("Cash", color = Mk.Muted, fontSize = 11.sp); Text(cash(p.cash, cur), color = Mk.Text, fontSize = 14.sp) }
                    Column(Modifier.weight(1f)) { Text("Invested", color = Mk.Muted, fontSize = 11.sp); Text(cash(p.investedValue, cur), color = Mk.Text, fontSize = 14.sp) }
                    Column(Modifier.weight(1f)) {
                        Text("Open P/L", color = Mk.Muted, fontSize = 11.sp)
                        Text(cash(p.unrealizedPl, cur), color = pctColor(p.unrealizedPl), fontSize = 14.sp)
                    }
                    p.realizedPl?.let { rp -> Column(Modifier.weight(1f)) { Text("Realised", color = Mk.Muted, fontSize = 11.sp); Text(cash(rp, cur), color = pctColor(rp), fontSize = 14.sp) } }
                }
                if (p.history.size >= 2) {
                    Spacer(Modifier.height(8.dp))
                    MiniSpark(p.history.map { it.value }, Modifier.fillMaxWidth().height(60.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Text(p.history.first().day, color = Mk.Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                        Text(p.history.last().day, color = Mk.Muted, fontSize = 10.sp)
                    }
                } else Text("The value chart builds up one point a day.", color = Mk.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                if (p.positions.isNotEmpty()) {
                    Text((if (showPositions) "Hide" else "Show") + " ${p.positions.size} position${if (p.positions.size > 1) "s" else ""}", color = Mk.Cyan, fontSize = 13.sp,
                        modifier = Modifier.clickable { showPositions = !showPositions }.padding(vertical = 6.dp))
                    if (showPositions) p.positions.forEach { ps ->
                        Row(Modifier.fillMaxWidth().clickable { onTicker(ps.ticker) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(ps.ticker, color = Mk.Text, fontWeight = FontWeight.SemiBold)
                                Text("${ps.quantity?.let { "%.4f".format(it).trimEnd('0').trimEnd('.') } ?: "?"} @ ${price(ps.averagePrice)} → ${price(ps.currentPrice)} ${ps.priceCurrency.orEmpty()}", color = Mk.Muted, fontSize = 11.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(cash(ps.value, cur), color = Mk.Text, fontSize = 14.sp)
                                Text(pct(ps.profitLossPct), color = pctColor(ps.profitLossPct), fontSize = 12.sp)
                            }
                        }
                    }
                }
                if (kind == "paper") {
                    Text("Started with ${cash(p.startCash, cur)} · change", color = Mk.Muted, fontSize = 11.sp,
                        modifier = Modifier.clickable { editStart = true }.padding(top = 4.dp))
                }
                p.note?.let { Text(it, color = Mk.Muted, fontSize = 10.sp) }
            }
        }
    }
    if (editStart) {
        var amount by remember { mutableStateOf(pf?.startCash?.let { "%.0f".format(it) } ?: "10000") }
        var cur by remember { mutableStateOf(pf?.currency ?: "EUR") }
        AlertDialog(
            onDismissRequest = { editStart = false },
            title = { Text("Paper starting balance") },
            text = {
                Column {
                    OutlinedTextField(amount, { amount = it }, label = { Text("Amount") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                        listOf("EUR", "USD", "GBP").forEach { c -> Chip(c, cur == c) { cur = c } }
                    }
                    Text("Your paper cash = this, minus paper buys, plus paper sells.", color = Mk.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = {
                TextButton({
                    val a = amount.replace(",", ".").toDoubleOrNull()
                    if (a != null && a > 0) scope.launch { runCatching { m.setPaperStart(a, cur) }; bump++ }
                    editStart = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton({ editStart = false }) { Text("Cancel") } },
        )
    }
}
