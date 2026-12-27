// Voice for the assistant's chat (openspec run-assistant-on-pi D13): an answer read aloud, and speech as text.
// The phone gets only sound and text. The key stays here, in memory; no text and no sound is stored or logged.
import type { FastifyInstance, FastifyReply } from 'fastify'
import { isAbsolute, join } from 'node:path'
import { Readable } from 'node:stream'
import { z } from 'zod'
import { readPrivate, readPrivateText, writePrivate } from './agent-config.ts'

const origin = (check: (u: URL) => boolean) => z.string().max(300).refine(v => {
  try { const u = new URL(v); return u.origin === v && check(u) } catch { return false }
})
const word = z.string().trim().min(1).max(200)
/** ElevenLabs' ids go into an address. */
const id = z.string().regex(/^[A-Za-z0-9_-]{1,100}$/)
const settings = z.object({
  /** The 1Password Connect server that holds the key, and the 0600 file with its access token. */
  connect: origin(u => u.protocol === 'https:' || u.protocol === 'http:'),
  tokenFile: z.string().max(1024).refine(isAbsolute),
  /** By name or by id. */
  vault: word, item: word, field: word,
  voiceId: id,
  model: id.default('eleven_flash_v2_5'),
  sttModel: id.default('scribe_v3'),
  monthlyCharacters: z.int().min(0).max(1e9),
  monthlySeconds: z.int().min(0).max(1e9),
  /** For tests. Loopback only: the key travels to it. */
  baseUrl: origin(u => u.protocol === 'http:' && u.hostname === '127.0.0.1').default('https://api.elevenlabs.io'),
}).strict()
export type VoiceSettings = z.infer<typeof settings>

/** What the phone is told. `key`: the service or the password manager does not accept how this Mac is set up. */
export type VoiceReason = 'off' | 'limit' | 'key' | 'busy' | 'unreachable'
const STATUS: Record<VoiceReason, number> = { off: 404, limit: 429, key: 503, busy: 503, unreachable: 503 }
class Refused extends Error { reason: VoiceReason; constructor(reason: VoiceReason) { super(reason); this.reason = reason } }

/** Sound for the phone: 16-bit little-endian mono samples (StudioVoice.kt expects these rates). */
export const SPEAK_RATE = 24_000
export const HEAR_RATE = 16_000
const HEAR_SECONDS = 125
const PART = 800
/** An answer longer than this is not read. */
const MAX_TEXT = 200_000

// ---------------------------------------------------------------- what is read

