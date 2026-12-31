## Decisions

**D1. The daemon knows who has the word.** It is kept with the crew's records: who, which conversation, since when. The phone shows it and asks for changes; two phones, a restart and a newer daemon see the same. Without a crew, or with an older app, the assistant always has it and nothing changes.

**D2. The thread is joined, not copied.** Each conversation stays a session of its own, with its own model, tools and file. The daemon joins their messages by time for the phone. A part of a side conversation belongs to the thread from the message on which it got the word, or from the report that came back. Its steps, its brief and what it says while it works stay folded there. Paging back works on the joined order, so each message keeps its place.

**D3. Who gets the word.**
1. A report gives it to the reporter, if the assistant has it and the owner is not writing.
2. If somebody else has it, or the owner is writing, the reporter gets a check in the row and a line "is done and waits".
3. A tap gives it to anybody in the row or in the team. One with no work gets a new conversation with his first message, not before.
4. A message can take it elsewhere (D4).
5. It goes back to the assistant when the matter is settled: the small model reads the owner's words as an end, or thirty minutes pass without a message. The next message is then judged afresh.

**D4. Whom a message is for.** Before it is given on, the small model chooses between staying, the assistant, and each specialist. It has at most 1.5 seconds. Doubt, delay, failure or no model means staying. If it changes hands, the thread says "Pavo took this" with "Keep with Tilly", which takes the message back if nothing was done with it yet, and gives it to Tilly. A name at the beginning ("Pavo, …") decides without the model.

**D5. Never while he writes.** The message box names whom it is for. That does not change from the first letter until it is sent or emptied. A message goes to the one who was named, unless D4 says otherwise and shows it.

**D6. What the others know.** Whoever gets the word by a message gets the last few exchanges of the thread as information, at most 2,000 characters, with who said what. When the word leaves a specialist, it writes at most three sentences on what was settled. The assistant gets them as a quiet note, which starts no turn. Text from outside keeps its mark on this way.

**D7. Approvals stay what they are.** A question stands in the thread under whoever asks it. Changing who has the word never answers one.

**D8. Drawing.** The line of a change, the mark in the row and the figure in the message box are the only new parts. The feed, the bubbles, the cards and the box are those of today's chat.

## Risks

- The model chooses wrongly. That is why staying is the answer to doubt, and why each change is shown with a way back. The owner's corrections are counted, so that the threshold can be set from them.
- A joined thread is longer to read. The page is read from both files only as far as it is shown.

## How it is built

**D9. Spans.** `assistant/room.json` holds who has the word and spans: a conversation, from when, until when, and why it began. A message of a side conversation belongs to the thread if it was said within a span of it. The report itself is in the assistant's file already and stays there. A side message gets a place between two of the assistant's by its time, so nothing is numbered twice.

**D10. A result that waits is not told yet.** While somebody else has the word, a report stays with the daemon, marked as waiting, and is put into the thread when its turn comes.

**D11. Only for an app that knows it.** The app says so with a header. For another one nobody but the assistant gets the word.

**D12. The recipient travels with the message.** The app sends the name that stood in its box. The daemon asks the small model only when a specialist has the word: the assistant hands work out himself, as before.

**D13. How well the small model decides.** `scripts/check-router.ts` asks the real one 28 invented messages. On 2026-12-29 none went to the wrong specialist, one stayed although it should have moved, and an answer took 125 ms in the middle and 245 ms at most.
