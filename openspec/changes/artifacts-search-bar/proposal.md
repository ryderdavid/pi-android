# Proposal

## Why

Feed has its search where the other pages have their message box (openspec `feed-search-bar`). The owner wants Artifacts to work that way too, "and make it be there instead of on top" (2027-01-01).

## What Changes

- Artifacts has the same search bar at the bottom. The magnifying glass in its header and the field that replaced the title are gone.
- Names are found at once while typing. What the Mac finds inside is added when it answers.
- The notice after archiving stands above the bar.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `made-things`: where the search is, and when it finds something.

## Impact

`MadeScreen.kt`, `MadeModel.kt`, `MadeStore.kt`; the bar of Feed becomes the shared `PiSearchDock`. Nothing on the Mac.
