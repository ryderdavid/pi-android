#!/usr/bin/env python3
"""Exercises the interactive mocks in headless Chrome and checks that each kind of control logs an event."""
import os
from playwright.sync_api import sync_playwright
H=os.path.dirname(os.path.abspath(__file__))
T=[('P-Inputs','[data-sid="radio-list"] [data-pick="quality"]','radio-list','/answer = "quality"'),
   ('P-Inputs','[data-sid="radio-list"] [data-act="choice.submit"]','radio-list','"name":"choice.submit"'),
   ('P-Inputs','[data-sid="number-stepper"] [data-step="1"]','number-stepper','/trip/guests = 3'),
   ('P-Inputs','[data-sid="rating"] [data-rate="2"]','rating','= 2'),
   ('P-Inputs','[data-sid="ranking"] [data-row="quiet"] [data-move="up"]','ranking','["quiet","cost"'),
   ('P-Inputs','[data-sid="checkbox-list"] [data-v="cost"]','checkbox-list','["notes","questions","cost"]'),
   ('P-Inputs','[data-sid="switch"] .sw','switch','/prefs/notify = false'),
   ('C-Decisions','[data-sid="confirm"] [data-act="confirm.approve"]','confirm','confirm.approve'),
   ('T-Planning','[data-sid="checklist"] [data-p="/list/p3/done"]','checklist','checklist.toggle'),
   ('A-Life','[data-sid="thermostat"] [data-step="-1"]','thermostat','= 73'),
   ('S-Purchase','[data-act="purchase.confirm"]','Purchase','purchase.confirm')]
ok=True
with sync_playwright() as p:
    b=p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox'])
    for page,sel,sid,want in T:
        pg=b.new_page(viewport={'width':412,'height':900}); errs=[]; pg.on('pageerror',lambda e:errs.append(str(e)))
        pg.goto(f'file://{H}/site/{page}.html'); pg.locator(sel).first.click()
        log=pg.locator(f'[data-sid="{sid}"] .log').first.text_content()
        good=want in log and not errs; ok&=good; print('ok ' if good else 'FAIL', page, sid, '|', log[:110], errs)
        pg.close()
    pg=b.new_page(viewport={'width':412,'height':900}); pg.goto(f'file://{H}/site/P-Inputs.html')
    pg.locator('[data-sid="slider"] input').fill('300'); print('slider', pg.locator('[data-sid="slider"] [data-out]').text_content(), pg.locator('[data-sid="slider"] .log').text_content())
    for i,v in enumerate(['40','30','30']): pg.locator('[data-sid="allocation"] input').nth(i).fill(v)
    print('allocation total', pg.locator('[data-sid="allocation"] [data-total]').first.text_content())
    pg.goto(f'file://{H}/site/C-Decisions.html'); pg.locator('[data-sid="destructive-confirm"] input').fill('delete'); print('type-to-confirm enabled:', pg.locator('[data-sid="destructive-confirm"] [data-need]').is_enabled())
    b.close()
print('ALL OK' if ok else 'SOME FAILED')
