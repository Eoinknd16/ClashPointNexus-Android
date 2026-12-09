package com.eoinknd16.nexus.support

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.KeyEvent
import com.eoinknd16.nexus.AppContainer
import com.eoinknd16.nexus.BuildConfig
import com.eoinknd16.nexus.CrashReports
import com.eoinknd16.nexus.core.Http
import com.eoinknd16.nexus.core.describe
import com.eoinknd16.nexus.media.CatalogType
import com.eoinknd16.nexus.media.StremioAccount
import com.eoinknd16.nexus.media.StremioProtocol
import com.eoinknd16.nexus.update.UpdateState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.util.UUID

/**
 * Remote support for the family's Fire TVs. Private by default: while Nexus is open (only then),
 * the TV asks Eoin's support server "anything for me?" every couple of minutes (every 2 seconds
 * while he's "live" on it), sending nothing but its ID. It only sends data (what's on screen,
 * what's playing, Stremio login, addons, problems, logs) when he asks for it, and runs the fixes
 * he sends. Problems are kept on the TV until he asks. The family never has to do anything.
 */
object Support {
    const val SERVER = "https://support.clashpointgames.com"

    // ---- Reported state ----
    @Volatile var screen: String = ""
    data class Playing(val title: String, val pos: Double, val dur: Double, val source: String, val error: String? = null)
    @Volatile var playing: Playing? = null

    /** A message from Eoin to show on screen. */
    val message = MutableStateFlow<String?>(null)
    /** Navigate somewhere (a route), e.g. a title's details. */
    val navigate = MutableSharedFlow<String>(extraBufferCapacity = 4)

    private val logBuf = ArrayDeque<String>()
    private val pendingErrors = ArrayList<JsonObject>()
    private val pendingResults = ArrayList<JsonObject>()
    @Volatile private var wantLogs = false
    @Volatile private var wantStatus = false
    @Volatile private var wake = false
    private var activity: Activity? = null

    fun log(line: String) = synchronized(logBuf) {
        val t = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        logBuf.addLast("$t $line")
        while (logBuf.size > 400) logBuf.removeFirst()
    }

    fun report(kind: String, message: String, detail: String? = null) {
        log("ERROR [$kind] $message")
        synchronized(pendingErrors) {
            if (pendingErrors.size >= 50) pendingErrors.removeAt(0)
            pendingErrors += buildJsonObject {
                put("kind", kind); put("message", message.take(500)); detail?.let { put("detail", it.take(4000)) }
            }
        }
    }

