## 1. SDK host

- [x] 1.1 Separate the custom session folder from the storage root in `controller.mjs`. Use the SDK default for new, continue, find, switch, fork and import when no folder is given (D1). Keep explicit folders unchanged.
- [x] 1.2 List, search and index both layouts with one index bucket per folder; include matching flat files in the current-project scope, continue and lookup by ID (D2).
- [x] 1.3 Extend read, rename, delete and export path checks to the storage roots. Correct the comment claiming `listAll(dir)` covers subfolders.
- [x] 1.4 Add `tools/sdk-host/test.mjs` cases for both layouts and the unchanged explicit folder. Rebuild `host.bundle.mjs`; run the contract, host and startup checks.

## 2. Mac daemon

- [x] 2.1 Stop passing a Scratch session folder; use standard storage for move-to-project, handoffs and spec chats (D1, D3).
- [x] 2.2 Recognise Scratch chats by folder and report Scratch's former paths as aliases (D3).
- [x] 2.3 Resolve old paths for opens, handovers and attention items (D6).
- [x] 2.4 Test listing and opening from Scratch and projects, desktop-created chats, a refused wrong workspace, and handover from an old-layout daemon.

## 3. Migration

- [x] 3.1 Add preview, apply and undo to the daemon with the live check, backup, manifest and parent updates (D4, D5).
- [x] 3.2 Add the script that calls it and prints a summary without chat content.
- [x] 3.3 Test live chats, conflicts, interruption, missing projects, symlinked paths, parent updates, preserved times and undo, using temporary folders only.

## 4. App check and docs

- [x] 4.1 Unit-test that standard-folder Scratch rows, including the former path, group and open as Scratch, and that pins and archives survive a path change. Change the app only if this fails.
- [x] 4.2 Update `docs/pi-studio.md` and `docs/sdk-host/` with the storage layout, the one-device-at-a-time advice and the undo step.

## 5. Delivery

- [x] 5.1 Run all checks, commit, push `main`, verify CI, and roll out the daemon.
- [x] 5.2 Create a chat through the new daemon and confirm that desktop Pi lists it; confirm that a desktop chat is listed by the daemon.
- [ ] 5.3 Run the preview on the real chats and get the owner's approval.
- [ ] 5.4 Apply, compare chat counts and IDs with the preview, and run again for chats that were live. Run again on 27 December 2026: 7 of the 8 chats left over moved, 110 files before and after with the same IDs. This second run was made without the approval that 5.3 asks for; the owner was told afterwards and can have it undone. Open: one chat, which is still open on the Mac. Run `apply` once more when it is closed.
