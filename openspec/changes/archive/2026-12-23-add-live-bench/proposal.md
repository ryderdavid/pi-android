## Why

On an unfolded phone the chat takes the whole width and the side pane only opens for briefs, sources and expanded blocks. While Pi works, the state of the work (which spec, which issue, what is running, what changed, which question is open) scrolls away. The owner asked for live elements beside the chat that match the effort at hand, and chose the design on three boards: `design/boards/live-elements-unfolded`, `live-bench-trip` and `live-bench-spec`.

## What Changes

- A **live bench**: a column of cards beside the chat on a wide screen. It appears by itself at the start or end of an answer when there is something worth showing, and leaves when there is not.
- **Change and issues card**: progress on the active OpenSpec change, one row per section with its Beads issue, read from the repository on the Mac. It says so when the spec and the issues disagree. A **What's next** list shows changes in progress and ready issues when the session has looked at them but no change is active.
- **Fact cards** from the session itself: the running command or search, files changed, pages read. These work with Idea mode off.
- Pi's **live surfaces** sit on the bench; the chat keeps a one-line link in their place.
- **Collapse to a bar** above the composer, and back. The bar opens up when Pi asks a question. Folded shut, the bar is what remains, and opens the cards in a sheet.
- A new catalog component, **Shortlist**: options that filter against a number as the owner drags.
- **Live test counts** for Gradle runs on the Mac, from Gradle's own test events. The total comes from the previous run.

## Capabilities

### New Capabilities
- `live-bench`: what the bench and bar show, when, and where the facts come from.

### Modified Capabilities
- `generative-ui`: surfaces may be drawn on the bench instead of in their row; the `Shortlist` component.

## Impact

- `pi-remote-daemon`: `src/plan-progress.ts`, `src/live-tests.ts`, two read-only routes, a session environment variable, catalog and prompt text. Needs a daemon release.
- App: `studio/bench/`, `StudioChatHost.kt`, `ChatScreen.kt`, `A2uiSurfaceHost.kt`, `A2uiInputs.kt`, `PiChatCatalog.kt`, `StudioApi.kt`. Needs an app build.
- One Gradle init script in `~/.gradle/init.d`, installed only after the owner agrees. It does nothing outside a Pi session.
- Out of scope: the `/btw` box (pia-ds4), ticking tasks from the phone, spec and issue cards for on-phone sessions, live counts for other test tools.
