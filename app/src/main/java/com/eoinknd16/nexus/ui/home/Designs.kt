package com.eoinknd16.nexus.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.eoinknd16.nexus.look.LookState
import com.eoinknd16.nexus.look.family
import com.eoinknd16.nexus.media.WatchProgress
import com.eoinknd16.nexus.ui.LocalNav
import com.eoinknd16.nexus.ui.Routes
import com.eoinknd16.nexus.ui.appContainer
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.nexusViewModel
import com.eoinknd16.nexus.ui.theme.Nx
import com.eoinknd16.nexus.weather.WeatherNow
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Ready-made home screen designs. "blocks" is your own home built from blocks; the others are
 * finished layouts that fill the main page with your real clock, weather, shows and screens.
 * The dock, extra pages, gestures and the app drawer work the same with every design.
 */
enum class HomeDesign(val id: String, val label: String, val blurb: String) {
    Blocks("blocks", "Your blocks", "The home you build yourself, block by block"),
    Premiere("premiere", "Premiere", "Your show fills the top, the clock over it"),
    Editorial("editorial", "Editorial", "A magazine page: serif clock, tonight as a list"),
    Stack("stack", "Stack", "Frosted widget cards over a soft glow"),
    Monolith("monolith", "Monolith", "A thin clock, one line, and search. Nothing else"),
    Control("control", "Control", "Your screens first, big status tiles, then the shows"),
    Marquee("marquee", "Marquee", "Tonight as big covers, cover-flow style");

    companion object { fun of(id: String?) = entries.firstOrNull { it.id == id } ?: Blocks }
}

/** Everything a design shows, gathered once. */
class DesignData(
    val now: Long,
    val weather: WeatherNow?,
    val watching: List<WatchProgress>,
    val pc: PcState,
    val tvs: List<String>,
    val openContinue: (WatchProgress) -> Unit,
    val go: (String) -> Unit,
    val search: () -> Unit,
)

@Composable
fun rememberDesignData(): DesignData {
    val c = appContainer()
    val vm = nexusViewModel { HomeViewModel(it) }
    val nav = LocalNav.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    remember { com.eoinknd16.nexus.support.PairedTvs.init(ctx.applicationContext) }
    val weather by vm.weather.collectAsStateWithLifecycle()
    val watching by vm.continueWatching.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val tvs by com.eoinknd16.nexus.support.PairedTvs.list.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000L * (60 - (now / 1000) % 60)) } }
    LaunchedEffect(Unit) { vm.refreshWeather() }
    return DesignData(
        now, weather, watching, state.pc, tvs.map { it.name },
        openContinue = { vm.openContinue(it, nav) },
        go = { nav.navigate(it) },
        search = { UniversalSearchHub.open = true },
    )
}

@Composable
fun DesignedHome(design: HomeDesign, d: DesignData, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        when (design) {
            HomeDesign.Premiere -> Premiere(d)
            HomeDesign.Editorial -> Editorial(d)
            HomeDesign.Stack -> StackDesign(d)
            HomeDesign.Monolith -> Monolith(d)
            HomeDesign.Control -> Control(d)
            HomeDesign.Marquee -> Marquee(d)
            HomeDesign.Blocks -> Unit
        }
    }
}

/** A design drawn at phone size and scaled into whatever box it's given (gallery cards). */
@Composable
fun DesignPreview(design: HomeDesign) {
    val d = rememberDesignData()
    com.eoinknd16.nexus.ui.fx.NexusBackdrop {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val s = maxWidth.value / 390f
            Box(Modifier.requiredSize(390.dp, (maxHeight.value / s).dp).graphicsLayer { scaleX = s; scaleY = s; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f) }) {
                if (design == HomeDesign.Blocks) com.eoinknd16.nexus.ui.settings.HomeMock()
                else Box(Modifier.padding(top = 30.dp)) { DesignedHome(design, d) }
            }
        }
    }
}

// ---- Shared bits ----

private val Surf = Color.White.copy(alpha = 0.06f)
private val Rim = Color.White.copy(alpha = 0.09f)
private fun time(now: Long) = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now))
private fun day(now: Long) = SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date(now))
private fun weatherLine(w: WeatherNow?) = w?.let { "${it.temp}° ${it.place}" } ?: ""
private fun epLine(p: WatchProgress) = buildString {
    if (p.season != null && p.episode != null) append("S${p.season} E${p.episode}")
    val left = p.durationSeconds?.let { ((it - p.positionSeconds) / 60).toInt() }
    if (left != null && left > 0) { if (isNotEmpty()) append(" · "); append("${left}m left") }
}

