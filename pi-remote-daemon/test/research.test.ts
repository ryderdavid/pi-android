// openspec add-research-tab, on real SDK hosts.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { mkdir, readFile, writeFile } from 'node:fs/promises'
import { dirname, join } from 'node:path'
import { studio, systemOf } from './studio-harness.ts'
import { WITHOUT_PACKAGES } from '../src/research.ts'
import { levelOf, levelsFor } from '../src/research-levels.ts'
import { assistantCards } from '../src/agent-cards.ts'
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
