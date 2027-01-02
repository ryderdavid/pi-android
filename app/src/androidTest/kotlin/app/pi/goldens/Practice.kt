package app.pi.goldens

import android.content.Context
import android.util.Log
import app.pi.PiApplication
import app.pi.engine.PiEngineSession
import app.pi.remote.Link
import app.pi.remote.RemoteTailscaleTransport
import app.pi.studio.StudioProfile
import app.pi.studio.agent.AgentPage
import app.pi.update.AppUpdater
import app.pi.ui.WorkspaceState
import app.pi.studio.StudioSettings
import kotlinx.coroutines.flow.MutableStateFlow
import app.pi.protocol.transport.PiTransport
import app.pi.protocol.transport.TargetMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.LinkedBlockingQueue
import androidx.compose.runtime.MutableState
import androidx.test.platform.app.InstrumentationRegistry
import app.pi.host.ExtensionsAccess
import app.pi.host.HostAdvanced
import app.pi.host.HostAuth
import app.pi.host.HostCommands
import app.pi.host.HostExtensions
import app.pi.host.HostResources
import app.pi.host.HostSignal
import app.pi.host.PiHostClient
import app.pi.protocol.PiResponses
import app.pi.remote.StudioApi
import app.pi.session.SessionSummary
import app.pi.studio.agent.AgentStore
import app.pi.ui.models.ModelsHost
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.time.Instant
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

// What the goldens show. Invented, because the repository is public (openspec golden-screens D6).

internal const val MINUTE = 60_000L
internal const val HOUR = 60 * MINUTE
internal const val DAY = 24 * HOUR
private val CLOCK = InstrumentationRegistry.getArguments().getString("clock")?.toLong()
/** The moment the phone's clock is put to before each golden, so that "2 min ago" is always 2 min ago. */
internal fun now() = CLOCK ?: System.currentTimeMillis()
internal fun ago(ms: Long): String = Instant.ofEpochMilli(now() - ms).toString()
internal fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject
private fun asset(name: String) = InstrumentationRegistry.getInstrumentation().context.assets.open(name).bufferedReader().readText()

/** Puts [value] where only the app itself writes, as the Mac's answer would. */
internal fun poke(of: Any, name: String, value: Any?) {
    val field = generateSequence<Class<*>>(of.javaClass) { it.superclass }.flatMap { it.declaredFields.asSequence() }.first { it.name == "$name\$delegate" || it.name == name }
    field.isAccessible = true
    @Suppress("UNCHECKED_CAST") if (MutableState::class.java.isAssignableFrom(field.type)) (field.get(of) as MutableState<Any?>).value = value else field.set(of, value)
}

