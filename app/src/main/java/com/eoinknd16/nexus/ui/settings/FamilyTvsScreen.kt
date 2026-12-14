package com.eoinknd16.nexus.ui.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eoinknd16.nexus.core.Http
import com.eoinknd16.nexus.core.describe
import com.eoinknd16.nexus.support.Support
import com.eoinknd16.nexus.ui.ScreenHeader
import com.eoinknd16.nexus.ui.fx.HoloPanel
import com.eoinknd16.nexus.ui.fx.HudLabel
import com.eoinknd16.nexus.ui.fx.NexusBackdrop
import com.eoinknd16.nexus.ui.fx.NexusButton
import com.eoinknd16.nexus.ui.fx.nexusPress
import com.eoinknd16.nexus.ui.theme.Nx
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Talks to the support server's admin API with the admin key kept on this phone. */
private class SupportAdmin(private val key: String) {
    private val h get() = mapOf("Authorization" to "Bearer $key")
    suspend fun devices(): List<JsonObject> =
        Http.json.parseToJsonElement(Http.getText("${Support.SERVER}/api/admin/devices", h, 12_000)).jsonArray.mapNotNull { it as? JsonObject }
    suspend fun update(id: String, body: JsonObject) { Http.postJson("${Support.SERVER}/api/admin/devices/$id", body.toString(), h) }
    suspend fun live(id: String, on: Boolean) {
        Http.postJson("${Support.SERVER}/api/admin/devices/$id/live", (if (on) "{}" else """{"off":true}"""), h)
    }
    /** Queues a fix; the answer says whether the TV is connected (so it arrives now) or not. */
    suspend fun command(id: String, type: String, payload: Map<String, String> = emptyMap()): JsonObject {
        val body = buildJsonObject {
            put("type", type)
            put("payload", JsonObject(payload.mapValues { JsonPrimitive(it.value) }))
        }
        return Http.json.parseToJsonElement(Http.postJson("${Support.SERVER}/api/admin/devices/$id/commands", body.toString(), h)) as? JsonObject ?: JsonObject(emptyMap())
    }
}

