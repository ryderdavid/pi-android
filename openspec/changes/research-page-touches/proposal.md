## Why

On build 157 the owner asked to show the dot paper of Research "only on the actual chat, not the chat picker" (31 December 2026). He also asked that, unfolded, the background of the tabs at the side is gone before the status bar, because its edge cut through the date there.

## What Changes

- Beside a chat, on the unfolded phone, the list of earlier questions has the plain page. Folded it keeps the dots (the owner, on build 158: "uniform on the fold screen only").
- Unfolded, the ground of the tabs and its line fade out below the status bar, on every page.
- An open question and the empty page where a new one begins keep the dots.

## Capabilities

### Modified Capabilities
- `research`: where the dots are.
- `app-tabs`: how the tabs at the side end at the top.

## Impact

`ResearchScreen.kt`, `PiTabBar.kt`. Goldens of Research and all unfolded ones.
