# Pi generative UI library

An artboard library of generative-UI components for the Pi Android fork's Chat mode, designed against A2UI v1.0.

- `site/index.html` : open this. Self-contained pages (only Google Fonts is fetched), one per board, with a dark/light toggle. Mocks are interactive; the dashed box under each shows the data-model write or action event the renderer would emit.
- `project/` : the same boards as a Design canvas (`canvas.json` plus one `.dc.html` per artboard).
- `catalog.json` : every component with tier, category, props, A2UI sketch, actions, streaming, accessibility and sources.
- `RESEARCH.md` : what each researched system does well, with links.
- Sources: `lib.py` (tokens, icons, CSS, the one event handler), `c01_…c11_*.py` (components), `composed.py` (composed surfaces and overview), `build.py`.

Rebuild: `python3 build.py`. Refresh artboard heights: `python3 measure.py && python3 build.py`. Checks: `python3 shots.py` (412 and 840 px, light and dark; reports overflow, clipping, console errors) and `python3 interact.py`.

`pi.css` is a copy of `docs/design/chat-mode/pi.css` from the fork; `lib.py` reads the fork's copy when present.
