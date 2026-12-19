## 1. Housekeeping

- [x] 1.1 Archive `bridge-handoffs-across-workspaces` into the main specs
- [x] 1.2 Archive `add-packaged-chat-switch` and `enable-open-chat-resource-reload` without syncing specs, noting they are superseded by this change
- [x] 1.3 Create the Beads issues for this change and commit `.beads/`

## 2. Daemon: Idea extension

- [x] 2.1 Move the prompt text into `pi-remote-daemon/src/idea-prompt.mjs`: Idea intro, research guidance, `pi-ui` grammar, Mermaid and maths line, `a2ui` instructions; drop the "Chat mode" intros
- [x] 2.2 Write `idea-extension.mjs`: `/idea on|off` command, `idea.mode` session entry, `idea` status, restore on `session_start`, default from `PI_STUDIO_SCRATCH`, prompt appended in `before_agent_start` only when on
- [x] 2.3 Register `knowledge_search` and the A2UI agent functions from the idea extension in every workspace; keep the web-off notice
- [x] 2.4 Run the confirm gate only when `PI_STUDIO_SCRATCH=1`
- [x] 2.5 Warn through a status, without refusing to start, when a pi-chat package is installed in the agent settings
- [x] 2.6 Tests: prompt present only when on; state restored from the entry after reopen and after `forkFrom`; `/idea on` during a streaming turn leaves the turn running; defaults for Scratch and project sessions

## 3. Daemon: Scratch and removal of Chat

- [x] 3.1 `session.ts`: load the idea extension for every workspace, always start `knowledge` as an ordinary session, allow its PTY, set `PI_STUDIO_SCRATCH`
- [x] 3.2 Delete `knowledge-policy.ts`, `chat-switch.ts`, `chat-host-extension.mjs`, `knowledge-extension.mjs` and their tests; fold what remains of `chat-host.mjs` into the idea extension
- [x] 3.3 `server.ts`: label the workspace "Scratch", keep folder and session-directory resolution, stop restarting sessions as read-only when the folder is cleared
- [x] 3.4 `config.ts`: keep `chatImplementation` and `chatPackagePath` parsing, ignore them, log once
- [x] 3.5 Pass `trust: true` on `session.open` for Scratch from `session.ts`; write the Scratch persona (`google-ai-ultra` / `gemini-helium` / `high`) to the Scratch folder's `.pi/settings.json` at rollout
- [x] 3.6 Tests: a new Scratch session starts on the folder's model and thinking level; a model change in the session leaves the file untouched; an unavailable model falls back with a notice
- [x] 3.7 Tests: an older-client command set against `knowledge` is no longer refused; Scratch sessions list and reopen from `knowledge-sessions`

## 4. Daemon: move to project

- [x] 4.1 `POST /api/v1/sessions/:id/move`: owned and idle check, destination through `workspace()`, `SessionManager.forkFrom`, note entry in the source, `{workspaceId, sessionFile}` result
- [x] 4.2 Teach the `move` block and the current project names in Scratch sessions only
- [x] 4.3 Tests: successful move keeps history and Idea state; busy source refused; destination outside the root refused; failure leaves the source untouched

## 5. App: Idea control

- [x] 5.1 Read the `idea` status from the extension UI state into session state and hide it from the status strip
- [x] 5.2 Add the bulb chip after `UnifiedModelThinkingCapsule` in `ChatComposer.kt` (off: outline icon; on: lit chip with label; tap toggles with haptic; hidden without the status), with `tr()` strings and content descriptions
- [x] 5.3 Send `/idea on|off` through the prompt path without adding a user row to the transcript
- [x] 5.4 Long-press sheet: description and prompt cost
- [x] 5.5 Unit tests for the status-to-state mapping; instrumented test on the A35 that the chip toggles and survives reopening the session

## 6. App: remove the mode

- [x] 6.1 Replace the Chat | Code control in the welcome screen with a folder chip that opens the existing picker, Scratch listed first
- [x] 6.2 Remove `studioChatMode()`, `StudioSettings.chat` and the Chat branches in `ChatScreen.kt`, `StudioTerminal.kt`, `StudioFiles.kt`, `StudioTarget.kt`, `PiSessionEngineOps.kt`; rename `CHAT_WORKSPACE` to `SCRATCH_WORKSPACE`
- [x] 6.3 Re-condition: Sources chip on conversations with sources; starter chips and placeholder on an empty session with the bulb lit; wide canvas pane on Idea mode
- [x] 6.4 Header subtitle and Sessions group show "Scratch"; "For you" opens Scratch
- [x] 6.5 Handoff sheet: drop the Chat-source requirement and the "Start in Code" wording
- [x] 6.6 Update `StudioModeTest` and the session-group fixtures; delete tests of removed behaviour

## 7. App: move to project

- [x] 7.1 Add the `move` type to `GenUiModel`, `GenUiParser` and a block renderer with the standard chrome; read-only when the project is unavailable or the session cannot reply
- [x] 7.2 `GenUiHost.moveToProject` in `StudioChatHost`: call the move endpoint, then open the returned file in its workspace; error notice on failure
- [x] 7.3 "Move to project" in the chat overflow menu for Scratch sessions, using the workspace picker
- [x] 7.4 Parser tests for the block; instrumented test of a move against a debug daemon through `adb reverse`

## 8. On-device Idea mode

- [x] 8.1 Generate the on-device Idea prompt in `tools/sdk-host/build-bundle.mjs` (no research, no agent functions)
- [x] 8.2 Add the `/idea` command, entry, status and prompt hook to `pi-android-bridge`; rebuild `host.bundle.mjs`
- [x] 8.3 Extend `tools/sdk-host/test.mjs` for the command and confirm `import-audit` and `check-startup-perf.mjs` still pass

## 9. Documents and verification

- [x] 9.1 Replace `docs/design/chat-mode/IMPLEMENTATION.md` with a short pointer to this change and keep the `pi-ui` grammar section, adding `move`
- [x] 9.2 Run the daemon tests, `contract.mjs`, `test.mjs`, `:protocol:test`, the four static guards and the i18n check
- [x] 9.3 On the A35 (target-36 build): toggle in a project session and in Scratch, a new Scratch session starting on Gemini Helium high, a For you briefing, a move, an old Chat conversation reopened
- [x] 9.4 Roll out the daemon, push `main`, confirm the six CI jobs, `bd dolt push`
