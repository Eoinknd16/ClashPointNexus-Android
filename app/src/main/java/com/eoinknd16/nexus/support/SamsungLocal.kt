package com.eoinknd16.nexus.support

import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import android.content.Context
import android.net.wifi.WifiManager
import android.util.Base64
import com.eoinknd16.nexus.core.Http
import com.eoinknd16.nexus.link.WakeOnLan
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/** A Samsung TV on this Wi-Fi, as the TV describes itself. */
@Serializable
data class LocalTv(val ip: String, val name: String, val mac: String, val model: String = "", val token: String = "")

/**
 * Samsung TVs' own home-network remote (the one SmartThings uses): turn the TV on, press keys,
 * open Nexus TV. Works only on the same Wi-Fi as the TV. The first time, the TV asks "Allow
 * Nexus?" on screen; after that it remembers this phone.
 *
 * Turning on needs, on the TV: Settings › General › Network › Expert settings › Power On with Mobile.
 */
object SamsungLocal {
    const val NEXUS_APP_ID = "NxsTvApp01.NexusTV"
    private var prefs: android.content.SharedPreferences? = null
    fun init(context: Context) { if (prefs == null) prefs = context.getSharedPreferences("samsung_local", Context.MODE_PRIVATE) }

    /** Which Samsung TV on the Wi-Fi a paired TV is (by the paired TV's id). */
    fun linked(deviceId: String): LocalTv? = prefs?.getString("tv:$deviceId", null)?.let { runCatching { Http.json.decodeFromString(LocalTv.serializer(), it) }.getOrNull() }
    fun link(deviceId: String, tv: LocalTv) { prefs?.edit()?.putString("tv:$deviceId", Http.json.encodeToString(LocalTv.serializer(), tv))?.apply() }
    fun unlink(deviceId: String) { prefs?.edit()?.remove("tv:$deviceId")?.apply() }

    /** Samsung TVs on this Wi-Fi (asks the network, then each TV for its details). */
    suspend fun discover(context: Context, timeoutMs: Long = 2500): List<LocalTv> = withContext(Dispatchers.IO) {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val lock = wifi.createMulticastLock("nexus-ssdp").apply { setReferenceCounted(false); acquire() }
        val ips = linkedSetOf<String>()
        try {
            MulticastSocket(null).use { s ->
                s.reuseAddress = true
                s.bind(InetSocketAddress(0))
                s.soTimeout = 400
                val group = InetAddress.getByName("239.255.255.250")
                for (st in listOf("urn:samsung.com:device:RemoteControlReceiver:1", "urn:dial-multiscreen-org:service:dial:1")) {
                    val msg = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: $st\r\n\r\n".toByteArray()
                    s.send(DatagramPacket(msg, msg.size, group, 1900))
                }
                val end = System.currentTimeMillis() + timeoutMs
                val buf = ByteArray(2048)
                while (System.currentTimeMillis() < end) {
                    val p = DatagramPacket(buf, buf.size)
                    try { s.receive(p) } catch (_: java.net.SocketTimeoutException) { continue }
                    ips += p.address.hostAddress ?: continue
                }
            }
        } catch (_: Exception) {
        } finally { lock.release() }
        ips.mapNotNull { info(it) }
    }

    /** The TV's own description (works while it's on, and on most models in network standby). */
    suspend fun info(ip: String): LocalTv? = runCatching {
        val o = Http.json.parseToJsonElement(Http.getText("http://$ip:8001/api/v2/", timeoutMs = 2500)).jsonObject
        val d = o["device"] as? JsonObject ?: return null
        fun s(k: String) = (d[k] as? JsonPrimitive)?.contentOrNull ?: ""
        LocalTv(ip = ip, name = s("name").ifBlank { (o["name"] as? JsonPrimitive)?.contentOrNull ?: "Samsung TV" }, mac = s("wifiMac"), model = s("modelName"))
    }.getOrNull()

    /** "on", "standby", or null if it doesn't answer (off, or another network). */
    suspend fun power(ip: String): String? = runCatching {
        val o = Http.json.parseToJsonElement(Http.getText("http://$ip:8001/api/v2/", timeoutMs = 2000)).jsonObject
        ((o["device"] as? JsonObject)?.get("PowerState") as? JsonPrimitive)?.contentOrNull ?: "on"
    }.getOrNull()

    /** Turn it on (Wake-on-LAN, then the power key if it's only in standby) and open Nexus TV. */
    suspend fun powerOnAndOpen(tv: LocalTv, deviceId: String?, onStep: (String) -> Unit = {}): String {
        onStep("Waking ${tv.name}…")
        repeat(3) { WakeOnLan.wake(listOfNotNull(tv.mac.takeIf { it.isNotBlank() })); delay(300) }
        // Up to ~20s for it to come up.
        var state: String? = null
        for (i in 0 until 20) {
            state = power(tv.ip)
            if (state == "on") break
            if (state == "standby" && i == 2) runCatching { key(tv, "KEY_POWER", deviceId) }
            if (i % 4 == 3) WakeOnLan.wake(listOfNotNull(tv.mac.takeIf { it.isNotBlank() }))
            delay(1000)
        }
        if (state == null) error("${tv.name} didn't wake. On the TV turn on Settings › General › Network › Expert settings › Power On with Mobile, and keep the phone on the same Wi-Fi.")
        onStep("Opening Nexus TV…")
        delay(1500)
        return openNexus(tv, deviceId)
    }

