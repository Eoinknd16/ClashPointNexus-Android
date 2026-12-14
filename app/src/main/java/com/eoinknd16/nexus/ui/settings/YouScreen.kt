package com.eoinknd16.nexus.ui.settings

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eoinknd16.nexus.BuildConfig
import com.eoinknd16.nexus.look.LookState
import com.eoinknd16.nexus.ui.Kit
import com.eoinknd16.nexus.ui.KitCard
import com.eoinknd16.nexus.ui.KitGroup
import com.eoinknd16.nexus.ui.KitRow
import com.eoinknd16.nexus.ui.KitTile
import com.eoinknd16.nexus.ui.KitTitle
import com.eoinknd16.nexus.ui.LocalNav
import com.eoinknd16.nexus.ui.Routes
import com.eoinknd16.nexus.ui.appContainer
import com.eoinknd16.nexus.ui.fx.NexusBackdrop
import com.eoinknd16.nexus.ui.theme.Nx

/**
 * "You": the settings hub. A profile card, one search across every setting, and big categories,
 * instead of one long list. Each category opens the same settings pages as before.
 */
@Composable
fun YouScreen() {
    val c = appContainer()
    val nav = LocalNav.current
    val ctx = LocalContext.current
    remember { com.eoinknd16.nexus.support.PairedTvs.init(ctx.applicationContext) }
    val account by c.media.account.collectAsStateWithLifecycle()
    val addons by c.media.addons.collectAsStateWithLifecycle()
    val lists by com.eoinknd16.nexus.media.Iptv.playlists.collectAsStateWithLifecycle()
    val tvs by com.eoinknd16.nexus.support.PairedTvs.list.collectAsStateWithLifecycle()
    val pcs by c.pcSaved.state.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    val linked = account.isLinked
    val theme = LookState.base.mediaSkin?.name ?: LookState.base.presetName
    val deviceCount = tvs.size + pcs.pcs.size

    NexusBackdrop(intensity = 0.25f) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(Modifier.statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                KitTitle("You", null, Modifier.weight(1f))
                com.eoinknd16.nexus.ui.NexusRing(30.dp)
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Who you are: the Stremio account behind progress, library and addons.
                KitCard(padding = 16, onClick = { nav.navigate(Routes.setSection("Addon account")) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val letter = account.email.firstOrNull()?.uppercaseChar()?.toString()
                        if (letter == null) com.eoinknd16.nexus.ui.NexusRing(54.dp)
                        else Box(Modifier.size(54.dp).clip(CircleShape).background(Nx.Cyan), contentAlignment = Alignment.Center) {
                            Text(letter, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (linked) account.email.substringBefore('@').ifBlank { "Signed in" } else "Sign in to your addon account", color = Nx.Text, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                if (linked) "Addon account signed in · $deviceCount device${if (deviceCount == 1) "" else "s"}" else "Brings your library, progress and addons",
                                color = Nx.Muted, fontSize = 12.sp,
                            )
                        }
                        Text("›", color = Nx.Muted, fontSize = 20.sp)
                    }
                }
                // One search across every setting.
                Row(
                    Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(Kit.Surface).border(1.dp, Kit.Line, CircleShape).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Search, null, tint = Nx.Muted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (q.isEmpty()) Text("Search settings", color = Nx.Muted, fontSize = 15.sp)
                        BasicTextField(
                            q, { q = it }, singleLine = true, textStyle = TextStyle(color = Nx.Text, fontSize = 15.sp), cursorBrush = SolidColor(Nx.Cyan),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { if (q.isNotBlank()) nav.navigate(Routes.setSearch(q.trim())) }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                // The big categories.
                val tiles = listOf(
                    Triple("Look & themes", theme, Icons.Filled.Palette) to { nav.navigate(Routes.THEMES) },
                    Triple("Watching", "${addons.size} addons · player", Icons.Filled.PlayCircle) to { nav.navigate(Routes.setSection("Player")) },
                    Triple("Live TV", if (lists.isEmpty()) "Add a playlist" else "${lists.size} playlist${if (lists.size == 1) "" else "s"}", Icons.Filled.LiveTv) to { nav.navigate(Routes.IPTV) },
                    Triple("Home screen", "Blocks, tray, apps", Icons.Filled.Home) to { nav.navigate(Routes.setSection("Home screen")) },
                    Triple("Devices & remote", if (deviceCount == 0) "Pair one" else "$deviceCount paired", Icons.Filled.Devices) to { nav.navigate(Routes.DEVICES) },
                    Triple("Market", "Themes, addons, modules", Icons.Filled.ShoppingBag) to { nav.navigate(Routes.MARKET) },
                )
                tiles.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { (t, go) -> KitTile(t.first, t.second, t.third, Modifier.weight(1f)) { go() } }
                    }
                }
                KitGroup {
                    KitRow("Customise everything", "Colours, text, motion, gestures", Icons.Filled.Tune) { nav.navigate(Routes.CUSTOMIZE) }
                    KitRow("Assistant", null, Icons.Filled.AutoAwesome) { nav.navigate(Routes.setSection("Ask Nexus (AI)")) }
                    KitRow("Backup & share", null, Icons.Filled.Backup) { nav.navigate(Routes.setSection("Backup & share")) }
                    KitRow("Updates", null, Icons.Filled.SystemUpdate, value = BuildConfig.VERSION_NAME, divider = false) { nav.navigate(Routes.setSection("Updates")) }
                }
                Spacer(Modifier.height(96.dp)) // room for the dock
            }
        }
    }
}
