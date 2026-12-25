## Why

The owner keeps his keys in 1Password and uses several agents. His Rakazo agent cannot use them: its sandbox may not reach the Mac, and its request tool refuses private addresses. The only way today is to paste each key into Rakazo as well. He also wants an agent that watches his inbox by itself, and a fingerprint check on the phone before anything riskier, without forking Rakazo.

## What Changes

- **A credential broker on the Mac.** It reads keys from 1Password Connect, makes the request itself and returns the answer. No agent receives a key. Adding a service means one 1Password item and one entry in the broker's settings.
- **Rules for each agent and service.** Reading can be allowed until revoked. Other access lasts 15 minutes or asks every time. Sending, deleting and signing in always ask.
- **Fingerprint approval in Pi Studio.** A request shows exactly what will happen, and Android's own fingerprint prompt signs the answer. The Mac checks the signature. No web page is involved.
- **An inbox agent.** A second Rakazo agent checks mail on a schedule, can only read mail and notify, and works while the phone sleeps.
- **Website logins.** Rakazo's supported credential-provider connection offers chosen 1Password logins, each with a fingerprint.
- **A list of what is allowed** in Settings, with last use and Revoke.

## Capabilities

### New Capabilities

- `credential-broker`: which agent may do what with which service, and how keys stay on the Mac.
- `credential-approvals`: fingerprint approval on the phone, enrolment, and standing permissions.
- `inbox-watch`: scheduled mail checks and their notices.
- `agent-website-logins`: 1Password logins for the Rakazo agent's browser.

### Modified Capabilities

- `chat-attention`: approvals and inbox notices use the existing notifications.

## Out of Scope

- A fork of or patch to Rakazo, and moving the agent from Rakazo to Pi. The broker works for either.
- Filing, labelling or answering mail by the inbox agent.
- Moving other clients of 1Password Connect (Claude Code, the daemon's own mail search) to the broker. They keep working and do not ask for a fingerprint.
- Card data, passkeys and purchases.
- A push service. Alerts need the app's existing background connection.

## Impact

- New `credential-broker/`: a Node service with its own LaunchAgent, a command line, and a small forwarder that runs in Rakazo.
- `pi-remote-daemon`: a relay between the broker and the phone, and two fields in the attention message. Needs a daemon rollout.
- App: approval sheet, settings section, signing key, notifications. Needs an app build. No new library.
- Rakazo configuration outside this repository: one read-only mount, one more allowed command, one environment variable, a second agent and its routine. `api` and `worker` are recreated twice.
- Private settings, keys, names and addresses stay in owner-only files on the Mac, because this repository is public.