    suspend fun openNexus(tv: LocalTv, deviceId: String?): String {
        // REST launch works for installed apps on most models; the remote channel is the fallback.
        val rest = runCatching { Http.postJson("http://${tv.ip}:8001/api/v2/applications/$NEXUS_APP_ID", "{}", timeoutMs = 5000) }.isSuccess
        if (!rest) runCatching {
            channel(tv, deviceId) { ws ->
                ws.send("""{"method":"ms.channel.emit","params":{"event":"ed.apps.launch","to":"host","data":{"appId":"$NEXUS_APP_ID","action_type":"DEEP_LINK"}}}""")
            }
        }.onFailure { error("${tv.name} is on, but wouldn't open Nexus TV (${it.message})") }
        return "Nexus TV is opening on ${tv.name}"
    }

    /** Press a key the TV knows (KEY_POWER, KEY_VOLUP, KEY_HOME, …). */
    suspend fun key(tv: LocalTv, key: String, deviceId: String?) = channel(tv, deviceId) { ws ->
        ws.send("""{"method":"ms.remote.control","params":{"Cmd":"Click","DataOfCmd":"$key","Option":"false","TypeOfRemote":"SendRemoteKey"}}""")
    }

    // The TV's remote channel uses its own self-signed certificate; only these local TV calls accept it.
    private val tvClient: OkHttpClient by lazy {
        val trust = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), SecureRandom()) }
        Http.client.newBuilder().sslSocketFactory(ssl.socketFactory, trust).hostnameVerifier { host, _ -> host.matches(Regex("^(10|172|192)\\..*")) }
            .readTimeout(0, TimeUnit.MILLISECONDS).build()
    }

    // One remote channel per TV, kept open while you're using it, so each press goes straight out.
    private val sockets = java.util.concurrent.ConcurrentHashMap<String, WebSocket>()
    private val lastUse = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val connecting = kotlinx.coroutines.sync.Mutex()
    private val idleScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    /** Opens the TV's remote channel, waits for "allowed" (the TV may ask first), and keeps it open. */
    private suspend fun connect(tv: LocalTv, deviceId: String?): WebSocket {
        val name = Base64.encodeToString("Nexus".toByteArray(), Base64.NO_WRAP)
        val saved = deviceId?.let { linked(it)?.token }.orEmpty().ifBlank { tv.token }
        val url = "wss://${tv.ip}:8002/api/v2/channels/samsung.remote.control?name=$name" + if (saved.isNotBlank()) "&token=$saved" else ""
        val ready = CompletableDeferred<WebSocket>()
        val ws = tvClient.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                val o = runCatching { Http.json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                when ((o["event"] as? JsonPrimitive)?.contentOrNull) {
                    "ms.channel.connect" -> {
                        val token = ((o["data"] as? JsonObject)?.get("token") as? JsonPrimitive)?.contentOrNull
                        if (token != null && deviceId != null) link(deviceId, (linked(deviceId) ?: tv).copy(token = token))
                        ready.complete(webSocket)
                    }
                    "ms.channel.unauthorized" -> ready.completeExceptionally(IllegalStateException("the TV said no: press Allow on the TV and try again"))
                }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { sockets.remove(tv.ip, webSocket); ready.completeExceptionally(t) }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { sockets.remove(tv.ip, webSocket) }
        })
        // 30s so there's time to press Allow on the TV the first time.
        val sock = withTimeoutOrNull(30_000) { ready.await() } ?: run { ws.cancel(); error("the TV didn't answer (press Allow on the TV if it asks)") }
        sockets[tv.ip] = sock
        idleScope.launch {
            // Close it after a minute and a half of not being used.
            while (sockets[tv.ip] === sock) {
                delay(15_000)
                if (System.currentTimeMillis() - (lastUse[tv.ip] ?: 0) > 90_000) { sockets.remove(tv.ip, sock); sock.close(1000, null) }
            }
        }
        return sock
    }

    private suspend fun channel(tv: LocalTv, deviceId: String?, send: (WebSocket) -> Boolean) {
        lastUse[tv.ip] = System.currentTimeMillis()
        val sock = sockets[tv.ip] ?: connecting.withLock { sockets[tv.ip] ?: connect(tv, deviceId) }
        // A channel that went stale (TV slept, Wi-Fi blip) refuses the send: open a fresh one once.
        if (!runCatching { send(sock) }.getOrDefault(false)) {
            sockets.remove(tv.ip, sock); sock.cancel()
            if (!send(connecting.withLock { connect(tv, deviceId) })) error("${tv.name} stopped answering")
        }
    }
}
