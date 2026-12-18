# Research notes: generative and agentic UI, December 2026

What each system does well and what the Pi library borrows from it. Notes are paraphrased. "Read" means the page was fetched during this work; "URL only" means the link was located by search but the notes rest on general knowledge and should be re-checked before relying on details.

## A2UI v1.0 (the target protocol)

- Spec, read: https://a2ui.org/specification/v1.0-a2ui/
- Basic catalog, read: https://a2ui.org/specification/v1.0-basic-catalog-implementation-guide/
- Launch post, read: https://developers.googleblog.com/en/a2ui-10-build-delightful-fast-reliable-agentic-experiences/
- 0.9 to 1.0 differences, read: https://dev.to/gde/what-changes-with-the-a2ui-10-release-31eo
- Renderer list, read: https://a2ui.org/ecosystem/renderers/

What matters for Pi:

- Messages agent to renderer: `createSurface` (may carry `components` and `dataModel` inline in 1.0), `updateComponents`, `updateDataModel` (JSON Pointer `path`, `value`; null removes), `deleteSurface`, plus `callRendererFunction` and `agentFunctionResponse`. Every message carries `"version":"1.0"`.
- Messages renderer to agent: `action` (`name`, `surfaceId`, `sourceComponentId`, `timestamp`, `context`, optional `userMessage`, `catalogId`, `metadata`), `callAgentFunction`, `rendererFunctionResponse`, `error`.
- Component tree is a flat list; one component has id `root`; children are referenced by id; list children can be a template `{path, componentId}`.
- Bindings: `{"@path": "/x"}`, function calls `{"@call": "formatString", "args": {...}}`, `${/path}` interpolation, `@index` inside templates.
- 18 basic components: Text, Image, Icon, Video, AudioPlayer, Row, Column, List, Card, Tabs, Modal, Divider, Button, TextField, CheckBox, ChoicePicker, Slider, DateTimeInput. Functions: required, regex, length, numeric, email, formatString, formatNumber, formatCurrency, formatDate, pluralize, openUrl, and, or, not.
- Validation is declarative (`@checks` with condition and message); a failing check on a Button disables it. This is what makes on-device form validation possible with no round trip.
- 1.0 removed theme from the wire: styling belongs to the host. That suits Pi's token system.
- 1.0 lets each component name its own `catalogId`, so basic and Pi components mix in one surface. Catalogs can carry Markdown `instructions` for the model and nesting rules (`allowedParents`, `allowedChildren`).
- Bidirectional functions are new in 1.0. The library uses `callAgentFunction` for search-as-you-type pickers, free/busy lookups and slot revalidation.
- Accessibility attributes `live` and `hidden` exist on components; the library uses `live: polite` on progress and steps.
- `sendDataModel` attaches the surface's data model to outgoing messages; Pi can leave it off and rely on action context.
- Launch-post demos worth opening for patterns: Homeward (real estate), an investing companion, Riviera Home (smart home), GenUI Clinic, Vital Loop (vitals), the Lynx GenUI playground (a two-day trip planner). The post also describes an options card and an editable review card used before a long generation; `pi.Review` is modelled on that.

Android renderers:

- uny/a2ui-compose, read: https://github.com/uny/a2ui-compose . Targets v1.0 only; modules a2ui-core, a2ui-compose, a2ui-material3, optional markdown. Custom renderers are registered alongside the Material 3 basic set. Caveats from its README: 0.x API, Video and AudioPlayer do not play, Tabs and Modal hold state the agent cannot set, Tabs surfaces need explicit bounds.
- androidx A2UI Compose, read: https://developer.android.com/develop/ui/compose/agentic/implement-components . `A2uiComponent` objects declare typed `A2uiProperty` values and implement `isReady` and `Content`; `properties.bind`, `bindUpdater` (two-way; null when the agent passed a literal) and `dispatchAction`. The launch post says the Compose library is at 0.9.1 with 1.0 to follow.

## Flutter GenUI SDK

Read: https://docs.flutter.dev/ai/genui/components . Catalog of `CatalogItem`s (name, schema, builder), a `SurfaceController` that processes A2UI messages, and an observable `DataModel` so only bound widgets rebuild. Borrowed: the adapter shape (catalog item = schema + builder) and the rule that typing updates the model locally while only explicit actions reach the agent.

## CopilotKit and AG-UI

Read: https://www.copilotkit.ai/blog/the-three-kinds-of-generative-ui . Dojo, URL only: https://dojo.ag-ui.com/langgraph/feature/agentic_chat . Their static / declarative / fully generated split maps onto Pi's COMPOSITE / PRIMITIVE composition / CANVAS tiers, with the same warning that fully generated UI is hardest to keep consistent and safe. Borrowed from the Dojo feature list: human-in-the-loop plan editing, tool-based generative UI, shared state between agent and UI. Pi keeps its own frame protocol and does not adopt AG-UI.

## OpenAI Apps SDK

Read: https://developers.openai.com/apps-sdk/concepts/ui-guidelines . Display modes inline card, inline carousel, fullscreen, picture-in-picture. Borrowed rules: at most two actions on an inline card, no nested scrolling or tabs-as-navigation inside a card, carousels of 3 to 8 items with one action each, fullscreen keeps the composer available, a pinned live view for ongoing sessions (Pi's task control above the composer).

## MCP Apps

