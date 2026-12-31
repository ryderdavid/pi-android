## Why

Mocks are the spec of a change until it is built. After that nothing says how a screen has to look: a later change can move it, and nobody notices until the owner does. On 30 December 2026, after he had tried build 150, he asked to "record every screen that you have in the code as a golden", to "establish a visual spec and also pin the code that represents each of those screens".

## What Changes

- Every screen and sheet of the app that can be opened without a Mac is photographed on the Galaxy A35, in light and dark, with practice data, from the code of the latest release. A long page is recorded to its end.
- Each golden names the source files that drew it, taken from the running composition, with their hashes.
- `tools/goldens.mjs` says which goldens are touched by a change, takes them again and compares, and takes over a wanted change.
- What has no golden is listed with the reason.
- A board shows them all.

## Capabilities

### New Capabilities
- `golden-screens`: how the finished app is held as a visual spec.

## Impact

`design/goldens/`, `design/boards/goldens/`, `tools/goldens.mjs`, `app/src/androidTest/kotlin/app/pi/goldens/`, `AGENTS.md`. The app itself does not change.
