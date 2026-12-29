## Context

The app has one root destination, the coding chat, with Sessions as a panel over it that has a position of its own, and the assistant as another destination. The panel already fills the screen.

## Decisions

### D1. Where the bar stands
`PiRoot` owns it, below everything it draws. What is above keeps clear of whichever is higher, the bar or the keyboard, by consuming the inset (as the assistant's part did before). The bar is gone while something fills the screen by itself: the terminal, a side conversation, his computer, the model picker, somebody new, and while the app is being set up. `LocalTabBar` says that it stands, for code that reads insets directly.

### D2. Without an assistant
A phone without a Mac, or whose Mac has no assistant, has one tab, so there is no bar and Sessions stays the panel that it was. Whether there was an assistant the last time is remembered, so the bar is there at once after a start, also while the Mac is out of reach. His name and look are remembered as well, and what is written to him before the Mac is there is kept for it: the app begins with his chat.

### D3. Coding is the chat with its list over it
The panel stays what it is, at position 1 when Coding opens. With the bar it is a page: no way to close it, and in the chat the button at the top left leads back to it. Swiping right in the chat still pulls it in. Rejected: a new destination for the list. The chat below would be thrown away and built again at each change.

### D4. Coming back
Each tab keeps its place. Tapping the tab that is open goes to its beginning: his chat, the list. Back goes from a chat to the list, from any tab to Agents, and from there out of the app. A notice, a share or a card that opens a chat goes to Coding.

### D5. Unfolded
The list has 348 dp on the left and the chat the rest. The chat is told the width that it has (`LocalConfiguration`), because its pictures and diagrams are measured by the width of the screen.

### D6. The list
Order: needs the owner, pinned, working, recent. The projects with chats are chips, the one of the open chat first, then by their last chat. By project stays a choice in the view menu. A row's second line is the project and what is going on: the work, else the last note, else nothing. The count of messages and the Active mark go. Chats untouched for seven days are behind one line, and not while something is searched or a project is chosen.

### D7. The entry field
`PiComposerShell` and `PiComposerField` at the bottom of the list. It names the project: the chosen filter, else that of the last chat. Sending makes a new chat there with the message in it. Unfolded there is a round + instead, because the chat has a field beside it.

## Component inventory

| Element | Built from |
|---|---|
| Bar | `PiTabBar` |
| Icons | `Lucide.Pi`, `Lucide.LayoutGrid`, `Lucide.Newspaper`, new `PiIcons.Octopus` |
| Entry field | `PiComposerShell`, `PiComposerField`, `PiComposerSendButton`, `PiChip` |
| Filters | `PiChip` |
| Rows | `DrawerSessionRow` |
| Round + | `PiNewSessionOrb` |
| Reading the list again | Material's `PullToRefreshBox` |

## Risks

- A chat loses the height of the bar while nobody types.
- The list's gestures were made for a panel. They are tested on the emulator in both forms.