/** The engine: it gives the answers that the real one gave once in an empty folder (tools/goldens/engine-answers.mjs). */
internal object Engine {
    private val answers by lazy { json(asset("goldens/engine.json")) }
    private val client: PiHostClient by lazy {
        lateinit var c: PiHostClient
        c = PiHostClient({ line -> thread { c.onLine(reply(line)) } })
        c
    }
    /** What is not in the recording, because an empty folder has none of it. */
    private val more = mapOf("project.trustState" to """{"cwd":"/root/reader","trusted":true,"undecided":false,"source":"store","entry":{"path":"/root/reader","decision":true,"inherited":false},"needsTrust":true,"defaultProjectTrust":"ask","parent":"/root"}""",
        "packages.list" to """{"packages":[{"source":"npm:pi-night-sky","scope":"user","filtered":false,"installedPath":"/root/.pi/agent/packages/pi-night-sky","info":{"kind":"npm","name":"pi-night-sky","version":"2.4.0","pinned":false}}]}""",
        "auth.credentials" to """{"credentials":[{"providerId":"anthropic","type":"api_key"},{"providerId":"github-copilot","type":"oauth"}]}""", "catalog.changelog" to """{"markdown":"## 1.12.0\n\n### Added\n\n- Scripts that call other tools\n- A picture can be pasted into a message\n\n### Fixed\n\n- A long line no longer moves the prompt","version":"1.12.0"}""")
    private fun answer(cmd: String?) = more[cmd] ?: answers[cmd]?.toString()
    private fun reply(line: String): String {
        val ask = json(line); val id = ask["id"]; val cmd = (ask["cmd"] as? JsonPrimitive)?.content
        return answer(cmd)?.let { """{"t":"res","id":$id,"ok":true,"data":$it}""" } ?: """{"t":"res","id":$id,"ok":false,"error":{"code":"practice","message":"The practice engine has no answer to $cmd."}}"""
    }
    /** An engine for a whole chat, as the app starts one. */
    fun session(): PiEngineSession {
        val lines = LinkedBlockingQueue<String>()
        val from = object : InputStream() {
            private var now = ByteArrayInputStream(ByteArray(0))
            override fun read(): Int { while (now.available() == 0) now = ByteArrayInputStream((lines.take() + "\n").encodeToByteArray()); return now.read() }
            override fun read(b: ByteArray, off: Int, len: Int): Int { val first = read(); b[off] = first.toByte(); return 1 + now.read(b, off + 1, len - 1).coerceAtLeast(0) }
        }
        val to = object : OutputStream() {
            private val line = ByteArrayOutputStream()
            override fun write(b: Int) { if (b == 10) { lines += reply(line.toString()); line.reset() } else line.write(b) }
        }
        return PiEngineSession(object : PiTransport {
            override val mode = TargetMode.LOCAL_DEVICE
            override val inputStream = from; override val outputStream = to; override val errorStream = ByteArrayInputStream(ByteArray(0)); override val isAlive = true
            override fun waitFor(): Int { Thread.sleep(Long.MAX_VALUE); return 0 }
            override fun waitFor(timeout: Long, unit: java.util.concurrent.TimeUnit) = false
            override fun close() = Unit
        }).also { it.start() }
    }
    private val commands by lazy { HostCommands(client) }
    val advanced by lazy { HostAdvanced(commands) }
    private val events get() = client.signals.filterIsInstance<HostSignal.Event>()
    val access by lazy { ExtensionsAccess(HostExtensions(commands), HostResources { commands }, events, client.requests) { _, _, _ -> } }
    fun model(id: String, name: String, provider: String, thinks: Boolean, window: Long, input: Double, output: Double) = PiResponses.ModelInfo(id, name, provider, "openai-completions", null, thinks, thinks, window, 32_000, null, input, output, input / 10, input * 1.25, if (thinks) listOf("off", "low", "medium", "high", "xhigh") else emptyList())
    val models = listOf(
        model("orion-large", "Orion Large", "studio", true, 200_000, 3.0, 15.0), model("orion-small", "Orion Small", "studio", false, 128_000, 0.25, 1.25),
        model("lyra-pro", "Lyra Pro", "lyra", true, 1_000_000, 2.0, 12.0), model("lyra-flash", "Lyra Flash", "lyra", true, 1_000_000, 0.1, 0.4),
    )
    val host by lazy { ModelsHost(HostAuth(commands), advanced, events, MutableSharedFlow(), { _, _, _ -> }, { models }, { p -> models.filter { it.provider == p } }, { models }, selectModel = { _, _, _ -> }, currentModel = { "studio" to "orion-large" }) }
}

/** The project a chat is in, as the app knows it once the Mac has said it. */
internal val READER_ON_MAC = WorkspaceState("reader", "reader", "/Users/you/Code/reader")

