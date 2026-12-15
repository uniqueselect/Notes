(() => {
  'use strict';

  const DB_NAME = 'unique-select-notes-263';
  const DB_VERSION = 1;
  const PAGE_SIZE = 6;
  const TONES = ['sage', 'blue', 'amber', 'rose', 'violet', 'plain'];
  const COLORS = { sage:'#48b996', blue:'#599dec', amber:'#e2a94c', rose:'#e87988', violet:'#a28be8', plain:'#5c7286' };
  const $ = (selector, root=document) => root.querySelector(selector);
  const $$ = (selector, root=document) => [...root.querySelectorAll(selector)];
  const NOTE_FILTERS_HTML = $('#filterRow').innerHTML;
  const clone = value => JSON.parse(JSON.stringify(value));
  const uid = () => (crypto.randomUUID ? crypto.randomUUID() : `${Date.now().toString(36)}-${Math.random().toString(36).slice(2)}`);
  const now = () => Date.now();

  let db;
  let state = { notes:[], folders:[], prefs:{ sort:'recent', theme:'DARK' } };
  let view = 'notes';
  let filter = 'all';
  let folderFilter = 'all';
  let folderId = null;
  let page = 0;
  let query = '';
  let editingId = null;
  let editorNote = null;
  let pendingAttachmentKind = 'image';
  let pendingFolderId = null;
  let richSelectionRange = null;
  let toastTimer;
  let sortOrder = ['recent', 'alpha', 'created'];

  function openDb() {
    return new Promise((resolve, reject) => {
      const request = indexedDB.open(DB_NAME, DB_VERSION);
      request.onupgradeneeded = () => request.result.createObjectStore('workspace', { keyPath:'id' });
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error || new Error('Could not open local storage.'));
    });
  }
  function readWorkspace() {
    return new Promise((resolve, reject) => {
      const request = db.transaction('workspace', 'readonly').objectStore('workspace').get('main');
      request.onsuccess = () => resolve(request.result?.value || null);
      request.onerror = () => reject(request.error);
    });
  }
  function writeWorkspace() {
    return new Promise((resolve, reject) => {
      const transaction = db.transaction('workspace', 'readwrite');
      transaction.objectStore('workspace').put({ id:'main', value:state });
      transaction.oncomplete = () => resolve();
      transaction.onerror = () => reject(transaction.error || new Error('Could not save your changes.'));
      transaction.onabort = () => reject(transaction.error || new Error('Saving was cancelled.'));
    });
  }
  async function persist(message) {
    try {
      await writeWorkspace();
      updateOverview();
      render();
      if (message) showToast(message);
    } catch (error) { showToast(error.message || 'Could not save changes.'); }
  }
  const escapeHtml = value => String(value ?? '').replace(/[&<>"']/g, char => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[char]));

  function sanitizeHtml(input) {
    const parsed = new DOMParser().parseFromString(`<body>${String(input || '')}</body>`, 'text/html');
    const allowed = new Set(['P','BR','DIV','SPAN','B','STRONG','I','EM','U','S','STRIKE','UL','OL','LI','H1','H2','H3','BLOCKQUOTE','A','IMG']);
    const walk = node => {
      [...node.childNodes].forEach(child => {
        if (child.nodeType === Node.ELEMENT_NODE) {
          const tag = child.tagName;
          if (!allowed.has(tag)) {
            if (['SCRIPT','STYLE','IFRAME','OBJECT','EMBED','FORM','VIDEO','AUDIO'].includes(tag)) child.remove();
            else { child.replaceWith(...child.childNodes); walk(node); }
            return;
          }
          [...child.attributes].forEach(attr => {
            const name = attr.name.toLowerCase();
            if (name === 'data-asset-id' && (tag === 'IMG' || tag === 'A')) return;
            if (name === 'alt' && tag === 'IMG') return;
            if (name === 'href' && tag === 'A' && /^(https?:|mailto:)/i.test(attr.value)) return;
            if (name === 'style' && /^(P|DIV|SPAN|H1|H2|H3|BLOCKQUOTE)$/.test(tag)) {
              const safe = attr.value.split(';').map(bit => bit.trim()).filter(bit => /^(text-align|font-weight|font-style|text-decoration):\s*(left|right|center|justify|bold|normal|italic|underline|line-through)$/i.test(bit));
              if (safe.length) { child.setAttribute('style', safe.join(';')); return; }
            }
            child.removeAttribute(attr.name);
          });
          if (tag === 'IMG' && !child.dataset.assetId) child.remove();
          else if (tag === 'A' && child.dataset.assetId) child.removeAttribute('href');
          else if (tag === 'A' && child.hasAttribute('href')) child.setAttribute('rel', 'noopener noreferrer');
          walk(child);
        } else if (child.nodeType !== Node.TEXT_NODE) child.remove();
      });
    };
    walk(parsed.body);
    return parsed.body.innerHTML;
  }
  function plainText(html) {
    const temp = document.createElement('div');
    temp.innerHTML = sanitizeHtml(html);
    return (temp.innerText || temp.textContent || '').replace(/\s+/g, ' ').trim();
  }
  function formatDate(timestamp) {
    if (!timestamp) return 'Just now';
    const date = new Date(timestamp);
    const today = new Date();
    if (date.toDateString() === today.toDateString()) return date.toLocaleTimeString([], {hour:'numeric',minute:'2-digit'});
    return date.toLocaleDateString([], {month:'short',day:'numeric'});
  }
  function timeLeftLabel(expiresAt) {
    const left=Math.max(0,expiresAt-now());
    if(left<60*60*1000)return `${Math.max(1,Math.ceil(left/60000))}m`;
    if(left<24*60*60*1000)return `${Math.ceil(left/3600000)}h`;
    return `${Math.ceil(left/86400000)}d`;
  }
  async function processExpiredItems() {
    let changed=false;
    [...state.notes,...state.folders].forEach(item=>{
      if(!item.expiresAt||item.expiresAt>now()||item.trashedAt)return;
      if(item.expireAction==='hide')item.hidden=true;
      else if(item.expireAction==='delete')item.trashedAt=now();
      else item.archived=true;
      item.expiresAt=null;item.updatedAt=now();changed=true;
    });
    if(changed){await writeWorkspace();updateOverview();render();showToast('A timer finished and the item was moved.');}
  }
  function currentFolder(id) { return state.folders.find(folder => folder.id === id); }
  function activeNotes() { return state.notes.filter(note => !note.trashedAt && !note.archived && !note.hidden); }
  function showToast(message) {
    const element = $('#toast');
    element.textContent = message;
    element.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => element.classList.remove('show'), 2100);
  }
  function updateOverview() {
    const notes = state.notes.filter(note => !note.trashedAt && !note.archived && !note.hidden);
    $('#statNotes').textContent = String(notes.length);
    $('#statFolders').textContent = String(state.folders.filter(folder => !folder.trashedAt && !folder.archived && !folder.hidden).length);
    $('#statPinned').textContent = String(notes.filter(note => note.pinned).length);
    syncNotesFilterCounts();
    const date = new Date();
    $('#overviewDate').innerHTML = `${date.toLocaleDateString([], {weekday:'short',month:'short',day:'numeric'})}<br>Saved on this device.`;
  }
  function syncNotesFilterCounts() {
    if(!$('#countAll'))return;
    const notes=state.notes.filter(note=>!note.trashedAt&&!note.archived&&!note.hidden);
    $('#countAll').textContent=String(notes.length);
    $('#countPinned').textContent=String(notes.filter(note=>note.pinned).length);
    $('#countHidden').textContent=String(state.notes.filter(note=>note.hidden&&!note.trashedAt).length);
    $('#countArchived').textContent=String(state.notes.filter(note=>note.archived&&!note.trashedAt).length);
    $('#countTrash').textContent=String(state.notes.filter(note=>!!note.trashedAt).length);
  }

  function render() {
    const shell = $('.app-shell');
    shell.dataset.view = view;
    $$('.segment').forEach(button => button.classList.toggle('active', button.dataset.view === view));
    $('#toolbar').classList.toggle('hidden', view === 'more');
    $('#filterRow').classList.toggle('hidden', view === 'more');
    if(view==='notes') {
      if($('#filterRow').dataset.mode!=='notes'){$('#filterRow').innerHTML=NOTE_FILTERS_HTML;$('#filterRow').dataset.mode='notes';}
      syncNotesFilterCounts();
    } else if(view==='folders') {
      if($('#filterRow').dataset.mode!=='folders'){$('#filterRow').innerHTML='<button class="filter-chip" data-folder-filter="all">All</button><button class="filter-chip" data-folder-filter="pinned">Pinned</button><button class="filter-chip" data-folder-filter="hidden">Hidden</button><button class="filter-chip" data-folder-filter="archived">Archive</button><button class="filter-chip" data-folder-filter="trash">Trash</button>';$('#filterRow').dataset.mode='folders';}
      $$('[data-folder-filter]').forEach(button=>button.classList.toggle('active',button.dataset.folderFilter===folderFilter));
    }
    $('#sortButton').classList.toggle('hidden', view === 'more');
    $('#newFolder').classList.toggle('hidden', view === 'more');
    $('#newNote').classList.toggle('hidden', view === 'more');
    $('#searchInput').placeholder = view === 'folders' ? 'Search folders' : 'Search notes';
    $('#searchInput').value = query;
    $('#clearSearch').classList.toggle('hidden', !query);
    if(view==='notes')$$('.filter-chip').forEach(button => button.classList.toggle('active', button.dataset.filter === filter));
    $('#sortLabel').textContent = ({recent:'Recent',alpha:'A–Z',created:'Oldest'})[state.prefs.sort || 'recent'];
    if (view === 'notes') renderNotes();
    else if (view === 'folders') renderFolders();
    else renderMore();
  }

  function renderNotes() {
    const selected = currentFolder(folderId);
    const heading = selected ? escapeHtml(selected.name) : ({all:'All notes',pinned:'Pinned notes',hidden:'Hidden notes',archived:'Archive',trash:'Trash'})[filter];
    const countLabel = folderId ? 'Folder view' : 'Your notebook';
    const scope = state.notes.filter(note => {
      if (folderId && note.folderId !== folderId) return false;
      if (filter === 'trash') return !!note.trashedAt;
      if (note.trashedAt) return false;
      if (filter === 'archived') return !!note.archived;
      if (filter === 'hidden') return !!note.hidden && !note.archived;
      if (note.archived || note.hidden) return false;
      return filter !== 'pinned' || !!note.pinned;
    });
    let items = scope.filter(note => {
      if (!query) return true;
      const folder = currentFolder(note.folderId);
      return `${note.title} ${plainText(note.content)} ${folder?.name || ''}`.toLowerCase().includes(query.toLowerCase());
    });
    items.sort((a,b) => {
      if (filter === 'all' && !folderId && !!a.pinned !== !!b.pinned) return a.pinned ? -1 : 1;
      if (state.prefs.sort === 'alpha') return (a.title || '').localeCompare(b.title || '');
      if (state.prefs.sort === 'created') return (a.createdAt || 0) - (b.createdAt || 0);
      return (b.updatedAt || 0) - (a.updatedAt || 0);
    });
    const pages = Math.max(1, Math.ceil(items.length / PAGE_SIZE));
    page = Math.min(page, pages - 1);
    const pageItems = items.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE);
    const area = $('#contentArea');
    area.innerHTML = `<div class="content-heading"><div>${selected ? `<button class="text-button folder-back" id="folderBack">‹ All folders</button>` : ''}<h2>${heading}</h2><p>${selected ? `${countLabel} · ${items.length} ${items.length === 1 ? 'note' : 'notes'}` : `${countLabel} · ${items.length} ${items.length === 1 ? 'note' : 'notes'}`}</p></div><span class="result-total">${items.length ? `${page * PAGE_SIZE + 1}–${Math.min((page+1)*PAGE_SIZE,items.length)} of ${items.length}` : ''}</span></div>`;
    if (pageItems.length) {
      const grid = document.createElement('div');
      grid.className = 'note-grid';
      grid.innerHTML = pageItems.map(noteCard).join('');
      area.appendChild(grid);
    } else {
      const empty = document.createElement('div');
      empty.className = 'empty-state';
      const isTrash = filter === 'trash';
      empty.innerHTML = `<div class="empty-icon">${isTrash?'⌫':filter==='pinned'?'☆':'✳'}</div><h3>${query?'No matching notes':isTrash?'Trash is clear':filter==='pinned'?'Nothing pinned yet':filter==='hidden'?'No hidden notes':'A fresh page'}</h3><p>${query?'Try a different search.':isTrash?'Deleted notes you move here will stay until you remove them permanently.':filter==='pinned'?'Pin a note to keep the important things close.':'Create a note and it will appear here, ready when you need it.'}</p>${filter==='all'&&!selected?'<button id="emptyCreate">Create a note</button>':''}`;
      area.appendChild(empty);
    }
    renderPager(items.length, pages);
    $('#pagePrev').disabled = page <= 0;
    $('#pageNext').disabled = page >= pages - 1;
    $('#folderBack')?.addEventListener('click', () => { folderId = null; view = 'folders'; page=0; render(); });
    $('#emptyCreate')?.addEventListener('click', () => openEditor());
  }
  function noteCard(note) {
    const folder = currentFolder(note.folderId);
    const badges = [note.pinned ? '<span class="badge pin">☆ PINNED</span>' : '',folder ? `<span class="badge folder">▣ ${escapeHtml(folder.name)}</span>` : '',note.trashedAt ? '<span class="badge">TRASH</span>' : note.hidden ? '<span class="badge">HIDDEN</span>' : note.archived ? '<span class="badge">ARCHIVE</span>' : ''].join('');
    const tone = TONES.includes(note.tone) ? note.tone : 'plain';
    const image = (note.assets || []).find(asset => asset.kind === 'image');
    const preview = plainText(note.content) || ((note.assets || []).some(asset => asset.kind === 'file') ? 'File attached' : 'Tap to add a few words…');
    const imageHtml = image?.path ? `<img class="card-image" src="${attachmentUrl(image)}" alt="">` : '';
    const footer = note.expiresAt ? `◷ ${timeLeftLabel(note.expiresAt)}` : (note.assets||[]).length ? `↥ ${(note.assets||[]).length} file${note.assets.length===1?'':'s'}` : '';
    return `<article class="note-card" data-note-id="${escapeHtml(note.id)}" data-tone="${tone}" style="--accent:${COLORS[tone] || COLORS.plain}"><div class="card-top"><div class="card-badges">${badges}</div><button class="card-menu" data-note-menu="${escapeHtml(note.id)}" aria-label="Note actions">⋮</button></div><h3>${escapeHtml(note.title || 'Untitled note')}</h3>${imageHtml}<div class="note-preview">${escapeHtml(preview)}</div><div class="card-bottom"><span>${escapeHtml(formatDate(note.updatedAt))}</span><span>${footer}</span></div></article>`;
  }
  function renderFolders() {
    const folders = state.folders.filter(folder => {
      if(folderFilter==='trash') { if(!folder.trashedAt)return false; }
      else {
        if(folder.trashedAt)return false;
        if(folderFilter==='hidden'&&(!folder.hidden||folder.archived))return false;
        if(folderFilter==='archived'&&!folder.archived)return false;
        if(folderFilter==='all'&&(folder.hidden||folder.archived))return false;
        if(folderFilter==='pinned'&&(folder.hidden||folder.archived||!folder.pinned))return false;
      }
      if (!query) return true;
      return `${folder.name} ${folder.description || ''}`.toLowerCase().includes(query.toLowerCase());
    }).sort((a,b) => (b.updatedAt || b.createdAt || 0) - (a.updatedAt || a.createdAt || 0));
    const pages = Math.max(1, Math.ceil(folders.length / PAGE_SIZE));
    page = Math.min(page, pages - 1);
    const shown = folders.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE);
    const area = $('#contentArea');
    area.innerHTML = `<div class="content-heading"><div><h2>Folders</h2><p>Keep related notes together · ${folders.length} total</p></div><span class="result-total">${folders.length ? `${page*PAGE_SIZE+1}–${Math.min((page+1)*PAGE_SIZE,folders.length)} of ${folders.length}` : ''}</span></div>`;
    if (shown.length) {
      const grid = document.createElement('div'); grid.className='folder-grid';
      grid.innerHTML = shown.map(folder => {
        const notes = activeNotes().filter(note => note.folderId === folder.id).length;
        const pinned = state.notes.filter(note => note.folderId === folder.id && note.pinned && !note.trashedAt).length;
        const cover = folder.cover?.path ? `<img class="folder-cover" src="${attachmentUrl(folder.cover)}" alt="">` : '<div class="folder-symbol">▣</div>';
        const fileCount=(folder.attachments||[]).length;
        const lastInfo=folder.expiresAt?`◷ ${timeLeftLabel(folder.expiresAt)}`:`${fileCount} file${fileCount===1?'':'s'}`;
        return `<article class="folder-card" data-folder-id="${escapeHtml(folder.id)}">${cover}<div class="card-top"><div class="card-badges">${folder.pinned?'<span class="badge pin">PINNED</span>':''}</div><button class="card-menu" data-folder-menu="${escapeHtml(folder.id)}" aria-label="Folder actions">⋮</button></div><h3>${escapeHtml(folder.name || 'Untitled folder')}</h3><p>${notes} ${notes===1?'note':'notes'}${pinned?` · ${pinned} pinned`:''}</p><div class="card-bottom"><span>Updated ${escapeHtml(formatDate(folder.updatedAt || folder.createdAt))}</span><span>${lastInfo}</span></div></article>`;
      }).join('');
      area.appendChild(grid);
    } else {
      const empty=document.createElement('div'); empty.className='empty-state';
      empty.innerHTML=`<div class="empty-icon">▣</div><h3>${query?'No matching folders':'Make room for a new idea'}</h3><p>${query?'Try a different search.':'Create a folder to group related notes and keep your workspace tidy.'}</p><button id="emptyFolder">Create a folder</button>`;
      area.appendChild(empty); $('#emptyFolder').addEventListener('click',()=>openFolderForm());
    }
    renderPager(folders.length,pages);
  }
  function renderMore() {
    const area=$('#contentArea');
    const trashed=state.notes.filter(note=>note.trashedAt).length + state.folders.filter(folder=>folder.trashedAt).length;
    const attachmentCount=state.notes.reduce((sum,note)=>sum+(note.assets||[]).length,0)+state.folders.reduce((sum,folder)=>sum+(folder.attachments||[]).length+(folder.cover?1:0),0);
    area.innerHTML='<div class="content-heading"><div><h2>Workspace</h2><p>Tools and preferences for your notes</p></div></div>';
    const grid=document.createElement('div');grid.className='more-grid';
    const cards=[
      ['backup','⇧','Create backup','Save a portable copy of your workspace','JSON file'],
      ['restore','↧','Restore backup','Bring notes back from a saved file','Choose file'],
      ['settings','⚙','Preferences','Theme and workspace options',state.prefs.theme==='LIGHT'?'Light theme':'Dark theme'],
      ['trash','⌫','Recently deleted',`${trashed} ${trashed===1?'item':'items'} in trash`,'Review items'],
      ['storage','▧','Attachments',`${attachmentCount} attached ${attachmentCount===1?'file':'files'}`,'Stored on device'],
      ['about','✳','About Notes','A private, offline-first notebook','Version 2.6.3']
    ];
    grid.innerHTML=cards.map(([action,icon,title,copy,value])=>`<button class="more-card" data-more="${action}"><div><div class="more-icon">${icon}</div><h3>${title}</h3><p>${copy}</p></div><span class="value">${value}</span></button>`).join('');
    area.appendChild(grid);
    renderPager(0,1);
  }
  function renderPager(total, pages) {
    const dots = Math.min(pages, 7);
    $('#pageTrack').innerHTML = Array.from({length:dots},(_,index)=>`<i class="page-dot ${index===page?'active':''}"></i>`).join('');
    $('#pageLabel').textContent = `${page+1} / ${pages}`;
    $('#pager').classList.toggle('hidden', view==='more' || total<=PAGE_SIZE);
  }
  function attachmentUrl(asset) {
    if (!asset?.path || !window.NativeNotes?.attachmentUrl) return '';
    return NativeNotes.attachmentUrl(asset.path, asset.mimeType || 'application/octet-stream');
  }

  function openTimerDialog(item,kind) {
    const expiresAt=item.expiresAt||null;
    const activeAction=item.expireAction||'archive';
    const localValue=expiresAt?new Date(expiresAt-new Date(expiresAt).getTimezoneOffset()*60000).toISOString().slice(0,16):'';
    showDialog({icon:'◷',eyebrow:'TIMER',title:kind==='folder'?'Folder timer':'Note timer',body:`<p class="dialog-copy">Choose when this item should expire and where it should go.</p><select class="dialog-select" id="timerPreset"><option value="none">No timer</option><option value="1h">In 1 hour</option><option value="6h">In 6 hours</option><option value="1d">In 1 day</option><option value="1w">In 1 week</option><option value="custom">Choose a time</option></select><input class="dialog-input ${expiresAt?'':'hidden'}" id="timerCustom" type="datetime-local" value="${localValue}"><select class="dialog-select" id="timerAction"><option value="archive">Move to archive</option><option value="hide">Hide item</option><option value="delete">Move to trash</option></select>`,actions:[{label:'Cancel',onClick:closeDialog},{label:'Clear timer',onClick:async()=>{item.expiresAt=null;item.expireAction='archive';if(kind==='folder'){item.updatedAt=now();await writeWorkspace();render();}else updateEditorTimer();closeDialog();showToast('Timer cleared.');}},{label:'Set timer',primary:true,onClick:async()=>{
      const preset=$('#timerPreset').value;
      let timestamp=null;
      if(preset==='1h')timestamp=now()+3600000;
      if(preset==='6h')timestamp=now()+21600000;
      if(preset==='1d')timestamp=now()+86400000;
      if(preset==='1w')timestamp=now()+604800000;
      if(preset==='custom')timestamp=new Date($('#timerCustom').value).getTime();
      if(timestamp!==null&&(!Number.isFinite(timestamp)||timestamp<=now())){showToast('Choose a future time.');return;}
      item.expiresAt=timestamp;item.expireAction=$('#timerAction').value;
      if(kind==='folder'){item.updatedAt=now();await writeWorkspace();render();}else updateEditorTimer();
      closeDialog();showToast(timestamp?'Timer set.':'Timer cleared.');
    }}]});
    $('#timerAction').value=activeAction;
    $('#timerPreset').value=expiresAt?'custom':'none';
    $('#timerPreset').addEventListener('change',()=>$('#timerCustom').classList.toggle('hidden',$('#timerPreset').value!=='custom'));
  }
  function updateEditorTimer() {
    const button=$('#editorTimer');
    if(!button||!editorNote)return;
    button.classList.toggle('active',!!editorNote.expiresAt);
    button.textContent=editorNote.expiresAt?`◷ ${timeLeftLabel(editorNote.expiresAt)}`:'◷ Timer';
  }
  function promptForLink() {
    const selection=window.getSelection();
    richSelectionRange=selection?.rangeCount?selection.getRangeAt(0).cloneRange():null;
    showDialog({icon:'↗',eyebrow:'RICH TEXT',title:'Insert a link',body:'<input class="dialog-input" id="linkUrl" type="url" placeholder="https://example.com" autocomplete="url">',actions:[{label:'Cancel',onClick:closeDialog},{label:'Insert link',primary:true,onClick:()=>{
      let url=$('#linkUrl').value.trim();if(!url){showToast('Enter a link address.');return;}
      if(!/^[a-z][a-z0-9+.-]*:/i.test(url))url=`https://${url}`;
      if(!/^(https?:|mailto:)/i.test(url)){showToast('Use an HTTP, HTTPS, or email link.');return;}
      closeDialog();const editor=$('#noteContent');editor.focus();
      if(richSelectionRange){const current=window.getSelection();current.removeAllRanges();current.addRange(richSelectionRange);document.execCommand('createLink',false,url);}
      else document.execCommand('insertHTML',false,`<a href="${escapeHtml(url)}">${escapeHtml(url)}</a>`);
      richSelectionRange=null;
    }}]});
    setTimeout(()=>$('#linkUrl')?.focus(),80);
  }

  function openEditor(note=null) {
    editingId = note?.id || null;
    editorNote = note ? clone(note) : { id:uid(), title:'', content:'', createdAt:now(), updatedAt:now(), folderId:folderId || '', pinned:false, archived:false, hidden:false, trashedAt:null, expiresAt:null, expireAction:'archive', tone:'plain', assets:[] };
    editorNote.assets ||= [];
    $('#editorHeading').textContent = note ? 'Edit note' : 'New note';
    $('#noteTitle').value = editorNote.title || '';
    $('#editorFolder').innerHTML = '<option value="">No folder</option>' + state.folders.filter(folder=>!folder.archived&&!folder.hidden&&!folder.trashedAt).map(folder=>`<option value="${escapeHtml(folder.id)}">${escapeHtml(folder.name)}</option>`).join('');
    $('#editorFolder').value = editorNote.folderId || '';
    $('#editorPin').classList.toggle('active',!!editorNote.pinned);
    $('#editorPin').textContent = editorNote.pinned ? '★ Pinned' : '☆ Pin';
    $('#editorColor').style.color = COLORS[editorNote.tone] || COLORS.plain;
    updateEditorTimer();
    $('#noteContent').innerHTML = hydrateContent(editorNote.content || '', editorNote.assets);
    $('#editorScrim').classList.remove('hidden');
    setTimeout(()=>$('#noteTitle').focus(),100);
  }
  function hydrateContent(content, assets) {
    const safe=sanitizeHtml(content);
    const holder=document.createElement('div');holder.innerHTML=safe;
    holder.querySelectorAll('[data-asset-id]').forEach(element=>{
      const asset=assets.find(item=>item.id===element.dataset.assetId);
      if (!asset?.path) { element.remove(); return; }
      if (element.tagName==='IMG') { element.src=attachmentUrl(asset); element.alt=element.alt||asset.name||'Image'; }
      else element.textContent=`↧ ${asset.name||'Open attachment'}`;
    });
    return holder.innerHTML;
  }
  function dehydrateContent(content) {
    const holder=document.createElement('div');holder.innerHTML=sanitizeHtml(content);
    holder.querySelectorAll('img').forEach(image=>image.removeAttribute('src'));
    holder.querySelectorAll('a[data-asset-id]').forEach(anchor=>anchor.removeAttribute('href'));
    return sanitizeHtml(holder.innerHTML);
  }
  async function saveEditor() {
    const title=$('#noteTitle').value.trim();
    const content=dehydrateContent($('#noteContent').innerHTML);
    const previous=state.notes.find(note=>note.id===editingId);
    const note={...editorNote,title,content,folderId:$('#editorFolder').value||null,pinned:$('#editorPin').classList.contains('active'),updatedAt:now(),createdAt:previous?.createdAt||editorNote.createdAt||now(),assets:editorNote.assets||[]};
    if (!note.title && !plainText(note.content) && !note.assets.length) { showToast('Add a title, some words, or an attachment first.'); return; }
    const index=state.notes.findIndex(item=>item.id===note.id);
    if(index>=0)state.notes[index]=note;else state.notes.unshift(note);
    await writeWorkspace();
    $('#editorScrim').classList.add('hidden');
    editingId=null;editorNote=null;updateOverview();render();showToast(previous?'Note updated.':'Note saved on this device.');
  }
  function closeEditor() { $('#editorScrim').classList.add('hidden');editingId=null;editorNote=null; }

  function openFolderForm(folder=null) {
    const isEdit=!!folder;
    const coverControls=folder?`<div class="cover-controls">${folder.cover?.path?`<img class="dialog-cover-preview" src="${attachmentUrl(folder.cover)}" alt="Folder cover">`:''}<button class="dialog-input cover-button" id="chooseFolderCover">${folder.cover?.path?'Replace cover':'Add cover image'}</button>${folder.cover?.path?'<button class="dialog-input cover-button" id="removeFolderCover">Remove cover</button>':''}</div>`:'';
    showDialog({icon:'▣',eyebrow:'FOLDER DETAILS',title:isEdit?'Edit folder':'New folder',body:`<input class="dialog-input" id="folderNameInput" maxlength="80" placeholder="Folder name" value="${escapeHtml(folder?.name||'')}"><input class="dialog-input" id="folderDescriptionInput" maxlength="120" placeholder="Short description (optional)" value="${escapeHtml(folder?.description||'')}">${coverControls}`,actions:[{label:'Cancel',onClick:closeDialog},{label:isEdit?'Save folder':'Create folder',primary:true,onClick:async()=>{
      const name=$('#folderNameInput').value.trim();if(!name){showToast('Give your folder a name.');return;}
      const item=folder||{id:uid(),createdAt:now(),pinned:false,hidden:false,archived:false,trashedAt:null,expiresAt:null,expireAction:'archive',attachments:[]};
      item.name=name;item.description=$('#folderDescriptionInput').value.trim();item.updatedAt=now();
      if(!folder)state.folders.unshift(item);
      await writeWorkspace();closeDialog();view='folders';filter='all';folderId=null;page=0;updateOverview();render();showToast(isEdit?'Folder updated.':'Folder created.');
    }}]});
    $('#chooseFolderCover')?.addEventListener('click',()=>{folder.name=$('#folderNameInput').value.trim()||folder.name;folder.description=$('#folderDescriptionInput').value.trim();pendingFolderId=folder.id;pendingAttachmentKind='cover';closeDialog();NativeNotes?.chooseAttachment('cover');});
    $('#removeFolderCover')?.addEventListener('click',async()=>{folder.cover=null;folder.updatedAt=now();await writeWorkspace();openFolderForm(folder);showToast('Folder cover removed.');});
    setTimeout(()=>$('#folderNameInput')?.focus(),80);
  }
  function showDialog({icon='✳',eyebrow='WORKSPACE',title='',body='',actions=[]}) {
    $('#dialogIcon').textContent=icon;$('#dialogEyebrow').textContent=eyebrow;$('#dialogTitle').textContent=title;$('#dialogBody').innerHTML=body;$('#dialogActions').innerHTML='';
    actions.forEach(action=>{const button=document.createElement('button');button.textContent=action.label;button.className=[action.primary?'primary':'',action.danger?'danger':''].filter(Boolean).join(' ');button.addEventListener('click',action.onClick);$('#dialogActions').appendChild(button);});
    $('#dialogScrim').classList.remove('hidden');
  }
  function closeDialog() { $('#dialogScrim').classList.add('hidden'); }
  function openNoteActions(id) {
    const note=state.notes.find(item=>item.id===id);if(!note)return;
    const inTrash=!!note.trashedAt;
    const options=inTrash?[
      ['restore','↶ Restore','primary'],['delete','Delete forever','danger']
    ]:note.archived?[
      ['restore','↶ Restore note','primary'],['move','Move to folder',''],['timer','Set timer',''],['delete','Move to trash','danger']
    ]:note.hidden?[
      ['unhide','Show note','primary'],['pin','Pin / unpin',''],['timer','Set timer',''],['archive','Archive',''],['delete','Move to trash','danger']
    ]:[
      ['edit','Edit note','primary'],['pin',note.pinned?'Unpin note':'Pin note',''],['move','Move to folder',''],['timer','Set timer',''],['hide','Hide note',''],['archive','Archive note',''],['delete','Move to trash','danger'],['share','Share note','']
    ];
    showDialog({icon:'⋮',eyebrow:'NOTE ACTIONS',title:note.title||'Untitled note',body:`<div class="action-list">${options.map(([action,label,kind])=>`<button class="${kind}" data-note-action="${action}">${label}</button>`).join('')}</div>`,actions:[{label:'Done',onClick:closeDialog}]});
    $$('[data-note-action]').forEach(button=>button.addEventListener('click',async()=>{
      const action=button.dataset.noteAction;
      if(action==='edit'){closeDialog();openEditor(note);return;}
      if(action==='share'){closeDialog();NativeNotes?.shareNote(note.title||'Notes',plainText(note.content));return;}
      if(action==='move'){moveNote(note);return;}
      if(action==='timer'){closeDialog();openTimerDialog(note,'note');return;}
      if(action==='pin')note.pinned=!note.pinned;
      if(action==='hide')note.hidden=true;
      if(action==='unhide')note.hidden=false;
      if(action==='archive')note.archived=true;
      if(action==='restore'){note.trashedAt=null;note.archived=false;note.hidden=false;}
      if(action==='delete'){if(inTrash){state.notes=state.notes.filter(item=>item.id!==id);}else note.trashedAt=now();}
      note.updatedAt=now();await writeWorkspace();closeDialog();updateOverview();render();showToast(action==='delete'?(inTrash?'Note removed permanently.':'Moved to trash.'):'Note updated.');
    }));
  }
  function moveNote(note) {
    const options='<option value="">No folder</option>'+state.folders.filter(folder=>!folder.archived&&!folder.hidden&&!folder.trashedAt).map(folder=>`<option value="${escapeHtml(folder.id)}" ${folder.id===note.folderId?'selected':''}>${escapeHtml(folder.name)}</option>`).join('');
    $('#dialogTitle').textContent='Move note';$('#dialogIcon').textContent='▣';$('#dialogEyebrow').textContent='ORGANIZE';
    $('#dialogBody').innerHTML=`<select class="dialog-select" id="moveFolderSelect">${options}</select>`;
    $('#dialogActions').innerHTML='';
    const cancel=document.createElement('button');cancel.textContent='Cancel';cancel.onclick=closeDialog;
    const move=document.createElement('button');move.textContent='Move note';move.className='primary';move.onclick=async()=>{note.folderId=$('#moveFolderSelect').value||null;note.updatedAt=now();await writeWorkspace();closeDialog();render();showToast('Note moved.');};
    $('#dialogActions').append(cancel,move);
  }
  function openFolderActions(id) {
    const folder=state.folders.find(item=>item.id===id);if(!folder)return;
    const inTrash=!!folder.trashedAt;
    const options=inTrash?[['restore','Restore folder','primary'],['delete','Delete forever','danger']]:folder.archived?[['restore','Restore folder','primary'],['files','Manage files',''],['timer','Set timer',''],['delete','Move to trash','danger']]:folder.hidden?[['unhide','Show folder','primary'],['edit','Rename folder',''],['files','Manage files',''],['timer','Set timer',''],['archive','Archive folder',''],['delete','Move to trash','danger']]:[['open','Open folder','primary'],['edit','Edit folder',''],['files','Manage files',''],['attach','Attach file',''],['timer','Set timer',''],['pin',folder.pinned?'Unpin folder':'Pin folder',''],['hide','Hide folder',''],['archive','Archive folder',''],['delete','Move to trash','danger']];
    showDialog({icon:'▣',eyebrow:'FOLDER ACTIONS',title:folder.name||'Untitled folder',body:`<div class="action-list">${options.map(([action,label,kind])=>`<button class="${kind}" data-folder-action="${action}">${label}</button>`).join('')}</div>`,actions:[{label:'Done',onClick:closeDialog}]});
    $$('[data-folder-action]').forEach(button=>button.addEventListener('click',async()=>{
      const action=button.dataset.folderAction;
      if(action==='edit'){closeDialog();openFolderForm(folder);return;}
      if(action==='open'){closeDialog();folderId=folder.id;view='notes';filter='all';query='';page=0;render();return;}
      if(action==='files'){closeDialog();openFolderFiles(folder);return;}
      if(action==='attach'){closeDialog();attachFolderFile(folder);return;}
      if(action==='timer'){closeDialog();openTimerDialog(folder,'folder');return;}
      if(action==='pin')folder.pinned=!folder.pinned;
      if(action==='hide')folder.hidden=true;
      if(action==='unhide')folder.hidden=false;
      if(action==='archive')folder.archived=true;
      if(action==='restore'){folder.trashedAt=null;folder.archived=false;folder.hidden=false;}
      if(action==='delete'){if(inTrash){state.folders=state.folders.filter(item=>item.id!==id);state.notes.forEach(note=>{if(note.folderId===id)note.folderId=null;});}else folder.trashedAt=now();}
      folder.updatedAt=now();await writeWorkspace();closeDialog();updateOverview();render();showToast(action==='delete'?(inTrash?'Folder removed permanently.':'Folder moved to trash.'):'Folder updated.');
    }));
  }
  function attachFolderFile(folder) {
    pendingAttachmentKind='folder-file';pendingFolderId=folder.id;NativeNotes?.chooseAttachment('folder-file');
  }
  function openFolderFiles(folder) {
    const files=folder.attachments||[];
    const rows=files.length?files.map(file=>`<div class="trash-folder-row"><span>↧ ${escapeHtml(file.name||'Attachment')}</span><div><button data-share-folder-file="${escapeHtml(file.id)}">Share</button><button data-open-folder-file="${escapeHtml(file.id)}">Open</button><button data-remove-folder-file="${escapeHtml(file.id)}">Remove</button></div></div>`).join(''):'<p class="dialog-copy">There are no files in this folder.</p>';
    showDialog({icon:'↥',eyebrow:'FOLDER FILES',title:folder.name,body:`<div class="trash-folder-list">${rows}</div>`,actions:[{label:'Add file',primary:true,onClick:()=>{closeDialog();attachFolderFile(folder);}},{label:'Done',onClick:closeDialog}]});
    $$('[data-share-folder-file],[data-open-folder-file],[data-remove-folder-file]').forEach(button=>button.addEventListener('click',async()=>{
      const file=files.find(item=>item.id===button.dataset.shareFolderFile||item.id===button.dataset.openFolderFile||item.id===button.dataset.removeFolderFile);if(!file)return;
      if(button.dataset.shareFolderFile){NativeNotes?.shareAttachment(file.path,file.mimeType||'application/octet-stream',file.name||'Attachment');return;}
      if(button.dataset.openFolderFile){NativeNotes?.openAttachment(file.path,file.mimeType||'application/octet-stream');return;}
      folder.attachments=files.filter(item=>item.id!==file.id);folder.updatedAt=now();await writeWorkspace();openFolderFiles(folder);showToast('File removed from folder.');
    }));
  }

  function openPreferences() {
    showDialog({icon:'⚙',eyebrow:'PREFERENCES',title:'Make it yours',body:`<p class="dialog-copy">Choose how your workspace looks. Notes stay stored on this device.</p><select class="dialog-select" id="themeSelect"><option value="DARK">Dark workspace</option><option value="LIGHT">Light workspace</option></select><p class="dialog-copy">Main dashboard uses fixed pages so everything stays easy to scan without swiping through the note list.</p>`,actions:[{label:'Done',onClick:async()=>{state.prefs.theme=$('#themeSelect').value;NativeNotes?.setTheme(state.prefs.theme);await writeWorkspace();applyTheme();closeDialog();render();}}]});
    $('#themeSelect').value=state.prefs.theme||'DARK';
  }
  function applyTheme() { document.body.dataset.theme=state.prefs.theme==='LIGHT'?'light':'dark'; }
  function openTrashNotes() {
    view='notes';filter='trash';folderId=null;query='';page=0;closeDialog();render();
  }
  function openTrashFolders() {
    const items=state.folders.filter(folder=>folder.trashedAt);
    const list=items.length?items.map(folder=>`<div class="trash-folder-row"><span>${escapeHtml(folder.name||'Untitled folder')}</span><div><button data-restore-folder="${escapeHtml(folder.id)}">Restore</button><button data-delete-folder="${escapeHtml(folder.id)}">Delete</button></div></div>`).join(''):'<p class="dialog-copy">No folders in trash.</p>';
    showDialog({icon:'⌫',eyebrow:'RECENTLY DELETED',title:'Deleted folders',body:`<div class="trash-folder-list">${list}</div>`,actions:[{label:'Done',primary:true,onClick:closeDialog}]});
    $$('[data-restore-folder]').forEach(button=>button.addEventListener('click',async()=>{const folder=state.folders.find(item=>item.id===button.dataset.restoreFolder);if(folder){folder.trashedAt=null;folder.archived=false;folder.hidden=false;folder.updatedAt=now();await writeWorkspace();openTrashFolders();updateOverview();showToast('Folder restored.');}}));
    $$('[data-delete-folder]').forEach(button=>button.addEventListener('click',async()=>{const id=button.dataset.deleteFolder;state.folders=state.folders.filter(folder=>folder.id!==id);state.notes.forEach(note=>{if(note.folderId===id)note.folderId=null;});await writeWorkspace();openTrashFolders();updateOverview();showToast('Folder removed permanently.');}));
  }
  function openBackupDialog() {
    showDialog({icon:'⇧',eyebrow:'BACK UP WORKSPACE',title:'Create a backup',body:'<p class="dialog-copy">Save notes, folders, timers, and encrypted attachments in one portable file.</p><select class="dialog-select" id="backupFormat"><option value="json">JSON · easy to inspect</option><option value="7z">7z · portable archive</option></select><p class="dialog-copy" id="backupFormatHint">JSON backups are not password protected.</p>',actions:[{label:'Cancel',onClick:closeDialog},{label:'Create backup',primary:true,onClick:async()=>{const format=$('#backupFormat').value;closeDialog();await exportWorkspace(format);}}]});
    $('#backupFormat').addEventListener('change',()=>{$('#backupFormatHint').textContent=$('#backupFormat').value==='7z'?'7z export uses Copy compression. Restore accepts password-protected files when their compression method is supported.':'JSON backups are not password protected.';});
  }
  async function exportWorkspace(format='json') {
    showToast('Preparing your backup…');
    const backup={format:'unique-select-notes',version:1,exportedAt:now(),state:clone(state)};
    const assets=[];
    backup.state.notes.forEach(note=>(note.assets||[]).forEach(asset=>assets.push(asset)));
    backup.state.folders.forEach(folder=>{if(folder.cover)assets.push(folder.cover);(folder.attachments||[]).forEach(asset=>assets.push(asset));});
    const unique=new Map(assets.filter(asset=>asset.path).map(asset=>[asset.path,asset]));
    const binaryByPath=new Map();
    for(const asset of unique.values()) {
      try { binaryByPath.set(asset.path,await readAttachmentInChunks(asset.path)); }
      catch(error) { showToast(error.message||`Could not add “${asset.name||'attachment'}” to the backup.`);return; }
    }
    assets.forEach(asset=>{if(asset.path){asset.data=binaryByPath.get(asset.path);asset.path=null;}});
    let token=null;
    try {
      const started=parseNativeResult(NativeNotes?.beginBackupExport(format,''));
      if(!started.ok||!started.token)throw new Error(started.error||'Could not start the backup export.');
      token=started.token;
      await appendTextInChunks(JSON.stringify(backup),(chunk)=>NativeNotes.appendBackupExportChunk(token,chunk));
      const result=parseNativeResult(NativeNotes.finishBackupExport(token));token=null;
      if(!result.ok)throw new Error(result.error||'Could not create backup.');
      showToast('Choose where to save your backup.');
    } catch(error) {
      if(token)NativeNotes?.cancelBackupExport(token);
      showToast(error.message||'Could not create backup.');
    }
  }
  function parseNativeResult(value) { if(typeof value==='object'&&value)return value;try{return JSON.parse(value||'{}');}catch{return {ok:false,error:'The Android file service returned an invalid response.'};} }
  async function appendTextInChunks(value,append) {
    const size=48*1024;
    for(let offset=0;offset<value.length;offset+=size) {
      const result=parseNativeResult(append(value.slice(offset,offset+size)));
      if(!result.ok)throw new Error(result.error||'The Android file service could not receive backup data.');
      if((offset/size)%16===15)await new Promise(resolve=>setTimeout(resolve,0));
    }
  }
  async function readAttachmentInChunks(path) {
    const started=parseNativeResult(NativeNotes?.beginAttachmentRead(path));
    if(!started.ok||!started.token)throw new Error(started.error||'Attachment export is unavailable on this device.');
    const chunks=[];const size=48*1024;
    try {
      for(let offset=0;offset<started.length;offset+=size) {
        const chunk=NativeNotes.getAttachmentReadChunk(started.token,offset,size);
        if(!chunk)throw new Error('Could not read an attachment for the backup.');
        chunks.push(chunk);
        if((offset/size)%16===15)await new Promise(resolve=>setTimeout(resolve,0));
      }
      return chunks.join('');
    } finally { NativeNotes.clearAttachmentRead(started.token); }
  }
  async function createRestoredAsset(asset,kind='file') {
    if(!asset?.data)return asset;
    const started=parseNativeResult(NativeNotes?.beginAttachmentWrite(kind,asset.name||'Attachment',asset.mimeType||'application/octet-stream'));
    if(!started.ok||!started.token)throw new Error(started.error||'Could not restore an attachment.');
    try {
      await appendTextInChunks(asset.data,chunk=>NativeNotes.appendAttachmentWriteChunk(started.token,chunk));
      const result=parseNativeResult(NativeNotes.finishAttachmentWrite(started.token));
      if(!result.ok)throw new Error(result.error||'Could not restore attachment.');
      const restored={...asset,id:asset.id||uid(),path:result.path,name:result.name,mimeType:result.mimeType};delete restored.data;return restored;
    } catch(error) { NativeNotes?.cancelAttachmentWrite(started.token);throw error; }
  }
  async function restoreBackup(text) {
    let data;
    try{data=JSON.parse(text);}catch{showToast('This file is not a Notes backup.');return;}
    try {
      let imported=[];let importedFolders=[];
      if(data?.format==='unique-select-notes'&&data.state) {
        const sourceFolders=Array.isArray(data.state.folders)?data.state.folders:[];
        const folderIds=new Map();
        for(const folder of sourceFolders) {
          const existing=state.folders.find(item=>item.name===folder.name&&item.createdAt===folder.createdAt);
          const id=existing?.id||uid();folderIds.set(folder.id,id);
          if(!existing) {
            const cover=folder.cover?await createRestoredAsset(folder.cover,'cover'):null;
            const attachments=[];for(const asset of folder.attachments||[])attachments.push(await createRestoredAsset(asset,'file'));
            importedFolders.push({...folder,id,cover,attachments});
          }
        }
        for(const note of (Array.isArray(data.state.notes)?data.state.notes:[])) {
          const assets=[];for(const asset of note.assets||[])assets.push(await createRestoredAsset(asset,asset.kind==='image'?'image':'file'));
          imported.push({...note,id:uid(),folderId:folderIds.get(note.folderId)||null,assets});
        }
      } else if(Array.isArray(data.notes)) {
        const folderMap=new Map();
        for(const folder of data.folders||[]) {
          const id=uid();folderMap.set(String(folder.id),id);
          const cover=folder.coverImageData&&folder.coverImageData!=='null'?await createRestoredAsset({id:uid(),kind:'image',name:'Folder cover',mimeType:'image/jpeg',data:folder.coverImageData},'cover'):null;
          importedFolders.push({id,name:folder.name||folder.title||'Restored folder',description:'',createdAt:folder.createdAt||now(),updatedAt:now(),pinned:!!folder.pinned,archived:!!folder.archived,hidden:!!folder.hidden,trashedAt:folder.deletedAt||null,expiresAt:folder.expiresAt||null,expireAction:folder.expireAction||'archive',cover,attachments:[]});
        }
        for(const attachment of data.folderAttachments||[]) {
          const folder=importedFolders.find(item=>item.id===folderMap.get(String(attachment.folderId)));
          if(folder&&attachment.data&&attachment.data!=='null')folder.attachments.push(await createRestoredAsset({id:uid(),kind:'file',name:attachment.name||'Attachment',mimeType:attachment.mimeType||'application/octet-stream',data:attachment.data},'file'));
        }
        for(const note of data.notes) {
          const assets=[];
          let content=dehydrateContent(note.content||'');
          if(note.imageData&&note.imageData!=='null'){const asset=await createRestoredAsset({id:uid(),kind:'image',name:'Note image',mimeType:'image/jpeg',data:note.imageData},'image');assets.push(asset);content+=`<p><img data-asset-id="${asset.id}" alt="Note image"></p>`;}
          const fileData=note.fileAttachmentData||note.fileData;
          if(fileData&&fileData!=='null'){const asset=await createRestoredAsset({id:uid(),kind:'file',name:note.fileAttachmentName||note.fileName||'Attachment',mimeType:note.fileAttachmentMimeType||note.fileMimeType||'application/octet-stream',data:fileData},'file');assets.push(asset);content+=`<p><a data-asset-id="${asset.id}">↧ ${escapeHtml(asset.name)}</a></p>`;}
          imported.push({id:uid(),title:note.title||'',content:sanitizeHtml(content),createdAt:note.createdAt||now(),updatedAt:note.updatedAt||now(),folderId:folderMap.get(String(note.folderId))||null,pinned:!!(note.pinned||note.pinnedToTop),archived:!!note.archived,hidden:!!note.hidden,trashedAt:note.deletedAt||null,expiresAt:note.expiresAt||null,expireAction:note.expireAction||'archive',tone:'plain',assets});
        }
      } else throw new Error('No notes were found in this backup.');
      imported.forEach(note=>{
        const duplicate=state.notes.some(current=>current.title===note.title&&current.content===note.content&&current.updatedAt===note.updatedAt);
        if(!duplicate)state.notes.unshift(note);
      });
      importedFolders.forEach(folder=>{if(!state.folders.some(current=>current.name===folder.name))state.folders.unshift(folder);});
      await writeWorkspace();view='notes';filter='all';folderId=null;query='';page=0;closeDialog();updateOverview();render();showToast(`Backup restored. ${imported.length} note${imported.length===1?'':'s'} added.`);
    } catch(error){showToast(error.message||'Could not restore backup.');}
  }

  function handleMore(action) {
    if(action==='backup')openBackupDialog();
    else if(action==='restore')showDialog({icon:'↧',eyebrow:'RESTORE WORKSPACE',title:'Choose a backup',body:'<p class="dialog-copy">Select a Notes JSON or 7z backup. Enter a password if the archive requires one. Some 7z compression methods may not be supported.</p><input class="dialog-input" id="restorePassword" type="password" placeholder="7z password (optional)" autocomplete="off">',actions:[{label:'Cancel',onClick:closeDialog},{label:'Choose file',primary:true,onClick:()=>{const password=$('#restorePassword').value;closeDialog();NativeNotes?.chooseBackup(password);}}]});
    else if(action==='settings')openPreferences();
    else if(action==='trash')showDialog({icon:'⌫',eyebrow:'RECENTLY DELETED',title:'Review deleted items',body:`<p class="dialog-copy">${state.notes.filter(note=>note.trashedAt).length} deleted notes · ${state.folders.filter(folder=>folder.trashedAt).length} deleted folders</p><div class="action-list"><button class="primary" id="reviewTrashNotes">Review notes</button><button id="reviewTrashFolders">Review folders</button></div>`,actions:[{label:'Done',onClick:closeDialog}]});
    else if(action==='storage')showDialog({icon:'▧',eyebrow:'LOCAL STORAGE',title:'Stored on this device',body:`<p class="dialog-copy">Notes and folder details are saved in this app’s private IndexedDB workspace. Attachments are saved as encrypted files in the app’s private storage.</p><p class="dialog-copy">${state.notes.length} notes · ${state.folders.length} folders</p>`,actions:[{label:'Done',primary:true,onClick:closeDialog}]});
    else if(action==='about')showDialog({icon:'✳',eyebrow:'UNIQUE SELECT',title:'Notes 2.6.3',body:'<p class="dialog-copy">A compact, offline-first notebook. Your workspace is stored on this device and does not need an account or network connection.</p>',actions:[{label:'Done',primary:true,onClick:closeDialog}]});
    if(action==='trash') {
      $('#reviewTrashNotes').addEventListener('click',openTrashNotes);
      $('#reviewTrashFolders').addEventListener('click',openTrashFolders);
    }
  }

  function attach(kind) {
    pendingAttachmentKind=kind;pendingFolderId=null;
    NativeNotes?.chooseAttachment(kind);
  }
  function insertAttachment(payload) {
    if(!editorNote)return;
    const asset={id:uid(),kind:payload.kind==='cover'?'image':payload.kind,path:payload.path,name:payload.name||'Attachment',mimeType:payload.mimeType||'application/octet-stream'};
    editorNote.assets.push(asset);
    const html=asset.kind==='image'?`<p><img data-asset-id="${asset.id}" alt="${escapeHtml(asset.name)}"></p>`:`<p><a data-asset-id="${asset.id}">↧ ${escapeHtml(asset.name)}</a></p>`;
    $('#noteContent').focus();document.execCommand('insertHTML',false,html);
    showToast(asset.kind==='image'?'Image added.':'Attachment added.');
  }
  window.onNativeAttachment = value => {
    try {
      const payload=typeof value==='string'?JSON.parse(value):value;
      if(!payload?.ok){showToast(payload?.error||'Could not add attachment.');return;}
      const folder=state.folders.find(item=>item.id===pendingFolderId);
      if(pendingAttachmentKind==='cover') {
        if(folder){folder.cover={id:uid(),kind:'image',path:payload.path,name:payload.name||'Folder cover',mimeType:payload.mimeType||'image/jpeg'};folder.updatedAt=now();writeWorkspace().then(()=>{updateOverview();render();openFolderForm(folder);showToast('Folder cover saved.');});}
        pendingFolderId=null;pendingAttachmentKind='image';return;
      }
      if(pendingAttachmentKind==='folder-file') {
        if(folder){folder.attachments||=[];folder.attachments.push({id:uid(),kind:'file',path:payload.path,name:payload.name||'Attachment',mimeType:payload.mimeType||'application/octet-stream'});folder.updatedAt=now();writeWorkspace().then(()=>{updateOverview();render();showToast('File added to folder.');});}
        pendingFolderId=null;pendingAttachmentKind='image';return;
      }
      insertAttachment(payload);pendingAttachmentKind='image';
    } catch { showToast('Could not add attachment.'); }
  };
  window.onNativeError = message => showToast(message||'Android could not complete that action.');
  window.onBackupPicked = text => restoreBackup(text);
  window.beginBackupImport = async (token,total) => {
    try {
      const chunks=[];const size=48*1024;
      for(let offset=0;offset<total;offset+=size){
        const chunk=NativeNotes.getBackupChunk(token,offset,size);
        if(!chunk)throw new Error('The selected backup could not be read.');
        chunks.push(chunk);
        if((offset/size)%16===15)await new Promise(resolve=>setTimeout(resolve,0));
      }
      NativeNotes.clearBackupPayload(token);
      await restoreBackup(chunks.join(''));
    } catch(error) { NativeNotes?.clearBackupPayload(token);showToast(error.message||'Could not import backup.'); }
  };
  window.receiveSharedText = text => { openEditor(); $('#noteContent').textContent=String(text||''); };
  window.shareBackup = openBackupDialog;
  window.handleBackFromAndroid = () => {
    if(!$('#editorScrim').classList.contains('hidden')){closeEditor();return true;}
    if(!$('#dialogScrim').classList.contains('hidden')){closeDialog();return true;}
    if(folderId){folderId=null;view='folders';render();return true;}
    return false;
  };

  function wireEvents() {
    $$('.segment').forEach(button=>button.addEventListener('click',()=>{view=button.dataset.view;folderId=null;query='';page=0;render();}));
    $('#filterRow').addEventListener('click',event=>{const chip=event.target.closest('.filter-chip');if(!chip)return;if(view==='folders')folderFilter=chip.dataset.folderFilter||'all';else filter=chip.dataset.filter||'all';page=0;render();});
    $('#searchInput').addEventListener('input',event=>{query=event.target.value;page=0;render();$('#searchInput').focus();});
    $('#clearSearch').addEventListener('click',()=>{query='';render();$('#searchInput').focus();});
    $('#sortButton').addEventListener('click',()=>{const index=sortOrder.indexOf(state.prefs.sort||'recent');state.prefs.sort=sortOrder[(index+1)%sortOrder.length];page=0;writeWorkspace().then(render);});
    $('#pagePrev').addEventListener('click',()=>{if(page>0){page--;render();}});
    $('#pageNext').addEventListener('click',()=>{page++;render();});
    $('#newNote').addEventListener('click',()=>openEditor());
    $('#newFolder').addEventListener('click',()=>openFolderForm());
    $('#topSettings').addEventListener('click',openPreferences);
    $('#editorCancel').addEventListener('click',closeEditor);
    $('#saveNote').addEventListener('click',saveEditor);
    $('#editorPin').addEventListener('click',event=>{const button=event.currentTarget;button.classList.toggle('active');button.textContent=button.classList.contains('active')?'★ Pinned':'☆ Pin';});
    $('#editorColor').addEventListener('click',()=>$('#colorPicker').click());
    $('#editorTimer').addEventListener('click',()=>editorNote&&openTimerDialog(editorNote,'note'));
    $('#colorPicker').addEventListener('input',event=>{const selected=TONES.reduce((best,tone)=>Math.abs(parseInt(COLORS[tone].slice(1),16)-parseInt(event.target.value.slice(1),16))<Math.abs(parseInt(COLORS[best].slice(1),16)-parseInt(event.target.value.slice(1),16))?tone:best,'plain');editorNote.tone=selected;$('#editorColor').style.color=COLORS[selected];});
    $$('.format-bar [data-command]').forEach(button=>button.addEventListener('click',()=>{const command=button.dataset.command;document.execCommand(command,false,button.dataset.value||null);$('#noteContent').focus();}));
    $('#insertLink').addEventListener('click',promptForLink);
    $('#attachImage').addEventListener('click',()=>attach('image'));
    $('#attachFile').addEventListener('click',()=>attach('file'));
    $('#shareCurrent').addEventListener('click',()=>{if(editorNote)NativeNotes?.shareNote($('#noteTitle').value||'Notes',plainText($('#noteContent').innerHTML));});
    $('#noteContent').addEventListener('click',event=>{const anchor=event.target.closest('a[data-asset-id]');if(anchor&&editorNote){const asset=editorNote.assets.find(item=>item.id===anchor.dataset.assetId);if(asset){event.preventDefault();NativeNotes?.openAttachment(asset.path,asset.mimeType);}}});
    $('#contentArea').addEventListener('click',event=>{
      const noteMenu=event.target.closest('[data-note-menu]');if(noteMenu){event.stopPropagation();openNoteActions(noteMenu.dataset.noteMenu);return;}
      const folderMenu=event.target.closest('[data-folder-menu]');if(folderMenu){event.stopPropagation();openFolderActions(folderMenu.dataset.folderMenu);return;}
      const note=event.target.closest('[data-note-id]');if(note){const item=state.notes.find(row=>row.id===note.dataset.noteId);if(item)openEditor(item);return;}
      const folder=event.target.closest('[data-folder-id]');if(folder){folderId=folder.dataset.folderId;view='notes';filter='all';query='';page=0;render();}
      const more=event.target.closest('[data-more]');if(more)handleMore(more.dataset.more);
    });
    $('#dialogScrim').addEventListener('click',event=>{if(event.target===$('#dialogScrim'))closeDialog();});
    $('#editorScrim').addEventListener('click',event=>{if(event.target===$('#editorScrim'))closeEditor();});
    document.addEventListener('visibilitychange',()=>{if(document.visibilityState==='visible')processExpiredItems();});
    setInterval(()=>{if(document.visibilityState==='visible'){processExpiredItems();if([...state.notes,...state.folders].some(item=>item.expiresAt>now()))render();}},15000);
    document.addEventListener('keydown',event=>{if(event.key==='Escape')window.handleBackFromAndroid();if((event.ctrlKey||event.metaKey)&&event.key.toLowerCase()==='s'&&!$('#editorScrim').classList.contains('hidden')){event.preventDefault();saveEditor();}});
    window.addEventListener('resize',()=>{document.documentElement.style.setProperty('--vh',`${window.innerHeight}px`);});
  }

  async function init() {
    try {
      db=await openDb();
      const stored=await readWorkspace();
      if(stored&&Array.isArray(stored.notes)&&Array.isArray(stored.folders))state={...state,...stored,prefs:{...state.prefs,...(stored.prefs||{})}};
      if(window.NativeNotes?.getTheme){const theme=NativeNotes.getTheme();if(theme==='DARK'||theme==='LIGHT')state.prefs.theme=theme;}
      applyTheme();wireEvents();updateOverview();render();processExpiredItems();
    } catch(error) {
      $('#contentArea').innerHTML=`<div class="empty-state"><div class="empty-icon">!</div><h3>Local storage is unavailable</h3><p>${escapeHtml(error.message||'This device could not start the Notes workspace.')}</p></div>`;
      $('#newNote').disabled=true;$('#newFolder').disabled=true;
    }
  }
  init();
})();
