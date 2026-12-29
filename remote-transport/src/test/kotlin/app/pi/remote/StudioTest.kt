package app.pi.remote

import org.junit.Test
import org.junit.Assert.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.*
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class StudioTest {
    @Test fun fixedSourceDiagnosticsOnly() {
        assertEquals(StudioSourceProblem.MAIL_AUTH, StudioSourceProblem.decode("""{"problem":"mail_auth"}"""))
        assertEquals(StudioSourceProblem.CALENDAR_SETUP, StudioSourceProblem.decode("""{"problem":"calendar_setup"}"""))
        assertEquals(StudioSourceProblem.CALENDAR_AUTH, StudioSourceProblem.decode("""{"problem":"calendar_auth"}"""))
        for (text in listOf("", "<html>private upstream error</html>", """{"problem":"private text"}""", "[]")) {
            assertEquals(StudioSourceProblem.UNAVAILABLE, StudioSourceProblem.decode(text))
            assertEquals("Studio HTTP 503", StudioHttpException(503, StudioSourceProblem.decode(text)).message)
        }
    }

    @Test fun restoresOnlyAnOpenedSession() {
        assertTrue(StudioSession("sess_a",2).resumes("sess_a"))
        // Reserved by a handoff, or the first open never arrived: only `host.ready` so far.
        assertFalse(StudioSession("sess_a",1).resumes("sess_a"))
        assertFalse(StudioSession("sess_a",0).resumes("sess_a"))
        assertFalse(StudioSession("sess_b",40).resumes("sess_a"))
        assertFalse(StudioSession("sess_a",40).resumes(null))
    }

    @Test fun rejectsUnsafeEndpoints() {
        for (url in listOf("http://studio.tail.ts.net","https://example.org","https://user@node.net.ts.net","https://node.net.ts.net/?key=x")) {
            assertThrows(IllegalArgumentException::class.java) { StudioApi(url,"0".repeat(64)) }
        }
    }
    @Test(timeout=60000) fun macProjectPicker() = runBlocking {
        val fixture=ProcessBuilder("node","test/fixture.ts").directory(File("../pi-remote-daemon"))
            .redirectError(ProcessBuilder.Redirect.INHERIT).start()
        try {
            val credentials=Json.parseToJsonElement(fixture.inputStream.bufferedReader().readLine()).jsonObject
            val api=StudioApi(credentials.text("endpoint"),credentials.text("token"),StudioApi.client,true)
            val code = api.folderLevel(null, "")
            assertEquals("demo", code.folders.single().name)
            val parent = api.folderLevel(code.root, "demo", "New project")
            assertEquals("demo/New project", parent.path)
            val nested = api.folderLevel(code.root, parent.path, "App #1")
            assertTrue(nested.folders.isEmpty())
            assertEquals(1, api.folderLevel(code.root, "demo").folders.single().subfolders)
            assertFalse(api.workspaces().any { it.id == "repo:" + nested.path })
            val selected = api.useFolder(code.root, nested.path)
            assertEquals("repo:demo/New project/App #1", selected.folder.id)
            assertTrue(selected.folder.path.endsWith("/demo/New project/App #1"))
            assertEquals(selected.folder, api.workspaces().single { it.id == selected.folder.id })
            assertTrue(api.workspace(selected.folder.id).listFiles("").isEmpty())
        } finally {
            fixture.outputStream.close()
            if (!fixture.waitFor(5,TimeUnit.SECONDS)) fixture.destroyForcibly()
        }
        Unit
    }

    @Test(timeout=60000) fun realHost() = runBlocking {
        val fixture=ProcessBuilder("node","test/fixture.ts").directory(File("../pi-remote-daemon"))
            .redirectError(ProcessBuilder.Redirect.INHERIT).start()
        try {
            val credentials=Json.parseToJsonElement(fixture.inputStream.bufferedReader().readLine()).jsonObject
            val api=StudioApi(credentials.text("endpoint"),credentials.text("token"),StudioApi.client,true)
            assertTrue("Mac service should report the installed Pi version", api.health().text("piVersion").isNotBlank())
            val workspace=api.workspaces().single { it.name=="demo" }
            assertEquals("Kotlin → Pi",api.workspace(workspace.id).readFile("test.txt").decodeToString())
            val files=api.workspace(workspace.id)
            val copy=files.readFile("test.txt",0L,6)
            copy.fill(0)
            assertEquals("Kotlin",files.readFile("test.txt",0L,6).decodeToString())
            assertEquals("Pi",files.readFile("test.txt",11L,2).decodeToString())
            // Files attached on the phone (openspec upload-attachments).
            val bytes=ByteArray(1_500_000) { (it*31).toByte() }
            var seen=0L
            val sent=api.upload("Plan (1).zip",null,{ seen=it }) { bytes.inputStream() }
            assertArrayEquals(bytes,File(sent.path).readBytes())
            assertEquals(listOf(bytes.size.toLong(),bytes.size.toLong()),listOf(sent.size,seen))
            api.deleteUpload(sent.id)
            assertFalse(File(sent.path).exists())
            assertTrue(runCatching { api.upload("gone",null,{}) { null } }.exceptionOrNull() is UploadSourceException)
            val slow=launch(Dispatchers.IO) {
                api.upload("slow.bin",null,{}) { object : java.io.InputStream() {
                    override fun read()=error("unused")
                    override fun read(b: ByteArray, off: Int, len: Int): Int { Thread.sleep(50); return 1000 }
                } }
            }
            val store=File(sent.path).parentFile.parentFile
            withTimeout(5000) { while (store.list().orEmpty().isEmpty()) delay(20) }
            slow.cancelAndJoin()
            withTimeout(5000) { while (store.list().orEmpty().isNotEmpty()) delay(20) }
            // A session whose host has only started has nothing to restore, even when its ID is the remembered one.
            val opened=api.open(workspace.id)
            val id=opened.id
            assertFalse(opened.resumes(id))
            val transport=RemoteTailscaleTransport(api,workspace.id,id)
            transport.use {
                val reader=transport.inputStream.bufferedReader()
                val writer=transport.outputStream.bufferedWriter()
                val frames=LinkedBlockingQueue<JsonObject>()
                val job=launch(Dispatchers.IO) {
                    runCatching {
                        while(true) {
                            val line=reader.readLine() ?: break
                            frames.add(Json.parseToJsonElement(line).jsonObject)
                        }
                    }
                }
                fun await(key:String,value:String):JsonObject {
                    while(true) {
                        val frame=frames.poll(15,TimeUnit.SECONDS) ?: error("Missing $value")
                        if (frame[key]?.jsonPrimitive?.content==value) return frame
                    }
                }
                fun call(command:String): JsonObject {
                    writer.write("""{"cmd":"$command","id":"$command","args":{}}""")
                    writer.newLine()
                    writer.flush()
                    val response=await("id",command)
                    assertTrue(response.getValue("ok").jsonPrimitive.boolean)
                    return response.getValue("data").jsonObject
                }
                try {
                    transport.connect()
                    await("name","host.ready")
                    val sdkSession=call("session.open").text("sessionId")
                    // A chat of the Mac as a file here (openspec export-import-mac-chats).
                    val page=File.createTempFile("export",".html")
                    fun refused(chat: String)=(runCatching { api.export(chat,false,null,page) }.exceptionOrNull() as StudioHttpException).status
                    assertEquals("an empty chat",422,refused(id))
                    assertEquals(404,refused("sess_none"))
                    assertFalse("nothing is left of a failed one",page.exists())
                    withTimeout(10000) { transport.status.first { it==Link.LIVE } }
                    fixture.outputStream.write(1)
                    fixture.outputStream.flush()
                    withTimeout(10000) {
                        transport.status.first { it==Link.OFFLINE }
                        transport.status.first { it==Link.LIVE }
                    }
                    assertEquals(sdkSession,call("session.snapshot").text("sessionId"))
                    repeat(24) { call("session.snapshot") }
                    transport.close()
                    // A cursor from zero is older than the 16-frame test window.
                    RemoteTailscaleTransport(api,workspace.id,id).use { stale ->
                        val recovered = CompletableDeferred<String>()
                        stale.onSnapshot = { state, resynced -> if (resynced) recovered.complete(state.text("sessionId")) }
                        stale.connect()
                        withTimeout(10000) {
                            assertEquals(sdkSession,recovered.await())
                            stale.status.first { it == Link.LIVE }
                            // What tells the client to count from the start again.
                            assertEquals("host.ready",Json.parseToJsonElement(stale.inputStream.bufferedReader().readLine()).jsonObject.text("name"))
                        }
                    }
                    val again=api.open(workspace.id,id)
                    assertEquals(id,again.id)
                    assertTrue(again.resumes(id))
                    assertFalse(again.resumes(null))
                    RemoteTailscaleTransport(api,workspace.id,id).use { second ->
                        var restored: String? = null
                        second.onSnapshot = { state, _ -> restored = state.text("sessionId") }
                        second.connect(restore = true)
                        withTimeout(10000) { second.status.first { it == Link.LIVE } }
                        assertEquals(sdkSession,restored)
                        val input = second.inputStream.bufferedReader()
                        assertEquals("host.ready",Json.parseToJsonElement(input.readLine()).jsonObject.text("name"))
                        second.outputStream.write("""{"cmd":"session.snapshot","args":{},"id":"resume"}""".plus("\n").toByteArray())
                        second.outputStream.flush()
                        val reply = generateSequence { input.readLine() }.map { Json.parseToJsonElement(it).jsonObject }
                            .first { it["id"]?.jsonPrimitive?.content == "resume" }
                        assertEquals(sdkSession, reply.getValue("data").jsonObject.text("sessionId"))
                    }
                } finally { transport.close(); job.cancel() }
            }
        } finally {
            fixture.outputStream.close()
            if (!fixture.waitFor(5,TimeUnit.SECONDS)) fixture.destroyForcibly()
        }
        Unit
    }
}
