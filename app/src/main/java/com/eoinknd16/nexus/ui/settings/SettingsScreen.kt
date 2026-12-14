package com.eoinknd16.nexus.ui.settings

import com.eoinknd16.nexus.ui.kitPanel
import com.eoinknd16.nexus.ui.kitShape

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eoinknd16.nexus.BuildConfig
import com.eoinknd16.nexus.core.describe
import com.eoinknd16.nexus.link.DiscoveredPc
import com.eoinknd16.nexus.link.PcDiscovery
import com.eoinknd16.nexus.link.PcLinkConfig
import com.eoinknd16.nexus.media.StremioImportResult
import com.eoinknd16.nexus.ui.LocalNav
import com.eoinknd16.nexus.ui.Routes
import com.eoinknd16.nexus.ui.ScreenHeader
import com.eoinknd16.nexus.ui.appContainer
import com.eoinknd16.nexus.ui.fx.HoloPanel
import com.eoinknd16.nexus.ui.fx.HudLabel
import com.eoinknd16.nexus.ui.fx.NexusBackdrop
import com.eoinknd16.nexus.ui.fx.NexusButton
import com.eoinknd16.nexus.ui.fx.holoPanel
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.fx.nexusShape
import com.eoinknd16.nexus.ui.theme.Nx
import com.eoinknd16.nexus.ui.theme.hud
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen() {
    val c = appContainer()
    val nav = LocalNav.current
    val context = LocalContext.current
    val addons by c.media.addons.collectAsStateWithLifecycle()

    var page by rememberSaveable { mutableStateOf<String?>(null) }
    androidx.activity.compose.BackHandler(enabled = page != null) { page = null }
    val tv = BuildConfig.FLAVOR == "tv"
    val stremioUser by c.media.account.collectAsStateWithLifecycle()
    val liveLists by com.eoinknd16.nexus.media.Iptv.playlists.collectAsStateWithLifecycle()
    val pairedTvs by com.eoinknd16.nexus.support.PairedTvs.list.collectAsStateWithLifecycle()
    val autoPlay = com.eoinknd16.nexus.look.LookState.look.tv.autoPlayTopSource

    NexusBackdrop(intensity = 0.4f) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            if (page != null) {
                // One group's settings on their own page (the Settings list stays short).
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 6.dp, end = 16.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.IconButton({ page = null }) {
                        androidx.compose.material3.Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Nx.Text)
                    }
                    Text(page!!, style = MaterialTheme.typography.titleLarge, color = Nx.Text, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    when (page) {
                        "Addon account" -> { StremioSection(); AddonsPanel(addons.size, addons.count { "stream" in it.resources }, addons.count { "catalog" in it.resources }) { nav.navigate(Routes.ADDONS) } }
                        "Living room PC" -> PcSection()
                        "Assistant" -> AiSection()
                        "Updates" -> com.eoinknd16.nexus.ui.update.UpdateSection()
                        "Control from your phone" -> PairPanel()
                        "Home screen launcher" -> LauncherPanel()
                    }
                    Spacer(Modifier.height(24.dp))
                }
                return@Column
            }
            ScreenHeader("Settings", "Nexus ${BuildConfig.VERSION_NAME}")
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Box { com.eoinknd16.nexus.ui.update.UpdateBanner() }
                SetGroup("You") {
                    SetRow("Addon account", if (stremioUser != null) "Signed in" else "Not signed in", Icons.Filled.Person) { page = "Addon account" }
                    SetRow("Look & themes", com.eoinknd16.nexus.look.LookState.base.mediaSkin?.name ?: com.eoinknd16.nexus.look.LookState.base.presetName, Icons.Filled.Palette) { nav.navigate(Routes.THEMES) }
                    SetRow("Customise everything", "Colours, fonts, layout, player", Icons.Filled.Tune) { nav.navigate(Routes.CUSTOMIZE) }
                    if (!tv) SetRow("Assistant", null, Icons.Filled.AutoAwesome, last = true) { page = "Assistant" }
                }
                SetGroup("Watching") {
                    SetToggle("Play automatically", "Starts your usual source instead of showing the list", Icons.Filled.PlayArrow, autoPlay) { v ->
                        c.editLook { it.copy(tv = it.tv.copy(autoPlayTopSource = v)) }
                    }
                    SetRow("Live TV playlists", if (liveLists.isEmpty()) "None yet" else "${liveLists.size} playlist${if (liveLists.size == 1) "" else "s"}", Icons.Filled.LiveTv) { nav.navigate(Routes.IPTV) }
                    SetRow("Addons", "${addons.size} installed", Icons.Filled.Extension, last = true) { nav.navigate(Routes.ADDONS) }
                }
                SetGroup("Devices") {
                    if (tv) {
                        SetRow("Control from your phone", "Show a pairing code", Icons.Filled.SettingsRemote) { page = "Control from your phone" }
                    } else {
                        SetRow("TVs and PCs", if (pairedTvs.isEmpty()) "Pair one" else "${pairedTvs.size} TV${if (pairedTvs.size == 1) "" else "s"} paired", Icons.Filled.Devices) { nav.navigate(Routes.DEVICES) }
                        SetRow("Remote", null, Icons.Filled.SettingsRemote) { nav.navigate(Routes.TV_REMOTE) }
                        SetRow("Family TVs", "See and fix their Nexus", Icons.Filled.Tv) { nav.navigate(Routes.FAMILY_TVS) }
                    }
                    SetRow("Living room PC", null, Icons.Filled.Computer) { page = "Living room PC" }
                    if (!tv) SetRow("Home screen launcher", null, Icons.Filled.Home, last = true) { page = "Home screen launcher" }
                }
                SetGroup("Nexus") {
                    SetRow("Updates", BuildConfig.VERSION_NAME, Icons.Filled.Download, last = true) { page = "Updates" }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun AddonsPanel(total: Int, streams: Int, catalogs: Int, open: () -> Unit) {
    HoloPanel(Modifier.fillMaxWidth()) {
        Text("$total addons installed", style = MaterialTheme.typography.titleMedium, color = Nx.Text)
        Text("$streams can stream · $catalogs add catalogs", style = MaterialTheme.typography.labelSmall, color = Nx.Muted)
        Spacer(Modifier.height(12.dp))
        NexusButton("Manage addons", icon = Icons.Filled.Extension) { open() }
    }
}

@Composable
private fun PairPanel() {
    val context = LocalContext.current
    HoloPanel(Modifier.fillMaxWidth(), accent = Nx.Lime) {
        var code by remember { mutableStateOf<String?>(null) }
        val pairScope = rememberCoroutineScope()
        Text("In Nexus on your phone open TV remote, choose Pair a TV and type this code.", style = MaterialTheme.typography.bodyMedium, color = Nx.Muted)
        code?.let { Text(it, style = MaterialTheme.typography.displayMedium, color = Nx.Lime, modifier = Modifier.padding(vertical = 8.dp)) }
        Spacer(Modifier.height(12.dp))
        NexusButton("Show a pairing code", accent = Nx.Lime, filled = true) {
            code = "…"
            pairScope.launch {
                code = runCatching { com.eoinknd16.nexus.support.Support.pairCode(context.applicationContext).let { it.take(3) + " " + it.drop(3) } }
                    .getOrElse { "Couldn't get a code: ${it.describe()}" }
            }
        }
    }
}

@Composable
private fun LauncherPanel() {
    val context = LocalContext.current
    HoloPanel(Modifier.fillMaxWidth()) {
        Text("Make Nexus your home screen: Android asks which home app to use, pick Nexus. Switch back the same way any time.", style = MaterialTheme.typography.bodyMedium, color = Nx.Muted)
        Spacer(Modifier.height(12.dp))
        NexusButton("Set as home app", icon = Icons.Filled.Home) {
            runCatching { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}

/** A titled group of rows in one rounded card, as in the Nexus design. */
@Composable
private fun SetGroup(title: String, rows: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = Nx.Muted, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
        Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).background(Nx.Text.copy(alpha = 0.06f)), content = rows)
    }
}

@Composable
private fun SetRow(title: String, value: String?, icon: androidx.compose.ui.graphics.vector.ImageVector, last: Boolean = false, onClick: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().nexusPress(onClick).padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(icon, null, tint = Nx.Cyan, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Nx.Text, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.weight(1f))
            value?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Nx.Muted, maxLines = 1, modifier = Modifier.padding(start = 8.dp)) }
            androidx.compose.material3.Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Nx.Muted, modifier = Modifier.size(20.dp))
        }
        if (!last) Box(Modifier.fillMaxWidth().padding(start = 50.dp).height(1.dp).background(Nx.Text.copy(alpha = 0.06f)))
    }
}

