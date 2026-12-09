package com.eoinknd16.nexus.ui.remote

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.eoinknd16.nexus.support.CastSession
import com.eoinknd16.nexus.support.Control
import com.eoinknd16.nexus.support.PairedTvs
import com.eoinknd16.nexus.support.Screen
import com.eoinknd16.nexus.support.ScreenState
import com.eoinknd16.nexus.support.Screens
import com.eoinknd16.nexus.ui.LocalNav
import com.eoinknd16.nexus.ui.Routes
import com.eoinknd16.nexus.ui.appContainer
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.theme.Nx
import kotlinx.coroutines.launch

/**
 * The mini player: after you send something to a screen it sits at the bottom with what's
 * playing there, a live progress line and pause / skip. Tap it for the full remote.
 */
@Composable
fun NowPlayingBar(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val c = appContainer()
    LaunchedEffect(Unit) { PairedTvs.init(context.applicationContext); Screens.init(context.applicationContext) }
    val key by CastSession.target.collectAsState()
    val tvs by PairedTvs.list.collectAsState()
    val screen = remember(key, tvs.size) { key?.let { k -> Screens.all(c).firstOrNull { it.key == k } } }
    var state by remember(key) { mutableStateOf<ScreenState?>(null) }
    var idle by remember(key) { mutableIntStateOf(0) }
    // Optimistic pause: flips straight away, the screen's answer confirms it.
    var pausedLocal by remember(key) { mutableStateOf<Boolean?>(null) }
    val scope = rememberCoroutineScope()
    val nav = LocalNav.current

    LaunchedEffect(screen?.key) {
        val s = screen ?: return@LaunchedEffect
        var lastReal = 0L
        Control.follow(c, s) { st ->
            state = st
            if (pausedLocal != null && st.paused == pausedLocal) pausedLocal = null
            // Give up following once it's clearly over (not on the first minute while it starts).
            if (!st.playing && System.currentTimeMillis() - CastSession.startedAt > 60_000) {
                if (System.currentTimeMillis() - lastReal > 2500) { idle++; lastReal = System.currentTimeMillis() }
                if (idle >= 4) CastSession.end()
            } else if (st.playing) idle = 0
        }
    }

    AnimatedVisibility(
        visible = screen != null,
        enter = slideInVertically(tween(380)) { it } + fadeIn(tween(300)),
        exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(200)),
        modifier = modifier,
    ) {
        val s = screen ?: return@AnimatedVisibility
        val st = state
        val paused = pausedLocal ?: st?.paused ?: false
        val title = st?.title ?: CastSession.title ?: "Sending…"
        val poster = st?.poster ?: CastSession.poster
        val frac by animateFloatAsState(if (st != null && st.dur > 0) (st.pos / st.dur).toFloat().coerceIn(0f, 1f) else 0f, tween(600), label = "np")
        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().clip(shape)
                .background(Brush.horizontalGradient(listOf(Color(0xF0141A2A), Color(0xF01A1230))))
                .border(1.dp, Nx.Magenta.copy(alpha = 0.35f), shape)
                .nexusPress({ Screens.choose(s); nav.navigate(Routes.TV_REMOTE) }),
        ) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp, 64.dp).clip(RoundedCornerShape(8.dp)).background(Nx.Text.copy(alpha = 0.06f))) {
                    Crossfade(poster, label = "poster") { p -> if (p != null) AsyncImage(p, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().fillMaxHeight()) }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Crossfade(title, label = "title") { t -> Text(t, style = MaterialTheme.typography.titleSmall, color = Nx.Text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Text(
                        when { st == null -> "Connecting to ${s.name}…"; !st.online -> "${s.name} isn't answering"; !st.playing -> "Starting on ${s.name}…"
                            else -> (if (paused) "Paused" else "Playing") + " on ${s.name}" },
                        style = MaterialTheme.typography.labelSmall, color = Nx.Muted, maxLines = 1,
                    )
                }
                BarIcon(Icons.Filled.Replay10, "Back 10 seconds") { scope.launch { runCatching { Control.seekBy(c, s, -10) } } }
                BarIcon(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (paused) "Play" else "Pause", big = true) {
                    pausedLocal = !paused
                    scope.launch { runCatching { Control.togglePause(c, s) } }
                }
                BarIcon(Icons.Filled.Forward10, "Forward 10 seconds") { scope.launch { runCatching { Control.seekBy(c, s, 10) } } }
                BarIcon(Icons.Filled.Close, "Close", tint = Nx.Muted) { CastSession.end() }
            }
            // Live progress line along the bottom edge.
            Box(Modifier.fillMaxWidth().height(3.dp).background(Nx.Text.copy(alpha = 0.08f))) {
                Box(Modifier.fillMaxWidth(frac).height(3.dp).background(Brush.horizontalGradient(listOf(Nx.Cyan, Nx.Magenta))))
            }
        }
    }
}

@Composable
private fun BarIcon(icon: ImageVector, label: String, big: Boolean = false, tint: Color = Nx.Text, onClick: () -> Unit) {
    Box(
        Modifier.size(if (big) 44.dp else 38.dp).clip(CircleShape).background(if (big) Nx.Magenta.copy(alpha = 0.28f) else Color.Transparent).nexusPress(onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint, modifier = Modifier.size(if (big) 26.dp else 22.dp)) }
}

/** Hands the title to [screen] and starts the mini player following it. */
fun noteCast(screen: Screen, title: String?, poster: String?) = CastSession.start(screen, title, poster)
