## Decisions

### D1. Files
Roster and instructions stay where they are. The owner's settings are in `crew/team.json` (`suggest`, `atOnce`, `off`), not in the roster: its shape is strict, and an older daemon after a rollback must still read it. Before each change of words the state before is added to `crew/versions/<id>.json`, twenty at most. Undo takes the newest one back.

### D2. One way to save
The phone gets each member with `base`, a hash of its words. Every save names the base it was made from and is refused if that is no longer the present one, so that two phones, or the installer, never overwrite each other unseen. A suggestion is only a text: it is saved the same way after the owner has seen the difference.

### D3. Who writes
The assistant's process, because it has the sign-in: one request to his model, without tools, outside his conversation. It is given the present words, the owner's sentence and the common rules, nothing from mail or pages. It answers with replacements of exact passages; an answer that does not fit gets one more try. The daemon applies the length limits and refuses invisible characters. For somebody new it also gets what the assistant remembers about the owner.

### D4. When it counts
Instructions count for the next work. The assistant knows the roster from the start of his process, so he is started again when he is idle and nothing has changed for four seconds. His conversation goes on.

### D5. Characters
A character without a member is offered for somebody new, and gives the new member its id. If none is free, the assistant's own is used.

### D6. The tabs
The bar belongs to the assistant's part only. It stands below the content, under the keyboard, so typing covers it and nothing jumps: what is above it keeps clear of whichever is higher, the bar or the keyboard. It is not there while a side conversation covers the chat or while the model picker is open. On an unfolded phone Team has two panes below the row: the chosen one, and who is at work with how work is handed out.

The bar is a shared part (`PiTabBar`), the first in the app.

### D7. The feed
Its view moves from Sessions into the third tab. Opening a coding chat from an item needs the list of chats, which the assistant's part does not have: it goes by the way that notices use.

### D8. Layout
The owner's choice on 28 December 2026: the line-up. All characters stand in a row at the top of Team, the chosen one lit and the others paler, and what belongs to that one is right below. Nobody is chosen at first: then who is at work and how work is handed out stand there. A second press lets go. With more than five the row scrolls sideways. A list with a page for each one was the other way.

## Component inventory

| Element | Built from |
|---|---|
| Tab bar | new `PiTabBar` in `ui/components`: `surfaceContainer`, `outlineVariant`, `PiType.label`, the accent's fill of a selected chip |
| Row of characters | `AgentCharacter`, `piClickable`, `surfaceContainerHighest` behind the chosen one |
| Rows | `PiCardGroupRow`, `Figure` of `CrewParts`, `PiSwitchRow` |
| Say what should change | `PiComposerShell`, `PiComposerField`, `PiComposerSendButton` |
| Difference, texts | `PiSheet`, `PiTextField`, `PiPrimaryButton`, `PiSecondaryButton` |

## Risks

- A bad sentence can make a specialist worse. The difference is shown first, and undo is on the page.
- A restart of the assistant takes some seconds. It waits until he is idle.
