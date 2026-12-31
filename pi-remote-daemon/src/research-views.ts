// What a research session learns about showing an answer (openspec research-draws-what-it-needs). Never about a subject: which
// picture a question needs comes from the question and from how its field draws it, which it sees while it reads.
import { COMPOSE_PARTS, SPLIT, line, mendCards } from './agent-cards.ts'

type Part = { id: string, component: string } & Record<string, unknown>
const words = (id: string, text: string, more: object = {}): Part => ({ id, component: 'Words', text, ...more })
const quiet = { role: 'caption', tone: 'muted' }
const view = (surfaceId: string, title: string, components: Part[]) => line({ version: '1.0', createSurface: { surfaceId, catalogId: 'pi.chat/v1',
  components: [{ id: 'root', component: 'Element', name: 'QuickView', version: 1, live: true, title, child: 'all' }, ...components] } })

/** Many values over two things: one path for each shade, one row for each day. */
function cells() {
  const rows = { 'Mo–Fr': '111111233222222233322111', Sat: '222111112222223333333333', Sun: '333211111122222222211111' }
  const shade: Record<string, string> = { 1: 'track', 2: 'muted', 3: 'accent' }
  const parts: Part[] = [{ id: 'all', component: 'Column', children: ['say', 'r0', 'r1', 'r2', 'hours', 'key'] }, words('say', 'Quiet every day from 4 to 6 AM.'),
    { id: 'key', component: 'Row', align: 'center', children: ['k', 'means'] }, { id: 'k', component: 'Draw', width: 12, height: 12, label: ' ', shapes: [{ kind: 'path', d: 'M0 0h12v12h-12z', fill: 'accent' }] }, words('means', 'Too loud to sleep', quiet)]
  Object.entries(rows).forEach(([day, row], i) => parts.push({ id: 'r' + i, component: 'Row', align: 'center', children: ['n' + i, 'd' + i] }, words('n' + i, day, { ...quiet, weight: 1 }),
    { id: 'd' + i, component: 'Draw', width: 288, height: 20, label: day + ', hour by hour', shapes: Object.entries(shade).map(([value, fill]) => ({ kind: 'path', fill,
      // Neighbours of one shade are one piece, which keeps the path short.
      d: [...row.matchAll(new RegExp(value + '+', 'g'))].map(m => `M${m.index * 12} 0h${m[0].length * 12 - 1}v20h-${m[0].length * 12 - 1}z`).join('') })) }))
  return view('answer-street-noise', 'When the street is loud', [...parts, { id: 'hours', component: 'Row', children: ['gap', 'h0', 'h1', 'h2', 'h3'] }, { id: 'gap', component: 'Draw', width: 40, height: 8, label: ' ', shapes: [] },
    ...['12 AM', '6 AM', '12 PM', '6 PM'].map((t, i) => words('h' + i, t, { ...quiet, weight: 6 }))])
}

/** Sizes, drawn to scale beside something he knows. 24 units are one metre. */
const scale = () => view('answer-container-size', 'A shipping container, to scale', [
  { id: 'all', component: 'Column', children: ['draw', 'names', 'say'] },
  { id: 'draw', component: 'Draw', width: 312, height: 70, label: 'A container 12.2 metres long, with a car and a person in front of it', shapes: [
    { kind: 'path', d: 'M8 4h293v62h-293z', fill: 'track', stroke: 'muted', thick: 1 },
    { kind: 'path', d: 'M20 66v-14q0-4 5-5l16-3l14-12h34l16 13l18 3q5 1 5 6v12z', fill: 'accent' }, { kind: 'circle', x: 43, y: 63, r: 6, fill: 'text' }, { kind: 'circle', x: 106, y: 63, r: 6, fill: 'text' },
    { kind: 'circle', x: 190, y: 28, r: 4.5, fill: 'text' }, { kind: 'line', x: 190, y: 36, x2: 190, y2: 62, stroke: 'text', thick: 8 }] },
  { id: 'names', component: 'Row', children: ['a', 'b', 'c'] }, words('a', 'Car 4.5 m', { ...quiet, weight: 1 }), words('b', 'Person 1.75 m', { ...quiet, weight: 1 }), words('c', '12.2 × 2.6 m', { ...quiet, weight: 1, align: 'end' }),
  words('say', 'Two cars fit nose to tail, with room to open the doors.')])

/** Said early, with how to work: it has to look while it reads. */
export const LOOK = `- While you read, notice how the people who live with this question picture it, and not only what they say. Over the years a field finds the picture that answers its question: what runs along each side, what one mark stands for, what the colour says, where the eye lands first. When a good source has such a chart, map or diagram, open the picture itself and look at it (download it, then read the file). It teaches you the form as well as the facts.`

