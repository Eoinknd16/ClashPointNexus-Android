package com.eoinknd16.nexus.ui.remote

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.eoinknd16.nexus.core.describe
import com.eoinknd16.nexus.support.CastSession
import com.eoinknd16.nexus.support.Control
import com.eoinknd16.nexus.support.LocalTv
import com.eoinknd16.nexus.support.PairedTvs
import com.eoinknd16.nexus.support.SamsungLocal
import com.eoinknd16.nexus.support.Screen
import com.eoinknd16.nexus.support.ScreenState
import com.eoinknd16.nexus.support.Screens
import com.eoinknd16.nexus.ui.LocalNav
import com.eoinknd16.nexus.ui.Routes
import com.eoinknd16.nexus.ui.ScreenHeader
import com.eoinknd16.nexus.ui.appContainer
import com.eoinknd16.nexus.ui.fx.HoloPanel
import com.eoinknd16.nexus.ui.fx.HudLabel
import com.eoinknd16.nexus.ui.fx.NexusBackdrop
import com.eoinknd16.nexus.ui.fx.NexusButton
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.theme.Nx
import kotlinx.coroutines.launch
import kotlin.math.abs

private fun clockOf(sec: Double): String {
    val t = sec.toLong().coerceAtLeast(0); val h = t / 3600; val m = t % 3600 / 60; val s = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/**
 * One remote for every Nexus screen (PCs over home Wi-Fi, Samsung / Fire TVs anywhere). Opens on the
 * screen in use; switch with one tap. Touchpad or buttons, a live now-playing card, and for Samsung
 * TVs on this Wi-Fi: turn on and open Nexus TV.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemoteScreen() {
    val context = LocalContext.current
    val c = appContainer()
    LaunchedEffect(Unit) {
        PairedTvs.init(context.applicationContext); Screens.init(context.applicationContext); SamsungLocal.init(context.applicationContext)
    }
    val tvs by PairedTvs.list.collectAsState()
    val pcs by c.pcSaved.state.collectAsState()
    val pcActive by c.pcStore.state.collectAsState()
    var ranked by remember { mutableStateOf<List<Pair<Screen, ScreenState>>>(emptyList()) }
    var selectedKey by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val nav = LocalNav.current
    val haptic = LocalHapticFeedback.current
    val prefs = remember { context.getSharedPreferences("remote_ui", android.content.Context.MODE_PRIVATE) }
    var touchpad by remember { mutableStateOf(prefs.getBoolean("touchpad", true)) }

    LaunchedEffect(tvs.size, pcs.pcs.size, pcActive.key) {
        checking = true
        ranked = Screens.ranked(c)
        if (selectedKey == null || ranked.none { it.first.key == selectedKey }) selectedKey = ranked.firstOrNull()?.first?.key
        checking = false
    }
    val screen = ranked.firstOrNull { it.first.key == selectedKey }?.first
    var state by remember(screen?.key) { mutableStateOf(ranked.firstOrNull { it.first.key == selectedKey }?.second) }
    var pausedLocal by remember(screen?.key) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(screen?.key) {
        val s = screen ?: return@LaunchedEffect
        Control.follow(c, s, everyMs = 2500) { st -> state = st; if (pausedLocal != null && st.paused == pausedLocal) pausedLocal = null }
    }

    fun act(label: String, block: suspend () -> Unit) {
        scope.launch { runCatching { block() }.onFailure { note = "$label: " + (it.message ?: it.describe()) } }
    }
    fun key(k: String) { val s = screen ?: return; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); act(s.name) { Control.key(c, s, k) } }

    NexusBackdrop(intensity = 0.35f) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            ScreenHeader("Remote", screen?.let { "${it.name} · ${it.kind}" } ?: if (checking) "Finding screens…" else "Pair a screen")

            // Screen switcher: every PC and TV. Dot: green = Nexus open, magenta = playing.
            if (ranked.isNotEmpty()) Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ranked.forEach { (s, st) ->
                    ScreenChip(s.name, s.key == selectedKey, when { st.playing -> Nx.Magenta; st.online -> Nx.Lime; else -> Nx.Muted }) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        selectedKey = s.key; note = null; Screens.choose(s)
                    }
                }
            }

            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                AnimatedVisibility(note != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Text(note.orEmpty(), color = Nx.Danger, style = MaterialTheme.typography.labelMedium, modifier = Modifier.nexusPress({ note = null }))
                }
                LaunchedEffect(note) { if (note != null) { kotlinx.coroutines.delay(6000); note = null } }

                if (screen == null) {
                    if (!checking) {
                        Text("No screens yet. Pair a Samsung or Fire TV below, or pair your PC under Settings › PC.", color = Nx.Muted)
                        PairPanel()
                    }
                    return@Column
                }

                AnimatedContent(screen.key, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, label = "screen") { _ ->
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        val st = state
                        StatusLine(screen, st)
                        if (screen is Screen.Tv && st?.online != true) PowerPanel(screen) { note = it }
                        if (screen is Screen.Pc && st?.online == false) NexusButton("Wake ${screen.name}", accent = Nx.Lime) { act("Wake") { c.pc.wake(screen.cfg) }; note = "Wake-up sent" }

                        NowPlayingCard(screen, st, pausedLocal,
                            onToggle = { p -> pausedLocal = !p; haptic.performHapticFeedback(HapticFeedbackType.LongPress); act(screen.name) { Control.togglePause(c, screen) } },
                            onSeekBy = { sec -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); act(screen.name) { Control.seekBy(c, screen, sec) } },
                            onSeekTo = { to -> act(screen.name) { Control.seekTo(screen, to) } },
                            onSubs = { l -> act(screen.name) { if (screen is Screen.Tv) PairedTvs.send(screen.tv, "subtitles", mapOf("lang" to l)) else Control.key(c, screen, "toggleSubtitles") } },
                            onStop = { act(screen.name) { Control.stop(c, screen) }; CastSession.end() },
                            onNext = { act(screen.name) { Control.next(c, screen) } },
                        )

                        // Control surface
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HudLabel("Control", Modifier.weight(1f))
                            ModeToggle(touchpad) { touchpad = it; prefs.edit().putBoolean("touchpad", it).apply() }
                        }
                        Crossfade(touchpad, label = "surface") { tp ->
                            if (tp) Touchpad(onDir = { key(it) }, onOk = { key("ok") }) else DPad(onKey = { key(it) })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            PillKey(Icons.AutoMirrored.Filled.ArrowBack, "Back") { key("back") }
                            if (screen is Screen.Tv) PillKey(Icons.Filled.PlayArrow, "Play/pause") { key("playpause") }
                            else PillKey(Icons.Filled.Apps, "Menu") { key("menu") }
                            if (screen is Screen.Pc) PillKey(Icons.Filled.Home, "Quick menu") { key("quickMenu") }
                        }
                        // Volume: PCs by Nexus, Samsung TVs over this Wi-Fi when set up.
                        val local = (screen as? Screen.Tv)?.let { SamsungLocal.linked(it.tv.deviceId) }
                        if (screen is Screen.Pc || local != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            PillKey(Icons.AutoMirrored.Filled.VolumeDown, "Volume down") {
                                if (screen is Screen.Pc) key("volumeDown") else act("Volume") { SamsungLocal.key(local!!, "KEY_VOLDOWN", (screen as Screen.Tv).tv.deviceId) }
                            }
                            PillKey(Icons.AutoMirrored.Filled.VolumeUp, "Volume up") {
                                if (screen is Screen.Pc) key("volumeUp") else act("Volume") { SamsungLocal.key(local!!, "KEY_VOLUP", (screen as Screen.Tv).tv.deviceId) }
                            }
                            if (local != null) PillKey(Icons.Filled.PowerSettingsNew, "Turn off") { act("Power") { SamsungLocal.key(local, "KEY_POWER", (screen as Screen.Tv).tv.deviceId) } }
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexusButton("Find something to play", accent = Nx.Magenta) { Screens.choose(screen); nav.navigate(Routes.SEARCH) }
                            if (screen is Screen.Pc) NexusButton("Full PC remote") { scope.launch { c.pc.switchTo(screen.cfg.key); nav.navigate(Routes.PC) } }
                        }

                        if (screen is Screen.Tv) TvManage(screen)
                    }
                }
                PairPanel()
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

@Composable
private fun ScreenChip(name: String, selected: Boolean, dot: Color, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Nx.Cyan.copy(alpha = 0.22f) else Nx.Text.copy(alpha = 0.05f), tween(220), label = "chipBg")
    val border by animateColorAsState(if (selected) Nx.Cyan else Nx.Text.copy(alpha = 0.10f), tween(220), label = "chipBorder")
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(bg).border(1.dp, border, shape).nexusPress(onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(8.dp))
        Text(name, style = MaterialTheme.typography.labelLarge, color = if (selected) Nx.Text else Nx.Muted, maxLines = 1)
    }
}

@Composable
private fun StatusLine(screen: Screen, st: ScreenState?) {
    val (text, color) = when {
        st == null -> "Connecting…" to Nx.Muted
        !st.online && screen is Screen.Pc -> "${screen.name} is off or not on this Wi-Fi" to Nx.Muted
        !st.online -> "Nexus isn't open on ${screen.name}" to Nx.Amber
        else -> "Connected to ${screen.name}" + (st.screenName?.let { " · $it" } ?: "") to Nx.Lime
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        val pulse = remember { Animatable(0.4f) }
        LaunchedEffect(st?.online) { while (st?.online == true) { pulse.animateTo(1f, tween(900)); pulse.animateTo(0.4f, tween(900)) } }
        Box(Modifier.size(8.dp).graphicsLayer { alpha = if (st?.online == true) pulse.value else 1f }.clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(text, color = color, style = MaterialTheme.typography.labelMedium)
    }
}

/** Samsung TVs on this Wi-Fi: turn on + open Nexus TV (set up once per TV). */
@Composable
private fun PowerPanel(screen: Screen.Tv, onNote: (String) -> Unit) {
    if (!screen.tv.platform.contains("Samsung", true)) {
        HoloPanel(Modifier.fillMaxWidth(), accent = Nx.Amber) {
            Text("Open Nexus on ${screen.name}", style = MaterialTheme.typography.titleSmall, color = Nx.Text)
            Text("Fire TV can't be turned on from a phone; open Nexus with its own remote.", color = Nx.Muted, style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var linked by remember(screen.key) { mutableStateOf(SamsungLocal.linked(screen.tv.deviceId)) }
    var busy by remember { mutableStateOf<String?>(null) }
    var choices by remember { mutableStateOf<List<LocalTv>?>(null) }
    HoloPanel(Modifier.fillMaxWidth(), accent = Nx.Lime) {
        Text("Turn on ${screen.name}", style = MaterialTheme.typography.titleSmall, color = Nx.Text)
        Text(
            if (linked == null) "Set up once while you're home on the same Wi-Fi: Nexus finds the TV. The TV may ask to Allow Nexus."
            else "Turns the TV on and opens Nexus TV. Works on the same Wi-Fi as the TV.",
            color = Nx.Muted, style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(10.dp))
        val l = linked
        NexusButton(busy ?: if (l == null) "Find this TV on Wi-Fi" else "Turn on & open Nexus", icon = Icons.Filled.PowerSettingsNew, filled = true, accent = Nx.Lime, enabled = busy == null) {
            scope.launch {
                if (l == null) {
                    busy = "Looking for Samsung TVs…"
                    val found = SamsungLocal.discover(context)
                    busy = null
                    when {
                        found.isEmpty() -> onNote("No Samsung TV answered on this Wi-Fi. Is the TV on and the phone on the same network?")
                        found.size == 1 -> { SamsungLocal.link(screen.tv.deviceId, found[0]); linked = found[0] }
                        else -> choices = found
                    }
                } else {
                    runCatching { SamsungLocal.powerOnAndOpen(l, screen.tv.deviceId) { busy = it } }
                        .fold({ onNote(it) }, { onNote(it.message ?: it.describe()) })
                    busy = null
                }
            }
        }
        if (l != null) Text("${l.name} · ${l.ip}", color = Nx.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp).nexusPress({ SamsungLocal.unlink(screen.tv.deviceId); linked = null }))
    }
    choices?.let { list ->
        AlertDialog(
            onDismissRequest = { choices = null },
            title = { Text("Which TV is ${screen.name}?") },
            text = {
                Column { list.forEach { t -> Text("${t.name}  ·  ${t.model}", color = Nx.Text, modifier = Modifier.fillMaxWidth().nexusPress({ SamsungLocal.link(screen.tv.deviceId, t); linked = t; choices = null }).padding(12.dp)) } }
            },
            confirmButton = { TextButton({ choices = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NowPlayingCard(
    screen: Screen, st: ScreenState?, pausedLocal: Boolean?,
    onToggle: (Boolean) -> Unit, onSeekBy: (Int) -> Unit, onSeekTo: (Double) -> Unit,
    onSubs: (String) -> Unit, onStop: () -> Unit, onNext: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(Color(0xFF0E1220)).border(1.dp, Nx.Magenta.copy(alpha = 0.25f), shape)) {
        // The poster, dimmed, as the card's backdrop.
        Crossfade(st?.poster, label = "bg", modifier = Modifier.matchParentSize()) { p ->
            if (p != null) AsyncImage(p, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.22f })
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE0E1220)))))
        Column(Modifier.padding(16.dp)) {
            if (st?.playing != true) {
                Text("Nothing playing", style = MaterialTheme.typography.titleMedium, color = Nx.Text)
                Text("Pick something in Nexus and press TV, or browse with the remote below.", color = Nx.Muted, style = MaterialTheme.typography.bodySmall)
                return@Column
            }
            val paused = pausedLocal ?: st.paused
            Row(verticalAlignment = Alignment.CenterVertically) {
                st.poster?.let {
                    AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp, 96.dp).clip(RoundedCornerShape(10.dp)))
                    Spacer(Modifier.width(14.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(st.title ?: "", style = MaterialTheme.typography.titleMedium, color = Nx.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (paused) "Paused" else "Playing", color = if (paused) Nx.Amber else Nx.Lime, style = MaterialTheme.typography.labelMedium)
                    st.error?.let { Text(it, color = Nx.Danger, style = MaterialTheme.typography.labelSmall) }
                }
            }
            Spacer(Modifier.height(12.dp))
            val dur = st.dur
            if (dur > 0) {
                var dragging by remember { mutableStateOf(false) }
                var dragPos by remember { mutableFloatStateOf(0f) }
                val live by animateFloatAsState((st.pos / dur).toFloat().coerceIn(0f, 1f), tween(500), label = "pos")
                Slider(
                    value = if (dragging) dragPos else live,
                    onValueChange = { dragging = true; dragPos = it },
                    onValueChangeFinished = { dragging = false; if (screen is Screen.Tv) onSeekTo((dragPos * dur).toDouble()) },
                    enabled = screen is Screen.Tv,
                    colors = SliderDefaults.colors(thumbColor = Nx.Magenta, activeTrackColor = Nx.Magenta, inactiveTrackColor = Nx.Text.copy(alpha = 0.15f)),
                )
                Row(Modifier.fillMaxWidth()) {
                    Text(clockOf(if (dragging) dragPos * dur else st.pos), color = Nx.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Text("-" + clockOf(dur - st.pos), color = Nx.Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                if (screen is Screen.Tv) RoundIcon(Icons.Filled.Replay30, "Back 30 seconds") { onSeekBy(-30) }
                RoundIcon(Icons.Filled.Replay10, "Back 10 seconds") { onSeekBy(-10) }
                PlayPause(paused) { onToggle(paused) }
                RoundIcon(Icons.Filled.Forward10, "Forward 10 seconds") { onSeekBy(10) }
                if (screen is Screen.Tv) RoundIcon(Icons.Filled.Forward30, "Forward 30 seconds") { onSeekBy(30) }
            }
            Spacer(Modifier.height(10.dp))
            var subsOpen by remember { mutableStateOf(false) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (screen is Screen.Tv) NexusButton("Subtitles", icon = Icons.Filled.ClosedCaption, enabled = st.subs.isNotEmpty()) { subsOpen = true }
                else NexusButton("Subtitles", icon = Icons.Filled.ClosedCaption) { onSubs("toggle") }
                if (screen is Screen.Pc) NexusButton("Next episode", icon = Icons.Filled.SkipNext) { onNext() }
                NexusButton("Stop", icon = Icons.Filled.Stop, accent = Nx.Danger) { onStop() }
            }
            if (subsOpen) AlertDialog(
                onDismissRequest = { subsOpen = false },
                title = { Text("Subtitles") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        (listOf("off") + st.subs).forEach { l ->
                            Text(if (l == "off") "Off" else l, color = Nx.Text, modifier = Modifier.fillMaxWidth().nexusPress({ subsOpen = false; onSubs(l) }).padding(12.dp))
                        }
                    }
                },
                confirmButton = { TextButton({ subsOpen = false }) { Text("Close") } },
            )
        }
    }
}

@Composable
private fun PlayPause(paused: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(72.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Nx.Magenta, Nx.Cyan))).nexusPress(onClick),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(paused, transitionSpec = { (fadeIn(tween(150)) togetherWith fadeOut(tween(120))) }, label = "pp") { p ->
            Icon(if (p) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (p) "Play" else "Pause", tint = Color.White, modifier = Modifier.size(38.dp))
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(50.dp).clip(CircleShape).background(Nx.Text.copy(alpha = 0.08f)).nexusPress(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Nx.Text, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun PillKey(icon: ImageVector, label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(Nx.Text.copy(alpha = 0.07f)).border(1.dp, Nx.Text.copy(alpha = 0.08f), shape).nexusPress(onClick).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Nx.Text, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = Nx.Text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ModeToggle(touchpad: Boolean, onChange: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(Modifier.clip(shape).background(Nx.Text.copy(alpha = 0.06f)).padding(3.dp)) {
        listOf(true to "Touchpad", false to "Buttons").forEach { (v, label) ->
            val bg by animateColorAsState(if (touchpad == v) Nx.Cyan.copy(alpha = 0.25f) else Color.Transparent, tween(200), label = "mode")
            Text(label, color = if (touchpad == v) Nx.Text else Nx.Muted, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clip(shape).background(bg).nexusPress({ onChange(v) }).padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
}

/**
 * Apple-TV-style pad: swipe to move (a long swipe moves several steps, one tick each), tap for OK.
 * A soft light follows your finger.
 */
@Composable
private fun Touchpad(onDir: (String) -> Unit, onOk: () -> Unit) {
    val density = LocalDensity.current
    val step = with(density) { 56.dp.toPx() }
    var touch by remember { mutableStateOf<Offset?>(null) }
    val glow by animateFloatAsState(if (touch != null) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow), label = "glow")
    var last by remember { mutableStateOf(Offset.Zero) }
    val ripple = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier.fillMaxWidth().aspectRatio(1.15f).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF151B2C), Color(0xFF0C101B))))
            .border(1.dp, Nx.Cyan.copy(alpha = 0.18f), shape)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { p -> last = p; onOk(); scope.launch { ripple.snapTo(0f); ripple.animateTo(1f, tween(450)) } })
            }
            .pointerInput(Unit) {
                var acc = Offset.Zero
                detectDragGestures(
                    onDragStart = { p -> touch = p; last = p; acc = Offset.Zero },
                    onDragEnd = { touch = null },
                    onDragCancel = { touch = null },
                ) { change, d ->
                    touch = change.position; last = change.position
                    acc += d
                    // Whichever way moved furthest wins; each full step is one press.
                    while (abs(acc.x) >= step || abs(acc.y) >= step) {
                        if (abs(acc.x) > abs(acc.y)) { onDir(if (acc.x > 0) "right" else "left"); acc = acc.copy(x = acc.x - step * kotlin.math.sign(acc.x), y = 0f) }
                        else { onDir(if (acc.y > 0) "down" else "up"); acc = acc.copy(y = acc.y - step * kotlin.math.sign(acc.y), x = 0f) }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val p = touch ?: last
            if (glow > 0.01f) drawCircle(Brush.radialGradient(listOf(Nx.Cyan.copy(alpha = 0.28f * glow), Color.Transparent), center = p, radius = size.minDimension * 0.45f), radius = size.minDimension * 0.45f, center = p)
            if (ripple.value in 0.001f..0.999f) drawCircle(Nx.Cyan.copy(alpha = 0.35f * (1f - ripple.value)), radius = size.minDimension * 0.35f * ripple.value, center = last)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.TouchApp, null, tint = Nx.Muted.copy(alpha = 0.5f), modifier = Modifier.size(28.dp))
            Text("Swipe to move · tap for OK", color = Nx.Muted.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun DPad(onKey: (String) -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(260.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF1A2134), Color(0xFF0E1320)))).border(1.dp, Nx.Cyan.copy(alpha = 0.18f), CircleShape),
        ) {
            DirKey(Icons.Filled.KeyboardArrowUp, Modifier.align(Alignment.TopCenter)) { onKey("up") }
            DirKey(Icons.Filled.KeyboardArrowDown, Modifier.align(Alignment.BottomCenter)) { onKey("down") }
            DirKey(Icons.Filled.KeyboardArrowLeft, Modifier.align(Alignment.CenterStart)) { onKey("left") }
            DirKey(Icons.Filled.KeyboardArrowRight, Modifier.align(Alignment.CenterEnd)) { onKey("right") }
            Box(
                Modifier.align(Alignment.Center).size(104.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Nx.Cyan.copy(alpha = 0.35f), Nx.Magenta.copy(alpha = 0.35f)))).nexusPress({ onKey("ok") }),
                contentAlignment = Alignment.Center,
            ) { Text("OK", color = Nx.Text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun DirKey(icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(78.dp).clip(CircleShape).nexusPress(onClick), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Nx.Text, modifier = Modifier.size(40.dp)) }
}

@Composable
private fun TvManage(screen: Screen.Tv) {
    val scope = rememberCoroutineScope()
    var confirmUnpair by remember { mutableStateOf(false) }
    HudLabel("This TV")
    NexusButton("Unpair ${screen.name}", accent = Nx.Danger) { confirmUnpair = true }
    if (confirmUnpair) AlertDialog(
        onDismissRequest = { confirmUnpair = false },
        title = { Text("Unpair ${screen.name}?") },
        text = { Text("This phone won't be able to control it until you pair again.") },
        confirmButton = { TextButton({ confirmUnpair = false; scope.launch { PairedTvs.unpair(screen.tv); SamsungLocal.unlink(screen.tv.deviceId) } }) { Text("Unpair") } },
        dismissButton = { TextButton({ confirmUnpair = false }) { Text("Cancel") } },
    )
}

@Composable
fun PairPanel() {
    var open by remember { mutableStateOf(PairedTvs.list.value.isEmpty()) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    HoloPanel(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().nexusPress({ open = !open }), verticalAlignment = Alignment.CenterVertically) {
            Text(if (PairedTvs.list.value.isEmpty()) "Pair a TV" else "Pair another TV", style = MaterialTheme.typography.titleMedium, color = Nx.Text, modifier = Modifier.weight(1f))
            val r by animateFloatAsState(if (open) 180f else 0f, tween(250), label = "chev")
            Icon(Icons.Filled.KeyboardArrowDown, null, tint = Nx.Muted, modifier = Modifier.graphicsLayer { rotationZ = r })
        }
        AnimatedVisibility(open, enter = expandVertically(tween(260)) + fadeIn(), exit = shrinkVertically(tween(220)) + fadeOut()) {
            Column {
                Text("On the TV, open Nexus › Settings › Control from your phone › Show a pairing code, then type it here.", color = Nx.Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = code, onValueChange = { code = it.filter { ch -> ch.isDigit() }.take(6) }, label = { Text("6-digit code") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Nx.Text, unfocusedTextColor = Nx.Text, focusedBorderColor = Nx.Cyan),
                )
                msg?.let { Text(it, color = if (it.startsWith("Paired")) Nx.Lime else Nx.Danger, style = MaterialTheme.typography.labelMedium) }
                Spacer(Modifier.height(10.dp))
                NexusButton(if (busy) "Pairing…" else "Pair", filled = true, enabled = code.length == 6 && !busy) {
                    busy = true
                    scope.launch {
                        val name = (android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + android.os.Build.MODEL).take(40)
                        msg = runCatching { PairedTvs.pair(code, name) }.fold({ code = ""; "Paired with ${it.name}" }, {
                            if (it is java.net.UnknownHostException) "Can't reach the Nexus server. If it's new, turn Aeroplane mode on and off, then try again."
                            else it.message ?: it.describe()
                        })
                        busy = false
                    }
                }
            }
        }
    }
}
