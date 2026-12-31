// Shared phone chrome. Nav icon paths from the current Research board (PiTabBar).
const $=(q,node=document)=>node.querySelector(q), $$=(q,node=document)=>Array.from(node.querySelectorAll(q));
const root=$('main'), view=root.dataset.view;
const symbols={
 wifi:'M2 8a16 16 0 0 1 20 0 M5 12a11 11 0 0 1 14 0 M8 16a6 6 0 0 1 8 0 M12 20h.01',
 signal:'M4 20v-3M9 20v-8M14 20V7M19 20V2', mute:'M3 9h3l5-4v14l-5-4H3z M16 9l5 6m0-6-5 6',
 folder:'M6 14l1.5-3A2 2 0 0 1 9 10h11a2 2 0 0 1 2 2.5l-1.5 6A2 2 0 0 1 18.5 20H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4l3 3h7a2 2 0 0 1 2 2v2',
 search:'M19 11a8 8 0 1 1-16 0 8 8 0 1 1 16 0M21 21l-4.35-4.35',down:'m6 9 6 6 6-6',next:'m9 6 6 6-6 6',prev:'m15 6-6 6 6 6',
 fold:'m2 6 6 6-6 6m20-12-6 6 6 6',unfold:'m9 6-6 6 6 6m6-12 6 6-6 6',
 close:'M18 6 6 18M6 6l12 12',check:'M20 6 9 17l-5-5',
 branch:'M6 3v12M9 18a3 3 0 1 1-6 0 3 3 0 1 1 6 0M21 6a3 3 0 1 1-6 0 3 3 0 1 1 6 0M18 9q0 9-9 9',
 session:'M21 14a4 4 0 0 1-4 4H9l-6 4V7a4 4 0 0 1 4-4h10a4 4 0 0 1 4 4zM8 9h8m-8 4h5',
 beads:'M10 5h11M10 12h11M10 19h11M3 5l1 1 2-2M3 12l1 1 2-2M3 19l1 1 2-2',
 doc:'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8zM14 2v6h6m-12 5h8m-8 4h6',
 time:'M22 12A10 10 0 1 1 2 12a10 10 0 1 1 20 0M12 6v6l4 2'
};
function icon(k){return '<svg aria-hidden="true" viewBox="0 0 24 24"><path d="'+symbols[k]+'"/></svg>'}
const tabs=`<nav class="tabs" data-id="tabs"><div role="tablist"><button role="tab" data-tab="agents" data-id="tab-agents" aria-selected="false" data-as-is="opens Agents, as today"><i><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M7 14.200A7 7 0 1 1 17 14.200M7 14.200c0 1.900-1 3-2.500 3-1 0-1.700-.5-2-1.300M17 14.200c0 1.900 1 3 2.500 3 1 0 1.700-.5 2-1.300M10.300 15.500v2.200c0 1.900-1.100 3.300-2.800 3.300M13.700 15.500v2.200c0 1.900 1.100 3.300 2.800 3.300M9.600 9.800h.01M14.400 9.800h.01"/></svg></i>Agents</button><button role="tab" data-tab="artifacts" data-id="tab-artifacts" aria-selected="false" data-as-is="opens Artifacts, as today"><i><svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="14" y="14" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/></svg></i>Artifacts</button><button role="tab" data-tab="research" data-id="tab-research" aria-selected="false" data-as-is="opens Research, as today"><i><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 7v14M3 18a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h5a4 4 0 0 1 4 4 4 4 0 0 1 4-4h5a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1h-6a3 3 0 0 0-3 3 3 3 0 0 0-3-3z"/></svg></i>Research</button><button role="tab" data-tab="feed" data-id="tab-feed" aria-selected="false" data-as-is="opens Feed, as today"><i><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M15 18h-5M18 14h-8M4 22h16a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2H8a2 2 0 0 0-2 2v16a2 2 0 0 1-4 0v-9a2 2 0 0 1 2-2h2"/><rect x="10" y="6" width="8" height="4" rx="1"/></svg></i>Feed</button><button role="tab" data-tab="coding" data-id="tab-coding" aria-selected="true" data-as-is="Coding is open"><i><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 4v16M4 7c0-1.700 1.300-3 3-3h13M18 20c-1.700 0-3-1.300-3-3V4"/></svg></i>Coding</button></div></nav>
<div class="nav" data-as-is="the phone's own keys"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 4v16M12 4v16M19 4v16"/></svg><svg viewBox="0 0 24 24" aria-hidden="true"><rect x="4" y="4" width="16" height="16" rx="5"/></svg><svg viewBox="0 0 24 24" aria-hidden="true"><path d="m16 4-9 8 9 8"/></svg></div>`;
root.insertAdjacentHTML('afterbegin',`<div class="sys" data-as-is="System status"><span>10:00</span><span>${icon('mute')}${icon('wifi')}${icon('signal')}<i>79</i></span></div>
<header data-id="top-bar">
 <div class="top"><div class="segment" data-id="views"><button data-id="sessions">Sessions</button><button data-id="changes" class="current" aria-current="page">Changes</button></div>
 <button class="round" aria-label="Search changes" aria-expanded="false" data-id="search">${icon('search')}</button></div>
 <div class="filters" data-id="filters">${['All','Needs you','Closed','All projects'].map((name,i)=>`<div class="f"><button data-id="filter-${['open','needs','closed','project'][i]}" aria-pressed="${i===0}">${i===3?icon('folder'):''}<span>${name}</span>${i===1?'<span id="count">2</span>':i===3?icon('down'):''}</button></div>`).join('')}</div>
</header>${tabs}`);
const byId=id=>$('[data-id="'+id+'"]');
