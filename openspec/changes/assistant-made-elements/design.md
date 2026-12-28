## Context

Drawn on `design/boards/assistant-elements`. Read before planning: the A2UI adapter and fold, the pinned renderer `a2ui-compose` 0.3.0, `pi-spaces`, the assistant's card instructions and link in the daemon, and the card menu.

What the code already gives:

- The renderer draws a flat list of parts with children, repeats a part over a list, binds values, formats dates, numbers and amounts on the phone, writes local state into the card's data, and limits steps, depth and instances.
- Its functions are a closed set. It has no comparison, filter or relative time, and a part inside a repeat cannot read its parent's item.
- `pi-spaces` puts a card into a message when it ends and takes it out before the next request to the model (`message_end`, `context`).
- The daemon can ask the phone for something only the phone knows (`ask`), used for its location.

## Decisions

### D1. An element is an ordinary surface made of more parts
No second renderer and no template language. A definition is a list of A2UI parts with a root `Element {name, version, title}`. The new blocks join the catalog as parts. So streaming, local state, receipts, "Could not draw this" and the memory rules apply as they are.

Rejected: an interpreter of its own (two of everything), and HTML drawn natively (no end to what it would have to support).

### D2. The card carries its definition; nothing is synced
When a message ends, the package replaces `[[element:<card>]]` with the surface: the definition at its version, and the data. Before the next request it puts the short name back, so the model pays for neither. An old message therefore draws the same after a change, an undo or an archive, also offline and on another phone. A collection on the phone would need a sync and a rule for versions that are gone.

### D3. The blocks
| Block | What it does |
|---|---|
| `Words` | a role of `PiType`, a tone, a line limit, struck out |
| `Moment` | clock, weekday, date, span or time until, in the data's time zone, and it moves with the clock |
| `Box` | a surface with a tone and a shape |
| `Grid` | equal columns, which wrap instead of getting narrower than their least width |
| `Repeat` | a part for each item of a list or of lists within a list; `where`, `sort`, `most`, `empty` |
| `If` | a part, or another, by a condition |
| `Press` | a tap that sets or toggles a value of the card; `selected` by a condition |
| `Fold` | a head and a part that opens in place |
| `Badge`, `Meter` | a state in words; a share as bar or ring |
| `TimeTrack` | hours with blocks from data, open-ended or unconfirmed, now, or unknown |
| `Draw` | line, arc, circle, ellipse and path in a fixed box; numbers bound to data through a piecewise scale |

A condition is data: `{value, is, to}` with `eq, not, in, empty, more, less, before, after`, joined by `all` and `any`. `now` is a value. That covers "the next one": all events, not cancelled, end after now, sorted, first one. A moon is a circle, an arc and an ellipse whose width follows the lit share.

Text, Icon, Image, Row, Column, Divider, Tabs, Button, the inputs and Chart are allowed as they are. Heights never depend on a measurement of children (no `SubcomposeLayout`).

### D4. What is refused, and where
Two gates with the same rules: the package before anything is stored, and the app before anything is drawn. The app does not trust the package. Both run the same file of cases, `protocol/src/test/resources/elements/cases.json`; the package keeps a copy and its hash.

- Only the blocks and parts of D3 inside `Element`. So no `Confirm`, `HandOver`, `SignOff`, `PlanReview`, `Space`, `Canvas`, `MailReview`, no field for secrets, no agent function.
- A name is new: not a catalog name, whatever its case or spacing.
- An action is called `element.<name>.<act>`. It arrives as a message like any other and is never an approval.
- The words of a button are part of the definition, not of the data. Words of consent, payment, sending and signing in are refused there, in English and Chinese. A list of words cannot catch every imitation. What really protects is that approvals are made by the daemon or the tool, outside the conversation, and that no card counts as one.
- No address in a definition. `Image` follows the rule for all surfaces: only addresses a tool returned, or a tap. No `openUrl`.
- At most 24 KB and 120 parts, 12 deep, 60 items for each repeat, 400 drawn parts, 40 shapes, 24 blocks on a track; 64 KB of data.
- Text of a definition that stands word for word (five words or more) in a tool result of this chat is refused: it belongs in the data. This is a safeguard, not a proof. The tool also keeps definition and data in separate arguments.

A card over a limit, or with a part this app does not know, shows its title and its data as plain rows, and says why.

