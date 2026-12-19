# Design

## Context

Baseline: Pi Android build 44, commit `caa8eb3f`. Paths below are relative to `app/src/main/kotlin/app/pi/ui/`. This is native UI work in pi-android, independent of the pi-project-previews experiment.

- `PiRoot.kt` routes `OverlaySlot.SessionList` to `SessionsScreen` with Scaffold padding and callbacks. The root applies IME padding for this overlay except during its stale-IME transition guard.
- `screens/SessionsScreen.kt` currently includes a List header plus, a glossy full-width button above AnimatedContent, search before filters and a third create action in the unfiltered empty state. The list owns bottom content padding today. Tree receives its own bottom padding.
- `screens/ChatTopBar.kt` uses a 42 dp orb with `piAccentOrb`, `PiIcons.Add` and press scaling. That control is the visual source, not a screenshot or HTML approximation.

## Goals / Non-Goals

**Goals:** Make frequent actions reachable with one hand, recover vertical space, preserve native materials and keep each interaction on its existing code path.

**Non-goals:** No application-wide redesign, changes to chat's own plus, new session logic, search backend changes, new dependency, preview framework or release automation. No floating overlay, scroll-triggered hiding or additional drawer.

## Decisions

### D1. Reserve space in the list branch

Keep the common top bar with back, Sessions/Tree switch and More. Delete only the list-specific header create action and full-width button. In the List branch of AnimatedContent: a weighted result area covering every loading, empty, error and populated state, then the existing filter/count row moved down unchanged, then an unweighted bottom dock (search and plus). The filter row stays horizontally scrollable; on Studio its project pill keeps its current visibility rule. Remove only the create action arguments from the no-sessions SessionsEmpty call; those parameters are optional. Leave recovery actions, Studio rows and Tree layout intact.

A measured sibling, rather than an overlay or sticky list item, keeps the last row reachable without a hard-coded spacer. Keep existing list state, row keys and project grouping. Do not put controls inside a LazyColumn item or introduce subcomposition.

### D2. Share the actual plus

Extract the smallest reusable native new-session orb from ChatTopBar with a caller modifier and click callback. Keep `showNewSession`, chat-specific start padding, keyboard hiding and ChatAction dispatch at the chat call site. Preserve the same rendered diameter, surface modifier, accent, foreground, icon size and press animation. Give the dock a minimum 48 dp interactive area around the visual orb, not an enlarged painted circle. Use one accessible button node with the existing bilingual New session description. Reuse the existing haptic convention once per activation.

The dock callback dismisses the IME as needed and follows the existing `session.newSession()` then `onOpenChat()` path once. Do not introduce a second state machine, alternative host call or implicit workspace switch.

### D3. Move the search field, not its state

Keep SessionSearchField's local composition buffer, external clear synchronization, PiTextField, callbacks and localized feedback. Permit a caller modifier so the dock owns page margins, spacing and flexible width exactly once. The search field consumes remaining width; the orb never shrinks. Align the orb to the field's input area, not a potentially multi-line error. On narrow widths move verbose status to accessible supporting space if needed; retain a visible progress cue and a reachable clear action. Use theme spacing and existing materials, not copied colors or gradients.

Retain a single list query source and no new debounce. Do not key the field by query, result count or width. Respect consumed text-selection and horizontal cursor gestures in the existing return-swipe detector. Cover both field interactions and list return swipes in testing.

### D4. Give bottom clearance one owner

Continue to rely on the root for IME handling. Apply the effective remaining Scaffold bottom inset once below the dock; remove the list's duplicate system bottom allowance while retaining normal scroll spacing. Inspect actual consumed insets before adjusting anything in PiRoot. Do not stack unconditional imePadding and navigationBarsPadding. Leave Tree's existing bottom inset path alone. Size from the drawer's measured width; do not special-case device models. Ensure small-height states can scroll rather than forcing the dock offscreen.

### D5. Verification and handoff

Verify on compact and expanded devices in both themes. Compare native plus surfaces against the chat header at identical density and theme. Record the list at end of scroll, with IME open, with no sessions, and after switching to Tree. Use a non-production test profile for session creation. Report unavailable test targets honestly. A mockup screenshot is not proof of implementation.

## Implementation Notes (2026-12-18)

- The filter row moved to the bottom with the dock, above the search field (owner request). The + is the chat header's own control, now `PiNewSessionOrb`, shared by both. The dock row centres the 42 dp field and the 42 dp + inside a 48 dp target; on the Fold8 both measure 117 px with the same top and bottom edges (build 50).
- Verified on the Fold8 by the owner and by screenshot: controls at the bottom, nothing redundant at the top, alignment, keyboard behaviour. Builds 49 and 50.
- Not done as written: 3.1 (no Compose UI test harness exists in the JVM tests), 3.2 (the full manual input matrix, including Chinese composition) and 3.3 (unfolded, split-screen and three-button navigation). Archived at the owner's request with these open.
- Follow-up on the Galaxy A35 test phone (builds 51–52): 3.1 is now covered by `SessionsDockTest` (instrumented: one +, centred on the field within 0.5 dp, same height, one callback per tap, level with the input when an error line shows), passing on device. From 3.3: three-button navigation, the keyboard and a 604 dp-tall window were checked in on-device mode. Still not done: the unfolded and split-screen layouts and Chinese composition (adb cannot type CJK).

## Risks / Trade-offs

- An extra fixed bottom row reduces the scrolled viewport. Removing the original top controls and measuring the dock as a sibling avoids obscuring results.
- Large text, CJK composition and transient indexing labels compete for width. Test them together, not just idle English text.
- Sharing the orb can accidentally shift chat layout or trigger two haptics. Keep layout policy at each caller and verify a single semantic action.
- Root-level gesture handling can intercept input. If needed, narrow the swipe detector's scope without removing return navigation.
- The prior CI APK jobs failed fetching a pinned Termux PRoot package. Track any recurrence as a separate infrastructure issue, not a reason to change runtime dependencies here.

## Migration Plan

No persisted state migration or feature flag. Implement and test in a focused Android change. Reverting that change restores the old layout without touching sessions. Release preparation and installation require separate authorization.
