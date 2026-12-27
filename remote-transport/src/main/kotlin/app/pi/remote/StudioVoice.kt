package app.pi.remote

import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** Why the Mac has no voice right now: `off`, `limit`, `key`, `busy` or `unreachable` (openspec run-assistant-on-pi D13). */
class StudioVoiceException(val reason: String) : IOException("Voice $reason")

/** One request to the Mac's voice. Cancelling it stops the voice service as well. */
class StudioVoiceCall internal constructor(private val call: Call) {
    fun cancel() = call.cancel()

    /** The sound as it is made, or null when there is nothing to say. The caller closes it. */
    fun sound(): InputStream? {
        val response = answered()
        if (response.code == 204) { response.close(); return null }
        return response.body.byteStream()
    }

    fun text(): String = answered().use { Json.parseToJsonElement(it.body.string()).jsonObject.text("text") }

    private fun answered(): Response {
        val response = call.execute()
        if (response.isSuccessful) return response
        val reason = response.use { r ->
            runCatching { ((Json.parseToJsonElement(r.peekBody(1024).string()) as JsonObject)["error"] as? JsonPrimitive)?.contentOrNull }.getOrNull()
        }
        throw StudioVoiceException(reason?.takeIf { it in REASONS } ?: "unreachable")
    }

    companion object {
        /** 16-bit little-endian mono samples per second, for listening and for speaking (daemon src/voice.ts). */
        const val SPEAK_RATE = 24_000
        const val HEAR_RATE = 16_000
        private val REASONS = setOf("off", "limit", "key", "busy", "unreachable")
    }
}

/** False from a Mac without voice, and from a daemon that does not know it. */
fun StudioApi.voiceAvailable(): Boolean = http.newCall(request("api", "v1", "voice").build()).execute().use { r ->
    r.isSuccessful && ((Json.parseToJsonElement(r.body.string()).jsonObject["available"] as? JsonPrimitive)?.booleanOrNull == true)
}

fun StudioApi.voiceSpeak(text: String): StudioVoiceCall = voice("speak", 45,
    JsonObject(mapOf("text" to JsonPrimitive(text))).toString().toRequestBody("application/json".toMediaType()))

/** [sound] at [StudioVoiceCall.HEAR_RATE]. Nobody keeps it. */
fun StudioApi.voiceHear(sound: ByteArray): StudioVoiceCall = voice("hear", 90, sound.toRequestBody("application/octet-stream".toMediaType()))

private fun StudioApi.voice(what: String, seconds: Long, body: okhttp3.RequestBody) = StudioVoiceCall(
    http.newBuilder().readTimeout(seconds, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).build()
        .newCall(request("api", "v1", "voice", what).post(body).build()))
