# Design

## D1. The same code draws
A renderer written again for the Mac would drift from the app. The pictures come from the app itself: the debug build in an Android emulator on the Mac, in a screen that does nothing but draw. It uses `ElementStudio`, which the phone uses too.

## D2. Who is asked
The daemon keeps drawing clients apart from phones. A drawing client connects to `/ws/v1/agent/drawer` with the daemon's token. It gets only `draw` frames and answers on the same socket with `{kind:"drawn", id, value}`. It is not counted as a phone: it gets no view, is asked for no place, and the owner is not taken to be looking.

A request goes to the drawing clients when one is connected, and to the phones otherwise. The Mac's own comes first because it is always the same device and theme, and it is there when he is asleep. The answer says who drew: `by: "drawer"` or `by: "phone"`.

## D3. States
A request may carry `state: {tab, folds}` and `looks`. With `state`, the app draws every Tabs with that tab in front (the last one if it has fewer) and every Fold open, and echoes `state` in its answer. An app from before this change ignores both and draws the card as it opens, without the echo. That is how the asker knows the state was not drawn, and it stops asking for more.

The state is passed as a composition local that `A2Tabs` and `Fold` read for their first value. Nothing is tapped, so the drawing stays out of sight and needs no focus.

## D4. Who of the crew may ask
`crew/designer.json` in the assistant's folder names one member: `{"id": "min"}`. That member's process gets `PI_ELEMENTS_DESIGNER=1`, the drawing is registered in it, and its `phone.draw` is answered. For every other member `phone.draw` stays refused. The roster keeps its shape. The file is written by the crew's installer in pi-studio-extensions.

## D5. The emulator
`tools/card-drawer.sh` makes an AVD of its own (`PiCardDrawer`, a phone, API 35) if there is none, starts it without a window, installs the debug build when it is newer, and opens `CardDrawerActivity` with the daemon's local address and token as extras. The script is the program of a launchd job, so the emulator comes back after a restart. Inside the emulator the Mac is `10.0.2.2`, which the debug build already allows.

The token is passed with `am start` and kept only in memory. The screen is in the debug source set, so a release build does not have it.

## D6. Limits
- One drawing at a time per client, as today. A card in six states is six requests in a row, about 2 s each.
- The emulator holds about 2 GB of memory while it runs.
- The theme of the drawing client is the app's default. The owner's own theme is seen only when his phone draws.

## Component inventory
No new UI. The drawing screen shows one line of text with `PiType` on `PiTheme.palette.background`.
