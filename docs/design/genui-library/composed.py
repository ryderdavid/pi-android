from lib import *
import importlib
from collections import Counter, OrderedDict

_M = {}
for m in ['c01_layout','c02_inputs','c03_decisions','c04_research','c05_brainstorm','c06_planning','c07_data','c08_agent','c09_life','c10_code','c11_canvas']:
    for i in importlib.import_module(m).ITEMS: _M[i['id']] = i
def M(i): return _M[i]['mock']
def N(i): return _M[i]['name']

def top(title, sub='Chat · Mac Studio'):
    return (f'<div class="top"><div class="cap cap-l">{I("menu","","color:var(--muted)")}<span class="dot"></span><span class="grow"><span class="tt" style="display:block">{title}</span>'
            f'<span class="st">{sub}</span></span>{I("down","s","color:var(--muted)")}</div><div class="cap cap-r"><button aria-label="New chat">{I("plus")}</button>'
            f'<button aria-label="Canvas">{I("side")}</button><button aria-label="More">{I("more")}</button></div></div>')
def cmp(ph='Reply…'):
    return (f'<div class="cmp"><div class="r1"><span class="mchip">Claude Opus {I("down","xs")}</span><span class="tlvl" style="color:var(--t-high)">High</span><span class="grow"></span><span class="ring"></span></div>'
            f'<div class="ph">{ph}</div><div class="r3"><span class="tb">/</span><span class="tb">{I("at")}</span><span class="tb">{I("clip")}</span><span class="srcchip">{I("book","xs")}Sources</span><span class="grow"></span><span class="send off">{I("arrowup")}</span></div></div>')
def tool(icon, name, arg, meta):
    return f'<div class="tool">{I(icon,"s")}<span class="nm">{name}</span><span class="ar">{arg}</span><span class="mt">{meta}</span>{I("check","s ck")}</div>'

def surface(sid, title, sub, parts, used, note, ph='Reply…'):
    feed = ''.join(parts)
    usedh = ''.join(f'<span class="tag">{N(u)}</span>' for u in used)
    html = (f'<div class="scr bd root cell sfc %%MODE%%" data-sid="{sid}" style="flex-direction:row;flex-wrap:wrap;gap:20px;padding:20px;max-width:none;width:%%W%%;margin:0"%%EV%%>'
            f'<div class="scr %%MODE%%" style="width:392px;max-width:100%;border-radius:28px;border:.85px solid var(--ov);box-shadow:var(--sh-c)">{top(title, sub)}<div class="feed" style="overflow:visible;padding-bottom:4px">{feed}</div>{cmp(ph)}</div>'
            f'<div class="vc g10" style="width:280px;max-width:100%"><h2>{title}</h2><p class="f13 muted">{note}</p><span class="sec" style="padding:0">Built from</span><div class="row g6 wrap">{usedh}</div>'
            f'<span class="sec" style="padding:0">Last event</span><div class="log" aria-live="polite">tap a control in the phone: the action event shows here</div></div></div>')
    return dict(id='S-'+sid, title=title, w=392+280+20+40, html=html)