@Composable
private fun Art(p: WatchProgress?, modifier: Modifier, i: Int = 0) {
    val tint = listOf(Nx.Cyan, Nx.Magenta, Nx.Amber, Nx.Lime)[i % 4]
    Box(modifier.background(Brush.linearGradient(listOf(tint.copy(alpha = 0.55f), Color(0xFF15151C))))) {
        if (p?.poster != null) AsyncImage(p.poster, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun Pill(text: String, icon: ImageVector? = null, white: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.height(46.dp).clip(CircleShape).background(if (white) Color.White else Color.White.copy(alpha = 0.14f)).nexusPress(onClick).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = if (white) Color(0xFF0A0A0D) else Color.White, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = if (white) Color(0xFF0A0A0D) else Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1)
    }
}

@Composable
private fun Glass(modifier: Modifier = Modifier, pad: Int = 16, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier.clip(shape).background(Color.White.copy(alpha = 0.07f)).border(1.dp, Color.White.copy(alpha = 0.1f), shape)
            .then(if (onClick != null) Modifier.nexusPress(onClick) else Modifier).padding(pad.dp),
    ) { content() }
}

@Composable
private fun Eyebrow(t: String, color: Color = Nx.Muted) = Text(t.uppercase(), color = color, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp)

@Composable
private fun ScreenChip(name: String, sub: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(64.dp).clip(RoundedCornerShape(20.dp)).background(Surf).border(1.dp, Rim, RoundedCornerShape(20.dp)).nexusPress(onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
        Column { Text(name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1); Text(sub, color = Nx.Muted, fontSize = 11.sp, maxLines = 1) }
    }
}

// ---- The designs ----

@Composable
private fun Premiere(d: DesignData) {
    val p = d.watching.firstOrNull()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(500.dp)) {
            Art(p, Modifier.fillMaxSize(), 1)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x8C050507), 0.25f to Color.Transparent, 0.5f to Color.Transparent, 1f to Color(0xFF050507))))
            Column(Modifier.padding(start = 20.dp, top = 16.dp)) {
                Text(time(d.now), fontSize = 88.sp, fontWeight = FontWeight.ExtraLight, letterSpacing = (-3).sp, color = Color.White, fontFamily = LookState.look.fonts.clock.family())
                Text(listOf(day(d.now), weatherLine(d.weather)).filter { it.isNotBlank() }.joinToString(" · "), color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
            }
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 8.dp)) {
                if (p != null) {
                    Eyebrow("Continue" + epLine(p).let { if (it.isBlank()) "" else " · $it" }, Color.White.copy(alpha = 0.85f))
                    Text(p.name, fontSize = 42.sp, lineHeight = 44.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))) {
                        Box(Modifier.fillMaxWidth(p.fraction.coerceIn(0f, 1f)).height(3.dp).background(Nx.Cyan))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pill("Resume", Icons.Filled.PlayArrow, white = true) { d.openContinue(p) }
                        Pill("On TV", Icons.Filled.Tv) { d.go(Routes.TV_REMOTE) }
                    }
                } else {
                    Eyebrow("Tonight", Color.White.copy(alpha = 0.85f))
                    Text("What's on?", fontSize = 42.sp, fontWeight = FontWeight.Black, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Pill("Browse", Icons.Filled.VideoLibrary, white = true) { d.go(Routes.TV) }
                }
            }
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ScreenChip(d.tvs.firstOrNull() ?: "Your TV", if (d.tvs.isEmpty()) "Pair a TV" else "Remote", Icons.Filled.Tv, Modifier.weight(1f)) { d.go(Routes.TV_REMOTE) }
            ScreenChip("PC", d.pc.short, Icons.Filled.Computer, Modifier.weight(1f)) { d.go(Routes.PC) }
        }
    }
}

@Composable
private fun Editorial(d: DesignData) {
    val serif = FontFamily.Serif
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 14.dp)) {
        Text(SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(d.now)), fontFamily = serif, fontStyle = FontStyle.Italic, fontSize = 22.sp, color = Color(0xFFD9D9E0))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(time(d.now), fontFamily = serif, fontWeight = FontWeight.SemiBold, fontSize = 92.sp, color = Color.White, modifier = Modifier.weight(1f))
            d.weather?.let { Text("${it.temp}°\n${it.place}", textAlign = TextAlign.End, fontSize = 12.sp, color = Nx.Muted, modifier = Modifier.padding(bottom = 14.dp)) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.18f)))
        Spacer(Modifier.height(22.dp))
        Text("Tonight", fontFamily = serif, fontStyle = FontStyle.Italic, fontSize = 26.sp, color = Color.White)
        val items = d.watching.take(3)
        if (items.isEmpty()) Text("Nothing in progress. Find something in Watch.", color = Nx.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp).nexusPress({ d.go(Routes.TV) }))
        items.forEachIndexed { i, p ->
            Row(Modifier.fillMaxWidth().nexusPress({ d.openContinue(p) }).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", fontFamily = serif, fontSize = 30.sp, color = Nx.Muted, modifier = Modifier.width(26.dp))
                Art(p, Modifier.size(62.dp).clip(RoundedCornerShape(12.dp)), i)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Eyebrow(if (i == 0) "Continue" else "In progress", Nx.Cyan)
                    Text(p.name, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(epLine(p), fontSize = 12.sp, color = Nx.Muted)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.1f)))
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("Remote" to Routes.TV_REMOTE, "Watch" to Routes.TV, "Markets" to Routes.MARKETS).forEach { (n, r) ->
                Text("$n ›", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE6E6EC), modifier = Modifier.nexusPress({ d.go(r) }))
            }
        }
    }
}

