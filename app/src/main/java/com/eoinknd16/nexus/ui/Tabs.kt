package com.eoinknd16.nexus.ui

import android.content.Intent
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eoinknd16.nexus.MainActivity
import com.eoinknd16.nexus.ui.fx.HudLabel
import com.eoinknd16.nexus.ui.fx.NexusBackdrop
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.theme.Nx

/** The phone's five sections, the same order and names as on the PC and TVs. */
private data class Tab(val label: String, val route: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("Home", Routes.HOME, Icons.Filled.Home),
    Tab("Watch", Routes.TV, Icons.Filled.Movie),
    Tab("Remote", Routes.TV_REMOTE, Icons.Filled.SettingsRemote),
    Tab("Devices", Routes.DEVICES, Icons.Filled.Devices),
    Tab("You", Routes.SETTINGS, Icons.Filled.Person),
)

/** Routes that show the dock along the bottom (the launcher's home screen has its own dock). */
val TAB_ROUTES = setOf(Routes.TV, Routes.TV_REMOTE, Routes.MARKET, Routes.DEVICES, Routes.SETTINGS)

/**
 * The bar along the bottom of Watch, Remote, Market and Devices. It sits above Android's own
 * three buttons (the window pads for them), and each tab opens that section's own window.
 */
@Composable
fun NexusTabBar(current: String?) {
    // The floating dock: five places, the one you're in is a white pill with its name.
    val nav = LocalNav.current
    val ctx = LocalContext.current
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().height(62.dp).clip(CircleShape)
                .background(Color(0xE6161619)).border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape).padding(horizontal = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            TABS.forEach { t ->
                val on = t.route == current
                Row(
                    Modifier.height(48.dp).clip(CircleShape).background(if (on) Color.White else Color.Transparent)
                        .nexusPress({
                            if (on) return@nexusPress
                            if (t.route == Routes.HOME) {
                                // Back to the launcher's home screen, wherever this section's window is.
                                ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NEW_TASK))
                            } else nav.navigate(t.route)
                        })
                        .padding(horizontal = if (on) 16.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(t.icon, t.label, tint = if (on) Color(0xFF0A0A0D) else Color(0xFF8A8A94), modifier = Modifier.size(22.dp))
                    if (on) { Spacer(Modifier.width(8.dp)); Text(t.label, color = Color(0xFF0A0A0D), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold) }
                }
            }
        }
    }
}

@Composable
private fun RowCard(icon: ImageVector, title: String, detail: String, dot: Color? = null, action: String? = null, actionHot: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(20.dp)).nexusPress(onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Nx.Text, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (dot != null) { Box(Modifier.size(7.dp).background(dot, CircleShape)); Spacer(Modifier.width(6.dp)) }
                Text(detail, color = Nx.Muted, style = MaterialTheme.typography.labelMedium, maxLines = 2)
            }
        }
        if (action != null) Text(
            action, color = if (actionHot) Color(0xFF0A0A0D) else Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (actionHot) Color(0xFFF5B041) else Color.White.copy(alpha = 0.1f)).padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}

/** Devices: your own screens and the family's, in one list, each one tap from what you'd do with it. */
@Composable
fun DevicesScreen() {
    val nav = LocalNav.current
    val c = appContainer()
    val ctx = LocalContext.current
    remember { com.eoinknd16.nexus.support.PairedTvs.init(ctx.applicationContext) }
    val tvs by com.eoinknd16.nexus.support.PairedTvs.list.collectAsState()
    val saved by c.pcSaved.state.collectAsState()
    val active by c.pcStore.state.collectAsState()
    val pcs = com.eoinknd16.nexus.link.allPcs(active, saved)
    val here = tvs.size + pcs.size
    NexusBackdrop(intensity = 0.25f) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                KitTitle("Devices", if (here == 0) "Pair your TV or PC" else "$here here", Modifier.weight(1f))
                KitIconButton(Icons.Filled.Add, "Pair a screen", accent = true) { nav.navigate(Routes.TV_REMOTE) }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                KitSection("Here")
                if (tvs.isEmpty() && pcs.isEmpty()) {
                    DeviceCard(Icons.Filled.Tv, "Pair a TV", "Samsung or Fire TV running Nexus", false) { nav.navigate(Routes.TV_REMOTE) }
                    DeviceCard(Icons.Filled.Computer, "Link a PC", "Open Nexus on the PC; it shows a code to type here", false) { nav.navigate(Routes.PC) }
                }
                tvs.forEach { tv -> DeviceCard(Icons.Filled.Tv, tv.name, tv.platform.ifBlank { "TV" } + " · remote", true) { nav.navigate(Routes.TV_REMOTE) } }
                pcs.forEach { pc -> DeviceCard(Icons.Filled.Computer, pc.displayName, "Remote, wake, send shows", false) { nav.navigate(Routes.PC) } }
                KitSection("Family")
                DeviceCard(Icons.Filled.SupportAgent, "Family TVs", "See who asked for help and fix their TV from here", false) { nav.navigate(Routes.FAMILY_TVS) }
                Text("Family TVs only answer when you ask. Nothing is sent from them otherwise.", color = Nx.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 4.dp))
                Spacer(Modifier.height(96.dp))
            }
        }
    }
}

