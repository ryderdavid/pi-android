# Tasks

## 1. Split and switch

- [x] 1.1 Move enforcement, the A2UI pieces and the retrieval provider into `src/chat-host.mjs`, use it from `knowledge-extension.mjs`, and verify `knowledge.test.ts` and `a2ui.test.ts` pass unmodified (pse-hic 3.2)
- [x] 1.2 Add `src/chat-host-extension.mjs` answering `pi-chat:discover`, the `chatImplementation` and `chatPackagePath` config, the session-start refusal for double loading, and verify with tests for default, packaged, missing directory and both-would-load (pse-hic 3.3)
- [x] 1.3 Verify with tests that read-only blocking and the confirm gate behave the same with the package absent, present and declaring open mode in a read-only session (pse-hic 3.4)
- [x] 1.4 Document the switch in docs/pi-studio.md and verify the documented config keys match `config.ts`
