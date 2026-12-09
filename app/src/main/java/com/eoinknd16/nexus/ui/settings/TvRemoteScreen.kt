package com.eoinknd16.nexus.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.eoinknd16.nexus.core.describe
import com.eoinknd16.nexus.support.PairedTv
import com.eoinknd16.nexus.support.PairedTvs
import com.eoinknd16.nexus.ui.LocalNav
import com.eoinknd16.nexus.ui.Routes
import com.eoinknd16.nexus.ui.ScreenHeader
import com.eoinknd16.nexus.ui.fx.HoloPanel
import com.eoinknd16.nexus.ui.fx.HudLabel
import com.eoinknd16.nexus.ui.fx.NexusBackdrop
import com.eoinknd16.nexus.ui.fx.NexusButton
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.theme.Nx
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

private fun clockOf(sec: Double): String {
    val t = sec.toLong().coerceAtLeast(0); val h = t / 3600; val m = t % 3600 / 60; val s = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/**
 * One remote for every Nexus screen: paired PCs (over home Wi-Fi) and Samsung / Fire TVs (through the
 * support server). It opens on whichever screen is in use (playing, or last touched), and you can
 * switch with one tap; a screen you pick stays picked for 20 minutes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvRemoteScreen() {
    val context = LocalContext.current
    val c = com.eoinknd16.nexus.ui.appContainer()
    LaunchedEffect(Unit) { PairedTvs.init(context.applicationContext); com.eoinknd16.nexus.support.Screens.init(context.applicationContext) }
    val tvs by PairedTvs.list.collectAsState()
    val pcs by c.pcSaved.state.collectAsState()
    val pcActive by c.pcStore.state.collectAsState()
    var ranked by remember { mutableStateOf<List<Pair<com.eoinknd16.nexus.support.Screen, com.eoinknd16.nexus.support.ScreenState>>>(emptyList()) }
    var selectedKey by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val nav = LocalNav.current

    // Which screen is in use? Asked once when the remote opens (and when the list changes).
    LaunchedEffect(tvs.size, pcs.pcs.size, pcActive.key) {
        checking = true
        ranked = com.eoinknd16.nexus.support.Screens.ranked(c)
        if (selectedKey == null || ranked.none { it.first.key == selectedKey }) selectedKey = ranked.firstOrNull()?.first?.key
        checking = false
    }
    val screen = ranked.firstOrNull { it.first.key == selectedKey }?.first
    var state by remember(screen?.key) { mutableStateOf(ranked.firstOrNull { it.first.key == selectedKey }?.second) }

    // Keep what's on the selected screen fresh while the remote is open.
    LaunchedEffect(screen?.key) {
        val s = screen ?: return@LaunchedEffect
        var n = 0
        while (true) {
            delay(2500)
            state = com.eoinknd16.nexus.support.Screens.probe(c, s, askTv = n++ % 2 == 0)
        }
    }

    fun tvSend(type: String, payload: Map<String, String> = emptyMap()) {
        val t = (screen as? com.eoinknd16.nexus.support.Screen.Tv)?.tv ?: return
        scope.launch { runCatching { PairedTvs.send(t, type, payload) }.onFailure { note = it.message ?: it.describe() } }
    }
    fun pcNav(action: String) {
        val p = (screen as? com.eoinknd16.nexus.support.Screen.Pc)?.cfg ?: return
        scope.launch { runCatching { c.pc.navOn(p, action) }.onFailure { note = "${p.displayName} didn't respond (${it.describe()})" } }
    }
    /** One key, whichever kind of screen it is. */
    fun key(k: String) = when (screen) {
        is com.eoinknd16.nexus.support.Screen.Pc -> pcNav(if (k == "ok") "confirm" else k)
        is com.eoinknd16.nexus.support.Screen.Tv -> tvSend("key", mapOf("key" to k))
        null -> {}
    }

    NexusBackdrop(intensity = 0.4f) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            ScreenHeader("Remote", screen?.let { "${it.name} · ${it.kind}" } ?: "Pair a screen")
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                note?.let { Text(it, color = Nx.Danger, style = MaterialTheme.typography.labelMedium) }

                // Screen switcher: in-use first. Dot: green = Nexus open, magenta = playing.
                if (ranked.size > 1 || checking) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (checking) Text("Checking which screen is in use…", color = Nx.Muted, style = MaterialTheme.typography.labelMedium)
                    ranked.forEachIndexed { i, (s, st) ->
                        val dot = when { st.playing -> "● "; st.online -> "○ "; else -> "" }
                        NexusButton(dot + s.name + if (i == 0 && st.online) " · in use" else "", filled = s.key == selectedKey, accent = if (st.playing) Nx.Magenta else Nx.Cyan) {
                            selectedKey = s.key; note = null
                            com.eoinknd16.nexus.support.Screens.choose(s)
                        }
                    }
                }

                if (screen == null && !checking) {
                    Text("No screens yet. Pair a Samsung or Fire TV below, or pair your PC under Settings › PC.", color = Nx.Muted)
                    PairPanel()
                    return@Column
                }
                if (screen == null) return@Column

                val st = state
                Text(
                    when { st == null -> "Connecting…"; !st.online && screen is com.eoinknd16.nexus.support.Screen.Pc -> "${screen.name} is off or not on this Wi-Fi."
                        !st.online -> "Nexus isn't open on ${screen.name}. Open it on the TV first."; else -> "Connected to ${screen.name}" },
                    color = if (st?.online == true) Nx.Lime else Nx.Muted, style = MaterialTheme.typography.labelMedium,
                )
                if (screen is com.eoinknd16.nexus.support.Screen.Pc && st?.online == false) {
                    NexusButton("Wake ${screen.name}", accent = Nx.Lime) { scope.launch { runCatching { c.pc.wake(screen.cfg) }; note = "Wake-up sent" } }
                }

                // Now playing
                HoloPanel(Modifier.fillMaxWidth(), accent = Nx.Magenta) {
                    if (st?.playing != true) {
                        Text("Nothing playing", style = MaterialTheme.typography.titleMedium, color = Nx.Text)
                        Text("Find something in Nexus on your phone and press TV on it, or pick it with the remote below.", color = Nx.Muted, style = MaterialTheme.typography.bodySmall)
                    } else {
                        val pos = st.pos; val dur = st.dur; val paused = st.paused
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            st.poster?.let {
                                AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp, 84.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)))
                                Spacer(Modifier.width(12.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(st.title ?: "", style = MaterialTheme.typography.titleMedium, color = Nx.Text, maxLines = 2)
                                Text((if (paused) "Paused · " else "Playing · ") + clockOf(pos) + if (dur > 0) " / " + clockOf(dur) else "", color = Nx.Muted, style = MaterialTheme.typography.labelMedium)
                                st.error?.let { Text(it, color = Nx.Danger, style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                        if (screen is com.eoinknd16.nexus.support.Screen.Tv) {
                            Spacer(Modifier.height(8.dp))
                            var dragging by remember { mutableStateOf(false) }
                            var dragPos by remember { mutableFloatStateOf(0f) }
                            Slider(
                                value = if (dragging) dragPos else if (dur > 0) (pos / dur).toFloat() else 0f,
                                onValueChange = { dragging = true; dragPos = it },
                                onValueChangeFinished = { dragging = false; if (dur > 0) tvSend("seek", mapOf("to" to (dragPos * dur).toString())) },
                                colors = SliderDefaults.colors(thumbColor = Nx.Magenta, activeTrackColor = Nx.Magenta),
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                                RoundKey("-30") { tvSend("seek", mapOf("by" to "-30")) }
                                RoundKey("-10") { tvSend("seek", mapOf("by" to "-10")) }
                                RoundKey(if (paused) "▶" else "⏸", big = true) { tvSend("togglePause") }
                                RoundKey("+10") { tvSend("seek", mapOf("by" to "10")) }
                                RoundKey("+30") { tvSend("seek", mapOf("by" to "30")) }
                            }
                            Spacer(Modifier.height(8.dp))
                            var subsOpen by remember { mutableStateOf(false) }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NexusButton("Subtitles", enabled = st.subs.isNotEmpty()) { subsOpen = true }
                                NexusButton("Stop", accent = Nx.Danger) { tvSend("stop") }
                            }
                            if (subsOpen) AlertDialog(
                                onDismissRequest = { subsOpen = false },
                                title = { Text("Subtitles") },
                                text = {
                                    Column(Modifier.verticalScroll(rememberScrollState())) {
                                        (listOf("off") + st.subs).forEach { l ->
                                            Text(if (l == "off") "Off" else l, color = Nx.Text, modifier = Modifier.fillMaxWidth().nexusPress({ subsOpen = false; tvSend("subtitles", mapOf("lang" to l)) }).padding(12.dp))
                                        }
                                    }
                                },
                                confirmButton = { TextButton({ subsOpen = false }) { Text("Close") } },
                            )
                        }
                    }
                }

                // D-pad, same for every screen
                HudLabel("Remote")
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Spacer(Modifier.size(68.dp)); RoundKey("▲") { key("up") }; Spacer(Modifier.size(68.dp)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RoundKey("◀") { key("left") }
                        RoundKey("OK", big = true) { key("ok") }
                        RoundKey("▶") { key("right") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RoundKey("↩") { key("back") }
                        RoundKey("▼") { key("down") }
                        if (screen is com.eoinknd16.nexus.support.Screen.Tv) RoundKey("⏯") { key("playpause") } else RoundKey("☰") { pcNav("menu") }
                    }
                }
                if (screen is com.eoinknd16.nexus.support.Screen.Pc) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexusButton("Vol −") { pcNav("volumeDown") }
                    NexusButton("Vol +") { pcNav("volumeUp") }
                    NexusButton("Subtitles") { pcNav("toggleSubtitles") }
                    NexusButton("Next episode") { pcNav("skipNext") }
                    NexusButton("Full PC remote", accent = Nx.Magenta) {
                        scope.launch { c.pc.switchTo(screen.cfg.key); nav.navigate(Routes.PC) }
                    }
                }
                NexusButton("Find something to play on ${screen.name}", accent = Nx.Magenta) { nav.navigate(Routes.SEARCH) }

                if (screen is com.eoinknd16.nexus.support.Screen.Tv) {
                    HudLabel("This TV")
                    var confirmUnpair by remember { mutableStateOf(false) }
                    NexusButton("Unpair ${screen.name}", accent = Nx.Danger) { confirmUnpair = true }
                    if (confirmUnpair) AlertDialog(
                        onDismissRequest = { confirmUnpair = false },
                        title = { Text("Unpair ${screen.name}?") },
                        text = { Text("This phone won't be able to control it until you pair again.") },
                        confirmButton = { TextButton({ confirmUnpair = false; scope.launch { PairedTvs.unpair(screen.tv) } }) { Text("Unpair") } },
                        dismissButton = { TextButton({ confirmUnpair = false }) { Text("Cancel") } },
                    )
                }
                PairPanel()
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

