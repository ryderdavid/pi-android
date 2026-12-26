// The owner's agent in the throwaway lab (openspec add-agent-chat): a stand-in for Rakazo with a made-up
// agent, and a control port that makes him do things. Used by idea-lab.ts when LAB_AGENT is set.
//   GET /<word> on the control port: greet, reply, ask, approve, tool, work, say, finish, long, fail, secret, many,
//   card, pick, broken, answers (a message starts a reply, which reads his model), done (that reply ends), everyday-<name> (the agent-* cards of the golden gallery), down, up, signout, signin, untested, change, state, reset
import { createServer } from 'node:http'
import { cpSync, mkdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { writeSettings, writeToken } from '../src/agent-config.ts'
import { FakeRakazo, TOKEN } from '../test/fixtures/fake-rakazo.ts'

const fence = (kind: string, body: object) => '```' + kind + '\n' + JSON.stringify(body) + '\n```'
const stay = fence('a2ui', { version: '1.0', createSurface: { surfaceId: 'stay1', catalogId: 'pi.chat/v1', components: [{ id: 'root', component: 'Shortlist', title: 'Where to stay', label: 'Up to, a night', items: { '@path': '/items' }, limit: { '@path': '/limit' }, min: 80, max: 240, step: 5, unit: '$', value: { '@path': '/pick' }, submit: { event: { name: 'shortlist.submit', context: {} } } }],
  dataModel: { limit: 150, pick: 'a', items: [{ id: 'a', label: 'Pine Lodge', detail: 'Dark sky, 20 min away', amount: 118 }, { id: 'b', label: 'Old Mill', detail: 'In town', amount: 142 }, { id: 'c', label: 'Lake House', detail: 'On the water', amount: 210 }] } } })

export async function agentLab(files: string, control: number, artwork?: string) {
  const r = await new FakeRakazo().listen()
  r.live = true
  r.instructions = 'Proactive messages only between 09:00 and 21:30, unless asked.'
  mkdirSync(files, { recursive: true, mode: 0o700 })
  writeSettings(files, { apiUrl: r.url, webUrl: 'https://rakazo.example.test', spaceId: 'space_1', botId: 'bot_1' }); writeToken(files, TOKEN)
  if (artwork) cpSync(artwork, join(files, 'agent-artwork'), { recursive: true })
  const mail = () => ({ text: 'Send this email?', approvalEffectId: r.id('effect'), actions: [{ id: 'allow', label: 'Send it' }, { id: 'always', label: 'Always allow' }, { id: 'deny', label: 'Don’t send' }],
    outgoingDraft: { source: 'Mail', keys: { body: 'body' }, values: { kind: 'email', to: 'ana@example.test', subject: 'Following up on the quote for the roof of the reading room', body: 'Hi Ana, checking in on the second quote I asked about on December 11. A rough range is enough for our January planning.' } } })
  let work: any
  const words: Record<string, () => unknown> = {
    greet() { const run = r.run('routine'); r.text('bot', 'A seat opened up for the **New Year’s Eve** concert, first come, first served. I can’t find a booking from you.', run.id); r.end(run) },
    reply() { const last = r.messages.findLast(m => m.role === 'user'); const run = r.run('user'); r.text('bot', 'Dropped it. I won’t bring it up again.', last?.runId); r.end(run) },
    ask() { r.ask({ text: 'The library is open that evening too. Want me to reserve the small room?', actions: [{ id: 'c1', label: 'Yes, draft a request' }, { id: 'c2', label: 'I already have a room' }, { id: 'c3', label: 'We’re staying home' }] }, 'routine') },
    approve() { r.ask(mail(), 'user') },
    tool() { r.ask({ text: 'Allow Tasks add item → Water the plants?', approvalEffectId: r.id('effect'), detail: 'List: Home', actions: [{ id: 'allow', label: 'Allow once' }, { id: 'always', label: 'Always allow this tool' }, { id: 'deny', label: 'Deny' }] }, 'user') },
    change() { const m = r.messages.findLast(m => m.blocks.some((b: any) => b.approvalEffectId && b.status === 'pending'))!; m.blocks = [{ ...mail(), kind: 'ask', status: 'pending' }] },
    work() { const last = r.messages.findLast(m => m.role === 'user'); work = r.run('user'); if (last) last.runId = work.id; r.emit('thread.progress', { text: 'Checking three calendars', activity: true }, work.id) },
    say() { for (const delta of ['Looking at the family calendar, ', 'the club calendar ', 'and the forecast.']) r.emit('thread.progress', { delta }, work.id) },
    finish() { r.say('bot', [{ kind: 'steps', steps: [{ label: 'Recall memory', count: 1 }, { label: 'Shell', count: 1, note: 'The family calendar is clear on Sunday evening.' }] }, { kind: 'text', text: 'Nothing is in the way on Sunday.' }], work.id); r.end(work) },
    long() { work = r.run('user'); work.startedAt = new Date(Date.now() - 200_000).toISOString(); r.emit('thread.progress', { text: 'Reading 40 pages', activity: true }, work.id) },
    fail() { const run = r.run('user'); r.end(run, 'failed', 'The model is out of credit') },
    secret() { r.ask({ text: 'Library sign-in', input: 'secret', credential: { name: 'x' } }) },
    many() { for (let i = 1; i <= 120; i++) r.text(i % 3 ? 'bot' : 'user', `Earlier message ${i}` + (i % 5 ? '' : '. ' + 'It runs over a few lines so that heights differ. '.repeat(3)), 'old' + i); r.unread = false },
    card() { const run = r.run('user'); r.text('bot', 'Two places fit the weekend, both free on Friday.\n\n' + stay + '\n\nThe lodge is the quieter one.', run.id); r.end(run) },
    pick() { const run = r.run('user'); r.text('bot', 'Both evenings are free.\n\n' + fence('pi-ui', { type: 'choice', title: 'Which evening?', options: [{ label: 'Friday', detail: 'Quieter' }, { label: 'Saturday' }] }), run.id); r.end(run) },
    answers() { r.startOnSend = true },
    done() { const run = r.runs.findLast(x => x.status === 'running'); r.text('bot', 'Here is what I would ask.', run?.id); if (run) r.end(run) },
    broken() { const run = r.run('user'); r.text('bot', 'Here it is.\n\n```a2ui\n{"version":"1.0","createSurface":{"surfaceId":"bad1","catalogId":"pi.chat/v1","components":[{"id":"root","component":"Nonsense"}]}}\n```', run.id); r.end(run) },
    down() { r.down = true; r.cut() }, up() { r.down = false },
    signout() { r.valid = false; r.cut() }, signin() { r.valid = true; writeToken(files, TOKEN) },
    untested() { r.revision = 'ffff0000aaaa1111bbbb'; r.cut() },
    reset() { r.startOnSend = false; r.model = null; r.messages = []; r.runs = []; r.applied = []; r.nonces.clear(); r.unread = false; r.down = false; r.revision = undefined; r.valid = true; r.emit('thread.cleared') },
    state() { return { applied: r.applied, sent: r.messages.filter(m => m.role === 'user').map(m => m.blocks[0].text), runs: r.runs.map(x => x.status), unread: r.unread, model: r.model?.id ?? '', used: r.runs.map(x => x.model ?? '') } },
  }
  for (const { name, prompt, fence: body } of JSON.parse(readFileSync(new URL('../../protocol/src/test/resources/a2ui-golden/gallery.json', import.meta.url), 'utf8'))) if (name.startsWith('agent-'))
    words['everyday-' + name.slice(6)] = () => { const run = r.run('user'); r.text('bot', 'Here’s where it stands.\n\n```a2ui\n' + body + '\n```', run.id); r.end(run) }
  const server = createServer((req, res) => {
    const word = words[req.url!.slice(1)]
    res.writeHead(req.url!.slice(1) in words ? 200 : 404, { 'content-type': 'application/json' })
    res.end(JSON.stringify(word?.() ?? {}))
  })
  await new Promise<void>(done => server.listen(control, '127.0.0.1', done))
  return async () => { server.close(); await r.close() }
}
