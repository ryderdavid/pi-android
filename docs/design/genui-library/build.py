#!/usr/bin/env python3
"""Builds the Pi generative-UI library.
Outputs: site/*.html (self-contained pages), project/*.dc.html + project/canvas.json (Design canvas), catalog.json.
Run:  python3 build.py            (uses heights.json if present; run measure.py to refresh it)
"""
import importlib, json, os, re, sys, datetime
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from lib import *

OUT = HERE
MODS = ['c01_layout','c02_inputs','c03_decisions','c04_research','c05_brainstorm','c06_planning','c07_data','c08_agent','c09_life','c10_code','c11_canvas']
COLW, GAP, PAD = 412, 28, 40
BW = 4*COLW + 3*GAP + 2*PAD

def plainify(h):
    h = re.sub(r'<textarea([^>]*?) defaultValue="([^"]*)"([^>]*)></textarea>', r'<textarea\1\3>\2</textarea>', h)
    return h.replace('defaultValue=', 'value=')

def dc_page(title, body, w, h, cols=None):
    css = 'body{margin:0}\n' + PI_CSS.replace('body{margin:0}', '') + EXTRA_CSS + (f'.cols{{columns:{cols}}}' if cols else '')
    props = json.dumps({"dark":{"editor":"boolean","default":False},"$preview":{"width":w,"height":h}})
    return f'''<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>{esc(title)}</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
{FONT}
<style>
{css}
</style>
</helmet>
{body}
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{props}'>
class Component extends DCLogic {{
renderVals() {{
if (!this._act) {{ this._act = {ACT_JS}; }}
return {{ act: this._act, mode: this.props.dark ? 'dark' : '' }};
}}
}}
</script>
</body>
</html>
'''

def plain_page(title, body, nav=''):
    css = PI_CSS + EXTRA_CSS + '''
html{background:#EDEDEA}.cols{columns:392px auto}.bd{min-height:100vh}
@media(max-width:900px){.bd{padding:16px 10px 60px}}
.nav{display:flex;gap:6px;flex-wrap:wrap}
'''
    return f'''<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>{esc(title)} · Pi generative UI library</title>{FONT}<style>{css}</style></head>
<body>{plainify(body)}
<button class="btn tgl" id="tgl" style="background:var(--text,#16181C);color:#F6F6F4">Dark / light</button>
<script>
var act={ACT_JS};
document.addEventListener('click',act);document.addEventListener('input',act);
document.getElementById('tgl').addEventListener('click',function(){{var r=document.querySelectorAll('.root');for(var i=0;i<r.length;i++)r[i].classList.toggle('dark');document.documentElement.style.background=r[0].classList.contains('dark')?'#1B1D22':'#EDEDEA';}});
</script></body></html>'''

def board_body(cat, items, dc, dark_only=False):
    cells = ''.join(cell_html(i, dark=dark_only) for i in items)
    legend = '<div class="row g6 wrap f13"><span class="tier p">PRIMITIVE</span><span class="muted">glue</span><span class="tier c">COMPOSITE</span><span class="muted">custom catalog</span><span class="tier x">CANVAS</span><span class="muted">sandboxed artifact</span></div>'
    root = (f'<div class="scr bd root {{{{mode}}}}" style="width:{BW}px" onClick="{{{{ act }}}}" onInput="{{{{ act }}}}">' if dc
            else '<div class="scr bd root">')
    nav = '' if dc else '<div class="nav"><a class="chip" href="index.html">All boards</a></div>'
    return f'{root}{nav}<div class="vc g6"><h1>{esc(cat["title"])}</h1><p class="lede">{esc(cat["blurb"])}</p>{legend}</div><div class="cols">{cells}</div></div>'

def load():
    cats = []
    for m in MODS:
        if not os.path.exists(os.path.join(HERE, m + '.py')): continue
        mod = importlib.import_module(m)
        for it in mod.ITEMS: it['cat'] = mod.CAT['id']
        cats.append((mod.CAT, mod.ITEMS))
    return cats