SURFACES = [
 surface('Research', 'Research brief with sources', 'Chat · Mac Studio',
  [user('Should I replace the roof this winter or wait?'), tool('search','Search notes','"roof"','4'), tool('mail','Search mail','"Mesa quote"','7'),
   M('key-figures'), prose('Probably yes, within two years. The shingles are past the midpoint of their life'+cite(1)+' and Mesa’s price is inside the typical range'+cite(2)+'.'),
   M('comparison'), M('distribution'), M('sources'), M('go-deeper')],
  ['key-figures','comparison','distribution','sources','go-deeper','citation-peek'],
  'Numbers first, one comparison, a sanity check on the quote, then sources and three ways to continue. Every block shares the same citation numbers.'),
 surface('Energy', 'Home energy dashboard with controls', 'Chat · Mac Studio',
  [user('How are we doing on power today?'), M('energy-now'), M('line-area'), prose('Peak pricing starts at 3. Pre-cooling now would move about 3 kWh off the peak.'), M('before-after'), M('thermostat'), M('suggested-replies').replace('Compare the two quotes','Why was Wednesday high?').replace('What would waiting cost?','Show the week').replace('Draft a reply','Automate pre-cooling')],
  ['energy-now','line-area','before-after','thermostat','suggested-replies'],
  'Live values patch in place every few seconds through updateDataModel. The thermostat and the Apply button are the only controls; both are direct, reversible device actions.'),
 surface('Trip', 'Trip planner', 'Chat · Mac Studio',
  [user('Plan a dark-sky weekend, leaving Saturday.'), M('question-flow'), prose('Three nights works. Here are places with a clear southern horizon:'), M('carousel'), M('itinerary'), M('weather'), M('checklist')],
  ['question-flow','carousel','itinerary','weather','checklist'],
  'A short interview first, then results the user can keep adjusting. The itinerary offers the canvas map for the route.'),
 surface('Triage', 'Email triage', 'Chat · Mac Studio',
  [user('What in my inbox actually needs me?'), M('funnel'), M('email-triage'), M('email-draft'), M('undo-bar')],
  ['funnel','email-triage','email-draft','undo-bar'],
  'Triage decisions batch into a single action. Replies open as editable drafts that are saved, not sent, unless Send is tapped.'),
 surface('Schedule', 'Calendar scheduling', 'Chat · Mac Studio',
  [user('Find a time for Theo to come look at the telescope pier.'), tool('cal','Calendar','next 7 days','12'), M('availability'), prose('I will put the two Saturday slots in a reply. If he picks one:'), M('confirm'), M('commute')],
  ['availability','confirm','commute','event-card'],
  'Offered times become text in a draft; the calendar event is only created from the confirm card.'),
 surface('Brainstorm', 'Brainstorm session', 'Chat · Mac Studio',
  [user('Ideas to cut our summer peak without spending much.'), M('idea-board'), M('quadrant'), M('dot-vote'), M('assumptions')],
  ['idea-board','quadrant','dot-vote','assumptions'],
  'Diverge with cards, place them by effort and impact, vote, then name the assumption to test first.'),
 surface('Scene', 'Smart-home scene editor', 'Chat · Mac Studio',
  [user('Make movie night dimmer and a bit cooler.'), M('scenes'), M('light'), M('thermostat'), M('automation'), M('undo-bar').replace('Archived 31 messages','Movie night updated')],
  ['scenes','light','thermostat','automation','undo-bar'],
  'Device cards act immediately and optimistically; the scene change itself is confirmed with an undo bar rather than a dialog.'),
 surface('Coding', 'Coding-task approval flow', 'pi · feature/pi-studio',
  [user('Make the choice block return a typed action.'), M('plan-approval').replace('Plan: tidy the inbox','Plan: typed choice actions').replace('Label newsletters as Graymail','Add ui.action frame').replace('about 140 messages','PiFrames.kt').replace('Archive read receipts','Dispatch from GenUiHost').replace('31 messages','GenUiModel.kt').replace('Unsubscribe from 6 senders','Remove reply() fallback').replace('sends unsubscribe requests','breaks build 24 clients').replace('Draft replies to 3 people','Update parser tests').replace('drafts only','GenUiParserTest.kt'),
   M('command-approval'), M('diff-card'), M('test-results'), M('pr-summary')],
  ['plan-approval','command-approval','diff-card','test-results','pr-summary'],
  'The whole loop from a phone: shape the plan, allow one command, review the diff, read the tests, open the PR.', ph='Reply…'),
 surface('Purchase', 'Purchase confirmation', 'Chat · Mac Studio',
  [user('Order that dew heater strap.'), M('entity-product'), M('purchase'), prose('After you confirm, I will track it here:'), M('tracking')],
  ['entity-product','purchase','tracking'],
  'Show-only until the tap. The host repeats the total in a system dialog; card numbers never enter the surface.'),
]

