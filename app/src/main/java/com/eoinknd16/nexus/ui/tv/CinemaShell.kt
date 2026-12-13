package com.eoinknd16.nexus.ui.tv

import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.eoinknd16.nexus.look.CardStyle
import com.eoinknd16.nexus.look.LookState
import com.eoinknd16.nexus.media.CatalogItem
import com.eoinknd16.nexus.ui.appContainer
import com.eoinknd16.nexus.ui.fx.TvMode
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.theme.Nx
import kotlinx.coroutines.delay

/** One row for the cinema layout: its name, titles, and how far you are into each. */
class CinemaRow(val label: String, val items: List<CatalogItem>, val progress: (CatalogItem) -> Float?)

/**
 * Cinema layout: the selected title's artwork fills the screen, its name and details sit just above
 * the only row on screen. Left/right (or tap) picks a title, up/down (or swipe) switches rows.
 */
@Composable
fun CinemaShell(rows: List<CinemaRow>, onOpen: (CatalogItem) -> Unit, onPlay: (CatalogItem) -> Unit) {
    if (rows.isEmpty()) return
    val tv = LookState.look.tv
    var rowIndex by remember { mutableIntStateOf(0) }
    val row = rows[rowIndex.coerceIn(0, rows.lastIndex)]
    var selected by remember(rowIndex, row.items.size) { mutableIntStateOf(0) }
    val item = row.items.getOrNull(selected)
    // The picture and full details wait for a pause, so flicking along a row stays smooth.
    var shown by remember { mutableStateOf<CatalogItem?>(null) }
    LaunchedEffect(item?.id) { delay(if (shown == null) 0 else 220); shown = item }
    val c = appContainer()
    var detail by remember { mutableStateOf<com.eoinknd16.nexus.media.MetaDetail?>(null) }
    LaunchedEffect(shown?.id) {
        detail = null
        val s = shown ?: return@LaunchedEffect
        delay(700)
        detail = runCatching { c.media.meta(s.type, s.id) }.getOrNull()
    }
    val centered = tv.cinemaCentered
    val wide = tv.cards == CardStyle.Landscape
    fun step(d: Int) { val n = rowIndex + d; if (n in rows.indices) rowIndex = n }

    Box(
        Modifier.fillMaxSize().pointerInput(rows.size) {
            var acc = 0f
            detectVerticalDragGestures(onDragEnd = { if (acc < -80) step(1) else if (acc > 80) step(-1); acc = 0f }) { _, d -> acc += d }
        },
    ) {
        if (!tv.cinemaArt) {
            // Lite themes: no artwork, just the theme's background colour, so it's quicker.
            Box(Modifier.fillMaxSize().background(Nx.Void))
        } else {
            Crossfade(shown, modifier = Modifier.fillMaxSize(), animationSpec = tween(700), label = "art") { s ->
                if (s != null) AsyncImage(
                    if (TvMode.enabled) artOf(s) else s.background ?: artOf(s), s.name,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                )
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x66000000), 0.3f to Color.Transparent, 0.55f to Color(0x88000000), 0.85f to Nx.Void, 1f to Nx.Void)))
            if (!centered) Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xB3000000), 0.6f to Color.Transparent)))
        }

        // Rows at the side (channel-style), when the theme asks for it.
        // Row names: the current one always in the same spot in white, the rows either side in grey,
        // nothing else; the names slide up or down into place instead of the highlight moving.
        if (tv.cinemaRowList && TvMode.enabled) {
            val slot = 44.dp
            val shift by androidx.compose.animation.core.animateDpAsState(slot * rowIndex, tween(300), label = "rows")
            Box(Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 40.dp).width(320.dp).height(slot * 3).clipToBounds()) {
                rows.forEachIndexed { i, r ->
                    val d = kotlin.math.abs(i - rowIndex)
                    if (d <= 2) Text(
                        r.label,
                        color = if (d == 0) Color.White else Nx.Muted,
                        style = if (d == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium,
                        fontWeight = if (d == 0) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        modifier = Modifier.fillMaxWidth().height(slot).wrapContentHeight(Alignment.CenterVertically)
                            .offset(y = slot * (i + 1) - shift)
                            .graphicsLayer { alpha = if (d == 0) 1f else if (d == 1) 0.75f else 0f },
                    )
                }
            }
        }

        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(bottom = if (TvMode.enabled) 28.dp else 96.dp),
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            // Title and details, just above the row.
            AnimatedContent(shown, transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(200)) }, label = "info") { s ->
                if (s != null) Column(
                    Modifier.padding(horizontal = 20.dp).fillMaxWidth(if (centered || !TvMode.enabled) 1f else 0.55f),
                    horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
                ) {
                    var logoOk by remember(s.id) { mutableStateOf(true) }
                    val logo = logoOf(s)
                    if (logo != null && logoOk) AsyncImage(
                        logo, s.name, contentScale = ContentScale.Fit, onError = { logoOk = false },
                        alignment = if (centered) Alignment.Center else Alignment.CenterStart,
                        modifier = Modifier.fillMaxWidth(0.75f).height(if (TvMode.enabled) 96.dp else 84.dp),
                    ) else Text(s.name, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Black, color = Color.White, textAlign = if (centered) TextAlign.Center else TextAlign.Start, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    val d = detail?.takeIf { it.item.id == s.id }
                    val bits = listOfNotNull(d?.item?.year ?: s.year, d?.runtime, (d?.item?.genres ?: s.genres).take(3).joinToString(" · ").ifBlank { null }, (d?.item?.imdbRating ?: s.imdbRating)?.let { "★ $it" })
                    Text(bits.joinToString("   "), style = MaterialTheme.typography.labelLarge, color = Color(0xFFE6E6E6))
                    (d?.item?.description ?: s.description)?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFD0D0D0), maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = if (centered) TextAlign.Center else TextAlign.Start)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("▶  Play", color = Color.Black, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White).nexusPress({ onPlay(s) }).padding(horizontal = 26.dp, vertical = 11.dp))
                        Text("More info", color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xB36D6D6E)).nexusPress({ onOpen(s) }).padding(horizontal = 22.dp, vertical = 11.dp))
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            // Row name, with the rows either side.
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AnimatedContent(row.label, transitionSpec = { (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut()) }, label = "row") { l ->
                    Text(l, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                }
                rows.getOrNull(rowIndex - 1)?.let { Text("▲ ${it.label}", color = Nx.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.nexusPress({ step(-1) })) }
                rows.getOrNull(rowIndex + 1)?.let { Text("▼ ${it.label}", color = Nx.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.nexusPress({ step(1) })) }
            }
            Spacer(Modifier.height(10.dp))
            val list = rememberLazyListState()
            LaunchedEffect(rowIndex) { list.scrollToItem(0) }
            LaunchedEffect(selected) { if (selected > 0) list.animateScrollToItem((selected - 1).coerceAtLeast(0)) }
            LazyRow(
                state = list,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) false
                    else when (e.key) {
                        Key.DirectionDown -> { step(1); true }
                        Key.DirectionUp -> if (rowIndex > 0) { step(-1); true } else false
                        else -> false
                    }
                },
            ) {
                itemsIndexed(row.items, key = { _, it -> "${it.type}:${it.id}" }) { i, it ->
                    val on = i == selected
                    val scale by animateFloatAsState(if (on) 1.06f else 1f, tween(220), label = "s")
                    val w = if (wide) (tv.posterWidthDp * 1.9f).dp else (tv.posterWidthDp * 0.95f).dp
                    Column(Modifier.width(w)) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(if (wide) 16f / 9f else 2f / 3f)
                                .graphicsLayer { scaleX = scale; scaleY = scale }
                                .clip(PosterShape)
                                .border(if (on) 2.dp else 0.dp, if (on) Color.White else Color.Transparent, PosterShape)
                                .background(Nx.Deep)
                                .onFocusChanged { f -> if (f.isFocused) selected = i }
                                .focusable()
                                // Tap once to look, tap the one you're on to open it.
                                .nexusPress({ if (on) onOpen(it) else selected = i }),
                        ) {
                            AsyncImage(if (wide) artOf(it) else it.poster, it.name, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                            row.progress(it)?.let { p -> Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(p).height(4.dp).background(Nx.Cyan)) }
                        }
                    }
                }
            }
        }
    }
}