@Composable
private fun SetToggle(title: String, hint: String, icon: androidx.compose.ui.graphics.vector.ImageVector, on: Boolean, set: (Boolean) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().nexusPress({ set(!on) }).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(icon, null, tint = Nx.Cyan, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = Nx.Text, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Text(hint, style = MaterialTheme.typography.labelSmall, color = Nx.Muted)
            }
            androidx.compose.material3.Switch(on, set)
        }
        Box(Modifier.fillMaxWidth().padding(start = 50.dp).height(1.dp).background(Nx.Text.copy(alpha = 0.06f)))
    }
}

// ---- Living room PC -----------------------------------------------------------------

@Composable
internal fun PcSection() {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val pc by c.pcStore.state.collectAsStateWithLifecycle()
    val saved by c.pcSaved.state.collectAsStateWithLifecycle()
    val pcs = com.eoinknd16.nexus.link.allPcs(pc, saved)
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    val online = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(pcs.map { it.key to it.host }) {
        pcs.forEach { p -> launch { online[p.key] = c.pc.isOnline(p) } }
    }

    Column {
        HudLabel(if (pcs.size > 1) "Your PCs" else "Living room PC")
        Spacer(Modifier.height(10.dp))
        HoloPanel(Modifier.fillMaxWidth()) {
            pcs.forEach { p ->
                val active = p.key == pc.key
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        .nexusPress({ if (!active) scope.launch { c.pc.switchTo(p.key); status = "Now controlling ${p.displayName}" } })
                        .kitPanel(if (active) Nx.Lime else Nx.CyanDim, if (active) 0.15f else 0f).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        Icon(Icons.Filled.Computer, null, tint = if (active) Nx.Lime else Nx.Cyan)
                        Box(
                            Modifier.align(Alignment.BottomEnd).size(8.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                .background(when (online[p.key]) { true -> Nx.Lime; false -> Nx.Danger; null -> Nx.Muted }),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        if (renaming == p.key) {
                            var text by remember(p.key) { mutableStateOf(p.displayName) }
                            Field("Name", text, { text = it }, KeyboardType.Text)
                            Spacer(Modifier.height(6.dp))
                            NexusButton("Save name", filled = true) { scope.launch { c.pc.rename(p.key, text.trim()); renaming = null } }
                        } else {
                            Text(p.displayName, style = MaterialTheme.typography.titleMedium, color = Nx.Text)
                            Text(
                                hud("${p.host}:${p.port}" + when (online[p.key]) { true -> " · online"; false -> " · offline"; null -> "" } + if (active) " · active" else ""),
                                style = MaterialTheme.typography.labelSmall, color = if (active) Nx.Lime else Nx.Muted,
                            )
                        }
                    }
                    if (renaming != p.key) {
                        Box(Modifier.size(36.dp).nexusPress({ renaming = p.key }), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Edit, "Rename", tint = Nx.Muted)
                        }
                        Box(Modifier.size(36.dp).nexusPress({ scope.launch { c.pc.forget(p.key); status = "Forgot ${p.displayName}" } }), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.LinkOff, "Forget this PC", tint = Nx.Danger)
                        }
                    }
                }
            }
            if (pc.isPaired) {
                Text(
                    if (pc.macs.isEmpty()) "No MAC address for wake-on-LAN yet" else "Wake targets: ${pc.macs.joinToString()}",
                    style = MaterialTheme.typography.labelSmall, color = Nx.Muted,
                )
                Text(
                    "Tap a PC to control it. The remote, Send to TV and Wake all use the active one. Wake-on-LAN not working? On that PC: Settings › Phone Link › Set Up Wake-on-LAN.",
                    style = MaterialTheme.typography.labelSmall, color = Nx.Muted,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexusButton("Import addons", icon = Icons.Filled.Download, enabled = !busy) {
                        busy = true
                        scope.launch {
                            status = runCatching { c.media.importAddonsFromPc() }
                                .fold({ "Imported $it addons from ${pc.displayName}" }, { "Import failed (${it.describe()})" })
                            busy = false
                        }
                    }
                    NexusButton(if (adding) "Cancel" else "Add another PC", icon = Icons.Filled.Link, accent = Nx.Cyan) { adding = !adding }
                }
            }
            if (!pc.isPaired || adding) {
                if (pc.isPaired) Spacer(Modifier.height(12.dp))
                AutoPair(onStatus = { status = it; if (it?.startsWith("Linked") == true) adding = false })
            }
            status?.let {
                Spacer(Modifier.height(10.dp))
                Text(hud(it), style = MaterialTheme.typography.labelSmall, color = Nx.Amber)
            }
        }
    }
}

