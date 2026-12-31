package app.pi.protocol.a2ui

import kotlinx.serialization.json.*
import kotlin.math.abs
import kotlin.math.roundToLong

/** Bounded, pure expressions. Leaves are numbers or local state, never other expressions by name. */
object AnswerMath {
    private val state = Regex("/ui/[a-z][a-zA-Z0-9]{0,30}")
    private val arity = mapOf("add" to 2, "sub" to 2, "mul" to 2, "div" to 2, "round" to 1, "clamp" to 3, "choose" to 3)
    private fun safe(n: Double) = n.isFinite() && abs(n) <= 1e12
    fun path(value: JsonElement?): String? = (value as? JsonObject)?.takeIf { it.size == 1 }?.let {
        ((it["path"] ?: it["@path"]) as? JsonPrimitive)?.content?.takeIf(state::matches)
    }

    fun valid(value: JsonElement, depth: Int = 0): Boolean {
        if (depth > 4) return false
        if (value is JsonPrimitive) return !value.isString && value.doubleOrNull?.let(::safe) == true
        if (path(value) != null) return true
        if (value !is JsonObject || value.size != 2) return false
        val args = value["args"] as? JsonArray ?: return false
        return args.size == arity[(value["op"] as? JsonPrimitive)?.content] && args.all { valid(it, depth + 1) }
    }

    fun evaluate(value: JsonElement, read: (JsonElement) -> Double?): Double? {
        if (!valid(value)) return null
        fun visit(v: JsonElement): Double? {
            if (v is JsonPrimitive) return v.doubleOrNull
            if (path(v) != null) return read(v)?.takeIf(::safe)
            val args = v.jsonObject.getValue("args").jsonArray
            val a = visit(args[0]) ?: return null
            val op = v.jsonObject.getValue("op").jsonPrimitive.content
            if (op == "choose") return visit(args[if (a != 0.0) 1 else 2])
            if (op == "round") return a.roundToLong().toDouble()
            val b = visit(args[1]) ?: return null
            return when (op) {
                "add" -> a + b
                "sub" -> a - b
                "mul" -> a * b
                "div" -> if (b == 0.0) return null else a / b
                "clamp" -> { val c = visit(args[2]) ?: return null; if (b > c) return null else a.coerceIn(b, c) }
                else -> return null
            }.takeIf(::safe)
        }
        return visit(value)
    }
}