    fun start(app: Application, c: AppContainer) {
        if (BuildConfig.FLAVOR != "tv") return
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) { activity = a }
            override fun onActivityPaused(a: Activity) { if (activity === a) activity = null }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
        val prefs = app.getSharedPreferences("support", Context.MODE_PRIVATE)
        // Report a crash from the last run once.
        CrashReports.read(app)?.let { crash ->
            val h = crash.hashCode()
            if (prefs.getInt("crashSent", 0) != h) {
                report("crash", crash.lineSequence().drop(2).firstOrNull()?.take(200) ?: "The app crashed", crash)
                prefs.edit().putInt("crashSent", h).apply()
            }
        }
        log("Nexus ${BuildConfig.VERSION_NAME} started")
        c.scope.launch {
            delay(3000)
            var pollMs = 60_000L
            while (true) {
                // Only while Nexus is on screen: no contact at all when it's closed or in the background.
                while (activity == null) delay(1000)
                val next = runCatching { beat(app, c, prefs) }.getOrElse { e -> log("Support check-in failed: ${e.describe()}"); null }
                if (next != null) pollMs = next
                // Sleep, but wake early for errors or when the app comes to the front.
                var waited = 0L
                val limit = if (next == null) 120_000L else pollMs
                while (waited < limit && !wake) { delay(500); waited += 500 }
                wake = false
            }
        }
    }

    private suspend fun beat(app: Application, c: AppContainer, prefs: android.content.SharedPreferences): Long {
        var id = prefs.getString("id", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("id", it).apply() }
        var token = prefs.getString("token", null)
        if (token == null) {
            val hello = buildJsonObject {
                put("deviceId", id); put("platform", "Fire TV")
            }
            val raw = try {
                Http.postJson("$SERVER/api/device/hello", hello.toString(), timeoutMs = 15_000)
            } catch (e: com.eoinknd16.nexus.core.HttpException) {
                if (e.code == 403) { prefs.edit().remove("id").apply() } // id clash: start fresh next time
                throw e
            }
            token = (Http.json.parseToJsonElement(raw).jsonObject["token"] as? JsonPrimitive)?.contentOrNull ?: error("no token")
            prefs.edit().putString("token", token).apply()
        }

        // Data goes out only when Eoin asked for it (a status/logs request, or a fix's result).
        val sendStatus = wantStatus
        wantStatus = false
        val errors = if (sendStatus) synchronized(pendingErrors) { pendingErrors.toList().also { pendingErrors.clear() } } else emptyList()
        val results = synchronized(pendingResults) { pendingResults.toList().also { pendingResults.clear() } }
        val logs = if (wantLogs) { wantLogs = false; collectLogs() } else emptyList()
        val body = buildJsonObject {
            if (sendStatus) put("status", status(app, c))
            if (errors.isNotEmpty()) put("errors", JsonArray(errors))
            if (results.isNotEmpty()) put("results", JsonArray(results))
            if (logs.isNotEmpty()) putJsonArray("logs") { logs.forEach { add(JsonPrimitive(it)) } }
        }
        val raw = try {
            Http.postJson("$SERVER/api/device/beat", body.toString(), mapOf("Authorization" to "Bearer $token"), timeoutMs = 15_000)
        } catch (e: com.eoinknd16.nexus.core.HttpException) {
            // Put things back so they aren't lost; a 401 means the server forgot us: say hello again.
            synchronized(pendingErrors) { pendingErrors.addAll(0, errors) }
            if (sendStatus) wantStatus = true
            synchronized(pendingResults) { pendingResults.addAll(0, results) }
            if (e.code == 401) prefs.edit().remove("token").apply()
            throw e
        }
        val root = Http.json.parseToJsonElement(raw).jsonObject
        val poll = (root["pollMs"] as? JsonPrimitive)?.intOrNull?.toLong() ?: 120_000L
        val commands = (root["commands"] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
        var after: (() -> Unit)? = null
        for (cmd in commands) {
            val cid = (cmd["id"] as? JsonPrimitive)?.contentOrNull ?: continue
            val type = (cmd["type"] as? JsonPrimitive)?.contentOrNull ?: continue
            val payload = cmd["payload"] as? JsonObject ?: JsonObject(emptyMap())
            fun p(k: String) = (payload[k] as? JsonPrimitive)?.contentOrNull
            log("Fix from Eoin: $type")
            val result = runCatching {
                when (type) {
                    "status" -> { wantStatus = true; "Status coming" }
                    "message" -> { message.value = p("text") ?: ""; "Shown" }
                    "resync" -> { val r = c.media.stremioSync(); "Synced: ${r.addons} addons, ${r.libraryItems} in library" }
                    "addAddon" -> addAddon(c, p("url") ?: error("no url"))
                    "removeAddon" -> removeAddon(c, p("url") ?: error("no url"))
                    "clearCache" -> { clearCache(app); "Cache cleared" }
                    "checkUpdate" -> when (val s = c.updater.check()) {
                        is UpdateState.Available -> "Update ${s.version} found: they'll see an Install banner on the TV screen (they need to press Install, then confirm)"
                        is UpdateState.UpToDate -> "Already up to date (${BuildConfig.VERSION_NAME})"
                        is UpdateState.Failed -> error(s.message)
                        else -> "Checked"
                    }
                    "key" -> { pressKey(p("key") ?: "ok"); "Pressed ${p("key")}" }
                    "sendLogs" -> { wantLogs = true; wake = true; "Logs coming in the next check-in" }
                    "openTitle" -> openTitle(c, p("id") ?: error("no id"))
                    "restart" -> { after = { restart(app) }; "Restarting" }
                    "resetApp" -> { resetApp(app, c); after = { restart(app) }; "Reset done, restarting" }
                    "setSetting" -> error("Not supported on Fire TV yet")
                    else -> error("Unknown fix: $type")
                }
            }
            val ok = result.isSuccess
            val msg = result.getOrElse { it.describe() }
            synchronized(pendingResults) { pendingResults += buildJsonObject { put("id", cid); put("ok", ok); put("message", msg) } }
            if (!ok) log("Fix $type failed: $msg")
            // Send the result with a fresh status so Eoin sees what the fix did.
            wantStatus = true
            wake = true
        }
        after?.let {
            // Report the results first, then restart.
            runCatching { beat(app, c, prefs) }
            it()
        }
        return poll
    }

    private suspend fun status(app: Application, c: AppContainer): JsonObject {
        val account = c.media.account.value
        return buildJsonObject {
            put("version", BuildConfig.VERSION_NAME)
            put("model", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}")
            put("screen", screen)
            playing?.let { pl ->
                putJsonObject("playing") {
                    put("title", pl.title); put("pos", pl.pos); put("dur", pl.dur); put("source", pl.source); pl.error?.let { put("error", it) }
                }
            }
            putJsonObject("stremio") { put("linked", account.isLinked); put("email", account.email) }
            putJsonArray("addons") {
                c.media.addons.value.forEach { a -> add(buildJsonObject { put("name", a.name); put("url", a.url) }) }
            }
            put("network", network(app))
            put("foreground", activity != null)
        }
    }

    private fun network(app: Context): String = runCatching {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "No internet"
        when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            else -> "Connected"
        } + if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) "" else " (no internet access)"
    }.getOrDefault("?")

    private fun collectLogs(): List<String> {
        val mine = synchronized(logBuf) { logBuf.toList() }
        // The app's own Android log too (apps may read their own process's log).
        val sys = runCatching {
            val proc = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "250", "--pid=${android.os.Process.myPid()}"))
            proc.inputStream.bufferedReader().readLines().also { proc.destroy() }
        }.getOrDefault(emptyList())
        return listOf("---- Nexus log ----") + mine + listOf("---- Android log ----") + sys
    }

    // ---- Fixes -----------------------------------------------------------------------------------

    /** Adds to their Stremio account too (when linked), so the next sync doesn't undo it. */
    private suspend fun addAddon(c: AppContainer, url: String): String {
        val base = StremioProtocol.normalizeUrl(url)
        val acct = c.media.account.value
        if (acct.isLinked) {
            val manifest = Http.json.parseToJsonElement(Http.getText("$base/manifest.json", Http.ADDON_HEADERS, 12_000)).jsonObject
            val current = StremioAccount.rawCollection(acct.authKey)
            val updated = buildJsonArray {
                current.forEach { e ->
                    val t = ((e as? JsonObject)?.get("transportUrl") as? JsonPrimitive)?.contentOrNull
                    if (t == null || StremioProtocol.normalizeUrl(t) != base) add(e)
                }
                add(buildJsonObject {
                    put("transportUrl", "$base/manifest.json"); put("transportName", "")
                    put("manifest", manifest); putJsonObject("flags") {}
                })
            }
            StremioAccount.setCollection(acct.authKey, updated)
            c.media.stremioSync()
            return "Added ${(manifest["name"] as? JsonPrimitive)?.contentOrNull ?: base} to their Stremio account and TV"
        }
        val a = c.media.installAddon(base)
        return "Added ${a.name} (TV only: not logged in to Stremio)"
    }

    private suspend fun removeAddon(c: AppContainer, url: String): String {
        val base = StremioProtocol.normalizeUrl(url)
        val acct = c.media.account.value
        var fromAccount = false
        if (acct.isLinked) {
            val current = StremioAccount.rawCollection(acct.authKey)
            val updated = buildJsonArray {
                current.forEach { e ->
                    val o = e as? JsonObject
                    val t = (o?.get("transportUrl") as? JsonPrimitive)?.contentOrNull
                    val isProtected = ((o?.get("flags") as? JsonObject)?.get("protected") as? JsonPrimitive)?.contentOrNull == "true"
                    if (t != null && StremioProtocol.normalizeUrl(t) == base && !isProtected) fromAccount = true else add(e)
                }
            }
            if (fromAccount) StremioAccount.setCollection(acct.authKey, updated)
        }
        c.media.removeAddon(base)
        if (acct.isLinked) c.media.stremioSync()
        return if (fromAccount) "Removed from their Stremio account and TV" else "Removed from the TV"
    }

    private fun clearCache(app: Context) {
        app.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private suspend fun resetApp(app: Context, c: AppContainer) {
        clearCache(app)
        val (addons, library, _) = c.media.snapshot()
        c.media.restore(addons, library, emptyMap())
        c.lookStore.set(com.eoinknd16.nexus.look.Look())
        CrashReports.clear(app)
        runCatching { if (c.media.account.value.isLinked) c.media.stremioSync() }
    }

    private suspend fun openTitle(c: AppContainer, raw: String): String {
        val id = raw.trim()
        // Work out whether it's a movie or a series.
        for (type in listOf(CatalogType.movie, CatalogType.series)) {
            val m = runCatching { c.media.meta(type, id) }.getOrNull() ?: continue
            navigate.tryEmit(com.eoinknd16.nexus.ui.Routes.detail(type.name, id))
            return "Opened ${m.item.name}"
        }
        error("Couldn't find $id")
    }

    private fun pressKey(name: String) {
        val code = when (name) {
            "up" -> KeyEvent.KEYCODE_DPAD_UP
            "down" -> KeyEvent.KEYCODE_DPAD_DOWN
            "left" -> KeyEvent.KEYCODE_DPAD_LEFT
            "right" -> KeyEvent.KEYCODE_DPAD_RIGHT
            "ok" -> KeyEvent.KEYCODE_DPAD_CENTER
            "back" -> KeyEvent.KEYCODE_BACK
            "playpause" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            else -> error("Unknown key $name")
        }
        val a = activity ?: error("Nexus isn't open on the TV right now")
        a.runOnUiThread {
            a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
    }

    private fun restart(app: Context) {
        val launch = app.packageManager.getLeanbackLaunchIntentForPackage(app.packageName)
            ?: app.packageManager.getLaunchIntentForPackage(app.packageName) ?: return
        val i = Intent.makeRestartActivityTask(launch.component)
        runCatching { app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        Runtime.getRuntime().exit(0)
    }
}
