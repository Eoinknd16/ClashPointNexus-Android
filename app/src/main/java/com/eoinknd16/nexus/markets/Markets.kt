package com.eoinknd16.nexus.markets

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.eoinknd16.nexus.R
import com.eoinknd16.nexus.core.Http
import com.eoinknd16.nexus.core.HttpException
import com.eoinknd16.nexus.core.JsonStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Markets: a feed of trades by US politicians, company insiders, big funds and
 * Trump's disclosures, plus your own trade journal. The data comes from your
 * NexusMarkets server (github.com/Eoinknd16/NexusMarkets) on the Oracle VPS.
 * Nothing here talks to Trading 212 or can place a trade.
 */
@Serializable
data class MarketsPrefs(
    /** e.g. http://130.162.188.190:8787 */
    val serverUrl: String = "",
    val token: String = "",
    /** Optional: connect to this IP for the server's host name, bypassing the phone's DNS. */
    val serverIp: String = "",
    /** Notify about new items scoring at least this much. 0 = off. */
    val notifyMinScore: Int = 70,
    val pollMinutes: Int = 30,
    /** created_at of the newest item already notified about (server time, seconds). */
    val lastNotified: Double = 0.0,
    val lastSeenFeed: Double = 0.0,
    /** Notify when the daily picks are ready. */
    val notifyPicks: Boolean = true,
    val lastPicksDay: String = "",
    val lastPicksSet: String = "",
    val notifyWatch: Boolean = true,
    val lastWatchAlert: Double = 0.0,
    /** Alerts about stocks you hold: "off", "sell" (time to sell / take profit) or "all" (also when one's getting close). */
    val notifyExits: String = "sell",
    val lastExitAlert: Double = 0.0,
) {
    val ready: Boolean get() = serverUrl.isNotBlank()
}

@Serializable
data class T212(val available: Boolean = false, val ticker: String? = null, val name: String? = null, val currency: String? = null)

@Serializable
data class Perf(
    @kotlinx.serialization.SerialName("from_price") val fromPrice: Double? = null,
    val price: Double? = null,
    @kotlinx.serialization.SerialName("change_pct") val changePct: Double? = null,
    val currency: String? = null,
)

@Serializable
data class MarketEvent(
    val id: String,
    val source: String,
    val actor: String,
    val side: String,
    val title: String,
    val ticker: String? = null,
    val asset: String? = null,
    @kotlinx.serialization.SerialName("amount_low") val amountLow: Double? = null,
    @kotlinx.serialization.SerialName("amount_high") val amountHigh: Double? = null,
    @kotlinx.serialization.SerialName("traded_on") val tradedOn: String? = null,
    @kotlinx.serialization.SerialName("disclosed_on") val disclosedOn: String? = null,
    val url: String? = null,
    val score: Int = 0,
    val reasons: List<String> = emptyList(),
    @kotlinx.serialization.SerialName("created_at") val createdAt: Double = 0.0,
    val t212: T212? = null,
    @kotlinx.serialization.SerialName("since_disclosed") val sinceDisclosed: Perf? = null,
    val detail: Map<String, JsonElement> = emptyMap(),
) {
    /** A detail field as text ("CEO", "12.5"), or null. */
    fun d(key: String): String? = (detail[key] as? JsonPrimitive)?.takeUnless { it is kotlinx.serialization.json.JsonNull }?.content
}

@Serializable
data class Feed(val items: List<MarketEvent> = emptyList(), val credit: String? = null, val now: Double = 0.0)

@Serializable
data class HotTicker(val ticker: String, val sources: Int = 0, val n: Int = 0, val top: Int = 0)

@Serializable
data class Summary(
    val top: List<MarketEvent> = emptyList(),
    val counts: Map<String, Int> = emptyMap(),
    val hot: List<HotTicker> = emptyList(),
    val credit: String? = null,
)

@Serializable
data class NewsItem(val title: String? = null, val url: String? = null, val source: String? = null, val published: String? = null)

@Serializable
data class Quote(val price: Double? = null, @kotlinx.serialization.SerialName("prev_close") val prevClose: Double? = null, val currency: String? = null, val name: String? = null)

@Serializable
data class TickerInfo(
    val symbol: String,
    val quote: Quote? = null,
    /** [["2026-01-02", 123.4], ...] */
    val series: List<JsonArray> = emptyList(),
    val events: List<MarketEvent> = emptyList(),
    val news: List<NewsItem> = emptyList(),
    val t212: T212? = null,
) {
    val closes: List<Float> get() = series.mapNotNull { (it.getOrNull(1) as? JsonPrimitive)?.content?.toFloatOrNull() }
}

// ---- journal --------------------------------------------------------------------------------

@Serializable
data class TradeIn(
    val ticker: String,
    val side: String,
    val qty: Double,
    val price: Double,
    val currency: String? = null,
    val fees: Double = 0.0,
    @kotlinx.serialization.SerialName("traded_on") val tradedOn: String,
    val signal: String = "own",
    @kotlinx.serialization.SerialName("event_id") val eventId: String? = null,
    val note: String? = null,
    /** "paper" (practice) or "real". */
    val kind: String = "paper",
    /** Paper trades: sold automatically at these prices (when auto-sell is on). */
    val stop: Double? = null,
    val target: Double? = null,
)

@Serializable
data class Trade(
    val id: Long,
    val ticker: String,
    val side: String,
    val qty: Double,
    val price: Double,
    val currency: String? = null,
    val fees: Double = 0.0,
    @kotlinx.serialization.SerialName("traded_on") val tradedOn: String,
    val signal: String = "own",
    @kotlinx.serialization.SerialName("event_id") val eventId: String? = null,
    val note: String? = null,
    val kind: String = "real",
) {
    fun toIn() = TradeIn(ticker, side, qty, price, currency, fees, tradedOn, signal, eventId, note, kind)
}

@Serializable
data class SkipIn(
    val ticker: String,
    val price: Double? = null,
    @kotlinx.serialization.SerialName("event_id") val eventId: String? = null,
    val score: Int? = null,
    val note: String? = null,
)

@Serializable
data class Skip(
    val id: Long,
    val ticker: String,
    val price: Double? = null,
    @kotlinx.serialization.SerialName("decided_on") val decidedOn: String,
    val score: Int? = null,
    val note: String? = null,
    @kotlinx.serialization.SerialName("price_now") val priceNow: Double? = null,
    @kotlinx.serialization.SerialName("return_pct") val returnPct: Double? = null,
    @kotlinx.serialization.SerialName("spy_pct") val spyPct: Double? = null,
    val days: Int = 0,
    val verdict: String = "",
)

@Serializable
data class SkipsReport(val skips: List<Skip> = emptyList(), val judged: Int = 0, val good: Int = 0)

@Serializable
data class Review(
    val symbol: String,
    val name: String? = null,
    val score: Int = 0,
    val verdict: String = "",
    val breakdown: List<String> = emptyList(),
    @kotlinx.serialization.SerialName("signals_90d") val signals90d: Int = 0,
    val note: String? = null,
    /** Set when the stock is in the current picks list: its score at the time it was picked. */
    val pick: PickRef? = null,
    val tags: List<String> = emptyList(),
    @kotlinx.serialization.SerialName("scored_at") val scoredAt: Double? = null,
)

@Serializable
data class PickRef(val day: String? = null, val score: Int = 0, @kotlinx.serialization.SerialName("built_at") val builtAt: Double? = null)

@Serializable
data class Pick(
    val ticker: String,
    val name: String? = null,
    val score: Int = 0,
    val verdict: String = "",
    val price: Double? = null,
    val reasons: List<String> = emptyList(),
    /** "screen", "signal" or "both". */
    val origin: String? = null,
    val plan: PickPlan? = null,
)

@Serializable
data class PickPlan(
    val stop: Double? = null,
    val target: Double? = null,
    @kotlinx.serialization.SerialName("stop_pct") val stopPct: Double? = null,
    @kotlinx.serialization.SerialName("target_pct") val targetPct: Double? = null,
    val horizon: String? = null,
)

@Serializable
data class Rejected(val ticker: String, val score: Int = 0, val why: String = "")

