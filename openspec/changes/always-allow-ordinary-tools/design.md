## Context

Replaces C3 of `add-agent-chat`. Read in Rakazo 0.41.0: its purchase, saved-card, login and phone cards have only `allow` and `deny`. A paid web request (`paid_request`) does offer `always`, for the site it pays. A connected app's tool that pays looks like any other tool.

## Decisions

- **D1 Known answers only.** The daemon reduces Rakazo's `always` to `standing {scope: tool | tools | site, site?}` by its exact label. Any other label, and any card with a receipt, a message to send or email recipients, has none.
- **D2 A site only for reading it.** Rakazo marks a web fetch with `anySite`; a paid request has a site without that mark. So `site` needs the mark. `always_any_site` is never offered.
- **D3 Tools that say they pay.** If the tool's name contains a word such as pay, purchase, buy, order, checkout, charge or transfer, there is no standing answer. For several tools the whole card is searched. This hides a few harmless ones, which is the safe side.
- **D4 The limit of D3.** A connected app's tool that pays under a neutral name cannot be recognised. Rakazo does not know either.
- **D5 The daemon decides.** `always` is accepted only while the card waits and has `standing`, with the same action id. The phone cannot widen anything.
- **D6 What was given comes from Rakazo.** The card says "always allowed" only if Rakazo recorded `always`; it can record a single `allow` instead.

## Component inventory

| Element | Built from |
|---|---|
| "Always allow this tool" | `PiSecondaryButton` with `controlFill()`, as Refuse, across the card below the two buttons |
| What is always allowed, and where to undo it | the state line and caption that `ApprovalCard` already uses |
