## Decisions

- **D1. One row for a job.** `CrewThreadRow` gets what `CrewRow` in the chat has: `topBarTitle` instead of `prose`, and the accent colour while it runs. It gains an optional arrow, which the Team page asks for.
- **D2. Feed's filters move into the top of `PiFloatingPage`** with `PiFilterRow`, as in Sessions and Changes. The chosen filter is held by the tab. `PlaceHeader` takes the line and may colour it: a problem is still said there, in the warning colour.
- **D3. The words of an idea's button** are a new optional field `go` of an item (at most 24 characters), written by whoever leaves the idea. Without it the button says "Start". A tap sends the same message as before: the words change nothing about what is permitted.
- **D4. The first stop.** `PiLineStop` gets a small form without a number. A stop leads to the list of what is closed, as the link did.
- **D5. The path.** The arrows are the icon at 12 dp with 4 dp on both sides. The tap area of a name grows by a layout that reports only the size of the words, so it is 48 high and reaches 8 further to each side without moving anything.
- **D6. What closes.** The app counts, because only it knows the marks. What stays open is said by the sender in a new optional property `rest`; without it the app says only what closes. The daemon passes the properties of package cards on as they are.

## Component inventory

`PiFilterRow`, `PiChip`, `PiFloatingPage`, `PlaceHeader`, `PiCardGroup`, `PiSwitchRow`, `PiLineStop`, `piLineBelow`, `PiIcon`, `PiPrimaryButton`, `CrewThreadRow`. New: the small stop in `PiLine.kt`.

## Not changed

Cards on the Team page stay split. "Waiting for you" stays. Ideas keep Discuss and the cross instead of "Not now".
