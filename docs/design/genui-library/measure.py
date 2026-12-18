#!/usr/bin/env python3
"""Measures every canvas artboard's natural height in headless Chrome and writes heights.json."""
import json, os
from playwright.sync_api import sync_playwright
H=os.path.dirname(os.path.abspath(__file__)); out={}
cj=json.load(open(f'{H}/project/canvas.json'))
with sync_playwright() as p:
    b=p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox'])
    for f,e in cj['boards'].items():
        pg=b.new_page(viewport={'width':e['w'],'height':900})
        pg.route('**/support.js', lambda r: r.fulfill(body='', content_type='text/javascript'))
        pg.goto(f'file://{H}/project/{f}'); pg.add_style_tag(content='x-dc{display:block}')
        pg.evaluate('document.fonts.ready'); pg.wait_for_timeout(400)
        h=pg.evaluate("Math.ceil(document.querySelector('x-dc > div').getBoundingClientRect().height)")
        out[f]=h+24; pg.close()
    b.close()
json.dump(out,open(f'{H}/heights.json','w'),indent=1); print(out)
