package app.pi.studio.research

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** JSON that is still being written, as far as it goes. What is open is closed, and a last value that may still go on is left out. */
internal class UnfinishedJson private constructor(private val text: String, private val openText: Boolean) {
    private var at = 0
    private object Broken : RuntimeException() { private fun readResolve(): Any = Broken; override fun fillInStackTrace(): Throwable = this }

    private fun space() { while (at < text.length && text[at].isWhitespace()) at++ }
    /** Null: the text ends before this value does, or so that it may go on. */
    private fun value(): JsonElement? {
        space()
        if (at >= text.length) return null
        return when (val c = text[at]) {
            '{' -> fields()
            '[' -> items()
            '"' -> string()?.let { (said, closed) -> if (closed || openText) JsonPrimitive(said) else null }
            else -> if (c == '-' || c.isDigit()) number() else word()
        }
    }
    private fun fields(): JsonObject {
        val all = LinkedHashMap<String, JsonElement>(); at++
        while (true) {
            space()
            if (at >= text.length) break
            if (text[at] == '}') { at++; break }
            if (text[at] == ',') { at++; continue }
            if (text[at] != '"') throw Broken
            val (name, closed) = string() ?: break
            if (!closed) break
            space()
            if (at >= text.length) break
            if (text[at] != ':') throw Broken
            at++
            all[name] = value() ?: break
        }
        return JsonObject(all)
    }
    private fun items(): JsonArray {
        val all = ArrayList<JsonElement>(); at++
        while (true) {
            space()
            if (at >= text.length) break
            if (text[at] == ']') { at++; break }
            if (text[at] == ',') { at++; continue }
            all += value() ?: break
        }
        return JsonArray(all)
    }
    private fun number(): JsonElement? {
        val from = at
        while (at < text.length && (text[at].isLetterOrDigit() || text[at] in "+-.")) at++
        if (at >= text.length) return null
        val n = text.substring(from, at).toDoubleOrNull() ?: throw Broken
        return if (n % 1.0 == 0.0 && kotlin.math.abs(n) < 1e15) JsonPrimitive(n.toLong()) else JsonPrimitive(n)
    }
    private fun word(): JsonElement? {
        for ((word, means) in WORDS) {
            if (text.startsWith(word, at)) { at += word.length; return means }
            if (word.startsWith(text.substring(at))) { at = text.length; return null }
        }
        throw Broken
    }
    /** What it says, and whether it is complete. */
    private fun string(): Pair<String, Boolean>? {
        val out = StringBuilder(); at++
        while (at < text.length) {
            val c = text[at++]
            if (c == '"') return out.toString() to true
            if (c != '\\') { out.append(c); continue }
            if (at >= text.length) break
            when (val e = text[at++]) {
                'n' -> out.append('\n'); 't' -> out.append('\t'); 'r' -> out.append('\r'); 'b' -> out.append('\b'); 'f' -> out.append('\u000c')
                'u' -> { if (at + 4 > text.length) { at = text.length; break }; out.append((text.substring(at, at + 4).toIntOrNull(16) ?: throw Broken).toChar()); at += 4 }
                else -> out.append(e)
            }
        }
        return out.toString() to false
    }

    companion object {
        private val WORDS = listOf("true" to JsonPrimitive(true), "false" to JsonPrimitive(false), "null" to JsonNull)
        /** Null: it is no JSON. [openText]: a text that is still being written is given as far as it goes. */
        fun read(text: String, openText: Boolean = false): JsonObject? = try { UnfinishedJson(text, openText).value() as? JsonObject } catch (_: Broken) { null }
    }
}

/** What the owner sees of a call while the model writes it (openspec graphics-library D21): the short answer first, then the chart. */
internal data class CallWriting(val answer: String?, val html: String?) {
    companion object {
        private val NONE = CallWriting(null, null)
        fun of(tool: String, writing: String): CallWriting {
            val said = UnfinishedJson.read(writing, openText = true) ?: return NONE
            val answer = (said["answer"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            return CallWriting(answer, if (tool == "chart") UnfinishedJson.read(writing)?.let { whole -> chart(whole, said) } else null)
        }
        /** The chart of a call that is complete. */
        fun chart(args: JsonObject): String? = chart(args, args, finished = true)

        /** As chartPage in pi-remote-daemon/src/chart-tool.ts. Nothing before its title stands, since a page is known by how it begins. */
        private fun chart(whole: JsonObject, said: JsonObject, finished: Boolean = false): String? {
            fun JsonObject.text(name: String) = (this[name] as? JsonPrimitive)?.contentOrNull
            val title = whole.text("title") ?: return null
            val under = whole.text("under") ?: return null
            val spec = said.text("spec")?.let { UnfinishedJson.read(it) } ?: return null
            if (spec["x"] !is JsonObject || (spec["rows"] as? JsonArray).isNullOrEmpty()) return null
            val drawn = JsonObject(spec + ("alt" to JsonPrimitive(title)) + if (finished) emptyMap() else mapOf("unfinished" to JsonPrimitive(true)))
            return "<div class=\"top\"><h3>${esc(title)}</h3><p class=\"soft\">${esc(under)}</p></div>\n<div id=\"c\"></div>\n<p class=\"from\">${esc(said.text("from").orEmpty())}</p>\n" +
                "<script>pi.chart(document.getElementById('c'),${drawn.toString().replace("<", "\\u003c")})</script>"
        }
        private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;")
    }
}
