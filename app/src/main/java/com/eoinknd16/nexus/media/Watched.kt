package com.eoinknd16.nexus.media

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * What you've finished: movie ids and episode ids ("tt123:1:4"). Filled from playback on this device
 * (90%+ watched) and from the Stremio account, so a tick shows wherever you watched it.
 */
object Watched {
    private var prefs: android.content.SharedPreferences? = null
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.getSharedPreferences("watched", Context.MODE_PRIVATE)
        _ids.value = prefs!!.getStringSet("ids", emptySet())!!.toSet()
    }
    fun has(id: String) = id in _ids.value
    fun mark(ids: Collection<String>) {
        if (ids.isEmpty() || _ids.value.containsAll(ids)) return
        val next = _ids.value + ids
        _ids.value = next
        prefs?.edit()?.putStringSet("ids", next.toSet())?.apply()
    }
    fun mark(id: String) = mark(listOf(id))
    fun unmark(id: String) {
        if (id !in _ids.value) return
        val next = _ids.value - id
        _ids.value = next
        prefs?.edit()?.putStringSet("ids", next.toSet())?.apply()
    }
}

/**
 * Stremio's "watched episodes" field: "<anchor video id>:<anchor length>:<base64 zlib bitfield>",
 * one bit per video in the title's video list. Same format the official apps read and write.
 */
object WatchedBits {
    fun decode(serialized: String?, videoIds: List<String>): Set<String> {
        if (serialized.isNullOrBlank() || videoIds.isEmpty()) return emptySet()
        return runCatching {
            val parts = serialized.split(":")
            if (parts.size < 3) return emptySet()
            val buf = parts.last()
            val anchorLength = parts[parts.size - 2].toInt()
            val anchorId = parts.subList(0, parts.size - 2).joinToString(":")
            val bytes = inflate(Base64.decode(buf, Base64.DEFAULT))
            val bitLen = bytes.size * 8
            fun bit(i: Int) = i in 0 until bitLen && (bytes[i / 8].toInt() and (1 shl (i % 8))) != 0
            val idx = videoIds.indexOf(anchorId)
            val offset = if (idx >= 0) anchorLength - idx - 1 else 0
            videoIds.indices.filter { bit(it + offset) }.map { videoIds[it] }.toSet()
        }.getOrDefault(emptySet())
    }

    fun encode(videoIds: List<String>, watched: Set<String>): String {
        val bytes = ByteArray((videoIds.size + 7) / 8)
        var last = -1
        videoIds.forEachIndexed { i, id -> if (id in watched) { bytes[i / 8] = (bytes[i / 8].toInt() or (1 shl (i % 8))).toByte(); last = i } }
        val anchor = if (last >= 0) last else videoIds.lastIndex
        return "${videoIds.getOrNull(anchor) ?: ""}:${anchor + 1}:" + Base64.encodeToString(deflate(bytes), Base64.NO_WRAP)
    }

    private fun inflate(data: ByteArray): ByteArray {
        val inf = Inflater()
        inf.setInput(data)
        val out = ByteArrayOutputStream()
        val tmp = ByteArray(4096)
        while (!inf.finished()) {
            val n = inf.inflate(tmp)
            if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break
            out.write(tmp, 0, n)
        }
        inf.end()
        return out.toByteArray()
    }

    private fun deflate(data: ByteArray): ByteArray {
        val def = Deflater()
        def.setInput(data); def.finish()
        val out = ByteArrayOutputStream()
        val tmp = ByteArray(4096)
        while (!def.finished()) { val n = def.deflate(tmp); out.write(tmp, 0, n) }
        def.end()
        return out.toByteArray()
    }
}
