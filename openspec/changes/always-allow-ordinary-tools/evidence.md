# Evidence

Collected 2026-12-25. **D**: `pi-remote-daemon/test/agent-link.test.ts`, 32 tests. **C**: contract suite against a disposable Rakazo 0.41.0, 18 tests. **J**: `AgentRulesTest`. **U**: `AgentStandingTest` on the Galaxy A35. **L**: `AgentLiveTest` on the A35 through a real daemon and a stand-in Rakazo.

| Scenario | Evidence |
|---|---|
| Ordinary tool | C: "always" for a tool is recorded and Rakazo lists the rule. L: tapped, applied as `always`, the card says so. U: words for tool and site, and where to undo it |
| Payment | C: a real paid request has no standing answer, and "always" is refused and makes no rule. D: receipt, paid site, tool names that pay, several tools, a message to send, email recipients, unknown words. U: two buttons only |
| Changed meanwhile | D: "always" for an action that changed is refused and the new card is shown |
| Older app or daemon | J: no `standing` means no button; a scope the app does not know is not offered |

Looked at in light, dark and at text size 1.6, beside Refuse, on the default theme.

Not from this change: the daemon test "project names and pi-chat detection" (pia-svi), and `AgentLiveTest#withoutNetwork_…`, which fails the same on build 87 because the A35 opens Developer options when Wi-Fi goes off.

CI run 51890746875 for `c7357864`: all jobs passed.
