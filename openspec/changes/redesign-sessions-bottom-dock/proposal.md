# Proposal

## Why

The Sessions drawer puts search and new chat above the list, outside easy thumb reach. Duplicate create actions take space from session history without adding functionality.

## What Changes

- In Sessions list mode, move every list control to the bottom: the filter row (project, sort and Named pills with the count) sits directly above a fixed row holding the existing search field and a single circular blue **+**. The field takes the remaining width; the button sits at the trailing edge. The top of the drawer keeps only back, the Sessions/Tree switch and More.
- Reuse the actual chat header plus and its shared glossy accent surface. Remove the drawer header plus, full-width New chat button and redundant create action in the no-sessions illustration.
- Keep list content clear of the dock, keyboard and system navigation. Preserve the list's search, filters, grouping, row actions, and return gesture across folded and unfolded sizes.
- Leave the main chat header, Tree mode, engine commands and session semantics unchanged.

## Capabilities

### New Capabilities

- `sessions-bottom-dock`: Reachable search and new-session controls within the native Android Sessions list.

### Modified Capabilities

None. There are no archived main specs for this screen.

## Impact

Android Compose only, centered on `SessionsScreen.kt` and the reusable new-session control from `ChatTopBar.kt`. No A2UI, preview plugin, HTML, SDK host, daemon, protocol, settings or data migration. The earlier HTML studies illustrate placement only; they are not sources for styling or behavior. Build 44 is the baseline, not a build containing this change. Release numbering, signing and device installation are separate from this plan.