@Composable
private fun RoundKey(label: String, big: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(if (big) 80.dp else 68.dp).clip(CircleShape).background(if (big) Nx.Magenta.copy(alpha = 0.25f) else Nx.Text.copy(alpha = 0.08f)).nexusPress(onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Nx.Text, fontSize = if (big) 22.sp else 18.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun PairPanel() {
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    HoloPanel(Modifier.fillMaxWidth()) {
        Text("Pair a TV", style = MaterialTheme.typography.titleMedium, color = Nx.Text)
        Text("On the TV, open Nexus › Settings › Control from your phone › Show a pairing code, then type it here.", color = Nx.Muted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = code, onValueChange = { code = it.filter { c -> c.isDigit() }.take(6) }, label = { Text("6-digit code") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Nx.Text, unfocusedTextColor = Nx.Text, focusedBorderColor = Nx.Cyan),
        )
        msg?.let { Text(it, color = if (it.startsWith("Paired")) Nx.Lime else Nx.Danger, style = MaterialTheme.typography.labelMedium) }
        Spacer(Modifier.height(10.dp))
        NexusButton(if (busy) "Pairing…" else "Pair", filled = true, enabled = code.length == 6 && !busy) {
            busy = true
            scope.launch {
                val name = (android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + android.os.Build.MODEL).take(40)
                msg = runCatching { PairedTvs.pair(code, name) }.fold({ code = ""; "Paired with ${it.name}" }, { it.message ?: it.describe() })
                busy = false
            }
        }
    }
}
