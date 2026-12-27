## Context

Read on 26 December 2026 in the source of Pots 0.9.13 (which uses Pi 1.12.0), Rakazo 0.41.0 and the owner's packages. Not run.

| | Found in Pots | Means |
|---|---|---|
| Built-in chat (`terminal`) | a file of records, each with an id, in a folder that a setting names; read again from the start after a restart | another program can write to it and read from it, without a change to Pots |
| Events coming in | stored under the record's id | a record that is read again does not run twice |
| At work or not | written beside the chat file, and in the status on the local control socket | the app can show it |
| Messages going out | each has a send id; an unclear one is looked up, not repeated | an answer is not shown twice |
| MCP | Pi's own client, by command or address | the packages can be offered without a patch |
| Tool approvals | the engine option `toolPolicy` exists; the `pots` program never sets it | nothing asks the owner except the agent's own judgment |
| Stop | helpers can be stopped by command. The main agent is stopped by telling it; by its documentation a message reaches it soon, because its own commands move to the background after about 10 seconds. The author does not plan an interrupt (their issue 218) | Stop is a message plus stopping the helpers (D7) |
| Extensions | the list of Durable extensions is fixed in code; from Pi extensions it takes only model providers | the owner's tools come over MCP |
| Text while it is written | messages arrive whole | the app shows that he works, not the growing text |
| Several bots, one screen | kept apart only on Linux | a reason for a Linux VM |
| Public links | without a set address, pages for the owner go through a public tunnel | must be set before first use (D2) |

## Decisions

### D1. Pots, not an assistant of our own on the bare engine
Schedules, memory, helpers, the screen and crash recovery around them are most of an assistant, and they exist and are tested there. The cost: one main author and an engine marked experimental. D3 keeps our part small enough to move.

### D2. A Linux VM of its own
Its shell and browser stay away from the Mac's files and the home network, and it has a screen nobody else uses. As with Rakazo, firewall rules in the VM block the home network and the Mac, except for the few ports it needs. Pages for the owner use an address on his private network, set before the bot first starts, so no public tunnel is opened. The VM is on the fast drive, never on the internal one.

### D3. Pots stays unmodified
Everything of ours is outside it, in two parts:

1. **A bridge** beside Pots in the VM, for the chat (D4).
2. **The MCP service** on the Mac, which knows nothing about Pots.

Pots is installed and updated with its own commands, to an exact version. The bridge depends on the form of the chat file, which is Pots' own and may change; the bridge therefore checks the version and refuses one it was not tested with.

### D4. The connector
`packages/pi-agent-pots` has two halves that share one small protocol: the bridge in the VM, and the connector the daemon runs. They talk over a port that only the Mac can reach, with a token.

The bridge adds the owner's message to the file of Pots' built-in chat, with an id made from the phone's message id. It first looks whether that id is there. Pots stores it under the same id, so neither a repeat by the phone nor a restart runs it twice. What the assistant sends appears in the same file. After a break the connector asks for everything since the last known record. Pots' own chat page shows the same conversation and stays usable.

| Contract of `add-agent-connectors` | From Pots |
|---|---|
| `state`, `older` | the file of the built-in chat |
| `live` | whether he works; no growing text |
| `send` | a record with the phone's message id |
| `answer` | the owner's answer as a message that names the question |
| `stop` | a message that asks him to stop, and stopping his helpers by command |
| `instructions` | the bot's `AGENTS.md`, only the part between Pi Studio's marks |
| `checkIns`, `work`, `notes` | routines, helpers, memory files; read only |
| `clear`, `computer` | not offered |

The protocol is not tied to the phone or to one bot. That is all this change does for a later desktop app or more assistants.

### D5. The owner's five packages
| Package | Way |
|---|---|
| `pi-spaces`, `pi-outbox`, `pi-feed` | MCP, as `share-assistant-cores` plans |
| `pi-routines` | not moved; Pots' routines run with no chat open |
| `pi-activity` | not moved; Pots keeps its own record |

A second, Durable-only entry for each package was considered. It would need a changed Pots for something MCP already does, and a third entry to keep equal.

An approval survives a crash because it is a stored fact about one draft, not a tool that waits.

### D6. Asking first is enforced where the act happens
Pots by itself asks only when the model decides to. A rule on its shell would not help, because one command can do anything. So the ability is taken away instead:

