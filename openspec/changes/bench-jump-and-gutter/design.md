## Decisions

**D1. What counts as working on a spec.** A chat counts when it edited or wrote a file of the change, ran a writing command that names that change and no other, or updated or closed an issue linked to that change and no other. Commands that touch several specs at once count for none: a bulk look at the specs matched every one of them when this was tried on real chats. The same rule now applies to the bench's active change.

**D2. Reading chats.** `GET /api/v1/workspaces/:id/spec-chats` returns, per change, up to eight chats, newest work first, with the file, workspace, name and times. The daemon reads conversation files as a stream, skips other folders after the first line, and keeps what it found per file with the offset it reached, since the files only grow. Only events are kept, no conversation text except the first line used as a name.

**D3. Folders.** Chats of the project, its earlier paths, and its prepared worktrees, since a change is often worked on in its own worktree. Each result names the workspace that opens it.

**D4. The phone decides what is archived.** It already holds the archive rules and pending changes, so the daemon sends candidates and the phone picks with `classifySessionArchive`. A chat archived a moment ago is respected at once.

**D5. Opening.** `openStudioConversation` with the chat's file. The daemon attaches to a chat that is already live, so a running turn is never disturbed. A new chat uses the same path as the + button and places the draft; nothing is sent.

**D6. The strip.** The pill is taken out of `ExtensionFooterStatusStrip` as its own composable and used for both, so font, size and colours cannot drift. Texts follow the strip's `name: value` form. Status sits below the composer; anything to answer stays in the conversation. The strip's hide button hides the bench pills too, and is offered only when there is an extension status, whose chip is the way back.

**D7. `beads: enabled`** is filtered in the app where the strip is drawn. The extension keeps reporting it, because the terminal shows it.

## Risks

- Pills are 26 dp high and sit above the navigation buttons. Compose does not enlarge them here: on the test phone only the visible pill responded. Each pill's touch area therefore takes in the composer's 8 dp gap above and the 4 dp below, 38 dp in all, measured by tapping. Lower taps belong to the system's navigation bar.
