// openspec add-research-tab, on real SDK hosts.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { mkdir, readFile, writeFile } from 'node:fs/promises'
import { dirname, join } from 'node:path'
import { studio, systemOf } from './studio-harness.ts'
import { WITHOUT_PACKAGES, conclusion } from '../src/research.ts'
import { Spare } from '../src/research-spare.ts'
import { levelOf, levelsFor } from '../src/research-levels.ts'
import { COMPOSE, assistantCards } from '../src/agent-cards.ts'
import { LOOK, SEE, mendViews } from '../src/research-views.ts'
// @ts-expect-error: a plain .mjs module, loaded as-is
import { RESEARCH_CARDS, researchPrompt } from '../src/research-prompt.mjs'
// @ts-expect-error: a plain .mjs module, loaded as-is
import { focusOptions, packageName, withoutPackages } from '../../app/src/main/assets/guest/sdk-host/focus.mjs'

test('a package is known by its name, wherever it comes from', () => {
  for (const [source, name] of [['npm:@hyxi/pi-openspec@2.3.0', '@hyxi/pi-openspec'], ['npm:pi-web-access', 'pi-web-access'], ['npm:pi-goal-loop@0.2.7', 'pi-goal-loop'],
    ['../../Code/pi-studio-extensions/packages/pi-beads', 'pi-beads'], ['/a/packages/pi-jobs/', 'pi-jobs'], ['git:github.com/a/pi-x@v1', 'pi-x']])
    assert.equal(packageName(source), name)
  assert.equal(packageName({ source: 'npm:pi-open-tui', extensions: [] }), 'pi-open-tui')
})

test('the settings of the owner are only seen differently, never written', () => {
  const file = { theme: 'x', packages: ['npm:pi-web-access', '../p/pi-beads'] }
  const own = { getGlobalSettings: () => structuredClone(file), getProjectSettings: () => ({}), getPackages: () => [...file.packages], setPackages: () => assert.fail('written'), setProjectPackages: () => assert.fail('written') }
  const seen = withoutPackages(own, ['pi-beads'])
  assert.deepEqual(seen.getGlobalSettings(), { theme: 'x', packages: ['npm:pi-web-access'] })
  assert.deepEqual(seen.getPackages(), ['npm:pi-web-access'])
  assert.throws(() => seen.setPackages(['npm:pi-web-access']), /coding chat/)
  assert.deepEqual(focusOptions({}, '/a'), {}, 'any other session is as it was')
})

