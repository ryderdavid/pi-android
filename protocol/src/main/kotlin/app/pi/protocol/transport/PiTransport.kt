package app.pi.protocol.transport

import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream

enum class TargetMode { LOCAL_DEVICE, REMOTE_STUDIO }

/** The engine owns these streams. Only the transport knows how the host runs. */
interface PiTransport : Closeable {
    val mode: TargetMode
    val inputStream: InputStream
    val outputStream: OutputStream
    val errorStream: InputStream
    val isAlive: Boolean
    fun waitFor(): Int
    fun waitFor(timeout: Long, unit: java.util.concurrent.TimeUnit): Boolean
    override fun close()
}

class LocalRuntimeTransport(val child: Process) : PiTransport {
    override val mode = TargetMode.LOCAL_DEVICE
    override val inputStream get() = child.inputStream
    override val outputStream get() = child.outputStream
    override val errorStream get() = child.errorStream
    override val isAlive get() = child.isAlive
    override fun waitFor() = child.waitFor()
    override fun waitFor(timeout: Long, unit: java.util.concurrent.TimeUnit) = child.waitFor(timeout, unit)
    override fun close() = child.destroy()
}

data class WorkspaceEntry(val path: String, val directory: Boolean)
interface WorkspaceFileProvider {
    suspend fun listFiles(path: String): List<WorkspaceEntry>
    suspend fun readFile(path: String, offset: Long = 0, length: Int = 65536): ByteArray
    suspend fun changes(): kotlinx.serialization.json.JsonObject
}
