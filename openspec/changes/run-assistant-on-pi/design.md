## Context

Read on 26 December 2026: Pi 1.10.0, Rakazo 0.41.0, the daemon, the app and the owner's packages. The table says how it was then. Everything under "Built" below was added on 27 December 2026, after building and trying it.

| Needed | Standard Pi and Pi Studio today | Gap |
|---|---|---|
| Conversation survives a crash | each finished message is saved; a chat can be opened again from its file | none |
| Always open | a chat runs while its process runs; the daemon ends the longest-idle one when it needs room; a process that dies is not started again | D1 |
| Continue by itself | no | D3 |
| Commands away from the Mac | Pi's shell and file tools can be pointed at another machine (`BashOperations` and others) | D4 |
| Own screen, live in the app | the app's viewer, taking over and the help request exist, against Rakazo | D5 |
| Approvals | a gate that stops a tool and asks (`confirm-gate.ts`), used in Scratch | D6 |
| Purchases | a `BuyCheck` card; the owner's own Link tool for subscriptions, which keeps cards in Rakazo's vault | D9 |
| Spaces, outbox, routines, feed, activity and their cards | work in Pi chats | none |

## Decisions

### D1. One Pi chat that the daemon keeps open
The assistant is a chat like any other, so cards, files, streaming, model choice, Stop and notifications are the ones that exist. No connector and no second protocol.

The daemon starts it when it starts, never ends it to make room, and starts it again with growing pauses when it dies. After several failures in a row it stops trying and tells the owner. A daemon update moves the chat when it is idle, as for every chat. Only one daemon may hold it at a time.

Built: if a newer daemon cannot start it, the older one goes on with it and the move is tried again after ten minutes. The last chat file is noted. If it is damaged or gone, the assistant does not start and says so, because Pi would pass over the file and begin an empty chat.

### D2. Its own agent directory
Pi adds a folder's settings to the general ones. A coding package installed later would then also load in the assistant, and such packages run commands on the Mac. So the assistant has an agent directory of its own: its packages, tools, MCP servers, instructions, sign-in and data. Nothing gets in unless it is put there.

Consequence: spaces made in coding chats stay with those chats.

Built: the model's sign-in is a link to the one of the coding chats, so there is no second sign-in. The assistant answers only with the models it was given. If they cannot be used it refuses to work. Without this, Pi quietly takes any other model it finds a key for; that happened in a test and sent the test's text to another provider.

### D3. Continuing after a cut
`pi-assistant` writes down that work began and clears it when the work has settled. If it finds the note at start, the work was cut off. It then adds one message, marked as not from the owner: what was running, that it has to look at what was really done before it goes on, and that nothing that sends or pays may be repeated without checking.

- Work that the owner stopped is not taken up again.
- The same work is taken up at most twice. After that the owner is told.
- A message the owner had sent, but which Pi had not saved yet, is kept by the daemon and handed over again, once.
- A question that was open is asked again. An old answer never counts for it.

This is not what Pi Durable does. That stores every step; here the model looks and decides. So steps that must not happen twice are guarded by themselves: mail (D7) and payment (D9).

### D4. A computer of its own
| On the Mac | In the assistant's computer |
|---|---|
| Pi, its conversation, the model's sign-in | every command (`bash`, also `!`) |
| the packages and MCP servers listed for it | every file it reads, writes, edits or searches |
| approvals, wallet, sending mail | browser, downloads, desktop programs |

`pi-computer` replaces Pi's shell and file tools with ones that work in the computer. If the computer is not reachable they fail. They never fall back to the Mac. Pi's `grep` always searches locally, so it is replaced as a whole. No variable of the Mac's environment is passed on. Skills the assistant may read are copied in, read only.

A tool on the Mac that fetches web pages could reach the home network. It must refuse private addresses, also after a redirect, or it is left out.

