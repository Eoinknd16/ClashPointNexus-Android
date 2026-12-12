package com.eoinknd16.nexus.media

import android.content.Context
import org.json.JSONObject

/**
 * The source you last played for each show, so the next episode can start the same one.
 * Matched by Stremio's binge group when the addon gives one, else addon + name + resolution.
 */
object LastSource {
    private var prefs: android.content.SharedPreferences? = null
    fun init(context: Context) { if (prefs == null) prefs = context.getSharedPreferences("last_source", Context.MODE_PRIVATE) }

    fun remember(showId: String, s: StreamOption) {
        val p = prefs ?: return
        p.edit().putString(showId, JSONObject().put("addon", s.addonName).put("group", s.group ?: "").put("name", s.name ?: "").put("res", s.resolution ?: "").toString()).apply()
    }

    /** Index in [list] of the source used last time for [showId], or -1. */
    fun find(showId: String, list: List<StreamOption>): Int {
        val raw = prefs?.getString(showId, null) ?: return -1
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return -1
        val group = o.optString("group").ifBlank { null }
        return list.indexOfFirst { s ->
            if (group != null && s.group != null) s.group == group
            else s.addonName == o.optString("addon") && (s.name ?: "") == o.optString("name") && (s.resolution ?: "") == o.optString("res")
        }
    }

    fun usedLast(showId: String, s: StreamOption): Boolean {
        val i = find(showId, listOf(s)); return i == 0
    }
}
