package com.eoinknd16.nexus.ui.remote

import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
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
import androidx.compose.ui.focus.focusRequester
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
    // Show the remote straight away for the screen used last; ask who's actually on while it's open.
    val first = remember {
        PairedTvs.init(context.applicationContext); Screens.init(context.applicationContext); SamsungLocal.init(context.applicationContext)
        Screens.guess(c)
    }
    val tvs by PairedTvs.list.collectAsState()
    val pcs by c.pcSaved.state.collectAsState()
    val pcActive by c.pcStore.state.collectAsState()
    var ranked by remember { mutableStateOf(first.first.map { it to ScreenState(online = false) }) }
    var probed by remember { mutableStateOf(false) }
    var selectedKey by remember { mutableStateOf(first.second) }
    var userPicked by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(first.first.isEmpty()) }
    var note by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val nav = LocalNav.current
    val haptic = LocalHapticFeedback.current
    val prefs = remember { context.getSharedPreferences("remote_ui", android.content.Context.MODE_PRIVATE) }
    var touchpad by remember { mutableStateOf(prefs.getBoolean("touchpad", true)) }

    LaunchedEffect(tvs.size, pcs.pcs.size, pcActive.key) {
        if (ranked.isEmpty()) checking = true
        val r = Screens.ranked(c)
        ranked = r; probed = true
        if (!userPicked || selectedKey == null || r.none { it.first.key == selectedKey }) selectedKey = r.firstOrNull()?.first?.key
        checking = false
    }
    val screen = ranked.firstOrNull { it.first.key == selectedKey }?.first
    var state by remember(screen?.key, probed) { mutableStateOf(if (probed) ranked.firstOrNull { it.first.key == selectedKey }?.second else null) }
    var pausedLocal by remember(screen?.key) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(screen?.key) {
        val s = screen ?: return@LaunchedEffect
        Control.follow(c, s, everyMs = 2500) { st -> state = st; if (pausedLocal != null && st.paused == pausedLocal) pausedLocal = null }
    }

    fun act(label: String, block: suspend () -> Unit) {
        scope.launch { runCatching { block() }.onFailure { note = "$label: " + (it.message ?: it.describe()) } }
    }
    fun key(k: String) { val s = screen ?: return; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); act(s.name) { Control.key(c, s, k) } }

    var menu by remember { mutableStateOf(false) }
    var powerMenu by remember { mutableStateOf(false) }
    var pairing by remember { mutableStateOf(false) }
    var unpair by remember { mutableStateOf(false) }
    var panelOpen by remember { mutableStateOf(false) }
    var linkTick by remember { mutableStateOf(0) }
    var choices by remember { mutableStateOf<List<LocalTv>?>(null) }
    // Type on the TV with the phone's keyboard: opens by itself when a text box is open on the TV.
    var typeOpen by remember(screen?.key) { mutableStateOf(false) }
    var typed by remember(screen?.key) { mutableStateOf<String?>(null) }
    var typeDismissed by remember(screen?.key) { mutableStateOf(false) }
    val local = remember(screen?.key, linkTick, menu) { (screen as? Screen.Tv)?.let { SamsungLocal.linked(it.tv.deviceId) } }

    NexusBackdrop(intensity = 0.25f) {
        Box(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            Column(Modifier.fillMaxSize()) {
                // Header: back, title, power (Samsung on this Wi-Fi) and a menu for the rest.
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.IconButton({ com.eoinknd16.nexus.ui.goBack(nav, context) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Nx.Cyan) }
                    Column(Modifier.weight(1f)) {
                        Text("Remote", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = Nx.Text)
                        StatusText(screen, state, checking)
                    }
                    // Mode: D-pad or touchpad.
                    androidx.compose.material3.IconButton({ touchpad = !touchpad; prefs.edit().putBoolean("touchpad", touchpad).apply() }) {
                        Icon(if (touchpad) Icons.Filled.Gamepad else Icons.Filled.TouchApp, if (touchpad) "Use buttons" else "Use touchpad", tint = Nx.Cyan)
                    }
                    // Power and the other once-in-a-while keys live behind the power button.
                    val samsung = screen is Screen.Tv && screen.tv.platform.contains("Samsung", true)
                    if (samsung || screen is Screen.Pc) Box {
                        androidx.compose.material3.IconButton({ haptic.performHapticFeedback(HapticFeedbackType.LongPress); powerMenu = true }) {
                            Icon(Icons.Filled.PowerSettingsNew, "Power and input", tint = if (local != null || screen is Screen.Pc) Nx.Cyan else Nx.Muted)
                        }
                        androidx.compose.material3.DropdownMenu(powerMenu, { powerMenu = false }, containerColor = Nx.Deep) {
                            @Composable fun pi(label: String, go: () -> Unit) = androidx.compose.material3.DropdownMenuItem(text = { Text(label, color = Nx.Text) }, onClick = { powerMenu = false; go() })
                            if (screen is Screen.Pc) {
                                pi("Wake ${screen.name}") { act("Wake") { c.pc.wake(screen.cfg) }; note = "Wake-up sent" }
                            } else if (screen is Screen.Tv) {
                                val tv = screen.tv
                                if (local == null) pi("Find ${screen.name} on Wi-Fi") {
                                    scope.launch {
                                        note = "Looking for the TV on this Wi-Fi…"
                                        val found = SamsungLocal.discover(context)
                                        when {
                                            found.isEmpty() -> note = "No Samsung TV answered on this Wi-Fi. Is the TV on and the phone on the same network?"
                                            found.size == 1 -> { SamsungLocal.link(tv.deviceId, found[0]); note = "Found ${found[0].name}. Power controls are ready."; linkTick++ }
                                            else -> choices = found
                                        }
                                    }
                                } else {
                                    pi("Turn on & open Nexus") { scope.launch { runCatching { SamsungLocal.powerOnAndOpen(local, tv.deviceId) { note = it } }.fold({ note = it }, { note = it.message ?: it.describe() }) } }
                                    pi("Open Nexus") { act("Nexus") { SamsungLocal.openNexus(local, tv.deviceId) } }
                                    pi("Input / source") { act("Input") { SamsungLocal.key(local, "KEY_SOURCE", tv.deviceId) } }
                                    pi("Mute") { act("Mute") { SamsungLocal.key(local, "KEY_MUTE", tv.deviceId) } }
                                    pi("Turn off") { act("Power") { SamsungLocal.key(local, "KEY_POWER", tv.deviceId) } }
                                }
                            }
                        }
                    }
                    Box {
                        androidx.compose.material3.IconButton({ menu = true }) { Icon(Icons.Filled.Menu, "Menu", tint = Nx.Cyan) }
                        androidx.compose.material3.DropdownMenu(menu, { menu = false }, containerColor = Nx.Deep) {
                            @Composable fun item(label: String, go: () -> Unit) = androidx.compose.material3.DropdownMenuItem(text = { Text(label, color = Nx.Text) }, onClick = { menu = false; go() })
                            item("Search on ${screen?.name ?: "the screen"}") { screen?.let { Screens.choose(it) }; nav.navigate(Routes.SEARCH) }
                            item("Menu key") { key("menu") }
                            if (screen is Screen.Tv) item("Type on ${screen.name}") { typeOpen = true }
                            item("Pair a TV") { pairing = true }
                            if (screen is Screen.Pc) item("Full PC remote") { scope.launch { c.pc.switchTo(screen.cfg.key); nav.navigate(Routes.PC) } }
                            if (screen is Screen.Tv) item("Unpair ${screen.name}") { unpair = true }
                            if (screen is Screen.Tv && local != null) item("Forget this TV's Wi-Fi link") { SamsungLocal.unlink(screen.tv.deviceId); linkTick++ }
                        }
                    }
                }

                // Screens
                if (ranked.isNotEmpty()) Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ranked.forEach { (s, st) ->
                        ScreenChip(s.name, s.key == selectedKey, when { st.playing -> Nx.Cyan; st.online -> Nx.Lime; else -> Nx.Muted }) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            selectedKey = s.key; userPicked = true; note = null; Screens.choose(s)
                        }
                    }
                }
                AnimatedVisibility(note != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Text(note.orEmpty(), color = Nx.Danger, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp).nexusPress({ note = null }))
                }
                LaunchedEffect(note) { if (note != null) { kotlinx.coroutines.delay(6000); note = null } }
                val tvScreen = screen as? Screen.Tv
                LaunchedEffect(state?.typing) { if (state?.typing != true) typeDismissed = false }
                val showType = tvScreen != null && (typeOpen || (state?.typing == true && !typeDismissed))
                AnimatedVisibility(showType, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    if (tvScreen != null) TypePanel(
                        label = state?.typingLabel ?: "Search",
                        start = state?.typingValue.orEmpty(),
                        tvName = tvScreen.name,
                        onText = { t -> typed = t },
                        onSend = { t -> act(tvScreen.name) { PairedTvs.send(tvScreen.tv, "type", mapOf("text" to t, "submit" to "true")) }; typeOpen = false },
                        onClose = { typeOpen = false; typeDismissed = true },
                    )
                }
                // Send what's typed as you go (a moment after you stop), so the TV shows it live.
                LaunchedEffect(typed) {
                    val t = typed ?: return@LaunchedEffect
                    val s = tvScreen ?: return@LaunchedEffect
                    kotlinx.coroutines.delay(450)
                    runCatching { PairedTvs.send(s.tv, "type", mapOf("text" to t)) }
                }

                if (screen == null) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (!checking) {
                            Text("No screens yet. Pair a Samsung or Fire TV, or pair your PC under Settings › PC.", color = Nx.Muted)
                            PairPanel()
                        }
                    }
                    return@Column
                }

                Column(
                    Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // The pad gets all the room there is.
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                        val k = (minOf(maxHeight, maxWidth) / 230.dp).coerceIn(0.7f, 1.5f)
                        Crossfade(touchpad, label = "surface") { tp ->
                            if (tp) Box(Modifier.fillMaxSize()) { Touchpad(onDir = { key(it) }, onOk = { key("ok") }) }
                            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Box(Modifier.graphicsLayer { scaleX = k; scaleY = k }) { DPad(onKey = { key(it) }) }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        val canVol = screen is Screen.Pc || local != null
                        Rocker("VOL", enabled = canVol,
                            up = { if (screen is Screen.Pc) key("volumeUp") else local?.let { l -> act("Volume") { SamsungLocal.key(l, "KEY_VOLUP", (screen as Screen.Tv).tv.deviceId) } } ?: run { note = "Volume needs the TV found on your Wi-Fi: ⏻ › Find on Wi-Fi" } },
                            down = { if (screen is Screen.Pc) key("volumeDown") else local?.let { l -> act("Volume") { SamsungLocal.key(l, "KEY_VOLDOWN", (screen as Screen.Tv).tv.deviceId) } } ?: run { note = "Volume needs the TV found on your Wi-Fi: ⏻ › Find on Wi-Fi" } })
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            RoundKey("Back", size = 68) { key("back") }
                            RoundKey("Home", size = 68) { key(if (screen is Screen.Pc) "quickMenu" else "home") }
                        }
                        Rocker("SEEK",
                            up = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); act(screen.name) { Control.seekBy(c, screen, 30) } },
                            down = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); act(screen.name) { Control.seekBy(c, screen, -30) } },
                            upIcon = Icons.Filled.Forward30, downIcon = Icons.Filled.Replay30)
                    }
                }
                PlaybackPanel(
                    screen = screen, st = state, pausedLocal = pausedLocal, open = false, onOpen = { panelOpen = it }, modifier = Modifier,
                    onToggle = { p -> pausedLocal = !p; haptic.performHapticFeedback(HapticFeedbackType.LongPress); act(screen.name) { Control.togglePause(c, screen) } },
                    onSeekBy = { sec -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); act(screen.name) { Control.seekBy(c, screen, sec) } },
                    onSeekTo = { to -> act(screen.name) { Control.seekTo(screen, to) } },
                    onSubs = { l -> act(screen.name) { if (screen is Screen.Tv) PairedTvs.send(screen.tv, "subtitles", mapOf("lang" to l)) else Control.key(c, screen, "toggleSubtitles") } },
                    onStop = { act(screen.name) { Control.stop(c, screen) }; CastSession.end() },
                    onNext = { act(screen.name) { Control.next(c, screen) } },
                )
            }

            // Playback panel, pinned at the bottom; pull it up (or tap) for the full controls.
            if (screen != null && panelOpen) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).nexusPress({ panelOpen = false })) {}
            if (screen != null && panelOpen) PlaybackPanel(
                screen = screen, st = state, pausedLocal = pausedLocal, open = true, onOpen = { panelOpen = it },
                modifier = Modifier.align(Alignment.BottomCenter),
                onToggle = { p -> pausedLocal = !p; haptic.performHapticFeedback(HapticFeedbackType.LongPress); act(screen.name) { Control.togglePause(c, screen) } },
                onSeekBy = { sec -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); act(screen.name) { Control.seekBy(c, screen, sec) } },
                onSeekTo = { to -> act(screen.name) { Control.seekTo(screen, to) } },
                onSubs = { l -> act(screen.name) { if (screen is Screen.Tv) PairedTvs.send(screen.tv, "subtitles", mapOf("lang" to l)) else Control.key(c, screen, "toggleSubtitles") } },
                onStop = { act(screen.name) { Control.stop(c, screen) }; CastSession.end() },
                onNext = { act(screen.name) { Control.next(c, screen) } },
            )
        }
    }
    choices?.let { list ->
        val tv = (screen as? Screen.Tv)?.tv
        AlertDialog(
            onDismissRequest = { choices = null },
            title = { Text("Which TV is ${screen?.name ?: "this"}?") },
            text = { Column { list.forEach { t -> Text("${t.name}  ·  ${t.model}", color = Nx.Text, modifier = Modifier.fillMaxWidth().nexusPress({ if (tv != null) SamsungLocal.link(tv.deviceId, t); linkTick++; choices = null }).padding(12.dp)) } } },
            confirmButton = { TextButton({ choices = null }) { Text("Cancel") } },
        )
    }
    if (pairing) AlertDialog(onDismissRequest = { pairing = false }, confirmButton = { TextButton({ pairing = false }) { Text("Done") } }, text = { PairPanel() })
    if (unpair && screen is Screen.Tv) AlertDialog(
        onDismissRequest = { unpair = false },
        title = { Text("Unpair ${screen.name}?") },
        text = { Text("This phone won't be able to control it until you pair again.") },
        confirmButton = { TextButton({ unpair = false; scope.launch { PairedTvs.unpair(screen.tv); SamsungLocal.unlink(screen.tv.deviceId) } }) { Text("Unpair") } },
        dismissButton = { TextButton({ unpair = false }) { Text("Cancel") } },
    )
}

