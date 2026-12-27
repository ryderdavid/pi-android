# Tasks

## 1. Look first

- [x] 1.1 The owner looks at `design/boards/assistant-in-app` and says what to change. Nothing is built before that.

## 2. App and host

- [x] 2.1 Final text of a message (D1). Verify with protocol tests: replaced, equal, stopped, several text parts, and history against live.
- [x] 2.2 `Space` (D2, D3). Verify with unit tests for the waiting changes and an instrumented test of the sheet.
- [x] 2.3 `HandOver` (D5 to D7). Verify the intents with unit tests and on the A35 with Messages, mail and calendar, sending nothing.
- [x] 2.4 `Watch` with picture and history, updated in place (D8). Verify with a protocol test and an instrumented test.
- [x] 2.6 Pictures in `Space`, `Shortlist` and `Watch`, and in a space's page (D9). Verify that nothing moves when they load, that a failed one is left out, and that every other request is refused.
- [x] 2.7 The day behind an invitation and the bubble of a text (D10).
- [x] 2.5 Host answers, catalog and bundle. Run the host suite, the daemon tests and the static guards.

## 3. Together

- [x] 3.1 Packages: tasks 1.6 to 1.9 of `add-assistant-packages`.
- [x] 3.2 All of it on the A35 with a debug build and a separate daemon, compared with the board.

## 4. Owner-approved rollout

- [ ] 4.1 Daemon release, app build and package installation, each after the owner says yes. Done on 26 December 2026 (build 95, roll76); his check of it is open.
- [ ] 4.2 Nothing further is rolled out until the owner has decided whether the packages stay in Pi chats.
