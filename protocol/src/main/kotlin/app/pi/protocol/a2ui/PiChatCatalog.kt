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
        val phase: Int,
    )

    /**
     * Custom components the app draws, in the order the model is taught them. A component is
     * listed here only once its renderer exists (`PiA2uiComposites`); the daemon's
     * `A2UI_COMPONENTS` must list the same names (`pi-remote-daemon/test/a2ui.test.ts`).
     */
    val CUSTOM: List<Spec> = listOf(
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
