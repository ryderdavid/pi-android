# Tasks

## 1. Look first

- [ ] 1.1 The owner looks at `design/boards/assistant-in-app` and says what to change. Nothing is built before that.

## 2. App and host

- [ ] 2.1 Final text of a message (D1). Verify with protocol tests: replaced, equal, stopped, several text parts, and history against live.
- [ ] 2.2 `Space` (D2, D3). Verify with unit tests for the waiting changes and an instrumented test of the sheet.
- [ ] 2.3 `HandOver` (D5 to D7). Verify the intents with unit tests and on the A35 with Messages, mail and calendar, sending nothing.
- [ ] 2.4 The line of a look (D8). Verify with a protocol test and an instrumented test.
- [ ] 2.5 Host answers, catalog and bundle. Run the host suite, the daemon tests and the static guards.

## 3. Together

- [ ] 3.1 Packages: tasks 1.6 and 1.7 of `add-assistant-packages`.
- [ ] 3.2 All of it on the A35 with a debug build and a separate daemon, compared with the board.

## 4. Owner-approved rollout

- [ ] 4.1 Daemon release, app build and package installation, each after the owner says yes.
