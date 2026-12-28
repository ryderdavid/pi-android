# Tasks

## 0. Agreement
- [ ] 0.1 The owner chooses the look of WeekAgenda and the way to build the package half.

## 1. Blocks and guard (pi-android)
- [ ] 1.1 `cases.json` and the guard in `protocol` (D3, D4). Verify with unit tests: code, addresses, built-in names, imitated approvals, secrets, each limit, an unknown block.
- [ ] 1.2 WeekAgenda as a definition with sample data, and conditions, lists and scales as pure functions. Verify with unit tests: next event, day filter, unread days, cancelled and unconfirmed, open end, another time zone, midnight.
- [ ] 1.3 The blocks and the frame (D1, D3). Verify on the emulator: tap a day, open an event, light, dark, large text, both widths, targets and labels.
- [ ] 1.4 The plain fallback and the budget for long chats (D4, D5). Verify with a broken, an oversized and a newer definition, and more than 100 cards.
- [ ] 1.5 Frame times with six agendas in a chat, against the same chat with words only.

## 2. Preview and sheet (pi-android)
- [ ] 2.1 The request to the phone and its answer (D7). Verify with the daemon's tests and on the emulator, also with no phone there.
- [ ] 2.2 Version line, Undo, "About this element" (D9). Verify with instrumented tests against a stand-in for the Mac.

## 3. The package (pi-studio-extensions)
- [ ] 3.1 Storage, versions, undo, archive (D11).
- [ ] 3.2 The tool and its checks (D4, D6), with the shared cases.
- [ ] 3.3 Card into the message and out of the context (D2). Verify that an old message is the same after revise, undo and archive.
- [ ] 3.4 Style and prompt (D8, D10). Verify that words the owner did not write are refused, and that a new element is given the style.

## 4. Together
- [ ] 4.1 With a throwaway daemon and a real model: define, look, show, "make the days smaller", undo, a second element that follows the style, a missing block.
- [ ] 4.2 All guards and tests, compared with the board.
- [ ] 4.3 Rollout after the owner's yes: one app build, the package for the assistant, sign-off.
