package com.eoinknd16.nexus.ui.tv

import com.eoinknd16.nexus.ui.kitPanel
import com.eoinknd16.nexus.ui.kitShape

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.eoinknd16.nexus.media.CatalogType
import com.eoinknd16.nexus.media.Episode
import kotlinx.coroutines.launch
import com.eoinknd16.nexus.media.StreamOption
import com.eoinknd16.nexus.media.StreamSource
import com.eoinknd16.nexus.media.WatchProgress
import com.eoinknd16.nexus.ui.EmptyBlock
import com.eoinknd16.nexus.ui.LoadingBlock
import com.eoinknd16.nexus.ui.LocalNav
import com.eoinknd16.nexus.ui.Routes
import com.eoinknd16.nexus.ui.ScreenHeader
import com.eoinknd16.nexus.ui.appContainer
import com.eoinknd16.nexus.ui.fx.GlowProgress
import com.eoinknd16.nexus.ui.fx.HudLabel
import com.eoinknd16.nexus.ui.fx.NexusBackdrop
import com.eoinknd16.nexus.ui.fx.NexusButton
import com.eoinknd16.nexus.ui.fx.holoPanel
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.nexusViewModel
import com.eoinknd16.nexus.ui.fx.nexusShape
import com.eoinknd16.nexus.ui.theme.Nx
import com.eoinknd16.nexus.ui.theme.hud

