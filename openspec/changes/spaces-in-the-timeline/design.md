## Decisions

### D1. One running page for each space
A store has one `A2uiSpaceApp` per space: the page, its present data, and at most one WebView. The chat card and the full screen are places that show this WebView; it is moved between them, never made twice. So both show the same data at every moment, and a half-typed text or a chosen filter survives the move.

If several cards of one space are visible, the lowest has the page. The others keep their size, show the cover, and offer "Use here". When the place with the page goes away, the next one gets it.

### D2. Only what is on screen runs
A card asks for the page once it is visible and has stopped moving for a moment, so nothing is created during a fling. A page that leaves the screen is paused and kept, at most two of them in a process, and dropped by `PiMemoryTrimmer`. Its data stays, so it can be made again without the Mac.

### D3. The height
The page reports the height of its content. The card is as tall as that, at most 62 % of the screen (between 280 and 640 dp) and at least 120. Until it is known, the height last measured is used, else the limit. A page that measures itself against the window (`vh`) always gets the limit, because it would otherwise chase its own height.

### D4. Scrolling
The WebView does not scroll itself in the chat. A Compose `scrollable` around it takes vertical drags, moves the page as far as it goes, and gives the rest of the drag or fling to the chat. The chat is therefore never trapped. A page control that needs the finger (a slider, a drawing area, a strip that scrolls sideways, `touch-action: none`) says so on touch and keeps that one gesture. On the full screen the page keeps every touch, as in the sheet before.

Rejected: cutting the page off without scrolling. An entry field at the end of a list could then not be reached.

### D5. The full screen
A `Dialog` over the whole screen, as `PiMapScreen`. It is drawn at the chat's root and not in the card: a card is removed when the list moves on, for example when an answer arrives, and would take the screen with it. The chat stays composed underneath, so Back returns to the same place.

`a2uiStarted` and `surfacesStarted` become observable, since the root has to notice that the store exists.

### D6. The keyboard
The full screen shrinks by the keyboard, and the page brings its field into view. In the chat, the page reports where the focused field is, and the card asks the list to bring that part into view, with room for the message box and the header, when the field or the keyboard changes.

### D7. Data in step
Each change is applied to the app's copy as the page does it, and sent. When nothing waits any more, the Mac's answer holds the present data. If it differs from the copy, someone else changed the space, and the page is loaded again with it. A card that becomes visible, a card with a higher revision, and a connection that returns ask the Mac again. An answer that was overtaken by a change made meanwhile is thrown away.

### D8. Waiting changes survive a restart
Each waiting change is one small file in the app's private, not backed-up storage, removed when the Mac took or refused it. When the space is shown again, they go out first, in order and under their names, so one that had arrived counts once.

### D9. The same space again
Creating a surface that exists stays an error, except for a `Space`: it holds nothing but the name, so the second card draws the same surface.

### D10. Isolation
Unchanged: the same locked-down WebView, content policy and request filter. The page's own reports (height, field, touch) are numbers for the layout; they are bounded and reach nothing else.

## Component inventory

| Element | Existing part |
|---|---|
| Card, its row | `PiCard`, `PiType`, the row of the present card |
| Expand | `PiTopBarIcon` with `PiIcons.OpenInFull` |
| Cover while it loads | `SpaceCover` |
| Full screen | `Dialog` with `ConfigurePiDialogWindow`, as `PiMapScreen`; `PiTopBar` |
| Saved, saving, waiting | `SpaceState` of the sheet |
| Try again, Use here, Reload | `PiSecondaryButton`, `PiTextAction` |

Nothing new is drawn.

## Risks

- **A WebView in a list costs frames.** D2. Measured on the emulator with a list that flies past a space.
- **Two pages of one origin.** They share nothing: storage is off.

## Evidence (27 December 2026, emulator with Android 16)

- `SpaceInChatTest`, with a stand-in for the Mac: tick and add in the card with the real keyboard; there and back with a half-typed word while the list moves on; drags and flicks that go on in the chat; a slider that keeps its drag; at most two pages kept; the same space twice, then changed by the agent; a waiting change that survives a new store.
- With the real `pi-spaces` and a separate daemon, in the assistant's chat (`AgentCardsLiveTest`) and an ordinary chat (`AssistantPackagesLiveTest`): used without opening, in step with the full screen, and an item added above the message box and the keyboard.
- Flicking through the list, debug build: median frame 24 to 25 ms over words alone, 27 ms past a space; the slowest frame was not slower (81 against 100 ms, 76 against 116 ms).
- Not measured on a phone, and not on a release build.
