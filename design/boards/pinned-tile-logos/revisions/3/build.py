"""Two ways to give the logos in the pinned tiles one size and one place. Parts and colours come from the board pinned-model-tiles.
Needs coloraide and svgelements."""
import re, sys, pathlib
from svgelements import Path
here = pathlib.Path(__file__).parent; base = here.parent / "pinned-model-tiles"
sys.path.insert(0, str(base))
src = (base / "build.py").read_text(); exec(compile(src[:src.index("SIX = [")].replace("__file__", repr(str(base / "build.py"))), "parts", "exec"))
raw = logo; here = pathlib.Path(__file__).parent  # the parts brought their own

def even(name):
    """The same visual size for every logo: its real outline, centred, sized halfway between equal width and equal area, and no side beyond the box."""
    s = raw(name)
    if name == "server": return s
    b = [Path(d).bbox() for d in re.findall(r'<path[^>]*?\sd="([^"]+)"', s) if not d.startswith("M24 0H0v24") and d != "M0 0h24v24H0z"]
    x0, y0, x1, y1 = min(i[0] for i in b), min(i[1] for i in b), max(i[2] for i in b), max(i[3] for i in b)
    w, h = x1 - x0, y1 - y0; v = max(((w * h) ** .5 + max(w, h)) / 2 / .91, w, h)
    print(f"{name:10} {w:4.1f} x {h:4.1f}  scale {24 / v:.2f}  moved {12 - (x0 + x1) / 2:+.1f} {12 - (y0 + y1) / 2:+.1f}") if name not in SEEN else None; SEEN.add(name)
    return re.sub(r'viewBox="[^"]+"', f'viewBox="{(x0 + x1 - v) / 2:.2f} {(y0 + y1 - v) / 2:.2f} {v:.2f} {v:.2f}"', s)
SEEN = set()
def who(lab, via): return f'<span class="who"><span class="mk">{logo(lab)}</span>' + (f'<span class="via">{raw(via)}</span>' if via else "") + "</span>"

NEW = '''
/* The logo's box is what the layout sees; the badge hangs on it and takes no space. Logo and name are centred together. */
.who{display:grid;place-items:center}.mk{display:block;width:var(--logo);height:var(--logo)}.mk svg{width:100%;height:100%}
.tile{padding:var(--pad) 8px}.tile b{flex:1;display:grid;place-items:center;margin:0;padding-top:var(--gap)}.tile b.two{margin-bottom:-8px}
.cmp{padding:calc(var(--st) + 4px) 14px 0;background:var(--high);display:flex;flex-direction:column;gap:9px}.cmp h2{font-size:17px;line-height:24px;font-weight:600}.cmp p{font-size:13px;line-height:18px;color:var(--muted)}.cmp h2:not(:first-child){margin-top:14px}
.old{--hi:36px;--hb:22px}.old .who{width:36px;height:36px;display:block}.old .mk{width:36px;height:36px;background:none}.old .via{right:-15px;bottom:-7.5px}.old .tile{padding:12px 8px 8px}.old .tile b{padding-top:8px}
.strip{display:grid;grid-template-columns:repeat(7,1fr);background:var(--card);border-radius:16px;padding:12px 6px;justify-items:center;align-items:center}
'''
WAY = {
 "a": ":root{--logo:36px;--hb:22px;--gap:8px}.tile{--hi:var(--logo);--pad:calc((100px - var(--logo) - var(--gap) - 18px)/2)}.via{right:calc(var(--hb)*-.72);bottom:calc(var(--hb)*-.16)}.mr{--logo:22px;--hi:22px;--hb:16px}",
 "b": ":root{--logo:28px;--hb:20px;--gap:8px}.tile,.strip{--hi:44px}.tile{--pad:calc((104px - 44px - var(--gap) - 18px)/2);min-height:104px}.who{background:var(--highest);border-radius:12px}.old .who{background:none}.old .tile{min-height:100px}.via{right:calc(var(--hb)*-.42);bottom:calc(var(--hb)*-.24)}.mr{--logo:18px;--hi:32px;--hb:15px;gap:13px}",
}
def tiles(ks, wrap=()): return '<div class="tiles" data-id="pinned" aria-label="Pinned models">' + "".join(tile(k).replace("<b>", '<b class="two">') if k in wrap else tile(k) for k in ks) + "</div>"
SIX = ["opus","astra","mistral","qwen","gemma","nemotron"]; NINE = SIX + ["laguna","ornith","unsloth"]
LOGOS = ["anthropic","openai","mistral","qwen","gemini","nvidia","deepseek"]
strip = lambda: '<div class="strip">' + "".join(who(n, None) for n in LOGOS) + "</div>"
for d in "ab":
    logo = even
    (here/d/"theme.css").write_text(CSS + NEW + WAY[d])
    (here/d/"open.html").write_text(page("dark", tiles(SIX) + IDLE + '<div class="list" data-id="list">' + group("anthropic",["opus","sonnet"],SIX) + group("lmstudio",["qwen"],SIX) + "</div>" + FOOT))
    (here/d/"narrow.html").write_text(page("light", tiles(NINE, ("nemotron", "unsloth")) + IDLE + '<div class="list" data-id="list">' + group("anthropic",["opus","sonnet"],NINE) + "</div>" + FOOT))
    three = ["astra","opus","qwen"]
    new = f'<h2>New</h2>{tiles(three)}{strip()}'
    logo = raw
    old = f'<h2>Built now</h2><div class="old" data-id="built" style="display:grid;gap:9px">{tiles(three)}{strip()}</div>'
    (here/d/"compare.html").write_text(f'<main class="scr dark cmp" data-id="screen">{old}{new}</main>')
