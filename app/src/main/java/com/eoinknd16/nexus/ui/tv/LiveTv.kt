package com.eoinknd16.nexus.ui.tv

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.eoinknd16.nexus.core.Http
import com.eoinknd16.nexus.media.Iptv
import com.eoinknd16.nexus.media.IptvChannel
import com.eoinknd16.nexus.media.IptvPlaylist
import com.eoinknd16.nexus.media.IptvProgramme
import com.eoinknd16.nexus.ui.EmptyBlock
import com.eoinknd16.nexus.ui.LocalNav
import com.eoinknd16.nexus.ui.Routes
import com.eoinknd16.nexus.ui.ScreenHeader
import com.eoinknd16.nexus.ui.fx.HoloPanel
import com.eoinknd16.nexus.ui.fx.NexusBackdrop
import com.eoinknd16.nexus.ui.fx.NexusButton
import com.eoinknd16.nexus.ui.fx.TvMode
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.theme.Nx
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val LIVE_TAB = "__live"

/** What the live player flicks through: the channels of the group you opened it from. */
object LiveQueue {
    var keys: List<String> = emptyList()
    var start: String? = null
}

private val hm = SimpleDateFormat("HH:mm", Locale.getDefault())
private fun clock(t: Long) = hm.format(Date(t))
private const val MIN_DP = 4f          // guide scale: 4dp per minute, 2h ≈ a phone width
private const val SPAN_H = 24
private const val FAVS = "★ Favourites"
private const val ALL = "All channels"

// ---------------------------------------------------------------- Guide tab

@Composable
fun LiveTvTab() {
    val nav = LocalNav.current
    val st by Iptv.state.collectAsState()
    val lists by Iptv.playlists.collectAsState()
    val favs by Iptv.favourites.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(lists) { Iptv.load() }

    if (lists.isEmpty()) {
        EmptyBlock("No IPTV playlists yet", "Add your M3U link and Nexus turns it into channels with a TV guide.") {
            NexusButton("Add a playlist", icon = Icons.Filled.Add, filled = true) { nav.navigate(Routes.IPTV) }
        }
        return
    }
    if (st.channels.isEmpty()) {
        if (st.loading) EmptyBlock("Loading channels…", "Big playlists can take a moment the first time.")
        else EmptyBlock("No channels", st.error ?: "The playlist loaded but had no channels.") {
            NexusButton("Playlists", icon = Icons.Filled.Settings) { nav.navigate(Routes.IPTV) }
        }
        return
    }

    val groups = remember(st.channels, favs) {
        buildList { if (favs.isNotEmpty()) add(FAVS); add(ALL); addAll(st.channels.map { it.group }.distinct()) }
    }
    var group by rememberSaveable { mutableStateOf(if (favs.isNotEmpty()) FAVS else ALL) }
    if (group !in groups) group = ALL
    val shown = remember(st.channels, group, favs) {
        when (group) { FAVS -> st.channels.filter { it.key in favs }; ALL -> st.channels; else -> st.channels.filter { it.group == group } }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    val windowStart = remember { (System.currentTimeMillis() / 1_800_000L) * 1_800_000L - 1_800_000L }
    val density = LocalDensity.current
    val pxPerMin = with(density) { MIN_DP.dp.toPx() }
    val hScroll = rememberScrollState(((System.currentTimeMillis() - windowStart - 15 * 60_000L) / 60_000f * pxPerMin).toInt().coerceAtLeast(0))
    var focus by remember { mutableStateOf<Pair<IptvChannel, IptvProgramme?>?>(null) }

    fun play(ch: IptvChannel) {
        LiveQueue.keys = shown.map { it.key }; LiveQueue.start = ch.key
        Iptv.lastChannel = ch.key
        nav.navigate(Routes.LIVE)
    }

    Column(Modifier.fillMaxSize()) {
        // Groups
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            groups.forEach { g ->
                val sel = g == group
                Text(g, color = if (sel) Color.White else Nx.Text, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(if (sel) Nx.Cyan else Nx.Deep).clickable { group = g }.padding(horizontal = 14.dp, vertical = 8.dp))
            }
            IconButton({ scope.launch { Iptv.load(force = true) } }) { Icon(Icons.Filled.Refresh, "Reload", tint = if (st.loading) Nx.Amber else Nx.Muted) }
            IconButton({ nav.navigate(Routes.IPTV) }) { Icon(Icons.Filled.Settings, "Playlists", tint = Nx.Muted) }
        }

        // Info panel: the programme you're on, like a TV box guide header.
        val f = focus ?: shown.firstOrNull()?.let { it to Iptv.nowNext(it.key, now).first }
        if (f != null) InfoPanel(f.first, f.second, now, favs, onPlay = { play(f.first) })

        // Time ruler
        Row(Modifier.fillMaxWidth().height(28.dp)) {
            Box(Modifier.width(CH_COL).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                Text(SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(now)), color = Nx.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 16.dp))
            }
            Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(hScroll)) {
                Row {
                    for (i in 0 until SPAN_H * 2) {
                        Box(Modifier.width((30 * MIN_DP).dp).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                            Text(clock(windowStart + i * 1_800_000L), color = Nx.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
            }
        }

        val listState = rememberLazyListState()
        Box(Modifier.fillMaxSize()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(shown, key = { _, c -> c.key }) { _, ch ->
                    GuideRow(ch, st.guide[ch.key].orEmpty(), windowStart, now, hScroll, ch.key in favs,
                        onFocus = { p -> focus = ch to p },
                        onPlay = { play(ch) })
                }
            }
            // "Now" line over the grid
            val nowX = with(density) { ((now - windowStart) / 60_000f * pxPerMin - hScroll.value).toDp() }
            if (nowX > 0.dp) Box(Modifier.padding(start = CH_COL + nowX).width(2.dp).fillMaxHeight().background(Nx.Cyan.copy(alpha = 0.8f)))
        }
    }
}

