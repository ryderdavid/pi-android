"""Writes every screen of this board. Run it, then render."""
import pathlib
R=pathlib.Path(__file__).parent
S=lambda d,c='':f'<svg class="{c}" viewBox="0 0 24 24" aria-hidden="true">{d}</svg>'
BARS=S('<path d="M4 7h16M4 12h12M4 17h8"/>');X=S('<path d="M18 6 6 18M6 6l12 12"/>');OUT=S('<path d="M15 3h6v6M10 14 21 3M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"/>')
INBOX=S('<path d="M22 12h-6l-2 3h-4l-2-3H2"/><path d="M5.5 5.1 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.5-6.9A2 2 0 0 0 16.8 4H7.2a2 2 0 0 0-1.7 1.1z"/>')
CHEV=S('<path d="m6 9 6 6 6-6"/>','chev');OK=S('<path d="m5 12 5 5 9-10"/>');UP=S('<path d="m5 12 7-7 7 7M12 19V5"/>')
CLOCK=S('<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>');LIST=S('<path d="M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01"/>');DOC=S('<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6M8 13h8M8 17h5"/>')
FOLD=S('<path d="M3 7a2 2 0 0 1 2-2h4l2 3h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>');MON=S('<rect x="2" y="3" width="20" height="14" rx="2"/><path d="M8 21h8M12 17v4"/>');YES=S('<circle cx="12" cy="12" r="9"/><path d="m8.5 12 2.5 2.5 4.5-5"/>')
BELL=S('<path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9M10.3 21a2 2 0 0 0 3.4 0"/>');BIN=S('<path d="M3 6h18M8 6V4h8v2M6 6l1 15h10l1-15"/>')
CLOUD=S('<path d="M17.5 19H9a7 7 0 1 1 6.7-9h1.8a4.5 4.5 0 1 1 0 9z"/>');LAP=S('<rect x="4" y="5" width="16" height="11" rx="2"/><path d="M2 20h20"/>');CHIP=S('<rect x="6" y="6" width="12" height="12" rx="2"/><path d="M9 2v4M15 2v4M9 18v4M15 18v4M2 9h4M2 15h4M18 9h4M18 15h4"/>')
def top(small=False,page=False):
    return f'<header class="top {"small" if small else ""}"><button class="rnd" aria-label="{"Back to chat" if page else "Sessions"}">{X if page else BARS}</button><div class="him" data-id="agent"><img src="../assets/captain-idle.png" alt=""><div class="plate">Cpt. Barnacles</div></div>'+(f'<button class="rnd" aria-label="Open Rakazo">{OUT}</button>' if page else '<s class="gap"></s>')+'</header>'
def keys():
    r=lambda s,c='':f'<div class="kr {c}">'+''.join(f'<i>{k}</i>' for k in s)+'</div>'
    return f'<div class="kb" data-id="keyboard"><div class="sug"><span>the</span><span>and</span><span>me</span></div>{r("1234567890")}{r("qwertyuiop")}{r("asdfghjkl","in")}<div class="kr"><i class="wd x"></i>{"".join(f"<i>{k}</i>" for k in "zxcvbnm")}<i class="wd x"></i></div><div class="kr"><i class="wd x">?123</i><i class="x">,</i><i class="sp"></i><i class="x">.</i><i class="wd x"></i></div></div>'
def box(d,cloud=False,text='',choosing=False):
    p=f'<p>{text}<em></em></p>' if text else '<p class="ph">Message Cpt. Barnacles</p>'
    send=f'<button class="send {"on" if text else ""}" aria-label="Send">{UP}</button>'
    mark='';line=''
    if cloud: line=f'<div class="st" data-id="model-line">{CLOUD}<span><b>Opus 5.6</b> for this reply</span><button data-id="back-to-mac">Back to this Mac</button></div>'
    elif d=='a': mark=f'<button class="mk {"open" if choosing else ""}" data-id="model-mark" aria-label="Thinks on this Mac. Change">{LAP}</button>'
    return f'<div class="cmp {"foc" if text else ""}" data-id="composer">{line}<div class="ln {"has" if mark else ""} {"up" if text else ""}">{mark}{p}{send}</div></div>'
KH=lambda t,m:f'<div class="kh">{INBOX}<b>{t}</b><code>{m}</code></div>'
quote=lambda t,w:f'<div class="q">“{t}”<small>{w}<button>Open mail</button></small></div>'
MAILS=[('roof','Pick a day for the roof inspection','Dana, Copper State Roofing','Today',1),('form','Sign the science museum form','Desert Ridge Montessori','Tue',0),('reg','Pay the car registration again','Arizona MVD','Jan 4',0),('claim','Send the clinic your insurance card','Mountain Park Health Center Billing Department','No date',0)]
def row(i,opened=False,body='',did=None):
    k,a,f,due,now=MAILS[i]
    end=f'<span class="did">{OK}{did}</span>' if did else f'<span class="due {"now" if now else ""}">{due}</span>{CHEV}'
    head=f'<span class="w"><b>{a}</b><small>{f}</small></span>{end}'
    if did: return f'<div class="m" data-id="mail-{k}"><div class="h">{head}</div></div>'
    return f'<details class="m" name="mail" data-id="mail-{k}" {"open" if opened else ""}><summary>{head}</summary><div class="bd">{body}</div></details>'
