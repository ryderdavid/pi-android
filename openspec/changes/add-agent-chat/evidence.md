# Evidence

Collected 2026-12-24 on `feat/add-agent-chat`. **D**: `pi-remote-daemon/test/agent-link.test.ts` (18 tests, fake Rakazo). **C**: `contract/rakazo.contract.ts` (12 tests, disposable Rakazo 0.41.0). **J**: `AgentRulesTest` (JVM). **L**: `AgentLiveTest` (10 instrumented tests with real taps against the lab). **S**: screenshots compared with revision 7 of the board.

L and S ran on an Android 16 emulator with the A35's size and density (1080 x 2340, 450 dpi), and at the board's cover (392 x 619 dp) and unfolded (756 x 571 dp) sizes. The A35 itself was locked and the owner deferred its run, so task 1.20 stays open.

| Scenario | Evidence |
|---|---|
| Mac keeps the agent connected | D: network, Rakazo and daemon restarts, one connection afterwards. C: he speaks while the daemon is away |
| Sign-in stays on the Mac | D: every answer, frame and log line searched for the session; file mode 0600, wider modes refused |
| Expired sign-in | D: no call to Rakazo after the refusal. C: session ended in Rakazo. L: words on the plate, history stays |
| Untested version | D: by revision and by build. L: named on his page |
| Agent in Sessions | L, S. No agent: S, unchanged. Older daemon: the `agent` field is absent, which the app treats the same way |
| One ongoing conversation | D, C: pages without gaps or repeats. J: gaps are read again. L: nothing moves while scrolled up |
| Send and follow a reply | D: answer lost after saving, stream broken mid-reply. C: same name twice. L: written offline, app recreated, sent once |
| Stop work | D: line survives a restart, not shown for a replaced run. C, L |
| Answer a question | D, C, L: buttons disabled afterwards |
| Approve one exact action | D: expired, changed, answered elsewhere, "always", wrong effect: nothing applied. C: Rakazo refuses another effect. L: changed after it was drawn |
| Unsupported content | D: rest of the message stays, unknown kinds. C: secret. L |
| Minimal agent screen | L: no model, context, tool or attachment control. S |
| Character shows status | J: pose and words per state. L. S: still poses with animations off; with them on, frames matched to the sheet: he waves once, then idles, and runs while working |
| Private artwork | D: only from the private folder. S: neutral icon. APK and diff searched for the artwork, the name and the address |
| Open the agent page | L: same positions and draft after going back |
| Page contents | D: unavailable rows. C: every row from real Rakazo. J, L |
| Unfolded layout | L: window resized both ways with a draft, a scrolled position and his page open. S |
| Agent needs the owner | D, J: once, unprompted also in the foreground. L: one notification, tap opens his chat. S: also while the app starts |
| Agent chat read state | D, C: cleared in Rakazo. L: a waiting card stays |
| Older app | D: `items` unchanged; build 71 reads only `items` |

Exact pixels: 281 to 302 opaque artwork points per screen compared with the capture, none different.

Other checks: `npm test` 143 pass, 1 fails without this change too ("project names", which reads this Mac's own Code folder); `:protocol:test`, `:remote-transport:test`, `:app:testDebugUnitTest`; 32 existing `ui.screens` instrumented tests; nested comments, Android API, translation and cold start guards; minified release build installed and started.
