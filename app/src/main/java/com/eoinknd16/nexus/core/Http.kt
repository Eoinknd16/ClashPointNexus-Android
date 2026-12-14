package com.eoinknd16.nexus.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class HttpException(val code: Int, message: String) : IOException(message)

/** One shared client + JSON config for the whole app. */
object Http {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
        encodeDefaults = true
    }

    /**
     * Our own servers (support, Markets) always try the VPS's address first. Some mobile networks still
     * hand out an old parking address for clashpointgames.com, or none at all; this sidesteps that.
     * The certificate is still checked against the real name, so it stays secure.
     */
    private val ownDns = object : okhttp3.Dns {
        private val vps = java.net.InetAddress.getByAddress("clashpointgames.com", byteArrayOf(130.toByte(), 162.toByte(), 188.toByte(), 190.toByte()))
        override fun lookup(hostname: String): List<java.net.InetAddress> {
            val system = runCatching { okhttp3.Dns.SYSTEM.lookup(hostname) }
            if (hostname == "clashpointgames.com" || hostname.endsWith(".clashpointgames.com")) {
                val rest = system.getOrDefault(emptyList()).filterNot { it.address.contentEquals(vps.address) }
                return listOf(java.net.InetAddress.getByAddress(hostname, vps.address)) + rest
            }
            return system.getOrThrow()
        }
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .dns(ownDns)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** Same headers the PC build sends to third-party addon servers (see
     * PC src/main/stremio/addonHttp.ts) -- some addon hosts reject bare
     * clients with no User-Agent as bots. */
    val ADDON_HEADERS = mapOf(
        "User-Agent" to "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
        "Accept" to "application/json",
    )

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    suspend fun getText(
        url: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = 10_000,
    ): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
        client.newBuilder().callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            // Requests that wait on the server (support check-ins hold up to 25s) must not trip the
            // 15s "no data" limit first: allow silence for as long as the whole call may take.
            .readTimeout(maxOf(15_000L, timeoutMs), TimeUnit.MILLISECONDS).build()
            .newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw HttpException(response.code, "HTTP ${response.code}")
                response.body?.string() ?: ""
            }
    }

    suspend fun postJson(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = 10_000,
    ): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .post(body.toRequestBody(JSON_MEDIA))
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        client.newBuilder().callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            // Requests that wait on the server (support check-ins hold up to 25s) must not trip the
            // 15s "no data" limit first: allow silence for as long as the whole call may take.
            .readTimeout(maxOf(15_000L, timeoutMs), TimeUnit.MILLISECONDS).build()
            .newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw HttpException(response.code, "HTTP ${response.code}")
                response.body?.string() ?: ""
            }
    }
}

fun Throwable.describe(): String = when (this) {
    is HttpException -> "HTTP $code"
    is java.net.SocketTimeoutException -> "timed out"
    is java.net.UnknownHostException -> "host not found"
    is java.net.ConnectException -> "connection refused"
    else -> message ?: javaClass.simpleName
}
