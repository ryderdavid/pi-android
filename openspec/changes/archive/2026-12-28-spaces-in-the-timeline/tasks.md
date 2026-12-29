# Tasks

- [x] 1.1 The page as one thing with several places (D1, D2, D7), waiting changes on disk (D8). Verify with unit tests: data in step, an overtaken answer, a restart, who has the page.
- [x] 1.2 The card in the chat (D3, D4, D6) and the same space twice (D9). Verify with a protocol test and instrumented tests on the emulator: tick, add, scroll through and past, keyboard.
- [x] 1.3 The full screen (D5); the sheet is gone. Verify with instrumented tests: there and back with a half-typed word, Back, the list moving underneath.
- [x] 1.4 Compare the card and the screen with the cards around them on light, dark and large text. Run `node tools/check-ui-consistency.mjs`, the static guards and all unit tests.
- [x] 2.1 Rollout after the owner's yes: merge, build, install, sign-off. Build 106; confirmed by the owner on 28 December 2026.
