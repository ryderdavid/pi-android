## Why

`improve-rich-ui-adoption` (`24c72240`) encouraged tappable answers, but a card reply sends another message; it cannot release a waiting tool. Pi should be able to offer the owner one chance to steer a material choice on the phone without making authorized work depend on a reply.

## What Changes

- Add one shared model-facing SDK tool, `ask_owner`, for on-device, Studio project and Scratch sessions. Every `choice`, `confirm`, `rank`, `plan` or `input` requires a nonblank plain-text `recommendation`: the course Pi will take without a reply. It can name an option or describe another approach; it is not a preselection or an answer.
- Show the question, recommendation and 15-minute auto-continue notice in one accessible EN/ZH sheet or a readable legacy text prompt. Keep **Answer in my own words**, No and **Cancel** distinct. For plans, **Use this plan / 采用此计划** and Revise return feedback; neither starts execution. Leave the chat draft alone.
- Extend `ctx.ui.input` → `req` → `ui.respond` and live snapshots additively. The host owns one fixed **15-minute (900000 ms)** deadline, including queueing and disconnects. Recover a live wait without resetting it, sending offline drafts or reviving read-only history.
- On `timeout` (no reply), `unavailable` (no compatible UI or loop bypass) or `limited` (no interruption slot), return the original recommendation and `proceedWithRecommendation:true`. Pi carries on within existing scope and briefly says what it chose and why. Explicit `cancelled` stops dependent work; a later call cannot undo that or an owner answer. Stop or abort withdraws the wait without a continuation.
- Align both Idea tiers and tool guidance: inspect first, ask at most once per eligible run, never re-confirm authorized work or interrupt goal/spec loops. Check `globalThis[Symbol.for("pi-goal-loop.active")]` in the executing host, not the daemon. A positive probe returns `unavailable` with `reason:"goal_loop_active"` immediately. Preserve real gates (including Scratch's configured `confirmGate`), scope and stop rules; add none.
- Separate unnecessary asks, actual answers, cancellation and automatic continuation from rich-answer adoption. Use scripted recovery tests, unforced prompt evaluation and bounded, content-free Studio `ideaMetrics` counts, including the active-loop subset of `unavailable`.

## Capabilities

### New Capabilities

- `ask-owner-tool`: A single in-run owner decision, its native presentation, safety boundary, recovery, compatibility and aggregate measurement across both runtimes.

### Modified Capabilities

- None. The existing `generative-ui`, `studio-session-library`, `studio-daemon-rollout` and `cross-workspace-handoff` contracts remain intact. `idea-mode-prompting` is a delta in `improve-rich-ui-adoption`, not a main spec; this change adds routing guidance without changing its two-tier policy.

## Non-Goals / Relationship to `a2ui` and `pi-ui`

| Need | Use |
| --- | --- |
| Explain trade-offs or offer an optional quick reply at the end of an answer | Prose or `pi-ui`, including `choice` |
| Leave an editable surface, live artifact or form to answer later, with an action receipt | `a2ui` |
| A material preference would change the next step now, but there is a concrete course if unanswered | One `ask_owner` call alone, if eligible |
| Routine, already-decided or unattended work | Proceed in scope; no question or substitute card |
| An operation requires authorization | Its existing policy or consent flow, never this tool |

No new fence, RPC mode, general form language, parallel conversation store, background notification service, durable job resumption or general permission gate. Do not replace ordinary clarification in prose, require a question before coding, or show the same decision twice.

## Impact

- **SDK and packaging:** Shared extension source beside `pi-android-bridge/idea.ts` and `location.ts`, registered from `index.ts` and `pi-remote-daemon/src/idea-extension.mjs`. Include it in the Studio release manifest; regenerate device prompts and `host.bundle.mjs` with `tools/sdk-host/build-bundle.mjs`. No extra Android extension, run-time TS loader or startup round trip.
- **Transport:** `app/src/main/assets/guest/sdk-host/` UI adapter, Hub, responses and state snapshots; `docs/sdk-host/protocol.md`; Studio `session.ts` replay/history and Android `remote-transport` integration. No new WebSocket envelope, HTTP answer route or breaking wire change.
- **Android:** `protocol/` payload checks, `app/src/main/kotlin/app/pi/{host,engine,ui}` request delivery, lifecycle, dialog controls and read-only tool history. Preserve ordinary extension dialogs and lazy rich rendering.
- **Policy and verification:** Studio prompt/catalog, `idea-metrics.ts`, `server.ts` health tests, trigger fixtures, host contract/runtime tests, JVM and A35 checks. No session-file migration or on-device telemetry export.
