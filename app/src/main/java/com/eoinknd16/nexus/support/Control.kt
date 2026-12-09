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
    suspend fun togglePause(c: AppContainer, s: Screen) = when (s) {
        is Screen.Tv -> PairedTvs.send(s.tv, "togglePause")
        is Screen.Pc -> c.pc.navOn(s.cfg, "confirm")
    }
    suspend fun seekBy(c: AppContainer, s: Screen, seconds: Int) = when (s) {
        is Screen.Tv -> PairedTvs.send(s.tv, "seek", mapOf("by" to seconds.toString()))
        is Screen.Pc -> c.pc.navOn(s.cfg, if (seconds < 0) "left" else "right")
    }
    suspend fun seekTo(s: Screen, seconds: Double) { if (s is Screen.Tv) PairedTvs.send(s.tv, "seek", mapOf("to" to seconds.toString())) }
    suspend fun stop(c: AppContainer, s: Screen) = when (s) {
        is Screen.Tv -> PairedTvs.send(s.tv, "stop")
        is Screen.Pc -> c.pc.navOn(s.cfg, "back")
    }
    suspend fun next(c: AppContainer, s: Screen) = when (s) {
        is Screen.Tv -> PairedTvs.send(s.tv, "key", mapOf("key" to "right"))
        is Screen.Pc -> c.pc.navOn(s.cfg, "skipNext")
    }
    suspend fun key(c: AppContainer, s: Screen, k: String) = when (s) {
        is Screen.Tv -> PairedTvs.send(s.tv, "key", mapOf("key" to k))
        is Screen.Pc -> c.pc.navOn(s.cfg, when (k) { "ok" -> "confirm"; "playpause" -> "confirm"; else -> k })
    }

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
                if (st != null) { last = st; lastAt = System.currentTimeMillis(); onState(st) }
            } else {
                val l = last!!
                if (l.playing && !l.paused && l.dur > 0) onState(l.copy(pos = (l.pos + (System.currentTimeMillis() - lastAt) / 1000.0).coerceAtMost(l.dur)))
            }
            delay(500)
        }
    }
}
