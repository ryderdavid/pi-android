// openspec auto-idea-mode: the decision rules, then real SDK hosts against a scripted decision model.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFile, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
import { autoIdea, classifierState, modeFor } from '../src/idea-auto.ts'
import { schema } from '../src/config.ts'
import { studio, systemOf } from './studio-harness.ts'

const GOAL = Symbol.for('pi-goal-loop.active')
const reply = (text: string) => ({ type: 'message', message: { role: 'assistant', content: [{ type: 'text', text }] } })
const answer = (choice: string, p = 0.9) => ({ type: 'choice', choice, probabilities: { [choice]: p } })

test('labels map to modes; plain and unsure answers keep the mode', () => {
  assert.equal(modeFor(answer('full')), true)
  assert.equal(modeFor(answer('coding')), false)
  assert.equal(modeFor(answer('plain')), undefined)
  assert.equal(modeFor(answer('full', 0.5)), undefined)
  assert.equal(modeFor(answer('other')), undefined)
  assert.equal(modeFor(undefined), undefined)
})

test('only the message and the end of the last reply are sent, bounded, without cards or code', () => {
  const state = classifierState('  go  ', [reply('old'), reply('Pick one:\n```pi-ui\n{"secret":1}\n```\nor\n```ts\nconst key = 1\n```\nReady?'),
    { type: 'message', message: { role: 'toolResult', content: [{ type: 'text', text: 'tool output' }] } } as any])
  assert.deepEqual(state, { message: 'go', previousReply: 'Pick one:\n[card]\nor\n[code]\nReady?' })
  const long = classifierState('a'.repeat(9000) + 'END', [reply('b'.repeat(9000) + 'END')])
  assert.ok(long.message.length < 4100 && long.message.endsWith('END'))
  assert.ok(long.previousReply.length < 900 && long.previousReply.endsWith('END'))
})

test('goal runs need no model; failures, timeouts and other runs keep the mode', async t => {
  let calls = 0
  let respond: () => Promise<any> = async () => ({ stopReason: 'stop', answers: { mode: answer('full') } })
  let model: any = {}
  const ctx = { sessionManager: { getBranch: () => [] }, modelRegistry: { findOfType: () => model, classify: () => { calls++; return respond() } } }
  const user = { messageType: 'user' as const, prompt: 'hello' }
  const auto = autoIdea('lab/x', 30)
  assert.equal(await auto(user, ctx), true)
  assert.equal(await auto({ messageType: 'custom' }, ctx), undefined)
  assert.equal(await autoIdea('off')(user, ctx), undefined)
  assert.equal(calls, 1)
  respond = async () => ({ stopReason: 'error', answers: {} })
  assert.equal(await auto(user, ctx), undefined)
  respond = async () => { throw Error('no') }
  assert.equal(await auto(user, ctx), undefined)
  respond = () => new Promise(() => {})
  assert.equal(await auto(user, ctx), undefined, 'a request that never settles')
  model = undefined
  assert.equal(await auto(user, ctx), undefined)
  t.after(() => { delete (globalThis as any)[GOAL] })
  const before = calls
  ;(globalThis as any)[GOAL] = () => true
  assert.equal(await auto(user, ctx), false)
  assert.equal(await auto({ messageType: 'custom' }, ctx), false)
  assert.equal(await autoIdea('off')(user, ctx), false, 'goal runs switch without a classifier')
  assert.equal(calls, before)
})

test('the setting accepts a model id or off', () => {
  const base = { bearerToken: 'a'.repeat(64) }
  assert.equal(schema.parse({ ...base, ideaClassifier: 'off' }).ideaClassifier, 'off')
  assert.equal(schema.parse({ ...base, ideaClassifier: 'openrouter/google/gemini-decision-2' }).ideaClassifier, 'openrouter/google/gemini-decision-2')
  assert.throws(() => schema.parse({ ...base, ideaClassifier: 'nonsense' }))
})

