# Design

## Context

Observed in `~/Code/pi-android` at `b5180ff4`:
- `handoff.ts` `planSchema` is `.strict()` and requires `sourceSessionId` matching `^sess_knowledge_…`, `createOpenSpecSeed: true`, `initBeadsGraph: true`, `autoStartGoalLoop: false`. `source()` rejects any session whose workspace is not `knowledge` (403), a streaming or compacting session (409), and one with no user message (422).
- `destination()` requires the worktree path and `feat/<name>` branch to be **missing**; `prepare()` creates a branch and worktree, writes `openspec/changes/<name>/*` with `wx`, creates a Beads epic and two tasks, and registers the worktree. Failure compensation removes only its own writes.
- Preview stores a plan under a nonce for ten minutes (max 32); confirmation deletes the nonce first, re-hashes the source transcript and re-checks the destination head. A retried confirmation after a lost response therefore gets 409 while the side effects may already exist.
- `registerHandoff` receives `requireSession`, which looks only in this process's session map. Sessions owned by a previous daemon during a rolling upgrade are reachable for attach through `previous-sessions.ts` but not for handoff (404).
- `provision` reserves one session ID **per workspace ID** (`reservations.set(workspace,id)`); the next `POST /sessions` for that workspace without a `sessionId` takes it. `maxConcurrentSessions` defaults to 8.
- Every request is authenticated by one bearer token (plus optional Tailscale login). There are no per-session roles; "authorized source" can only mean "a live session in this daemon's map, requested by the authenticated owner".
- Errors are deliberately opaque: `{error:'Request rejected'}` with a status code. The Android client maps status codes to messages.
- `/api/v1/health` returns `version:'1.0.0'`, `piVersion`, no capability list.
- Android: `StudioControlJson.validChatSession` uses the same `sess_knowledge_` regex; `StudioHandoffSheet.requestPreview` takes the source only when `workspace == CHAT_WORKSPACE`; the only entry point is a `brief` card through `StudioGenUiHost.startInCode`; after preparation it calls `switchStudioAwait` and sets `StudioPendingDraft`.
- `docs/pi-studio.md` says switching workspace closes terminals on the previous project.

Assumed: `openspec` and `git` are available to the daemon process (the existing tests already require both); whether `switchStudioAwait` deletes the previous daemon session is not yet verified.

## Goals / Non-Goals

**Goals:** continue writes nothing in the repository; retry is safe; old and new peers fail clearly; the new-change path is untouched byte for byte on the wire.

**Non-Goals:** per-session credentials; relaying handoffs to a previous daemon; transcript excerpts in continue packets; starting any work.

## Decisions