/** A Mac on the phone itself. It answers what the goldens ask, and nothing leaves the phone. */
@Suppress("UNCHECKED_CAST")
internal object PracticeMac {
    val answers = HashMap<String, String>()
    /** What was asked for, with its query. */
    val asked = java.util.concurrent.CopyOnWriteArrayList<String>()
    private val usual = mapOf("/api/v1/health" to """{"capabilities":{"handoff":["new_change","continue_change"],"brief":1}}""",
        "/api/v1/control/changes" to """{"changes":[{"name":"offline-search","completedTasks":4,"totalTasks":9,"status":"in-progress"},{"name":"pictures-in-full","completedTasks":0,"totalTasks":6,"status":"in-progress"}]}""",
        "/api/v1/workspaces" to """{"workspaces":[{"id":"repo:reader","name":"reader","path":"/Users/you/Code/reader"},{"id":"repo:keyboard","name":"keyboard","path":"/Users/you/Code/keyboard"},{"id":"repo:observatory","name":"observatory","path":"/Users/you/Code/observatory"},{"id":"repo:notes","name":"notes","path":"/Users/you/Code/notes"}]}""")
    private val live get() = PiApplication.instance.container.engineHost.let { h -> h.javaClass.getDeclaredField("_session").apply { isAccessible = true }.get(h) as MutableStateFlow<PiEngineSession?> }
    /** The app belongs to this Mac, with the chat [session] of [workspace] open. Nothing is sent: the link is never started. */
    fun connect(context: Context, workspace: String = "repo:reader", session: String = "sess_practice01") {
        StudioSettings(context).selectRemote(StudioProfile("http://127.0.0.1:$port", "0".repeat(64), workspace))
        live.value = PiEngineSession(RemoteTailscaleTransport(api, workspace, session).also { poke(it, "link", MutableStateFlow(Link.LIVE)); poke(it, "status", MutableStateFlow(Link.LIVE)) })
    }
    fun leave(context: Context) {
        live.value = null; answers.clear(); asked.clear(); val mine = StudioSettings(context)
        if (mine.paired) { check(mine.load()?.token == "0".repeat(64)) { "This phone belongs to a Mac. Goldens are taken on one that does not." }; context.getSharedPreferences("studio.v1", Context.MODE_PRIVATE).edit().clear().commit() }
    }
    private val port by lazy {
        val door = ServerSocket(47123, 20, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (true) door.accept().use { call ->
                val asked = call.getInputStream().bufferedReader(); val first = asked.readLine().orEmpty()
                // All of the request is read first: closing before that would look like a broken connection.
                var long = 0
                while (true) { val line = asked.readLine().orEmpty(); if (line.isEmpty()) break; if (line.startsWith("Content-Length:", true)) long = line.substringAfter(':').trim().toInt() }
                repeat(long) { asked.read() }
                val path = first.split(' ').getOrElse(1) { "" }.also { PracticeMac.asked += it }.substringBefore('?')
                val body = answers[path] ?: usual[path]
                if (body == null) Log.i("PracticeMac", "no answer to $path")
                val bytes = (body ?: """{"error":"practice"}""").encodeToByteArray()
                call.getOutputStream().run { write("HTTP/1.1 ${if (body == null) "404 Not Found" else "200 OK"}\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".encodeToByteArray()); write(bytes); flush() }
            }
        }
        door.localPort
    }
    val api: StudioApi by lazy { StudioApi.debugLoopback("http://127.0.0.1:$port", "0".repeat(64)) }
}

internal val CREW = listOf("silverbrook" to "Silverbrook", "pavo" to "Pavo", "tilly" to "Tilly", "iverlyn" to "Professor Iverlyn", "fableton" to "Della")
private val JOBS = mapOf("tilly" to "Quiet dehumidifier", "pavo" to "Saturday at the lake", "silverbrook" to "Sky on Saturday")
internal const val EVENING = "Yes, Saturday is good for it. The sky clears around 8 and stays clear until about 2 in the morning, with little wind.\\n\\nThis is the order I would go in:\\n\\n- **9:00 PM, the Pleiades.** High in the south and easy with binoculars.\\n- **9:40 PM, Jupiter.** Two dark bands and all four large moons.\\n- **11:00 PM, the Orion Nebula.** Start with the 25 mm eyepiece.\\n\\nIf clouds come in after all, Sunday is almost as good until midnight."

