package com.eoinknd16.nexus.ui.tv

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.eoinknd16.nexus.look.TvLayout
import com.eoinknd16.nexus.media.CatalogItem
import com.eoinknd16.nexus.media.MetaDetail
import com.eoinknd16.nexus.ui.appContainer
import com.eoinknd16.nexus.ui.fx.TvMode
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.theme.Nx
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

/** The layouts a theme can swap in for Movies & TV, beyond rows and Cinema. */
val THEMED_LAYOUTS = setOf(TvLayout.Crate, TvLayout.Guide, TvLayout.Coverflow, TvLayout.Magazine, TvLayout.Constellation)

/**
 * Shared state for every themed layout: which row and which title you're on, the title's full details
 * (fetched after a pause so flicking stays smooth), and the D-pad / swipe handling. Left/right pick a
 * title, up/down (or a vertical swipe) change row, OK opens, Play plays.
 */
private class ShellState(val rows: List<CinemaRow>) {
    var r by mutableIntStateOf(0)
    var i by mutableIntStateOf(0)
    val row get() = rows[r.coerceIn(0, rows.lastIndex)]
    val item get() = row.items.getOrNull(i)
    fun stepRow(d: Int): Boolean { val n = r + d; return if (n in rows.indices) { r = n; i = 0; true } else false }
    fun stepItem(d: Int) { i = (i + d).coerceIn(0, (row.items.size - 1).coerceAtLeast(0)) }
}

@Composable
fun ThemedShell(layout: TvLayout, rows: List<CinemaRow>, onOpen: (CatalogItem) -> Unit, onPlay: (CatalogItem) -> Unit) {
    if (rows.isEmpty()) return
    val st = remember(rows.map { it.label }) { ShellState(rows) }
    val c = appContainer()
    var detail by remember { mutableStateOf<MetaDetail?>(null) }
    val item = st.item
    LaunchedEffect(item?.id) {
        detail = null
        val s = item ?: return@LaunchedEffect
        delay(650)
        detail = runCatching { c.media.meta(s.type, s.id) }.getOrNull()
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (TvMode.enabled) runCatching { focus.requestFocus() } }
    Box(
        Modifier.fillMaxSize()
            .focusRequester(focus)
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) false
                else when (e.key) {
                    Key.DirectionLeft -> { st.stepItem(-1); true }
                    Key.DirectionRight -> { st.stepItem(1); true }
                    Key.DirectionDown -> { st.stepRow(1); true }
                    Key.DirectionUp -> st.stepRow(-1)
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { st.item?.let(onOpen); true }
                    Key.MediaPlay, Key.MediaPlayPause -> { st.item?.let(onPlay); true }
                    else -> false
                }
            }
            .focusable()
            .pointerInput(rows.size) {
                var acc = 0f
                detectVerticalDragGestures(onDragEnd = { if (acc < -90) st.stepRow(1) else if (acc > 90) st.stepRow(-1); acc = 0f }) { _, d -> acc += d }
            },
    ) {
        val d = detail?.takeIf { it.item.id == item?.id }
        when (layout) {
            TvLayout.Crate -> Crate(st, d, onOpen, onPlay)
            TvLayout.Guide -> Guide(st, d, onOpen, onPlay)
            TvLayout.Coverflow -> Coverflow(st, d, onOpen, onPlay)
            TvLayout.Magazine -> Magazine(st, d, onOpen, onPlay)
            else -> Constellation(st, d, onOpen, onPlay)
        }
    }
}

// ---- Bits every layout uses ----

private fun metaLine(m: CatalogItem, d: MetaDetail?): String = listOfNotNull(
    d?.item?.year ?: m.year, d?.runtime,
    (d?.item?.genres ?: m.genres).take(2).joinToString(" · ").ifBlank { null },
    (d?.item?.imdbRating ?: m.imdbRating)?.let { "★ $it" },
).joinToString("  ·  ")

private fun crewLine(d: MetaDetail?): String? = d?.let {
    listOfNotNull(
        it.cast.take(3).joinToString(", ").ifBlank { null }?.let { c -> "Starring $c" },
        it.director.take(2).joinToString(", ").ifBlank { null }?.let { c -> "Directed by $c" },
    ).joinToString("  ·  ").ifBlank { null }
}

