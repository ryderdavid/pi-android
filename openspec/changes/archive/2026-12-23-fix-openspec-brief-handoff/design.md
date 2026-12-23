## Context

Pi Studio silently discards complete approved plans when repository identifiers, change names or brief fields fail validation. Owners receive quoted conversation excerpts instead of substantive planning artifacts and must discover and correct the omission themselves.

### How it works today

1. The phone parses the brief for display. `StudioControlJson.suggestChange` cuts the change name with `take(48)`. The repository is matched by folder name only.
2. `POST control/handoff/preview` carries the source session, the repository and the change name. It says nothing about which card was tapped.
3. The daemon's `draftSpec` reads the newest assistant reply. It returns `undefined` for every problem alike: no card, two cards, bad JSON, one field too long, `brief.repo !== targetRepo`, or `brief.change !== branchOrWorktree`.
4. `undefined` means a proposal made of quoted excerpts.

A 49-character name therefore always fails step 3, because the phone has already cut it. An absolute repository path fails it on its own too.

The daemon's name rule (`^[a-z][a-z0-9-]{1,47}$`) also admits `a--b` and `abc-`, which OpenSpec refuses.

## Goals / Non-Goals

Goals: keep the approved plan, say what is wrong with it, and only call a change ready when OpenSpec agrees.

Non-goals: longer change names, editing a brief on the phone, starting implementation, and any change to the continue flow.

## Decisions

- **D1 One name rule.** `^[a-z][a-z0-9]*(-[a-z0-9]+)*$`, 2 to 48 characters: OpenSpec's grammar plus the existing limit. A shared table of cases (`pi-remote-daemon/test/fixtures/handoff-contract.json`) is read by the daemon and Android tests. Identifiers of worktrees that already exist keep the old, looser rule so nothing becomes unreachable.
- **D2 Repositories.** Resolve repository paths only against authorized repository identities. Never accept arbitrary filesystem paths as destinations. The daemon compares the brief's value with the names, paths and former paths (`aliases`) of the folders it already lists. The phone uses the same rule to preselect; the daemon decides.
- **D3 Which brief.** The phone sends `briefFingerprint`: SHA-256 of the card's text with each line trimmed and empty lines dropped. JSON strings cannot span lines, so this ignores Markdown indentation and nothing else. Transcript row keys exist only on the phone, so the fingerprint is what locates the assistant message. The conversation hash then binds that message until confirmation. Identical copies of a card are the same plan.
- **D4 Superseded.** A later assistant brief with the same change name or title replaces the selected one. A later brief for something else does not.
- **D5 Corrections.** The preview returns `corrections: [{field, from, to, accept}]`. A path that resolves to the chosen repository is only disclosed (`accept: false`). A different repository or change name needs acceptance, and the confirmation must repeat the accepted values in `accepted`. Otherwise the daemon answers 428 and drops the preview.
- **D6 Diagnostics.** `diagnostics: [{code, field, limit?}]`. Codes: `not_found`, `superseded`, `malformed`, `too_large`, `missing`, `empty`, `too_long`, `too_many`, `wrong_type`, `unsafe_text`, `duplicate`, `invalid_name`. All problems are reported together. The phone words them in both languages.
- **D7 Blocked means nothing to confirm.** A blocked preview has `planning: "blocked"` and no nonce. The excerpt fallback is removed rather than kept behind a switch: it never held the plan, and asking Pi to complete the brief gives a better result. The phone puts that request in the composer, unsent.
- **D8 Artifacts.** Two optional brief fields are added: `exclusions` (list) and `requirements[].capability` (kebab-case). Requirements are grouped by capability, one spec file each. Whether a capability is new or modified is read from `openspec/specs` at the base commit. Missing optional facts are stated as missing, never invented. The preview returns `artifacts: [{path, body}]`, the exact text that will be written.
- **D9 Readiness.** After writing, the daemon runs its bundled CLI: `validate --strict --json`, then `instructions apply --json`. The result is `readiness: {state: "ready" | "blocked", diagnostics}`. A blocked result does not undo the setup, because the owner needs the files to fix them. The phone stays on the sheet, shows the problems, and offers to open the project with a repair draft.
- **D10 Mixed versions.** The daemon advertises `capabilities.brief: 1`. A new phone does not send new-change requests without it. A request without a fingerprint (older phone) is served only when the newest reply holds exactly one complete, matching brief; anything else is 400. That is the one place where the older wording, "Check the project and the change name", is close to the truth.
- **D11 Unchanged.** Freshness checks, single-use confirmation, compensation after a failed setup, worktree isolation and the review task blocking implementation stay as they are.

## Risks / Trade-offs

- An incomplete brief can no longer be set up at all. The preview says which fields to fix and drafts the request.
- A brief containing angle brackets is still refused, now by field name.

## Verification

- Daemon: contract table, a sanitized copy of the original 49-character brief, an independent offline-reading-history brief, every diagnostic code, stale, superseded, expired and repeated confirmations, and readiness against a fake OpenSpec command as well as the real one.
- Android: contract table, fingerprint, preview and result parsing, wording for every code, and the drafts.
- On the Galaxy A35: the setup sheet end to end against the lab daemon (`idea-lab.ts`), which uses a scripted model and no paid provider.
