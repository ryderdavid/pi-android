## Why

On 28 December 2026 a specialist was asked about 2 January and could not see that day. The lookup asks for seven days but takes only the first 12 entries, and says nothing about the rest. The week had 19. It cannot look at a later date at all, so plans for weeks ahead are made without the calendar. Two more faults were found there: the hosted service gives a duration and a list of places, where the code expects an end and one place. Both were dropped, so a card that checks whether a slot is still free takes a busy one for free.

## What Changes

- `knowledge_search` for the calendar takes an optional first and last day, at most 62 days apart. Without them it is the next seven days, as before.
- Every entry of the period is read, page by page, up to 200. The result says which days it covers, and says so when there is more.
- An entry has its end and its place. An all-day entry is named as such.

## Capabilities

### New Capabilities

- `calendar-lookup`: which days a lookup covers, that nothing is left out silently, and what an entry holds.

## Out of Scope

- Writing to the calendar
- Choosing single calendars, such as leaving out moon phases

## Impact

- `pi-remote-daemon`: `retrieval.ts`, `fastmail.ts`, `a2ui-functions.ts`, `idea-extension.mjs`. The briefing of the next seven days keeps its first 12 entries.
