## Why

After a handoff from one project to another the owner cannot find the new chat again (28 December 2026). Nothing in the original chat leads to it, nothing in it leads back, and its title is the standard first message, which is the same for every worker. The Mac knows the original chat only while it checks the request.

## What Changes

- The Mac names the worker chat when its conversation opens: the plan's title, or the change name when an existing change is continued.
- The Mac keeps which chat a handoff came from and which chat works on it.
- The card of the brief says which chat works on it and how it is doing, and opens it. A second setup is not offered there.
- The status strip below the composer has "From: …" in the worker and "Worker · working: …" in the original.

## Capabilities

### New Capabilities

- `handoff-links`: how the chats of a handoff are named, tied together and opened.

### Modified Capabilities

- (none)

## Impact

- `pi-remote-daemon`: `handoff-links.ts`, the reservation, `GET /sessions/:id/handoffs`
- App: `HandoffLinks.kt`, the brief card, the status strip
- Handoffs from before this change stay without a link: the original chat was not recorded.
- Beads: pia-bqy. Companion change `name-chats-early` in `~/Code/pi-studio-extensions` (pse-1mo).
