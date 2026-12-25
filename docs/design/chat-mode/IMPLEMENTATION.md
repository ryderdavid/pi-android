# Chat mode (retired)

Chat is no longer a separate mode. Since `openspec/changes/unify-chat-into-idea-mode` every session is an
ordinary Pi session, the former Chat workspace is **Scratch**, and the visuals below are taught by
**Idea mode** (the light bulb in the composer), in any session. Read that change's proposal, design and
specs, and `docs/pi-studio.md` ("Scratch, projects and Idea mode"). The mockup is
`docs/design/idea-mode/Idea.html`.

The boards in this folder (`C-*`, `O-*`, `R-*`) still describe how generated blocks, sources, the canvas
pane and the handoff look. Where they show a Chat | Code switch, a read-only Chat, or "Start in Code",
they are out of date.

What the model is taught lives in `pi-remote-daemon/src/idea-prompt.mjs` (Mac) and, generated from it,
`app/src/main/assets/pi-extensions/pi-android-bridge/idea-prompt.generated.ts` (device). The block model
is `app/src/main/kotlin/app/pi/ui/genui/GenUiModel.kt`.

## `pi-ui` grammar

One JSON object per fence. Unknown `type`, invalid JSON after the fence has closed, or missing
required fields give `GenParse.Failed` and the "Could not draw this" card (error tint, with a
"Show source" toggle revealing the raw text). While the fence is still streaming (unterminated),
give `GenParse.Pending` and the "Drawing a comparison…" skeleton. Limits: 64 KiB per block, at most
12 columns, 40 rows, 24 options, 200 points, 40 nodes, 60 elements; clip silently beyond that.
Strings are plain text, never markdown or HTML.

    {"type":"comparison","title":"3 options","columns":["FTS5","Tantivy","In-memory"],
     "rows":[["Setup","Low","High","Low"],["Ranking","2/3","3/3","1/3"],["Past 10k","yes","yes","no"]],
     "recommended":0,"note":"On the device already.","sources":[1,2]}
    {"type":"steps","title":"Plan","items":[{"label":"Pick an index","state":"done"},
             {"label":"Sketch the search screen","state":"active","detail":"optional"},{"label":"Write the brief","state":"todo"}]}
    {"type":"choice","title":"What matters most?","multi":false,
     "options":[{"label":"Ship this week","detail":"Fewest moving parts"},{"label":"Best ranking"}]}
    {"type":"chart","title":"Index size","kind":"bar","unit":"MB","points":[{"label":"FTS5","value":3,"highlight":true},{"label":"Tantivy","value":9}],"note":"estimate"}
    {"type":"chart","kind":"scatter","xLabel":"setup effort","yLabel":"ranking quality","points":[{"label":"FTS5","x":1,"value":2}]}
    {"type":"flow","title":"Indexing","nodes":[{"id":"a","label":"Save article"},{"id":"b","label":"Write to index","highlight":true},{"id":"c","label":"Search offline"}],
     "edges":[{"from":"a","to":"b"},{"from":"b","to":"c","label":"on device"}]}
    {"type":"sketch","title":"search screen","elements":[{"el":"search","text":"kindle"},{"el":"row","lines":2,"thumb":true},
             {"el":"chips","items":["All","Unread"]},{"el":"button","text":"Search","primary":true},{"el":"divider"},{"el":"text","text":"No results"}],"note":"Low-fidelity on purpose."}
    {"type":"brief","title":"Offline search","repo":"reader","change":"add-offline-search","summary":"…",
     "why":"…","impact":"…","decisions":["Use SQLite FTS5"],"exclusions":["Ranking"],
     "requirements":[{"capability":"article-search","name":"Offline results","behavior":"…","when":"…","then":"…"}],
     "tasks":["Add ArticleFts table"],"sources":[1,2]}   ← setup needs all but exclusions, capability and sources; repo is a folder name, change at most 48 characters
    {"type":"sources","items":[{"n":1,"title":"Search ideas.md","kind":"notes","ref":"Reading list/Search ideas.md","excerpt":"…"},
             {"n":2,"title":"sqlite.org","kind":"web","ref":"https://sqlite.org/fts5.html"}]}
    {"type":"move","project":"reader","reason":"We are planning changes to its search screen."}

Rules for the look (see `R-Blocks`): one chrome for every block, reading like a Pi tool card: glyph,
name, meta on the right, card radius 16, hairline border, `cardBg`. Recommended column gets a
`selectedBg` band. A choice's Send button sends the chosen label(s) as an ordinary user message via
`LocalGenUiHost.reply`; when `canReply` is false, or once answered, the block is read-only. A choice of only Yes and No
is the question with two buttons; one tap replies, and any later message from the owner locks it. Charts use
the accent for the highlighted series and the thinking ramp colours for the rest. Flow v1 lays nodes
out top to bottom in node order with chevrons between them; an edge label sits beside its chevron.
Sketches are greyscale with dashed outline. The brief has an accent outline until started. A `move` block (Scratch only) has one button, "Continue in <project>", that is enabled only when the project is an available workspace; outside Scratch it is a plain record. Native
Compose only: no WebView. Use existing components from `app.pi.ui.components` (`PiCard`, `PiChip`,
`PiTag`, `PiPrimaryButton`, `PiSegmentedControl`, `PiIcons`…) and tokens from `PiTheme` / `PiSpacing` /
`PiType`; never hard-code a colour.
