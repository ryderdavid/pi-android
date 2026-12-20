## 1. Planning & tracking
- [x] 1.1 Create OpenSpec change `remove-for-you-section`
- [x] 1.2 Create and claim matching Beads issue

## 2. Remove "For you" UI and dead client code
- [x] 2.1 Delete `app/src/main/kotlin/app/pi/studio/chat/StudioForYou.kt`
- [x] 2.2 Remove the `studio-for-you` item from `app/src/main/kotlin/app/pi/ui/screens/SessionsScreen.kt`
- [x] 2.3 Remove unused heartbeat/briefing models, parsers, and methods from `app/src/main/kotlin/app/pi/studio/chat/StudioControl.kt`
- [x] 2.4 Update stale comments referencing "For you" in `StudioPendingDraft.kt` and `ChatScreen.kt`
- [x] 2.5 Remove heartbeat/feed tests and unused test fixtures from `app/src/test/kotlin/app/pi/studio/chat/StudioControlTest.kt`

## 3. Verify & finalize
- [x] 3.1 Verify no leftover references to `StudioForYou` or heartbeat feed code remain in app/test sources
- [x] 3.2 Run unit tests (`./gradlew :app:testDebugUnitTest --tests "app.pi.studio.chat.StudioControlTest" :protocol:test`) and static safety guards
- [x] 3.3 Close Beads issue, commit all changes (including `.beads/`), push `main` and `bd dolt push`
