package com.eoinknd16.nexus.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eoinknd16.nexus.look.Look
import com.eoinknd16.nexus.look.LookState
import com.eoinknd16.nexus.look.family
import com.eoinknd16.nexus.ui.KitButton
import com.eoinknd16.nexus.ui.KitIconButton
import com.eoinknd16.nexus.ui.fx.GlowProgress
import com.eoinknd16.nexus.ui.fx.HoloTile
import com.eoinknd16.nexus.ui.fx.HudLabel
import com.eoinknd16.nexus.ui.fx.LocalClassicPanels
import com.eoinknd16.nexus.ui.fx.NexusBackdrop
import com.eoinknd16.nexus.ui.fx.holoPanel
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.theme.Nx
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.absoluteValue

/**
 * Full-screen gallery for a look choice (backdrop, preset, panel style, font...): cards showing
 * the home screen, swipe to try each option. The card in the middle is the option tried for real
 * (nothing is saved); "Use this" keeps it, closing puts everything back as it was.
 */
@Composable
fun <T> OptionGallery(
    title: String,
    options: List<T>,
    current: T,
    label: (T) -> String,
    description: (T) -> String? = { null },
    tryOn: (Look, T) -> Look,
    onDismiss: () -> Unit,
    /** What each card shows; a home screen unless the option is about another screen. */
    preview: @Composable (T) -> Unit = { HomeMock() },
    pickLabel: String = "Use this",
    onPick: (T) -> Unit,
) {
    val original = remember { LookState.base }
    val start = options.indexOf(current).coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { options.size }
    var kept by remember { mutableStateOf(false) }
    // Try the settled option for real; restore when the gallery closes without a pick.
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { i ->
            options.getOrNull(i)?.let { LookState.apply(tryOn(original, it)) }
        }
    }
    DisposableEffect(Unit) { onDispose { if (!kept) LookState.apply(original) } }

    // The pop-up window doesn't get told where the system bars are, so measure them here on the
    // screen underneath (which does know) and pad by that, never less than the 3-button bar's height.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val navBottom = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    val statusTop = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier.fillMaxSize().background(Color(0xFA05050A))
                .padding(top = maxOf(statusTop, 24.dp), bottom = maxOf(navBottom, 56.dp) + 16.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                    Text("${pager.currentPage + 1} of ${options.size} · swipe to try each", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                }
                KitIconButton(Icons.Filled.Close, "Close") { onDismiss() }
            }
            HorizontalPager(
                state = pager,
                contentPadding = PaddingValues(horizontal = 56.dp),
                pageSpacing = 14.dp,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = 4.dp),
            ) { page ->
                val off = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                Box(
                    Modifier.fillMaxSize().padding(vertical = 8.dp).graphicsLayer {
                        val sc = 1f - 0.1f * off; scaleX = sc; scaleY = sc; alpha = 1f - 0.45f * off
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    val shape = RoundedCornerShape(30.dp)
                    Box(Modifier.aspectRatio(9f / 19f, matchHeightConstraintsFirst = true).clip(shape).border(1.dp, Color.White.copy(alpha = 0.16f), shape)) {
                        // Only the settled card shows the option itself; the others are dimmed neighbours.
                        options.getOrNull(page)?.let { preview(it) }
                        if (page != pager.settledPage) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                    }
                }
            }
            val opt = options.getOrNull(pager.currentPage)
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(opt?.let(label) ?: "", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                opt?.let(description)?.let { Text(it, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2) }
                Spacer(Modifier.height(12.dp))
                // Dots for short lists.
                if (options.size <= 14) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.indices.forEach { i ->
                        Box(Modifier.size(if (i == pager.currentPage) 8.dp else 6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (i == pager.currentPage) 0.95f else 0.3f)))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KitButton("Cancel") { onDismiss() }
                    KitButton(if (opt == current) "Keep this" else pickLabel, primary = true) {
                        val pick = opt ?: return@KitButton
                        kept = true
                        LookState.apply(original)
                        onPick(pick)
                        onDismiss()
                    }
                }
            }
        }
    }
}

/** A phone-sized home screen drawn with the live look, for the gallery cards. */
@Composable
fun HomeMock() {
    val clockFont = LookState.look.fonts.clock.family()
    CompositionLocalProvider(LocalClassicPanels provides true) {
        NexusBackdrop {
            Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("21", fontSize = 44.sp, fontFamily = clockFont, color = Nx.Text)
                    Text(":", fontSize = 40.sp, fontFamily = clockFont, color = Nx.Cyan)
                    Text("47", fontSize = 44.sp, fontFamily = clockFont, color = Nx.Text)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.WbSunny, null, tint = Nx.Amber, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Monday 14 December · 9°", fontSize = 11.sp, color = Nx.Muted)
                }
                Column(Modifier.fillMaxWidth().holoPanel().padding(10.dp)) {
                    Text("Continue watching", fontSize = 10.sp, color = Nx.Cyan)
                    Text("Severance · S2 E4", fontSize = 14.sp, color = Nx.Text, maxLines = 1)
                    Spacer(Modifier.height(6.dp))
                    GlowProgress(0.6f, Modifier.fillMaxWidth())
                }
                HudLabel("Command deck")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HoloTile("TV", Icons.Filled.Movie, Modifier.weight(1f), sublabel = "Movies") {}
                    HoloTile("Remote", Icons.Filled.SettingsRemote, Modifier.weight(1f), sublabel = "PC", accent = Nx.Magenta) {}
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HoloTile("Music", Icons.Filled.MusicNote, Modifier.weight(1f), sublabel = "Spotify", accent = Nx.Lime) {}
                    HoloTile("Apps", Icons.Filled.Apps, Modifier.weight(1f), sublabel = "All", accent = Nx.Amber) {}
                }
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth().holoPanel(glow = 0.1f).padding(10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf(Nx.Cyan, Nx.Magenta, Nx.Amber, Nx.Lime, Nx.Text).forEach {
                        Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(it.copy(alpha = 0.75f)))
                    }
                }
            }
        }
    }
}