QS=[quote('We can do Tuesday at 9 or Thursday at 1. I need to tell the crew by 5 today.','Dana, 8:12 AM'),quote('Please return the signed form by Tuesday so we can confirm the bus.','School office, yesterday'),quote('Your payment could not be processed. Your registration expires January 4.','Arizona MVD, yesterday'),quote('We need a copy of the front and back of your insurance card.','Billing, Wednesday')]
OPEN=lambda first:f'<div class="bs"><button class="b p g" data-id="act-open">{first}</button><button class="b" data-id="act-done">Done</button><button class="b" data-id="act-later">Tomorrow</button></div>'
ACT=lambda first='Write a reply':f'<div class="bs"><button class="b p g" data-id="act-reply">{first}</button><button class="b" data-id="act-later">Tomorrow</button><button class="b" data-id="act-drop">Not important</button></div>'
FOOT=f'<div class="kf" data-id="left-out"><span>33 others can wait</span><button>See what I left out</button></div>'
DRAFT='Hi Dana, Thursday at 1 works for us. Someone will be home to open the side gate. Thanks, Ryder'
def listcard(rows,meta='4 of 37'): return f'<section class="k" data-id="mail-card">{KH("Needs you",meta)}{"".join(rows)}{FOOT}</section>'
def deck(n,inner): return f'<section class="k" data-id="mail-card">{KH("Needs you",f"{n} of 4")}<div class="pips">'+''.join(f'<i class="{"was" if j<n else "now" if j==n else ""}"></i>' for j in range(1,5))+f'</div><div class="one">{inner}</div>{FOOT}</section>'
SAY='<p class="said">Four things in your mail need you. One is today.</p>'
def one(i,body):
    k,a,f,due,now=MAILS[i]; return f'<h2 data-id="mail-{k}">{a}</h2><div class="fr"><span>{f}</span><u class="due {"now" if now else ""}">{due}{", by 5 PM" if now else ""}</u></div>{body}'
ASK='<button class="b p g" data-id="act-send">Ask him to send it</button>'
def mail(d):
    if d=='a': c=listcard([row(0,1,QS[0]+ACT()),row(1,0,QS[1]+OPEN('Open the form')),row(2,0,QS[2]+OPEN('Open the page')),row(3,0,QS[3]+ACT())])
    else: c=deck(1,one(0,QS[0]+f'<p class="lab">His suggestion</p><div class="dr" style="box-shadow:none" data-id="draft">{DRAFT}</div><div class="bs">{ASK}<button class="b" data-id="act-later">Tomorrow</button><button class="b t" data-id="act-drop">Skip</button></div>'))
    return 'dark',top()+f'<div class="feed">{SAY}{c}</div>'+box(d)+'<div class="nav"></div>'
def reply(d):
    dr=f'<div class="dr" data-id="draft">{DRAFT}<em></em></div>'
    if d=='a': c=listcard([row(0,1,dr+f'<p class="sm">Tap the text to change it. He shows it once more before it goes out.</p><div class="bs">{ASK}<button class="b">Back</button></div>'),row(1),row(2),row(3)])
    else: c=deck(1,one(0,dr+f'<div class="chips"><button class="c">Tuesday instead</button><button class="c">Shorter</button><button class="c">Warmer</button></div><p class="sm">He shows it once more before it goes out.</p><div class="bs">{ASK}<button class="b">Back</button></div>'))
    return 'dark',top()+f'<div class="feed">{SAY}{c}</div>'+box(d)+'<div class="nav"></div>'
def done(d):
    if d=='a': c=listcard([row(0,did='Reply asked for'),row(1,did='Done'),row(2,1,QS[2]+OPEN('Open the page')),row(3,did='Tomorrow')],'1 left')
    else: c=f'<section class="k" data-id="mail-card">{KH("Needs you","all 4 decided")}{row(0,did="Reply asked for")}{row(1,did="Done")}{row(2,did="Done")}{row(3,did="Tomorrow")}{FOOT}</section>'
    return 'dark',top()+f'<div class="feed">{SAY}{c}'+('' if d=='a' else '<p class="said">I’ll show you the reply to Dana before it goes out. The clinic comes back tomorrow at 8.</p>')+'</div>'+box(d)+'<div class="nav"></div>'
