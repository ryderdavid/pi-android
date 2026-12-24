## 1. Mac service

- [x] 1.1 Create the repository board when it is missing, without touching Git, and report it in the preview
- [x] 1.2 Read a prepared project from its recorded board
- [x] 1.3 Test an existing board, a missing board, a failing `bd init`, a new repository and a real `bd`

## 2. App

- [x] 2.1 Show whether the board is used or created
- [x] 2.2 Add the goal switch to the setup and continue sheets, kept across fold and unfold
- [x] 2.3 Name the repository board in both first messages
- [x] 2.4 Unit tests for the messages, the preview field and the continue flow

## 3. Verification

- [x] 3.1 Daemon tests and type check, app unit tests, static guards and `node tools/check-ui-consistency.mjs`
- [x] 3.2 Compare the switch with "Use these names" on the A35 in the dark and light themes and at 1.3 text size
- [x] 3.3 `openspec validate handoff-board-and-goal --strict`
