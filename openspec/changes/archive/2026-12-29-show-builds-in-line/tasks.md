## 1. Implementation

- [x] 1.1 Define the build record on the Mac: project, branch, commit, chat, state, process and times
- [x] 1.2 Make the release script record its start and end and refuse a build that lacks earlier ones
- [x] 1.3 Add a small command with which a chat joins or leaves the line
- [x] 1.4 Read the records in the daemon, check Git ancestry, drop dead builds and send the line to the phone
- [x] 1.5 Test the daemon and the script for order, missing work, interrupted builds and builds without a chat
- [x] 1.6 Draw the Builds card with DrawerFoldCard and existing theme parts, in English and Chinese
- [x] 1.7 Open the originating chat on tap and send the request from the warning button
- [x] 1.8 Test the card in the emulator folded, unfolded, with a warning, with two projects and with no builds

## 2. Verification

- [x] 2.1 Check every scenario in specs/ and record the evidence, then run openspec validate show-builds-in-line --strict.

### Evidence (2026-12-28)

`build-line.test` is pi-remote-daemon/test/build-line.test.ts: real Git repositories, the real release script with stand-ins for Gradle and the signing tools, a real daemon with session hosts. `BuildsCardTest` and `BuildsLiveTest` ran on the emulator; the second is the whole app against scripts/builds-lab.ts.

- Card only when needed: BuildsLiveTest (the line is emptied, the card goes), BuildsCardTest
- Order of builds: BuildsCardTest (tops, numbers 2 and 3), build-line.test (the daemon's order)
- Missing work is visible: BuildsCardTest (name, dashed line, folded warning; pictures looked at), build-line.test
- The build ahead has gone out; gone out together: build-line.test
- Open the originating chat: BuildsLiveTest opens an archived chat and the drawer closes; BuildsCardTest for the tap
- Build without a chat: BuildsCardTest (no click action), build-line.test
- Ask for the missing work: BuildsLiveTest (the message is in the chat once), build-line.test (two taps, and a chat whose process had ended)
- Refuse an outdated release: build-line.test runs build-studio-release.sh; Gradle never starts and the missing build is named
- Interrupted builds: build-line.test kills the script; also a failed one, and another process with the same number

With build 116 the real signed release was recorded from start to end, and two other chats joined the line by themselves. Not tried: asking a chat that an earlier daemon still holds.

## Execution tracking

Use the repository's own Beads board (bd) for epic pia-k63. Review pia-k63.1 blocks implementation pia-k63.2. Preparation alone does not authorize execution.

Signed off by the owner, 2026-12-28. The card moved from Sessions to Changes with changes-tab, and the spec says what holds there.
