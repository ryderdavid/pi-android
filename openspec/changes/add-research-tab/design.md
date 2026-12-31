# Design

Spec for everything visible: board `design/boards/research-tab`, revision 7, direction a, approved by the owner on 2026-12-30 with all eight steps.

## Component inventory
| Part | From |
|---|---|
| Tabs, and the rail | `PiTabBar`: same marks, words, colours and dot. New: its vertical form |
| Page with floating header and fades | `PiFloatingPage`, `RoundButton`, `PiTopBar` |
| Earlier answers | `SessionSlimRow` with a line for the conclusion in the place of the chips |
| Message box | `PiComposerShell` and `PiComposerParts`, as in `StartBar` |
| Thinking menu | `PiPopover`, `PiSeg`, rows as `PiMenu`; the keyboard goes while it is open |
| Transcript, sources, attachments | `ChatScreen`'s own parts, `StudioSourcesSheet`, `StudioCanvasPane` |
| List and answer | `PiPanes`, `piListPaneWidth`, `PiPaneDivider`. New: `PiPaneHandle` |
| New icon | Lucide PanelLeft and BookOpen in `PiIcons` |

## Decisions
**D1. A second session, not a switch.** Research has its own `PiSessionViewModel` (key `research`) on its own `PiAppContainer`, so transcript, scroll, draft and a running turn are separate from Coding's. Switching the one session between workspaces would keep the turn on the Mac but lose what is on the phone. A light chat like `AgentStore` would mean a second implementation of transcript, cards, attachments and retry.

**D2. Its place is pinned.** The research `PiEngineHost` always opens the workspace `knowledge` with the saved pairing. It never writes the pairing's workspace, never starts an engine on the phone, and never preloads another. The coding host never opens or preloads `knowledge`: the Mac drops the older of two sockets to one session.

**D3. What is one per app stays one.** The foreground service lives while either session needs it; its Stop reaches both. `PiEngineHost`'s process lock stays shared. `activeStudio()` and what reads the container directly take the session of the page they are on, from a composition local, and Coding's by default.

**D4. When it is there.** Only with a paired Mac whose daemon says it knows Research. Otherwise there are the tabs of today, and Scratch as today. It connects when it is first opened, not at the start of the app (cold start gates).

**D5. Scratch's id stays `knowledge`.** So its folder, its chats and older clients go on working, and nothing is moved. What fell back to Scratch in Coding asks for a project instead.

**D6. What a research session loads.** The daemon starts it with a mark of its own. Packages for specs, tasks, goals, handoffs, releases and jobs are not loaded, nor are the coding `AGENTS.md` files; the extension that brings knowledge, cards and location is. The list is in the daemon, by package name, so that a new package is left in until someone puts it on the list. The packages are hidden from the settings as that session sees them (`focus.mjs`), so they never run; the owner's file is not written and cannot be from there. Also left out, because they act for the owner: activity, feed, routines, outbox. Instructions count only from the research folder itself. It applies to every session in `knowledge` as soon as the daemon has it, also for an app that still says Scratch.

**D7. Levels are data.** The daemon sends three services with four levels each: name, one line, provider, model, effort, and how far to search. Model names are resolved against the models that are there; a level whose model is missing says so and is not replaced silently. Gemini goes through the API key (`google`), as the owner asked, never through the Ultra sign-in.

| | Quick | Standard | Deep | Deepest |
|---|---|---|---|---|
| ChatGPT | Sol, low | Sol, medium | Astra, medium | Astra, high |
| Claude | Sonnet, low | Sonnet, medium | Opus, medium | Opus, high |
| Gemini | Hydrogen, low | Neon, medium | Carbon, medium | Carbon, high |

`GET /api/v1/sessions/:id/levels` gives them for a live research session. The newest version of each family is taken, so a new model needs no new app. The level also says how far to look: the session finds it from its model and effort when a run starts, so it can change in a conversation. Idea mode does not switch in Research; its instructions are always the same, and Pi's opening line as a coding assistant and its developer documentation are replaced.

**D8. The conclusion in the list** is the first sentence of the last answer, taken by the daemon from the session file. `POST /api/v1/research/conclusions` gives them for the chats the app lists. No model is asked for it.

**D9. Rail.** On a two-pane window that is wider than high (unfolded only: a folded phone on its side keeps the bar, and two panes must be left beside the rail). Otherwise the bar stays below, its tabs no further apart than on the folded phone and in the middle. It applies to all tabs at once: they share the frame.

**D10. Handle.** List 280 dp up to where the answer has 320; let go below 190 it is hidden. The width is remembered. Text is at most 640 wide. Sources stand beside the answer where that leaves both room.

**D11. One spare for Research, none for Coding** (owner, 2026-12-30). The daemon keeps one research session started and empty. A new question gets it, and the next one is started. A session is bound to its folder, packages and instructions, so a spare cannot serve both; in Research it always fits, in Coding only for one project. Measured on the Mac: a new session is ready in 0.7 to 0.8 s (1.2 s the first time) and holds about 250 MB. The spare is in no list and has no file until it is used, does not count as a chat, is the first to go when there is no room, and is replaced when settings, packages, instructions or the day change. The model and effort are set when it is taken. It is started when Research is open on the phone (the app asks for the levels) and again three seconds after one was taken, and ends unused after two hours. Only a client that says `fresh` gets it, because it is open already: an app from before would open it a second time.

**D12. Research draws as well as the assistant does** (the owner asked for it, 2026-12-30). Scratch has the general catalogue (`ideaPrompt` with all surfaces), but not what the assistant has besides: composing a live view for one answer (`COMPOSE`), the everyday cards that fit research (Places, DayOut, Trip, BuyCheck, Deadline), and the owner's rules in the assistant's `CARDS.md`. Research gets one text made from the same constants, so that a change reaches both; parts taught twice are taught once. `CARDS.md` is read from the assistant each time, never copied. His saved elements, such as ProductPicks, are lent read-only through `PI_ELEMENTS_LENT`, as the crew has them: Research uses them, and he and the designer make them. Left out: what needs his mail, wallet, watching or crew (MailReview, Waiting, Watch, Offers, FamilyWeek, Proof), and links into coding sessions. Rules that name the crew are left to him; without a designer, Research composes a view.

## Risks
- Two sessions and code that assumed one. D3 is the first piece of work, with tests for both working at once, stopping one, and losing the Mac.
- Memory: the second session exists only after Research was opened, and its caches are in `PiMemoryTrimmer`.
- Coding with no project known yet has nothing to attach to. It shows the list and asks for one.

## Order
D1 to D5 first and alone, behind D4: until the daemon says that it knows Research nothing changes for the owner, so each part can land when it is green.

**D13. Where the app differs from board revision 7**, found by comparing all 11 screens (`ResearchBoardTest`): the reading line names the site instead of "3 of 5"; under the list of what was read stands "All steps", because the steps were not to be reached otherwise; Go deeper and Second opinion appear as short messages of the owner; wide tables scroll and sources have chips under the answer, as in every chat; a question that is worked on in another chat says "Still looking" without a count; Copy has its word beside it. Coding's live bench does not open in Research.

**D14. What three real questions showed** (2026-12-31, Standard; an own session with the owner's models). ChatGPT 19 s, Claude 79 s, Gemini 76 s; a session without the spare opened in 1.5 to 2.4 s. Found and put right: pages fetched by a script count, their arguments come as text; page names come from the step that looks into a page; a page that did not open was not read; numbers in a row ([1][2]) are one Markdown link and each needs its own button. A list pulled past its end keeps drawing under a Compose test, whose clock stands still, and not in the app (0 frames in 3 s).
