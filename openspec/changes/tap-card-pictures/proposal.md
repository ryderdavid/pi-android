# Proposal

## Why
"Gallery images should be tappable" (owner, 2027-01-01). A gallery, such as the eight photos of tornadoes in his chat, shows each photo cropped to a strip, and a tap on it does nothing.

## What Changes
- A tap on a picture in a card opens it in the viewer that every other picture of the app has: whole, to zoom, share and save. Swiping leads to the other pictures of the same card.
- A picture inside something that is tapped itself (a button, a link, the head of a fold, a choice) keeps doing what that does. So do the pictures of Feed, which open the story.

## Capabilities
### Modified Capabilities
- `generative-ui`: pictures of cards can be opened.

## Impact
`A2uiImages.kt`, `A2uiBasic.kt`, `A2uiElementCards.kt`, `A2uiSurfaceHost.kt`, `PiRoot.kt`. Nothing on the Mac. Pages that the assistant writes himself (spaces) are not changed.
