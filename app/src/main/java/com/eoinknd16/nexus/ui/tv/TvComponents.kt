package com.eoinknd16.nexus.ui.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.eoinknd16.nexus.media.CatalogItem
import com.eoinknd16.nexus.ui.fx.GlowProgress
import com.eoinknd16.nexus.ui.fx.HudLabel
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.theme.Nx
import com.eoinknd16.nexus.look.LookState

val PosterShape: androidx.compose.ui.graphics.Shape get() = LookState.look.tv.posterRadius.let { r ->
    if (r >= 0f) androidx.compose.foundation.shape.RoundedCornerShape(r.dp) else com.eoinknd16.nexus.ui.fx.nexusShape(0.7f)
}

@Composable
fun PosterCard(
    item: CatalogItem,
    modifier: Modifier = Modifier,
    width: Dp = LookState.look.tv.posterWidthDp.dp,
    progress: Float? = null,
    onClick: () -> Unit,
) {
    val tv = LookState.look.tv
    Column(modifier.width(width).nexusPress(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(PosterShape).background(Nx.Deep)) {
            AsyncImage(
                model = item.poster, contentDescription = item.name, contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            // Title fallback for posterless items, under the image so a real poster covers it.
            if (item.poster == null) {
                Text(
                    item.name, color = Nx.Text, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.Center).padding(8.dp),
                )
            }
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(0.7f to Color.Transparent, 1f to Color(0xAA05070D)),
                ),
            )
            // Finished: a tick in the corner (movies; episodes show theirs in the episode list).
            val watchedIds by com.eoinknd16.nexus.media.Watched.ids.collectAsState()
            if (item.id in watchedIds) com.eoinknd16.nexus.ui.tv.WatchedTick(Modifier.align(Alignment.TopEnd).padding(6.dp))
            item.imdbRating?.takeIf { tv.showRatings }?.let {
                Text(
                    "★ $it", style = MaterialTheme.typography.labelSmall, color = Nx.Amber,
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                )
            }
        }
        if (progress != null) GlowProgress(progress, Modifier.fillMaxWidth().padding(top = 4.dp))
        if (tv.showTitles) {
            Spacer(Modifier.height(6.dp))
            Text(item.name, style = MaterialTheme.typography.bodyMedium, color = Nx.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (tv.showYear) item.year?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Nx.Muted, maxLines = 1) }
    }
}

@Composable
fun PosterRow(
    label: String,
    items: List<CatalogItem>,
    progressFor: (CatalogItem) -> Float? = { null },
    headerActions: (@Composable () -> Unit)? = null,
    onItem: (CatalogItem) -> Unit,
) {
    val tv = LookState.look.tv
    Column(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            RowTitle(label, Modifier.weight(1f))
            headerActions?.invoke()
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(if (tv.cards == com.eoinknd16.nexus.look.CardStyle.Compact) 8.dp else 12.dp),
        ) {
            items(items, key = { "${it.type}:${it.id}" }) { item ->
                when (tv.cards) {
                    com.eoinknd16.nexus.look.CardStyle.Landscape -> LandscapeCard(item, progressFor(item)) { onItem(item) }
                    com.eoinknd16.nexus.look.CardStyle.Compact -> PosterCard(item, width = (tv.posterWidthDp * 0.8f).dp, progress = progressFor(item)) { onItem(item) }
                    else -> PosterCard(item, progress = progressFor(item)) { onItem(item) }
                }
            }
        }
    }
}


/** Wide 16:9 artwork with the title on it (cinema-style themes). */
fun artOf(item: CatalogItem): String? = item.background ?: item.id.takeIf { it.startsWith("tt") }?.let { "https://images.metahub.space/background/medium/$it/img" } ?: item.poster
fun logoOf(item: CatalogItem): String? = item.id.takeIf { it.startsWith("tt") }?.let { "https://images.metahub.space/logo/medium/$it/img" }