@Composable
private fun StackDesign(d: DesignData) {
    val p = d.watching.firstOrNull()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Nx.Cyan.copy(alpha = 0.32f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(900f, 80f), radius = 900f)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Nx.Magenta.copy(alpha = 0.22f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(0f, 1300f), radius = 1000f)))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Glass(Modifier.fillMaxWidth(), 18) {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text(time(d.now), fontSize = 58.sp, fontWeight = FontWeight.Light, color = Color.White, fontFamily = LookState.look.fonts.clock.family())
                        Text(SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(d.now)), fontSize = 13.sp, color = Color(0xFFD0D0D8))
                    }
                    d.weather?.let { Column(horizontalAlignment = Alignment.End) { Text("${it.temp}°", fontSize = 30.sp, fontWeight = FontWeight.Light, color = Color.White); Text(it.place, fontSize = 12.sp, color = Nx.Muted) } }
                }
            }
            Glass(Modifier.fillMaxWidth(), 14, onClick = { if (p != null) d.openContinue(p) else d.go(Routes.TV) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Art(p, Modifier.size(76.dp).clip(RoundedCornerShape(16.dp)), 2)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Eyebrow(if (p != null) "Continue watching" else "Tonight")
                        Text(p?.name ?: "Find something to watch", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (p != null) Text(epLine(p), fontSize = 12.sp, color = Nx.Muted)
                    }
                    Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) { Icon(Icons.Filled.PlayArrow, null, tint = Color(0xFF0A0A0D)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Glass(Modifier.weight(1f), 14, onClick = { d.go(Routes.MARKETS) }) {
                    Column { Eyebrow("Markets"); Spacer(Modifier.height(6.dp)); Icon(Icons.Filled.ShowChart, null, tint = Nx.Lime, modifier = Modifier.size(40.dp)); Text("Signals ›", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
                Glass(Modifier.weight(1f), 14) {
                    Column {
                        Eyebrow("Screens")
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(Triple(Icons.Filled.Tv, Routes.TV_REMOTE, true), Triple(Icons.Filled.Computer, Routes.PC, false)).forEach { (ic, r, on) ->
                                Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(if (on) Nx.Cyan else Color.White.copy(alpha = 0.1f)).nexusPress({ d.go(r) }), contentAlignment = Alignment.Center) { Icon(ic, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Monolith(d: DesignData) {
    val p = d.watching.firstOrNull()
    Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).padding(bottom = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val t = time(d.now)
        Row {
            Text(t.substringBefore(':'), fontSize = 116.sp, fontWeight = FontWeight.Thin, color = Color.White, fontFamily = LookState.look.fonts.clock.family())
            Text(":", fontSize = 116.sp, fontWeight = FontWeight.Thin, color = Nx.Cyan, fontFamily = LookState.look.fonts.clock.family())
            Text(t.substringAfter(':'), fontSize = 116.sp, fontWeight = FontWeight.Thin, color = Color.White, fontFamily = LookState.look.fonts.clock.family())
        }
        Text(listOf(SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(d.now)), d.weather?.let { "${it.temp}°" }, d.weather?.place).filterNotNull().joinToString("  ·  ").uppercase(),
            fontSize = 13.sp, letterSpacing = 4.sp, color = Nx.Muted)
        if (p != null) {
            Spacer(Modifier.height(30.dp))
            Row(Modifier.clip(CircleShape).background(Surf).border(1.dp, Rim, CircleShape).nexusPress({ d.openContinue(p) }).padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Art(p, Modifier.size(34.dp).clip(CircleShape))
                Spacer(Modifier.width(10.dp))
                Text("${p.name} · resume", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        Spacer(Modifier.height(80.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            listOf("Watch" to Routes.TV, "Remote" to Routes.TV_REMOTE, "Devices" to Routes.DEVICES).forEach { (n, r) ->
                Text(n, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFD6D6DE), modifier = Modifier.nexusPress({ d.go(r) }))
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.padding(horizontal = 40.dp).fillMaxWidth().height(44.dp).clip(CircleShape).background(Surf).border(1.dp, Rim, CircleShape).nexusPress(d.search).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, null, tint = Nx.Muted, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(10.dp)); Text("Search everything", color = Nx.Muted, fontSize = 14.sp)
        }
    }
}

@Composable
private fun Control(d: DesignData) {
    val greet = when (SimpleDateFormat("H", Locale.getDefault()).format(Date(d.now)).toInt()) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" }
    @Composable fun BigTile(name: String, sub: String, icon: ImageVector, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            modifier.height(108.dp).clip(shape).background(if (on) Color.White else Surf).border(1.dp, if (on) Color.Transparent else Rim, shape).nexusPress(onClick).padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(icon, null, tint = if (on) Color(0xFF0A0A0D) else Color.White, modifier = Modifier.size(22.dp))
            Column {
                Text(name, color = if (on) Color(0xFF0A0A0D) else Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1)
                Text(sub, color = (if (on) Color(0xFF0A0A0D) else Color.White).copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1)
            }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(greet, color = Nx.Muted, fontSize = 13.sp)
                Text(time(d.now), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, fontFamily = LookState.look.fonts.clock.family())
            }
            Text(weatherLine(d.weather), color = Nx.Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigTile(d.tvs.firstOrNull() ?: "TV", if (d.tvs.isEmpty()) "Pair a TV" else "Remote", Icons.Filled.Tv, d.tvs.isNotEmpty(), Modifier.weight(1f)) { d.go(Routes.TV_REMOTE) }
            BigTile("PC", d.pc.short, Icons.Filled.Computer, d.pc.kind == PcState.Kind.Online, Modifier.weight(1f)) { d.go(Routes.PC) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigTile("Live TV", "Channels", Icons.Filled.LiveTv, false, Modifier.weight(1f)) { d.go(Routes.LIVE) }
            BigTile("Remote", "Any screen", Icons.Filled.SettingsRemote, false, Modifier.weight(1f)) { d.go(Routes.TV_REMOTE) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Eyebrow("Up next"); Text("Watch ›", color = Color(0xFFC9C9D2), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.nexusPress({ d.go(Routes.TV) }))
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val list = d.watching.take(8)
            if (list.isEmpty()) repeat(4) { Art(null, Modifier.width(96.dp).height(140.dp).clip(RoundedCornerShape(14.dp)), it) }
            list.forEachIndexed { i, p -> Art(p, Modifier.width(96.dp).height(140.dp).clip(RoundedCornerShape(14.dp)).nexusPress({ d.openContinue(p) }), i) }
        }
    }
}

@Composable
private fun Marquee(d: DesignData) {
    val list = d.watching.take(5)
    val pager = androidx.compose.foundation.pager.rememberPagerState { maxOf(1, list.size) }
    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(time(d.now), fontSize = 44.sp, fontWeight = FontWeight.Light, color = Color.White, modifier = Modifier.weight(1f), fontFamily = LookState.look.fonts.clock.family())
            Text("${SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(d.now))}\n${weatherLine(d.weather)}", textAlign = TextAlign.End, fontSize = 12.sp, color = Nx.Muted)
        }
        Spacer(Modifier.height(18.dp))
        androidx.compose.foundation.pager.HorizontalPager(pager, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 100.dp), modifier = Modifier.fillMaxWidth().height(290.dp)) { i ->
            val off = ((pager.currentPage - i) + pager.currentPageOffsetFraction)
            Art(list.getOrNull(i), Modifier.fillMaxSize().graphicsLayer {
                val a = kotlin.math.abs(off).coerceIn(0f, 1f)
                scaleX = 1f - 0.16f * a; scaleY = scaleX; rotationY = off * 28f; alpha = 1f - 0.4f * a
            }.clip(RoundedCornerShape(20.dp)).nexusPress({ list.getOrNull(i)?.let(d.openContinue) ?: d.go(Routes.TV) }), i)
        }
        val p = list.getOrNull(pager.currentPage)
        Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(p?.name ?: "Nothing in progress", fontSize = 28.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp))
            Text(p?.let(::epLine) ?: "Find something in Watch", fontSize = 13.sp, color = Nx.Muted)
            Spacer(Modifier.height(12.dp))
            Pill(if (p != null) "Resume" else "Browse", Icons.Filled.PlayArrow, white = true) { if (p != null) d.openContinue(p) else d.go(Routes.TV) }
        }
    }
}
