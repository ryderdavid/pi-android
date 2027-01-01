// openspec weather-in-one-step: every service at once, the card filled in, and what is late left out.
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { CARD, registerWeather, skyOf, skySaid, spotOf, weatherAt } from '../src/weather-tool.ts'

const DAYS = ['2027-01-01', '2027-01-02', '2027-01-03', '2027-01-04', '2027-01-05', '2027-01-06', '2027-01-07']
const hours = DAYS.flatMap(d => Array.from({ length: 24 }, (_, h) => `${d}T${String(h).padStart(2, '0')}:00`))
const forecast = { timezone: 'America/Phoenix', current: { time: '2027-01-01T13:00', temperature_2m: 77.4, apparent_temperature: 71, weather_code: 0, is_day: 1, wind_speed_10m: 4.2, wind_gusts_10m: 20, relative_humidity_2m: 11 },
  daily: { time: DAYS, temperature_2m_max: [80, 59, 55, 58, 64, 68, 67], temperature_2m_min: [43, 42, 37, 50, 51, 54, 55], precipitation_probability_max: [2, 98, 4, 0, 0, 0, null], weather_code: [0, 95, 3, 3, 3, 0, 61], wind_gusts_10m_max: [34, 40, 7, 7, 7, 9, 9], sunrise: DAYS.map(d => d + 'T07:24'), sunset: DAYS.map(d => d + 'T17:30'), uv_index_max: [4, 2, 4, 4, 4, 4, 4] },
  hourly: { time: hours, temperature_2m: hours.map(() => 50), precipitation_probability: hours.map(() => 0), weather_code: hours.map((_, i) => i % 24 === 9 ? 3 : 1), wind_gusts_10m: hours.map(() => 5) } }
const places = { results: [{ name: 'Tucson', admin1: 'Arizona', country: 'United States', country_code: 'US', population: 542000, latitude: 32.22, longitude: -110.97 }, { name: 'Portland', admin1: 'Oregon', country: 'United States', country_code: 'US', population: 630000, latitude: 45.5, longitude: -122.7 }, { name: 'Portland', admin1: 'Maine', country: 'United States', country_code: 'US', population: 66000, latitude: 43.66, longitude: -70.26 }, { name: 'Paris', admin1: 'Île-de-France', country: 'France', country_code: 'FR', population: 2100000, latitude: 48.85, longitude: 2.35 }] }
const alert = (event: string, severity: string) => ({ properties: { event, severity, status: 'Actual', messageType: 'Alert', senderName: 'NWS Tucson AZ', ends: '2027-01-02T05:00:00-07:00', headline: event + ' issued', description: 'Gusts up to 65 mph.' } })
const world = (more: Record<string, any> = {}, asked: string[] = []) => async (url: string) => {
  asked.push(url); const name = new URL(url).searchParams.get('name')
  for (const [part, answer] of Object.entries({ geocoding: { results: places.results.filter(r => r.name === name) }, 'api.open-meteo.com': forecast, '/alerts/': { features: [alert('Wind Advisory', 'Moderate'), alert('High Wind Warning', 'Severe'), { properties: { ...alert('Test', 'Extreme').properties, status: 'Test' } }] }, '/points/': { properties: { forecast: 'https://api.weather.gov/gridpoints/TWC/1,2/forecast' } }, '/gridpoints/': { properties: { periods: [{ name: 'Tonight', isDaytime: false, startTime: '2027-01-01T18:00:00-07:00', shortForecast: 'Showers And Thunderstorms', detailedForecast: 'Showers after 11pm.' }, { name: 'Sunday', isDaytime: true, startTime: '2027-01-03T06:00:00-07:00', shortForecast: 'Mostly Sunny', probabilityOfPrecipitation: { value: 4 }, detailedForecast: 'Mostly sunny.' }] } }, ...more })) if (url.includes(part)) { if (answer instanceof Error) throw answer; return answer }
  throw Error('not asked for: ' + url)
}

test('the place: by name, with the state or country that he named, or none at all', async () => {
  assert.equal((await spotOf('Portland', world())).name, 'Portland, OR', 'the largest'); assert.equal((await spotOf('Portland, ME', world())).name, 'Portland, ME'); assert.equal((await spotOf('Portland, Maine', world())).latitude, 43.66)
  const paris = await spotOf('Paris, France', world()); assert.equal(paris.name, 'Paris, France'); assert.equal(paris.us, false)
  await assert.rejects(spotOf('Portland, TX', world()), /no Portland in TX\. Found: Portland, Oregon/); await assert.rejects(spotOf('Nowhere', world()), /No place called Nowhere/)
})