const FENCE = /^\s*(?:>\s*)*(`{3,}|~{3,})\s*([\w-]*)/
const ITEM = /^\s*(?:[-*+]|\d{1,3}[.)])\s+/
const LONG_LIST = 6, READ_ITEMS = 3

/** An answer as it is said: words only. Cards, code and tables become a few words, long lists their beginning. */
export function spoken(markdown: string): string {
  const han = /\p{Script=Han}/u.test(markdown)
  const say = (zh: string, en: string) => han ? zh : en
  const out: string[] = []
  const lines = markdown.replace(/\r\n?/g, '\n').replace(/<!--[\s\S]*?-->/g, '').split('\n')
  const table = (i: number) => /^\s*\|/.test(lines[i] ?? '') || ((lines[i] ?? '').includes('|') && /^\s*:?-{2,}:?\s*(\|\s*:?-+:?\s*)+$/.test(lines[i + 1] ?? ''))
  for (let i = 0; i < lines.length; i++) {
    const fence = FENCE.exec(lines[i])
    if (fence) {
      const end = new RegExp('^\\s*(?:>\\s*)*' + (fence[1][0] === '`' ? '`' : '~') + `{${fence[1].length},}\\s*$`)
      while (++i < lines.length && !end.test(lines[i]));
      const kind = fence[2].toLowerCase()
      out.push(['a2ui', 'pi-ui'].includes(kind) ? say('聊天里有一张卡片。', 'There is a card in the chat.')
        : ['mermaid', 'svg'].includes(kind) ? say('聊天里有一张图。', 'There is a picture in the chat.')
        : say('聊天里有一段代码。', 'There is code in the chat.'))
      continue
    }
    if (/^\s*(\$\$|\\\[)/.test(lines[i])) {
      const close = lines[i].includes('$$') ? '$$' : '\\]'
      if (!lines[i].trim().slice(2).includes(close)) while (++i < lines.length && !lines[i].includes(close));
      out.push(say('聊天里有一个公式。', 'There is a formula in the chat.'))
      continue
    }
    if (table(i)) {
      while (i + 1 < lines.length && lines[i + 1].includes('|')) i++
      out.push(say('聊天里有一张表格。', 'There is a table in the chat.'))
      continue
    }
    if (ITEM.test(lines[i])) {
      const items: string[] = []
      for (; i < lines.length && lines[i].trim() && !FENCE.test(lines[i]); i++)
        if (ITEM.test(lines[i])) items.push(lines[i].replace(ITEM, '').replace(/^\[[ xX]\]\s+/, ''))
        else items[items.length - 1] += ' ' + lines[i].trim()
      i--
      const long = items.length > LONG_LIST
      out.push(...(long ? items.slice(0, READ_ITEMS) : items).map(t => sentence(plain(t, say), han)))
      if (long) out.push(say(`聊天里还有 ${items.length - READ_ITEMS} 项。`, `And ${items.length - READ_ITEMS} more in the chat.`))
      continue
    }
    if (/^\s*([-*_=])(\s*\1){2,}\s*$/.test(lines[i])) { out.push(''); continue }
    const heading = /^\s*#{1,6}\s+/.test(lines[i])
    const text = plain(lines[i].replace(/^\s*(?:>\s*)*(?:#{1,6}\s+)?/, ''), say)
    out.push(heading ? sentence(text, han) : text)
  }
  // The same few words are not said twice in a row.
  const kept = out.filter((l, n) => !l || l !== out.slice(0, n).findLast(Boolean))
  return kept.join('\n').replace(/[ \t]+/g, ' ').replace(/ ?\n ?/g, '\n').replace(/\n{2,}/g, '\n').trim()
}

const sentence = (text: string, han: boolean) => !text || /[.!?:;,…。！？：；，]["'”’)]*$/.test(text) ? text : text + (han ? '。' : '.')

/** One line without its marks. Square brackets go too: the newer voices take them as stage directions. */
function plain(line: string, say: (zh: string, en: string) => string): string {
  const link = say('链接', 'a link')
  return line
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replace(/\[\^?\d+\](?:\([^)]*\))?/g, '')
    .replace(/\[([^\]]*)\]\([^)]*\)/g, (_m, text) => /^https?:/.test(text) ? link : text)
    .replace(/<?\b(?:https?:\/\/|www\.)[^\s<>()，。]*[^\s<>()，。.,;:!?]>?/g, link)
    .replace(/(`+)(.+?)\1/g, (_m, _t, code) => code.trim().length <= 40 ? code.trim() : say('一段代码', 'some code'))
    .replace(/<\/?[a-zA-Z][^<>]*>/g, '')
    .replace(/(\*\*|__|~~)(?=\S)(.+?)\1/g, '$2')
    .replace(/(^|[^\w*])[*_](?=\S)([^*_]+?)[*_](?![\w*])/g, '$1$2')
    .replace(/[[\]]/g, '')
    .replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&nbsp;/g, ' ').replace(/&quot;/g, '"')
    .replace(/[\p{Extended_Pictographic}\u200d\ufe0f\u{1f3fb}-\u{1f3ff}]/gu, '')
    .replace(/\s+/g, ' ').trim()
}

/** Pieces of at most [max] characters that end where a sentence does, so that a stopped answer costs no more than it said. */
export function parts(text: string, max = PART): string[] {
  const out: string[] = []
  let now = ''
  for (const { segment } of new Intl.Segmenter(undefined, { granularity: 'sentence' }).segment(text)) {
    if (now && now.length + segment.length > max) { out.push(now); now = '' }
    now += segment
    while (now.length > max) {
      let cut = now.lastIndexOf(' ', max)
      if (cut < max / 2) cut = /[\ud800-\udbff]/.test(now[max - 1]) ? max - 1 : max
      out.push(now.slice(0, cut)); now = now.slice(cut)
    }
  }
  return [...out, now].map(p => p.trim()).filter(Boolean)
}

