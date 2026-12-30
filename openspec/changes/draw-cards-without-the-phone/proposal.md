# Draw cards without the phone

## Why
The assistant can make his own cards (openspec `assistant-made-elements`), and he sees one before he shows it only when the owner's phone has his chat open (D9 there). Mostly it does not. So he showed cards he had never seen: in the chat of 28 December the person card went through five versions, and each time the owner was the first to see it. What is drawn is also only the card as it opens. The faults he named were inside the tabs and Folds.

pi-studio-extensions now has a designer in the crew who drafts a card, looks at it and mends it before anybody sees it (openspec `assistant-card-studio` there). That only works when a picture comes every time, of every state of the card.

## What changes
- The app can run on the Mac in an emulator as a client that only draws cards. The daemon asks it first, and the phone only when it is not there.
- A card can be drawn in another state than the one it opens in: a tab in front, every Fold open.
- The one of the crew who designs cards may have them drawn. Nobody else of the crew may.
- A script starts the emulator and the drawing client, and a launchd job keeps them there.

## What does not change
- What the phone draws, and when. A phone from before this change answers as before.
- The roster of the crew: an older daemon in the rolling chain must still read it.
- Nothing is shown to the owner by any of this. A drawn card is a picture for the one who asked.

## Impact
- `pi-remote-daemon`: `element-draw.ts`, `assistant-link.ts`, `agent-routes.ts`, `crew.ts`, `crew-roster.ts`, `server.ts`, `idea-extension.mjs`.
- `app`: `ElementDrawing.kt`, the tabs and Fold of the catalog, a debug-only screen `CardDrawerActivity`.
- `tools/card-drawer.sh` and a launchd job.
