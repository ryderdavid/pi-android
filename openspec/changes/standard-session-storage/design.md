## Context

- `controller.mjs` always passes a folder to `SessionManager` (default `<agentDir>/sessions`). The SDK treats an explicit folder as flat.
- `SessionManager.listAll()` reads only one level of subfolders; `listAll(dir)` reads only the files directly in `dir`. Neither covers both layouts.
- `tryIncrementalLoad` gives up when a listed folder has subfolders. The Mac's `sessions/` already has some, so the fast index is not used there now.
- The SDK appends to a chat by reopening its path for each entry. Moving a chat that a process holds would create a second file without a header.
- The app groups Scratch by folder name (`knowledge-sessions`) or by the Scratch workspace's path. Pins and archives are keyed by session ID (`sessionRecordKey`).
- Found on disk: 60 flat files (140 MB), no duplicate IDs, 5 with a `parentSession` path that points to a flat file, 1 whose worktree no longer exists.

## Decisions

### D1. No `--session-dir` means the SDK default
The controller keeps two values: the custom folder (undefined unless given) and the storage root (`<agentDir>/sessions`). All `SessionManager` create, open, continue, find and fork calls receive the custom folder, so the SDK picks the project's folder. A new chat in another project asks the SDK for that project's folder. Path checks use the storage root.

The phone's own engine always passes `--session-dir`, so it keeps the flat layout.

*Alternative:* computing the folder name in the daemon and passing it. Rejected: it copies an SDK rule, and it is wrong when a process switches project.

### D2. Read both layouts
For standard storage, `session.list` covers the files directly in each root plus one level of subfolders, for `sessions` and `knowledge-sessions`. The current-project scope is the project's folder plus flat files whose recorded folder matches. The list index keeps one bucket per folder, so subfolders no longer disable it. Results are merged by session ID and path, as today.

"Continue latest" and lookup by ID also consider matching flat files, so Scratch still continues its last chat before it is moved.

Reading old folders stays after the migration. It is cheap, and it covers rollback and files left behind.

### D3. Scratch is an ordinary project folder
Scratch passes no session folder. A file may open in Scratch if it is in `knowledge-sessions`, or if its recorded folder is the Scratch folder or one of its former paths. Project opens keep their folder check. The workspace list reports Scratch's former paths as `aliases`, which the app already uses for projects.

Trust is unchanged on the phone. Desktop Pi may ask to trust the Scratch folder the first time; the migration does not grant it.

### D4. The destination
The destination is the SDK's folder for the chat's recorded project path, after resolving symlinks and known former code roots, so it matches the folder desktop Pi uses. If the project no longer exists, use the recorded path as written. Worktree chats go in the worktree's own folder. The recorded path in the header is not changed.

### D5. The daemon moves the files
`POST /api/v1/control/session-storage` takes `preview`, `apply` or `undo`. A small script calls it with the daemon's token. The daemon is the only party that knows which chats are live, including on earlier daemons in the chain.

Per file: hold opens for that file; skip it if any daemon has it live, or if it changed in the last 10 minutes; copy it to `~/.pi/agent/session-storage-backup/<time>/`; hard-link it to the destination and remove the old name. The link fails rather than overwriting. Modification time is preserved, since Pi uses it to pick the latest chat.

After the moves, rewrite `parentSession` in the header of any chat whose parent moved, through a temporary file and rename, with the same live check. Only the header line may change. Mentions of old paths inside messages are left alone.

Each step is written to a manifest before it runs. Running `apply` again continues from it and picks up chats that were live. `undo` moves back files that are idle, keeps entries added since, and restores headers. If an earlier daemon cannot report its live chats, `apply` refuses.

Desktop Pi cannot list flat chats, so it is unlikely to hold one. It can if started with `--session-dir`; the script says to close those first.

*Alternative:* symlinks from old names. Rejected: the same chat would be listed twice.

### D6. Old paths still open
The phone's cached list, attention items and handovers can name an old path. When a path under a known root is missing, the daemon looks for the same file name in the standard folders, then applies the usual checks. Attention items are updated through the same lookup.

### D7. Order of delivery
1. Ship reading both layouts and writing the standard one.
2. Roll out the daemon and wait for idle chats to move onto it.
3. Preview, then ask the owner before `apply`.
4. Run `apply` again later for chats that were live, including the one doing this work.

## Risks / Trade-offs

- [Rolling back to an older daemon hides standard chats] → run `undo` before rolling back. Chats created after the change stay in standard folders and need desktop Pi or the new daemon.
- [A chat used on the phone and the desktop at once] → its history can branch or go out of step. Pi has no lock. Documented, not solved here.
- [Desktop-started chats appear on the phone] → intended. Those from folders that are not workspaces show as unavailable, as the spec already requires.
- [Old host processes during rollout do not list new standard chats] → temporary; they move when idle.
