## Decisions

- D1 OpenFreeMap: no key, which a public repo could not hide; no request limit; OpenStreetMap data. Google's map is free to load but needs a key, and its place details may not be shown beside another map. The address of the map source is in one place (`PiMapStyle`), so it can be replaced
- D2 MapLibre Native 13.8.1 (OpenGL), not MapLibre Compose, whose engine was replaced this month and is called experimental by its authors
- D3 The chat never holds a live map. A `MapSnapshotter` picture has a fixed height, so scrolling stays smooth; pictures are kept in a small cache that `PiMemoryTrimmer` clears. Nothing of the map library runs before the first map is drawn
- D4 The app computes the camera itself, so pins are placed at once and by tested code. Pins that would overlap share one marker ("1–5")
- D5 The style is the app's own, a few layers tinted from the palette. The map source is only asked for the area, never told which places are shown
- D6 The picture failing leaves the list usable and offers to try again
- D7 Routes open in Google Maps by link. No Google key
- D8 The agent gives coordinates only if he looked them up. A place without them is listed and not pinned
- D9 Dates, days left, totals and "today" are computed on the phone, so an old card stays true
- D10 Waiting, Places and Trip stay open after a tap. The others become a receipt that can be changed
- D11 No card is consent: buttons say "Draft", "Check", "Prepare". Rakazo asks before anything is sent or paid
- D12 The reference is in the daemon's agent section only (`agent-cards.ts`). If his instructions have little room, the general cards are left out before these
- D13 His chat is 378 dp wide when unfolded, so FamilyWeek has one layout. The map opens over the whole screen, with the list beside it when there is room

## Component inventory

| Element | Existing part |
|---|---|
| Every card | `GenBlockCard` |
| Buttons, small actions, choices | `PiPrimaryButton`, `PiSecondaryButton`, `PiTextAction`, `PiChip` |
| Check mark, radio, switch | `A2uiCheckMark`, `A2uiRadioMark`, `PiSwitch` |
| Rows | `piClickable`, `PiDivider`, `PiType` roles |
| Date for "Stop" | `A2uiDateTimeDialog` |
| Message box in the map | `PiComposerShell`, `PiComposerField`, `PiComposerSendButton` |
| Round close button | `piSurface` with `CircleShape` |
| Map picture, live map, pins | none exists: new shared `ui/map` |
