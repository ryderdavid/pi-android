## Why

`pi-turn-lock` syncs an out-of-date copy of a chat by reloading its file. The app ignores that: it acts on `session.bound` only when the session ID changes. The phone keeps showing the old messages until the chat is reopened. A branch change made by an extension is not shown either.

## What Changes

- **SDK host**: after an extension reloads the same session or moves to another branch, send the new state and one `session.reloaded` event.
- **App**: on that event, load the messages again. The composer text stays. A message an extension refused is no longer shown as sent.

## Capabilities

### New Capabilities

- (none)

### Modified Capabilities

- `session-switching`: a chat reloaded by an extension is redrawn.

## Impact

- `app/src/main/assets/guest/sdk-host/controller.mjs`, `host.bundle.mjs`, `tools/sdk-host/test.mjs`, `docs/sdk-host/protocol.md`
- `app/src/main/kotlin/app/pi/ui/PiSessionEngineOps.kt`, a test-phone test
- Needs a daemon rollout and an app build. Either works with the older version of the other, without the redraw.