private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.b(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull == true
private fun JsonObject.l(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L
private fun JsonObject.o(k: String) = this[k] as? JsonObject
private fun JsonObject.a(k: String): List<JsonElement> = (this[k] as? JsonArray) ?: emptyList()

private fun ago(t: Long): String {
    if (t <= 0) return "never"
    val s = (System.currentTimeMillis() - t) / 1000
    return when { s < 60 -> "just now"; s < 3600 -> "${s / 60} min ago"; s < 86400 -> "${s / 3600} h ago"; else -> "${s / 86400} d ago" }
}

private fun clock(sec: Double): String {
    val t = sec.toLong(); val h = t / 3600; val m = t % 3600 / 60; val s = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilyTvsScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("support_admin", Context.MODE_PRIVATE) }
    var key by remember { mutableStateOf(prefs.getString("key", "") ?: "") }
    var devices by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var selected by remember { mutableStateOf<String?>(prefs.getString("sel", null)) }
    var status by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val admin = remember(key) { if (key.isBlank()) null else SupportAdmin(key) }

    LaunchedEffect(admin, refreshTick) {
        while (admin != null) {
            runCatching { admin.devices() }
                .onSuccess { devices = it; status = null }
                .onFailure { status = if (it is com.eoinknd16.nexus.core.HttpException && it.code == 401) "Wrong admin key" else "Can't reach the support server: ${it.describe()}" }
            delay(2000)
        }
    }
    // The last thing sent, followed until the TV answers, so it's always clear what happened.
    var watching by remember { mutableStateOf<Pair<String, String>?>(null) } // command id to label
    fun act(label: String, block: suspend SupportAdmin.() -> Unit) {
        val a = admin ?: return
        scope.launch {
            status = runCatching { a.block() }.fold({ "$label: done" }, { "$label failed: ${it.describe()}" })
            refreshTick++
        }
    }
    fun send(id: String, label: String, type: String, payload: Map<String, String> = emptyMap()) {
        val a = admin ?: return
        scope.launch {
            runCatching { a.command(id, type, payload) }.onSuccess { r ->
                watching = (r.s("id") ?: "") to label
                status = when {
                    !r.b("approved") -> "$label: waiting. Approve this TV first; until then it ignores fixes."
                    r.b("connected") -> "$label: sent to the TV…"
                    else -> "$label: queued. That TV isn't connected (Nexus closed or TV off); it gets this the moment Nexus opens."
                }
            }.onFailure { status = "$label failed: couldn't reach the support server (${it.describe()})" }
            refreshTick++
        }
    }
    // When the TV answers, say so.
    LaunchedEffect(devices, watching) {
        val (cid, label) = watching ?: return@LaunchedEffect
        val c = devices.asSequence().flatMap { it.a("commands").asSequence() }.mapNotNull { it as? JsonObject }.firstOrNull { it.s("id") == cid } ?: return@LaunchedEffect
        if (c.l("doneAt") > 0) {
            status = if (c.b("ok")) "✓ $label: ${c.s("result") ?: "done"}" else "✗ $label failed on the TV: ${c.s("result") ?: "unknown"}"
            watching = null
        }
    }
    val server by com.eoinknd16.nexus.support.HelpWatch.connected.collectAsState()

    NexusBackdrop(intensity = 0.4f) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            ScreenHeader("Family TVs", "Remote support")
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (admin != null) Text(
                    when (server) { true -> "● Connected to your support server: help requests notify this phone"; false -> "○ Can't reach the support server right now"; else -> "Connecting…" },
                    color = if (server == false) Nx.Danger else Nx.Muted, style = MaterialTheme.typography.labelSmall,
                )
                status?.let {
                    val bad = it.contains("fail") || it.startsWith("✗") || it.contains("Can't") || it.contains("Wrong")
                    val waiting = it.contains("queued") || it.contains("waiting")
                    com.eoinknd16.nexus.ui.KitCard {
                        Text(it, color = if (bad) Nx.Danger else if (waiting) Nx.Amber else Nx.Lime, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (admin == null) {
                    var entry by remember { mutableStateOf("") }
                    HoloPanel(Modifier.fillMaxWidth()) {
                        Text("Admin key", style = MaterialTheme.typography.titleMedium, color = Nx.Text)
                        Text("Paste the admin key the support installer showed you. It's kept on this phone only.", color = Nx.Muted, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(10.dp))
                        Field(entry, { entry = it }, "Admin key", password = true)
                        Spacer(Modifier.height(10.dp))
                        NexusButton("Save", filled = true) { key = entry.trim(); prefs.edit().putString("key", key).apply() }
                    }
                    return@Column
                }

                HudLabel("TVs")
                if (devices.isEmpty()) Text("No TVs yet. Open Nexus on a family TV and it shows up here.", color = Nx.Muted)
                devices.forEach { d ->
                    val id = d.s("id") ?: return@forEach
                    val online = d.b("online")
                    val recentError = d.a("errors").any { (it as? JsonObject)?.l("at")?.let { t -> System.currentTimeMillis() - t < 6 * 3_600_000 } == true }
                    Row(
                        Modifier.fillMaxWidth().nexusPress({
                            selected = if (selected == id) null else id; prefs.edit().putString("sel", selected).apply()
                            // Opening a TV asks it for a report (TVs send nothing unless asked).
                            if (selected == id && d.b("approved")) send(id, "Status request", "status")
                        })
                            .background(if (selected == id) Nx.Cyan.copy(alpha = 0.10f) else Color.Transparent).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).background(if (online) Nx.Lime else Nx.Muted.copy(alpha = 0.5f), CircleShape))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.s("name") ?: id, color = Nx.Text, fontWeight = FontWeight.SemiBold)
                            Text(
                                (if (online) "Connected now" else "Not connected · seen ${ago(d.l("lastSeen"))}") + " · ${d.s("platform")} · v${d.s("version") ?: "?"}",
                                color = if (online) Nx.Lime else Nx.Muted, style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        val askedHelp = d.l("helpAt") > 0L && !d.b("helpDone") && System.currentTimeMillis() - d.l("helpAt") < 24 * 3_600_000
                        when {
                            askedHelp -> Text("ASKED FOR HELP", color = Nx.Amber, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            !d.b("approved") -> Text("NEW", color = Nx.Amber, style = MaterialTheme.typography.labelSmall)
                            recentError -> Text("PROBLEM", color = Nx.Danger, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                val d = devices.firstOrNull { it.s("id") == selected } ?: return@Column
                val id = d.s("id")!!
                val st = d.o("status") ?: JsonObject(emptyMap())

                HudLabel(d.s("name") ?: "TV")
                HoloPanel(Modifier.fillMaxWidth()) {
                    var name by remember(id) { mutableStateOf(d.s("name") ?: "") }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { Field(name, { name = it }, "Name") }
                        Spacer(Modifier.width(8.dp))
                        NexusButton("Rename") { act("Rename") { update(id, buildJsonObject { put("name", name) }) } }
                    }
                    Spacer(Modifier.height(10.dp))
                    Info("Status", if (d.b("online")) "Connected: fixes arrive in a second or two" else "Not connected: Nexus is closed or the TV is off (seen ${ago(d.l("lastSeen"))}). Fixes wait and arrive when Nexus opens.", bad = !d.b("online"))
                    Info("Report", if (d.l("statusAt") > 0) "from ${ago(d.l("statusAt"))}" else "none yet: tap Get status")
                    Info("App", "${d.s("platform")} · Nexus v${d.s("version") ?: "?"}")
                    st.s("model")?.let { Info("Device", it) }
                    Info("On screen", st.s("screen")?.ifBlank { null } ?: "—")
                    val pl = st.o("playing")
                    Info("Playing", pl?.let { "${it.s("title")} · ${clock((it["pos"] as? JsonPrimitive)?.doubleOrNull ?: 0.0)} / ${clock((it["dur"] as? JsonPrimitive)?.doubleOrNull ?: 0.0)}" + (it.s("error")?.let { e -> " · $e" } ?: "") } ?: "nothing")
                    val acct = st.o("stremio")
                    Info("Addon account", if (acct?.b("linked") == true) "Logged in as ${acct.s("email")}" else "Not logged in", bad = acct?.b("linked") != true)
                    Info("Network", st.s("network") ?: "—")
                    if (!d.b("approved")) {
                        Spacer(Modifier.height(10.dp))
                        Text("New TV: approve it so it accepts fixes. Only approve TVs you recognise.", color = Nx.Amber, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        NexusButton("Approve", filled = true) { act("Approve") { update(id, buildJsonObject { put("approved", true) }) } }
                    }
                }
                val asked = d.l("helpAt") > 0L && !d.b("helpDone")
                if (asked) com.eoinknd16.nexus.ui.KitCard {
                    Text("Asked for help ${ago(d.l("helpAt"))}", color = Nx.Amber, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    d.s("helpNote")?.let { Text(it, color = Nx.Muted, fontSize = 12.sp) }
                    Spacer(Modifier.height(8.dp))
                    NexusButton("Mark as sorted") { act("Marked as sorted") { update(id, buildJsonObject { put("helpDone", true) }) } }
                }
                if (!d.b("approved")) return@Column

                HudLabel("Quick fixes")
                var confirmReset by remember { mutableStateOf(false) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexusButton("Get status", filled = true) { send(id, "Status request", "status") }
                    NexusButton("Re-sync account") { send(id, "Re-sync", "resync") }
                    NexusButton("Clear cache") { send(id, "Clear cache", "clearCache") }
                    NexusButton("Restart app") { send(id, "Restart", "restart") }
                    NexusButton("Check for update") { send(id, "Update check", "checkUpdate") }
                    NexusButton("Get logs") { send(id, "Logs", "sendLogs") }
                    NexusButton("Reset app", accent = Nx.Danger) { confirmReset = true }
                }
                if (confirmReset) AlertDialog(
                    onDismissRequest = { confirmReset = false },
                    title = { Text("Reset the app on this TV?") },
                    text = { Text("Keeps its addon account login and its link to you, but clears settings, cache and watch progress kept on the TV.") },
                    confirmButton = { TextButton({ confirmReset = false; send(id, "Reset", "resetApp") }) { Text("Reset") } },
                    dismissButton = { TextButton({ confirmReset = false }) { Text("Cancel") } },
                )
                var msg by remember { mutableStateOf("") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Field(msg, { msg = it }, "Message to show on their TV") }
                    Spacer(Modifier.width(8.dp))
                    NexusButton("Show", filled = true, enabled = msg.isNotBlank()) { val m = msg; msg = ""; send(id, "Message", "message", mapOf("text" to m)) }
                }

                HudLabel("Remote control")
                Text(
                    if (d.b("online")) "Presses arrive in a second or two." else "That TV isn't connected, so presses will wait. Ask them to open Nexus.",
                    color = if (d.b("online")) Nx.Muted else Nx.Amber, style = MaterialTheme.typography.bodySmall,
                )
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    @Composable fun K(label: String, k: String) = Box(
                        Modifier.size(64.dp).nexusPress({ send(id, "Key", "key", mapOf("key" to k)) }).background(Nx.Text.copy(alpha = 0.07f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Text(label, color = Nx.Text, fontSize = 20.sp) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Spacer(Modifier.size(64.dp)); K("▲", "up"); Spacer(Modifier.size(64.dp)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { K("◀", "left"); K("OK", "ok"); K("▶", "right") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { K("↩", "back"); K("▼", "down"); K("⏯", "playpause") }
                }
                var title by remember { mutableStateOf("") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Field(title, { title = it }, "Open a title (IMDb id, e.g. tt0111161)") }
                    Spacer(Modifier.width(8.dp))
                    NexusButton("Open", enabled = title.isNotBlank()) { val t = title.trim(); send(id, "Open", "openTitle", mapOf("id" to t)) }
                }

                HudLabel("Addons")
                HoloPanel(Modifier.fillMaxWidth()) {
                    val addons = st.a("addons").mapNotNull { it as? JsonObject }
                    if (addons.isEmpty()) Text("None reported", color = Nx.Muted)
                    var removing by remember { mutableStateOf<JsonObject?>(null) }
                    addons.forEach { a ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(a.s("name") ?: "?", color = Nx.Text, modifier = Modifier.weight(1f), maxLines = 1)
                            NexusButton("Remove", accent = Nx.Danger) { removing = a }
                        }
                    }
                    removing?.let { a ->
                        AlertDialog(
                            onDismissRequest = { removing = null },
                            title = { Text("Remove ${a.s("name")}?") },
                            text = { Text(if (st.o("stremio")?.b("linked") == true) "Removes it from their TV and their addon account." else "Removes it from their TV.") },
                            confirmButton = { TextButton({ removing = null; send(id, "Remove addon", "removeAddon", mapOf("url" to (a.s("url") ?: ""))) }) { Text("Remove") } },
                            dismissButton = { TextButton({ removing = null }) { Text("Cancel") } },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    var url by remember { mutableStateOf("") }
                    Field(url, { url = it }, "Addon manifest URL to add", keyboard = KeyboardType.Uri)
                    Spacer(Modifier.height(8.dp))
                    NexusButton("Add addon", filled = true, enabled = url.isNotBlank()) { val u = url.trim(); url = ""; send(id, "Add addon", "addAddon", mapOf("url" to u)) }
                }

                HudLabel("Problems")
                HoloPanel(Modifier.fillMaxWidth(), accent = Nx.Danger) {
                    val errs = d.a("errors").mapNotNull { it as? JsonObject }.reversed().take(20)
                    if (errs.isEmpty()) Text("No problems reported.", color = Nx.Muted)
                    errs.forEach { e ->
                        Text("${ago(e.l("at"))} · ${e.s("kind")}", color = Nx.Muted, style = MaterialTheme.typography.labelSmall)
                        Text(e.s("message") ?: "", color = Nx.Text, style = MaterialTheme.typography.bodySmall)
                        e.s("detail")?.let { Text(it.take(600), color = Nx.Muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp) }
                        Spacer(Modifier.height(8.dp))
                    }
                }

                HudLabel("Sent fixes")
                HoloPanel(Modifier.fillMaxWidth()) {
                    val cmds = d.a("commands").mapNotNull { it as? JsonObject }.reversed().take(15)
                    if (cmds.isEmpty()) Text("Nothing sent yet.", color = Nx.Muted)
                    cmds.forEach { c ->
                        val state = when {
                            c.l("doneAt") > 0 && c.b("ok") -> "done" + (c.s("result")?.let { ": $it" } ?: "")
                            c.l("doneAt") > 0 -> "failed" + (c.s("result")?.let { ": $it" } ?: "")
                            c.l("sentAt") > 0 -> "delivered, waiting…"
                            else -> "waiting for the TV"
                        }
                        Text("${c.s("type")} · ${ago(c.l("createdAt"))}", color = Nx.Text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text(state, color = if (state.startsWith("failed")) Nx.Danger else Nx.Muted, style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.height(6.dp))
                    }
                }

                HudLabel("Logs")
                HoloPanel(Modifier.fillMaxWidth()) {
                    val logs = d.a("logs").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.takeLast(150)
                    Text(if (logs.isEmpty()) "Press \"Get logs\" to fetch them." else logs.joinToString("\n"), color = Nx.Muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                }
                NexusButton("Forget admin key", accent = Nx.Muted) { key = ""; prefs.edit().remove("key").apply() }
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

@Composable
private fun Info(label: String, value: String, bad: Boolean = false) {
    Row(Modifier.padding(vertical = 2.dp)) {
        Text(label, color = Nx.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(92.dp))
        Text(value, color = if (bad) Nx.Danger else Nx.Text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, password: Boolean = false, keyboard: KeyboardType = KeyboardType.Text) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard),
        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Nx.Text, unfocusedTextColor = Nx.Text, focusedBorderColor = Nx.Cyan),
    )
}
