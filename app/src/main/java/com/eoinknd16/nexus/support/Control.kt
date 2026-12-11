package com.eoinknd16.nexus.support

import com.eoinknd16.nexus.AppContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the phone last sent to a screen ("cast"), so the mini player can follow it. */
object CastSession {
    private val _target = MutableStateFlow<String?>(null)
    /** Key of the screen something was sent to (cleared when it stops or you close it). */
    val target: StateFlow<String?> = _target
    var title: String? = null; private set
    var poster: String? = null; private set
    var startedAt = 0L; private set

    fun start(screen: Screen, title: String?, poster: String?) {
        this.title = title; this.poster = poster; startedAt = System.currentTimeMillis()
        _target.value = screen.key
    }
    fun end() { _target.value = null }
}

/**
 * One way to drive any Nexus screen. TVs take exact commands; PCs get the matching controller
 * input (OK pauses, left/right skip), since that's what the PC player listens to.
 */
object Control {
    // Samsung TVs on this Wi-Fi get their keys straight over the network, like the TV's own remote
    // (fast, and works without the internet). Everything else goes through the pairing server.
    private fun local(s: Screen.Tv) = SamsungLocal.linked(s.tv.deviceId)
    private suspend fun press(s: Screen.Tv, key: String, times: Int = 1): Boolean {
        val l = local(s) ?: return false
        return runCatching { repeat(times) { SamsungLocal.key(l, key, s.tv.deviceId) } }.isSuccess
    }
    private val lastPaused = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    suspend fun togglePause(c: AppContainer, s: Screen) = when (s) {
        is Screen.Tv -> {
            val wasPaused = lastPaused[s.key] ?: false
            if (press(s, if (wasPaused) "KEY_PLAY" else "KEY_PAUSE")) lastPaused[s.key] = !wasPaused
            else PairedTvs.send(s.tv, "togglePause")
        }
        is Screen.Pc -> c.pc.navOn(s.cfg, "confirm")
    }
    suspend fun seekBy(c: AppContainer, s: Screen, seconds: Int) = when (s) {
        // Nexus TV skips 10s a press and speeds up after 30s, so ±10 is one press and ±30 three.
        is Screen.Tv -> if (!press(s, if (seconds < 0) "KEY_REWIND" else "KEY_FF", (kotlin.math.abs(seconds) / 10).coerceIn(1, 6))) PairedTvs.send(s.tv, "seek", mapOf("by" to seconds.toString())) else Unit
        is Screen.Pc -> c.pc.navOn(s.cfg, if (seconds < 0) "left" else "right")
    }
    suspend fun seekTo(s: Screen, seconds: Double) { if (s is Screen.Tv) PairedTvs.send(s.tv, "seek", mapOf("to" to seconds.toString())) }
    suspend fun stop(c: AppContainer, s: Screen) = when (s) {
        is Screen.Tv -> if (!press(s, "KEY_STOP")) PairedTvs.send(s.tv, "stop") else Unit
        is Screen.Pc -> c.pc.navOn(s.cfg, "back")
    }
    suspend fun next(c: AppContainer, s: Screen) = when (s) {
        is Screen.Tv -> key(c, s, "right")
        is Screen.Pc -> c.pc.navOn(s.cfg, "skipNext")
    }
    private val samsungKeys = mapOf(
        "up" to "KEY_UP", "down" to "KEY_DOWN", "left" to "KEY_LEFT", "right" to "KEY_RIGHT",
        "ok" to "KEY_ENTER", "back" to "KEY_RETURN", "playpause" to "KEY_PLAY",
        "volumeUp" to "KEY_VOLUP", "volumeDown" to "KEY_VOLDOWN",
    )
    suspend fun key(c: AppContainer, s: Screen, k: String) = when (s) {
        is Screen.Tv -> {
            val sk = samsungKeys[k]
            // "home" means Nexus's own home screen, which only the app knows; the rest are real TV keys.
            if (sk == null || !press(s, sk)) PairedTvs.send(s.tv, "key", mapOf("key" to k)) else Unit
        }
        is Screen.Pc -> c.pc.navOn(s.cfg, when (k) { "ok" -> "confirm"; "playpause" -> "confirm"; else -> k })
    }
    /** Remember play/pause from the screen's answers so the local toggle sends the right key. */
    fun saw(s: Screen, st: ScreenState) { if (st.playing) lastPaused[s.key] = st.paused }

    /**
     * Keeps [onState] fed with what [s] is doing while the caller is on screen. Between real
     * answers the position ticks on locally, so progress bars move smoothly.
     */
    suspend fun follow(c: AppContainer, s: Screen, everyMs: Long = 3000, onState: (ScreenState) -> Unit) {
        var last: ScreenState? = null
        var lastAt = 0L
        var n = 0
        while (true) {
            if (System.currentTimeMillis() - lastAt >= everyMs || last == null) {
                // TVs answer only when asked; ask on every other round and read in between.
                val st = runCatching { Screens.probe(c, s, askTv = n++ % 2 == 0) }.getOrNull()
                if (st != null) { last = st; lastAt = System.currentTimeMillis(); saw(s, st); onState(st) }
            } else {
                val l = last!!
                if (l.playing && !l.paused && l.dur > 0) onState(l.copy(pos = (l.pos + (System.currentTimeMillis() - lastAt) / 1000.0).coerceAtMost(l.dur)))
            }
            delay(500)
        }
    }
}
