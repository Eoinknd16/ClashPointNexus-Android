package com.eoinknd16.nexus.media

import com.eoinknd16.nexus.core.Http
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.net.URI
import java.net.URLEncoder

/**
 * The open Stremio addon protocol, ported from the PC build's
 * src/main/stremio/{cinemeta,addonManifest,addonCatalog,addonMeta,
 * streamAddons,streamId,streamMeta}.ts. Plain HTTP + JSON, so it runs the
 * same on the phone; parsing is deliberately tolerant (manual JsonObject
 * walking rather than strict DTOs) because third-party addons vary wildly.
 */
object StremioProtocol {
    const val CINEMETA = "https://v3-cinemeta.strem.io"
    const val OPENSUBTITLES = "https://opensubtitles-v3.strem.io"
    private const val COLLECTION_URL = "https://api.strem.io/addonscollection.json"

    /** Accepts either an addon's base URL or its full manifest.json URL. */
    fun normalizeUrl(url: String): String =
        url.trim().removeSuffix("/manifest.json").removeSuffix("/")
            .replace(Regex("^stremio://"), "https://")

    /** Episode ids look like "tt123:1:4" -- encode each part, keep the colons. */
    fun encodeId(id: String): String = id.split(":").joinToString(":") { enc(it) }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    // ---- JSON helpers -------------------------------------------------------

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.strList(key: String): List<String> =
        (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
    private fun JsonObject.arr(key: String): List<JsonObject> =
        (this[key] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

    private suspend fun getJson(url: String, addonHeaders: Boolean, timeoutMs: Long = 10_000): JsonElement =
        Http.json.parseToJsonElement(Http.getText(url, if (addonHeaders) Http.ADDON_HEADERS else emptyMap(), timeoutMs))

    private fun parseItem(meta: JsonObject, fallbackType: CatalogType): CatalogItem? {
        val id = meta.str("id") ?: return null
        val name = meta.str("name") ?: return null
        val type = when (meta.str("type")) {
            "movie" -> CatalogType.movie
            "series" -> CatalogType.series
            else -> fallbackType
        }
        return CatalogItem(
            id = id,
            type = type,
            name = name,
            poster = meta.str("poster"),
            background = meta.str("background"),
            description = meta.str("description"),
            year = meta.str("year") ?: meta.str("releaseInfo"),
            genres = meta.strList("genres").ifEmpty { meta.strList("genre") },
            imdbRating = meta.str("imdbRating"),
        )
    }

    // ---- Catalogs -----------------------------------------------------------

    /** /catalog/{type}/{id}[/extra].json against Cinemeta or any catalog addon. */
    suspend fun catalog(
        baseUrl: String,
        type: CatalogType,
        catalogId: String,
        genre: String? = null,
        search: String? = null,
        skip: Int = 0,
        addonHeaders: Boolean = baseUrl != CINEMETA,
    ): List<CatalogItem> {
        val extras = buildList {
            if (search != null) add("search=${enc(search)}")
            if (genre != null) add("genre=${enc(genre)}")
            if (skip > 0) add("skip=$skip")
        }
        val suffix = if (extras.isEmpty()) "" else "/" + extras.joinToString("&")
        val url = "${normalizeUrl(baseUrl)}/catalog/${type.name}/${enc(catalogId)}$suffix.json"
        val root = getJson(url, addonHeaders).jsonObject
        return root.arr("metas").mapNotNull { parseItem(it, type) }
    }

    // ---- Meta ---------------------------------------------------------------

    suspend fun meta(type: CatalogType, id: String, baseUrl: String = CINEMETA): MetaDetail? {
        val url = "${normalizeUrl(baseUrl)}/meta/${type.name}/${enc(id)}.json"
        val meta = (getJson(url, baseUrl != CINEMETA, 8_000).jsonObject["meta"] as? JsonObject) ?: return null
        val item = parseItem(meta, type) ?: return null
        val episodes = meta.arr("videos").mapNotNull { v ->
            val vid = v.str("id") ?: return@mapNotNull null
            val season = v.int("season") ?: return@mapNotNull null
            val episode = v.int("episode") ?: v.int("number") ?: return@mapNotNull null
            Episode(
                id = vid,
                season = season,
                episode = episode,
                name = v.str("name") ?: v.str("title") ?: "Episode $episode",
                overview = v.str("overview") ?: v.str("description"),
                thumbnail = v.str("thumbnail"),
                released = v.str("released"),
            )
        }.distinctBy { it.id }.sortedWith(compareBy<Episode>({ seasonSortKey(it.season) }, { it.episode }))
        return MetaDetail(
            item = item,
            runtime = meta.str("runtime"),
            cast = meta.strList("cast"),
            director = meta.strList("director"),
            released = meta.str("released"),
            episodes = episodes,
        )
    }

    // ---- Manifests / addon store -------------------------------------------

    suspend fun manifest(addonUrl: String): Addon {
        val base = normalizeUrl(addonUrl)
        return parseManifest(getJson("$base/manifest.json", true, 8_000).jsonObject, base)
    }

    /** Shared by manual installs and Stremio account import (whose collection
     * already carries each addon's full manifest, so nothing is re-fetched). */
    fun parseManifest(m: JsonObject, baseUrl: String, fromStremio: Boolean = false): Addon {
        val base = normalizeUrl(baseUrl)
        val rules = (m["resources"] as? JsonArray)?.mapNotNull { r ->
            val o = r as? JsonObject ?: return@mapNotNull null
            ResourceRule(
                name = o.str("name") ?: return@mapNotNull null,
                types = (o["types"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
                idPrefixes = (o["idPrefixes"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            )
        } ?: emptyList()
        return Addon(
            name = m.str("name") ?: runCatching { URI(base).host }.getOrNull() ?: base,
            url = base,
            resources = resourceNames(m),
            catalogs = m.arr("catalogs").mapNotNull { c ->
                val type = c.str("type")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val id = c.str("id") ?: return@mapNotNull null
                val extras = c.arr("extra")
                val required = extras.any { e -> (e["isRequired"] as? JsonPrimitive)?.contentOrNull == "true" } ||
                    c.strList("extraRequired").isNotEmpty()
                val searchable = extras.any { it.str("name") == "search" } || "search" in c.strList("extraSupported")
                AddonCatalogRef(CatalogType(type), id, c.str("name") ?: id, requiresExtra = required, searchable = searchable)
            },
            logo = m.str("logo"),
            types = (m["types"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            idPrefixes = (m["idPrefixes"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            rules = rules,
            fromStremio = fromStremio,
        )
    }

    private fun resourceNames(manifest: JsonObject): List<String> =
        (manifest["resources"] as? JsonArray)?.mapNotNull { r ->
            when (r) {
                is JsonPrimitive -> r.contentOrNull
                is JsonObject -> r.str("name")
                else -> null
            }
        } ?: emptyList()

    /** Stremio's own public addon collection -- same source as the PC's Addon Store. */
    suspend fun communityAddons(): List<CommunityAddon> {
        val root = getJson(COLLECTION_URL, false, 15_000).jsonArray
        return root.mapNotNull { e ->
            val entry = e as? JsonObject ?: return@mapNotNull null
            val transport = entry.str("transportUrl") ?: return@mapNotNull null
            val m = entry["manifest"] as? JsonObject ?: return@mapNotNull null
            CommunityAddon(
                id = m.str("id") ?: return@mapNotNull null,
                name = m.str("name") ?: return@mapNotNull null,
                description = m.str("description") ?: "",
                logo = m.str("logo"),
                types = m.strList("types"),
                resources = resourceNames(m),
                transportUrl = normalizeUrl(transport),
            )
        }.distinctBy { it.transportUrl }
    }

    // ---- Streams ------------------------------------------------------------

    data class RawStream(
        val title: String,
        val url: String?,
        val infoHash: String?,
        val fileIdx: Int?,
        val headers: Map<String, String>,
        val externalUrl: String?,
        /** Stremio's "binge group": the same source family across episodes. */
        val group: String? = null,
        val name: String? = null,
    )

    suspend fun streams(addonUrl: String, type: CatalogType, id: String): List<RawStream> {
        val url = "${normalizeUrl(addonUrl)}/stream/${type.name}/${encodeId(id)}.json"
        val root = getJson(url, true, 12_000).jsonObject
        return root.arr("streams").map { s ->
            // Addons put the useful release text in either field; join both like Stremio does.
            val name = s.str("name")
            val title = s.str("title") ?: s.str("description")
            val hints = s["behaviorHints"] as? JsonObject
            val proxy = (hints?.get("proxyHeaders") as? JsonObject)?.get("request") as? JsonObject
            val headers = proxy?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }?.toMap() ?: emptyMap()
            RawStream(
                title = listOfNotNull(name, title).joinToString("\n").ifBlank { "Stream" },
                url = s.str("url"),
                infoHash = s.str("infoHash"),
                fileIdx = s.int("fileIdx"),
                headers = headers,
                externalUrl = s.str("externalUrl") ?: s.str("ytId")?.let { "https://www.youtube.com/watch?v=$it" },
                group = (hints?.get("bingeGroup") as? JsonPrimitive)?.contentOrNull,
                name = name?.lineSequence()?.firstOrNull(),
            )
        }
    }

    // ---- Subtitles ----------------------------------------------------------

    suspend fun subtitles(baseUrl: String, label: String, type: CatalogType, id: String): List<SubtitleTrack> {
        val url = "${normalizeUrl(baseUrl)}/subtitles/${type.name}/${encodeId(id)}.json"
        val root = getJson(url, baseUrl != OPENSUBTITLES, 8_000).jsonObject
        return root.arr("subtitles").mapNotNull { s ->
            SubtitleTrack(
                id = "$label:${s.str("id") ?: return@mapNotNull null}",
                lang = s.str("lang") ?: "und",
                url = s.str("url") ?: return@mapNotNull null,
            )
        }
    }
}

/** Best-effort release-title parsing, ported from PC src/main/stremio/streamMeta.ts. */
object StreamMeta {
    private val RESOLUTIONS = listOf(
        Regex("2160p|\\b4k\\b", RegexOption.IGNORE_CASE) to "4K",
        Regex("1440p", RegexOption.IGNORE_CASE) to "1440p",
        Regex("1080p", RegexOption.IGNORE_CASE) to "1080p",
        Regex("720p", RegexOption.IGNORE_CASE) to "720p",
        Regex("480p", RegexOption.IGNORE_CASE) to "480p",
    )

    fun resolution(text: String): String? = RESOLUTIONS.firstOrNull { it.first.containsMatchIn(text) }?.second

    // Audio language badges for a source, from flag emojis and words in its title ("ITA", "French", "MULTI"...).
    // Same rules as the TV and PC apps.
    private val LANG_WORDS = mapOf(
        "EN" to "eng english", "IT" to "ita italian italiano", "ES" to "spa spanish español espanol castellano latino esp",
        "FR" to "fre fra french français francais vf vff vfq vfi truefrench vostfr", "DE" to "ger deu german deutsch",
        "PT" to "por portuguese português portugues dublado ptbr", "RU" to "rus russian", "UK" to "ukr ukrainian",
        "HI" to "hin hindi", "TA" to "tamil tam", "TE" to "telugu tel", "JA" to "jpn japanese jap", "KO" to "kor korean",
        "ZH" to "chi chinese mandarin cantonese", "PL" to "pol polish polski lektor", "NL" to "dut nld dutch", "TR" to "tur turkish",
        "AR" to "ara arabic", "CS" to "cze czech", "HU" to "hun hungarian", "EL" to "gre greek", "HE" to "heb hebrew", "SV" to "swe swedish",
    )
    private val LANG_INDEX: Map<String, String> = LANG_WORDS.flatMap { (c, ws) -> ws.split(' ').map { it to c } }.toMap()
    private val LANG_FLAGS = mapOf(
        "GB" to "EN", "US" to "EN", "AU" to "EN", "CA" to "EN", "IE" to "EN", "IT" to "IT", "ES" to "ES", "MX" to "ES", "AR" to "ES",
        "FR" to "FR", "DE" to "DE", "PT" to "PT", "BR" to "PT", "RU" to "RU", "UA" to "UK", "IN" to "HI", "JP" to "JA", "KR" to "KO",
        "CN" to "ZH", "TW" to "ZH", "HK" to "ZH", "PL" to "PL", "NL" to "NL", "TR" to "TR", "SA" to "AR", "AE" to "AR", "EG" to "AR",
        "CZ" to "CS", "HU" to "HU", "GR" to "EL", "IL" to "HE", "SE" to "SV",
    )

    /** Short codes ("IT", "EN", "MULTI"); empty when the title doesn't say. */
    fun languages(text: String): List<String> {
        val out = linkedSetOf<String>()
        var multi = false
        // Flag emojis: pairs of regional-indicator letters.
        val cps = text.codePoints().toArray()
        var i = 0
        while (i < cps.size - 1) {
            val a = cps[i]; val b = cps[i + 1]
            if (a in 0x1F1E6..0x1F1FF && b in 0x1F1E6..0x1F1FF) {
                val cc = "${'A' + (a - 0x1F1E6)}${'A' + (b - 0x1F1E6)}"
                LANG_FLAGS[cc]?.let(out::add); i += 2
            } else i++
        }
        if (Regex("pt[-_ .]?br", RegexOption.IGNORE_CASE).containsMatchIn(text)) out.add("PT")
        text.lowercase().split(Regex("[^a-z0-9\\u00c0-\\u024f]+")).forEach { w ->
            if (w == "multi" || w == "multilang" || w == "dual") multi = true
            LANG_INDEX[w]?.let(out::add)
        }
        if (Regex("[\\u0400-\\u04FF]").containsMatchIn(text)) out.add("RU")
        return if (multi || out.size > 2) out.take(3) + "MULTI" else out.toList()
    }
}
