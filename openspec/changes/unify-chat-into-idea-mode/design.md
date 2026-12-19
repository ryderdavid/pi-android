## Context

Today the daemon spawns the same SDK host for every workspace and special-cases `knowledge` (Chat): it loads `knowledge-extension.mjs`, filters client commands through `knowledge-policy.ts`, blocks every tool except `knowledge_search` unless a Chat folder is configured ("open Chat"), and stores sessions in `agentDir/knowledge-sessions`. The owner's Mac already has a Chat folder configured (`HomeAgentic/PiChat`), so in daily use Chat is already an ordinary Pi session plus a visuals prompt and a confirm gate.

On the app side the mode is derived from `workspace == "knowledge"` and branches in about 14 files (welcome switch, top bar, composer, terminal, files, For you, handoff, canvas pane, sessions list). Rendering is not mode-dependent: the `pi-ui` and `a2ui` fence hooks in `PiMarkdownComponents.kt` draw in any session.

The visuals prompt is about 8k characters of `pi-ui` grammar plus about 12k of `a2ui` instructions generated from `docs/design/genui-library/catalog.json`, roughly 5k tokens.

Mockup: `docs/design/idea-mode/Idea.html` (rendered in `shots/Idea.png`).

## Goals / Non-Goals

**Goals:**
- One session type; delete the mode and its branches rather than add a third state.
- A per-session Idea mode that only changes what the model is taught.
- Keep every existing Chat conversation reachable with no file migration.
- Keep older app builds working against the new daemon.

**Non-Goals:**
- No change to how blocks and surfaces render.
- No new confirmation or sandboxing for project sessions.
- No change to the handoff (`new_change` / `continue_change`) protocol.
- No research tool or agent functions on-device.
- No unfolded-screen redesign; the canvas pane keeps its current behaviour.

## Decisions

### D1. Idea mode is an extension command plus a session entry
The daemon loads `idea-extension.mjs` for every workspace. It registers the command `/idea on|off`, stores the state with `pi.appendEntry('idea.mode', {on})`, and publishes it with `ctx.ui.setStatus('idea', 'on'|'off')`. On `session_start` it reads the last `idea.mode` entry on the current branch, or applies the default (D4), and publishes the status. In `before_agent_start` it appends the Idea prompt only when on.

The app sends `/idea on` through the ordinary `session.prompt` path. `AgentSession.prompt()` tries extension commands before it checks `isStreaming` (`agent-session.js` near line 1747), so the toggle works mid-turn and never queues as a message. The app reads the `idea` status key from the extension UI state it already receives, draws the bulb from it, and hides that key from the status strip. The presence of the key is the capability check: no key, no bulb.

Alternatives: a new host command (`idea.set`) needs protocol and policy work in three places and gives no persistence; an app-side preference that prefixes each message loses the state on other clients and pollutes the transcript; a daemon REST flag is not carried across process handover, while a session entry is.

### D2. Off teaches nothing; a toggle costs one cache miss
The owner chose a lean prompt when off. Toggling changes the system prompt for the next turn, so the provider's prompt cache misses once per toggle. The long-press sheet states the token cost. Injecting the instructions as a per-turn message instead would keep the cache but puts 5k tokens into the conversation each time and survives compaction badly.

### D3. One prompt source, two hosts
The prompt text moves to `pi-remote-daemon/src/idea-prompt.mjs`: an intro for Idea mode (replacing the "Chat mode" intros, with no "do not build software here" rule), the research guidance, the `pi-ui` grammar, a line that Mermaid fences and LaTeX render natively, and the `a2ui` instructions. The daemon builds it at runtime as today. For on-device sessions, `tools/sdk-host/build-bundle.mjs` generates the same text at build time without the agent-function and research sections and embeds it in `builtin:pi-android-bridge`, which gains the same `/idea` command, entry and status. This keeps the single built-in extension rule and adds no cold-start import; the string is only read in `before_agent_start` when on.

### D4. Scratch keeps the `knowledge` workspace id
Scratch is the `knowledge` workspace with a new label. Its folder is the configured Chat folder, else `knowledgeRoot`; its sessions stay in `agentDir/knowledge-sessions`. Nothing is migrated and older app builds keep working. `Session` always starts it as what was "open Chat": normal tools, PTY allowed, no command policy. The extension gets `PI_STUDIO_SCRATCH=1` there, which sets the default (Idea on) and enables the confirm gate and the move offer. Project sessions default to off.

Alternative: a new `scratch` id with file migration. It buys a cleaner name on the wire and costs a migration, a compatibility shim for older builds and a second sessions root.

### D5. Relaxed safety, stated plainly
`knowledge-policy.ts` and the read-only `tool_call` block are deleted. `knowledge_search` and the A2UI agent functions are registered in every Mac Studio session. Retrieved text stays labelled as untrusted in the tool description and in the Idea prompt, but nothing enforces it: a project session can now read mail and run a shell in the same turn. The confirm gate (`confirm-gate.ts`, `chatConfirmTools`) keeps running in Scratch only, unchanged, because extending its name globs (`*delete*`, `*send*`) to project sessions would start interrupting ordinary MCP and tool use there.

### D6. Move is a fork, offered through a `pi-ui` block
`POST /api/v1/sessions/:id/move {workspaceId}` requires an owned, idle Scratch session, resolves the destination through the existing `workspace()` rules, calls the SDK's `SessionManager.forkFrom(sourceFile, targetCwd, targetSessionDir)`, appends a note entry to the source ("Continued in <project>"), and returns `{workspaceId, sessionFile}`. The app then opens that file through the existing open-in-its-own-workspace path from `studio-session-library`. The Idea state travels because it is a session entry.

