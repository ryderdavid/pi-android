package app.pi.protocol.a2ui

/**
 * Finds the `a2ui` fences of one markdown answer, closed or still streaming.
 *
 * The rules are the GFM ones the renderer uses (`PiMarkdownComponents` draws the same
 * fences): an opening run of three or more backticks or tildes, indented at most three
 * spaces, whose info string's first word is `a2ui`, and a closing run of the same
 * character at least as long. A fence with no closing run is still streaming.
 */
object A2uiFenceScan {
    data class Fence(val index: Int, val body: String, val closed: Boolean)

    /** Cheap pre-check, so answers without surfaces are never split into lines. */
    fun mayContain(markdown: String): Boolean = markdown.contains(A2uiWire.FENCE_LANGUAGE)

    fun scan(markdown: String): List<Fence> {
        if (!mayContain(markdown)) return emptyList()
        val out = ArrayList<Fence>()
        val lines = markdown.split('\n')
        var i = 0
        var index = 0
        while (i < lines.size) {
            val open = OPEN.matchEntire(lines[i].trimEnd('\r'))
            if (open == null) { i++; continue }
            val marker = open.groupValues[1]
            val info = open.groupValues[2].trim().substringBefore(' ').lowercase()
            val body = StringBuilder()
            var j = i + 1
            var closed = false
            while (j < lines.size) {
                val line = lines[j].trimEnd('\r')
                val close = CLOSE.matchEntire(line)
                if (close != null && close.groupValues[1][0] == marker[0] && close.groupValues[1].length >= marker.length) {
                    closed = true
                    break
                }
                if (j > i + 1) body.append('\n')
                body.append(line)
                j++
            }
            if (info == A2uiWire.FENCE_LANGUAGE) {
                // While streaming, the last line may be cut mid-token; the splitter only takes
                // objects whose braces have closed, so a partial tail is simply not read yet.
                out += Fence(index, body.toString(), closed)
                index++
            }
            i = j + 1
        }
        return out
    }

    /** True when [body] creates at least one surface (cheap; used to decide what a row draws). */
    fun createdSurfaceIds(body: String): List<String> =
        CREATE.findAll(body).map { it.groupValues[1] }.distinct().toList()

    private val OPEN = Regex("^ {0,3}(`{3,}|~{3,})(.*)$")
    private val CLOSE = Regex("^ {0,3}(`{3,}|~{3,})\\s*$")
    private val CREATE = Regex("\"createSurface\"\\s*:\\s*\\{\\s*\"surfaceId\"\\s*:\\s*\"([^\"]{1,256})\"")
}
