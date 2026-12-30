import assert from "node:assert/strict";
import { test } from "node:test";
import { compare, scan } from "./check-ui-consistency.mjs";

const rules = (source) => scan(source).found.map((f) => f.rule + ":" + f.line);

test("what a screen draws by itself is found, with its line", () => {
  assert.deepEqual(rules("Modifier\n  .shadow(6.dp, shape)"), ["shadow:2"]);
  assert.deepEqual(rules("Brush.verticalGradient(a to b)"), ["gradient:1"]);
  assert.deepEqual(rules("val c = Color(0xFF112233)"), ["colour:1"]);
  assert.deepEqual(rules("style.copy(fontSize = 15.sp)"), ["text-size:1"]);
  assert.deepEqual(rules("RoundedCornerShape(\n  topStart = 20.dp,\n)"), ["corner:1"]);
  assert.deepEqual(rules("BasicTextField(value, {})"), ["text-field:1"]);
  assert.deepEqual(rules("import androidx.compose.material3.Button"), ["material:1"]);
  assert.deepEqual(rules("PiEdgeScrim(isTop = true, color = c)\nPiDockScrim(fade = 1.dp, solid = 2.dp, color = c)"), ["scrim:1", "scrim:2"]);
  assert.deepEqual(rules("Modifier.padding(horizontal = 14.dp)\nArrangement.spacedBy(8.dp, Alignment.End)"), ["spacing:1", "spacing:2"]);
});

test("shared parts, comments and text are not", () => {
  for (const fine of ["PiTextField(value, {})", "Modifier.piSurface(shape = PiShapes.card)", "// .shadow(6.dp)", "/* Color(0xFF) */", 'tr("Color(0xFF)", "x")', "RoundedCornerShape(percent = 50)",
    "import androidx.compose.material3.Text", "fontSize = PiType.body.fontSize",
    "Modifier.padding(horizontal = PiSpacing.pageHorizontal)", "Modifier.padding(top = 64.dp)", "Modifier.size(8.dp)", "PiFloatingPage(top = { }) { }"]) assert.deepEqual(rules(fine), [], fine);
});

test("an exception needs a reason", () => {
  assert.deepEqual(rules("// ui-check: allow shadow: the board draws this one\nModifier.shadow(1.dp)"), []);
  assert.deepEqual(rules("Modifier.shadow(1.dp) // ui-check: allow shadow: the board draws this one"), []);
  assert.deepEqual(rules("// ui-check: allow corner: the board draws this one\nModifier.shadow(1.dp)"), ["shadow:2"]);
  const bare = scan("// ui-check: allow shadow\nModifier.shadow(1.dp)");
  assert.deepEqual([bare.found.length, bare.problems.length], [1, 1]);
});

test("a new file starts at zero and a record only goes down", () => {
  const one = "Modifier.shadow(1.dp)\n", record = { "Old.kt": { shadow: 1 } };
  assert.equal(compare({ "New.kt": one }, {}).errors.length, 1);
  assert.deepEqual(compare({ "Old.kt": one }, record), { errors: [], lower: [], counts: { "Old.kt": { shadow: 1 } } });
  assert.equal(compare({ "Old.kt": one + one }, record).errors.length, 1);
  assert.equal(compare({ "Old.kt": "" }, record).lower.length, 1);
  // One kind does not make room for another.
  assert.equal(compare({ "Old.kt": "val c = Color(0xFF)" }, record).errors.length, 1);
});

test("a fade of a screen's own fails, also in a file that had one, unless the reason is written", () => {
  const own = "PiEdgeScrim(isTop = true, color = c)\n";
  assert.equal(compare({ "Old.kt": own }, { "Old.kt": { scrim: 1 } }).errors.length, 1);
  assert.deepEqual(compare({ "Old.kt": "// ui-check: allow scrim: the lower edge of a chat\n" + own }, {}).errors, []);
  assert.deepEqual(rules("PiChatEdge(tall, color)"), []);
});

test("a ring around a circle is found", () => {
  assert.deepEqual(rules("Box(Modifier.size(9.dp).border(2.dp, palette.accent.copy(alpha = 0.5f), CircleShape))"), ["ring:1"]);
  assert.deepEqual(rules("Modifier.border(1.dp, c, PiShapes.card)\nModifier.clip(CircleShape)"), []);
});