@Serializable
data class PicksToday(
    val day: String? = null,
    val picks: List<Pick> = emptyList(),
    val considered: Int = 0,
    val rejected: List<Rejected> = emptyList(),
    val pending: Boolean = false,
    @kotlinx.serialization.SerialName("from_screen") val fromScreen: Int = 0,
    @kotlinx.serialization.SerialName("from_signals") val fromSignals: Int = 0,
    val style: String? = null,
    @kotlinx.serialization.SerialName("style_label") val styleLabel: String? = null,
)

@Serializable
data class PastPick(
    val day: String,
    val ticker: String,
    val score: Int = 0,
    val price: Double? = null,
    @kotlinx.serialization.SerialName("return_pct") val returnPct: Double? = null,
    @kotlinx.serialization.SerialName("spy_pct") val spyPct: Double? = null,
)

@Serializable
data class PickTrack(
    val history: List<PastPick> = emptyList(),
    val judged: Int = 0,
    @kotlinx.serialization.SerialName("beat_spy") val beatSpy: Int = 0,
    @kotlinx.serialization.SerialName("avg_return_pct") val avgReturnPct: Double? = null,
    @kotlinx.serialization.SerialName("avg_spy_pct") val avgSpyPct: Double? = null,
)

@Serializable
data class PicksSettings(
    val interval: String = "daily",
    val options: Map<String, String> = emptyMap(),
    @kotlinx.serialization.SerialName("last_built") val lastBuilt: Double? = null,
    @kotlinx.serialization.SerialName("next_at") val nextAt: Double? = null,
    val style: String = "swing",
    val styles: Map<String, String> = emptyMap(),
    @kotlinx.serialization.SerialName("style_hints") val styleHints: Map<String, String> = emptyMap(),
    @kotlinx.serialization.SerialName("max_picks") val maxPicks: Int = 5,
    @kotlinx.serialization.SerialName("min_score") val minScore: Int = 60,
)

@Serializable
data class PicksResponse(
    val today: PicksToday = PicksToday(),
    val track: PickTrack = PickTrack(),
    val settings: PicksSettings = PicksSettings(),
    val progress: PicksProgress = PicksProgress(),
)

@Serializable
data class PicksProgress(
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val style: String? = null,
    @kotlinx.serialization.SerialName("eta_s") val etaS: Int? = null,
    @kotlinx.serialization.SerialName("finished_at") val finishedAt: Double? = null,
    @kotlinx.serialization.SerialName("took_s") val tookS: Int? = null,
)

@Serializable
data class WatchAlert(
    val id: Long = 0,
    val ticker: String,
    val at: Double = 0.0,
    val kind: String = "",
    val level: String = "info",
    val text: String = "",
    val url: String? = null,
)

@Serializable
data class ScorePoint(val day: String, val score: Int)

@Serializable
data class WatchItem(
    val ticker: String,
    @kotlinx.serialization.SerialName("added_on") val addedOn: String = "",
    @kotlinx.serialization.SerialName("added_price") val addedPrice: Double? = null,
    val note: String? = null,
    val price: Double? = null,
    @kotlinx.serialization.SerialName("day_pct") val dayPct: Double? = null,
    @kotlinx.serialization.SerialName("since_added_pct") val sinceAddedPct: Double? = null,
    val score: Int? = null,
    @kotlinx.serialization.SerialName("score_change") val scoreChange: Int? = null,
    @kotlinx.serialization.SerialName("score_history") val scoreHistory: List<ScorePoint> = emptyList(),
    val verdict: String? = null,
    val breakdown: List<String> = emptyList(),
    val alerts: List<WatchAlert> = emptyList(),
)

@Serializable
data class WatchList(val items: List<WatchItem> = emptyList())

@Serializable
data class WatchAlerts(val alerts: List<WatchAlert> = emptyList(), val now: Double = 0.0)

// ---- when to sell ----
@Serializable
data class ExitReason(val code: String = "", val weight: Int = 0, val text: String = "")

@Serializable
data class ExitItem(
    val kind: String = "paper",
    val ticker: String,
    val quantity: Double? = null,
    @kotlinx.serialization.SerialName("average_price") val averagePrice: Double? = null,
    /** sell | profit | watch | hold | unknown */
    val action: String = "hold",
    val label: String = "",
    val reasons: List<ExitReason> = emptyList(),
    val price: Double? = null,
    val currency: String? = null,
    val days: Int? = null,
    @kotlinx.serialization.SerialName("return_pct") val returnPct: Double? = null,
    val style: String = "swing",
    @kotlinx.serialization.SerialName("style_label") val styleLabel: String = "",
    @kotlinx.serialization.SerialName("style_from") val styleFrom: String = "default",
    val stop: Double? = null,
    @kotlinx.serialization.SerialName("stop_from") val stopFrom: String = "auto",
    val target: Double? = null,
    @kotlinx.serialization.SerialName("target_from") val targetFrom: String = "auto",
    @kotlinx.serialization.SerialName("auto_sell") val autoSell: List<String> = emptyList(),
    /** You chose to keep holding through the reasons showing now. */
    val kept: Boolean = false,
) {
    val urgent: Boolean get() = !kept && (action == "sell" || action == "profit")
}

@Serializable
data class ExitCheck(val items: List<ExitItem> = emptyList(), val errors: List<String> = emptyList(), val styles: Map<String, String> = emptyMap())

@Serializable
data class ExitAlert(val kind: String = "paper", val ticker: String, val at: Double = 0.0, val action: String = "", val title: String = "", val text: String = "")

@Serializable
data class ExitAlerts(val alerts: List<ExitAlert> = emptyList(), val now: Double = 0.0)

@Serializable
data class PortfolioPosition(
    val ticker: String,
    val name: String? = null,
    val quantity: Double? = null,
    @kotlinx.serialization.SerialName("average_price") val averagePrice: Double? = null,
    @kotlinx.serialization.SerialName("current_price") val currentPrice: Double? = null,
    @kotlinx.serialization.SerialName("price_currency") val priceCurrency: String? = null,
    val value: Double? = null,
    val cost: Double? = null,
    @kotlinx.serialization.SerialName("profit_loss") val profitLoss: Double? = null,
    @kotlinx.serialization.SerialName("profit_loss_pct") val profitLossPct: Double? = null,
    val stop: Double? = null,
    val target: Double? = null,
    @kotlinx.serialization.SerialName("group_id") val groupId: Long? = null,
)

@Serializable
data class ValuePoint(val day: String, val value: Double)

@Serializable
data class Portfolio(
    val kind: String = "paper",
    val currency: String? = null,
    @kotlinx.serialization.SerialName("total_value") val totalValue: Double? = null,
    val cash: Double? = null,
    @kotlinx.serialization.SerialName("start_cash") val startCash: Double? = null,
    @kotlinx.serialization.SerialName("invested_cost") val investedCost: Double? = null,
    @kotlinx.serialization.SerialName("invested_value") val investedValue: Double? = null,
    @kotlinx.serialization.SerialName("unrealized_pl") val unrealizedPl: Double? = null,
    @kotlinx.serialization.SerialName("realized_pl") val realizedPl: Double? = null,
    @kotlinx.serialization.SerialName("total_return_pct") val totalReturnPct: Double? = null,
    val positions: List<PortfolioPosition> = emptyList(),
    val history: List<ValuePoint> = emptyList(),
    val note: String? = null,
    val error: String? = null,
    @kotlinx.serialization.SerialName("cash_added") val cashAdded: Double? = null,
    val settings: PaperSettings? = null,
    val stats: PaperStats? = null,
    val runs: List<PaperRun> = emptyList(),
)

@Serializable
data class PaperSettings(
    @kotlinx.serialization.SerialName("start_cash") val startCash: Double = 10000.0,
    val currency: String = "EUR",
    @kotlinx.serialization.SerialName("fx_fee") val fxFee: Boolean = true,
    @kotlinx.serialization.SerialName("auto_stop") val autoStop: Boolean = true,
    val run: Int = 1,
    val started: String? = null,
)

@Serializable
data class PaperStats(
    val trades: Int = 0,
    val closed: Int = 0,
    val wins: Int = 0,
    @kotlinx.serialization.SerialName("win_rate") val winRate: Int? = null,
    @kotlinx.serialization.SerialName("max_drawdown_pct") val maxDrawdownPct: Double? = null,
    @kotlinx.serialization.SerialName("fx_fees") val fxFees: Double? = null,
)

