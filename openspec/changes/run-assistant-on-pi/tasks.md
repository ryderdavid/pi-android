# Tasks

Rakazo stays the owner's assistant until task 7.4 is complete.

## 1. The owner's decisions

- [x] 1.1 The other agents in Rakazo are exported and ended (26 December 2026).
- [x] 1.2 One yes per purchase (D9, 26 December 2026).
- [x] 1.3 The new Linux VM and the packages it needs may be installed (26 December 2026).
- [x] 1.4 The spending limit is optional and off by default (26 December 2026).

## 2. Prove the two uncertain things (throwaway chat, no accounts of the owner)

- [x] 2.1 VM with firewall and the computer image, `pi-computer` with commands and files, and Pi's tools replaced (D4). Try to reach the Mac's files, the home network and the environment with every tool, `!`, scripts, web tools, links and redirects. Everything must be refused, also with the computer switched off.
- [x] 2.2 Continuing (D3). Kill the process, the daemon and the VM at least 20 times: while thinking, in a command, with a question open, right after a message, and after Stop. Count what was lost, repeated or wrongly taken up. Done on 27 December 2026: 22 trials with 25 cuts through a scripted model and the real packages and container, then twice two with the real model. Nothing was lost, done twice or wrongly taken up. The daemon's own test covers a message that Pi had not saved.
- [x] 2.3 Write down what was found and correct this plan. If 2.1 fails, stop and return to the owner. Done: the notes under D1 to D13 are marked "Built".

## 3. An assistant that is always there

- [x] 3.1 Daemon: own agent directory, always open, restart, one holder, handing over messages that were not saved (D1, D2, D3). Verify an update, a full session list and a chat file that cannot be read. Started without built-in tools; no message and no `!` is accepted while `pi-computer` is not loaded (D4). Done. Also killed on the test phone: the daemon, the container and the whole VM, each in the middle of work; it was back in under two minutes. A damaged or missing chat file is refused and named, where Pi alone would have begun an empty chat.
- [x] 3.2 `pi-assistant` complete: continuing, tool list. A web tool on the Mac is tried against home addresses and redirects before it is listed. Done.
- [x] 3.3 Approvals (D6): three groups, second check, waiting 30 minutes, "Always allow". Verify against a list of at least 60 actions, among them pages and mails that try to give orders. Done with more than 130 actions.
- [ ] 3.4 `pi-routines` in the open chat over several days, with a restart in between. Open: needs several days in use.
- [x] 3.5 Encrypted nightly backup of directory, conversation, home folder and wallet records, and one restored. Done with the real key: the first backup was opened again and the conversation compared byte for byte. A whole restore was tried with a throwaway assistant.

## 4. His computer and screen

- [x] 4.1 Browser and desktop tools in `pi-computer` with the helpers from the image. Verify on test pages: forms, frames, uploads, downloads, a hanging page. Done.
- [x] 4.2 Screen, passes, control and `ask_for_help` (D5). Verify every scenario of `agent-computer`. Done; watching, taking over, handing back and a request for help also on the A35.
- [x] 4.3 Daemon passes on the screen in the form the app knows. Verify with the app version that is installed today. Done. The viewer in the app was changed a little, so it needs build 96 or later.
- [x] 4.4 The taken files with their origin and tests, and the weekly check of what changed at Rakazo and `agent-browser` (D14). Verify by merging one later release. Done. One later fix of Rakazo was taken over this way; larger changes in its newest release are listed to be looked at with the next image.

## 5. Mail, logins and memory

- [x] 5.1 Mail tools without sending; the outbox sender (D7). Verify against a test mailbox, with a cut in the middle. Done against an invented mail server, killed at every step of sending. On 27 December 2026 the owner named a token, and reading and drafts were switched on. Search and one mail were read from the real mailbox; the mail server keeps its data on a part of the named server, which was refused before and is allowed now. One marked draft was saved in the real mailbox and read back; nothing was sent. The outbox was tried in the app on an emulator against the invented server: a yes sends once, a no sends nothing, a changed text asks again, a press after the app was killed still counts. Sending is off until the owner decides.
- [ ] 5.2 Check that no credential the assistant can read is able to send; the owner moves those that are. Checked: one entry that can send was found. It is the token the owner named for mail. The mail tools use it on the Mac and know no method for sending; the assistant itself never gets it, neither as text nor filled in. Open: the owner decides whether the outbox may send with it, each mail after his yes, or makes a token that can only read.
- [x] 5.3 `fill_login` and one-time codes (D8). Verify on local test pages, also with a wrong site. Done in the real browser of the assistant's computer against local pages.
- [x] 5.4 Notes tool, `remember`, and the nightly job with its new source (D11). Since 27 December 2026 the job reads the assistant's own file and no longer needs Rakazo; run twice for real without it.

## 6. Purchases

