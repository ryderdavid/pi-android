# What the app draws from this library

Change `openspec/changes/add-a2ui-chat-surfaces`. The library has 170 items (45 primitives, 116 composites,
9 canvas items). It is a menu: an item ships only when it reaches the Pi quality bar. Everything below is drawn
natively with Pi tokens; the model is taught exactly this list (`pi-remote-daemon/src/a2ui-catalog.ts`, which
must equal `PiChatCatalog.CUSTOM`; a test checks they match).

## Built: 16 basic + 35 `pi.chat/v1` components

**Basic catalog (16), Pi-themed:** Text, Image (D13: tool-result URLs load, others are tap-to-load), Icon, Row,
Column, List (vertical; horizontal is the carousel), Card, Tabs, Modal (a Pi sheet), Divider, Button (checks
disable it), TextField, CheckBox, ChoicePicker (radio, checkbox, chips, filter), Slider, DateTimeInput (Material 3
pickers in Pi colours). Video and AudioPlayer are left out until they play (D4).

| Library item(s) | Component | Notes |
|---|---|---|
| comparison | Comparison | Gen block reused; typed `pick` |
| steps-live | Steps | Gen block reused; ticks in place; Live chip; retry/skip on failed steps |
| radio-list (pi-ui choice) | Choice | pi-ui choice look; typed `submit {labels}` |
| bar-chart, line-area, scatter | Chart | Gen block reused; `select` by label |
| flow | Flow | Gen block reused; `select` by node |
| sketch | Sketch | Gen block reused; display only |
| brief | Brief | Gen block reused; "Set up change" keeps its consent flow |
| sources | Sources | Gen block reused |
| plan-approval | PlanReview | toggle, reorder (arrows), note; approve / revise |
| text-diff | TextDiff | accept or reject per hunk |
| confirm, destructive-confirm | Confirm | facts, consequences; risk high adds type-to-confirm |
| draft-picker | Drafts | pick, optional edit, use |
| number-stepper | Stepper | |
| range-slider | RangeSlider | Material 3 range slider in Pi colours |
| rating | Rating | stars or thumbs |
| ranking | Rank | drag from the grip only, arrows for TalkBack, 24 dp gutter (D15) |
| placement, quadrant | Quadrant | long-press to drag, accessibility move actions, 24 dp gutter (D15) |
| allocation | Allocate | Send only when the parts sum to the total |
| recurrence | Recurrence | writes an RRULE |
| date-range | DateRange | nights, maxNights |
| decision-matrix | DecisionMatrix | re-ranked on device as weights move |
| dot-vote | Votes | |
| timeline | Timeline | |
| entity-person, entity-company | Entity | |
| claim-verdict | Verdict | |
| task-progress | Task | live control; pause/resume steer; Stop is `session.abort` |
| email-triage | Triage | |
| slot-picker | Slots | revalidates a picked slot over `a2ui.call` (D11) |
| reminder | Reminder | |
| timer | Timer | live control; counts down locally |
| light | Light | live control; sends once on release |
| scenes | Scenes | live control |
| briefing | Briefing | |
| person-pick | PeoplePick | search as you type over `a2ui.call` (D11) |
| canvas-card (and its 8 kinds) | Canvas | summary card + locked-down full-height sheet (D8) |

Count: 51 renderers (16 basic + 35 custom), covering 47 of the library's 170 items once the basic primitives
they stand for are counted (row-column, carousel, tabs, sheet-modal, divider-section, text, icons, buttons,
text-field, multiline, slider, checkbox-list, radio-list, choice-chips, combobox, date, time).

## Not built yet, in the order they would come next

Chosen by value to a personal assistant chat. None was dropped for quality reasons; they were left for time.

1. **Inputs:** switch (`pi.Switch`), segmented, duration, scale, likert, tag-entry, amount + unit, color swatches,
   location pick (needs a places agent function), file-pick (needs attachment frames).
2. **Decisions and forms:** clarify (`pi.Ask`), question-flow, form-wizard, permission, this-or-that, signoff,
   undo-bar, auth-connect.
3. **Assistant:** email-draft, event-card, availability, contact-card, settings-inline, memory-review, digest,
   automation, quick-actions, suggested-replies, background-jobs, tool-timeline, handoff, usage, note-capture.
4. **Home and daily life:** thermostat, home-summary, energy-now, media, weather, tracking, itinerary, purchase,
   recipe, health readout, commute.
5. **Research and brainstorming:** answer-evidence, pros-cons, quote, key-figures, map-pins, reading-list,
   go-deeper, glossary, coverage, contradiction, idea-board, affinity, mind-map, prompt-deck, yes-and, outline,
   moodboard, question-tree, shortlist, assumptions, perspectives, citation-peek.
6. **Planning and data:** checklist, kanban, gantt, milestones, epic, agenda, goal, shopping, action-items,
   sparklines, kpi-delta, data-table, heatmaps, gauge, funnel, before-after, bullet, distribution.
7. **Primitives:** grid, accordion, badges, avatar stack, gallery, progress/skeleton, states, link-preview, facts,
   banner.
8. **Coding (light):** diff-card, test-results, build-status, terminal, command-approval, file-tree, pr-summary,
   error-explain. D12 leaves teaching these in Code to a later change.