@Composable
private fun StatusText(screen: Screen?, st: ScreenState?, checking: Boolean) {
    val (text, color) = when {
        screen == null -> (if (checking) "Finding screens…" else "No screens paired") to Nx.Muted
        st == null -> "Connecting to ${screen.name}…" to Nx.Muted
        !st.online && screen is Screen.Pc -> "${screen.name} is off or not on this Wi-Fi" to Nx.Muted
        !st.online -> "${screen.name} is off or Nexus is closed · ⏻" to Nx.Amber
        else -> "Connected to ${screen.name}" to Nx.Lime
    }
    Text(text, color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun RoundKey(label: String, size: Int = 54, accent: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(if (accent) Nx.Cyan else Color(0xFF1A1A1A)).nexusPress(onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (accent) Color.White else Nx.Text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

@Composable
private fun Rocker(label: String, enabled: Boolean = true, up: () -> Unit, down: () -> Unit, upIcon: ImageVector = Icons.Filled.Add, downIcon: ImageVector = Icons.Filled.Remove) {
    Column(
        Modifier.width(60.dp).height(136.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF1A1A1A)).graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(58.dp).nexusPress({ up() }), contentAlignment = Alignment.Center) { Icon(upIcon, "$label up", tint = Nx.Text) }
        Text(label, color = Nx.Muted, style = MaterialTheme.typography.labelSmall, letterSpacing = androidx.compose.ui.unit.TextUnit(1f, androidx.compose.ui.unit.TextUnitType.Sp))
        Box(Modifier.size(58.dp).nexusPress({ down() }), contentAlignment = Alignment.Center) { Icon(downIcon, "$label down", tint = Nx.Text) }
    }
}

/** The bottom panel: what's playing with pause and quick skips; open it for the full card. */
@Composable
private fun PlaybackPanel(
    screen: Screen, st: ScreenState?, pausedLocal: Boolean?, open: Boolean, onOpen: (Boolean) -> Unit, modifier: Modifier,
    onToggle: (Boolean) -> Unit, onSeekBy: (Int) -> Unit, onSeekTo: (Double) -> Unit, onSubs: (String) -> Unit, onStop: () -> Unit, onNext: () -> Unit,
) {
    val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    var drag by remember { mutableFloatStateOf(0f) }
    Column(
        modifier.fillMaxWidth().clip(shape).background(Color(0xFF111111)).border(1.dp, Color(0xFF262626), shape)
            .pointerInput(Unit) { detectDragGestures(onDragEnd = { if (drag < -40) onOpen(true) else if (drag > 40) onOpen(false); drag = 0f }) { _, d -> drag += d.y } }
            .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF444444)).nexusPress({ onOpen(!open) }))
        if (open) {
            NowPlayingCard(screen, st, pausedLocal, onToggle, onSeekBy, onSeekTo, onSubs, onStop, onNext)
            return@Column
        }
        val playing = st?.playing == true
        val paused = pausedLocal ?: st?.paused ?: false
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.nexusPress({ onOpen(true) })) {
            Box(Modifier.size(if (playing) 44.dp else 30.dp, if (playing) 66.dp else 44.dp).clip(RoundedCornerShape(6.dp)).background(Nx.Deep)) {
                st?.poster?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (playing) st?.title ?: "" else "Nothing playing", color = Nx.Text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (playing && st != null && st.dur > 0) "${screen.name} · ${clockOf(st.pos)} of ${clockOf(st.dur)}" else screen.name,
                    color = Nx.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                )
            }
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(if (playing) Nx.Cyan else Color(0xFF2A2A2A)).nexusPress({ if (playing) onToggle(paused) }),
                contentAlignment = Alignment.Center,
            ) { Icon(if (paused || !playing) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (paused) "Play" else "Pause", tint = Color.White, modifier = Modifier.size(26.dp)) }
        }
        // Nothing playing: just the one slim row, so the pad keeps the room.
        if (playing) {
        val frac by animateFloatAsState(if (st != null && st.dur > 0) (st.pos / st.dur).toFloat().coerceIn(0f, 1f) else 0f, tween(500), label = "p")
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF333333))) {
            Box(Modifier.fillMaxWidth(frac).height(4.dp).background(Nx.Cyan))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PanelChip("↺ 10") { onSeekBy(-10) }
            PanelChip("Subtitles") { if (screen is Screen.Tv) onOpen(true) else onSubs("toggle") }
            PanelChip("Stop") { onStop() }
            PanelChip("10 ↻") { onSeekBy(10) }
        }
        }
    }
}

