package app.pi.remote

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StudioVoiceTest {
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { executor = Executors.newCachedThreadPool(); start() }
    private val api = StudioApi("http://127.0.0.1:${server.address.port}", "0".repeat(64), StudioApi.client, true)
    private var answer: (HttpExchange, ByteArray) -> Unit = { _, _ -> }
    private fun HttpExchange.reply(status: Int, body: String) { sendResponseHeaders(status, body.length.toLong()); responseBody.use { it.write(body.toByteArray()) } }

    @Before fun open() { server.createContext("/api/v1/voice") { e -> answer(e, e.requestBody.readBytes()) } }
    @After fun close() = server.stop(0)

    @Test fun onlyAMacWithVoiceHasIt() {
        answer = { e, _ -> e.reply(200, """{"available":true}""") }
        assertTrue(api.voiceAvailable())
        answer = { e, _ -> e.reply(200, """{"available":false}""") }
        assertFalse(api.voiceAvailable())
        answer = { e, _ -> e.reply(404, "{}") }
        assertFalse("an older daemon", api.voiceAvailable())
    }

    @Test(timeout = 20_000) fun soundArrivesWhileItIsMadeAndCancellingEndsIt() {
        val gone = CountDownLatch(1)
        answer = { e, body ->
            assertEquals("""{"text":"Hello \"you\""}""", String(body))
            e.sendResponseHeaders(200, 0)
            e.responseBody.write(byteArrayOf(1, 2)); e.responseBody.flush()
            try { while (true) { Thread.sleep(20); e.responseBody.write(ByteArray(4096)); e.responseBody.flush() } } catch (_: IOException) { gone.countDown() }
        }
        val call = api.voiceSpeak("Hello \"you\"")
        val sound = call.sound()!!
        assertEquals(listOf(1, 2), listOf(sound.read(), sound.read()))
        call.cancel()
        assertThrows(IOException::class.java) { while (sound.read() >= 0) Unit }
        assertTrue("the Mac notices", gone.await(5, TimeUnit.SECONDS))
    }

    @Test fun speechBecomesTextAndRefusalsHaveAReason() {
        val said = ByteArray(5000) { it.toByte() }
        answer = { e, body -> assertArrayEquals(said, body); e.reply(200, """{"text":"Buy milk."}""") }
        assertEquals("Buy milk.", api.voiceHear(said).text())
        answer = { e, _ -> e.reply(429, """{"error":"limit"}""") }
        assertEquals("limit", assertThrows(StudioVoiceException::class.java) { api.voiceHear(said).text() }.reason)
        answer = { e, _ -> e.reply(500, "private text") }
        assertEquals("unreachable", assertThrows(StudioVoiceException::class.java) { api.voiceSpeak("a").sound() }.reason)
        answer = { e, _ -> e.sendResponseHeaders(204, -1); e.close() }
        assertNull(api.voiceSpeak("---").sound())
    }
}
