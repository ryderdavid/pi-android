# Tasks

## 1. Model
- [ ] 1.1 Parse `board` blocks, `board.json`, the render manifest and element maps, with limits. Verify with JVM tests, including malformed files.
- [ ] 1.2 Load and cache board files through the workspace file API. Verify chunking, Retry and a missing revision with a fake provider.
- [ ] 1.3 Hold feedback and build its message. Verify with JVM tests.

## 2. Viewer
- [ ] 2.1 Card in the conversation with a fixed height.
- [ ] 2.2 Board surface: layout, pan, pinch, fit, zoom to a screen, sharp decode, bounded bitmap cache in `PiMemoryTrimmer`.
- [ ] 2.3 Direction and revision switchers.
- [ ] 2.4 Comments with element outline, list, edit and delete.
- [ ] 2.5 Live screen with sliders and text edits.
- [ ] 2.6 Send, offline state, and fold and process-death restore.

## 3. Guidance
- [ ] 3.1 Teach the `board` block and route design requests in `idea-prompt.mjs`; update daemon tests.

## 4. Verify
- [ ] 4.1 Unit tests, static guards and i18n check.
- [ ] 4.2 On the Galaxy A35: instrumented tests and screenshots at cover and unfolded widths, both themes.
- [ ] 4.3 With the owner's approval, roll out the daemon and install a build on the Fold8.
