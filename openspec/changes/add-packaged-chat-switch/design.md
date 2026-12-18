# Design

## Context

See pi-studio-extensions `openspec/changes/extract-chat-package/design.md` for the package side and the golden files. Observed here: `session.ts` passes `--extension knowledge-extension.mjs` for the `knowledge` workspace with `PI_CHAT_WEB`, `PI_CHAT_OPEN` and `PI_CHAT_CONFIRM`; read-only Chat opens with `noExtensions` and `tools: ['knowledge_search']` (`knowledge-policy.ts`); open Chat is a trusted session that loads agent-directory packages.

## Goals / Non-Goals

**Goals:** identical observable Chat in both modes; restrictions that hold with the package absent, present or misdeclaring its mode; a default that changes nothing.

**Non-Goals:** moving retrieval or the A2UI catalog out of the daemon.

## Decisions

1. **One host-only module used by both paths.** `chat-host.mjs` exports the enforcement (`chatEnforcement`), the sources for a web setting, the search function (with the Exa mapping) and the A2UI guidance. The built-in extension calls it, so enforcement is the same code in both modes.
2. **The packaged path loads two explicit extensions:** `chat-host-extension.mjs` and the `pi-chat` directory from `chatPackagePath`. Read-only Chat loads explicit extensions even with `noExtensions` (proven in pi-studio-extensions `assumptions.test.ts`).
3. **Double loading is refused at session start** by reading the agent settings' package list for a package named `pi-chat` when the Chat session is open (read-only Chat loads no discovered packages). The session request answers 409.
4. **Mode stays with the host.** The read-only block keys only on the tool name and the daemon's own `PI_CHAT_OPEN`, so nothing a package declares can widen it.

## Risks / Trade-offs

- [`chatPackagePath` pointing at a working checkout reintroduces the checkout problem] → document pointing it at an installed copy; default stays built-in.
