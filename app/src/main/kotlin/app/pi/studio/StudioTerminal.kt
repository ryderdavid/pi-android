package app.pi.studio

import android.content.Context
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.os.Process
import app.pi.PiApplication
import app.pi.i18n.tr
import app.pi.remote.RemoteTailscaleTransport
import app.pi.runtime.GuestEngine
import app.pi.runtime.PtyLauncher
import app.pi.runtime.RuntimePreferences
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

/** Adapt the existing Termux TerminalSession without forwarding credentials to its child. */
object StudioTerminal {
    private val outputs = ConcurrentHashMap<String, Channel<ByteArray>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun prepare(context: Context): PtyLauncher.DirectPtyPlan {
        val host = PiApplication.instance.container.engineHost.session.value
        val link = host?.process as? RemoteTailscaleTransport
            ?: throw IOException(tr("Mac Studio 未连接","Mac Studio is disconnected"))
        // 聊天工作区没有终端；守护进程会因 PTY 帧直接断开整条会话连接。
        if (link.workspace == CHAT_WORKSPACE) throw IOException(tr("聊天模式没有终端","Chat has no terminal"))
        val id = UUID.randomUUID()
        val endpoint = "pi-" + id
        val server = LocalServerSocket(endpoint)
        val executable = File(context.applicationInfo.nativeLibraryDir,"libstudio-pty.so")
        link.onTerminal = { key, data, exit ->
            val output = outputs[key]
            if (exit) output?.close()
            else if (output?.trySend(data.toByteArray())?.isFailure == true)
                output.close()
        }
        scope.launch {
            val timeout = launch { delay(30_000); server.close() }
            try {
                val socket = server.accept()
                timeout.cancel()
                socket.use {
                    if (it.peerCredentials.uid == Process.myUid()) pump(link, id, it)
                }
            } catch (_: IOException) {
                // Closing a tab interrupts its pending read.
            } finally {
                timeout.cancel()
                server.close()
            }
        }
        return PtyLauncher.DirectPtyPlan(
            executable.absolutePath, context.filesDir.absolutePath,
            arrayOf(executable.absolutePath,endpoint),arrayOf("TERM=xterm-256color"),
            host.commands.stateStore.state.value?.cwd ?: link.workspace,
            GuestEngine.Proot, null, null, RuntimePreferences.get(context).selectedSystem,
        )
    }

    private suspend fun pump(link: RemoteTailscaleTransport, id: UUID, socket: LocalSocket) = coroutineScope {
        val queue = Channel<ByteArray>(256)
        outputs[id.toString()] = queue
        val writer = launch {
            try {
                for (data in queue) socket.outputStream.write(data)
            } catch (_: IOException) {
                // Local terminal was closed.
            } finally { socket.close() }
        }
        try {
            link.terminal("pty_open", id)
            val data = DataInputStream(socket.inputStream)
            val decoder = app.pi.protocol.Utf8StreamDecoder()
            val buf = ByteArray(8192)
            while (isActive) {
                val size = data.readUnsignedShort()
                if (size == 0) {
                    link.terminal("pty_resize", id, cols=data.readUnsignedShort().coerceIn(1,512),
                        rows=data.readUnsignedShort().coerceIn(1,512))
                } else {
                    if (size > buf.size) throw IOException("PTY frame too large")
                    data.readFully(buf,0,size)
                    link.terminal("pty_input",id,input=decoder.decode(buf,size))
                }
            }
        } finally {
            outputs.remove(id.toString())
            queue.close()
            writer.cancel()
            runCatching { link.terminal("pty_close",id) }
        }
    }
}