The computer is a container in a small Linux VM. Its image is Rakazo's computer, built by us from the same files: desktop, Chromium, screen server, and the two helpers that control the desktop and read web pages. The licence and the notice are kept, and changed files say so. Firewall rules in the VM block the home network and the Mac. Its home folder is kept, so sign-ins last.

Built and tried on 26 and 27 December 2026 (task 2.1). What was found:

- **It holds.** Every tool, `!`, a redirect, a name that points to a private address and the visible browser were tried against the Mac and the home network. All were refused. With the firewall opened on purpose the same test got through, so it can see a hole.
- **A gap in Rakazo's rules, closed here.** They block private addresses only. A router also answers on the home's public address when asked from inside. That address is looked up every five minutes and blocked. After it changes there are up to five minutes in which the new one is open.
- **An extension cannot guard against its own absence.** If it did not load, Pi's built-in tools would work on the Mac. So the daemon starts this chat without built-in tools, and accepts neither a message nor `!` unless the package reports that it is loaded (task 3.1).
- **A VM that dies leaves commands waiting for ever.** Now noticed after about 40 seconds. The assistant is told that it is not known how far the command got.
- **A hard power cut can lose files of the last seconds.** An orderly stop keeps everything.
- **No service is needed for commands and files.** Docker's own socket is enough, readable by the owner's account only. The service below is needed for the screen only.
- The container does not start by itself: only after the firewall is in place and a check from inside has passed.

Left out from Rakazo: its supervisor for many computers, its database leases and its other providers. For one computer with one screen a small service, `pi-computer`, does the same: start, stop, run a command, files, browser, desktop, screen, and who has control. It listens on the Mac only and needs a token. The assistant's tools and the daemon are its two clients.

Built: no such service. The tools and the daemon each talk to Docker's socket. The computer is started when it is needed.

### D5. The live screen
The chain is known and stays the same: a virtual screen, a VNC server, and a web page with noVNC that the app shows.

The app accepts the screen only at a certain form of address and understands a few words from the page. The daemon offers exactly that form, so the viewer, waking, reconnecting, the row above the message box, taking over and handing back need little change. What changes is where they get the picture.

- An address is a pass for one phone, either to watch or to control, and ends after a short time.
- The daemon passes on only what the picture needs, to this one computer.
- While the owner has control, the assistant's own actions on the screen wait. Control ends by itself when the phone is gone.
- `ask_for_help` shows the request with its reason, and waits for "I'm done" or "Skip".

Other ways were looked at on 26 December 2026 (from their documentation and source, not tried):

| | Why not |
|---|---|
| `@parcha/pi-browser` (live view and hand back) | needs Pi Durable, exactly 1.11.0; its own text allows the live view only with test accounts for now |
| `pi-agent-browser-native` (Pi, 1.9 and later) | good for browsing, but no live view for a phone and no taking over |
| `@amaster.ai/pi-browser-use` | keeps a browser open for a person, but has no picture to show |
| `agent-browser` alone (Vercel, Apache 2.0) | streams the page and takes input, but the agent can still act while a person drives |
| BetterWright, Webhand, agbr-kit (not for Pi) | have live view and taking over, but show only the browser, and would need a new viewer in the app |

Rakazo's version shows the whole desktop, holds the agent while the owner drives, fills cards in payment frames, and is what the app's viewer was made for. It is itself built on `agent-browser`, so the browser control below it is kept up by others.

### D6. Approvals
Every tool belongs to one of three groups. A tool that is in no list asks.

| Group | Examples | |
|---|---|---|
| Free | reading, searching, web search, its own files, notes | runs |
| Checked | commands, clicks and typing in the browser, opening a new site, filling in a saved login, saving a lasting rule | a second, fast model compares the action with the owner's own words: run or ask |
| Always asks | sending, paying, filling in a card, showing a password, deleting something of his, changing its own instructions | the owner decides, each time |

