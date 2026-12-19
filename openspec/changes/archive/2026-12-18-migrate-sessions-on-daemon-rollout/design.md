# Design

## Context

See proposal.md for motivation. Today a rollout is a hand-written `rollN.plist` whose job runs `scripts/rolling.ts <previous pid> <previous port>`, plus a `tailscale serve` change and a LaunchAgent edit (`docs/pi-studio.md`). `PreviousSessions` relays requests and websockets for unknown session IDs to the previous daemon after checking with `lsof` that the expected PID owns that loopback port. Each daemon spawns one host process per session; a process's in-memory state cannot move between daemons, but its conversation is a file on disk.

Prerequisite from `list-all-studio-projects-in-sessions`: each daemon tracks `sessionFile` and `running` per session (D6) and can start a session on a given conversation file (D7).

## Goals / Non-Goals

**Goals:** one command per rollout; every open session ends up on the newest release without interrupting a turn, a terminal or a draft; the daemon chain collapses.

**Non-goals:** moving a session mid-turn; preserving in-memory state beyond the conversation file (for example an in-flight tool result or a PTY); changing the login agent design; supporting non-loopback daemons.

## Decisions

### D1. Handover is pulled by the new daemon, one session at a time

The new daemon polls its previous daemon's live listing every 10 s. For each candidate it calls `POST /api/v1/sessions/:id/handover` on the previous daemon (loopback, bearer, same PID/port check as the relay). Sessions relayed further down the chain are forwarded by the previous daemon to its own previous, so moves happen transitively without the new daemon knowing the chain.

### D2. Idle is decided by the daemon that owns the session

The previous daemon answers handover only if the session is idle: `running` is false, the host reports no queued steer or follow-up, no PTY is open, and no frames moved for 20 s. Otherwise it answers `409 busy` and the new daemon retries later. The quiet period covers the gap between a prompt being sent and `agent_start`.

### D3. Freeze, stop, start, release

1. Previous daemon freezes the session: incoming client frames are queued, not forwarded. It rechecks idle; if no longer idle it unfreezes and answers 409.
2. It returns `{sessionFile, workspaceId, openChat, queued}` and stops the host process cleanly (the conversation is already persisted by the SDK).
3. New daemon starts a process on `sessionFile` with the same session ID (D7 plus an explicit ID), then delivers any queued frames.
4. Previous daemon closes client websockets for that ID with close code 4009 ("moved") and drops the session.

If step 3 fails, the new daemon calls `POST .../handover/abort`; the previous daemon restarts the process on the same file and ID, then unfreezes. The session's replay ring resets on the new daemon; clients recover through the existing snapshot path (`onSnapshot`).

### D4. Clients reconnect on 4009

`RemoteTailscaleTransport` treats 4009 like a transient drop: reconnect immediately to the same ID through the tailnet address (now the new daemon), accept the snapshot, keep the composer draft. No error notice.

### D5. Retirement

A daemon whose own sessions are empty, whose previous is gone or empty, and which has had no relayed traffic for 60 s exits with a "retired" status. The rollout script watches for this and runs `launchctl bootout` on the temporary job and deletes its plist, so `KeepAlive` does not restart it. The script never retires the login agent's job; instead it repoints `current` and the LaunchAgent at the new release for the next login, as today.

### D6. Rollout script

`scripts/rollout.sh <commit>`: `release.sh`, pick the next free port, write `rollN.plist` from a template with the previous PID and port, `launchctl bootstrap`, health and A2UI catalog checks on loopback, back up and update `config.json` port, `tailscale serve --https=8455` to the new port, `activate.sh`, then follow migration and retirement until the chain is one daemon or a timeout, printing what remains (busy sessions, pre-handover daemons). It refuses to run from a checkout with uncommitted changes in `pi-remote-daemon`.

### D7. Pre-handover daemons

Daemons from before this change lack the listing and the handover route. The new daemon detects that (404) and keeps relaying. `rollout.sh --legacy` lists them with their PIDs, ports and attached-connection counts, and with the owner's approval stops those with no attached connections. It never stops a legacy daemon with an attached client.

## Implementation Notes (2026-12-18)

- Handover is `POST /api/v1/sessions/:id/handover/{begin,commit,abort}`. `begin` freezes after the idle check (no turn, no terminal, `handoverQuietMs` without frames, default 20 s); a freeze not committed or aborted within 60 s lifts itself. The new daemon opens the file itself (`session.open` with `daemon:` IDs), then commits and delivers the queued frames.
- D4 needed no app change: `RemoteTailscaleTransport` already treats 4009 as "fetch a snapshot and reconnect to the same ID", and the tailnet listener now leads to the newer daemon.
- D5 changed: the rollout script, not the daemon, stops retired daemons (`rollout.ts retire`). A daemon stopping itself under `KeepAlive` would be restarted by launchd; the script can boot the job out. The retirement rule is a tested pure function (`src/rollout.ts`).
- D7 legacy rule as built: with `--legacy`, an old daemon stops when nothing is attached, even with idle sessions, because it can never hand them over. Their conversations stay on disk.
- A request a client sent during the freeze is delivered once afterwards, but its reply is emitted before the client's resync snapshot, so the phone may report that one command as failed even though it ran. Rare; accepted.

- First live move (roll32 → roll33, 2026-12-18): an idle session moved 6 s after the deploy; the same ID answered through the tailnet with its conversation open. The phone-attached part of task 5.1 (a replying session that moves after finishing, seen from the Fold8) is still to be checked.
- Retirement counts sessions, not connections, for daemons with handover: the newer daemon's polling holds keep-alive connections to them, which would otherwise block retirement forever.

- Task 5.1: the idle move was seen live (roll32 → roll33); switching with a reply running was confirmed by the owner on the Fold8. Task 5.2: after the legacy chain was retired, roll33 is the only rolling daemon; the login agent on 4173 stays until logout by design.

## Risks / Trade-offs

- A session that never goes idle (always busy) stays on the old release → the script reports it; it moves when the owner next pauses.
- A prompt sent exactly during freeze sees a short delay → frames are queued, not dropped, and delivered once.
- Bugs in handover could strand a session → abort path restarts it on the previous daemon from the same file; conversation files are never modified by the move.
- In-memory state such as an extension's private state is lost on move → acceptable for idle sessions; noted in docs.

## Migration Plan

Ship after `list-all-studio-projects-in-sessions` lands. The first rollout with this release moves nothing from pre-handover daemons (D7); later rollouts move sessions automatically. Rollback: stop the new job and point 8455 back at the previous port, as today; sessions already moved stay on the newer daemon until handed back by the next rollout.
