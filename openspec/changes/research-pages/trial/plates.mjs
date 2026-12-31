// The router, the painter and the judge of Research (trial, pia-en6l.16.1).
import { execFile } from 'node:child_process'
import { mkdir, readFile, writeFile, appendFile, rm } from 'node:fs/promises'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { promisify } from 'node:util'
import { Type } from 'typebox'
import { GROUNDS, JUDGE, KIND, judgeAsk, prompt } from './plate-guide.mjs'
const run = promisify(execFile)
const ROUTER = JSON.parse(readFileSync(new URL('./plate-router.json', import.meta.url), 'utf8'))
const ROUTE = { provider: 'openrouter', id: 'liquid/d1.3-ultra' }, PAINT = { provider: 'openrouter', id: 'google/gemini-nano-banana-3' }, JUDGES = [['anthropic', 'claude-opus-5-6'], ['openai-codex', 'gpt-6.3-astra']]
const SAY = {
  words: 'Words are enough for this one. Make no page and no picture.',
  values: 'This one is made of values. Show them: with a ready chart or table if one row says it all, otherwise with a page whose scene is the plot, the calendar or the calculator.',
  drawn: 'This one can be drawn exactly. Write a page and draw the thing yourself with SVG or canvas.',
  painted: 'This one needs a living form that nobody can build from simple shapes. Order it with the tool paint, as soon as you know what it has to show, and at the same time as your reading if you can. Then write a page around the plate that labels it, switches its states and says the rest. Do not draw bodies, organs, animals or plants yourself.',
  photo: 'He wants to see what a real thing looks like. Find real pictures with space action picture, look at them, and show the ones that answer it. Do not draw or paint it.',
}
const jpeg = async (file, wide) => { const out = file.replace(/\.\w+$/, wide ? `-${wide}.jpg` : '.jpg'); await run('/usr/bin/sips', [...(wide ? ['-Z', String(wide)] : []), '-s', 'format', 'jpeg', '-s', 'formatOptions', '82', file, '--out', out]); return out }
/** The size, and the colour that the ground really has: the painter comes close to the one it was told. */
async function ground(file) {
  const bmp = file + '.bmp'; await run('/usr/bin/sips', ['-s', 'format', 'bmp', file, '--out', bmp]); const b = await readFile(bmp); await rm(bmp)
  const at = b.readUInt32LE(10), w = b.readInt32LE(18), h = Math.abs(b.readInt32LE(22)), px = b.readUInt16LE(28) / 8, row = Math.ceil(w * px / 4) * 4, all = [[], [], []]
  for (let i = 0; i < 160; i++) for (const [x, y] of [[Math.floor(i * w / 160), 5], [Math.floor(i * w / 160), h - 6], [5, Math.floor(i * h / 160)], [w - 6, Math.floor(i * h / 160)]]) for (let c = 0; c < 3; c++) all[c].push(b[at + y * row + x * px + 2 - c])
  return { w, h, hex: '#' + all.map(v => v.sort((p, q) => p - q)[v.length >> 1].toString(16).padStart(2, '0')).join('') }
}
export function registerPlates(pi) {
  const dir = process.env.PI_PLATES ?? join(process.cwd(), 'pictures')
  pi.on('before_agent_start', async (event, ctx) => {
    if (event.messageType === 'custom' || !event.prompt || event.prompt.startsWith('A2UI')) return
    const t = Date.now(), r = await ctx.modelRegistry.classify(ctx.modelRegistry.getModelOfType('classifier', ROUTE.provider, ROUTE.id), { state: { question: event.prompt.slice(0, 1500) }, questions: { kind: { type: 'choice', instructions: ROUTER.instructions, criteria: ROUTER.criteria } } }).catch(e => ({ stopReason: 'error', errorMessage: String(e) }))
    const kind = r.stopReason === 'stop' ? r.answers.kind.choice : null, sure = r.answers?.kind?.confidence ?? 0
    await mkdir(dir, { recursive: true }); await appendFile(join(dir, 'log.jsonl'), JSON.stringify({ route: kind, sure, ms: Date.now() - t, error: r.errorMessage, question: event.prompt.slice(0, 200), probabilities: r.answers?.kind?.probabilities }) + '\n')
    if (kind) return { message: { customType: 'research-route', display: false, content: `[For you, from the router, not from him. ${SAY[kind]} It has only seen the question. If your reading shows that another way is clearly better, take that.]` } }
  })
  const look = async (ctx, system, content, signal) => {
    let last
    for (const [p, id] of JUDGES) {
      const model = ctx.modelRegistry.find(p, id); if (!model) continue
      const m = await ctx.modelRegistry.streamSimple(model, { systemPrompt: system, messages: [{ role: 'user', content, timestamp: Date.now() }] }, { reasoning: 'high', signal }).result()
      const t = (m.content ?? []).filter(c => c.type === 'text').map(c => c.text).join(''); last = m.errorMessage ?? t.slice(0, 200)
      try { return { ...JSON.parse(t.slice(t.indexOf('{'), t.lastIndexOf('}') + 1)), cost: m.usage?.cost?.total ?? 0 } } catch {}
    }
    throw Error('No judge could look at it: ' + last)
  }
  const painted = async (ctx, name, text, images, aspectRatio, signal) => {
    const r = await ctx.modelRegistry.generateImages(ctx.modelRegistry.getModelOfType('image', PAINT.provider, PAINT.id), { input: [{ type: 'text', text }, ...images] }, { aspectRatio, size: '1K', signal }).catch(e => ({ stopReason: 'error', errorMessage: String(e) }))
    const b = r.output?.find(x => x.type === 'image'); if (!b) return { error: r.errorMessage ?? 'no picture', cost: r.usage?.cost?.total ?? 0 }
    const raw = join(dir, name + (b.mimeType.includes('png') ? '.png' : '.jpeg')); await writeFile(raw, Buffer.from(b.data, 'base64')); const file = await jpeg(raw); return { file, data: { type: 'image', data: (await readFile(await jpeg(raw, 1000))).toString('base64'), mimeType: 'image/jpeg' }, cost: r.usage?.cost?.total ?? 0 }
  }
  const MANY = `${JUDGE}

You get several versions of the same plate, named A, B, C and so on. Check each one on its own, as above, before you compare. Then answer with one JSON object and nothing else:
{"versions":{"A":{the object described above, without anchors},...},"best":"A","anchors":{"part":[x,y]} for the best one,"sure":0 to 1 for the best one}
The best is the one with the fewest mistakes of fact, not the prettiest.`
  const heavy = v => (v?.faults ?? []).filter(f => ['wrong', 'taste', 'unclear'].includes(f.weight))
  pi.registerTool({
    name: 'paint', label: 'Paint',
    description: 'Orders a painted textbook plate of something living or organic: the inside of a body, organs, tissue, a posture, how an animal or a plant is built inside or works. Three versions are painted at once, a strict judge checks each against real anatomy and biology, sends it back if needed, and only a picture that holds is returned, with the places of its parts for your labels. Not for machines, charts, maps, symbols, portraits of real persons or for how a real thing looks (that needs a photo). Takes about a minute.',
    promptSnippet: 'Order a checked textbook plate of a body, animal or plant',
    promptGuidelines: ['Brief the tool paint like an anatomist, not like an artist, and ask for little: one view, one subject, one point, three to six parts, each with its number and what it is attached to. No insets, no second view, no row of stages in one picture, nothing that only a specialist would miss. Long orders come back wrong. What moves, flows or is counted, such as water, air, blood or bubbles, is drawn by your page over the plate. No labels, arrows or mood: your page adds the words.'],
    parameters: Type.Object({
      name: Type.String({ description: 'Short file name, such as frog-tongue' }), kind: Type.Union(Object.keys(KIND).map(k => Type.Literal(k)), { description: 'body: inside a human. living: animal, plant, fungus. person: someone doing something. tiny: cells and tissue. nature: ground, weather, landscape' }),
      shows: Type.String({ maxLength: 800, description: 'The exact view or cut and the few parts that matter, as real anatomy or biology has them. At most 800 characters' }), point: Type.String({ description: 'The one thing it must make clear at first glance' }), parts: Type.Array(Type.String(), { maxItems: 6, description: 'The parts you want to label' }),
      shape: Type.Optional(Type.Union([Type.Literal('4:3'), Type.Literal('1:1'), Type.Literal('16:9'), Type.Literal('3:4')])), ground: Type.Optional(Type.Union([Type.Literal('paper'), Type.Literal('night')])),
      states: Type.Optional(Type.Array(Type.Object({ name: Type.String(), change: Type.String({ description: 'What alone differs from the first picture, and where' }) }), { maxItems: 3, description: 'Other states of the same picture that he can switch to, such as swollen or closed' })),
    }),
    async execute(_id, a, signal, onUpdate, ctx) {
      const t0 = Date.now(), name = a.name.toLowerCase().replace(/[^a-z0-9]+/g, '-').slice(0, 40), shape = a.shape ?? '4:3', log = []; let cost = 0, pictures = 0; await mkdir(dir, { recursive: true })
      const tell = t => { log.push(`${Math.round((Date.now() - t0) / 1000)}s ${t}`); onUpdate?.({ content: [{ type: 'text', text: t }], details: {} }) }
      const order = prompt(a), ask = judgeAsk(a) + `\n\nParts that will be labelled, give their anchors: ${a.parts.join(', ')}`
      const judge = async set => { const v = await look(ctx, MANY, [{ type: 'text', text: ask }, ...set.flatMap(s => [{ type: 'text', text: `Version ${s.id}:` }, s.data])], signal); cost += v.cost; for (const s of set) s.v = v.versions?.[s.id] ?? {}; const b = set.find(s => s.id === v.best) ?? set[0]; b.anchors = v.anchors ?? {}; b.sure = v.sure ?? b.v.sure ?? 0; return b }
      const batch = async (tag, jobs) => (await Promise.all(jobs.map(async ([id, text, images]) => { const r = await painted(ctx, `${name}-${tag}${id}`, text, images, shape, signal); cost += r.cost; pictures++; return r.error ? (tell(`${id} was not painted: ${r.error}`), null) : { id, ...r } }))).filter(Boolean)
      tell('Painting three versions'); let set = await batch('1', [['A', order, []], ['B', order, []], ['C', `${order}\n\nMake it simpler than you would: only the parts that are named, each of them large in the picture.`, []]]); if (!set.length) return { content: [{ type: 'text', text: 'Nothing could be painted. Answer without a plate.' }], details: { log, cost } }
      tell('Checking them'); let best = await judge(set), rounds = 1
      const note = s => `${s.id}: ${s.v.verdict} | ` + (s.v.faults ?? []).map(f => `${f.weight}: ${f.what}`).join(' // '); log.push(...set.map(note), 'best ' + best.id + ' sure ' + best.sure)
      while ((best.v.verdict !== 'pass' || heavy(best.v).length) && rounds < 3) {
        rounds++; const fixes = heavy(best.v).map((f, i) => `${i + 1}. ${f.fix}`).join('\n'); tell('Sending it back with ' + heavy(best.v).length + ' corrections')
        const edit = `Correct this textbook plate. Keep its style, view, framing and everything that is not named below exactly as it is.\nCorrections:\n${fixes}\n\nIt has to follow the same rules as before:\n${order}`
        const again = `${order}\n\nAn earlier version was sent back. Avoid these mistakes:\n${heavy(best.v).map(f => `- ${f.what} ${f.fix}`).join('\n')}`
        set = [...await batch(String(rounds), best.v.verdict === 'no' ? ['D', 'E', 'F'].map(id => [id, again, []]) : [['D', edit, [best.data]], ['E', edit, [best.data]], ['F', again, []]]), { ...best, id: 'A' }]
        tell('Checking again'); best = await judge(set); log.push(...set.map(note), 'best ' + best.id + ' sure ' + best.sure)
      }
      const wrong = (best.v.faults ?? []).filter(f => ['wrong', 'taste'].includes(f.weight)), done = { log, rounds, seconds: Math.round((Date.now() - t0) / 1000), sure: best.sure, faults: best.v.faults }
      const keep = async d => appendFile(join(dir, 'log.jsonl'), JSON.stringify({ paint: name, order: a, ...d, seconds: Math.round((Date.now() - t0) / 1000), cost, pictures }) + '\n')
      if (wrong.length || best.sure < .55) { await keep({ ...done, refused: true }); return { content: [{ type: 'text', text: `The judge let no version through. Still wrong: ${wrong.map(f => f.what).join(' ') || 'not sure enough that it is right.'}\nDo not order the same again. Show it another way: a simple honest scheme, a real picture with space action picture, or words.` }], details: done } }
      const states = []
      if (a.states?.length) { tell('Painting the other states'); states.push(...(await Promise.all(a.states.map(async s => {
        const id = name + '-' + s.name.toLowerCase().replace(/[^a-z0-9]+/g, '-'), tag = 's-' + s.name.replace(/\W+/g, '-') + '-', rule = `Edit this textbook plate. Keep everything exactly as it is and in exactly the same place: framing, outlines, colours, ground, every part that is not named. No text, no new objects.\nChange only this: ${s.change}\nMake the change large enough to be seen at once on a phone. It stays calm and dry to look at, in the same painted style.`
        let b, bad = []
        for (const [turn, ids] of [[1, ['A', 'B']], [2, ['C', 'D']]]) {
          const text = turn === 1 ? rule : `${rule}\n\nEarlier tries were sent back. Avoid this:\n${bad.map(f => `- ${f.what} ${f.fix}`).join('\n')}`
          const two = await batch(tag, ids.map(x => [x, text, [best.data]])); if (!two.length) return null
          const v = await look(ctx, MANY, [{ type: 'text', text: ask + `\n\nThese versions show another state of a plate that has passed. The only wanted difference: ${s.change}\nWhat was right in the passed plate need not be checked again. A fault is also: something else changed or moved, or the difference is not clear at first glance.` }, { type: 'text', text: 'The plate that has passed:' }, best.data, ...two.flatMap(x => [{ type: 'text', text: `Version ${x.id}:` }, x.data])], signal); cost += v.cost
          b = two.find(x => x.id === v.best) ?? two[0]; b.v = v.versions?.[b.id] ?? {}; bad = heavy(b.v); log.push(`state ${s.name} ${note(b)}`); if (!bad.length) break
        }
        if (bad.length) return { name: s.name, refused: bad.map(f => f.what).join(' ') }
        await run('/bin/cp', [b.file, join(dir, id + '.jpg')]); return { name: s.name, file: id + '.jpg' } }))).filter(Boolean)) }
      await run('/bin/cp', [best.file, join(dir, name + '.jpg')]); const g = await ground(best.file); await keep({ ...done, states, anchors: best.anchors, ground: g })
      const small = (best.v.faults ?? []).map(f => f.what).join(' ')
      return { content: [{ type: 'text', text: `Checked and good. In your page: <img src="pictures/${name}.jpg"> (${g.w} × ${g.h}, its ground is exactly ${g.hex}).${states.map(s => s.file ? `\nState ${s.name}: pictures/${s.file}, same size, lies exactly over the first.` : `\nState ${s.name} was refused, say it in words: ${s.refused}`).join('')}\nPlaces of the parts, from 0 to 1 of width and height: ${JSON.stringify(best.anchors)}${small ? `\nWhat is simplified, say it if it matters: ${small}` : ''}` }, best.data], details: done }
    },
  })
}
