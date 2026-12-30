# Tasks

## 0. Agreement
- [x] 0.1 The owner chooses the look of WeekAgenda: Lines (27 December 2026). Step 1 gets a session of its own in pi-studio-extensions.

## 1. The extension, without a build (pi-studio-extensions)
- [x] 1.1 The contract: parts of today with their limits, blocks, refused cases. Verify with a test that compares it with `PiChatCatalog`.
- [x] 1.2 Storage, versions, undo, archive, style (D10, D11). Verify that words the owner did not write are refused.
- [x] 1.3 Conditions, repeats, formats and stand-ins (D1, D2). Verify with WeekAgenda: next event, unread days, cancelled, open end, another time zone, midnight, a busy week under the limits.
- [x] 1.4 The tool and what it refuses (D6, D7). Verify with the shared cases.
- [x] 1.5 Card into the message, list into the prompt (D5, D8). Verify that an old message stays the same after revise, undo and archive, and that a new element needs no restart.
- [x] 1.6 With a throwaway daemon, today's app on an emulator and a real model: define, show, "make the days smaller", undo, a second element that follows the style, a missing block.
- [x] 1.7 Frame times with six agendas in a chat, against the same chat with words only.
- [x] 1.8 Loading it for the assistant after the owner's yes, and sign-off.

## 2. One build (pi-android)
- [x] 2.1 The eleven blocks (D4). Verify on the emulator: light, dark, large text, both widths, targets and labels, and the same WeekAgenda definition against the board.
- [x] 2.2 `elementClient` (D3). Verify with the package: named blocks are used, others stand in.
- [x] 2.3 Gate, plain rows, more cards in a long chat (D6). Verify with the shared cases and more than 100 cards.
- [x] 2.4 The picture for the assistant (D9), also with no phone there.
- [x] 2.5 Version line, Undo, "About this element" (D10).
- [x] 2.6 Released in parts, each signed off by the owner: the blocks with build 112, the picture and Undo with build 141. Frame times were measured for the blocks and not again for the version line.

Evidence for 2.4 and 2.5 (29 December 2026): the package's half is `element-versions-and-pictures` in pi-studio-extensions (fcd7fd6b there), with a run of app, service and a real model against each other. After taking in the latest main: `assistant-link`, `a2ui` and `coding-sessions` tests, the unit tests of cards and protocol, and `ElementVersionsTest` with `ElementCardsTest` on an emulator (10 tests). 2.6 is open: frame times again, one build, one service release, and sign-off.
