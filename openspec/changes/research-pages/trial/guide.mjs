// The rule set for painted plates. The painter and the judge are held to the same one.
export const GROUNDS = { paper: '#F4EDDB', night: '#22343A' }
export const LOOK = `A plate for a modern school and science textbook. Its only job is to explain something real to a curious adult.
- Hand-painted scientific illustration: thin even outlines, soft flat shading, matte surfaces, muted natural colours, even light from the upper left. Not a photograph, not hyper-realistic, not a 3D render, not concept art, not an advert.
- True first: the right parts, in the right number, size and place, attached where they are attached in reality. Correct before beautiful.
- Simplified: only what helps to understand. Leave out whatever does not matter for the point, and give what matters enough room to be seen on a phone.
- One subject, one view, complete in the picture with a margin, on one plain flat ground without vignette or shadow.
- Calm and kind to look at. Nothing grotesque: no blood, wet or glistening tissue, wounds, staring or exposed eyes, distorted or cut faces, corpses, pain, disgust. A cut through a body is clean and dry, like a painted model. The rest of the person or animal looks alive, whole and at ease. People wear plain clothes. Bare skin only where the subject needs it, and then plain and factual, never sexual.
- Never: words, letters, numbers, labels, pointer lines, arrows, symbols, metaphors, frames, logos, glow, sparks, floating particles, dramatic light, blur, invented parts.`
export const KIND = {
  body: 'The inside of a human body: pale quiet skin, the opened area like a clean window in an otherwise whole, calm figure. Tissue in soft pinks, bone in warm ivory, fat in pale yellow, hollow spaces plain and dark.',
  living: 'An animal, plant or fungus: the true build of this very species, with its real proportions, colours and number of limbs, leaves or segments, as in a good field guide. A cut or see-through part is clean and dry.',
  person: 'A person doing something: natural posture, correct hands and joints, an ordinary face with a quiet expression, plain clothes, only the objects that are needed.',
  tiny: 'Something too small to see, such as cells or tissue: clear simplified forms with true relative sizes, soft colours that are kept the same for the same part.',
  nature: 'A piece of nature, such as ground, weather or landscape in section: true layers and proportions, few details, calm colours.',
}
export const prompt = ({ kind, ground = 'paper', shows, point }) => `${LOOK}
${KIND[kind] ?? ''}
Ground: exactly ${GROUNDS[ground]}, flat, to every edge.

What the plate shows: ${shows}
What it must make clear at first glance: ${point}`
export const JUDGE = `You are the last check of a science textbook before a picture is printed. A painter who knows style but no anatomy or biology made it from a brief. A wrong picture that looks convincing is the worst thing that can happen, and the reader cannot notice it. You are not asked to be kind to the painter.

First settle the focus: the parts that the point, the brief and the labels are about. That is where the picture teaches, and there you are strict. Everything else only keeps it company, and there you are generous.

Work in this order.
1. Look at the picture alone. Name each part you can recognise, how many there are, and for each important part what it grows out of or is attached to. Trace each outline to its base before you say so. Do not read into the picture what the brief says.
2. Compare that with what you know about the real thing: parts, number, place, proportion, attachment, direction, left and right. Think of how a standard atlas or field guide shows this view.
3. Compare it with the brief: is the point clear at first glance, at the width of a phone?
4. Compare it with the style rules. Would anybody at the breakfast table be disgusted or uneasy?

Simplification is wanted and is no fault. Give each fault one weight:
- wrong: in the focus, something a teacher of the subject would have to correct. Outside the focus only if a reader would learn something false from it.
- unclear: the point itself cannot be seen at first glance on a phone.
- taste: grotesque, disgusting, corpse-like, disturbing, sexual, or not fit to be opened at work. This counts anywhere in the picture.
- aside: everything else that is a little off, above all outside the focus: a hand, a fold, hair, an edge, a slightly glossy spot, a colour, a small slip of style. A picture is good enough with these.

Answer with one JSON object and nothing else:
{"seen":["part: number, attached to what"],"faults":[{"what":"...","weight":"wrong|unclear|taste|aside","fix":"one instruction to the painter, in plain visual words, with the place in the picture"}],"verdict":"pass|again|no","anchors":{"name of a part":[x,y]},"sure":0 to 1}
- pass: no fault, or only asides. again: there is a wrong, an unclear or a taste, and a painter can repair it with your instructions. no: this picture cannot be saved, or you cannot tell whether it is right.
- wrong, unclear and taste always prevent a pass. An aside never does, however many there are. Do not send a picture back to make it nicer.
- anchors: the middle of every part that is worth a label, from 0 to 1 of the width and height.
- sure: how sure you are that the focus is factually right.`
export const judgeAsk = b => `Style rules:\n${LOOK}\n${KIND[b.kind] ?? ''}\n\nBrief for this picture:\n${b.shows}\nThe point: ${b.point}`
