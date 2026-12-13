package com.eoinknd16.nexus.look

import kotlinx.serialization.Serializable

/** How the movies & TV section lays itself out (set by full themes, or by hand). */
@Serializable
enum class TvLayout(val label: String) {
    Rows("Rows of posters"),
    Hero("Big featured banner + rows"),
    Cinema("Full-screen art, one row at a time"),
    Crate("Record crate"),
    Guide("TV guide"),
    Coverflow("Cover-flow"),
    Magazine("Magazine"),
    Constellation("Constellation"),
}

@Serializable
enum class CardStyle(val label: String) { Poster("Posters"), Landscape("Wide artwork"), Compact("Compact posters") }

@Serializable
enum class RowTitleStyle(val label: String) { Hud("HUD label"), Bold("Bold"), Light("Light & large"), Caps("Spaced capitals") }

/** The look-only parts of the movies & TV section a theme can set (your rows and hidden items stay yours). */
@Serializable
data class TvSkin(
    val layout: TvLayout? = null,
    val cards: CardStyle? = null,
    val rowTitle: RowTitleStyle? = null,
    val posterWidthDp: Float? = null,
    val posterRadius: Float? = null,
    val showTitles: Boolean? = null,
    val showRatings: Boolean? = null,
    val showYear: Boolean? = null,
    val cinemaCentered: Boolean? = null,
    val cinemaRowList: Boolean? = null,
    val cinemaArt: Boolean? = null,
)

/**
 * A full theme: colours, type, shapes, background, motion and the movies & TV layout. Anything left
 * out keeps what you have. Used for a separate look in the movies & TV section ([Look.mediaSkin]),
 * and as the "android" part of community themes.
 */
@Serializable
data class Skin(
    val name: String = "",
    val palette: Palette? = null,
    val fonts: Fonts? = null,
    val shape: ShapeStyle? = null,
    val backdrop: Backdrop? = null,
    val motion: Motion? = null,
    val tv: TvSkin? = null,
)

fun TvStyle.with(s: TvSkin?): TvStyle = if (s == null) this else copy(
    layout = s.layout ?: layout, cards = s.cards ?: cards, rowTitle = s.rowTitle ?: rowTitle,
    posterWidthDp = s.posterWidthDp ?: posterWidthDp, posterRadius = s.posterRadius ?: posterRadius,
    showTitles = s.showTitles ?: showTitles, showRatings = s.showRatings ?: showRatings, showYear = s.showYear ?: showYear,
    cinemaCentered = s.cinemaCentered ?: cinemaCentered, cinemaRowList = s.cinemaRowList ?: cinemaRowList,
    cinemaArt = s.cinemaArt ?: cinemaArt,
)

/** [this] with [s] laid over it. */
fun Look.with(s: Skin?): Look = if (s == null) this else copy(
    palette = s.palette ?: palette, fonts = s.fonts ?: fonts, shape = s.shape ?: shape,
    backdrop = s.backdrop ?: backdrop, motion = s.motion ?: motion, tv = tv.with(s.tv),
)

/** The current look as a full theme (for sharing). */
fun Look.toSkin(name: String) = Skin(
    name = name, palette = palette, fonts = fonts, shape = shape, backdrop = backdrop, motion = motion,
    tv = TvSkin(tv.layout, tv.cards, tv.rowTitle, tv.posterWidthDp, tv.posterRadius, tv.showTitles, tv.showRatings, tv.showYear, tv.cinemaCentered, tv.cinemaRowList, tv.cinemaArt),
)
