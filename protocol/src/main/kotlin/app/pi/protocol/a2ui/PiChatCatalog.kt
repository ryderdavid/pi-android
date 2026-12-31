package app.pi.protocol.a2ui

/**
 * The `pi.chat/v1` catalog as data: which component names render, which of their
 * properties hold children, how tall each draws its skeleton, and which actions steer a
 * running turn (D4, D5, D7). The JSON Schema the renderer resolves children with is built
 * from this table in :app (`PiChatCatalogDefinition`), and the model's instructions are
 * generated from `docs/design/genui-library/catalog.json` by the daemon (D9). Both read the
 * names here, so a component the app cannot draw is never taught and never accepted.
 *
 * Names follow the library (`docs/design/genui-library/catalog.json`, column `component`)
 * without its `pi.` notation prefix: catalog entity names must be UAX #31 identifiers, so
 * the catalog id is the namespace (see [A2uiWire.componentName]).
 */
object PiChatCatalog {
    const val ID = "pi.chat/v1"
    const val NOTATION_PREFIX = "pi."

    /** The basic catalog's id; surfaces may name it, and then only [BASIC] components draw. */
    const val BASIC_ID = "https://a2ui.org/specification/v1_0/catalogs/basic/catalog.json"

    /** The basic catalog as Pi draws it. Video and AudioPlayer are left out until they play (D4). */
    val BASIC: Set<String> = linkedSetOf(
        "Text", "Image", "Icon", "Row", "Column", "List", "Card", "Tabs", "Modal", "Divider",
        "Button", "TextField", "CheckBox", "ChoicePicker", "Slider", "DateTimeInput",
    )

    enum class ChildKind { Single, List }

    /**
     * One custom component.
     *
     * [minHeightDp] is the skeleton height drawn while the component is referenced but not
     * defined yet; it is also the floor the drawn component keeps while streaming, so a row
     * never shrinks (D7). [steer] marks components whose actions redirect a running task
     * and are therefore delivered as `steer` rather than `followUp` while a turn streams (D5).
     */
    data class Spec(
        val name: String,
        val minHeightDp: Int,
        val children: Map<String, ChildKind> = emptyMap(),
        val steer: Boolean = false,
        /** Event names the component emits; only these leave the phone from it. */
        val actions: List<String> = emptyList(),
        /** Agent functions (D11) the component may call. */
        val functions: List<String> = emptyList(),
        /** A live control (a task, a timer, a light): it stays drawn after each action instead of collapsing to a receipt. */
        val live: Boolean = false,
        val phase: Int,
    )

