## Context

Read in Rakazo 0.41.0. `bots/update` takes `modelProvider` and `modelId`, both set or both null; null means the account's main model, here Qwen on this Mac. A run reads the agent's model when it starts to work, and again when it goes on after an approval. A message sent while he works joins the running reply. Rakazo has no model per message.

## Decisions

- **D1 The choice travels with the message.** The phone sends `model` with the text. Nothing changes in Rakazo before the message is sent, so choosing and changing one's mind costs nothing, and the time in the cloud is as short as possible. The choice is kept with an unsent message, and is not kept in the box after a restart: forgetting falls back to the Mac.
- **D2 The Mac sets, sends and switches back.** It stores the choice before it changes Rakazo, then sends, then remembers the run. It switches back when a snapshot that contains the message no longer lists the run as active. An approval in between keeps the model, because the run reads it again.
- **D3 Nothing leaves the cloud on by accident.** The stored choice is checked at every snapshot and after a restart. A message whose fate is unknown is given two minutes, then the model is switched back. If switching back fails it is tried again at every snapshot.
- **D4 Never silently another model.** If Rakazo refuses the model, the message is not sent. If he is already working, the picker says that a message joins the reply he is writing, and offers no cloud model. If he starts to work between the choice and Send, the message joins as well, and the message box says that the model was not used.
- **D5 Stay.** With "Stay in the cloud until I switch back" the model is set at once and the stored choice is empty. A model chosen in Rakazo itself looks the same, because the view reports what Rakazo has.
- **D6 "This Mac" must be true.** The view offers a choice only when the account's main model is Rakazo's local one. Otherwise there is no mark and no picker.
- **D7 Which models.** `agent-models.json` in the agent's private folder lists them as `provider/id`; without it, each connected account's own model is offered. Only connected accounts count.
- **D8 Check-ins.** Rakazo has one model per agent, so a check-in that starts during a cloud reply uses it too. The picker's note says what leaves the Mac.
- **D9 `MailReview` replaces `Triage` for the agent.** Coding chats keep `Triage`. Each mail is `{id, ask, from, due?, quote?, quoteBy?, url?, options[]}`. `due` is a date; the phone says Today or Tomorrow. `left[]` are groups with a count, and `options[]` of the card are for them.
- **D10 The agent decides the steps** (the owner's sign-off, 2026-12-26: a renewal offered "Ask for a draft"). The first version had fixed buttons for replies. Now a mail has `options[] {label, text?, url?}` written for it: `text` opens for editing first, `url` opens a page, anything else goes to him as `mail.act {id, choice, text?}`. The app knows no kind of mail and no kind of step. Its only own words are "Something else…", which sends the owner's words, and "What can I do?" when there are no steps. A decided mail shows the chosen label; for cards from before this change it is taken from the receipt.
- **D11 A step is an instruction, not a permission.** He carries it out with his tools; his instructions and Rakazo decide what he must ask before money or mail leaves.
- **D12 Answers survive.** Each answer is a receipt, so a decided mail stays decided after a restart, as in `Waiting`.

- **D14 A setting needs no bar** (the owner's request, 2026-12-26). The line warns about an exception. A lasting choice is no exception, so the box only shows a cloud where the laptop was. The setting is a sheet on his page; the picker in the box changes the same thing while a cloud model is the lasting choice, and offers nothing for one reply then. Nothing changes on the Mac.
- **D13 The Mac's model writes the card.** In the first try with Qwen4 none of 4 cards could be used: closing brackets in the wrong order, no last line, no actions. So a complete mail card is the one worked example he has, a rule near the top asks for it, and the daemon mends a card before the phone sees it: closing brackets only, and the known action of this card. A card that is sound is never touched. `TextDiff` is left out of his general cards when there is no room for all.

## Component inventory

| Element | Built from |
|---|---|
| Card, rows, divider, buttons, footer | `GenBlockCard` through `Card`, `piClickable`, `PiDivider`, `PiPrimaryButton`, `PiSecondaryButton`, `PiTextAction`, as `Waiting` |
| Quote | `palette.pageBg` on `PiShapes.cardInner`, as `Triage` |
| Editing a draft | `PiTextField`, as `Drafts` |
| Mark in the message box | a leading slot in `PiComposerField`, `PiIcon`, `piClickable` |
| Line on the message box | `Text`, `PiTextAction`, `PiDivider` in `PiComposerShell` |
| Picker | rows in the manner of `A2uiOptionRow`, `PiSwitch`, tokens of `PiSheet` |
| Row on his page and its sheet | `PageRow`, `PiSheet` with the heading of `DetailSheet`, the picker's own rows |

New shared part: the leading slot of `PiComposerField`.

## Risks

- A daemon that stops during a cloud reply leaves the model on until a daemon runs again; it then switches back.
- Two daemons run side by side after a rollout. Both read the stored choice from disk before acting, and switching back twice is harmless.
