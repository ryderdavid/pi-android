## Context

Drawn on `design/boards/assistant-elements`. The first screen of each direction is a real picture: parts of today, drawn by today's app code on an emulator.

The owner's goal: elements are set up as an extension of the assistant and need no rebuilds. So everything that can happen on the Mac happens there.

### What the installed app can draw (measured, 27 December 2026)

A week agenda was written with nothing but the parts of today and drawn with `A2uiGalleryScreenshotTest`, light and dark, at normal and 1.3 times text size, on the narrow width. The pictures show how it is drawn; tabs and sheets were not tapped in this test (1.6 does that).

| Wanted | With the parts of today |
|---|---|
| Next event, seven days, notes, cancelled, unconfirmed, days not read | works |
| A tap on a day | works: `Tabs` shows only that day, or a sheet opens |
| Details of an event | works, in a sheet (`Modal`), not in place |
| Moon phase | works as a character |
| Hours drawn as a track, struck-out text, colours for a state, larger type, time left that moves on | not possible |

Limits that the extension has to respect:

- More than 200 parts in a card, and the whole card fails. Written plainly, 22 events needed 329 (Strip) and 375 (Lines) parts. Written densely, 131 and 177.
- The library's own repeat is no way out: with lists in lists it splits its budget and leaves out content ("3 more not shown").
- The same part can be used in two tabs, which saved almost half.
- Eight tabs no longer fit at large text, so names are cut. Lines has no tabs and does not have this problem.
- 20 surfaces in the loaded part of a chat. The next card fails. Only a build can raise this.

## Decisions

### D0. WeekAgenda starts as Lines
The owner chose Lines on 27 December 2026: one line for each day, the whole week at a glance. Step 1 makes what the screen `lines/installed` shows, where Open brings up a day in a sheet. Step 2 brings it to `lines/week` and `lines/day`. It is only the first version: he changes it later by saying so, also to days side by side.

### D1. The extension works out, the app draws
A definition is a list of parts with conditions, repeats and formats. `pi-elements` works these out with the data when the card is shown and writes plain A2UI parts. Lists are written out, not left to the app's repeat. So conditions, filters, sorting, dates and amounts can grow in the extension without a build.

Rejected: an interpreter in the app (each change to the language needs a build), and HTML drawn natively.

### D2. Blocks have a stand-in
A definition may use every block of D4. For each one the extension has a stand-in made of the parts of today:

| Block | Stand-in |
|---|---|
| `Words` | `Text` as heading, body or caption; struck out becomes "(cancelled)" or the like, from the definition |
| `Moment` | the time as text, worked out when shown; never "in 3 h", which would soon be wrong |
| `Box`, `Badge` | `Card`, caption text |
| `Grid` | rows of equal weights |
| `Press` with `Show` | `Tabs`, if it chooses one of several parts |
| `Fold` | a button and a sheet |
| `Meter`, `TimeTrack`, `Draw` | the text that the definition must give for the screen reader |

So one definition works before and after the build. If a card is over a limit, it is written densely, then without details and with a line that says so, and at last as plain rows of its data.

### D3. The app says what it can draw
After connecting, the app calls the agent function `elementClient` with its blocks and their versions and limits, over the existing `a2ui.call`. No daemon change is needed for it. The extension keeps the last answer. An app that never called is taken for one with the parts of today. `show` uses a block only if it was named, else its stand-in, and `propose` says which blocks are standing in. A block that nobody knows is refused by name.

A card is finished when it is shown, so an older phone that opens a newer card shows its text rows (D6), and a card made before the build keeps its simpler look.

### D4. The one build: eleven blocks
Only what must happen on the phone needs a block.

| Block | What it does |
|---|---|
| `Words` | every text role and tone, struck out, a line limit |
| `Moment` | clock, date, span or time until, moving with the clock |
| `Box` | a surface with a tone, a shape and padding |
| `Grid` | equal columns that wrap instead of getting too narrow |
| `Press` | a tap that sets or toggles a value of the card, with a look for "chosen" |
| `Show` | one part or another by a value of the card or the time |
| `Fold` | a head and a part that opens in place |
| `Badge`, `Meter` | a state in words; a share as bar or ring |
| `TimeTrack` | hours with blocks: open-ended, unconfirmed, now, unknown |
| `Draw` | line, arc, circle, ellipse and path in a fixed box, by role colours |

Lists with checkmarks, comparisons, trackers, timetables, dials, gauges, small graphs, seat or floor plans and calendars can be made of these.

What would still need a build later: new gestures (drag, swipe, pinch, long press), animation, sound and video, live camera or maps inside an element, a new kind of input, reading something from the phone, and elements outside the chat such as a home screen widget. `Draw` covers a new kind of picture, but not a new kind of touch.

### D5. The card carries everything; nothing is synced
When a message ends, the package replaces `[[element:<card>]]` with the finished surface, and before the next request to the model puts the short name back, as `pi-spaces` does. An old message draws the same after a change, an undo or an archive.

### D6. What is refused, and where
In the extension, before anything is stored and again before a card is written:

- Only the parts and blocks of this design. No approval, hand-over, sign-off, space, canvas or mail card, no field for secrets, no agent function, no `openUrl`.
- A name is new, whatever its case or spacing. An action is called `element.<name>.<act>`, arrives as a message, and is never an approval.
- The words of a button belong to the definition. Words of consent, payment, sending and signing in are refused there, in English and Chinese. A list cannot catch every imitation. What protects is that approvals are made by the daemon or the tool, outside the conversation, and that no card counts as one.
- No address in a definition. A picture's address belongs in the data; the app loads it only if a tool returned it.
- 24 KB and 120 parts for a definition, 12 deep, 60 items for each repeat, 64 KB of data, and the app's own limits for the finished card.
- Text of five words or more that stands word for word in a tool result of this chat is refused in a definition: it belongs in the data. A safeguard, not a proof.

