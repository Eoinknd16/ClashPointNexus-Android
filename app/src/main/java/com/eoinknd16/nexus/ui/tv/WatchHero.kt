package com.eoinknd16.nexus.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.eoinknd16.nexus.media.CatalogItem
import com.eoinknd16.nexus.media.CatalogType
import com.eoinknd16.nexus.media.WatchProgress
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.theme.Nx

/**
 * The top of Watch, as in the Nexus design: what you were last watching, full
 * width over its art, with Play here and On the TV. Tapping elsewhere opens the title.
 */
@Composable
fun ContinueHero(p: WatchProgress, onOpen: (CatalogItem) -> Unit) {
    val item = CatalogItem(id = p.id, type = p.type, name = p.name, poster = p.poster)
    val wide = com.eoinknd16.nexus.ui.fx.TvMode.enabled
    val ratio = if (wide) 16f / 6.5f else 4f / 4.4f
    val left = p.durationSeconds?.let { d -> ((d - p.positionSeconds) / 60).toInt().coerceAtLeast(1) }
    val where = if (p.type == CatalogType.series && p.season != null && p.episode != null) "S${p.season} E${p.episode}" else null
    Box(Modifier.fillMaxWidth().aspectRatio(ratio).nexusPress({ onOpen(item) })) {
        AsyncImage(artOf(item), item.name, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0x66000000), 0.35f to Color.Transparent, 0.72f to Nx.Void.copy(alpha = 0.88f), 1f to Nx.Void)))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "CONTINUE", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Nx.Cyan).padding(horizontal = 7.dp, vertical = 3.dp),
                )
                Text(listOfNotNull(where, left?.let { "$it min left" }).joinToString("  ·  "), color = Nx.Text.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
            }
            var logoOk by remember(item.id) { mutableStateOf(true) }
            if (logoOk && logoOf(item) != null) {
                AsyncImage(logoOf(item), item.name, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart, onError = { logoOk = false }, modifier = Modifier.fillMaxWidth(0.72f).height(72.dp))
            } else {
                Text(item.name, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Black, color = Nx.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Nx.Text.copy(alpha = 0.18f))) {
                Box(Modifier.fillMaxWidth(p.fraction.coerceIn(0f, 1f)).height(4.dp).background(Nx.Cyan))
            }
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "▶  Play" + (where?.let { " $it" } ?: ""), color = Nx.Void, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Nx.Text)
                        .nexusPress({ AutoPlay.request(item.type, item.id, onTv = false); onOpen(item) }).padding(vertical = 14.dp),
                )
                if (!wide) {
                    Text(
                        "On the TV", color = Nx.Text, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Nx.Text.copy(alpha = 0.16f))
                            .nexusPress({ AutoPlay.request(item.type, item.id, onTv = true); onOpen(item) }).padding(horizontal = 18.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }
}