@Composable
fun DetailScreen(type: CatalogType, id: String) {
    val vm = nexusViewModel(key = "detail:$type:$id") { DetailViewModel(it, type, id) }
    val playback = appContainer().playback
    val nav = LocalNav.current
    val state by vm.state.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val watchedIds by com.eoinknd16.nexus.media.Watched.ids.collectAsStateWithLifecycle()
    // Long-press an episode: its info card, with Play and Sources.
    var infoEp by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Episode?>(null) }
    val inLibrary by vm.inLibrary.collectAsStateWithLifecycle()
    val pcLinked by vm.pcPaired.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { com.eoinknd16.nexus.support.PairedTvs.init(ctx.applicationContext) }
    val pairedTvs by com.eoinknd16.nexus.support.PairedTvs.list.collectAsStateWithLifecycle()
    // "TV" sends to the living-room PC and/or Nexus on a paired Samsung / Fire TV.
    val pcPaired = pcLinked || pairedTvs.isNotEmpty()
    var castPick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Pair<Episode?, StreamOption?>?>(null) }
    val container = appContainer()
    val castScope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(Unit) { com.eoinknd16.nexus.support.Screens.init(ctx.applicationContext) }
    fun castTo(screen: com.eoinknd16.nexus.support.Screen, ep: Episode?, s: StreamOption?) {
        com.eoinknd16.nexus.support.Screens.usedLast(screen)
        // The mini player follows it from here (pause / skip without opening the remote).
        state.meta?.let { m -> com.eoinknd16.nexus.support.CastSession.start(screen, m.item.name + (ep?.let { e -> " · S${e.season}E${e.episode}" } ?: ""), m.item.poster) }
        when (screen) {
            is com.eoinknd16.nexus.support.Screen.Tv -> vm.sendToNexusTv(screen.tv, ep, s)
            is com.eoinknd16.nexus.support.Screen.Pc -> castScope.launch { container.pc.switchTo(screen.cfg.key); vm.sendToTv(ep, s) }
        }
    }
    // "TV": one screen goes straight there; several open "Play on…" with the one in use first.
    val cast: (Episode?, StreamOption?) -> Unit = { ep, s ->
        val screens = com.eoinknd16.nexus.support.Screens.all(container)
        if (screens.size == 1) castTo(screens[0], ep, s) else castPick = ep to s
    }

    val startPlayer: (com.eoinknd16.nexus.media.PlaybackRequest) -> Unit = { req ->
        playback.start(req)
        nav.navigate(Routes.PLAYER)
    }
    infoEp?.let { ep ->
        EpisodeInfo(
            ep = ep, show = state.meta?.item?.name.orEmpty(), watched = ep.id in watchedIds,
            progress = progress?.takeIf { it.episodeId == ep.id },
            onDismiss = { infoEp = null },
            onPlay = { infoEp = null; if (com.eoinknd16.nexus.look.LookState.look.tv.autoPlayTopSource) vm.play(ep, startPlayer) else vm.openSources(ep) },
            onSources = { infoEp = null; vm.openSources(ep) },
            onToggleWatched = { if (ep.id in watchedIds) com.eoinknd16.nexus.media.Watched.unmark(ep.id) else com.eoinknd16.nexus.media.Watched.mark(ep.id) },
        )
    }
    // "Play the next episode of X" from search / Ask Nexus: start as soon as the title loads.
    // Ticks from the Stremio account (watched on Stremio or another Nexus).
    val watchedScope = appContainer()
    androidx.compose.runtime.LaunchedEffect(state.meta?.item?.id) {
        val m = state.meta ?: return@LaunchedEffect
        watchedScope.media.syncWatched(type, id, m.episodes)
    }
    androidx.compose.runtime.LaunchedEffect(state.meta) {
        val meta = state.meta ?: return@LaunchedEffect
        val req = AutoPlay.consume(type, id) ?: return@LaunchedEffect
        val ep = if (meta.episodes.isNotEmpty()) vm.nextEpisode() else null
        if (req.onTv) vm.sendToTv(ep) else vm.play(ep, startPlayer)
    }

    NexusBackdrop(intensity = 0.4f) {
        val meta = state.meta
        if (meta != null) {
            // Blurred-feeling backdrop: the title's own art, heavily darkened.
            AsyncImage(
                model = meta.item.background ?: meta.item.poster, contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(440.dp),
            )
            Box(
                Modifier.fillMaxWidth().height(440.dp).background(
                    Brush.verticalGradient(0f to Color(0x6605070D), 0.45f to Color(0x2205070D), 0.8f to Color(0xDD05070D), 1f to Nx.Void),
                ),
            )
        }
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            ScreenHeader(if (meta == null) "Loading…" else "")
            when {
                state.loading -> LoadingBlock("Pulling metadata…")
                meta == null -> EmptyBlock(state.error ?: "Not found", null) { NexusButton("Retry") { vm.load() } }
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
                    // Anything with an episode list behaves like a series (anime, channels...), whatever its type.
                    val episodic = meta.episodes.isNotEmpty()
                    val autoPlay = com.eoinknd16.nexus.look.LookState.look.tv.autoPlayTopSource
                    item { Header(meta, progress) }
                    item {
                        Actions(
                            isSeries = episodic,
                            resumeLabel = resumeLabel(episodic, progress, vm.nextEpisode()),
                            inLibrary = inLibrary,
                            pcPaired = pcPaired && (type == CatalogType.movie || type == CatalogType.series),
                            busy = state.busy,
                            onPlay = {
                                val ep = if (episodic) vm.nextEpisode() else null
                                if (autoPlay) vm.play(ep, startPlayer) else vm.openSources(ep)
                            },
                            onSources = { vm.openSources(if (episodic) vm.nextEpisode() else null) },
                            onLibrary = vm::toggleLibrary,
                            onCast = { cast(if (episodic) vm.nextEpisode() else null, null) },
                        )
                    }
                    if (episodic) {
                        val seasons = meta.episodes.map { it.season }.distinct().sortedBy { com.eoinknd16.nexus.media.seasonSortKey(it) }
                        item {
                            Column {
                                Box(Modifier.padding(horizontal = 18.dp)) { com.eoinknd16.nexus.ui.KitSection("Episodes") }
                                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(seasons) { s ->
                                        com.eoinknd16.nexus.ui.KitChip(if (s == 0) "Specials" else "Season $s", s == state.season) { vm.selectSeason(s) }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                        items(meta.episodes.filter { it.season == state.season }, key = { it.id }) { ep ->
                            EpisodeRow(
                                ep = ep,
                                watched = ep.id in watchedIds,
                                progress = progress?.takeIf { it.episodeId == ep.id },
                                onPlay = { if (autoPlay) vm.play(ep, startPlayer) else vm.openSources(ep) },
                                onSources = { infoEp = ep },
                            )
                        }
                    }
                }
            }
        }

        // Status line ("Finding streams…", errors, "Playing on TV").
        AnimatedVisibility(
            visible = state.message != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
        ) {
            Text(
                hud(state.message ?: ""),
                style = MaterialTheme.typography.labelMedium, color = Nx.Text,
                modifier = Modifier.kitPanel().padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }

    state.sheet?.let { sheet ->
        SourcesBottomSheet(
            sheet = sheet,
            pcPaired = pcPaired,
            onDismiss = vm::closeSources,
            onPlay = { s -> vm.playFromSheet(s)?.let(startPlayer) },
            onCast = { s -> vm.closeSources(); cast(sheet.episode, s) },
        )
    }

    castPick?.let { (ep, s) ->
        val container2 = appContainer()
        var ranked by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<List<Pair<com.eoinknd16.nexus.support.Screen, com.eoinknd16.nexus.support.ScreenState>>?>(null) }
        androidx.compose.runtime.LaunchedEffect(Unit) { ranked = com.eoinknd16.nexus.support.Screens.ranked(container2) }
        val list = ranked ?: com.eoinknd16.nexus.support.Screens.all(container2).map { it to null }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { castPick = null },
            title = { Text("Play on…") },
            text = {
                Column {
                    if (ranked == null) Text("Checking which screen is in use…", color = Nx.Muted, style = MaterialTheme.typography.labelSmall)
                    list.forEachIndexed { i, (scr, st) ->
                        val sub = when { st == null -> scr.kind; st.playing -> "${scr.kind} · playing ${st.title}"; st.online -> "${scr.kind} · on"; else -> "${scr.kind} · off / Nexus closed" }
                        Column(Modifier.fillMaxWidth().nexusPress({ castPick = null; castTo(scr, ep, s) }).padding(12.dp)) {
                            Text(scr.name + if (i == 0 && st?.online == true) "  · in use" else "", color = if (st?.online == false) Nx.Muted else Nx.Text, style = MaterialTheme.typography.titleMedium)
                            Text(sub, color = Nx.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
            },
            confirmButton = { androidx.compose.material3.TextButton({ castPick = null }) { Text("Cancel") } },
        )
    }
}

private fun resumeLabel(episodic: Boolean, p: WatchProgress?, next: Episode?): String = when {
    !episodic -> if (p?.isResumable == true) "Resume" else "Play"
    next == null -> "Play"
    p?.episodeId == next.id && p.isResumable -> "Resume S${next.season}E${next.episode}"
    else -> "Play S${next.season}E${next.episode}"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(meta: com.eoinknd16.nexus.media.MetaDetail, progress: WatchProgress?) = Column {
    Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 170.dp)) {
        Text(meta.item.name, color = Nx.Text, fontSize = 34.sp, lineHeight = 36.sp, fontWeight = FontWeight.Black, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            meta.item.imdbRating?.let { Text("★ $it", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nx.Amber) }
            listOfNotNull(meta.item.year, meta.runtime, meta.item.genres.take(3).joinToString(" · ").ifBlank { null })
                .forEach { Text(it, fontSize = 13.sp, color = Nx.Text.copy(alpha = 0.75f)) }
            // Full release date, and a tick once you've finished it (movies).
            if (meta.episodes.isEmpty()) airDate(meta.released)?.let { (label, future) -> Text(label.replace("Aired", "Released").replace("Airs", "Out"), fontSize = 13.sp, color = if (future) Nx.Amber else Nx.Muted) }
            val w by com.eoinknd16.nexus.media.Watched.ids.collectAsStateWithLifecycle()
            if (meta.episodes.isEmpty() && meta.item.id in w) Text("✓ Watched", fontSize = 13.sp, color = Nx.Lime)
        }
        if (progress?.isResumable == true && meta.episodes.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            GlowProgress(progress.fraction, Modifier.fillMaxWidth())
        }
        if (meta.director.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Directed by ${meta.director.joinToString(", ")}", fontSize = 12.sp, color = Nx.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Spacer(Modifier.height(4.dp))
    meta.item.description?.let {
        Text(it, fontSize = 14.sp, lineHeight = 20.sp, color = Nx.Text.copy(alpha = 0.82f), modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
    }
    if (meta.cast.isNotEmpty()) {
        Text(
            "Starring ${meta.cast.take(5).joinToString(", ")}",
            fontSize = 12.sp, color = Nx.Muted,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(
    isSeries: Boolean,
    resumeLabel: String,
    inLibrary: Boolean,
    pcPaired: Boolean,
    busy: Boolean,
    onPlay: () -> Unit,
    onSources: () -> Unit,
    onLibrary: () -> Unit,
    onCast: () -> Unit,
) = Column {
    FlowRow(
        Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        com.eoinknd16.nexus.ui.KitButton(if (busy) "Finding…" else resumeLabel, icon = Icons.Filled.PlayArrow, primary = true) { if (!busy) onPlay() }
        com.eoinknd16.nexus.ui.KitIconButton(Icons.AutoMirrored.Filled.FormatListBulleted, "Sources", onClick = onSources)
        if (pcPaired) com.eoinknd16.nexus.ui.KitIconButton(Icons.Filled.Cast, "Play on TV") { if (!busy) onCast() }
        com.eoinknd16.nexus.ui.KitIconButton(if (inLibrary) Icons.Filled.Check else Icons.Filled.Add, if (inLibrary) "Saved" else "Library", accent = inLibrary, onClick = onLibrary)
    }
    if (isSeries) Spacer(Modifier.height(4.dp))
}

@Composable
private fun SeasonChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = kitShape(0.43f)
    Text(
        hud(label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
        color = if (selected) Nx.Void else Nx.Cyan,
        modifier = Modifier.nexusPress(onClick).clip(shape)
            .background(if (selected) Nx.Cyan else Nx.Cyan.copy(alpha = 0.08f))
            .border(1.dp, Nx.CyanDim, shape).padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
private fun EpisodeRow(ep: Episode, watched: Boolean, progress: WatchProgress?, onPlay: () -> Unit, onSources: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(com.eoinknd16.nexus.ui.Kit.CardShape).nexusPress(onPlay, onLongClick = onSources).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(132.dp).aspectRatio(16f / 9f).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(Nx.Deep)) {
            AsyncImage(ep.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            if (progress != null && !watched) GlowProgress(progress.fraction, Modifier.fillMaxWidth().align(Alignment.BottomCenter))
            if (watched) WatchedTick(Modifier.align(Alignment.TopEnd).padding(4.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${ep.episode}. ${ep.name}", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Nx.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (watched) Text("✓ Watched", fontSize = 11.sp, color = Nx.Lime, maxLines = 1)
            airDate(ep.released)?.let { (label, future) ->
                Text(label, style = MaterialTheme.typography.bodySmall, color = if (future) Nx.Amber else Nx.Muted, maxLines = 1, softWrap = false)
            }
            ep.overview?.let { Text(it, fontSize = 12.sp, lineHeight = 16.sp, color = Nx.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourcesBottomSheet(
    sheet: SourcesSheet,
    pcPaired: Boolean,
    onDismiss: () -> Unit,
    onPlay: (StreamOption) -> Unit,
    onCast: (StreamOption) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF121218),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Text(
                sheet.episode?.let { "Sources · S${it.season} E${it.episode}" } ?: "Sources",
                color = Nx.Text, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            )
            val result = sheet.result
            when {
                sheet.loading -> LoadingBlock("Finding streams…")
                result == null || result.streams.isEmpty() ->
                    EmptyBlock(DetailViewModel.describeFailure(result ?: com.eoinknd16.nexus.media.StreamResult(emptyList(), true, emptyList(), null)))
                else -> {
                    result.torrentUnavailableReason?.let {
                        Text("⚠ $it", style = MaterialTheme.typography.labelSmall, color = Nx.Amber, modifier = Modifier.padding(horizontal = 16.dp))
                    }
                    if (result.addonErrors.isNotEmpty()) {
                        Text(
                            "Failed: ${result.addonErrors.joinToString("; ")}",
                            style = MaterialTheme.typography.labelSmall, color = Nx.Danger,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    LazyColumn(Modifier.fillMaxWidth().height(480.dp)) {
                        items(result.streams) { s -> StreamRow(s, pcPaired, { onPlay(s) }, { onCast(s) }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamRow(s: StreamOption, pcPaired: Boolean, onPlay: () -> Unit, onCast: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val external = s.source as? StreamSource.External
    val playable = s.playableUrl != null || external != null
    Row(
        Modifier.fillMaxWidth()
            .then(
                when {
                    external != null -> Modifier.nexusPress({
                        runCatching {
                            context.startActivity(
                                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(external.url))
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    })
                    playable -> Modifier.nexusPress(onPlay)
                    else -> Modifier
                },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                s.resolution?.let { Text(it, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).background(Nx.Cyan).padding(horizontal = 6.dp, vertical = 2.dp)) }
                // Audio language badges ("EN?" when the source doesn't say).
                (s.languages.ifEmpty { listOf("EN?") }).forEach { l ->
                    val shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp)
                    Text(
                        l, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                        color = if (l == "EN?") Nx.Muted else Color.White,
                        modifier = Modifier.clip(shape).background(when (l) { "MULTI" -> Nx.Magenta; "EN?" -> Color.Transparent; else -> Color.White.copy(alpha = 0.14f) })
                            .then(if (l == "EN?") Modifier.border(1.dp, Color.White.copy(alpha = 0.25f), shape) else Modifier).padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Text(
                    when (s.source) {
                        is StreamSource.Torrent -> "P2P via PC · "
                        is StreamSource.External -> "Opens outside Nexus · "
                        is StreamSource.Direct -> "Direct · "
                    } + s.addonName,
                    style = MaterialTheme.typography.labelSmall, color = if (playable) Nx.Cyan else Nx.Muted,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(s.title, style = MaterialTheme.typography.bodyMedium, color = if (playable) Nx.Text else Nx.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (pcPaired && external == null) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(40.dp).nexusPress(onCast), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Cast, "Play on TV", tint = Nx.Magenta)
            }
        }
    }
}


/** A pending "play this as soon as it opens" request (from search / Ask Nexus). */
object AutoPlay {
    data class Request(val key: String, val onTv: Boolean)
    private var pending: Request? = null
    fun request(type: CatalogType, id: String, onTv: Boolean) { pending = Request("${type.name}:$id", onTv) }
    fun consume(type: CatalogType, id: String): Request? = pending?.takeIf { it.key == "${type.name}:$id" }?.also { pending = null }
}


/** "Aired 12 Mar 2024" / "Airs 3 Jan 2027" from a Stremio release date; null if there isn't one. */
internal fun airDate(released: String?): Pair<String, Boolean>? {
    val at = released?.let { runCatching { java.time.Instant.parse(it) }.getOrNull() ?: runCatching { java.time.LocalDate.parse(it.take(10)).atStartOfDay(java.time.ZoneOffset.UTC).toInstant() }.getOrNull() } ?: return null
    val date = at.atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val text = date.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))
    val future = at.isAfter(java.time.Instant.now())
    return (if (future) "Airs $text" else "Aired $text") to future
}

@Composable
internal fun WatchedTick(modifier: Modifier = Modifier) {
    Box(
        modifier.size(22.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Nx.Lime),
        contentAlignment = Alignment.Center,
    ) { Icon(androidx.compose.material.icons.Icons.Filled.Check, "Watched", tint = Color(0xFF06120A), modifier = Modifier.size(16.dp)) }
}


@Composable
private fun EpisodeInfo(
    ep: Episode, show: String, watched: Boolean, progress: WatchProgress?,
    onDismiss: () -> Unit, onPlay: () -> Unit, onSources: () -> Unit, onToggleWatched: () -> Unit,
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(kitShape(1f)).background(Nx.Deep)
                .verticalScroll(androidx.compose.foundation.rememberScrollState()),
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                AsyncImage(ep.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.5f to Color.Transparent, 1f to Nx.Deep)))
                if (watched) WatchedTick(Modifier.align(Alignment.TopEnd).padding(10.dp))
                if (progress != null && !watched) GlowProgress(progress.fraction, Modifier.fillMaxWidth().align(Alignment.BottomCenter))
            }
            Column(Modifier.padding(18.dp)) {
                Text("$show · Season ${ep.season}, episode ${ep.episode}", style = MaterialTheme.typography.labelMedium, color = Nx.Cyan)
                Spacer(Modifier.height(4.dp))
                Text(ep.name, style = MaterialTheme.typography.headlineSmall, color = Nx.Text)
                airDate(ep.released)?.let { (label, future) ->
                    Spacer(Modifier.height(4.dp))
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = if (future) Nx.Amber else Nx.Muted)
                }
                if (watched) Text("✓ Watched", style = MaterialTheme.typography.labelLarge, color = Nx.Lime, modifier = Modifier.padding(top = 4.dp))
                else if (progress != null) Text("${(progress.fraction * 100).toInt()}% watched", style = MaterialTheme.typography.labelLarge, color = Nx.Amber, modifier = Modifier.padding(top = 4.dp))
                ep.overview?.let { Spacer(Modifier.height(10.dp)); Text(it, style = MaterialTheme.typography.bodyMedium, color = Nx.Text.copy(alpha = 0.85f)) }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexusButton(if (progress != null && !watched) "▶  Resume" else "▶  Play", filled = true, modifier = Modifier.weight(1f)) { onPlay() }
                    NexusButton("Sources", modifier = Modifier.weight(1f)) { onSources() }
                }
                Spacer(Modifier.height(8.dp))
                NexusButton(if (watched) "Mark as not watched" else "Mark as watched", accent = Nx.Lime, modifier = Modifier.fillMaxWidth()) { onToggleWatched() }
            }
        }
    }
}
