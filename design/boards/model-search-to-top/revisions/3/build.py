"""The chat's model picker as built, plus the new movement: tap search and it covers title and favorites. Parts, colours and logos come from pinned-tile-logos/b.
Run: uv run --with coloraide --with svgelements python build.py"""
import json, math, pathlib, re
here = pathlib.Path(__file__).parent; prev = here.parent / "pinned-tile-logos"
src = (prev / "build.py").read_text(); exec(compile(src[:src.index("def tiles(")].replace("__file__", repr(str(prev / "build.py"))), "parts", "exec"))
here = pathlib.Path(__file__).parent
def spring(z, k):
    w = math.sqrt(k); wd = w * math.sqrt(1 - z*z); T = .42
    return ",".join(f"{1 - math.exp(-z*w*t) * (math.cos(wd*t) + z*w/wd*math.sin(wd*t)):.4f}" for t in [T*i/28 for i in range(28)]) + ",1"
R, V = "Reasoning", "Vision"
rows = [  # key, name, maker, service, provider, id, facts
 ("opus","Opus 5.6","anthropic",None,"anthropic","claude-opus-5-6",["1M",R,V]),
 ("sonnet","Sonnet 5.6","anthropic",None,"anthropic","claude-sonnet-5-6",["1M",R,V]),
 ("haiku","Haiku 5","anthropic",None,"anthropic","claude-haiku-5",["200K",R,V]),
 ("astra","GPT-6.3 Astra","openai",None,"openai-codex","gpt-6.3-astra",["400K",R,V]),
 ("sol","GPT-6.2 Sol","openai",None,"openai-codex","gpt-6.2-sol",["400K",R,V]),
 ("neon","Gemini Neon","gemini",None,"google","gemini-neon",["1M",R,V]),
 ("dsflash","DeepSeek V4 Flash Latest","deepseek","openrouter","openrouter","deepseek/deepseek-v4-flash-latest",["1M",R]),
 ("glm54","GLM 5.4","zai","openrouter","openrouter","z-ai/glm-5.4",["200K",R]),
 ("glm53","GLM 5.3","zai","openrouter","openrouter","z-ai/glm-5.3",["200K",R]),
 ("glm52","GLM 5.2","zai","openrouter","openrouter","z-ai/glm-5.2",["200K",R]),
 ("glmv","GLM 5V Turbo","zai","openrouter","openrouter","z-ai/glm-5v-turbo",["200K",R,V]),
 ("mistral","Mistral 5 Flash","mistral","openrouter","openrouter","mistralai/mistral-5-flash",["256K",R]),
 ("orqwen","Qwen 3.6 27B","qwen","openrouter","openrouter","qwen/qwen3.6-27b",["256K",R]),
 ("qwen","Qwen 3.6 27B","qwen","lmstudio","lmstudio","qwen/qwen3.6-27b",["256K",R]),
 ("unsloth","Qwen3.6 35B Unsloth","qwen","lmstudio","lmstudio","neko-legends/qwen3.6-35b-a3b-nvfp4-mtp-gguf/qwen3.6-35b-a3b-unsloth-nvfp4-mtp-gguf.gguf",["256K",R]),
]
M = {k: dict(n=n, lab=l, via=v, p=p, id=f"{p}/{i}", f=f) for k, n, l, v, p, i, f in rows}
L = {x: even(x) for x in {r[2] for r in rows}} | {x + "": raw(x) for x in {r[3] for r in rows if r[3]}}
CHEV = ln('<path d="m6 9 6 6 6-6"/>'); G = lambda d: ln(d)
def key(label, k, cls=""): return f'<button class="k {cls}" data-key="{k}" aria-label="{k if k != " " else "Space"}">{label}</button>'
letters = "".join(f'<div class="kr{c}">' + "".join(key(x, x) for x in r) + "</div>" for r, c in (("1234567890",""),("qwertyuiop",""),("asdfghjkl"," in")))
letters += '<div class="kr in">' + "".join(key(x, x) for x in "zxcvbnm") + key(G('<path d="M9 5h11a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H9l-6-7zM12 9.5l5 5M17 9.5l-5 5"/>'), "back", "m") + "</div>"
letters += '<div class="kr">' + key("Voice", "swap", "m w") + key("-", "-", "m") + key("", " ", "sp") + key(".", ".", "m") + key("Done", "done", "m w") + "</div>"
asis = 'data-as-is="your voice keyboard, as today"'
tools = "".join(f"<i>{G(d)}</i>" for d in ('<path d="M4 5v6h6M4 11l6-5.500a6 6 0 0 1 8 9L12 20"/>','<circle cx="6" cy="18" r="3"/><circle cx="18" cy="18" r="3"/><path d="M8 16 17 3M16 16 7 3"/>','<rect x="9" y="3" width="12" height="13" rx="2"/><path d="M6 8H5a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h7a2 2 0 0 0 2-2"/>','<rect x="8" y="2" width="8" height="4" rx="1"/><path d="M8 4H5v17h5M16 4h3v5"/><rect x="11" y="10" width="10" height="12" rx="1"/>','<rect x="3" y="3" width="15" height="15" rx="2"/><path d="M21 7v12a2 2 0 0 1-2 2H7"/>','<path d="M4 10v4M8 7v10M12 4v16M16 7v10M20 10v4M3 21 21 3"/>','<path d="M5 12h.01M12 12h.01M19 12h.01"/>'))
voice = (f'<div class="tb">{tools}</div><div class="vr"><button class="v" {asis} aria-label="Cursor">{G("""<path d="M8 4h8M8 20h8M12 4v16"/>""")}</button>'
  f'<button class="v" data-key="swap" data-id="letters" aria-label="Letters">{G("""<rect x="2" y="5" width="20" height="14" rx="2"/><path d="M6 9h.01M10 9h.01M14 9h.01M18 9h.01M6 12h.01M10 12h.01M14 12h.01M18 12h.01M8 15.500h8"/>""")}</button>'
  f'<button class="mic" {asis} aria-label="Dictate"><span class="x">{CLOSE}</span><span class="s">{G("""<path d="M4 4 21 12 4 20l3-8zM7 12h6"/>""")}</span></button><button class="v" {asis} aria-label="Pause">{G("""<path d="M8 5v14M16 5v14" stroke-width="6" stroke-linecap="butt"/>""")}</button>'
  + key(G('<path d="M9 5h11a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H9l-6-7zM12 9.500l5 5M17 9.500l-5 5"/>'), "back", "v") + "</div>")