/** Finds PCs on the Wi-Fi by itself; tap one and approve on the TV. Manual entry as a fallback. */
@Composable
private fun AutoPair(onStatus: (String?) -> Unit) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    var scanning by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<DiscoveredPc>>(emptyList()) }
    var pairing by remember { mutableStateOf<DiscoveredPc?>(null) }
    var code by remember { mutableStateOf<String?>(null) }
    var manual by rememberSaveable { mutableStateOf(false) }

    fun scan() {
        scanning = true
        scope.launch {
            found = PcDiscovery.discover()
            scanning = false
        }
    }
    LaunchedEffect(Unit) { scan() }

    val p = pairing
    if (p != null) {
        Text("Linking with ${p.name}", style = MaterialTheme.typography.titleMedium, color = Nx.Text)
        Spacer(Modifier.height(8.dp))
        if (code == null) {
            Text("Asking the PC…", style = MaterialTheme.typography.bodyMedium, color = Nx.Muted)
        } else {
            Text("Approve it on the TV. The code there should be:", style = MaterialTheme.typography.bodyMedium, color = Nx.Muted)
            Spacer(Modifier.height(8.dp))
            Text(code ?: "", fontSize = 44.sp, color = Nx.Cyan, letterSpacing = 12.sp, fontFamily = Nx.Mono)
        }
        Spacer(Modifier.height(8.dp))
        CircularProgressIndicator(color = Nx.Cyan, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        return
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (scanning) "Looking for Nexus on your Wi-Fi…" else if (found.isEmpty()) "No PC found on this Wi-Fi" else "Found on your Wi-Fi:",
            style = MaterialTheme.typography.bodyMedium, color = Nx.Muted, modifier = Modifier.weight(1f),
        )
        if (scanning) CircularProgressIndicator(color = Nx.Cyan, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        else Box(Modifier.size(36.dp).nexusPress({ scan() }), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Refresh, "Scan again", tint = Nx.Cyan) }
    }
    val activePc by c.pcStore.state.collectAsStateWithLifecycle()
    val savedPcs by c.pcSaved.state.collectAsStateWithLifecycle()
    val known = com.eoinknd16.nexus.link.allPcs(activePc, savedPcs)
    found.forEach { pc ->
        val already = known.firstOrNull { it.pcId.isNotBlank() && it.pcId == pc.pcId }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().nexusPress({
                if (already != null) {
                    // Already paired: just switch to it (and pick up its current address).
                    scope.launch {
                        c.pc.switchTo(already.key)
                        c.pcStore.update { it.copy(host = pc.host, port = pc.port) }
                        onStatus("Linked to ${already.displayName}")
                    }
                    return@nexusPress
                }
                pairing = pc
                code = null
                onStatus(null)
                scope.launch {
                    runCatching { c.pc.pairAutomatically(pc, Build.MODEL ?: "Android phone") { code = it } }
                        .onSuccess { onStatus("Linked to ${it.name}") }
                        .onFailure { onStatus("Not linked: ${it.message ?: it.describe()}") }
                    pairing = null
                }
            }).kitPanel(Nx.Lime, 0.2f).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Computer, null, tint = Nx.Lime)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(pc.name, style = MaterialTheme.typography.titleMedium, color = Nx.Text)
                Text(hud("${pc.host} · Nexus ${pc.version}"), style = MaterialTheme.typography.labelSmall, color = Nx.Muted)
            }
            Text(hud(if (already != null) "Paired · use" else "Link"), style = MaterialTheme.typography.labelMedium, color = Nx.Lime)
        }
    }
    if (!scanning && found.isEmpty()) {
        Text(
            "Make sure Nexus 0.3.2+ is running on the PC and both are on the same network. Over Tailscale, use manual linking.",
            style = MaterialTheme.typography.labelSmall, color = Nx.Muted,
        )
    }
    Spacer(Modifier.height(12.dp))
    Text(
        hud(if (manual) "Hide manual linking" else "Link manually (Tailscale / other network)"),
        style = MaterialTheme.typography.labelSmall, color = Nx.Cyan,
        modifier = Modifier.nexusPress({ manual = !manual }).padding(vertical = 6.dp),
    )
    if (manual) ManualPair(onStatus)
}