The second model sees the owner's words and the action, never text from pages or mail as if it were his wish. No answer in time means ask. The rules are taken from Rakazo's reviewer, which the owner already uses in this mode. "Always allow" exists for the middle group only.

While nobody is there, a question waits 30 minutes. Then it counts as no, and the assistant goes on with other work and says so. Otherwise one question at night would hold up everything.

A click in the browser that pays is recognized by reading the page (D9). Other clicks that bind him, such as booking or cancelling, are judged by the second model and by the instructions. That is as good as today and no better.

### D7. Mail
The mail connection of the assistant can read and draft. Its tools for sending are not loaded.

`pi-outbox` already ties a yes to one exact draft. It gets a sender: a small service on the Mac with the only credential that can send. It notes the attempt before sending. After a cut in between it says "not known whether it was sent" and does not repeat it.

No credential that can send in the owner's name may be readable by the assistant. This is checked before its password tool is connected.

### D8. Logins
Today the agent reads a password and types it. Here `fill_login` names the entry and the field, and the login goes from the password manager into the page. The model does not see it. It is filled only on the site stored with the entry. The helper from Rakazo's image does this and hides the value in later page readings. Reading a secret as text stays possible for things that are not a website, and always asks.

Built: one yes covers one sign-in, so name, password and code do not ask three times.

Changed on 31 December 2026, after a sign-up that took seven questions: a login that his request names or needs is filled without a question, and he is asked at the step that binds him (openspec `one-question-per-task` in `~/Code/pi-studio-extensions`).

### D9. Purchases
Nothing in Rakazo's purchases is tied to Rakazo. It asks Link for a card for one shop and one amount, the owner approves it in Link, and the card is typed into the page. `pi-wallet` does that with Link's published library, together with the owner's own tool for subscriptions.

| Step | |
|---|---|
| Connect | the owner opens Link's page and allows the assistant. The sign-in is kept on the Mac, readable by `pi-wallet` only |
| Ask | shop, exact total and currency. Saved first, with an id that Link also gets, so a repeat after a crash is the same request |
| Approve | the owner, in Link |
| Pay | the card goes from `pi-wallet` into the shop's own page or its payment frame. The model sees the last four digits |
| Press | the page is read before the click: shop, button, total |
| Afterwards | "ordered" only when the shop confirmed it; the record is kept |

- **One yes.** If the total on the page is not higher than what he approved in Link for this shop, the button may be pressed without a second question. If it is higher, in another currency or cannot be read, he is asked. Rakazo always asks twice. Decided by the owner on 26 December 2026.
- **A card a shop already has** needs no card from Link, so there the button always asks.
- **Spending limit**: optional, and off until the owner sets one (his decision, 26 December 2026), since he approves every purchase anyway. If set, it holds per day, week or month over all purchases and is checked before he is asked. Only he changes it, in Pi Studio and not through the chat.
- **Never twice.** The press is noted before it happens. After a cut the assistant looks for the shop's confirmation and does not press again without his yes.
- **Subscriptions**: a card with a limit per period. Link shows such a number only once, so it is kept encrypted until the card is cancelled.

Built: the requests to Link are our own, after its published library. The key is a file for the owner's account only, not in the macOS keychain, which would open a window when it is locked.

### D10. Scheduled work
`pi-routines` runs only while its chat is open. This chat always is, so nothing else is needed. Its limits, quiet hours and the `Watching` card stay. A run while nobody is there follows D6.

**A check that finds nothing leaves nothing in the chat (27 December 2026, the owner's wish, after Pots' `--run` and `--child`).** Until now every run was a turn in the chat and ended in a sentence. A routine can now name a source, `look: "mail"`:

1. Code asks the source what is new since the last look. Nothing new: the look is noted in the file, and no model runs.
2. Something new: one request to the model, apart from the chat and without tools, compares it with the routine's text and with what the owner was told in the last 48 hours. It answers only with numbers. Text from others can at most cause a needless message, not an action.
3. Only what passed starts a turn. It names the mails; he reads them himself and tells the owner. Until the owner's own message is in the conversation, he can only open those mails; every other tool is refused by code, without asking the owner. For that `pi-routines` stands before `pi-assistant` in the settings. His answer is the report. Code adds the sender and subject of what he did not open.