private val CH_COL = 132.dp
private val ROW_H = 62.dp

@Composable
private fun InfoPanel(ch: IptvChannel, p: IptvProgramme?, now: Long, favs: Set<String>, onPlay: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(listOf(Nx.Cyan.copy(alpha = 0.18f), Nx.Deep.copy(alpha = 0.6f)))).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Logo(ch, 56.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("${ch.number}  ${ch.name}", color = Nx.Muted, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(p?.title ?: "No guide info", color = Nx.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (p != null) {
                Text("${clock(p.start)} – ${clock(p.stop)}" + if (p.category.isNotBlank()) " · ${p.category}" else "", color = Nx.Muted, style = MaterialTheme.typography.labelSmall)
                if (now in p.start until p.stop) Box(Modifier.padding(top = 4.dp).fillMaxWidth(0.6f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxWidth(((now - p.start).toFloat() / (p.stop - p.start)).coerceIn(0f, 1f)).fillMaxHeight().background(Nx.Cyan))
                }
                if (p.desc.isNotBlank()) Text(p.desc, color = Nx.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton({ Iptv.toggleFavourite(ch.key) }) { Icon(if (ch.key in favs) Icons.Filled.Star else Icons.Filled.StarBorder, "Favourite", tint = if (ch.key in favs) Nx.Amber else Nx.Muted) }
            Text("Watch", color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Nx.Cyan).clickable(onClick = onPlay).padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun Logo(ch: IptvChannel, size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(Color(0xFF15151A)), contentAlignment = Alignment.Center) {
        if (ch.logo != null) AsyncImage(ch.logo, ch.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
        else Text(ch.name.take(3).uppercase(), color = Nx.Muted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

@Composable
private fun GuideRow(
    ch: IptvChannel, progs: List<IptvProgramme>, windowStart: Long, now: Long, hScroll: ScrollState, fav: Boolean,
    onFocus: (IptvProgramme?) -> Unit, onPlay: () -> Unit,
) {
    val windowEnd = windowStart + SPAN_H * 3_600_000L
    Row(Modifier.fillMaxWidth().height(ROW_H).padding(vertical = 2.dp)) {
        var chFocused by remember { mutableStateOf(false) }
        Row(
            Modifier.width(CH_COL).fillMaxHeight().padding(start = 8.dp, end = 4.dp).clip(RoundedCornerShape(10.dp))
                .background(if (chFocused) Nx.Cyan.copy(alpha = 0.35f) else Nx.Deep.copy(alpha = 0.85f))
                .onFocusChanged { chFocused = it.isFocused; if (it.isFocused) onFocus(Iptv.nowNext(ch.key, now).first) }
                .clickable(onClick = onPlay).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Logo(ch, 40.dp)
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text((if (fav) "★ " else "") + ch.number, color = if (fav) Nx.Amber else Nx.Muted, fontSize = 11.sp, maxLines = 1)
                Text(ch.name, color = Nx.Text, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 13.sp)
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(hScroll)) {
            Row(Modifier.fillMaxHeight()) {
                val visible = progs.filter { it.stop > windowStart && it.start < windowEnd }
                if (visible.isEmpty()) {
                    GuideCell(ch.name, null, (SPAN_H * 60 * MIN_DP).dp, live = true, onFocus = { onFocus(null) }, onClick = onPlay)
                } else {
                    var cursor = windowStart
                    visible.forEach { p ->
                        val s = maxOf(p.start, windowStart)
                        if (s > cursor) Spacer(Modifier.width(((s - cursor) / 60_000f * MIN_DP).dp))
                        val e = minOf(p.stop, windowEnd)
                        val w = ((e - s) / 60_000f * MIN_DP).dp
                        val live = now in p.start until p.stop
                        GuideCell(p.title, if (live) ((now - p.start).toFloat() / (p.stop - p.start)) else null, w, live, onFocus = { onFocus(p) }, onClick = { if (live || p.start < now) onPlay() else onFocus(p) })
                        cursor = e
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideCell(title: String, progress: Float?, width: androidx.compose.ui.unit.Dp, live: Boolean, onFocus: () -> Unit, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier.width(width).fillMaxHeight().padding(horizontal = 1.dp).clip(RoundedCornerShape(8.dp))
            .background(when { focused -> Nx.Cyan.copy(alpha = 0.45f); live -> Nx.Cyan.copy(alpha = 0.16f); else -> Color(0xFF16161C).copy(alpha = 0.9f) })
            .then(if (focused) Modifier.border(2.dp, Nx.Cyan, RoundedCornerShape(8.dp)) else Modifier)
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() }
            .clickable { onFocus(); onClick() }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(title, color = if (live) Nx.Text else Nx.Text.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = if (live) FontWeight.SemiBold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 14.sp)
        if (progress != null) Box(Modifier.align(Alignment.BottomStart).padding(bottom = 4.dp).fillMaxWidth(progress.coerceIn(0f, 1f)).height(2.dp).background(Nx.Cyan))
    }
}

// ---------------------------------------------------------------- Playlists

@Composable
fun IptvSetupScreen() {
    val nav = LocalNav.current
    val lists by Iptv.playlists.collectAsState()
    val enabled by Iptv.enabled.collectAsState()
    val st by Iptv.state.collectAsState()
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<IptvPlaylist?>(null) }
    var adding by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf<IptvPlaylist?>(null) }
    val context = LocalContext.current
    LaunchedEffect(Unit) { com.eoinknd16.nexus.support.PairedTvs.init(context.applicationContext) }
    val paired by com.eoinknd16.nexus.support.PairedTvs.list.collectAsState()
    val samsungTvs = paired.filter { it.platform.contains("Samsung", true) }

    NexusBackdrop(intensity = 0.35f) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            ScreenHeader("Live TV (IPTV)", "Your own M3U playlists")
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                HoloPanel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Show Live TV in Movies & TV", color = Nx.Text, style = MaterialTheme.typography.titleSmall)
                            Text("Adds a Live TV tab with channels and a TV guide.", color = Nx.Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(enabled, { Iptv.setEnabled(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Nx.Cyan))
                    }
                }
                Text(
                    when {
                        st.loading -> "Loading…"
                        st.channels.isNotEmpty() -> "${st.channels.size} channels · guide for ${st.guide.size}" + (st.error?.let { " · $it" } ?: "")
                        st.error != null -> st.error!!
                        else -> "Add an M3U link from your IPTV provider. A guide (XMLTV/EPG) link is optional; many playlists include one."
                    },
                    color = if (st.error != null && st.channels.isEmpty()) Nx.Danger else Nx.Muted, style = MaterialTheme.typography.bodySmall,
                )
                lists.forEach { p ->
                    HoloPanel(Modifier.fillMaxWidth().nexusPress({ editing = p })) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.name, color = Nx.Text, style = MaterialTheme.typography.titleSmall)
                                Text(p.url, color = Nx.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (p.epg.isBlank()) "Guide: from playlist" else "Guide: ${p.epg}", color = Nx.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    when { p.groups == null && p.hidden.isEmpty() -> "Bringing in every channel"; p.groups != null -> "${p.groups.size} groups chosen" + if (p.hidden.isNotEmpty()) " · ${p.hidden.size} channels left out" else ""; else -> "${p.hidden.size} channels left out" },
                                    color = Nx.Cyan, style = MaterialTheme.typography.labelSmall,
                                )
                            }
                            IconButton({ Iptv.remove(p.id); scope.launch { Iptv.load() } }) { Icon(Icons.Filled.Delete, "Remove", tint = Nx.Danger) }
                        }
                        NexusButton("Choose channels", icon = Icons.AutoMirrored.Filled.List, modifier = Modifier.padding(top = 8.dp)) { picking = p }
                        val tvs = samsungTvs
                        if (tvs.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                            tvs.forEach { tv ->
                                NexusButton("Send to ${tv.name}", accent = Nx.Lime) {
                                    scope.launch {
                                        sent = runCatching { com.eoinknd16.nexus.support.PairedTvs.send(tv, "iptvAdd", buildMap {
                                            put("name", p.name); put("url", p.url); put("epg", p.epg)
                                            p.groups?.let { put("groups", org.json.JSONArray(it.toList()).toString()) }
                                            if (p.hidden.isNotEmpty()) put("hidden", org.json.JSONArray(p.hidden.toList()).toString())
                                        }); "Sent to ${tv.name}. It appears in its Live TV tab." }
                                            .getOrElse { "Couldn't send: ${it.message}" }
                                    }
                                }
                            }
                        }
                    }
                }
                sent?.let { Text(it, color = Nx.Lime, style = MaterialTheme.typography.labelMedium) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexusButton("Add playlist", icon = Icons.Filled.Add, filled = true) { adding = true }
                    if (lists.isNotEmpty()) NexusButton("Reload now", icon = Icons.Filled.Refresh) { scope.launch { Iptv.load(force = true) } }
                }
                if (lists.isNotEmpty()) NexusButton("Open Live TV", accent = Nx.Lime) { Iptv.setEnabled(true); nav.navigate(Routes.TV) }
            }
        }
    }
    picking?.let { pk -> PlaylistPicker(pk, onDismiss = { picking = null }) { np -> Iptv.update(np); picking = null; scope.launch { Iptv.load() } } }
    if (adding || editing != null) PlaylistDialog(editing, onDismiss = { adding = false; editing = null }) { name, url, epg ->
        val e = editing
        if (e == null) Iptv.add(name, url, epg) else Iptv.update(e.copy(name = name.ifBlank { e.name }, url = url, epg = epg))
        adding = false; editing = null
        scope.launch { Iptv.load(force = true) }
    }
}

@Composable
private fun PlaylistDialog(p: IptvPlaylist?, onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf(p?.name ?: "") }
    var url by remember { mutableStateOf(p?.url ?: "") }
    var epg by remember { mutableStateOf(p?.epg ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (p == null) "Add playlist" else "Edit playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(url, { url = it }, label = { Text("M3U link") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                OutlinedTextField(epg, { epg = it }, label = { Text("Guide (XMLTV) link, optional") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            }
        },
        confirmButton = { TextButton({ onSave(name, url, epg) }, enabled = url.startsWith("http")) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------- Live player

@OptIn(UnstableApi::class)
@Composable
fun LivePlayerScreen() {
    val nav = LocalNav.current
    val context = LocalContext.current
    val st by Iptv.state.collectAsState()
    val favs by Iptv.favourites.collectAsState()
    val byKey = remember(st.channels) { st.channels.associateBy { it.key } }
    val queue = remember(st.channels) { LiveQueue.keys.mapNotNull { byKey[it] }.ifEmpty { st.channels } }
    var index by remember(queue) { mutableIntStateOf(queue.indexOfFirst { it.key == (LiveQueue.start ?: Iptv.lastChannel) }.coerceAtLeast(0)) }
    val ch = queue.getOrNull(index)
    var previous by remember { mutableStateOf<Int?>(null) }
    var banner by remember { mutableIntStateOf(0) }       // bump to show the banner
    var bannerOn by remember { mutableStateOf(true) }
    var listOpen by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var buffering by remember { mutableStateOf(true) }
    var digits by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { while (true) { delay(20_000); now = System.currentTimeMillis() } }
    LiveImmersive()

    val player = remember {
        ExoPlayer.Builder(context).build().apply { playWhenReady = true }
    }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlayerError(e: PlaybackException) { error = e.errorCodeName.removePrefix("ERROR_CODE_").replace('_', ' ').lowercase() }
            override fun onPlaybackStateChanged(s: Int) { buffering = s == Player.STATE_BUFFERING; if (s == Player.STATE_READY) error = null }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }
    LaunchedEffect(ch?.key) {
        val c = ch ?: return@LaunchedEffect
        error = null; buffering = true
        Iptv.lastChannel = c.key
        val http = OkHttpDataSource.Factory(Http.client)
            .setUserAgent(c.userAgent ?: "Mozilla/5.0 (Linux; Android) Nexus IPTV")
            .setDefaultRequestProperties(c.referrer?.let { mapOf("Referer" to it) } ?: emptyMap())
        val item = MediaItem.Builder().setUri(c.url).apply {
            val path = c.url.substringBefore('?').lowercase()
            if (path.endsWith(".m3u8") || path.contains("/hls/") || path.endsWith(".m3u")) setMimeType(MimeTypes.APPLICATION_M3U8)
            setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(8_000).build())
        }.build()
        player.setMediaSource(DefaultMediaSourceFactory(http).createMediaSource(item))
        player.prepare(); player.play()
        banner++
    }
    LaunchedEffect(banner) { bannerOn = true; delay(5_000); if (!listOpen) bannerOn = false }
    LaunchedEffect(digits) {
        if (digits.isEmpty()) return@LaunchedEffect
        delay(1_500)
        val n = digits.toIntOrNull(); digits = ""
        val i = queue.indexOfFirst { it.number == n }
        if (i >= 0) { previous = index; index = i }
    }
    fun step(d: Int) { if (queue.isNotEmpty()) { previous = index; index = (index + d + queue.size) % queue.size } }

    androidx.activity.compose.BackHandler(listOpen) { listOpen = false }
    val focus = remember { FocusRequester() }
    LaunchedEffect(listOpen) { if (!listOpen) runCatching { focus.requestFocus() } }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(focus).focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                val k = e.key
                if (listOpen) {
                    if (k == Key.Back || k == Key.DirectionRight || k == Key.Escape) { listOpen = false; true } else false
                } else when (k) {
                    Key.DirectionUp, Key.ChannelUp, Key.PageUp -> { step(1); true }
                    Key.DirectionDown, Key.ChannelDown, Key.PageDown -> { step(-1); true }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.DirectionLeft, Key.Menu -> { listOpen = true; banner++; true }
                    Key.DirectionRight, Key.Info -> { banner++; true }
                    Key.LastChannel -> { previous?.let { p -> previous = index; index = p }; true }
                    else -> {
                        val d = when (k) { Key.Zero, Key.NumPad0 -> 0; Key.One, Key.NumPad1 -> 1; Key.Two, Key.NumPad2 -> 2; Key.Three, Key.NumPad3 -> 3; Key.Four, Key.NumPad4 -> 4; Key.Five, Key.NumPad5 -> 5; Key.Six, Key.NumPad6 -> 6; Key.Seven, Key.NumPad7 -> 7; Key.Eight, Key.NumPad8 -> 8; Key.Nine, Key.NumPad9 -> 9; else -> -1 }
                        if (d >= 0) { digits = (digits + d).takeLast(4); true } else false
                    }
                }
            }
            .pointerInput(queue.size) {
                var total = 0f
                detectVerticalDragGestures(onDragEnd = { if (total < -80) step(1) else if (total > 80) step(-1); total = 0f }) { _, d -> total += d }
            }
            .pointerInput(Unit) { detectTapGestures(onTap = { if (listOpen) listOpen = false else if (bannerOn) bannerOn = false else banner++ }, onDoubleTap = { listOpen = true }) },
    ) {
        AndroidView(
            factory = { ctx -> PlayerView(ctx).apply { useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT; keepScreenOn = true; this.player = player } },
            modifier = Modifier.fillMaxSize(),
        )
        if (buffering && error == null) Text("Tuning…", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.align(Alignment.Center))
        if (error != null) Column(Modifier.align(Alignment.Center).clip(RoundedCornerShape(16.dp)).background(Color(0xCC000000)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Channel not available", color = Color.White, fontWeight = FontWeight.Bold)
            Text(error!!, color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall)
            Text(if (TvMode.enabled) "Channel up / down to change" else "Swipe up or down to change channel", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall)
        }
        if (digits.isNotEmpty()) Text(digits, color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.TopEnd).padding(32.dp))

        // Top bar (touch): back, list, favourite
        AnimatedVisibility(bannerOn && !TvMode.enabled, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopStart)) {
            Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xAA000000), Color.Transparent))).statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Spacer(Modifier.weight(1f))
                if (ch != null) IconButton({ Iptv.toggleFavourite(ch.key) }) { Icon(if (ch.key in favs) Icons.Filled.Star else Icons.Filled.StarBorder, "Favourite", tint = if (ch.key in favs) Nx.Amber else Color.White) }
                IconButton({ listOpen = true }) { Icon(Icons.AutoMirrored.Filled.List, "Channels", tint = Color.White) }
            }
        }

        // TV-box banner
        AnimatedVisibility(bannerOn && ch != null, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            if (ch != null) Banner(ch, now, ch.key in favs)
        }

        // Channel list
        AnimatedVisibility(listOpen, enter = slideInHorizontally { -it } + fadeIn(), exit = slideOutHorizontally { -it } + fadeOut(), modifier = Modifier.align(Alignment.CenterStart)) {
            ChannelList(queue, index, now, favs) { i -> previous = index; index = i; listOpen = false }
        }
    }
}

