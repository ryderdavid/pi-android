## Why

`improve-rich-ui-adoption` (`24c72240`) made rich answers more likely, but a tappable answer still cannot return a decision to a tool that is waiting **in the current run**. When work genuinely depends on the owner's preference, Pi needs one bounded way to ask on the phone, accept an answer outside the offered choices, and continue without a second prompt or a lost question after reconnect.

## What Changes

- Add one shared, model-facing SDK tool, `ask_owner`, for on-device, Mac Studio project and Scratch sessions. Support `choice`, `confirm`, `rank`, `plan` and `input` with stable identifiers, a required `recommendation` for every question, validated results and explicit non-answer outcomes.
- Present one native, accessible EN/ZH question through the existing extension dialog queue, highlighting the recommended course of action and using **Use this plan / 采用此计划** for edited plans. Reuse Pi controls; keep **Answer in my own words** and **Cancel** distinct from a negative answer and from timeout. Do not consume the chat draft.
- Extend the existing `ctx.ui.input` → `req` → `ui.respond` path additively with a 15-minute host-controlled deadline. Project the live host request into snapshots so an attached phone can recover it even after replay expires. Never automatically send an offline draft or revive a tool from history.
- Teach both Idea prompt tiers when to wait, to always state a recommendation, and to carry on with that recommendation if no reply arrives before timeout (while keeping explicit Cancel as stop). Never block active goal loops (`globalThis[Symbol.for("pi-goal-loop.active")]`) or add friction to pre-approved scope. Limit interruptions independently of bulb state. Treat every result and timeout continuation as preference information, never as a grant to bypass an existing `confirmGate` or explicit consent rule for unlisted external side effects.
- Measure unnecessary asks, valid completion and cancellation separately from rich-answer adoption. Extend authenticated Studio `ideaMetrics` with bounded, content-free counters; add scripted reconnect tests and unforced prompt evaluation.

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
| The next material step cannot be chosen responsibly without the owner now | `ask_owner`, alone |
| Authorize a consequential operation | The real operation's existing consent or permission flow, never this tool |

No new fence, RPC mode, general form language, parallel conversation store, background notification service, durable job resumption or general permission gate. Do not replace ordinary clarification in prose, require a question before coding, or show the same decision twice.

## Impact

- **SDK and packaging:** Shared extension source beside `pi-android-bridge/idea.ts` and `location.ts`, registered from `index.ts` and `pi-remote-daemon/src/idea-extension.mjs`. Include it in the Studio release manifest; regenerate device prompts and `host.bundle.mjs` with `tools/sdk-host/build-bundle.mjs`. No extra Android extension, run-time TS loader or startup round trip.
- **Transport:** `app/src/main/assets/guest/sdk-host/` UI adapter, Hub, responses and state snapshots; `docs/sdk-host/protocol.md`; Studio `session.ts` replay/history and Android `remote-transport` integration. No new WebSocket envelope, HTTP answer route or breaking wire change.
- **Android:** `protocol/` payload checks, `app/src/main/kotlin/app/pi/{host,engine,ui}` request delivery, lifecycle, dialog controls and read-only tool history. Preserve ordinary extension dialogs and lazy rich rendering.
- **Policy and verification:** Studio prompt/catalog, `idea-metrics.ts`, `server.ts` health tests, trigger fixtures, host contract/runtime tests, JVM and A35 checks. No session-file migration or on-device telemetry export.
