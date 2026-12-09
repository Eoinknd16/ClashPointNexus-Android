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

/** Remote control for Nexus on a Samsung TV / Fire TV, through the support server. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvRemoteScreen() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { PairedTvs.init(context.applicationContext) }
    val tvs by PairedTvs.list.collectAsState()
    val prefs = remember { context.getSharedPreferences("paired_tvs", android.content.Context.MODE_PRIVATE) }
    var selectedId by remember { mutableStateOf(prefs.getString("sel", null)) }
    val tv = tvs.firstOrNull { it.deviceId == selectedId } ?: tvs.firstOrNull()
    var note by remember { mutableStateOf<String?>(null) }
    var state by remember { mutableStateOf<JsonObject?>(null) }
    val scope = rememberCoroutineScope()
    val nav = LocalNav.current

    fun send(type: String, payload: Map<String, String> = emptyMap()) {
        val t = tv ?: return
        scope.launch { runCatching { PairedTvs.send(t, type, payload) }.onFailure { note = it.message ?: it.describe() } }
    }

    // While this screen is open, ask the TV what it's doing every few seconds (it only reports when asked).
    LaunchedEffect(tv?.deviceId) {
        state = null
        val t = tv ?: return@LaunchedEffect
        var n = 0
        while (true) {
            if (n++ % 2 == 0) runCatching { PairedTvs.send(t, "status") }
            delay(1200)
            runCatching { PairedTvs.state(t) }.onSuccess { state = it; note = null }.onFailure { note = "Can't reach the support server: ${it.describe()}" }
            delay(1800)
        }
    }

    NexusBackdrop(intensity = 0.4f) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            ScreenHeader("TV remote", tv?.name ?: "Pair a TV")
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                note?.let { Text(it, color = Nx.Danger, style = MaterialTheme.typography.labelMedium) }

                if (tvs.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tvs.forEach { t ->
                        NexusButton(t.name, filled = t.deviceId == tv?.deviceId, accent = Nx.Magenta) { selectedId = t.deviceId; prefs.edit().putString("sel", t.deviceId).apply() }
                    }
                }

                if (tv == null) {
                    PairPanel()
                    return@Column
                }

                val st = state
                val online = (st?.get("online") as? JsonPrimitive)?.booleanOrNull == true
                val playing = st?.get("playing") as? JsonObject
                fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
                fun JsonObject.d(k: String) = (this[k] as? JsonPrimitive)?.doubleOrNull ?: 0.0

                Text(
                    when { st == null -> "Connecting…"; !online -> "Nexus isn't open on ${tv.name}. Open it on the TV first."; else -> "Connected to ${tv.name}" },
                    color = if (online) Nx.Lime else Nx.Muted, style = MaterialTheme.typography.labelMedium,
                )

                // Now playing
                HoloPanel(Modifier.fillMaxWidth(), accent = Nx.Magenta) {
                    if (playing == null) {
                        Text("Nothing playing", style = MaterialTheme.typography.titleMedium, color = Nx.Text)
                        Text("Find something in Nexus on your phone and press the TV button on it, or pick it below with the remote.", color = Nx.Muted, style = MaterialTheme.typography.bodySmall)
                    } else {
                        val pos = playing.d("pos"); val dur = playing.d("dur")
                        val paused = (playing["paused"] as? JsonPrimitive)?.booleanOrNull == true
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            playing.s("poster")?.takeIf { it.isNotBlank() }?.let {
                                AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp, 84.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)))
                                Spacer(Modifier.width(12.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(playing.s("title") ?: "", style = MaterialTheme.typography.titleMedium, color = Nx.Text, maxLines = 2)
                                Text((if (paused) "Paused · " else "Playing · ") + clockOf(pos) + " / " + clockOf(dur), color = Nx.Muted, style = MaterialTheme.typography.labelMedium)
                                playing.s("error")?.let { Text(it, color = Nx.Danger, style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        var dragging by remember { mutableStateOf(false) }
                        var dragPos by remember { mutableFloatStateOf(0f) }
                        Slider(
                            value = if (dragging) dragPos else if (dur > 0) (pos / dur).toFloat() else 0f,
                            onValueChange = { dragging = true; dragPos = it },
                            onValueChangeFinished = { dragging = false; if (dur > 0) send("seek", mapOf("to" to (dragPos * dur).toString())) },
                            colors = SliderDefaults.colors(thumbColor = Nx.Magenta, activeTrackColor = Nx.Magenta),
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            RoundKey("-30") { send("seek", mapOf("by" to "-30")) }
                            RoundKey("-10") { send("seek", mapOf("by" to "-10")) }
                            RoundKey(if (paused) "▶" else "⏸", big = true) { send("togglePause") }
                            RoundKey("+10") { send("seek", mapOf("by" to "10")) }
                            RoundKey("+30") { send("seek", mapOf("by" to "30")) }
                        }
                        Spacer(Modifier.height(8.dp))
                        val subs = (playing["subs"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
                        var subsOpen by remember { mutableStateOf(false) }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexusButton("Subtitles", enabled = subs.isNotEmpty()) { subsOpen = true }
                            NexusButton("Stop", accent = Nx.Danger) { send("stop") }
                        }
                        if (subsOpen) AlertDialog(
                            onDismissRequest = { subsOpen = false },
                            title = { Text("Subtitles") },
                            text = {
                                Column(Modifier.verticalScroll(rememberScrollState())) {
                                    (listOf("off") + subs).forEach { l ->
                                        Text(if (l == "off") "Off" else l, color = Nx.Text, modifier = Modifier.fillMaxWidth().nexusPress({ subsOpen = false; send("subtitles", mapOf("lang" to l)) }).padding(12.dp))
                                    }
                                }
                            },
                            confirmButton = { TextButton({ subsOpen = false }) { Text("Close") } },
                        )
                    }
                }

                // D-pad for moving around Nexus on the TV
                HudLabel("Remote")
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Spacer(Modifier.size(68.dp)); RoundKey("▲") { send("key", mapOf("key" to "up")) }; Spacer(Modifier.size(68.dp)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RoundKey("◀") { send("key", mapOf("key" to "left")) }
                        RoundKey("OK", big = true) { send("key", mapOf("key" to "ok")) }
                        RoundKey("▶") { send("key", mapOf("key" to "right")) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RoundKey("↩") { send("key", mapOf("key" to "back")) }
                        RoundKey("▼") { send("key", mapOf("key" to "down")) }
                        RoundKey("⏯") { send("key", mapOf("key" to "playpause")) }
                    }
                }
                NexusButton("Find something to send to the TV", accent = Nx.Magenta) { nav.navigate(Routes.SEARCH) }

                HudLabel("TVs")
                var confirmUnpair by remember { mutableStateOf(false) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexusButton("Unpair ${tv.name}", accent = Nx.Danger) { confirmUnpair = true }
                }
                if (confirmUnpair) AlertDialog(
                    onDismissRequest = { confirmUnpair = false },
                    title = { Text("Unpair ${tv.name}?") },
                    text = { Text("This phone won't be able to control it until you pair again.") },
                    confirmButton = { TextButton({ confirmUnpair = false; scope.launch { PairedTvs.unpair(tv) } }) { Text("Unpair") } },
                    dismissButton = { TextButton({ confirmUnpair = false }) { Text("Cancel") } },
                )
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
