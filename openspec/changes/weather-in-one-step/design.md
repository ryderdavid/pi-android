# Design

- **D1. His card stays his.** The tool calls the tool `element` (`ctx.executeTool`), which draws the version of `WeatherNow` that he has now. Without the card, or if it refuses, the facts go to the model and the answer is in words.
- **D2. At the same time, with limits:** place 4 s, forecast 7 s, warnings and words 4 s. Only the forecast is needed. What is late is left out and named, and "no warnings" is never said when they were not reached.
- **D3. Sources:** Open-Meteo for place, now, days and hours anywhere. In the States the National Weather Service for warnings, words and the sky of each day, so that card and sentence do not contradict each other. Elsewhere the sky of a day is that of most daylight hours, since the service names the worst one.
- **D4. No cache.** A fetch takes about a second, and old weather is worse than that.
