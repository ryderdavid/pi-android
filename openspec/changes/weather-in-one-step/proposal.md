# Weather in one step

## Why
The owner asked Research "What's the weather like tomorrow in Tucson?" and waited 37 seconds ("far too long to draw for such a simple request"). The model wrote its own query for two services, one address was wrong and it asked again (12.6 and 5.9 s), read how the weather card works, and typed the values in. The card had three days, one without a low.

## What Changes
- A tool `weather` in Research and with the assistant: place, forecast, official warnings and the forecast in words are asked for at the same time, each with a limit, and the owner's own card (`WeatherNow`) is filled in from the answers.
- The model names the place and says the answer. It looks nothing else up for the weather of the next seven days.

## Impact
`pi-remote-daemon/src/weather-tool.ts`, `idea-extension.mjs`. The Mac only. Beads: pia-mhx2.