- The mail connection given to the assistant can read and draft, not send.
- The outbox service on the Mac holds the only sending credential, and sends the approved text to the approved people. It notes the attempt before it sends. After a crash in between it says "not known whether it was sent" and never repeats it by itself.
- No credential that can send in the owner's name may be readable by the assistant, also not through its password tool. This is checked before the trial.
- Payment tools are not connected at all.

What stays a matter of instructions: what he does on websites in his own browser, such as booking or cancelling. He is told to stop before the last step. The owner has to know this difference; it is one of the decisions in section 1.

### D7. Options that would change Pots
None is part of this change. Each needs a real need, shown in use, and the owner's yes.

| Option | What it would bring | Until then |
|---|---|---|
| Hard stop | ends the main agent's work even when it does not listen | the message and the stopped helpers; mail and payments are out of its reach anyway (D6) |
| Extension list | extensions for Pi Durable, and ordinary Pi extensions through the third-party `@elflodge/pi-durable-extension-adapter` (made against Pi 1.6.1; Pots uses 1.12.0) | MCP servers, skills, and an MCP entry for a package of our own |
| Holding a tool | an extension refuses a tool or waits for the owner, also in helpers | the ability is not given in the first place (D6) |

They would be kept as patch files against one version, and Pots' own updater could then no longer be used.

### D8. Judge the assistant before building for the phone
Pots has its own chat page. The owner uses that during the trial. The connector, the daemon and the app are only built if he wants to keep the assistant. This puts the largest piece of work behind the cheapest answer.

### D9. His screen opens as a page
When he needs the owner at his screen, he sends a link that opens Pots' own page on the private network, with mouse and keyboard, once and for a limited time. The live view in the chat is partly built around Rakazo's page (`add-agent-connectors` D15) and is a later change.

### D10. What moves over
| | How |
|---|---|
| Instructions | rewritten for Pots: lines about Rakazo's tools go, the owner's rules stay word for word |
| Text about cards | written by Pi Studio, as today; during the trial it is left out |
| Notes | the same read-only notes tool; what he learns goes into Pots' memory |
| Password tool | the same, read only, after the check in D6 |
| Character and artwork | already kept by the daemon |
| Scheduled work | created again by hand, one at a time, and switched off in Rakazo at the same moment |
| Old conversation | not moved |

Pots starts with a routine of its own that looks for things to tell the owner five times a day. It is off until his hours and rules for unasked messages are in place.

### D11. Switching and going back
`add-agent-connectors` keeps each service's setup, so switching back is one command. Rakazo keeps running for 30 days after the switch, without scheduled work. Two services never do the same job at once.

### D12. Updates and backup
A new version of Pots is tried on a copy of the VM with the full test list first. Every night the bot's database, memory and settings are saved encrypted, taken so that a running database is not cut. A backup counts only after one was restored.

## Component inventory

No new visible element. The service's name and the rows come from `add-agent-connectors`. The link to his screen is an ordinary link in a message.

## To settle first (section 2)

Against a throwaway bot, never the owner's data:

1. Messages through the bridge survive a hard stop at every step, in both directions, without loss or repetition.
2. The MCP service is reachable from the VM and nothing else on the Mac or home network is.
3. A draft approved while the assistant is off is sent exactly once.
4. How soon and how reliably the assistant stops when told to, in the middle of different kinds of work.

If 1, 2 or 3 fails, stop and return to the owner. The result of 4 goes to him with numbers; he decides whether it is good enough.

## Risks

- **Pi Durable changes without notice.** Pots is pinned, updates are tried on a copy, and D3 keeps our code outside it.
- **Pots depends on one person.** The licence allows keeping the pinned version going. Data is in SQLite and plain files.
- **The chat file is not a promised interface.** Pots may change its form in any version. The bridge refuses an untested version, and the test of 2.2 runs on every update.
- **Stop depends on the assistant listening.** It is weakest exactly when he is confused. What he can't be allowed to do is therefore out of his reach (D6), not left to Stop.
- **Cost.** An always-on assistant thinks more often than one that is asked. The trial measures it per day before scheduled work grows.
- **Memory on the Mac.** One more VM beside those running. Task 2.1 measures it with a local model loaded.

## Where it lives

This change is the only plan for the connector, the bridge and the move. MCP tools are planned in `share-assistant-cores`, the contract in `add-agent-connectors`. This repository is public: addresses, accounts and names of stored credentials belong in the private installation repository.
