# Evidence

Collected 2026-12-24. **D**: `pi-remote-daemon/test/agent-link.test.ts`. **C**: `contract/rakazo.contract.ts`, 13 tests on a disposable Rakazo 0.41.0. **J**: `AgentRulesTest`. **L**: `AgentLiveTest`, 12 tests with real taps on an Android 16 emulator against the lab.

| Scenario | Evidence |
|---|---|
| Instructions without the cards | D, C: added once after the owner's text, not again after a restart |
| Edited at the same time | D: refused write changes nothing. Rakazo compares `expectedInstructions` |
| A reply with a card | J: split at the cards. D: preview and attention hold words only. L, with screenshots |
| Answered card | D, C: sent twice, saved once. L: receipt, still answered after the activity is recreated, "Change" replaces it |
| A card that cannot be drawn | L: nothing sent by itself; "Try again" asks him once, and the request is not shown |
| Permission stays with Rakazo | D: `Confirm` is not in the text, and the rule is |

The main chat's `ProgressReportLiveTest` passes with the changed surface store.

Not shown by these: how well the real agent chooses and writes cards. That is seen only once he has the instructions.
