// openspec unify-chat-into-idea-mode and improve-rich-ui-adoption, on real SDK hosts.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { readFile, writeFile } from 'node:fs/promises'
import { basename, dirname, join } from 'node:path'
import { studio, systemOf } from './studio-harness.ts'
// @ts-expect-error: plain .mjs modules, loaded as-is
import { baselinePrompt, ideaPrompt } from '../src/idea-prompt.mjs'
import { assistantCards } from '../src/agent-cards.ts'
import { a2uiInstructions } from '../src/a2ui-catalog.ts'
// @ts-expect-error: plain .mjs modules, loaded as-is
import { installedPiChat, projectNames } from '../src/idea-extension.mjs'
import { IDEA_SECTION, parseIdeaArgs, registerIdeaMode, storedIdea } from '../../app/src/main/assets/pi-extensions/pi-android-bridge/idea.ts'
import { scratchFrame } from '../src/session.ts'

test('Idea mode arguments and stored state', () => {
  assert.equal(parseIdeaArgs('', false), true)
  assert.equal(parseIdeaArgs(' toggle ', true), false)
  assert.equal(parseIdeaArgs('ON', false), true)
  assert.equal(parseIdeaArgs('off', true), false)
  assert.equal(parseIdeaArgs('maybe', true), undefined)
  const entry = (on: unknown) => ({ type: 'custom', customType: 'idea.mode', data: { on } })
  assert.equal(storedIdea([]), undefined)
  assert.deepEqual(storedIdea([entry(true), { type: 'message' }, entry(false)]), { on: false, pinned: true })
  assert.deepEqual(storedIdea([entry(true), { type: 'custom', customType: 'other', data: { on: false } }]), { on: true, pinned: true })
  assert.deepEqual(storedIdea([{ type: 'custom', customType: 'idea.mode', data: { on: true, auto: true } }]), { on: true, pinned: false })
  assert.equal(storedIdea([entry('yes')]), undefined, 'a malformed entry is ignored')
})

test('hosts without a baseline clear only idea_mode; flat events still work', () => {
  assert.equal(IDEA_SECTION, 'idea_mode')
  function handler(defaultOn: boolean, baselinePrompt?: () => string) {
    let before!: (event: object) => unknown
    registerIdeaMode({
      on(name: string, fn: typeof before) { if (name === 'before_agent_start') before = fn },
      registerCommand() {},
    } as unknown as Parameters<typeof registerIdeaMode>[0], { defaultOn, prompt: () => 'full', baselinePrompt })
    return before
  }
  const sections = { other: 'keep', idea_mode: 'stale' }
  const off = handler(false)
  assert.equal(off({ systemPromptOptions: { sections } }), undefined)
  assert.deepEqual(sections, { other: 'keep' })
  const flat = { systemPrompt: 'base' }
  assert.equal(off(flat), undefined)
  assert.deepEqual(handler(false, () => 'compact')(flat), { systemPrompt: 'base\n\ncompact' })
  assert.deepEqual(handler(true)(flat), { systemPrompt: 'base\n\nfull' })
})

