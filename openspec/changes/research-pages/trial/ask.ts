// One question at one service, in a research session of its own with the owner's models and a practice folder.
import { mkdir, writeFile } from 'node:fs/promises'
import { join } from 'node:path'
const D = process.env.ASK_SRC + '/'
const { loadConfig } = await import(D + 'config.ts'); const { Session } = await import(D + 'session.ts'); const { levelsFor } = await import(D + 'research-levels.ts')
const [service, level, name, ...words] = process.argv.slice(2); const root = process.env.ASK_OUT!
const cwd = join(root, 'knowledge'); await mkdir(cwd, { recursive: true }); await mkdir(join(root, 'sessions'), { recursive: true })
const config = { ...loadConfig(), knowledgeRoot: cwd, sessionRoot: join(root, 'sessions'), notesVault: join(root, 'vault') }
const t0 = Date.now(); const s = new Session(config, 'knowledge', cwd, () => {}, undefined, [], { PI_PLATES: join(root, 'pictures') })
const wait = async (done: () => boolean, ms: number, what: string) => { const end = Date.now() + ms; while (!done()) { if (Date.now() > end || s.closed) throw Error(what); await new Promise(r => setTimeout(r, 50)) } }
try {
  await (s as any).openFresh?.() ?? await (s as any).openNew?.()
  if (!s.sessionFile) { await wait(() => !!s.ready, 15000, 'not ready'); await s.request('session.open', { session: {}, trust: true }, 20000).catch(() => {}) }
  const opened = Date.now() - t0
  const models = await s.request('model.list', {}, 20000) as any
  const list = models.models ?? models; const l = levelsFor(list).find((x: any) => x.id === service).levels.find((x: any) => x.id === level)
  if (!l.model) throw Error('no model for ' + service + ' ' + level)
  await s.request('model.set', { provider: l.model.provider, id: l.model.id, modelId: l.model.id, persist: false }); await s.request('thinking.set', { level: l.effort, persist: false })
  const t1 = Date.now(); s.request('session.prompt', { text: words.join(' '), message: words.join(' ') }, 610000).catch(e => console.error('prompt: ' + e.message))
  await wait(() => s.running, 20000, 'did not begin'); await wait(() => !s.running, 600000, 'too long')
  const state = await s.request('session.snapshot', { messages: true }) as any
  await writeFile(join(root, name + '.json'), JSON.stringify({ service, level, model: l.model, question: words.join(' '), seconds: (Date.now() - t1) / 1000, opened, messages: state.messages }, null, 1))
  const tools = state.messages.flatMap((m: any) => Array.isArray(m.content) ? m.content.filter((c: any) => c.type === 'toolCall').map((c: any) => c.name) : [])
  const last = state.messages.findLast((m: any) => m.role === 'assistant'); const text = (last?.content ?? []).filter((c: any) => c.type === 'text').map((c: any) => c.text).join('\n')
  await writeFile(join(root, name + '.md'), text)
  console.log(`${service} ${level} = ${l.model.id} ${l.effort} | open ${opened} ms, answer ${((Date.now() - t1) / 1000).toFixed(1)} s | ${tools.join(', ') || 'no tools'} | ${text.length} characters${last?.errorMessage ? ' | ERROR ' + last.errorMessage.slice(0, 200) : ''}`)
} catch (e: any) { console.log(service + ' failed: ' + e.message) } finally { s.stop?.() }
process.exit()
