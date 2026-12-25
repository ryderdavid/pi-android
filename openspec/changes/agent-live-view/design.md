## Context

Read in the source of Rakazo 0.41.0 and tried on 25 December 2026: `computer/screenUrl` returns an address below `/novnc/session/` that contains an encrypted pass for one screen. It works without a sign-in, for at most an hour, and Rakazo checks it again every second. The page reports `connecting`, `connected`, `failed`, `disconnected` and `input` through `window.ReactNativeWebView`, and brings its own keyboard, paste, trackpad and zoom buttons for touch. A view-only pass opened on the test phone in a browser without any session.

## Decisions

- D1 The phone never gets the Rakazo session, only a pass for one screen, fetched by the daemon when the screen opens. The daemon accepts only an address with the expected path and puts it on the configured web address. Neither side writes it to a log.
- D2 The page comes from the agent's computer and is not trusted. Its WebView has no cookies, storage, files or other windows, and one bridge that accepts a state word. The app fetches the document itself and adds a content policy that allows only the pass's own address. That matters because the phone can reach the tailnet and the agent's computer must not. Other requests are refused.
- D3 Watching is view-only on Rakazo's side, not merely in the app.
- D4 Control is a lease of 90 seconds that the app renews every 30. It goes on for 10 minutes after the owner leaves the app, so that he can fetch a password or a code. Closing the screen gives it back. If the phone disappears, it lapses.
- D5 "I'm done" and "Skip" answer the agent's request, then the chat returns. Closing the screen answers nothing: the request stays open.
- D6 A lost screen reconnects with a new pass up to three times, then says so and offers to try again. The hourly expiry is such a loss.
- D7 The view carries `screen: true`. Without it the app opens Rakazo as before. The request keeps its present form in the message (`unsupported`, type `computer`), so older apps still show and count it.
- D10 The page's zoom and scroll buttons float over the middle of the picture. The app adds a style to the document it fetches: they become 40 px and stand in one row with paste, keyboard and trackpad, and the bar of keys shows only with the keyboard. If Rakazo renames these parts, its own layout returns.
- D9 On its side a phone shows close, status, reason and buttons in one row, so that his screen keeps the height.
- D8 The layer covers chat and page on both widths. The WebView exists only while it is open, and is created after `PiWebViewBootstrap`.

## Component inventory

| Element | Built from |
|---|---|
| Layer | `PageLayer` of the agent's screen |
| Close | `RoundButton` of the agent's header |
| Status | `NamePlate` of the agent's header, which already has a busy and a trouble tone |
| Take control, Hand back, I'm done, Skip | `PiPrimaryButton`, `PiSecondaryButton` in `PiSheetActionBar` |
| Waiting, failed | `PiSpinner`, text in `PiType.body`, `PiSecondaryButton` |
| Request in the chat | the agent's bubble with `PiPrimaryButton`, as `ApprovalCard` |

## Risks

- A tap may reach the wrong place on a small screen. The page's own trackpad and zoom help, and the phone can be turned.
- Rakazo may change its page. The contract suite checks the calls; the page's state words are checked on the test phone.
