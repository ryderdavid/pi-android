## Context

`StudioForYouSection` was introduced for the old Chat mode to display unread heartbeat briefings from `GET /api/v1/control/heartbeat` above the session groups in `SessionsScreen`. After `unify-chat-into-idea-mode`, it was kept and re-targeted to Scratch, but it crowds the Sessions overlay with repetitive repo cards and adds unnecessary background fetching whenever Sessions opens.

## Goals / Non-Goals

**Goals:**
- Remove the "For you" section completely from the Sessions screen.
- Remove all dead client code, models, and tests that only existed to drive that feed.
- Keep all handoff (`handoff/preview`, `handoff`), continue-change, and `StudioPendingDraft` behavior untouched.

**Non-Goals:**
- Do not modify `pi-remote-daemon` or its `/api/v1/control/heartbeat` endpoint.
- Do not remove the generic `Briefing` card type from the `pi.chat/v1` A2UI catalog (`PiChatCatalog.kt`) or the generated Idea mode prompt.
- Do not remove `inStudioScratch`, `switchStudioAwait`, or `awaitAttached` (all are still used by `StudioMode.kt`, `StudioTarget.kt`, `StudioHandoffSheet.kt`, `StudioSessionSteps.kt`, and `StudioContinueSheet.kt`).

## Decisions

### D1. Delete `StudioForYou.kt` and the `SessionsScreen` item
Remove `app/src/main/kotlin/app/pi/studio/chat/StudioForYou.kt` and line 560 (`item(key = "studio-for-you", ...)`) in `app/src/main/kotlin/app/pi/ui/screens/SessionsScreen.kt`. There are no other callers of `StudioForYouSection`, `StudioForYouFeed`, `openBriefing`, or `BRIEFING_PREFIX`.

### D2. Remove dead heartbeat helpers from `StudioControl.kt`
`StudioBriefing`, `StudioFeed`, `BRIEFING_ID`, `validBriefingId`, `feed()`, `briefing()`, `seed()`, `objects()`, and `StudioControl`'s `feed`/`open`/`dismiss` methods are only used by `StudioForYou.kt` and its unit tests in `StudioControlTest.kt`. Remove them so no dead RPC client code remains, and update the stale doc comments in `StudioControl.kt`, `StudioPendingDraft.kt`, and `ChatScreen.kt`.

### D3. Keep `PREVIEW_LIFETIME_MS`
`PREVIEW_LIFETIME_MS` is used by `StudioControlJson.preview(...)` for handoffs. Keep it with an accurate comment mentioning the 10-minute preview lifetime.

## Risks / Trade-offs

- [Unarchive of `unify-chat-into-idea-mode`] → That change's `scratch-workspace` spec mentions "Briefings open in Scratch" while not yet archived into `openspec/specs/`. Note this in the change; no app code keeps briefing behavior.
- [A2UI `Briefing` component remains] → Intentional; it is a reusable display component in `pi.chat/v1`, unrelated to the Sessions screen feed.