test('a research session leaves the coding work out, and a project keeps it', async t => {
  const s = await studio(t)
  const agent = s.agentDir
  const pack = async (name: string, skill?: string) => {
    const dir = join(agent, 'packs', name); await mkdir(dir, { recursive: true })
    await writeFile(join(dir, 'package.json'), JSON.stringify({ name, version: '1.0.0', type: 'module', pi: { extensions: ['./index.mjs'], ...(skill ? { skills: ['./skills'] } : {}) } }))
    // Leaves a file, so that one that is loaded and then taken out would be noticed.
    await writeFile(join(dir, 'index.mjs'), `import { appendFileSync } from 'node:fs'\nexport default pi => { appendFileSync(${JSON.stringify(join(agent, 'ran'))}, process.cwd() + ' ${name}\\n'); pi.registerCommand('from-${name}', { description: 'x', handler() {} }) }\n`)
    if (skill) { await mkdir(join(dir, 'skills', skill), { recursive: true }); await writeFile(join(dir, 'skills', skill, 'SKILL.md'), `---\nname: ${skill}\ndescription: About ${skill}\n---\nText`) }
    return dir
  }
  const packages = [await pack('pi-beads'), await pack('pi-sign-off', 'sign-off'), await pack('pi-web-access'), await pack('pi-brand-new', 'something-new')]
  for (const skill of ['paseo-advisor', 'wiki-query']) { await mkdir(join(agent, 'skills', skill), { recursive: true }); await writeFile(join(agent, 'skills', skill, 'SKILL.md'), `---\nname: ${skill}\ndescription: About ${skill}\n---\nText`) }
  const file = join(agent, 'settings.json'), settings = JSON.stringify({ ...JSON.parse(await readFile(file, 'utf8')), packages }, null, 1)
  await writeFile(file, settings)
  await writeFile(join(agent, 'AGENTS.md'), 'ALWAYS COMMIT FINISHED WORK'); await writeFile(join(s.scratch, 'AGENTS.md'), 'HE LIKES SHORT ANSWERS')

  const research = await s.open('knowledge'); await research.turn('hello')
  const asked = systemOf(s.requests.at(-1))
  for (const here of ['HE LIKES SHORT ANSWERS', 'wiki-query', 'something-new']) assert.ok(asked.includes(here), here)
  for (const gone of ['ALWAYS COMMIT FINISHED WORK', 'paseo-advisor', 'sign-off</name>']) assert.ok(!asked.includes(gone), gone)
  const project = await s.open('repo:demo'); await project.turn('hello')
  const work = systemOf(s.requests.at(-1))
  for (const here of ['ALWAYS COMMIT FINISHED WORK', 'paseo-advisor', 'wiki-query']) assert.ok(work.includes(here), 'project: ' + here)

  const ran = (await readFile(join(agent, 'ran'), 'utf8')).trim().split('\n').map(l => l.split(' '))
  const of = (cwd: string) => [...new Set(ran.filter(r => r[0] === cwd).map(r => r[1]))].sort()
  assert.deepEqual(of(s.scratch), ['pi-brand-new', 'pi-web-access'], 'the others never ran')
  assert.deepEqual(of(join(s.code, 'demo')), ['pi-beads', 'pi-brand-new', 'pi-sign-off', 'pi-web-access'])
  assert.equal(await readFile(file, 'utf8'), settings, 'his settings are untouched')
})

test('every package on the list exists under that name', async () => {
  // A name that was changed would quietly bring the package back.
  const settings = await readFile(join(process.env.HOME!, '.pi/agent/settings.json'), 'utf8').catch(() => null)
  if (!settings) return
  const there = (JSON.parse(settings).packages ?? []).map(packageName)
  assert.deepEqual(WITHOUT_PACKAGES.filter(p => !there.includes(p)), [])
})

const all = ['low', 'medium', 'high', 'xhigh', 'max']
const m = (provider: string, id: string, supportedThinkingLevels = all) => ({ provider, id, name: id.toUpperCase(), supportedThinkingLevels })

test('each level is the newest model of its family, and a missing one is said and not replaced', () => {
  const services = levelsFor([m('openai-codex', 'gpt-6-sol'), m('openai-codex', 'gpt-6.2-sol'), m('openai-codex', 'gpt-6.10-sol'), m('openai-codex', 'gpt-6.3-astra', ['low', 'medium']),
    m('anthropic', 'claude-sonnet-5'), m('anthropic', 'claude-sonnet-5-6'), m('anthropic', 'claude-opus-4-8'), m('anthropic', 'claude-opus-5-6'), m('anthropic', 'claude-opus-4-20250514'),
    m('openrouter', 'claude-opus-9'), m('google-ai-ultra', 'gemini-4-carbon'), m('google', 'gemini-4-hydrogen'), m('google', 'gemini-4-neon')])
  const shown = Object.fromEntries(services.map(s => [s.id, s.levels.map(l => l.model && l.model.id + ' ' + l.effort)]))
  assert.deepEqual(shown, {
    chatgpt: ['gpt-6.10-sol low', 'gpt-6.10-sol medium', 'gpt-6.3-astra medium', null],
    claude: ['claude-sonnet-5-6 low', 'claude-sonnet-5-6 medium', 'claude-opus-5-6 medium', 'claude-opus-5-6 high'],
    gemini: ['gemini-4-hydrogen low', 'gemini-4-neon medium', null, null],
  }, 'Gemini never goes by the Ultra sign-in')
  assert.equal(services[2].levels[2].called, 'Carbon', 'the one that is missing has a name')
})