A definition cannot run code, because there is nothing that runs one: the extension knows a closed list of operations, each with a limit.

With the build the app has a gate of its own for surfaces whose root is `Element`, checked against the same file of cases, and draws a refused or broken one as title and plain rows. Until then the app's present rules apply: unknown parts and more than 200 are refused, no address is loaded that no tool returned, and a broken card shows "Could not draw this".

### D7. The tool `element`
`guide`, `list`, `read`, `propose`, `check`, `show`, `revise`, `undo`, `archive`, `restore`, and `style` (`read`, `add`, `change`, `remove`, `undo`).

- `propose` needs name, purpose, inputs, parts and sample data, and answers with every mistake and its place.
- `show` checks the data and gives the short name for the reply. The data is an argument, because long JSON in a reply is often closed wrongly.
- `revise` takes edits and the owner's words and makes a version. `undo` makes the one before current. Nothing is deleted.
- A name or purpose close to an existing one is answered with that one.
- A missing block is named, with what comes closest. The assistant can propose a coding session for it, which asks the owner as always, and use a space until then.

### D8. No restart
Definitions, versions and style are files, read at each use. The list in the prompt is made for each turn. Only a new version of the package itself needs a restart, as with the other packages.

### D9. A real picture (with the build)
`propose`, `check` and `revise` ask the phone to draw the element off screen with its sample data, narrow and wide, light and dark, large text, and get the picture and measured faults. It works while the assistant's chat is open on the phone and uses the daemon's way of asking for the location, so it needs a daemon release.

Before the build there is no picture. The tool then gives an outline of the card in text, with counts and the limits it is close to, and says that nobody has looked at it.

### D10. What he likes
`style.json`: at most 20 lines of 120 characters, each with the owner's words it comes from. `style add` is refused unless those words stand in a message he wrote in this chat, so taps alone teach nothing. `propose` is refused until `guide`, which holds these lines, was read in this chat. A remark about one element makes a version; only a remark meant generally makes a line. The assistant says which of the two it did.

Before the build he reads, corrects and undoes both in words, and the assistant shows them as a list. With the build, a version line with Undo stands under a changed card, and the card menu gets "About this element".

### D11. In the prompt and on disk
One line for each element, at most 30 and 2 KB; the rest through `list` and `guide`.
`<agentDir>/elements/<name>/`: `element.json`, `v<n>.json`, `log.jsonl`; beside them `style.json` with its log, `client.json`, and `cards/<id>.json`. Written under a lock and replaced as a whole.

### D12. The split
| Step | Repository | Needs from the owner |
|---|---|---|
| 1. Package, WeekAgenda, style, stand-ins | pi-studio-extensions, in a session of its own | a yes to load it |
| 2. Blocks, `elementClient`, gate, fallback, picture, sheet | pi-android, this branch | a yes to one app build and one daemon release |

The plan stays here. The contract (blocks, properties, cases) is `protocol/src/test/resources/elements/`; the package has a copy and compares its hash. Step 1 does not wait for step 2.

### D13. The contract of step 2 with the package
All optional on both sides: without the other half, the app shows no version line and the tool gives no picture.

Agent functions the package answers (`a2ui:call`), each at most 4 KB in:

| Name | Arguments | What it does |
|---|---|---|
| `elementAbout` | `{name}` | reads |
| `elementUse` | `{name, version, base}` | makes `version` current, if `base` still is; otherwise refuses |
| `elementStyle` | `{name, act: change, remove or undo, id?, line?, rev}` | changes the owner's lines, if `rev` is still the present state |

Each answers with the present state: `{name, title, purpose, current, versions: [{version, from, at, words?, why?}], style: {rev, undo, lines: [{id, line, words}]}}`, the newest 20 versions. A change made on the phone counts as the owner's own, and the assistant is told of it with the next message.

The picture: the package emits `element:draw` `{requestId, surface, claimed: false, signal?}`, where `surface` is the `createSurface` object of a card made of the sample. The daemon's extension sets `claimed` at once and answers `element:drawn` `{requestId, value}`: `{pictures: [{look, type, base64, width, height, cut?}], faults: [{look, what, where}]}` or `{error, message}`. No answer takes longer than 45 seconds. `look` is `narrow`, `other` (the other brightness), `large` or `wide`.

The version line stands under a card if the one before it of the same element in the loaded conversation was made with another version. Undo goes to the version that one had.

## Component inventory (step 2)

| Element | Existing part |
|---|---|
| Card | `GenBlockCard` |
| Words, badge, tap | `PiType`, `StateChip`, `piClickable` |
| Fold | the head of `FamilyWeek`'s rows, moved to `ui/components` |
| Sheet, rows, menu, edit | `PiSheet`, `PiCardGroup`, `PiMenu`, `PiTextAction`, `PiTextField` |
| Time track | none fits: `PiDayStrip` is upright and for one event. New `PiTimeTrack` in `PiFigures.kt` |
| Meter, drawing, grid | new `PiShare`, `PiDrawing`, `PiEvenGrid` in `ui/components` |

## Risks

- **Tabs are lower than 48 dp in today's app.** Lines uses buttons of 48 dp instead. Step 2 does not change the shared control without the owner.
- **The first version is plainer than the board.** Its picture is on the board, so that the owner decides knowing it.
- **The extension's idea of the limits drifts from the app's.** The app names its limits in `elementClient`; the ones of today are in the contract.
- **Size of the assistant's chat.** A finished week took 7 to 15 KB. A page of messages is limited by its characters. Measured in step 1.
