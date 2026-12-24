## Why

Setting up a brief in a repository without a Beads board silently puts its issues on the owner's personal board, away from the code they describe. The receiving chat then has to notice and make its own board. The owner also has to type `/goal` by hand when he wants the handed-off work to run until it is finished.

## What Changes

- Setting up a brief always tracks it on the repository's own Beads board, and creates that board when there is none. The preview says which of the two will happen
- Creating the board changes no commit, staged file or Git setting, and sends nothing anywhere
- The first message and `tasks.md` name the repository board, and tell the agent to create one if it is missing
- The setup and continue screens have a switch that writes the first message as a `/goal`. It starts off, and the message still waits for the owner to send it
- Projects prepared earlier on the personal board keep showing their progress after the repository gets its own board

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `openspec-brief-handoff`: adds the repository board and the goal choice
- `cross-workspace-handoff`: adds the goal choice and the board instruction to a continued change

## Impact

`pi-remote-daemon` (`handoff.ts`, `project.ts`) and the app's handoff and continue sheets. Older phones keep working: they see "project board". No existing issue is moved.
