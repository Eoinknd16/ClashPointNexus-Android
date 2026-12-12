package com.eoinknd16.nexus.support

import android.content.Context
import com.eoinknd16.nexus.core.Http
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** A Samsung or Fire TV running Nexus that this phone is paired with (via its on-screen code). */
@Serializable
data class PairedTv(val deviceId: String, val token: String, val name: String, val platform: String)

/** Phone side of the TV remote: pairing and sending commands through the support server. */
object PairedTvs {
    private val _list = MutableStateFlow<List<PairedTv>>(emptyList())
    val list: StateFlow<List<PairedTv>> = _list
    private var prefs: android.content.SharedPreferences? = null
    private val ser = ListSerializer(PairedTv.serializer())

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.getSharedPreferences("paired_tvs", Context.MODE_PRIVATE)
        _list.value = runCatching { Http.json.decodeFromString(ser, prefs!!.getString("list", "[]")!!) }.getOrDefault(emptyList())
    }

    private fun store(l: List<PairedTv>) {
        _list.value = l
        prefs?.edit()?.putString("list", Http.json.encodeToString(ser, l))?.apply()
    }

    suspend fun pair(code: String, phoneName: String): PairedTv {
        val raw = try {
            Http.postJson("${Support.SERVER}/api/pair", buildJsonObject { put("code", code.filter { it.isDigit() }); put("name", phoneName) }.toString(), timeoutMs = 15_000)
        } catch (e: com.eoinknd16.nexus.core.HttpException) {
            error(if (e.code == 404) "That code is wrong or has expired: show a new one on the TV" else "Pairing failed (${e.code})")
        }
        val o = Http.json.parseToJsonElement(raw).jsonObject
        fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
        val tv = PairedTv(s("deviceId") ?: error("bad reply"), s("token") ?: error("bad reply"), s("name") ?: "TV", s("platform") ?: "TV")
        store(_list.value.filterNot { it.deviceId == tv.deviceId } + tv)
        return tv
    }

    fun rename(tv: PairedTv, name: String) = store(_list.value.map { if (it.deviceId == tv.deviceId) it.copy(name = name) else it })

    suspend fun unpair(tv: PairedTv) {
        runCatching { Http.postJson("${Support.SERVER}/api/control/${tv.deviceId}/unpair", "{}", auth(tv), 10_000) }
        store(_list.value.filterNot { it.deviceId == tv.deviceId })
    }

    private fun auth(tv: PairedTv) = mapOf("Authorization" to "Bearer ${tv.token}")

    suspend fun send(tv: PairedTv, type: String, payload: Map<String, String> = emptyMap()) {
        val body = buildJsonObject {
            put("type", type)
            put("payload", JsonObject(payload.mapValues { JsonPrimitive(it.value) }))
        }
        try {
            Http.postJson("${Support.SERVER}/api/control/${tv.deviceId}/commands", body.toString(), auth(tv), 10_000)
        } catch (e: com.eoinknd16.nexus.core.HttpException) {
            when (e.code) {
                401 -> error("This phone isn't paired with ${tv.name} any more: pair it again")
                400 -> error("The support server doesn't know this yet: run install-support.bat on the PC to update it")
                else -> throw e
            }
        }
    }

    suspend fun state(tv: PairedTv): JsonObject =
        Http.json.parseToJsonElement(Http.getText("${Support.SERVER}/api/control/${tv.deviceId}/state", auth(tv), 10_000)).jsonObject
}
