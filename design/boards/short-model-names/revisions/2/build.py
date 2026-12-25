#!/usr/bin/env python3
"""Writes a/*.html. Provider icons: @lobehub/icons-static-svg 1.107.0 (MIT), copied to assets/."""
import re, pathlib
R = pathlib.Path(__file__).parent
def brand(n):
    s = (R/f'assets/{n}.svg').read_text()
    return '<svg class="pi" viewBox="0 0 24 24" aria-hidden="true">' + re.search(r'</title>(.*)</svg>', s, re.S).group(1) + '</svg>'
def i(d, c=''): return f'<svg class="{c}" viewBox="0 0 24 24" aria-hidden="true">{d}</svg>'
P = lambda d: f'<path d="{d}"/>'
CHEV='<svg class="chev" viewBox="0 0 8 5" aria-hidden="true"><path d="M.9.9 4 4.1 7.1.9"/></svg>'
BULB=i(P('M15 14c.2-1 .7-1.7 1.5-2.5A5 5 0 0 0 18 8 6 6 0 0 0 6 8c0 1.5.5 2.7 1.5 3.5.8.8 1.3 1.5 1.5 2.5M9 18h6M10 22h4'))
GRID='<svg class="grid" viewBox="0 0 24 24" aria-hidden="true"><rect x="2" y="2" width="9" height="9" rx="2"/><rect x="13" y="2" width="9" height="9" rx="2"/><rect x="2" y="13" width="9" height="9" rx="2"/><rect x="13" y="13" width="9" height="9" rx="2"/></svg>'
CLIP=i(P('m16 6-8.4 8.6a2 2 0 0 0 2.8 2.8l8.4-8.6a4 4 0 0 0-5.6-5.6l-8.4 8.6a6 6 0 0 0 8.5 8.5L21 12.5'))
FOLD=i(P('M3 7a2 2 0 0 1 2-2h4l2 3h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z'))
TERM=i('<rect x="3" y="4" width="18" height="16" rx="3"/>'+P('m7 9 3 3-3 3M13 15h4'))
DOTS=i('<circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/>')
MENU=i(P('M4 7h16M4 12h12M4 17h8')); UP=i(P('M12 19V5M6 11l6-6 6 6')); DOWN=i(P('m7 10 5 5 5-5'))
SERVER=i('<rect x="3" y="4" width="18" height="7" rx="2"/><rect x="3" y="13" width="18" height="7" rx="2"/>'+P('M7 7.5h.01M7 16.5h.01'),'pi ln')
PIN=i(P('M12 17v5M9 3h6l-1 7 4 4v2H6v-2l4-4z')); CHECK=i(P('m5 12 5 5 9-10')); SEARCH=i('<circle cx="11" cy="11" r="7"/>'+P('m20 20-4-4'))

def pill(icon, name, think='medium', old=False, id='model-pill', label=''):
    t = f'<i></i><u></u><code>{think}</code>' if think else ''
    return f'<span class="md{" old" if old else ""}" data-id="{id}" aria-label="{label}">{"" if old else icon}<b>{name}</b>{CHEV if old or not TIGHT else ''}{t}</span>'
def row(p, pct='0%'):
    return f'<div class="tl"><div class="lft">{p}<span class="rd" data-id="idea">{BULB}</span><span class="ch mono" data-id="btw">/btw</span><span class="ch" data-id="ext">{GRID}Ext</span></div><span class="pc" data-id="context"><s></s>{pct}</span></div>'
def composer(p, text, pct='0%', on=False):
    return f'<div class="cmp foc" data-id="composer">{row(p,pct)}<div class="tx">{text}</div><div class="bt"><code>/</code><code>@</code><code>!</code><i></i>{CLIP}<span class="send{" on" if on else ""}" data-id="send">{UP}</span></div></div>'
def kb():
    r=lambda ks,c='':f'<div class="kr {c}">'+''.join(f'<i>{k}</i>' for k in ks)+'</div>'
    return f'<div class="kb" aria-hidden="true">{r("1234567890")}{r("qwertyuiop")}{r("asdfghjkl","in")}<div class="kr"><i class="m w">⇧</i>'+''.join(f'<i>{k}</i>' for k in 'zxcvbnm')+'<i class="m w">⌫</i></div><div class="kr"><i class="m w">?123</i><i class="m">,</i><i class="sp"></i><i class="m">.</i><i class="go w">↵</i></div></div>'
