package app.pi.protocol.a2ui

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Typed actions (D5) and their receipts (D6).
 *
 * An action leaves the phone as the `a2ui.action` host command, which calls the SDK's
 * `sendCustomMessage` with `customType: "a2ui.action"`. The resulting `custom_message`
 * entry is the receipt: it is in the session JSONL, follows `/tree` branches and reaches
 * every paired client, and the app draws it natively.
 */
object A2uiActions {
    const val ACTION_TYPE = "a2ui.action"
    const val ERROR_TYPE = "a2ui.error"

    /** The finished report's "Archive chat" button. The app does this itself; the agent never sees it. */
    const val ARCHIVE_CHAT = "chat.archive"

    /** The data-model key an agent sets to mark an answer final (D6: Change is then hidden). */
    const val FINAL_POINTER = "/final"

    /** Size limits shared with the host (`sdk-host/commands/a2ui.mjs`). */
    const val MAX_CONTEXT_BYTES = 16 * 1024
    const val MAX_NAME = 128
    const val MAX_ID = 256
    const val MAX_USER_MESSAGE = 2048
    const val MAX_SUMMARY = 160

    /**
     * What the app asks the host to send. Only the context the component declares is in
     * [context] (`sendDataModel` stays off, D5).
     */
    data class Outgoing(
        val name: String,
        val surfaceId: String,
        val sourceComponentId: String,
        val context: JsonObject,
        val userMessage: String?,
        /** One line for the receipt, written by the app from the component, never by the model. */
        val summary: String,
        /** The earlier receipt's id when this answer replaces it (Change). */
        val supersedes: String?,
        /** True when the source component's catalog definition steers (D5). */
        val steer: Boolean,
        val timestamp: String,
    ) {
        /** Arguments of the `a2ui.action` host command. */
        fun commandArgs(): JsonObject = buildJsonObject {
            put("name", name)
            put("surfaceId", surfaceId)
            put("sourceComponentId", sourceComponentId)
            put("context", context)
            userMessage?.let { put("userMessage", it) }
            put("summary", summary.take(MAX_SUMMARY))
            supersedes?.let { put("supersedes", it) }
            put("steer", steer)
            put("timestamp", timestamp)
        }

        /** Null when the action is within the limits the host and daemon enforce, else why not. */
        fun violation(): String? = when {
            name.isEmpty() || name.length > MAX_NAME -> "action name"
            surfaceId.isEmpty() || surfaceId.length > MAX_ID -> "surfaceId"
            sourceComponentId.isEmpty() || sourceComponentId.length > MAX_ID -> "sourceComponentId"
            (userMessage?.length ?: 0) > MAX_USER_MESSAGE -> "userMessage"
            A2uiSessionFold.utf8Length(context.toString()) > MAX_CONTEXT_BYTES -> "context larger than ${MAX_CONTEXT_BYTES / 1024} KiB"
            else -> null
        }
    }

    /** One `a2ui.action` entry, read back from the transcript. */
    data class Receipt(
        /** The transcript row's key. */
        val key: String,
        /** The action's id (`details.id`, assigned by the host). */
        val id: String,
        val name: String,
        val surfaceId: String,
        val sourceComponentId: String,
        val summary: String,
        val supersedes: String?,
        val context: JsonObject,
    )

    /** Reads a receipt from a `custom_message`'s `details`; null when it is not one. */
    fun receipt(key: String, details: JsonElement?): Receipt? {
        val d = details as? JsonObject ?: return null
        val id = d.str("id") ?: return null
        val name = d.str("name") ?: return null
        val surfaceId = d.str("surfaceId") ?: return null
        return Receipt(
            key = key,
            id = id,
            name = name,
            surfaceId = surfaceId,
            sourceComponentId = d.str("sourceComponentId").orEmpty(),
            summary = d.str("summary")?.takeIf { it.isNotBlank() } ?: name,
            supersedes = d.str("supersedes"),
            context = d["context"] as? JsonObject ?: JsonObject(emptyMap()),
        )
    }

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
}

/** Every receipt of a session, resolved: which surfaces are answered, and which receipts were replaced. */
data class A2uiReceiptBook(
    val receipts: List<A2uiActions.Receipt>,
) {
    /** Receipt ids that a later receipt superseded (D6: "the earlier receipt shows as replaced"). */
    val superseded: Set<String> = receipts.mapNotNull { it.supersedes }.toSet()

    /** Surface id → its current (latest, not superseded) receipt. */
    val answered: Map<String, A2uiActions.Receipt> = LinkedHashMap<String, A2uiActions.Receipt>().also { map ->
        for (r in receipts) if (r.id !in superseded) map[r.surfaceId] = r
    }

    fun isAnswered(surfaceId: String): Boolean = surfaceId in answered

    companion object {
        val EMPTY = A2uiReceiptBook(emptyList())
    }
}

/** The data-model flag an agent writes to mark an answer final (D6). */
fun isFinal(dataModel: JsonElement?): Boolean =
    ((dataModel as? JsonObject)?.get("final") as? JsonPrimitive)?.booleanOrNull == true

/** `a2ui.error` (D7): what failed, for the model to resend. */
object A2uiErrors {
    /** Automatic repairs per surface (or per fence when no surface could be named). */
    const val MAX_AUTOMATIC = 2

    fun commandArgs(fenceKey: String, problems: List<A2uiProblem>, source: String, attempt: Int): JsonObject = buildJsonObject {
        val surfaceId = problems.firstNotNullOfOrNull { it.surfaceId }
        if (surfaceId != null) put("surfaceId", surfaceId) else put("surfaceId", JsonNull)
        put("fence", fenceKey)
        put("attempt", attempt)
        put("errors", kotlinx.serialization.json.JsonArray(problems.take(8).map { JsonPrimitive(it.describe()) }))
        put("source", A2uiSessionFold.clipUtf8(source, 8 * 1024))
    }
}
