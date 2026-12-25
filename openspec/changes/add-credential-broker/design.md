## Context

Checked on 25 December 2026 against the running system and the source of Rakazo 0.41.0:

| Fact | How it was checked |
|---|---|
| Rakazo's `worker` reaches a port that listens only on the Mac's loopback, through `host.lima.internal` | HTTP 200 from Connect's heartbeat |
| Agent sandboxes cannot reach private addresses, `192.168.0.0/16` included | firewall rules in the VM; a request to the Mac's tailnet address timed out |
| Rakazo's own request tool refuses private addresses unless `MCP_ALLOW_PRIVATE_ENDPOINT` is on, and shows the agent the answer | source |
| A local (stdio) tool runs in the worker, is limited to an exact list of commands, and is assigned to each agent by name | source and database; the pocket wiki runs this way |
| Built-in tools can be switched off for each agent | source and database |
| Only runs started by a webhook have extra approval rules; scheduled runs do not | source |
| The credential-provider connection covers website logins only, waits 10 seconds and has published test vectors | source and its documentation |
| Fastmail's hosted service answers with a key held in 1Password | tool list read live |
| The phone app already mirrors one Rakazo agent and raises notifications over a connection its foreground service keeps up | source |

The connection between app and Mac has no push service. Notifications can be late while the phone is idle, and none arrive if Android has ended the app.

## Goals / Non-Goals

Goals: 1Password stays the one place for keys; no agent sees a key; the owner's fingerprint is required where it matters and nowhere else; inbox checks need no phone; Rakazo can be updated normally.

Non-goals: protection from a program that already runs as the owner on the Mac. It can read the Connect token file. The broker protects against agents in the Rakazo VM and against a tricked agent.

## Decisions

### D1. A separate service in this repository
`credential-broker/` has its own package, tests and LaunchAgent. It is not part of the daemon, because several daemon releases run side by side during a rollout and only one process may own permissions. It is installed as a versioned copy under `~/.local/share/credential-broker`, with settings and state in `~/.config/credential-broker` (0700, files 0600). Broken or shared-readable settings stop it from starting.

It listens on loopback only, on a port that is free at installation. There is no Tailscale route. Three separate surfaces each need their own credential: agents, the credential-provider protocol, and the daemon.

### D2. The broker makes the request
An agent names a service and an operation. The broker checks the rules, reads the key, calls the service and returns the answer. A key never leaves the broker, and any copy of it in an answer or an error is removed. Redirects are refused, an answer is limited to 1 MB and a request to 30 seconds.

Two kinds of service cover what is needed:
- `mcp`: a hosted tool server with an explicit list of operations. Fastmail is the first.
- `http`: an HTTPS origin with allowed methods and paths and one header for the key.

Each operation is listed by name as `read` or `write`. What the service says about itself is not trusted: Fastmail marks `create_download_url` as read-only although it hands out a link to the content, so it is not listed. An unlisted or new operation is refused.

Alternative: give the agent the key for a short time. Rejected, because a key once seen can be copied anywhere.

### D3. Its own read-only Connect token
The broker uses a new Connect token that can only read the existing agent vault. Items are named one by one in the settings by id, so other items in that vault stay out of reach and nothing has to be moved to a new vault. The key is read for each request and not kept.

Fastmail gets two items: a read-only key for `read` operations and the existing key for `write`. Task 1.4 proves that the hosted service accepts a read-only key. If it does not, both use the existing key, the list of operations is the only limit, and this section is updated.

### D4. Three kinds of permission
| Kind | Lasts | For |
|---|---|---|
| Standing | until revoked | `read` operations only |
| Window | 15 minutes | `read` operations only |
| Once | one use, within 10 minutes of approval | everything else |

A permission names one agent and one service. The broker refuses to store a standing or window permission for a `write` operation or a login. "Once" is bound to the exact arguments: a changed recipient or text is a new request.

Starting values: the inbox agent has a standing permission to read mail; the main agent asks for a window to read mail and calendar and asks every time to write. The main agent has a browser and a shell, so its access to mail should be short. Reading is limited to 120 operations an hour for each agent and service.

### D5. What the fingerprint proves
The phone makes an EC P-256 key in Android's hardware-backed keystore, in StrongBox if there is one. Every use needs a strong biometric, and enrolling a new finger invalidates the key. The prompt is the platform `BiometricPrompt` with the signature as its crypto object, so no library and no change of activity class are needed. It needs Android 11; an older phone is told so.

The broker sends the request as bytes. The phone draws the sheet from those bytes and signs `credential-approval-v1`, the chosen kind and their SHA-256. The broker verifies this against the bytes it kept, which carry a random id and an expiry. The daemon only relays: it can hold back an approval but cannot make one. Refusing and revoking need no fingerprint.

Permissions are stored together with the signed approval and checked again when loaded, so editing the state file does not create one.

### D6. Enrolling a phone
The phone sends its public key and shows a short code. On the Mac, `broker phone add` lists the waiting key with the same code and asks for confirmation. An unconfirmed key expires after 10 minutes and can approve nothing.

### D7. One exception: read access given on the Mac
`broker grant` gives a standing `read` permission from the Mac's command line. Inbox checks can then start before the phone part is ready. It is marked "given on the Mac" in the app and can be revoked there. It cannot give `write` or logins.