# Unfolded: conversation column plus canvas pane
def _unfolded():
    left = ''.join([user('What if the peak rate keeps rising?'), prose('Then the battery pays back sooner. I put the model in the canvas so you can move the assumptions.'),
        '<div class="ref">'+I('cube','','color:var(--accent)')+'<span class="nm grow">Battery payback explorer</span><span class="mt">in canvas</span></div>', M('key-figures').replace('Cost','Break-even').replace('$14.2k','Year 9').replace('with permit','today’s rates').replace('Life left','If +5%/yr').replace('4 to 9 yr','Year 6').replace('estimate','peak rate').replace('Payback','10-yr net').replace('n/a','+$2.1k').replace('not an upgrade','at +5%/yr'),
        M('suggested-replies').replace('Compare the two quotes','Add a second battery').replace('What would waiting cost?','What about outages?')])
    pane = ('<div class="pane"><div class="pane-h">'+I('cube','','color:var(--accent)')+'<span class="tt grow">Battery payback explorer</span>'+tag('sandboxed','w')+ib('max','Full screen')+ib('x','Close canvas')+'</div><div class="pane-b" style="overflow:visible">'
        '<svg viewBox="0 0 330 150" style="width:100%;height:170px" role="img" aria-label="Cumulative savings against battery cost over 15 years"><path d="M10 130 L320 130" stroke="var(--bm)"></path><path d="M10 40 L320 40" stroke="var(--err)" stroke-dasharray="4 4"></path><text x="14" y="34" font-size="10" fill="var(--muted)" font-family="JetBrains Mono">battery cost $9.2k</text><path d="M10 130 C90 118 150 92 200 62 S290 22 320 14" fill="none" stroke="var(--accent)" stroke-width="2.5"></path><path d="M10 130 C100 124 180 104 240 84 S300 66 320 60" fill="none" stroke="var(--t-low)" stroke-width="2" stroke-dasharray="5 4"></path><circle cx="222" cy="40" r="5" fill="var(--accent)"></circle><text x="228" y="56" font-size="10" fill="var(--text)" font-family="JetBrains Mono">year 6</text></svg>'
        '<div class="vc g6">'+''.join(f'<div class="vc"><div class="row jb f13"><span class="b5">{l}</span><span class="mono" data-out="/art_12/state/{k}" data-suf="{s}">{v}{s}</span></div><input type="range" min="{a}" max="{b}" aria-label="{l}" data-p="/art_12/state/{k}"></div>' for k,l,v,s,a,b in [('rise','Peak rate rise per year','5','%',0,10),('cycles','Outage days per year','2','',0,4),('cost','Installed cost ($k)','9','',6,12)])+'</div></div>'
        '<div class="pane-f"><span class="f13 muted grow">Runs offline in a sandbox</span>'+btn('Use these numbers','p sm','sim.snapshot',{'rise':5,'cost':9.2})+'</div></div>')
    html = ('<div class="scr root cell %%MODE%%" data-sid="unfolded" style="width:%%W%%;max-width:100%;margin:0"%%EV%%>'+top('Battery or not','Chat · Mac Studio')
        +'<div class="split" style="flex-wrap:wrap"><div class="col" style="max-width:100%"><div class="feed" style="overflow:visible">'+left+'</div>'+cmp()+'</div>'+pane.replace('class="pane"','class="pane" style="min-width:300px"')+'</div>'
        '<div class="log" style="margin:0 12px 12px" aria-live="polite">drag a slider or tap “Use these numbers”: canvas state and actions show here</div></div>')
    return dict(id='S-Unfolded', title='Unfolded: chat with canvas pane', w=756, html=html)
SURFACES.append(_unfolded())

