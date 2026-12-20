## Why

Reading long conversations on a phone is constrained vertically by the multi-row floating compose bubble and horizontally by a fixed 14 dp chat margin. Folding the compose bubble down to a single-row bar during scroll frees vertical reading room without losing quick access to compose or stop streaming, and letting the owner tune chat text margins in Appearance improves reading comfort without altering bubble elements.

## What Changes

- **Scroll-folding compose bubble**: While scrolling the chat transcript (with the soft keyboard hidden and no composer autocomplete palette open), the floating `Composer` smoothly folds down to a single-row compact capsule showing the placeholder or a single-line draft preview (plus the Stop control while streaming). Tapping the folded bar re-expands the full composer; explicit compose triggers (Quote, Edit & fork, starter chips, pending drafts, new/empty session) also keep or restore the expanded state.
- **Chat text margin setting in Appearance**: Add a new `app.appearance.chatTextMargin` setting to Appearance (registered in `PiSettingsRegistry`, shown inline in `AppearanceScreen` beside Reading Density, and reflected live in the Appearance preview card) with stops spanning tighter to wider prose margins (defaulting to the existing 14 dp). Applying it adjusts horizontal margins on assistant prose text (`AssistantText`) only — user message bubbles, the compose bubble, and tool/activity cards keep their standard margins unchanged.

## Capabilities

### New Capabilities

- `chat-composer-fold`: Fold the chat compose bubble to a single-row bar on transcript scroll and re-expand it on tap or explicit compose actions.
- `chat-text-margins`: Configurable horizontal margins for chat prose text in Appearance settings without affecting bubble or card elements.

### Modified Capabilities

- (none)

## Impact

- `app/src/main/kotlin/app/pi/ui/screens/ChatComposer.kt` (folded single-row presentation and smooth transition)
- `app/src/main/kotlin/app/pi/ui/screens/ChatScreen.kt` (user-scroll nested scroll hook, folded state lifecycle, per-row horizontal margin application)
- `app/src/main/kotlin/app/pi/ui/settings/AppearanceScreen.kt`, `PiSettingsRegistry.kt`, `app/src/main/kotlin/app/pi/ui/SessionModels.kt`, `PiSessionSettingsSync.kt` (`app.appearance.chatTextMargin` preference, UI control, and live preview)
- `app/src/main/kotlin/app/pi/ui/render/rich/PiMermaidView.kt` (or wherever prose width is derived from `screenWidthDp`, to stay within the configured text margin)
- Pure Kotlin unit tests for composer fold state transitions and margin stop normalization, plus static/i18n/startup guards and A35 visual check.