1. **Planning home.** The code is in `pi-android`, which has its own OpenSpec root. This change is authored here so the whole handoff effort is reviewable in one place, and it **must be moved (not copied)** to `pi-android/openspec/changes` before implementation so an apply session in that workspace sees it. The first task does the move with the owner's approval. Alternative: author it there now — deferred because it adds untracked files to a checkout that already has unpushed local state.
2. **Discriminated request, not a loosened one.** Keep `planSchema` as is and add a second strict schema selected by `intent: 'continue_change'` with `sourceSessionId` (any `sess_…` ID), `targetWorkspace` (`repo:<name>` or `worktree:<repo>:<name>`), `change` (slug). A request without `intent` is the existing new-change request. Because both schemas are strict, an old daemon answers a continue request with 400 rather than creating anything, and a continue request can never satisfy the creation schema. Alternative: optional flags on one schema — rejected because `createOpenSpecSeed:false` on a permissive schema is exactly how a continue could fall through to creation.
3. **Source authority = ownership + idleness.** The source must be in this daemon's live session map and not streaming or compacting. No workspace restriction and no inference from the ID prefix. A session held by a previous daemon is rejected with a distinct status so the client can say "finish or reopen that session first".
4. **Destination is resolved by the existing `workspace()` function** so confinement, symlink and registry checks are reused. The change must exist at `<cwd>/openspec/changes/<change>` as a real directory inside the workspace; the daemon then asks the OpenSpec CLI for status and requires non-empty JSON with a root (same strictness as the package). A missing change is 404 with no side effects.
5. **Continue preview is read-only and transcript-free.** It returns: workspace ID and path, branch, head, upstream ahead/behind, dirty and untracked flags (specifically whether the change's own files are untracked or modified), change name, completed/total tasks, pending task lines, artifact paths, an explicit `creates: []`, and a nonce. The stored plan hashes head, branch and the change's artifact bytes. No conversation text crosses, so nothing untrusted needs quoting.
6. **Confirmation is idempotent.** On first confirmation the daemon re-checks the hash, reserves a session ID for the destination workspace and records `nonce → result` until the nonce's original expiry. A repeat of the same nonce returns the recorded result. An expired or unknown nonce is 409. Reservations become a per-workspace queue so a same-project handoff does not overwrite another pending reservation. The source session is not stopped by the daemon.
7. **Result states.** Response carries `prepared:true, started:false` and the reserved `sessionId`. The client reports "opened" only after it has attached to that session. "Started" is never reported by this flow.
8. **Creation collision is explicit.** When a new-change request hits an existing change directory, worktree or branch, the daemon answers with a dedicated status the client maps to "This change already exists — Continue it instead", pre-filling the Continue path. Today this is an undifferentiated 409.
9. **Capabilities in health.** Add `capabilities:{handoff:['new_change','continue_change']}`. A client that sees no such field treats the host as new-change only.
10. **Android entry points.** Chat keeps the brief card. Code gets an overflow action "Continue a change in a new session". Both open the same sheet with two modes: **New change** (existing form) and **Continue** (project picker → change list from a new read-only `control/changes` listing for the chosen workspace). The source check becomes "any Studio session"; `validChatSession` is used only for the new-change mode.
11. **Packet on the phone.** The client composes the draft from the preview fields using the same wording as the portable package's packet, held in `StudioPendingDraft`. If `pi-handoff` is loaded in the destination, nothing differs; the draft is plain text either way.
12. **Same-project fresh session.** Destination equal to the source's workspace is allowed; the client opens a new session there and leaves the source in the session list. Before switching it warns that terminals on the current project will close, as documented.

## Risks / Trade-offs

- [The single bearer token means any authenticated client can name any live session as source] → accepted and documented; continue transfers no transcript, so the source contributes identity only.
- [Idempotency record keeps a reserved session ID alive for ten minutes] → reservation is dropped at expiry; counted against the session cap only once attached.
- [Opaque errors make "why" hard to show] → add distinct status codes per case (previous-daemon source, missing change, collision, stale preview) rather than leaking messages.
- [Old Android build against a new daemon] → unchanged request shape, unchanged behavior; covered by keeping the existing tests green without edits.
- [Daemon rollout restarts sessions] → not part of this change; follows the rolling-upgrade procedure in `docs/pi-studio.md` under separate approval.

## Migration Plan

Additive. Ship daemon first (old clients unaffected), then the client. Rollback is reverting the daemon release; clients then see no capability and fall back to the explained limitation. No data migration.

## Open Questions

- Should the Code entry point also appear as a suggestion chip when the agent mentions an existing change? Presentation only.

## Implementation notes

- **Planning home (task 1.1):** moved here from pi-studio-extensions on 2026-12-18; issues on this repository's board (`pia-2jz`).
- **Baseline (task 1.2), on `pi-studio-loop` after pia-anz.1, pia-ya7 and pia-9ty:** `pi-remote-daemon` `npm run check` clean; `npm test` 38 pass, 5 skipped (live provider checks), 0 fail. App Studio unit tests (`app.pi.studio.*`) 25 pass, 0 fail. On this Mac Gradle needs `JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home`, `ANDROID_HOME=~/Library/Android/sdk`, and larger heaps than `gradle.properties` sets: `./gradlew "-Dorg.gradle.jvmargs=-Xmx6g -XX:MaxMetaspaceSize=1g" "-Pkotlin.daemon.jvmargs=-Xmx6g" :app:testDebugUnitTest --tests 'app.pi.studio.*'` (with the committed 1280 MB heap the Kotlin compile fails with OutOfMemoryError). Run npm in `pi-remote-daemon` with `--include=dev`.
- **Switching (task 1.3):** `switchStudio` (`app/src/main/kotlin/app/pi/ui/PiSessionEngineOps.kt`) calls `host.shutdown(park = true)` for a computer target. `PiEngineHost.shutdown` parks the live connection (up to two) or closes the WebSocket; `RemoteTailscaleTransport.close()` only cancels the socket. Nothing sends `DELETE /api/v1/sessions/:id`, so the source session stays live on the daemon and in the session list. No extra task is needed for decision 12; spec "Original remains" holds as long as the daemon keeps the session.
- **Group 2 as built:** `pi-remote-daemon/src/continue.ts` holds the strict `continue_change` schemas, source checks (owned and idle; a session that cannot report its state counts as busy, 423; an earlier daemon's session is 410), destination and change resolution through the server's `workspace()` plus `openspec status`/`list` (empty or non-JSON output is 503), the read-only preview and the idempotent confirmation. Reservations are a per-workspace queue, and `POST /sessions` accepts the reserved `sessionId`. Status codes are listed in docs/pi-studio.md. The daemon now ships `@fission-ai/openspec` 2.3.0 as a dependency and uses it by default, because the `openspec` shim on this Mac's PATH can exit before the CLI writes its output.
- **Groups 4 and 5 as built:** the Continue sheet is separate from Start in Code (`StudioContinueSheet.kt`) and is driven by `StudioContinueState`, which has no Compose or network dependency and is unit-tested with fake ports. Opening remembers the reserved session for the destination profile, switches with `switchStudioAwait` (which closes terminals on the current project, as the preview says), waits for the attach, starts a fresh Pi session in that daemon session (`newSession`, because the host opens with `continueRecent`), and puts the note in `StudioPendingDraft`. Nothing is sent. If the destination was parked, the switch reuses that connection and the reserved ID stays unused until a later open. Not verified here: the sheet's look and the switch on a real device; that needs an Android build on the Fold8.
