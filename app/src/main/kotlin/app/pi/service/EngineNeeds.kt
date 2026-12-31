package app.pi.service

/**
 * What each session needs of the one foreground service (openspec add-research-tab D3): it stays while one of them needs
 * it, the CPU is awake while one of them works, and the notification says what the one at work does. [idle] is shown
 * while none is.
 */
internal class EngineNeeds<Who : Any, Status : Any>(private val idle: Status) {
    private data class Need<Status>(val foreground: Boolean, val works: Boolean, val status: Status)
    /** The one that reported last is last. */
    private val needs = LinkedHashMap<Who, Need<Status>>()

    @get:Synchronized val foreground: Boolean get() = needs.values.any { it.foreground }
    @get:Synchronized val works: Boolean get() = needs.values.any { it.works }
    @get:Synchronized val status: Status get() = (needs.values.lastOrNull { it.works } ?: needs.values.lastOrNull())?.status ?: idle

    @Synchronized fun wants(who: Who) = put(who, (needs[who] ?: Need(false, false, idle)).copy(foreground = true))
    @Synchronized fun reports(who: Who, works: Boolean, status: Status) = put(who, Need(needs[who]?.foreground == true, works, status))
    @Synchronized fun leaves(who: Who) { needs.remove(who) }
    @Synchronized fun clear() = needs.clear()

    private fun put(who: Who, need: Need<Status>) { needs.remove(who); needs[who] = need }
}
