package com.eoinknd16.nexus.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.RoundedCorner
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.eoinknd16.nexus.core.Http
import com.eoinknd16.nexus.core.describe
import com.eoinknd16.nexus.look.BackdropStyle
import com.eoinknd16.nexus.look.FontChoice
import com.eoinknd16.nexus.look.Look
import com.eoinknd16.nexus.look.LookState
import com.eoinknd16.nexus.look.toSkin
import com.eoinknd16.nexus.look.with
import com.eoinknd16.nexus.ui.EmptyBlock
import com.eoinknd16.nexus.ui.LoadingBlock
import com.eoinknd16.nexus.ui.ScreenHeader
import com.eoinknd16.nexus.ui.appContainer
import com.eoinknd16.nexus.ui.fx.HoloPanel
import com.eoinknd16.nexus.ui.fx.NexusBackdrop
import com.eoinknd16.nexus.ui.fx.NexusButton
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.theme.Nx
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlinx.coroutines.launch

/** One theme from the shared community repo (the same list the PC and both TV apps show). */
data class CommunityTheme(
    val folder: String, val name: String, val author: String?, val description: String?,
    val colors: Map<String, String>, val backdrop: String, val font: String?, val hero: String?, val preview: String?,
    /** "media" (movies & shows section), "launcher" or "all". */
    val category: String = "all",
    /** Movies & TV layout: posterSize, posterRadius, titles, ratings. */
    val media: JsonObject? = null,
    /** The full Android theme (colours, type, shapes, motion, layout), if the theme has one. */
    val android: JsonObject? = null,
    /** The theme exactly as published (options patch this). */
    val raw: JsonObject = JsonObject(emptyMap()),
) {
    /** The theme's own variants, from its "options". */
    val options: List<ThemeOption> get() = (raw["options"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { ThemeOption.from(it) } ?: emptyList()
}

data class ThemeChoice(val label: String, val swatch: String?, val patch: JsonObject)
data class ThemeOption(val id: String, val label: String, val choices: List<ThemeChoice>) {
    companion object {
        fun from(e: kotlinx.serialization.json.JsonElement): ThemeOption? {
            val o = e as? JsonObject ?: return null
            fun s(x: JsonObject, k: String) = (x[k] as? JsonPrimitive)?.contentOrNull
            val choices = (o["choices"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { c ->
                val co = c as? JsonObject ?: return@mapNotNull null
                ThemeChoice(s(co, "label") ?: return@mapNotNull null, s(co, "swatch"), co["patch"] as? JsonObject ?: JsonObject(emptyMap()))
            } ?: return null
            return ThemeOption(s(o, "id") ?: return null, s(o, "label") ?: "", choices)
        }
    }
}

/** Options every theme gets (they set both the shared fields and the full Android theme). */
object CommonThemeOptions {
    private fun j(s: String) = Http.json.parseToJsonElement(s).jsonObject
    private fun accent(label: String, hex: String) = ThemeChoice(label, hex, j("""{"colors":{"accent":"$hex"},"android":{"palette":{"accent":"$hex"}}}"""))
    private fun tv(label: String, media: String, tv: String) = ThemeChoice(label, null, j("""{"media":{$media},"android":{"tv":{$tv}}}"""))
    private fun font(label: String, f: String) = ThemeChoice(label, null, j("""{"font":"$f","android":{"fonts":{"heading":"$f","body":"$f"}}}"""))
    private fun bg(label: String, style: String) = ThemeChoice(label, null, j("""{"backdrop":"${style.lowercase()}","android":{"backdrop":{"style":"$style"}}}"""))
    private fun motion(label: String, t: String) = ThemeChoice(label, null, j("""{"media":{"transition":"${t.lowercase()}"},"android":{"motion":{"screenTransition":"$t"}}}"""))
    val all = listOf(
        ThemeOption("accent", "Highlight colour", listOf(accent("Red", "#E50914"), accent("Blue", "#3D8BFF"), accent("Cyan", "#40E0FF"), accent("Green", "#3DDC97"), accent("Gold", "#D4AF37"), accent("Pink", "#FF5CA8"), accent("Purple", "#A06BFF"), accent("White", "#F5F5F7"))),
        ThemeOption("layout", "Top of movies & TV", listOf(tv("Featured banner", "\"layout\":\"hero\"", "\"layout\":\"Hero\""), tv("Rows only", "\"layout\":\"rows\"", "\"layout\":\"Rows\""), tv("Full-screen art, one row", "\"shell\":\"cinema\"", "\"layout\":\"Cinema\""))),
        ThemeOption("cards", "Cards", listOf(tv("Posters", "\"cards\":\"poster\"", "\"cards\":\"Poster\""), tv("Wide artwork", "\"cards\":\"landscape\"", "\"cards\":\"Landscape\""), tv("Compact", "\"cards\":\"compact\"", "\"cards\":\"Compact\""))),
        ThemeOption("size", "Poster size", listOf(tv("Small", "\"posterSize\":\"small\"", "\"posterWidthDp\":96"), tv("Medium", "\"posterSize\":\"medium\"", "\"posterWidthDp\":112"), tv("Large", "\"posterSize\":\"large\"", "\"posterWidthDp\":140"))),
        ThemeOption("corners", "Poster corners", listOf(tv("Square", "\"posterRadius\":0", "\"posterRadius\":0"), tv("Slight", "\"posterRadius\":6", "\"posterRadius\":6"), tv("Rounded", "\"posterRadius\":16", "\"posterRadius\":16"), tv("Round", "\"posterRadius\":26", "\"posterRadius\":26"))),
        ThemeOption("titles", "Titles under posters", listOf(tv("Show", "\"titles\":true", "\"showTitles\":true"), tv("Hide", "\"titles\":false", "\"showTitles\":false"))),
        ThemeOption("headings", "Row headings", listOf(tv("Bold", "\"rowTitle\":\"bold\"", "\"rowTitle\":\"Bold\""), tv("Light", "\"rowTitle\":\"light\"", "\"rowTitle\":\"Light\""), tv("Capitals", "\"rowTitle\":\"caps\"", "\"rowTitle\":\"Caps\""), tv("HUD", "\"rowTitle\":\"bold\"", "\"rowTitle\":\"Hud\""))),
        ThemeOption("bg", "Background", listOf(bg("Stars", "Stars"), bg("Nebula", "Nebula"), bg("Grid", "Grid"), bg("Waves", "Waves"), bg("Plain", "Plain"))),
        ThemeOption("font", "Font", listOf(font("Inter", "Inter"), font("Outfit", "Outfit"), font("Sora", "Sora"), font("Manrope", "Manrope"), font("Playfair", "Playfair"), font("Space Grotesk", "SpaceGrotesk"), font("Mono", "JetBrainsMono"))),
        ThemeOption("motion", "Screen change", listOf(motion("Fade", "Fade"), motion("Slide", "Slide"), motion("Zoom", "Scale"), motion("Rise", "Rise"), motion("Warp", "Warp"))),
    )
}

object CommunityThemes {
    const val REPO = "Eoinknd16/ClashPointNexus-Themes"
    private const val INDEX = "https://raw.githubusercontent.com/$REPO/main/index.json"

    suspend fun list(): List<CommunityTheme> {
        val root = Http.json.parseToJsonElement(Http.getText(INDEX, timeoutMs = 15_000)).jsonObject
        return root["themes"]!!.jsonArray.mapNotNull { parse(it as? JsonObject ?: return@mapNotNull null) }
    }

    fun parse(o: JsonObject): CommunityTheme? {
        fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
        return CommunityTheme(
            folder = s("folder") ?: return null, name = s("name") ?: s("folder")!!, author = s("author"), description = s("description"),
            colors = (o["colors"] as? JsonObject)?.mapValues { (it.value as? JsonPrimitive)?.contentOrNull ?: "" } ?: emptyMap(),
            backdrop = s("backdrop") ?: "stars", font = s("font"), hero = s("hero"), preview = s("preview"),
            category = s("category") ?: "all", media = o["media"] as? JsonObject, android = o["android"] as? JsonObject, raw = o,
        )
    }

    private fun merge(a: kotlinx.serialization.json.JsonElement?, b: kotlinx.serialization.json.JsonElement): kotlinx.serialization.json.JsonElement =
        if (a is JsonObject && b is JsonObject) JsonObject(a + b.mapValues { (k, v) -> merge(a[k], v) }) else b

    /** [t] with the picked choices (index per option id) laid over it. */
    fun tuned(t: CommunityTheme, picks: Map<String, Int>): CommunityTheme {
        var o: JsonObject = t.raw
        (t.options + CommonThemeOptions.all).forEach { opt -> picks[opt.id]?.let { opt.choices.getOrNull(it) }?.let { ch ->
            // Themes without a full Android part get only the shared fields (else half a palette would replace theirs).
            val patch = if (t.raw["android"] == null) JsonObject(ch.patch - "android") else ch.patch
            o = merge(o, patch) as JsonObject
        } }
        return parse(o) ?: t
    }

    // Each theme's picks are remembered, so re-applying it keeps your tweaks.
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("theme_choices", android.content.Context.MODE_PRIVATE)
    fun picks(c: android.content.Context, folder: String): Map<String, Int> =
        runCatching { Http.json.parseToJsonElement(prefs(c).getString(folder, "{}")!!).jsonObject.mapValues { (it.value as JsonPrimitive).content.toInt() } }.getOrDefault(emptyMap())
    fun savePicks(c: android.content.Context, folder: String, p: Map<String, Int>) =
        prefs(c).edit().putString(folder, JsonObject(p.mapValues { JsonPrimitive(it.value) }).toString()).apply()

    /** Colours, backdrop and font from [t] onto the current look (layout and everything else stays). */
    /** The theme as a full Android skin: its "android" part, laid over what its simple fields give. */
    fun skinOf(base: Look, t: CommunityTheme): com.eoinknd16.nexus.look.Skin {
        val simple = apply(base.copy(mediaSkin = null), t).toSkin(t.name)
        val full = t.android?.let { runCatching { Http.json.decodeFromJsonElement(com.eoinknd16.nexus.look.Skin.serializer(), it) }.getOrNull() }
            ?: return simple
        val s = simple.tv; val f = full.tv
        return com.eoinknd16.nexus.look.Skin(
            name = t.name, palette = full.palette ?: simple.palette, fonts = full.fonts ?: simple.fonts, shape = full.shape ?: simple.shape,
            backdrop = full.backdrop ?: simple.backdrop, motion = full.motion ?: simple.motion,
            tv = if (s == null || f == null) (f ?: s) else com.eoinknd16.nexus.look.TvSkin(
                f.layout ?: s.layout, f.cards ?: s.cards, f.rowTitle ?: s.rowTitle, f.posterWidthDp ?: s.posterWidthDp,
                f.posterRadius ?: s.posterRadius, f.showTitles ?: s.showTitles, f.showRatings ?: s.showRatings, f.showYear ?: s.showYear,
                f.cinemaCentered ?: s.cinemaCentered, f.cinemaRowList ?: s.cinemaRowList, f.cinemaArt ?: s.cinemaArt,
            ),
        )
    }

    enum class Where(val label: String) { Everywhere("Everywhere"), Media("Movies & TV only"), Home("Home & the rest only") }

    /** Puts [t] on the whole app, just the movies & TV section, or everything but it. */
    fun install(l: Look, t: CommunityTheme, where: Where): Look {
        val skin = skinOf(l, t)
        return when (where) {
            Where.Everywhere -> l.with(skin).copy(presetName = t.name, mediaSkin = null)
            Where.Media -> l.copy(mediaSkin = skin)
            // Keep movies & TV as it was: freeze the current look there first if it had none of its own.
            Where.Home -> l.copy(mediaSkin = l.mediaSkin ?: l.toSkin(l.presetName)).with(skin).copy(presetName = t.name)
        }
    }

    fun apply(l: Look, t: CommunityTheme): Look {
        val c = t.colors
        val p = l.palette
        return l.copy(
            presetName = t.name,
            palette = p.copy(
                accent = c["accent"] ?: p.accent, accent2 = c["accent2"] ?: p.accent2,
                background = c["bg"] ?: p.background, deep = c["surface"] ?: p.deep, panel = c["panel"] ?: c["surface"] ?: p.panel,
                text = c["text"] ?: p.text, muted = c["muted"] ?: p.muted,
                good = c["good"] ?: p.good, warn = c["warn"] ?: p.warn, danger = c["danger"] ?: p.danger,
                followWallpaper = false,
            ),
            backdrop = l.backdrop.copy(style = when (t.backdrop) {
                "nebula" -> BackdropStyle.Nebula; "grid" -> BackdropStyle.Grid; "waves" -> BackdropStyle.Waves
                "plain" -> BackdropStyle.Plain; else -> BackdropStyle.Stars
            }),
            fonts = t.font?.let { f -> FontChoice.entries.firstOrNull { it.label.equals(f, true) || it.name.equals(f.replace(" ", ""), true) } }
                ?.let { l.fonts.copy(heading = it, body = it) } ?: l.fonts,
            tv = t.media?.let { m ->
                fun s(k: String) = (m[k] as? JsonPrimitive)?.contentOrNull
                l.tv.copy(
                    posterWidthDp = when (s("posterSize")) { "small" -> 96f; "large" -> 140f; "medium" -> 112f; else -> l.tv.posterWidthDp },
                    posterRadius = s("posterRadius")?.toFloatOrNull() ?: l.tv.posterRadius,
                    showTitles = s("titles")?.toBooleanStrictOrNull() ?: l.tv.showTitles,
                    showRatings = s("ratings")?.toBooleanStrictOrNull() ?: l.tv.showRatings,
                )
            } ?: l.tv,
        )
    }

    /** The current look as a theme.json every Nexus understands (PC CSS vars included). */
    fun export(l: Look, name: String, author: String): String {
        val p = l.palette
        fun rgb(hex: String) = hex.removePrefix("#").take(6).let { h -> runCatching { "${h.substring(0, 2).toInt(16)} ${h.substring(2, 4).toInt(16)} ${h.substring(4, 6).toInt(16)}" }.getOrDefault("0 0 0") }
        val o = buildJsonObject {
            put("name", name); put("author", author)
            putJsonObject("colors") {
                put("bg", p.background); put("surface", p.deep); put("panel", p.panel); put("accent", p.accent); put("accent2", p.accent2)
                put("text", p.text); put("muted", p.muted); put("good", p.good); put("warn", p.warn); put("danger", p.danger)
            }
            put("backdrop", when (l.backdrop.style) { BackdropStyle.Nebula -> "nebula"; BackdropStyle.Grid -> "grid"; BackdropStyle.Waves -> "waves"; BackdropStyle.Plain -> "plain"; else -> "stars" })
            put("font", l.fonts.heading.label)
            putJsonObject("vars") {
                put("--color-bg", rgb(p.background)); put("--color-surface", rgb(p.deep)); put("--color-surface-hi", rgb(p.panel))
                put("--color-accent", rgb(p.accent)); put("--color-accent-2", rgb(p.accent2)); put("--color-muted", rgb(p.muted))
            }
        }
        // The full Android theme (type, shapes, motion, layout) rides along for phones and Fire TVs.
        val full = JsonObject(o + ("android" to Http.json.encodeToJsonElement(com.eoinknd16.nexus.look.Skin.serializer(), l.toSkin(name))))
        return kotlinx.serialization.json.Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), full)
    }

    /** GitHub's "new file" page with the theme filled in: one tap on Propose changes submits it. */
    fun submitUrl(name: String, json: String): String {
        val folder = name.trim().replace(Regex("[^A-Za-z0-9 _-]"), "").replace(' ', '-').ifBlank { "My-Theme" }
        return "https://github.com/$REPO/new/main/" + Uri.encode(folder) + "?filename=theme.json&value=" + Uri.encode(json)
    }
}

private fun color(hex: String?): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Gray)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CommunityThemesScreen() {
    val context = LocalContext.current
    val c = appContainer()
    var themes by remember { mutableStateOf<List<CommunityTheme>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var share by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf("media") }
    val current = LookState.look.let { LookState.base.presetName } // reading look re-runs this when themes change
    val mediaName = LookState.base.mediaSkin?.name
    var picking by remember { mutableStateOf<CommunityTheme?>(null) }
    var gallery by remember { mutableStateOf<String?>(null) }
    val nav = com.eoinknd16.nexus.ui.LocalNav.current
    LaunchedEffect(attempt) { runCatching { CommunityThemes.list() }.fold({ themes = it }, { error = it.describe() }) }

    NexusBackdrop(intensity = 0.4f) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            ScreenHeader("Themes", "Everything premade, in one place")
            val list = themes
            when {
                error != null -> EmptyBlock("Couldn't load themes", error!!) { NexusButton("Try again") { error = null; themes = null; attempt++ } }
                list == null -> LoadingBlock("Loading themes…")
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(160.dp), contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!com.eoinknd16.nexus.ui.fx.TvMode.enabled) item(span = { GridItemSpan(maxLineSpan) }) {
                        val tvs by com.eoinknd16.nexus.support.PairedTvs.list.collectAsState()
                        var same by remember { mutableStateOf(TvThemeSync.on(context)) }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nx.Text.copy(alpha = 0.06f))
                                .nexusPress({ same = !same; TvThemeSync.set(context, same) }).padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Same theme on my TVs", style = MaterialTheme.typography.titleSmall, color = Nx.Text)
                                Text(
                                    if (tvs.isEmpty()) "Pair a TV in Remote first" else "Movies & TV themes you pick here go to ${tvs.joinToString { it.name }} too",
                                    style = MaterialTheme.typography.labelSmall, color = Nx.Muted,
                                )
                            }
                            androidx.compose.material3.Switch(same, { same = it; TvThemeSync.set(context, it) })
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        HoloPanel(Modifier.fillMaxWidth(), accent = Nx.Magenta) {
                            Text("Share your look", style = MaterialTheme.typography.titleMedium, color = Nx.Text)
                            Text("Sends your colours, backdrop and font to the community. It shows up on every Nexus once it's accepted.", color = Nx.Muted, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(10.dp))
                            NexusButton("Share my look", icon = Icons.Filled.Share, accent = Nx.Magenta, filled = true) { share = true }
                        }
                    }
                    // Home screen: the layout from the Nexus design (themes then colour it like everything else).
                    if (!com.eoinknd16.nexus.ui.fx.TvMode.enabled) item(span = { GridItemSpan(maxLineSpan) }) {
                        HoloPanel(Modifier.fillMaxWidth()) {
                            Text("Home screen layout", style = MaterialTheme.typography.titleMedium, color = Nx.Text)
                            Text("The Nexus design for your home screen: its look, a big clock, Up next, Remote / Wake the PC / Movies & TV / Markets tiles and search. Your dock and Movies & TV theme stay. Undo puts your old home back.", color = Nx.Muted, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(10.dp))
                            val homeScope = androidx.compose.runtime.rememberCoroutineScope()
                            NexusButton("Use the Nexus home layout", icon = Icons.Filled.Home, filled = true) {
                                homeScope.launch {
                                    // The Nexus look comes with it (fonts, colours, filled tiles), as in the design.
                                    val nexus = runCatching { CommunityThemes.list().firstOrNull { it.folder == "Nexus" } }.getOrNull()
                                    c.editLook("Home layout") { l ->
                                        val styled = if (nexus != null) CommunityThemes.install(l, nexus, CommunityThemes.Where.Home) else l
                                        styled.copy(home = styled.home.copy(blocks = com.eoinknd16.nexus.look.HomeLayout.nexusBlocks(), showHeadings = false))
                                    }
                                }
                            }
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            com.eoinknd16.nexus.ui.KitSection("Full themes", "Swipe through ›") { gallery = "themes" }
                            Text("Colours, fonts, panels, background and the Movies & TV layout together. Each can go on your home screen, Movies & TV, or both.", color = Nx.Muted, fontSize = 12.sp)
                        }
                    }
                    items(list, key = { it.folder }) { t ->
                        ThemeCard(t, t.name == current || t.name == mediaName) { picking = t }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        val b = LookState.base
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Spacer(Modifier.height(6.dp))
                            com.eoinknd16.nexus.ui.KitSection("Pieces")
                            Text("Just one part of the look. Swipe through each on a preview, then keep the one you like.", color = Nx.Muted, fontSize = 12.sp)
                            com.eoinknd16.nexus.ui.KitGroup {
                                com.eoinknd16.nexus.ui.KitRow("Home layouts", com.eoinknd16.nexus.ui.home.HomeDesign.of(b.home.design).label, Icons.Filled.Dashboard, value = "${com.eoinknd16.nexus.ui.home.HomeDesign.entries.size}") { gallery = "homes" }
                                com.eoinknd16.nexus.ui.KitRow("Looks", b.presetName, Icons.Filled.AutoAwesome, value = "${com.eoinknd16.nexus.look.Presets.all.size}") { gallery = "presets" }
                                com.eoinknd16.nexus.ui.KitRow("Backgrounds", b.backdrop.style.label, Icons.Filled.Wallpaper, value = "${com.eoinknd16.nexus.look.BackdropStyle.entries.size}") { gallery = "backdrop" }
                                com.eoinknd16.nexus.ui.KitRow("Panels & borders", b.shape.borderStyle.label, Icons.Filled.CropSquare, value = "${com.eoinknd16.nexus.look.BorderStyle.entries.size}") { gallery = "border" }
                                com.eoinknd16.nexus.ui.KitRow("Corners", b.shape.corners.label, Icons.Filled.RoundedCorner, value = "${com.eoinknd16.nexus.look.CornerStyle.entries.size}") { gallery = "corners" }
                                com.eoinknd16.nexus.ui.KitRow("Clock fonts", b.fonts.clock.label, Icons.Filled.Schedule, value = "${com.eoinknd16.nexus.look.FontChoice.entries.size}") { gallery = "clock" }
                                com.eoinknd16.nexus.ui.KitRow("Movies & TV layouts", (b.mediaSkin?.tv?.layout ?: b.tv.layout).label, Icons.Filled.Movie, value = "${com.eoinknd16.nexus.look.TvLayout.entries.size}", divider = false) { gallery = "tvlayout" }
                            }
                            if (!com.eoinknd16.nexus.ui.fx.TvMode.enabled) {
                                Spacer(Modifier.height(6.dp))
                                com.eoinknd16.nexus.ui.KitSection("Your setups")
                                com.eoinknd16.nexus.ui.KitGroup {
                                    com.eoinknd16.nexus.ui.KitRow("Saved setups", "Whole home screens you've saved: switch between them", Icons.Filled.Bookmarks, divider = false) { nav.navigate(com.eoinknd16.nexus.ui.Routes.SETUPS) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val b = LookState.base
    fun edit(label: String, t: (com.eoinknd16.nexus.look.Look) -> com.eoinknd16.nexus.look.Look) = c.editLook(label, t)
    val close = { gallery = null }
    when (gallery) {
        "themes" -> themes?.let { list ->
            OptionGallery(
                "Full themes", list, list.firstOrNull { it.name == current } ?: list.first(), { it.name }, { t -> t.author?.let { "by $it" } },
                tryOn = { l, t -> CommunityThemes.install(l, CommunityThemes.tuned(t, CommunityThemes.picks(context, t.folder)), CommunityThemes.Where.Everywhere) },
                onDismiss = close, pickLabel = "Choose…",
            ) { t -> picking = t }
        }
        "homes" -> {
            val all = com.eoinknd16.nexus.ui.home.HomeDesign.entries
            OptionGallery(
                "Home layouts", all, com.eoinknd16.nexus.ui.home.HomeDesign.of(b.home.design), { it.label }, { it.blurb },
                tryOn = { l, v -> l.copy(home = l.home.copy(design = v.id)) }, onDismiss = close,
                preview = { com.eoinknd16.nexus.ui.home.DesignPreview(it) },
            ) { v -> edit("Home layout: ${v.label}") { it.copy(home = it.home.copy(design = v.id)) } }
        }
        "presets" -> {
            val all = com.eoinknd16.nexus.look.Presets.all
            OptionGallery("Looks", all, all.firstOrNull { it.name == b.presetName } ?: all.first(), { it.name }, { it.description }, tryOn = { l, p -> p.apply(l) }, onDismiss = close) { p -> edit("Look “${p.name}”", p.apply) }
        }
        "backdrop" -> OptionGallery("Backgrounds", com.eoinknd16.nexus.look.BackdropStyle.entries, b.backdrop.style, { it.label }, tryOn = { l, v -> l.copy(backdrop = l.backdrop.copy(style = v)) }, onDismiss = close) { v -> edit("Background") { it.copy(backdrop = it.backdrop.copy(style = v)) } }
        "border" -> OptionGallery("Panels & borders", com.eoinknd16.nexus.look.BorderStyle.entries, b.shape.borderStyle, { it.label }, tryOn = { l, v -> l.copy(shape = l.shape.copy(borderStyle = v, gradientBorder = true)) }, onDismiss = close) { v -> edit("Border style") { it.copy(shape = it.shape.copy(borderStyle = v, gradientBorder = true)) } }
        "corners" -> OptionGallery("Corners", com.eoinknd16.nexus.look.CornerStyle.entries, b.shape.corners, { it.label }, tryOn = { l, v -> l.copy(shape = l.shape.copy(corners = v)) }, onDismiss = close) { v -> edit("Corners") { it.copy(shape = it.shape.copy(corners = v)) } }
        "clock" -> OptionGallery("Clock fonts", com.eoinknd16.nexus.look.FontChoice.entries, b.fonts.clock, { it.label }, tryOn = { l, v -> l.copy(fonts = l.fonts.copy(clock = v)) }, onDismiss = close) { v -> edit("Clock font") { it.copy(fonts = it.fonts.copy(clock = v)) } }
        "tvlayout" -> {
            // Movies & TV's own theme (if any) would win, so the pick clears its layout.
            fun withLayout(l: com.eoinknd16.nexus.look.Look, v: com.eoinknd16.nexus.look.TvLayout) =
                l.copy(tv = l.tv.copy(layout = v), mediaSkin = l.mediaSkin?.let { sk -> sk.copy(tv = sk.tv?.copy(layout = null)) })
            OptionGallery(
                "Movies & TV layouts", com.eoinknd16.nexus.look.TvLayout.entries, b.mediaSkin?.tv?.layout ?: b.tv.layout, { it.label },
                tryOn = ::withLayout, onDismiss = close, preview = { TvLayoutMock(it) },
            ) { v -> edit("Movies & TV layout") { withLayout(it, v) } }
        }
    }

    picking?.let { t ->
        AlertDialog(
            onDismissRequest = { picking = null },
            title = { Text("Use ${t.name}") },
            text = {
                Column {
                    Text(
                        if (com.eoinknd16.nexus.ui.fx.TvMode.enabled) "Apply it to the whole app?" else "Where should it go? You can have one theme on your home screen and a different one in movies & TV.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(10.dp))
                    var picks by remember(t.folder) { mutableStateOf(CommunityThemes.picks(context, t.folder)) }
                    var tuning by remember { mutableStateOf(false) }
                    Text(if (tuning) "Hide options" else "Customise this theme ›", color = Nx.Cyan, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.nexusPress({ tuning = !tuning }).padding(vertical = 6.dp))
                    if (tuning) Column(Modifier.height(320.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                        (t.options + CommonThemeOptions.all).forEach { opt ->
                            Text(opt.label, color = Nx.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                (listOf<ThemeChoice?>(null) + opt.choices).forEachIndexed { i, ch ->
                                    val idx = if (ch == null) null else i - 1
                                    val on = picks[opt.id] == idx
                                    Row(
                                        Modifier.clip(RoundedCornerShape(50)).background(if (on) Nx.Cyan.copy(alpha = 0.28f) else Nx.Text.copy(alpha = 0.07f))
                                            .nexusPress({ picks = if (idx == null) picks - opt.id else picks + (opt.id to idx); CommunityThemes.savePicks(context, t.folder, picks) })
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ch?.swatch?.let { Box(Modifier.size(12.dp).clip(CircleShape).background(color(it))); Spacer(Modifier.size(6.dp)) }
                                        Text(ch?.label ?: "Theme's own", color = if (on) Nx.Text else Nx.Muted, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val options = if (com.eoinknd16.nexus.ui.fx.TvMode.enabled) listOf(CommunityThemes.Where.Everywhere) else CommunityThemes.Where.entries
                    options.forEach { w ->
                        Text(w.label, color = Nx.Text, style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nx.Text.copy(alpha = 0.06f))
                                .nexusPress({ picking = null; val tt = CommunityThemes.tuned(t, picks); c.editLook("Theme") { CommunityThemes.install(it, tt, w) }; if (w != CommunityThemes.Where.Home) TvThemeSync.push(context, t.folder) }).padding(14.dp))
                        Spacer(Modifier.height(8.dp))
                    }
                    val ms = LookState.base.mediaSkin
                    if (ms != null) Text("Movies & TV now: ${ms.name}. Tap here to make it match everywhere.", color = Nx.Muted, style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.nexusPress({ picking = null; c.editLook("Theme") { it.copy(mediaSkin = null) }; TvThemeSync.push(context, "Nexus") }).padding(vertical = 6.dp))
                }
            },
            confirmButton = { TextButton({ picking = null }) { Text("Cancel") } },
        )
    }
    if (share) {
        var name by remember { mutableStateOf("") }
        var author by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { share = false },
            title = { Text("Share your look") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it.take(40) }, label = { Text("Theme name") }, singleLine = true)
                    OutlinedTextField(author, { author = it.take(40) }, label = { Text("Your name") }, singleLine = true)
                    Text("GitHub opens with it filled in: sign in and press Propose changes. Add a picture there too if you like (hero.jpg).", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton({
                    share = false
                    val json = CommunityThemes.export(LookState.look, name.ifBlank { "My theme" }, author.ifBlank { "Anonymous" })
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CommunityThemes.submitUrl(name, json))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }, enabled = name.isNotBlank()) { Text("Open GitHub") }
            },
            dismissButton = { TextButton({ share = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ThemeCard(t: CommunityTheme, active: Boolean, onApply: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val border by animateColorAsState(if (active) Nx.Lime else color(t.colors["accent"]).copy(alpha = 0.35f), tween(250), label = "b")
    Column(Modifier.fillMaxWidth().clip(shape).background(color(t.colors["bg"])).border(if (active) 2.dp else 1.dp, border, shape).nexusPress(onApply)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f)) {
            if (t.preview != null) AsyncImage(t.preview, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(color(t.colors["accent"]), color(t.colors["accent2"])))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to color(t.colors["bg"]))))
            if (active) Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(Nx.Lime), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Check, "In use", tint = Color(0xFF06120A), modifier = Modifier.size(18.dp))
                }
            }
        }
        Column(Modifier.padding(10.dp)) {
            Text(t.name, style = MaterialTheme.typography.titleSmall, color = color(t.colors["text"]), maxLines = 1, overflow = TextOverflow.Ellipsis)
            t.author?.let { Text("by $it", style = MaterialTheme.typography.labelSmall, color = color(t.colors["muted"]), maxLines = 1) }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("accent", "accent2", "panel", "text").forEach { k -> Box(Modifier.size(16.dp).clip(CircleShape).background(color(t.colors[k])).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape)) }
            }
        }
    }
}


/** "Same theme on my TVs": a Movies & TV theme picked on the phone is sent to the TVs paired with it. */
object TvThemeSync {
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("theme_choices", android.content.Context.MODE_PRIVATE)
    fun on(c: android.content.Context) = prefs(c).getBoolean("same_on_tvs", false)
    fun set(c: android.content.Context, v: Boolean) = prefs(c).edit().putBoolean("same_on_tvs", v).apply()

    @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
    fun push(c: android.content.Context, folder: String) {
        if (!on(c)) return
        val tvs = com.eoinknd16.nexus.support.PairedTvs.list.value
        if (tvs.isEmpty()) return
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            tvs.forEach { tv -> runCatching { com.eoinknd16.nexus.support.PairedTvs.send(tv, "setTheme", mapOf("folder" to folder)) } }
        }
    }
}
