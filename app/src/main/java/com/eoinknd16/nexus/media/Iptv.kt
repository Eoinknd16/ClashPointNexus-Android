package com.eoinknd16.nexus.media

import android.content.Context
import android.util.Xml
import com.eoinknd16.nexus.core.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.GZIPInputStream

/** One M3U link the user added, with an optional XMLTV guide link. */
data class IptvPlaylist(
    val id: String, val name: String, val url: String, val epg: String = "",
    /** Groups to bring in; null means every group, including ones the provider adds later. */
    val groups: Set<String>? = null,
    /** Single channels left out, as [IptvChannel.pick] ids. */
    val hidden: Set<String> = emptySet(),
)

data class IptvChannel(
    val key: String,        // playlistId|index, stable while the playlist doesn't change
    val number: Int,
    val name: String,
    val logo: String?,
    val group: String,
    val url: String,
    val tvgId: String,
    val userAgent: String?,
    val referrer: String?,
) {
    /** Stable id for choosing channels: survives the playlist being re-ordered. */
    val pick: String get() = "$group\u0001$name"
}

data class IptvProgramme(val start: Long, val stop: Long, val title: String, val desc: String, val category: String)

data class IptvState(
    val loading: Boolean = false,
    val channels: List<IptvChannel> = emptyList(),
    val guide: Map<String, List<IptvProgramme>> = emptyMap(), // by channel key
    val error: String? = null,
    val loadedAt: Long = 0,
)

/**
 * Live TV from the user's own M3U links. Optional: the Live TV tab only shows once it's switched on.
 * Channels and the guide are cached on disk so the tab opens instantly; refreshed every few hours.
 */
object Iptv {
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var cacheDir: File
    private val mutex = Mutex()

