## Decisions

- **D1 Recognise by name, not by text.** The line that the Mac adds is `wait:<frame>`, and the frame ends with the UUID that the phone gave the message. Equal texts are therefore never confused, and attached files, which change the text, do not matter.
- **D2 Hide, do not remove.** The Mac may still turn the message down. The outgoing message records its `place` and leaves the outbox only by the existing rule, once the Mac has answered.
- **D3 The place outlives the line.** When the waiting line becomes an entry with another id before the answer is there, the place still hides the copy.

## Component inventory

No new UI. `OutgoingMessage` and `itemsOf` are unchanged.