@Composable
private fun DeviceCard(icon: ImageVector, title: String, detail: String, accent: Boolean, onClick: () -> Unit) {
    KitCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(if (accent) Nx.Cyan else Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Nx.Text, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                Text(detail, color = Nx.Muted, fontSize = 12.sp, maxLines = 2)
            }
            Text("›", color = Nx.Muted, fontSize = 20.sp)
        }
    }
}

/** Market: official modules, the six themes and Stremio addons, all reviewed before they're listed. */
@Composable
fun MarketScreen() {
    val nav = LocalNav.current
    NexusBackdrop(intensity = 0.3f) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("Market", "Reviewed by ClashPoint")
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(22.dp))
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF0B0B14), Color(0xFF1A1240), Color(0xFF3A5CFF))))
                        .nexusPress({ nav.navigate(Routes.IPTV) }).padding(16.dp),
                    contentAlignment = Alignment.BottomStart,
                ) {
                    Column {
                        Text("OFFICIAL · EVERY NEXUS", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                        Text("Live TV", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                        Text("Your own playlists as a proper TV box", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                    }
                }
                HudLabel("Modules")
                RowCard(Icons.Filled.LiveTv, "Live TV", "Channels and a TV guide from your M3U links", action = "Open") { nav.navigate(Routes.IPTV) }
                RowCard(Icons.Filled.ShowChart, "Markets", "Watchlists, insider and politician trades", action = "Open") { nav.navigate(Routes.MARKETS) }
                HudLabel("Look")
                RowCard(Icons.Filled.Brush, "Themes", "Nexus plus five more, the same on every device", action = "Browse") { nav.navigate(Routes.THEMES) }
                HudLabel("Sources")
                RowCard(Icons.Filled.Extension, "Stremio addons", "Where shows and films come from", action = "Manage") { nav.navigate(Routes.ADDONS) }
            }
        }
    }
}

/**
 * Six themes now. Movies & TV (and the whole app on Fire TV) wears Nexus unless one of the six was
 * picked; anyone still on a theme that was removed moves to Nexus. Runs once per install.
 */
object ThemeDefaults {
    private val KEPT = setOf("Nexus", "Classic", "Crimson Cinema", "Crimson Spotlight", "Crimson Channels", "Crimson Cinema Lite", "Crimson Spotlight Lite", "Crimson Channels Lite", "Record Crate", "Late Night Guide", "Holo Deck", "The Weekly", "Constellation")

    suspend fun ensure(c: com.eoinknd16.nexus.AppContainer, ctx: android.content.Context) {
        val prefs = ctx.getSharedPreferences("theme_defaults", android.content.Context.MODE_PRIVATE)
        if (prefs.getBoolean("six", false)) return
        val nexus = runCatching { com.eoinknd16.nexus.ui.settings.CommunityThemes.list() }.getOrNull()?.firstOrNull { it.folder == "Nexus" } ?: return
        val base = com.eoinknd16.nexus.look.LookState.base
        val tv = com.eoinknd16.nexus.ui.fx.TvMode.enabled
        when {
            tv && base.presetName !in (KEPT - "Nexus") -> c.editLook { com.eoinknd16.nexus.ui.settings.CommunityThemes.install(it, nexus, com.eoinknd16.nexus.ui.settings.CommunityThemes.Where.Everywhere) }
            !tv && base.mediaSkin?.name !in KEPT -> c.editLook { com.eoinknd16.nexus.ui.settings.CommunityThemes.install(it, nexus, com.eoinknd16.nexus.ui.settings.CommunityThemes.Where.Media) }
        }
        prefs.edit().putBoolean("six", true).apply()
    }
}
