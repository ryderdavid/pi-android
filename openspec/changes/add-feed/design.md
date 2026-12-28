## Context

`pi-feed` runs in every coding chat (`~/.pi/agent/feed`) and in the assistant's process (`~/.pi/assistant/agent/feed`). The app already reaches that process with `POST /api/v1/agent/card/call` (openspec assistant-live-cards).

## Decisions

### D1. The assistant's process keeps the page
Only one process is always open: the assistant's. It answers for both stores. An item is changed in the store it came from. In a coding chat `pi-feed` stays as it is and never fills.

### D2. No new routes
The app uses `card/call` with the names `feedLoad`, `feedSet`, `feedPrefs` and `feedFill`. They start no turn and leave nothing in his conversation.

### D3. One request without tools chooses by number
A fill searches the web once for each interest that is on. Then one request to the owner's model, without tools, gets the interests, the brief, what he saved and dismissed, and the numbered results as JSON. It answers with numbers and short texts. The address always comes from the search result, never from the model, so a page can at most cause a poor pick. Titles that are like an earlier one are left out by code.

### D4. When
At 7, 10, 13, 16 and 19 o'clock, at most three new ones each time and twelve a day. A missed time is made up once. Nothing runs until he has confirmed his interests, while the feed is off, or while another model than his is in use. A failed fill is said on the page and tried again at the next time.

### D5. Interests
Before the first fill he sees proposals. They come from one request over the names of his recent projects, a notes search and the titles in his calendar. Each source has a switch. A proposal always says where it came from. Uncertain ones start off.

### D6. Updates from other packages
`pi-feed` listens for `feed:item {key, title, body, action}` and `feed:gone {key}`. The same key replaces the item, so nothing repeats. `pi-sign-off` and `pi-routines` say it. These do not count against the limits and wait until they are settled or 14 days old.

### D7. Acting
Start on an idea sends one message to the assistant and marks the item as being worked on. It is a request to begin, not permission to send, buy or delete. Discuss puts the item in his message box, not sent. "Not for me" dismisses, with Undo.

### D8. Unfolded, and what it follows
Unfolded the stream has two columns. The board drew the chosen item beside the list, but it would only repeat the card's own words. What the feed follows opens as a sheet, as other settings of a page do in this app. A page's own picture is shown with its story, except GitHub's, which is a picture of text.

## Component inventory

| Element | Built from |
|---|---|
| The way in | `PiSeg` in the top bar of Sessions, with a dot (new: `dotIndices`) |
| Filters | `PiChip` |
| Item | `PiCardGroupRow`, `PiType` |
| Buttons | `PiPrimaryButton`, `PiTextAction`, `PiIconSquareButton` |
| Switch rows | `PiCardGroup` with `PiSwitchRow` |
| Picture | `A2uiRemoteImage` |
| Undo | `PiNoticeBar` |

## Risks

- Cost: up to five model requests a day and up to eight searches each. The page says when it was filled.
- Interests leave the Mac as search words. Names of people and mail are not used; the proposal request is told to leave out private matters.