- [x] 6.1 `pi-wallet`: connect, ask, state, card into the page, records, optional limit (off by default), hiding (D9). Verify against a fake Link and a local shop, with a cut at every step. Done; 107 cuts, never two orders. The real Link was not used.
- [x] 6.2 Recognizing the pay button, one yes, higher total, other currency, unreadable total, a card the shop has. Done; a purchase and a price that rose also on the A35.
- [x] 6.3 Subscriptions, from the owner's own tool, with the cards kept by `pi-wallet`. Done. Also in the app on an emulator against the invented Link: asked, approved, one order, a second payment held back by a question and refused, and `/wallet end` cancelled the card.

## 7. In the app, and the switch (each step on the owner's devices after his yes)

- [x] 7.1 The agent's place opens the Pi chat with character, live row and full screen; rows for wallet and limit. Compare with today's agent on the A35 on the owner's theme, typeface and text size; run `node tools/check-ui-consistency.mjs`. His own screen is back and live since build 100 (7.1a to 7.1d). Done: walked through on an emulator (7.1d). The owner decided on 27 December 2026 that a pass on the emulator counts and is not repeated on the A35. Wallet and limit are `/wallet` in the chat and not rows on a page.
  - [x] 7.1a The daemon feeds his old screen from the Pi session (D12), with tests for order, repeats, late answers, restarts and clearing. Done; `test/assistant-link.test.ts`, 27 tests.
  - [x] 7.1b The hooks in the coding chat's screen are removed; a phone with his chat still attached goes to Scratch; the list of sessions is checked with chats in several projects. Done.
  - [x] 7.1c Talk, Listen and the texts about Rakazo on his own screen. Done. Voice with sound on a phone is 8.2.
  - [x] 7.1d Reviewed by Astra 6.3; pictures shown to the owner; his yes before it goes live. Reviewed seven times until nothing was open. The app walked through on an emulator, also with his real computer: a request for help, watching, taking over, typing, handing back. Pictures sent on 27 December 2026; he said yes the same day, and it went live with build 100 and roll79. Not tried on the A35, which was locked.
- [ ] 7.2 Instructions rewritten for these tools; the owner reads them. His rules stay word for word. Written, with his rules word for word. The owner has not read them yet.
- [x] 7.3 All checks and CI in both repositories; `openspec validate run-assistant-on-pi --strict`; a guide for updating, restoring and removing. Done. The guide is in the private repository, because it names places on the owner's Mac.
- [ ] 7.4 Release. The owner connects model, mail and Link himself. The scheduled job moves in the same step in which it is switched off in Rakazo. Then Rakazo is stopped. Released to the owner's phone on 27 December 2026, next to Rakazo. Rakazo is paused since that day at his word, its hourly job runs here (7.4a), and the nightly notes job no longer needs it (5.4). Open, blocked: the owner connects Link himself.
  - [x] 7.4a The hourly inbox check runs here and stays quiet unless something meets the owner's rule (D10). Verify each scenario of "Checks that stay quiet" against the invented mail server, then one look at the real mailbox. Done on 27 December 2026: scenarios with the invented server, 16 invented mails three times with the real model without a mistake, and a first look at the real mailbox that rightly left no message. A report about a real mail has not come up yet.
  - [x] 7.4b Skills readable in his computer, web search by Perplexity with Exa as stand-in, his location question answered by his own screen (D15). Verify against the real computer, a fake Perplexity and the app on an emulator.
  - [x] 7.4c Totals on a checkout page that do not agree count as unclear, and nothing is pressed (Rakazo 2c5de938). Added to the page helper of the image v0.41.0 instead of a new image, which would bring a browser tool that is not wanted here. Verify with the real browser in the test shop: 15 of 15.
- [ ] 7.5 First real purchase and first real mail, chosen and approved by the owner.
- [ ] 7.6 After two weeks: misses, needless questions, wrong continuations, cost per day. Correct what is found.
- [ ] 7.7 After 30 days and with his yes: export the old conversations, remove Rakazo and its VM, and take the Rakazo connection out of the daemon in a change of its own that also updates `agent-chat`.

## 8. Voice (after the switch)

- [x] 8.1 Daemon: key from the password manager, reading aloud as it arrives, understanding speech, a monthly limit on use (D13). Verify against a fake ElevenLabs, then with the owner's account after his yes. Tested so far: `test/voice.test.ts` against a fake ElevenLabs and a fake 1Password Connect; nothing with the real services. The real account was used on 27 December 2026: a sentence was read aloud (0.36 s to the first sound) and one recorded sentence was understood. The monthly limit was tried against the invented service, in the app as well: nothing more is sent, and the phone says so.
- [ ] 8.2 App: Listen and Talk. Verify on the A35 with a call coming in, headphones, a lost connection, the screen off and the microphone refused. Tested so far: the rules (`VoiceTalkTest`) and the requests (`StudioVoiceTest`) on the JVM; no sound, microphone, permission or layout on a phone. Speaking over him does not stop him yet, only a tap or Talk does. Tried on the A35: Listen, Talk and stopping by a tap. The microphone refused three times on the A35: explained, and the rest works. On an emulator, because the A35 has no mobile service and was locked: a call while he reads and while it listens, a call that is answered, a timer of another app, the headphones pulled out (the signal only), the screen off, a broken and a silent line. Each stops the voice and lets go of the microphone; afterwards it works again. Open: a person speaking into a phone, and real headphones.
