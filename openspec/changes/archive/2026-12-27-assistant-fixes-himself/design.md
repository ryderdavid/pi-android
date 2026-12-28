## Context

The assistant is one Pi session that the daemon keeps open (`run-assistant-on-pi`). His shell and file tools work in a Linux computer that reaches neither the Mac nor the home network. That stays so. The owner chose the limits below on 27 December 2026, from a comparison of the request with a stricter first plan.

## Decisions

### D1. One narrow request to the daemon
His two new tools are registered by the daemon's own extension and only pass a request on: the event `studio:call` becomes a `studio.call` frame of the SDK host, and the daemon answers it with `ui.respond`, as with `get_location`. The daemon takes it only from the assistant's session. It checks, asks and acts. Nothing in his process can start a session or write a file by itself.

### D2. The daemon asks
The approval is made by the daemon and not by a dialog of his process, so no package can answer it. It is a card like his others, answered with `/agent/answer`. A question ends with its call: Stop, a restart or 30 minutes count as no.

### D3. Which projects
`assistant-projects.json` beside the daemon's configuration: `{"projects":[{"name","public"?}],"always":[]}`, readable by the owner only. Without it there is no `coding_session`. Only "Always allow" on a card writes to it, and only to `always`. `/coding` lists the permissions and takes one back.

### D4. When he is asked

| | |
|---|---|
| Start | each time, with the project and the full text |
| Start after "Always allow for this project" | not asked, unless the text holds something from outside |
| Reply to a session | the second check of `pi-assistant`; asked when it is unsure |
| Merge, push to main, install, deploy, restart | once in the session's chat, for all of it, before it begins. A rule of its brief, not of code |
| What cannot be taken back, or switches off a protection | asked by code, each time (D5) |

"From outside" is decided in code: evidence that he names as mail, web or note, or eight words in a row that also stand in a result of one of his tools. Such text is handed over in a block marked as untrusted, whoever named it.

### D5. The session
A normal coding session in a worktree of its own, `.worktrees/<slug>` on `assistant/<slug>`, from the project's main branch. It is registered like a prepared project, so the app lists it. No OpenSpec files are written beforehand: the project's own rules say what the session has to plan.

The guard belongs to the worktree, so it is there again when the session is opened later or moves to a newer daemon. It is a `tool_call` handler. **It stops ordinary commands, not a determined program**: a script can still do what a command may not.

It asks about these and nothing else: overwriting or deleting history on GitHub, throwing away uncommitted work in another checkout, deleting a folder outside its own, deleting an app or its data on a phone, deleting the files of his computer or a disk, publishing a package, making a repository public or deleting it, opening something to the internet, and changing his approvals, wallet, logins, allowed projects or the rules of such a session.

Until 27 December 2026 it also asked before merging, installing and restarting, and it looked for words anywhere in a command. In the first two real sessions that made 8 pop-ups, 7 of them for commands that only read or mentioned something, and one for a release that the owner had just approved in the chat. He said that he would press Allow without reading. A question that is not read protects nothing, so only those above are left, and a command is taken apart into its steps (`shell-steps.ts`) first. The price: a session that ignores its brief can merge or install without his yes. Both can be taken back.

In a project marked public, eight words in a row from the problem or the evidence may not be written to a file or a command by the session.

### D6. At most two, and none twice
Two sessions he opened may be running or waiting at once. A new problem that shares most of its words with an open one in the same project is refused with the id of that one, so that he replies there. If it is a different problem he says so with `other_than`, and the owner is asked in any case. A finished session is open until its branch is merged or its worktree is gone.

### D7. The result
A session he opened has the tool `report_back {state, summary, tests}`. If it settles without calling it, the daemon goes by the end of the turn, as for notifications. Changed files come from Git, never from the report. Tests are given as the session's own statement.

The daemon writes one message into his conversation without starting a turn: what happened, and a row that opens the session. It waits until he is idle. The message is marked as sent before it is sent, so a crash loses one rather than repeating it; `status` always has the truth. Records are in one file, so it also works when another daemon has the session.

### D8. What he may change
| Target | |
|---|---|
| `instructions` | his `AGENTS.md` |
| `cards` | `CARDS.md`, his own additions to the card guidance. They come after the built-in text and count where they differ, so that new components still reach him |
| `settings` | the keys of Pi that neither load code nor run a command nor choose where data goes. A key that is not known is refused |

Everything else is refused in code, with the way to a coding session: approval rules, wallet, logins, outbox, firewall, allowed projects, packages, and these rules. They are not targets, and no path can be given.

His instructions may say anything the owner agrees to. The gates do not read them. If a change touches a line about asking the owner, the card says that the built-in questions stay.

### D9. Applying and going back
The card shows the lines in words, `Removed:` and `Added:`, because the dashes of a list look like the signs of a diff.

After the yes the file is written whole, with the version before kept in `assistant/versions`. Card guidance is read for each message and needs no restart. For the rest, when his turn has settled, the daemon ends his process and starts it again, which reads everything afresh. If he does not get ready twice in a row, the version before is put back and he starts with that; the owner is told. `undo` puts back what one change replaced, also after later ones, if those places are unchanged. It asks as well, with the difference.

### D10. The routine on its card
"Change" opens the card itself: instruction, schedule, end, with Save, Pause and Cancel. Fields are filled from `routineLoad`. Save calls `routineSave` once; until it has answered nothing else can be pressed. No message, no turn. The end is optional for a routine that looks at a source first. An older package has no `edit` in its view, and the button stays as it was.

The instruction that the second check of a later run goes by is stored by `pi-assistant` when he changes a routine. A save from the card tells it with `routine:owner-saved`; the owner wrote that text himself.

### D11. Something's wrong
A menu on every card of his chat. It asks for a few words and sends one message with the card's type, id, data and render error, at most 8 KB. The card's part is a `<file>` block, which `pi-assistant` never takes for the owner's words, and his screen shows only what he wrote.

### D12. Opening a note
`knowledge_open {ref}` reads one Markdown page of the vault, by the address that a search returned. The real path must be inside the vault and not in a hidden folder. What it returns is marked as data. The owner knows that this includes areas his selected notes leave out.

### D13. Order of the release
`pi-studio-extensions` is loaded from its checkout by the owner's coding chats, so merging there is part of the release. An app from before this shows a session as something it does not know, and offers no "Always allow" for a project. A daemon from before this has none of the tools. Neither breaks the other.

### D14. A permission is a card in coding chats too
`ctx.ui.confirm` was a dialog over the page in coding chats and a card in the assistant's. Now it is a card at the end of the conversation in both, from the same parts (`PiApproval.kt`). The chat scrolls to it. The dialog is left for pages without a conversation. Menus and fields stay as they are.

## Component inventory

| Element | Built from |
|---|---|
| Approval | `ApprovalCard`, with its lasting answer for a project; its parts move to `ui/components/PiApproval.kt` for D14 |
| Row that opens a session | `PiSecondaryButton` in the agent's bubble |
| Routine editor | `PiCard`, `PiTextField`, `PiSegmentedControl`, `PiPrimaryButton`, `PiSecondaryButton`, `PiTextAction`, and the date and time parts of `A2uiInputs` |
| Card menu, "Something's wrong" | the menu of `PiCommon`, `PiSheet`, `PiTextField` |

## Risks

- A coding session has the owner's full shell. The approval of its text is the real barrier; the guard is a second one.
- Eight words in a row miss a reworded instruction from a mail. The text is still on the card, unless the project is always allowed.
- He is away for some seconds after each change of himself.
