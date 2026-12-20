## Why

The "For you" briefing section in the Sessions screen is a vestige of the retired Chat mode. In practice, the Mac daemon's heartbeat feed emits noisy duplicate unread cards (for example, five nearly identical `pi-android · add-ask-owner-tool` entries) and pushes the actual project groups and sessions down off the screen. The owner asked to remove it so the Sessions screen stays focused on conversations.

## What Changes

- Remove the `StudioForYouSection` UI and `StudioForYou.kt` (`StudioForYouFeed`, `openBriefing`, `dismissBriefing`, `BRIEFING_PREFIX`, `BriefingRow`).
- Remove the `studio-for-you` item from `SessionsScreen.kt` so the Sessions list starts directly with session groups.
- Remove the unused heartbeat/briefing client helpers and models from `StudioControl.kt` (`StudioBriefing`, `StudioFeed`, `BRIEFING_ID`, `validBriefingId`, `feed`, `briefing`, `seed`, `objects`, and `StudioControl.feed()` / `open()` / `dismiss()`).
- Remove the corresponding heartbeat/feed tests from `StudioControlTest.kt`.
- Clean up stale comments referencing "For you" briefings in `StudioPendingDraft.kt` and `ChatScreen.kt`.
- Leave `pi-remote-daemon` untouched (its endpoint is out of scope here) and leave the generic A2UI `Briefing` component in `PiChatCatalog.kt` untouched.

## Capabilities

### Modified Capabilities
- `studio-session-library`: The Sessions screen lists only conversations and workspace groups, with no "For you" briefing feed above them and no heartbeat polling from the Sessions screen.

## Impact

- **App**: deletes `app/src/main/kotlin/app/pi/studio/chat/StudioForYou.kt`; edits `SessionsScreen.kt`, `StudioControl.kt`, `StudioPendingDraft.kt`, and `ChatScreen.kt`.
- **Tests**: edits `app/src/test/kotlin/app/pi/studio/chat/StudioControlTest.kt`.
- **Scope**: keeps all handoff, continue-change, repository listing, and `StudioPendingDraft` starter-chip functionality intact.