// ---------------------------------------------------------------- the routes

const usage = z.object({ month: z.string(), characters: z.number().min(0), seconds: z.number().min(0) })
type Kind = 'characters' | 'seconds'

export function registerVoice(app: FastifyInstance, dir: string) {
  const configured = () => { const raw = readPrivate(join(dir, 'voice.json')); return raw === null ? null : settings.parse(raw) }
  const need = () => {
    let own
    try { own = configured() } catch { throw new Refused('key') }
    if (!own) throw new Refused('off')
    return own
  }

  // ---- the month's use, saved before a request so that a crash cannot forget it
  const usageFile = join(dir, 'voice-usage.json')
  const used = () => {
    const month = new Date().toISOString().slice(0, 7), none = { month, characters: 0, seconds: 0 }
    // A count that cannot be read is not zero.
    try { const raw = readPrivate(usageFile); if (raw === null) return none; const now = usage.parse(raw); return now.month === month ? now : none }
    catch { throw new Refused('limit') }
  }
  const limit = (own: VoiceSettings, kind: Kind) => kind === 'characters' ? own.monthlyCharacters : own.monthlySeconds
  const room = (own: VoiceSettings, kind: Kind, amount: number) => { const now = used(); if (now[kind] + amount > limit(own, kind)) throw new Refused('limit'); return now }
  const count = (own: VoiceSettings, kind: Kind, amount: number) => { const now = room(own, kind, amount); writePrivate(usageFile, { ...now, [kind]: Math.max(0, now[kind] + amount) }) }

  // ---- the key
  let held: { from: string, key: Promise<string> } | null = null
  const key = (own: VoiceSettings) => {
    const from = JSON.stringify([own.connect, own.tokenFile, own.vault, own.item, own.field])
    if (held?.from !== from) {
      const mine = held = { from, key: fetchKey(own) }
      mine.key.catch(() => { if (held === mine) held = null })
    }
    return held.key
  }

  /** Asks ElevenLabs. Use is counted first and given back when it was refused, which costs nothing. */
  async function ask(own: VoiceSettings, path: string, body: () => { body: string | FormData, type?: string }, kind: Kind, amount: number, wait: number, gone: AbortSignal): Promise<Response> {
    const secret = await key(own)
    gone.throwIfAborted()
    count(own, kind, amount)
    const { type, ...rest } = body()
    // Only the wait for the beginning is limited: a long answer takes as long as it takes.
    const late = new AbortController(), timer = setTimeout(() => late.abort(), wait)
    let answer: Response
    try {
      answer = await fetch(own.baseUrl + path, { method: 'POST', redirect: 'error', signal: AbortSignal.any([gone, late.signal]),
        headers: { 'xi-api-key': secret, ...(type ? { 'content-type': type } : {}) }, ...rest })
    } catch { throw new Refused('unreachable') } finally { clearTimeout(timer) }
    if (answer.ok) return answer
    count(own, kind, -amount)
    const detail: any = await answer.json().then((b: any) => b?.detail, () => null)
    const code = String(detail?.code ?? '') + ' ' + String(detail?.status ?? '')
    const reason: VoiceReason = answer.status === 402 || /credit|quota|limit_reached/.test(code) ? 'limit'
      : answer.status === 429 ? 'busy' : answer.status < 500 ? 'key' : 'unreachable'
    // The key may have been changed in the password manager: the next try reads it again.
    if (reason === 'key') held = null
    console.warn(`voice: ${reason} (${answer.status})`)
    throw new Refused(reason)
  }

  const guarded = <T>(work: (req: any, reply: FastifyReply, gone: AbortSignal) => Promise<T>) => async (req: any, reply: FastifyReply) => {
    // The phone hangs up to stop: then nothing more is asked for or paid.
    const gone = new AbortController()
    reply.raw.on('close', () => gone.abort())
    try { return await work(req, reply, gone.signal) }
    catch (e) {
      if (gone.signal.aborted) return reply.code(503).send({ error: 'unreachable' })
      if (e instanceof Refused) return reply.code(STATUS[e.reason]).send({ error: e.reason })
      throw e
    }
  }

  let complained = ''
  app.get('/api/v1/voice', async () => {
    try { return { available: configured() !== null } }
    catch (e: any) { if (complained !== e.message) console.warn('voice.json cannot be used'); complained = e.message; return { available: false } }
  })

  app.post('/api/v1/voice/speak', { bodyLimit: 1024 * 1024 }, guarded(async (req, reply, gone) => {
    const { text } = z.object({ text: z.string().max(MAX_TEXT) }).strict().parse(req.body)
    const own = need(), all = spoken(text), [first, ...rest] = parts(all)
    if (!first) return reply.code(204).send()
    room(own, 'characters', all.length)
    const say = (part: string) => ask(own, `/v1/text-to-speech/${own.voiceId}/stream?output_format=pcm_${SPEAK_RATE}`,
      () => ({ body: JSON.stringify({ text: part, model_id: own.model }), type: 'application/json' }), 'characters', part.length, 20_000, gone)
    // The first part is asked for before the answer begins, so that a refusal can still be told.
    const beginning = await say(first)
    return reply.type('audio/pcm').send(Readable.from(async function* () {
      let odd = false
      for (let answer: Response | null = beginning; answer; answer = rest.length ? await say(rest.shift()!) : null) {
        for await (const chunk of answer.body!) { if (chunk.length % 2) odd = !odd; yield Buffer.from(chunk) }
        // Half a sample would turn everything after it into noise.
        if (odd) { odd = false; yield Buffer.alloc(1) }
      }
    }(), { objectMode: false }))
  }))

  // Its own scope, so that a raw body is accepted here only. It is held in memory and never written.
  void app.register(async scope => {
    scope.addContentTypeParser('application/octet-stream', { parseAs: 'buffer' }, (_req, body, done) => done(null, body))
    scope.post('/api/v1/voice/hear', { bodyLimit: HEAR_SECONDS * HEAR_RATE * 2 }, guarded(async (req, _reply, gone) => {
      if (!Buffer.isBuffer(req.body)) throw Object.assign(new Error('Request rejected'), { statusCode: 415 })
      const own = need(), seconds = req.body.length / 2 / HEAR_RATE
      if (seconds < 0.3) return { text: '' }
      const answer = await ask(own, '/v1/speech-to-text', () => {
        const form = new FormData()
        form.set('model_id', own.sttModel)
        form.set('file_format', 'pcm_s16le_16')
        form.set('tag_audio_events', 'false')
        form.set('file', new Blob([req.body]), 'speech.pcm')
        return { body: form }
      }, 'seconds', Math.ceil(seconds), 60_000, gone)
      const heard = z.object({ text: z.string() }).safeParse(await answer.json().catch(() => null))
      if (!heard.success) throw new Refused('unreachable')
      return { text: heard.data.text.trim().slice(0, 20_000) }
    }))
  })
}