def overview(cats, catalog):
    tiers = Counter(c['tier'] for c in catalog)
    rows = ''.join(f'<a class="tile" href="%%HREF:{cat["id"]}%%" style="text-decoration:none;color:inherit"><span class="row jb"><span class="f15 b6">{esc(cat["title"])}</span><span class="mono f13 acc b6">{len(items)}</span></span><span class="f13 muted">{esc(cat["blurb"][:150])}…</span></a>' for cat, items in cats)
    srcs = ' · '.join((f'<a href="{u}">{esc(t)}</a>' if u else esc(t)) for t,u in SRC.values())
    pre = lambda s: f'<pre style="margin:6px 0 0;font:11px/15px \'JetBrains Mono\',monospace;white-space:pre-wrap;overflow-wrap:anywhere;color:var(--code);background:var(--page);border-radius:8px;padding:8px">{esc(s).replace("}}","} }")}</pre>'
    n = len(catalog)
    return f'''<div class="vc g6"><h1>Pi generative UI library</h1><p class="lede">{n} components and patterns for Chat, designed against A2UI v1.0: surfaces, a flat component list, a data model with <code>@path</code> bindings, and typed action events returned over Pi frames. Each board shows phone-width mocks in the ceramic Pi look, most of them live: tap, drag or type and the emitted event appears under the mock.</p></div>
<div class="g3c rg" style="gap:16px">
<div class="note"><div class="row g6"><span class="tier p">PRIMITIVE</span><span class="mono f13 b6">{tiers["PRIMITIVE"]}</span></div><h2>Glue</h2>The 18 A2UI basic components (Text, Row, Column, List, Card, Tabs, Modal, Button, TextField, CheckBox, ChoicePicker, Slider, DateTimeInput…) plus small Pi additions, all drawn with PiTheme tokens. The agent composes these when no composite fits.</div>
<div class="note"><div class="row g6"><span class="tier c">COMPOSITE</span><span class="mono f13 b6">{tiers["COMPOSITE"]}</span></div><h2>The main value</h2>Custom catalog <code>pi.chat/v1</code>. The model picks a component and fills data; layout, states, motion and accessibility are fixed in Compose. The eight existing Gen blocks live here and gain actions.</div>
<div class="note"><div class="row g6"><span class="tier x">CANVAS</span><span class="mono f13 b6">{tiers["CANVAS"]}</span></div><h2>The escape hatch</h2>A sandboxed HTML artifact (no network, strict CSP, postMessage bridge) in the side pane or a full-height sheet, always fronted by a native summary card.</div>
</div>
<div class="g2c rg" style="gap:16px">
<div class="note"><h2>Agent to phone: one surface per block</h2>A surface is created whole or progressively, then patched by id. Components can name the custom catalog individually, so basic and Pi components mix in one tree.{pre('{"version":"1.0","createSurface":{"surfaceId":"task_41","catalogId":"pi.chat/v1","sendDataModel":false,\n "components":[{"id":"root","component":"Steps","title":"Tidying the inbox","items":{"@path":"/steps"}}],\n "dataModel":{"steps":[{"id":"s1","label":"Label newsletters","state":"active"}]}}}\n{"version":"1.0","updateDataModel":{"surfaceId":"task_41","path":"/steps/0/state","value":"done"}}')}</div>
<div class="note"><h2>Phone to agent: typed action events</h2>Inputs write to the local data model. A button resolves its context from those paths and emits one A2UI action, wrapped in a Pi frame (proposed name <code>ui.action</code>). No chat text is typed on the user’s behalf; an optional <code>userMessage</code> gives the transcript a readable line.{pre('{"type":"ui.action","sessionId":"…","a2ui":{"version":"1.0","action":{\n "name":"plan.approve","surfaceId":"plan_7","sourceComponentId":"approve",\n "timestamp":"2026-12-17T21:04:11Z","userMessage":"Run 3 steps",\n "context":{"planId":"pl_4","steps":["s1","s2","s4"]}}}}')}</div>
</div>
<div class="g4c rg" style="gap:16px">
<div class="note"><h2>Streaming</h2>The header and a skeleton appear when the component type is known. Lists append item by item. Submit buttons stay disabled until the surface’s stream closes. A failed parse becomes the error state and the answer continues as text.</div>
<div class="note"><h2>In-place updates</h2>Live blocks (steps, tasks, charts, devices) are created once and then receive small <code>updateDataModel</code> patches. Finished interactive blocks collapse to a one-line receipt and stay readable in history.</div>
<div class="note"><h2>Consent</h2>Anything that sends, creates, buys, deletes or runs is staged in a card and needs a tap. Permission and command approvals are drawn by the host from daemon frames, never from model text. Device controls are direct but reversible.</div>
<div class="note"><h2>Look</h2>One chrome for every block: glyph, name, meta on the right, radius 16, hairline border, cardBg. selectedBg for the chosen thing, accent for the one primary action, the thinking ramp for extra series. Tokens only, so dark follows.</div>
</div>
<div class="vc g8"><h2>Boards</h2><div class="g3c rg" style="gap:10px">{rows}</div></div>
<div class="note"><h2>Researched systems</h2><span class="f13">{srcs}</span></div>'''