test('the prompt teaches research, blocks, diagrams, surfaces, and the move offer only in Scratch', () => {
  const project = ideaPrompt({ surfaces: '\n## Interactive surfaces (a2ui)\n', research: true, web: 'off' })
  assert.match(project, /^# Idea mode/)
  assert.match(project, /knowledge_search/)
  assert.match(project, /pi-ui/)
  assert.match(project, /mermaid/i)
  assert.match(project, /Interactive surfaces/)
  assert.match(project, /Web search is switched off/)
  assert.doesNotMatch(project, /Moving to a project/)
  assert.doesNotMatch(project, /Chat mode|Start in Code|read-only/i)
  const scratch = ideaPrompt({ research: true, web: 'exa', projects: ['reader', 'pi-android'] })
  assert.match(scratch, /Moving to a project/)
  assert.match(scratch, /reader, pi-android/)
  assert.match(scratch, /"type":"move","project":"reader"/)
  assert.doesNotMatch(scratch, /Web search is switched off/)
  const device = ideaPrompt({ surfaces: 'S' })
  assert.doesNotMatch(device, /knowledge_search/)
})

test('both prompts teach one progress report card, wired for the app', () => {
  const off = baselinePrompt(), on = ideaPrompt({ surfaces: a2uiInstructions() })
  for (const prompt of [off, on]) {
    assert.match(prompt, /Progress reports and yes\/no questions are the exceptions/)
    const cards = [...prompt.matchAll(/```a2ui\n(.*progress\.proceed.*)\n```/g)]
    assert.equal(cards.length, 1)
    const { version, createSurface: { catalogId, components, dataModel } } = JSON.parse(cards[0][1])
    assert.equal(version, '1.0')
    assert.equal(catalogId, 'pi.chat/v1')
    const byId = Object.fromEntries(components.map((c: { id: string }) => [c.id, c]))
    assert.deepEqual(byId.root.children.map((id: string) => byId[id].component), ['Steps', 'Text', 'Text', 'Button'])
    assert.deepEqual(byId.steps.items, { '@path': '/items' })
    assert.ok(dataModel.items.every((i: { label: string, state: string }) => i.label && ['done', 'active', 'todo'].includes(i.state)))
    assert.equal(byId[byId.go.child].text, 'Proceed')
    // The receipt and the action carry the step the owner read; the app titles the answered card with the first Text.
    const first = components.find((c: { component: string }) => c.component === 'Text').text
    assert.equal(first.replace('# Next: ', '').toLowerCase(), byId.go.action.event.context.step.toLowerCase())
    assert.match(prompt, /Nothing left: only the steps/)
    assert.match(prompt, /still needs its own confirmation/)
  }
  assert.match(on, /plain, except progress reports/)
  assert.ok(off.length < 6500, `the coding set is ${off.length} characters`)
})

test('question cards accept prose over a conflicting tap without waiving approvals', () => {
  for (const prompt of [baselinePrompt(), ideaPrompt(), assistantCards(), a2uiInstructions()]) {
    assert.match(prompt, /prose reply takes priority over a conflicting tap/)
    assert.match(prompt, /required approvals/)
  }
})

test('both prompts teach the yes or no card in the shape the app draws', () => {
  for (const prompt of [baselinePrompt(), ideaPrompt()]) {
    const cards = [...prompt.matchAll(/```pi-ui\n(.*"label":"Yes".*)\n```/g)]
    assert.equal(cards.length, 1)
    const { type, title, options, ...rest } = JSON.parse(cards[0][1])
    assert.equal(type, 'choice')
    assert.match(title, /\?$/)
    assert.deepEqual(options, [{ label: 'Yes' }, { label: 'No' }])
    assert.deepEqual(rest, {})
  }
})

test('every chat is told how to fold the full text, and what never to fold', () => {
  for (const prompt of [baselinePrompt(), ideaPrompt(), assistantCards()]) {
    assert.equal(prompt.split('put the card first').length, 2, 'said once')
    assert.match(prompt, /a line with only <!--more-->/)
    assert.match(prompt, /Never fold what (?:the owner|he) must see: a warning/)
    assert.match(prompt, /after a line <!--\/more-->/)
    assert.doesNotMatch(prompt, /Lead with (?:the takeaway|the answer|a sentence)/)
  }
  // The worked answer does what the rule says.
  assert.match(ideaPrompt(), /```pi-ui\n\{"type":"comparison"[^\n]*\n```\n[^\n]+\n<!--more-->\n[^\n]+/)
})

test('both prompts teach a brief that setup accepts', () => {
  const brief = JSON.parse(readFileSync(new URL('./fixtures/handoff-briefs.json', import.meta.url), 'utf8')).reading
  for (const prompt of [baselinePrompt(), ideaPrompt()]) {
    const line = prompt.split('\n').find((l: string) => l.startsWith('- brief: '))!
    for (const field of Object.keys(brief).filter(k => k !== 'type')) assert.match(line, new RegExp(`\\b${field}\\b`), field)
    assert.match(line, /not a path/)
    assert.match(line, /at most 48 characters/)
    assert.doesNotMatch(prompt, /proposal-only/)
  }
  assert.deepEqual(Object.keys(brief.requirements[0]), ['capability', 'name', 'behavior', 'when', 'then'])
  for (const prompt of [baselinePrompt(), ideaPrompt()]) assert.match(prompt, /\{capability, ?name, ?behavior, ?when, ?then\}/)
})

test('a finished report offers to archive only where archive_chat exists', () => {
  for (const make of [baselinePrompt, ideaPrompt]) {
    assert.match(make({ archive: true }), /event chat\.archive.*call archive_chat/)
    assert.doesNotMatch(make({ archive: true }), /only the steps/)
    assert.doesNotMatch(make(), /archive/i)
  }
})

test('Scratch frames: session.open is trusted, everything else passes unchanged', () => {
  assert.deepEqual(JSON.parse(scratchFrame(JSON.stringify({ cmd: 'session.open', id: 'a', args: { session: { continue: true } } }))).args,
    { session: { continue: true }, trust: true })
  assert.deepEqual(JSON.parse(scratchFrame(JSON.stringify({ cmd: 'session.open', id: 'a' }))).args, { session: { continue: true }, trust: true })
  assert.equal(JSON.parse(scratchFrame(JSON.stringify({ cmd: 'session.open', id: 'a', args: { trust: false } }))).args.trust, true)
  // The app asks for a new chat this way: an empty choice is a choice, not an open naming no conversation.
  assert.deepEqual(JSON.parse(scratchFrame(JSON.stringify({ cmd: 'session.open', id: 'a', args: { session: {} } }))).args, { session: {}, trust: true })
  const bash = JSON.stringify({ cmd: 'session.bash', id: 'b', args: { command: 'pwd' } })
  assert.equal(scratchFrame(bash), bash)
})

test('project names and pi-chat detection', async t => {
  const s = await studio(t)
  assert.deepEqual(projectNames(s.code, s.scratch), ['demo', 'Notes', 'other'])
  assert.deepEqual(projectNames(s.code, join(s.code, 'demo')), ['Notes', 'other'])
  assert.deepEqual(projectNames(''), [])
  assert.deepEqual(installedPiChat(s.agentDir), [])
  await writeFile(join(s.agentDir, 'settings.json'), JSON.stringify({ packages: ['npm:pi-chat@0.1.0', 'npm:other'] }))
  assert.deepEqual(installedPiChat(s.agentDir), ['npm:pi-chat@0.1.0'])
})

test('Idea mode defaults, section-only toggles, and research everywhere', { timeout: 120000 }, async t => {
  const s = await studio(t)
  const scratch = await s.open('knowledge')
  assert.equal(scratch.idea(), 'on', 'Scratch starts on')
  await scratch.turn('hello')
  let system = systemOf(s.requests.at(-1))
  assert.match(system, /<idea_mode>\n# Idea mode/)
  assert.match(system, /Scratch is where the owner comes to think/)
  assert.match(system, /## Interactive surfaces \(a2ui\)/)
  assert.match(system, /Moving to a project/)
  assert.match(system, /demo/)
  const snap = await scratch.call('session.snapshot')
  assert.ok(snap.data.tools.active.includes('knowledge_search'), 'research in Scratch')
  assert.equal(snap.data.extensionStatuses.idea, 'on', 'the snapshot carries the status')

  const demo = await s.open('repo:demo')
  assert.equal(demo.idea(), 'off', 'a project starts off')
  await demo.turn('hello')
  system = systemOf(s.requests.at(-1))
  const baseline = `<idea_mode>\n${baselinePrompt({ research: true, archive: true })}\n</idea_mode>`
  assert.ok(system.includes(baseline))
  assert.match(baseline, /pi-ui.*Mermaid.*LaTeX/)
  for (const block of ['comparison', 'choice', 'steps', 'flow', 'chart', 'sketch', 'brief', 'sources'])
    assert.ok(baseline.includes(`\n- ${block}:`), block)
  assert.match(baseline, /draw only in the final message or when you are blocked/)
  assert.deepEqual([...baseline.matchAll(/\n- ([A-Z]\w+):/g)].map(m => m[1]), ['PlanReview', 'Confirm'], 'the two coding surfaces')
  assert.doesNotMatch(baseline, /# Idea mode|## Interactive surfaces|Moving to a project/)
  const tools = await demo.call('session.snapshot')
  assert.ok(tools.data.tools.active.includes('knowledge_search'), 'research in a project')
  assert.ok(tools.data.tools.active.includes('bash'), 'and its ordinary tools')

  const toggled = await demo.call('session.prompt', { message: '/idea on' })
  assert.equal(toggled.ok, true)
  await demo.wait(f => f.name === 'ui.status' && f.data?.key === 'idea' && f.data?.text === 'on')
  await demo.turn('again')
  system = systemOf(s.requests.at(-1))
  const full = `<idea_mode>\n${ideaPrompt({ research: true, archive: true, surfaces: a2uiInstructions() })}\n</idea_mode>`
  assert.ok(system.includes(full))
  assert.match(full, /In a project, do the requested work/)
  assert.match(full, /## Worked answers/)
  assert.match(full, /## Interactive surfaces \(a2ui\)/)
  assert.match(full, /### Decide & compare/)
  assert.doesNotMatch(system, /Moving to a project/, 'the move offer is Scratch only')

  assert.equal((await demo.call('session.prompt', { message: '/idea off' })).ok, true)
  await demo.turn('back to baseline')
  assert.equal(demo.idea(), 'off')
  system = systemOf(s.requests.at(-1))
  assert.ok(system.includes(baseline))
  assert.doesNotMatch(system, /# Idea mode|## Interactive surfaces \(a2ui\)/)
  const messages = (await demo.call('session.snapshot', { messages: true })).data.messages
  const patches = messages.filter((m: any) => m.role === 'system').map((m: any) => m.sections)
  assert.equal(patches[0].idea_mode, baseline)
  assert.ok(patches[0].tools && patches[0].rules)
  assert.deepEqual(patches.slice(1), [{ idea_mode: full }, { idea_mode: baseline }], 'only the Idea section changes')
  assert.ok(!messages.some((m: any) => JSON.stringify(m.content).includes('/idea')), 'the command is not a message')
})

test('2.6 the state is restored when a conversation is reopened', { timeout: 120000 }, async t => {
  const s = await studio(t)
  const demo = await s.open('repo:demo')
  await demo.call('session.prompt', { message: '/idea on' })
  await demo.turn('remember this')
  const file = (await demo.call('session.snapshot')).data.sessionFile
  assert.ok(file)
  assert.equal((await s.api('sessions/' + demo.id, undefined, 'DELETE')).status, 204)
  const again = await s.open('repo:demo', file)
  await again.wait(f => f.name === 'ui.status' && f.data?.key === 'idea')
  assert.equal(again.idea(), 'on')
  // A fresh conversation in the same process goes back to the project default.
  const fresh = await again.call('session.new')
  assert.equal(fresh.ok, true)
  assert.equal(again.idea(), 'off')
  assert.equal(fresh.data.state.extensionStatuses.idea, 'off')
})

test('2.6 toggling during a turn leaves the turn running', { timeout: 120000 }, async t => {
  const s = await studio(t)
  const demo = await s.open('repo:demo')
  s.slow(1500)
  const from = demo.frames.length
  const sent = await demo.call('chat.send', { message: 'slow answer' })
  assert.equal(sent.ok, true)
  await demo.wait(f => f.name === 'agent' && f.data?.type === 'agent_start', from)
  const toggled = await demo.call('session.prompt', { message: '/idea on' })
  assert.equal(toggled.ok, true, JSON.stringify(toggled.error))
  assert.equal(toggled.data.disposition, 'handled')
  const status = demo.frames.findIndex((f, i) => i >= from && f.name === 'ui.status' && f.data?.text === 'on')
  const settled = demo.frames.findIndex((f, i) => i >= from && f.name === 'agent' && f.data?.type === 'agent_settled')
  assert.ok(status > 0 && settled === -1, 'the status changed while the turn was still running')
  await demo.wait(f => f.name === 'agent' && f.data?.type === 'agent_settled', from)
  s.slow(0)
  const messages = (await demo.call('session.snapshot', { messages: true })).data.messages
  const last = messages.at(-1)
  assert.equal(last.role, 'assistant')
  assert.equal(last.stopReason, 'stop', 'the turn finished normally')
  assert.equal(messages.filter((m: any) => m.role === 'user').length, 1, 'no message was queued')
  assert.doesNotMatch(systemOf(s.requests.at(-1)), /# Idea mode/, 'the running turn kept its prompt')
  await demo.turn('next')
  assert.match(systemOf(s.requests.at(-1)), /# Idea mode/, 'the next turn has it')
})

test('3.6 the Scratch persona: folder model and thinking, unaffected by picking another model', { timeout: 120000 }, async t => {
  const s = await studio(t)
  const personaFile = join(s.scratch, '.pi', 'settings.json')
  const before = await readFile(personaFile, 'utf8')
  const scratch = await s.open('knowledge')
  let state = (await scratch.call('session.snapshot')).data
  assert.deepEqual([state.model.provider, state.model.id, state.thinkingLevel], ['lab', 'persona', 'high'])
  const demo = await s.open('repo:demo')
  state = (await demo.call('session.snapshot')).data
  assert.deepEqual([state.model.id, state.thinkingLevel], ['s', 'medium'], 'a project uses the general default')
  const picked = await scratch.call('model.set', { provider: 'lab', modelId: 's' })
  assert.equal(picked.ok, true, JSON.stringify(picked.error))
  assert.equal(await readFile(personaFile, 'utf8'), before, 'the persona file is untouched')
  const fresh = await scratch.call('session.new')
  assert.equal(fresh.data.state.model.id, 'persona', 'a new Scratch session starts on the persona again')
})

test('3.6 a persona naming an unavailable model falls back with a notice', { timeout: 120000 }, async t => {
  const s = await studio(t, { persona: 'gone' })
  const scratch = await s.open('knowledge')
  const notice = await scratch.wait(f => f.name === 'ui.notify' && /lab\/gone/.test(f.data?.message ?? ''))
  assert.match(notice.data.message, /lab\/s/)
  assert.equal((await scratch.call('session.snapshot')).data.model.id, 's')
})

test('3.7 Scratch is an ordinary session: no command filter, a terminal, and its old conversations reopen', { timeout: 120000 }, async t => {
  const s = await studio(t)
  const scratch = await s.open('knowledge')
  assert.match(scratch.id, /^sess_knowledge_/)
  for (const cmd of ['resources.list', 'settings.get', 'session.reload', 'catalog.tools', 'tools.callable']) {
    const r = await scratch.call(cmd)
    assert.notEqual(r.error?.code, 'DENIED', cmd)
  }
  const shell = await scratch.call('session.prompt', { message: '!pwd' })
  assert.equal(shell.ok, true, JSON.stringify(shell.error))
  const tab = '6f1c2f9e-6e1b-4b8e-9a51-1d2f3c4b5a69'
  scratch.ws.send(JSON.stringify({ kind: 'pty_open', tab }))
  scratch.ws.send(JSON.stringify({ kind: 'pty_input', tab, payload: 'echo scratch-$((40+2))\n' }))
  for (let i = 0; i < 200 && !scratch.terminal.join('').includes('scratch-42'); i++) await new Promise(r => setTimeout(r, 25))
  assert.ok(scratch.terminal.join('').includes('scratch-42'), 'Scratch has a terminal')
  await scratch.turn('keep me')
  const file = (await scratch.call('session.snapshot')).data.sessionFile
  assert.equal(file, join(s.agentDir, 'sessions', `--${s.scratch.slice(1).replaceAll('/', '-')}--`, basename(file)), 'stored in the Scratch folder\'s standard place')
  await s.api('sessions/' + scratch.id, undefined, 'DELETE')
  const again = await s.open('knowledge', file)
  const messages = (await again.call('session.snapshot', { messages: true })).data.messages
  assert.ok(messages.some((m: any) => JSON.stringify(m.content).includes('keep me')))
  const listed = await s.api('workspaces')
  assert.deepEqual(listed.json.workspaces[0], { name: 'Scratch', id: 'knowledge', path: s.scratch, aliases: [join(s.root, 'knowledge')] })
})

test('4.3 moving a Scratch conversation into a project', { timeout: 180000 }, async t => {
  const s = await studio(t)
  const scratch = await s.open('knowledge')
  // Nothing saved yet: refused, nothing created.
  assert.equal((await s.api('sessions/' + scratch.id + '/move', { workspaceId: 'repo:demo' })).status, 422)
  await scratch.turn('plan the demo search')
  const source = (await scratch.call('session.snapshot')).data.sessionFile
  const sourceBefore = await readFile(source, 'utf8')
  // Destinations outside the project root, Scratch itself, and unknown ids are refused.
  for (const workspaceId of ['repo:../escape', 'repo:.hidden', 'knowledge', 'repo:missing', '/tmp'])
    assert.ok([403, 404].includes((await s.api('sessions/' + scratch.id + '/move', { workspaceId })).status), workspaceId)
  assert.equal(await readFile(source, 'utf8'), sourceBefore, 'a refused move leaves the source untouched')
  // A project session cannot be moved this way.
  const demo = await s.open('repo:demo')
  assert.equal((await s.api('sessions/' + demo.id + '/move', { workspaceId: 'repo:other' })).status, 403)
  // Busy.
  s.slow(1500)
  const from = scratch.frames.length
  await scratch.call('chat.send', { message: 'slow' })
  await scratch.wait(f => f.name === 'agent' && f.data?.type === 'agent_start', from)
  assert.equal((await s.api('sessions/' + scratch.id + '/move', { workspaceId: 'repo:demo' })).status, 409)
  await scratch.wait(f => f.name === 'agent' && f.data?.type === 'agent_settled', from)
  s.slow(0)
  // The move.
  const moved = await s.api('sessions/' + scratch.id + '/move', { workspaceId: 'repo:demo' })
  assert.equal(moved.status, 200, JSON.stringify(moved.json))
  assert.equal(moved.json.workspaceId, 'repo:demo')
  const lines = (await readFile(moved.json.sessionFile, 'utf8')).trim().split('\n').map(l => JSON.parse(l))
  assert.equal(lines[0].cwd, join(s.code, 'demo'))
  assert.ok(lines.some(e => JSON.stringify(e).includes('plan the demo search')), 'full history')
  assert.deepEqual(lines.filter(e => e.customType === 'idea.mode').at(-1)?.data, { on: true, auto: true }, 'Idea mode travels')
  const note = await scratch.wait(f => f.name === 'agent' && f.data?.type === 'message_end' && f.data?.message?.customType === 'studio.moved')
  assert.match(JSON.stringify(note.data.message.content), /Continued in demo/)
  // The copy opens in the project, with Idea mode on, the same transcript, and the project folder.
  const opened = await s.open('repo:demo', moved.json.sessionFile)
  await opened.wait(f => f.name === 'ui.status' && f.data?.key === 'idea')
  assert.equal(opened.idea(), 'on')
  const state = (await opened.call('session.snapshot', { messages: true })).data
  assert.equal(state.cwd, join(s.code, 'demo'))
  assert.ok(state.messages.some((m: any) => JSON.stringify(m.content).includes('plan the demo search')))
  // The copy appears in the project's own session list (it is stored in the project's standard folder).
  const listed = (await demo.call('session.list', { scope: 'current', refresh: true })).data
  assert.ok(listed.rows.some((r: any) => r.path === moved.json.sessionFile),
    `moved session ${moved.json.sessionFile} missing from session.list: ${JSON.stringify(listed.rows.map((r: any) => r.path))}`)
  // The original is still in Scratch.
  assert.ok(await readFile(source, 'utf8'))
  assert.equal(dirname(moved.json.sessionFile), join(s.agentDir, 'sessions', `--${join(s.code, 'demo').slice(1).replaceAll('/', '-')}--`))
})
