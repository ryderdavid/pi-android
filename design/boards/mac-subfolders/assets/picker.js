/* Offline sample directories. Only this mock's memory changes. */
(() => {
  const root = document.querySelector('main');
  const state = root.dataset.screen;
  const icons = {
    folder: '<path d="M20 20H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h3.9a2 2 0 0 1 1.6.8L10.6 6.2a2 2 0 0 0 1.6.8H20a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2Z"/>',
    plus: '<path d="M12 10v6M9 13h6"/>',
    right: '<path d="m9 18 6-6-6-6"/>',
    down: '<path d="m6 9 6 6 6-6"/>',
    up: '<path d="M12 20V4m-7 7 7-7 7 7"/>',
    close: '<path d="m6 6 12 12M6 18 18 6"/>',
    search: '<circle cx="11" cy="11" r="8"/><path d="m21 21-4.35-4.35"/>',
    clip: '<path d="m20 11-8.5 8.5a5.3 5.3 0 0 1-7.5-7.5l9-9a3.5 3.5 0 1 1 5 5l-9 9a1.8 1.8 0 0 1-2.5-2.5L15 6"/>',
    chat: '<path d="M3 12a9 9 0 1 1 4 7.5L2 21l1.4-5"/><path d="M8 10h8m-8 4h5"/>',
    grid: '<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>',
    feed: '<rect x="6" y="3" width="15" height="18" rx="2"/><path d="M6 8H3v11a2 2 0 0 0 2 2h5m0-13h7m-7 4h7m-7 4h4"/>',
    pi: '<path d="M3 5h18M10 5v11a4 4 0 0 1-4 4m10-15v12a3 3 0 0 0 3 3h1"/>'
  };
  const icon = (...names) => `<svg viewBox="0 0 24 24" aria-hidden="true">${names.map(name=>icons[name]).join('')}</svg>`;
  const get = id => root.querySelector('[data-id="'+id+'"]');
  const make = (tag,cls,id,value) => {
    const el = document.createElement(tag); el.className = cls;
    if (id) el.dataset.id = id;
    if (value !== undefined) el.textContent = value;
    return el;
  };
  // Pi's Sessions screen sits behind the picker. The project pill is the return target.
  root.innerHTML = `
    <section class="sessions" data-id="sessions" inert>
      <div class="flex" data-id="tabs"><div class="switch"><span class="selected">Sessions</span><span>Changes</span></div><div class="search push center" aria-label="Search">${icon('search')}</div></div>
      <div class="filters flex" data-id="filters"><span>All</span><span>Scratch</span><span>pi-android</span><span>pi-studio-extensions</span><span>thought-catalog</span></div>
      <div class="content" data-id="session-list">
        <article class="panel" data-id="coding"><header class="flex">Coding sessions<span class="end">1 needs you</span></header>
          <div class="session"><div class="flex"><b>Mac project picker</b><span class="end">Needs your OK</span></div><p>Choose a folder for the next chat.</p><small>pi-android</small></div>
          <div class="session"><div class="flex"><b>Changes navigation</b><span class="end quiet">Working</span></div><small>pi-android</small></div>
        </article>
        <article class="panel" data-id="recent"><header class="flex">Recent<span class="end">Mark all read</span></header>
          <div class="session"><b>Where the drafts live</b><small>Scratch</small></div>
          <div class="session"><b>Fold cover layout</b><small>pi-android</small></div>
          <div class="session"><b>Share the composer parts</b><small>pi-android</small></div>
        </article>
      </div>
      <div class="composer" data-id="draft">
        <div class="flex"><div class="pill">GPT-6.3 <span class="quiet">High</span></div><button class="target push" data-id="project-pill"><span class="pill"><span class="clip" data-id="project">Scratch</span>${icon('down')}</span></button></div>
        <textarea aria-label="Draft" data-id="message">Set up a small demo for the folder picker.</textarea>
        <div class="flex"><span class="clip-icon">${icon('clip')}</span><span class="send center push" aria-label="Send">${icon('up')}</span></div>
      </div>
      <div class="tabs" data-id="sections">${[['chat','Agents'],['grid','Artifacts'],['feed','Feed'],['pi','Coding']].map(([k,v])=>`<span><i class="center">${icon(k)}</i>${v}</span>`).join('')}</div>
      <div class="picker-link" data-id="project-menu" hidden><button class="flex" data-id="reopen">${icon('plus')}New project…</button></div>
    </section>
    <div class="layer" data-id="layer">
      <section class="sheet" data-id="mac-sheet" role="dialog" aria-modal="true" aria-label="Mac Folder">
        <div class="handle" aria-hidden="true"></div>
        <header class="sheet-head" data-id="sheet-head">
          <div class="flex"><h1 data-id="title">Mac Folder</h1>
            <button class="tap" data-id="use"><span class="use center">Use Folder</span></button>
            <button class="tap exit" data-id="close" data-label="Close picker" aria-label="Close picker"><span class="close center">${icon('close')}</span></button>
          </div>
          <div class="path" data-id="path" aria-live="polite"></div>
        </header>
        <div class="flex location" data-id="location">
          <nav class="crumbs" data-id="breadcrumbs" aria-label="Folder path"></nav>
          <button class="tap" data-id="new"><span class="new flex">${icon('folder','plus')}New Folder</span></button>
        </div>
        <section class="subfolders" data-id="subfolders" aria-label="Subfolders"></section>
        <footer class="foot" data-id="footer">Use Folder sets where this chat starts. No files are copied or moved.</footer>
      </section>
    </div>
    <div class="layer dialog-mask" data-id="mask" hidden>
      <form class="dialog" role="dialog" aria-modal="true" aria-label="New Folder" data-id="new-dialog">
        <h2 data-id="new-title">New Folder</h2>
        <div class="parent" data-id="parent"></div>
        <input data-id="name" name="folder" aria-label="Folder name" placeholder="Folder name, e.g. my-app" autocomplete="off" spellcheck="false" maxlength="250" required />
        <p data-id="problem" role="alert" class="problem" hidden></p>
        <div class="flex actions"><button class="tap" type="button" data-id="cancel"><span class="action">Cancel</span></button><button class="tap" type="submit" data-id="create-open"><span class="action">Create &amp; Open</span></button></div>
      </form>
    </div>`;
  const tree = new Map();
  const add = (path, names) => tree.set(path, names);
  const repo = 'Code/pi-android', src = repo + '/app/src';
  add('Code', ['AstroPlanning','BubbleKeyboard','mac-studio-infrastructure','obsidian-knowledge-skills','pi-android','pi-launcher','pi-studio-extensions','thought-catalog']);
  add(repo,['app','benchmark','brand','build','design','docs','gradle','knowledge-shell','openspec','pi-remote-daemon','protocol','remote-transport','tools']);
  add(repo+'/app',['build','src']);
  add(src,['androidTest','main','test']);
  add(src+'/androidTest',['assets','kotlin']);
  add(src+'/test',['kotlin','resources']);
  add(src+'/main',['aidl','assets','jniLibs','kotlin','res']);
  add(src+'/main/kotlin',['app']);
  add(src+'/main/kotlin/app',['pi']);
  add(src+'/main/kotlin/app/pi',['bridge','engine','host','runtime','studio','ui']);
  add(src+'/main/kotlin/app/pi/ui',['chat','components','navigation','render','screens','settings','theme']);
  add(src+'/main/res',['drawable','font','mipmap','values','values-en','xml']);
  add(repo+'/design',['boards']);
  add(repo+'/design/boards',['agent-launcher','changes-tab','entry-attachments','new-chat-project','quiet-coding-session-handoffs-on-the-fold-cover','tabs-built']);
  add('Code/pi-studio-extensions',['packages']);
  add('Code/pi-studio-extensions/packages',['pi-design-boards','pi-feed','pi-outbox','pi-routines','pi-sign-off','pi-spaces']);
  add('Code/BubbleKeyboard',['app','docs','tools']);
  add('Code/mac-studio-infrastructure',['docs','scripts']);
  add('Code/obsidian-knowledge-skills',['skills']);
  add('Code/obsidian-knowledge-skills/skills',['cross-linker','daily-update','wiki-dashboard','wiki-history-ingest']);
  add('Code/AstroPlanning',['charts','observations','targets']);
  add('Code/AstroPlanning/observations',['December','January']);
  const dirs = path => tree.get(path) || [];
  const enter = (parent,name) => {
    add(parent,[...dirs(parent), name].sort((a,b)=>a.localeCompare(b)));
    add(parent+'/'+name,[]);
    return parent+'/'+name;
  };
  const absolute = path => '/Users/ryder/'+path;
  let current = state==='code' ? 'Code' : state==='empty' ? enter(src,'demo') : src;
  let target = 'Code';
  function show(path) {
    current = path;
    const pieces = path.split('/'), here = pieces.at(-1), isRoot = pieces.length===1;
    const bar = get('breadcrumbs'), list = get('subfolders');
    get('path').textContent = absolute(path);
    get('use').disabled = isRoot;
    get('use').setAttribute('aria-label', 'Use Folder: '+here);
    bar.replaceChildren(); list.replaceChildren();
    pieces.forEach((piece,i)=>{
      if(i) {const separator = make('span','sep'); separator.innerHTML=icon('right'); bar.append(separator);}
      const last = i===pieces.length-1;
      const crumb = make(last?'span':'button','crumb','crumb-'+i,piece);
      if(last) crumb.setAttribute('aria-current','location');
      else crumb.onclick=()=>show(pieces.slice(0,i+1).join('/'));
      bar.append(crumb);
    });
    if (isRoot) list.append(make('p','notice','choose-child','Open a project folder or create one in Code.'));
    const rows = dirs(path);
    if (rows.length) {
      const header = make('h2','section flex','section-title','Subfolders');
      header.append(make('span','','folder-count',rows.length));
      const card = make('div','rows','folder-rows');
      list.append(header,card);
      rows.forEach(name=>{
        const child = path+'/'+name, n = dirs(child).length;
        const id = encodeURIComponent(name).replace(/%/g,'-');
        const row = make('button','row flex','open-'+id);
        row.dataset.label = 'Open '+name;
        row.innerHTML = `<span class="folder center">${icon('folder')}</span><span class="names"><b class="clip"></b><small></small></span>${icon('right')}`;
        row.querySelector('b').textContent = name;
        row.querySelector('small').textContent = n===0?'No subfolders':n===1?'1 subfolder':n+' subfolders';
        row.onclick = () => show(child);
        card.append(row);
      });
    } else list.append(make('p','notice','empty','No subfolders. Use this folder or create one here.'));
    list.scrollTop = 0;
    function endOfPath() {bar.scrollLeft=bar.scrollWidth;get('path').scrollLeft=get('path').scrollWidth;}
    endOfPath(); document.fonts.ready.then(endOfPath);
  }
  const field = get('name');
  function validate(){
    const value = field.value.trim();
    const invalid = value.startsWith('.') || /[\\/:\u0000-\u001f]/.test(value);
    const taken = dirs(current).some(n=>n.toLowerCase()===value.toLowerCase());
    const message = taken?'There’s already a folder with this name.':invalid?'Enter a single folder name.':'';
    field.setCustomValidity(message);
    get('problem').textContent=message;
    get('problem').hidden=!message;
    get('create-open').disabled=!value || !!message;
  }
  function nameFolder(initial=''){
    get('parent').textContent=absolute(current);
    get('layer').inert=true; get('mask').hidden=false; field.value=initial; validate();
    if(!initial)field.focus();
  }
  function cancel(){get('mask').hidden=true;get('layer').inert=false;field.blur();}
  function close(){get('layer').hidden=true;get('sessions').inert=false;}
  get('cancel').onclick=cancel;
  field.oninput=validate;
  get('new-dialog').onsubmit=e=>{
    e.preventDefault();validate();if(get('create-open').disabled)return;
    const path=enter(current,field.value.trim());cancel();show(path);
  };
  get('new').onclick=()=>nameFolder();
  get('use').onclick=()=>{
    if(current==='Code')return;
    target=current; get('project').textContent=target.split('/').at(-1);
    get('project-pill').setAttribute('aria-label','Start in '+absolute(target));close();
  };
  get('close').onclick=close;
  get('project-pill').onclick=()=>{get('project-menu').hidden=!get('project-menu').hidden;};
  get('reopen').onclick=()=>{get('project-menu').hidden=true;get('sessions').inert=true;get('layer').hidden=false;show(target);};
  get('layer').onclick=e=>{if(e.target===get('layer')) close();};
  get('mask').onclick=e=>{if(e.target===get('mask')) cancel();};
  document.addEventListener('keydown',event=>{
    if(event.key!=='Escape')return;
    if(!get('mask').hidden)cancel();
    else if(get('layer').hidden)get('project-menu').hidden=true;
    else if(current!=='Code')show(current.substring(0,current.lastIndexOf('/')));
    else close();
  });
  show(current);
  if(state==='create')nameFolder('demo');
})();