@Composable
private fun ManualPair(onStatus: (String?) -> Unit) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf(PcLinkConfig.DEFAULT_PORT.toString()) }
    var code by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Text(
        "On the PC: Nexus › Settings › Phone Link › Show Pairing Code. Enter its address (or Tailscale IP) and the 6-digit code.",
        style = MaterialTheme.typography.bodyMedium, color = Nx.Muted,
    )
    Spacer(Modifier.height(8.dp))
    Field("PC address", host, { host = it.trim() }, KeyboardType.Uri)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { Field("Port", port, { port = it.filter(Char::isDigit) }, KeyboardType.Number) }
        Box(Modifier.weight(1f)) { Field("Code", code, { code = it.filter(Char::isDigit).take(6) }, KeyboardType.Number) }
    }
    Spacer(Modifier.height(12.dp))
    NexusButton("Pair", icon = Icons.Filled.Link, filled = true, enabled = !busy && host.isNotBlank() && code.length == 6) {
        busy = true
        onStatus("Pairing…")
        scope.launch {
            onStatus(
                runCatching { c.pc.pair(host, port.toIntOrNull() ?: PcLinkConfig.DEFAULT_PORT, code, Build.MODEL ?: "Android") }
                    .fold({ "Linked to ${it.name}" }, { "Pairing failed (${it.describe()})" }),
            )
            busy = false
            code = ""
        }
    }
}

