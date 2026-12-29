## Why

The owner switches between a few pinned models. In the chat's model picker they are full rows below search, each as tall as any other, and a model reached through OpenRouter or LM Studio shows only that service's icon, not who made it.

## What Changes

- Pinned models become rounded tiles in three columns at the top of the chat's model picker, above search. They scroll away with the list; search stays at the top.
- A tile and a row show the maker's icon. A router, cloud or local app that serves the model is a small icon overlapping its lower right corner.
- Holding a tile offers Unpin.
- Icons for oMLX and for makers that had none.

Not changed: the picker in Models settings, the pill in the message box, how pins are stored.

## Impact

`ChatSheets.kt`, new `ui/models/ModelMakers.kt`, `ui/models/PinnedModelTiles.kt`, `ui/components/PiModelMark.kt`, `ui/components/PiHeldRow.kt`, `ui/components/PiCheckDisc.kt`, `ui/components/PiListSearch.kt`; `PiMaterial.kt`, `PiIcon.kt`, `PiProviderIcons.kt`, `MadeScreen.kt`, `tools/build-provider-icons.mjs`. Board: `design/boards/pinned-model-tiles`, direction b.