@Serializable
data class PaperRun(
    val run: Int = 0,
    val started: String? = null,
    val ended: String? = null,
    @kotlinx.serialization.SerialName("start_cash") val startCash: Double? = null,
    val currency: String? = null,
    @kotlinx.serialization.SerialName("final_value") val finalValue: Double? = null,
    @kotlinx.serialization.SerialName("return_pct") val returnPct: Double? = null,
    val trades: Int? = null,
)

// ---- nightly scan ----
@Serializable
data class ScanLast(
    @kotlinx.serialization.SerialName("finished_at") val finishedAt: Double? = null,
    @kotlinx.serialization.SerialName("took_s") val tookS: Int? = null,
    val count: Int? = null,
    val universe: Int? = null,
    val missing: Int? = null,
)

@Serializable
data class ScanProgress(
    val running: Boolean = false,
    val stage: String? = null,
    val done: Int = 0,
    val total: Int = 0,
    val cached: Int = 0,
    @kotlinx.serialization.SerialName("eta_s") val etaS: Int? = null,
    val forced: Boolean = false,
    val interrupted: Boolean = false,
)

@Serializable
data class ScanSources(
    val finnhub: Boolean = false,
    val sec: Boolean = false,
    @kotlinx.serialization.SerialName("t212_instruments") val t212Instruments: Int = 0,
    @kotlinx.serialization.SerialName("t212_trading") val t212Trading: Boolean = false,
)

@Serializable
data class ScanStatus(
    val last: ScanLast = ScanLast(),
    @kotlinx.serialization.SerialName("next_at") val nextAt: Double? = null,
    @kotlinx.serialization.SerialName("ready_by") val readyBy: String = "08:00",
    @kotlinx.serialization.SerialName("start_hours_before") val startHoursBefore: Int = 5,
    val progress: ScanProgress = ScanProgress(),
    @kotlinx.serialization.SerialName("picks_progress") val picksProgress: PicksProgress = PicksProgress(),
    val sources: ScanSources = ScanSources(),
)

// ---- scorecard ----
@Serializable
data class SignalScore(
    val tag: String = "",
    val label: String = "",
    val n: Int = 0,
    @kotlinx.serialization.SerialName("avg_excess") val avgExcess: Double? = null,
    @kotlinx.serialization.SerialName("beat_pct") val beatPct: Int? = null,
    @kotlinx.serialization.SerialName("avg_win") val avgWin: Double? = null,
    @kotlinx.serialization.SerialName("avg_loss") val avgLoss: Double? = null,
    val worst: Double? = null,
    val enough: Boolean = false,
    val style: String? = null,
)

@Serializable
data class WeightChange(val at: Double = 0.0, val tag: String = "", val label: String = "", val from: Int = 0, val to: Int = 0, val why: String = "")

@Serializable
data class Scorecard(
    val horizon: Int = 90,
    val overall: SignalScore = SignalScore(),
    val signals: List<SignalScore> = emptyList(),
    val styles: List<SignalScore> = emptyList(),
    val autotune: Boolean = true,
    val weights: Map<String, Int> = emptyMap(),
    val changes: List<WeightChange> = emptyList(),
)

// ---- risk ----
@Serializable
data class RiskSettings(
    @kotlinx.serialization.SerialName("risk_pct") val riskPct: Double = 1.0,
    @kotlinx.serialization.SerialName("max_open") val maxOpen: Int = 8,
    @kotlinx.serialization.SerialName("max_stock_pct") val maxStockPct: Double = 15.0,
    @kotlinx.serialization.SerialName("max_sector_pct") val maxSectorPct: Double = 30.0,
    @kotlinx.serialization.SerialName("spec_total_pct") val specTotalPct: Double = 10.0,
    @kotlinx.serialization.SerialName("max_order") val maxOrder: Double = 0.0,
    @kotlinx.serialization.SerialName("always_stop") val alwaysStop: Boolean = true,
    @kotlinx.serialization.SerialName("weather_filter") val weatherFilter: Boolean = true,
)

@Serializable
data class Weather(
    val state: String = "unknown",
    val text: String = "",
    val spy: Double? = null,
    val ma200: Double? = null,
    @kotlinx.serialization.SerialName("gap_pct") val gapPct: Double? = null,
)

@Serializable
data class RiskInfo(val settings: RiskSettings = RiskSettings(), val weather: Weather = Weather())

@Serializable
data class SizeSuggestion(
    val value: Double? = null,
    val shares: Double? = null,
    val currency: String? = null,
    @kotlinx.serialization.SerialName("risk_amount") val riskAmount: Double? = null,
    @kotlinx.serialization.SerialName("risk_pct") val riskPct: Double? = null,
    @kotlinx.serialization.SerialName("stop_distance_pct") val stopDistancePct: Double? = null,
    @kotlinx.serialization.SerialName("account_value") val accountValue: Double? = null,
    val weather: Weather = Weather(),
    val warnings: List<String> = emptyList(),
    val notes: List<String> = emptyList(),
    val error: String? = null,
)

// ---- groups ----
@Serializable
data class GroupCandidate(
    val ticker: String,
    val name: String? = null,
    val score: Int = 0,
    val price: Double? = null,
    val reasons: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val sector: String? = null,
    val weight: Double = 0.0,
    val amount: Double = 0.0,
)

@Serializable
data class GroupPreview(
    val source: String? = null,
    @kotlinx.serialization.SerialName("source_label") val sourceLabel: String? = null,
    val items: List<GroupCandidate> = emptyList(),
    val considered: Int = 0,
    @kotlinx.serialization.SerialName("avg_score") val avgScore: Int? = null,
    val sectors: Int = 0,
    val amount: Double = 0.0,
)

@Serializable
data class GroupSummary(
    val id: Long,
    val name: String,
    val kind: String = "paper",
    @kotlinx.serialization.SerialName("source_label") val sourceLabel: String? = null,
    @kotlinx.serialization.SerialName("started_on") val startedOn: String = "",
    val value: Double? = null,
    @kotlinx.serialization.SerialName("return_pct") val returnPct: Double? = null,
    @kotlinx.serialization.SerialName("spy_pct") val spyPct: Double? = null,
    @kotlinx.serialization.SerialName("pie_id") val pieId: Long? = null,
    val currency: String? = null,
    val count: Int = 0,
    val spark: List<Double> = emptyList(),
)

@Serializable
data class GroupList(val groups: List<GroupSummary> = emptyList(), val sources: Map<String, String> = emptyMap())

@Serializable
data class GroupHolding(
    val ticker: String,
    val quantity: Double = 0.0,
    val value: Double? = null,
    val cost: Double? = null,
    @kotlinx.serialization.SerialName("profit_loss_pct") val profitLossPct: Double? = null,
    val price: Double? = null,
    @kotlinx.serialization.SerialName("target_weight") val targetWeight: Double = 0.0,
    val weight: Double = 0.0,
)

@Serializable
data class PctPoint(val day: String, val pct: Double)

@Serializable
data class GroupAlert(val level: String = "info", val text: String = "")

@Serializable
data class GroupDetail(
    val id: Long,
    val name: String,
    val kind: String = "paper",
    @kotlinx.serialization.SerialName("source_label") val sourceLabel: String? = null,
    @kotlinx.serialization.SerialName("started_on") val startedOn: String = "",
    val value: Double? = null,
    val cost: Double? = null,
    val currency: String? = null,
    @kotlinx.serialization.SerialName("return_pct") val returnPct: Double? = null,
    @kotlinx.serialization.SerialName("spy_pct") val spyPct: Double? = null,
    val holdings: List<GroupHolding> = emptyList(),
    @kotlinx.serialization.SerialName("drift_pct") val driftPct: Double = 0.0,
    val history: List<PctPoint> = emptyList(),
    val spy: List<PctPoint> = emptyList(),
    val alerts: List<GroupAlert> = emptyList(),
    @kotlinx.serialization.SerialName("pie_id") val pieId: Long? = null,
    val targets: Map<String, Double> = emptyMap(),
)

@Serializable
data class PlannedOrder(
    val ticker: String,
    val side: String,
    val shares: Double = 0.0,
    val amount: Double = 0.0,
    val price: Double? = null,
    val currency: String? = null,
)