// ---- Stremio --------------------------------------------------------------------

@Composable
internal fun StremioSection() {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val account by c.media.account.collectAsStateWithLifecycle()
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var authKey by remember { mutableStateOf("") }
    var useKey by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    fun summary(r: StremioImportResult) = buildString {
        append("Imported ${r.addons} addons, ${r.libraryItems} library titles, ${r.inProgress} in progress.")
        if (r.skippedAddons.isNotEmpty()) append(" Skipped (desktop-only): ${r.skippedAddons.joinToString()}.")
    }

    fun run(block: suspend () -> StremioImportResult) {
        busy = true
        result = "Importing your addon account…"
        scope.launch {
            result = runCatching { block() }.fold({ summary(it) }, { "Addon account: ${it.message ?: it.describe()}" })
            busy = false
            password = ""
        }
    }

    Column {
        HudLabel("Addon account")
        Spacer(Modifier.height(10.dp))
        HoloPanel(Modifier.fillMaxWidth(), accent = Nx.Magenta) {
            if (account.isLinked) {
                Text(account.email.ifBlank { "Addon account" }, style = MaterialTheme.typography.titleMedium, color = Nx.Text)
                Text(
                    if (account.lastSyncAt > 0) "Last synced ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(account.lastSyncAt))}" else "Not synced yet",
                    style = MaterialTheme.typography.labelSmall, color = Nx.Muted,
                )
                Text(
                    "Your addons (in your order), library and continue watching come from your addon account. The TV board mirrors its order.",
                    style = MaterialTheme.typography.bodyMedium, color = Nx.Muted,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexusButton("Sync now", icon = Icons.Filled.Sync, accent = Nx.Magenta, filled = true, enabled = !busy) { run { c.media.stremioSync() } }
                    NexusButton("Sign out", icon = Icons.Filled.LinkOff, accent = Nx.Danger) {
                        scope.launch { c.media.stremioUnlink() }
                        result = "Signed out. Imported addons stay until you remove them."
                    }
                }
            } else {
                Text(
                    "Sign in to bring your whole addon account across: every addon in your order (so catalogs, streams and " +
                        "subtitles match your other apps), your library and your continue watching. Only a login key is " +
                        "saved, never your password.",
                    style = MaterialTheme.typography.bodyMedium, color = Nx.Muted,
                )
                Spacer(Modifier.height(10.dp))
                if (!useKey) {
                    Field("Email", email, { email = it.trim() }, KeyboardType.Email)
                    Spacer(Modifier.height(8.dp))
                    PasswordField("Password", password) { password = it }
                    Spacer(Modifier.height(12.dp))
                    NexusButton("Sign in & import", icon = Icons.Filled.Login, accent = Nx.Magenta, filled = true, enabled = !busy && email.isNotBlank() && password.isNotBlank()) {
                        run { c.media.stremioLogin(email, password) }
                    }
                } else {
                    Text(
                        "On your addon account's website (signed in), open the browser console and run: JSON.parse(localStorage.profile).auth.key",
                        style = MaterialTheme.typography.labelSmall, color = Nx.Muted,
                    )
                    Spacer(Modifier.height(8.dp))
                    Field("Auth key", authKey, { authKey = it.trim() })
                    Spacer(Modifier.height(12.dp))
                    NexusButton("Link & import", icon = Icons.Filled.Login, accent = Nx.Magenta, filled = true, enabled = !busy && authKey.isNotBlank()) {
                        run { c.media.stremioLinkWithKey(authKey) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    hud(if (useKey) "Use email & password instead" else "Use an auth key instead (signed in with Google/Facebook?)"),
                    style = MaterialTheme.typography.labelSmall, color = Nx.Magenta,
                    modifier = Modifier.nexusPress({ useKey = !useKey }).padding(vertical = 6.dp),
                )
            }
            if (busy) {
                Spacer(Modifier.height(8.dp))
                CircularProgressIndicator(color = Nx.Magenta, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            }
            result?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Nx.Amber)
            }
        }
    }
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, keyboard: KeyboardType = KeyboardType.Text) {
    val shape = kitShape(0.57f)
    Column(
        Modifier.fillMaxWidth().background(Nx.Deep, shape).border(1.dp, Nx.CyanDim, shape).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(hud(label), style = MaterialTheme.typography.labelSmall, color = Nx.Muted)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = Nx.Text, fontSize = 16.sp),
            cursorBrush = SolidColor(Nx.Cyan),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        )
    }
}

