package app.pi.goldens

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.remember
import app.pi.host.HostAdvanced
import app.pi.ui.models.ModelThinkingLevelsSheet
import app.pi.ui.models.ModelsJsonImportSheet
import app.pi.models.ProviderForm
import app.pi.ui.settings.AppUpdateSheet
import app.pi.ui.settings.InMemoryPiSettingsStore
import app.pi.ui.settings.McpImportSheet
import app.pi.ui.settings.PiSettingsStack
import app.pi.ui.settings.PiThemeStudioSheet
import app.pi.ui.settings.PiThinkingBudgetsSheet
import java.io.File
import kotlinx.serialization.json.JsonPrimitive

/** A page of the settings as the app opens it: [key] is what a search result leads to. */
private fun page(id: String, title: String, key: String?, pages: Boolean = true, then: Stage.() -> Unit = {}) = Golden("settings/$id", title, pages, {}, { settle(700); then() }) {
    val store = remember { InMemoryPiSettingsStore(mapOf("defaultProvider" to JsonPrimitive("studio"), "defaultModel" to JsonPrimitive("orion-large"))) }
    PiSettingsStack(WindowInsets.systemBars.asPaddingValues(), {}, store = store, advanced = { Engine.advanced }, modelsHost = { Engine.host }, extensionsAccess = { Engine.access }, availableModels = Engine.models, focusKey = key)
}

internal fun settings() = listOf(
    page("home", "Settings", null),
    page("search", "Settings: search", null) { type("font") },
    page("models", "Models and providers", "hub:models"),
    page("scoped-models", "Models to cycle through", "hub:scoped-models"),
    page("provider", "One provider", "hub:models") { press("Anthropic") },
    page("provider-new", "A provider of your own", "hub:models") { press("Add Custom Provider / Proxy") },
    Golden("settings/models-levels", "How much each model thinks") { ModelThinkingLevelsSheet({ Engine.host }, Engine.models, mapOf("studio" to "Studio", "lyra" to "Lyra"), mapOf("studio/orion-large" to "high"), "medium", {}, {}) },
    Golden("settings/models-json", "models.json by hand") { ModelsJsonImportSheet({ Engine.host }, mapOf("studio" to json("""{"baseUrl":"http://127.0.0.1:9","api":"openai-completions"}""")), null, {}, {}) },
    Golden("settings/provider-model", "One model of your own provider") { Hidden("app.pi.ui.models.ProviderFormSheetKt", "ModelDetailEditorSheet", ProviderForm.ModelForm("orion-large", "Orion Large", reasoning = true), false, "openai-completions", "studio", emptySet<String>(), { Engine.host }, {}, {}, { _: ProviderForm.ModelForm -> }) },
    Golden("settings/provider-found", "Models a provider offers") { Hidden("app.pi.ui.models.ProviderFormSheetKt", "ProbeModelsPickerSheet", HostAdvanced.ProbeModelsResult("https://models.example/v1/models", listOf(HostAdvanced.ProbedModel("orion-large", "Orion Large", 200_000), HostAdvanced.ProbedModel("orion-small", "Orion Small", 128_000), HostAdvanced.ProbedModel("orion-tiny"))), setOf("orion-large"), {}, { _: List<HostAdvanced.ProbedModel> -> }) },
    page("resources", "Extensions and resources", "hub:resources"),
    page("resources-skills", "Skills", "hub:resources") { press("Skills") },
    page("resource", "One skill", "hub:resources") { press("Skills"); press("night-sky") },
    page("resource-new", "A new prompt template", "hub:resources") { press("Prompt Templates"); press("New") },
    page("resources-flags", "Options that extensions add", "hub:resources") { press("Extension Runtime Flags") },
    page("package-new", "Install a package", "hub:resources") { press("Manage Packages"); press("Install Package") },
    page("resources-packages", "Packages", "hub:resources") { press("Manage Packages") },
    page("resources-context", "Context and system prompt", "hub:resources") { press("Context & System Prompt") },
    page("resources-options", "Package and command options", "npmCommand"),
    page("edit-in-place", "Setting: opened from its page", "npmCommand") { press("Extension Startup Flags") },
    page("mcp", "MCP servers", "hub:mcp"),
    page("mcp-checked", "MCP servers after a check", "hub:mcp") { press("Check"); settle(1_200) },
    page("mcp-server", "One MCP server", "hub:mcp") { press("calendar") },
    page("mcp-new", "A new MCP server", "hub:mcp") { press("Add") },
    Golden("settings/mcp-login", "Sign in to an MCP server") {
        val ui = remember { Class.forName("app.pi.ui.settings.LoginUi").declaredConstructors.minBy { it.parameterCount }.apply { isAccessible = true }.run {
            fun <T> pick(at: Int) = parameterTypes[at].enumConstants!![0]
            newInstance(pick<Any>(0), "calendar", pick<Any>(2), "https://calendar.example/login", "Waiting for you to sign in.", null)
        } }
        Hidden("app.pi.ui.settings.McpServersScreenKt", "McpOAuthSheet", ui, { _: String -> }, { _: String -> }, {}, {})
    },
    Golden("settings/mcp-import", "Import MCP servers") { McpImportSheet({}, { _, _ -> }) },
    page("runtime", "Engine and runtime", "hub:runtime"),
    page("device", "Device capabilities", "hub:device"),
    page("licenses", "Open source licenses", "hub:licenses", pages = false),
    page("license", "One license", "hub:licenses", pages = false) { press("MIT") },
    page("tools", "Tools", "hub:tools"),
    page("prompts", "System prompt", "hub:prompts"),
    page("appearance", "Appearance", "app.appearance.fontSize"),
    Golden("settings/theme-studio", "Theme Studio") { PiThemeStudioSheet(File(context.filesDir, "none"), false, {}, null, {}) },
    page("theme-import", "Import a theme", "app.appearance.fontSize") { press("Import") },
    page("messages", "Chat and messages", "steeringMode"),
    page("compaction", "Compaction and context", "compaction.enabled"),
    page("retry", "Network and retry", "retry.enabled"),
    Golden("settings/thinking-budgets", "Thinking budgets") { PiThinkingBudgetsSheet("Thinking budgets", "How many tokens each level may use.", listOf("low=4000", "medium=12000"), {}, {}) },
    Golden("settings/app-update", "App update", false, { newest(context, "9.9.0") }) { AppUpdateSheet({}) },
    Golden("settings/app-update-none", "App update: nothing newer", false) { AppUpdateSheet({}) },
)
