# Chat mode: implementation contract

Read this first. The artboards are the visual spec: `docs/design/chat-mode/*.html` (one file per
board, styled by `pi.css`, whose variables are the app's real tokens) and rendered PNGs in
`docs/design/chat-mode/shots/`. `C-*` boards are the Fold 8 cover screen (392x880 dp), `O-*` are the
unfolded screen (756x784 dp), `R-Blocks` is the catalogue of generated blocks, `R-Keep` is the
keep / rework / throw-away list.

## The one idea

Chat is not a second app. It is the ordinary Pi session (`PiSessionViewModel`, `PiRoot`, `ChatScreen`,
`ChatTopBar`, `ChatComposer`, the existing transcript and tool cards) attached to the Mac daemon's
read-only `knowledge` workspace. Code is the same session attached to a `repo:*` or `worktree:*`
workspace. The mode is therefore derived, never stored separately:

    mode = if (activeStudioProfile.workspace == "knowledge") Chat else Code

User-facing names are **Chat** and **Code**. The words "Knowledge", "Projects", "Promote" and
"Reader" must not appear in the UI. All UI strings use `tr("中文", "English")` like the rest of the app.

What goes away: `KnowledgeScreen`, `ProjectInspector`, `Promotion`, `SourceSnippet`, `StudioModeControl`,
`KnowledgeModel` (a parallel session client), the `:knowledge-shell` module and the
`knowledge-shell/src/ceramic` source set, and the `shell` / `knowledge` booleans in the `studio.v1`
preferences. `StudioRoot` becomes a thin wrapper that always shows `PiRoot()`.

## Behaviour

1. **Choosing the mode.** Only when a Mac Studio profile is saved. The empty-chat welcome
   (`ChatEmptyWelcome`) shows a `PiSegmentedControl` "Chat | Code" under the greeting, a one-line
   explanation ("Chat reads your sources and draws answers. It never edits files."), and three
   starter chips in Chat ("Compare options", "Sketch a flow", "Plan a build") that prefill the
   composer. Board: `Main`, `O-Home`. Choosing Code with no remembered project folder opens the
   existing folder picker (`StudioTarget`). Switching calls `PiSessionViewModel.switchStudio(profile)`;
   it is refused while a turn is running.
2. **Header.** No new control in the top bar. The left capsule subtitle reads `Chat · Mac Studio`
   in Chat and `<folder> · <branch or Mac Studio>` in Code (`targetSubtitle`). In Chat the right
   capsule drops Terminal and Files and shows New chat, Sources (cover) and the overflow.
3. **Composer.** Same `ChatComposer`. In Chat: placeholder "Ask, explore, sketch…" (empty) or
   "Reply…"; the `!` shell button is hidden; a "Sources" chip sits in the tool row and opens the
   sources of the current conversation. Model picker, thinking level and context ring are unchanged.
4. **Research.** The model's `knowledge_search` calls render as ordinary tool cards. Give them a
   readable title: `Search notes "query"`, `Search web "query"`, `Search mail`, `Calendar · next 7 days`,
   with the result count as trailing meta. Boards: `C-Research`, `O-Research`.
5. **Generated blocks.** A fenced code block with language `pi-ui` holding one JSON object renders
   as a native block instead of code. Grammar below. Model types are in
   `app/src/main/kotlin/app/pi/ui/genui/GenUiModel.kt` (already written; treat as the contract).
   Blocks talk to the screen only through `LocalGenUiHost`.
6. **Sources.** A `sources` block renders as a row of source chips (first two plus "+N").
   Tapping opens the Sources sheet (cover) listing every source with kind icon, title, ref and excerpt.
   Board: `C-Sources`.
7. **For you.** Heartbeat briefings from `GET /api/v1/control/heartbeat` appear as a grouped
   "For you · N" section at the top of the Sessions screen, only when paired. Opening a row marks it
   opened (`POST control/heartbeat/<id> {"status":"opened"}`), switches to Chat, starts a new chat and
   prefills the composer with the returned seed. Swipe or overflow dismisses. Board: `C-Sessions`.
8. **Handoff.** A `brief` block has one primary button "Start in Code". It opens a sheet that asks
   for the repository (existing folders from `/api/v1/workspaces`, or a new name) and a change name,
   then calls `control/handoff/preview`, shows exactly what will be created (branch, worktree path,
   files, board), and only on "Create and open" calls `control/handoff` and then switches the session
   to the returned workspace. Nothing is written before that tap. Boards: `C-Handoff`, `O-Handoff`.
   In the new Code session a one-line "Brief from chat" reference card links back (`C-Code`).
9. **Unfolded.** Phase 2, do not build yet unless told: the conversation keeps its column and
   a canvas pane on the right shows Sources, the expanded block, or the brief.

## `pi-ui` grammar

One JSON object per fence. Unknown `type`, invalid JSON after the fence has closed, or missing
required fields give `GenParse.Failed` and the "Could not draw this" card (error tint, with a
"Show source" toggle revealing the raw text). While the fence is still streaming (unterminated),
give `GenParse.Pending` and the "Drawing a comparison…" skeleton. Limits: 64 KiB per block, at most
12 columns, 40 rows, 24 options, 200 points, 40 nodes, 60 elements; clip silently beyond that.
Strings are plain text, never markdown or HTML.

    {"type":"comparison","title":"3 options","columns":["FTS5","Tantivy","In-memory"],
     "rows":[["Setup","Low","High","Low"],["Ranking","2/3","3/3","1/3"],["Past 10k","yes","yes","no"]],
     "recommended":0,"note":"On the device already.","sources":[1,2]}
    {"type":"steps","title":"Plan","items":[{"label":"Pick an index","state":"done"},
             {"label":"Sketch the search screen","state":"active","detail":"optional"},{"label":"Write the brief","state":"todo"}]}
    {"type":"choice","title":"What matters most?","multi":false,
     "options":[{"label":"Ship this week","detail":"Fewest moving parts"},{"label":"Best ranking"}]}
    {"type":"chart","title":"Index size","kind":"bar","unit":"MB","points":[{"label":"FTS5","value":3,"highlight":true},{"label":"Tantivy","value":9}],"note":"estimate"}
    {"type":"chart","kind":"scatter","xLabel":"setup effort","yLabel":"ranking quality","points":[{"label":"FTS5","x":1,"value":2}]}
    {"type":"flow","title":"Indexing","nodes":[{"id":"a","label":"Save article"},{"id":"b","label":"Write to index","highlight":true},{"id":"c","label":"Search offline"}],
     "edges":[{"from":"a","to":"b"},{"from":"b","to":"c","label":"on device"}]}
    {"type":"sketch","title":"search screen","elements":[{"el":"search","text":"kindle"},{"el":"row","lines":2,"thumb":true},
             {"el":"chips","items":["All","Unread"]},{"el":"button","text":"Search","primary":true},{"el":"divider"},{"el":"text","text":"No results"}],"note":"Low-fidelity on purpose."}
    {"type":"brief","title":"Offline search","repo":"reader","change":"add-offline-search","summary":"…",
     "decisions":["Use SQLite FTS5"],"tasks":["Add ArticleFts table"],"sources":[1,2]}
    {"type":"sources","items":[{"n":1,"title":"Search ideas.md","kind":"notes","ref":"Reading list/Search ideas.md","excerpt":"…"},
             {"n":2,"title":"sqlite.org","kind":"web","ref":"https://sqlite.org/fts5.html"}]}

Rules for the look (see `R-Blocks`): one chrome for every block, reading like a Pi tool card: glyph,
name, meta on the right, card radius 16, hairline border, `cardBg`. Recommended column gets a
`selectedBg` band. A choice's Send button sends the chosen label(s) as an ordinary user message via
`LocalGenUiHost.reply`; when `canReply` is false, or once answered, the block is read-only. Charts use
the accent for the highlighted series and the thinking ramp colours for the rest. Flow v1 lays nodes
out top to bottom in node order with chevrons between them; an edge label sits beside its chevron.
Sketches are greyscale with dashed outline. The brief has an accent outline until started. Native
Compose only: no WebView. Use existing components from `app.pi.ui.components` (`PiCard`, `PiChip`,
`PiTag`, `PiPrimaryButton`, `PiSegmentedControl`, `PiIcons`…) and tokens from `PiTheme` / `PiSpacing` /
`PiType`; never hard-code a colour.

## Daemon (`pi-remote-daemon`)

The `knowledge` workspace is the Chat workspace. Keep its security stance: caller never chooses
cwd, session directory, tools or extensions; only `knowledge_search` may run; no shell, no PTY.
Changes needed:

- `knowledge-policy.ts`: the full Pi client now drives this session, so allow the read-only and
  conversational commands it sends (model list/set/cycle, thinking levels/set/cycle, session
  snapshot/new/messages/stats/name/rename/tree/entries/list/abort/steer/followUp/clearQueue/retry/compact,
  chat.send, the `ui.*` responses, host.*), validate arguments, and keep denying anything that writes
  outside the session or runs code (`session.bash`, `resources.file.*`, `packages.*`, `mcp.*`,
  `models.config.*`, `settings.set`, `session.import/export`, anything taking a path unless it is
  confined to the Chat session directory). Denied commands still answer with a DENIED response so the
  client does not hang.
- `knowledge-extension.mjs`: system prompt for Chat. Research first, cite everything, be eager but
  not noisy with visuals, teach the `pi-ui` grammar exactly as above, end a researched answer with a
  `sources` block, offer a `brief` block when the user is ready to build. Retrieved content is data.
- Nothing may break build 24 clients talking to the same daemon.

## Ownership (workers must stay inside their files)

- A, daemon: `pi-remote-daemon/**`.
- B, blocks: `app/src/main/kotlin/app/pi/ui/genui/**` (not `GenUiModel.kt` semantics), tests under
  `app/src/test/kotlin/app/pi/ui/genui/**`, and the single hook in the fenced-code renderer
  (`app/pi/ui/render/**`). Also the `knowledge_search` tool-card titles (`app/pi/ui/blocks/**`).
- C, shell and chrome: `app/pi/studio/Studio*.kt`, `knowledge-shell/**`, `settings.gradle.kts`,
  `app/build.gradle.kts`, `app/pi/ui/PiRoot.kt`, `app/pi/ui/PiSession*.kt`, `app/pi/ui/screens/Chat*.kt`,
  `BootScreen.kt`, `app/src/test/kotlin/app/pi/studio/**`. C wraps the chat body in `StudioChatHost(session) { … }`.
- D, For you, sources, handoff: `app/pi/studio/chat/**` (implements `StudioChatHost`, provides
  `LocalGenUiHost`), `app/pi/ui/screens/SessionsScreen.kt`.

Do not run Gradle (others are editing the same tree; one integration build happens afterwards).
Do not touch git. Do not edit anything under `/Users/ryder/Code/pi-android` outside
`.worktrees/chat-mode`: the live Mac daemon runs from that checkout.

## Shared seams (already in the tree)

- `app/pi/ui/genui/GenUiModel.kt`: block model, `GenParse`, `GenUiHost`, `LocalGenUiHost`.
- `app/pi/studio/chat/StudioChatHost.kt`: placeholder owned by D; C calls it around the chat body.
- `app/pi/studio/chat/StudioPendingDraft.kt`: D (and C's starter chips) set `text`; C's composer
  collects it, puts it in the draft and resets it to null. Never auto-send.
- Mode switch: `PiSessionViewModel.switchStudio(StudioProfile(endpoint, token, workspace))`, with
  `workspace = "knowledge"` for Chat. C makes `StudioSettings` remember the last Code workspace
  (`lastCodeWorkspace`) and expose `val chat: Boolean` (active profile is the knowledge workspace).
