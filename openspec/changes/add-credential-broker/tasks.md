Steps marked **Owner** need the owner or his permission. Collect all permissions before starting; a missing one stops only the tasks that name it.

## 1. Broker

- [ ] 1.1 Create `credential-broker/` (Node 24, own `package.json`, tests, type check) and add both to CI. Settings and state with permission checks, validation, reload that keeps the old settings on a mistake, and a loopback-only server (D1). Tests: shared-readable file, invalid settings, listening address.
- [ ] 1.2 1Password reader for listed item ids, and the `http` and `mcp` services with explicit operations, removal of keys from answers, refused redirects and limits (D2, D3). Test against fake Connect and fake services, including a service that repeats the key.
- [ ] 1.3 Permissions, requests bound to exact arguments, expiry, hourly limit, records without content, and the commands `check`, `doctor`, `grant`, `revoke`, `log` (D4, D7, D13). Test every scenario of "Kinds of permission", "Rules for each agent" and "Limited reading" with a fake clock.
- [ ] 1.4 **Owner**: create the read-only Connect token and a read-only Fastmail key in 1Password. Then list Fastmail's operations and read one message with that key, without printing content. Record the result in D3.
- [ ] 1.5 Installer for a versioned copy and a LaunchAgent, with rollback. **Owner**: permission to install and start it on this Mac. Verify from the worker (reachable), a sandbox and the tailnet address (both not reachable).

## 2. Inbox watch in the broker

- [ ] 2.1 New mail, checked and notify, with the stored position, one notice for each message, the daily limit and the one-hour alarm (D10). Tests: interrupted check, more than 25 messages, repeated notice, clock change, restart.

## 3. Rakazo

- [ ] 3.1 Forwarder without dependencies: tools for each agent from the broker, a wait of up to 4 minutes, and a clear answer for refused, waiting and unavailable (D8). Contract test against a disposable Rakazo 0.41.0 server.
- [ ] 3.2 On the disposable server, prove that an "always allow" rule covers the tools, that an agent with all built-in tools off still runs a routine, and that each agent sees only its own tools. Record the result in the design.
- [ ] 3.3 **Owner**: permission to change the Rakazo configuration and recreate `api` and `worker`. Back up the configuration, add the mount and the allowed command, and verify that the pocket wiki, the local model and the chat still work.
- [ ] 3.4 Create the inbox agent with its three tools and the 15-minute routine, and give its read permission on the Mac (D7). Verify with a message the owner sends himself: one notice is recorded, none on the second check. Send one that contains instructions and verify that nothing but a notice is possible.

## 4. Daemon

- [ ] 4.1 Relay to the broker, routes for requests, answers, permissions, enrolment and notices, and the `approvals` and `notices` fields (D12). Tests: broker missing, restarted and slow; two phones; an older app; no key or mail content in logs.

## 5. App

- [ ] 5.1 Signing key, enrolment and signature with the platform prompt (D5, D6). Unit tests share vectors with the broker. Instrumented tests on an emulator with a simulated fingerprint: approve, cancel, wrong finger, a newly added finger, no fingerprint.
- [ ] 5.2 Approval sheet drawn from the signed bytes, with the fact rows shared with the agent chat's approval. Tests: long mail, many recipients, markup in the text, expired while open, answered elsewhere, the process ended before answering.
- [ ] 5.3 "Agent access" in Settings: enrolled phone, permissions, revoke, last inbox check, broker unavailable.
- [ ] 5.4 Notifications and entries for approvals and notices, with private lock-screen text. Keep all of this out of cold start.
- [ ] 5.5 Chinese and English text. Compare the sheet with the agent chat's approval card and the settings section with "Notifications" in the owner's theme, typeface and text size, in light, dark, largest text, cover and unfolded. Run `node tools/check-ui-consistency.mjs`.

## 6. Main agent

- [ ] 6.1 Fastmail for the main agent: reading for 15 minutes, each write with approval (D4). End-to-end test on the disposable server with a fake mail service: approve, refuse, late approval, changed text after approval.
- [ ] 6.2 Add a second service of kind `http` by settings alone, against a test service, to prove "Adding a service".

## 7. Website logins

- [ ] 7.1 Provider side of `ecp1`: pairing, catalog, fill and code, replay protection, refusal after 8 seconds and one approval for each sign-in (D11). Run the published vectors and a contract test with the disposable Rakazo server and a local practice site.
- [ ] 7.2 **Owner**: choose the first login and allow `api` and `worker` to be recreated with the provider address. Pair, and verify one sign-in.

## 8. Delivery

- [ ] 8.1 Documentation: setup, adding a service, revoking, recovery, what a sandbox can still read, what to test before a Rakazo update.
- [ ] 8.2 Check every scenario in `specs/` and record the evidence. Run all project checks and `openspec validate add-credential-broker --strict`, push and verify CI.
- [ ] 8.3 **Owner**: permission to roll out the daemon, install the app on his phone and give the live main agent its Fastmail tools. He enrols the phone and approves one real mail read. Verify that a notice arrives while the phone is locked.