@Composable
private fun PanelChip(label: String, onClick: () -> Unit) {
    Text(label, color = Nx.Text, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF1E1E1E)).nexusPress(onClick).padding(horizontal = 16.dp, vertical = 10.dp))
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
        !st.online -> "${screen.name} is off or Nexus is closed · ⏻" to Nx.Amber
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
        Modifier.fillMaxSize().clip(shape)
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
            Modifier.size(220.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF202020), Color(0xFF151515)))).border(1.dp, Nx.Cyan.copy(alpha = 0.18f), CircleShape),
        ) {
            DirKey(Icons.Filled.KeyboardArrowUp, Modifier.align(Alignment.TopCenter)) { onKey("up") }
            DirKey(Icons.Filled.KeyboardArrowDown, Modifier.align(Alignment.BottomCenter)) { onKey("down") }
            DirKey(Icons.Filled.KeyboardArrowLeft, Modifier.align(Alignment.CenterStart)) { onKey("left") }
            DirKey(Icons.Filled.KeyboardArrowRight, Modifier.align(Alignment.CenterEnd)) { onKey("right") }
            Box(
                Modifier.align(Alignment.Center).size(88.dp).clip(CircleShape).background(Color(0xFF0E0E0E)).border(2.dp, Nx.Cyan, CircleShape).nexusPress({ onKey("ok") }),
                contentAlignment = Alignment.Center,
            ) { Text("OK", color = Nx.Text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun DirKey(icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(64.dp).clip(CircleShape).nexusPress(onClick), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Nx.Text, modifier = Modifier.size(40.dp)) }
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

/** The phone's keyboard for a text box on the TV: what you type shows on the TV as you go; Search sends it. */
@Composable
private fun TypePanel(label: String, start: String, tvName: String, onText: (String) -> Unit, onSend: (String) -> Unit, onClose: () -> Unit) {
    var text by remember { mutableStateOf(start) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .background(Nx.Text.copy(alpha = 0.06f), RoundedCornerShape(16.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Typing on $tvName", color = Nx.Cyan, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClose) { Text("Close", color = Nx.Muted) }
        }
        OutlinedTextField(
            value = text, onValueChange = { text = it; onText(it) }, singleLine = true,
            placeholder = { Text(label, color = Nx.Muted) },
            keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSend(text) }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Nx.Text, unfocusedTextColor = Nx.Text, focusedBorderColor = Nx.Cyan),
        )
        NexusButton("Send to TV", filled = true) { onSend(text) }
    }
}
