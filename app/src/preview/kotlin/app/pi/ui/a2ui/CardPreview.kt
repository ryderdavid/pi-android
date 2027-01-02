package app.pi.ui.a2ui

import android.view.ViewGroup.LayoutParams
import androidx.compose.ui.platform.ComposeView
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.PaparazziSdk
import app.pi.ui.theme.PiTheme
import com.android.ide.common.rendering.api.SessionParams.RenderingMode
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.Base64
import javax.imageio.ImageIO
import kotlin.system.exitProcess
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Test

/** A single owner thread: Layoutlib has process-wide Android state. */
private class Renderer {
    private var capture: ((BufferedImage) -> Unit)? = null
    private val sdk = PaparazziSdk(
        deviceConfig = DeviceConfig(screenWidth = 1440, screenHeight = 4800),
        renderingMode = RenderingMode.SHRINK,
        useDeviceResolution = true,
        onNewFrame = { image -> checkNotNull(capture)(image) },
    )

    fun start() { sdk.setup(); sdk.prepare() }
    fun stop() = sdk.teardown()

    fun scene(request: JsonObject): BufferedImage {
        val scene = ComposeScene(request)
        val view = ComposeView(sdk.context).apply {
            layoutParams = LayoutParams(scene.widthPx, scene.heightPx)
            setContent { scene.Draw() }
        }
        var frame: BufferedImage? = null
        capture = { image ->
            check(view.width == scene.widthPx && view.height == scene.heightPx)
            frame = image.getSubimage(0, 0, view.width, view.height)
        }
        try {
            if (scene.calm) animations(0f)
            sdk.snapshot(view, offsetMillis = scene.time)
            return checkNotNull(frame)
        } finally { capture = null; view.disposeComposition(); if (scene.calm) animations(1f) }
    }
    private fun animations(scale: Float) { android.animation.ValueAnimator::class.java.getMethod("setDurationScale", Float::class.javaPrimitiveType).invoke(null, scale) }

    fun draw(request: JsonObject) = runBlocking {
        ElementStudio.render(request.getValue("surface").jsonObject, request) { body, look, state ->
            val width = (look.width * ElementStudio.SCALE).toInt()
            val view = ComposeView(sdk.context).apply {
                layoutParams = LayoutParams(width, LayoutParams.WRAP_CONTENT)
                setContent { PiTheme { ElementStudio.Sheet(body, look, state) } }
            }
            var result: Pair<JsonObject, List<JsonObject>>? = null
            capture = { image ->
                check(view.width == width && view.height > 0 && image.width >= width)
                val height = minOf(view.height, image.height, (ElementStudio.MAX_HEIGHT * ElementStudio.SCALE).toInt())
                val rgb = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
                val graphics = rgb.createGraphics()
                try { graphics.drawImage(image, 0, 0, null) } finally { graphics.dispose() }
                val bytes = ByteArrayOutputStream()
                check(ImageIO.write(rgb, "jpeg", bytes))
                result = buildJsonObject {
                    put("look", look.wire)
                    put("width", width)
                    put("height", height)
                    put("type", "image/jpeg")
                    put("base64", Base64.getEncoder().encodeToString(bytes.toByteArray()))
                    if (view.height > height) put("cut", true)
                } to ElementStudio.faults(view, look)
            }
            try {
                sdk.snapshot(view, offsetMillis = 200L)
                checkNotNull(result)
            } finally { capture = null; view.disposeComposition() }
        }
    }
}

// Reserve stdout for framed replies. The daemon owns the pipe and the idle timer.
fun main(args: Array<String>) {
    val scenes = args.contentEquals(arrayOf("--scenes"))
    require(args.isEmpty() || scenes)
    val replies = System.out
    System.setOut(System.err)
    val renderer = Renderer()
    renderer.start()
    try {
        System.`in`.bufferedReader().forEachLine { line ->
            if (scenes) {
                val result = try {
                    val image = renderer.scene(Json.parseToJsonElement(line).jsonObject)
                    val bytes = ByteArrayOutputStream()
                    check(ImageIO.write(image, "png", bytes))
                    buildJsonObject {
                        put("width", image.width)
                        put("height", image.height)
                        put("type", "image/png")
                        put("base64", Base64.getEncoder().encodeToString(bytes.toByteArray()))
                        KitTokens.take()?.let { put("tokens", it) }
                    }
                } catch (e: Exception) {
                    buildJsonObject { put("error", e.message ?: e.javaClass.simpleName) }
                }
                replies.println("PI_SCENE:$result")
            } else {
                val result = renderer.draw(Json.parseToJsonElement(line).jsonObject)
                replies.println("PI_CARD:$result")
            }
            replies.flush()
        }
    } finally { renderer.stop() }
    exitProcess(0)
}

class CardPreviewTest {
    @Test fun preview() {
        val renderer = Renderer()
        renderer.start()
        try {
            val request = Json.parseToJsonElement("""{"surface":{"surfaceId":"sample","catalogId":"pi.chat/v1","components":[{"id":"root","component":"Element","name":"TestCard","version":1,"title":"Test","child":"a"},{"id":"a","component":"Words","text":"A real card"}]}}""").jsonObject
            val pictures = renderer.draw(request).getValue("pictures").jsonArray
            check(pictures.map { it.jsonObject.getValue("width").jsonPrimitive.int } == listOf(768,768,768,1440))
            check(pictures.map { it.jsonObject["base64"] }.distinct().size == 4)
            fun scene(json: String) = renderer.scene(Json.parseToJsonElement(json).jsonObject)
            check(runCatching { scene("""{"scene":"java.lang.Runtime"}""") }.exceptionOrNull() is IllegalArgumentException)
            check(runCatching { scene("""{"scene":"message","width":9999}""") }.exceptionOrNull() is IllegalArgumentException)
            val welcome = scene("""{"scene":"welcome","width":360,"height":500}""")
            check(welcome.width == 720 && welcome.height == 1000)
            fun colors(image: BufferedImage) = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
            check(colors(welcome).any { it != welcome.getRGB(0, 0) })
            val first = colors(scene("""{"scene":"message","height":120,"dark":false,"state":{"text":"One"}}"""))
            val second = colors(scene("""{"scene":"message","height":120,"dark":false,"state":{"text":"Another"}}"""))
            check(!first.contentEquals(second))
        } finally { renderer.stop() }
    }
}
