```page
<style>
.art .plate{position:relative;overflow:hidden}.art img{width:100%;height:auto;display:block}.tag{position:absolute;transform:translate(-50%,-50%);padding:4px 8px;border-radius:10px;background:var(--raised);color:var(--text);font-size:12px;font-weight:650;white-space:nowrap}.leaders{position:absolute;inset:0;width:100%;height:100%;pointer-events:none}.leaders path{fill:none;stroke:var(--text);stroke-opacity:.66;stroke-width:1}.leaders circle{fill:var(--text)}.micro{margin:12px 0 0;border:1px solid var(--line);border-radius:14px;overflow:hidden;background:var(--well)}.micro figcaption{padding:10px 12px 0;color:var(--soft);font-size:12px}.micro svg{width:100%;height:auto;display:block}.micro text{font:600 15px system-ui;fill:var(--text)}.micro .state{display:none}.micro[data-grip="true"] .grip,.micro[data-grip="false"] .free{display:inline}.seg button{min-height:44px}.body h3{margin-bottom:4px}.body p{margin:4px 0 12px}
</style>
<div class="art">
<div class="plate" style="background:#f5edd9">
<img src="pictures/gecko-glass-toes-358621a1.jpg" width="1152" height="864" alt="Underside of a Tokay gecko foot, showing broad, ridged toe pads and small claws. The transparent glass is not drawn.">
<svg class="leaders" viewBox="0 0 400 300" aria-hidden="true"><path d="M50 103L68 117 109 134M272 39L257 60 247 78M357 147L329 128"/><circle cx="109" cy="134" r="2"/><circle cx="247" cy="78" r="2"/><circle cx="329" cy="128" r="2"/></svg>
<span class="tag" style="left:13%;top:32%">Toe pad</span>
<span class="tag" style="left:70%;top:10%">Adhesive ridges</span>
<span class="tag" style="left:90%;top:51%">Claw</span>
</div>
</div>
<div class="body">
<h3 id="grip-title">A slight pull sets the grip</h3>
<p id="grip-note" class="soft" aria-live="polite">The gecko presses its pad down and pulls it slightly along the glass. That brings the flattened tips of the hairs into close contact.</p>
<div class="seg" role="group" aria-label="Toe grip"><button id="hold" type="button" aria-pressed="true">Grip</button><button id="letgo" type="button" aria-pressed="false">Release</button></div>
<figure class="micro" id="micro" data-grip="true">
<figcaption>One hair seen from the side · schematic, not to scale</figcaption>
<svg viewBox="0 0 400 171" role="img" aria-labelledby="micro-label">
<title id="micro-label">A single branched hair with flattened tips touching the glass</title>
<defs>
<linearGradient id="pane-shade" x1="0" y1="0" x2="0" y2="1" gradientUnits="objectBoundingBox"><stop stop-color="var(--glass)"/><stop offset="1" stop-color="var(--glass2)"/></linearGradient>
<linearGradient id="hair-shade" x1="0" y1="0" x2="1" y2="1"><stop stop-color="var(--skin)"/><stop offset="1" stop-color="var(--skin2)"/></linearGradient>
</defs>
<rect x="20" y="122" width="360" height="32" rx="5" fill="url(#pane-shade)" opacity=".5"/>
<path d="M20 122H380" stroke="var(--sky)" stroke-width="2"/>
<text x="35" y="144">Glass</text>
<g class="state grip">
<path d="M57 42Q98 42 129 66T213 105" fill="none" stroke="url(#hair-shade)" stroke-width="11" stroke-linecap="round"/>
<g fill="none" stroke="var(--skin2)" stroke-width="3" stroke-linecap="round"><path d="M178 96Q197 111 209 120M191 101Q216 108 232 120M203 104Q235 105 254 120M210 105Q252 103 278 120"/></g>
<path d="M204 120H215M227 120H238M249 120H260M273 120H284" stroke="var(--accent)" stroke-width="4" stroke-linecap="round"/>
<path d="M273 66L255 111" fill="none" stroke="var(--soft)"/>
<text x="245" y="57">Tips in contact</text>
</g>
<g class="state free">
<path d="M75 14Q104 19 122 45T181 74" fill="none" stroke="url(#hair-shade)" stroke-width="11" stroke-linecap="round"/>
<g fill="none" stroke="var(--skin2)" stroke-width="3" stroke-linecap="round"><path d="M154 68Q176 82 184 93M162 71Q188 76 199 87M171 73Q202 74 214 81M179 74Q210 67 229 74"/></g>
<path d="M181 91L189 96M196 85L204 90M211 79L220 83M226 72L235 76" stroke="var(--skin2)" stroke-width="4" stroke-linecap="round"/>
<path d="M276 67L237 80" fill="none" stroke="var(--soft)"/>
<text x="248" y="57">Tips lift away</text>
</g>
</svg>
</figure>
</div>
<script>
const by=id=>document.getElementById(id);
function grip(on){
  by('micro').dataset.grip=String(on);
  by('hold').setAttribute('aria-pressed',String(on));
  by('letgo').setAttribute('aria-pressed',String(!on));
  by('grip-title').textContent=on?'A slight pull sets the grip':'Curling the toes breaks contact';
  by('grip-note').textContent=on?'The gecko presses its pad down and pulls it slightly along the glass. That brings the flattened tips of the hairs into close contact.':'As the toe curls back, the hairs meet the glass at a steeper angle and their tips let go.';
  by('micro-label').textContent=on?'A single branched hair with flattened tips touching the glass':'A single branched hair with its tips lifted clear of the glass';
}
by('hold').onclick=()=>grip(true);
by('letgo').onclick=()=>grip(false);
</script>
```

<!--more-->

The ridges you can see are covered in hairs called **setae**. Each hair branches into tiny flattened tips; in a Tokay gecko, each tip is only about **0.2 micrometers wide** [1]. The grip comes from those tips, not from suction, glue, or claws hooking into the glass [1][2].

```pi-ui
{"type":"sources","items":[{"n":1,"title":"Evidence for van der Waals adhesion in gecko setae","kind":"web","ref":"https://www.pnas.org/doi/pdf/10.1073/pnas.192252799","excerpt":"Experiments found dry adhesion consistent with van der Waals forces and describe natural Tokay gecko spatulae about 0.2 μm across."},{"n":2,"title":"Adhesive force of a single gecko foot-hair","kind":"web","ref":"https://www.nature.com/articles/35015073","excerpt":"The first direct measurements of a single seta showed that how it is loaded and angled determines whether it grips or releases."}]}
```