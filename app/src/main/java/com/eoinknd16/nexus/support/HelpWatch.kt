package com.eoinknd16.nexus.support

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.eoinknd16.nexus.R
import com.eoinknd16.nexus.SectionActivity
import com.eoinknd16.nexus.core.Http
import com.eoinknd16.nexus.ui.Routes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/**
 * Eoin's side of "Ask for help": once the admin key is on this phone, Nexus keeps one request
 * waiting at the support server (the same way the TVs do), so a help press on a family TV becomes
 * a notification here within a second or two. The server sends nothing to the TVs for this.
 */
object HelpWatch {
    private const val CHANNEL = "family_help"
    /** True while the phone has a live line to the support server (shown on Family TVs). */
    val connected = MutableStateFlow<Boolean?>(null)
    private var started = false

    fun start(app: Application, scope: CoroutineScope) {
        if (started) return
        started = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            app.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Family TVs asking for help", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "When someone presses Ask for help on a family TV" },
            )
        }
        val prefs = app.getSharedPreferences("support_admin", Context.MODE_PRIVATE)
        scope.launch {
            var fails = 0
            while (true) {
                val key = prefs.getString("key", "").orEmpty()
                if (key.isBlank()) { connected.value = null; delay(5_000); continue }
                val since = prefs.getLong("helpSince", System.currentTimeMillis() - 10 * 60_000L)
                val ok = runCatching {
                    val raw = Http.getText("${Support.SERVER}/api/admin/events?since=$since", mapOf("Authorization" to "Bearer $key"), 40_000)
                    val root = Http.json.parseToJsonElement(raw).jsonObject
                    connected.value = true
                    val helps = root["helps"]?.jsonArray?.mapNotNull { it as? JsonObject }.orEmpty()
                    if (helps.isNotEmpty()) {
                        val newest = helps.maxOf { (it["at"] as? JsonPrimitive)?.longOrNull ?: 0L }
                        prefs.edit().putLong("helpSince", newest).apply()
                        helps.forEach { h -> notify(app, (h["name"] as? JsonPrimitive)?.contentOrNull ?: "A TV", (h["note"] as? JsonPrimitive)?.contentOrNull.orEmpty()) }
                    } else {
                        // Keep "since" moving with the server's clock so old requests don't repeat.
                        (root["now"] as? JsonPrimitive)?.longOrNull?.let { if (it - 60_000 > since) prefs.edit().putLong("helpSince", it - 60_000).apply() }
                    }
                }.isSuccess
                if (ok) { fails = 0 } else { connected.value = false; fails++; delay(minOf(60_000L, 3_000L * fails)) }
            }
        }
    }

    private fun notify(app: Application, name: String, note: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            app, 9,
            Intent(app, SectionActivity::class.java).setData(Uri.parse("nexus-section://" + Routes.FAMILY_TVS))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("$name is asking for help")
            .setContentText(note.ifBlank { "Tap to see the TV and fix it" })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        app.getSystemService(NotificationManager::class.java).notify(name.hashCode(), n)
    }
}
