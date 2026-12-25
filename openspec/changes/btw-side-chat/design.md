## Context

Every chat has one SDK host process, on the Mac or on the phone. It holds the live `AgentSession`, the model runtime with the owner's logins, and the project folder. `pi-btw` solves this for the terminal, but its chat window needs a TUI and it has no step for editing what goes back.

## Goals / Non-Goals

Goal: a question on the side costs the main chat nothing, and an idea reaches the board in one tap.

Non-goals: several side chats per chat, a side chat that edits files, its own model choice, attachments, creating a board, moving pins between boards.

## Decisions

- D1 The side chat runs in the host of its chat, as a second in-memory `AgentSession` from the same SDK, sharing the main session's `ModelRuntime`. It uses the model and thinking level the main chat has when a question is asked. No daemon route is needed, and chats on the phone get it too
- D2 It gets the tools `read`, `grep`, `find`, `ls` and, where a board can be used, `pin_idea`. No extensions, skills, prompts or context files are loaded: instructions such as "always commit" are not for it. Its settings are an in-memory copy, so nothing it does changes the owner's defaults
- D3 It is told the main conversation as text (`serializeConversation`, which shortens tool results), at most the last 60 000 characters, with the first question. Later questions carry only what was added since. Sending the original messages would cost the whole context at full price, because other tools and instructions miss the prompt cache anyway. When something was left out it is told the path of the chat's file, which it can read
- D4 The thread is stored in the chat's own file as `studio.side` custom entries, which Pi never sends to a model. It therefore survives a restart, a move to a new daemon and a move to a project, and needs no store. Entries are read from the whole file, not the current branch, so going back in the main chat does not lose the side chat
- D5 `side` events carry the whole small state, `side.text` only the new text. A client asks `side.state` when it attaches. An answer is seen when the owner has the side chat open; that too is an entry, so both the pill and a second device agree
- D6 The usage of the side chat is recorded in the chat with `appendUsage("side_chat", …)`, so the cost shown for a chat stays true
- D7 Bringing back: the host writes a summary with one request without tools, the owner edits it, and the app sends it as an ordinary message that begins "From the side chat:". While Pi works it is queued as a follow-up. Nothing else reaches the main chat
- D8 Pins are issues with the label `pinned` and status `deferred`, so `bd ready` never offers them. `bd create` cannot set that status, so a second command does; if it fails the new issue is deleted and the pin reported as failed. Every `bd` call uses argument lists, never a shell
- D9 The board is `.beads` of the project, or of the main checkout for a worktree, never one further up. Without one (Scratch), the pin waits as a draft that offers the projects under the code folder that have a board. Without `bd`, there is no pin tool and no pin button
- D10 Edit and Undo only accept issues this side chat created
- D11 "Pin for later" on an answer sends the owner's words "Pin that for later" and names the answer to the model. There is one way to pin, so the title is always written by the model that knows the context
- D12 Start writes a message naming the issue into the main message box and sends nothing, like the live bench
- D13 A host with a running side chat is not idle for a handover, and is not the one ended to make room
- D14 The pill sits left of Ext, where the row does not scroll. On the folded box it shows only when lit
- D15 On a wide screen the side chat takes the slot of the canvas and covers the live bench until closed

## Component inventory

| Element | Built from |
| --- | --- |
| `/btw` pill | `ComposerExtensionChip`'s surface; lit: accent fill, `contrastOn` |
| Drawer | `PiSheet(fullHeight)`; pane: the `StudioCanvasPane` surface and `StudioCanvasHeader` |
| Message box | `PiComposerShell`, `PiComposerField`, `PiComposerSendButton`, `PiComposerStopButton` |
| Answers | `PiMarkdownText` |
| Pin card, list rows | `PiCard`, `PiTextAction` |
| Summary or whole chat | `PiSegmentedControl`, `PiTextField`, `PiPrimaryButton` |

## Risks

- A long side question keeps a chat on its old daemon until it ends (D13)
- A chat that has had no answer yet has no file, so its side chat lasts only as long as its process
