## 1. Implementation

- [x] 1.1 Define the build record on the Mac: project, branch, commit, chat, state, process and times
- [x] 1.2 Make the release script record its start and end and refuse a build that lacks earlier ones
- [x] 1.3 Add a small command with which a chat joins or leaves the line
- [x] 1.4 Read the records in the daemon, check Git ancestry, drop dead builds and send the line to the phone
- [x] 1.5 Test the daemon and the script for order, missing work, interrupted builds and builds without a chat
- [ ] 1.6 Draw the Builds card with DrawerFoldCard and existing theme parts, in English and Chinese
- [ ] 1.7 Open the originating chat on tap and send the request from the warning button
- [ ] 1.8 Test the card in the emulator folded, unfolded, with a warning, with two projects and with no builds

## 2. Verification

- [ ] 2.1 Check every scenario in specs/ and record the evidence, then run openspec validate show-builds-in-line --strict.

## Execution tracking

Use the repository's own Beads board (bd) for epic pia-k63. Review pia-k63.1 blocks implementation pia-k63.2. Preparation alone does not authorize execution.