    /**
     * Custom components the app draws, in the order the model is taught them. A component is
     * listed here only once its renderer exists (`PiA2uiComposites`); the daemon's
     * `A2UI_COMPONENTS` must list the same names (`pi-remote-daemon/test/a2ui.test.ts`).
     */
    val CUSTOM: List<Spec> = listOf(
        // Phase 2: the Gen blocks as catalog components (D4) and the decision composites.
        Spec("Comparison", 140, actions = listOf("comparison.pick"), phase = 2),
        Spec("Steps", 96, actions = listOf("steps.retry", "steps.skip"), phase = 2),
        Spec("Choice", 120, actions = listOf("choice.submit"), phase = 2),
        Spec("Chart", 180, actions = listOf("chart.select"), phase = 2),
        Spec("Flow", 160, actions = listOf("flow.select"), phase = 2),
        Spec("Sketch", 160, phase = 2),
        Spec("Brief", 160, phase = 2),
        Spec("Sources", 48, phase = 2),
        Spec("PlanReview", 160, actions = listOf("plan.approve", "plan.revise"), phase = 2),
        Spec("TextDiff", 140, actions = listOf("edit.apply"), phase = 2),
        Spec("Confirm", 120, actions = listOf("confirm.approve", "confirm.deny"), phase = 2),
        Spec("Drafts", 160, actions = listOf("draft.use"), phase = 2),
        // Phase 3: inputs (3.1), research (3.2), assistant (3.3), agent functions (3.4).
        Spec("Stepper", 56, phase = 3),
        Spec("RangeSlider", 80, phase = 3),
        Spec("Rating", 56, actions = listOf("feedback.rate"), phase = 3),
        Spec("Rank", 160, actions = listOf("rank.submit"), phase = 3),
        Spec("Quadrant", 300, actions = listOf("quadrant.submit"), phase = 3),
        Spec("Allocate", 160, actions = listOf("allocate.submit"), phase = 3),
        Spec("Shortlist", 220, actions = listOf("shortlist.submit"), phase = 3),
        Spec("Recurrence", 140, phase = 3),
        Spec("DateRange", 72, phase = 3),
        Spec("DecisionMatrix", 200, actions = listOf("matrix.commit"), phase = 3),
        Spec("Votes", 160, actions = listOf("votes.submit"), phase = 3),
        Spec("Timeline", 140, actions = listOf("timeline.open"), phase = 3),
        Spec("Entity", 100, actions = listOf("entity.open"), phase = 3),
        Spec("Verdict", 100, actions = listOf("verdict.dig"), phase = 3),
        Spec("Task", 110, steer = true, live = true, actions = listOf("task.pause", "task.resume"), phase = 3),
        Spec("Triage", 200, actions = listOf("triage.apply"), phase = 3),
        Spec("Slots", 160, actions = listOf("slot.book"), functions = listOf("revalidateSlot"), phase = 3),
        Spec("Reminder", 110, actions = listOf("reminder.set"), phase = 3),
        Spec("Timer", 110, live = true, actions = listOf("timer.control"), phase = 3),
        Spec("Light", 120, live = true, actions = listOf("device.set"), phase = 3),
        Spec("Scenes", 96, live = true, actions = listOf("scene.run"), phase = 3),
        Spec("Briefing", 120, actions = listOf("briefing.open"), phase = 3),
        Spec("PeoplePick", 140, actions = listOf("people.done"), functions = listOf("searchContacts"), phase = 3),
        // Phase 4: the canvas tier's conversation card (D8). Live: each approved submit leaves a receipt.
        Spec("Canvas", 96, live = true, actions = listOf("canvas.submit"), phase = 4),
        // The agent's everyday cards (openspec agent-everyday-cards). Only he is taught them; every chat can draw them.
        Spec("Places", 340, live = true, actions = listOf("places.plan"), phase = 5),
        Spec("DayOut", 280, actions = listOf("day.use", "day.swap"), phase = 5),
        Spec("Trip", 260, live = true, actions = listOf("trip.fix"), phase = 5),
        Spec("Waiting", 200, live = true, actions = listOf("waiting.act"), phase = 5),
        Spec("Watch", 260, actions = listOf("watch.start", "watch.decline", "watch.stop"), phase = 5),
        Spec("Deadline", 240, actions = listOf("deadline.prepare", "deadline.lapse", "deadline.remind"), phase = 5),
        Spec("BuyCheck", 260, actions = listOf("buy.next", "buy.skip"), phase = 5),
        Spec("Offers", 280, actions = listOf("offers.reply", "offers.hold"), phase = 5),
        Spec("FamilyWeek", 280, actions = listOf("week.use"), phase = 5),
        Spec("Proof", 220, actions = listOf("proof.check", "proof.enough"), phase = 5),
        // openspec agent-mail-and-model.
        Spec("MailReview", 260, live = true, actions = listOf("mail.act"), phase = 5),
        // Written by the pi-sign-off package, so no chat is taught it (openspec add-sign-off-card).
        Spec("SignOff", 260, actions = listOf("signoff.submit"), phase = 6),
        // Written by pi-spaces, pi-outbox and pi-routines (openspec draw-assistant-packages). They read and change what
        // they show with agent functions of their package, so they stay open and start no turn.
        Spec("Space", 180, live = true, functions = listOf("spaceLoad", "spaceSave", "spacePicture"), phase = 7),
        Spec("HandOver", 220, live = true, functions = listOf("outboxLoad", "outboxMark"), phase = 7),
        Spec("Watching", 300, live = true, actions = listOf("routine.offer", "routine.change"), functions = listOf("routineLoad", "routineSet", "routineSave"), phase = 7),
        // The assistant's own cards and their blocks (openspec assistant-made-elements). Written by pi-elements; drawn only
        // inside an Element that A2uiElements accepts. The app names them with elementClient.
        Spec("Element", 160, children = mapOf("child" to ChildKind.Single), functions = listOf("elementClient", "elementAbout", "elementUse", "elementStyle"), phase = 8),
        Spec("Words", 40, phase = 8),
        Spec("Moment", 40, phase = 8),
        Spec("Box", 48, children = mapOf("child" to ChildKind.Single), phase = 8),
        Spec("Grid", 48, children = mapOf("children" to ChildKind.List), phase = 8),
        Spec("Press", 48, children = mapOf("child" to ChildKind.Single), phase = 8),
        Spec("Show", 40, children = mapOf("then" to ChildKind.Single, "else" to ChildKind.Single), phase = 8),
        Spec("Fold", 48, children = mapOf("head" to ChildKind.Single, "body" to ChildKind.Single), phase = 8),
        Spec("Badge", 40, phase = 8),
        Spec("Meter", 40, phase = 8),
        Spec("TimeTrack", 40, phase = 8),
        Spec("Draw", 40, phase = 8),
        Spec("Link", 48, children = mapOf("child" to ChildKind.Single), phase = 8),
        // Other chats of the owner, written by find_chat of the Mac service (openspec chat-cards). It reads their state there.
        Spec("Chats", 92, live = true, functions = listOf("chatsLoad"), phase = 9),
    )

    private val byName: Map<String, Spec> = CUSTOM.associateBy { it.name }

    /** Agent functions declared in `pi.chat/v1` (D11). The Chat extension registers the handlers. */
    val FUNCTIONS: Set<String> = CUSTOM.flatMap { it.functions }.toCollection(linkedSetOf())

    /** Every component name that renders under [ID]. */
    val COMPONENTS: Set<String> = (BASIC + CUSTOM.map { it.name }).toCollection(linkedSetOf())

    fun spec(name: String): Spec? = byName[name]

    /** True when [name] renders in a surface whose catalog is [catalogId] (null = [ID]). */
    fun renders(name: String, catalogId: String?): Boolean = when (catalogId ?: ID) {
        ID -> name in COMPONENTS
        BASIC_ID -> name in BASIC
        else -> false
    }

    fun knowsCatalog(catalogId: String?): Boolean = catalogId == null || catalogId == ID || catalogId == BASIC_ID

    /** Skeleton height for a component of [name] that has not arrived yet. */
    fun minHeightDp(name: String?): Int = name?.let { byName[it]?.minHeightDp } ?: BASIC_MIN_HEIGHT_DP

    /** True when an action from a component of [name] should steer a running turn (D5). */
    fun steers(name: String?): Boolean = name?.let { byName[it]?.steer } ?: false

    const val BASIC_MIN_HEIGHT_DP = 40
}
