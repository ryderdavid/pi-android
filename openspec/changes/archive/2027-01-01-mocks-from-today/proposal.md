## Why

Mocks of Pi Android drifted from the app: they were copied from older boards and goldens. The kit (`design/kit`) ended that for shared parts, but the goldens still hold Display P3 numbers (pia-whk3), 244 of 257 are stale by their hashes without anybody knowing whether they look different, and the plan was to catch them all up in one batch (pia-wr0m). Ryder wants each mock to start from the app as it is today, screen by screen.

## What Changes

- `tools/goldens.mjs` keeps pictures in sRGB. The goldens that exist are converted by calculation, not taken again.
- `check` marks a golden current when it still looks the same. Nobody records it again for that.
- `fresh <screen>` takes one named screen from the code as it is now, for a mock to be held against. It does not touch the golden.
- `check` and `record` no longer take `stale` or `all`; `record` takes named screens only, and only for a changed look that Ryder approved. The batch catch-up is gone from pia-wr0m.
- The kit gets the Stop button, the crew's figures with their rings, and the parts the Feed needs.
- The Feed as it is today is recreated from the kit and compared with a fresh picture.

## Capabilities

### New Capabilities

- `mockup-kit`: what the kit of this app holds and how each part is proven

### Modified Capabilities

- `golden-screens`: colours in sRGB, same look is current, a fresh picture of one screen, records one by one

## Impact

Only `tools/`, `design/`, `app/src/preview`, `app/src/androidTest`, `AGENTS.md` and plans. Nothing under `app/src/main` changes, so nothing is built or installed by landing this.

Not included: taking all goldens again, a change to how the app looks, the tab bar.
