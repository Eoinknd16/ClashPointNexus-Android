package com.eoinknd16.nexus.link

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.eoinknd16.nexus.NexusApp
import com.eoinknd16.nexus.core.describe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * "Play on TV" in Android's share sheet: share a video link or an IMDb page and it plays or opens
 * on the TV you're using; any other page opens on the PC in Nexus's browser. No screen of its
 * own -- just a short toast with the result.
 */
class ShareToTvActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = listOfNotNull(intent?.getStringExtra(Intent.EXTRA_TEXT), intent?.dataString).joinToString(" ")
        val url = Regex("""https?://\S+""").find(text)?.value?.trimEnd('.', ',', ')', '"', '\'')
        if (url == null) {
            Toast.makeText(this, "No link to send", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val c = (application as NexusApp).container
        val app = applicationContext
        com.eoinknd16.nexus.support.PairedTvs.init(app); com.eoinknd16.nexus.support.Screens.init(app)
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            // The screen in use: a TV gets video links (and IMDb pages open the title); a PC opens anything.
            val screen = runCatching { withContext(Dispatchers.IO) { com.eoinknd16.nexus.support.Screens.active(c) } }.getOrNull()
            val imdb = Regex("""tt\d{6,10}""").find(url)?.value
            val video = Regex("""\.(mp4|mkv|m3u8|webm|mov|avi|ts)(\?|$)""", RegexOption.IGNORE_CASE).containsMatchIn(url)
            val msg = if (screen is com.eoinknd16.nexus.support.Screen.Tv && (imdb != null || video)) {
                val tv = screen.tv
                runCatching {
                    withContext(Dispatchers.IO) {
                        if (imdb != null && !video) com.eoinknd16.nexus.support.PairedTvs.send(tv, "openTitle", mapOf("id" to imdb))
                        else com.eoinknd16.nexus.support.PairedTvs.send(tv, "playTitle", mapOf("url" to url, "title" to (intent?.getStringExtra(Intent.EXTRA_SUBJECT) ?: url.substringAfterLast('/').substringBefore('?'))))
                    }
                }.fold({ if (imdb != null && !video) "Opening on ${tv.name}" else "Playing on ${tv.name}" }, { "Couldn't reach ${tv.name} (${it.describe()})" })
            } else {
                val name = runCatching { c.pcStore.get().displayName }.getOrDefault("the PC")
                runCatching { withContext(Dispatchers.IO) { c.pc.openUrl(url) } }.fold(
                    { r -> if (r.ok) "Opening on $name" else r.error ?: "PC refused" },
                    { if (screen is com.eoinknd16.nexus.support.Screen.Tv) "${screen.name} can only play video links and IMDb titles" else "Couldn't reach the PC (${it.describe()})" },
                )
            }
            Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
