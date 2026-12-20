## Context

Baseline: `main` at `3e21bb35`.

In the pre-unification Chat/Code era, the Mac Studio daemon (`pi-remote-daemon/src/session.ts`) stored Chat sessions under `~/.pi/agent/knowledge-sessions` via `--session-dir`, while project sessions used the default `~/.pi/agent/sessions`. When `list-all-studio-projects-in-sessions` landed, `sdk-host` could only scan its single `sessionDir`, so a Code host listed every project in `sessions/` (excluding Chat) and a Chat host listed only `knowledge-sessions/` (excluding every project).

After `unify-chat-into-idea-mode` removed the Chat/Code mode toggle, Scratch (`workspace == "knowledge"`) became an ordinary workspace alongside the Mac's projects, while keeping its existing files in `knowledge-sessions/` to avoid file migration and preserve compatibility with older builds. As a result, opening the Sessions drawer from a Scratch session still traps the user in the 7-row `knowledge-sessions` list with no way to see or switch to project sessions, and opening the drawer from a project session hides Scratch sessions.

## Goals / Non-Goals

**Goals:**
- Show the exact same unified Sessions list (all Mac projects + Scratch + legacy `knowledge` sessions) whether currently attached to Scratch or to any project.
- Route taps on any row to its true Mac workspace (`SCRATCH_WORKSPACE` for `knowledge-sessions` files; exact canonical `cwd` match in `StudioWorkspaceIndex` for `sessions` files).
- Support search, preview (`session.read`), rename (`session.rename`), and delete (`session.delete`) across both session directories without loosening path confinement.
- Keep Scratch's `.pi/settings.json` persona trusted when opening a Scratch session file via `POST /api/v1/sessions { sessionFile }`.
- Zero file migration and full backward compatibility with older app builds and daemons.

**Non-Goals:**
- Migrating files out of `~/.pi/agent/knowledge-sessions` into `~/.pi/agent/sessions`.
- Changing on-device (non-Studio) session listing, caching, or workspace semantics.
- Changing how `scope: "current"` filters to the current workspace's directory.

## Decisions

### D1. Multi-directory session discovery in `sdk-host` via `--extra-session-dir`
Add a repeatable `--extra-session-dir <dir>` CLI flag to `sdk-host/main.mjs` (and optional `args.extraSessionDirs` in `controller.mjs`), deduplicated against the primary `sessionDir`.
- `session.list` with `scope: "all"` scans `[sessionDir, ...extraSessionDirs]`, merging and deduplicating by canonical path before sorting and rendering. `scope: "current"` stays scoped to the primary `sessionDir` and `controller.cwd`.
- The persistent incremental index (`.session-list-index.json`) bumps to `v: 2` with per-directory buckets (`byDir: { [dir]: { [filename]: entry } }`) and atomic temp-file writes (`tmp-<pid>`) so concurrent Scratch and project hosts sharing `agentDir` do not clobber each other's index.
- `library.mjs` (`session.read`, `session.rename`, `session.delete`) checks path confinement against `[sessionDir, ...extraSessionDirs]` and passes the matching root directory to `SessionManager.open(path, root)`.

*Alternative considered:* Moving all new Scratch sessions into `agentDir/sessions` and migrating existing `knowledge-sessions` files. Rejected because `unify-chat-into-idea-mode` D4 explicitly avoids file migration and keeps older app builds working against `knowledge-sessions`; supporting `--extra-session-dir` solves both directions cleanly without touching user files.

### D2. Daemon pairs `sessions` and `knowledge-sessions` automatically
In `pi-remote-daemon/src/session.ts`, add `extraSessionDirsFor(config, workspace)`:
- When `config.sessionRoot` is set (isolated per-cwd testing/deployment), return `[]`.
- Otherwise, Scratch (`workspace === SCRATCH`) gets `[defaultSessionDir(config.agentDir)]` (`agentDir/sessions`), and project workspaces get `[resolve(config.agentDir, 'knowledge-sessions')]`.
- In `Session.openFile(file)`, include `trust: true` when `this.workspace === SCRATCH` so direct file opens (from the Sessions drawer or daemon handover) honor Scratch's `.pi/settings.json` just like `scratchFrame` does on `session.open`.

### D3. App determines Scratch membership from the session file, not the current engine
Delete the `scratchEngine: Boolean` parameter from `StudioWorkspaceIndex.workspaceFor` and `withStudioWorkspaces`.
- Add `isScratchSessionFile(file: File)` checking whether the mapped session file lives under `knowledge-sessions` (`file.parentFile?.name == "knowledge-sessions"`).
- `StudioWorkspaceIndex.workspaceFor(cwd, scratchFile = false)` returns `SCRATCH_WORKSPACE` when `scratchFile` is true, and otherwise looks up `byPath[canonicalSessionCwd(cwd)]?.id`.
- `SessionsScreen.openSummary` routes any `knowledge-sessions` row to `SCRATCH_WORKSPACE` (never falling into a project's `groupCurrent` branch even if Scratch were pointed at a repo folder), and routes any `sessions` row through `sameWorkspace` or `StudioWorkspaceIndex`.
- Search result tags prefer `studioIndex?.nameFor(summary.cwd)` so Scratch hits display `Scratch` instead of the raw folder name.

## Risks / Trade-offs

- [Mac runs an older daemon rollout until rolled out] → New app builds against an older daemon degrade gracefully: `isScratchSessionFile` still returns `true` for every row a Scratch daemon lists, matching prior behavior until the daemon rolls out.
- [Older app build against the new daemon] → In an older app build, a Scratch host listing `sessions/` rows would hit the old `scratchEngine = true` mapping (`SCRATCH_WORKSPACE`) if tapped, which the daemon's `sessionFileFor` safely rejects with 403 (`Couldn't open that session`) instead of opening in the wrong workspace. Rolling out the app alongside the daemon resolves this cleanly.
- [Per-dir incremental index on desktop Pi `~/.pi/agent/sessions` with `--cwd--` subdirectories] → `tryIncrementalLoad` already falls back cleanly to `SessionManager.listAll` whenever any listed directory contains subdirectories; no behavior regression.

## Migration Plan

1. Rebuild `host.bundle.mjs` and verify `sdk-host` contract + runtime tests.
2. Verify `pi-remote-daemon` unit/integration tests and Android JVM unit tests + static guards.
3. Commit and push `main` (and sync Beads via `bd dolt push`).
4. Roll out the Mac daemon release and build/deploy the Android app when requested by the owner.

## Open Questions

None.
