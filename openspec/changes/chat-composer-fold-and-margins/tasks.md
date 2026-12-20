## 1. Scroll-folding compose bubble

- [x] 1.1 Add a pure scroll-fold state helper (thresholded user-drag detection + explicit expand/reset rules) and unit tests covering manual scroll fold, streaming programmatic scroll no-op, IME/palette guard, and tap/compose-action re-expansion.
- [x] 1.2 Add `folded: Boolean` and `onExpand: () -> Unit` to `Composer` in `app/src/main/kotlin/app/pi/ui/screens/ChatComposer.kt` with a single-row compact capsule presentation (placeholder or draft preview, attachment count indicator, live Stop button while streaming, and smooth expand/collapse animation).
- [x] 1.3 Wire `NestedScrollConnection` (`NestedScrollSource.UserInput`) and folded-state lifecycle (reset on empty/new session, IME open, Quote, Edit & fork, starter chips, pending draft) in `app/src/main/kotlin/app/pi/ui/screens/ChatScreen.kt`, keeping `dockHeightPx` / `listBottomPad` and `TailFollow` jitter-free.

## 2. Chat text margin Appearance setting

- [x] 2.1 Add `ChatTextMargins` stop definitions and parser (`8 / 14 / 20 / 26 / 32 dp`, default `14 dp`) with unit tests, register `app.appearance.chatTextMargin` in `PiSettingsRegistry.kt`, and expose `chatTextMarginDp` through `PiSessionSettingsSync.kt` and `SessionModels.kt` (`ChatPrefs`).
- [x] 2.2 Add the inline Text Margins segmented control to `AppearanceScreen.kt` (bilingual `tr("中文", "English")`) and reflect the live margin difference between user bubble and assistant prose in `LiveAppearancePreviewCard`.
- [x] 2.3 Move chat transcript horizontal padding in `ChatScreen.kt` to per-row padding (`prefs.chatTextMarginDp` for `AssistantText`; fixed `PiSpacing.pageHorizontal` for `UserMessage`, tool/activity cards, and all other items) and supply `LocalChatTextMarginDp` to width-deriving rich blocks (`PiMermaidView` / markdown components) so wide margins never clip content.

## 3. Verification and delivery

- [x] 3.1 Run JVM unit tests (`:protocol:test` and new `:app` unit tests) and all static guards (`check-nested-comments.py`, `check-android-apis.sh`, `check-i18n.mjs`, `check-startup-perf.mjs`).
- [x] 3.2 Build target-36 debug APK and validate compose-bubble fold/expand and chat text margins (confirming user bubbles and composer stay unchanged) on the Galaxy A35 test phone (`adb -s RFCX40K712T`).
- [x] 3.3 Sync `origin/main`, commit code and `.beads/` updates, push `main` and `bd dolt push`, and verify GitHub Actions CI.
