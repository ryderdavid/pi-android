// What a research session learns about showing an answer (openspec research-draws-what-it-needs). Never about a subject: which
// picture a question needs comes from the question and from how its field draws it, which it sees while it reads.
import { COMPOSE_PARTS, SPLIT, mendCards } from './agent-cards.ts'
import { PAGES } from './research-pages.ts'

/** Said early, with how to work: it has to look while it reads. */
export const LOOK = `- While you read, notice how the people who live with this question picture it, and not only what they say. Over the years a field finds the picture that answers its question: what runs along each side, what one mark stands for, what the colour says, where the eye lands first. When a good source has such a chart, map or diagram, open the picture itself and look at it (download it, then read the file). It teaches you the form as well as the facts.`

/** Said last: it decides between all the cards and parts above it. */
export const SEE = `# What he should see

This decides between everything above. Before you write the answer, ask yourself what he would want to see at a glance, and what shape the matter itself has. Then make that. Making a page of your own is the ordinary way here and needs nobody's permission.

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
6. One good view for an answer.

A single fact, a yes or no, a definition or a short list to look things up in stays as it is: words, or a plain table. Never draw to decorate.

${PAGES}`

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
