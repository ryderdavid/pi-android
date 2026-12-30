## Why

The owner signed off the board `take-over`, and build 145 did not look like it. The ring around whoever has the word lies on the figure's circle and makes it look smaller; in the mock it stands around the whole circle with a gap. The top of the assistant's chat has a fade of its own, larger than on any other screen, which washes out the first line. "Tweak has an answer" stands below the answer instead of above it.

Three things let this through:
- After the sign-off the mock was not opened again. The build was judged from memory and called a match.
- The check pictures had another width (444 dp instead of 392), another theme, and data that left out the answer.
- The guard for shared parts counts what a file draws by itself. A fade that was on record could be made larger, and no rule knows a ring.

The owner, 29 December 2026: "a mock is essentially a visual spec. it needs to be tested as such."

## What Changes

- A signed-off board is the visual spec of its change. The change names board, revision, direction and screens in `parity.json`.
- A check compares the app with the mock, part by part: position and size from the mock's own render, and both pictures side by side. A part of the mock that the app does not have fails, unless the owner agreed to the difference.
- The app is measured at the mock's size, in the mock's theme, with the mock's words.
- The assistant's chat is made to match `take-over`, from shared parts: the ring belongs to the figure, the fade to `PiFloatingPage`.
- Scrims and rings drawn in a screen fail the guard, also in files that had some.

## Capabilities

### New Capabilities
- `mock-parity`: how a signed-off mock is held against the app.

### Modified Capabilities
- `ui-consistency`: scrims and rings.

## Impact

- `tools/mock-parity.mjs`, `tools/check-ui-consistency.mjs`, `app/src/androidTest` (a helper), `AGENTS.md`
- App: `CrewHeader.kt`, `AgentCharacter.kt`, `AgentScreen.kt`, `AgentMessages.kt`
- `pi-remote-daemon`: `room.ts` (where the line of a change stands)
