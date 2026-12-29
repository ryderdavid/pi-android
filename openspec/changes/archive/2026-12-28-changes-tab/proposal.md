# Follow each change across projects

## Why

The Builds card crowds Sessions and starts with a chat. The owner remembers a feature, not which conversations planned it or which build contained it. A signed build alone cannot tell him if it is installed or closed.

## What Changes

- Replace the card with **Changes**, a Studio tab next to Sessions. Keep Feed when offered and move Tree to the overflow menu when space is tight.
- Use direction B of `design/boards/changes-tab`: one line across repositories, grouped by stage, with Open, Needs you (count), Closed, search and a project filter. A dot signals new requests; no duplicate attention section.
- Open the same detail from any stage: progress, what remains, the change document, Beads and associated chats including archived ones. Keep build controls and route answers to the existing chat or checklist.
- Distinguish landing, building, installation and closure with evidence. Retain release history and state precisely what is unknown.

## Capabilities

### New Capabilities
- `change-tracking`: feature identity, lifecycle, attention, navigation and history across projects.

### Modified Capabilities
- `build-line`: move the persistent build view and unfinished work into Changes; retain latest-main safeguards.

## Impact

Android Studio drawer and navigation, Mac daemon aggregation, build, install and rollout records, tests and workflow docs. Reuse existing attention, sign-off, session, OpenSpec and Beads sources. No new build permissions, changes to other repositories, automatic closure or release as part of planning.