What was looked at counts as seen only after a quiet look or once the report is saved, so a cut leads to a second look and not to a lost mail. Each look has a name; what an older one brings after a pause or a change is ignored. Mail is judged only by the model the owner chose for good. While another is in use the looks wait, after two hours they count as failed. A source that fails does not end the routine: after three failures in a row the owner is told once, and it goes on. Such a routine may run without an end. In this chat routines belong to the assistant and not to one session, so Clear does not end them.

The source `mail` is in `pi-access`: unread mail in the inbox, with the sender, the start of the text, and whether the owner has ever written to that address. Mail he has read is not reported. A look goes back one day, for mail that the server shows late, and takes up to 500 at once; the rest follows with the next look.

Known limits: when a mail that passed turns out not to matter, he still says one sentence. Two mails he opened and only one he names both count as told. Mail that the server shows more than a day late is not found.

Not taken from Pots: a child agent with tools. The mail check doesn't need one. Routines without a source still run in the chat, but a run in which nothing changed is left out of his screen: no message, no notice, and an earlier notice stays. If the run failed, the routine ended or the owner wrote meanwhile, it is shown. Coding chats are not affected.

### D11. Memory
The read-only notes tool moves as it is. A small tool, `remember`, saves a new fact to a file on the Mac. The nightly job that files such facts reads that file instead of Rakazo's database. A long conversation is shortened by Pi's own compaction. Whether it keeps enough over weeks is watched in section 7.

### D12. In the app: the same screen, another engine
The assistant keeps the screen he had with Rakazo: the character and his plate, the conversation, his page, the plain message box, the strip with his live screen. He is replaced in place. The first build opened him on the coding chat's screen; the owner rejected that on 27 December 2026, and it is taken out.

**The daemon feeds the screen.** `AgentScreen` knows only the daemon's `/api/v1/agent*` calls and one socket. `agent-link.ts` answers them from Rakazo. A second source, `assistant-link.ts`, answers the same calls from the resident Pi session. Which one is used is decided by whether `assistant.json` exists. View and summary carry `engine: 'pi'`, which the app uses only to leave out what is in Rakazo. An app from before this change ignores it and shows the same screen.

**Coding chats are left alone.** His chat is never attached as a coding session, so the list of sessions is always made with the owner's own agent directory. His chat is not listed there, his questions and answers do not appear as items of a coding chat, and the hooks in the coding chat's screen are removed. The routes and the socket for coding chats answer 404 for his session; only a newer daemon, which names itself, may ask for it in order to take him over.

| The screen needs | From Pi |
|---|---|
| messages, older pages | the branch of the session file (`session.entries`), read again after every message. `seq` is the place in the branch. Each conversation has its own range of a million numbers, so after Clear a phone never puts the new one behind the old. Streaming only says what is being written |
| his cards and the answers to them | the same text rules as with Rakazo (`mendCards`, `answerText`, `readAnswer`) |
| what he is doing | the running tool, in words |
| a question or an approval | the dialog the session waits for. `ui.confirm` is an approval, `ui.select` a question with its own options. An answer goes to that dialog only, once; a late one changes nothing and says so. What was decided is kept, so the card stays in the conversation. A text field is answered in the message box, only by what the owner began to type while it was the one field that waited: the app names the field with the message, and keeps such words out of its own storage. If that field is gone, they go nowhere: they are neither for another field nor for the conversation, and the phone says that they were not accepted. Speech and card buttons never answer one. A typed permission or a password is never answered from the phone, and what was typed into a field is not written to the disk |
| help on his screen | `ask_for_help`, answered with giving the screen back |
| sending | under the phone's name for the message. It is written to the resident's inbox before Pi gets it, and a repeat under the same name is not sent again, also after a restart. The phone hears of it only when Pi has taken or refused it, or after 20 seconds that it is kept. Stop also ends what was still on its way, however long that takes; until then nothing new is sent. Questions that wait are dismissed with it. If something in him still does not end after 30 seconds, his process is ended and comes back with the conversation. A message that did not survive a crash is given to him again. Which entry of the conversation belongs to which message is kept, so that the same words twice stay two messages, and what is written later waits behind them |
| stop, clear | `chat.stop` with the queue emptied, `session.new`. After a crash he goes on in the new conversation if anything was written there, otherwise in an empty one |
| which model | one of the list for good, or for one message; then his own again, whatever became of the message |
| unread, notification | the attention record of his chat, as the summary's own wish |
| his page | his routines, notes and approvals setting. A row without a source is left out, never shown as empty |
| lines a package says (`ui.notify`) | a line in the conversation until the daemon restarts |

