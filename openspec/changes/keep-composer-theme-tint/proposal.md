# Proposal

## Why

In tinted light themes such as Solarized Light and Gruvbox Light, the chat composer looks almost white next to the header capsule. Both start from `surfaceContainerHigh`, but the composer mixes in 32% pure white and draws a 55% pure white sheen on top, which washes out the theme's paper tint.

## What Changes

- In light themes, the composer uses the same surface colour as the header capsule.
- The unfocused sheen uses the page-tinted white already used for the header's highlight, at the same strength as before.
- Dark themes, the focus and bash tints, shadows and layout stay as they are.

## Capabilities

### New Capabilities

- `chat-composer-appearance`: How the chat composer's surface follows the active theme.

### Modified Capabilities

None.

## Impact

`ui/screens/ChatComposer.kt` and one instrumented test. No settings, theme files or protocol changes.