private val wide get() = TvMode.enabled

@Composable
private fun Buttons(m: CatalogItem, onOpen: (CatalogItem) -> Unit, onPlay: (CatalogItem) -> Unit, fill: Color, onFill: Color, shape: RoundedCornerShape = RoundedCornerShape(12.dp), mono: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            if (mono) "▶ PLAY" else "▶  Play", color = onFill, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge,
            fontFamily = if (mono) FontFamily.Monospace else null,
            modifier = Modifier.clip(shape).background(fill).nexusPress({ onPlay(m) }).padding(horizontal = 22.dp, vertical = 11.dp),
        )
        Text(
            if (mono) "MORE" else "More info", color = Nx.Text, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge,
            fontFamily = if (mono) FontFamily.Monospace else null,
            modifier = Modifier.clip(shape).background(Nx.Text.copy(alpha = 0.14f)).nexusPress({ onOpen(m) }).padding(horizontal = 20.dp, vertical = 11.dp),
        )
    }
}

/** Row names as tappable tabs, the current one lit. */
@Composable
private fun RowTabs(st: ShellState, on: Color, onText: Color, mono: Boolean = false) {
    val list = rememberLazyListState()
    LaunchedEffect(st.r) { list.animateScrollToItem((st.r - 1).coerceAtLeast(0)) }
    LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp)) {
        itemsIndexed(st.rows) { j, r ->
            val sel = j == st.r
            Text(
                if (mono) r.label.uppercase() else r.label, maxLines = 1,
                color = if (sel) onText else Nx.Muted, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                fontFamily = if (mono) FontFamily.Monospace else null,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) on else Nx.Text.copy(alpha = 0.06f))
                    .nexusPress({ st.r = j; st.i = 0 }).padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

// ---- 1 · Record Crate: flick through sleeves; the one you're on is pulled out with its liner notes. ----

@Composable
private fun Crate(st: ShellState, d: MetaDetail?, onOpen: (CatalogItem) -> Unit, onPlay: (CatalogItem) -> Unit) {
    val m = st.item ?: return
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Nx.Void, Nx.Deep)))) {
        Column(Modifier.fillMaxSize().padding(top = 8.dp, bottom = if (wide) 20.dp else 96.dp)) {
            RowTabs(st, Nx.Cyan, Nx.Void)
            Spacer(Modifier.height(18.dp))
            val sleeveSize: Dp = if (wide) 230.dp else 200.dp
            val pull by animateDpAsState(if (true) 0.dp else 20.dp, label = "pull")
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(sleeveSize * 1.32f).height(sleeveSize).offset(y = pull)) {
                    // The record slides out of the sleeve.
                    val slide by animateFloatAsState(1f, tween(500), label = "vinyl")
                    Box(
                        Modifier.size(sleeveSize * 0.92f).align(Alignment.CenterEnd).graphicsLayer { translationX = -40f * (1 - slide) }
                            .clip(CircleShape).background(Color(0xFF111111)).border(18.dp, Color(0xFF1C1C1C), CircleShape),
                    ) { Box(Modifier.size(sleeveSize * 0.28f).align(Alignment.Center).clip(CircleShape).background(Nx.Magenta)) }
                    AnimatedContent(m, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "sleeve") { s ->
                        Box(Modifier.size(sleeveSize).clip(RoundedCornerShape(6.dp)).background(Nx.Panel).border(2.dp, Nx.Cyan, RoundedCornerShape(6.dp)).nexusPress({ onOpen(s) })) {
                            AsyncImage(s.poster, s.name, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                        }
                    }
                }
                if (wide) {
                    Spacer(Modifier.width(28.dp))
                    Notes(m, d, onOpen, onPlay, Modifier.weight(1f))
                }
            }
            if (!wide) Notes(m, d, onOpen, onPlay, Modifier.padding(horizontal = 20.dp, vertical = 14.dp))
            Spacer(Modifier.weight(1f))
            // The crate: sleeves tilted back, the one you're on standing up.
            val list = rememberLazyListState()
            LaunchedEffect(st.i, st.r) { list.animateScrollToItem((st.i - 2).coerceAtLeast(0)) }
            LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp)) {
                itemsIndexed(st.row.items, key = { _, it -> "${it.type}:${it.id}" }) { j, it ->
                    val on = j == st.i
                    val tilt by animateFloatAsState(if (on) 0f else if (j < st.i) -24f else 24f, tween(260), label = "tilt")
                    Box(
                        Modifier.width(if (wide) 110.dp else 84.dp).aspectRatio(0.72f)
                            .graphicsLayer { rotationY = tilt; cameraDistance = 12f * density; translationY = if (on) -18f else 0f }
                            .clip(RoundedCornerShape(4.dp)).background(Nx.Panel)
                            .border(if (on) 2.dp else 0.dp, if (on) Nx.Cyan else Color.Transparent, RoundedCornerShape(4.dp))
                            .nexusPress({ if (on) onOpen(it) else st.i = j }),
                    ) {
                        AsyncImage(it.poster, it.name, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                        st.row.progress(it)?.let { p -> Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(p).height(3.dp).background(Nx.Cyan)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Notes(m: CatalogItem, d: MetaDetail?, onOpen: (CatalogItem) -> Unit, onPlay: (CatalogItem) -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("LINER NOTES", color = Nx.Cyan, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
        Text(m.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = Nx.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(metaLine(m, d), style = MaterialTheme.typography.labelMedium, color = Nx.Muted)
        (d?.item?.description ?: m.description)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Nx.Text.copy(alpha = 0.8f), maxLines = 3, overflow = TextOverflow.Ellipsis) }
        crewLine(d)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Nx.Muted, maxLines = 2) }
        Spacer(Modifier.height(4.dp))
        Buttons(m, onOpen, onPlay, Nx.Cyan, Nx.Void)
    }
}

// ---- 2 · Late Night Guide: every row is a channel on a timeline; what you're on plays in the corner. ----

@Composable
private fun Guide(st: ShellState, d: MetaDetail?, onOpen: (CatalogItem) -> Unit, onPlay: (CatalogItem) -> Unit) {
    val m = st.item ?: return
    val mono = FontFamily.Monospace
    Column(Modifier.fillMaxSize().background(Nx.Void).padding(top = 8.dp, bottom = if (wide) 16.dp else 96.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.Top) {
            Box(
                Modifier.width(if (wide) 360.dp else 150.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp))
                    .border(3.dp, Nx.Panel, RoundedCornerShape(4.dp)).background(Nx.Deep).nexusPress({ onOpen(m) }),
            ) {
                Crossfade(m, label = "guideArt") { s -> AsyncImage(artOf(s), s.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("NOW ON YOUR GUIDE", color = Nx.Cyan, fontFamily = mono, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text(m.name.uppercase(), color = Nx.Text, fontFamily = mono, fontWeight = FontWeight.Bold, style = if (wide) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(metaLine(m, d), color = Nx.Muted, fontFamily = mono, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                if (wide) (d?.item?.description ?: m.description)?.let { Text(it, color = Nx.Text.copy(alpha = 0.75f), fontFamily = mono, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                if (wide) Buttons(m, onOpen, onPlay, Nx.Cyan, Nx.Void, RoundedCornerShape(0.dp), mono = true)
            }
        }
        if (!wide) Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { Buttons(m, onOpen, onPlay, Nx.Cyan, Nx.Void, RoundedCornerShape(0.dp), mono = true) }
        Spacer(Modifier.height(10.dp))
        val list = rememberLazyListState()
        LaunchedEffect(st.r) { list.animateScrollToItem((st.r - 1).coerceAtLeast(0)) }
        LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            itemsIndexed(st.rows) { j, row ->
                val here = j == st.r
                Row(Modifier.fillMaxWidth().height(if (wide) 54.dp else 48.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.width(if (wide) 170.dp else 92.dp).fillMaxHeight().background(Nx.Deep).nexusPress({ st.r = j; st.i = 0 }).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
                        Text(row.label.uppercase(), color = if (here) Nx.Cyan else Nx.Magenta, fontFamily = mono, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    // Programmes: longer names get a longer slot, like a real listing.
                    val scroll = rememberScrollState()
                    val start = if (here) st.i else 0
                    LaunchedEffect(start, here) { if (here) scroll.animateScrollTo((start * 120 * 2.6f).toInt().coerceAtMost(scroll.maxValue)) }
                    Row(Modifier.weight(1f).fillMaxHeight().horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.items.take(14).forEachIndexed { k, it ->
                            val on = here && k == st.i
                            Box(
                                Modifier.width((96 + (it.name.length.coerceAtMost(22)) * 7).dp).fillMaxHeight()
                                    .background(if (on) Nx.Cyan else Nx.Panel)
                                    .nexusPress({ if (on) onOpen(it) else { st.r = j; st.i = k } }).padding(horizontal = 10.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(it.name, color = if (on) Nx.Void else Nx.Text, fontFamily = mono, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---- 3 · Holo Deck: one row at a time as a 3D cover-flow, glowing at the centre. ----

@Composable
private fun Coverflow(st: ShellState, d: MetaDetail?, onOpen: (CatalogItem) -> Unit, onPlay: (CatalogItem) -> Unit) {
    val m = st.item ?: return
    Column(
        Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Nx.Cyan.copy(alpha = 0.10f), Nx.Void), radius = 1400f))
            .padding(top = 10.dp, bottom = if (wide) 20.dp else 96.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("▲ " + (st.rows.getOrNull(st.r - 1)?.label ?: ""), color = Nx.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.nexusPress({ st.stepRow(-1) }))
        Text(st.row.label.uppercase(), color = Nx.Cyan, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
        Spacer(Modifier.height(8.dp))
        AnimatedContent(m, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(120)) }, label = "holoTitle") { s ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(s.name.uppercase(), color = Nx.Text, fontWeight = FontWeight.Black, style = if (wide) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(metaLine(s, d), color = Nx.Muted, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
            }
        }
        // The flow: centre card full size, neighbours turned away and dimmed. Swipe sideways to flick.
        BoxWithConstraints(
            Modifier.fillMaxWidth().weight(1f).pointerInput(st.r) {
                var acc = 0f
                detectHorizontalDragGestures(onDragEnd = { if (acc < -60) st.stepItem(1) else if (acc > 60) st.stepItem(-1); acc = 0f }) { _, dx -> acc += dx }
            },
            contentAlignment = Alignment.Center,
        ) {
            val cardW = if (wide) 220.dp else (maxWidth * 0.48f)
            val gap = cardW * 0.62f
            val from = (st.i - 3).coerceAtLeast(0)
            val to = (st.i + 3).coerceAtMost(st.row.items.lastIndex)
            for (j in (from..to).sortedByDescending { abs(it - st.i) }) {
                val it = st.row.items[j]
                val off = j - st.i
                val x by animateDpAsState(gap * off, tween(280), label = "x$j")
                val rot by animateFloatAsState(if (off == 0) 0f else if (off < 0) 48f else -48f, tween(280), label = "r$j")
                val sc by animateFloatAsState(if (off == 0) 1f else 0.82f, tween(280), label = "s$j")
                Box(
                    Modifier.offset(x = x).width(cardW).aspectRatio(2f / 3f)
                        .graphicsLayer { rotationY = rot; scaleX = sc; scaleY = sc; cameraDistance = 14f * density; alpha = if (abs(off) > 2) 0.5f else 1f }
                        .clip(RoundedCornerShape(16.dp)).background(Nx.Panel)
                        .border(if (off == 0) 2.dp else 1.dp, if (off == 0) Nx.Cyan else Nx.Cyan.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                        .nexusPress({ if (off == 0) onOpen(it) else st.i = j }),
                ) {
                    AsyncImage(it.poster, it.name, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                    if (off != 0) Box(Modifier.matchParentSize().background(Nx.Void.copy(alpha = 0.45f)))
                    st.row.progress(it)?.let { p -> Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(p).height(4.dp).background(Nx.Cyan)) }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Nx.Cyan, Color.Transparent))))
        Spacer(Modifier.height(14.dp))
        Buttons(m, onOpen, onPlay, Nx.Cyan, Nx.Void, RoundedCornerShape(50))
        Spacer(Modifier.height(6.dp))
        Text("▼ " + (st.rows.getOrNull(st.r + 1)?.label ?: ""), color = Nx.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.nexusPress({ st.stepRow(1) }))
    }
}

// ---- 4 · The Weekly: each row is an issue: a cover story, the top five, and the next pages below. ----

@Composable
private fun Magazine(st: ShellState, d: MetaDetail?, onOpen: (CatalogItem) -> Unit, onPlay: (CatalogItem) -> Unit) {
    val m = st.item ?: return
    val serif = FontFamily.Serif
    Column(Modifier.fillMaxSize().background(Nx.Void).padding(top = 6.dp, bottom = if (wide) 16.dp else 96.dp)) {
        RowTabs(st, Nx.Text, Nx.Void)
        Spacer(Modifier.height(12.dp))
        val cover = @Composable { mod: Modifier ->
            Box(mod.aspectRatio(if (wide) 1.65f else 1.25f).border(3.dp, Nx.Text).background(Color.Black).nexusPress({ onOpen(m) })) {
                Crossfade(m, label = "cover") { s -> AsyncImage(artOf(s), s.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xE6000000))))
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                    Text("COVER STORY · ${st.row.label.uppercase()}", color = Nx.Cyan, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Text(m.name, color = Color.White, fontFamily = serif, fontWeight = FontWeight.Black, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    (d?.item?.description ?: m.description)?.let { Text(it, color = Color(0xFFEDEDED), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
        // The top five of this issue: the five starting where you are.
        val top = @Composable { mod: Modifier ->
            Column(mod) {
                Text("The Top 5", color = Nx.Text, fontFamily = serif, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
                Box(Modifier.fillMaxWidth().height(2.dp).background(Nx.Text))
                val first = (st.i - 2).coerceIn(0, (st.row.items.size - 5).coerceAtLeast(0))
                st.row.items.drop(first).take(5).forEachIndexed { k, it ->
                    val j = first + k
                    val on = j == st.i
                    Row(
                        Modifier.fillMaxWidth().background(if (on) Nx.Text.copy(alpha = 0.08f) else Color.Transparent)
                            .nexusPress({ if (on) onOpen(it) else st.i = j }).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${j + 1}", color = Nx.Cyan, fontFamily = serif, fontWeight = FontWeight.Black, fontSize = 30.sp, modifier = Modifier.width(48.dp))
                        Column(Modifier.weight(1f)) {
                            Text(it.name, color = Nx.Text, fontFamily = serif, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(it.year, it.imdbRating?.let { r -> "★ $r" }).joinToString(" · "), color = Nx.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Nx.Text.copy(alpha = 0.12f)))
                }
            }
        }
        if (wide) Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) { cover(Modifier.weight(1.4f)); top(Modifier.weight(1f)) }
        else Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { cover(Modifier.fillMaxWidth()); Buttons(m, onOpen, onPlay, Nx.Text, Nx.Void, RoundedCornerShape(2.dp)); top(Modifier.fillMaxWidth()) }
        // Next issue's opening pages along the bottom.
        st.rows.getOrNull(st.r + 1)?.let { next ->
            Spacer(Modifier.height(12.dp))
            Text("NEXT ISSUE · ${next.label.uppercase()}", color = Nx.Muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp).nexusPress({ st.stepRow(1) }))
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp)) {
                itemsIndexed(next.items.take(10)) { _, it ->
                    Row(Modifier.nexusPress({ onOpen(it) }), verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(artOf(it), it.name, contentScale = ContentScale.Crop, modifier = Modifier.width(72.dp).aspectRatio(1.5f))
                        Spacer(Modifier.width(8.dp))
                        Text(it.name, color = Nx.Text, fontFamily = serif, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.width(110.dp), overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// ---- 5 · Constellation: the row is a constellation; the star you're on blooms into a card. ----

@Composable
private fun Constellation(st: ShellState, d: MetaDetail?, onOpen: (CatalogItem) -> Unit, onPlay: (CatalogItem) -> Unit) {
    val m = st.item ?: return
    val sky = remember { List(110) { Triple(Math.random().toFloat(), Math.random().toFloat(), 0.6f + Math.random().toFloat() * 1.6f) } }
    Box(Modifier.fillMaxSize().background(Nx.Void)) {
        Canvas(Modifier.fillMaxSize()) { sky.forEach { (x, y, r) -> drawCircle(Color.White.copy(alpha = 0.35f + r / 6f), r, Offset(x * size.width, y * size.height)) } }
        Column(Modifier.fillMaxSize().padding(top = 8.dp, bottom = if (wide) 20.dp else 96.dp)) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text("${st.row.label.uppercase()} · ${st.row.items.size} STARS", color = Nx.Magenta, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                AnimatedContent(m, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(150)) }, label = "starTitle") { s ->
                    Column {
                        Text(s.name, color = Nx.Text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(metaLine(s, d), color = Nx.Muted, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            // A window of up to seven stars around the one you're on, joined in a zig-zag.
            BoxWithConstraints(
                Modifier.fillMaxWidth().weight(1f).pointerInput(st.r) {
                    var acc = 0f
                    detectHorizontalDragGestures(onDragEnd = { if (acc < -60) st.stepItem(1) else if (acc > 60) st.stepItem(-1); acc = 0f }) { _, dx -> acc += dx }
                },
            ) {
                val n = st.row.items.size
                val from = (st.i - 3).coerceIn(0, (n - 7).coerceAtLeast(0))
                val shown = (from until (from + 7).coerceAtMost(n)).toList()
                val w = maxWidth; val h = maxHeight
                fun pos(k: Int): Pair<Dp, Dp> {
                    val x = w * (0.08f + k * (0.84f / 6f))
                    val y = h * (0.62f + (sin(k * 1.7) * 0.14).toFloat() + if (k % 2 == 1) 0.06f else -0.04f)
                    return x to y
                }
                Canvas(Modifier.fillMaxSize()) {
                    for (k in 1 until shown.size) {
                        val (ax, ay) = pos(k - 1); val (bx, by) = pos(k)
                        drawLine(Nx.Magenta.copy(alpha = 0.45f), Offset(ax.toPx(), ay.toPx()), Offset(bx.toPx(), by.toPx()), 1.5f)
                    }
                }
                shown.forEachIndexed { k, j ->
                    val it = st.row.items[j]
                    val (x, y) = pos(k)
                    val on = j == st.i
                    Column(Modifier.offset(x = x - 40.dp, y = y - 6.dp).width(80.dp).nexusPress({ if (on) onOpen(it) else st.i = j }), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(if (on) 14.dp else 10.dp).clip(CircleShape).background(if (on) Nx.Cyan else Nx.Magenta))
                        Text(it.name, color = Nx.Text.copy(alpha = if (on) 1f else 0.7f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
                // The bloom: the star you're on opens into a card above it.
                val k = shown.indexOf(st.i).coerceAtLeast(0)
                val (sx, sy) = pos(k)
                val cardW = if (wide) 200.dp else 150.dp
                val cx by animateDpAsState((sx - cardW / 2).coerceIn(8.dp, w - cardW - 8.dp), tween(320), label = "cx")
                val cy by animateDpAsState((sy - cardW * 1.05f - 18.dp).coerceAtLeast(4.dp), tween(320), label = "cy")
                Box(
                    Modifier.offset(x = cx, y = cy).width(cardW).aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                        .border(2.dp, Nx.Cyan, RoundedCornerShape(16.dp)).background(Nx.Panel).nexusPress({ onOpen(m) }),
                ) {
                    AnimatedContent(m, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(150)) }, label = "bloom") { s ->
                        AsyncImage(artOf(s), s.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xCC000000))))
                    Text(m.name, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, maxLines = 2, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
                }
            }
            Box(Modifier.padding(horizontal = 20.dp)) { Buttons(m, onOpen, onPlay, Nx.Cyan, Nx.Void, RoundedCornerShape(50)) }
            Spacer(Modifier.height(6.dp))
            Text("▲ ▼ swipe up or down for the next constellation", color = Nx.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 20.dp))
        }
    }
}
