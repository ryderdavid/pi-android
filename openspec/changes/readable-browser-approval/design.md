## Context

Read in Rakazo 0.41.0: `browser_act` has no wording of its own, so its card is the generic one: an optional line with the checker's reason, then `Actions: ` and the JSON. Rakazo cuts the detail at 4000 characters and writes hidden characters as `\u{...}`; both make the JSON invalid.

The checker is the local Qwen model. It answers in 6 to 8 seconds; the one in the report was still reasoning after 10, Rakazo's default limit. The maximum is 30.

## Decisions

- **D1 In the daemon.** Rakazo's formats belong in `rakazo.ts`. The steps become the facts the app already draws, so older apps profit too.
- **D2 All or nothing.** Every step must have a known kind, only known keys and the right types. Otherwise the whole detail stays raw. Nothing the owner approves may be left out.
- **D3 Unnamed controls.** A step names its control only by number. The card says "a control on his screen (e6)" and does not guess.
- **D4 The checker's reason.** Its fixed failure lines become one plain sentence below the steps, for every tool. A real reason is kept word for word.
- **D5 The answer is unchanged.** Effect id, answers and the standing answer are computed from Rakazo's block as before.

## Component inventory

| Element | Built from |
|---|---|
| Steps | the facts rows of `ApprovalCard` |
| Why he asks | the body of `ApprovalCard`, below its `PiDivider` |