The model's offer is a new `pi-ui` type, `{"type":"move","project":"reader","reason":"…"}`, taught only in Scratch together with the current project names (read from the code root when the prompt is built). The app draws it with the standard block chrome and one button, and calls a new `GenUiHost.moveToProject`. A tool that moved the session itself was rejected: the tool would run inside the process being replaced, and the phone has to switch workspaces anyway. Copy rather than true move: deleting the source after a cross-directory fork is the only step that can lose data, and a note in the original is enough to avoid confusion. Older app builds draw the unknown type as "Could not draw this", which is acceptable.

### D7. What is deleted, and what merely loses its condition
- Deleted: `StudioWelcomeMode`'s segmented control, `studioChatMode()`, `StudioSettings.chat`, the Chat branches in `StudioTerminal.kt` and `StudioFiles.kt`, the Chat-only composer and top-bar variants in `ChatScreen.kt`; daemon `knowledge-policy.ts`, `chat-switch.ts`, `chat-host-extension.mjs`, `knowledge-extension.mjs`, the `chatImplementation` and `chatPackagePath` behaviour (keys still parse, ignored).
- Kept, re-conditioned: the Sources chip shows when the current conversation has a `sources` block; starter chips and the "Ask, explore, sketch…" placeholder show when the bulb is lit on an empty session; the wide canvas pane follows Idea mode instead of the workspace; "For you" targets Scratch; `brief` and the handoff sheet work from any session (the daemon side already accepts any owned session as source).
- `CHAT_WORKSPACE` is renamed `SCRATCH_WORKSPACE` and survives only for the label, the default-folder choice, "For you" and the move source check.

### D8. Earlier changes
`add-packaged-chat-switch` and `enable-open-chat-resource-reload` are complete but unarchived and describe behaviour this change removes. They are archived without syncing specs before implementation starts, so no main spec is created only to be removed. `bridge-handoffs-across-workspaces` is archived normally.

### D9. Personas are Pi project settings, not a new config
A persona is the starting model, thinking level and Idea default for a folder. Model and thinking use what the SDK already has: `defaultProvider`, `defaultModel` and `defaultThinkingLevel` in the folder's `.pi/settings.json`, which override the global settings when the folder is trusted. The SDK writes model changes made in a session to the global settings only (`settings-manager.js` `setDefaultModelAndProvider`), so a folder's pin is never overwritten by use. The Idea default stays the fixed rule from D4.

For Scratch the file is `<codeRoot>/HomeAgentic/PiChat/.pi/settings.json` with `google-ai-ultra` / `gemini-helium` / `high`, written once at rollout. The daemon keeps passing `trust: true` on `session.open` for Scratch (today `knowledge-policy.ts` does this for open Chat; the line moves into `session.ts`), so the settings apply with no trust prompt. Any project folder can carry its own persona the same way with no further work.

Alternative: a `personas` map in the daemon config. It would duplicate a mechanism the SDK has, would not apply to on-device sessions, and would need its own apply-on-new-session code.

## Risks / Trade-offs

- [Prompt injection through retrieved mail or web text now reaches sessions with a shell] → Accepted by the owner. The untrusted-data wording stays; the confirm gate stays in Scratch; web search remains off unless configured.
- [5k tokens added to large coding prompts when on] → Off by default in projects; the cost is shown in the sheet.
- [Models over-draw in coding sessions, burying diffs under blocks] → The prompt keeps "lead with prose, at most one block per answer unless asked"; tune the wording on the test phone before release.
- [`/idea` typed by hand, or sent by an older client, shows up oddly] → The command answers with a status only, never a transcript message.
- [An extension command sent mid-turn behaves differently on a future SDK] → A host test asserts that `/idea on` during a streaming turn changes the status and leaves the turn running.
- [A pi-chat package still installed in the agent settings would teach the grammar twice] → The idea extension detects it the way `chat-switch.ts` did and reports a warning status instead of refusing to start.
- [Forked conversations carry Scratch-relative file paths in their history] → Expected and left as is. The model sees the new folder in its system prompt from the next turn.
- [Removing the Chat | Code switch strands owners with no Scratch folder access] → Scratch falls back to `knowledgeRoot`, which always exists.

- [Picking a model in a Scratch session changes the global default, which is the project persona] → Existing Pi behaviour (the last model picked anywhere becomes the general default). Left as is; a project that must not drift can pin its own settings.
- [The Scratch settings file sits inside the HomeAgentic repository] → It holds no secrets; commit it or ignore it there as the owner prefers.

## Migration Plan

1. Daemon first, through the normal rollout: new extension for all workspaces, Scratch semantics, move endpoint. Build 53 clients keep working: they still show Chat | Code, and Chat is an ordinary session.
2. App build with the bulb, the removed mode and the move block.
3. On-device Idea mode with the bundle rebuild.
Rollback: the previous daemon release and app build still understand every session file; `idea.mode` and note entries are custom entries that older code ignores.

## Open Questions

- Whether the original Scratch conversation should be hidden from the list after a move, rather than kept with a note.
- Whether `knowledge_search` should stay registered in project sessions while Idea mode is off (this design: yes, it is a tool, not teaching).
