## Decisions

### D1. A separate event
Dropping the ID check on `session.bound` would redraw twice when that event arrives after the app's own switch, and would redraw too early: an extension may still move to another branch after the session is bound. `session.reloaded` is sent once, when the extension's whole operation is done.

### D2. When it is sent
From the command actions given to extensions: after `switchSession` when the session ID is unchanged or a branch change happened inside it, and after `navigateTree` on its own. Not after a cancelled operation, and not for operations the app started, which it already redraws. The host sends a `state` event just before it, because the regular one is delayed.

### D3. What the app does
The same steps as after a switch made by an extension (`afterSessionReplaced`), for the engine on screen only.

### D4. A message an extension refused
Found while testing D3. The app draws a sent message at once and removes it when Pi rejects it, but not when an extension handles it (`disposition: "handled"`), so a message refused by `pi-turn-lock` stayed on screen as sent. Remove it then too. The extension's notice may already follow it, so rows are removed when only notices come after them.
