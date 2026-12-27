package app.pi.engine

import app.pi.protocol.ToolCall
import app.pi.protocol.ToolStatus
import app.pi.protocol.transport.PiTransport
import app.pi.protocol.transport.TargetMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Rows rebuilt from the Mac's answer while the turn goes on (openspec keep-ended-steps). */
class SeedHistoryTest {
    private class Wire : PiTransport {
        private val out = PipedOutputStream()
        private var seq = 0
        override val mode = TargetMode.LOCAL_DEVICE
        override val inputStream = PipedInputStream(out, 1 shl 16)
        override val outputStream = ByteArrayOutputStream()
        override val errorStream = ByteArrayInputStream(ByteArray(0))
        override val isAlive = true
        override fun waitFor() = 0
        override fun waitFor(timeout: Long, unit: TimeUnit) = false
        override fun close() = out.close()
        fun event(data: String) {
            out.write("""{"t":"evt","seq":${++seq},"epoch":1,"name":"agent","data":$data}""".plus("\n").toByteArray()); out.flush()
        }
    }

    private fun end(id: String) = """{"type":"tool_execution_end","toolCallId":"$id","toolName":"bash","isError":false,"result":{"content":[{"type":"text","text":"done"}]}}"""
    private fun row(json: String) = Json.parseToJsonElement(json).jsonObject
    private val entries = listOf(
        row("""{"type":"message","id":"u1","timestamp":"2026-05-02T10:00:00Z","message":{"role":"user","content":[{"type":"text","text":"go"}]}}"""),
        row("""{"type":"message","id":"a1","timestamp":"2026-05-02T10:00:05Z","message":{"role":"assistant","stopReason":"toolUse","content":[{"type":"toolCall","id":"ended","name":"bash","arguments":{"command":"true"}},{"type":"toolCall","id":"open","name":"bash","arguments":{"command":"sleep 600"}}]}}"""),
    )

    @Test fun aStepThatEndedMeanwhileIsNotShownAsRunning() = runBlocking {
        val wire = Wire(); val engine = PiEngineSession(wire)
        try {
            engine.start()
            wire.event("""{"type":"agent_start"}""")
            wire.event(end("ended")); wire.event(end("elsewhere"))
            withTimeout(5_000) { while (engine.transcript.transcript.count { it is ToolCall } < 2) delay(5) }

            // The Mac answered before the step ended, so its rows still show it as open.
            engine.seedHistory(entries, attaching = true)

            val rows = engine.publication.value.rows.filterIsInstance<ToolCall>()
            assertEquals("no row is added", listOf("ended", "open"), rows.map { it.toolCallId })
            assertEquals(listOf(ToolStatus.Success, ToolStatus.Pending), rows.map { it.status })
            assertEquals("done", rows.first().output)
        } finally { engine.close() }
    }
}
