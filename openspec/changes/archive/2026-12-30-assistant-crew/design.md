## Context

Read on 28 December 2026: Claude Projects, Grok Bot, Rakazo, Pots (`pi-durable-bot`), OpenClaw, and the guidance of Anthropic and OpenAI on several agents.

| | How work is handed over | Taken from it |
|---|---|---|
| Claude Projects | one conversation coordinates; each task is a thread with its own context; the coordinator sees what a thread reports, not its steps | the whole shape, and the row under the message |
| Grok Bot | few focused bots with a name and a job; a bot that does everything gets a muddy context | few lasting roles instead of helpers without a name |
| Rakazo | the bot to ask is chosen by one line, "how others see it"; helpers have no chat of their own; results are marked as untrusted | the `when` line of each role; the mark. Not taken: exchanges that can only be looked at |
| Pots | answers the person first, then hands longer work to a child with a brief, and stays free | hand over and end the turn |
| OpenClaw | the result goes to the one who asked, once, and waits while he is busy | delivery (D5) |
| Anthropic | a brief needs the goal, the form of the answer, sources and limits, else work is doubled or missed | the fields of the tool |
| OpenAI | specialist as a tool when the first agent keeps the answer, handoff when the specialist takes over | the assistant keeps the conversation; the owner can still step in |

The daemon already keeps the assistant (`assistant.ts`), draws his chat (`assistant-link.ts`) and follows coding sessions (`coding-sessions.ts`).

## Decisions

### D1. The roster is data
`<assistant>/crew/crew.json` lists `{id, name, role, when, model?, thinking?}` and `<id>.md` holds the instructions. A specialist's instructions count for its next work. The assistant learns the roster when his process starts. A damaged roster means no crew, never no assistant. Artwork is in `agent-artwork/<id>/` beside the daemon's configuration, in the form the assistant's has; without one the assistant's own is used.

### D2. A side conversation is a Pi chat of its own
Workspace `crew:<id>`, a process of its own while it works, and a folder per specialist, `crew/<id>/agent`, with its settings, sign-in link, notes and conversations. The assistant's folder cannot be shared: his packages keep one record of unfinished work, routines and backup there.

`AGENTS.md` there is written at each start: the common rules, the specialist's instructions, and what the assistant remembers about the owner. Packages are those of the assistant that a specialist needs: `pi-computer`, `pi-assistant`, `pi-access`.

A process ends two minutes after its last work. Opening the conversation reads the file; writing starts it again.

### D3. What a specialist may do
The daemon opens the chat with a list of allowed tools, without Pi's own and without skills, and hands nothing over before the packages with the computer and the approvals have reported themselves: reading and searching, notes, his mail to read, commands and files in the assistant's computer, its own notebook, and `report_back`. Everything else does not exist there. So nothing leaves in the owner's name from a side conversation, and no two of them fight over the browser. If that is needed, the specialist says so and the assistant does it, with his approvals.

The approvals of `pi-assistant` hold as in the assistant's chat. The brief is written by the assistant and is not the owner's word. The daemon adds what the owner himself wrote last, from the chat file, and only that counts.

### D4. Handing over
`crew {action: start|reply|status|stop}`. `start` takes `who`, `title`, `goal`, `context`, `answer` (what to bring back) and `then` (what the assistant will do with it, if anything). It returns at once. At most four work at a time. The same work twice is refused with the id of the first, as for coding sessions.

### D5. Coming back
The last message of a turn that the assistant began is the report. It is written into his chat without a turn and shown under the specialist's face: no second model rewrites it. With `then`, a turn of the assistant follows, and the chat says only that it came back, because he goes on with it himself. If others with `then` still work, only the last one starts it. It waits while he is at work, and is marked before it is sent, so that a crash loses one rather than repeating it.

A turn that the owner began in the side conversation stays there. The specialist has `report_back` for what the assistant should know, and an answer to a question of the specialist is reported like the work it belongs to.

A message that ends in a question is "needs you". Then the owner is told. So is one with a choice in it. The assistant's everyday cards, such as a plan for a day, only offer something: with them the work is finished. Actions that a model put into a group or under their whole name are moved to where the app looks for them, else the card has no buttons.

### D6. Who gets it
For each message of the owner a decision model (`openrouter/~typesafe/jev-latest`, as in `auto-idea-mode`) chooses among the roles, "an open side conversation" and "the assistant himself". It sees the message, the end of the last reply and the titles of open side conversations. Its answer is a note to the assistant that the owner does not see. Less sure than 0.6, later than 800 ms, or no such model: no note.

It suggests and does not decide, because a wrong turn by a small model would cost a whole piece of work, and because "send her that" needs the conversation. `crewRouter: "off"` in the daemon's configuration switches it off.

### D7. The side conversation speaks the phone's protocol
`crew-view.ts` gives the same view as the assistant's: messages, writing, activity, waiting. The app draws it with the same parts. Routes are below `/agent/crew/:id`, so a daemon that is being replaced is asked the same way.

A daemon that is ending keeps its side conversations until they have finished. The newer one reads them from the file and answers "later" to writing, which the phone repeats.

Several daemons run for a while after an update, and an older one cannot see the work of a newer one. On 28 December 2026 one took a job for cut off and started it a second time. So only the daemon that has the assistant judges what became of work and tells it, each daemon says every 20 seconds that its own work goes on, and a result is told only by whoever took it. The same holds for coding sessions.

### D8. On the phone
The row: a curved line from the message, the character, the title, how it stands. It takes its state from the newest view, not from the message, so an old row is never wrong. While he works the character moves; else it stands still.

The side conversation covers the chat, or stands beside it on an unfolded phone, and has its header with the character on a plate. Back returns to the same place. The brief stands at the top, folded to its title.

### D10. Everyone the same height
The owner's choice on 28 December 2026, from a board with four ways. The circle had one size and one height, made for the assistant: behind shorter characters it stood too high and made them look shorter. Now a specialist is drawn as tall as the assistant (0.8 of the cell), from the feet up, but no wider than the circle. One that is held back by its width gets a circle as much smaller and lower. Height and width are measured in the picture, so a new character needs no numbers. In the rows it is the same drawing at 44 dp. The assistant himself is still drawn pixel for pixel.

### D9. Money
The role for money wears the assistant's own face: money, wallet and approvals stay with one figure. It is a role like the others, so a connection to accounts can later be given to it alone.

## Component inventory

| Element | Built from |
|---|---|
| Row | `piClickable`, `AgentCharacter`, `AttentionPill`, `PiSpinner`'s place taken by the character; the curved line is new (`AgentElbow`, a `Canvas` with `outlineVariant`) |
| Report | `AgentText` and the row above it |
| Side conversation | `AgentCharacter`, `NamePlate`, `AgentPill`, `RoundButton`, `AgentMessageView`, `PiComposerShell`, `PiComposerField`, `PiComposerSendButton`, `PiComposerStopButton`, `PiEdgeScrim`, `PiDockScrim` |
| Crew on his page | the page's own rows, `AgentCharacter`, `PiSheet` |

## Risks

- Each side conversation is a Pi process and costs a model's work. Four at a time, and the instructions say what not to hand over.
- A report may carry text from outside into the assistant's chat. It is marked there, and never counts as the owner's words.
