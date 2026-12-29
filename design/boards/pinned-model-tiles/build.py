"""Writes both directions from one source, so they differ only in where the pinned tiles stand.
Icons: @lobehub/icons-static-svg 1.107.0 (MIT), the set the app already uses."""
import re, pathlib
from tokens import DARK, LIGHT
here = pathlib.Path(__file__).parent
ICONS = pathlib.Path("/Volumes/FastStore/Scratch/lobe/package/icons")

CSS = '''@font-face{font-family:Rob;src:url("../assets/roboto.woff2");font-weight:100 900}
@font-face{font-family:Geist;src:url("../assets/geist-mono.woff2")}
/* Colours: tokens.py. Sizes: PiSpacing, PiShapes, PiType, PiIconSize; each rule names its component. */
:root{--hi:36px;--hb:22px;--hr:16px;--st:max(var(--safe-top),34px)}
.dark{@DARK@--kb:#3B464D;--key:#5C676C;--mod:#4A555B;--kt:#F1F4F5}
.light{@LIGHT@--kb:#12303B;--key:#566B74;--mod:#1D3944;--kt:#F1F4F5}
*{box-sizing:border-box;margin:0}
body{height:100vh;overflow:hidden;font:400 14px/20px Rob,Roboto,sans-serif}
.scr{position:absolute;inset:0;background:linear-gradient(rgba(0,0,0,.26),rgba(0,0,0,.26)),var(--page);color:var(--text);overflow:hidden}
button{font:inherit;color:inherit;border:0;background:none;padding:0}
svg{display:block;flex:none}
.ln{width:18px;height:18px;fill:none;stroke:currentColor;stroke-width:2;stroke-linecap:round;stroke-linejoin:round}
.lg{fill:currentColor}
/* PiSheet: surfaceContainerHigh, top corners 24, page margin 14 */
.sheet{position:absolute;inset:calc(var(--st) + 6px) 0 0;border-radius:24px 24px 0 0;background:var(--high);padding:8px 14px 0;display:flex;flex-direction:column;gap:10px}
.grab{width:36px;height:4px;border-radius:2px;background:var(--divider);align-self:center;margin-bottom:-4px;flex:none}
.head{display:flex;align-items:center;gap:8px;flex:none}.head h2{flex:1;font-size:17px;line-height:24px;font-weight:600;letter-spacing:-.2px}
.rf,.ses{height:32px;border-radius:8px;background:var(--ctl);border:.5px solid var(--line);color:var(--muted);display:grid;place-items:center}.rf{width:32px}.ses{padding:0 10px;font-size:12px;font-weight:500;box-shadow:var(--sh-raised)}
.sf{height:42px;width:100%;flex:none;border-radius:10px;background:var(--card);border:.5px solid var(--line);display:flex;align-items:center;gap:8px;padding:0 12px;color:var(--muted);font-size:16px}
.sf.on{border:1px solid var(--bm);color:var(--text)}.sf.on span{flex:1}.sf.on span::after{content:"";display:inline-block;width:1.5px;height:18px;background:var(--accent);vertical-align:-3px;margin-left:1px}
/* tiles: the model row's surface, PiShapes.card, blockGap 8, PiType.chipLabel */
.tiles{position:relative;display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:8px;flex:none}
.tile{--bg:var(--card);position:relative;min-height:100px;border-radius:var(--hr);background:linear-gradient(var(--card-top),var(--bg));border:.5px solid var(--line);box-shadow:var(--sh-card);display:flex;flex-direction:column;align-items:center;padding:12px 8px 8px}
.tile b{margin:auto 0;padding-top:8px;font-weight:500;font-size:13px;line-height:18px;letter-spacing:.1px;text-align:center;text-wrap:balance;overflow-wrap:anywhere}
.tile.sel,.mr.sel{--bg:var(--sel);background:var(--sel);border:1px solid var(--selline);box-shadow:var(--sh-raised)}
.tile .ck{position:absolute;top:8px;right:8px}
.tile.hold{box-shadow:var(--sh-raised)}
/* the lab's icon; the service on a PiIconSize.Row disc with an Inline glyph */
.who{position:relative;width:var(--hi);height:var(--hi);flex:none}.who>.lg{width:100%;height:100%}
.via{position:absolute;right:calc(var(--hb)*-.68);bottom:calc(var(--hb)*-.34);width:var(--hb);height:var(--hb);border-radius:50%;background:var(--highest);box-shadow:0 0 0 2.5px var(--bg);display:grid;place-items:center}
.via svg{width:64%;height:64%}
/* PiPopover (radius 14, padding 6, gap 8, 208 wide, Floating) with the held menu's row: 48 tall, margin 18, Control icon, gap 12, PiType.body */
.menu{position:absolute;z-index:4;top:calc(100% + 8px);left:0;width:208px;border-radius:14px;background:linear-gradient(var(--high-top),var(--high));border:.5px solid var(--hair-floating);box-shadow:var(--sh-floating);padding:6px 0}
.menu button{width:100%;height:48px;display:flex;align-items:center;gap:12px;padding:0 18px;font-size:14px;line-height:20px;font-weight:400;color:var(--text)}.menu svg{color:var(--muted)}
/* list */
.list{flex:1;min-height:0;overflow:hidden;display:flex;flex-direction:column;gap:6px;margin:0 -14px;padding:0 14px}
.list h3{flex:none;display:flex;align-items:center;gap:6px;padding:4px 0 2px 4px;font-size:12px;line-height:18px;font-weight:600;color:var(--muted)}.list h3 i{font:400 12px/18px Geist;padding:0 6px;border-radius:6px;background:var(--ctl);border:.5px solid var(--line);color:var(--dim)}
.mr{--bg:var(--card);--hi:22px;--hb:16px;flex:none;display:flex;align-items:center;gap:17px;padding:10px 8px 10px 12px;border-radius:11px;background:linear-gradient(var(--card-top),var(--bg));border:.5px solid var(--line);box-shadow:var(--sh-card)}
.mr .via{box-shadow:0 0 0 2px var(--bg)}
.mr div{flex:1;min-width:0}.mr b,.mr code{display:block;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.mr b{font-weight:600;font-size:15px;line-height:22px}.mr code{font:12px/18px Geist,monospace;color:var(--dim)}
.mr p{display:flex;gap:5px;margin-top:4px}.mr p span{font:12px/18px Geist;padding:0 6px;border-radius:6px;background:var(--badgebg);border:.5px solid var(--badgeline);color:var(--muted)}
.ck{width:22px;height:22px;border-radius:50%;background:var(--accent);color:var(--on);display:grid;place-items:center;flex:none}.ck svg{width:14px;height:14px}
.pn{width:30px;height:30px;border-radius:8px;display:grid;place-items:center;color:var(--dim);flex:none}.pn svg{width:14px;height:14px}.pn.on{color:var(--accent);background:var(--pinbg)}
.mr .ck+.pn{margin-left:-9px}
.foot{flex:none;display:grid;grid-template-columns:1fr 1fr;gap:8px;padding-bottom:calc(max(var(--safe-bottom),12px) + 4px)}.foot small{grid-column:1/-1;font-size:12px;line-height:18px;color:var(--muted)}.foot button{height:34px;border-radius:9px;background:var(--ctl);border:.5px solid var(--line);font-size:12px;font-weight:600}
.kb{flex:none;margin:0 -14px;background:var(--kb);padding:9px 5px calc(max(var(--safe-bottom),12px) + 4px);color:var(--kt)}.kr{display:flex;gap:6px;margin-bottom:7px}.kr i{flex:1;height:37px;border-radius:6px;background:var(--key);display:grid;place-items:center;font-size:18px;font-style:normal}.kr.in{padding:0 21px}.kr .m{background:var(--mod);font-size:14px}.kr .w{flex:1.5}.kr .sp{flex:5}
'''.replace('@DARK@', DARK).replace('@LIGHT@', LIGHT)
def ln(d): return f'<svg class="ln" viewBox="0 0 24 24" aria-hidden="true">{d}</svg>'
SEARCH = ln('<circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/>')
CHECK = ln('<path d="m5 12 5 5 9-10"/>')
PIN = ln('<path d="M12 17v5M9 3h6l-1 7 4 4v2H6v-2l4-4z"/>')
PINOFF = ln('<path d="M12 17v5M15 9.34V7a1 1 0 0 1 1-1 2 2 0 0 0 0-4H7.89M2 2l20 20M9 9v1.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h11"/>')
CLOSE = ln('<path d="M6 6l12 12M18 6 6 18"/>')
REFRESH = ln('<path d="M3 12a9 9 0 0 1 15-6.7L21 8M21 3v5h-5M21 12a9 9 0 0 1-15 6.7L3 16M3 21v-5h5"/>')
SERVER = ln('<rect x="3" y="4" width="18" height="7" rx="2"/><rect x="3" y="13" width="18" height="7" rx="2"/><path d="M7 7.5h.01M7 16.5h.01"/>')