test('each message picks the guidance for its own run; the bulb pins; /idea auto releases', { timeout: 120000 }, async t => {
  const s = await studio(t, { classifier: true })
  const demo = await s.open('repo:demo')
  const full = () => /# Idea mode/.test(systemOf(s.requests.at(-1)))
  await demo.turn('full: how could this work?')
  assert.equal(demo.idea(), 'on')
  assert.ok(full(), 'the same run has the full guidance')
  assert.deepEqual(s.decisions.at(-1), { message: 'full: how could this work?', previousReply: '' })
  await demo.turn('plain: thanks')
  assert.ok(full(), 'a quick message keeps the mode')
  assert.equal(s.decisions.at(-1).previousReply, 'done')
  await demo.turn('coding: build it')
  assert.equal(demo.idea(), 'off')
  assert.ok(!full())
  await demo.turn('unlabelled, so the endpoint fails')
  assert.equal(demo.idea(), 'off')
  s.slowDecisions(3000)
  await demo.turn('full: but too slow')
  assert.equal(demo.idea(), 'off')
  s.slowDecisions(0)

  // Tapping the bulb to the value it already has still pins it.
  const asked = s.decisions.length
  await demo.call('session.prompt', { message: '/idea off' })
  await demo.turn('full: pinned')
  assert.equal(demo.idea(), 'off')
  const file = (await demo.call('session.snapshot')).data.sessionFile
  await s.api('sessions/' + demo.id, undefined, 'DELETE')
  const again = await s.open('repo:demo', file)
  await again.turn('full: still pinned after reopening')
  assert.equal(again.idea(), 'off')
  assert.equal(s.decisions.length, asked, 'nothing is sent while pinned')
  await again.call('session.prompt', { message: '/idea auto' })
  await again.turn('full: released')
  assert.equal(again.idea(), 'on')
  const messages = (await again.call('session.snapshot', { messages: true })).data.messages
  assert.ok(!messages.some((m: any) => JSON.stringify(m.content).includes('/idea')))
})

test('a goal set by an extension in the same host switches the run it starts', { timeout: 120000 }, async t => {
  const s = await studio(t, { classifier: true })
  // What pi-goal-loop does: publish the flag, then start the run with a custom message.
  const file = join(s.agentDir, 'goal.mjs')
  await writeFile(file, `export default pi => {
    globalThis[Symbol.for('pi-goal-loop.active')] = () => globalThis.__goal === true
    pi.registerCommand('goal', { handler: async () => {
      globalThis.__goal = true
      pi.sendMessage({ customType: 'goal', content: 'Goal: x', display: true }, { triggerTurn: true })
    } })
  }`)
  const settings = JSON.parse(await readFile(join(s.agentDir, 'settings.json'), 'utf8'))
  await writeFile(join(s.agentDir, 'settings.json'), JSON.stringify({ ...settings, extensions: [file] }))
  // Research has no goals and no modes (openspec add-research-tab D6).
  const demo = await s.open('repo:demo')
  await demo.turn('full: think it through')
  assert.equal(demo.idea(), 'on')
  const from = demo.frames.length
  await demo.call('session.prompt', { message: '/goal x' })
  await demo.wait(f => f.name === 'agent' && f.data?.type === 'agent_settled', from)
  assert.equal(demo.idea(), 'off')
  assert.doesNotMatch(systemOf(s.requests.at(-1)), /# Idea mode/)
  await demo.turn('full: during the goal')
  assert.equal(demo.idea(), 'off')
  assert.equal(s.decisions.length, 1, 'none for the goal')
})

test('a move keeps an automatic mode automatic and a pinned one pinned', { timeout: 120000 }, async t => {
  const s = await studio(t, { classifier: true })
  const last = async (path: string) => (await readFile(path, 'utf8')).trim().split('\n').map(l => JSON.parse(l))
    .filter(e => e.customType === 'idea.mode').map(e => e.data)
  const move = async (id: string) => {
    const moved = await s.api('sessions/' + id + '/move', { workspaceId: 'repo:demo' })
    assert.equal(moved.status, 200, JSON.stringify(moved.json))
    return last(moved.json.sessionFile)
  }
  const scratch = await s.open('knowledge')
  await scratch.turn('plain: hello')
  assert.deepEqual(await move(scratch.id), [{ on: true, auto: true }])
  await scratch.turn('coding: go')
  assert.deepEqual(await move(scratch.id), [{ on: true, auto: true }], 'Research always draws; the project chooses for itself')
  assert.equal(s.decisions.length, 0, 'and asks no decision model')
  // There is no bulb in Research. Who types the command still means it.
  await scratch.call('session.prompt', { message: '/idea off' })
  await scratch.turn('hello')
  assert.deepEqual(await move(scratch.id), [{ on: false }])
})
