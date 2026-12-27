## Context

Read on 26 December 2026 in the source of Pots 0.9.13 (which uses Pi 1.12.0), Rakazo 0.41.0 and the owner's packages. Not run.

| | Found in Pots | Means |
|---|---|---|
| Chat channels | loaded from a folder named after the type, `channels/<type>/index.js` | our channel can be added as a folder, without changing a file |
| Events coming in | stored under the channel's own event id | one message of the owner can be kept from running twice |
| Messages going out | each has a send id; an unclear one is looked up, not repeated | an answer is not shown twice |
| MCP | Pi's own client, by command or address | the packages can be offered without a patch |
| Tool approvals | the engine option `toolPolicy` exists; the `pots` program never sets it | nothing asks the owner except the agent's own judgment |
| Stop | helpers can be stopped, the main agent's current work cannot | the Stop button needs a patch |
| Extensions | the list of Durable extensions is fixed in code; from Pi extensions it takes only model providers | needs a patch |
| Text while it is written | messages arrive whole | the app shows that he works, not the growing text |
| Several bots, one screen | kept apart only on Linux | a reason for a Linux VM |
| Public links | without a set address, pages for the owner go through a public tunnel | must be set before first use (D2) |

## Decisions

### D1. Pots, not an assistant of our own on the bare engine
Schedules, memory, helpers, the screen and crash recovery around them are most of an assistant, and they exist and are tested there. The cost: one main author and an engine marked experimental. D3 keeps our part small enough to move.

### D2. A Linux VM of its own
Its shell and browser stay away from the Mac's files and the home network, and it has a screen nobody else uses. As with Rakazo, firewall rules in the VM block the home network and the Mac, except for the few ports it needs. Pages for the owner use an address on his private network, set before the bot first starts, so no public tunnel is opened. The VM is on the fast drive, never on the internal one.

### D3. Our code stays outside Pots
Three separate layers, so an update of Pots touches only thin code:

1. **Channel folder** `pi-studio`, added beside the installed ones.
2. **MCP service** on the Mac, which knows nothing about Pots.
3. **Patches** (D7), kept as patch files against one pinned version. Pots' own updater is not used, since it would drop the first and third.

### D4. The connector
`packages/pi-agent-pots` has two halves that share one small protocol: the channel in the VM, and the connector the daemon runs. They talk over a port that only the Mac can reach, with a token. The channel keeps each message of the owner until Pots has stored it, under the phone's message id. After a break the connector asks for everything since the last known message.

| Contract of `add-agent-connectors` | From Pots |
|---|---|
| `state`, `older` | the channel's own log of the chat |
| `live` | whether he works; no growing text |
| `send` | channel event with the phone's message id |
| `answer` | the owner's answer as a message that names the question |
| `stop` | the patched stop, and stopping his helpers |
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

A second, Durable-only entry for each package was considered. It would need the patches of D7 for something MCP already does, and a third entry to keep equal.

An approval survives a crash because it is a stored fact about one draft, not a tool that waits.

### D6. Asking first is enforced where the act happens
Pots by itself asks only when the model decides to. A rule on its shell would not help either, because one command can do anything. So the ability is taken away instead:

- The mail connection given to the assistant can read and draft, not send.
- The outbox service on the Mac holds the only sending credential, and sends the approved text to the approved people. It notes the attempt before it sends. After a crash in between it says "not known whether it was sent" and never repeats it by itself.
- No credential that can send in the owner's name may be readable by the assistant, also not through its password tool. This is checked before the trial.
- Payment tools are not connected at all.

What stays a matter of instructions: what he does on websites in his own browser, such as booking or cancelling. He is told to stop before the last step. The owner has to know this difference; it is one of the decisions in section 1.

### D7. The patches
Three, each on its own and each with a test:

1. **Stop** the main agent's current work, through Pots' existing local control socket.
2. **Extensions**: a list in the installation's settings. Entries written for Pi Durable join the engine's registry. Ordinary Pi extensions go through `@elflodge/pi-durable-extension-adapter`, attached to the main conversation.
3. **Tool policy**: an extension may set the engine's `beforeTool`, so a chosen tool can be refused or held for the owner.

Nothing is loaded that is not in the list with an exact version. An extension that fails to load is reported and left out; the assistant starts without it.

Limits of the adapter, from its own documentation: dialogs, commands and widgets do nothing; extensions that start Pi processes of their own do not work; a tool cut off by a crash is not run again. Its published version was made against Pi 1.6.1, while Pots uses 1.12.0. Task 2.5 finds out whether that works.

`pi-web-access` is the first one, because it is useful and the adapter's author tested it. If the adapter fails, extensions written for Pi Durable still load, and the web is reached through MCP and the browser.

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

1. The channel folder loads and both directions survive a hard stop at every step, without loss or repetition.
2. The MCP service is reachable from the VM and nothing else on the Mac or home network is.
3. A draft approved while the assistant is off is sent exactly once.
4. The stop patch ends the main work and leaves the conversation usable.
5. The adapter works with Pi 1.12.0: `pi-web-access` searches, fetches, and is there again after a restart.

If 1, 2 or 3 fails, stop and return to the owner. If 5 fails, he decides whether extensions written for Pi Durable are enough.

## Risks

- **Pi Durable changes without notice.** Everything is pinned, updates are tried on a copy, and D3 keeps our code thin.
- **Pots depends on one person.** The licence allows keeping the pinned version going. Data is in SQLite and plain files.
- **The patches grow into a fork.** They stay at these three. A fourth needs the owner's yes.
- **An extension is trusted code.** It runs with everything the assistant can reach. Hence the list and exact versions.
- **Cost.** An always-on assistant thinks more often than one that is asked. The trial measures it per day before scheduled work grows.
- **Memory on the Mac.** One more VM beside those running. Task 2.1 measures it with a local model loaded.

## Where it lives

This change is the only plan for the connector, the channel, the patches and the move. MCP tools are planned in `share-assistant-cores`, the contract in `add-agent-connectors`. This repository is public: addresses, accounts and names of stored credentials belong in the private installation repository.
