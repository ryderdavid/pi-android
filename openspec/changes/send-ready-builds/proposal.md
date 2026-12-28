# Send ready work to a build

## Why

Finished work waits in several chats until the owner remembers it. He cannot see what is in no build yet, and a release branch that combines two efforts is put together by hand.

## What Changes

Below the builds in line, the Builds card lists finished work that is in no build yet. The owner ticks what goes together and sends it as one build (design/boards/builds-ready, direction b).

- A chat says that its work is finished with `node tools/build-line.mjs ready`
- Each entry says whether it is on main or still has to be merged
- "Build these 2" gives the ticked work a place at the end of the line and tells one of the chats to put it together
- Joining the line now means that the owner has said yes

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `build-line`: adds Ready work, Send as one build, Merging in line and Work that went out. Builds on the change show-builds-in-line.

## Out of Scope

- Installing without asking
- Finding finished work whose chat has not said so

## Impact

The build line's record and command, the Mac daemon, the Builds card and AGENTS.md. The card now also shows while nothing is building.
