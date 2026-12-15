(function () {
  'use strict';

  var DB_NAME = 'unique-select-notes-263';
  var DB_VERSION = 1;
  var PAGE_SIZE = 6;
  var DEFAULT_HEX = '#4F8EF7';
  var REPO_URL = 'https://github.com/uniqueselect/Notes';
  var CRYPTO_DATA = {
    btc: { network: 'BTC Network (Native SegWit)', address: 'bc1q7r5hnwsxkz9krrekkwvs0xalapumsjca27su4j' },
    bnb: { network: 'Binance Smart Chain (BEP20)', address: '0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34' },
    usdc: { network: 'USDC (ERC20 / Polygon / BEP20)', address: '0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34' },
    usdt: { network: 'Tether USDT (TRC20 / BEP20 / Polygon)', address: '0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34' },
    sol: { network: 'Solana Network (SOL)', address: '0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34' },
    matic: { network: 'Polygon Network (POL / MATIC)', address: '0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34' },
    trx: { network: 'Tron Network (TRC20)', address: '0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34' },
    ltc: { network: 'Litecoin Network (LTC)', address: '0x5a696aa4e9d9a83b25198151cf37a5c8c4621f34' }
  };

  function $(sel, root) { return (root || document).querySelector(sel); }
  function $$(sel, root) {
    var list = (root || document).querySelectorAll(sel);
    var arr = [];
    for (var i = 0; i < list.length; i++) arr.push(list[i]);
    return arr;
  }
  function clone(val) { return JSON.parse(JSON.stringify(val)); }
  function now() { return Date.now(); }
  function uid() { return String(now().toString(36)) + '-' + Math.random().toString(36).slice(2, 10); }
  function esc(val) {
    return String(val == null ? '' : val).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }
  function pad2(n) { return n < 10 ? ('0' + n) : String(n); }

  var db = null;
  // Standard Space (IndexedDB)
  var state = { notes: [], folders: [], prefs: { sort: 'recent', theme: 'DARK', themeHex: DEFAULT_HEX } };
  // Encrypted Private Space (PrivateVaultStorage on disk, loaded only when unlocked)
  var privateState = { notes: [], folders: [] };
  var privateVaultLoaded = false;

  var view = 'notes';
  var filter = 'all';
  var folderFilter = 'all';
  var folderId = null;
  var folderSubTab = 'all';
  var page = 0;
  var query = '';
  var sortOrder = ['recent', 'alpha', 'created'];

  var wholePrivate = false;
  var sectionPrivate = { all: false, pinned: false, hidden: false, archived: false, trash: false, folders: false };
  var lockConfig = {
    appLock: false,
    lockMethod: 'pin',
    useBiometric: false,
    hasPin: false,
    hasPassword: false,
    biometricAvailable: false,
    sectionLocks: { whole: false, all: false, folders: false, pinned: false, hidden: false, archived: false, trash: false }
  };
  var sessionUnlocked = { app: false, whole: false, all: false, folders: false, pinned: false, hidden: false, archived: false, trash: false };
  var lockCallback = null;
  var lockCancelable = false;
  var secDraft = null;

  var selectMode = false;
  var selectedKeys = {};

  var editingId = null;
  var editorNote = null;
  var pendingAttachmentKind = 'image';
  var pendingFolderId = null;
  var richSelectionRange = null;
  var toastTimer = null;

  function hasNative() { return typeof window.NativeNotes !== 'undefined' && window.NativeNotes !== null; }

  // ---- Standard & Encrypted Private Storage ----
  function openDb(cb) {
    var idb = window.indexedDB || window.webkitIndexedDB;
    if (!idb) { cb(new Error('Local storage is unavailable.')); return; }
    var req = idb.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = function () {
      if (!req.result.objectStoreNames.contains('workspace')) {
        req.result.createObjectStore('workspace', { keyPath: 'id' });
      }
    };
    req.onsuccess = function () { db = req.result; cb(null); };
    req.onerror = function () { cb(req.error || new Error('Could not open workspace.')); };
  }

  function readWorkspace(cb) {
    if (!db) { cb(null); return; }
    var req = db.transaction('workspace', 'readonly').objectStore('workspace').get('main');
    req.onsuccess = function () { cb(req.result ? req.result.value : null); };
    req.onerror = function () { cb(null); };
  }

  function writeWorkspace(cb) {
    if (!db) { if (cb) cb(); return; }
    var tx = db.transaction('workspace', 'readwrite');
    tx.objectStore('workspace').put({ id: 'main', value: state });
    tx.oncomplete = function () { if (cb) cb(null); };
    tx.onerror = function () { if (cb) cb(tx.error || new Error('Could not save changes.')); };
  }

  function savePrivateVaultToDisk() {
    if (!hasNative() || !window.NativeNotes.savePrivateVault) return;
    window.NativeNotes.savePrivateVault(JSON.stringify(privateState));
  }

  function loadPrivateVaultFromDisk() {
    if (privateVaultLoaded) return true;
    if (!hasNative() || !window.NativeNotes.unlockPrivateVault) {
      privateVaultLoaded = true;
      return true;
    }
    try {
      var res = JSON.parse(window.NativeNotes.unlockPrivateVault());
      if (res.ok && res.data) {
        var parsed = JSON.parse(res.data);
        privateState.notes = parsed.notes || [];
        privateState.folders = parsed.folders || [];
        privateVaultLoaded = true;
        return true;
      }
    } catch (e) { }
    return false;
  }

  function wipePrivateFromMemory() {
    privateState = { notes: [], folders: [] };
    privateVaultLoaded = false;
  }

  function migrateLegacyPrivateItems() {
    var moved = false;
    var privNotes = [];
    var stdNotes = [];
    var i, j;
    for (i = 0; i < state.notes.length; i++) {
      if (state.notes[i].isPrivate) { privNotes.push(state.notes[i]); moved = true; }
      else stdNotes.push(state.notes[i]);
    }
    var privFolders = [];
    var stdFolders = [];
    for (j = 0; j < state.folders.length; j++) {
      var f = state.folders[j];
      if (f.isPrivate) { privFolders.push(f); moved = true; }
      else {
        // Also extract any private files inside standard folders
        if (f.attachments && f.attachments.length) {
          var pFiles = [];
          var sFiles = [];
          for (var a = 0; a < f.attachments.length; a++) {
            if (f.attachments[a].isPrivate) pFiles.push(f.attachments[a]);
            else sFiles.push(f.attachments[a]);
          }
          if (pFiles.length) {
            moved = true;
            f.attachments = sFiles;
            var mirrorF = clone(f);
            mirrorF.isPrivate = true;
            mirrorF.attachments = pFiles;
            privFolders.push(mirrorF);
          }
        }
        stdFolders.push(f);
      }
    }
    if (moved) {
      loadPrivateVaultFromDisk();
      privateState.notes = privNotes.concat(privateState.notes);
      privateState.folders = privFolders.concat(privateState.folders);
      savePrivateVaultToDisk();
      state.notes = stdNotes;
      state.folders = stdFolders;
      writeWorkspace();
    }
  }

  function persist(message) {
    if (privateVaultLoaded) savePrivateVaultToDisk();
    writeWorkspace(function (err) {
      if (err) { showToast(err.message || 'Could not save changes.'); return; }
      syncNotificationsToNative();
      updateOverview();
      render();
      if (message) showToast(message);
    });
  }

  function activeStore() {
    return isPrivateActive() ? privateState : state;
  }

  function currentFolder(id, store) {
    var list = (store || activeStore()).folders;
    for (var i = 0; i < list.length; i++) if (list[i].id === id) return list[i];
    return null;
  }

  // ---- Theme & Dynamic HEX ----
  function validHex(val) {
    var s = String(val || '').replace(/\s/g, '');
    if (s && s.charAt(0) !== '#') s = '#' + s;
    return /^#[0-9a-fA-F]{6}$/.test(s) ? s.toUpperCase() : null;
  }

  function applyTheme(saveHex) {
    var mode = state.prefs.theme === 'LIGHT' ? 'light' : 'dark';
    document.body.setAttribute('data-theme', mode);
    var hex = validHex(state.prefs.themeHex) || DEFAULT_HEX;
    state.prefs.themeHex = hex;
    var r = parseInt(hex.substr(1, 2), 16);
    var g = parseInt(hex.substr(3, 2), 16);
    var b = parseInt(hex.substr(5, 2), 16);
    var lum = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255;
    var onColor = lum > 0.62 ? '#11161f' : '#ffffff';

    var style = $('#dynamicTheme');
    if (!style) {
      style = document.createElement('style');
      style.id = 'dynamicTheme';
      document.getElementsByTagName('head')[0].appendChild(style);
    }
    style.textContent =
      '.brand-mark span,.page-dot.active,.live-pill i{background:' + hex + ' !important;}' +
      '.primary-action,.save-button,.sel-btn.accent-fill,.dialog-actions button.primary,.card-selected .sel-check{background:' + hex + ' !important;border-color:' + hex + ' !important;color:' + onColor + ' !important;}' +
      '.more-icon,.more-card .value,.secondary-action span,.crypto-coin-badge{color:' + hex + ' !important;}' +
      '.segment.active,.filter-chip.active,.tool-btn.active,.meta-toggle.active,.subtab-btn.active,.card-selected,.pill-btn{border-color:' + hex + ' !important;background:rgba(' + r + ',' + g + ',' + b + ',0.18) !important;}' +
      '.live-pill{border-color:rgba(' + r + ',' + g + ',' + b + ',0.45) !important;background:rgba(' + r + ',' + g + ',' + b + ',0.13) !important;}' +
      '.overview-card{border-color:rgba(' + r + ',' + g + ',' + b + ',0.32) !important;}' +
      '.dialog-input:focus,.dialog-select:focus,.search-box:focus-within{border-color:' + hex + ' !important;}';

    if (saveHex && hasNative()) {
      if (window.NativeNotes.setThemeHex) window.NativeNotes.setThemeHex(hex);
      if (window.NativeNotes.setTheme) window.NativeNotes.setTheme(state.prefs.theme);
    }
  }

  // ---- HTML Sanitizer & Exact Timestamps (with Seconds) ----
  function sanitizeHtml(input) {
    var holder = document.createElement('div');
    holder.innerHTML = String(input || '');
    var allowed = { P:1, BR:1, DIV:1, SPAN:1, B:1, STRONG:1, I:1, EM:1, U:1, S:1, STRIKE:1, UL:1, OL:1, LI:1, H1:1, H2:1, H3:1, BLOCKQUOTE:1, A:1, IMG:1 };
    var blocked = { SCRIPT:1, STYLE:1, IFRAME:1, OBJECT:1, EMBED:1, FORM:1, VIDEO:1, AUDIO:1 };
    function walk(node) {
      var children = [];
      for (var i = 0; i < node.childNodes.length; i++) children.push(node.childNodes[i]);
      for (var j = 0; j < children.length; j++) {
        var child = children[j];
        if (child.nodeType === 1) {
          var tag = child.tagName.toUpperCase();
          if (blocked[tag]) { node.removeChild(child); continue; }
          if (!allowed[tag]) {
            while (child.firstChild) node.insertBefore(child.firstChild, child);
            node.removeChild(child);
            continue;
          }
          var attrs = [];
          for (var a = 0; a < child.attributes.length; a++) attrs.push(child.attributes[a].name);
          for (var k = 0; k < attrs.length; k++) {
            var name = attrs[k].toLowerCase();
            var val = child.getAttribute(attrs[k]) || '';
            if (name === 'data-asset-id' && (tag === 'IMG' || tag === 'A')) continue;
            if (name === 'alt' && tag === 'IMG') continue;
            if (name === 'href' && tag === 'A' && /^(https?:|mailto:)/i.test(val)) continue;
            child.removeAttribute(attrs[k]);
          }
          if (tag === 'IMG' && !child.getAttribute('data-asset-id')) { node.removeChild(child); continue; }
          if (tag === 'A' && child.getAttribute('data-asset-id')) child.removeAttribute('href');
          walk(child);
        } else if (child.nodeType !== 3) {
          node.removeChild(child);
        }
      }
    }
    walk(holder);
    return holder.innerHTML;
  }

  function plainText(html) {
    var d = document.createElement('div');
    d.innerHTML = sanitizeHtml(html);
    return (d.innerText || d.textContent || '').replace(/\s+/g, ' ').trim();
  }

  function formatDateTimeSec(ts) {
    if (!ts) return '--';
    var d = new Date(ts);
    var months = ['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'];
    return months[d.getMonth()] + ' ' + pad2(d.getDate()) + ', ' + pad2(d.getHours()) + ':' + pad2(d.getMinutes()) + ':' + pad2(d.getSeconds());
  }

  function timeLeftLabel(expiresAt) {
    var leftSec = Math.max(0, Math.ceil((expiresAt - now()) / 1000));
    if (leftSec < 60) return leftSec + 's';
    if (leftSec < 3600) {
      var m = Math.floor(leftSec / 60);
      var s = leftSec % 60;
      return m + 'm ' + pad2(s) + 's';
    }
    if (leftSec < 86400) {
      var h = Math.floor(leftSec / 3600);
      var remM = Math.floor((leftSec % 3600) / 60);
      return h + 'h ' + pad2(remM) + 'm';
    }
    return Math.ceil(leftSec / 86400) + 'd';
  }

  function processExpiredItems() {
    var changed = false;
    var stores = privateVaultLoaded ? [state, privateState] : [state];
    for (var s = 0; s < stores.length; s++) {
      var list = stores[s].notes.concat(stores[s].folders);
      for (var i = 0; i < list.length; i++) {
        var item = list[i];
        if (!item.expiresAt || item.expiresAt > now() || item.trashedAt) continue;
        if (item.expireAction === 'hide') item.hidden = true;
        else if (item.expireAction === 'delete') item.trashedAt = now();
        else item.archived = true;
        item.expiresAt = null;
        item.updatedAt = now();
        changed = true;
      }
    }
    if (changed) persist('Timer finished and item was moved.');
    else {
      // Live 1s countdown refresh if any visible item has an active timer
      var store = activeStore();
      var all = store.notes.concat(store.folders);
      for (var j = 0; j < all.length; j++) {
        if (all[j].expiresAt && all[j].expiresAt > now() && !all[j].trashedAt) {
          render();
          break;
        }
      }
    }
  }

  function showToast(msg) {
    var el = $('#toast');
    el.textContent = msg;
    el.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { el.classList.remove('show'); }, 2200);
  }

  // ---- Notifications Sync (Quick Capture + Pinned Bar) ----
  function syncNotificationsToNative() {
    if (!hasNative() || !window.NativeNotes.syncNotifications) return;
    var quickOn = window.NativeNotes.isQuickNotificationEnabled ? window.NativeNotes.isQuickNotificationEnabled() : true;
    var pinnedList = [];
    for (var i = 0; i < state.notes.length; i++) {
      var n = state.notes[i];
      if (n.pinnedNotif && !n.trashedAt && !n.archived && !n.hidden) {
        pinnedList.push({
          id: n.id,
          title: n.title || 'Pinned note',
          body: plainText(n.content) || 'Tap to open'
        });
      }
    }
    window.NativeNotes.syncNotifications(!!quickOn, JSON.stringify(pinnedList));
  }

  window.syncFromNativeQueue = function () {
    if (!hasNative()) return;
    var changed = false;
    if (window.NativeNotes.drainPendingQuickNotes) {
      try {
        var arr = JSON.parse(window.NativeNotes.drainPendingQuickNotes());
        for (var i = 0; i < arr.length; i++) {
          var qn = arr[i];
          var ts = qn.createdAt || now();
          state.notes.unshift({
            id: uid(),
            title: qn.title || 'Quick Note',
            content: '<p>' + esc(qn.body || '').replace(/\n/g, '</p><p>') + '</p>',
            createdAt: ts,
            updatedAt: ts,
            folderId: null,
            pinned: false,
            pinnedNotif: false,
            pinOrder: 999,
            archived: false,
            hidden: false,
            isPrivate: false,
            trashedAt: null,
            expiresAt: null,
            expireAction: 'archive',
            assets: []
          });
          changed = true;
        }
      } catch (e) { }
    }
    if (window.NativeNotes.drainPendingNotifUnpins) {
      try {
        var ids = JSON.parse(window.NativeNotes.drainPendingNotifUnpins());
        for (var j = 0; j < ids.length; j++) {
          for (var k = 0; k < state.notes.length; k++) {
            if (state.notes[k].id === ids[j]) {
              state.notes[k].pinnedNotif = false;
              state.notes[k].updatedAt = now();
              changed = true;
            }
          }
        }
      } catch (e) { }
    }
    if (changed) persist();
  };

  window.openNoteById = function (id) {
    for (var i = 0; i < state.notes.length; i++) {
      if (state.notes[i].id === id) { openEditor(state.notes[i]); return; }
    }
  };

  window.openNewNoteFromNotif = function () {
    wholePrivate = false;
    sectionPrivate = { all: false, pinned: false, hidden: false, archived: false, trash: false, folders: false };
    openEditor(null);
  };

  // ---- Space & Filter Helpers ----
  function activeFilterKey() {
    return view === 'folders' ? folderFilter : filter;
  }

  function isPrivateActive() {
    if (wholePrivate) return true;
    if (view === 'folders') return !!sectionPrivate.folders || !!sectionPrivate[folderFilter];
    return !!sectionPrivate[filter];
  }

  function countAllFiles(store) {
    var total = 0;
    for (var i = 0; i < store.folders.length; i++) {
      var f = store.folders[i];
      if (f.trashedAt) continue;
      total += (f.attachments || []).length;
    }
    return total;
  }

  function updateOverview() {
    var priv = isPrivateActive();
    var store = activeStore();
    var visNotes = 0, visFolders = 0;
    for (var i = 0; i < store.notes.length; i++) {
      var n = store.notes[i];
      if (!n.trashedAt && !n.archived && !n.hidden) visNotes++;
    }
    for (var j = 0; j < store.folders.length; j++) {
      var f = store.folders[j];
      if (!f.trashedAt && !f.archived && !f.hidden) visFolders++;
    }
    $('#statNotes').textContent = String(visNotes);
    $('#statFolders').textContent = String(visFolders);
    $('#statFiles').textContent = String(countAllFiles(store));

    var labelMap = { all: 'All', pinned: 'Pinned', hidden: 'Hidden', archived: 'Archive', trash: 'Trash' };
    var selFolder = currentFolder(folderId, store);
    var titleText = 'Notes';
    if (view === 'more') titleText = 'Settings & Tools';
    else if (view === 'folders') titleText = labelMap[folderFilter] + ' Folders';
    else if (selFolder) titleText = selFolder.name;
    else titleText = labelMap[filter] + ' Notes';

    $('#greetingTitle').textContent = (priv ? 'Private · ' : '') + titleText;
    $('#overviewEyebrow').textContent = priv ? 'AES-256 PRIVATE VAULT' : 'STANDARD WORKSPACE';
    $('#spacePillLabel').textContent = priv ? 'PRIVATE' : 'STANDARD';
    $('#spaceSubtitle').textContent = (priv ? 'Encrypted Private Space' : 'Standard Space') + ' · On Device';
    $('#btnSpaceExit').classList.toggle('hidden', !priv);
    $('#btnLockNow').classList.toggle('hidden', !(lockConfig.appLock || hasAnySectionLock() || priv));
    $('#overviewHint').textContent = selectMode ? (selectedCount() + ' selected') : 'Long-press tabs for Private';

    syncFilterCounts();
  }

  function syncFilterCounts() {
    var chips = $$('#filterRow .filter-chip');
    var isF = view === 'folders';
    var counts = { all: 0, pinned: 0, hidden: 0, archived: 0, trash: 0 };
    var keys = ['all', 'pinned', 'hidden', 'archived', 'trash'];

    for (var k = 0; k < keys.length; k++) {
      var key = keys[k];
      var secPriv = wholePrivate || !!sectionPrivate[key] || (isF && !!sectionPrivate.folders);
      var st = secPriv ? privateState : state;
      var list = isF ? st.folders : st.notes;
      for (var i = 0; i < list.length; i++) {
        var item = list[i];
        if (!isF && folderId && item.folderId !== folderId) continue;
        if (key === 'trash') { if (item.trashedAt) counts.trash++; }
        else if (key === 'archived') { if (!item.trashedAt && item.archived) counts.archived++; }
        else if (key === 'hidden') { if (!item.trashedAt && !item.archived && item.hidden) counts.hidden++; }
        else if (key === 'pinned') { if (!item.trashedAt && !item.archived && !item.hidden && item.pinned) counts.pinned++; }
        else if (!item.trashedAt && !item.archived && !item.hidden) counts.all++;
      }
    }

    var active = activeFilterKey();
    for (var c = 0; c < chips.length; c++) {
      var chip = chips[c];
      var ck = chip.getAttribute('data-filter');
      chip.classList.toggle('active', ck === active);
      chip.classList.toggle('priv-sec', !!sectionPrivate[ck] && !wholePrivate);
      var b = chip.querySelector('b');
      if (b) b.textContent = String(counts[ck] || 0);
    }
  }

  // ---- Rendering ----
  function render() {
    var shell = $('#appShell');
    shell.setAttribute('data-view', view);

    var segs = $$('.segment');
    for (var i = 0; i < segs.length; i++) {
      segs[i].classList.toggle('active', segs[i].getAttribute('data-view') === view);
    }

    var isMore = view === 'more';
    $('#toolbar').classList.toggle('hidden', isMore);
    $('#filterRow').classList.toggle('hidden', isMore);
    $('#pager').classList.toggle('hidden', isMore);
    $('#bottomActions').classList.toggle('hidden', isMore || selectMode);
    $('#selectActions').classList.toggle('hidden', isMore || !selectMode);
    $('#selectToggleBtn').classList.toggle('active', selectMode);
    $('#searchInput').placeholder = view === 'folders' ? 'Search folders' : (folderId ? 'Search notes & files' : 'Search notes');
    $('#searchInput').value = query;
    $('#clearSearch').classList.toggle('hidden', !query);
    $('#sortLabel').textContent = ({ recent: 'Recent', alpha: 'A-Z', created: 'Oldest' })[state.prefs.sort || 'recent'];

    updateBottomButtons();
    updateOverview();

    if (view === 'notes') renderNotesOrFolder();
    else if (view === 'folders') renderFolders();
    else renderMore();
  }

  function updateBottomButtons() {
    var sec = $('#btnSecondaryAction');
    var pri = $('#btnPrimaryAction');
    if (view === 'folders') {
      sec.innerHTML = '<span>&#8613;</span> Import File';
      pri.innerHTML = '<span>+</span> New Folder';
    } else if (folderId) {
      sec.innerHTML = '<span>&#8613;</span> Import File';
      pri.innerHTML = '<span>+</span> New Note';
    } else {
      sec.innerHTML = '<span>+</span> New Folder';
      pri.innerHTML = '<span>+</span> New Note';
    }
  }

  function noteMatchesFilter(note, fKey) {
    if (fKey === 'trash') return !!note.trashedAt;
    if (note.trashedAt) return false;
    if (fKey === 'archived') return !!note.archived;
    if (fKey === 'hidden') return !!note.hidden && !note.archived;
    if (note.archived || note.hidden) return false;
    return fKey !== 'pinned' || !!note.pinned;
  }

  function comparePinnedOrder(a, b) {
    var oa = typeof a.pinOrder === 'number' ? a.pinOrder : 999999;
    var ob = typeof b.pinOrder === 'number' ? b.pinOrder : 999999;
    if (oa !== ob) return oa - ob;
    return (b.updatedAt || 0) - (a.updatedAt || 0);
  }

  function renderNotesOrFolder() {
    var priv = isPrivateActive();
    var store = activeStore();
    var selFolder = currentFolder(folderId, store);
    var items = [];

    if (selFolder && folderSubTab !== 'notes') {
      var files = selFolder.attachments || [];
      for (var fi = 0; fi < files.length; fi++) {
        var f = files[fi];
        if (query && (f.name || '').toLowerCase().indexOf(query.toLowerCase()) < 0) continue;
        items.push({ kind: 'file', folder: selFolder, file: f, updatedAt: f.addedAt || selFolder.updatedAt || 0, createdAt: f.addedAt || 0, title: f.name || 'File' });
      }
    }

    if (!selFolder || folderSubTab !== 'files') {
      for (var ni = 0; ni < store.notes.length; ni++) {
        var n = store.notes[ni];
        if (folderId && n.folderId !== folderId) continue;
        if (!noteMatchesFilter(n, filter)) continue;
        if (query) {
          var nf = currentFolder(n.folderId, store);
          var hay = ((n.title || '') + ' ' + plainText(n.content) + ' ' + (nf ? nf.name : '')).toLowerCase();
          if (hay.indexOf(query.toLowerCase()) < 0) continue;
        }
        items.push({ kind: 'note', note: n, updatedAt: n.updatedAt || n.createdAt || 0, createdAt: n.createdAt || 0, title: n.title || '' });
      }
    }

    items.sort(function (a, b) {
      if (a.kind === 'note' && b.kind === 'note') {
        if (filter === 'pinned') return comparePinnedOrder(a.note, b.note);
        if (filter === 'all' && !folderId && !!a.note.pinned !== !!b.note.pinned) return a.note.pinned ? -1 : 1;
        if (filter === 'all' && !folderId && a.note.pinned && b.note.pinned) return comparePinnedOrder(a.note, b.note);
      }
      if (state.prefs.sort === 'alpha') return (a.title || '').localeCompare(b.title || '');
      if (state.prefs.sort === 'created') return (a.createdAt || a.updatedAt || 0) - (b.createdAt || b.updatedAt || 0);
      return (b.updatedAt || 0) - (a.updatedAt || 0);
    });

    var pages = Math.max(1, Math.ceil(items.length / PAGE_SIZE));
    if (page >= pages) page = pages - 1;
    var pageItems = items.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE);

    var area = $('#contentArea');
    var headingTitle = selFolder ? esc(selFolder.name) : ({ all: 'Notes', pinned: 'Pinned', hidden: 'Hidden', archived: 'Archive', trash: 'Trash' })[filter];
    var subTabsHtml = selFolder ? (
      '<div class="folder-subtabs">' +
      '<button class="subtab-btn' + (folderSubTab === 'all' ? ' active' : '') + '" data-subtab="all">All</button>' +
      '<button class="subtab-btn' + (folderSubTab === 'notes' ? ' active' : '') + '" data-subtab="notes">Notes</button>' +
      '<button class="subtab-btn' + (folderSubTab === 'files' ? ' active' : '') + '" data-subtab="files">Files</button>' +
      '</div>'
    ) : '';

    var reorderBtnHtml = (filter === 'pinned' && items.length > 1) ? '<button class="subtab-btn" id="btnReorderPinned" style="margin-left:8px">Reorder</button>' : '';
    var rangeText = items.length ? ((page * PAGE_SIZE + 1) + '-' + Math.min((page + 1) * PAGE_SIZE, items.length) + ' of ' + items.length) : '0 items';
    area.innerHTML =
      '<div class="content-heading"><div class="content-heading-left">' +
      (selFolder ? '<button class="folder-back" id="folderBack">&lsaquo; Folders</button>' : '') +
      '<h2>' + (priv ? 'Private ' : '') + headingTitle + '</h2>' + subTabsHtml + reorderBtnHtml +
      '</div><span class="result-total">' + rangeText + '</span></div>';

    if (pageItems.length) {
      var grid = document.createElement('div');
      grid.className = 'note-grid';
      var html = '';
      for (var k = 0; k < pageItems.length; k++) {
        html += pageItems[k].kind === 'file' ? renderFileCard(pageItems[k].folder, pageItems[k].file, priv) : renderNoteCard(pageItems[k].note, store, priv);
      }
      grid.innerHTML = html;
      area.appendChild(grid);
    } else {
      var empty = document.createElement('div');
      empty.className = 'empty-state';
      empty.innerHTML =
        '<div class="empty-icon">' + (priv ? '&#128274;' : '&#10035;') + '</div>' +
        '<h3>' + (query ? 'No matching items' : (priv ? 'Encrypted Private Space is empty' : 'Nothing here yet')) + '</h3>' +
        '<p>' + (selFolder ? 'Create a note or import any file into this folder.' : 'Tap + New Note below or long-press tabs/filters for Private Space.') + '</p>' +
        (selFolder ? '<button id="emptyImportBtn">Import File</button>' : '<button id="emptyCreateBtn">Create Note</button>');
      area.appendChild(empty);
      if ($('#emptyCreateBtn')) $('#emptyCreateBtn').onclick = function () { openEditor(); };
      if ($('#emptyImportBtn')) $('#emptyImportBtn').onclick = function () { attachToFolder(selFolder); };
    }

    renderPager(items.length, pages);
    if ($('#folderBack')) $('#folderBack').onclick = function () { folderId = null; view = 'folders'; page = 0; render(); };
    if ($('#btnReorderPinned')) $('#btnReorderPinned').onclick = function () { openReorderPinnedDialog('notes'); };
    var subBtns = $$('[data-subtab]');
    for (var s = 0; s < subBtns.length; s++) {
      subBtns[s].onclick = function () { folderSubTab = this.getAttribute('data-subtab'); page = 0; render(); };
    }
  }

  function renderNoteCard(note, store, priv) {
    var key = 'note:' + note.id;
    var selected = !!selectedKeys[key];
    var f = currentFolder(note.folderId, store);
    var badges = '';
    if (priv) badges += '<span class="badge priv">AES</span>';
    if (note.pinned) badges += '<span class="badge pin">TOP</span>';
    if (note.pinnedNotif) badges += '<span class="badge notif">BAR</span>';
    if (f && !folderId) badges += '<span class="badge">' + esc(f.name) + '</span>';

    var img = null;
    var assets = note.assets || [];
    for (var i = 0; i < assets.length; i++) {
      if (assets[i].kind === 'image' && assets[i].path) { img = assets[i]; break; }
    }
    var preview = plainText(note.content) || (assets.length ? (assets.length + ' attachment(s)') : 'Tap to edit...');
    var imgHtml = img ? '<img class="card-image" src="' + esc(attachmentUrl(img)) + '" alt="">' : '';
    var footerRight = note.expiresAt ? ('T ' + timeLeftLabel(note.expiresAt)) : (assets.length ? (assets.length + ' file' + (assets.length === 1 ? '' : 's')) : '');
    var tsLabel = formatDateTimeSec(note.createdAt || note.updatedAt);

    return '<article class="note-card' + (selected ? ' card-selected' : '') + '" data-item-key="' + esc(key) + '" data-note-id="' + esc(note.id) + '">' +
      '<div class="card-top"><div class="card-badges">' + badges + '</div>' +
      (selectMode ? '<span class="sel-check">' + (selected ? '&#10003;' : '') + '</span>' : '<button class="card-menu" data-note-menu="' + esc(note.id) + '" aria-label="Note actions">&#8942;</button>') +
      '</div><h3>' + esc(note.title || 'Untitled note') + '</h3>' + imgHtml +
      '<div class="note-preview">' + esc(preview) + '</div>' +
      '<div class="card-bottom"><span>' + esc(tsLabel) + '</span><span>' + esc(footerRight) + '</span></div></article>';
  }

  function renderFileCard(folder, file, priv) {
    var key = 'file:' + folder.id + ':' + file.id;
    var selected = !!selectedKeys[key];
    var name = file.name || 'File';
    var dot = name.lastIndexOf('.');
    var ext = dot > 0 ? name.slice(dot + 1).toUpperCase().slice(0, 6) : 'FILE';
    var badges = (priv ? '<span class="badge priv">AES</span>' : '') + '<span class="badge file">' + esc(ext) + '</span>';

    return '<article class="note-card' + (selected ? ' card-selected' : '') + '" data-item-key="' + esc(key) + '" data-file-id="' + esc(file.id) + '" data-file-folder="' + esc(folder.id) + '">' +
      '<div class="card-top"><div class="card-badges">' + badges + '</div>' +
      (selectMode ? '<span class="sel-check">' + (selected ? '&#10003;' : '') + '</span>' : '<button class="card-menu" data-file-menu="' + esc(file.id) + '" data-file-folder="' + esc(folder.id) + '" aria-label="File actions">&#8942;</button>') +
      '</div><h3>' + esc(name) + '</h3>' +
      '<div class="note-preview">' + esc(file.mimeType || 'Device file') + '</div>' +
      '<div class="card-bottom"><span>' + esc(formatDateTimeSec(file.addedAt || folder.createdAt)) + '</span><span>Tap to open</span></div></article>';
  }

  function renderFolders() {
    var priv = isPrivateActive();
    var store = activeStore();
    var list = [];
    for (var i = 0; i < store.folders.length; i++) {
      var f = store.folders[i];
      if (folderFilter === 'trash') { if (!f.trashedAt) continue; }
      else {
        if (f.trashedAt) continue;
        if (folderFilter === 'hidden' && (!f.hidden || f.archived)) continue;
        if (folderFilter === 'archived' && !f.archived) continue;
        if (folderFilter === 'all' && (f.hidden || f.archived)) continue;
        if (folderFilter === 'pinned' && (f.hidden || f.archived || !f.pinned)) continue;
      }
      if (query) {
        var hay = ((f.name || '') + ' ' + (f.description || '')).toLowerCase();
        if (hay.indexOf(query.toLowerCase()) < 0) continue;
      }
      list.push(f);
    }
    list.sort(function (a, b) {
      if (folderFilter === 'pinned' || (folderFilter === 'all' && !!a.pinned !== !!b.pinned)) {
        if (!!a.pinned !== !!b.pinned) return a.pinned ? -1 : 1;
        if (a.pinned && b.pinned) return comparePinnedOrder(a, b);
      }
      if (state.prefs.sort === 'alpha') return (a.name || '').localeCompare(b.name || '');
      if (state.prefs.sort === 'created') return (a.createdAt || 0) - (b.createdAt || 0);
      return (b.updatedAt || b.createdAt || 0) - (a.updatedAt || a.createdAt || 0);
    });

    var pages = Math.max(1, Math.ceil(list.length / PAGE_SIZE));
    if (page >= pages) page = pages - 1;
    var shown = list.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE);

    var area = $('#contentArea');
    var reorderBtn = (folderFilter === 'pinned' && list.length > 1) ? '<button class="subtab-btn" id="btnReorderFolders" style="margin-left:8px">Reorder</button>' : '';
    area.innerHTML = '<div class="content-heading"><div class="content-heading-left"><h2>' + (priv ? 'Private ' : '') + 'Folders</h2>' + reorderBtn + '</div>' +
      '<span class="result-total">' + (list.length ? ((page * PAGE_SIZE + 1) + '-' + Math.min((page + 1) * PAGE_SIZE, list.length) + ' of ' + list.length) : '0 folders') + '</span></div>';

    if (shown.length) {
      var grid = document.createElement('div');
      grid.className = 'folder-grid';
      var html = '';
      for (var k = 0; k < shown.length; k++) {
        var fld = shown[k];
        var key = 'folder:' + fld.id;
        var selected = !!selectedKeys[key];
        var noteCount = 0;
        for (var ni = 0; ni < store.notes.length; ni++) {
          if (store.notes[ni].folderId === fld.id && !store.notes[ni].trashedAt) noteCount++;
        }
        var fileCount = (fld.attachments || []).length;
        var cover = (fld.cover && fld.cover.path) ? '<img class="folder-cover" src="' + esc(attachmentUrl(fld.cover)) + '" alt="">' : '<div class="folder-symbol">&#9635;</div>';
        var badges = (priv ? '<span class="badge priv">AES</span>' : '') + (fld.pinned ? '<span class="badge pin">TOP</span>' : '');
        html += '<article class="folder-card' + (selected ? ' card-selected' : '') + '" data-item-key="' + esc(key) + '" data-folder-id="' + esc(fld.id) + '">' +
          cover + '<div class="card-top"><div class="card-badges">' + badges + '</div>' +
          (selectMode ? '<span class="sel-check">' + (selected ? '&#10003;' : '') + '</span>' : '<button class="card-menu" data-folder-menu="' + esc(fld.id) + '" aria-label="Folder actions">&#8942;</button>') +
          '</div><h3>' + esc(fld.name || 'Untitled folder') + '</h3>' +
          '<p>' + noteCount + ' notes · ' + fileCount + ' files</p>' +
          '<div class="card-bottom"><span>' + esc(formatDateTimeSec(fld.createdAt || fld.updatedAt)) + '</span><span>' + (fld.expiresAt ? ('T ' + timeLeftLabel(fld.expiresAt)) : '') + '</span></div></article>';
      }
      grid.innerHTML = html;
      area.appendChild(grid);
    } else {
      var empty = document.createElement('div');
      empty.className = 'empty-state';
      empty.innerHTML = '<div class="empty-icon">&#9635;</div><h3>' + (priv ? 'No Private Folders' : 'No folders yet') + '</h3>' +
        '<p>Group notes and imported device files into folders.</p><button id="emptyFolderBtn">Create Folder</button>';
      area.appendChild(empty);
      $('#emptyFolderBtn').onclick = function () { openFolderForm(); };
    }
    renderPager(list.length, pages);
    if ($('#btnReorderFolders')) $('#btnReorderFolders').onclick = function () { openReorderPinnedDialog('folders'); };
  }

  function renderMore() {
    var area = $('#contentArea');
    var trashed = 0;
    for (var i = 0; i < state.notes.length; i++) if (state.notes[i].trashedAt) trashed++;
    for (var j = 0; j < state.folders.length; j++) if (state.folders[j].trashedAt) trashed++;
    var quickOn = hasNative() && window.NativeNotes.isQuickNotificationEnabled ? window.NativeNotes.isQuickNotificationEnabled() : false;
    var lockText = lockConfig.appLock ? ('App Lock: ' + (lockConfig.useBiometric ? 'Bio+' : '') + lockConfig.lockMethod.toUpperCase()) : (hasAnySectionLock() ? 'Section locks on' : 'Unlocked');
    var cards = [
      ['locks', '&#128274;', 'Security & Locks', 'App lock, Private Vault & biometrics', lockText],
      ['theme', '&#9681;', 'Appearance & HEX', 'Dark/Light mode & custom HEX theme', (state.prefs.themeHex || DEFAULT_HEX)],
      ['notif', '&#128276;', 'Notification Bar', 'Quick capture with title & pinned bar', quickOn ? 'Quick Bar: ON' : 'Quick Bar: OFF'],
      ['backup', '&#8681;', 'Backup & Restore', 'Full workspace backup / ZIP / JSON restore', 'Reliable'],
      ['trash', '&#9003;', 'Trash & Storage', trashed + ' deleted · ' + state.notes.length + ' std notes', 'Manage'],
      ['about', '#', 'About & Support', 'Unique Select · Repo & crypto support', 'Notes 2.6.5']
    ];
    area.innerHTML = '<div class="content-heading"><div class="content-heading-left"><h2>Settings &amp; Tools</h2></div><span class="result-total">Notes 2.6.5</span></div>';
    var grid = document.createElement('div');
    grid.className = 'more-grid';
    var html = '';
    for (var c = 0; c < cards.length; c++) {
      var row = cards[c];
      html += '<button class="more-card" data-more="' + row[0] + '"><div><div class="more-icon">' + row[1] + '</div><h3>' + row[2] + '</h3><p>' + row[3] + '</p></div><span class="value">' + esc(row[4]) + '</span></button>';
    }
    grid.innerHTML = html;
    area.appendChild(grid);
  }

  function renderPager(total, pages) {
    var show = view !== 'more' && total > PAGE_SIZE;
    $('#pager').classList.toggle('hidden', !show);
    if (!show) return;
    var dots = Math.min(pages, 7);
    var html = '';
    for (var i = 0; i < dots; i++) html += '<i class="page-dot' + (i === page ? ' active' : '') + '"></i>';
    $('#pageTrack').innerHTML = html;
    $('#pageLabel').textContent = (page + 1) + ' / ' + pages;
    $('#pagePrev').disabled = page <= 0;
    $('#pageNext').disabled = page >= pages - 1;
  }

  function attachmentUrl(asset) {
    if (!asset || !asset.path || !hasNative() || !window.NativeNotes.attachmentUrl) return '';
    return window.NativeNotes.attachmentUrl(asset.path, asset.mimeType || 'application/octet-stream');
  }

  // ---- Security, App Lock & Private Vault ----
  function refreshLockConfig() {
    if (hasNative() && window.NativeNotes.getLockConfig) {
      try { lockConfig = JSON.parse(window.NativeNotes.getLockConfig()); } catch (e) { }
    }
  }

  function hasAnySectionLock() {
    var sec = lockConfig.sectionLocks || {};
    var keys = ['whole', 'all', 'folders', 'pinned', 'hidden', 'archived', 'trash'];
    for (var i = 0; i < keys.length; i++) if (sec[keys[i]]) return true;
    return false;
  }

  function promptUnlock(scopeKey, title, subtitle, cancelable, onGranted) {
    var hasPin = !!lockConfig.hasPin;
    var hasPass = !!lockConfig.hasPassword;
    var bioAvail = !!lockConfig.biometricAvailable;
    var method = lockConfig.lockMethod || 'pin';
    var tryBio = (lockConfig.useBiometric || method === 'biometric') && bioAvail;

    if (!hasPin && !hasPass && !tryBio) {
      // Nothing configured to verify against
      onGranted();
      return;
    }

    lockCallback = function () {
      sessionUnlocked[scopeKey] = true;
      closeLockScreen();
      onGranted();
    };
    lockCancelable = cancelable;

    $('#lockEyebrow').textContent = scopeKey === 'app' ? 'APP LOCK' : 'ENCRYPTED PRIVATE VAULT';
    $('#lockTitle').textContent = title || 'Unlock Notes';
    $('#lockSubtitle').textContent = subtitle || 'Authenticate to continue.';
    $('#lockSecretInput').value = '';
    $('#lockSecretInput').type = (method === 'password' || (!hasPin && hasPass)) ? 'password' : 'tel';
    $('#lockSecretInput').placeholder = (method === 'password' || (!hasPin && hasPass)) ? 'Enter Password' : 'Enter PIN';

    var showTextField = hasPin || hasPass;
    $('#lockInputWrap').classList.toggle('hidden', !showTextField);
    $('#lockUnlockBtn').classList.toggle('hidden', !showTextField);
    $('#lockBioBtn').classList.toggle('hidden', !bioAvail);
    $('#lockCancelBtn').classList.toggle('hidden', !cancelable);
    $('#lockScrim').classList.remove('hidden');

    if (tryBio && hasNative() && window.NativeNotes.requestBiometric) {
      window.NativeNotes.requestBiometric(title || 'Unlock Notes', subtitle || 'Verify your identity', showTextField);
    } else if (showTextField) {
      setTimeout(function () { $('#lockSecretInput').focus(); }, 60);
    }
  }

  function closeLockScreen() {
    $('#lockScrim').classList.add('hidden');
    $('#lockSecretInput').value = '';
    lockCallback = null;
  }

  window.onBiometricResult = function (ok, reason) {
    if (ok && lockCallback) { lockCallback(); return; }
    if (reason === 'unavailable' || reason === 'fallback') {
      if (lockConfig.hasPin || lockConfig.hasPassword) {
        $('#lockInputWrap').classList.remove('hidden');
        $('#lockUnlockBtn').classList.remove('hidden');
        setTimeout(function () { $('#lockSecretInput').focus(); }, 60);
      } else {
        showToast('Biometric unavailable.');
        if (lockCancelable) closeLockScreen();
      }
    }
  };

  window.onAppResumeLockCheck = function () {
    refreshLockConfig();
    if (lockConfig.appLock || isPrivateActive()) {
      sessionUnlocked = { app: false, whole: false, all: false, folders: false, pinned: false, hidden: false, archived: false, trash: false };
      if (isPrivateActive()) {
        wholePrivate = false;
        sectionPrivate = { all: false, pinned: false, hidden: false, archived: false, trash: false, folders: false };
        wipePrivateFromMemory();
      }
      if (lockConfig.appLock) {
        promptUnlock('app', 'Notes Locked', 'App Lock is enabled.', false, function () { render(); });
      } else {
        render();
      }
    }
  };

  function enterPrivateScope(scopeKey, title, onReady) {
    var needLock = lockConfig.sectionLocks && lockConfig.sectionLocks[scopeKey];
    var proceed = function () {
      if (!loadPrivateVaultFromDisk()) {
        showToast('Could not decrypt Private Vault.');
        return;
      }
      onReady();
    };
    if (needLock && !sessionUnlocked[scopeKey]) {
      promptUnlock(scopeKey, title, 'Verify to decrypt Private Space.', true, proceed);
    } else {
      proceed();
    }
  }

  function exitPrivateIfAllOff() {
    if (wholePrivate) return;
    for (var k in sectionPrivate) if (sectionPrivate.hasOwnProperty(k) && sectionPrivate[k]) return;
    wipePrivateFromMemory();
  }

  function toggleWholePrivate(targetView) {
    if (wholePrivate) {
      wholePrivate = false;
      sectionPrivate = { all: false, pinned: false, hidden: false, archived: false, trash: false, folders: false };
      wipePrivateFromMemory();
      if (targetView) view = targetView;
      folderId = null; page = 0; clearSelection(); render();
      showToast('Returned to Standard Space');
      return;
    }
    var lockKey = (targetView === 'folders' && lockConfig.sectionLocks && lockConfig.sectionLocks.folders && !lockConfig.sectionLocks.whole) ? 'folders' : 'whole';
    enterPrivateScope(lockKey, 'Private Space', function () {
      wholePrivate = true;
      if (targetView) view = targetView;
      folderId = null; page = 0; clearSelection(); render();
      showToast('Encrypted Private Space active');
    });
  }

  function toggleSectionPrivate(secKey) {
    if (wholePrivate) {
      showToast('Whole Private Space is active. Tap Private × to exit.');
      return;
    }
    if (sectionPrivate[secKey]) {
      sectionPrivate[secKey] = false;
      exitPrivateIfAllOff();
      if (view === 'folders') folderFilter = secKey; else filter = secKey;
      page = 0; clearSelection(); render();
      showToast('Standard ' + secKey);
      return;
    }
    enterPrivateScope(secKey, 'Private ' + secKey, function () {
      sectionPrivate[secKey] = true;
      if (view === 'folders') folderFilter = secKey; else filter = secKey;
      page = 0; clearSelection(); render();
      showToast('Private ' + secKey + ' active');
    });
  }

  // ---- Pinning (Top, Notification Bar, Both) & Ordering/Swapping ----
  function nextPinOrder(list) {
    var max = 0;
    for (var i = 0; i < list.length; i++) {
      if (list[i].pinned && typeof list[i].pinOrder === 'number' && list[i].pinOrder >= max) max = list[i].pinOrder + 1;
    }
    return max;
  }

  function openPinOptionsDialog(item, isFolder) {
    var body =
      '<div class="action-list">' +
        '<button class="primary" data-pinopt="top">Pin to Top</button>' +
        (!isFolder ? '<button class="primary" data-pinopt="notif">Pin to Notification</button>' : '') +
        (!isFolder ? '<button class="primary" data-pinopt="both">Pin to Both</button>' : '') +
        '<button class="danger" data-pinopt="none">Unpin All</button>' +
      '</div>';
    showDialog({ icon: '&#9733;', eyebrow: 'PIN OPTIONS', title: item.title || item.name || 'Pin', body: body, actions: [{ label: 'Close', onClick: closeDialog }] });
    var btns = $$('[data-pinopt]');
    for (var i = 0; i < btns.length; i++) {
      btns[i].onclick = function () {
        var opt = this.getAttribute('data-pinopt');
        var list = isFolder ? activeStore().folders : activeStore().notes;
        if (opt === 'top') {
          if (!item.pinned) item.pinOrder = nextPinOrder(list);
          item.pinned = true; if (!isFolder) item.pinnedNotif = false;
        } else if (opt === 'notif') {
          if (isPrivateActive() || item.isPrivate) { showToast('Private items stay off the notification bar.'); return; }
          item.pinned = false; item.pinnedNotif = true;
          if (hasNative() && window.NativeNotes.requestNotificationPermission) window.NativeNotes.requestNotificationPermission();
        } else if (opt === 'both') {
          if (isPrivateActive() || item.isPrivate) { showToast('Private items stay off the notification bar.'); return; }
          if (!item.pinned) item.pinOrder = nextPinOrder(list);
          item.pinned = true; item.pinnedNotif = true;
          if (hasNative() && window.NativeNotes.requestNotificationPermission) window.NativeNotes.requestNotificationPermission();
        } else {
          item.pinned = false; if (!isFolder) item.pinnedNotif = false;
        }
        item.updatedAt = now();
        closeDialog();
        if (editorNote && item === editorNote) {
          $('#editorPin').classList.toggle('active', !!(editorNote.pinned || editorNote.pinnedNotif));
          $('#editorPin').textContent = (editorNote.pinned && editorNote.pinnedNotif) ? 'Pin: Both' : (editorNote.pinned ? 'Pin: Top' : (editorNote.pinnedNotif ? 'Pin: Bar' : 'Pin'));
          showToast('Pin mode set. Tap Save to apply.');
        } else {
          persist('Pin updated.');
        }
      };
    }
  }

  function swapPinOrder(kind, id, dir) {
    var store = activeStore();
    var raw = kind === 'folders' ? store.folders : store.notes;
    var pinned = [];
    for (var i = 0; i < raw.length; i++) {
      if (raw[i].pinned && !raw[i].trashedAt && !raw[i].archived && !raw[i].hidden) pinned.push(raw[i]);
    }
    pinned.sort(comparePinnedOrder);
    for (var n = 0; n < pinned.length; n++) pinned[n].pinOrder = n;
    var idx = -1;
    for (var k = 0; k < pinned.length; k++) if (pinned[k].id === id) { idx = k; break; }
    var target = idx + dir;
    if (idx < 0 || target < 0 || target >= pinned.length) return false;
    var tmp = pinned[idx].pinOrder;
    pinned[idx].pinOrder = pinned[target].pinOrder;
    pinned[target].pinOrder = tmp;
    pinned[idx].updatedAt = now();
    pinned[target].updatedAt = now();
    return true;
  }

  function openReorderPinnedDialog(kind) {
    var store = activeStore();
    var raw = kind === 'folders' ? store.folders : store.notes;
    var pinned = [];
    for (var i = 0; i < raw.length; i++) {
      if (raw[i].pinned && !raw[i].trashedAt && !raw[i].archived && !raw[i].hidden) pinned.push(raw[i]);
    }
    pinned.sort(comparePinnedOrder);
    var rows = '';
    for (var k = 0; k < pinned.length; k++) {
      var it = pinned[k];
      rows += '<div class="trash-folder-row"><span>' + (k + 1) + '. ' + esc(it.title || it.name || 'Untitled') + '</span>' +
        '<div><button data-swap-up="' + esc(it.id) + '">&#9650;</button><button data-swap-dn="' + esc(it.id) + '">&#9660;</button></div></div>';
    }
    showDialog({
      icon: '&#8645;', eyebrow: 'REORDER PINNED', title: 'Swap Pin Order',
      body: '<div class="trash-folder-list">' + (rows || '<p class="dialog-copy">No pinned items.</p>') + '</div>',
      actions: [{ label: 'Done', primary: true, onClick: function () { closeDialog(); persist(); } }]
    });
    var ups = $$('[data-swap-up]');
    for (var u = 0; u < ups.length; u++) {
      ups[u].onclick = function () { if (swapPinOrder(kind, this.getAttribute('data-swap-up'), -1)) openReorderPinnedDialog(kind); };
    }
    var dns = $$('[data-swap-dn]');
    for (var d = 0; d < dns.length; d++) {
      dns[d].onclick = function () { if (swapPinOrder(kind, this.getAttribute('data-swap-dn'), 1)) openReorderPinnedDialog(kind); };
    }
  }

  // ---- Multi-Select Actions ----
  function selectedCount() {
    var c = 0;
    for (var k in selectedKeys) if (selectedKeys.hasOwnProperty(k) && selectedKeys[k]) c++;
    return c;
  }

  function clearSelection() { selectedKeys = {}; selectMode = false; }

  function toggleKeySelected(key) {
    if (selectedKeys[key]) delete selectedKeys[key];
    else selectedKeys[key] = true;
    render();
  }

  function selectAllVisible() {
    var cards = $$('#contentArea [data-item-key]');
    if (!cards.length) return;
    var allSelected = true;
    for (var i = 0; i < cards.length; i++) if (!selectedKeys[cards[i].getAttribute('data-item-key')]) { allSelected = false; break; }
    for (var j = 0; j < cards.length; j++) {
      var k = cards[j].getAttribute('data-item-key');
      if (allSelected) delete selectedKeys[k]; else selectedKeys[k] = true;
    }
    render();
  }

  function gatherSelectedItems() {
    var store = activeStore();
    var notes = [], folders = [], files = [];
    for (var k in selectedKeys) {
      if (!selectedKeys.hasOwnProperty(k) || !selectedKeys[k]) continue;
      var parts = k.split(':');
      if (parts[0] === 'note') {
        for (var i = 0; i < store.notes.length; i++) if (store.notes[i].id === parts[1]) notes.push(store.notes[i]);
      } else if (parts[0] === 'folder') {
        for (var j = 0; j < store.folders.length; j++) if (store.folders[j].id === parts[1]) folders.push(store.folders[j]);
      } else if (parts[0] === 'file') {
        var f = currentFolder(parts[1], store);
        if (f && f.attachments) {
          for (var a = 0; a < f.attachments.length; a++) if (f.attachments[a].id === parts[2]) files.push({ folder: f, file: f.attachments[a] });
        }
      }
    }
    return { notes: notes, folders: folders, files: files };
  }

  function bulkMoveSelected() {
    var sel = gatherSelectedItems();
    if (!sel.notes.length && !sel.files.length) { showToast('Select notes or files to move.'); return; }
    var store = activeStore();
    var opts = '<option value="">No folder (Notes root)</option>';
    for (var i = 0; i < store.folders.length; i++) {
      var f = store.folders[i];
      if (!f.trashedAt) opts += '<option value="' + esc(f.id) + '">' + esc(f.name) + '</option>';
    }
    showDialog({
      icon: '&#9635;', eyebrow: 'MOVE SELECTED', title: 'Move to Folder',
      body: '<p class="dialog-copy">Move ' + sel.notes.length + ' note(s) and ' + sel.files.length + ' file(s).</p><select class="dialog-select" id="bulkMoveTarget">' + opts + '</select>',
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Move', primary: true, onClick: function () {
          var targetId = $('#bulkMoveTarget').value || null;
          for (var i = 0; i < sel.notes.length; i++) { sel.notes[i].folderId = targetId; sel.notes[i].updatedAt = now(); }
          if (sel.files.length) {
            if (!targetId) { showToast('Files require a destination folder.'); return; }
            var tf = currentFolder(targetId, store);
            if (tf) {
              tf.attachments = tf.attachments || [];
              for (var j = 0; j < sel.files.length; j++) {
                var pair = sel.files[j];
                if (pair.folder.id !== tf.id) {
                  pair.folder.attachments = (pair.folder.attachments || []).filter(function (x) { return x.id !== pair.file.id; });
                  tf.attachments.push(pair.file);
                  tf.updatedAt = now();
                }
              }
            }
          }
          clearSelection(); closeDialog(); persist('Items moved.');
        } }
      ]
    });
  }

  function moveItemsBetweenVaults(sel, toPrivate) {
    loadPrivateVaultFromDisk();
    var src = toPrivate ? state : privateState;
    var dst = toPrivate ? privateState : state;

    for (var i = 0; i < sel.notes.length; i++) {
      var n = sel.notes[i];
      src.notes = src.notes.filter(function (x) { return x.id !== n.id; });
      n.isPrivate = toPrivate;
      if (toPrivate) n.pinnedNotif = false;
      n.updatedAt = now();
      dst.notes.unshift(n);
    }

    for (var j = 0; j < sel.folders.length; j++) {
      var f = sel.folders[j];
      src.folders = src.folders.filter(function (x) { return x.id !== f.id; });
      f.isPrivate = toPrivate;
      f.updatedAt = now();
      dst.folders.unshift(f);
      // Move contained notes of that folder too
      var keep = [];
      for (var ni = 0; ni < src.notes.length; ni++) {
        if (src.notes[ni].folderId === f.id) {
          src.notes[ni].isPrivate = toPrivate;
          if (toPrivate) src.notes[ni].pinnedNotif = false;
          dst.notes.unshift(src.notes[ni]);
        } else keep.push(src.notes[ni]);
      }
      src.notes = keep;
    }

    if (sel.files.length) {
      for (var k = 0; k < sel.files.length; k++) {
        var pair = sel.files[k];
        pair.folder.attachments = (pair.folder.attachments || []).filter(function (x) { return x.id !== pair.file.id; });
        pair.file.isPrivate = toPrivate;
        // Find or create matching folder in destination space
        var dstFolder = null;
        for (var df = 0; df < dst.folders.length; df++) {
          if (dst.folders[df].id === pair.folder.id || dst.folders[df].name === pair.folder.name) { dstFolder = dst.folders[df]; break; }
        }
        if (!dstFolder) {
          dstFolder = {
            id: uid(), name: pair.folder.name || (toPrivate ? 'Private Files' : 'Files'),
            description: pair.folder.description || '', createdAt: now(), updatedAt: now(),
            pinned: false, hidden: false, archived: false, isPrivate: toPrivate,
            trashedAt: null, expiresAt: null, expireAction: 'archive', attachments: []
          };
          dst.folders.unshift(dstFolder);
        }
        dstFolder.attachments = dstFolder.attachments || [];
        dstFolder.attachments.unshift(pair.file);
        dstFolder.updatedAt = now();
      }
    }
  }

  function bulkTogglePrivate() {
    var sel = gatherSelectedItems();
    if (!sel.notes.length && !sel.folders.length && !sel.files.length) { showToast('Nothing selected.'); return; }
    var toPrivate = !isPrivateActive();
    moveItemsBetweenVaults(sel, toPrivate);
    clearSelection();
    persist(toPrivate ? 'Encrypted into Private Vault.' : 'Moved to Standard Space.');
  }

  function bulkDeleteSelected() {
    var sel = gatherSelectedItems();
    var total = sel.notes.length + sel.folders.length + sel.files.length;
    if (!total) { showToast('Nothing selected.'); return; }
    var store = activeStore();
    var inTrash = activeFilterKey() === 'trash';
    showDialog({
      icon: '&#9003;', eyebrow: 'DELETE ITEMS', title: inTrash ? 'Delete permanently?' : 'Move to Trash?',
      body: '<p class="dialog-copy">' + total + ' item(s) selected.</p>',
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: inTrash ? 'Delete Forever' : 'Move to Trash', danger: true, onClick: function () {
          var i, j, k;
          for (i = 0; i < sel.notes.length; i++) {
            if (inTrash) store.notes = store.notes.filter(function (x) { return x.id !== sel.notes[i].id; });
            else { sel.notes[i].trashedAt = now(); sel.notes[i].pinnedNotif = false; sel.notes[i].updatedAt = now(); }
          }
          for (j = 0; j < sel.folders.length; j++) {
            var fid = sel.folders[j].id;
            if (inTrash) {
              store.folders = store.folders.filter(function (x) { return x.id !== fid; });
              for (k = 0; k < store.notes.length; k++) if (store.notes[k].folderId === fid) store.notes[k].folderId = null;
            } else { sel.folders[j].trashedAt = now(); sel.folders[j].updatedAt = now(); }
          }
          for (k = 0; k < sel.files.length; k++) {
            var pair = sel.files[k];
            pair.folder.attachments = (pair.folder.attachments || []).filter(function (x) { return x.id !== pair.file.id; });
            pair.folder.updatedAt = now();
          }
          clearSelection(); closeDialog(); persist(inTrash ? 'Deleted permanently.' : 'Moved to trash.');
        } }
      ]
    });
  }

  // ---- Archive Export & Full Backup / Restore ----
  function openExportArchiveDialog(useSelection) {
    var sel = useSelection ? gatherSelectedItems() : { notes: activeStore().notes.slice(), folders: activeStore().folders.slice(), files: [] };
    if (useSelection && !sel.notes.length && !sel.folders.length && !sel.files.length) { showToast('Select items first.'); return; }

    var body =
      '<label class="dialog-label">Archive Name</label>' +
      '<input class="dialog-input" id="expFileName" value="Notes-Export">' +
      '<div class="row-2">' +
        '<div><label class="dialog-label">Format</label><select class="dialog-select" id="expFormat"><option value="zip">ZIP (.zip)</option><option value="7z">7z (.7z)</option></select></div>' +
        '<div><label class="dialog-label">Method</label><select class="dialog-select" id="expMethod"><option value="deflate">Deflate</option><option value="store">Store (Copy)</option></select></div>' +
      '</div>' +
      '<div class="row-2">' +
        '<div><label class="dialog-label">Level</label><select class="dialog-select" id="expLevel"><option value="0">0 - Store</option><option value="1">1 - Fastest</option><option value="3">3 - Fast</option><option value="6" selected>6 - Normal</option><option value="7">7 - Maximum</option><option value="9">9 - Ultra</option></select></div>' +
        '<div><label class="dialog-label">Solid / Block Size</label><select class="dialog-select" id="expBlock"><option value="non-solid">Non-solid</option><option value="1mb">1 MB</option><option value="4mb" selected>4 MB</option><option value="16mb">16 MB</option><option value="64mb">64 MB</option><option value="solid">Solid</option></select></div>' +
      '</div>' +
      '<div class="row-2">' +
        '<div><label class="dialog-label">Split Volumes</label><select class="dialog-select" id="expSplit"><option value="0">Single file</option><option value="1">1 MB</option><option value="5">5 MB</option><option value="10">10 MB</option><option value="25">25 MB</option><option value="100">100 MB</option></select></div>' +
        '<div><label class="dialog-label">Encryption (ZIP)</label><select class="dialog-select" id="expEncrypt"><option value="none">None</option><option value="aes256">AES-256</option><option value="zipcrypto">ZipCrypto</option></select></div>' +
      '</div>' +
      '<input class="dialog-input" id="expPassword" type="password" placeholder="Optional password (encrypts as ZIP)" autocomplete="off">' +
      '<label class="toggle-row"><span>Notes as .txt</span><input type="checkbox" id="expTxt" checked></label>' +
      '<label class="toggle-row"><span>Notes as .html</span><input type="checkbox" id="expHtml" checked></label>' +
      '<label class="toggle-row"><span>Include notes-export.json (restorable)</span><input type="checkbox" id="expJson" checked></label>';

    showDialog({
      icon: '&#8679;', eyebrow: 'ARCHIVE EXPORT', title: 'Export ZIP / 7z',
      body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Share', onClick: function () { runArchiveExport(sel, 'share'); } },
        { label: 'Save to Device', primary: true, onClick: function () { runArchiveExport(sel, 'save'); } }
      ]
    });

    $('#expFormat').onchange = function () {
      var is7z = $('#expFormat').value === '7z';
      $('#expMethod').innerHTML = is7z
        ? '<option value="deflate">Deflate</option><option value="bzip2">BZip2</option><option value="copy">Copy (Store)</option>'
        : '<option value="deflate">Deflate</option><option value="store">Store (Copy)</option>';
    };
  }

  function runArchiveExport(sel, actionMode) {
    if (!hasNative() || !window.NativeNotes.exportArchive) { showToast('Native export unavailable.'); return; }
    var notesOut = [];
    for (var i = 0; i < sel.notes.length; i++) {
      var n = clone(sel.notes[i]);
      n.plainText = plainText(n.content);
      notesOut.push(n);
    }
    var filesOut = [];
    for (var j = 0; j < sel.files.length; j++) {
      var pair = sel.files[j];
      var fCopy = clone(pair.file);
      fCopy.folderName = pair.folder.name;
      filesOut.push(fCopy);
    }
    var payload = { folders: sel.folders, notes: notesOut, files: filesOut };
    if ($('#expJson').checked) {
      payload.backup = { format: 'unique-select-notes', version: 2, exportedAt: now(), state: { notes: sel.notes, folders: sel.folders } };
    }
    var opts = {
      fileName: $('#expFileName').value.trim() || 'Notes-Export',
      format: $('#expFormat').value,
      method: $('#expMethod').value,
      level: parseInt($('#expLevel').value, 10),
      blockSize: $('#expBlock').value,
      splitMb: parseInt($('#expSplit').value, 10),
      encryption: $('#expEncrypt').value,
      password: $('#expPassword').value,
      includeNotesTxt: $('#expTxt').checked,
      includeNotesHtml: $('#expHtml').checked,
      includeBackupJson: $('#expJson').checked
    };
    closeDialog();
    showToast('Building archive...');
    window.NativeNotes.exportArchive(JSON.stringify(payload), JSON.stringify(opts), actionMode);
  }

  window.onArchiveExportResult = function (raw) {
    try {
      var res = JSON.parse(raw || '{}');
      if (res.ok) { clearSelection(); render(); showToast('Archive ready: ' + (res.name || 'exported')); }
      else showToast(res.error || 'Export failed.');
    } catch (e) { showToast('Export finished.'); }
  };

  // ---- Settings Dialogs ----
  function openSecuritySettings() {
    refreshLockConfig();
    if (!secDraft) {
      secDraft = {
        appLock: !!lockConfig.appLock,
        lockMethod: lockConfig.lockMethod || 'pin',
        useBiometric: !!lockConfig.useBiometric,
        sectionLocks: clone(lockConfig.sectionLocks || {})
      };
    }
    var sec = secDraft.sectionLocks || {};
    var body =
      '<label class="toggle-row"><span>App Lock on Launch / Resume</span><input type="checkbox" id="secAppLock"' + (secDraft.appLock ? ' checked' : '') + '></label>' +
      (lockConfig.biometricAvailable ? '<label class="toggle-row"><span>Enable Biometric / Device Lock</span><input type="checkbox" id="secUseBio"' + (secDraft.useBiometric ? ' checked' : '') + '></label>' : '<p class="dialog-copy">No biometric/device lock detected; PIN or Password works on all devices.</p>') +
      '<label class="dialog-label">Primary Fallback Method</label>' +
      '<select class="dialog-select" id="secMethod"><option value="pin">PIN</option><option value="password">Password</option></select>' +
      '<div class="row-2">' +
        '<div><button class="dialog-input" id="btnSetPin" type="button">' + (lockConfig.hasPin ? 'Change PIN' : 'Set PIN') + '</button></div>' +
        '<div><button class="dialog-input" id="btnSetPass" type="button">' + (lockConfig.hasPassword ? 'Change Password' : 'Set Password') + '</button></div>' +
      '</div>' +
      '<label class="dialog-label">Require Lock for Private Space Sections</label>' +
      '<label class="toggle-row"><span>Whole Private Space (Tab Long-Press)</span><input type="checkbox" data-seclock="whole"' + (sec.whole ? ' checked' : '') + '></label>' +
      '<label class="toggle-row"><span>Private Notes (All)</span><input type="checkbox" data-seclock="all"' + (sec.all ? ' checked' : '') + '></label>' +
      '<label class="toggle-row"><span>Private Folders</span><input type="checkbox" data-seclock="folders"' + (sec.folders ? ' checked' : '') + '></label>' +
      '<label class="toggle-row"><span>Private Pinned</span><input type="checkbox" data-seclock="pinned"' + (sec.pinned ? ' checked' : '') + '></label>' +
      '<label class="toggle-row"><span>Private Hidden</span><input type="checkbox" data-seclock="hidden"' + (sec.hidden ? ' checked' : '') + '></label>' +
      '<label class="toggle-row"><span>Private Archive</span><input type="checkbox" data-seclock="archived"' + (sec.archived ? ' checked' : '') + '></label>' +
      '<label class="toggle-row"><span>Private Trash</span><input type="checkbox" data-seclock="trash"' + (sec.trash ? ' checked' : '') + '></label>';

    function snapshotDraft() {
      secDraft.appLock = $('#secAppLock').checked;
      secDraft.useBiometric = $('#secUseBio') ? $('#secUseBio').checked : false;
      secDraft.lockMethod = $('#secMethod').value;
      var boxes = $$('[data-seclock]');
      secDraft.sectionLocks = {};
      for (var i = 0; i < boxes.length; i++) secDraft.sectionLocks[boxes[i].getAttribute('data-seclock')] = boxes[i].checked;
    }

    showDialog({
      icon: '&#128274;', eyebrow: 'SECURITY & LOCKS', title: 'App & Private Locks',
      body: body,
      actions: [
        { label: 'Cancel', onClick: function () { secDraft = null; closeDialog(); } },
        { label: 'Save Locks', primary: true, onClick: function () {
          snapshotDraft();
          var anySec = false;
          for (var k in secDraft.sectionLocks) if (secDraft.sectionLocks[k]) anySec = true;
          var anyLock = secDraft.appLock || anySec;
          if (anyLock && !secDraft.useBiometric) {
            if (secDraft.lockMethod === 'pin' && !lockConfig.hasPin) { showToast('Tap Set PIN first.'); return; }
            if (secDraft.lockMethod === 'password' && !lockConfig.hasPassword) { showToast('Tap Set Password first.'); return; }
          }
          if (hasNative() && window.NativeNotes.saveLockConfig) {
            window.NativeNotes.saveLockConfig(JSON.stringify(secDraft));
            refreshLockConfig();
          }
          secDraft = null;
          closeDialog();
          updateOverview();
          render();
          showToast('Security locks saved.');
        } }
      ]
    });
    $('#secMethod').value = secDraft.lockMethod || 'pin';
    $('#btnSetPin').onclick = function () { snapshotDraft(); openSecretSetup('pin'); };
    $('#btnSetPass').onclick = function () { snapshotDraft(); openSecretSetup('password'); };
  }

  function openSecretSetup(type) {
    var isPin = type === 'pin';
    showDialog({
      icon: '&#128273;', eyebrow: 'CREDENTIAL', title: isPin ? 'Set PIN' : 'Set Password',
      body: '<input class="dialog-input" id="newSecret1" type="' + (isPin ? 'tel' : 'password') + '" placeholder="' + (isPin ? 'Enter 4+ digit PIN' : 'Enter 4+ char password') + '">' +
            '<input class="dialog-input" id="newSecret2" type="' + (isPin ? 'tel' : 'password') + '" placeholder="Confirm">',
      actions: [
        { label: 'Back', onClick: openSecuritySettings },
        { label: 'Save', primary: true, onClick: function () {
          var s1 = $('#newSecret1').value.trim();
          var s2 = $('#newSecret2').value.trim();
          if (s1.length < 4) { showToast('Use at least 4 characters.'); return; }
          if (s1 !== s2) { showToast('Entries do not match.'); return; }
          if (hasNative() && window.NativeNotes.setLockSecret) {
            var res = JSON.parse(window.NativeNotes.setLockSecret(type, s1));
            if (!res.ok) { showToast(res.error || 'Failed.'); return; }
            refreshLockConfig();
            if (secDraft) secDraft.lockMethod = type;
          }
          openSecuritySettings();
          showToast((isPin ? 'PIN' : 'Password') + ' saved.');
        } }
      ]
    });
  }

  function openThemeSettings() {
    var curHex = state.prefs.themeHex || DEFAULT_HEX;
    var body =
      '<label class="dialog-label">Workspace Mode</label>' +
      '<select class="dialog-select" id="themeModeSel"><option value="DARK">Dark Cyber-Slate</option><option value="LIGHT">Light Mode</option></select>' +
      '<label class="dialog-label">Theme Accent Color (HEX)</label>' +
      '<div class="hex-row">' +
        '<div class="hex-swatch" id="hexSwatch" style="background:' + esc(curHex) + '"></div>' +
        '<input class="dialog-input" id="hexInput" maxlength="7" value="' + esc(curHex) + '" placeholder="#4F8EF7">' +
        '<button class="hex-btn" id="hexResetBtn" type="button">Default</button>' +
      '</div>' +
      '<p class="dialog-copy">Default is ' + DEFAULT_HEX + '. Enter any #RRGGBB HEX code to customize.</p>';

    showDialog({
      icon: '&#9681;', eyebrow: 'APPEARANCE', title: 'Theme & Color',
      body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Apply', primary: true, onClick: function () {
          var hex = validHex($('#hexInput').value);
          if (!hex) { showToast('Enter a valid 6-digit HEX like #4F8EF7'); return; }
          state.prefs.theme = $('#themeModeSel').value;
          state.prefs.themeHex = hex;
          applyTheme(true);
          closeDialog();
          persist('Theme updated.');
        } }
      ]
    });
    $('#themeModeSel').value = state.prefs.theme || 'DARK';
    $('#hexInput').oninput = function () { var h = validHex(this.value); if (h) $('#hexSwatch').style.backgroundColor = h; };
    $('#hexResetBtn').onclick = function () { $('#hexInput').value = DEFAULT_HEX; $('#hexSwatch').style.backgroundColor = DEFAULT_HEX; };
  }

  function openNotificationSettings() {
    var quickOn = hasNative() && window.NativeNotes.isQuickNotificationEnabled ? window.NativeNotes.isQuickNotificationEnabled() : true;
    var body =
      '<label class="toggle-row"><span>Quick Capture Notification Bar</span><input type="checkbox" id="notifQuickChk"' + (quickOn ? ' checked' : '') + '></label>' +
      '<p class="dialog-copy">Create notes with Title + Body directly from your Android notification bar, and pin important notes to the notification shade.</p>';
    showDialog({
      icon: '&#128276;', eyebrow: 'NOTIFICATIONS', title: 'Notification Bar',
      body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Apply', primary: true, onClick: function () {
          var on = $('#notifQuickChk').checked;
          if (on && hasNative() && window.NativeNotes.requestNotificationPermission) {
            window.NativeNotes.requestNotificationPermission();
          }
          if (hasNative() && window.NativeNotes.syncNotifications) {
            var pinnedList = [];
            for (var i = 0; i < state.notes.length; i++) {
              var n = state.notes[i];
              if (n.pinnedNotif && !n.trashedAt && !n.archived && !n.hidden) {
                pinnedList.push({ id: n.id, title: n.title || 'Pinned note', body: plainText(n.content) || 'Tap to open' });
              }
            }
            window.NativeNotes.syncNotifications(on, JSON.stringify(pinnedList));
          }
          closeDialog();
          render();
          showToast(on ? 'Notification bar active.' : 'Quick capture bar off.');
        } }
      ]
    });
  }

  function openAboutSupport() {
    var devInfo = { release: 'Android', sdk: 'API', model: 'Device' };
    if (hasNative() && window.NativeNotes.getDeviceInfo) {
      try { devInfo = JSON.parse(window.NativeNotes.getDeviceInfo()); } catch (e) { }
    }
    var devLine = (devInfo.model || 'Android') + ' · Android ' + (devInfo.release || '') + ' (API ' + (devInfo.sdk || '') + ')';

    var body =
      '<div class="about-hero-box">' +
        '<div class="about-hero-title">Notes <span class="about-ver">v2.6.5</span></div>' +
        '<p class="dialog-copy">By <strong>Unique Select</strong></p>' +
        '<div class="about-device-pill">' + esc(devLine) + '</div>' +
        '<p class="dialog-copy">Offline-first Notes &amp; File Manager hybrid with encrypted Private Vault, notification capture, exact timers, and ZIP/7z export.</p>' +
      '</div>' +
      '<label class="dialog-label">Support via Cryptocurrency</label>' +
      '<select class="dialog-select" id="selectCryptoCoin">' +
        '<option value="btc">Bitcoin (BTC)</option>' +
        '<option value="bnb">Binance (BNB / BEP20)</option>' +
        '<option value="usdc">USDC (ERC20 / Polygon)</option>' +
        '<option value="usdt">USDT (TRC20 / BEP20)</option>' +
        '<option value="sol">Solana (SOL)</option>' +
        '<option value="matic">Polygon (POL / MATIC)</option>' +
        '<option value="trx">Tron (TRX)</option>' +
        '<option value="ltc">Litecoin (LTC)</option>' +
      '</select>' +
      '<div class="crypto-address-card">' +
        '<div class="crypto-coin-badge" id="cryptoBadge">' + CRYPTO_DATA.btc.network + '</div>' +
        '<div class="crypto-address-text" id="cryptoAddr">' + CRYPTO_DATA.btc.address + '</div>' +
        '<button class="hex-btn" id="btnCopyCrypto" type="button" style="margin-left:0">Copy Address</button>' +
      '</div>';

    showDialog({
      icon: '#', eyebrow: 'ABOUT & SUPPORT US', title: 'Unique Select',
      body: body,
      actions: [
        { label: 'GitHub Repo', onClick: function () { if (hasNative() && window.NativeNotes.openUrl) window.NativeNotes.openUrl(REPO_URL); } },
        { label: 'Close', primary: true, onClick: closeDialog }
      ]
    });

    $('#selectCryptoCoin').onchange = function () {
      var d = CRYPTO_DATA[this.value] || CRYPTO_DATA.btc;
      $('#cryptoBadge').textContent = d.network;
      $('#cryptoAddr').textContent = d.address;
    };
    $('#btnCopyCrypto').onclick = function () {
      if (hasNative() && window.NativeNotes.copyText) window.NativeNotes.copyText($('#cryptoAddr').textContent);
      showToast('Address copied.');
    };
  }

  // ---- Note Editor & Exact Timer (Seconds + Minutes + Hours + Datetime) ----
  function openEditor(note) {
    editingId = note ? note.id : null;
    var privDefault = isPrivateActive();
    var tsNow = now();
    editorNote = note ? clone(note) : {
      id: uid(), title: '', content: '', createdAt: tsNow, updatedAt: tsNow,
      folderId: folderId || '', pinned: false, pinnedNotif: false, pinOrder: 999,
      archived: false, hidden: false, isPrivate: privDefault, trashedAt: null,
      expiresAt: null, expireAction: 'archive', assets: []
    };
    editorNote.assets = editorNote.assets || [];

    var store = editorNote.isPrivate ? privateState : state;
    $('#editorHeading').textContent = note ? 'Edit Note' : 'New Note';
    $('#noteTitle').value = editorNote.title || '';
    var folderOpts = '<option value="">No folder</option>';
    for (var i = 0; i < store.folders.length; i++) {
      var f = store.folders[i];
      if (!f.trashedAt && !f.archived) folderOpts += '<option value="' + esc(f.id) + '">' + esc(f.name) + '</option>';
    }
    $('#editorFolder').innerHTML = folderOpts;
    $('#editorFolder').value = editorNote.folderId || '';
    $('#editorPin').classList.toggle('active', !!(editorNote.pinned || editorNote.pinnedNotif));
    $('#editorPin').textContent = (editorNote.pinned && editorNote.pinnedNotif) ? 'Pin: Both' : (editorNote.pinned ? 'Pin: Top' : (editorNote.pinnedNotif ? 'Pin: Bar' : 'Pin'));
    $('#editorPrivate').classList.toggle('active', !!editorNote.isPrivate);
    $('#editorPrivate').textContent = editorNote.isPrivate ? 'Private' : 'Normal';
    updateEditorTimer();
    $('#noteContent').innerHTML = hydrateContent(editorNote.content || '', editorNote.assets);
    $('#editorTimestamp').textContent = 'Created: ' + formatDateTimeSec(editorNote.createdAt);
    updateEditorCount();
    $('#editorScrim').classList.remove('hidden');
  }

  function hydrateContent(content, assets) {
    var holder = document.createElement('div');
    holder.innerHTML = sanitizeHtml(content);
    var nodes = $$('[data-asset-id]', holder);
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      var id = el.getAttribute('data-asset-id');
      var asset = null;
      for (var j = 0; j < assets.length; j++) if (assets[j].id === id) { asset = assets[j]; break; }
      if (!asset || !asset.path) { el.parentNode.removeChild(el); continue; }
      if (el.tagName === 'IMG') { el.src = attachmentUrl(asset); el.alt = asset.name || 'Image'; }
      else el.textContent = asset.name || 'Attachment';
    }
    return holder.innerHTML;
  }

  function dehydrateContent(content) {
    var holder = document.createElement('div');
    holder.innerHTML = sanitizeHtml(content);
    var imgs = $$('img', holder);
    for (var i = 0; i < imgs.length; i++) imgs[i].removeAttribute('src');
    var links = $$('a[data-asset-id]', holder);
    for (var j = 0; j < links.length; j++) links[j].removeAttribute('href');
    return sanitizeHtml(holder.innerHTML);
  }

  function saveEditor() {
    var title = $('#noteTitle').value.trim();
    var content = dehydrateContent($('#noteContent').innerHTML);
    if (!title && !plainText(content) && !(editorNote.assets || []).length) {
      showToast('Add a title, text, or attachment.'); return;
    }
    var targetPriv = $('#editorPrivate').classList.contains('active');
    var wasPriv = !!editorNote.isPrivate;
    editorNote.title = title;
    editorNote.content = content;
    editorNote.folderId = $('#editorFolder').value || null;
    editorNote.isPrivate = targetPriv;
    if (targetPriv) editorNote.pinnedNotif = false;
    editorNote.updatedAt = now();

    if (targetPriv) loadPrivateVaultFromDisk();
    if (editingId && wasPriv !== targetPriv) {
      var oldStore = wasPriv ? privateState : state;
      oldStore.notes = oldStore.notes.filter(function (x) { return x.id !== editingId; });
    }
    var dstStore = targetPriv ? privateState : state;
    var idx = -1;
    for (var i = 0; i < dstStore.notes.length; i++) if (dstStore.notes[i].id === editorNote.id) { idx = i; break; }
    if (idx >= 0) dstStore.notes[idx] = editorNote;
    else dstStore.notes.unshift(editorNote);

    closeEditor();
    persist(idx >= 0 ? 'Note updated.' : 'Note saved.');
  }

  function closeEditor() { $('#editorScrim').classList.add('hidden'); editingId = null; editorNote = null; }
  function updateEditorCount() { $('#editorCount').textContent = plainText($('#noteContent').innerHTML).length + ' chars'; }
  function updateEditorTimer() {
    var btn = $('#editorTimer');
    if (!btn || !editorNote) return;
    btn.classList.toggle('active', !!editorNote.expiresAt);
    btn.textContent = editorNote.expiresAt ? timeLeftLabel(editorNote.expiresAt) : 'Timer';
  }

  function openTimerDialog(item, kind) {
    var expiresAt = item.expiresAt || null;
    var localVal = expiresAt ? new Date(expiresAt - new Date(expiresAt).getTimezoneOffset() * 60000).toISOString().slice(0, 19) : '';
    var body =
      '<label class="dialog-label">Quick Preset or Exact Duration</label>' +
      '<select class="dialog-select" id="timerMode">' +
        '<option value="duration">Exact Duration (H : M : S)</option>' +
        '<option value="datetime">Exact Date &amp; Time</option>' +
        '<option value="none">No Timer (Clear)</option>' +
      '</select>' +
      '<div id="timerDurBox" class="row-3">' +
        '<div><label class="dialog-label">Hours</label><input class="dialog-input" id="tHours" type="number" min="0" value="0"></div>' +
        '<div><label class="dialog-label">Minutes</label><input class="dialog-input" id="tMins" type="number" min="0" value="0"></div>' +
        '<div><label class="dialog-label">Seconds</label><input class="dialog-input" id="tSecs" type="number" min="0" value="30"></div>' +
      '</div>' +
      '<div id="timerDtBox" class="hidden">' +
        '<label class="dialog-label">Target Date &amp; Time (with seconds)</label>' +
        '<input class="dialog-input" id="timerExactDt" type="datetime-local" step="1" value="' + esc(localVal) + '">' +
      '</div>' +
      '<label class="dialog-label">When Timer Expires</label>' +
      '<select class="dialog-select" id="timerAction">' +
        '<option value="archive">Move to Archive</option>' +
        '<option value="hide">Hide Item</option>' +
        '<option value="delete">Move to Trash</option>' +
      '</select>';

    showDialog({
      icon: '&#9207;', eyebrow: 'EXACT TIMER', title: kind === 'folder' ? 'Folder Timer' : 'Note Timer',
      body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Set Timer', primary: true, onClick: function () {
          var mode = $('#timerMode').value;
          var ts = null;
          if (mode === 'duration') {
            var h = parseInt($('#tHours').value || '0', 10) || 0;
            var m = parseInt($('#tMins').value || '0', 10) || 0;
            var s = parseInt($('#tSecs').value || '0', 10) || 0;
            var ms = (h * 3600 + m * 60 + s) * 1000;
            if (ms <= 0) { showToast('Enter at least 1 second.'); return; }
            ts = now() + ms;
          } else if (mode === 'datetime') {
            var parsed = new Date($('#timerExactDt').value).getTime();
            if (!isFinite(parsed) || parsed <= now()) { showToast('Choose a future time.'); return; }
            ts = parsed;
          }
          item.expiresAt = ts;
          item.expireAction = $('#timerAction').value;
          closeDialog();
          if (kind === 'folder') { item.updatedAt = now(); persist(ts ? 'Timer set.' : 'Timer cleared.'); }
          else updateEditorTimer();
        } }
      ]
    });
    $('#timerAction').value = item.expireAction || 'archive';
    if (expiresAt) $('#timerMode').value = 'datetime';
    function syncTimerMode() {
      var m = $('#timerMode').value;
      $('#timerDurBox').classList.toggle('hidden', m !== 'duration');
      $('#timerDtBox').classList.toggle('hidden', m !== 'datetime');
    }
    syncTimerMode();
    $('#timerMode').onchange = syncTimerMode;
  }

  function openFolderForm(folder) {
    var isEdit = !!folder;
    var coverHtml = folder ? (
      '<div class="cover-controls">' +
      (folder.cover && folder.cover.path ? '<img class="dialog-cover-preview" src="' + esc(attachmentUrl(folder.cover)) + '" alt="">' : '') +
      '<button class="dialog-input" id="chooseFolderCover" type="button">' + (folder.cover && folder.cover.path ? 'Replace Cover' : 'Add Cover Image') + '</button></div>'
    ) : '';
    showDialog({
      icon: '&#9635;', eyebrow: 'FOLDER', title: isEdit ? 'Edit Folder' : 'New Folder',
      body: '<input class="dialog-input" id="folderNameInput" maxlength="80" placeholder="Folder name" value="' + esc(folder ? folder.name : '') + '">' +
            '<input class="dialog-input" id="folderDescInput" maxlength="120" placeholder="Short description (optional)" value="' + esc(folder ? folder.description : '') + '">' +
            (isEdit ? '<p class="dialog-copy">Created: ' + esc(formatDateTimeSec(folder.createdAt)) + '</p>' : '') + coverHtml,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: isEdit ? 'Save' : 'Create', primary: true, onClick: function () {
          var name = $('#folderNameInput').value.trim();
          if (!name) { showToast('Enter a folder name.'); return; }
          var store = activeStore();
          var ts = now();
          var item = folder || {
            id: uid(), createdAt: ts, pinned: false, pinOrder: 999, hidden: false, archived: false,
            isPrivate: isPrivateActive(), trashedAt: null, expiresAt: null, expireAction: 'archive', attachments: []
          };
          item.name = name;
          item.description = $('#folderDescInput').value.trim();
          item.updatedAt = ts;
          if (!folder) store.folders.unshift(item);
          closeDialog();
          view = 'folders'; folderId = null; page = 0;
          persist(isEdit ? 'Folder updated.' : 'Folder created.');
        } }
      ]
    });
    if ($('#chooseFolderCover')) {
      $('#chooseFolderCover').onclick = function () {
        folder.name = $('#folderNameInput').value.trim() || folder.name;
        pendingFolderId = folder.id; pendingAttachmentKind = 'cover';
        closeDialog();
        if (hasNative()) window.NativeNotes.chooseAttachment('cover');
      };
    }
  }

  function openNoteActions(id) {
    var store = activeStore();
    var note = null;
    for (var i = 0; i < store.notes.length; i++) if (store.notes[i].id === id) { note = store.notes[i]; break; }
    if (!note) return;
    var inTrash = !!note.trashedAt;
    var opts = inTrash
      ? [['restore', 'Restore', 'primary'], ['delete', 'Delete Forever', 'danger']]
      : [
          ['edit', 'Edit Note', 'primary'],
          ['pinopt', 'Pin (Top / Bar / Both)', ''],
          ['priv', note.isPrivate ? 'Move to Normal' : 'Move to Private', ''],
          ['move', 'Move to Folder', ''],
          ['timer', 'Set Exact Timer', ''],
          ['archive', note.archived ? 'Unarchive' : 'Archive', ''],
          ['hide', note.hidden ? 'Unhide' : 'Hide', ''],
          ['select', 'Multi-Select', ''],
          ['share', 'Share', ''],
          ['delete', 'Move to Trash', 'danger']
        ];
    if (!inTrash && note.pinned) {
      opts.splice(2, 0, ['pinup', 'Move Pin Earlier', ''], ['pindn', 'Move Pin Later', '']);
    }
    var html = '<p class="dialog-copy">Created: ' + esc(formatDateTimeSec(note.createdAt)) + '</p><div class="action-list">';
    for (var j = 0; j < opts.length; j++) html += '<button class="' + opts[j][2] + '" data-na="' + opts[j][0] + '">' + opts[j][1] + '</button>';
    html += '</div>';
    showDialog({ icon: '&#8942;', eyebrow: 'NOTE ACTIONS', title: note.title || 'Untitled note', body: html, actions: [{ label: 'Close', onClick: closeDialog }] });
    var btns = $$('[data-na]');
    for (var b = 0; b < btns.length; b++) {
      btns[b].onclick = function () {
        var act = this.getAttribute('data-na');
        if (act === 'edit') { closeDialog(); openEditor(note); return; }
        if (act === 'pinopt') { openPinOptionsDialog(note, false); return; }
        if (act === 'pinup') { swapPinOrder('notes', note.id, -1); closeDialog(); persist('Moved pin up.'); return; }
        if (act === 'pindn') { swapPinOrder('notes', note.id, 1); closeDialog(); persist('Moved pin down.'); return; }
        if (act === 'timer') { openTimerDialog(note, 'note'); return; }
        if (act === 'share') { closeDialog(); if (hasNative()) window.NativeNotes.shareNote(note.title || 'Notes', note.content || ''); return; }
        if (act === 'select') { closeDialog(); selectMode = true; selectedKeys['note:' + note.id] = true; render(); return; }
        if (act === 'move') { selectedKeys = {}; selectedKeys['note:' + note.id] = true; bulkMoveSelected(); return; }
        if (act === 'priv') { moveItemsBetweenVaults({ notes: [note], folders: [], files: [] }, !note.isPrivate); closeDialog(); persist('Space updated.'); return; }
        if (act === 'archive') note.archived = !note.archived;
        else if (act === 'hide') note.hidden = !note.hidden;
        else if (act === 'restore') { note.trashedAt = null; note.archived = false; note.hidden = false; }
        else if (act === 'delete') {
          if (inTrash) store.notes = store.notes.filter(function (x) { return x.id !== id; });
          else { note.trashedAt = now(); note.pinnedNotif = false; }
        }
        note.updatedAt = now();
        closeDialog();
        persist('Note updated.');
      };
    }
  }

  function openFolderActions(id) {
    var store = activeStore();
    var folder = currentFolder(id, store);
    if (!folder) return;
    var inTrash = !!folder.trashedAt;
    var opts = inTrash
      ? [['restore', 'Restore', 'primary'], ['delete', 'Delete Forever', 'danger']]
      : [
          ['open', 'Open Folder', 'primary'],
          ['import', 'Import Device File', ''],
          ['edit', 'Edit Folder', ''],
          ['pin', folder.pinned ? 'Unpin Top' : 'Pin to Top', ''],
          ['priv', folder.isPrivate ? 'Move to Normal' : 'Move to Private', ''],
          ['timer', 'Set Exact Timer', ''],
          ['archive', folder.archived ? 'Unarchive' : 'Archive', ''],
          ['hide', folder.hidden ? 'Unhide' : 'Hide', ''],
          ['select', 'Multi-Select', ''],
          ['delete', 'Move to Trash', 'danger']
        ];
    if (!inTrash && folder.pinned) opts.splice(4, 0, ['pinup', 'Move Pin Earlier', ''], ['pindn', 'Move Pin Later', '']);
    var html = '<p class="dialog-copy">Created: ' + esc(formatDateTimeSec(folder.createdAt)) + '</p><div class="action-list">';
    for (var j = 0; j < opts.length; j++) html += '<button class="' + opts[j][2] + '" data-fa="' + opts[j][0] + '">' + opts[j][1] + '</button>';
    html += '</div>';
    showDialog({ icon: '&#9635;', eyebrow: 'FOLDER ACTIONS', title: folder.name, body: html, actions: [{ label: 'Close', onClick: closeDialog }] });
    var btns = $$('[data-fa]');
    for (var b = 0; b < btns.length; b++) {
      btns[b].onclick = function () {
        var act = this.getAttribute('data-fa');
        if (act === 'open') { closeDialog(); folderId = folder.id; view = 'notes'; filter = 'all'; folderSubTab = 'all'; page = 0; render(); return; }
        if (act === 'import') { closeDialog(); attachToFolder(folder); return; }
        if (act === 'edit') { closeDialog(); openFolderForm(folder); return; }
        if (act === 'timer') { openTimerDialog(folder, 'folder'); return; }
        if (act === 'select') { closeDialog(); selectMode = true; selectedKeys['folder:' + folder.id] = true; render(); return; }
        if (act === 'priv') { moveItemsBetweenVaults({ notes: [], folders: [folder], files: [] }, !folder.isPrivate); closeDialog(); persist('Folder moved.'); return; }
        if (act === 'pinup') { swapPinOrder('folders', folder.id, -1); closeDialog(); persist('Moved folder pin up.'); return; }
        if (act === 'pindn') { swapPinOrder('folders', folder.id, 1); closeDialog(); persist('Moved folder pin down.'); return; }
        if (act === 'pin') { if (!folder.pinned) folder.pinOrder = nextPinOrder(store.folders); folder.pinned = !folder.pinned; }
        else if (act === 'archive') folder.archived = !folder.archived;
        else if (act === 'hide') folder.hidden = !folder.hidden;
        else if (act === 'restore') { folder.trashedAt = null; folder.archived = false; folder.hidden = false; }
        else if (act === 'delete') {
          if (inTrash) {
            store.folders = store.folders.filter(function (x) { return x.id !== id; });
            for (var k = 0; k < store.notes.length; k++) if (store.notes[k].folderId === id) store.notes[k].folderId = null;
          } else folder.trashedAt = now();
        }
        folder.updatedAt = now();
        closeDialog();
        persist('Folder updated.');
      };
    }
  }

  function openFileActions(fid, fileId) {
    var store = activeStore();
    var folder = currentFolder(fid, store);
    if (!folder || !folder.attachments) return;
    var file = null;
    for (var i = 0; i < folder.attachments.length; i++) if (folder.attachments[i].id === fileId) { file = folder.attachments[i]; break; }
    if (!file) return;

    var opts = [
      ['open', 'Open File', 'primary'],
      ['save', 'Save to Device', ''],
      ['share', 'Share File', ''],
      ['priv', file.isPrivate ? 'Move to Normal' : 'Move to Private', ''],
      ['move', 'Move to Folder', ''],
      ['rename', 'Rename File', ''],
      ['select', 'Multi-Select', ''],
      ['delete', 'Remove File', 'danger']
    ];
    var html = '<p class="dialog-copy">Added: ' + esc(formatDateTimeSec(file.addedAt)) + '</p><div class="action-list">';
    for (var j = 0; j < opts.length; j++) html += '<button class="' + opts[j][2] + '" data-fia="' + opts[j][0] + '">' + opts[j][1] + '</button>';
    html += '</div>';
    showDialog({ icon: '&#8613;', eyebrow: 'FILE ACTIONS', title: file.name || 'File', body: html, actions: [{ label: 'Close', onClick: closeDialog }] });
    var btns = $$('[data-fia]');
    for (var b = 0; b < btns.length; b++) {
      btns[b].onclick = function () {
        var act = this.getAttribute('data-fia');
        if (act === 'open') { closeDialog(); if (hasNative()) window.NativeNotes.openAttachment(file.path, file.mimeType || 'application/octet-stream'); return; }
        if (act === 'share') { closeDialog(); if (hasNative()) window.NativeNotes.shareAttachment(file.path, file.mimeType || 'application/octet-stream', file.name || 'file'); return; }
        if (act === 'save') { closeDialog(); if (hasNative() && window.NativeNotes.saveAttachmentToDevice) window.NativeNotes.saveAttachmentToDevice(file.path, file.name || 'file', file.mimeType || 'application/octet-stream'); return; }
        if (act === 'select') { closeDialog(); selectMode = true; selectedKeys['file:' + folder.id + ':' + file.id] = true; render(); return; }
        if (act === 'move') { selectedKeys = {}; selectedKeys['file:' + folder.id + ':' + file.id] = true; bulkMoveSelected(); return; }
        if (act === 'rename') {
          showDialog({
            icon: '&#9998;', eyebrow: 'RENAME', title: 'Rename File',
            body: '<input class="dialog-input" id="renameFileInp" value="' + esc(file.name || '') + '">',
            actions: [
              { label: 'Cancel', onClick: closeDialog },
              { label: 'Rename', primary: true, onClick: function () {
                var nn = $('#renameFileInp').value.trim();
                if (!nn) { showToast('Enter a name.'); return; }
                file.name = nn; folder.updatedAt = now(); closeDialog(); persist('File renamed.');
              } }
            ]
          });
          return;
        }
        if (act === 'priv') { moveItemsBetweenVaults({ notes: [], folders: [], files: [{ folder: folder, file: file }] }, !file.isPrivate); closeDialog(); persist('File space updated.'); return; }
        if (act === 'delete') {
          folder.attachments = folder.attachments.filter(function (x) { return x.id !== file.id; });
          folder.updatedAt = now();
          closeDialog();
          persist('File removed.');
        }
      };
    }
  }

  function attachToFolder(folder) {
    var store = activeStore();
    var priv = isPrivateActive();
    if (!folder) {
      var candidates = [];
      for (var i = 0; i < store.folders.length; i++) if (!store.folders[i].trashedAt) candidates.push(store.folders[i]);
      if (!candidates.length) {
        var ts = now();
        var newF = { id: uid(), name: priv ? 'Private Files' : 'Files', description: 'Imported files', createdAt: ts, updatedAt: ts, pinned: false, pinOrder: 999, hidden: false, archived: false, isPrivate: priv, trashedAt: null, expiresAt: null, expireAction: 'archive', attachments: [] };
        store.folders.unshift(newF);
        persist();
        folder = newF;
      } else if (candidates.length === 1) {
        folder = candidates[0];
      } else {
        var opts = '';
        for (var c = 0; c < candidates.length; c++) opts += '<option value="' + esc(candidates[c].id) + '">' + esc(candidates[c].name) + '</option>';
        showDialog({
          icon: '&#8613;', eyebrow: 'IMPORT FILE', title: 'Choose Target Folder',
          body: '<select class="dialog-select" id="importTargetFolder">' + opts + '</select>',
          actions: [
            { label: 'Cancel', onClick: closeDialog },
            { label: 'Choose Files', primary: true, onClick: function () {
              var fid = $('#importTargetFolder').value;
              closeDialog();
              pendingAttachmentKind = 'folder-file'; pendingFolderId = fid;
              if (hasNative()) window.NativeNotes.chooseAttachment('folder-file');
            } }
          ]
        });
        return;
      }
    }
    pendingAttachmentKind = 'folder-file';
    pendingFolderId = folder.id;
    if (hasNative()) window.NativeNotes.chooseAttachment('folder-file');
  }

  function handleMore(action) {
    if (action === 'locks') openSecuritySettings();
    else if (action === 'theme') openThemeSettings();
    else if (action === 'notif') openNotificationSettings();
    else if (action === 'backup') {
      showDialog({
        icon: '&#8681;', eyebrow: 'BACKUP & RESTORE', title: 'Workspace Backup',
        body: '<p class="dialog-copy"><strong>Export Archive / Backup</strong> saves folders, notes, files, and a restorable <code>notes-export.json</code> manifest into ZIP (normal or AES-256/ZipCrypto encrypted) or 7z.</p>' +
              '<input class="dialog-input" id="restorePw" type="password" placeholder="Archive password (for encrypted ZIP / 7z)" autocomplete="off">' +
              '<div class="action-list"><button class="primary" id="btnFullExport">Export Full Workspace</button><button id="btnRestoreFile">Restore from File</button></div>',
        actions: [{ label: 'Close', onClick: closeDialog }]
      });
      $('#btnFullExport').onclick = function () { openExportArchiveDialog(false); };
      $('#btnRestoreFile').onclick = function () {
        var pw = $('#restorePw').value;
        closeDialog();
        if (hasNative()) window.NativeNotes.chooseBackup(pw);
      };
    } else if (action === 'trash') {
      var store = activeStore();
      var tn = 0, tf = 0;
      for (var i = 0; i < store.notes.length; i++) if (store.notes[i].trashedAt) tn++;
      for (var j = 0; j < store.folders.length; j++) if (store.folders[j].trashedAt) tf++;
      showDialog({
        icon: '&#9003;', eyebrow: 'TRASH & STORAGE', title: 'Trash & Storage',
        body: '<p class="dialog-copy">' + tn + ' deleted notes · ' + tf + ' deleted folders in current space.</p>' +
              '<div class="action-list"><button class="primary" id="goTrashNotes">View Trash Notes</button><button id="goTrashFolders">View Trash Folders</button></div>',
        actions: [{ label: 'Close', onClick: closeDialog }]
      });
      $('#goTrashNotes').onclick = function () { closeDialog(); view = 'notes'; filter = 'trash'; folderId = null; page = 0; render(); };
      $('#goTrashFolders').onclick = function () { closeDialog(); view = 'folders'; folderFilter = 'trash'; folderId = null; page = 0; render(); };
    } else if (action === 'about') {
      openAboutSupport();
    }
  }

  // ---- Native Callbacks ----
  window.onNativeAttachment = function (raw) {
    try {
      var res = JSON.parse(raw || '{}');
      if (!res.ok) { showToast(res.error || 'Import failed.'); return; }
      var items = res.batch ? res.batch : [res];
      var store = activeStore();
      if (pendingAttachmentKind === 'cover' && pendingFolderId) {
        var f = currentFolder(pendingFolderId, store);
        if (f && items[0]) {
          f.cover = { id: uid(), kind: 'image', path: items[0].path, name: items[0].name, mimeType: items[0].mimeType };
          f.updatedAt = now();
          persist('Folder cover updated.');
        }
        return;
      }
      if (pendingAttachmentKind === 'folder-file' && pendingFolderId) {
        var tf = currentFolder(pendingFolderId, store);
        if (tf) {
          tf.attachments = tf.attachments || [];
          var ts = now();
          for (var i = 0; i < items.length; i++) {
            tf.attachments.unshift({
              id: uid(), kind: 'file', path: items[i].path, name: items[i].name,
              mimeType: items[i].mimeType, isPrivate: !!tf.isPrivate, addedAt: ts
            });
          }
          tf.updatedAt = ts;
          persist(items.length + ' file(s) imported.');
        }
        return;
      }
      if (editorNote) {
        editorNote.assets = editorNote.assets || [];
        var ed = $('#noteContent');
        ed.focus();
        for (var j = 0; j < items.length; j++) {
          var it = items[j];
          var asset = { id: uid(), kind: it.kind === 'image' ? 'image' : 'file', path: it.path, name: it.name, mimeType: it.mimeType };
          editorNote.assets.push(asset);
          var html = asset.kind === 'image'
            ? '<p><img data-asset-id="' + asset.id + '" src="' + esc(attachmentUrl(asset)) + '" alt=""></p>'
            : '<p><a data-asset-id="' + asset.id + '">' + esc(asset.name) + '</a></p>';
          document.execCommand('insertHTML', false, html);
        }
        updateEditorCount();
      }
    } catch (e) { showToast('Could not attach file.'); }
  };

  window.onNativeError = function (msg) { showToast(msg || 'Operation failed.'); };
  window.onNativeToast = function (msg) { showToast(msg || 'Done.'); };

  window.beginBackupImport = function (token, totalLen) {
    if (!hasNative()) return;
    var chunks = [];
    var chunkSize = 48 * 1024;
    for (var offset = 0; offset < totalLen; offset += chunkSize) {
      chunks.push(window.NativeNotes.getBackupChunk(token, offset, chunkSize));
    }
    window.NativeNotes.clearBackupPayload(token);
    try {
      var data = JSON.parse(chunks.join(''));
      var importedNotes = (data.state && data.state.notes) ? data.state.notes : (data.notes || []);
      var importedFolders = (data.state && data.state.folders) ? data.state.folders : (data.folders || []);
      var folderIdMap = {};

      for (var i = 0; i < importedFolders.length; i++) {
        var f = importedFolders[i];
        var dst = f.isPrivate ? (loadPrivateVaultFromDisk(), privateState) : state;
        var existing = currentFolder(f.id, dst);
        if (!existing) {
          var newFid = f.id || uid();
          folderIdMap[f.id] = newFid;
          f.id = newFid;
          dst.folders.push(f);
        } else {
          folderIdMap[f.id] = existing.id;
        }
      }
      var added = 0;
      for (var j = 0; j < importedNotes.length; j++) {
        var n = importedNotes[j];
        var dstN = n.isPrivate ? (loadPrivateVaultFromDisk(), privateState) : state;
        var dup = false;
        for (var k = 0; k < dstN.notes.length; k++) {
          if (dstN.notes[k].id === n.id || (dstN.notes[k].title === n.title && dstN.notes[k].createdAt === n.createdAt)) { dup = true; break; }
        }
        if (!dup) {
          n.id = n.id || uid();
          if (n.folderId && folderIdMap[n.folderId]) n.folderId = folderIdMap[n.folderId];
          dstN.notes.unshift(n);
          added++;
        }
      }
      persist('Restored ' + added + ' note(s) and ' + importedFolders.length + ' folder(s).');
    } catch (e) { showToast('Invalid backup file.'); }
  };

  window.receiveSharedText = function (text) { openEditor(null); $('#noteContent').textContent = text; updateEditorCount(); };

  window.handleBackFromAndroid = function () {
    if (!$('#lockScrim').classList.contains('hidden')) return lockCancelable ? (closeLockScreen(), true) : true;
    if (document.body.classList.contains('searching')) { exitSearchMode(); return true; }
    if (!$('#dialogScrim').classList.contains('hidden')) { closeDialog(); return true; }
    if (!$('#editorScrim').classList.contains('hidden')) { closeEditor(); return true; }
    if (selectMode) { clearSelection(); render(); return true; }
    if (folderId) { folderId = null; view = 'folders'; page = 0; render(); return true; }
    if (view !== 'notes') { view = 'notes'; page = 0; render(); return true; }
    return false;
  };

  function enterSearchMode() {
    document.body.classList.add('searching');
    $('#searchDoneBtn').classList.remove('hidden');
    $('#sortButton').classList.add('hidden');
    $('#selectToggleBtn').classList.add('hidden');
  }

  function exitSearchMode() {
    document.body.classList.remove('searching');
    $('#searchDoneBtn').classList.add('hidden');
    $('#sortButton').classList.remove('hidden');
    $('#selectToggleBtn').classList.remove('hidden');
    $('#searchInput').blur();
  }

  // ---- Dialog Helpers ----
  function showDialog(cfg) {
    $('#dialogIcon').innerHTML = cfg.icon || '*';
    $('#dialogEyebrow').textContent = cfg.eyebrow || 'WORKSPACE';
    $('#dialogTitle').textContent = cfg.title || '';
    $('#dialogBody').innerHTML = cfg.body || '';
    var actBox = $('#dialogActions');
    actBox.innerHTML = '';
    var actions = cfg.actions || [];
    for (var i = 0; i < actions.length; i++) {
      (function (a) {
        var btn = document.createElement('button');
        btn.type = 'button';
        btn.textContent = a.label;
        if (a.primary) btn.className = 'primary';
        if (a.danger) btn.className = 'danger';
        btn.onclick = a.onClick;
        actBox.appendChild(btn);
      })(actions[i]);
    }
    $('#dialogScrim').classList.remove('hidden');
  }
  function closeDialog() { $('#dialogScrim').classList.add('hidden'); }

  // ---- Long-Press Binder with 14px tolerance (prevents false cancel + copy popup) ----
  function bindTapAndLongPress(el, onTap, onLongPress) {
    var timer = null;
    var fired = false;
    var sx = 0, sy = 0;
    function getXY(e) {
      if (e.touches && e.touches.length) return { x: e.touches[0].clientX, y: e.touches[0].clientY };
      return { x: e.clientX || 0, y: e.clientY || 0 };
    }
    function start(e) {
      var p = getXY(e);
      sx = p.x; sy = p.y;
      fired = false;
      clearTimeout(timer);
      timer = setTimeout(function () { fired = true; onLongPress(e); }, 450);
    }
    function move(e) {
      var p = getXY(e);
      var dx = p.x - sx, dy = p.y - sy;
      if (dx * dx + dy * dy > 196) clearTimeout(timer);
    }
    function cancel() { clearTimeout(timer); }
    el.addEventListener('touchstart', start);
    el.addEventListener('touchmove', move);
    el.addEventListener('touchend', cancel);
    el.addEventListener('touchcancel', cancel);
    el.addEventListener('mousedown', start);
    el.addEventListener('mousemove', move);
    el.addEventListener('mouseup', cancel);
    el.addEventListener('mouseleave', cancel);
    el.addEventListener('click', function (e) {
      if (fired) { e.preventDefault(); e.stopPropagation(); fired = false; return; }
      onTap(e);
    });
  }

  // ---- Event Wiring ----
  function wireEvents() {
    // Prevent Android copy/contextmenu popup outside text inputs & rich editor
    document.addEventListener('contextmenu', function (e) {
      var t = e.target;
      while (t && t !== document) {
        if (t.tagName === 'INPUT' || t.tagName === 'TEXTAREA' || (t.classList && t.classList.contains('rich-editor')) || (t.classList && t.classList.contains('crypto-address-text'))) {
          return;
        }
        t = t.parentNode;
      }
      e.preventDefault();
    });

    var segs = $$('.segment');
    for (var i = 0; i < segs.length; i++) {
      (function (btn) {
        var target = btn.getAttribute('data-view');
        bindTapAndLongPress(btn, function () {
          view = target;
          if (target !== 'notes') folderId = null;
          page = 0; clearSelection(); render();
        }, function () {
          if (target === 'notes' || target === 'folders') toggleWholePrivate(target);
        });
      })(segs[i]);
    }

    var chips = $$('#filterRow .filter-chip');
    for (var c = 0; c < chips.length; c++) {
      (function (chip) {
        var key = chip.getAttribute('data-filter');
        bindTapAndLongPress(chip, function () {
          if (view === 'folders') folderFilter = key; else filter = key;
          page = 0; clearSelection(); render();
        }, function () {
          toggleSectionPrivate(key);
        });
      })(chips[c]);
    }

    $('#btnSpaceExit').onclick = function () {
      wholePrivate = false;
      sectionPrivate = { all: false, pinned: false, hidden: false, archived: false, trash: false, folders: false };
      wipePrivateFromMemory();
      folderId = null; page = 0; clearSelection(); render();
      showToast('Returned to Standard Space');
    };
    $('#spacePillBtn').onclick = function () {
      if (isPrivateActive()) $('#btnSpaceExit').click();
      else toggleWholePrivate();
    };
    $('#btnLockNow').onclick = function () {
      sessionUnlocked = { app: false, whole: false, all: false, folders: false, pinned: false, hidden: false, archived: false, trash: false };
      wholePrivate = false;
      sectionPrivate = { all: false, pinned: false, hidden: false, archived: false, trash: false, folders: false };
      wipePrivateFromMemory();
      if (lockConfig.appLock) promptUnlock('app', 'Notes Locked', 'Verify to unlock workspace.', false, function () { render(); });
      else { render(); showToast('Private Vault locked.'); }
    };

    $('#searchInput').onfocus = enterSearchMode;
    $('#searchInput').oninput = function () { query = this.value; page = 0; render(); };
    $('#clearSearch').onclick = function () { query = ''; page = 0; render(); $('#searchInput').focus(); };
    $('#searchDoneBtn').onclick = function () { exitSearchMode(); render(); };

    $('#sortButton').onclick = function () {
      var idx = sortOrder.indexOf(state.prefs.sort || 'recent');
      state.prefs.sort = sortOrder[(idx + 1) % sortOrder.length];
      page = 0; persist();
    };
    $('#selectToggleBtn').onclick = function () {
      selectMode = !selectMode;
      if (!selectMode) selectedKeys = {};
      render();
    };
    $('#pagePrev').onclick = function () { if (page > 0) { page--; render(); } };
    $('#pageNext').onclick = function () { page++; render(); };

    $('#btnSecondaryAction').onclick = function () {
      if (view === 'folders' || folderId) attachToFolder(currentFolder(folderId));
      else openFolderForm();
    };
    $('#btnPrimaryAction').onclick = function () {
      if (view === 'folders') openFolderForm();
      else openEditor();
    };

    $('#selAllBtn').onclick = selectAllVisible;
    $('#selMoveBtn').onclick = bulkMoveSelected;
    $('#selPrivateBtn').onclick = bulkTogglePrivate;
    $('#selExportBtn').onclick = function () { openExportArchiveDialog(true); };
    $('#selDeleteBtn').onclick = bulkDeleteSelected;
    $('#selCancelBtn').onclick = function () { clearSelection(); render(); };

    // Content area clicks & long-press to enter multi-select
    var cardHoldTimer = null, cardHoldFired = false, csx = 0, csy = 0;
    function findCardKey(node, root) {
      while (node && node !== root) {
        if (node.getAttribute && (node.getAttribute('data-note-menu') || node.getAttribute('data-folder-menu') || node.getAttribute('data-file-menu'))) return null;
        if (node.getAttribute && node.getAttribute('data-item-key')) return node.getAttribute('data-item-key');
        node = node.parentNode;
      }
      return null;
    }
    function startCardHold(e) {
      cardHoldFired = false;
      clearTimeout(cardHoldTimer);
      var p = (e.touches && e.touches.length) ? e.touches[0] : e;
      csx = p.clientX || 0; csy = p.clientY || 0;
      var key = findCardKey(e.target, $('#contentArea'));
      if (!key) return;
      cardHoldTimer = setTimeout(function () {
        cardHoldFired = true;
        if (!selectMode) selectMode = true;
        toggleKeySelected(key);
      }, 460);
    }
    function moveCardHold(e) {
      var p = (e.touches && e.touches.length) ? e.touches[0] : e;
      var dx = (p.clientX || 0) - csx, dy = (p.clientY || 0) - csy;
      if (dx * dx + dy * dy > 196) clearTimeout(cardHoldTimer);
    }
    function cancelCardHold() { clearTimeout(cardHoldTimer); }
    $('#contentArea').addEventListener('touchstart', startCardHold);
    $('#contentArea').addEventListener('touchmove', moveCardHold);
    $('#contentArea').addEventListener('touchend', cancelCardHold);
    $('#contentArea').addEventListener('touchcancel', cancelCardHold);
    $('#contentArea').addEventListener('mousedown', startCardHold);
    $('#contentArea').addEventListener('mousemove', moveCardHold);
    $('#contentArea').addEventListener('mouseup', cancelCardHold);
    $('#contentArea').addEventListener('mouseleave', cancelCardHold);

    $('#contentArea').onclick = function (e) {
      if (cardHoldFired) { cardHoldFired = false; e.preventDefault(); return; }
      var t = e.target;
      var store = activeStore();
      while (t && t !== this) {
        if (t.getAttribute('data-note-menu')) { e.stopPropagation(); openNoteActions(t.getAttribute('data-note-menu')); return; }
        if (t.getAttribute('data-folder-menu')) { e.stopPropagation(); openFolderActions(t.getAttribute('data-folder-menu')); return; }
        if (t.getAttribute('data-file-menu')) { e.stopPropagation(); openFileActions(t.getAttribute('data-file-folder'), t.getAttribute('data-file-menu')); return; }
        if (t.getAttribute('data-more')) { handleMore(t.getAttribute('data-more')); return; }
        if (selectMode && t.getAttribute('data-item-key')) { toggleKeySelected(t.getAttribute('data-item-key')); return; }
        if (t.getAttribute('data-note-id')) {
          exitSearchMode();
          var nid = t.getAttribute('data-note-id');
          for (var i = 0; i < store.notes.length; i++) if (store.notes[i].id === nid) { openEditor(store.notes[i]); return; }
        }
        if (t.getAttribute('data-file-id')) {
          var fid = t.getAttribute('data-file-folder'), flid = t.getAttribute('data-file-id');
          var fld = currentFolder(fid, store);
          if (fld && fld.attachments) {
            for (var j = 0; j < fld.attachments.length; j++) {
              if (fld.attachments[j].id === flid) {
                if (hasNative()) window.NativeNotes.openAttachment(fld.attachments[j].path, fld.attachments[j].mimeType || 'application/octet-stream');
                return;
              }
            }
          }
        }
        if (t.getAttribute('data-folder-id')) {
          exitSearchMode();
          folderId = t.getAttribute('data-folder-id');
          view = 'notes'; filter = 'all'; folderSubTab = 'all'; query = ''; page = 0;
          render();
          return;
        }
        t = t.parentNode;
      }
    };

    // Editor controls
    $('#editorCancel').onclick = closeEditor;
    $('#saveNote').onclick = saveEditor;
    $('#editorPin').onclick = function () { if (editorNote) openPinOptionsDialog(editorNote, false); };
    $('#editorPrivate').onclick = function () {
      this.classList.toggle('active');
      this.textContent = this.classList.contains('active') ? 'Private' : 'Normal';
    };
    $('#editorTimer').onclick = function () { if (editorNote) openTimerDialog(editorNote, 'note'); };
    $('#noteContent').oninput = updateEditorCount;
    var fmtBtns = $$('.format-bar [data-command]');
    for (var f = 0; f < fmtBtns.length; f++) {
      fmtBtns[f].onclick = function () {
        document.execCommand(this.getAttribute('data-command'), false, this.getAttribute('data-value') || null);
        $('#noteContent').focus();
      };
    }
    $('#insertLink').onclick = function () {
      var sel = window.getSelection();
      richSelectionRange = sel && sel.rangeCount ? sel.getRangeAt(0).cloneRange() : null;
      showDialog({
        icon: '&#8599;', eyebrow: 'LINK', title: 'Insert Link',
        body: '<input class="dialog-input" id="linkUrlInp" type="url" placeholder="https://example.com">',
        actions: [
          { label: 'Cancel', onClick: closeDialog },
          { label: 'Insert', primary: true, onClick: function () {
            var u = $('#linkUrlInp').value.trim();
            if (!u) return;
            if (!/^[a-z]+:/i.test(u)) u = 'https://' + u;
            closeDialog(); $('#noteContent').focus();
            if (richSelectionRange) { var s = window.getSelection(); s.removeAllRanges(); s.addRange(richSelectionRange); }
            document.execCommand('createLink', false, u);
          } }
        ]
      });
    };
    $('#attachImage').onclick = function () { pendingAttachmentKind = 'image'; pendingFolderId = null; if (hasNative()) window.NativeNotes.chooseAttachment('image'); };
    $('#attachFile').onclick = function () { pendingAttachmentKind = 'file'; pendingFolderId = null; if (hasNative()) window.NativeNotes.chooseAttachment('file'); };
    $('#shareCurrent').onclick = function () { if (editorNote && hasNative()) window.NativeNotes.shareNote($('#noteTitle').value || 'Notes', $('#noteContent').innerHTML); };

    $('#dialogCloseX').onclick = closeDialog;
    $('#dialogScrim').onclick = function (e) { if (e.target === this) closeDialog(); };
    $('#lockCancelBtn').onclick = closeLockScreen;
    $('#lockBioBtn').onclick = function () {
      if (hasNative() && window.NativeNotes.requestBiometric) {
        window.NativeNotes.requestBiometric($('#lockTitle').textContent, $('#lockSubtitle').textContent, !!(lockConfig.hasPin || lockConfig.hasPassword));
      }
    };
    $('#lockUnlockBtn').onclick = function () {
      var attempt = $('#lockSecretInput').value;
      var type = (lockConfig.lockMethod === 'password' && lockConfig.hasPassword) || !lockConfig.hasPin ? 'password' : 'pin';
      if (hasNative() && window.NativeNotes.verifyLockSecret) {
        var r = JSON.parse(window.NativeNotes.verifyLockSecret(type, attempt));
        if (r.ok && lockCallback) { lockCallback(); return; }
      }
      showToast('Incorrect ' + (type === 'pin' ? 'PIN' : 'Password') + '.');
      $('#lockSecretInput').value = '';
    };

    // 1-second timer tick for exact second-level timers
    setInterval(function () { processExpiredItems(); }, 1000);
  }

  // ---- Init ----
  function init() {
    refreshLockConfig();
    if (lockConfig.appLock && !sessionUnlocked.app) {
      // Show lock screen immediately before loading/rendering workspace
      promptUnlock('app', 'Unlock Notes', 'App Lock is enabled.', false, function () { render(); });
    }
    openDb(function (err) {
      if (err) { showToast(err.message); return; }
      readWorkspace(function (stored) {
        if (stored && stored.notes && stored.folders) {
          state.notes = stored.notes;
          state.folders = stored.folders;
          if (stored.prefs) {
            state.prefs.sort = stored.prefs.sort || 'recent';
            state.prefs.theme = stored.prefs.theme || 'DARK';
            state.prefs.themeHex = stored.prefs.themeHex || DEFAULT_HEX;
          }
        }
        if (hasNative()) {
          if (window.NativeNotes.getTheme) state.prefs.theme = window.NativeNotes.getTheme() || state.prefs.theme;
          if (window.NativeNotes.getThemeHex) state.prefs.themeHex = window.NativeNotes.getThemeHex() || state.prefs.themeHex;
        }
        migrateLegacyPrivateItems();
        applyTheme(false);
        wireEvents();
        window.syncFromNativeQueue();
        syncNotificationsToNative();
        if (!lockConfig.appLock || sessionUnlocked.app) {
          render();
          processExpiredItems();
        }
      });
    });
  }

  init();
})();