    val playlists = MutableStateFlow<List<IptvPlaylist>>(emptyList())
    val enabled = MutableStateFlow(false)
    val favourites = MutableStateFlow<Set<String>>(emptySet())
    private val _state = MutableStateFlow(IptvState())
    val state: StateFlow<IptvState> = _state

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.getSharedPreferences("iptv", Context.MODE_PRIVATE)
        cacheDir = File(context.filesDir, "iptv").apply { mkdirs() }
        enabled.value = prefs.getBoolean("enabled", false)
        favourites.value = prefs.getStringSet("favs", emptySet())!!.toSet()
        playlists.value = runCatching {
            val a = JSONArray(prefs.getString("playlists", "[]"))
            (0 until a.length()).map { i -> a.getJSONObject(i).let { o ->
                fun set(k: String) = o.optJSONArray(k)?.let { arr -> (0 until arr.length()).map { arr.getString(it) }.toSet() }
                IptvPlaylist(o.getString("id"), o.optString("name"), o.getString("url"), o.optString("epg"), set("groups"), set("hidden") ?: emptySet())
            } }
        }.getOrDefault(emptyList())
    }

    fun setEnabled(on: Boolean) { enabled.value = on; prefs.edit().putBoolean("enabled", on).apply() }

    var lastChannel: String?
        get() = prefs.getString("last", null)
        set(v) { prefs.edit().putString("last", v).apply() }

    fun toggleFavourite(key: String) {
        favourites.value = favourites.value.let { if (key in it) it - key else it + key }
        prefs.edit().putStringSet("favs", favourites.value).apply()
    }

    private fun savePlaylists(list: List<IptvPlaylist>) {
        playlists.value = list
        prefs.edit().putString("playlists", JSONArray(list.map { p -> JSONObject().put("id", p.id).put("name", p.name).put("url", p.url).put("epg", p.epg)
            .apply { p.groups?.let { put("groups", JSONArray(it.toList())) }; if (p.hidden.isNotEmpty()) put("hidden", JSONArray(p.hidden.toList())) } }).toString()).apply()
    }

    fun add(name: String, url: String, epg: String) {
        savePlaylists(playlists.value + IptvPlaylist(System.currentTimeMillis().toString(36), name.ifBlank { "Playlist ${playlists.value.size + 1}" }, url.trim(), epg.trim()))
        setEnabled(true)
    }

    fun update(p: IptvPlaylist) = savePlaylists(playlists.value.map { if (it.id == p.id) p else it })

    /** Every channel in a playlist before your choices, for the editor. Reads the cached copy. */
    suspend fun allChannels(p: IptvPlaylist): List<IptvChannel> = withContext(Dispatchers.IO) {
        val f = File(cacheDir, "${p.id}.m3u")
        if (!f.exists()) runCatching { download(p.url, f) }
        if (!f.exists()) emptyList() else parseM3u(p.copy(groups = null, hidden = emptySet()), f.readText(), 0).first
    }
    fun remove(id: String) { savePlaylists(playlists.value.filterNot { it.id == id }); File(cacheDir, "$id.m3u").delete(); File(cacheDir, "$id.epg").delete() }

    /** Loads from cache, then from the network if the cache is older than [maxAgeMs] or [force]. */
    suspend fun load(force: Boolean = false, maxAgeMs: Long = 6 * 3600_000L) = mutex.withLock {
        withContext(Dispatchers.IO) {
            val lists = playlists.value
            if (lists.isEmpty()) { _state.value = IptvState(); return@withContext }
            _state.value = _state.value.copy(loading = true, error = null)
            val errors = mutableListOf<String>()
            val channels = mutableListOf<IptvChannel>()
            val guideUrls = mutableMapOf<String, MutableList<String>>() // playlistId -> epg urls
            for (p in lists) {
                val f = File(cacheDir, "${p.id}.m3u")
                val stale = force || !f.exists() || System.currentTimeMillis() - f.lastModified() > maxAgeMs
                if (stale) runCatching { download(p.url, f) }.onFailure { errors += "${p.name}: ${it.message ?: "couldn't load"}" }
                if (!f.exists()) continue
                val parsed = runCatching { parseM3u(p, f.readText(), channels.size) }.getOrNull() ?: continue
                channels += parsed.first
                guideUrls.getOrPut(p.id) { mutableListOf() }.apply { if (p.epg.isNotBlank()) add(p.epg) else addAll(parsed.second) }
            }
            // Show channels straight away; the guide follows.
            _state.value = _state.value.copy(channels = channels, loading = true, error = errors.firstOrNull())
            val guide = HashMap<String, List<IptvProgramme>>()
            for (p in lists) {
                val urls = guideUrls[p.id].orEmpty()
                if (urls.isEmpty()) continue
                val mine = channels.filter { it.key.startsWith(p.id + "|") }
                val f = File(cacheDir, "${p.id}.epg")
                val stale = force || !f.exists() || System.currentTimeMillis() - f.lastModified() > maxAgeMs
                if (stale) for (u in urls) { if (runCatching { download(u, f) }.isSuccess) break }
                if (!f.exists()) continue
                runCatching { guide.putAll(parseXmltv(f, mine)) }.onFailure { errors += "${p.name} guide: ${it.message}" }
            }
            _state.value = IptvState(false, channels, guide, errors.firstOrNull(), System.currentTimeMillis())
        }
    }

    private fun download(url: String, to: File) {
        val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 (Linux; Android) Nexus IPTV").build()
        Http.client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            val tmp = File(to.path + ".part")
            r.body!!.byteStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.renameTo(to)
        }
    }

    // ---------- M3U ----------

    private val attr = Regex("""([\w-]+)="([^"]*)"""")

    /** Returns the channels and any guide links named in the #EXTM3U header. */
    fun parseM3u(p: IptvPlaylist, text: String, startNumber: Int): Pair<List<IptvChannel>, List<String>> {
        val out = mutableListOf<IptvChannel>()
        val epg = mutableListOf<String>()
        var info: String? = null
        var group: String? = null
        var ua: String? = null
        var ref: String? = null
        var i = 0
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTM3U") -> attr.findAll(line).forEach { m ->
                    if (m.groupValues[1] in setOf("url-tvg", "x-tvg-url", "tvg-url")) epg += m.groupValues[2].split(',').map { it.trim() }.filter { it.isNotEmpty() }
                }
                line.startsWith("#EXTINF") -> info = line
                line.startsWith("#EXTGRP:") -> group = line.substringAfter(':').trim()
                line.startsWith("#EXTVLCOPT:http-user-agent=") -> ua = line.substringAfter('=')
                line.startsWith("#EXTVLCOPT:http-referrer=") || line.startsWith("#EXTVLCOPT:http-referer=") -> ref = line.substringAfter('=')
                line.startsWith("#") -> {}
                else -> {
                    val inf = info ?: ""
                    val a = attr.findAll(inf).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    val name = inf.substringAfterLast("\",", "").ifBlank { inf.substringAfter(',', "") }.trim()
                        .ifBlank { a["tvg-name"] ?: "Channel ${i + 1}" }
                    out += IptvChannel(
                        key = "${p.id}|$i",
                        number = a["tvg-chno"]?.toIntOrNull() ?: -1,
                        name = name,
                        logo = a["tvg-logo"]?.takeIf { it.isNotBlank() },
                        group = a["group-title"]?.takeIf { it.isNotBlank() } ?: group ?: "Other",
                        url = line,
                        tvgId = a["tvg-id"]?.takeIf { it.isNotBlank() } ?: a["tvg-name"] ?: name,
                        userAgent = a["user-agent"] ?: ua,
                        referrer = a["referrer"] ?: ref,
                    )
                    i++; info = null; group = null; ua = null; ref = null
                }
            }
        }
        val kept = out.filter { (p.groups == null || it.group in p.groups) && it.pick !in p.hidden }
        // Number what's left in order, unless the playlist gives its own numbers.
        return kept.mapIndexed { i, c -> if (c.number >= 0) c else c.copy(number = startNumber + i + 1) } to epg
    }

    // ---------- XMLTV ----------

    private val xmltvTime = ThreadLocal.withInitial { SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US) }
    private fun time(s: String): Long? {
        val t = s.trim()
        return runCatching {
            if (t.length > 14) xmltvTime.get()!!.parse(t)!!.time
            else SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.parse(t.padEnd(14, '0'))!!.time
        }.getOrNull()
    }

    private fun open(f: File): InputStream {
        val b = BufferedInputStream(f.inputStream(), 64 * 1024)
        b.mark(2)
        val gz = b.read() == 0x1f && b.read() == 0x8b
        b.reset()
        return if (gz) BufferedInputStream(GZIPInputStream(b, 64 * 1024), 64 * 1024) else b
    }

    private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9]"), "")

    /** Keeps only the next day or so for channels we actually have, so big guides stay cheap. */
    fun parseXmltv(f: File, channels: List<IptvChannel>): Map<String, List<IptvProgramme>> {
        val byId = HashMap<String, MutableList<IptvChannel>>()
        channels.forEach { byId.getOrPut(it.tvgId.lowercase()) { mutableListOf() } += it; byId.getOrPut(norm(it.name)) { mutableListOf() } += it }
        val idMap = HashMap<String, List<IptvChannel>>() // xmltv channel id -> our channels
        val from = System.currentTimeMillis() - 3 * 3600_000L
        val to = System.currentTimeMillis() + 30 * 3600_000L
        val out = HashMap<String, MutableList<IptvProgramme>>()
        open(f).use { input ->
            val p = Xml.newPullParser()
            p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            p.setInput(input, null)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) when (p.name) {
                    "channel" -> {
                        val id = p.getAttributeValue(null, "id") ?: ""
                        val names = mutableListOf<String>()
                        while (!(p.next() == XmlPullParser.END_TAG && p.name == "channel")) {
                            if (p.eventType == XmlPullParser.START_TAG && p.name == "display-name") names += p.nextText()
                        }
                        val hit = (listOf(id.lowercase()) + names.map { norm(it) } + names.map { it.lowercase() }).firstNotNullOfOrNull { byId[it] }
                        if (hit != null) idMap[id] = hit
                    }
                    "programme" -> {
                        val ch = p.getAttributeValue(null, "channel") ?: ""
                        val ours = idMap[ch] ?: byId[ch.lowercase()]
                        val start = time(p.getAttributeValue(null, "start") ?: "")
                        val stop = time(p.getAttributeValue(null, "stop") ?: "")
                        if (ours == null || start == null || start > to || (stop ?: start) < from) {
                            skip(p)
                        } else {
                            var title = ""; var desc = ""; var cat = ""
                            while (!(p.next() == XmlPullParser.END_TAG && p.name == "programme")) {
                                if (p.eventType == XmlPullParser.START_TAG) when (p.name) {
                                    "title" -> if (title.isEmpty()) title = p.nextText()
                                    "desc" -> if (desc.isEmpty()) desc = p.nextText()
                                    "category" -> if (cat.isEmpty()) cat = p.nextText()
                                }
                            }
                            val prog = IptvProgramme(start, stop ?: (start + 1800_000L), title, desc, cat)
                            ours.forEach { out.getOrPut(it.key) { mutableListOf() } += prog }
                        }
                    }
                }
                ev = p.next()
            }
        }
        return out.mapValues { (_, v) -> v.sortedBy { it.start }.distinctBy { it.start } }
    }

    private fun skip(p: XmlPullParser) {
        var depth = 1
        while (depth > 0) when (p.next()) {
            XmlPullParser.START_TAG -> depth++
            XmlPullParser.END_TAG -> depth--
            XmlPullParser.END_DOCUMENT -> return
        }
    }

    fun nowNext(key: String, at: Long = System.currentTimeMillis()): Pair<IptvProgramme?, IptvProgramme?> {
        val list = _state.value.guide[key] ?: return null to null
        val i = list.indexOfFirst { at >= it.start && at < it.stop }
        return if (i >= 0) list[i] to list.getOrNull(i + 1) else null to list.firstOrNull { it.start > at }
    }
}