/** A settings row that opens [OptionGallery]: shows the current choice, tap to browse them all. */
@Composable
fun <T> GalleryRow(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    subtitle: String? = null,
    description: (T) -> String? = { null },
    tryOn: (Look, T) -> Look,
    preview: @Composable (T) -> Unit = { HomeMock() },
    onSelect: (T) -> Unit,
) {
    if (!rowVisible(title, subtitle)) return
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Nx.Text)
        if (subtitle != null) Text(subtitle, fontSize = 12.sp, color = Nx.Muted)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.06f)).border(1.dp, Color.White.copy(alpha = 0.08f), shape)
                .nexusPress({ open = true }).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label(selected), fontSize = 15.sp, color = Nx.Text, modifier = Modifier.weight(1f), maxLines = 1)
            KitButton("Browse", primary = true) { open = true }
        }
    }
    if (open) OptionGallery(title, options, selected, label, description, tryOn, onDismiss = { open = false }, preview = preview, onPick = onSelect)
}

/** A sketch of the Movies & TV screen in one layout, drawn with the live colours, for the gallery. */
@Composable
fun TvLayoutMock(layout: com.eoinknd16.nexus.look.TvLayout) {
    val r = RoundedCornerShape(8.dp)
    @Composable fun Poster(m: Modifier, i: Int = 0) = Box(
        m.clip(r).background(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(listOf(Nx.Cyan, Nx.Magenta, Nx.Amber, Nx.Lime)[i % 4].copy(alpha = 0.55f), Nx.Panel.copy(alpha = 0.9f)),
            ),
        ),
    )
    @Composable fun Line(w: Float, h: Int = 8) = Box(Modifier.fillMaxWidth(w).height(h.dp).clip(CircleShape).background(Nx.Text.copy(alpha = 0.8f)))
    @Composable fun Row4(h: Int = 110) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(4) { Poster(Modifier.width(70.dp).height(h.dp), it) } }
    NexusBackdrop {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Spacer(Modifier.height(10.dp))
            Text("Watch", fontSize = 26.sp, fontWeight = FontWeight.Black, color = Nx.Text)
            when (layout) {
                com.eoinknd16.nexus.look.TvLayout.Rows -> repeat(4) { Line(0.35f); Row4() }
                com.eoinknd16.nexus.look.TvLayout.Hero -> {
                    Box(Modifier.fillMaxWidth().height(200.dp)) {
                        Poster(Modifier.fillMaxSize(), 1)
                        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) { Line(0.6f, 14); Spacer(Modifier.height(6.dp)); Line(0.3f) }
                    }
                    repeat(2) { Line(0.35f); Row4() }
                }
                com.eoinknd16.nexus.look.TvLayout.Cinema -> Box(Modifier.fillMaxWidth().weight(1f)) {
                    Poster(Modifier.fillMaxSize(), 2)
                    Column(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Severance", fontSize = 30.sp, fontWeight = FontWeight.Black, color = Color.White)
                        Line(0.5f); Row4(90)
                    }
                }
                com.eoinknd16.nexus.look.TvLayout.Crate -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    repeat(5) { i -> Poster(Modifier.size(200.dp).graphicsLayer { translationY = (i - 2) * 46f * density; rotationX = 28f; scaleX = 0.8f + i * 0.05f }, i) }
                }
                com.eoinknd16.nexus.look.TvLayout.Guide -> repeat(8) { i ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Poster(Modifier.size(40.dp), i)
                        Box(Modifier.weight(1.4f).height(40.dp).clip(r).background(Nx.Panel))
                        Box(Modifier.weight(1f).height(40.dp).clip(r).background(Nx.Panel.copy(alpha = 0.6f)))
                    }
                }
                com.eoinknd16.nexus.look.TvLayout.Coverflow -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    listOf(-2, 2, -1, 1, 0).forEach { i ->
                        Poster(Modifier.width(130.dp).height(195.dp).graphicsLayer {
                            translationX = i * 70f * density; rotationY = -i * 35f; scaleX = 1f - kotlin.math.abs(i) * 0.12f; scaleY = scaleX
                        }, i + 2)
                    }
                }
                com.eoinknd16.nexus.look.TvLayout.Magazine -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Poster(Modifier.weight(2f).height(220.dp), 1)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { Poster(Modifier.fillMaxWidth().height(106.dp), 2); Poster(Modifier.fillMaxWidth().height(106.dp), 3) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(3) { Poster(Modifier.weight(1f).height(130.dp), it) } }
                    Line(0.7f, 12); Line(0.5f)
                }
                com.eoinknd16.nexus.look.TvLayout.Constellation -> Box(Modifier.fillMaxWidth().weight(1f)) {
                    listOf(0.1f to 0.1f, 0.55f to 0.05f, 0.3f to 0.3f, 0.7f to 0.35f, 0.15f to 0.55f, 0.5f to 0.6f, 0.75f to 0.75f, 0.25f to 0.82f).forEachIndexed { i, (x, y) ->
                        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                            Poster(Modifier.padding(start = maxWidth * x, top = maxHeight * y).size(if (i % 3 == 0) 76.dp else 54.dp).clip(CircleShape), i)
                        }
                    }
                }
            }
        }
    }
}