def logo(name):
    if name == "server": return SERVER
    s = (ICONS / f"{name}.svg").read_text()
    s = re.sub(r"<title>.*?</title>", "", s)
    box = re.search(r'viewBox="[^"]+"', s)[0]
    rule = ' fill-rule="evenodd"' if re.search(r'<svg[^>]*fill-rule="evenodd"', s) else ""
    return f'<svg class="lg" {box}{rule} aria-hidden="true">{re.search(r"<svg[^>]*>(.*)</svg>", s, re.S)[1]}</svg>'

def who(lab, via): return f'<span class="who">{logo(lab)}' + (f'<span class="via">{logo(via)}</span>' if via else "") + "</span>"

# id: name, lab icon, service icon, service name, full id, facts
M = {
 "opus": ("Opus 5.6","anthropic",None,"Anthropic","anthropic/claude-opus-5-6",["Reasoning","Vision"]),
 "sonnet": ("Sonnet 5.6","anthropic",None,"Anthropic","anthropic/claude-sonnet-5-6",["Reasoning","Vision"]),
 "astra": ("GPT-6.2 Astra","openai",None,"OpenAI","openai-codex/gpt-6.2-astra",["Reasoning","Vision"]),
 "mistral": ("Mistral 5 Flash","mistral","openrouter","OpenRouter","openrouter/mistralai/mistral-5-flash",["Reasoning"]),
 "qwen": ("Qwen 3.6 27B","qwen","lmstudio","LM Studio","lmstudio/qwen/qwen3.6-27b",["Reasoning"]),
 "gemma": ("Gemma 4 26B","gemini","ollama","Ollama","ollama/gemma-4-26b",["Vision"]),
 "nemotron": ("Nemotron 3 Nano","nvidia","omlx","oMLX","omlx/nemotron-3-nano",["Reasoning"]),
 "laguna": ("Laguna XS 2.1","poolside","server","your own server","laguna-local/laguna",["Reasoning"]),
 "ornith": ("Ornith 35B","lmstudio",None,"LM Studio","lmstudio/ornith-35b",["Reasoning"]),
 "unsloth": ("Qwen3.6 35B Unsloth","qwen","lmstudio","LM Studio","lmstudio/neko-legends/qwen3.6-35b-a3b-nvfp4-mtp-gguf/qwen3.6-35b-a3b-unsloth-nvfp4-mtp-gguf.gguf",["Reasoning"]),
 "orqwen": ("Qwen 3.6 27B","qwen","openrouter","OpenRouter","openrouter/qwen/qwen3.6-27b",["Reasoning"]),
}
def tile(k):
    n, lab, via, svc, _, _ = M[k]; sel = k == "opus"
    return (f'<button class="tile{" sel" if sel else ""}" data-id="tile-{k}" data-label="{n} through {svc}" aria-label="{n}, {svc}">{who(lab,via)}<b>{n}</b>'
            + (f'<span class="ck">{CHECK}</span>' if sel else "") + "</button>")