@Composable
private fun PasswordField(label: String, value: String, onChange: (String) -> Unit) {
    val shape = kitShape(0.57f)
    Column(
        Modifier.fillMaxWidth().background(Nx.Deep, shape).border(1.dp, Nx.CyanDim, shape).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(hud(label), style = MaterialTheme.typography.labelSmall, color = Nx.Muted)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = Nx.Text, fontSize = 16.sp),
            cursorBrush = SolidColor(Nx.Cyan),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        )
    }
}


/** "Ask Nexus": the phone's built-in AI (default) or your own Claude API key. */
@Composable
internal fun AiSection() {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val ai by c.aiPrefs.state.collectAsStateWithLifecycle()
    val device by com.eoinknd16.nexus.ai.OnDeviceAi.state.collectAsStateWithLifecycle()
    val bytes by com.eoinknd16.nexus.ai.OnDeviceAi.progress.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { com.eoinknd16.nexus.ai.OnDeviceAi.refresh() }
    var key by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    Column {
        HudLabel("Ask Nexus (AI)")
        Spacer(Modifier.height(10.dp))
        HoloPanel(Modifier.fillMaxWidth()) {
            Text(
                "Type a request in search (\"open spotify and wake the pc\") and tap Ask.",
                style = MaterialTheme.typography.bodyMedium, color = Nx.Muted,
            )
            Spacer(Modifier.height(8.dp))
            com.eoinknd16.nexus.ui.settings.ChoiceRow(
                "AI", listOf("device", "claude"), ai.engine,
                { if (it == "device") "Phone's built-in" else "Claude (API key)" },
            ) { e -> scope.launch { c.aiPrefs.update { it.copy(engine = e) } } }
            if (ai.engine == "device") {
                Text(
                    "Gemini Nano, built into the phone. Runs on the phone: free, private, works offline. Simpler requests work best.",
                    style = MaterialTheme.typography.labelSmall, color = Nx.Muted,
                )
                Text(hud("Status: ${device.label}" + if (device == com.eoinknd16.nexus.ai.OnDeviceAi.State.Downloading && bytes > 0) " · ${bytes / 1_000_000} MB" else ""),
                    style = MaterialTheme.typography.labelMedium, color = if (device == com.eoinknd16.nexus.ai.OnDeviceAi.State.Available) Nx.Lime else Nx.Amber)
                if (device == com.eoinknd16.nexus.ai.OnDeviceAi.State.Downloadable) {
                    NexusButton("Download the AI model", filled = true) {
                        scope.launch { status = if (com.eoinknd16.nexus.ai.OnDeviceAi.download()) "Ready to use" else "Download didn't finish; try again on Wi-Fi" }
                    }
                }
                if (device == com.eoinknd16.nexus.ai.OnDeviceAi.State.Unavailable) {
                    Text("Not available here. On supported phones, check AICore is up to date in the Play Store. Or switch to Claude.", style = MaterialTheme.typography.labelSmall, color = Nx.Muted)
                }
            } else {
                Text(
                    if (ai.claudeReady) "Connected · ${ai.model}" else "Needs your API key from console.anthropic.com (stored only on this phone, sent only to Anthropic).",
                    style = MaterialTheme.typography.labelSmall, color = if (ai.claudeReady) Nx.Lime else Nx.Muted,
                )
                com.eoinknd16.nexus.ui.settings.TextRow(if (ai.claudeReady) "Replace API key" else "API key", key, "sk-ant-…") { key = it.trim() }
                com.eoinknd16.nexus.ui.settings.ChoiceRow(
                    "Model", listOf("claude-haiku-5-5", "claude-sonnet-5-5", "claude-opus-5-5"), ai.model,
                    { when (it) { "claude-haiku-5-5" -> "Haiku (fast)"; "claude-sonnet-5-5" -> "Sonnet"; else -> "Opus (smartest)" } },
                ) { m -> scope.launch { c.aiPrefs.update { it.copy(model = m) } } }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (key.isNotBlank()) NexusButton("Save key", filled = true) {
                        scope.launch { c.aiPrefs.update { it.copy(apiKey = key) }; key = ""; status = "Saved. Try it from search." }
                    }
                    if (ai.claudeReady) NexusButton("Remove key", accent = Nx.Danger) {
                        scope.launch { c.aiPrefs.update { it.copy(apiKey = "") }; status = "Key removed" }
                    }
                }
            }
            status?.let { Text(hud(it), style = MaterialTheme.typography.labelSmall, color = Nx.Amber) }
        }
    }
}
