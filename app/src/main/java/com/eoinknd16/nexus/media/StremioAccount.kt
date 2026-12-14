package com.eoinknd16.nexus.media

import com.eoinknd16.nexus.core.Http
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.Instant

/** Saved after logging in. Only the auth key is kept -- never the password. */
@Serializable
data class StremioAccountState(
    val authKey: String = "",
    val email: String = "",
    val lastSyncAt: Long = 0,
) {
    val isLinked: Boolean get() = authKey.isNotBlank()
}

/** What an import brought in, for the summary line in Settings. */
data class StremioImportResult(
    val addons: Int,
    val skippedAddons: List<String>,
    val libraryItems: Int,
    val inProgress: Int,
)

/**
 * Stremio's account API (api.strem.io) -- the same calls the official apps
 * make: log in for an auth key, read the account's installed addon
 * collection (in the user's own order, each with its full manifest), and
 * read the library, whose items carry watch state (position, duration,
 * last-watched episode) -- that's where Continue Watching comes from.
 */
object StremioAccount {
    private const val API = "https://api.strem.io/api"

    class StremioApiException(message: String) : Exception(message)

    private suspend fun call(method: String, body: JsonObject): JsonObject {
        val raw = Http.postJson("$API/$method", body.toString(), timeoutMs = 20_000)
        val root = Http.json.parseToJsonElement(raw).jsonObject
        (root["error"] as? JsonObject)?.let { err ->
            throw StremioApiException((err["message"] as? JsonPrimitive)?.contentOrNull ?: "Addon account error")
        }
        return root
    }

    suspend fun login(email: String, password: String): String {
        val root = call(
            "login",
            buildJsonObject {
                put("type", "Login")
                put("email", email.trim())
                put("password", password)
                put("facebook", false)
            },
        )
        val result = root["result"] as? JsonObject ?: throw StremioApiException("Login failed")
        return (result["authKey"] as? JsonPrimitive)?.contentOrNull ?: throw StremioApiException("No auth key returned")
    }

