## Context

`handoff.ts` used `bd` when `<repo>/.beads` existed and `bdg` (the personal board) otherwise. `bd init` normally commits to the checked-out branch, and in a test with bd 1.2.2 that commit included an unrelated staged file.

## Goals / Non-Goals

Goal: work is tracked where its code is, and the owner chooses in the sheet whether the first message is a goal.

Non-goals: moving issues between boards, choosing the personal board, pushing a board to a remote, starting a goal without the owner sending it, goal limits (`--time`, `--cost`), and a goal for repairing a plan OpenSpec rejected.

## Decisions

- D1 No personal-board choice. The owner asked for the repository board to be used or created
- D2 Run `bd init` in a temporary folder under `.worktrees`, with `GIT_CEILING_DIRECTORIES` so it finds no repository, then rename its `.beads` into the main checkout. An interrupted setup never leaves half a board, and Git is not touched. The folder shows as untracked, for the owner or agent to commit
- D3 No Dolt remote is configured, so nothing can be published from a public repository by accident
- D4 The issue prefix is the initials of a name with several words (`pi-android` gives `pa`), otherwise its first 8 letters and digits
- D5 The preview answers `board: "local"` plus `createsBoard`. Phones that do not know the new field still say "project board", which is true
- D6 A board that appears between preview and confirmation makes the preview stale, as before
- D7 When a later step fails, the new board stays with its issues closed, like any other board
- D8 `project.ts` reads a prepared project from the board it was recorded on, not from the board that exists now
- D9 The goal text states a checkable end: tasks done, strict validation, tests, issues closed. The ordinary message follows it unchanged
- D10 The switch is off each time, because a goal can run for a long while and spend money

## Component inventory

| Element | Built from |
| --- | --- |
| "Keep going until it's done" switch, in both sheets | `PiCard` + `PiSwitchRow`, as "Use these names" in the same sheet |
| Its heading "First message" | `PiSectionHeader` |
| Board line in the preview | the existing `PreviewGroup` row |

## Risks

- `/goal` comes from `pi-goal-loop`. Without it the text reaches the agent as an ordinary message with the same instructions
