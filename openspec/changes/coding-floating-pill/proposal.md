# Proposal

## Why
The owner liked the floating pill of Feed, Artifacts and Research and asked for the same in the Sessions list (2027-01-01): the switch of Sessions and Changes in a pill at the top, and the projects, which scrolled sideways in a row of their own, in a drop-down that says Project.

## What Changes
- Sessions and Changes share one floating pill with the switch and the filters. Search stays beside it. Sessions run up behind the pill.
- Project is a drop-down. One choice counts for Sessions and for Changes.
- Changes has Status (All, Needs you with its count, Closed) beside it. Where the two do not fit, they are one menu, Filter.
- While sessions are searched, Project stands at the end of the search field.

## Capabilities
### Modified Capabilities
- `app-tabs`: the header of Coding.

## Impact
`PiPlacePill`, `PiFloatingPage`, `PiMenu`, `PiSeg`, `SessionsScreen.kt`, `SessionsNow.kt`, `ChangesPane.kt`, `Changes.kt`; `ProjectFilters.kt` goes. Nothing on the Mac.
