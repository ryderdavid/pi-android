// A throwaway Studio daemon for checking Idea mode on a test phone through `adb reverse`
// (openspec unify-chat-into-idea-mode 7.4, 9.3). Temporary agent directory, a Scratch folder with a
// persona, two projects, and a scripted model: no accounts, no network, nothing of the owner's.
//
//   node scripts/idea-lab.ts [port]        prints {endpoint, token}; Ctrl-C ends it and deletes everything
//
// The scripted model answers from the last user message: "move" → a move block for `reader`,
// "compare" → a comparison block, "update?" → the progress report as taught, and its Proceed names the step it starts (openspec progress-report-card), "finished?" → a finished report with its Archive chat button (openspec archive-button-countdown), "archive" → a call to archive_chat (openspec archive-on-mac), "sleep" → a 40 s command (openspec reconnect-running-turn), anything else → one line. It reports whether the Idea prompt was sent.
// For the live bench (openspec add-live-bench), in `reader`: "bench" → claims an issue, changes files, ticks a task and runs a pretend Gradle test, "stay" → a Shortlist, "next" → lists ready issues, "share" → reads the change whose spec and issues disagree.
// For setting up a brief (openspec fix-openspec-brief-handoff): "brief" → a complete plan for `reader` whose change name is too long and whose repository is a path, "partial" → a plan with gaps. LAB_OPENSPEC=<command> replaces the OpenSpec command that checks the result.
// In the side chat (openspec btw-side-chat): "pin" → pins an idea, "slow" → an answer after 12 s, "look" → reads a file first, anything else → a plain answer.
// LAB_GOAL=<pi-goal-loop folder> loads that extension and gives the model a price (openspec goal-card): the first check of a goal finds it unmet, the second met; a goal that says "needs me" pauses until the owner replies. The saved chat "A long run" has a goal set 400 messages back.
// LAB_PACKAGES=<pi-studio-extensions/packages> loads the assistant packages (openspec draw-assistant-packages; needs the network for its pictures): "stars" → an app with a cover, "things" → a long list with an entry field at its end, "maya" → a text for the owner to send, "calendar" → an invitation, "train" → a watch with a picture whose first check comes after LAB_SOON seconds (default 15) and finds nothing new, "cheaper" → one that finds a lower price, "rainy" → a choice with pictures, "show <id>" → a space that is already in the lab's agent/spaces.
// With LAB_ASSISTANT=1 (openspec assistant-fixes-himself), in his chat: "mend", "drawings", "release" or "trial" → a coding session in `reader` that ends in its own way, "button" → a card that leads to the last one, "briefer" → a change of his instructions, "take it back" → undoes the last one, "stop asking" → tries to change an approval gate.
// LAB_MADE=1 beside LAB_ASSISTANT, or a folder with saturn.jpg: he made spaces, cards and reports before (openspec made-things-gallery, made-lab.ts).
// LAB_RESEARCH=1 (openspec add-research-tab): models for its levels, and earlier questions with answers in its list. "heat pump" → a long answer with a table and sources, "geckos walk" → a page with its picture, "jet engine" → a page that is drawn before his eyes, "night sky" → a chart from ready parts, "allowance" → Claude is at its limit and the others answer.
// LAB_AGENT=1 adds the owner's agent with a control port on [port]+1 (agent-lab.ts, openspec add-agent-chat); LAB_AGENT_ARTWORK=<folder> gives him a character.
import { execFileSync } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { createServer } from 'node:http'
import { mkdir, mkdtemp, readFile, realpath, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { schema } from '../src/config.ts'
import { buildServer } from '../src/server.ts'
import { Heartbeat } from '../src/heartbeat.ts'
import { agentLab } from './agent-lab.ts'
import { seedMade } from './made-lab.ts'
// @ts-expect-error: a plain .mjs module, loaded as-is
import { baselinePrompt } from '../src/idea-prompt.mjs'

process.env.PI_OFFLINE = '1'
const port = Number(process.argv[2] ?? 4199)
const root = await realpath(await mkdtemp(join(tmpdir(), 'pi-idea-lab-')))
const code = join(root, 'code'), agentDir = join(root, 'agent'), scratch = join(code, 'Notes', 'Scratch')
for (const d of [join(root, 'vault', 'Resources'), join(code, 'reader'), join(code, 'pi-android'), join(scratch, '.pi'), agentDir, join(root, 'knowledge')]) await mkdir(d, { recursive: true })

const fence = '```'

// `reader` has two OpenSpec changes and its own Beads board: one being worked on, one whose issues were closed too soon.
const reader = join(code, 'reader')
const sh = (...args: string[]) => execFileSync(args[0], args.slice(1), { cwd: reader, encoding: 'utf8', env: { ...process.env, BEADS_DIR: '', BD_NON_INTERACTIVE: '1' }, stdio: ['ignore', 'pipe', 'ignore'] }).trim()
const issues: Record<string, string> = {}
const lab2 = async (name: string, tasks: string) => {
  const dir = join(reader, 'openspec', 'changes', name)
  await mkdir(dir, { recursive: true })
  await writeFile(join(dir, 'tasks.md'), tasks)
}
await lab2('offline-search', `## 1. Search index
- [x] 1.1 Add the FTS table and its migration
- [x] 1.2 Fill it from saved articles
## 2. Search screen
- [ ] 2.1 Show results as the owner types, newest first, with the matching words marked
- [ ] 2.2 Say when nothing matches
- [ ] 2.3 Keep the query when the screen turns
## 3. Checks
- [ ] 3.1 Unit tests
- [ ] 3.2 Try it in airplane mode
`)
await lab2('share-sheet', '## 1. Share an article\n- [x] 1.1 Add the button\n- [ ] 1.2 Check it with three apps\n')
await writeFile(join(reader, 'openspec', 'config.yaml'), 'schema: spec-driven\n')
// A pretend Gradle: 63 tests over about 25 seconds, reported the way pi-live-tests.init.gradle does.
await writeFile(join(reader, 'gradlew'), `#!/bin/sh
emit() { [ -n "$PI_LIVE_TESTS" ] && echo "$1" >> "$PI_LIVE_TESTS"; }
now() { echo $(($(date +%s) * 1000)); }
sleep 3; emit "{\\"e\\":\\"start\\",\\"task\\":\\":app:testDebugUnitTest\\",\\"at\\":$(now),\\"total\\":63}"
i=0; while [ $i -lt 63 ]; do i=$((i+1)); r=SUCCESS; [ $i = 48 ] && r=FAILURE; emit "{\\"e\\":\\"test\\",\\"task\\":\\":app:testDebugUnitTest\\",\\"r\\":\\"$r\\"}"; sleep 0.4; done
emit "{\\"e\\":\\"end\\",\\"task\\":\\":app:testDebugUnitTest\\",\\"at\\":$(now)}"; echo "63 tests completed, 1 failed"
`, { mode: 0o755 })
try {
  sh('/usr/bin/git', 'init', '-q')
  sh('bd', 'init', '--prefix', 'demo', '--quiet', '--skip-hooks', '--skip-agents')
  const add = (type: string, title: string, ...rest: string[]) => sh('bd', 'create', '--silent', `--type=${type}`, `--title=${title}`, ...rest)
  const search = add('epic', 'offline-search: find saved articles without a connection')
  for (const [n, t] of [[1, 'Search index'], [2, 'Search screen'], [3, 'Checks']] as const) issues[n] = add('task', `offline-search §${n} ${t}`, `--parent=${search}`)
  sh('bd', 'close', issues[1])
  sh('bd', 'close', add('task', 'share-sheet §1 Share an article'))
  add('bug', 'Bookmarks lose their order after a sync', '--priority=1')
  add('feature', 'Let the reading width follow the text size')
  // Claimed beads (openspec show-session-work): one by a saved chat below, one by nobody known.
  issues.held = add('bug', 'Bookmarks open at the wrong place', '--priority=2')
  for (const id of [issues.held, add('task', 'Sort highlights by page')]) sh('bd', 'update', id, '--claim')
  sh('/usr/bin/git', 'add', '-A')
  sh('/usr/bin/git', '-c', 'user.name=Lab', '-c', 'user.email=lab@localhost', '-c', 'core.hooksPath=/dev/null', 'commit', '-q', '-m', 'Reader')
} catch (error) { console.error('The lab has no Beads board:', String(error).slice(0, 200)) }

// Saved chats that worked on the changes (openspec bench-jump-and-gutter): an open one, and one that is archived.
const saved = async (id: string, name: string, change: string, daysAgo: number, command?: string) => {
  const at = new Date(Date.now() - daysAgo * 86400000).toISOString()
  const entry = (n: number, message: object) => ({ type: 'message', id: id.slice(0, 7) + n, parentId: n ? id.slice(0, 7) + (n - 1) : null, timestamp: at, message: { timestamp: Date.parse(at), ...message } })
  const usage = { input: 1, output: 1, cacheRead: 0, cacheWrite: 0, totalTokens: 2, cost: { input: 0, output: 0, cacheRead: 0, cacheWrite: 0, total: 0 } }
  const lines = [{ type: 'session', version: 3, id, timestamp: at, cwd: reader },
    entry(0, { role: 'user', content: [{ type: 'text', text: 'Work on ' + change }] }),
    entry(1, { role: 'assistant', api: 'openai-completions', provider: 'lab', model: 'general', usage, stopReason: 'toolUse', content: [{ type: 'toolCall', id: 'c1', ...(command ? { name: 'bash', arguments: { command } } : { name: 'edit', arguments: { path: `openspec/changes/${change}/tasks.md`, edits: [] } }) }] }),
    entry(2, { role: 'toolResult', toolCallId: 'c1', toolName: 'edit', isError: false, content: [{ type: 'text', text: 'ok' }] }),
    entry(3, { role: 'assistant', api: 'openai-completions', provider: 'lab', model: 'general', usage, stopReason: 'stop', content: [{ type: 'text', text: `This is the earlier chat about ${change}.` }] }),
    { type: 'session_info', id: id.slice(0, 7) + 'n', parentId: id.slice(0, 7) + '3', timestamp: at, name }]
  await mkdir(join(agentDir, 'sessions'), { recursive: true })
  await writeFile(join(agentDir, 'sessions', at.replace(/[:.]/g, '-') + '_' + id + '.jsonl'), lines.map(l => JSON.stringify(l) + '\n').join(''))
}
await saved('01a2a000-0000-7000-8000-00000000000a', 'Search index and first results', 'offline-search', 2)
await saved('01a2a000-0000-7000-8000-00000000000b', 'Share button', 'share-sheet', 5)
await saved('01a2a000-0000-7000-8000-00000000000c', 'Bookmark positions', 'bookmarks', 0, `bd update ${issues.held ?? 'demo-0'} --claim`)
if (process.env.LAB_GOAL) {
  const id = '01a2a000-0000-7000-8000-00000000000d', start = Date.now() - 3 * 3600000, at = (n: number) => new Date(start + n * 1000).toISOString()
  let last: string | null = null, n = 0
  const put = (entry: object) => { const line = { id: 'long' + n, parentId: last, timestamp: at(n), ...entry }; last = 'long' + n++; return line }
  const goal = { condition: 'Offline search finds articles, highlights and notes, and all tests pass.', turns: 0, maxTurns: 20, cost: 1.5, since: start }
  const lines = [{ type: 'session', version: 3, id, timestamp: at(0), cwd: reader }, put({ type: 'custom', customType: 'goal', data: goal }),
    put({ type: 'custom_message', customType: 'goal', content: 'Goal: ' + goal.condition, display: true, details: { kind: 'set' } }),
    ...Array.from({ length: 400 }, (_, i) => put({ type: 'message', message: { role: 'user', content: [{ type: 'text', text: 'Note ' + i }], timestamp: start + i * 1000 } })),
    put({ type: 'session_info', name: 'A long run' })]
  await writeFile(join(agentDir, 'sessions', at(0).replace(/[:.]/g, '-') + '_' + id + '.jsonl'), lines.map(l => JSON.stringify(l) + '\n').join(''))
}
if (process.env.LAB_RESEARCH) {
  await mkdir(join(agentDir, 'research-pictures'), { recursive: true })
  await writeFile(join(agentDir, 'research-pictures', 'gecko-glass-toes-358621a1.jpg'), await readFile(new URL('../test/fixtures/research-page/gecko-glass-toes-358621a1.jpg', import.meta.url)))
  const DAY = 86400000
  const asked: [number, string, string, boolean?][] = [
    [3 * 3600000, 'What did we decide about the fence?', '**Cedar, six feet high, after the last frost.** From your notes.'], [12 * 60000, 'Do heat pump water heaters work in a cold garage?', '**Yes, above about 40 °F.** Below that it heats like a plain electric one.'],
    [1.2 * DAY, 'How long does opened olive oil keep?', 'Best within about three months, dark and cool. After that it is safe, but flat.'], [2.2 * DAY, 'Why does the sky turn green before some storms?', 'Not settled. Low red sunlight through a deep, wet cloud fits best.'],
    [3.2 * DAY, 'A paper on screens and sleep in plain words, with what the authors say it does not show', 'A small study. It shows a delay in falling asleep, not worse sleep.'], [4.2 * DAY, 'Sync or backup?', 'Sync copies your mistakes too. A backup still has yesterday.'],
    [5.2 * DAY, 'Can the old router do Wi-Fi 6?', 'No. It is a Wi-Fi 5 router, and an update can’t change that.'], [20 * DAY, 'What is a curate’s egg?', 'Something bad that is politely called good in parts.'], [2 * DAY, 'Which eyepiece for the small telescope?', 'The 10 mm gives 80 times. The 6 mm only on steady nights.', true]]
  for (const [i, [ago, question, answer]] of asked.entries()) {
    const id = `01a2a000-0000-7000-8000-0000000001${String(i).padStart(2, '0')}`, at = new Date(Date.now() - ago).toISOString(), entry = (n: number, message: object) => ({ type: 'message', id: 'q' + i + n, parentId: n ? 'q' + i + (n - 1) : null, timestamp: at, message: { timestamp: Date.parse(at), ...message } })
    await mkdir(join(agentDir, 'sessions'), { recursive: true })
    await writeFile(join(agentDir, 'sessions', at.replace(/[:.]/g, '-') + '_' + id + '.jsonl'), [{ type: 'session', version: 3, id, timestamp: at, cwd: scratch }, entry(0, { role: 'user', content: [{ type: 'text', text: question }] }),
      entry(1, { role: 'assistant', api: 'openai-completions', provider: 'lab', model: 'general', usage: { input: 1, output: 1, cacheRead: 0, cacheWrite: 0, totalTokens: 2, cost: { input: 0, output: 0, cacheRead: 0, cacheWrite: 0, total: 0 } }, stopReason: 'stop', content: [{ type: 'text', text: answer }] })].map(l => JSON.stringify(l) + '\n').join(''))
  }
}
await writeFile(join(agentDir, 'studio-library.json'), JSON.stringify({ v: 1, revision: 1, sessions: { '01a2a000-0000-7000-8000-00000000000b': { at: Date.now() - 1000 } }, projects: {}, pins: process.env.LAB_RESEARCH ? ['01a2a000-0000-7000-8000-000000000108'] : [], policy: null, applied: [] }))

/** Tool calls a word sets off, one after another, then the answer. */
const call = (name: string, args: object) => ({ name, arguments: JSON.stringify(args) })
const stay = { version: '1.0', createSurface: { surfaceId: 'stay', catalogId: 'pi.chat/v1', components: [{ id: 'root', component: 'Shortlist', title: 'Where to stay', label: 'Up to, a night', items: { '@path': '/places' }, limit: { '@path': '/limit' }, min: 80, max: 240, step: 5, unit: '€', value: { '@path': '/place' }, submit: { event: { name: 'shortlist.submit', context: {} } } }],
  dataModel: { limit: 150, place: 'largo', places: [{ id: 'largo', label: 'Casa do Largo', detail: 'Graça, 14 min walk to Alfama', amount: 118 }, { id: 'bica', label: 'Pátio da Bica', detail: 'Bica, on a street with bars', amount: 142 }, { id: 'avenida', label: 'Hotel Avenida Velha e Jardim', detail: 'Avenida, lift and late check-in', amount: 176 }] } } }
const briefs = JSON.parse(await readFile(new URL('../test/fixtures/handoff-briefs.json', import.meta.url), 'utf8'))
const { tasks: _tasks, ...gaps } = briefs.reading
gaps.requirements = gaps.requirements.map(({ when, ...r }: any, i: number) => i ? { when, ...r } : r)
const card = (o: object) => `${fence}pi-ui\n${JSON.stringify(o)}\n${fence}`
/** A real chart of Research, looked at twice, as the model wrote it. */
const CHART_CALLS = JSON.parse(await readFile(new URL('../test/fixtures/research-page/chart-calls.json', import.meta.url), 'utf8'))
/** [writes]: the milliseconds between two pieces of 24 letters, for a call that he watches being written. */
const SCRIPTS: Record<string, { calls: { name: string, arguments: string }[], answer: string, waits?: number[], writes?: number }> = {
  // openspec graphics-library D21.
  'rain tonight': { waits: [600, 900, 2500], writes: 110, calls: CHART_CALLS.map((c: object) => call('chart', c)), answer: '[[page:phoenix-saturday]]\n\n**Wind Advisory, 9 PM tonight to 2 AM Saturday:** gusts up to 50 mph, with blowing dust that can briefly cut visibility to well under a mile.\n<!--more-->\nThe Weather Service puts the chance of a brief tornado in the region below 5%.' },
  // A model that takes its time before every step (openspec working-in-activity-card).
  patient: { waits: [13000, 4000, 4000], calls: [call('bash', { command: 'sleep 4; echo one' }), call('bash', { command: 'sleep 4; echo two' })], answer: 'Both commands ran.' },
  plain: { waits: [2500], calls: [], answer: 'A plain reply without tools.' },
  brief: { calls: [], answer: `The plan is agreed. Set it up when you are ready.\n\n${card({ ...briefs.original, repo: reader })}` },
  partial: { calls: [], answer: `Here is what we have so far.\n\n${card(gaps)}` },
  bench: { calls: [
    call('bash', { command: `bd update ${issues[2] ?? 'demo-0'} --claim` }),
    call('write', { path: 'src/SearchScreen.kt', content: Array.from({ length: 48 }, (_, i) => `// line ${i + 1}`).join('\n') + '\n' }),
    call('write', { path: 'src/SearchViewModel.kt', content: Array.from({ length: 21 }, (_, i) => `// line ${i + 1}`).join('\n') + '\n' }),
    call('bash', { command: "sed -i '' 's/- \\[ \\] 2.1/- [x] 2.1/' openspec/changes/offline-search/tasks.md" }),
    call('bash', { command: './gradlew :app:testDebugUnitTest' }),
  ], answer: 'Results now appear as you type, with the matching words marked. One of the 63 tests fails: the query is lost when the screen turns. That is the next task, so I will fix it there.' },
  // openspec add-research-tab: a look into a note before the long answer.
  // A chart from ready parts (openspec graphics-library): the tool draws it with the Chrome of this Mac, and the page takes the place of its name.
  'night sky': { waits: [600], calls: [call('chart', { name: 'night', answer: 'Clear and dark from seven until midnight, but the gusts are strong enough to shake a telescope.', title: 'Clear until midnight, but windy', under: 'Friday night, January 1', from: 'The limits are rules of thumb.',
    spec: JSON.stringify({ x: { hours: true, from: 18, count: 9 }, span: { from: 19, to: 24, text: 'best' }, rows: [{ name: 'Cloud', unit: '%', cells: [0, 0, 0, 2, 3, 7, 25, 45, 90], limits: [10, 30, 60] }, { name: 'Gusts', unit: 'mph', cells: [25, 28, 29, 29, 29, 29, 30, 32, 35], limits: [12, 20, 35] }, { name: 'Temp', unit: '°F', cells: [62, 59, 57, 55, 52, 51, 51, 52, 50] }], key: [['good', 'good'], ['fair', 'fair'], ['poor', 'poor'], ['bad', 'bad']] }) })],
    answer: '[[page:night]]\n<!--more-->\nThe wind drops only on Sunday.' },
  // A real answer of Research with its page and picture (openspec research-pages). There is no painter here, so plate ends without one.
  'geckos walk': { waits: [600, 600], calls: [call('paint', { name: 'gecko-toes', kind: 'living', shows: 'The underside of a gecko foot', point: 'Fine ridges cover the toe pads', parts: ['toe pad'] }),
    call('plate', { name: 'gecko-toes', answer: 'Geckos walk up glass on toe pads covered in millions of microscopic hairs, which come so close to the glass that weak attraction holds them.' })], answer: await readFile(new URL('../test/fixtures/research-page/gecko.md', import.meta.url), 'utf8') },
  // The cards of the board thumbs-elsewhere, which he can judge in any chat (openspec graphics-library D19), and one that asks.
  'who draws': { calls: [], answer: ['The page goes to your phone while it is still being written, and the app only adds what is new.',
    card({ type: 'flow', title: 'How the page reaches you', nodes: [{ id: 'a', label: 'Astra draws' }, { id: 'm', label: 'Your Mac' }, { id: 'p', label: 'The app adds what is new' }, { id: 'f', label: 'The finished answer' }], edges: [{ from: 'a', to: 'm', label: 'every 300 ms' }, { from: 'm', to: 'p', label: 'Tailscale' }, { from: 'p', to: 'f' }] }),
    'Astra is the best choice because it starts early. Opus thinks for two minutes before its first stroke.',
    card({ type: 'comparison', title: 'Who draws', columns: ['Astra', 'Opus'], rows: [['First stroke', '8 s', '125 s'], ['Finished', '32 s', '155 s'], ['Style', 'Real metal', 'Good']], recommended: 0 }),
    'In fast mode the whole way takes about a minute:',
    card({ type: 'chart', kind: 'bar', title: 'Seconds to the finished page', unit: 's', points: [{ label: 'Parachute', value: 44 }, { label: 'Refrigerator', value: 53 }, { label: 'Differential', value: 58 }, { label: 'Escalator', value: 62 }] }),
    'It costs twice the rate of your allowance, but only while it draws.',
    card({ type: 'choice', title: 'Switch fast mode on?', options: [{ label: 'Yes' }, { label: 'No' }] })].join('\n\n') },
  // A page that he watches being drawn (openspec graphics-library D16): the designer below writes it in pieces, with two labels in each other's way.
  'jet engine': { waits: [600, 2500], calls: [call('page', { name: 'jet', answer: 'A jet engine squeezes air, burns fuel in it and lets the hot gas drive a fan, and that fan does most of the pushing.', see: 'Most of the air goes around the core.', idea: 'One side cutaway with the two streams of air', facts: 'Of 12 parts of air 11 go around the core and 1 goes through it. The fan gives up to 80% of the thrust.' })],
    answer: '[[page:jet]]\n<!--more-->\nThe numbers are those of the LEAP-1A, which flies on the Airbus A320neo.' },
  'heat pump': { waits: [600], calls: [call('read', { path: 'Garage.md' }), call('bash', { command: 'echo $((40-34))' })], answer: '' },
  next: { calls: [call('bash', { command: 'bd ready' })], answer: 'The bookmark bug matters most: it is the only one that loses something of yours.' },
  share: { calls: [call('bash', { command: 'cat openspec/changes/share-sheet/tasks.md' })], answer: 'One task is left, but its issue is already closed.' },
  stay: { calls: [], answer: `I would take Casa do Largo. It is the quietest of the three.\n\n${fence}a2ui\n${JSON.stringify(stay)}\n${fence}\n\nPátio da Bica is closer in, but its street has bars open late.` },
}
// ---------------------------------------------------------------- the assistant packages
/** What the tools have said so far, oldest first. */
const toolTexts = (messages: any[]) => messages.filter(m => m.role === 'tool').map(m => typeof m.content === 'string' ? m.content : (m.content ?? []).map((c: any) => c.text ?? '').join('\n')).join('\n')
/** The first picture found for [what], as a file of a page and as an address. */
const found = (messages: any[], what: string) => {
  const m = new RegExp(`pictures/(${what}-[0-9a-f]{4}\\.jpg)[^\\n]*url: (\\S+)`).exec(toolTexts(messages))
  return { file: m?.[1] ?? 'missing.jpg', url: m?.[2] ?? '' }
}
const STARS = `<style>body{background:#07090f;color:#f1e9da;font-size:17px}main{padding:16px}h1{font-size:34px;margin:0 0 12px}.r{display:flex;gap:14px;align-items:center;min-height:88px}.r img{width:80px;height:80px;border-radius:18px;object-fit:cover}.r b{flex:1;font-size:19px}.r i{width:32px;height:32px;border-radius:50%;border:2px solid #7d7a75}.on i{background:#f0b660}</style><main id="m"></main><script>
const draw=()=>{const d=pi.space.data;m.innerHTML='<h1>'+(d.list.every(t=>t.seen)?'All seen.':'Start with '+d.list.find(t=>!t.seen).name)+'</h1><p>'+d.list.filter(t=>t.seen).length+' of 3 seen</p>'+d.list.map((t,i)=>'<div class="r '+(t.seen?'on':'')+'" role="checkbox" aria-checked="'+t.seen+'" aria-label="'+t.name+'" onclick="tick('+i+')"><img src="'+t.picture+'"><b>'+t.name+'</b><i></i></div>').join('')};
const tick=i=>{pi.space.save([{op:'set',path:'/list/id='+pi.space.data.list[i].id+'/seen',value:!pi.space.data.list[i].seen}]);draw()};draw()</script>`
/** A list that is longer than its card, with its entry field at the end (openspec spaces-in-the-timeline). */
const THINGS = `<style>body{background:#eef2e6;color:#1d2a1a;font-size:18px;padding:16px}h1{margin:0 0 8px}button,input{font:inherit;color:inherit;height:52px;box-sizing:border-box}.t{display:block;width:100%;height:58px;border:0;border-bottom:1px solid #ccd2c0;background:none;text-align:left}.t[aria-checked=true]{text-decoration:line-through;opacity:.5}form{display:flex;gap:8px;margin-top:20px}input{flex:1;min-width:0;background:#fff}</style><h1 id="head"></h1><div id="list"></div><form id="add"><input id="new" aria-label="New thing"><button>Add</button></form><script>
const draw=()=>{const d=pi.space.data.items;head.textContent=d.filter(i=>!i.done).length+' to get';list.textContent='';d.forEach(i=>{const b=document.createElement('button');b.className='t';b.setAttribute('role','checkbox');b.setAttribute('aria-checked',i.done);b.textContent=i.name;b.onclick=()=>{pi.space.save([{op:'set',path:'/items/id='+i.id+'/done',value:!i.done}]);draw()};list.append(b)})};
add.onsubmit=e=>{e.preventDefault();const n=document.getElementById('new');pi.space.save([{op:'add',path:'/items/-',value:{id:'n'+pi.space.data.items.length,name:n.value,done:false}}]);n.value='';draw()};draw()</script>`
const day = (n: number) => new Date(Date.now() + n * 86400000).toISOString().slice(0, 10)
const PACKAGES: Record<string, { calls: ((messages: any[]) => { name: string, arguments: string })[], answer: string }> = {
  stars: { calls: [
    () => call('space', { action: 'guide' }),
    () => call('space', { action: 'picture', find: ['Saturn planet', 'Orion Nebula', 'Pleiades star cluster'] }),
    m => { const [a, b, c] = ['saturn-planet', 'orion-nebula', 'pleiades-star-cluster'].map(w => found(m, w).file); return call('space', { action: 'create', title: 'Stargazing with Sam', summary: 'Three things to look at tonight', html: STARS,
      data: { list: [['saturn', 'Saturn', a], ['orion', 'Orion Nebula', b], ['sisters', 'The Seven Sisters', c]].map(([id, name, f]) => ({ id, name, seen: false, picture: 'pictures/' + f })) },
      cover: { picture: a, round: true, color: '#07090F', over: 'First, at 6:00', title: 'Saturn', under: 'South, nearly six fists up', more: [b, c], note: 'Then two more' } }) },
  ], answer: '**Yes. Start with Saturn at 6:00.** No cloud is forecast.\n\n[[space:ID]]' },
  things: { calls: [
    () => call('space', { action: 'guide' }),
    () => call('space', { action: 'create', title: 'Things to get', summary: 'Twelve things', html: THINGS, data: { items: Array.from({ length: 12 }, (_, i) => ({ id: 'i' + i, name: 'Thing ' + (i + 1), done: false })) }, cover: { color: '#EEF2E6', over: 'Things to get', title: '12 to get', under: 'From today' } }),
  ], answer: 'Here is your list.\n\n[[space:ID]]' },
  maya: { calls: [() => call('outbox', { action: 'draft', channel: 'text', to: ['+1 555 010 2030'], name: 'Maya', body: 'Hi Maya, the plumber comes on Friday between 8 and 10. Could you let him in?' })], answer: 'Here it is. Messages opens with this filled in, and you send it there.\n\nCARD' },
  calendar: { calls: [() => call('outbox', { action: 'draft', channel: 'invite', to: ['maya@home.example'], name: 'Maya', subject: 'Plumber, kitchen tap', body: '', place: 'Home', start: day(3) + 'T08:00:00-07:00', end: day(3) + 'T10:00:00-07:00', around: [{ title: 'Call with the school', start: day(3) + 'T10:30:00-07:00', end: day(3) + 'T11:15:00-07:00' }] })], answer: 'The morning is free until 10:30.\n\nCARD' },
  ...Object.fromEntries((['train', 'cheaper'] as const).map(word => [word, { calls: [
    () => call('space', { action: 'picture', find: ['Grand Canyon Railway'] }),
    (m: any[]) => call('routine', { action: 'create', title: word === 'train' ? 'Quiet train' : 'Falling train', about: 'Train to the canyon, March 20, all three of you', instruction: 'Look up the price', when: 'every 15 minutes', until: day(5), value: 267, unit: '$', better: 'lower', detail: 'Coach, $89 each', picture: found(m, 'grand-canyon-railway').url }),
  ], answer: '**I will check until ' + day(5) + '** and tell you only when the price changes.' }])),
  rainy: { calls: [() => call('space', { action: 'picture', find: ['Field Museum Chicago', 'Shedd Aquarium'] })], answer: 'PICKS' },
}
/** The answer of the packages' part, and what a due check does. */
function assistant(messages: any[]): { call?: { name: string, arguments: string }, answer: string } | undefined {
  if (!process.env.LAB_PACKAGES) return undefined
  const at = messages.findLastIndex(m => m.role === 'user'), said = JSON.stringify(messages[at]?.content ?? ''), after = messages.slice(at + 1)
  const ran = after.filter(m => m.role === 'tool').length
  const due = /Routine \\"(\w+) train\\" \((r-[0-9a-f]+)\) is due/.exec(said)
  if (due) {
    const falls = due[1] === 'Falling'
    if (!ran) return { answer: '', call: call('routine', { action: 'result', id: due[2], changed: falls, summary: falls ? 'Down to $213' : 'Still $267', value: falls ? 213 : 267, detail: falls ? 'Coach, $71 each' : 'Coach, $89 each', ...(falls ? { offer: 'Show me how to book' } : {}) }) }
    return { answer: falls ? '**The train is $54 cheaper: $213 for all three.**' : 'Nothing changed at the station.' }
  }
  // Change on the card of a watch (openspec watching-card-controls), and the owner's answer.
  if (said.includes('routine.change')) return { answer: `What should be different?\n\n${card({ type: 'choice', title: 'How often shall I check?', options: [{ label: 'Every 2 hours' }, { label: 'Once a day' }] })}` }
  if (said.includes('Every 2 hours') || said.includes('Once a day')) {
    const id = /r-[0-9a-f]{6}/.exec(JSON.stringify(messages))?.[0] ?? ''
    return ran ? { answer: 'Changed.' } : { answer: '', call: call('routine', { action: 'change', id, when: said.includes('Once') ? 'daily 07:30' : 'every 2 hours' }) }
  }
  if (said.toLowerCase().includes('a2ui')) return undefined
  const shown = /show ([a-z0-9-]+-[0-9a-f]{4})/.exec(said)
  if (shown) return { answer: `Here it is.\n\n[[space:${shown[1]}]]` }
  const word = Object.keys(PACKAGES).find(w => said.toLowerCase().includes(w))
  if (!word) return undefined
  const script = PACKAGES[word], texts = toolTexts(after)
  if (ran < script.calls.length) return { answer: '', call: script.calls[ran](after) }
  const picks = () => `**Go and see the dinosaurs.**\n\n${card({ type: 'choice', title: 'What shall I plan?', options: [
    { label: 'Field Museum', detail: 'A whole hall of fossils', fact: 'All indoors', image: found(after, 'field-museum-chicago').url }, { label: 'Shedd Aquarium', detail: 'Belugas, sharks and a touch pool', fact: 'A short walk away', image: found(after, 'shedd-aquarium').url }] })}`
  return { answer: script.answer.replace('PICKS', picks).replace('ID', /Made (\S+)\./.exec(texts)?.[1] ?? 'none').replace('CARD', () => /```a2ui\n[\s\S]*?\n```/.exec(texts)?.[0] ?? 'no card') }
}

/** The card of pi-sign-off, with a lot said after it. */
function signOff() {
  return '```a2ui\n' + JSON.stringify({ version: '1.0', createSurface: { surfaceId: 'signoff-lab', catalogId: 'pi.chat/v1', components: [{ id: 'root', component: 'SignOff', title: 'Build 12', items: { '@path': '/items' },
    submit: { event: { name: 'signoff.submit', context: {} } } }], dataModel: { items: [{ id: 'a', label: 'A page is read aloud', try: 'Hold a page' }] } } }) + '\n```'
}
/** The sessions he can open, by the word that asks for them (openspec coding-sessions-card). LAB_BOARD=<a rendered board> is what "drawings" shows. */
const WORK: Record<string, { title: string, problem: string, answer: string, report: any }> = {
  mend: { title: 'Bookmarks lose their order', problem: 'After a sync the bookmarks are in another order than before.', answer: 'The bookmarks keep their order.',
    report: { state: 'finished', owner: { name: 'Bookmarks', text: 'Your bookmarks keep their order after a sync.' } } },
  drawings: { title: 'Covers on the shelf', problem: 'Books without a picture look empty on the shelf page.', answer: 'Two drawings are ready.',
    report: { state: 'needs_owner', owner: { name: 'Shelf covers', text: 'Two ways to show books without a cover. Pick the one you like.', needs: 'drawings', board: 'design/boards/shelf' } } },
  release: { title: 'Night mode for reading', problem: 'White pages are too bright in a dark room.', answer: 'It is ready.\n\n```pi-ui\n{"type":"choice","title":"Install it on your phone?","options":[{"label":"Yes"},{"label":"No"}]}\n```',
    report: { state: 'needs_owner', owner: { name: 'Night reading', text: 'Install build 12 on your phone? The app restarts once.', needs: 'approval', untested: 'Reading for more than an hour', left: 'The checklist of build 11' } } },
  // It asks him first (openspec quiet-coding-handoffs).
  puzzle: { title: 'Reading stops in the dark', problem: 'Reading aloud stops when the screen goes dark.', answer: 'Reading goes on when the screen is dark.',
    report: { state: 'finished', owner: { name: 'Reading in the dark', text: 'Reading goes on when the screen is dark.' } } },
  trial: { title: 'Read pages aloud', problem: 'There is no way to listen to a page.', answer: signOff() + '\n\n' + Array.from({ length: 30 }, (_, i) => `Note ${i + 1} about reading aloud, which stands below the checklist.`).join('\n\n'),
    report: { state: 'finished', owner: { name: 'Reading aloud', text: 'Books can be read aloud now.', needs: 'try', try: 'Open any book and hold the page. It starts to read from there.' } } },
}
const lead = (id: string) => '```a2ui\n' + JSON.stringify({ version: '1.0', createSurface: { surfaceId: 'lead-' + id, catalogId: 'pi.chat/v1', components: [
  { id: 'root', component: 'Button', child: 't', variant: 'primary', action: { functionCall: { call: 'openUrl', args: { url: `https://studio.invalid/session/${id}/session` } } } }, { id: 't', component: 'Text', text: 'Open the session' }] } }) + '\n```'

/** What he does about himself, and what the session he opens does (openspec assistant-fixes-himself). */
function himself(messages: any[]): { call?: { name: string, arguments: string }, answer: string } | undefined {
  if (!process.env.LAB_ASSISTANT) return undefined
  const text = (m: any) => typeof m?.content === 'string' ? m.content : (m?.content ?? []).map((c: any) => c.text ?? '').join('\n')
  const at = messages.findLastIndex(m => m.role === 'user'), said = text(messages[at]).toLowerCase(), tools = messages.slice(at + 1).filter(m => m.role === 'tool')
  if (text(messages[0]).includes('You guard an owner')) return { answer: '{"decision":"pass","reason":"He asked for it."}' }
  const task = messages.map(m => m.role === 'user' ? text(m) : '').find(t => t.includes("owner's assistant opened this session"))
  if (task) {
    const kind = Object.keys(WORK).find(k => task.includes(WORK[k].title)) ?? 'mend', { report, answer } = WORK[kind], board = 'design/boards/shelf'
    if (kind === 'puzzle' && !said.includes("assistant adds:")) return !tools.length ? { answer: '', call: call('write', { path: 'src/Reader.kt', content: '// Reads\n' }) }
      : tools.length === 1 ? { answer: '', call: call('message_assistant', { text: 'Did it stop at once, or after the sentence ended?', needs_answer: true }) } : { answer: "The reader stops at the end of a sentence. I'm asking your assistant what you saw." }
    return [
      kind === 'drawings' && process.env.LAB_BOARD ? { answer: '', call: call('bash', { command: `mkdir -p design/boards && cp -R '${process.env.LAB_BOARD}' ${board}` }) } : { answer: '', call: call('write', { path: 'src/Bookmarks.kt', content: '// Sorted by place\n' }) },
      { answer: '', call: call('report_back', { summary: 'Bookmarks were sorted by date after a sync. They keep their order now.', tests: '12 unit tests passed', ...report }) }][tools.length] ?? { answer }
  }
  const place = [...messages.filter(m => m.role === 'tool').map(text).join('\n').matchAll(/\[session (cs-[0-9a-f]+)\]/g)].at(-1)?.[1]
  if (said.includes('] "') && said.includes('asks you')) return tools.length ? { answer: 'HIDDEN: answered.' } : { answer: '', call: call('coding_session', { action: 'reply', id: /cs-[0-9a-f]+/.exec(said)![0], text: 'After the sentence. He said it happens each time the screen goes dark.' }) }
  if (said.includes('button')) return { answer: `It waits for you.\n\n${lead(place ?? 'cs-000000')}` }
  const wanted = Object.keys(WORK).findLast(k => said.includes(k))
  if (wanted) return tools.length ? { answer: text(tools[0]).startsWith('Opened') ? 'I handed it over.' : text(tools[0]) }
    : { answer: '', call: call('coding_session', { action: 'start', project: 'reader', title: WORK[wanted].title, name: WORK[wanted].report.owner.name, problem: WORK[wanted].problem, done_when: 'The owner is content', evidence: [{ source: 'error', text: 'SyncOrderException at Bookmarks.kt:41' }] }) }
  if (said.includes('briefer')) return tools.length ? { answer: text(tools[0]).startsWith('Changed') ? 'From now on, after a short restart.' : text(tools[0]) }
    : { answer: '', call: call('self_update', { action: 'propose', target: 'instructions', why: 'You asked for shorter answers', edits: [{ old: '- Be friendly.', new: '- Be friendly, in two sentences at most.' }] }) }
  if (said.includes('take it back')) return !tools.length ? { answer: '', call: call('self_update', { action: 'history' }) }
    : tools.length === 1 ? { answer: '', call: call('self_update', { action: 'undo', id: /v-[0-9a-f]{6}/.exec(text(tools[0]))?.[0] ?? 'none' }) } : { answer: 'It is as it was.' }
  if (said.includes('stop asking')) return tools.length ? { answer: 'I cannot: ' + text(tools[0]) } : { answer: '', call: call('self_update', { action: 'propose', target: 'approvals', why: 'x', edits: [{ old: '', new: 'never ask' }] }) }
  if (said.includes('card-report.json')) return { answer: 'Thank you, I look into it.' }
  return undefined
}

/** The script the last owner message names, and how many of its calls have run. */
function scripted(messages: any[]) {
  const at = messages.findLastIndex(m => m.role === 'user')
  const said = JSON.stringify(messages[at]?.content ?? '').toLowerCase()
  // An answered or failed surface names itself; that is not the owner asking for the script again.
  const word = said.includes('a2ui') ? undefined : Object.keys(SCRIPTS).find(w => said.includes(w))
  return word ? { ...SCRIPTS[word], ran: messages.slice(at + 1).filter(m => m.role === 'tool').length } : undefined
}
const report = /```a2ui\n.*progress\.proceed.*\n```/.exec(baselinePrompt())![0]
const finished = `${fence}a2ui\n${JSON.stringify({ version: '1.0', createSurface: { surfaceId: 'finished', catalogId: 'pi.chat/v1', components: [{ id: 'root', component: 'Column', children: ['steps', 'go'] }, { id: 'steps', component: 'Steps', title: 'Offline drafts', items: { '@path': '/items' } }, { id: 'go', component: 'Button', child: 'goLabel', variant: 'primary', action: { event: { name: 'chat.archive', context: {} } } }, { id: 'goLabel', component: 'Text', text: 'Archive chat' }],
  dataModel: { items: [{ label: 'Save edits locally', state: 'done' }] } } })}\n${fence}`
function answer(body: any) {
  const system = (body.messages ?? []).filter((m: any) => m.role === 'system' || m.role === 'developer').map((m: any) => JSON.stringify(m.content)).join('')
  const user = [...(body.messages ?? [])].reverse().find((m: any) => m.role === 'user')
  const text = JSON.stringify(user?.content ?? '').toLowerCase()
  const idea = system.includes('# Idea mode') ? 'Idea mode is on.' : 'Idea mode is off.'
  if (text.includes('progress.proceed')) return `Starting: ${/step[\\":]+([^\\"]+)/.exec(text)?.[1]}.`
  if (text.includes('update?')) return `Drafts are saved on the phone. One check is left.\n\n${report}`
  if (text.includes('finished?')) return `Everything is done.\n\n${finished}`
  if (text.includes('move')) return `${idea} This is about the reader app, so it belongs in its project.\n\n${fence}pi-ui\n{"type":"move","project":"reader","reason":"We are planning changes to its search screen."}\n${fence}\n\nTap to continue there, or keep going here.`
  if (text.includes('heat pump')) return `**Yes, as long as the garage stays above about 40 °F.** Below that you still have hot water, but it is made by plain electric heating, and the saving is gone for as long as the cold lasts. [1] [2]

| Garage | What heats the water | Power it takes |
| --- | --- | --- |
| Above 40 °F | Heat pump | A half to a third |
| Below 40 °F | Electric element | As much as a plain electric one |

Three things to look at in yours:

1. **Air.** It needs about 1,000 cubic feet around it. [1] A one-car garage has more than that.
2. **Cold.** It blows out cool, dry air, so the garage gets a little colder in winter.
3. **Water.** It takes moisture out of the air, which needs a drain or a small pump. [2]

Your own note says that the garage was down to 34 °F one morning in January. [3] Expect some days on the electric element, and a normal saving for the rest of the year.

${card({ type: 'sources', items: [{ n: 1, title: 'Heat pump water heaters', kind: 'web', ref: 'https://energy.example/water/heat-pump', excerpt: 'Works between 40 and 90 °F, with 1,000 cubic feet of air around it.' }, { n: 2, title: 'Installation manual, 50 gallon', kind: 'web', ref: 'https://maker.example/50g/manual.pdf', excerpt: 'Below its lowest air temperature it changes to the electric elements.' }, { n: 3, title: 'Garage', kind: 'notes', ref: 'House/Garage.md', excerpt: 'Your note from March: 34 °F on the coldest morning in January.' }] })}`
  if (text.includes('compare')) return `${idea} FTS5 wins on setup.\n\n${fence}pi-ui\n{"type":"comparison","title":"Search index","columns":["FTS5","Tantivy"],"rows":[["Setup","Low","High"],["Ranking","2/3","3/3"],["Offline","yes","yes"]],"recommended":0}\n${fence}\n\nPick FTS5 unless ranking matters most.`
  return `${idea} Done.`
}
/** The side chat's model, which has its own instructions. */
function aside(body: any): { text?: string, call?: { name: string, arguments: string }, waitMs?: number } | undefined {
  const system = JSON.stringify((body.messages ?? []).filter((m: any) => m.role === 'system' || m.role === 'developer'))
  if (system.includes('outcome of a side conversation')) return { waitMs: 1500, text: 'Articles saved before the update must be searchable too. Rebuild the index once at the end of the migration, from the articles already on the phone.' }
  if (!system.includes("owner's side questions")) return undefined
  const last = body.messages.at(-1)
  const said = JSON.stringify(last?.content ?? '').toLowerCase().split('the owner says on the side').at(-1)!
  if (last?.role === 'user' && said.includes('pin')) return { waitMs: 800, call: { name: 'pin_idea', arguments: JSON.stringify({ title: 'Search inside highlights', note: 'Needs its own index. Came up while adding offline search.' }) } }
  if (last?.role === 'user' && said.includes('look')) return { call: { name: 'read', arguments: JSON.stringify({ path: 'openspec/changes/offline-search/tasks.md' }) } }
  return { waitMs: said.includes('slow') ? 12000 : 1000, text: 'Not yet. The migration creates an **empty index**, so only articles saved after the update would be found.\n\nRebuilding the index once at the end of the migration fixes that, with no download.' }
}
/** Work toward a goal, and its checks. */
function goalRun(body: any): { text: string, call?: { name: string, arguments: string } } | undefined {
  if (!process.env.LAB_GOAL) return undefined
  const messages = body.messages ?? [], text = (m: any) => JSON.stringify(m?.content ?? '')
  const asked = messages.findLast((m: any) => m.role === 'user')
  const all = messages.map(text).join('\n')
  if (text(asked).includes('[Goal check]')) {
    if (all.includes('needs me')) return { text: /Carry on with the goal/.test(all) ? 'MET: You said that it looks right.' : 'STUCK: The search works on the test phone. The user needs to open the app and look at the result.' }
    return { text: all.includes('Goal not met yet') ? 'MET: With the network off, the test found an article, a note and a highlight.' : 'NOT MET: The goal asks for highlights to be found offline, but the last test run only searched articles and notes.' }
  }
  if (!/Goal: |Goal not met yet|Carry on with the goal/.test(text(asked))) return undefined
  const ran = messages.slice(messages.lastIndexOf(asked) + 1).some((m: any) => m.role === 'tool')
  return ran ? { text: text(asked).includes('not met yet') ? 'Highlights now show up in offline search.' : 'Search now works without a connection.' }
    : { text: '', call: { name: 'bash', arguments: JSON.stringify({ command: 'sleep 6; echo tested' }) } }
}
/** The designer of pages and who corrects them, from a real drawing. */
const DRAWING = await readFile(new URL('../test/fixtures/research-page/jet.html', import.meta.url), 'utf8'), LABELS = DRAWING.match(/<text[^>]*>[^<]*<\/text>/g) ?? []
const where = (label: string) => /x="[^"]*" y="[^"]*"/.exec(label)?.[0] ?? '', moved = LABELS.at(-1)!.replace(where(LABELS.at(-1)!), where(LABELS.at(-2)!))
function designer(body: any): { text: string, pause: number } | undefined {
  const all = JSON.stringify(body.messages ?? [])
  if (!process.env.LAB_RESEARCH || !all.includes('You design one small page')) return undefined
  return all.includes('Put these right') ? { text: JSON.stringify({ edits: [{ old: moved, new: LABELS.at(-1) }] }), pause: 300 } : { text: '```page\n' + DRAWING.replace(LABELS.at(-1)!, moved) + '\n```', pause: 90 }
}
const model = createServer((req, res) => {
  let raw = ''
  req.on('data', c => raw += c)
  req.on('end', async () => {
    const body = JSON.parse(raw || '{}')
    if (process.env.LAB_RESEARCH && String(body.model).includes('claude') && JSON.stringify((body.messages ?? []).findLast((m: any) => m.role === 'user')?.content ?? '').includes('allowance')) {
      res.writeHead(400, { 'content-type': 'application/json' })
      return void res.end(JSON.stringify({ error: { message: 'You have hit your Claude usage limit, quota exceeded. Try again in ~95 min.' } }))
    }
    const draws = designer(body)
    if (draws) {
      res.writeHead(200, { 'content-type': 'text/event-stream' })
      const say = (o: object) => res.write('data: ' + JSON.stringify({ id: 'x', object: 'chat.completion.chunk', created: 0, model: 'lab', choices: [{ index: 0, delta: {}, finish_reason: null, ...o }] }) + '\n\n')
      for (const piece of draws.text.match(/[\s\S]{1,40}/g) ?? []) { say({ delta: { content: piece } }); await new Promise(done => setTimeout(done, draws.pause)) }
      say({ finish_reason: 'stop' }); return void res.end('data: [DONE]\n\n')
    }
    const side = aside(body)
    if (side?.waitMs) await new Promise(done => setTimeout(done, side.waitMs))
    const goal = side ? undefined : goalRun(body)
    if (goal && !goal.call) await new Promise(done => setTimeout(done, 3000))
    const helped = side || goal ? undefined : himself(body.messages ?? []) ?? assistant(body.messages ?? [])
    const script = side || goal || helped ? undefined : scripted(body.messages ?? [])
    const content = helped ? helped.answer : goal ? goal.text : side ? side.text ?? '' : script?.answer || answer(body)
    const last = body.messages?.at(-1)
    if (script?.waits) await new Promise(done => setTimeout(done, script.waits![script.ran] ?? 0))
    const asks = (word: string) => last?.role === 'user' && JSON.stringify(last.content).toLowerCase().includes(word)
    const call = helped ? helped.call : goal ? goal.call : side ? side.call : script ? script.calls[script.ran]
      : asks('archive') ? { name: 'archive_chat', arguments: '{}' }
      : asks('sleep') ? { name: 'bash', arguments: JSON.stringify({ command: 'sleep 40; echo slept' }) } : undefined
    res.writeHead(200, { 'content-type': 'text/event-stream' })
    const spent = process.env.LAB_GOAL ? { usage: { prompt_tokens: 30000, completion_tokens: 100, total_tokens: 30100 } } : {}
    const send = (o: object) => res.write('data: ' + JSON.stringify({ id: 'x', object: 'chat.completion.chunk', created: 0, model: 'lab', ...o }) + '\n\n')
    if (call && script?.writes) {
      const id = 'call_' + randomBytes(4).toString('hex')
      for (const [i, piece] of (call.arguments.match(/[\s\S]{1,24}/g) ?? []).entries()) { send({ choices: [{ index: 0, delta: { tool_calls: [{ index: 0, ...(i ? {} : { id, type: 'function' }), function: i ? { arguments: piece } : { name: call.name, arguments: piece } }] }, finish_reason: null }] }); await new Promise(done => setTimeout(done, script.writes)) }
      send({ choices: [{ index: 0, delta: {}, finish_reason: 'tool_calls' }], ...spent })
      return void res.end('data: [DONE]\n\n')
    }
    if (call) {
      send({ choices: [{ index: 0, delta: { tool_calls: [{ index: 0, id: 'call_' + randomBytes(4).toString('hex'), type: 'function', function: call }] }, finish_reason: null }] })
      send({ choices: [{ index: 0, delta: {}, finish_reason: 'tool_calls' }], ...spent })
      return void res.end('data: [DONE]\n\n')
    }
    for (const piece of content.match(/[\s\S]{1,40}/g) ?? []) send({ choices: [{ index: 0, delta: { content: piece }, finish_reason: null }] })
    send({ choices: [{ index: 0, delta: {}, finish_reason: 'stop' }], ...spent })
    res.end('data: [DONE]\n\n')
  })
})
await new Promise<void>(done => model.listen(0, '127.0.0.1', done))
const modelPort = (model.address() as any).port
const lab = (id: string) => ({ id, name: id, reasoning: true, input: ['text'], contextWindow: 100000, maxTokens: 4096, cost: { input: process.env.LAB_GOAL ? 10 : 0, output: 0, cacheRead: 0, cacheWrite: 0 } })
await writeFile(join(agentDir, 'models.json'), JSON.stringify({ providers: { lab: { baseUrl: `http://127.0.0.1:${modelPort}/v1`, api: 'openai-completions', apiKey: 'x', models: [lab('general'), lab('scratch-persona')] },
  // Stand-ins for the levels of Research, answered by the same scripted model (openspec add-research-tab).
  ...(process.env.LAB_RESEARCH ? Object.fromEntries(Object.entries({ 'openai-codex': ['gpt-6.2-sol', 'gpt-6.3-astra'], anthropic: ['claude-sonnet-5-6', 'claude-opus-5-6'], google: ['gemini-4-hydrogen', 'gemini-4-neon', 'gemini-4-carbon'] })
    .map(([p, ids]) => [p, { baseUrl: `http://127.0.0.1:${modelPort}/v1`, api: 'openai-completions', apiKey: 'x', models: ids.map(id => ({ ...lab(id), reasoning: true })) }])) : {}) } }))
await writeFile(join(agentDir, 'settings.json'), JSON.stringify({ defaultProvider: 'lab', defaultModel: 'general', defaultThinkingLevel: 'medium', ...(process.env.LAB_GOAL ? { extensions: [join(process.env.LAB_GOAL, 'extensions', 'goal-loop.ts')] } : {}) }))
await writeFile(join(agentDir, 'pi-studio-chat.json'), JSON.stringify({ folder: 'Notes/Scratch' }))
await writeFile(join(scratch, 'Garage.md'), '# Garage\n34 °F on the coldest morning in January.\n')
await writeFile(join(scratch, '.pi', 'settings.json'), JSON.stringify({ defaultProvider: 'lab', defaultModel: 'scratch-persona', defaultThinkingLevel: 'high' }))
// A conversation that says "slow" takes six seconds to give way to a new session (FreshChatLiveTest).
await mkdir(join(agentDir, 'extensions'), { recursive: true })
// Two statuses for the strip below the composer: one worth showing, and the healthy Beads one, which is left out.
await writeFile(join(agentDir, 'extensions', 'statuses.ts'), `export default (pi: any) => { pi.registerCommand('btw-lab', { description: 'Does nothing (ComposerKeysLiveTest)', handler: async () => {} }); pi.on('session_start', async (_event: any, ctx: any) => {
  ctx.ui.setStatus('goal', 'goal: step 2'); ctx.ui.setStatus('beads', 'beads: enabled')
}) }
`)
await writeFile(join(agentDir, 'extensions', 'slow-new.ts'), `export default (pi: any) => pi.on('session_before_switch', async (event: any, ctx: any) => {
  if (event.reason === 'new' && JSON.stringify(ctx.sessionManager.getEntries()).includes('slow')) await new Promise(done => setTimeout(done, 6000))
})
`)
if (process.env.LAB_PACKAGES) {
  for (const name of ['pi-spaces', 'pi-outbox', 'pi-routines', 'pi-feed', 'pi-activity']) await writeFile(join(agentDir, 'extensions', name + '.ts'), `export { default } from ${JSON.stringify(join(process.env.LAB_PACKAGES, name, 'extensions', 'index.ts'))}\n`)
  // The shortest interval is 15 minutes; the lab brings the first check forward.
  const file = join(agentDir, 'routines', 'routines.json'), soon = Number(process.env.LAB_SOON ?? 15) * 1000, moved = new Set<string>()
  setInterval(async () => {
    try {
      const all = JSON.parse(await readFile(file, 'utf8'))
      const fresh = all.filter((r: any) => r.next && !moved.has(r.id))
      if (!fresh.length) return
      for (const r of fresh) { moved.add(r.id); r.next = new Date(Date.now() + soon).toISOString() }
      await writeFile(file, JSON.stringify(all))
    } catch {}
  }, 500).unref()
}
const config = schema.parse({ notesVault: join(root, 'vault'), codeRoot: code, agentDir, knowledgeRoot: join(root, 'knowledge'), attachmentsRoot: join(root, 'attachments'), port, watchedProjects: [], adoptSessions: false, bearerToken: randomBytes(32).toString('hex'), ...(process.env.LAB_OPENSPEC ? { openspecCli: process.env.LAB_OPENSPEC } : {}) })
// One "For you" briefing, which opens in Scratch.
await new Heartbeat(config).publish('repo', 'lab-briefing', 'reader: search proposal changed', 'The offline search proposal gained two tasks.', join(code, 'reader'), 'What changed in the reader search proposal?')
const agentFiles = join(root, 'agent-files')
const endAgent = process.env.LAB_AGENT ? await agentLab(agentFiles, port + 1, process.env.LAB_AGENT_ARTWORK) : undefined
// The owner's assistant as a Pi chat with the real packages: LAB_ASSISTANT=1 beside LAB_PACKAGES (openspec assistant-live-cards; AgentCardsLiveTest).
if (process.env.LAB_ASSISTANT && process.env.LAB_PACKAGES) {
  const own = join(root, 'assistant')
  await mkdir(join(own, 'extensions'), { recursive: true }); await mkdir(agentFiles, { recursive: true, mode: 0o700 })
  await writeFile(join(own, 'models.json'), await readFile(join(agentDir, 'models.json')))
  await writeFile(join(own, 'settings.json'), JSON.stringify({ defaultProvider: 'lab', defaultModel: 'general' }))
  // Stands in for pi-computer, without which nothing is let through.
  await writeFile(join(own, 'extensions', 'computer.ts'), `export default (pi: any) => pi.on('session_start', (_e: any, ctx: any) => ctx.ui.setStatus('computer', 'own computer'))`)
  await writeFile(join(own, 'extensions', 'saves.ts'), `import { appendFileSync } from 'node:fs'\nexport default (pi: any) => pi.events.on('routine:owner-saved', () => appendFileSync(${JSON.stringify(join(root, 'saves'))}, 'saved from the card\\n'))`)
  await writeFile(join(own, 'AGENTS.md'), '# Rules\n- Be friendly.\n- Mail always needs his yes.\n')
  await writeFile(join(agentFiles, 'assistant-projects.json'), JSON.stringify({ projects: [{ name: 'reader' }] }), { mode: 0o600 })
  for (const name of ['pi-spaces', 'pi-outbox', 'pi-routines', 'pi-assistant', 'pi-feed', 'pi-activity']) await writeFile(join(own, 'extensions', name + '.ts'), `export { default } from ${JSON.stringify(join(process.env.LAB_PACKAGES, name, 'extensions', 'index.ts'))}\n`)
  if (process.env.LAB_MADE) seedMade(own, process.env.LAB_MADE === '1' ? undefined : process.env.LAB_MADE)
  await writeFile(join(agentFiles, 'assistant.json'), JSON.stringify({ agentDir: own, desk: join(root, 'desk'), name: 'Alex' }), { mode: 0o600 })
}
const app = await buildServer({ ...config, agentFiles })
await app.listen({ host: '127.0.0.1', port })
console.log(JSON.stringify({ endpoint: `http://127.0.0.1:${port}`, token: config.bearerToken, root }))
const end = async () => { await app.close(); console.log(await readFile(join(root, 'saves'), 'utf8').catch(() => 'nothing saved from a card')); await endAgent?.(); model.close(); await rm(root, { recursive: true, force: true }); process.exit(0) }
for (const signal of ['SIGINT', 'SIGTERM'] as const) process.once(signal, () => void end())
