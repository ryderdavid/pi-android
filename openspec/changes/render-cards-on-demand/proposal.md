## Why
Avoid keeping a full Android VM alive to preview cards.

## What Changes
Render validated cards with an on-demand Paparazzi worker and retain existing fallback.

## Capabilities
### New Capabilities
- `card-preview-worker`: bounded local Compose rendering

## Impact
Debug tooling and remote daemon only.
