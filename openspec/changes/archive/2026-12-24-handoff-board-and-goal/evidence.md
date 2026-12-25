# Evidence (2026-12-24)

- Daemon: `handoff*.test.ts` and `promotion.test.ts` pass, 32 tests, including setup with the real `bd` 1.2.2 in a repository with staged and unstaged changes. Git head, index, working tree and `.git/config` were the same before and after
- The personal-board progress test passes
- The full daemon suite on this Mac has five failures that also occur on unchanged `origin/main` (f2141bd0): project names, 3.7 Scratch, rolling update, NODE_ENV and real SDK host
- `npm run check` reports errors only in `pi-android-bridge/idea.ts`, which this change does not touch
- App: all JVM unit tests pass; comment, API, i18n, startup and UI consistency guards pass
- A35 (`HandoffGoalChoiceTest`): the switch has the width and look of "Use these names", dark, and light at 1.3 text size. The first picture showed the board line cut off and led to the shorter text; the switch was moved above the files
- `StudioHandoffLiveTest` on the A35 against `idea-lab.ts`, with real taps: a repository without a board and the goal on (new board, epic and tasks, unsent `/goal` draft), and a repository with a board and the goal off
- Released: roll61 on 4211 from 19f3b34e; the release build started on the A35 without a crash, then build 76 was installed on the Fold8 with its data kept
- Not run: the continue sheet on a device. It uses the same switch and is covered by unit tests