def row(k, pinned):
    n, lab, via, svc, full, facts = M[k]; sel = k == "opus"
    return (f'<div class="mr{" sel" if sel else ""}" data-id="row-{k}">{who(lab,via)}<div><b>{n}</b><code>{full}</code><p>' + "".join(f"<span>{f}</span>" for f in facts) + "</p></div>"
            + (f'<span class="ck">{CHECK}</span>' if sel else "") + f'<button class="pn{" on" if pinned else ""}" aria-label="{"Unpin" if pinned else "Pin"}">{PIN}</button></div>')
def group(name, keys, pins): return f"<h3>{name}<i>{len(keys)}</i></h3>" + "".join(row(k, k in pins) for k in keys)
def keys(r, c=""): return f'<div class="kr {c}">' + "".join(f"<i>{x}</i>" for x in r) + "</div>"
KB = ('<div class="kb" data-id="keyboard">' + keys("qwertyuiop") + keys("asdfghjkl","in") + '<div class="kr"><i class="m w">⇧</i>' + "".join(f"<i>{x}</i>" for x in "zxcvbnm")
      + '<i class="m w">⌫</i></div><div class="kr" style="margin:0"><i class="m w">?123</i><i class="m">,</i><i class="sp"></i><i class="m">.</i><i class="m w">Done</i></div></div>')
