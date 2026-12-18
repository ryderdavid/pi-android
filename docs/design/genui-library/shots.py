#!/usr/bin/env python3
"""Opens every site page at 412 and 840 px, light and dark; reports console errors and overflow; saves screenshots."""
import json, os, sys, glob
from playwright.sync_api import sync_playwright
H=os.path.dirname(os.path.abspath(__file__)); os.makedirs(f'{H}/shots',exist_ok=True)
only=sys.argv[1:] 
CHECK='''()=>{const bad=[];const vw=document.documentElement.clientWidth;
if(document.scrollingElement.scrollWidth>vw+1)bad.push('page-x-overflow '+document.scrollingElement.scrollWidth);
document.querySelectorAll('.stg').forEach(ph=>{const r=ph.getBoundingClientRect();const sid=ph.closest('.cell')?.dataset.sid;
 ph.querySelectorAll('*').forEach(el=>{if(el.closest('.hs')||el.closest('.hid')||el.closest('.mapbg')||el.closest('svg'))return;const q=el.getBoundingClientRect();if(q.width&&q.right>r.right+1&&!bad.includes('clip '+sid))bad.push('clip '+sid)})});
document.querySelectorAll('.spec').forEach(s=>{if(s.scrollWidth>s.clientWidth+1)bad.push('spec-overflow '+s.closest('.cell')?.dataset.sid)});
return bad}'''
with sync_playwright() as p:
    b=p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox'])
    for f in sorted(glob.glob(f'{H}/site/*.html')):
        name=os.path.basename(f)[:-5]
        if only and name not in only: continue
        for w in (412,840):
            for dark in (0,1):
                pg=b.new_page(viewport={'width':w,'height':900}); errs=[]
                pg.on('console',lambda m:errs.append(m.text) if m.type=='error' else None); pg.on('pageerror',lambda e:errs.append(str(e)))
                pg.goto('file://'+f); pg.evaluate('document.fonts.ready'); pg.wait_for_timeout(250)
                if dark: pg.click('#tgl')
                bad=pg.evaluate(CHECK)
                pg.screenshot(path=f'{H}/shots/{name}-{w}-{"dark" if dark else "light"}.png',full_page=True)
                if errs or bad: print(name,w,'dark' if dark else 'light',errs,bad)
                pg.close()
    b.close()
print('done')
