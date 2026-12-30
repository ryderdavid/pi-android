package app.pi.drawer

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.pi.i18n.tr
import app.pi.remote.StudioApi
import app.pi.remote.StudioWatch
import app.pi.ui.a2ui.ElementDrawing
import app.pi.ui.components.PiType
import app.pi.ui.theme.PiSpacing
import app.pi.ui.theme.PiTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * The app as the Mac's own renderer of the assistant's cards (openspec draw-cards-without-the-phone D1, D5). It runs in
 * an emulator on the Mac, hears only requests to draw, and answers with pictures made by the parts that the phone uses.
 * Started with `am start -n pi.mac/app.pi.drawer.CardDrawerActivity --es endpoint http://10.0.2.2:<port> --es token <token>`.
 * Nothing is kept: endpoint and token live as long as this screen.
 */
class CardDrawerActivity : ComponentActivity() {
    private val scope = MainScope()
    private var watch: StudioWatch? = null
    private var draws: (suspend (JsonObject, JsonObject?) -> JsonObject)? = null
    private var status by mutableStateOf(tr("未连接", "Not connected"))
    private var drawn by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Frames stop when the screen is off, and nothing would be drawn.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            PiTheme {
                Box(Modifier.fillMaxSize().background(PiTheme.palette.pageBg).padding(PiSpacing.cardPadding)) {
                    ElementDrawing { draws = it }
                    Text(tr("卡片绘制\n$status\n已绘制 $drawn 张", "Card drawer\n$status\n$drawn drawn"), style = PiType.body, color = PiTheme.palette.text)
                }
            }
        }
        connect(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); connect(intent) }

    private fun connect(from: Intent) {
        val endpoint = from.getStringExtra("endpoint") ?: return
        val api = runCatching { StudioApi.debugLoopback(endpoint, from.getStringExtra("token").orEmpty()) }.getOrNull()
        watch?.close(); watch = null
        if (api == null) { status = tr("不是这台 Mac 上的服务：$endpoint", "Not a daemon on this Mac: $endpoint"); return }
        status = tr("等待 $endpoint", "Waiting for $endpoint")
        watch = StudioWatch.drawer(api, onLink = { up -> runOnUiThread { status = if (up) tr("已连接 $endpoint", "Connected to $endpoint") else tr("等待 $endpoint", "Waiting for $endpoint") } }) { frame ->
            if ((frame["kind"] as? JsonPrimitive)?.contentOrNull != "draw") return@drawer
            val id = (frame["id"] as? JsonPrimitive)?.contentOrNull ?: return@drawer
            val surface = frame["surface"] as? JsonObject ?: return@drawer
            scope.launch {
                val began = System.currentTimeMillis()
                val draw = draws ?: return@launch Unit.also { Log.w(TAG, "asked before the screen was ready") }
                val value = try { draw(surface, frame) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    Log.w(TAG, "not drawn", e)
                    JsonObject(mapOf("error" to JsonPrimitive("not_drawn"), "message" to JsonPrimitive("The app could not draw it: ${e.message.orEmpty().take(200)}")))
                }
                val sent = withContext(Dispatchers.IO) { runCatching { api.agentDrawn(id, value, ASSISTANT) } }
                Log.i(TAG, "drew in ${System.currentTimeMillis() - began} ms, ${value["error"] ?: "pictures"}, ${sent.exceptionOrNull()?.let { "not sent: $it" } ?: "sent"}")
                if (sent.isSuccess) drawn++ else status = tr("无法回复：", "Could not answer: ") + sent.exceptionOrNull()?.message.orEmpty().take(120)
            }
        }
    }

    private companion object { const val TAG = "CardDrawer"; /** The agent whose cards these are: the Mac refuses an answer meant for nobody. */ const val ASSISTANT = "assistant" }

    override fun onDestroy() { watch?.close(); scope.cancel(); super.onDestroy() }
}