@Serializable
data class GroupPlan(
    @kotlinx.serialization.SerialName("group_id") val groupId: Long = 0,
    val kind: String = "paper",
    val action: String = "add",
    val orders: List<PlannedOrder> = emptyList(),
    val currency: String? = null,
)

@Serializable
data class GroupCreated(val id: Long = 0, val plan: GroupPlan? = null, val pie: PieResult? = null)

@Serializable
data class PieResult(val ok: Boolean = false, val id: Long? = null, val note: String? = null, val error: String? = null)

@Serializable
data class BatchError(val ticker: String? = null, val error: String = "")

@Serializable
data class BatchPreview(
    @kotlinx.serialization.SerialName("batch_id") val batchId: String = "",
    val previews: List<OrderPreview> = emptyList(),
    val errors: List<BatchError> = emptyList(),
    @kotlinx.serialization.SerialName("buy_total") val buyTotal: Double = 0.0,
    @kotlinx.serialization.SerialName("sell_total") val sellTotal: Double = 0.0,
    val currency: String? = null,
    val warnings: List<String> = emptyList(),
    @kotlinx.serialization.SerialName("expires_in") val expiresIn: Int = 120,
)

@Serializable
data class BatchResult(val sent: Int = 0, val failed: Int = 0, val results: List<BatchItemResult> = emptyList())

@Serializable
data class BatchItemResult(val ok: Boolean = false, val ticker: String = "", val error: String? = null, val status: String? = null)

/** One day of prices for the full chart. */
data class Candle(val t: Long, val open: Float, val high: Float, val low: Float, val close: Float, val volume: Float)

@Serializable
data class SearchHit(val symbol: String, val name: String? = null)

@Serializable
data class SearchResults(val results: List<SearchHit> = emptyList())

@Serializable
data class Position(
    val ticker: String,
    val status: String,
    val qty: Double,
    val signal: String = "own",
    val opened: String,
    val closed: String? = null,
    val days: Int = 0,
    val entry: Double? = null,
    val price: Double? = null,
    val exit: Double? = null,
    @kotlinx.serialization.SerialName("price_now") val priceNow: Double? = null,
    @kotlinx.serialization.SerialName("return_pct") val returnPct: Double? = null,
    @kotlinx.serialization.SerialName("spy_pct") val spyPct: Double? = null,
    @kotlinx.serialization.SerialName("vs_spy_pct") val vsSpyPct: Double? = null,
    val pnl: Double? = null,
    val currency: String? = null,
    @kotlinx.serialization.SerialName("signal_title") val signalTitle: String? = null,
    @kotlinx.serialization.SerialName("days_after_signal") val daysAfterSignal: Int? = null,
) {
    val entryPrice: Double? get() = entry ?: price
}

@Serializable
data class SignalStats(
    val positions: Int = 0,
    val closed: Int = 0,
    val open: Int = 0,
    @kotlinx.serialization.SerialName("win_rate_pct") val winRatePct: Double = 0.0,
    @kotlinx.serialization.SerialName("avg_return_pct") val avgReturnPct: Double = 0.0,
    @kotlinx.serialization.SerialName("avg_vs_spy_pct") val avgVsSpyPct: Double? = null,
    @kotlinx.serialization.SerialName("beat_spy") val beatSpy: Int = 0,
    @kotlinx.serialization.SerialName("beat_spy_of") val beatSpyOf: Int = 0,
    @kotlinx.serialization.SerialName("avg_days_held") val avgDaysHeld: Double = 0.0,
    val pnl: Double = 0.0,
    val best: String? = null,
    val worst: String? = null,
)

@Serializable
data class JournalReport(
    val trades: List<Trade> = emptyList(),
    val closed: List<Position> = emptyList(),
    val open: List<Position> = emptyList(),
    val warnings: List<String> = emptyList(),
    val overall: SignalStats? = null,
    @kotlinx.serialization.SerialName("by_signal") val bySignal: Map<String, SignalStats> = emptyMap(),
    val insights: List<String> = emptyList(),
    val note: String? = null,
)

@Serializable
data class SourceBacktest(
    val n: Int = 0,
    val n30: Int = 0,
    val n90: Int = 0,
    @kotlinx.serialization.SerialName("avg_ret_30") val avgRet30: Double? = null,
    @kotlinx.serialization.SerialName("avg_excess_30") val avgExcess30: Double? = null,
    @kotlinx.serialization.SerialName("beat_spy_pct_30") val beatSpyPct30: Double? = null,
    @kotlinx.serialization.SerialName("avg_ret_90") val avgRet90: Double? = null,
    @kotlinx.serialization.SerialName("avg_excess_90") val avgExcess90: Double? = null,
    @kotlinx.serialization.SerialName("beat_spy_pct_90") val beatSpyPct90: Double? = null,
    val actor: String? = null,
)

@Serializable
data class SignalBacktest(
    val pending: Boolean = false,
    val updated: String? = null,
    @kotlinx.serialization.SerialName("by_source") val bySource: Map<String, SourceBacktest> = emptyMap(),
    @kotlinx.serialization.SerialName("by_score") val byScore: Map<String, SourceBacktest> = emptyMap(),
    @kotlinx.serialization.SerialName("top_actors") val topActors: List<SourceBacktest> = emptyList(),
    val note: String? = null,
)

// ---- company page ---------------------------------------------------------------------------

@Serializable
data class CQuote(val price: Double? = null, @kotlinx.serialization.SerialName("prev_close") val prevClose: Double? = null, val currency: String? = null)

@Serializable
data class PriceStats(
    @kotlinx.serialization.SerialName("change_1w_pct") val w1: Double? = null,
    @kotlinx.serialization.SerialName("change_1m_pct") val m1: Double? = null,
    @kotlinx.serialization.SerialName("change_3m_pct") val m3: Double? = null,
    @kotlinx.serialization.SerialName("change_6m_pct") val m6: Double? = null,
    @kotlinx.serialization.SerialName("change_ytd_pct") val ytd: Double? = null,
    @kotlinx.serialization.SerialName("change_1y_pct") val y1: Double? = null,
    @kotlinx.serialization.SerialName("change_5y_pct") val y5: Double? = null,
    @kotlinx.serialization.SerialName("high_52w") val high52: Double? = null,
    @kotlinx.serialization.SerialName("low_52w") val low52: Double? = null,
    @kotlinx.serialization.SerialName("from_high_pct") val fromHigh: Double? = null,
    @kotlinx.serialization.SerialName("volatility_pct") val volatility: Double? = null,
    @kotlinx.serialization.SerialName("max_drawdown_1y_pct") val drawdown: Double? = null,
    val beta: Double? = null,
    @kotlinx.serialization.SerialName("vs_spy_1y_pct") val vsSpy1y: Double? = null,
)

@Serializable
data class QuarterRow(val q: String, val revenue: Double? = null, @kotlinx.serialization.SerialName("net_income") val netIncome: Double? = null)

@Serializable
data class Fundamentals(
    @kotlinx.serialization.SerialName("revenue_ttm") val revenueTtm: Double? = null,
    @kotlinx.serialization.SerialName("revenue_growth_yoy_pct") val revenueGrowth: Double? = null,
    @kotlinx.serialization.SerialName("net_income_ttm") val netIncomeTtm: Double? = null,
    @kotlinx.serialization.SerialName("eps_ttm") val epsTtm: Double? = null,
    @kotlinx.serialization.SerialName("profit_margin_pct") val margin: Double? = null,
    val quarters: List<QuarterRow> = emptyList(),
    val cash: Double? = null,
    @kotlinx.serialization.SerialName("long_term_debt") val debt: Double? = null,
    @kotlinx.serialization.SerialName("shares_outstanding") val shares: Double? = null,
)

@Serializable
data class Earnings(
    val date: String? = null,
    val confirmed: Boolean = false,
    @kotlinx.serialization.SerialName("eps_estimate") val epsEstimate: Double? = null,
    val time: String? = null,
)

@Serializable
data class Analysts(val buy: Int = 0, val hold: Int = 0, val sell: Int = 0, val total: Int = 0, val period: String? = null)

@Serializable
data class About(val title: String? = null, val text: String? = null, val url: String? = null)

@Serializable
data class Filing(val form: String, val filed: String, val url: String? = null, val level: String = "info", val what: String = "")