Read: https://blog.modelcontextprotocol.io/posts/2026-01-26-mcp-apps/ . `ui://` resources rendered in a sandboxed iframe with JSON-RPC over postMessage; the UI can call tools, update model context and send follow-up messages; hosts can require consent for UI-initiated calls. Borrowed: the whole Canvas tier bridge (`pi.canvas.*` messages), consent on artifact-initiated actions, and example use cases (dashboards with drill-down, configuration wizards, document review, maps, 3D).

## Microsoft Adaptive Cards

Read: https://adaptivecards.io/explorer . Inputs (Text, Number, Date, Time, Toggle, ChoiceSet), FactSet, ColumnSet, Table, and actions Execute, Submit, OpenUrl, ShowCard, ToggleVisibility; cards can refresh themselves. Borrowed: FactSet as `pi.Facts`, ShowCard and ToggleVisibility as `pi.Disclosure`, input labels and error messages as first-class, refresh as in-place update.

## Slack Block Kit

Read: https://docs.slack.dev/reference/block-kit/block-elements . A long list of elements including date, time and datetime pickers, radio and checkbox groups, multi-selects, overflow menus, number, email and URL inputs, file input, feedback buttons, icon buttons and an AI citation element. Borrowed: typed inputs for email and number, overflow menus, feedback buttons, citation as an element.

## Discord components

Read: https://docs.discord.com/developers/components/reference . Layout (action row, section with accessory, separator, container), content (text display, thumbnail, media gallery up to 10, file) and interactive components (buttons, selects for strings, users, roles and channels, modal-only text input, file upload, radio and checkbox groups). Borrowed: section with an accessory, the 1-to-10 media gallery, entity-typed selects (person picker).

## Google Chat cards v2

Read: https://developers.google.com/workspace/chat/api/reference/rest/v1/cards . decoratedText with a trailing switch or button, selectionInput in several styles including multi-select fed by a data source, dateTimePicker, chipList, grid, columns, carousel, collapsible sections, a fixed footer with primary and secondary buttons, input validation, autocomplete suggestions. Borrowed: row with trailing control (inline settings), collapsible sections, fixed footer on every block chrome, remote-fed multi-select.

## AI Elements (Vercel / shadcn)

Read (first part): https://elements.ai-sdk.dev/llms.txt ; also https://ui.shadcn.com/docs/ai-elements . Components for chat itself: chain of thought, checkpoint, confirmation (tool approval with accepted and rejected states), context usage, inline citation, plan, sources, suggestions, task, tool. Borrowed: confirmation states and receipts, the collapsed reasoning trace, context and cost card, inline citation pills.

## assistant-ui Tool UI

Read: https://github.com/assistant-ui/tool-ui . 26 JSON-driven components: plan, progress tracker, option list, parameter slider, preferences panel, question flow, citation, geo map, item carousel, link preview, stats display, terminal, weather, chart, code block, code diff, data table, message draft, social post previews, approval card, order summary, media. Choices persist as receipts. Borrowed heavily: question flow, parameter sliders (decision matrix, allocation), approval card and order summary (confirm, purchase), receipts after answering, message draft.

## Google Research: generative UI, Gemini dynamic view

Read: https://research.google/blog/generative-ui-a-rich-custom-visual-interactive-user-experience-for-any-prompt/ . The model writes whole interactive pages (HTML, CSS, JS) with tool access, long system instructions and post-processing; raters preferred it to plain text and markdown, close to expert-built pages when speed is ignored. Examples: an interactive gallery, probability explorers, event planning, fractals, children's maths games, an RNA transcription explainer. Borrowed: the Canvas tier examples (simulation, explainer, story, game) and the idea that a post-processor should repair output before display.

## Claude inline visuals and artifacts

Read: https://claude.com/blog/claude-builds-visuals . Inline visuals are temporary aids in the conversation; artifacts are durable outputs in a side panel. Examples: a compound-interest curve you can manipulate, a clickable periodic table, weather, recipes. Borrowed: the inline versus canvas distinction, recipe steps, scrubbable explainers.

## Vercel AI SDK generative UI

URL only: https://ai-sdk.dev/docs/ai-sdk-ui/generative-user-interfaces . Tool calls map to React components, with a loading state while the tool runs and the result rendered in place. Borrowed: one component per tool result, with pending, ready and error states.

## OpenUI (Thesys C1)

Read (thin): https://www.openui.com/docs . A compact line-oriented language that renders progressively as each line arrives and costs fewer tokens than JSON. Borrowed: line-at-a-time progressive rendering as a goal for the streaming rules; worth watching alongside A2UI Express, the compact inference format mentioned in the 1.0 launch post.

## Platform references (URL only)

- Apple HIG, Live Activities: https://developer.apple.com/design/human-interface-guidelines/live-activities and snippets: https://developer.apple.com/design/human-interface-guidelines/snippets . Borrowed: glanceable live state for tasks, timers, deliveries; small result views with one or two actions.
- Material 3 components: https://developer.android.com/design/ui/mobile/guides/components/material-overview . Borrowed: date and time pickers, sliders and range sliders, segmented buttons, bottom sheets, snackbar with undo.
- Telegram bots: https://core.telegram.org/bots/features . Borrowed: inline keyboards as quick-action rows, reply suggestions, location and contact sharing as explicit user acts.
- Raycast UI: https://developers.raycast.com/api-reference/user-interface . Borrowed: list with detail, action panels, searchable pickers.

## Not researched

Perplexity answer cards, Linear and Notion inline AI, Arc and Dia, Rabbit and other assistant devices, Thesys C1's own component list (the docs now redirect to OpenUI), and the six A2UI partner demos themselves (links are recorded above but the apps were not opened). Ideas attributed to them are not used in this library.
