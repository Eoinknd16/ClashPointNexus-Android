package com.eoinknd16.nexus.web

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.eoinknd16.nexus.update.ReleaseSignature
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Nexus on Fire TV is the same app as on the Samsung TV: the Nexus TV web app (github.com/Eoinknd16/NexusTV),
 * shown full screen. A copy ships inside the APK; newer versions are downloaded from GitHub, checked to be
 * signed by us, and used from the next start, and a version that fails to start is skipped. Video goes to [NativePlayerActivity]
 * (ExoPlayer), which plays far more formats than the web view.
 */
class WebTvActivity : ComponentActivity() {
    private lateinit var web: WebView
    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("webtv", MODE_PRIVATE) }
    private val dir by lazy { File(filesDir, "web") }
    private var running = "0.0.0"

    private val player = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val d = r.data
        val pos = (d?.getLongExtra("pos", 0L) ?: 0L) / 1000.0
        val dur = (d?.getLongExtra("dur", 0L) ?: 0L) / 1000.0
        val ended = d?.getBooleanExtra("ended", false) ?: false
        val step = d?.getIntExtra("step", 0) ?: 0
        js("window.NX_nativeDone && window.NX_nativeDone($pos, $dur, $ended, $step)")
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        web = WebView(this)
        web.setBackgroundColor(Color.BLACK)
        web.isFocusable = true
        web.isFocusableInTouchMode = true
        with(web.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION") databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = true
            @Suppress("DEPRECATION") allowFileAccessFromFileURLs = true
            @Suppress("DEPRECATION") allowUniversalAccessFromFileURLs = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = "$userAgentString NexusFireTV"
        }
        web.addJavascriptInterface(Bridge(), "NXAndroid")
        web.webChromeClient = WebChromeClient()
        web.webViewClient = object : WebViewClient() {
            // Links to other sites (rare) open outside; the app itself stays in the view.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = !request.url.toString().startsWith("file:")
        }
        setContentView(web)
        web.requestFocus()
        load()
        // Look for a newer app in the background (used from the next start).
        main.postDelayed({ checkUpdate(false) }, 20_000)
    }

    private fun channel(): String = if (prefs.getString("channel", "stable") == "beta") "beta" else "stable"

    private fun bundledVersion(): String = runCatching {
        JSONObject(assets.open("web/version.json").bufferedReader().readText()).getString("version")
    }.getOrDefault("0.0.0")

    private fun downloadedVersion(): String? = runCatching {
        JSONObject(File(dir, "version.json").readText()).getString("version")
    }.getOrNull()

    private fun load() {
        val bundled = bundledVersion()
        val got = downloadedVersion()
        val bad = prefs.getString("bad", null)
        val useDownloaded = got != null && cmp(got, bundled) > 0 && bad != got && File(dir, "index.html").exists()
        running = if (useDownloaded) got!! else bundled
        web.loadUrl(if (useDownloaded) "file://${File(dir, "index.html").absolutePath}" else "file:///android_asset/web/index.html")
        // If a downloaded version doesn't start, fall back to the built-in one.
        if (useDownloaded) main.postDelayed({
            web.evaluateJavascript("!!window.NexusTV") { ok ->
                if (ok != "true") { prefs.edit().putString("bad", running).apply(); load() }
            }
        }, 12_000)
    }

    /**
     * Newer TV app code is only used once it's checked to be ours: the channel's signed manifest
     * (NexusTV's signatures branch) has to check out, and each file, downloaded from the exact
     * commit it names, has to match its hash.
     */
    private fun checkUpdate(applyNow: Boolean) {
        thread {
            val result = runCatching {
                val ch = channel()
                val m = ReleaseSignature.open(String(get("${SIGNATURES}$ch.json?t=${System.currentTimeMillis()}"), Charsets.UTF_8))
                if (m.product != "tv-web" || m.channel != ch || m.commit?.matches(Regex("[0-9a-f]{40}")) != true) {
                    throw ReleaseSignature.Invalid("Update isn't signed for this app")
                }
                val v = m.version
                if (cmp(v, running) <= 0) return@runCatching "Already up to date ($running)"
                val files = WEB_FILES.associateWith { n ->
                    val want = m.files[n] ?: throw ReleaseSignature.Invalid("Update is missing $n")
                    get("$RAW${m.commit}/app/$n").also {
                        if (ReleaseSignature.sha512(it) != want) throw ReleaseSignature.Invalid("Download didn't match its signature")
                    }
                }
                val tmp = File(filesDir, "web-new").apply { deleteRecursively(); mkdirs() }
                files.forEach { (n, b) -> File(tmp, n).writeBytes(b) }
                File(tmp, "version.json").writeText("{ \"version\": \"$v\" }")
                dir.deleteRecursively(); tmp.renameTo(dir)
                prefs.edit().remove("bad").apply()
                if (applyNow) main.postDelayed({ load() }, 800)
                "Updated to $v" + if (applyNow) ", restarting" else " (used from the next start)"
            }
            main.post {
                val ok = result.isSuccess
                val msg = result.getOrElse { it.message ?: "Couldn't check" }
                js("window.NX_updateDone && window.NX_updateDone($ok, ${JSONObject.quote(msg)})")
            }
        }
    }

    private fun get(url: String): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000; c.useCaches = false
        try {
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            return c.inputStream.use { it.readBytes() }
        } finally { c.disconnect() }
    }

    private fun js(code: String) = main.post { web.evaluateJavascript(code, null) }

    /** Remote keys the web app expects (it was written for the Samsung remote). */
    private fun sendKey(code: Int) = js("document.dispatchEvent(new KeyboardEvent('keydown',{keyCode:$code,which:$code,bubbles:true}))")

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = when (event.keyCode) {
            KeyEvent.KEYCODE_BACK -> 10009
            KeyEvent.KEYCODE_DPAD_CENTER -> 13
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> 10252
            KeyEvent.KEYCODE_MEDIA_PLAY -> 415
            KeyEvent.KEYCODE_MEDIA_PAUSE -> 19
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> 417
            KeyEvent.KEYCODE_MEDIA_REWIND -> 412
            KeyEvent.KEYCODE_MENU -> 406
            KeyEvent.KEYCODE_SEARCH -> 405
            else -> 0
        }
        if (code == 0) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN) sendKey(code)
        return true
    }

    inner class Bridge {
        @JavascriptInterface
        fun play(json: String) {
            val o = JSONObject(json)
            main.post {
                player.launch(
                    Intent(this@WebTvActivity, NativePlayerActivity::class.java)
                        .putExtra("url", o.getString("url"))
                        .putExtra("title", o.optString("title"))
                        .putExtra("start", (o.optDouble("start", 0.0) * 1000).toLong())
                        .putExtra("live", o.optBoolean("live", false)),
                )
            }
        }

        @JavascriptInterface
        fun update(applyNow: Boolean) = checkUpdate(applyNow)

        @JavascriptInterface
        fun exit() { main.post { finishAffinity() } }

        @JavascriptInterface
        fun version(): String = running

        /** "stable" or "beta": which TV app code and which Fire TV app updates this box gets. */
        @JavascriptInterface
        fun setChannel(channel: String) {
            val c = if (channel == "beta") "beta" else "stable"
            prefs.edit().putString("channel", c).apply()
            getSharedPreferences("updater", MODE_PRIVATE).edit().putString("channel", c).putLong("lastCheck", 0).apply()
        }

        @JavascriptInterface
        fun channel(): String = prefs.getString("channel", "stable") ?: "stable"
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }

    companion object {
        /** Signed manifests of the TV app, one per channel ("stable.json", "beta.json"). */
        const val SIGNATURES = "https://raw.githubusercontent.com/Eoinknd16/NexusTV/signatures/"
        /** The files themselves, fetched from the commit a manifest names. */
        const val RAW = "https://raw.githubusercontent.com/Eoinknd16/NexusTV/"
        val WEB_FILES = listOf("index.html", "nxverify.js", "app.js", "style.css")

        fun cmp(a: String, b: String): Int {
            val x = a.split('.'); val y = b.split('.')
            for (i in 0 until 3) {
                val p = x.getOrNull(i)?.toIntOrNull() ?: 0
                val q = y.getOrNull(i)?.toIntOrNull() ?: 0
                if (p != q) return p - q
            }
            return 0
        }
    }
}