/** The assistant's chat as the Mac sends it. [states]: who of the crew has work, and how it stands. */
internal fun assistant(states: Map<String, String> = emptyMap(), with: String = "", mood: String = "idle", talk: Boolean = true, writing: String = "") {
    val now = now(); var seq = 0
    val members = CREW.joinToString { (id, name) -> """{"id":"$id","name":"$name","role":"Work","pronouns":"${if (id == "tilly" || id == "fableton") "she" else "he"}"}""" }
    val threads = states.entries.joinToString { (id, s) -> """{"id":"cr-$id","who":"$id","title":"${JOBS[id]}","state":"$s","activity":"Reading the calendar","at":${now - 90_000}}""" }
    fun text(t: String) = """{"kind":"text","text":"$t"}"""
    fun row(id: String, more: String = "") = """{"kind":"crew","id":"cr-$id","who":"$id","label":"${JOBS[id]}","state":"${states[id] ?: "finished"}"$more}"""
    fun said(role: String, blocks: String, at: Long) = """{"id":"m${++seq}","seq":$seq,"role":"$role","at":$at,"runId":"r$seq","blocks":[$blocks]}"""
    val messages = buildList {
        if (!talk) return@buildList
        add(said("user", text("And is the sky any good this weekend?"), now - 2 * HOUR)); add(said("agent", text(EVENING), now - 2 * HOUR))
        if (states.isNotEmpty()) {
            add(said("user", text("Find me a quiet dehumidifier. And what could we do on Saturday, with the telescope?"), now - 4 * MINUTE))
            add(said("agent", text("Tilly looks for one, Pavo plans the day, and Silverbrook checks the sky.") + states.keys.joinToString("") { "," + row(it) }, now - 4 * MINUTE))
        }
        if (with == "tilly") {
            add(said("agent", """{"kind":"turn","who":"tilly","thread":"cr-tilly","why":"answered"}""", now - MINUTE))
            add(said("agent", row("tilly", ""","report":true""") + "," + text("Two fit under the stairs. I’d take the 22-pint one: 42 dB, $189. The other is $30 cheaper, and you would hear it upstairs."), now - MINUTE))
        }
    }.joinToString()
    val room = if (with.isEmpty()) """{"thread":"","who":""}""" else """{"thread":"cr-$with","who":"$with"}"""
    AgentStore.receive(json("""{"kind":"agent","engine":"pi","now":$now,"id":"assistant","name":"Cpt. Barnacles","link":"live","mood":"$mood","version":null,"openUrl":"","activity":${if (mood == "working") "\"Looking at the calendar\"" else "null"},"writing":"$writing","unread":false,"unprompted":false,"finishedLongAt":null,"stopping":false,
        "messages":[$messages],"waiting":[],"olderCursor":null,"driving":null,"room":$room,"files":true,"model":{"here":"","now":{"id":"studio/orion-large","name":"Orion Large","by":"Studio"},"choices":[{"id":"studio/orion-large","name":"Orion Large","by":"Studio"},{"id":"lyra/lyra-pro","name":"Lyra Pro","by":"Lyra"}]},"made":true,"crew":{"team":true,"members":[$members],"threads":[$threads]}}"""))
}

internal fun session(id: String, folder: String, name: String, minutes: Long, root: String = "/Users/you/Code") = SessionSummary(
    file = File("/x/$id.jsonl"), id = id, cwd = "$root/$folder", cwdShort = "~/$folder", pathShort = "~/$id", startedAt = now() - (minutes + 40) * MINUTE, lastActivityAt = now() - minutes * MINUTE,
    name = name, firstMessage = name, messageCount = 12, parentSession = null,
)

/** What the Mac says about the assistant on his page. */
internal val HIS_PAGE get() = AgentPage.parse(json("""{"checkIns":{"value":[{"name":"Morning","nextAt":${now() + 22 * HOUR}},{"name":"The week ahead","nextAt":${now() + 4 * DAY}}]},
    "notes":{"value":[{"title":"The cabin","content":"The key is with the neighbor. The road is closed when it snows.","at":${now() - 3 * DAY}},{"title":"Dinner","content":"Nobody eats olives.","at":${now() - 9 * DAY}}]},
    "computer":"suspended","approvals":{"value":"auto"},"hours":{"value":{"from":"08:00","to":"21:00"}}}"""))

/** No golden asks the internet whether there is a newer app. [latest]: what it would have found. */
internal fun newest(context: Context, latest: String? = null) {
    val asset = latest?.let { AppUpdater.ReleaseAsset("pi-android-$it-modern36-arm64.apk", "https://releases.example/$it", 154_800_000) }
    val release = latest?.let { AppUpdater.ReleaseInfo("v$it", it, "Reading without a connection", "## $it\n\n- The search works without a connection\n- Pictures open at full size\n- Longer notes keep their ending", "https://releases.example/$it", "2026-12-22T09:00:00Z", false, listOf(asset!!)) }
    poke(AppUpdater, "cachedOutcome", AppUpdater.CheckOutcome(AppUpdater.installedVersionName(context), AppUpdater.installedTargetSdk(context), release, asset, release != null))
    poke(AppUpdater, "cachedAtMs", System.currentTimeMillis())
}
