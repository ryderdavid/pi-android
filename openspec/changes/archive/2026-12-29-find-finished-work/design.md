## Decisions

- **D1 On main and in no build** is ready: since build-from-main everything on main is cleared to go out. Looked at: commits after the last shipped one that no build in line has, without merges. Commits that touch only plans, notes, boards, Beads or tests don't count, nor does a "Build N" version commit.
- **D2 One entry per effort.** Commits belong together by the OpenSpec change they touch, else by the Beads issue in their subject, else each is its own.
- **D3 On a branch:** a local branch with commits that main lacks (by content, `git cherry`), touched within 14 days. It is ready when every change it carries has only release steps open and nothing is uncommitted in its worktree. Otherwise it stays under Not on main yet (keep-builds-card). Release steps are open tasks that speak of a release, rollout, sign-off or the owner's yes.
- **D4 Whose it is.** The chat that worked most on the change or issue (spec-chats.ts), for a branch first one in its worktree. Without a chat the entry can be neither ticked nor opened; on main it is listed as ready and goes along with the next build.
- **D5 Name:** the title of the proposal, else the chat's name, else the commit's subject.
- **D6 Said beats found.** An entry that its chat made with `ready` replaces a found one of the same chat or branch. Sending a found entry writes it to the record first, so the rest works as before.
- **D7 To the phone:** found work goes into `ready`. Without a chat its `chat` is null, which older apps skip.
- **D8 Cost.** It is looked for in the background together with unfinished work, every 30 s, and within 10 s when main, a branch or the record moved. It never holds up the attention list.

## Component inventory

The rows of the ready section in BuildsCard. Nothing new is drawn.