### D5. Limits on the whole chat
`A2uiSessionFold` allows 20 surfaces in a session. The assistant's chat never ends, so elements would use them up. Elements get a budget of their own (100); past it the oldest are drawn as their plain rows.

### D6. The tool `element`
`guide`, `list`, `read`, `propose`, `check`, `show`, `revise`, `undo`, `archive`, `restore`, and `style` (`read`, `add`, `change`, `remove`, `undo`).

- `propose` needs name, purpose, inputs, parts and sample data. It answers with every mistake and where it is.
- `show` takes a name and data, checks the data against the inputs, and gives the short name for the reply. The data is a tool argument and not text of the reply, because long JSON in a reply is often closed wrongly.
- `revise` takes edits and the owner's words. It makes a version; `undo` makes the one before current again. Nothing is deleted.
- A name or purpose close to an existing one is answered with that one, and a new element then needs a reason.
- An unknown block is answered with its name and what comes closest. The assistant can then propose a coding session, which asks the owner as always, and use a space until then.

### D7. A real picture
`propose`, `check` and `revise` ask the phone to draw the element off screen with its sample data: narrow and wide, light and dark, large text. The answer is the picture and a list of measured faults (clipped words, targets under 48 dp, missing labels, contrast). It is drawn by the code that will show it.

It works while the assistant's chat is open on the phone, as with the location, and goes over a route of its own because `a2ui.call` takes 4 KB. Otherwise the tool says that there is no picture, and does not claim that the look was checked. Only sample data is drawn.

Rejected: an HTML twin on the Mac, which would drift from the real thing; an emulator or Robolectric beside the daemon, which is heavy to keep running.

### D8. What he likes
`style.json`: at most 20 lines of at most 120 characters, each with the owner's words it comes from. `style add` is refused unless those words stand in a message he wrote in this chat, so taps alone never teach anything. The lines are part of what `guide` says, and `propose` is refused until `guide` was read in this chat.

A remark about one element makes a version. Only a remark that is meant generally makes a line. The assistant says in the reply which of the two it did.

### D9. Where he sees it
Under a card that is newer than the last one of its kind stands "Week agenda, version 2" with Undo. The card menu gets "About this element": the versions with "Use this", and the lines with edit, remove and undo. The sheet uses agent functions, so nothing starts a turn. A change made there is told to the assistant with the next message.

### D10. In the prompt
One line for each element, name and purpose, at most 30 and 2 KB; the rest through `list`. Blocks and their properties are only in `guide`.

### D11. Files
`<agentDir>/elements/<name>/`: `element.json` (current version, purpose, archived), `v<n>.json`, `log.jsonl`; beside them `style.json` with its log, and `cards/<id>.json` for what was shown. Written under a lock and replaced as a whole, as in `pi-spaces`.

### D12. The split
| pi-android (this branch) | pi-studio-extensions (a session of its own) |
|---|---|
| Blocks, frame, guard, fallback, preview, sheet | Tool, checks, storage, versions, style, prompt |
| `cases.json` and the definition of WeekAgenda as test data | Copies of both, compared by hash |

The plan stays here. Contract first, then the app side, which can be tested without the package, then the package, then both together.

## Component inventory

| Element | Existing part |
|---|---|
| Card | `GenBlockCard` |
| Words, badge, tap | `PiType`, `StateChip`, `piClickable` |
| Fold | the head of `FamilyWeek`'s rows, moved to `ui/components` |
| Sheet, rows, menu | `PiSheet`, `PiCardGroup`, `PiMenu`, `PiTextAction` |
| Edit a line | `PiTextField` |
| Time track | none fits: `PiDayStrip` is upright and for one event. New `PiTimeTrack` in `PiFigures.kt` |
| Meter, drawing, grid | new `PiShare`, `PiDrawing`, `PiEvenGrid` in `ui/components` |

## Risks

- **The blocks are too poor.** WeekAgenda is written as a definition before the package exists. What it cannot say changes the blocks first.
- **Recomposition of many conditions.** Each is read as derived state; `now` ticks once a minute and only on cards that use it. Measured with six agendas in a chat.
- **Two checkers drift.** One file of cases, compared by hash in both test suites.
- **Size of the assistant's chat.** Each card carries up to 24 KB of definition. The first page of messages is limited by its characters, so it may hold fewer messages. Measured before the release.