test('the card has full days, the gravest real warning, and the time where it is', async () => {
  const w = await weatherAt({ name: 'Tucson, AZ', latitude: 32.22, longitude: -110.97, us: true }, { days: 3, ask: world() })
  assert.deepEqual(w.data.warning, { what: 'High Wind Warning', until: 'Saturday 5 AM', by: 'NWS Tucson' }); assert.equal(w.data.temp, 77); assert.equal(w.data.zone, undefined, 'the card knows Phoenix'); assert.deepEqual(w.missing, [])
  assert.deepEqual(w.data.days, [{ date: '2027-01-01', high: 80, low: 43, rain: 2, sky: 'mainly clear' }, { date: '2027-01-02', high: 59, low: 42, rain: 98, sky: 'thunderstorm' }, { date: '2027-01-03', high: 55, low: 37, rain: 4, sky: 'mostly sunny' }])
  assert.match(w.facts, /tomorrow, Saturday, Jan 2: 59\/42°F, thunderstorm, rain 98%/); assert.match(w.facts, /Tonight: Showers after 11pm/); assert.match(w.facts, /Wind Advisory/); assert.ok(!/undefined|NaN|Test issued/.test(w.facts), w.facts)
})

test('one grey hour makes no grey day, and a likely storm is named', () => {
  const h = { time: hours, weather_code: hours.map((_, i) => i % 24 === 9 ? 3 : 0) }, sky = (worst: number, rain?: number) => skyOf('2027-01-03', worst, rain, '2027-01-03T07:24', '2027-01-03T17:30', h)
  assert.equal(sky(3, 0), 'clear'); assert.equal(sky(61, 10), 'clear'); assert.equal(sky(61, 80), 'slight rain'); assert.equal(sky(95), 'thunderstorm', 'nothing said about how likely')
})

test('what is late is left out and named; outside of the States only the forecast is asked for; without a forecast there is no card', async () => {
  const spot = { name: 'Tucson, AZ', latitude: 32.22, longitude: -110.97, us: true }, w = await weatherAt(spot, { ask: world({ '/alerts/': Error('late') }) })
  assert.deepEqual(w.missing, ['official warnings']); assert.equal(w.data.warning, undefined); assert.match(w.facts, /Not reached in time: official warnings/); assert.ok(!w.facts.includes('No official warnings now'), 'not known is not none')
  const asked: string[] = []; await weatherAt({ name: 'Paris, France', latitude: 48.85, longitude: 2.35, us: false }, { ask: world({}, asked) }); assert.equal(asked.length, 1)
  await assert.rejects(weatherAt(spot, { ask: world({ 'api.open-meteo.com': Error('api.open-meteo.com answered 503') }) }), /503/)
})

test('one call makes his card; without it the facts are still there', async () => {
  const tools: any = {}, shown: any[] = []; registerWeather({ registerTool: (t: any) => { tools[t.name] = t } }, world())
  const ctx = (outcome: any) => ({ executeTool: async (name: string, args: any) => { shown.push([name, args]); return outcome } })
  const out = await tools.weather.execute('1', { place: 'Tucson' }, undefined, undefined, ctx({ isError: false, result: { content: [{ type: 'text', text: 'Put [[element:93b77bd6]] on a line of its own in your reply.' }] } }))
  assert.deepEqual([shown[0][0], shown[0][1].action, shown[0][1].name, shown[0][1].data.days.length], ['element', 'show', CARD, 5]); assert.match(out.content[0].text, /then put \[\[element:93b77bd6\]\] on a line/); assert.equal(out.details.card, true)
  const none = await tools.weather.execute('1', { place: 'Tucson' }, undefined, undefined, ctx({ isError: true, result: { content: [{ type: 'text', text: 'There is no such element' }] } })); assert.match(none.content[0].text, /could not be made[\s\S]*Days:/); assert.equal(none.details.card, false)
})

test('the words of the National Weather Service as the card knows them', () => {
  for (const [short, rain, sky] of [['Showers And Thunderstorms', 100, 'thunderstorm'], ['Chance Rain Showers then Mostly Sunny', 20, 'mostly sunny'], ['Slight Chance Snow Showers', 15, undefined], ['Snow Showers Likely', 70, 'moderate snow fall'], ['Partly Sunny', 0, 'mostly cloudy'], ['Sunny', null, 'sunny'], ['Cloudy', 0, 'cloudy'], ['Patchy Fog then Sunny', 0, 'fog'], ['Heavy Rain', null, 'heavy rain']] as const) assert.equal(skySaid(short, rain), sky, short)
})
