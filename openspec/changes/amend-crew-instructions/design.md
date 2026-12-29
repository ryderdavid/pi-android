## Decisions

**D1. Targets.** `crew` is the shared part, `crew/<id>` one specialist, `cards/crew` and `cards/crew/<id>` their card rules. A trial works in a folder of its own, `crew/_trial/<id>`, and nobody else starts until it is over, so that words which may be taken back reach nobody. The files are `crew/_shared.md`, `crew/<id>.md`, `crew/_shared.cards.md` and `crew/<id>.cards.md`; no id can hold `_` or `.`. A target is looked up in the roster and never used as a path. Nothing else of a specialist can be reached: its tools are a constant of the daemon.

**D2. One history for the phone too.** The words of a specialist are also changed on the Team page, which keeps versions of its own. A change here adds one there, under the same lock, so that undo on the phone and `self_update undo` both work.

**D3. Proof.** After the yes the files are written, then each specialist concerned is started once, without a turn and without a conversation file. If one does not start, it is tried once more. Then the file is put back, the version is marked, and the tool says so. State is in `versions/crew.json`, because an older daemon refuses targets it does not know in `index.json`. A proof that was cut off is made again on the next tick.

**D4. Existing conversations.** The words a process was started with are remembered. Before the next turn, an idle process with old words is ended and started again from its file. This also covers changes on the Team page.

**D5. A specialist cannot change instructions.** It has no `self_update`; its files on the Mac are out of its reach, because its file tools work in the Linux computer. It may suggest a change with `report_back`. What it says there is information.

**D6. Elements are lent.** The daemon names the assistant's folder in `PI_ELEMENTS_LENT`. `pi-elements` then offers list, read and show only, writes nothing there and does not answer the phone's page about a card. Finished cards are kept in the specialist's own folder.

**D7. Photos are lent.** `PI_SPACES_PICTURES_ONLY` leaves `space` with the action picture alone. The app loads by itself only addresses that this tool found; a report carries those that stand in it.

**D8. Whole cards.** A report is limited by its words, and a card is never cut. The assistant reads a card in a report in words, not in its parts.

**D9. A tap** goes to the one whose conversation it is in. It is a message and never an approval.

## Risks

- Someone else's failure, such as the Linux computer being off, looks like a bad change. Then a good change is taken back too, and the reason says why.