**During an update** the phone already talks to the new daemon, while he stays with the old one until he is idle. Until then the new one passes the calls and the socket on (`agent-relay.ts`), so that a question that waits can be answered. Only the daemon that has him writes his files. The owner's control of his screen is the exception: both daemons read it from one file, so it is neither lost nor kept by the move.

**The app changes little.** Talk and Listen move to his message box and his answers. Voice ends when something covers his chat (every sheet, dialog and full-screen viewer of the app says so itself, through `LocalOverlayOpened`), when a spoken message is turned down, when he has finished without words to read, and when the Mac is not heard for 15 seconds while an answer is awaited. Stop is also there while a question holds him up. Texts and buttons that name Rakazo are shown only when Rakazo is behind him. What was written to one agent waits for that one: draft and unsent messages are kept by agent, and each call that changes something names the agent it is meant for (`X-Pi-Agent`; 409 if another has his place, or if the app does not say and he is the Pi session: an app that old means Rakazo). When another agent takes his place, everything on screen, open dialogs included, goes with him. So the app goes onto the phone before the daemon switches him on. A phone that still has his chat attached from build 96 to 98 goes to Scratch.

Component inventory: `AgentScreen`, `AgentPagePanel`, `AgentMessages`, `AgentLiveStrip`, `AgentComputerLayer`, `VoiceStrip`, `VoiceTalkButton`. Nothing new is drawn.

**Going back** to Rakazo is moving `assistant.json` away and restarting the live daemon. An older daemon release cannot be restarted next to a newer one, because all read the port from one file.

### D13. Voice
The owner has an ElevenLabs account and wants to use it here. Two things, both started by him:

- **Listen**: an action on an answer reads it aloud. Cards, code, links and tables are left out or said in a few words.
- **Talk**: he speaks, sees what was understood, and hears the answer. A tap or speaking again stops the voice. Approvals are never given by voice; they stay a press on the card.

The daemon holds the key and calls ElevenLabs; the phone gets only sound. What is read aloud or spoken goes to ElevenLabs, and nothing else does. Sound is not kept. Each use costs credits, so nothing is read by itself outside Talk, and the assistant sends no voice messages. Without the account or a connection, text works as before.

Built: only a tap stops the voice; speaking over it does not. One of ElevenLabs' stock voices is set until the owner chooses. ElevenLabs may keep text and sound in the account's history; that is a setting there.

Voice comes after the switch, so that it holds nothing up.

### D14. Following Rakazo's changes
The files taken over change often: at least 100 commits in the last three months for the computer, 54 of them in the page browser. Most are not for us (other providers, new features), some are (sites, languages, payment buttons, security).

- The files are kept as they came, in one folder, with the release and commit they came from. Our changes are separate commits on top. So a newer version can be merged and does not have to be copied by hand.
- Rakazo's own tests for these files come along and run with ours.
- Once a week a check lists what changed in exactly these files since our version, and in `agent-browser`. Each change gets one of three marks: take, not for us, look at. Security fixes are reported at once.
- The check only reports. A change is taken over in a branch, tested in a second container, and then used. Nothing updates itself.