@Composable
fun LandscapeCard(item: CatalogItem, progress: Float?, onClick: () -> Unit) {
    val tv = LookState.look.tv
    val w = (tv.posterWidthDp * 2.1f).dp
    Column(Modifier.width(w).nexusPress(onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(PosterShape).background(Nx.Deep)) {
            AsyncImage(artOf(item), item.name, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xDD000000))))
            if (tv.showTitles) Text(
                item.name, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            )
            val watchedIds by com.eoinknd16.nexus.media.Watched.ids.collectAsState()
            if (item.id in watchedIds) WatchedTick(Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        if (progress != null) GlowProgress(progress, Modifier.fillMaxWidth().padding(top = 4.dp))
    }
}

/** Row heading in the theme's style. */
@Composable
fun RowTitle(label: String, modifier: Modifier = Modifier) {
    when (LookState.look.tv.rowTitle) {
        com.eoinknd16.nexus.look.RowTitleStyle.Bold -> Text(label, modifier, style = MaterialTheme.typography.titleLarge, color = Nx.Text, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        com.eoinknd16.nexus.look.RowTitleStyle.Light -> Text(label, modifier, style = MaterialTheme.typography.headlineSmall, color = Nx.Text, fontWeight = androidx.compose.ui.text.font.FontWeight.Light)
        com.eoinknd16.nexus.look.RowTitleStyle.Caps -> Text(label.uppercase(), modifier, style = MaterialTheme.typography.labelLarge, color = Nx.Muted, letterSpacing = androidx.compose.ui.unit.TextUnit(3f, androidx.compose.ui.unit.TextUnitType.Sp))
        else -> HudLabel(label, modifier)
    }
}

/**
 * The big featured banner at the top of movies & TV (Hero layout): full-width art, the title's logo,
 * Play / Details, gently cross-fading through the first few titles.
 */
@Composable
fun HeroBanner(items: List<CatalogItem>, onOpen: (CatalogItem) -> Unit) {
    if (items.isEmpty()) return
    var index by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(items.size) { while (true) { kotlinx.coroutines.delay(7000); index = (index + 1) % items.size.coerceAtMost(6) } }
    val item = items[index % items.size]
    val wide = com.eoinknd16.nexus.ui.fx.TvMode.enabled
    val ratio = if (wide) 16f / 6.5f else 4f / 5f
    Box(Modifier.fillMaxWidth().aspectRatio(ratio).padding(bottom = 4.dp).nexusPress({ onOpen(item) })) {
        androidx.compose.animation.Crossfade(item, animationSpec = androidx.compose.animation.core.tween(900), label = "hero") { cur ->
            Box(Modifier.fillMaxWidth().aspectRatio(ratio)) {
                AsyncImage(if (wide) artOf(cur) else cur.poster ?: artOf(cur), cur.name, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0x55000000), 0.45f to Color.Transparent, 0.8f to Nx.Void.copy(alpha = 0.85f), 1f to Nx.Void)))
                Column(Modifier.align(Alignment.BottomCenter).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    var logoOk by androidx.compose.runtime.remember(cur.id) { androidx.compose.runtime.mutableStateOf(true) }
                    if (logoOk && logoOf(cur) != null) AsyncImage(logoOf(cur), cur.name, contentScale = ContentScale.Fit, onError = { logoOk = false }, modifier = Modifier.fillMaxWidth(0.7f).height(90.dp))
                    else Text(cur.name, style = MaterialTheme.typography.headlineMedium, color = Nx.Text, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(listOfNotNull(cur.year, cur.genres.take(3).joinToString(" · ").takeIf { g -> g.isNotBlank() }).joinToString("  •  "), style = MaterialTheme.typography.labelMedium, color = Nx.Muted)
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("▶  Play", color = Nx.Void, style = MaterialTheme.typography.labelLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).background(Nx.Text).nexusPress({ onOpen(cur) }).padding(horizontal = 22.dp, vertical = 10.dp))
                        Text("ⓘ  Details", color = Nx.Text, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).background(Nx.Text.copy(alpha = 0.2f)).nexusPress({ onOpen(cur) }).padding(horizontal = 22.dp, vertical = 10.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(items.size.coerceAtMost(6)) { i -> Box(Modifier.width(if (i == index % items.size) 18.dp else 6.dp).height(6.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp)).background(if (i == index % items.size) Nx.Cyan else Nx.Text.copy(alpha = 0.3f))) }
                    }
                }
            }
        }
    }
}
