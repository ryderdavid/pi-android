# Everyday cards for the agent

## Why

The agent's cards are good at asking the owner to choose. They are weak at places, at days, and at following something until it is done, which is most of what he does. The owner's own Muse pages (a trip, a day out) show the shape that works: a map with numbered places, opening hours, what is booked and what is not.

## What Changes

- Ten cards: Places, DayOut, Trip, Waiting, Watch, Deadline, BuyCheck, Offers, FamilyWeek, Proof
- Places shows a still map in the chat. A tap opens a live map with details, a route in Google Maps, and a message box
- The map is drawn by MapLibre from OpenFreeMap, in the theme's colours, without an account or key
- Only the agent is taught these cards. Coding chats keep their instructions, but can draw the cards

## Capabilities

### New Capabilities

- `agent-cards`: the ten cards, the map, and what the agent is told about them

## Out of Scope

- Pinning a card to the top of the chat
- Turn-by-turn directions, live traffic, saving places to Google Maps
- A card that buys, sends, books or changes a calendar