### D15. What his own check found missing (2026-12-27)

- **Skills.** Pi names skills by their path on the Mac, where he cannot read. Their folders are copied into his computer to the same path, owned by root and read only, before a turn's first file tool. Links inside a skill are not followed, so a skill cannot bring other files of the Mac along. Skills that need programs of the Mac still do not work there, and his instructions say so.
- **Web search.** `chatWebSearch: perplexity` asks Perplexity's Search API. `web-search-key.json` (0600) names the entry in the password manager; the key stays in memory. Exa stands in while Perplexity refuses, and is asked again when its short limit is met. A reason the owner has to act on is told; other failures stay "Source unavailable".
- **Where the owner is.** `get_location` is a question to the client of the session. His own screen is not that client, so the daemon passes it on as a `location` frame, and the app answers on `POST /api/v1/agent/location`, only while his chat is open. Without `precise` the position is rounded to about a kilometre, in coding chats too.

Component inventory: nothing new is drawn.

## Component inventory

| Element | Built from |
|---|---|
| Chat, message box, cards, Stop, model picker | the Pi chat screen, unchanged |
| Character, pill, page | `AgentCharacter`, `AgentPill`, `AgentPagePanel` |
| Row with the live screen, full screen, taking over | the row of `live-view-in-chat`, `AgentComputer`, `AgentComputerLayer`, `AgentScreenPage` |
| Approval | the question card of Pi chats; browser steps in words as in `readable-browser-approval` |
| Purchase | `BuyCheck` before, an approval card with the receipt rows of today for the button |
| Listen | the message actions that exist, and the player state of `PiMediaCard` |
| Talk | the message box with its button row; `AgentCharacter` shows listening, thinking and speaking |
| Spending limit, wallet | `/wallet` in the chat, with Pi's own dialogs |
| Button for the screen, beside the message box | the button row of the message box; shown only when the chat has a screen |

## What is taken from Rakazo

| Part | How |
|---|---|
| Computer image, screen page, desktop and browser helpers | its files, with licence and notice |
| Rules of the second check, reading a pay button, hiding card data | adapted |
| Purchase steps | rewritten for one owner, same order and safeguards |
| Its two stored cards or logins | not copied; the owner puts them where they belong |
| Notes, password and mail tools | connected as MCP servers |
| Its one scheduled job, standing permissions, skills | gone through one by one with the owner |
| Voice | not its code; the owner's ElevenLabs account is connected again |
| Its other agents | their chats are exported, then they end (the owner, 26 December 2026) |

## Order

The two uncertain things come first (section 2): whether every tool really stays inside the computer, and whether cut-off work continues without doing something twice. The rest is known technology, but it is still work: Rakazo's page browser alone is about 2,900 lines, which we follow as in D14.

Rakazo stays the owner's assistant while this is built. There is no phase in which it only does screens or purchases.

## Risks

- **We maintain it.** Sites, Chromium and Link change. The image is pinned and rebuilt on purpose, and D14 brings Rakazo's fixes. If Rakazo changes its design or licence, the version we have goes on working and we stand alone from there.
- **More runs on the Mac than with Pots.** A mistake in a package of ours could reach the Mac's files. D2 and D4 keep the number of such packages small, and section 2 tries to break out.
- **The model decides how to go on after a cut.** Guarded only for mail and payment. Another step, such as a form, could be sent twice.
- **A page can try to trick the agent.** The second check and the always-asking group limit the harm; they do not exclude it.
- **Cost.** An open chat with checks and a second model costs more than one that is asked. It is measured in section 7.

## Where it lives

This change is the only plan for the whole. This repository is public: addresses, accounts, names of agents and stored entries belong in the private repositories.
