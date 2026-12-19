## Why

Chat was bolted onto the app as a second mode (a read-only `knowledge` workspace with its own prompt, policy, welcome switch and handoff into Code). In practice many chats end up driving Code sessions indirectly, and many Code sessions would benefit from the rich blocks only Chat is taught to draw. The split costs a lot of code and gives little back.

## What Changes

- **BREAKING** Remove the Chat | Code mode. Every session is an ordinary Pi (Code) session with its normal tools. The welcome screen's Chat | Code switch, the Chat-only top bar and composer variants, and the read-only Chat command policy go away.
- Add **Idea mode**: a per-session toggle, drawn as a light bulb chip beside the model capsule in the composer. On: the model is taught the `pi-ui` and `a2ui` grammars and told to favour visuals (comparisons, flows, charts, sketches, interactive surfaces, Mermaid, maths) where they explain better than prose. Off: nothing is taught and the session behaves as Code does today. Blocks always render when present.
- Replace the Chat workspace with **Scratch**: the default folder for conversations that belong to no project. It reuses the existing `knowledge` workspace id, folder setting and session files, so existing Chat conversations stay listed and resumable. New Scratch sessions start with Idea mode on; project sessions start with it off.
- **Folder personas**: a session's starting model and thinking level come from the folder it is started in, through Pi's own project settings. Scratch gets its own persona (initially Gemini Helium at high thinking, Idea mode on); sessions started in a project folder use the general default, with Idea mode off.
- **Relax the safety stance**: the read-only guarantee is dropped. `knowledge_search` (notes, mail, calendar, web) and the A2UI agent functions are available in every Mac Studio session, including ones with shell and file tools. The confirm gate keeps working in Scratch exactly as it does in open Chat today and is not extended to project sessions.
- **Move to project**: in a Scratch session the model can offer to move the conversation into a known project when it is clearly about one; the owner can also move it from the overflow menu. Moving forks the conversation into the project's workspace and opens it there.
- "For you" briefings open in Scratch. The `brief` block and the existing handoff flow stay, without depending on a Chat source.
- On-device sessions get the same toggle with visuals only (no research tool, no agent functions).
- Retire the packaged-Chat switch (`chatImplementation`, `chatPackagePath`) and the Chat resource-reload exception; both only existed to support the separate mode.

## Capabilities

### New Capabilities
- `idea-mode`: the per-session toggle, its control in the composer, what the model is taught while it is on, persistence and defaults.
- `scratch-workspace`: the default no-project workspace that replaces Chat, its persona, tools and gate, briefings, and moving a conversation into a project.

### Modified Capabilities
- `generative-ui`: surfaces render and act in any session, not only Chat; agent functions and the confirm gate are re-scoped.
- `studio-session-library`: former Chat sessions are listed as the Scratch group.

## Impact

- **Daemon** (`pi-remote-daemon`): new `idea-extension.mjs` loaded for every workspace (replaces `knowledge-extension.mjs`); `knowledge-policy.ts`, `chat-switch.ts`, `chat-host-extension.mjs` removed; `session.ts` and `server.ts` lose their `knowledge` special cases except folder and session-directory resolution; new `POST /api/v1/sessions/:id/move`; config keys `chatImplementation` and `chatPackagePath` ignored.
- **App**: new bulb chip in `ChatComposer.kt`; `StudioMode.kt` welcome switch, `studioChatMode()` and the `CHAT_WORKSPACE` branches in about 14 files removed or reduced to a Scratch label; a `move` block in `ui/genui`; "Move to project" in the chat overflow menu.
- **On-device host**: Idea prompt added to `builtin:pi-android-bridge`; `host.bundle.mjs` rebuilt.
- **Security**: retrieved mail, web and note text can now reach sessions that have shell access. This is an accepted change of stance.
- **Earlier changes**: `add-packaged-chat-switch` and `enable-open-chat-resource-reload` are superseded and are archived without syncing their specs. `bridge-handoffs-across-workspaces` stays valid.
- **Compatibility**: older app builds talking to the new daemon still see a `knowledge` workspace and get an ordinary session there; they show no bulb and Idea mode keeps its default.