@Composable
private fun Banner(ch: IptvChannel, now: Long, fav: Boolean) {
    val (cur, next) = Iptv.nowNext(ch.key, now)
    Row(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)))).navigationBarsPadding()
            .padding(start = 28.dp, end = 28.dp, top = 40.dp, bottom = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${ch.number}", color = Nx.Cyan, fontSize = 40.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.width(16.dp))
        Logo(ch, 64.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text((if (fav) "★ " else "") + ch.name + "  ·  " + ch.group, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(cur?.title ?: "Live", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (cur != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(clock(cur.start), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                    Box(Modifier.padding(horizontal = 8.dp).weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x44FFFFFF))) {
                        Box(Modifier.fillMaxWidth(((now - cur.start).toFloat() / (cur.stop - cur.start)).coerceIn(0f, 1f)).fillMaxHeight().background(Nx.Cyan))
                    }
                    Text(clock(cur.stop), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                }
            }
            if (next != null) Text("Next  ${clock(next.start)}  ${next.title}", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        Text(clock(now), color = Color.White, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun ChannelList(queue: List<IptvChannel>, index: Int, now: Long, favs: Set<String>, onPick: (Int) -> Unit) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (index - 3).coerceAtLeast(0))
    val current = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { current.requestFocus() } }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxHeight().width(360.dp).background(Brush.horizontalGradient(listOf(Color(0xF00A0A0E), Color(0xCC0A0A0E)))).statusBarsPadding().navigationBarsPadding(),
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        itemsIndexed(queue, key = { _, c -> c.key }) { i, c ->
            var f by remember { mutableStateOf(false) }
            val cur = Iptv.nowNext(c.key, now).first
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp).clip(RoundedCornerShape(10.dp))
                    .background(when { f -> Nx.Cyan.copy(alpha = 0.45f); i == index -> Nx.Cyan.copy(alpha = 0.18f); else -> Color.Transparent })
                    .then(if (i == index) Modifier.focusRequester(current) else Modifier)
                    .onFocusChanged { f = it.isFocused }
                    .clickable { onPick(i) }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${c.number}", color = Nx.Muted, fontSize = 13.sp, modifier = Modifier.width(40.dp))
                Logo(c, 36.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text((if (c.key in favs) "★ " else "") + c.name, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (cur != null) Text(cur.title, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun LiveImmersive() {
    val activity = LocalContext.current.let { var c: Context? = it; while (c is ContextWrapper && c !is Activity) c = c.baseContext; c as? Activity } ?: return
    DisposableEffect(activity) {
        val previous = activity.requestedOrientation
        if (!TvMode.enabled) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()); activity.requestedOrientation = previous }
    }
}

// ---------------------------------------------------------------- Choosing what to bring in

/** Pick which groups, and which channels inside them, a playlist brings into Nexus. */
@Composable
fun PlaylistPicker(p: IptvPlaylist, onDismiss: () -> Unit, onSave: (IptvPlaylist) -> Unit) {
    var all by remember { mutableStateOf<List<IptvChannel>?>(null) }
    LaunchedEffect(p.id) { all = Iptv.allChannels(p) }
    // null = every group
    var groups by remember { mutableStateOf(p.groups) }
    var hidden by remember { mutableStateOf(p.hidden) }
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(setOf<String>()) }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF0B0D14)).statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Cancel", tint = Nx.Cyan) }
                Column(Modifier.weight(1f)) {
                    Text("Choose channels", color = Nx.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val list = all
                    if (list != null) {
                        val kept = list.count { (groups == null || it.group in groups!!) && it.pick !in hidden }
                        Text("$kept of ${list.size} channels · ${p.name}", color = Nx.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Text("Save", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Nx.Cyan)
                    .clickable { onSave(p.copy(groups = groups, hidden = hidden)) }.padding(horizontal = 16.dp, vertical = 8.dp))
                Spacer(Modifier.width(8.dp))
            }
            val list = all
            if (list == null) { Text("Loading the playlist…", color = Nx.Muted, modifier = Modifier.padding(20.dp)); return@Column }
            if (list.isEmpty()) { Text("Couldn't read this playlist. Check the link and try again.", color = Nx.Danger, modifier = Modifier.padding(20.dp)); return@Column }
            val byGroup = remember(list) { list.groupBy { it.group } }
            val names = remember(byGroup) { byGroup.keys.sortedBy { it.lowercase() } }
            OutlinedTextField(query, { query = it }, placeholder = { Text("Search groups or channels") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton({ groups = null; hidden = emptySet() }) { Text("Everything") }
                TextButton({ groups = emptySet(); hidden = emptySet() }) { Text("Nothing") }
                Spacer(Modifier.weight(1f))
                Text("${names.size} groups", color = Nx.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterVertically))
            }
            val q = query.trim().lowercase()
            val shownGroups = remember(q, names) {
                if (q.isEmpty()) names else names.filter { g -> g.lowercase().contains(q) || byGroup[g]!!.any { it.name.lowercase().contains(q) } }
            }
            fun groupOn(g: String) = groups == null || g in groups!!
            fun setGroup(g: String, on: Boolean) {
                val cur = groups ?: names.toSet()
                groups = if (on) cur + g else cur - g
                hidden = hidden.filterNot { it.startsWith(g + "\u0001") }.toSet()
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                shownGroups.forEach { g ->
                    val chans = byGroup[g]!!
                    val on = groupOn(g)
                    val keptHere = if (on) chans.count { it.pick !in hidden } else 0
                    item(key = "g:$g") {
                        Row(Modifier.fillMaxWidth().clickable { open = if (g in open) open - g else open + g }.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.TriStateCheckbox(
                                state = when { keptHere == 0 -> androidx.compose.ui.state.ToggleableState.Off; keptHere == chans.size -> androidx.compose.ui.state.ToggleableState.On; else -> androidx.compose.ui.state.ToggleableState.Indeterminate },
                                onClick = { setGroup(g, keptHere != chans.size) },
                                colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = Nx.Cyan),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(g, color = Nx.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("$keptHere of ${chans.size}", color = Nx.Muted, style = MaterialTheme.typography.labelSmall)
                            }
                            Text(if (g in open || q.isNotEmpty()) "▾" else "▸", color = Nx.Muted, modifier = Modifier.padding(8.dp))
                        }
                    }
                    if (g in open || q.isNotEmpty()) {
                        val visible = if (q.isEmpty() || g.lowercase().contains(q)) chans else chans.filter { it.name.lowercase().contains(q) }
                        items(visible.size, key = { "c:$g:${visible[it].key}" }) { i ->
                            val ch = visible[i]
                            val chOn = on && ch.pick !in hidden
                            Row(Modifier.fillMaxWidth().padding(start = 44.dp, end = 12.dp).clickable {
                                if (!on) {
                                    // Turning on one channel of an unchosen group brings in just that channel.
                                    groups = (groups ?: names.toSet()) + g
                                    hidden = hidden + chans.filter { it.pick != ch.pick }.map { it.pick }
                                } else hidden = if (chOn) hidden + ch.pick else hidden - ch.pick
                            }, verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.Checkbox(chOn, null, colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = Nx.Cyan))
                                Logo(ch, 28.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(ch.name, color = if (chOn) Nx.Text else Nx.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