@Serializable
data class Flag(val level: String = "info", val text: String = "")

@Serializable
data class CompanyInfo(
    val symbol: String,
    val name: String? = null,
    val industry: String? = null,
    val exchange: String? = null,
    val website: String? = null,
    val logo: String? = null,
    val country: String? = null,
    val quote: CQuote? = null,
    @kotlinx.serialization.SerialName("price_stats") val stats: PriceStats? = null,
    val fundamentals: Fundamentals? = null,
    @kotlinx.serialization.SerialName("market_cap") val marketCap: Double? = null,
    @kotlinx.serialization.SerialName("pe_ratio") val pe: Double? = null,
    @kotlinx.serialization.SerialName("dividend_yield_pct") val dividendYield: Double? = null,
    val earnings: Earnings? = null,
    val analysts: Analysts? = null,
    val about: About? = null,
    val filings: List<Filing> = emptyList(),
    val t212: T212? = null,
    @kotlinx.serialization.SerialName("things_to_know") val flags: List<Flag> = emptyList(),
    val finnhub: Boolean = false,
)

@Serializable
data class WatchQuote(
    val symbol: String,
    val price: Double? = null,
    val currency: String? = null,
    @kotlinx.serialization.SerialName("change_pct") val changePct: Double? = null,
    val spark: List<Double> = emptyList(),
)

@Serializable
data class Quotes(val quotes: List<WatchQuote> = emptyList())

@Serializable
data class OrdersStatus(
    val enabled: Boolean = false,
    @kotlinx.serialization.SerialName("has_key") val hasKey: Boolean = false,
    @kotlinx.serialization.SerialName("trading_switch") val tradingSwitch: Boolean = false,
    val env: String = "live",
    @kotlinx.serialization.SerialName("max_order_value") val maxOrderValue: Double? = null,
)

@Serializable
data class OrderIn(
    val ticker: String,
    val side: String,
    val type: String = "market",
    val amount: Double,
    @kotlinx.serialization.SerialName("amount_kind") val amountKind: String = "value",
    @kotlinx.serialization.SerialName("limit_price") val limitPrice: Double? = null,
    @kotlinx.serialization.SerialName("stop_price") val stopPrice: Double? = null,
    @kotlinx.serialization.SerialName("stop_loss") val stopLoss: Double? = null,
    @kotlinx.serialization.SerialName("good_till_cancel") val goodTillCancel: Boolean = false,
    @kotlinx.serialization.SerialName("things_to_know") val thingsToKnow: List<String> = emptyList(),
)

@Serializable
data class OrderPreview(
    @kotlinx.serialization.SerialName("preview_id") val previewId: String,
    @kotlinx.serialization.SerialName("expires_in") val expiresIn: Int = 120,
    val ticker: String,
    val name: String? = null,
    val side: String,
    val type: String,
    val quantity: Double,
    val price: Double? = null,
    @kotlinx.serialization.SerialName("limit_price") val limitPrice: Double? = null,
    @kotlinx.serialization.SerialName("stop_price") val stopPrice: Double? = null,
    @kotlinx.serialization.SerialName("stop_loss") val stopLoss: Double? = null,
    val currency: String? = null,
    @kotlinx.serialization.SerialName("est_value") val estValue: Double? = null,
    @kotlinx.serialization.SerialName("account_currency") val accountCurrency: String? = null,
    @kotlinx.serialization.SerialName("est_value_account") val estValueAccount: Double? = null,
    @kotlinx.serialization.SerialName("max_loss_account") val maxLossAccount: Double? = null,
    val cash: Double? = null,
    val env: String = "live",
    val warnings: List<String> = emptyList(),
)

@Serializable
data class OrderResult(
    @kotlinx.serialization.SerialName("order_id") val orderId: Long = 0,
    @kotlinx.serialization.SerialName("t212_id") val t212Id: Long? = null,
    val status: String? = null,
    val ticker: String = "",
    val side: String = "",
    val quantity: Double = 0.0,
    @kotlinx.serialization.SerialName("stop_loss") val stopLoss: Double? = null,
)