    /** Installed addons in the account's order. Skips ones that can't work on
     * a phone: Stremio's "local files" addon (lives on the desktop app's own
     * localhost server) and anything else pointing at localhost. */
    suspend fun addons(authKey: String): Pair<List<Addon>, List<String>> {
        val root = call(
            "addonCollectionGet",
            buildJsonObject {
                put("type", "AddonCollectionGet")
                put("authKey", authKey)
                put("update", true)
            },
        )
        val list = ((root["result"] as? JsonObject)?.get("addons") as? JsonArray) ?: return emptyList<Addon>() to emptyList()
        val skipped = mutableListOf<String>()
        val addons = list.mapNotNull { e ->
            val entry = e as? JsonObject ?: return@mapNotNull null
            val transport = (entry["transportUrl"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val manifest = entry["manifest"] as? JsonObject ?: return@mapNotNull null
            val name = (manifest["name"] as? JsonPrimitive)?.contentOrNull ?: transport
            if (Regex("^https?://(127\\.0\\.0\\.1|localhost)", RegexOption.IGNORE_CASE).containsMatchIn(transport)) {
                skipped += name
                return@mapNotNull null
            }
            StremioProtocol.parseManifest(manifest, transport, fromStremio = true)
        }.distinctBy { it.url }
        return addons to skipped
    }

    /**
     * Writes watch progress back to the account (what the official apps do), so Stremio and other
     * Nexus devices see where you got to. Updates the existing library item, or adds a hidden
     * ("temp") one so it shows in Continue Watching without adding it to the library.
     */
    suspend fun pushProgress(authKey: String, p: WatchProgress, videoIds: List<String>? = null) {
        val existing = runCatching {
            val root = call("datastoreGet", buildJsonObject {
                put("authKey", authKey); put("collection", "libraryItem"); put("all", false)
                putJsonArray("ids") { add(kotlinx.serialization.json.JsonPrimitive(p.id)) }
            })
            ((root["result"] as? JsonArray)?.firstOrNull() as? JsonObject)
        }.getOrNull()
        val now = Instant.now().toString()
        val oldState = existing?.get("state") as? JsonObject
        fun num(k: String) = (oldState?.get(k) as? JsonPrimitive)?.doubleOrNull ?: 0.0
        val videoId = p.episodeId ?: p.id
        val sameVideo = ((oldState?.get("video_id") as? JsonPrimitive)?.contentOrNull ?: p.id) == videoId
        // Finished (90%+): count it as watched, like the official apps (and tick the episode).
        val finished = p.fraction >= 0.9f
        val wasFinished = sameVideo && num("duration") > 0 && num("timeOffset") >= num("duration") * 0.9
        val oldWatched = (oldState?.get("watched") as? JsonPrimitive)?.contentOrNull ?: ""
        val newWatched = if (finished && p.episodeId != null && !videoIds.isNullOrEmpty())
            WatchedBits.encode(videoIds, WatchedBits.decode(oldWatched, videoIds) + p.episodeId) else oldWatched
        val state = buildJsonObject {
            put("lastWatched", now)
            put("timeWatched", (if (sameVideo) num("timeWatched") else 0.0).toLong() + 10_000)
            put("timeOffset", (p.positionSeconds * 1000).toLong())
            put("overallTimeWatched", num("overallTimeWatched").toLong() + 10_000)
            put("timesWatched", num("timesWatched").toLong() + if (finished && !wasFinished) 1 else 0)
            put("flaggedWatched", num("flaggedWatched").toLong())
            put("duration", ((p.durationSeconds ?: 0.0) * 1000).toLong())
            put("video_id", videoId)
            put("watched", newWatched)
            put("noNotif", false)
        }
        val item = buildJsonObject {
            if (existing != null) existing.forEach { (k, v) -> if (k != "state" && k != "_mtime") put(k, v) }
            else {
                put("_id", p.id); put("name", p.name); put("type", p.type.name); put("poster", p.poster ?: "")
                put("posterShape", "poster"); put("removed", true); put("temp", true); put("_ctime", now)
                putJsonObject("behaviorHints") { put("defaultVideoId", kotlinx.serialization.json.JsonNull); put("featuredVideoId", kotlinx.serialization.json.JsonNull); put("hasScheduledVideos", false) }
            }
            put("_mtime", now)
            put("state", state)
        }
        call("datastorePut", buildJsonObject {
            put("authKey", authKey); put("collection", "libraryItem")
            putJsonArray("changes") { add(item) }
        })
    }

    /** What the account says you've finished in one title: the movie itself, or its episodes. */
    suspend fun watched(authKey: String, id: String, videoIds: List<String>): Set<String> {
        val root = call("datastoreGet", buildJsonObject {
            put("authKey", authKey); put("collection", "libraryItem"); put("all", false)
            putJsonArray("ids") { add(kotlinx.serialization.json.JsonPrimitive(id)) }
        })
        val st = (((root["result"] as? JsonArray)?.firstOrNull() as? JsonObject)?.get("state") as? JsonObject) ?: return emptySet()
        fun n(k: String) = (st[k] as? JsonPrimitive)?.doubleOrNull ?: 0.0
        val out = WatchedBits.decode((st["watched"] as? JsonPrimitive)?.contentOrNull, videoIds).toMutableSet()
        if (videoIds.isEmpty() && (n("timesWatched") > 0 || n("flaggedWatched") > 0)) out += id
        return out
    }

    /** The account's addon collection exactly as Stremio stores it (for editing and writing back). */
    suspend fun rawCollection(authKey: String): JsonArray {
        val root = call(
            "addonCollectionGet",
            buildJsonObject { put("type", "AddonCollectionGet"); put("authKey", authKey); put("update", true) },
        )
        return ((root["result"] as? JsonObject)?.get("addons") as? JsonArray) ?: JsonArray(emptyList())
    }

    /** Replaces the account's addon collection (what the official apps do when you install/uninstall). */
    suspend fun setCollection(authKey: String, addons: JsonArray) {
        call(
            "addonCollectionSet",
            buildJsonObject { put("type", "AddonCollectionSet"); put("authKey", authKey); put("addons", addons) },
        )
    }

    /** [inLibrary] false = only watched ("temp") or removed: feeds Continue Watching, not the Library grid. */
    data class LibraryEntry(val item: CatalogItem, val inLibrary: Boolean, val progress: WatchProgress?)

    suspend fun library(authKey: String): List<LibraryEntry> {
        val root = call(
            "datastoreGet",
            buildJsonObject {
                put("authKey", authKey)
                put("collection", "libraryItem")
                put("all", true)
                putJsonArray("ids") {}
            },
        )
        val items = root["result"] as? JsonArray ?: return emptyList()
        return items.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
            fun bool(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull == "true"
            val id = str("_id") ?: return@mapNotNull null
            val type = str("type")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = str("name") ?: return@mapNotNull null
            // "temp" = only watched, never added; "removed" = taken out of the library.
            val removed = bool("removed")
            val temp = bool("temp")
            val item = CatalogItem(id = id, type = CatalogType(type), name = name, poster = str("poster"))

            val state = o["state"] as? JsonObject
            fun stateNum(k: String) = (state?.get(k) as? JsonPrimitive)?.doubleOrNull
            fun stateStr(k: String) = (state?.get(k) as? JsonPrimitive)?.contentOrNull
            val offsetMs = stateNum("timeOffset") ?: 0.0
            // Finished movies get their tick everywhere.
            if (type == "movie" && ((stateNum("timesWatched") ?: 0.0) > 0 || (stateNum("flaggedWatched") ?: 0.0) > 0)) Watched.mark(id)
            val durationMs = stateNum("duration")
            val videoId = stateStr("video_id")?.takeIf { it.isNotBlank() && it != id }
            val lastWatched = stateStr("lastWatched")?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                ?: str("_mtime")?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                ?: 0L
            // Episode ids look like tt123:1:4 -> season 1, episode 4.
            val parts = videoId?.split(":")
            val season = parts?.getOrNull(parts.size - 2)?.toIntOrNull()
            val episode = parts?.lastOrNull()?.toIntOrNull()
            val progress = if (offsetMs > 0 || videoId != null) {
                WatchProgress(
                    type = CatalogType(type),
                    id = id,
                    name = name,
                    poster = item.poster,
                    positionSeconds = offsetMs / 1000.0,
                    durationSeconds = durationMs?.takeIf { it > 0 }?.div(1000.0),
                    season = if (videoId != null) season else null,
                    episode = if (videoId != null) episode else null,
                    episodeId = videoId,
                    updatedAt = lastWatched,
                )
            } else null

            if (removed && progress == null) return@mapNotNull null
            LibraryEntry(item = item, inLibrary = !removed && !temp, progress = progress)
        }
    }
}
