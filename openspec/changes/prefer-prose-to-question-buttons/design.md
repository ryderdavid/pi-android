## Approach
For ordinary composer messages, snapshot the current Pi session and pending ui.select question before delivery. Queue the owner's text as a normal message before releasing that same dialog as cancelled. Never submit the text as an option or a permission. Exclude protected blocked kinds, computer help, commands, card events, and ambiguous simultaneous prompts. Reject stale taps against the released dialog; do not drop a correction if a tap already won. Keep explicit private field routing and retries unchanged.

Teach agent and coding card prompts to use prose as the controlling answer, including corrections and conditions. A question about an option is not consent. Do not claim reversal of completed actions. Verify Rakazo's existing typed route separately.

## Component inventory
No visual changes. Reuse AgentStore, AgentRules, existing card states and composer.

## Risks
A tool may already have acted before a correction arrives. Report that distinction. Protect against a new dialog appearing during delivery by matching session and dialog id.
