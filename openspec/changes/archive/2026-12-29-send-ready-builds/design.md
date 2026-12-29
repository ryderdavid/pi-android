## Context

show-builds-in-line keeps one record of what is building and waiting. Chats joined it when their work was ready for the owner's yes, so work without a yes held up the releases behind it.

## Decisions

- **D1 A list of its own.** Ready work is `ready` in `build-line.json`, not a build with another state: scripts in older worktrees and the running daemon would take that for a waiting build and refuse releases. They keep a field they don't know.
- **D2 Said by the chat.** `ready` records project, branch, commit and chat. It needs a chat, because someone has to do the work. `leave` takes it back.
- **D3 On main** is asked of Git: `origin/main`, else `main`, contains the branch. Otherwise the entry says how many commits are still to be merged.
- **D4 Sending** makes one entry at the end of the line with `parts`, the ready entries in it. The first ticked chat that has no build in line leads and gets the message; its `join` from the release branch keeps the place. If the message cannot be delivered the entry is taken back. One build is for one project.
- **D5 What the tap allows:** merging, building and signing. The message says that installing and a daemon rollout need one more yes. The owner has not decided that a tap covers installing.
- **D6 When it leaves the list.** While a build with it, or of its chat, is in line it is not listed. If that build fails or leaves, it is listed again. It goes for good when that build went out, or when what went out contains its commit. Release branches are often cherry-picked, so ancestry alone is not enough.
- **D7 Merging in line.** A sent build that lacks what is ahead while its chat is working is not a warning: it says "Merging the builds ahead", with a dashed circle. If the chat stops and it still lacks something, the warning is back.
- **D7a The label.** A build in line has the owner's yes, so an idle one says "Waiting to build", no longer "Ready, needs your yes" as on the board.
- **D8 Ticks** live in the app until sent. The tick is its own 48 dp target; the rest of the row opens the chat, as for the builds above.
- **D9 To the phone** as `ready` beside `builds`. Build 116 ignores it.

## Component inventory

- `BuildsCard`, `DrawerFoldCard`, `PiLineStop`, `PiPrimaryButton(compact)`, `SlimChip`: as they are, extended where needed.
- `PiStopState.Joining`: the dashed circle, in PiLine.
- `PiTick` in `ui/components`: no shared tick exists outside the A2UI cards, which draw theirs from Material.

## Risks

- A chat that forgets `ready` is not listed. AGENTS.md asks for it.
