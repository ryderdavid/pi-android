## Decisions

**D1. The specialist asks, one pair of hands acts.** The wallet, the browser with his logins, the outbox and the calendar stay with the assistant's process, which exists once. A specialist gets one tool, `ask_to_do`, and no key, card, login or browser. So there is still one record of each purchase, and nothing is paid twice.

**D2. What is asked is what is done.** The request has fixed fields: for buying the shop's address, the article, the number and the highest total with its currency; for sending the recipient, the subject and the text; for the calendar and a booking the title, the time and the place. The owner sees all of them. The daemon keeps them with his answer, and passes on exactly these.

**D3. The assistant carries it out unseen.** He gets the approved request as a quiet turn and uses his usual tools. If something differs, such as a higher total, another shop or another recipient, he does not go on, and the owner is asked again in the thread. His own gates stay: Link asks for each card, and the outbox shows the text it sends. Where such a gate would show the same thing again, only one question is left for the owner, and it is the gate's.

**D4. What comes from outside is marked.** If a value of the request stands in a mail, page or file and not in the owner's words, the question says so. A page can never give the yes.

**D5. Once.** A request has an id and one of these states: asked, refused, approved, at work, done, not certain. After a cut it is looked up and not repeated. "Not certain" is said as it is.

**D6. Begin with buying, and with a purchase that is stopped before the button.** The wallet is signed in to Link, but nothing has been bought with it yet, by anybody. The first real order is made together with the owner.

## How it is built

**D7. The approval counts as his words in the assistant's process**, with exactly the values that he saw and nothing else. The second check there compares each step with them, so another shop or recipient still asks.

**D8. A question that a restart cut off is no answer.** It ends after half an hour as unanswered. An approved step that was not handed on yet goes on; one that was handed on is never handed on again.

**D9. What is marked as from outside.** A recipient that stands in a page or mail and not in his words, and wording taken over from one. An article and its shop always come from a page, so they are not marked: they stand in the question themselves.

**D10. An answered question stays in the thread**, so that he sees what he agreed to.

**D11. Order of the release.** The assistant's packages are installed first: without the new `pi-assistant` every step of an approved purchase would ask him again.

**D12. Only what can be done is offered.** Looked at on 2026-12-30: the assistant reads mail and the calendar, but `access.json` has `mail.send: false`, and he has no way to write to the calendar. The outbox would prepare a message for the owner's own app, on a card in a turn that nobody sees. So `send` and `calendar` must not be offered before that is settled with the owner. Buying and booking need the wallet, which is signed in, and the browser.

**D13. Calendar entries and mail (the owner, 2026-12-30: both, each only after his yes).** Mail goes through the sender that `pi-access` has and that is switched off; its token must be allowed to send. The calendar gets an add-only writer in `pi-access`, `calendar_add`, over CalDAV with an app password that opens only calendars. Fastmail's own AI connection is not used for it: its write access also moves and deletes mail. An entry has a name made from its values and is only written where nothing is yet, so it cannot be there twice and nothing can be overwritten.

**D14. One question.** The daemon puts the approved step, as fields, beside the message that begins the assistant's turn. `pi-assistant` lets one mail or one entry through without asking again if every value is the same and nothing was added. Anything else asks as always. The entry's end is part of the question.

**D15. Buying does not wait for the calendar.** Mail and calendar steps are refused without a question until they are switched on in the assistant's `access.json`. A purchase has 75 minutes before it counts as not certain, because Link gives the owner half an hour of its own.
