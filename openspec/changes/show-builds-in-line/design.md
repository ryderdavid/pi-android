## Context

Several chats end in a release at the same time. The owner cannot see which is building or what is next, and a later build can go out without the work of an earlier one.

Impact and constraints: The Sessions drawer, the Mac daemon and the pi-android release script. No card is shown when nothing is building or waiting.

## Goals / Non-Goals

Goal: A foldable Builds card at the top of the Sessions drawer shows what is building, what waits behind it, and whether each later build contains the ones ahead. Tapping a build opens its chat.

Non-goals:

- Build scripts of projects other than pi-android
- Starting, cancelling or reordering builds from the card

## Decisions

- Vertical line with the first build out on top, as in design/boards/builds-in-line direction a
- Reuse DrawerFoldCard, and in the folded header draw the line horizontally with the first build out on the right
- Git ancestry decides whether a build contains the ones ahead, not what a chat claims
- The release script records its start, end and originating chat, because Git cannot tell that a build is running
- A chat joins the line when its work is ready for the owner's yes
- The release script also refuses an outdated build, so the card is not the only safeguard

### Settled while reading the code (2026-12-28)

- **D1 Record.** One file, `build-line.json` in Pi's agent directory (`PI_CODING_AGENT_DIR`), changed only under a lock file. `builds`: id, project (the main checkout, found through Git's common directory), branch, commit, chat (id and session file, or null), state `waiting|running`, pid with its start time, and times. `shipped`: per project the last commit that went out; every release must contain it, so the last one is enough.
- **D2 Which chat.** Pi puts `PI_SESSION_ID` and `PI_SESSION_FILE` in the environment of every command a chat runs. Terminal has neither: that is a build outside a chat.
- **D3 One place for the rules.** `pi-remote-daemon/src/build-line.ts` holds them and imports only Node's own modules, because the release script runs it through `tools/build-line.mjs` in worktrees without `node_modules`. The daemon imports the same file. `locked` moves out of `library-state.ts`, which needs zod, into `lock.ts`.
- **D4 What counts as contained.** The branch of a waiting build is read again each time, so commits after joining count. A running build is the commit it started with. `git merge-base --is-ancestor` decides.
- **D5 After a build has gone out** the next one still lacks it if it lacked it before. So the card also warns about the last shipped build. A waiting build that the shipped commit contains has gone out with it and leaves the line.
- **D6 Shipped** means that the release script ended well: signed and verified. The script knows nothing of the phone, so installing is not shown.
- **D7 Failing** takes a build out of the line like being killed; the chat joins again when it is ready.
- **D8 Way out of a refusal.** The refusal names what is missing and two ways on: merge it, or, if the owner says so, take it out of the line with `leave <id>`. `forget` drops the last shipped commit, for a commit that was rebased after its release. There is no switch that skips the check.
- **D9 To the phone.** The list goes as `builds` in the message of the attention socket, which older apps ignore. The daemon looks every 2 s while a phone listens. No second connection.
- **D10 The request** goes from the daemon into the chat: into its live session, as a follow-up if it is working, through the previous daemon if that one has it, or into a session opened for it. The record remembers what was asked for, so the button changes to "Asked" until the branch or what it lacks changes.
- **D11 "Still being worked on"** is shown for a waiting build whose chat has a turn going; otherwise "Ready, needs your yes".

## Component inventory

- `DrawerFoldCard`: the card, its header, folding. It gets one optional slot after the count, for the small line.
- `slimGroupSegment` and `slimGroupColors`: the body, as the rows of the other cards.
- `SlimChipShell` (SessionSlimRow): the amber "1 lacks a build", through a new `SlimRowChip.Warning`.
- `PiPrimaryButton(compact)`: "Ask this chat to add it". `piClickable`: the row.
- `PiIcons.Layers`, `FolderOpen`, `Check`, `Warning`; `PiType`, `PiTheme.palette`.
- New in `ui/components`: `PiLineStop` (the numbered or running circle with the line below it) and `PiLineMini` (the same, small and horizontal). Nothing existing draws a line of stations.

## Verification

- Card only when needed: when the last build finishes and none is waiting, verify the card disappears
- Order of builds: when one build is running and two are waiting, verify the running build is on top and the others are numbered 2 and 3 below it
- Missing work is visible: when the second build lacks the first, verify a dashed amber line and the name of the missing build appear, and the folded header shows a warning
- Open the originating chat: when the owner taps a build whose chat is known, archived or not, verify that chat opens and the drawer closes
- Build without a chat: when a build is started from Terminal, verify its row reads Started outside a chat and does not respond to a tap
- Ask for the missing work: when the owner taps Ask this chat to add it, verify that chat receives a message naming the missing build
- Refuse an outdated release: when the release script starts on such a commit, verify it stops before building and names what is missing
- Interrupted builds: when a build is killed before it reports its end, verify it is no longer shown as building