def top(t, s): return f'<header class="top" data-id="top-bar"><div class="cap">{MENU}<span><b>{t}</b><small>{s}</small></span></div><div class="cap r">{TERM}{FOLD}{DOTS}</div></header>'
def page(n, theme, body): (R/f'{DIR}/{n}.html').write_text(f'<main class="scr {theme}" data-id="screen">{body}</main>\n')

def draw(D):
 global DIR, TIGHT
 DIR=D; TIGHT=D=='b'
 GPT='6.2 Astra' if TIGHT else 'GPT-6.2 Astra'; GEM='Carbon' if TIGHT else 'Gemini Carbon'
 A,O,G,L,OR=map(brand,['anthropic','openai','gemini','lmstudio','openrouter'])
 CUR='<em></em>'
 page('new','light', top('New Chat','pi-android · Computer')+
  f'<div class="hello"><h1>Good morning — what shall we build?</h1><div class="proj" data-id="project">{FOLD}<span><b>pi-android</b><small>Branch: main</small></span>{DOWN}</div></div>'
  + composer(pill(A,'Opus 5.6',label='Anthropic, Claude Opus 5.6'), f'{CUR}<span class="ph">Message pi · / commands · @ files · ! bash</span>') + kb())

 rows=[(A,'claude-opus-5-6','Opus 5.6','medium','Anthropic'),
  (O,'gpt-6.2-astra',GPT,'high','OpenAI'),
  (G,'gemini-4-carbon',GEM,'low','Google'),
  (OR,'anthropic/claude-opus-5.5','Opus 5.5','low','OpenRouter'),
  (L,'neko-legends/qwen…35b-a3b-nvfp4-mtp.gguf','Qwen3.6 35B',None,'LM Studio'),
  (SERVER,'laguna','Laguna XS 2.1',None,'Your own server')]
 page('compare','light','<div class="cmpr"><div class="hd"><span>Today</span><span>New</span></div>'+''.join(
  f'<div class="pr" data-id="pair-{k}"><small>{pv}</small><div>{pill(ic,old,th,True,f"old-{k}")}{pill(ic,new,th,False,f"new-{k}",pv+", "+new)}</div></div>' for k,(ic,old,new,th,pv) in enumerate(rows))+'</div>')

 page('cover','dark', top('Rename the backup job','homelab · Computer')+
  '<div class="feed"><div class="you">Rename the nightly backup job and keep its history</div><p>I renamed the job to <code>nightly-photos</code> and moved its log folder with it, so the old runs still show up. The next run is tonight at 02:00.</p></div>'
  + composer(pill(L,'Qwen3.6 35B',None,label='LM Studio, Qwen3.6 35B A3B NVFP4 MTP'), f'Run it once now{CUR}','12%',True)+kb())

 def mr(ic,name,id,meta,sel=False,pin=False,k=''):
     return f'<div class="mr{" sel" if sel else ""}" data-id="model-{k}">{ic}<div><b>{name}</b><code>{id}</code><p>'+''.join(f'<span>{m}</span>' for m in meta)+f'</p></div>{"<span class=ck>"+CHECK+"</span>" if sel else ""}<span class="pn{" on" if pin else ""}">{PIN}</span></div>'
 page('picker','light', '<div class="sheet"><s class="grab"></s><h2>Select Model</h2>'
  f'<div class="sf" data-id="search">{SEARCH}Search models</div><h3>Pinned</h3>'
  + mr(A,'Opus 5.6','anthropic/claude-opus-5-6',['1M','Reasoning','Vision'],True,True,'opus')
  + mr(O,'GPT-6.2 Astra','openai-codex/gpt-6.2-astra',['272K','Reasoning','Vision'],False,True,'astra')
  + '<h3>All models</h3>'
  + mr(OR,'Opus 5.5','openrouter/anthropic/claude-opus-5.5',['Reasoning','Vision'],k='or')
  + mr(L,'Qwen3.6 35B','lmstudio/neko-legends/qwen3.6-35b-a3b-nvfp4-mtp-gguf/qwen3.6-35b-a3b-nvfp4-mtp.gguf',['262.1K'],k='qwen')
  + mr(L,'Qwen3.6 35B Unsloth','lmstudio/neko-legends/qwen3.6-35b-a3b-nvfp4-mtp-gguf/qwen3.6-35b-a3b-unsloth-nvfp4-mtp-gguf.gguf',['262.1K'],k='unsloth')
  +'</div>')

for d in 'ab': draw(d)
(R/'b/theme.css').write_text((R/'a/theme.css').read_text())
