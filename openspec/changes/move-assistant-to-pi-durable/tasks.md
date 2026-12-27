# Tasks

Each section ends with a point where stopping leaves nothing half done. Rakazo stays the owner's assistant until section 6.

## 1. The owner's decisions

- [ ] 1.1 Pots instead of finishing the comparison of Rakazo and Hermes. If yes, `add-agent-connectors` is no longer paused and `offer-hermes-agent` is dropped.
- [ ] 1.2 A VM of its own (D2), and a new private repository for the installation.
- [ ] 1.3 Which actions must be impossible without his yes, and for which instructions are enough (D6). Proposed: impossible for mail and payments, instructions for the rest.
- [ ] 1.4 Purchases stay in Rakazo for now, and his screen opens as a page (D9).

## 2. Prove it (throwaway bot, no accounts of the owner)

- [ ] 2.1 VM with a screen, firewall and private address; Pots pinned; his model signed in by the owner. Verify that the home network and the Mac are refused, that no public link can be made, and how much memory is left with a local model loaded.
- [ ] 2.2 Smallest channel folder. Verify a hard stop at each step in both directions (D4).
- [ ] 2.3 MCP service with `pi-feed`, as task 1.1 of `share-assistant-cores`, tried from Pots.
- [ ] 2.4 Stop patch. Verify with work in the main agent, in a helper and in a script.
- [ ] 2.5 Extension patch with a tiny Durable extension, then `pi-web-access` through the adapter on Pi 1.12.0. Verify search, reading a page, restart, and a broken extension.
- [ ] 2.6 Write down what was found, correct this plan, and ask the owner whether to go on. Stop if 2.1, 2.2 or 2.3 fails.

## 3. A usable assistant, on Pots' own chat page

- [ ] 3.1 Installation repository: VM, versions, patches, settings, start at login. Verify by building a second one from it.
- [ ] 3.2 Nightly encrypted backup, and one restored into a VM without a network.
- [ ] 3.3 Outbox and spaces over MCP (`share-assistant-cores` section 2).
- [ ] 3.4 Outbox sends (D6; change D8 of `share-assistant-cores` there first). Verify every scenario of "Mail needs the owner's yes" against a test mailbox, and that the assistant can read no credential that sends.
- [ ] 3.5 Tool policy patch. Verify that a held tool survives a restart, also when a helper or script called it.
- [ ] 3.6 Instructions, notes and tools (D10), with the starting routine off. The owner reads the new instructions before they are used.
- [ ] 3.7 The owner uses it for a week beside Rakazo, with one scheduled job moved over. Record misses, needless messages, take-overs, failures and cost per day.
- [ ] 3.8 The owner decides: keep, change or stop. If he stops, delete the VM and switch the job back on in Rakazo.

## 4. In Pi Studio

- [ ] 4.1 `add-agent-connectors` sections 1, 2 and 4, with what 2.2 showed about the contract. Its section 3 (Rakazo as a connector) as well, because the way back depends on it.
- [ ] 4.2 `packages/pi-agent-pots`: channel, connector, setup, fake Pots, tests for every scenario, conformance check.
- [ ] 4.3 `Space` and `HandOver` cards and the owner's answers in the agent's chat (`share-assistant-cores` 3.2, planned as a change of its own here).
- [ ] 4.4 Contract run against a real throwaway Pots.

## 5. Verification

- [ ] 5.1 Chat, cards, approvals, Stop, notifications, his page and switching both ways on the A35, compared with today's agent on the owner's theme, typeface and text size; run `node tools/check-ui-consistency.mjs`.
- [ ] 5.2 All checks and CI in both repositories; `openspec validate move-assistant-to-pi-durable --strict`.
- [ ] 5.3 Guide for updating on a copy, going back, restoring, adding an extension and removing everything.

## 6. Switch (each step after the owner's yes)

- [ ] 6.1 Daemon release, app build and connector for the owner.
- [ ] 6.2 Switch, then move the remaining scheduled jobs one at a time.
- [ ] 6.3 After 30 days he decides about Rakazo. It stays as long as purchases need it.
