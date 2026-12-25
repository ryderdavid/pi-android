# Design

## Decisions

- **D1 Rule, not a model.** Pi supplies a display name for nearly every model. `ModelNames.kt` trims the vendor prefix, `Claude`, `(local)` and technical tags (`A3B`, `GGUF`, dates). It is pure Kotlin and works the moment a model appears. A model without a display name is named from its id.
- **D2 Hidden words come back on a clash.** When two different names of one provider would look the same (spaces and case ignored), the first hidden word that differs is shown again. `batch`, `free` and `tee` are always shown because they change what is used.
- **D3 Two lengths.** The pill leaves out `GPT-` and `Gemini` beside their own maker's icon. The picker keeps them. Through a router such as OpenRouter the icon does not name the maker, so both keep them.
- **D4 The icon is the connection, not the maker.** Opus through OpenRouter shows OpenRouter. An unknown provider shows the server icon.
- **D5 Icons are drawables** made by `tools/build-provider-icons.mjs` from `@lobehub/icons-static-svg` (MIT), single colour, tinted as text. They load when first drawn, not at start-up.
- **D6 The pill still says the full name** and the provider to a screen reader.
- **D7 `xhigh` stays `xhigh`** in the pill, because `high` is a level of its own. The thinking picker and screen readers keep the full words.

## Component inventory

- `UnifiedModelThinkingCapsule` (existing pill), `PiIcon` with `PiIconSize.Inline` in the pill and `Row` in the picker, `PiIcons.Server`, `PiType.chipLabel`, `ModelRow` in `ChatSheets.kt`.
- New shared part: `PiProviderIcons` in `ui/components`, because no brand icons exist yet.
