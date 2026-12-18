## Why
Chat answers can already draw native blocks (`pi-ui` fences: comparison, steps, choice, chart, flow, sketch, brief, sources), but those blocks only display. The only input is `choice`, and its answer comes back as a typed user message. Chat cannot collect a date, a number, a ranked list or an approval. It cannot update a block while the agent works, and it cannot give the owner graphical controls in place of text. That keeps Chat a reader instead of an assistant.

A2UI v1.0 is Google's open protocol for agent-generated native UI. It provides the missing pieces: surfaces with ids, a data model with two-way binding, declarative validation, typed actions, in-place updates by JSON Pointer, agent functions, and catalogs that mix basic components with custom ones. Pi's existing blocks fit in as custom components instead of being replaced.

## What Changes
- Add A2UI v1.0 surfaces to Chat as an `a2ui` fence of JSONL messages. The fence is rendered natively in the conversation by a Compose renderer behind a Pi adapter.
- Add the `pi.chat/v1` custom catalog. The basic catalog is themed with Pi tokens, and the existing Gen blocks become catalog components alongside new composites drawn from the component library (`docs/design/genui-library/`, 170 items).
- Return user actions to the agent as typed `a2ui.action` frames instead of typed chat text. Each answered input collapses to a receipt that stays in history.
- Render surfaces progressively while they stream, and update them in place (steps ticking, charts filling, forms growing) by surface id.
- Validate on the device with `@checks`. Unknown or invalid content falls back to the existing "Could not draw this" card, and the app asks the model for up to two automatic repairs.
- Add a Canvas tier: a sandboxed, offline HTML artifact opened in the canvas pane or a full-height sheet, never inline, with a native summary card in the conversation.
- Teach the model the catalog from the daemon's Chat extension. Keep `pi-ui` working unchanged.
- Gate side-effecting tools in Chat with a single native confirmation built from the real tool call, since Pi itself does not ask before running tools.

## Impact
- Android: a new `app/pi/ui/a2ui/` package (adapter, renderer registry, Pi-themed basic components, composites, receipts, canvas sheet), the fence hook in `PiMarkdownComponents`, and `GenUiHost` extended with typed actions.
- Dependency: `dev.ynagai.a2ui:a2ui-core` and `a2ui-compose` (Apache-2.0, 0.x), pinned and isolated behind the adapter so the androidx A2UI renderer can replace it once it supports v1.0.
- Host: new thin `sdk-host` commands `a2ui.action` and `a2ui.error`, which call the official `AgentSession.sendCustomMessage`, and `a2ui.call`, which uses the host event bus. These require rebuilding `host.bundle.mjs`, which the daemon also runs.
- Daemon: `knowledge-extension.mjs` (catalog instructions and read-only agent-function handlers) and `knowledge-policy.ts` (allow and validate the three commands).
- Protocol: the new commands are additive. Older clients ignore `a2ui` fences, which render as code, and never send the new frames.
- Unchanged: the SDK envelope, the Code mode pipeline and the `pi-ui` grammar.
- Design reference: `docs/design/genui-library/` (artboards, `catalog.json`, `RESEARCH.md`).
