## Why
The owner finds the buttons of the coding sessions card heavy (2026-12-29). They are the shared parts, but each was stretched to 48 dp, the size of a touch area, where Feed and the builds card use the compact button.

## What Changes
- The button to a place is the compact shared button; "What to try" and "Details" have their normal height
- "Open session" in the details is compact too
- The card has the flat frame of the builds card and the session lists instead of the raised one
- The touch area stays 48 dp, and large text is not cut

## Impact
- Spec: `assistant-coding-sessions`
- `CodingCard.kt` and its test. App only. Issue: pia-qkuj