### D8. The forwarder in Rakazo
A script without dependencies runs as a stdio tool in the worker, like the pocket wiki. It passes calls to the broker with the agent's own token, which Rakazo keeps in the tool's settings. Each agent has its own entry and token, so the broker knows who asks. It carries no other secret.

A call that needs approval waits up to 4 minutes. After that it answers that the approval is still open; a repeat of the same call uses the approval once it is given. Rakazo's own approval is set to allow these tools, so the owner is asked once, not twice.

`MCP_ALLOW_PRIVATE_ENDPOINT` stays off and the sandbox firewall is not changed.

### D9. Local tools beside the credential provider
Rakazo's documentation advises against local tools on an installation that uses a credential provider, because a local tool could read the pairing key in the worker. Here the allowed commands are exactly two scripts of our own on a read-only mount. A stolen pairing key could ask for a login in Rakazo's name but still needs the owner's fingerprint. No other local tool may be added; the broker's `doctor` command reports one.

### D10. The inbox agent
A second Rakazo agent with every built-in tool switched off and only three tools: read new mail, mark mail as checked, notify the owner. Mail can contain instructions meant for the agent. With no web, shell, other keys or way to write, the worst result is a wrong or missing notice.

- *New mail* returns inbox messages since the last completed check, at most 25, oldest first, with text shortened. The first check starts at the time of setup.
- *Checked* moves that point forward. If a run dies before it, the same mail comes again.
- *Notify* takes the message id, a title and a line of text. The broker accepts one notice for each message, so repeated mail does not notify twice, at most 20 a day. Text is plain, shortened, and links are not tappable.

The routine runs every 15 minutes on the Mac's local model. The interval is a Rakazo setting. If no check completes for an hour, the broker itself sends one notice.

Notices go from the broker to the app, not through Rakazo's chat: the app mirrors one Rakazo agent, and the notice must not depend on it.

### D11. Website logins
The broker implements the provider side of `ecp1` as documented for 0.41.0 and is tested with its published vectors. The catalog lists only items in the settings and contains titles, sites and field names. A fill or a code always needs a fingerprint.

Rakazo waits 10 seconds. The broker answers "not available" after 8 and keeps the request open. A repeat within 10 minutes of the approval succeeds. The password and the one-time code of one sign-in share one approval: same agent, item, site and run, within 5 minutes.

A value typed in the agent's browser can be read by a program in that sandbox. This is a property of Rakazo and is stated in the documentation. Saving new logins is not offered.

### D12. Relay and attention
The daemon opens one connection to the broker and forwards open requests, notices and permissions to paired phones, and answers back. The attention message gets the fields `approvals` and `notices` beside `items`, as `agent` was added earlier; older apps ignore them. With an older daemon or no broker, the app shows none of this.

An approval request raises the existing "Needs you" channel, a notice the same. On the lock screen both say only that something waits. Tapping an approval opens the sheet. A request answered on one phone disappears from the others. An open request expires after 30 minutes.

### D13. Records
The broker logs time, agent, service, operation, decision and result for 90 days. It does not log arguments, answers, mail or keys.

## Component inventory

| Element | Built from |
|---|---|
| Approval sheet | `PiSheet`, `PiSheetChrome`; facts laid out as in the agent chat's `ApprovalCard`, whose fact rows are extracted to `ui/components` and shared |
| Approve, Refuse | `PiPrimaryButton` and `PiSecondaryButton` in `PiSheetActionBar` |
| Choice between 15 minutes and until revoked | `PiSegmentedControl` |
| Fingerprint prompt | Android's own |
| "Agent access" in Settings | `PiSettingsSectionHeader`, `PiCardGroup`, `PiSettingsEntryRow` |
| Permission details and Revoke | `PiSheet`, `PiDialog` for confirmation |
| Notice in Sessions | the attention row in `SessionsAttentionUi` |
| Error lines | `PiNoticeBar` |

## Risks / Trade-offs

- [The broker is down] Agents get "not available" and keep working otherwise. launchd restarts it; the app shows that agent access is unavailable.
- [1Password Connect is stopped] The same answer, and one notice if inbox checks stop for an hour.
- [Android ended the app] The request waits 30 minutes and is there when the app opens. Settings already offers unrestricted background use.
- [The local model misses important mail] Notices are a help, not a guarantee. The settings page shows the last completed check.
- [A tricked main agent within its 15 minutes] It can read mail and has web access. The window, the hourly limit and the log bound this; they do not remove it.
- [Rakazo changes `ecp1` or its tool settings] Forwarder and provider have contract tests against a disposable Rakazo server, to run before an update.

## Migration Plan

1. Install the broker with Fastmail reading and give the inbox agent its permission on the Mac.
2. Add forwarder and inbox agent to Rakazo.
3. Roll out the daemon, install the app, enrol the phone.
4. Give the main agent its Fastmail tools, then website logins.

Each step can be undone alone: remove the tool or the environment variable from Rakazo and recreate `api` and `worker`; stop the LaunchAgent; revoke the Connect token. The existing Connect token and its users are not touched.

## Open Questions

- Does Fastmail's hosted service accept a read-only key? Task 1.4, with the fallback in D3.
- Does Rakazo's "always allow" rule cover a named local tool? Task 3.2. If not, `write` operations ask twice, which is accepted and documented.
