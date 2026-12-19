# Tasks

## 1. Share native controls

- [x] 1.1 Extract the existing ChatTopBar new-session orb without changing its visual size, visibility policy, material, press animation or chat callback. Verify the chat header with both empty and populated conversations.
- [x] 1.2 Make SessionSearchField accept the dock's sizing and margins while retaining PiTextField, IME composition, query synchronization and clear/indexing/error behavior. Check that changing results does not reset active input.

## 2. Reorganize the Sessions list

- [x] 2.1 Remove the drawer's header plus, full-width New chat and unfiltered empty-state create action. Verify More, Tree actions and all non-create recovery actions still appear when applicable.
- [ ] 2.2 Place the filter row and then a fixed bottom row after weighted list content in the List branch, with flexible search and the shared trailing plus. Verify one filter row, one search field and one new-session action at the bottom for populated, empty, loading and error states.
- [x] 2.3 Wire the plus to the existing session and navigation callbacks and dismiss the IME appropriately. Verify a single tap requests one session on the active target and opens chat once, including when search has focus.
- [ ] 2.4 Reconcile list spacing and dock padding with PiRoot insets without changing Tree's bottom padding. Verify the final row is reachable and there is no double gap above the IME or system navigation.

## 3. Regression coverage

- [ ] 3.1 Add focused automated UI coverage for control count, List/Tree switching and one create callback per tap using an isolated test harness. Record the command and result.
- [ ] 3.2 Exercise query typing, Chinese composing input, loading, clear, errors, filters, counts, grouped rows, long press, More and swipe-back. Record results including cursor movement without an accidental drawer close.
- [ ] 3.3 Check compact, unfolded and narrow split layouts with keyboard shown and hidden, gesture and three-button navigation, including a fold transition mid-query. Attach evidence of preserved query and visible controls.
- [ ] 3.4 Compare native plus appearance in both themes; verify localized semantics, 48 dp touch target, large text and a distinct clear action. Capture the dock and unchanged Tree view.

## 4. Build and report

- [x] 4.1 Run `python3 tools/check-nested-comments.py && bash tools/check-android-apis.sh && node tools/check-i18n.mjs && node tools/check-startup-perf.mjs` and record results.
- [ ] 4.2 Run `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :protocol:test` and assemble a debug APK with `./gradlew :app:assembleDebug`. Report artifact path and any dependency blockers.
- [ ] 4.3 Validate `openspec validate redesign-sessions-bottom-dock --strict`, map each scenario to test evidence, and report outstanding device checks and the six CI job statuses if available. Do not mark unverified checks complete.