/** Said last: it decides between all the cards and parts above it. */
export const SEE = `# What he should see

This decides between everything above. Before you write the answer, ask yourself what he would want to see at a glance, and what shape the matter itself has. Then make that. Composing a view of your own is as ordinary here as using a card with a name, needs nobody's permission, and is right whenever the ready ones would flatten the answer.

1. Name for yourself the one thing the eye should find: when, how much, how far apart, which part, what leads to what.
2. Take the form from the matter and from the pictures you met while reading:
   - values over two things, such as day and hour: cells, shaded by value, so that the good stretch shows as a patch
   - things that last, overlap or have to fit together: bars on one shared line of time
   - what rises, falls or runs out: a curve, with the moment or the limit that matters marked on it
   - a number that means something only against limits, also when he asks whether his own is high, normal or enough: its place on a scale with the zones drawn
   - sizes, distances, positions, how something is built: a drawing to scale, beside something he knows
   - how something works: the thing itself drawn in its stages, with what moves in the accent colour
   - what depends on a number of his: the same view with a slider
   - what is known by its look: a real picture
   Often the answer lies in reading two or three of these together. Then put them under each other on the same axis, in one view.
3. A table is for looking up single values and for things that differ in words. If he has to read every cell to find the answer, it is not drawn yet. The same goes for a list of steps that is really a line of time, and for a column of verdicts such as good, maybe and poor.
4. Draw with your own checked values, not with those of a picture you only glanced at. Leave out what does not change the answer. Give each colour one meaning and show it in a key, a small patch with its word. Never name a colour or call it darker or lighter, because his theme decides that: what is faint on a white page is dark on a black one. Put units and a few marks on the axis, and let the answer itself have the accent colour. Where sources disagree or nobody knows, show that too and do not draw it as certain. Before you send it, hold every length, place and shade against its number: a drawing that says something else than its own figures is worse than none. Then go through children and child once: one name without its part, and the whole card is refused.
5. A ready chart of one row of numbers is enough when that row is the whole answer. When what decides is something else too, such as where, when, how sure or above which limit, it leaves out the answer: draw that. Advice and things to do belong in the text and never take the place of the view.
6. One good view, then the answer in a sentence or two under it. The rest goes behind More as before.

A single fact, a yes or no, a definition or a short list to look things up in stays as it is: words, or a plain table. Never draw to decorate.

How to draw it: a card is 336 wide on his phone. Draw has no letters, so names and marks of an axis are Words beside or under it: a Row with Words of weight 1 before a Draw of 288, which leaves room for five letters (Mon 4, not Tonight), or a caption above a Draw of 336. Marks must stand where they belong. A row of marks is always as wide as the card, so a Draw with marks under it has one of two widths and no other: 336, or 288 beside a name, and then the row of marks begins with an empty Draw of 40. Let the scale fill that width from edge to edge, without a margin. Each mark is a Words at the left edge of its stretch, and its weight is the length of that stretch, a number up to 100: 12 AM, 6 AM, 12 PM and 6 PM under a whole day have 6, 6, 6 and 6, and 7 PM, 11 PM and 3 AM under a night until 6 AM have 4, 4 and 3. Leave out a mark whose stretch is too short for its word. From faint to strong the paints are track, line, muted, text, and accent for what matters; success, warning and error only for good, careful and bad. Cells of one shade are one path, "M0 0h11v20h-11z" for each, at most 1000 characters. More than a handful of shapes: let one piece of code work out the values and print the finished paths, in the same step as the last numbers you need, and copy them. Do not work on the look for several rounds. TimeTrack(from, to, hours true, label, blocks:[{start,end,state sure|unsure}]) draws the hours of one day by itself. Two views to copy the making from, not the subject:
${cells()}
${scale()}`

/** What the app accepts as a weight (A2uiElements.kt). */
const LEAST = 0.01, MOST = 100
/**
 * An answer whose views have a slip of the pen that would make the app refuse the whole card: a part that is named and not
 * there, weights beyond the range, one card over several lines. Everything else stays as it was written.
 */
export function mendViews(text: string): string {
  if (!text.includes('```a2ui')) return text
  return mendCards(text).replace(/```a2ui[ \t]*\n([\s\S]*?)\n[ \t]*```(?=\s|$)/g, (whole, body: string) => {
    let card: any
    try { card = JSON.parse(body) } catch { return whole }
    const parts = card?.createSurface?.components
    if (!Array.isArray(parts) || parts.some(p => !p || typeof p !== 'object')) return whole
    const by = new Map<unknown, any>(parts.map(p => [p.id, p]))
    for (const part of parts) {
      if (Array.isArray(part.children)) part.children = part.children.filter((id: unknown) => typeof id !== 'string' || by.has(id))
      const beside = Array.isArray(part.children) ? part.children.map((id: unknown) => by.get(id)).filter((p: any) => typeof p?.weight === 'number') : []
      if (!beside.some((p: any) => p.weight < LEAST || p.weight > MOST)) continue
      // Their shares stay the same: only the unit changes.
      const unit = Math.max(1, ...beside.map((p: any) => p.weight / MOST))
      for (const p of beside) p.weight = Math.max(LEAST, Math.round(p.weight / unit * 1000) / 1000)
    }
    const one = JSON.stringify(card)
    return one === body.trim() ? whole : '```a2ui\n' + one + '\n```'
  })
}

/** The parts, as the assistant has them. */
export const PARTS = `${COMPOSE_PARTS}\n${SPLIT}`
