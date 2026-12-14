package com.eoinknd16.nexus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.theme.Nx

/**
 * The rebuilt app's building blocks (see the "Android rebuild" mockups): big titles, quiet glass cards,
 * grouped rows and one kind of bottom sheet for every menu. Everything uses the theme's colours.
 */
object Kit {
    val Surface: Color get() = Color.White.copy(alpha = 0.055f)
    val Line: Color get() = Color.White.copy(alpha = 0.08f)
    val CardShape = RoundedCornerShape(22.dp)
}

/** A round icon button (back, search, add…). [accent] fills it with the theme colour. */
@Composable
fun KitIconButton(icon: ImageVector, label: String, accent: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).clip(CircleShape)
            .background(if (accent) Nx.Cyan else Kit.Surface)
            .then(if (accent) Modifier else Modifier.border(1.dp, Kit.Line, CircleShape))
            .nexusPress(onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (accent) Color.White else Nx.Text, modifier = Modifier.size(20.dp)) }
}

/** Big page title with an optional line under it. */
@Composable
fun KitTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, color = Nx.Text, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (subtitle != null) Text(subtitle, color = Nx.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Small caps label above a group of rows. */
@Composable
fun KitSection(text: String, right: String? = null, onRight: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), color = Nx.Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp, modifier = Modifier.weight(1f))
        if (right != null) Text(right, color = Nx.Text.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = if (onRight != null) Modifier.nexusPress(onRight) else Modifier)
    }
}

/** A quiet glass card. */
@Composable
fun KitCard(modifier: Modifier = Modifier, padding: Int = 14, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(Kit.CardShape).background(Kit.Surface).border(1.dp, Kit.Line, Kit.CardShape)
            .then(if (onClick != null) Modifier.nexusPress(onClick) else Modifier).padding(padding.dp),
        content = content,
    )
}

/** Rows grouped in one card, with a hairline between them. */
@Composable
fun KitGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(Kit.CardShape).background(Kit.Surface).border(1.dp, Kit.Line, Kit.CardShape), content = content)
}

@Composable
private fun RowBase(title: String, subtitle: String?, icon: ImageVector?, accentIcon: Boolean, divider: Boolean, onClick: (() -> Unit)?, trailing: @Composable RowScope.() -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).then(if (onClick != null) Modifier.nexusPress(onClick) else Modifier).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(if (accentIcon) Nx.Cyan else Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = if (accentIcon) Color.White else Nx.Text, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = Nx.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, color = Nx.Muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            trailing()
        }
        if (divider) HorizontalDivider(color = Kit.Line, thickness = 1.dp)
    }
}

/** A row that opens something: name, optional value on the right, and a chevron. */
@Composable
fun KitRow(title: String, subtitle: String? = null, icon: ImageVector? = null, value: String? = null, accentIcon: Boolean = false, divider: Boolean = true, onClick: () -> Unit) {
    RowBase(title, subtitle, icon, accentIcon, divider, onClick) {
        if (value != null) Text(value, color = Nx.Muted, fontSize = 13.sp, maxLines = 1)
        Text("  ›", color = Nx.Muted.copy(alpha = 0.6f), fontSize = 18.sp)
    }
}

/** A row with an on/off switch. */
@Composable
fun KitToggleRow(title: String, subtitle: String? = null, icon: ImageVector? = null, checked: Boolean, divider: Boolean = true, onChange: (Boolean) -> Unit) {
    RowBase(title, subtitle, icon, false, divider, { onChange(!checked) }) {
        Switch(
            checked, onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Nx.Cyan, checkedThumbColor = Color.White, uncheckedTrackColor = Color.White.copy(alpha = 0.18f), uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent),
        )
    }
}

/** A pill chip (filters, tabs, choices). */
@Composable
fun KitChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(36.dp).clip(CircleShape)
            .background(if (selected) Color.White else Kit.Surface)
            .then(if (selected) Modifier else Modifier.border(1.dp, Kit.Line, CircleShape))
            .nexusPress(onClick).padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (selected) Color(0xFF0A0A0D) else Nx.Text.copy(alpha = 0.8f), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}

/** A pill button: [primary] is white, [accent] is the theme colour, otherwise glass. */
@Composable
fun KitButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, primary: Boolean = false, accent: Boolean = false, onClick: () -> Unit) {
    val bg = when { primary -> Color.White; accent -> Nx.Cyan; else -> Kit.Surface }
    val fg = if (primary) Color(0xFF0A0A0D) else Color.White
    Row(
        modifier.height(48.dp).clip(CircleShape).background(bg).then(if (primary || accent) Modifier else Modifier.border(1.dp, Kit.Line, CircleShape))
            .nexusPress(onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = fg, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

/** A big square tile for a category (the You page). */
@Composable
fun KitTile(title: String, subtitle: String?, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(92.dp).clip(Kit.CardShape).background(Kit.Surface).border(1.dp, Kit.Line, Kit.CardShape).nexusPress(onClick).padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Nx.Text, modifier = Modifier.size(18.dp))
        }
        Column {
            Text(title, color = Nx.Text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = Nx.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The one kind of pop-up menu: a sheet from the bottom, with a title and rows. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun KitSheet(onDismiss: () -> Unit, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF121218),
        scrimColor = Color.Black.copy(alpha = 0.6f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(width = 40.dp, height = 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))) },
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (title != null) Text(title, color = Nx.Text, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            content()
        }
    }
}

/** Rebuilt stand-in for the HUD panel outside the home screen: a rounded glass card. */
fun Modifier.kitPanel(
    accent: Color = com.eoinknd16.nexus.ui.theme.Nx.Cyan,
    glow: Float = 0f,
    override: com.eoinknd16.nexus.look.BorderOverride? = null,
    shapeOverride: androidx.compose.ui.graphics.Shape? = null,
): Modifier {
    val shape = shapeOverride ?: RoundedCornerShape(22.dp)
    val rim = if (accent == com.eoinknd16.nexus.ui.theme.Nx.Cyan) Kit.Line else accent.copy(alpha = 0.35f)
    return this.clip(shape).background(Kit.Surface).border(1.dp, rim, shape)
}

/** Rebuilt stand-in for the theme's cut corners outside the home screen. */
fun kitShape(scale: Float = 1f): androidx.compose.ui.graphics.Shape = RoundedCornerShape((6f + 16f * scale).dp)

/** The Nexus ring logo: a sweep from the accent through peach to violet (as on the TV, PC and app icon). */
@Composable
fun NexusRing(size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, spin: Boolean = false) {
    val accent = com.eoinknd16.nexus.ui.theme.Nx.Cyan
    val angle = if (spin) {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "ring")
        t.animateFloat(0f, 360f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2400, easing = androidx.compose.animation.core.LinearEasing)), label = "spin").value
    } else 0f
    androidx.compose.foundation.Canvas(modifier.size(size).graphicsLayer { rotationZ = angle }) {
        val w = this.size.minDimension * 0.17f
        drawCircle(
            Brush.sweepGradient(listOf(accent, Color(0xFFFFB199), Color(0xFF7A5CFF), accent), center),
            radius = this.size.minDimension / 2 - w / 2,
            style = androidx.compose.ui.graphics.drawscope.Stroke(w),
        )
    }
}
