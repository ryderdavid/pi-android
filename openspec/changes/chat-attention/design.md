## Context
Turns run on the Mac whether or not the phone listens, so only the daemon sees every chat. It already tracks `running` per process. The phone holds a connection to the chat on screen and keeps a foreground service while the app lives.

## Decisions
- **D1 Four kinds.** `question`: a turn is stopped on a dialog or a blocking overlay. `answer`: the turn ended with a question or a card that takes an answer. `failed`: the turn ended in an error. `done`: it ended with a reply. The app shows the first two as "Needs you". A turn the owner stopped is none of them.
- **D2 Judging a reply.** A card counts when it is a choice, a plan or any A2UI surface with an event, except the progress report's Proceed and Archive buttons, which are offers. Otherwise the last line of prose ending in a question mark counts. A wrong guess still shows as a new reply, so nothing is lost.
- **D3 Where it lives.** Questions belong to a live process and stay in memory. The rest goes to `studio-attention.json` in the agent directory, shared by an old daemon that is still draining and the new one, under the same file lock as the archive record. A damaged file is replaced: it only holds reminders.
- **D4 Finished means settled.** `agent_settled`, then two quiet seconds, because a goal run or a follow-up starts the next turn at once.
- **D5 Clearing.** A new turn clears the chat. Opening it clears it too, up to the time the phone saw, so a reply that arrives meanwhile is kept. A question stays until it is answered or withdrawn.
- **D6 Delivery.** The app holds one WebSocket, `/ws/v1/attention`, that sends the whole list on every change. No push service: content stays between the Mac and the phone. The cost is that nothing arrives while the app is not running at all; what was missed arrives when it next connects.
- **D7 When to notify.** Never for the chat on screen. `question`, `answer` and `failed` always otherwise; `done` only when the app is in the background. One notification per chat, replaced by the next and removed when cleared. Each is raised once, also across restarts.
- **D8 Two channels**, "Needs you" (sound and pop-up) and "New replies" (quiet), so Android's own settings decide. Each has its own bundle, because Android bundles loose ones itself and a tap on that only starts the app; ours opens the Sessions drawer. The lock screen shows no chat text.
- **D9 Archived chats** only appear for a question.
- **D10 A question waits for the owner.** The phone used to cancel a chat's open question when it showed another chat, and after 30 seconds when the question arrived meanwhile; a question asked before the phone attached was never shown. For Mac chats the phone now never answers by itself, shows waiting questions again when the chat is opened, and the daemon sends them to a client that attaches later. The request ID keeps one from showing twice. Phone-only chats keep the old rule: there the engine ends with the app.

## Risks
- Doze can delay delivery. Settings offers the battery exemption the app already declares.
- Chats still held by the previous daemon are not tracked until they are handed over, which happens when they are idle.