@Serializable
data class OpenOrder(
    @kotlinx.serialization.SerialName("t212_id") val t212Id: Long? = null,
    val ticker: String = "",
    val type: String? = null,
    val side: String? = null,
    val quantity: Double? = null,
    @kotlinx.serialization.SerialName("limit_price") val limitPrice: Double? = null,
    @kotlinx.serialization.SerialName("stop_price") val stopPrice: Double? = null,
    val status: String? = null,
    @kotlinx.serialization.SerialName("filled_quantity") val filledQuantity: Double? = null,
    val value: Double? = null,
    @kotlinx.serialization.SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class LoggedOrder(
    val id: Long = 0,
    @kotlinx.serialization.SerialName("t212_id") val t212Id: Long? = null,
    val ticker: String = "",
    val side: String = "",
    val type: String = "",
    val quantity: Double = 0.0,
    val status: String = "",
    @kotlinx.serialization.SerialName("fill_price") val fillPrice: Double? = null,
    val error: String? = null,
    @kotlinx.serialization.SerialName("created_at") val createdAt: Double = 0.0,
)

@Serializable
data class OrdersList(
    val open: List<OpenOrder> = emptyList(),
    val recent: List<LoggedOrder> = emptyList(),
    val error: String? = null,
    val enabled: Boolean = false,
    val env: String = "live",
)

val SOURCE_LABELS = mapOf(
    "congress" to "Congress", "insider" to "Insiders", "fund" to "Funds", "trump" to "Trump",
    "news" to "News", "own" to "My own idea", "other" to "Other",
)

// ---- client -----------------------------------------------------------------------------------

class Markets(private val app: Context, val prefs: JsonStore<MarketsPrefs>, private val scope: CoroutineScope) {
    /** Last summary, for the home block (so it shows instantly). */
    val summary = MutableStateFlow<Summary?>(null)
    val error = MutableStateFlow<String?>(null)
    /** Watchlist prices for the home block. */
    val quotes = MutableStateFlow<List<WatchQuote>>(emptyList())
    /** Tickers on your watchlist (for Watch buttons). */
    val watched = MutableStateFlow<Set<String>>(emptySet())
    /** Today's picks, for the home block. */
    val picks = MutableStateFlow<PicksResponse?>(null)
    /** Set by the home block to open a stock page when Markets opens. */
    val openTicker = MutableStateFlow<String?>(null)

    private fun base(p: MarketsPrefs): String {
        val u = p.serverUrl.trim().trimEnd('/')
        return if (u.startsWith("http://") || u.startsWith("https://")) u else "http://$u"
    }

    private fun headers(p: MarketsPrefs) =
        if (p.token.isBlank()) emptyMap() else mapOf("Authorization" to "Bearer ${p.token.trim()}")

    /**
     * HTTP client for the NexusMarkets server. With a server IP set, the server's host name is sent
     * straight to that IP instead of asking the phone's DNS (which can hand out a stale address, e.g. a
     * registrar's parking page). The HTTPS certificate is still checked against the host name.
     */
    private fun client(p: MarketsPrefs, timeoutMs: Long): okhttp3.OkHttpClient {
        val b = Http.client.newBuilder().callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
        val ip = p.serverIp.trim()
        val host = runCatching { java.net.URI(base(p)).host }.getOrNull()
        if (ip.isNotEmpty() && host != null && IP_RE.matches(ip)) {
            b.dns(object : okhttp3.Dns {
                override fun lookup(hostname: String): List<java.net.InetAddress> =
                    if (hostname.equals(host, ignoreCase = true)) listOf(java.net.InetAddress.getByName(ip))
                    else okhttp3.Dns.SYSTEM.lookup(hostname)
            })
        }
        return b.build()
    }

    /** Recent responses, so a page opened just after it was prefetched (or visited) shows at once. */
    private val memo = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, String>>()

    private suspend fun get(path: String, timeoutMs: Long = 30_000, reuseMs: Long = 0): String {
        if (reuseMs > 0) memo[path]?.let { (at, text) -> if (System.currentTimeMillis() - at < reuseMs) return text }
        val text = fetch(path, timeoutMs)
        memo[path] = System.currentTimeMillis() to text
        return text
    }

    /** Loads today's picks' and the watchlist's stock pages in the background so they open instantly. */
    fun prefetch(symbols: List<String>) {
        scope.launch(Dispatchers.IO) {
            symbols.distinct().take(10).forEach { s ->
                runCatching { review(s) }; runCatching { company(s) }; runCatching { ticker(s) }
            }
        }
    }

    /** One automatic retry when the connection drops or times out (phones switch networks a lot). */
    private suspend fun fetch(path: String, timeoutMs: Long): String =
        try { fetchOnce(path, maxOf(timeoutMs, 45_000)) } catch (e: java.io.IOException) { fetchOnce(path, maxOf(timeoutMs, 45_000)) }

    private suspend fun fetchOnce(path: String, timeoutMs: Long): String {
        val p = prefs.get()
        check(p.ready) { "Set your NexusMarkets server in Markets settings" }
        val text = withContext(Dispatchers.IO) {
            val req = Request.Builder().url(base(p) + path).apply { headers(p).forEach { (k, v) -> header(k, v) } }.build()
            client(p, timeoutMs).newCall(req).execute().use { r ->
                if (!r.isSuccessful) throw IllegalStateException(
                    if (r.code == 401) "Server rejected the token. Check it in Markets settings." else "Server error (${r.code})",
                )
                r.body?.string().orEmpty()
            }
        }
        if (text.trimStart().startsWith("<")) {
            throw IllegalStateException("That address returned a web page, not your NexusMarkets server. Check the server address in Markets settings (and that /markets is set up on the website).")
        }
        return text
    }

    private suspend fun send(verb: String, path: String, body: String?): String = withContext(Dispatchers.IO) {
        val p = prefs.get()
        check(p.ready) { "Set your NexusMarkets server in Markets settings" }
        // POST/PUT always need a body (OkHttp refuses an empty one), so send {} when there's nothing to send.
        val rb = (body ?: if (verb == "POST" || verb == "PUT" || verb == "PATCH") "{}" else null)
            ?.toRequestBody("application/json; charset=utf-8".toMediaType())
        val req = Request.Builder().url(base(p) + path).apply {
            headers(p).forEach { (k, v) -> header(k, v) }
            method(verb, rb)
        }.build()
        client(p, 30_000).newCall(req).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                // FastAPI puts a readable reason in {"detail": "..."} for our own 400s (e.g. order checks).
                val detail = runCatching {
                    Http.json.parseToJsonElement(text).jsonObject["detail"]?.jsonPrimitive?.contentOrNull
                }.getOrNull()
                throw IllegalStateException(
                    when {
                        r.code == 400 && detail != null -> detail
                        r.code == 401 -> "Server rejected the token. Check it in Markets settings."
                        r.code == 422 -> "The server didn't accept that: check the numbers."
                        else -> "Server error (${r.code})"
                    },
                )
            }
            text
        }
    }

    private inline fun <reified T> dec(text: String): T = Http.json.decodeFromString(kotlinx.serialization.serializer<T>(), text)

    // ---- paper account ----
    suspend fun paperSettings(startCash: Double? = null, currency: String? = null, fxFee: Boolean? = null, autoStop: Boolean? = null): Portfolio {
        val body = buildJsonObject {
            startCash?.let { put("start_cash", it) }; currency?.let { put("currency", it) }
            fxFee?.let { put("fx_fee", it) }; autoStop?.let { put("auto_stop", it) }
        }.toString()
        return dec(send("PUT", "/api/portfolio/paper", body))
    }
    suspend fun resetPaper(startCash: Double?, currency: String?): Portfolio =
        dec(send("POST", "/api/portfolio/paper/reset", buildJsonObject { startCash?.let { put("start_cash", it) }; currency?.let { put("currency", it) } }.toString()))
    suspend fun movePaperCash(amount: Double): Portfolio = dec(send("POST", "/api/portfolio/paper/cash", """{"amount":$amount}"""))

    // ---- nightly scan, scorecard, risk ----
    suspend fun scan(): ScanStatus = dec(get("/api/scan", 20_000))
    suspend fun setReadyBy(hhmm: String): ScanStatus = dec(send("PUT", "/api/scan", """{"ready_by":"$hhmm"}"""))
    suspend fun forceScan(): ScanStatus = dec(send("POST", "/api/scan/force", null))
    suspend fun scorecard(horizon: Int): Scorecard = dec(get("/api/scorecard?horizon=$horizon", 120_000))
    suspend fun setAutotune(on: Boolean) { send("PUT", "/api/scorecard", """{"autotune":$on}""") }
    suspend fun risk(): RiskInfo = dec(get("/api/risk", 30_000))
    suspend fun saveRisk(s: RiskSettings): RiskInfo = dec(send("PUT", "/api/risk", Http.json.encodeToString(RiskSettings.serializer(), s)))
    suspend fun sizeFor(ticker: String, price: Double, stop: Double?, kind: String, style: String? = null): SizeSuggestion =
        dec(send("POST", "/api/risk/size", buildJsonObject {
            put("ticker", ticker); put("price", price); stop?.let { put("stop", it) }; put("kind", kind); style?.let { put("style", it) }
        }.toString()))

    // ---- groups ----
    suspend fun groups(): GroupList = dec(get("/api/groups", 90_000))
    suspend fun group(id: Long): GroupDetail = dec(get("/api/groups/$id", 90_000))
    suspend fun previewGroup(source: String, n: Int, weighting: String, minScore: Int, maxPerSector: Int?, amount: Double): GroupPreview =
        dec(send("POST", "/api/groups/preview", buildJsonObject {
            put("source", source); put("n", n); put("weighting", weighting); put("min_score", minScore)
            maxPerSector?.let { put("max_per_sector", it) }; put("amount", amount)
        }.toString()))
    suspend fun createGroup(name: String, kind: String, source: String?, items: List<GroupCandidate>, amount: Double, alsoPie: Boolean): GroupCreated =
        dec(send("POST", "/api/groups", buildJsonObject {
            put("name", name); put("kind", kind); source?.let { put("source", it) }; put("amount", amount); put("also_pie", alsoPie)
            putJsonArray("items") { items.forEach { add(buildJsonObject { put("ticker", it.ticker); put("weight", it.weight) }) } }
        }.toString()))
    suspend fun editGroup(id: Long, name: String?, targets: Map<String, Double>?): GroupDetail =
        dec(send("PUT", "/api/groups/$id", buildJsonObject {
            name?.let { put("name", it) }
            targets?.let { t -> put("targets", buildJsonObject { t.forEach { (k, v) -> put(k, v) } }) }
        }.toString()))
    suspend fun closeGroup(id: Long) { send("DELETE", "/api/groups/$id", null) }
    suspend fun planGroup(id: Long, action: String, amount: Double = 0.0): GroupPlan =
        dec(send("POST", "/api/groups/$id/plan", """{"action":"$action","amount":$amount}"""))
    suspend fun executePaperPlan(id: Long, orders: List<PlannedOrder>): GroupDetail =
        dec(send("POST", "/api/groups/$id/execute", buildJsonObject {
            putJsonArray("orders") { orders.forEach { add(Http.json.encodeToJsonElement(PlannedOrder.serializer(), it)) } }
        }.toString()))
    suspend fun previewBatch(items: List<OrderIn>, groupId: Long?): BatchPreview =
        dec(send("POST", "/api/orders/preview_batch", buildJsonObject {
            putJsonArray("items") { items.forEach { add(Http.json.encodeToJsonElement(OrderIn.serializer(), it)) } }
            groupId?.let { put("group_id", it) }
        }.toString()))
    suspend fun confirmBatch(batchId: String): BatchResult = dec(send("POST", "/api/orders/confirm_batch", """{"batch_id":"$batchId"}"""))

    /** Daily (or 5-minute for 1D) candles from Yahoo, fetched by the phone (Yahoo blocks cloud servers). */
    suspend fun phoneCandles(symbol: String, range: String = "5y", interval: String = "1d"): List<Candle> {
        val sym = URLEncoder.encode(symbol.uppercase().replace('.', '-'), "UTF-8")
        val raw = Http.getText(
            "https://query1.finance.yahoo.com/v8/finance/chart/$sym?range=$range&interval=$interval",
            mapOf("User-Agent" to Http.ADDON_HEADERS.getValue("User-Agent"), "Accept" to "application/json"),
            20_000,
        )
        val res = (Http.json.parseToJsonElement(raw).jsonObject["chart"]?.jsonObject?.get("result") as? JsonArray)
            ?.firstOrNull()?.jsonObject ?: return emptyList()
        val ts = (res["timestamp"] as? JsonArray) ?: return emptyList()
        val q = (res["indicators"]?.jsonObject?.get("quote") as? JsonArray)?.firstOrNull()?.jsonObject ?: return emptyList()
        fun col(k: String) = q[k] as? JsonArray
        val o = col("open"); val h = col("high"); val l = col("low"); val c = col("close"); val v = col("volume")
        fun f(a: JsonArray?, i: Int) = (a?.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull()
        val out = ArrayList<Candle>(ts.size)
        for (i in ts.indices) {
            val t = (ts[i] as? JsonPrimitive)?.content?.toLongOrNull() ?: continue
            val cl = f(c, i) ?: continue
            out += Candle(t, f(o, i) ?: cl, f(h, i) ?: cl, f(l, i) ?: cl, cl, f(v, i) ?: 0f)
        }
        return out
    }

    // ---- trading on Trading 212 ----
    suspend fun ordersStatus(): OrdersStatus = Http.json.decodeFromString(OrdersStatus.serializer(), get("/api/orders/status", 15_000))
    suspend fun previewOrder(o: OrderIn): OrderPreview =
        Http.json.decodeFromString(OrderPreview.serializer(), send("POST", "/api/orders/preview", Http.json.encodeToString(OrderIn.serializer(), o)))
    suspend fun confirmOrder(previewId: String): OrderResult =
        Http.json.decodeFromString(OrderResult.serializer(), send("POST", "/api/orders/confirm", """{"preview_id":"$previewId"}"""))
    suspend fun orders(): OrdersList = Http.json.decodeFromString(OrdersList.serializer(), get("/api/orders", 30_000))
    suspend fun cancelOrder(t212Id: Long) { send("DELETE", "/api/orders/$t212Id", null) }

    suspend fun feed(source: String? = null, minScore: Int = 0, limit: Int = 40): Feed {
        val q = buildString {
            append("/api/feed?limit=$limit&min_score=$minScore")
            if (source != null) append("&source=$source")
        }
        return Http.json.decodeFromString(Feed.serializer(), get(q, 60_000))
    }

    suspend fun loadSummary(): Summary {
        val s = Http.json.decodeFromString(Summary.serializer(), get("/api/summary", 60_000))
        summary.value = s
        error.value = null
        return s
    }

    suspend fun ticker(symbol: String): TickerInfo =
        Http.json.decodeFromString(TickerInfo.serializer(), get("/api/ticker/" + URLEncoder.encode(symbol.uppercase(), "UTF-8"), 60_000, reuseMs = 5 * 60_000))

    suspend fun company(symbol: String): CompanyInfo =
        Http.json.decodeFromString(CompanyInfo.serializer(), get("/api/company/" + URLEncoder.encode(symbol.uppercase(), "UTF-8"), 90_000, reuseMs = 10 * 60_000))

    suspend fun loadQuotes(symbols: List<String>, holdings: Boolean, watch: Boolean = false): List<WatchQuote> {
        val q = "/api/quotes?symbols=" + URLEncoder.encode(symbols.joinToString(","), "UTF-8") + "&holdings=$holdings&watch=$watch"
        val list = Http.json.decodeFromString(Quotes.serializer(), get(q, 60_000)).quotes
        quotes.value = list
        return list
    }

    /**
     * Daily closes straight from Yahoo, fetched by the phone. Yahoo often refuses cloud
     * servers but not phones, so this fills the chart when the server has no history.
     */
    suspend fun phoneHistory(symbol: String): List<Pair<String, Float>> {
        val sym = URLEncoder.encode(symbol.uppercase().replace('.', '-'), "UTF-8")
        val raw = Http.getText(
            "https://query1.finance.yahoo.com/v8/finance/chart/$sym?range=5y&interval=1d",
            mapOf("User-Agent" to Http.ADDON_HEADERS.getValue("User-Agent"), "Accept" to "application/json"),
            20_000,
        )
        val res = (Http.json.parseToJsonElement(raw).jsonObject["chart"]?.jsonObject?.get("result") as? JsonArray)
            ?.firstOrNull()?.jsonObject ?: return emptyList()
        val ts = (res["timestamp"] as? JsonArray) ?: return emptyList()
        val closes = ((res["indicators"]?.jsonObject?.get("quote") as? JsonArray)?.firstOrNull()?.jsonObject?.get("close") as? JsonArray)
            ?: return emptyList()
        val out = ArrayList<Pair<String, Float>>(ts.size)
        for (i in ts.indices) {
            val t = (ts[i] as? JsonPrimitive)?.content?.toLongOrNull() ?: continue
            val c = (closes.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull() ?: continue
            out += java.time.Instant.ofEpochSecond(t).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString() to c
        }
        return out
    }

    suspend fun journal(kind: String? = null): JournalReport =
        Http.json.decodeFromString(JournalReport.serializer(), get("/api/journal/report" + (kind?.let { "?kind=$it" } ?: ""), 90_000))

    suspend fun picksProgress(): PicksProgress = Http.json.decodeFromString(PicksProgress.serializer(), get("/api/picks/progress", 15_000))
    suspend fun rebuildPicks(): PicksProgress = Http.json.decodeFromString(PicksProgress.serializer(), send("POST", "/api/picks/rebuild", null))

    /** [track] = include past picks' performance (slower); the dashboard leaves it out. */
    suspend fun loadPicks(track: Boolean = true): PicksResponse {
        val p = Http.json.decodeFromString(PicksResponse.serializer(), get("/api/picks" + (if (track) "" else "?track=false"), 90_000))
        picks.value = p
        return p
    }

    suspend fun setPicksStyle(v: String): PicksSettings =
        Http.json.decodeFromString(PicksSettings.serializer(), send("PUT", "/api/picks/settings", "{\"style\":\"$v\"}"))

    suspend fun setPicksLimits(maxPicks: Int? = null, minScore: Int? = null): PicksSettings {
        val body = listOfNotNull(maxPicks?.let { "\"max_picks\":$it" }, minScore?.let { "\"min_score\":$it" }).joinToString(",", "{", "}")
        return Http.json.decodeFromString(PicksSettings.serializer(), send("PUT", "/api/picks/settings", body))
    }

    suspend fun setPicksInterval(v: String): PicksSettings =
        Http.json.decodeFromString(PicksSettings.serializer(), send("PUT", "/api/picks/settings", "{\"interval\":\"$v\"}"))

    suspend fun watchlist(): WatchList {
        val w = Http.json.decodeFromString(WatchList.serializer(), get("/api/watchlist", 120_000))
        watched.value = w.items.map { it.ticker }.toSet()
        return w
    }

    suspend fun addWatch(ticker: String) {
        val t = ticker.uppercase().trim()
        send("POST", "/api/watchlist", Http.json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(),
            kotlinx.serialization.json.buildJsonObject { put("ticker", kotlinx.serialization.json.JsonPrimitive(t)) }))
        watched.value = watched.value + t
    }

    suspend fun removeWatch(ticker: String) {
        val t = ticker.uppercase().trim()
        send("DELETE", "/api/watchlist/" + URLEncoder.encode(t, "UTF-8"), null)
        watched.value = watched.value - t
    }

    // ---- when to sell ----
    suspend fun exits(): ExitCheck = dec(get("/api/exits", 60_000))
    suspend fun keepHolding(kind: String, ticker: String): ExitCheck =
        dec(send("POST", "/api/exits/$kind/${URLEncoder.encode(ticker, "UTF-8")}/keep", null))

    /** A level of 0 means none; null with its set flag on means back to automatic. */
    suspend fun setExitPlan(kind: String, ticker: String, style: String, stop: Double?, target: Double?, setStop: Boolean, setTarget: Boolean): ExitCheck {
        val body = buildJsonObject {
            put("style", style)
            if (setStop) put("stop", stop)
            if (setTarget) put("target", target)
        }
        return dec(send("PUT", "/api/exits/$kind/${URLEncoder.encode(ticker, "UTF-8")}", body.toString()))
    }

    suspend fun portfolio(kind: String): Portfolio =
        Http.json.decodeFromString(Portfolio.serializer(), get("/api/portfolio?kind=$kind", 90_000))

    suspend fun setPaperStart(amount: Double, currency: String): Portfolio =
        Http.json.decodeFromString(Portfolio.serializer(), send("PUT", "/api/portfolio/paper", "{\"start_cash\":$amount,\"currency\":\"$currency\"}"))

    suspend fun skips(): SkipsReport = Http.json.decodeFromString(SkipsReport.serializer(), get("/api/journal/skips", 90_000))
    suspend fun addSkip(s: SkipIn) { send("POST", "/api/journal/skips", Http.json.encodeToString(SkipIn.serializer(), s)) }
    suspend fun deleteSkip(id: Long) { send("DELETE", "/api/journal/skips/$id", null) }

    /** Reuses the review from the latest picks run (instant); [fresh] re-scores with the latest prices and news. */
    suspend fun review(symbol: String, fresh: Boolean = false): Review =
        Http.json.decodeFromString(Review.serializer(), get("/api/review/" + URLEncoder.encode(symbol.uppercase(), "UTF-8") + (if (fresh) "?fresh=true" else ""), 90_000, reuseMs = if (fresh) 0 else 10 * 60_000))

    suspend fun search(q: String): List<SearchHit> =
        Http.json.decodeFromString(SearchResults.serializer(), get("/api/search?q=" + URLEncoder.encode(q, "UTF-8"))).results

    suspend fun signalStats(): SignalBacktest = Http.json.decodeFromString(SignalBacktest.serializer(), get("/api/signals/stats"))

    suspend fun addTrade(t: TradeIn) { send("POST", "/api/journal/trades", Http.json.encodeToString(TradeIn.serializer(), t)) }
    suspend fun editTrade(id: Long, t: TradeIn) { send("PUT", "/api/journal/trades/$id", Http.json.encodeToString(TradeIn.serializer(), t)) }
    suspend fun deleteTrade(id: Long) { send("DELETE", "/api/journal/trades/$id", null) }

    suspend fun health(): String = get("/api/health", 15_000)

    // ---- background: keep the home block fresh and notify about strong new signals --------------

    private var started = false

    fun start() {
        if (started) return
        started = true
        createChannel()
        scope.launch {
            delay(8_000)
            while (true) {
                val p = prefs.get()
                if (p.ready) runCatching { poll(p) }.onFailure { error.value = it.message }
                delay(p.pollMinutes.coerceIn(10, 240) * 60_000L)
            }
        }
    }

    private suspend fun poll(p: MarketsPrefs) {
        // Stocks you hold first: these are the alerts that matter most, so nothing else failing can hold them up.
        runCatching { dec<ExitAlerts>(get("/api/exits/alerts?since=${p.lastExitAlert}")) }.getOrNull()?.let { r ->
            r.alerts.filter { p.notifyExits == "all" || (p.notifyExits == "sell" && it.action != "watch") }.forEach { notifyExit(it) }
            r.alerts.maxOfOrNull { it.at }?.let { last -> prefs.update { it.copy(lastExitAlert = last) } }
        }
        loadSummary()
        // Watchlist alerts: new trades, filings, results, big moves, score jumps.
        runCatching { Http.json.decodeFromString(WatchAlerts.serializer(), get("/api/watchlist/alerts?since=${p.lastWatchAlert}")) }.getOrNull()?.let { r ->
            if (p.lastWatchAlert == 0.0) prefs.update { it.copy(lastWatchAlert = r.now) }
            else if (r.alerts.isNotEmpty()) {
                if (p.notifyWatch) notifyWatch(r.alerts)
                prefs.update { it.copy(lastWatchAlert = r.alerts.maxOf { a -> a.at }) }
            }
        }
        runCatching { loadPicks(track = false) }.getOrNull()?.today?.let { t ->
            // Only notify when a stock that wasn't on the last list appears (hourly refreshes stay quiet otherwise).
            val now = t.picks.map { it.ticker }.sorted()
            val before = p.lastPicksSet.split(',').filter { it.isNotBlank() }.toSet()
            val fresh = t.picks.filter { it.ticker !in before }
            if (now.joinToString(",") != p.lastPicksSet) {
                if (fresh.isNotEmpty() && p.notifyPicks && (p.lastPicksSet.isNotEmpty() || p.lastPicksDay.isNotEmpty())) notifyPicks(t.copy(picks = fresh))
                prefs.update { it.copy(lastPicksSet = now.joinToString(","), lastPicksDay = t.day ?: it.lastPicksDay) }
            }
        }
        if (p.notifyMinScore <= 0) return
        val feed = feed(minScore = p.notifyMinScore, limit = 20)
        val fresh = feed.items.filter { it.createdAt > p.lastNotified }
        if (p.lastNotified == 0.0) {
            // First run: don't flood with everything that's already there.
            prefs.update { it.copy(lastNotified = feed.items.maxOfOrNull { e -> e.createdAt } ?: feed.now) }
            return
        }
        if (fresh.isEmpty()) return
        notify(fresh)
        prefs.update { it.copy(lastNotified = fresh.maxOf { e -> e.createdAt }) }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Market signals", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "New trades by politicians, insiders and funds that score above your threshold"
        })
        nm.createNotificationChannel(NotificationChannel(EXIT_CHANNEL, "When to sell", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Stocks you hold that look ready to sell"
        })
    }

    private fun notify(items: List<MarketEvent>) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            app, 7, Intent(Intent.ACTION_VIEW, Uri.parse("nexus://markets")).setPackage(app.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val top = items.maxBy { it.score }
        val title = if (items.size == 1) "${SOURCE_LABELS[top.source] ?: "Signal"} · score ${top.score}" else "${items.size} new market signals"
        val style = NotificationCompat.InboxStyle().also { s -> items.sortedByDescending { it.score }.take(5).forEach { s.addLine(it.title) } }
        val n = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_mono)
            .setContentTitle(title)
            .setContentText(top.title)
            .setStyle(if (items.size == 1) NotificationCompat.BigTextStyle().bigText(top.title + "\n" + top.reasons.joinToString(" · ")) else style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        app.getSystemService(NotificationManager::class.java).notify(4401, n)
    }

    /** One notification per stock; tapping it opens that stock's page. */
    private fun notifyExit(a: ExitAlert) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            app, 10, Intent(Intent.ACTION_VIEW, Uri.parse("nexus://markets?stock=" + Uri.encode(a.ticker))).setPackage(app.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(app, EXIT_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_mono)
            .setContentTitle(a.title)
            .setContentText(a.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(a.text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setWhen((a.at * 1000).toLong()).setShowWhen(true)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        app.getSystemService(NotificationManager::class.java).notify("${a.kind}:${a.ticker}", 4404, n)
    }

    private fun notifyWatch(alerts: List<WatchAlert>) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            app, 9, Intent(Intent.ACTION_VIEW, Uri.parse("nexus://markets")).setPackage(app.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = if (alerts.size == 1) "Watchlist · ${alerts[0].ticker}" else "Watchlist · ${alerts.size} updates"
        val style = NotificationCompat.InboxStyle().also { s -> alerts.takeLast(6).forEach { s.addLine("${it.ticker}: ${it.text}") } }
        val n = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_mono)
            .setContentTitle(title)
            .setContentText(alerts.last().let { "${it.ticker}: ${it.text}" })
            .setStyle(if (alerts.size == 1) NotificationCompat.BigTextStyle().bigText(alerts[0].text) else style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        app.getSystemService(NotificationManager::class.java).notify(4403, n)
    }

    private fun notifyPicks(t: PicksToday) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            app, 8, Intent(Intent.ACTION_VIEW, Uri.parse("nexus://markets")).setPackage(app.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_mono)
            .setContentTitle("New picks: " + t.picks.joinToString(", ") { it.ticker })
            .setContentText(t.picks.joinToString(" · ") { "${it.ticker} ${it.score}" })
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        app.getSystemService(NotificationManager::class.java).notify(4402, n)
    }

    companion object {
        const val CHANNEL = "markets"
        const val EXIT_CHANNEL = "markets_exits"
        private val IP_RE = Regex("""^(\d{1,3}\.){3}\d{1,3}$""")
    }
}
