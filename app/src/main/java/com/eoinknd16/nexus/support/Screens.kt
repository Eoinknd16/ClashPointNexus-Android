package com.eoinknd16.nexus.support

import android.content.Context
import com.eoinknd16.nexus.AppContainer
import com.eoinknd16.nexus.link.PcLinkConfig
import com.eoinknd16.nexus.link.allPcs
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** Any screen running Nexus that the phone can control: a paired PC or a paired Samsung / Fire TV. */
sealed interface Screen {
    val key: String
    val name: String
    val kind: String

    data class Pc(val cfg: PcLinkConfig) : Screen {
        override val key get() = "pc:" + cfg.key
        override val name get() = cfg.displayName
        override val kind get() = "PC"
    }

    data class Tv(val tv: PairedTv) : Screen {
        override val key get() = "tv:" + tv.deviceId
        override val name get() = tv.name
        override val kind get() = tv.platform
    }
}

/** What a screen is doing right now (asked for when the remote opens; screens report nothing unasked). */
data class ScreenState(
    val online: Boolean,
    val title: String? = null,
    val pos: Double = 0.0,
    val dur: Double = 0.0,
    val paused: Boolean = false,
    val poster: String? = null,
    val subs: List<String> = emptyList(),
    val error: String? = null,
    /** When its remote / keyboard / controller was last used (0 = not known). */
    val lastInputAt: Long = 0,
    val screenName: String? = null,
    /** A text box is open on the TV (search, a link…): the remote offers the phone's keyboard. */
    val typing: Boolean = false,
    val typingLabel: String? = null,
    val typingValue: String? = null,
) {
    val playing: Boolean get() = title != null
}

/**
 * The phone's one list of screens, and which one is "active": the one you picked by hand
 * (for 20 minutes), else the one that's playing, else the one used most recently, else
 * the one you used last.
 */
object Screens {
    private var prefs: android.content.SharedPreferences? = null
    fun init(context: Context) { if (prefs == null) prefs = context.getSharedPreferences("screens", Context.MODE_PRIVATE) }

    fun all(c: AppContainer): List<Screen> =
        allPcs(c.pcStore.value, c.pcSaved.value).map { Screen.Pc(it) } + PairedTvs.list.value.map { Screen.Tv(it) }

    /** Picked by hand: sticks for 20 minutes, then auto takes over again. */
    fun choose(screen: Screen) { prefs?.edit()?.putString("manual", screen.key)?.putLong("manualAt", System.currentTimeMillis())?.putString("last", screen.key)?.apply() }
    fun clearChoice() { prefs?.edit()?.remove("manual")?.apply() }
    private fun manual(): String? = prefs?.let { p ->
        p.getString("manual", null)?.takeIf { System.currentTimeMillis() - p.getLong("manualAt", 0) < 20 * 60_000 }
    }
    /** Best guess without asking anyone: the one picked by hand, else the last used, else the first. */
    fun guess(c: AppContainer): Pair<List<Screen>, String?> {
        val list = all(c)
        val want = manual() ?: prefs?.getString("last", null)
        val key = list.firstOrNull { it.key == want }?.key ?: list.firstOrNull()?.key
        return list.sortedByDescending { it.key == key } to key
    }
    fun usedLast(screen: Screen) { prefs?.edit()?.putString("last", screen.key)?.apply() }

    /** Ask one screen what it's doing. */
    suspend fun probe(c: AppContainer, s: Screen, askTv: Boolean = true): ScreenState = when (s) {
        is Screen.Pc -> {
            val st = c.pc.statusOf(s.cfg)
            if (st == null) ScreenState(online = false)
            else ScreenState(
                online = true, title = st.nowPlaying?.title, pos = st.nowPlaying?.positionSeconds ?: 0.0,
                dur = st.nowPlaying?.durationSeconds ?: 0.0, screenName = st.screen,
            )
        }
        is Screen.Tv -> {
            if (askTv) { runCatching { PairedTvs.send(s.tv, "status") }; delay(1500) }
            runCatching { tvState(PairedTvs.state(s.tv)) }.getOrDefault(ScreenState(online = false))
        }
    }

    fun tvState(o: JsonObject): ScreenState {
        val online = (o["online"] as? JsonPrimitive)?.booleanOrNull == true
        val p = o["playing"] as? JsonObject
        fun s(k: String) = (p?.get(k) as? JsonPrimitive)?.contentOrNull
        fun d(k: String) = (p?.get(k) as? JsonPrimitive)?.doubleOrNull ?: 0.0
        return ScreenState(
            online = online, title = s("title"), pos = d("pos"), dur = d("dur"),
            paused = (p?.get("paused") as? JsonPrimitive)?.booleanOrNull == true, poster = s("poster")?.takeIf { it.isNotBlank() },
            subs = (p?.get("subs") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList(),
            error = s("error"), lastInputAt = (o["lastInputAt"] as? JsonPrimitive)?.longOrNull ?: 0,
            screenName = (o["screen"] as? JsonPrimitive)?.contentOrNull,
            typing = ((o["input"] as? JsonObject)?.get("open") as? JsonPrimitive)?.booleanOrNull == true,
            typingLabel = ((o["input"] as? JsonObject)?.get("label") as? JsonPrimitive)?.contentOrNull,
            typingValue = ((o["input"] as? JsonObject)?.get("value") as? JsonPrimitive)?.contentOrNull,
        )
    }

    /** All screens with what they're doing, the active one first. */
    suspend fun ranked(c: AppContainer): List<Pair<Screen, ScreenState>> = coroutineScope {
        val list = all(c)
        val states = list.map { s -> async { s to probe(c, s) } }.map { it.await() }
        val man = manual()
        val last = prefs?.getString("last", null)
        states.sortedWith(
            compareByDescending<Pair<Screen, ScreenState>> { it.first.key == man }
                .thenByDescending { it.second.online }
                .thenByDescending { it.second.playing && !it.second.paused }
                .thenByDescending { it.second.playing }
                .thenByDescending { it.second.lastInputAt }
                .thenByDescending { it.first.key == last },
        )
    }

    /** The screen the phone should talk to right now, or null if there are none. */
    suspend fun active(c: AppContainer): Screen? = ranked(c).firstOrNull()?.first
}
