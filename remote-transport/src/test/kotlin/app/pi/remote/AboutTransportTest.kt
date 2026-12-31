package app.pi.remote

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class AboutTransportTest {
    @Test fun privatePostNotMessageOrGenericCall() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val token = "0".repeat(64)
        val body = buildJsonObject { put("op", "import"); put("example", "x".repeat(8192)) }
        var received: List<String?>? = null
        server.createContext("/") { req ->
            received = listOf(req.requestMethod, req.requestURI.toString(), req.requestHeaders.getFirst("Authorization"),
                req.requestHeaders.getFirst("X-Pi-Agent"), req.requestBody.bufferedReader().readText())
            val result = """{"value":{"revision":3}}""".toByteArray()
            req.sendResponseHeaders(200, result.size.toLong())
            req.responseBody.use { it.write(result) }
        }
        server.start()
        try {
            val api = StudioApi.debugLoopback("http://127.0.0.1:${server.address.port}", token)
            val saved = api.agentAbout(body, "test")
            assertEquals(3, saved.getValue("value").jsonObject.getValue("revision").jsonPrimitive.int)
            assertEquals(listOf("POST", "/api/v1/agent/about", "Bearer $token", "test", body.toString()), received)
        } finally { server.stop(0) }
    }
}
