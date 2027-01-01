# Design

## Decisions

### D1. One part for both pages
The bar of Feed moves unchanged out of `FeedView.kt` into `ui/components/PiSearchDock.kt`, with its margins. Each page gives its hint and its words.

### D2. Names at once
Until now every letter showed a spinner until the Mac had answered. The phone knows all names, so it shows those at once, and adds what the Mac finds inside. The spinner is left only while no name fits and the Mac has not answered. If the Mac is out of reach, the names are the result.

### D3. The header stays
The title and Sort and group are always there. Back clears the words, as on Feed; his tab tapped again does too.

### D4. The notice
It is a part of the page's content with the dock's height under it, as on Feed.

## Component inventory

| Element | Built from |
|---|---|
| Bar | `PiSearchDock` (new, from `FeedSearchBar`): `PiComposerShell`, `piComposerCrown`, `PiComposerField`, `PiIconSquareButton` |
| Place, fade | `PiFloatingPage` `dock`, `piDockBox` |
| Notice | `PiNoticeBar`, placed as in `FeedPage` |
