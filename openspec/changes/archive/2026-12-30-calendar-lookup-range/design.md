## Decisions

### D1. Pages by start time
The hosted `search_events` gives at most 50 entries and no cursor. The next page begins at the start of the last entry, and entries already known are left out by id and start. A page that brings nothing new ends it, so more than 50 entries at one moment cannot loop.

### D2. The days covered are said
The result has `covers: {from, to}`, and `incomplete` with the reason when 200 entries were not enough. A model that sees neither takes a missing day for a free one.

### D3. End and place
The end is the start plus the ISO duration, on the clock of the entry's own time zone. All-day entries have dates and the words "all day". For `freeBusy` and `revalidateSlot` they do not make a day busy, as before: a moon phase is no appointment.

## Risks

- A long period is a long result. 62 days and 200 entries bound it, and descriptions are cut to 400 characters as before.