def main():
    cats = load()
    os.makedirs(f'{OUT}/site', exist_ok=True); os.makedirs(f'{OUT}/project', exist_ok=True)
    heights = json.load(open(f'{OUT}/heights.json')) if os.path.exists(f'{OUT}/heights.json') else {}
    boards = []   # (file, title, page, w, h, interactive)
    seen = set(); catalog = []
    for cat, items in cats:
        for i in items:
            assert i['id'] not in seen, i['id']; seen.add(i['id'])
            for k in ('name','tier','purpose','when','data','a2ui','stream','a11y','src','mock'): assert k in i, (i['id'], k)
            catalog.append({'id': i['id'], 'name': i['name'], 'component': i.get('cid') or i['name'], 'tier': TIER[i['tier']][1], 'category': cat['title'], 'board': cat['id'],
                            'purpose': i['purpose'], 'useWhen': i['when'], 'props': i['data'], 'a2uiSketch': i['a2ui'], 'actions': i.get('actions') or None,
                            'streaming': i['stream'], 'accessibility': i['a11y'], 'sources': [{'title': SRC[s][0], 'url': SRC[s][1] or None} for s in i['src']], 'existingBlock': bool(i.get('existing'))})
        f = cat['id'] + '.dc.html'
        h = heights.get(f, 4000)
        open(f'{OUT}/project/{f}', 'w').write(dc_page(cat['title'], board_body(cat, items, True), BW, h, cols=4))
        open(f'{OUT}/site/{cat["id"]}.html', 'w').write(plain_page(cat['title'], board_body(cat, items, False)))
        boards.append((f, cat['title'], 'lib', BW, h, True))
    # dark subset
    darks = [i for _, items in cats for i in items if i.get('dark')]
    if darks:
        dcat = dict(id='Z-Dark', title='Dark variants', blurb='A representative subset in the dark palette. Every component uses tokens only, so the whole library follows; flip the Dark tweak on any board to check the rest.')
        f = 'Z-Dark.dc.html'; h = heights.get(f, 3000)
        open(f'{OUT}/project/{f}', 'w').write(dc_page(dcat['title'], board_body(dcat, darks, True, True), BW, h, cols=4))
        open(f'{OUT}/site/Z-Dark.html', 'w').write(plain_page(dcat['title'], board_body(dcat, darks, False, True)))
        boards.append((f, dcat['title'], 'dark', BW, h, True))
    # composed surfaces + overview
    try:
        import composed
        for s in composed.SURFACES:
            f = s['id'] + '.dc.html'; w = s['w']; h = heights.get(f, s.get('h', 1000))
            body_dc = s['html'].replace('%%MODE%%', '{{mode}}').replace('%%W%%', f'{w}px').replace('%%EV%%', ' onClick="{{ act }}" onInput="{{ act }}"')
            body_pl = '<div class="navp"><a href="index.html">All boards</a></div>' + s['html'].replace('%%MODE%%', '').replace('%%W%%', f'min(100%, {w}px)').replace('%%EV%%', '')
            open(f'{OUT}/project/{f}', 'w').write(dc_page(s['title'], body_dc, w, h))
            open(f'{OUT}/site/{s["id"]}.html', 'w').write(plain_page(s['title'], body_pl))
            boards.append((f, s['title'], 'surf', w, h, True))
        ov = composed.overview(cats, catalog)
        h = heights.get('Main.dc.html', 1800)
        ovd = re.sub(r'%%HREF:([\w-]+)%%', r'\1.dc.html', ov); ovp = re.sub(r'%%HREF:([\w-]+)%%', r'\1.html', ov)
        open(f'{OUT}/project/Main.dc.html', 'w').write(dc_page('Pi generative UI library', f'<div class="scr bd root {{{{mode}}}}" style="width:{BW}px">{ovd}</div>', BW, h))
        links = ''.join(f'<a class="chip" href="{b[0][:-8]}.html">{esc(b[1])}</a>' for b in boards)
        open(f'{OUT}/site/index.html', 'w').write(plain_page('Overview', f'<div class="scr bd root"><div class="nav">{links}</div>{ovp}</div>'))
        boards.insert(0, ('Main.dc.html', 'Overview', 'lib', BW, h, False))
    except ImportError:
        pass
    # canvas.json
    cj = {"v":3,"createdOnFiles":{"v":1,"at":datetime.datetime.now(datetime.UTC).strftime('%Y-%m-%dT%H:%M:%SZ')},"title":"Pi generative UI library","launch":{"view":"canvas","page":"lib"},
          "pages":[{"id":"lib","name":"Component library"},{"id":"surf","name":"Composed surfaces"},{"id":"dark","name":"Dark variants"}],"boards":{},"order":[],"notes":{},"designSystems":[]}
    xs = {'lib':0,'surf':0,'dark':0}; ys = {'lib':0,'surf':0,'dark':0}; rowh = {'lib':0,'surf':0,'dark':0}; n = {'lib':0,'surf':0,'dark':0}
    per_row = {'lib':4,'surf':6,'dark':4}
    for f, title, page, w, h, inter in boards:
        if n[page] and n[page] % per_row[page] == 0:
            xs[page] = 0; ys[page] += rowh[page] + 160; rowh[page] = 0
        e = {"x": xs[page], "y": ys[page], "w": w, "h": h, "title": title, "page": page}
        if inter: e["is_interactive"] = True
        cj["boards"][f] = e; cj["order"].append(f)
        xs[page] += w + 80; rowh[page] = max(rowh[page], h); n[page] += 1
    json.dump(cj, open(f'{OUT}/project/canvas.json', 'w'), indent=1)
    json.dump({'title':'Pi generative UI library','spec':'A2UI v1.0','customCatalogId':'pi.chat/v1','count':len(catalog),'components':catalog}, open(f'{OUT}/catalog.json','w'), indent=1)
    from collections import Counter
    print(len(catalog), dict(Counter(c['tier'] for c in catalog)), dict(Counter(c['board'] for c in catalog)))
    json.dump([b[0] for b in boards], open(f'{OUT}/boards.json','w'))

if __name__ == '__main__':
    main()