def quiet(d):
    c=f'<p class="said">Nothing in your mail needs you this morning. I looked at 23 messages.</p><section class="k" data-id="mail-card">{KH("Left out","23")}'+''.join(f'<div class="m"><div class="h"><span class="w"><b>{a}</b><small>{b}</small></span><span class="due">{n}</span></div></div>' for a,b,n in [('Newsletters and shops','Nothing you asked for',14),('Receipts and deliveries','One package comes Monday',6),('Not sure about these','A neighbor’s party, two sign-in notices',3)])+'<div class="kf"><span>Did I miss something?</span><button>Look through them</button></div></section>'
    return 'light',top()+f'<div class="feed">{c}</div>'+box(d)+'<div class="nav"></div>'
P=lambda i,t,v,k,x='':f'<button class="pr" data-id="{k}" {x}>{i}<span>{t}</span><u>{v}</u></button>'
def seg(cloud): return f'<div class="seg" data-id="mode"><button class="{"" if cloud else "sel"}">{LAP}This Mac</button><button class="{"sel" if cloud else ""}">{CLOUD}Cloud</button></div>'
OPUS=lambda s:f'<button class="o {"sel" if s else ""}" data-id="model-opus"><span><b>Opus 5.6</b><small>Anthropic</small></span>{OK if s else ""}</button>'
ASTRA=f'<button class="o" data-id="model-astra"><span><b>GPT-6.2 Astra</b><small>OpenAI</small></span></button>'
BACK='<h3>Then back to this Mac</h3><div class="chips" data-id="until"><button class="c sel">After his reply</button><button class="c">Tonight</button><button class="c">When I say</button></div>'
def rest(d,cloud=False):
    first=P(CHIP,'Thinks with','Qwen4, this Mac','thinks-with') if d=='a' else ''
    return P(CLOCK,'Next check-in','Noon','check-ins')+P(LIST,'Open work','3 things','work')+'<hr>'+P(DOC,'What he knows','12 notes','notes')+P(FOLD,'Files he made','8 files','files')+P(MON,'His computer','Asleep','computer')+'<hr>'+first+P(YES,'Before he acts','Asks when unsure','approvals')+P(BELL,'Can interrupt me','8 AM to 9 PM','hours')+'<hr>'+P(BIN,'Clear chat','','clear')
def page(d):
    head='' if d=='a' else '<h3 style="margin-top:0">Where he thinks</h3>'+seg(False)+'<p class="note" style="margin:0 6px 4px">Qwen4. What you write stays on this Mac.</p><hr>'
    return 'dark',top(page=True)+f'<div class="pg">{head}{rest(d)}</div>'
WARN='Your messages, his notes and any mail he reads for it go to Anthropic. A check-in that runs meanwhile uses it too.'
LEASE='<div class="mine">Which of the two leases is better for us?</div><p class="said">The second one. It costs $40 more a month, but you can leave after a year without a fee.</p>'
DRAFTED='Write down what I should ask the landlord before we sign'
def picker(d):
    if d=='a':
        row=lambda i,b,t,k,sel=0:f'<button class="o {"sel" if sel else ""}" data-id="{k}">{i}<span><b>{b}</b><small>{t}</small></span>{OK if sel else ""}</button>'
        return 'dark',top(small=True)+f'<div class="feed">{LEASE}</div>'+box(d,False,DRAFTED,True)+f'<section class="pick" data-id="model-picker">{row(LAP,"This Mac","Qwen4. What you write stays here","model-qwen",1)}{row(CLOUD,"Opus 5.6","Anthropic, for one reply","model-opus")}{row(CLOUD,"GPT-6.2 Astra","OpenAI, for one reply","model-astra")}<button class="keep" role="switch" aria-checked="false" data-id="stay-cloud"><span>Stay in the cloud until I switch back</span><i></i></button><p class="note">In the cloud, your messages, his notes and any mail he reads for the reply leave this Mac.</p></section>'
    return 'dark',top(page=True)+f'<div class="pg"><h3 style="margin-top:0">Where he thinks</h3>{seg(True)}{OPUS(1)}{ASTRA}{BACK}<p class="note">{WARN}</p><hr>{rest(d)}</div>'
def cloud(d):
    f=LEASE+(f'<p class="cap1" data-id="answered-by">{CLOUD}Opus 5.6</p>' if d=='b' else '')
    return 'dark',top(small=True)+f'<div class="feed">{f}</div>'+box(d,True,DRAFTED)+keys()
for d in 'ab':
    (R/d/'theme.css').write_text((R/'base.css').read_text())
    for f in (mail,reply,done,quiet,page,picker,cloud):
        t,h=f(d);(R/d/f'{f.__name__}.html').write_text(f'<main class="scr {t}" data-id="screen">{h}</main>\n')