nav = lambda dn: (f'<div class="nav"><button data-as-is="recent apps" aria-label="Recents">{G("""<path d="M5 4v16M12 4v16M19 4v16"/>""")}</button><button data-as-is="home screen" aria-label="Home">{G("""<rect x="4" y="4" width="16" height="16" rx="5"/>""")}</button>'
  f'<button class="goback" data-id="back{"-kb" if dn else ""}" aria-label="Back">{G("""<path d="m4 8 8 8 8-8"/>""" if dn else """<path d="m15 4-8 8 8 8"/>""")}</button></div>')
CSS2 = '''
/* ---- this board ---- */
:root{--st:40px;--nav:48px;--spring:linear(@SPRING@);--fast:110ms cubic-bezier(.2,0,0,1)}
[hidden]{display:none!important}body{user-select:none;-webkit-tap-highlight-color:transparent}
.light{--kbd:#FCF6E4;--kkey:#DDD6C2;--kink:#1B3A44;--mic:#356AA0}.dark{--kbd:#0B2A34;--kkey:#24444F;--kink:#E2ECEC;--mic:#356AA0}
.scr{background:var(--page)}.chat{position:absolute;inset:0;padding:48px 20px;font-size:15px;line-height:23px}.chat p{margin-bottom:12px}
.now{position:absolute;left:14px;bottom:62px;height:36px;padding:0 14px;border-radius:18px;background:var(--card);border:.5px solid var(--line);font-size:13px;font-weight:500}
.bar{position:absolute;inset:0 0 auto;height:40px;display:flex;align-items:center;justify-content:space-between;padding:2px 14px 0 10px;font-size:15px;font-weight:500;z-index:3}.bar i{font-style:normal;font-size:11px;background:var(--text);color:var(--page);border-radius:8px;padding:0 6px;line-height:14px}
.scrim{position:absolute;inset:0;background:rgba(0,0,0,.26);transition:opacity .11s}.scrim.shut{opacity:0;pointer-events:none}
.press{transition:scale 90ms}.press:active{scale:.985}.tile.press:active,.pill:active,.ses:active{scale:.965}.pn:active,.rf:active{scale:.92}
/* PiSheet, full height: 12 below the status bar */
.sheet{inset:52px 0 0;padding:0;display:block;overflow:hidden;border:.5px solid var(--line);border-bottom:0;transition:transform .24s cubic-bezier(.3,0,.8,.15)}.sheet.shut{transform:translateY(105%)}
.grab{position:absolute;top:8px;left:50%;margin-left:-18px;z-index:3}
.head{position:absolute;inset:18px 14px auto;height:32px}.ses{display:flex;align-items:center;gap:4px;height:auto;padding:5px 10px;line-height:18px}.ses svg{width:14px;height:14px;color:var(--accent)}.ses.on{color:var(--text);border-color:var(--selline);background:var(--sel)}.rf svg{width:18px}
/* PiListWithSearch */
.base{position:absolute;inset:60px 0 calc(var(--nav) + 72px);overflow-y:auto;scrollbar-width:none;padding:0 14px}.base::-webkit-scrollbar,.found::-webkit-scrollbar{display:none}
.tiles{gap:8px}.slot{height:44px;margin:6px 0}.under,.found{display:flex;flex-direction:column;gap:6px}
h3{flex:none;display:flex;align-items:center;gap:6px;padding:6px 0 2px 4px;font-size:12px;line-height:18px;font-weight:600;color:var(--muted)}h3 i{font:400 12px/18px Geist;padding:0 6px;border-radius:6px;background:var(--ctl);border:.5px solid var(--line);color:var(--dim)}
.mr{cursor:pointer}.tile{padding:17px 8px 5px}.tile b{text-wrap:wrap;place-items:start center;line-height:17px}
/* The field and what it finds: one surface. At rest only the field shows; when it is tapped the surface slides up over title and favorites. PiMotion.standard. */
.finder{position:absolute;inset:0 0 auto;height:calc(100% - 18px - var(--kbh,0px));pointer-events:none;z-index:2;display:flex;flex-direction:column;gap:6px}
.finder.cover{background:var(--high);transition:transform .42s var(--spring);pointer-events:auto}.finder.still,.kb.still{transition:none!important}
.finder .sf{pointer-events:auto;flex:none;margin:0 14px;width:auto;height:44px;border:.5px solid var(--line);border-radius:14px;padding:0 12px;font-size:14px;cursor:text;transition:border-color var(--fast)}
.sf.on{border:1.25px solid var(--accent);padding:0 11.25px;box-shadow:var(--sh-card)}.sf input{flex:1;min-width:0;border:0;outline:0;background:none;color:var(--text);font:inherit;height:42px;padding:0;caret-color:var(--accent);user-select:text}.sf input::placeholder{color:var(--muted);opacity:.72}
.clear{width:24px;height:24px;display:grid;place-items:center;position:relative}.clear::after{content:"";position:absolute;inset:-12px}.clear svg{width:16px;height:16px}
.found{flex:1;min-height:0;overflow-y:auto;scrollbar-width:none;padding:0 14px 8px;visibility:hidden}.cover .found{visibility:visible}
body:not(.kbup) .found{padding-bottom:calc(var(--nav) + 8px)}
.none{border-radius:12px;background:var(--card);border:.5px solid var(--line);box-shadow:var(--sh-card);padding:14px;display:grid;gap:10px;color:var(--muted)}.none p{overflow-wrap:anywhere}.none span{display:flex;gap:8px}
.pill{border-radius:9px;background:var(--ctl);border:.5px solid var(--line);padding:8px 12px;font-size:12px;line-height:18px;font-weight:600;color:var(--text)}.pill.main{background:var(--accent);color:var(--on);border:0}
.foot{position:absolute;inset:auto 14px calc(var(--nav) + 8px);padding:0;transition:opacity var(--fast)}.foot button{height:29px}.foot small{line-height:17px}.searching .foot{opacity:0}
/* the phone's own parts */
.nav{height:var(--nav);display:flex;justify-content:space-around;align-items:center;color:var(--muted)}.nav button{width:72px;height:48px;display:grid;place-items:center}.nav svg{width:18px;height:18px}.bot{position:absolute;inset:auto 0 0;z-index:4}
.kb{position:absolute;inset:auto 0 0;margin:0;padding:0;background:var(--kbd);color:var(--kink);z-index:5;transform:translateY(100%);transition:transform .3s cubic-bezier(.2,0,0,1);border-top:.5px solid var(--line)}.kbup .kb{transform:none}
.tb{display:flex;justify-content:space-around;padding:20px 16px 8px;height:52px}.tb svg{width:20px;height:20px}.tb i:nth-child(n+2):nth-child(-n+4){opacity:.35}
.vr{display:flex;gap:5px;padding:4px 6px 0;height:46px;margin-bottom:4px}.v{flex:1;border-radius:21px;background:var(--kkey);display:grid;place-items:center;height:42px}.mic{flex:3.8;height:42px;border-radius:21px;background:var(--mic);display:flex;justify-content:space-between;padding:4px}.mic span{width:34px;height:34px;border-radius:50%;display:grid;place-items:center;color:#17333c}.mic .x{background:#F4DEDC}.mic .s{background:#D6E2E7}
.letters{padding:8px 5px 0}.kr{gap:5px;margin-bottom:6px}.k{flex:1;height:42px;border-radius:7px;background:var(--kkey);display:grid;place-items:center;font-size:18px}.k:active,.v:active{opacity:.6}.kr .k.m{font-size:13px;background:color-mix(in srgb,var(--kkey) 80%,var(--kink) 12%)}.k.w{flex:1.7}.k.sp{flex:5}.k.m.v,.k.v{border-radius:21px}
@media (prefers-reduced-motion:reduce){*{transition:none!important}}
'''.replace("@SPRING@", spring(.9, 420))
(here/"a/theme.css").write_text(CSS + NEW.split(".cmp{")[0] + WAY["b"] + CSS2)
js = "const M=" + json.dumps(M) + ",L=" + json.dumps(L) + ",I=" + json.dumps(dict(check=CHECK, pin=PIN)) + ";\n" + (here/"picker.js").read_text()
def page(start, theme="light"):
    return f'''<main class="scr {theme}" data-id="screen" data-start="{start}">
<div class="chat"><p>That was from the older version of the test file, before I fixed a stray bracket. The new run covers the corrected file.</p><p>I will tell you when it is done.</p><button class="now press" data-id="model-pill" aria-label="Choose model"></button></div>
<div class="scrim" aria-hidden="true"></div><div class="bar"><span>07:55</span><i>99</i></div>
<div class="sheet" data-id="sheet"><span class="grab"></span>
<div class="head" data-id="title"><h2>Select Model</h2><button class="rf" aria-label="Refresh models" data-as-is="reads the list again, as today">{REFRESH}</button><button class="ses" data-id="session"></button></div>
<div class="base" data-id="list"><div class="tiles" data-id="pinned" aria-label="Pinned models"></div><div class="slot"></div><div class="under"></div></div>
<div class="foot" data-id="footer"><small></small><button data-as-is="opens Scoped Models, as today">Scoped Models</button><button data-as-is="opens Providers, as today">Providers</button></div>
<div class="finder" data-id="finder"><div class="sf" data-id="search">{SEARCH}<input inputmode="none" aria-label="Search models" placeholder="Filter by provider or model…" autocomplete="off" autocapitalize="off" spellcheck="false"><button class="clear" data-id="clear" aria-label="Clear search" hidden>{CLOSE}</button></div><div class="found" data-id="results"></div></div></div>
<div class="bot">{nav(False)}</div><div class="kb" data-id="keyboard"><div class="voice">{voice}</div><div class="letters" hidden>{letters}</div>{nav(True)}</div></main>
<script>
{js}</script>
'''
for s in ("open","tapped","typed","results","none"): (here/f"a/{s}.html").write_text(page(s))
(here/"a/narrow.html").write_text(page("tapped", "dark"))
