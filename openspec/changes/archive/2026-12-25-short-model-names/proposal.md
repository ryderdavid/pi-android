# Short model names and provider icons

## Why

The model pill in the message box shows the raw model id (`claude-opus-5-6`, or a cut-off file name for a local model). It takes a large part of the row and, on a narrow screen, pushes the Ext pill out of view.

## What Changes

- The pill shows one small provider icon and a short model name, such as `Opus 5.6`. The arrow is gone.
- Where the icon already says the family, the pill leaves it out: `6.2 Astra` beside the OpenAI icon.
- The thinking level in the pill is `min` and `med` instead of `minimal` and `medium`. The other levels keep their short words.
- The chat's model picker shows the same icon and the short name with its family, above the full id.
- Names are worked out in the app by a fixed rule. Nothing is asked of a model and nothing is stored.

## Impact

- Owner's choice: direction B, "Tightest", of `design/boards/short-model-names`.
- Code: `ChatComposer.kt`, `ChatScreen.kt`, `ChatSheets.kt`, new `ModelNames.kt` and `PiProviderIcons.kt`, icon drawables, NOTICE.
- No change to the SDK host, to stored settings or to how a model is chosen.
- Not included: the pickers inside Settings keep their full names.
