package app.pi.ui.a2ui

import dev.ynagai.a2ui.compose.ComponentRenderer

/** `pi.chat/v1` custom components (D4): composites drawn with Pi, registered by name. */
internal object PiA2uiComposites {
    val renderers: Map<String, ComponentRenderer> by lazy { A2uiGenComposites.renderers + A2uiDecisions.renderers + A2uiInputs.renderers + A2uiAssistant.renderers + A2uiAgentFunctions.renderers + A2uiCanvas.renderers + A2uiEveryday.renderers + A2uiSignOff.renderers + A2uiSpace.renderers + A2uiHandOver.renderers + A2uiWatching.renderers + A2uiElementCards.renderers + A2uiChats.renderers }
}