test('the level is known from the model and its effort', () => {
  assert.equal(levelOf('anthropic', 'claude-sonnet-5-6', 'medium').id, 'standard')
  assert.equal(levelOf('anthropic', 'claude-opus-5-6', 'medium').id, 'deep')
  assert.equal(levelOf('openai-codex', 'gpt-6.3-astra', 'high').id, 'deepest')
  assert.equal(levelOf('lmstudio', 'some/model', 'medium').id, 'standard', 'another model goes by its effort')
  assert.equal(levelOf(undefined, undefined, undefined).id, 'quick')
})

test('Research draws from the same instructions as the assistant, without what acts for the owner', () => {
  const text: string = researchPrompt({ web: 'local', own: '# Your own rules about cards\n- PHOTOS PLEASE' }), his = assistantCards()
  for (const card of RESEARCH_CARDS) { const about = his.split('\n').find(l => l.startsWith(`- ${card}:`)); assert.ok(about && text.includes(about), card) }
  for (const his of ['MailReview', 'Waiting', 'Offers', 'FamilyWeek', 'Proof', 'studio.invalid/session', 'act above']) assert.ok(!text.includes(his), his)
  assert.match(text, /QuickView with live:true/); assert.match(text, /PHOTOS PLEASE[\s\S]*no designer/)
  assert.doesNotMatch(researchPrompt({}), /designer/)
  assert.equal((text.match(/```/g) ?? []).length % 2, 0, 'every fence is closed')
})

test('it learns from the pictures it reads, and decides last what he should see', () => {
  const text: string = researchPrompt({ web: 'local', own: '# Your own rules about cards\n- PHOTOS PLEASE' })
  assert.ok(text.indexOf(LOOK) > 0 && text.indexOf(LOOK) < text.indexOf('# How it looks'), 'with how to work')
  assert.ok(text.indexOf(SEE) > text.indexOf('PHOTOS PLEASE'), 'after every rule about cards')
  assert.ok(!assistantCards().includes(SEE.slice(0, 60)) && assistantCards().includes(COMPOSE), 'the assistant is told what he was told')
})

const fenced = (o: object, spaces?: number) => '```a2ui\n' + JSON.stringify(o, null, spaces) + '\n```'
const row = (children: string[], ...parts: object[]) => ({ version: '1.0', createSurface: { surfaceId: 'answer-x', catalogId: 'pi.chat/v1', components: [{ id: 'root', component: 'Element', name: 'QuickView', version: 1, live: true, title: 'T', child: 'r' }, { id: 'r', component: 'Row', children }, ...parts] } })
const said = (id: string, weight?: number) => ({ id, component: 'Words', text: id, ...(weight === undefined ? {} : { weight }) })

test('a slip of the pen does not cost the whole view', () => {
  const partsOf = (text: string) => JSON.parse(/```a2ui\n(.*)\n```/.exec(text)![1]).createSurface.components
  assert.deepEqual(partsOf(mendViews('A.\n\n' + fenced(row(['a', 'c2', 'b'], said('a'), said('b')))))[1].children, ['a', 'b'], 'a part that is not there')
  assert.deepEqual(partsOf(mendViews(fenced(row(['a', 'b'], said('a', 240), said('b', 120))))).slice(2).map((p: any) => p.weight), [100, 50], 'the same shares')
  assert.deepEqual(partsOf(mendViews(fenced(row(['a', 'b'], said('a', 0), said('b', 4))))).slice(2).map((p: any) => p.weight), [0.01, 4])
  assert.equal(mendViews(`One.\n${fenced(row(['a'], said('a')), 1)}\nTwo.`), `One.\n${fenced(row(['a'], said('a')))}\nTwo.`, 'on one line')
  for (const same of ['plain', fenced(row(['a'], said('a', 6))), SEE, '```a2ui\n{"a":1}\n{"b":2}\n```']) assert.equal(mendViews(same), same)
})

test('in Research the mended answer is what the app gets and what is kept', async t => {
  const s = await studio(t), broken = fenced(row(['a', 'c2'], said('a')))
  s.says(broken)
  for (const [where, mended] of [['knowledge', true], ['repo:demo', false]] as const) {
    const chat = await s.open(where); await chat.turn('hello')
    const end = chat.frames.findLast(f => f.name === 'agent' && f.data?.type === 'message_end' && f.data.message?.role === 'assistant')!
    assert.equal(JSON.stringify(end.data.message.content).includes('c2'), !mended, where)
    const kept = await chat.call('session.snapshot', { messages: true })
    assert.equal(JSON.stringify(kept.data.messages.findLast((m: any) => m.role === 'assistant').content).includes('c2'), !mended, where + ', kept')
  }
})

test('the views it copies the making from can be drawn', () => {
  const views = [...SEE.matchAll(/^```a2ui\n(.+)\n```$/gm)].map(m => JSON.parse(m[1]).createSurface)
  assert.equal(views.length, 2)
  for (const { components } of views) {
    const ids = components.map((c: any) => c.id), used = components.flatMap((c: any) => [c.child, ...(c.children ?? [])].filter(Boolean))
    assert.equal(new Set(ids).size, ids.length); assert.deepEqual([...used].sort(), ids.filter((id: string) => id !== 'root').sort(), 'each part has its place')
    // The limits of the app (A2uiElements.kt).
    for (const s of components.flatMap((c: any) => c.shapes ?? [])) assert.ok(!s.d || s.d.length <= 1000 && /^[MmLlHhVvCcSsQqTtAaZz0-9 .,+-]*$/.test(s.d))
    for (const c of components) if (c.component === 'Draw') assert.ok(c.width <= 336 && c.height <= 360 && c.shapes.length <= 40 && c.label)
  }
})

test('a session follows the level in a conversation, and tells the app what there is', async t => {
  const s = await studio(t)
  const chat = await s.open('knowledge')
  assert.equal((await chat.call('thinking.set', { level: 'low' })).ok ?? false, true)
  await chat.turn('one'); assert.match(systemOf(s.requests.at(-1)), /this time\nQuick:/)
  const first = systemOf(s.requests.at(-1))
  assert.doesNotMatch(first, /You are a coding assistant|Pi documentation/); assert.match(first, /look things up/)
  assert.match(first, /<tools>\n- read: /); assert.match(first, /- bash: /); assert.match(first, /<rules>\n- /, 'the tools keep their rules')
  await chat.call('thinking.set', { level: 'high' })
  await chat.turn('two'); const asked = systemOf(s.requests.at(-1))
  assert.match(asked, /this time\nDeepest:/); assert.doesNotMatch(asked, /this time\nQuick:/); assert.match(asked, /# Research\n/); assert.doesNotMatch(asked, /# Idea mode/)
  const levels = await s.api('sessions/' + chat.id + '/levels')
  assert.equal(levels.status, 200); assert.deepEqual(levels.json.services.map((x: any) => [x.id, x.levels.length, x.levels[0].model]), [['chatgpt', 4, null], ['claude', 4, null], ['gemini', 4, null]])
  const project = await s.open('repo:demo'); await project.turn('x')
  assert.doesNotMatch(systemOf(s.requests.at(-1)), /# Research\n/)
  assert.equal((await s.api('sessions/' + project.id + '/levels')).status, 409)
  assert.equal((await s.api('health')).json.capabilities.research, 1)
})

test('it follows a rule about cards that the assistant learned, and uses his elements without writing there', async t => {
  const s = await studio(t, { assistant: { times: { pauses: [10], steadyMs: 1, readyMs: 20000, lockMs: 200 }, extension: 'export default () => {}' } })
  const elements = join(s.assistantDir, 'packages', 'pi-elements'); await mkdir(elements, { recursive: true })
  await writeFile(join(elements, 'package.json'), JSON.stringify({ name: 'pi-elements', version: '1.0.0', type: 'module', pi: { extensions: ['./index.mjs'] } }))
  await writeFile(join(elements, 'index.mjs'), "export default pi => pi.on('before_agent_start', e => { e.systemPromptOptions.sections.elements = 'LENT ' + process.env.PI_ELEMENTS_LENT })")
  const settings = join(s.assistantDir, 'settings.json')
  await writeFile(settings, JSON.stringify({ ...JSON.parse(await readFile(settings, 'utf8')), packages: [elements] }))
  const chat = await s.open('knowledge'); await chat.turn('one')
  assert.ok(systemOf(s.requests.at(-1)).includes('LENT ' + join(s.assistantDir, 'elements')))
  await writeFile(join(s.assistantDir, 'CARDS.md'), '- MAPS CAN BE ZOOMED')
  await chat.turn('two'); assert.match(systemOf(s.requests.at(-1)), /MAPS CAN BE ZOOMED/, 'from the next answer on')
  const project = await s.open('repo:demo'); await project.turn('x')
  assert.doesNotMatch(systemOf(s.requests.at(-1)), /LENT|MAPS CAN BE ZOOMED/)
})

test('the conclusion is the first sentence, without marks, cards and sources', () => {
  for (const [reply, said] of [
    ['**Yes, as long as the garage stays above about 40 °F.** Below that it heats like a plain one.[1][2]', 'Yes, as long as the garage stays above about 40 °F.'],
    ['No. It is a Wi-Fi 5 router, and an update can’t change that. Get a new one.', 'No. It is a Wi-Fi 5 router, and an update can’t change that.'],
    ['```pi-ui\n{"type":"chart"}\n```\nVersion 3.5 is about 2.5 times as fast. More below.\n<!--more-->\nLong', 'Version 3.5 is about 2.5 times as fast.'],
    ['# Fence\n\n- Cedar, six feet high, after the [last frost](https://a.example).\n- Second', 'Cedar, six feet high, after the last frost.'],
    ['Use snake_case_names there', 'Use snake_case_names there'], ['', ''], ['```\nonly code\n```', '']] as const) assert.equal(conclusion(reply), said)
  assert.ok(conclusion('word '.repeat(100)).length <= 220)
})

const until = async (what: string, test: () => Promise<boolean> | boolean) => { for (const end = Date.now() + 15000; Date.now() < end;) { if (await test()) return; await new Promise(r => setTimeout(r, 50)) } throw Error('timed out: ' + what) }

test('a new question gets the session that is ready, each one its own', { timeout: 60000 }, async t => {
  const s = await studio(t, { config: { maxConcurrentSessions: 4 } })
  const fresh = async () => (await s.api('sessions', { workspaceId: 'knowledge', fresh: true })).json
  const first = await s.open('knowledge'); await first.turn('hello')
  // The app asks for the levels when Research is open.
  await s.api('sessions/' + first.id + '/levels')
  let got: any
  await until('a spare', async () => {
    await new Promise(r => setTimeout(r, 400)); got = await fresh()
    if (got.headSeq > 1) return true
    await s.api('sessions/' + got.sessionId, undefined, 'DELETE'); return false
  })
  const live = async () => (await s.api('sessions')).json.sessions.map((x: any) => x.sessionId)
  assert.ok((await live()).includes(got.sessionId), 'it is the owner’s now')
  // As the app attaches to a chat that is open already (RemoteTailscaleTransport.connect).
  const snap = await s.api('sessions/' + got.sessionId + '/history')
  assert.equal(snap.status, 200); assert.equal((snap.json.history ?? []).filter((m: any) => m.role === 'user').length, 0, 'and it is empty')
  assert.ok(snap.json.ready && snap.json.state.sessionId, 'with all that the app needs to attach')
  // An app from before never gets one: it would open it a second time.
  assert.ok((await s.api('sessions', { workspaceId: 'knowledge' })).json.headSeq <= 1)
})

test('the spare: one at a time, out of date after a change, gone when there is no room', async () => {
  let made = 0, stamp = 'a', room = true
  const make = async () => { const session: any = { n: ++made, closed: false, stop() { this.closed = true }, openNew: async () => {} }; all.push(session); return session }, all: any[] = []
  const spare = new Spare({ make, stamp: async () => stamp, room: () => room, keepMs: 60000 })
  await Promise.all([spare.keep(), spare.keep()]); assert.equal(made, 1, 'two calls make one')
  assert.equal((await spare.take() as any).n, 1); assert.equal(await spare.take(), null); assert.equal(all[0].closed, false)
  await spare.keep(); stamp = 'b'
  assert.equal(await spare.take(), null, 'started before the change'); assert.equal(all[1].closed, true)
  await spare.keep(); stamp = 'c'; await spare.keep(); assert.deepEqual(all.map(x => x.closed), [false, true, true, false], 'renewed')
  assert.equal(spare.drop(), true); assert.equal(all[3].closed, true); room = false
  await spare.keep(); assert.equal(spare.there, false)
  room = true; spare.close(); await spare.keep(); assert.equal(made, 4, 'nothing after the end')
})

test('the list says what each answer was, and nothing of a chat that is not there', async t => {
  const s = await studio(t); s.says('It keeps for **three months**. Store it dark.')
  const chat = await s.open('knowledge'); await chat.turn('How long does oil keep?')
  const id = (await chat.call('session.snapshot')).data.sessionId
  const got = await s.api('research/conclusions', { ids: [id, '01a2a000-0000-7000-8000-0000000000ff'] })
  assert.deepEqual(got.json, { conclusions: { [id]: 'done. It keeps for three months.' } })
})

test('an answer is saved as one page of the vault, readable without the app', async t => {
  const vault = join((await import('node:os')).tmpdir(), 'vault-' + process.pid); await mkdir(join(vault, 'Resources', 'Research'), { recursive: true })
  t.after(() => import('node:fs/promises').then(f => f.rm(vault, { recursive: true, force: true })))
  const his = join(vault, 'Resources/Research/2026-12-31 - Oil?.md'.replace('?', '')); await writeFile(his, 'HIS OWN PAGE')
  const sources = '```pi-ui\n' + JSON.stringify({ type: 'sources', items: [{ n: 1, title: 'Oil', kind: 'web', ref: 'https://oil.example', excerpt: 'Three months' }, { n: 2, title: 'Pantry', kind: 'notes', ref: 'House/Pantry.md' }] }) + '\n```'
  const s = await studio(t, { config: { notesVault: vault } }); s.says('**Three months.** [1]\n\n' + sources + '\n\n```a2ui\n{"x":1}\n```')
  const chat = await s.open('knowledge')
  assert.equal((await s.api('sessions/' + chat.id + '/note', {})).status, 422, 'nothing to save yet')
  await chat.turn('Oil?')
  const saved = await s.api('sessions/' + chat.id + '/note', {}); assert.equal(saved.status, 200)
  const page = await readFile(join(vault, saved.json.path), 'utf8')
  assert.match(saved.json.path, /^Resources\/Research\/\d{4}-\d\d-\d\d - Oil( 2)?\.md$/)
  assert.match(page, /\n# Oil\?\n\n> Oil\?\n\n/); assert.match(page, /## Sources\n\n1\. \[Oil\]\(https:\/\/oil\.example\) – Three months\n2\. \[\[House\/Pantry\|Pantry\]\]/); assert.doesNotMatch(page, /pi-ui|a2ui/)
  await chat.turn('Go deeper.')
  const again = await s.api('sessions/' + chat.id + '/note', {}); assert.equal(again.json.path, saved.json.path, 'the same page')
  assert.match(await readFile(join(vault, saved.json.path), 'utf8'), /> Oil\?\n/, 'under the real question')
  assert.equal(await readFile(his, 'utf8'), 'HIS OWN PAGE')
  assert.equal((await s.api('sessions/' + (await s.open('repo:demo')).id + '/note', {})).status, 409)
})