/** Reads the key from 1Password Connect: vault, item and field, each by name or id. */
async function fetchKey(own: VoiceSettings): Promise<string> {
  let token
  try { token = readPrivateText(own.tokenFile)?.trim() } catch { /* not the owner's alone */ }
  if (!token) throw new Refused('key')
  const get = async (path: string): Promise<any> => {
    let answer
    try { answer = await fetch(own.connect + '/v1/vaults' + path, { redirect: 'error', signal: AbortSignal.timeout(10_000), headers: { authorization: 'Bearer ' + token } }) }
    catch { throw new Refused('unreachable') }
    if (!answer.ok) throw new Refused(answer.status < 500 ? 'key' : 'unreachable')
    return answer.json().catch(() => { throw new Refused('unreachable') })
  }
  const pick = (list: any, wanted: string, name: string) => {
    const found = Array.isArray(list) ? list.find(e => e?.id === wanted) ?? list.find(e => e?.[name] === wanted) : null
    if (!found) throw new Refused('key')
    return found
  }
  const vault = encodeURIComponent(pick(await get(''), own.vault, 'name').id)
  const item = encodeURIComponent(pick(await get(`/${vault}/items`), own.item, 'title').id)
  const value = pick((await get(`/${vault}/items/${item}`)).fields, own.field, 'label').value
  // Anything else could not be sent as a header.
  if (typeof value !== 'string' || !/^[\x21-\x7e]{8,500}$/.test(value.trim())) throw new Refused('key')
  return value.trim()
}
