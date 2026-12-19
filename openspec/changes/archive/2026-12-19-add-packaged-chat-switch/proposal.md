# Proposal

## Why

Chat's guidance and search tool are moving into the portable `pi-chat` package (pi-studio-extensions, change `extract-chat-package`, epic `pse-hic`). The daemon must be able to run Chat with that package while keeping every restriction it enforces today, and must keep the built-in Chat as the default until the packaged path has proven identical.

## What Changes

- Split `pi-remote-daemon/src/knowledge-extension.mjs` into the Chat text and tool (built-in path only) and a host-only module, `chat-host.mjs`: the read-only tool block, the confirm gate, the A2UI functions and guidance, and the retrieval provider. The built-in path uses the same host-only code, so its behaviour does not change.
- Add `chat-host-extension.mjs`: the host-only half as an extension, which answers `pi-chat:discover` with the configured sources, the search function and the A2UI guidance.
- Add a config switch, `chatImplementation: "builtin" | "package"` (default `builtin`), and `chatPackagePath` for the package directory.
- Refuse to start a Chat session whose configuration would load Chat twice (for example open Chat with `pi-chat` installed in the agent settings while the built-in is active).

Code lives in: `~/Code/pi-android` (`pi-remote-daemon`). The package itself and the parity check live in pi-studio-extensions (`packages/pi-chat`, `pse-hic.4`).

Out of scope: enabling the packaged path on the production service; removing the built-in; Android changes.

## Capabilities

### New Capabilities
- `chat-implementation-switch`: how the daemon selects the built-in or the packaged Chat, keeps host restrictions independent of the package, and refuses double loading.

### Modified Capabilities

None.

## Impact

- `pi-remote-daemon/src/knowledge-extension.mjs`, new `src/chat-host.mjs` and `src/chat-host-extension.mjs`, `src/config.ts`, `src/session.ts`, `src/server.ts`; new tests. Existing `knowledge.test.ts` and `a2ui.test.ts` pass unmodified.

> Superseded by `unify-chat-into-idea-mode` (2026-12-19): Chat is no longer a separate mode, so this change's requirements are retired rather than synced into the main specs.