HEAD = f'<span class="grab"></span><div class="head"><h2>Select Model</h2><button class="rf" aria-label="Refresh models">{REFRESH}</button><button class="ses" data-id="session">This Session</button></div>'
FOOT = '<div class="foot" data-id="footer"><small>Current session only; tap top-right to save as default</small><button>Scoped Models</button><button>Providers</button></div>'
IDLE = f'<div class="sf" data-id="search">{SEARCH}<span>Filter by provider or model…</span></div>'
TYPED = f'<div class="sf on" data-id="search">{SEARCH}<span>qwen</span>{CLOSE}</div>'
def page(theme, body): return f'<main class="scr {theme}" data-id="screen"><div class="sheet" data-id="sheet">{HEAD}{body}</div></main>\n'

SIX = ["opus","astra","mistral","qwen","gemma","nemotron"]; NINE = SIX + ["laguna","ornith","unsloth"]
def tiles(ks): return '<div class="tiles" data-id="pinned" aria-label="Pinned models">' + "".join(map(tile, ks)) + "</div>"
for d in "ab":
    top = lambda ks: IDLE + tiles(ks) if d == "a" else tiles(ks) + IDLE
    (here/d/"theme.css").write_text(CSS)
    (here/d/"open.html").write_text(page("dark", top(SIX) + '<div class="list" data-id="list">' + group("anthropic",["opus","sonnet"],SIX) + group("openai-codex",["astra"],SIX) + "</div>" + FOOT))
    (here/d/"narrow.html").write_text(page("light", top(NINE) + '<div class="list" data-id="list">' + group("anthropic",["opus","sonnet"],NINE) + "</div>" + FOOT))
    (here/d/"typing.html").write_text(page("dark", TYPED + '<div class="list" data-id="list">' + group("lmstudio",["qwen","unsloth"],SIX) + group("openrouter",["orqwen"],SIX) + "</div>" + KB))
    held = top(SIX).replace('class="tile" data-id="tile-qwen"','class="tile hold" data-id="tile-qwen"')
    menu = f'<div class="menu" data-id="tile-menu" role="menu"><button role="menuitem" data-id="unpin">{PINOFF}Unpin</button></div>'
    held = held.replace('</b></button></div>', '</b></button>' + menu + '</div>')
    assert menu in held and "tile hold" in held
    body = held + '<div class="list" data-id="list">' + group("anthropic",["opus","sonnet"],SIX) + group("openai-codex",["astra"],SIX) + "</div>" + FOOT
    (here/d/"hold.html").write_text(page("dark", body).replace('class="sheet"','class="sheet held"'))
