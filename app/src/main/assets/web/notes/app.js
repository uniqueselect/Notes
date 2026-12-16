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
  var state = {
    notes: [],
    folders: [],
    prefs: { sort: 'recent', theme: 'DARK', themeHex: DEFAULT_HEX, timeFormat: '12h' }
  };
  var advFilter = { category: '', tag: '', dateMode: 'all', customDate: '', timeWindow: 'all', onlyAssigned: false };

  var view = 'notes';          // 'notes' | 'articles' | 'pinned' | 'folders' | 'more'
  var filter = 'all';          // 'all' | 'hidden' | 'archived' | 'trash'
  var folderFilter = 'all';
  var folderId = null;
  var folderSubTab = 'all';
  var page = 0;
  var query = '';
  var universalSearch = false;

  var wholePrivate = false;
  var sectionPrivate = { all: false, articles: false, pinned: false, folders: false, hidden: false, archived: false, trash: false };
  var lockConfig = {
    appLock: false, lockMethod: 'pin', useBiometric: false,
    hasPin: false, hasPassword: false, biometricAvailable: false,
    sectionLocks: {}, sectionSecrets: {}
  };
  var sessionUnlocked = { app: false };
  var activeLockScope = 'app';
  var lockCallback = null;
  var lockCancelable = false;
  var secDraft = null;
  var secModalTab = 'private';

  var selectMode = false;
  var selectedKeys = {};
  var swapPickedId = null;

  var editingId = null;
  var editorNote = null;
  var editorPadLocked = false;
  var pendingAttachmentKind = 'image';
  var pendingFolderId = null;
  var richSelectionRange = null;
  var toastTimer = null;

  function hasNative() { return typeof window.NativeNotes !== 'undefined' && window.NativeNotes !== null; }

  // ---- Storage ----
  function openDb(cb) {
    var idb = window.indexedDB || window.webkitIndexedDB;
    if (!idb) { cb(new Error('Local storage is unavailable.')); return; }
    var req = idb.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = function () {
      if (!req.result.objectStoreNames.contains('workspace')) req.result.createObjectStore('workspace', { keyPath: 'id' });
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

  function migrateLegacyVaultIfPresent() {
    if (!hasNative() || !window.NativeNotes.consumeLegacyPrivateVault) return;
    try {
      var res = JSON.parse(window.NativeNotes.consumeLegacyPrivateVault());
      if (res.ok && res.hasData && res.data) {
        var parsed = JSON.parse(res.data);
        var pNotes = parsed.notes || [], pFolders = parsed.folders || [];
        for (var i = 0; i < pFolders.length; i++) {
          pFolders[i].isPrivate = true;
          if (!currentFolder(pFolders[i].id)) state.folders.push(pFolders[i]);
        }
        for (var j = 0; j < pNotes.length; j++) { pNotes[j].isPrivate = true; state.notes.push(pNotes[j]); }
        writeWorkspace();
      }
    } catch (e) { }
  }

  function persist(message) {
    writeWorkspace(function (err) {
      if (err) { showToast(err.message || 'Could not save changes.'); return; }
      syncNotificationsToNative();
      updateOverview();
      render();
      if (message) showToast(message);
    });
  }

  function currentFolder(id) {
    for (var i = 0; i < state.folders.length; i++) if (state.folders[i].id === id) return state.folders[i];
    return null;
  }

  // ---- Theme & Time ----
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
    var r = parseInt(hex.substr(1, 2), 16), g = parseInt(hex.substr(3, 2), 16), b = parseInt(hex.substr(5, 2), 16);
    var lum = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255;
    var onColor = lum > 0.62 ? '#11161f' : '#ffffff';
    var style = $('#dynamicTheme');
    if (!style) {
      style = document.createElement('style'); style.id = 'dynamicTheme';
      document.getElementsByTagName('head')[0].appendChild(style);
    }
    style.textContent =
      '.brand-mark span,.page-dot.active,.live-pill i{background:' + hex + ' !important;}' +
      '.primary-action,.save-button,.sel-btn.accent-fill,.dialog-actions button.primary,.card-selected .sel-check{background:' + hex + ' !important;border-color:' + hex + ' !important;color:' + onColor + ' !important;}' +
      '.more-icon,.more-card .value,.secondary-action span,.crypto-coin-badge,.swap-rank{color:' + hex + ' !important;}' +
      '.segment.active,.filter-chip.active,.tool-btn.active,.meta-toggle.active,.subtab-btn.active,.card-selected,.pill-btn,.swap-row.swap-picked,.lock-tab-btn.active{border-color:' + hex + ' !important;background:rgba(' + r + ',' + g + ',' + b + ',0.18) !important;}' +
      '.live-pill{border-color:rgba(' + r + ',' + g + ',' + b + ',0.45) !important;background:rgba(' + r + ',' + g + ',' + b + ',0.13) !important;}' +
      '.overview-card{border-color:rgba(' + r + ',' + g + ',' + b + ',0.32) !important;}' +
      '.dialog-input:focus,.dialog-select:focus,.search-box:focus-within{border-color:' + hex + ' !important;}';
    if (saveHex && hasNative()) {
      if (window.NativeNotes.setThemeHex) window.NativeNotes.setThemeHex(hex);
      if (window.NativeNotes.setTheme) window.NativeNotes.setTheme(state.prefs.theme);
    }
  }

  function formatDateTimeSec(ts) {
    if (!ts) return '--';
    var d = new Date(ts), months = ['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'];
    var h = d.getHours(), m = pad2(d.getMinutes()), s = pad2(d.getSeconds());
    var prefix = months[d.getMonth()] + ' ' + pad2(d.getDate()) + ', ';
    if ((state.prefs.timeFormat || '12h') === '12h') {
      var ap = h >= 12 ? 'PM' : 'AM', h12 = h % 12; if (h12 === 0) h12 = 12;
      return prefix + pad2(h12) + ':' + m + ':' + s + ' ' + ap;
    }
    return prefix + pad2(h) + ':' + m + ':' + s;
  }

  function timeLeftLabel(expiresAt) {
    var leftSec = Math.max(0, Math.ceil((expiresAt - now()) / 1000));
    if (leftSec < 60) return leftSec + 's';
    if (leftSec < 3600) return Math.floor(leftSec / 60) + 'm ' + pad2(leftSec % 60) + 's';
    if (leftSec < 86400) return Math.floor(leftSec / 3600) + 'h ' + pad2(Math.floor((leftSec % 3600) / 60)) + 'm';
    return Math.ceil(leftSec / 86400) + 'd';
  }

  function processExpiredItems() {
    var changed = false, list = state.notes.concat(state.folders);
    for (var i = 0; i < list.length; i++) {
      var item = list[i];
      if (!item.expiresAt || item.expiresAt > now() || item.trashedAt) continue;
      if (item.expireAction === 'hide') item.hidden = true;
      else if (item.expireAction === 'delete') item.trashedAt = now();
      else item.archived = true;
      item.expiresAt = null; item.updatedAt = now(); changed = true;
    }
    if (changed) { persist('Timer finished and moved item.'); return; }
    for (var j = 0; j < list.length; j++) {
      if (list[j].expiresAt && list[j].expiresAt > now() && !list[j].trashedAt) { render(); break; }
    }
  }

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
          if (!allowed[tag]) { while (child.firstChild) node.insertBefore(child.firstChild, child); node.removeChild(child); continue; }
          var attrs = [];
          for (var a = 0; a < child.attributes.length; a++) attrs.push(child.attributes[a].name);
          for (var k = 0; k < attrs.length; k++) {
            var name = attrs[k].toLowerCase(), val = child.getAttribute(attrs[k]) || '';
            if (name === 'data-asset-id' && (tag === 'IMG' || tag === 'A')) continue;
            if ((name === 'data-align' || name === 'data-width' || name === 'alt') && tag === 'IMG') continue;
            if (name === 'href' && tag === 'A' && /^(https?:|mailto:)/i.test(val)) continue;
            child.removeAttribute(attrs[k]);
          }
          if (tag === 'IMG' && !child.getAttribute('data-asset-id')) { node.removeChild(child); continue; }
          if (tag === 'A' && child.getAttribute('data-asset-id')) child.removeAttribute('href');
          walk(child);
        } else if (child.nodeType !== 3) node.removeChild(child);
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

  function showToast(msg) {
    var el = $('#toast'); el.textContent = msg; el.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { el.classList.remove('show'); }, 2200);
  }

  // ---- Notifications ----
  function syncNotificationsToNative() {
    if (!hasNative() || !window.NativeNotes.syncNotifications) return;
    var quickOn = window.NativeNotes.isQuickNotificationEnabled ? window.NativeNotes.isQuickNotificationEnabled() : true;
    var pinnedList = [];
    for (var i = 0; i < state.notes.length; i++) {
      var n = state.notes[i];
      if (n.pinnedNotif && !n.trashedAt && !n.archived && !n.hidden && !n.isPrivate) {
        pinnedList.push({ id: n.id, title: n.title || 'Pinned note', body: plainText(n.content) || 'Tap to open', sticky: n.notifSticky !== false });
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
          var qn = arr[i], ts = qn.createdAt || now();
          state.notes.unshift({
            id: uid(), title: qn.title || 'Quick Note',
            content: '<p>' + esc(qn.body || '').replace(/\n/g, '</p><p>') + '</p>',
            createdAt: ts, updatedAt: ts, folderId: null, kind: 'note',
            pinned: false, pinnedNotif: false, notifSticky: true, pinOrder: 999,
            assignedNumber: null, category: '', tags: '', featureImage: null,
            archived: false, hidden: false, isPrivate: false, trashedAt: null,
            expiresAt: null, expireAction: 'archive', assets: []
          });
          changed = true;
        }
      } catch (e) { }
    }
    if (window.NativeNotes.drainPendingNotifUnpins) {
      try {
        var ids = JSON.parse(window.NativeNotes.drainPendingNotifUnpins());
        for (var j = 0; j < ids.length; j++) {
          for (var k = 0; k < state.notes.length; k++) if (state.notes[k].id === ids[j]) { state.notes[k].pinnedNotif = false; state.notes[k].updatedAt = now(); changed = true; }
        }
      } catch (e) { }
    }
    if (changed) persist();
  };

  window.openNoteById = function (id) { for (var i = 0; i < state.notes.length; i++) if (state.notes[i].id === id) { openEditor(state.notes[i]); return; } };
  window.openNewNoteFromNotif = function () { wholePrivate = false; sectionPrivate = { all: false, articles: false, pinned: false, folders: false, hidden: false, archived: false, trash: false }; openEditor(null, 'note'); };

  // ---- Space & Sections ----
  function activeFilterKey() { return view === 'folders' ? folderFilter : filter; }
  function isPrivateActive() {
    if (wholePrivate) return true;
    if (view === 'articles') return !!sectionPrivate.articles;
    if (view === 'pinned') return !!sectionPrivate.pinned;
    if (view === 'folders') return !!sectionPrivate.folders || !!sectionPrivate[folderFilter];
    return !!sectionPrivate[filter];
  }

  function currentSectionLockScope(targetView, targetFilter) {
    var priv = wholePrivate || (targetView === 'articles' && sectionPrivate.articles) ||
      (targetView === 'pinned' && sectionPrivate.pinned) ||
      (targetView === 'folders' && (sectionPrivate.folders || sectionPrivate[targetFilter])) ||
      (targetView === 'notes' && sectionPrivate[targetFilter]);
    if (priv) {
      if (wholePrivate) return 'whole';
      if (targetView === 'articles') return 'articles';
      if (targetView === 'pinned') return 'pinned';
      if (targetView === 'folders') return (targetFilter && targetFilter !== 'all') ? targetFilter : 'folders';
      return targetFilter || 'all';
    }
    if (targetView === 'articles') return 'std_articles';
    if (targetView === 'pinned') return 'std_pinned';
    if (targetView === 'folders') return (targetFilter && targetFilter !== 'all') ? ('std_' + targetFilter) : 'std_folders';
    return 'std_' + (targetFilter || 'all');
  }

  function checkSectionAccess(targetView, targetFilter, onGranted) {
    var scope = currentSectionLockScope(targetView, targetFilter);
    var needLock = lockConfig.sectionLocks && lockConfig.sectionLocks[scope];
    if (needLock && !sessionUnlocked[scope]) {
      promptUnlock(scope, 'Section Locked', 'Verify credential for this section.', true, onGranted);
    } else {
      onGranted();
    }
  }

  function countAllFiles(privOnly) {
    var total = 0;
    for (var i = 0; i < state.folders.length; i++) {
      var f = state.folders[i]; if (f.trashedAt) continue;
      var atts = f.attachments || [];
      for (var j = 0; j < atts.length; j++) if (!!atts[j].isPrivate === privOnly) total++;
    }
    return total;
  }

  function updateOverview() {
    var priv = isPrivateActive();
    var nCount = 0, aCount = 0, fCount = 0;
    for (var i = 0; i < state.notes.length; i++) {
      var n = state.notes[i];
      if (!!n.isPrivate === priv && !n.trashedAt && !n.archived && !n.hidden) {
        if (n.kind === 'article') aCount++; else nCount++;
      }
    }
    for (var j = 0; j < state.folders.length; j++) {
      var f = state.folders[j];
      if (!!f.isPrivate === priv && !f.trashedAt && !f.archived && !f.hidden) fCount++;
    }
    $('#statNotes').textContent = String(nCount);
    $('#statArticles').textContent = String(aCount);
    $('#statFolders').textContent = String(fCount);
    $('#statFiles').textContent = String(countAllFiles(priv));

    var labelMap = { all: 'All', hidden: 'Hidden', archived: 'Archive', trash: 'Trash' };
    var selFolder = currentFolder(folderId);
    var titleText = 'Notes';
    if (view === 'more') titleText = 'Settings & Tools';
    else if (view === 'pinned') titleText = 'Pinned';
    else if (view === 'articles') titleText = labelMap[filter] + ' Articles';
    else if (view === 'folders') titleText = labelMap[folderFilter] + ' Folders';
    else if (selFolder) titleText = selFolder.name;
    else titleText = labelMap[filter] + ' Notes';

    if (universalSearch && query) titleText = 'Universal Search';
    $('#greetingTitle').textContent = (priv ? 'Private · ' : '') + titleText;
    $('#overviewEyebrow').textContent = priv ? 'PRIVATE SPACE (AES-256 GATE)' : 'STANDARD WORKSPACE';
    $('#spacePillLabel').textContent = priv ? 'PRIVATE' : 'STANDARD';
    $('#spaceSubtitle').textContent = (priv ? 'Private Space' : 'Standard Space') + ' · On Device';
    $('#btnSpaceExit').classList.toggle('hidden', !priv);
    $('#btnLockNow').classList.toggle('hidden', !(lockConfig.appLock || hasAnySectionLock() || priv));
    $('#overviewHint').textContent = selectMode ? (selectedCount() + ' selected') : (universalSearch ? 'Global search active' : 'Long-press tabs for Private');
    syncFilterCounts();
  }

  function syncFilterCounts() {
    var chips = $$('#filterRow .filter-chip');
    var isF = view === 'folders';
    var isArt = view === 'articles';
    var counts = { all: 0, hidden: 0, archived: 0, trash: 0 };
    var keys = ['all', 'hidden', 'archived', 'trash'];
    var list = isF ? state.folders : state.notes;

    for (var k = 0; k < keys.length; k++) {
      var key = keys[k];
      var secPriv = wholePrivate || !!sectionPrivate[key] || (isF && !!sectionPrivate.folders) || (isArt && !!sectionPrivate.articles);
      for (var i = 0; i < list.length; i++) {
        var item = list[i];
        if (!!item.isPrivate !== secPriv) continue;
        if (!isF && folderId && item.folderId !== folderId) continue;
        if (!isF && !folderId) {
          var itemIsArt = item.kind === 'article';
          if (isArt && !itemIsArt) continue;
          if (!isArt && itemIsArt) continue;
          if (key === 'all' && item.pinned && !item.trashedAt && !item.archived && !item.hidden) continue;
        }
        if (key === 'trash') { if (item.trashedAt) counts.trash++; }
        else if (key === 'archived') { if (!item.trashedAt && item.archived) counts.archived++; }
        else if (key === 'hidden') { if (!item.trashedAt && !item.archived && item.hidden) counts.hidden++; }
        else if (!item.trashedAt && !item.archived && !item.hidden) counts.all++;
      }
    }

    var active = activeFilterKey();
    for (var c = 0; c < chips.length; c++) {
      var chip = chips[c], ck = chip.getAttribute('data-filter');
      chip.classList.toggle('active', ck === active);
      chip.classList.toggle('priv-sec', !!sectionPrivate[ck] && !wholePrivate);
      var b = chip.querySelector('b');
      if (b) b.textContent = String(counts[ck] || 0);
    }
  }

  // ---- Chronological Rank + Universal Search + Filtering & Sorting ----
  function computeChronologicalRanks(priv) {
    var arr = [];
    for (var i = 0; i < state.notes.length; i++) {
      var n = state.notes[i];
      if (!!n.isPrivate === priv && !n.trashedAt) arr.push(n);
    }
    arr.sort(function (a, b) { return (b.createdAt || b.updatedAt || 0) - (a.createdAt || a.updatedAt || 0); });
    var map = {};
    for (var k = 0; k < arr.length; k++) map[arr[k].id] = k + 1;
    return map;
  }

  function noteMatchesAdv(note) {
    if (advFilter.category && (note.category || '').toLowerCase().indexOf(advFilter.category.toLowerCase()) < 0) return false;
    if (advFilter.tag && (note.tags || '').toLowerCase().indexOf(advFilter.tag.toLowerCase()) < 0) return false;
    if (advFilter.onlyAssigned && !(typeof note.assignedNumber === 'number' && note.assignedNumber > 0)) return false;
    var ts = note.createdAt || note.updatedAt || 0;
    if (advFilter.dateMode === 'today' && new Date(ts).toDateString() !== new Date().toDateString()) return false;
    if (advFilter.dateMode === 'week' && (now() - ts > 7 * 86400000)) return false;
    if (advFilter.dateMode === 'custom' && advFilter.customDate) {
      var d = new Date(ts), iso = d.getFullYear() + '-' + pad2(d.getMonth() + 1) + '-' + pad2(d.getDate());
      if (iso !== advFilter.customDate) return false;
    }
    if (advFilter.timeWindow !== 'all') {
      var hr = new Date(ts).getHours();
      if (advFilter.timeWindow === 'morning' && (hr < 6 || hr >= 12)) return false;
      if (advFilter.timeWindow === 'afternoon' && (hr < 12 || hr >= 18)) return false;
      if (advFilter.timeWindow === 'evening' && (hr >= 6 && hr < 18)) return false;
    }
    return true;
  }

  function comparePinnedOrder(a, b) {
    var oa = typeof a.pinOrder === 'number' ? a.pinOrder : 999999;
    var ob = typeof b.pinOrder === 'number' ? b.pinOrder : 999999;
    if (oa !== ob) return oa - ob;
    return (b.createdAt || b.updatedAt || 0) - (a.createdAt || a.updatedAt || 0);
  }

  function sortMixedItems(items) {
    var sortMode = state.prefs.sort || 'recent';
    items.sort(function (a, b) {
      if (sortMode === 'alpha') return (a.title || '').localeCompare(b.title || '');
      if (sortMode === 'alpha_desc') return (b.title || '').localeCompare(a.title || '');
      if (sortMode === 'created') return (a.createdAt || 0) - (b.createdAt || 0);
      if (sortMode === 'count_asc' || sortMode === 'count_desc') {
        var ca = (typeof a.assignedNumber === 'number' && a.assignedNumber > 0) ? a.assignedNumber : 9999999;
        var cb = (typeof b.assignedNumber === 'number' && b.assignedNumber > 0) ? b.assignedNumber : 9999999;
        if (ca !== cb) return sortMode === 'count_asc' ? (ca - cb) : (cb - ca);
      }
      return (b.createdAt || b.updatedAt || 0) - (a.createdAt || a.updatedAt || 0);
    });
  }

  function computeUniversalItems() {
    var priv = isPrivateActive();
    var q = query.toLowerCase();
    var items = [];
    for (var i = 0; i < state.notes.length; i++) {
      var n = state.notes[i];
      if (!!n.isPrivate !== priv) continue;
      if (!noteMatchesAdv(n)) continue;
      if (q) {
        var nf = currentFolder(n.folderId);
        var hay = ((n.title || '') + ' ' + plainText(n.content) + ' ' + (n.category || '') + ' ' + (n.tags || '') + ' ' + (nf ? nf.name : '') + ' ' + (n.assignedNumber || '')).toLowerCase();
        if (hay.indexOf(q) < 0) continue;
      }
      items.push({ kind: 'note', key: 'note:' + n.id, note: n, assignedNumber: n.assignedNumber, createdAt: n.createdAt || 0, updatedAt: n.updatedAt || 0, title: n.title || '' });
    }
    for (var j = 0; j < state.folders.length; j++) {
      var f = state.folders[j];
      if (!!f.isPrivate !== priv) continue;
      if (!q || ((f.name || '') + ' ' + (f.description || '') + ' ' + (f.assignedNumber || '')).toLowerCase().indexOf(q) >= 0) {
        if (!advFilter.onlyAssigned || (typeof f.assignedNumber === 'number' && f.assignedNumber > 0)) {
          items.push({ kind: 'folder', key: 'folder:' + f.id, folder: f, assignedNumber: f.assignedNumber, createdAt: f.createdAt || 0, updatedAt: f.updatedAt || 0, title: f.name || '' });
        }
      }
      var atts = f.attachments || [];
      for (var a = 0; a < atts.length; a++) {
        var fl = atts[a];
        if (!!fl.isPrivate !== priv) continue;
        if (!q || ((fl.name || '') + ' ' + (fl.mimeType || '') + ' ' + (fl.assignedNumber || '')).toLowerCase().indexOf(q) >= 0) {
          if (!advFilter.onlyAssigned || (typeof fl.assignedNumber === 'number' && fl.assignedNumber > 0)) {
            items.push({ kind: 'file', key: 'file:' + f.id + ':' + fl.id, folder: f, file: fl, assignedNumber: fl.assignedNumber, createdAt: fl.addedAt || 0, updatedAt: fl.addedAt || 0, title: fl.name || '' });
          }
        }
      }
    }
    sortMixedItems(items);
    return items;
  }

  function computePinnedSectionItems() {
    var priv = isPrivateActive();
    var q = query.toLowerCase();
    var items = [];
    for (var i = 0; i < state.notes.length; i++) {
      var n = state.notes[i];
      if (!!n.isPrivate !== priv || n.trashedAt || n.archived || n.hidden || (!n.pinned && !n.pinnedNotif)) continue;
      if (!noteMatchesAdv(n)) continue;
      if (q && ((n.title || '') + ' ' + plainText(n.content) + ' ' + (n.assignedNumber || '')).toLowerCase().indexOf(q) < 0) continue;
      items.push({ kind: 'note', key: 'note:' + n.id, note: n, pinOrder: n.pinOrder, assignedNumber: n.assignedNumber, createdAt: n.createdAt || 0, updatedAt: n.updatedAt || 0, title: n.title || '' });
    }
    for (var j = 0; j < state.folders.length; j++) {
      var f = state.folders[j];
      if (!!f.isPrivate === priv && !f.trashedAt && !f.archived && !f.hidden && f.pinned) {
        if (!q || ((f.name || '') + ' ' + (f.assignedNumber || '')).toLowerCase().indexOf(q) >= 0) {
          items.push({ kind: 'folder', key: 'folder:' + f.id, folder: f, pinOrder: f.pinOrder, assignedNumber: f.assignedNumber, createdAt: f.createdAt || 0, updatedAt: f.updatedAt || 0, title: f.name || '' });
        }
      }
      var atts = f.attachments || [];
      for (var a = 0; a < atts.length; a++) {
        var fl = atts[a];
        if (!!fl.isPrivate === priv && fl.pinned) {
          if (!q || ((fl.name || '') + ' ' + (fl.assignedNumber || '')).toLowerCase().indexOf(q) >= 0) {
            items.push({ kind: 'file', key: 'file:' + f.id + ':' + fl.id, folder: f, file: fl, pinOrder: fl.pinOrder, assignedNumber: fl.assignedNumber, createdAt: fl.addedAt || 0, updatedAt: fl.addedAt || 0, title: fl.name || '' });
          }
        }
      }
    }
    if ((state.prefs.sort || 'recent') === 'recent') items.sort(comparePinnedOrder);
    else sortMixedItems(items);
    return items;
  }

  function computeNotesOrFolderItems() {
    if (universalSearch) return computeUniversalItems();
    var priv = isPrivateActive();
    var isArt = view === 'articles';
    var selFolder = currentFolder(folderId);
    var items = [];

    if (selFolder && folderSubTab !== 'notes') {
      var files = selFolder.attachments || [];
      for (var fi = 0; fi < files.length; fi++) {
        var f = files[fi];
        if (!!f.isPrivate !== priv) continue;
        if (advFilter.onlyAssigned && !(typeof f.assignedNumber === 'number' && f.assignedNumber > 0)) continue;
        if (query && ((f.name || '') + ' ' + (f.assignedNumber || '')).toLowerCase().indexOf(query.toLowerCase()) < 0) continue;
        items.push({ kind: 'file', key: 'file:' + selFolder.id + ':' + f.id, folder: selFolder, file: f, assignedNumber: f.assignedNumber, updatedAt: f.addedAt || selFolder.updatedAt || 0, createdAt: f.addedAt || 0, title: f.name || 'File' });
      }
    }

    if (!selFolder || folderSubTab !== 'files') {
      for (var ni = 0; ni < state.notes.length; ni++) {
        var n = state.notes[ni];
        if (!!n.isPrivate !== priv) continue;
        if (folderId && n.folderId !== folderId) continue;
        if (!folderId) {
          var nIsArt = n.kind === 'article';
          if (isArt && !nIsArt) continue;
          if (!isArt && nIsArt) continue;
          // Pinned notes live in their dedicated Pinned section (unless hidden/archived/trashed)
          if (filter === 'all' && n.pinned && !n.trashedAt && !n.archived && !n.hidden) continue;
        }
        if (filter === 'trash') { if (!n.trashedAt) continue; }
        else {
          if (n.trashedAt) continue;
          if (filter === 'archived' && !n.archived) continue;
          if (filter === 'hidden' && (!n.hidden || n.archived)) continue;
          if (filter === 'all' && (n.archived || n.hidden)) continue;
        }
        if (!noteMatchesAdv(n)) continue;
        if (query) {
          var nf = currentFolder(n.folderId);
          var hay = ((n.title || '') + ' ' + plainText(n.content) + ' ' + (n.category || '') + ' ' + (n.tags || '') + ' ' + (nf ? nf.name : '') + ' ' + (n.assignedNumber || '')).toLowerCase();
          if (hay.indexOf(query.toLowerCase()) < 0) continue;
        }
        items.push({ kind: 'note', key: 'note:' + n.id, note: n, assignedNumber: n.assignedNumber, updatedAt: n.updatedAt || n.createdAt || 0, createdAt: n.createdAt || 0, title: n.title || '' });
      }
    }
    sortMixedItems(items);
    return items;
  }

  function computeFolderItems() {
    if (universalSearch) return computeUniversalItems();
    var priv = isPrivateActive();
    var list = [];
    for (var i = 0; i < state.folders.length; i++) {
      var f = state.folders[i];
      if (!!f.isPrivate !== priv) continue;
      if (folderFilter === 'trash') { if (!f.trashedAt) continue; }
      else {
        if (f.trashedAt) continue;
        if (folderFilter === 'hidden' && (!f.hidden || f.archived)) continue;
        if (folderFilter === 'archived' && !f.archived) continue;
        if (folderFilter === 'all' && (f.hidden || f.archived)) continue;
      }
      if (advFilter.onlyAssigned && !(typeof f.assignedNumber === 'number' && f.assignedNumber > 0)) continue;
      if (query && ((f.name || '') + ' ' + (f.description || '') + ' ' + (f.assignedNumber || '')).toLowerCase().indexOf(query.toLowerCase()) < 0) continue;
      list.push({ kind: 'folder', key: 'folder:' + f.id, folder: f, assignedNumber: f.assignedNumber, createdAt: f.createdAt || 0, updatedAt: f.updatedAt || 0, title: f.name || '' });
    }
    sortMixedItems(list);
    return list;
  }

  // ---- Rendering ----
  function render() {
    var shell = $('#appShell');
    shell.setAttribute('data-view', view);
    var segs = $$('.segment');
    for (var i = 0; i < segs.length; i++) segs[i].classList.toggle('active', segs[i].getAttribute('data-view') === view);

    var isMore = view === 'more';
    var showChips = view === 'notes' || view === 'articles' || view === 'folders';
    $('#toolbar').classList.toggle('hidden', isMore);
    $('#filterRow').classList.toggle('hidden', !showChips || universalSearch);
    $('#pager').classList.toggle('hidden', isMore);
    $('#bottomActions').classList.toggle('hidden', isMore || selectMode);
    $('#selectActions').classList.toggle('hidden', isMore || !selectMode);
    $('#selectToggleBtn').classList.toggle('active', selectMode);
    $('#universalSearchBtn').classList.toggle('active', universalSearch);

    $('#searchInput').placeholder = universalSearch ? ('Search all in ' + (isPrivateActive() ? 'Private' : 'Standard')) : (view === 'folders' ? 'Search folders' : 'Search');
    $('#searchInput').value = query;
    $('#clearSearch').classList.toggle('hidden', !query);

    var sortNames = { recent: 'Latest', created: 'Oldest', alpha: 'A-Z', alpha_desc: 'Z-A', count_asc: '# Asc', count_desc: '# Desc' };
    $('#sortLabel').textContent = sortNames[state.prefs.sort || 'recent'] || 'Filter';
    $('#sortButton').classList.toggle('active', hasActiveAdvFilter() || (state.prefs.sort && state.prefs.sort !== 'recent'));

    updateBottomButtons();
    updateOverview();

    if (universalSearch) renderUniversalList();
    else if (view === 'notes' || view === 'articles') renderNotesOrFolder();
    else if (view === 'pinned') renderPinnedSection();
    else if (view === 'folders') renderFolders();
    else renderMore();
  }

  function hasActiveAdvFilter() {
    return !!(advFilter.category || advFilter.tag || advFilter.dateMode !== 'all' || advFilter.timeWindow !== 'all' || advFilter.onlyAssigned);
  }

  function updateBottomButtons() {
    var sec = $('#btnSecondaryAction'), pri = $('#btnPrimaryAction');
    if (view === 'folders') { sec.innerHTML = '<span>&#8613;</span> Import File'; pri.innerHTML = '<span>+</span> New Folder'; }
    else if (view === 'articles') { sec.innerHTML = '<span>+</span> New Folder'; pri.innerHTML = '<span>+</span> New Article'; }
    else if (view === 'pinned') { sec.innerHTML = '<span>&#8645;</span> Reorder'; pri.innerHTML = '<span>+</span> New Note'; }
    else if (folderId) { sec.innerHTML = '<span>&#8613;</span> Import File'; pri.innerHTML = '<span>+</span> New Note'; }
    else { sec.innerHTML = '<span>+</span> New Folder'; pri.innerHTML = '<span>+</span> New Note'; }
  }

  function renderUniversalList() {
    var priv = isPrivateActive();
    var items = computeUniversalItems();
    renderItemGrid('Universal Search (' + (priv ? 'Private' : 'Standard') + ')', items, priv, '', '');
  }

  function renderPinnedSection() {
    var priv = isPrivateActive();
    var items = computePinnedSectionItems();
    var btn = items.length > 1 ? '<button class="subtab-btn" id="btnReorderPinned" style="margin-left:8px">Reorder / Swap</button>' : '';
    renderItemGrid((priv ? 'Private ' : '') + 'Pinned', items, priv, btn, 'Pin notes, articles, folders, or files to keep them here.');
    if ($('#btnReorderPinned')) $('#btnReorderPinned').onclick = function () { openReorderPinnedDialog(); };
  }

  function renderNotesOrFolder() {
    var priv = isPrivateActive();
    var selFolder = currentFolder(folderId);
    var items = computeNotesOrFolderItems();
    var headingTitle = selFolder ? esc(selFolder.name) : (({ all: 'All', hidden: 'Hidden', archived: 'Archive', trash: 'Trash' })[filter] + (view === 'articles' ? ' Articles' : ' Notes'));
    var subTabsHtml = selFolder ? (
      '<div class="folder-subtabs">' +
      '<button class="subtab-btn' + (folderSubTab === 'all' ? ' active' : '') + '" data-subtab="all">All</button>' +
      '<button class="subtab-btn' + (folderSubTab === 'notes' ? ' active' : '') + '" data-subtab="notes">Notes</button>' +
      '<button class="subtab-btn' + (folderSubTab === 'files' ? ' active' : '') + '" data-subtab="files">Files</button>' +
      '</div>'
    ) : '';
    renderItemGrid((priv ? 'Private ' : '') + headingTitle, items, priv, subTabsHtml, selFolder ? 'Create a note or import any device file here.' : null, selFolder);
    if ($('#folderBack')) $('#folderBack').onclick = function () { folderId = null; view = 'folders'; page = 0; render(); };
    var subBtns = $$('[data-subtab]');
    for (var s = 0; s < subBtns.length; s++) subBtns[s].onclick = function () { folderSubTab = this.getAttribute('data-subtab'); page = 0; render(); };
  }

  function renderFolders() {
    var priv = isPrivateActive();
    var items = computeFolderItems();
    renderItemGrid((priv ? 'Private ' : '') + 'Folders', items, priv, '', 'Group notes, articles, and imported device files.');
  }

  function renderItemGrid(titleHtml, items, priv, extraHeaderHtml, emptyText, selFolder) {
    var ranks = computeChronologicalRanks(priv);
    var pages = Math.max(1, Math.ceil(items.length / PAGE_SIZE));
    if (page >= pages) page = pages - 1;
    var pageItems = items.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE);
    var area = $('#contentArea');
    var rangeText = items.length ? ((page * PAGE_SIZE + 1) + '-' + Math.min((page + 1) * PAGE_SIZE, items.length) + ' of ' + items.length) : '0 items';

    area.innerHTML =
      '<div class="content-heading"><div class="content-heading-left">' +
      (selFolder ? '<button class="folder-back" id="folderBack">&lsaquo; Folders</button>' : '') +
      '<h2>' + titleHtml + '</h2>' + (extraHeaderHtml || '') +
      '</div><span class="result-total">' + rangeText + '</span></div>';

    if (pageItems.length) {
      var grid = document.createElement('div');
      grid.className = 'note-grid';
      var html = '';
      for (var k = 0; k < pageItems.length; k++) {
        var it = pageItems[k];
        if (it.kind === 'file') html += renderFileCard(it.folder, it.file, priv);
        else if (it.kind === 'folder') html += renderFolderCard(it.folder, priv);
        else html += renderNoteCard(it.note, priv, ranks);
      }
      grid.innerHTML = html;
      area.appendChild(grid);
    } else {
      var empty = document.createElement('div');
      empty.className = 'empty-state';
      empty.innerHTML =
        '<div class="empty-icon">' + (priv ? '&#128274;' : '&#10035;') + '</div>' +
        '<h3>' + (query || hasActiveAdvFilter() ? 'No matching items' : 'Nothing here yet') + '</h3>' +
        '<p>' + esc(emptyText || 'Tap + below to create, or long-press tabs/chips for Private Space.') + '</p>' +
        (selFolder ? '<button id="emptyImportBtn">Import File</button>' : (view === 'folders' ? '<button id="emptyFolderBtn">Create Folder</button>' : '<button id="emptyCreateBtn">' + (view === 'articles' ? 'New Article' : 'Create Note') + '</button>'));
      area.appendChild(empty);
      if ($('#emptyCreateBtn')) $('#emptyCreateBtn').onclick = function () { openEditor(null, view === 'articles' ? 'article' : 'note'); };
      if ($('#emptyImportBtn')) $('#emptyImportBtn').onclick = function () { attachToFolder(selFolder); };
      if ($('#emptyFolderBtn')) $('#emptyFolderBtn').onclick = function () { openFolderForm(); };
    }
    renderPager(items.length, pages);
  }

  function renderNoteCard(note, priv, ranks) {
    var key = 'note:' + note.id, selected = !!selectedKeys[key];
    var f = currentFolder(note.folderId);
    var numLabel = (typeof note.assignedNumber === 'number' && note.assignedNumber > 0) ? ('#' + note.assignedNumber) : (ranks[note.id] ? ('#' + ranks[note.id]) : '');
    var badges = '';
    if (numLabel) badges += '<span class="badge num">' + esc(numLabel) + '</span>';
    if (note.kind === 'article') badges += '<span class="badge cat">ART</span>';
    if (priv) badges += '<span class="badge priv">PRIV</span>';
    if (note.pinned) badges += '<span class="badge pin">TOP</span>';
    if (note.pinnedNotif) badges += '<span class="badge notif">BAR</span>';
    if (note.category) badges += '<span class="badge cat">' + esc(note.category) + '</span>';
    if (f && !folderId && !note.category) badges += '<span class="badge">' + esc(f.name) + '</span>';

    var img = (note.featureImage && note.featureImage.path) ? note.featureImage : null;
    var assets = note.assets || [];
    if (!img) for (var i = 0; i < assets.length; i++) if (assets[i].kind === 'image' && assets[i].path) { img = assets[i]; break; }
    var preview = plainText(note.content) || (note.tags ? ('Tags: ' + note.tags) : (assets.length ? (assets.length + ' attachment(s)') : 'Tap to edit...'));
    var imgHtml = img ? '<img class="card-image" src="' + esc(attachmentUrl(img)) + '" alt="">' : '';
    var footerRight = note.expiresAt ? ('T ' + timeLeftLabel(note.expiresAt)) : (note.tags ? ('#' + esc(note.tags.split(',')[0].trim())) : (assets.length ? (assets.length + ' file' + (assets.length === 1 ? '' : 's')) : ''));

    return '<article class="note-card' + (selected ? ' card-selected' : '') + '" data-item-key="' + esc(key) + '" data-note-id="' + esc(note.id) + '">' +
      '<div class="card-top"><div class="card-badges">' + badges + '</div>' +
      (selectMode ? '<span class="sel-check">' + (selected ? '&#10003;' : '') + '</span>' : '<button class="card-menu" data-note-menu="' + esc(note.id) + '" aria-label="Note actions">&#8942;</button>') +
      '</div><h3>' + esc(note.title || 'Untitled') + '</h3>' + imgHtml +
      '<div class="note-preview">' + esc(preview) + '</div>' +
      '<div class="card-bottom"><span>' + esc(formatDateTimeSec(note.createdAt || note.updatedAt)) + '</span><span>' + esc(footerRight) + '</span></div></article>';
  }

  function renderFolderCard(fld, priv) {
    var key = 'folder:' + fld.id, selected = !!selectedKeys[key];
    var noteCount = 0, fileCount = 0;
    for (var ni = 0; ni < state.notes.length; ni++) if (state.notes[ni].folderId === fld.id && !state.notes[ni].trashedAt && !!state.notes[ni].isPrivate === priv) noteCount++;
    var atts = fld.attachments || [];
    for (var ai = 0; ai < atts.length; ai++) if (!!atts[ai].isPrivate === priv) fileCount++;
    var cover = (fld.cover && fld.cover.path) ? '<img class="folder-cover" src="' + esc(attachmentUrl(fld.cover)) + '" alt="">' : '<div class="folder-symbol">&#9635;</div>';
    var badges = '';
    if (typeof fld.assignedNumber === 'number' && fld.assignedNumber > 0) badges += '<span class="badge num">#' + fld.assignedNumber + '</span>';
    if (priv) badges += '<span class="badge priv">PRIV</span>';
    if (fld.pinned) badges += '<span class="badge pin">TOP</span>';
    return '<article class="folder-card' + (selected ? ' card-selected' : '') + '" data-item-key="' + esc(key) + '" data-folder-id="' + esc(fld.id) + '">' +
      cover + '<div class="card-top"><div class="card-badges">' + badges + '</div>' +
      (selectMode ? '<span class="sel-check">' + (selected ? '&#10003;' : '') + '</span>' : '<button class="card-menu" data-folder-menu="' + esc(fld.id) + '" aria-label="Folder actions">&#8942;</button>') +
      '</div><h3>' + esc(fld.name || 'Untitled folder') + '</h3>' +
      '<p>' + noteCount + ' items · ' + fileCount + ' files</p>' +
      '<div class="card-bottom"><span>' + esc(formatDateTimeSec(fld.createdAt || fld.updatedAt)) + '</span><span>' + (fld.expiresAt ? ('T ' + timeLeftLabel(fld.expiresAt)) : '') + '</span></div></article>';
  }

  function renderFileCard(folder, file, priv) {
    var key = 'file:' + folder.id + ':' + file.id, selected = !!selectedKeys[key];
    var name = file.name || 'File', dot = name.lastIndexOf('.');
    var ext = dot > 0 ? name.slice(dot + 1).toUpperCase().slice(0, 6) : 'FILE';
    var badges = '';
    if (typeof file.assignedNumber === 'number' && file.assignedNumber > 0) badges += '<span class="badge num">#' + file.assignedNumber + '</span>';
    if (priv) badges += '<span class="badge priv">PRIV</span>';
    if (file.pinned) badges += '<span class="badge pin">TOP</span>';
    badges += '<span class="badge file">' + esc(ext) + '</span>';
    return '<article class="note-card' + (selected ? ' card-selected' : '') + '" data-item-key="' + esc(key) + '" data-file-id="' + esc(file.id) + '" data-file-folder="' + esc(folder.id) + '">' +
      '<div class="card-top"><div class="card-badges">' + badges + '</div>' +
      (selectMode ? '<span class="sel-check">' + (selected ? '&#10003;' : '') + '</span>' : '<button class="card-menu" data-file-menu="' + esc(file.id) + '" data-file-folder="' + esc(folder.id) + '" aria-label="File actions">&#8942;</button>') +
      '</div><h3>' + esc(name) + '</h3>' +
      '<div class="note-preview">' + esc(folder.name + ' · ' + (file.mimeType || 'File')) + '</div>' +
      '<div class="card-bottom"><span>' + esc(formatDateTimeSec(file.addedAt || folder.createdAt)) + '</span><span>Tap to open</span></div></article>';
  }

  function renderMore() {
    var area = $('#contentArea');
    var quickOn = hasNative() && window.NativeNotes.isQuickNotificationEnabled ? window.NativeNotes.isQuickNotificationEnabled() : false;
    var lockText = lockConfig.appLock ? ('App Lock: ' + (lockConfig.useBiometric ? 'Bio+' : '') + lockConfig.lockMethod.toUpperCase()) : (hasAnySectionLock() ? 'Section locks on' : 'Unlocked');
    var cards = [
      ['locks', '&#128274;', 'Security & Locks', 'App/section PINs, reset & biometrics', lockText],
      ['theme', '&#9681;', 'Theme & Time', '12h/24h clock, Dark/Light & HEX', (state.prefs.timeFormat || '12h').toUpperCase() + ' · ' + (state.prefs.themeHex || DEFAULT_HEX)],
      ['notif', '&#128276;', 'Notification Bar', 'Quick capture with title & sticky pins', quickOn ? 'Quick Bar: ON' : 'Quick Bar: OFF'],
      ['backup', '&#8681;', 'Backup & Export', 'Restore / Export ZIP or Counts .txt', 'On device'],
      ['faq', '?', 'FAQ & Guide', 'How to use every Notes feature (Q&A)', 'Help'],
      ['about', '#', 'About & Support', 'Unique Select · Repo & crypto support', 'Notes 2.6.7']
    ];
    area.innerHTML = '<div class="content-heading"><div class="content-heading-left"><h2>Settings &amp; Tools</h2></div><span class="result-total">Notes 2.6.7</span></div>';
    var grid = document.createElement('div'); grid.className = 'more-grid';
    var html = '';
    for (var c = 0; c < cards.length; c++) {
      var row = cards[c];
      html += '<button class="more-card" data-more="' + row[0] + '"><div><div class="more-icon">' + row[1] + '</div><h3>' + row[2] + '</h3><p>' + row[3] + '</p></div><span class="value">' + esc(row[4]) + '</span></button>';
    }
    grid.innerHTML = html; area.appendChild(grid);
  }

  function renderPager(total, pages) {
    var show = view !== 'more' && total > PAGE_SIZE;
    $('#pager').classList.toggle('hidden', !show);
    if (!show) return;
    var dots = Math.min(pages, 7), html = '';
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

  // ---- Security & Single-Prompt Biometrics ----
  function refreshLockConfig() {
    if (hasNative() && window.NativeNotes.getLockConfig) {
      try { lockConfig = JSON.parse(window.NativeNotes.getLockConfig()); } catch (e) { }
    }
  }

  function hasAnySectionLock() {
    var sec = lockConfig.sectionLocks || {};
    for (var k in sec) if (sec.hasOwnProperty(k) && sec[k]) return true;
    return false;
  }

  function scopeHasSecret(scope) {
    var map = lockConfig.sectionSecrets || {}, sc = map[scope] || {};
    return !!(sc.hasPin || sc.hasPass || lockConfig.hasPin || lockConfig.hasPassword);
  }

  function promptUnlock(scopeKey, title, subtitle, cancelable, onGranted) {
    activeLockScope = scopeKey || 'app';
    var map = lockConfig.sectionSecrets || {}, sc = map[activeLockScope] || {};
    var hasSecCustom = !!(sc.hasPin || sc.hasPass);
    var hasPin = hasSecCustom ? !!sc.hasPin : !!lockConfig.hasPin;
    var hasPass = hasSecCustom ? !!sc.hasPass : !!lockConfig.hasPassword;
    var hasAnyCred = hasPin || hasPass;
    var bioAvail = !!lockConfig.biometricAvailable;
    var method = lockConfig.lockMethod || 'pin';
    var tryBio = (lockConfig.useBiometric || method === 'biometric') && bioAvail;

    if (!hasAnyCred && !tryBio) { onGranted(); return; }

    lockCallback = function () { sessionUnlocked[activeLockScope] = true; closeLockScreen(); onGranted(); };
    lockCancelable = cancelable;

    $('#lockEyebrow').textContent = activeLockScope === 'app' ? 'APP LOCK' : 'SECTION LOCK';
    $('#lockTitle').textContent = title || 'Unlock Notes';
    $('#lockSecretInput').value = '';
    var usePass = hasSecCustom ? (!sc.hasPin && sc.hasPass) : (method === 'password' && hasPass);
    $('#lockSecretInput').type = usePass ? 'password' : 'tel';
    $('#lockSecretInput').placeholder = usePass ? 'Enter Password' : 'Enter PIN';
    $('#lockBioBtn').classList.toggle('hidden', !bioAvail);
    $('#lockCancelBtn').classList.toggle('hidden', !cancelable);
    $('#lockScrim').classList.remove('hidden');

    if (tryBio && hasNative() && window.NativeNotes.requestBiometric) {
      $('#lockSubtitle').textContent = 'Waiting for Biometric verification...';
      $('#lockInputWrap').classList.add('hidden');
      $('#lockUnlockBtn').classList.add('hidden');
      window.NativeNotes.requestBiometric(title || 'Unlock Notes', subtitle || 'Verify your identity', hasAnyCred);
    } else {
      $('#lockSubtitle').textContent = subtitle || 'Enter PIN or Password to unlock.';
      $('#lockInputWrap').classList.remove('hidden');
      $('#lockUnlockBtn').classList.remove('hidden');
      setTimeout(function () { $('#lockSecretInput').focus(); }, 60);
    }
  }

  function closeLockScreen() { $('#lockScrim').classList.add('hidden'); $('#lockSecretInput').value = ''; lockCallback = null; }

  window.onBiometricResult = function (ok, reason) {
    if (ok && lockCallback) { lockCallback(); return; }
    var map = lockConfig.sectionSecrets || {}, sc = map[activeLockScope] || {};
    var hasAnyCred = !!(sc.hasPin || sc.hasPass || lockConfig.hasPin || lockConfig.hasPassword);
    if (hasAnyCred) {
      $('#lockSubtitle').textContent = 'Enter PIN or Password to continue.';
      $('#lockInputWrap').classList.remove('hidden');
      $('#lockUnlockBtn').classList.remove('hidden');
      setTimeout(function () { $('#lockSecretInput').focus(); }, 60);
    } else {
      showToast('Set a backup PIN or Password in Security.');
      if (lockCancelable) closeLockScreen();
    }
  };

  window.onAppResumeLockCheck = function () {
    refreshLockConfig();
    if (lockConfig.appLock || isPrivateActive()) {
      sessionUnlocked = { app: false };
      if (isPrivateActive()) {
        wholePrivate = false;
        sectionPrivate = { all: false, articles: false, pinned: false, folders: false, hidden: false, archived: false, trash: false };
      }
      if (lockConfig.appLock) promptUnlock('app', 'Notes Locked', 'App Lock is enabled.', false, function () { render(); });
      else render();
    }
  };

  function enterPrivateScope(scopeKey, title, onReady) {
    var needLock = lockConfig.sectionLocks && lockConfig.sectionLocks[scopeKey];
    var proceed = function () {
      if (hasNative() && window.NativeNotes.openPrivateGate) {
        try {
          var gateRes = JSON.parse(window.NativeNotes.openPrivateGate());
          if (!gateRes.ok) { showToast(gateRes.error || 'Gate unlock failed.'); return; }
        } catch (e) { }
      }
      onReady();
    };
    if (needLock && !sessionUnlocked[scopeKey]) promptUnlock(scopeKey, title, 'Verify to open Private Space.', true, proceed);
    else proceed();
  }

  function toggleWholePrivate(targetView) {
    if (wholePrivate) {
      wholePrivate = false;
      sectionPrivate = { all: false, articles: false, pinned: false, folders: false, hidden: false, archived: false, trash: false };
      if (targetView) view = targetView;
      folderId = null; page = 0; clearSelection(); render(); showToast('Returned to Standard Space'); return;
    }
    var lockKey = (targetView === 'articles' || targetView === 'pinned' || targetView === 'folders')
      ? ((lockConfig.sectionLocks && lockConfig.sectionLocks[targetView] && !lockConfig.sectionLocks.whole) ? targetView : 'whole')
      : 'whole';
    enterPrivateScope(lockKey, 'Private Space', function () {
      wholePrivate = true; if (targetView) view = targetView;
      folderId = null; page = 0; clearSelection(); render(); showToast('Private Space active');
    });
  }

  function toggleSectionPrivate(secKey) {
    if (wholePrivate) { showToast('Whole Private Space is active. Tap Private × to exit.'); return; }
    if (sectionPrivate[secKey]) {
      sectionPrivate[secKey] = false;
      if (view === 'folders') folderFilter = secKey; else filter = secKey;
      page = 0; clearSelection(); render(); showToast('Standard ' + secKey); return;
    }
    enterPrivateScope(secKey, 'Private ' + secKey, function () {
      sectionPrivate[secKey] = true;
      if (view === 'folders') folderFilter = secKey; else filter = secKey;
      page = 0; clearSelection(); render(); showToast('Private ' + secKey + ' active');
    });
  }

  // ---- Pinning (Top, Multi-Pinned Sticky Notification Bar, Both) & Tap-to-Swap Reorder ----
  function nextPinOrder() {
    var max = 0, list = state.notes.concat(state.folders);
    for (var i = 0; i < list.length; i++) if (list[i].pinned && typeof list[i].pinOrder === 'number' && list[i].pinOrder >= max) max = list[i].pinOrder + 1;
    return max;
  }

  function openPinOptionsDialog(item, itemKind) {
    var canNotif = itemKind === 'note';
    var stickyChecked = item.notifSticky !== false ? ' checked' : '';
    var body =
      (canNotif ? '<label class="toggle-row"><span>Sticky Notification (Non-dismissible)</span><input type="checkbox" id="pinStickyChk"' + stickyChecked + '></label>' : '') +
      '<div class="action-list">' +
        '<button class="primary" data-pinopt="top">Pin to Top</button>' +
        (canNotif ? '<button class="primary" data-pinopt="notif">Pin to Notification</button>' : '') +
        (canNotif ? '<button class="primary" data-pinopt="both">Pin to Both</button>' : '') +
        '<button class="danger" data-pinopt="none">Unpin All</button>' +
      '</div>';
    showDialog({ icon: '&#9733;', eyebrow: 'PIN OPTIONS', title: item.title || item.name || 'Pin', body: body, actions: [{ label: 'Close', onClick: closeDialog }] });
    var btns = $$('[data-pinopt]');
    for (var i = 0; i < btns.length; i++) {
      btns[i].onclick = function () {
        var opt = this.getAttribute('data-pinopt');
        var isSticky = $('#pinStickyChk') ? $('#pinStickyChk').checked : true;
        if (opt === 'top') {
          if (!item.pinned) item.pinOrder = nextPinOrder();
          item.pinned = true; if (canNotif) item.pinnedNotif = false;
        } else if (opt === 'notif') {
          if (isPrivateActive() || item.isPrivate) { showToast('Private items stay off the notification bar.'); return; }
          item.pinned = false; item.pinnedNotif = true; item.notifSticky = isSticky;
          if (hasNative() && window.NativeNotes.requestNotificationPermission) window.NativeNotes.requestNotificationPermission();
        } else if (opt === 'both') {
          if (isPrivateActive() || item.isPrivate) { showToast('Private items stay off the notification bar.'); return; }
          if (!item.pinned) item.pinOrder = nextPinOrder();
          item.pinned = true; item.pinnedNotif = true; item.notifSticky = isSticky;
          if (hasNative() && window.NativeNotes.requestNotificationPermission) window.NativeNotes.requestNotificationPermission();
        } else {
          item.pinned = false; if (canNotif) item.pinnedNotif = false;
        }
        item.updatedAt = now(); closeDialog();
        if (editorNote && item === editorNote) {
          $('#editorPin').classList.toggle('active', !!(editorNote.pinned || editorNote.pinnedNotif));
          $('#editorPin').textContent = (editorNote.pinned && editorNote.pinnedNotif) ? 'Pin: Both' : (editorNote.pinned ? 'Pin: Top' : (editorNote.pinnedNotif ? 'Pin: Bar' : 'Pin'));
          showToast('Pin mode set. Tap Save to apply.');
        } else { persist('Pin updated.'); }
      };
    }
  }

  function openReorderPinnedDialog() {
    var pinnedItems = computePinnedSectionItems();
    for (var n = 0; n < pinnedItems.length; n++) {
      var obj = pinnedItems[n].note || pinnedItems[n].folder || pinnedItems[n].file;
      obj.pinOrder = n;
    }
    var rows = '';
    for (var k = 0; k < pinnedItems.length; k++) {
      var it = pinnedItems[k], objRef = it.note || it.folder || it.file;
      var idVal = it.key;
      var pickedCls = swapPickedId === idVal ? ' swap-picked' : '';
      var assignBadge = (typeof objRef.assignedNumber === 'number' && objRef.assignedNumber > 0) ? (' (#' + objRef.assignedNumber + ')') : '';
      rows += '<div class="swap-row' + pickedCls + '" data-swap-pick="' + esc(idVal) + '">' +
        '<div class="swap-row-main"><span class="swap-rank">#' + (k + 1) + '</span><span class="swap-title">' + esc((it.title || 'Untitled') + assignBadge) + '</span></div>' +
        '<div class="swap-btns">' +
          '<button type="button" data-swap-top="' + esc(idVal) + '">Top</button>' +
          '<button type="button" data-swap-up="' + esc(idVal) + '">&#9650;</button>' +
          '<button type="button" data-swap-dn="' + esc(idVal) + '">&#9660;</button>' +
        '</div></div>';
    }
    showDialog({
      icon: '&#8645;', eyebrow: 'TAP TO SWAP OR MOVE', title: 'Reorder Pinned',
      body: '<p class="dialog-copy">' + (swapPickedId ? 'Tap another row to swap positions.' : 'Tap any row to swap, or use Top / ▲ / ▼.') + '</p><div class="trash-folder-list">' + (rows || '<p class="dialog-copy">No pinned items.</p>') + '</div>',
      actions: [{ label: 'Done', primary: true, onClick: function () { swapPickedId = null; closeDialog(); persist('Pinned order saved.'); } }]
    });

    function objByKey(key) {
      for (var i = 0; i < pinnedItems.length; i++) if (pinnedItems[i].key === key) return pinnedItems[i].note || pinnedItems[i].folder || pinnedItems[i].file;
      return null;
    }
    function swapKeys(kA, kB) {
      var a = objByKey(kA), b = objByKey(kB); if (!a || !b) return;
      var t = a.pinOrder; a.pinOrder = b.pinOrder; b.pinOrder = t;
    }

    var picks = $$('[data-swap-pick]');
    for (var p = 0; p < picks.length; p++) {
      picks[p].onclick = function (e) {
        if (e.target.tagName === 'BUTTON') return;
        var id = this.getAttribute('data-swap-pick');
        if (!swapPickedId) { swapPickedId = id; openReorderPinnedDialog(); }
        else if (swapPickedId === id) { swapPickedId = null; openReorderPinnedDialog(); }
        else { swapKeys(swapPickedId, id); swapPickedId = null; openReorderPinnedDialog(); }
      };
    }
    var tops = $$('[data-swap-top]');
    for (var t = 0; t < tops.length; t++) tops[t].onclick = function (e) {
      e.stopPropagation(); var id = this.getAttribute('data-swap-top');
      for (var i = 0; i < pinnedItems.length; i++) (pinnedItems[i].note || pinnedItems[i].folder || pinnedItems[i].file).pinOrder = (pinnedItems[i].key === id) ? -1 : i + 1;
      swapPickedId = null; openReorderPinnedDialog();
    };
    var ups = $$('[data-swap-up]');
    for (var u = 0; u < ups.length; u++) ups[u].onclick = function (e) {
      e.stopPropagation(); var id = this.getAttribute('data-swap-up');
      for (var i = 1; i < pinnedItems.length; i++) if (pinnedItems[i].key === id) { swapKeys(id, pinnedItems[i - 1].key); break; }
      swapPickedId = null; openReorderPinnedDialog();
    };
    var dns = $$('[data-swap-dn]');
    for (var d = 0; d < dns.length; d++) dns[d].onclick = function (e) {
      e.stopPropagation(); var id = this.getAttribute('data-swap-dn');
      for (var i = 0; i < pinnedItems.length - 1; i++) if (pinnedItems[i].key === id) { swapKeys(id, pinnedItems[i + 1].key); break; }
      swapPickedId = null; openReorderPinnedDialog();
    };
  }

  // ---- Multi-Select, Contextual Delete All & Export Counts/Titles .txt ----
  function selectedCount() { var c = 0; for (var k in selectedKeys) if (selectedKeys.hasOwnProperty(k) && selectedKeys[k]) c++; return c; }
  function clearSelection() { selectedKeys = {}; selectMode = false; }
  function toggleKeySelected(key) { if (selectedKeys[key]) delete selectedKeys[key]; else selectedKeys[key] = true; render(); }

  function getCurrentSectionKeys() {
    var items = universalSearch ? computeUniversalItems()
      : (view === 'pinned' ? computePinnedSectionItems()
      : (view === 'folders' ? computeFolderItems() : computeNotesOrFolderItems()));
    var keys = [];
    for (var i = 0; i < items.length; i++) keys.push(items[i].key);
    return keys;
  }

  function selectAllInSection() {
    var keys = getCurrentSectionKeys();
    if (!keys.length) return;
    var allSel = true;
    for (var a = 0; a < keys.length; a++) if (!selectedKeys[keys[a]]) { allSel = false; break; }
    for (var b = 0; b < keys.length; b++) { if (allSel) delete selectedKeys[keys[b]]; else selectedKeys[keys[b]] = true; }
    render();
    showToast(allSel ? 'Cleared selection' : ('Selected all ' + keys.length + ' in section'));
  }

  function gatherSelectedItems() {
    var notes = [], folders = [], files = [];
    for (var k in selectedKeys) {
      if (!selectedKeys.hasOwnProperty(k) || !selectedKeys[k]) continue;
      var parts = k.split(':');
      if (parts[0] === 'note') {
        for (var i = 0; i < state.notes.length; i++) if (state.notes[i].id === parts[1]) notes.push(state.notes[i]);
      } else if (parts[0] === 'folder') {
        for (var j = 0; j < state.folders.length; j++) if (state.folders[j].id === parts[1]) folders.push(state.folders[j]);
      } else if (parts[0] === 'file') {
        var f = currentFolder(parts[1]);
        if (f && f.attachments) for (var a = 0; a < f.attachments.length; a++) if (f.attachments[a].id === parts[2]) files.push({ folder: f, file: f.attachments[a] });
      }
    }
    return { notes: notes, folders: folders, files: files };
  }

  function bulkMoveSelected() {
    var sel = gatherSelectedItems();
    if (!sel.notes.length && !sel.files.length) { showToast('Select notes, articles, or files to move.'); return; }
    var priv = isPrivateActive(), opts = '<option value="">No folder (root)</option>';
    for (var i = 0; i < state.folders.length; i++) {
      var f = state.folders[i];
      if (!f.trashedAt && !!f.isPrivate === priv) opts += '<option value="' + esc(f.id) + '">' + esc(f.name) + '</option>';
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
            var tf = currentFolder(targetId);
            if (tf) {
              tf.attachments = tf.attachments || [];
              for (var j = 0; j < sel.files.length; j++) {
                var pair = sel.files[j];
                if (pair.folder.id !== tf.id) {
                  pair.folder.attachments = (pair.folder.attachments || []).filter(function (x) { return x.id !== pair.file.id; });
                  tf.attachments.push(pair.file); tf.updatedAt = now();
                }
              }
            }
          }
          clearSelection(); closeDialog(); persist('Items moved.');
        } }
      ]
    });
  }

  function moveFolderPrivacy(folder, toPrivate) {
    folder.isPrivate = toPrivate; folder.updatedAt = now();
    var atts = folder.attachments || [];
    for (var i = 0; i < atts.length; i++) atts[i].isPrivate = toPrivate;
    for (var j = 0; j < state.notes.length; j++) {
      if (state.notes[j].folderId === folder.id) {
        state.notes[j].isPrivate = toPrivate; if (toPrivate) state.notes[j].pinnedNotif = false; state.notes[j].updatedAt = now();
      }
    }
  }

  function bulkTogglePrivate() {
    var sel = gatherSelectedItems();
    if (!sel.notes.length && !sel.folders.length && !sel.files.length) { showToast('Nothing selected.'); return; }
    var toPrivate = !isPrivateActive();
    for (var i = 0; i < sel.notes.length; i++) { sel.notes[i].isPrivate = toPrivate; if (toPrivate) sel.notes[i].pinnedNotif = false; sel.notes[i].updatedAt = now(); }
    for (var j = 0; j < sel.files.length; j++) { sel.files[j].file.isPrivate = toPrivate; sel.files[j].folder.updatedAt = now(); }
    for (var k = 0; k < sel.folders.length; k++) moveFolderPrivacy(sel.folders[k], toPrivate);
    clearSelection(); persist(toPrivate ? 'Moved to Private Space.' : 'Moved to Standard Space.');
  }

  function sectionDisplayName() {
    var fMap = { all: 'All', hidden: 'Hidden', archived: 'Archive', trash: 'Trash' };
    var prefix = isPrivateActive() ? 'Private ' : '';
    if (view === 'pinned') return prefix + 'Pinned';
    if (view === 'folders') return prefix + fMap[folderFilter] + ' Folders';
    if (view === 'articles') return prefix + fMap[filter] + ' Articles';
    return prefix + fMap[filter] + ' Notes';
  }

  function deleteItemsByKeys(keys, permanent) {
    var i, j, k;
    for (i = 0; i < keys.length; i++) {
      var parts = keys[i].split(':');
      if (parts[0] === 'note') {
        if (permanent) state.notes = state.notes.filter(function (x) { return x.id !== parts[1]; });
        else for (j = 0; j < state.notes.length; j++) if (state.notes[j].id === parts[1]) { state.notes[j].trashedAt = now(); state.notes[j].pinnedNotif = false; state.notes[j].updatedAt = now(); }
      } else if (parts[0] === 'folder') {
        if (permanent) {
          state.folders = state.folders.filter(function (x) { return x.id !== parts[1]; });
          for (k = 0; k < state.notes.length; k++) if (state.notes[k].folderId === parts[1]) state.notes[k].folderId = null;
        } else for (j = 0; j < state.folders.length; j++) if (state.folders[j].id === parts[1]) { state.folders[j].trashedAt = now(); state.folders[j].updatedAt = now(); }
      } else if (parts[0] === 'file') {
        var f = currentFolder(parts[1]);
        if (f && f.attachments) { f.attachments = f.attachments.filter(function (x) { return x.id !== parts[2]; }); f.updatedAt = now(); }
      }
    }
  }

  function openContextualDeleteDialog() {
    var selCount = selectedCount();
    var secKeys = getCurrentSectionKeys();
    var secLabel = sectionDisplayName();
    var inTrash = activeFilterKey() === 'trash';
    var body =
      '<div class="action-list">' +
        (selCount ? '<button class="danger" id="delSelAct">' + (inTrash ? 'Delete Selected Forever' : 'Delete Selected') + ' (' + selCount + ')</button>' : '') +
        (secKeys.length ? '<button class="danger" id="delSecAct">' + (inTrash ? 'Empty ' : 'Delete All in ') + esc(secLabel) + ' (' + secKeys.length + ')</button>' : '') +
        '<button class="danger" id="delAllAppAct" style="width:100%">Delete Everything (Entire App · PIN/Pass)</button>' +
      '</div>';
    showDialog({ icon: '&#9003;', eyebrow: 'DELETE OPTIONS', title: 'Delete Items', body: body, actions: [{ label: 'Cancel', onClick: closeDialog }] });
    if ($('#delSelAct')) $('#delSelAct').onclick = function () {
      var keys = []; for (var k in selectedKeys) if (selectedKeys.hasOwnProperty(k) && selectedKeys[k]) keys.push(k);
      deleteItemsByKeys(keys, inTrash); clearSelection(); closeDialog(); persist(inTrash ? 'Deleted permanently.' : 'Moved to trash.');
    };
    if ($('#delSecAct')) $('#delSecAct').onclick = function () {
      var msg = inTrash ? 'Empty ' + secLabel + ' permanently?' : 'Delete all items in ' + secLabel + '?';
      showDialog({
        icon: '&#9003;', eyebrow: 'CONFIRM SECTION DELETE', title: msg,
        body: '<p class="dialog-copy">' + secKeys.length + ' item(s) will be ' + (inTrash ? 'removed forever.' : 'moved to Trash.') + '</p>',
        actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Confirm Delete', danger: true, onClick: function () {
          deleteItemsByKeys(secKeys, inTrash); clearSelection(); closeDialog(); persist('Cleared ' + secLabel + '.');
        } }]
      });
    };
    $('#delAllAppAct').onclick = function () { closeDialog(); openDeleteEverythingDialog(); };
  }

  function openDeleteEverythingDialog() {
    if (!lockConfig.hasPin && !lockConfig.hasPassword) {
      showToast('Set an App PIN or Password first to authorize Delete Everything.');
      openSecretSetup('app', 'pin');
      return;
    }
    promptUnlock('app', 'Delete Everything?', 'Verify PIN or Password to wipe the entire app.', true, function () {
      state.notes = []; state.folders = [];
      wholePrivate = false; sectionPrivate = { all: false, articles: false, pinned: false, folders: false, hidden: false, archived: false, trash: false };
      if (hasNative() && window.NativeNotes.wipeAllAppData) window.NativeNotes.wipeAllAppData();
      clearSelection(); persist('Everything deleted.');
    });
  }

  function buildCountsTitlesText(useSelected) {
    var priv = isPrivateActive();
    var ranks = computeChronologicalRanks(priv);
    var lines = [];
    if (useSelected) {
      var sel = gatherSelectedItems();
      lines.push('Selected Count: ' + (sel.notes.length + sel.folders.length + sel.files.length));
      lines.push('---');
      for (var i = 0; i < sel.notes.length; i++) {
        var n = sel.notes[i], c = (typeof n.assignedNumber === 'number' && n.assignedNumber > 0) ? n.assignedNumber : (ranks[n.id] || '-');
        lines.push('#' + c + ' · ' + (n.title || 'Untitled'));
      }
      for (var j = 0; j < sel.folders.length; j++) {
        var f = sel.folders[j], fc = (typeof f.assignedNumber === 'number' && f.assignedNumber > 0) ? f.assignedNumber : '-';
        lines.push('#' + fc + ' · [Folder] ' + (f.name || 'Untitled'));
      }
      for (var k = 0; k < sel.files.length; k++) {
        var fl = sel.files[k].file, flc = (typeof fl.assignedNumber === 'number' && fl.assignedNumber > 0) ? fl.assignedNumber : '-';
        lines.push('#' + flc + ' · [File] ' + (fl.name || 'File'));
      }
    } else {
      var items = [];
      for (var ni = 0; ni < state.notes.length; ni++) {
        var nt = state.notes[ni];
        if (!!nt.isPrivate === priv && !nt.trashedAt) {
          var cnt = (typeof nt.assignedNumber === 'number' && nt.assignedNumber > 0) ? nt.assignedNumber : (ranks[nt.id] || '-');
          items.push({ c: cnt, label: (nt.kind === 'article' ? '[Article] ' : '') + (nt.title || 'Untitled'), ts: nt.createdAt || 0 });
        }
      }
      lines.push('All Items Count (' + (priv ? 'Private' : 'Standard') + '): ' + items.length);
      lines.push('---');
      for (var x = 0; x < items.length; x++) lines.push('#' + items[x].c + ' · ' + items[x].label);
    }
    return lines.join('\n') + '\n';
  }

  function openExportTxtDialog(useSelected) {
    var txt = buildCountsTitlesText(useSelected);
    showDialog({
      icon: 'TXT', eyebrow: 'COUNTS & TITLES (.TXT)', title: useSelected ? 'Selected Counts & Titles' : 'All Counts & Titles',
      body: '<input class="dialog-input" id="txtFileName" value="" placeholder="Type file name (.txt)">' +
            '<p class="dialog-copy">Exports count numbers and titles as a plain text file.</p>',
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Share', onClick: function () { runTxt('share'); } },
        { label: 'Save to Device', primary: true, onClick: function () { runTxt('save'); } }
      ]
    });
    function runTxt(mode) {
      var name = $('#txtFileName').value.trim(); if (!name) { showToast('Type a file name first.'); return; }
      closeDialog();
      if (hasNative() && window.NativeNotes.exportTextFile) window.NativeNotes.exportTextFile(txt, name, mode);
    }
  }

  function openExportArchiveDialog(useSelection) {
    var sel = useSelection ? gatherSelectedItems() : { notes: state.notes.slice(), folders: state.folders.slice(), files: [] };
    if (useSelection && !sel.notes.length && !sel.folders.length && !sel.files.length) { showToast('Select items first.'); return; }

    var body =
      (useSelection ? '<button class="dialog-input" id="btnExportSelTxt" type="button" style="font-weight:700;color:#9bc2ff">Export Selected Counts &amp; Titles (.txt)</button>' : '') +
      '<label class="dialog-label">Archive Name (required)</label>' +
      '<input class="dialog-input" id="expFileName" value="" placeholder="Type archive name">' +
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
    if ($('#btnExportSelTxt')) $('#btnExportSelTxt').onclick = function () { openExportTxtDialog(true); };
    $('#expFormat').onchange = function () {
      $('#expMethod').innerHTML = ($('#expFormat').value === '7z')
        ? '<option value="deflate">Deflate</option><option value="bzip2">BZip2</option><option value="copy">Copy (Store)</option>'
        : '<option value="deflate">Deflate</option><option value="store">Store (Copy)</option>';
    };
  }

  function runArchiveExport(sel, actionMode) {
    var fname = $('#expFileName').value.trim();
    if (!fname) { showToast('Type an archive name first.'); return; }
    if (!hasNative() || !window.NativeNotes.exportArchive) { showToast('Native export unavailable.'); return; }
    var notesOut = [];
    for (var i = 0; i < sel.notes.length; i++) { var n = clone(sel.notes[i]); n.plainText = plainText(n.content); notesOut.push(n); }
    var filesOut = [];
    for (var j = 0; j < sel.files.length; j++) { var pair = sel.files[j], fCopy = clone(pair.file); fCopy.folderName = pair.folder.name; filesOut.push(fCopy); }
    var payload = { folders: sel.folders, notes: notesOut, files: filesOut };
    if ($('#expJson').checked) payload.backup = { format: 'unique-select-notes', version: 2, exportedAt: now(), state: { notes: sel.notes, folders: sel.folders } };
    var opts = {
      fileName: fname, format: $('#expFormat').value, method: $('#expMethod').value,
      level: parseInt($('#expLevel').value, 10), blockSize: $('#expBlock').value,
      splitMb: parseInt($('#expSplit').value, 10), encryption: $('#expEncrypt').value,
      password: $('#expPassword').value, includeNotesTxt: $('#expTxt').checked,
      includeNotesHtml: $('#expHtml').checked, includeBackupJson: $('#expJson').checked
    };
    closeDialog(); showToast('Building archive...');
    window.NativeNotes.exportArchive(JSON.stringify(payload), JSON.stringify(opts), actionMode);
  }

  function openExportNoteDocDialog(note) {
    var body =
      '<label class="dialog-label">Document File Name</label>' +
      '<input class="dialog-input" id="docFileName" value="" placeholder="Type file name">' +
      '<label class="dialog-label">Format (Includes Feature &amp; Article Images)</label>' +
      '<select class="dialog-select" id="docFormat"><option value="pdf">PDF Document (.pdf)</option><option value="md">Markdown (.md with images)</option></select>';
    showDialog({
      icon: '&#9998;', eyebrow: 'ARTICLE EXPORT', title: 'Export PDF or Markdown',
      body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Share', onClick: function () { runDocExport('share'); } },
        { label: 'Save to Device', primary: true, onClick: function () { runDocExport('save'); } }
      ]
    });
    function runDocExport(mode) {
      var name = $('#docFileName').value.trim(); if (!name) { showToast('Type a file name first.'); return; }
      var fmt = $('#docFormat').value, payload = clone(note);
      payload.dateLabel = formatDateTimeSec(note.createdAt || note.updatedAt);
      if (typeof note.assignedNumber === 'number' && note.assignedNumber > 0) payload.assignedLabel = '#' + note.assignedNumber;
      closeDialog(); showToast('Generating ' + fmt.toUpperCase() + '...');
      if (hasNative() && window.NativeNotes.exportNoteDocument) window.NativeNotes.exportNoteDocument(JSON.stringify(payload), fmt, name, mode);
    }
  }

  window.onArchiveExportResult = function (raw) {
    try {
      var res = JSON.parse(raw || '{}');
      if (res.ok) { clearSelection(); render(); showToast('Ready: ' + (res.name || 'exported')); }
      else showToast(res.error || 'Export failed.');
    } catch (e) { showToast('Export finished.'); }
  };

  // ---- Sort & Filter Sheet ----
  function openSortFilterDialog() {
    var body =
      '<label class="dialog-label">Sort Order</label>' +
      '<select class="dialog-select" id="sfSort">' +
        '<option value="recent">Latest First (#1 = Newest)</option>' +
        '<option value="created">Oldest First</option>' +
        '<option value="count_asc">Assigned Count: Ascending (1 to 99)</option>' +
        '<option value="count_desc">Assigned Count: Descending (99 to 1)</option>' +
        '<option value="alpha">Alphabetical (A-Z)</option>' +
        '<option value="alpha_desc">Alphabetical (Z-A)</option>' +
      '</select>' +
      '<div class="row-2">' +
        '<div><label class="dialog-label">Category Filter</label><input class="dialog-input" id="sfCat" value="' + esc(advFilter.category) + '" placeholder="Any category"></div>' +
        '<div><label class="dialog-label">Tag Filter</label><input class="dialog-input" id="sfTag" value="' + esc(advFilter.tag) + '" placeholder="Any tag"></div>' +
      '</div>' +
      '<div class="row-2">' +
        '<div><label class="dialog-label">Date Filter</label><select class="dialog-select" id="sfDateMode"><option value="all">All dates</option><option value="today">Today</option><option value="week">Last 7 days</option><option value="custom">Exact date</option></select></div>' +
        '<div><label class="dialog-label">Time of Day</label><select class="dialog-select" id="sfTimeWin"><option value="all">Any time</option><option value="morning">Morning (6a-12p)</option><option value="afternoon">Afternoon (12p-6p)</option><option value="evening">Evening/Night</option></select></div>' +
      '</div>' +
      '<input class="dialog-input' + (advFilter.dateMode === 'custom' ? '' : ' hidden') + '" id="sfCustomDate" type="date" value="' + esc(advFilter.customDate) + '">' +
      '<label class="toggle-row"><span>Only items with Assigned Count (#)</span><input type="checkbox" id="sfOnlyAssigned"' + (advFilter.onlyAssigned ? ' checked' : '') + '></label>';

    showDialog({
      icon: '&#8645;', eyebrow: 'SORT & FILTER', title: 'Sort & Filter',
      body: body,
      actions: [
        { label: 'Reset', onClick: function () {
          state.prefs.sort = 'recent';
          advFilter = { category: '', tag: '', dateMode: 'all', customDate: '', timeWindow: 'all', onlyAssigned: false };
          closeDialog(); page = 0; persist('Filters cleared.');
        } },
        { label: 'Apply', primary: true, onClick: function () {
          state.prefs.sort = $('#sfSort').value;
          advFilter.category = $('#sfCat').value.trim(); advFilter.tag = $('#sfTag').value.trim();
          advFilter.dateMode = $('#sfDateMode').value; advFilter.customDate = $('#sfCustomDate').value;
          advFilter.timeWindow = $('#sfTimeWin').value; advFilter.onlyAssigned = $('#sfOnlyAssigned').checked;
          closeDialog(); page = 0; persist();
        } }
      ]
    });
    $('#sfSort').value = state.prefs.sort || 'recent';
    $('#sfDateMode').value = advFilter.dateMode || 'all';
    $('#sfTimeWin').value = advFilter.timeWindow || 'all';
    $('#sfDateMode').onchange = function () { $('#sfCustomDate').classList.toggle('hidden', this.value !== 'custom'); };
  }

  // ---- Zero-Scroll One-Glance Security & Locks (Standard + Private Tabs) ----
  function openSecuritySettings() {
    refreshLockConfig();
    if (!secDraft) {
      secDraft = {
        appLock: !!lockConfig.appLock, lockMethod: lockConfig.lockMethod || 'pin',
        useBiometric: !!lockConfig.useBiometric, sectionLocks: clone(lockConfig.sectionLocks || {})
      };
    }
    var sec = secDraft.sectionLocks || {};
    var secSecrets = lockConfig.sectionSecrets || {};

    var stdSections = [
      ['std_all', 'Notes'], ['std_articles', 'Articles'], ['std_folders', 'Folders'],
      ['std_pinned', 'Pinned'], ['std_hidden', 'Hidden'], ['std_archived', 'Archive'], ['std_trash', 'Trash']
    ];
    var privSections = [
      ['whole', 'Whole Private'], ['all', 'Priv. Notes'], ['articles', 'Priv. Articles'], ['folders', 'Priv. Folders'],
      ['pinned', 'Priv. Pinned'], ['hidden', 'Priv. Hidden'], ['archived', 'Priv. Archive'], ['trash', 'Priv. Trash']
    ];
    var shownSections = secModalTab === 'standard' ? stdSections : privSections;

    var gridHtml = '<div class="lock-grid-2">';
    for (var i = 0; i < shownSections.length; i++) {
      var sk = shownSections[i][0], sl = shownSections[i][1];
      var ss = secSecrets[sk] || {};
      var keyText = ss.hasPin ? 'Custom PIN' : (ss.hasPass ? 'Custom Pass' : 'Set Key');
      gridHtml +=
        '<div class="lock-tile">' +
          '<div class="lock-tile-top"><span>' + sl + '</span><input type="checkbox" data-seclock="' + sk + '"' + (sec[sk] ? ' checked' : '') + '></div>' +
          '<div class="lock-tile-btns">' +
            '<button type="button" class="lock-key-pill" data-secset="' + sk + '">' + keyText + '</button>' +
            ((ss.hasPin || ss.hasPass) ? '<button type="button" class="lock-rst-pill" data-secrst="' + sk + '">Rst</button>' : '') +
          '</div>' +
        '</div>';
    }
    gridHtml += '</div>';

    var body =
      '<div class="mini-pill-row">' +
        '<button type="button" id="pillAppLock" class="' + (secDraft.appLock ? 'on' : '') + '">App Lock: ' + (secDraft.appLock ? 'ON' : 'OFF') + '</button>' +
        (lockConfig.biometricAvailable ? '<button type="button" id="pillBioLock" class="' + (secDraft.useBiometric ? 'on' : '') + '">Biometric: ' + (secDraft.useBiometric ? 'ON' : 'OFF') + '</button>' : '') +
        '<select id="secMethod"><option value="pin">Method: PIN</option><option value="password">Method: Pass</option></select>' +
      '</div>' +
      '<div class="mini-pill-row">' +
        '<button type="button" id="btnSetPin">' + (lockConfig.hasPin ? 'Change PIN' : 'Set App PIN') + '</button>' +
        (lockConfig.hasPin ? '<button type="button" id="btnRstPin">Reset PIN</button>' : '') +
        '<button type="button" id="btnSetPass">' + (lockConfig.hasPassword ? 'Change Pass' : 'Set App Pass') + '</button>' +
        (lockConfig.hasPassword ? '<button type="button" id="btnRstPass">Reset Pass</button>' : '') +
      '</div>' +
      '<div class="lock-tabs">' +
        '<button type="button" class="lock-tab-btn' + (secModalTab === 'standard' ? ' active' : '') + '" id="tabStdSec">Standard Sections</button>' +
        '<button type="button" class="lock-tab-btn' + (secModalTab === 'private' ? ' active' : '') + '" id="tabPrivSec">Private Sections</button>' +
      '</div>' +
      gridHtml +
      '<p class="dialog-copy" style="margin:4px 0 0">Tap any section\'s <b>Set Key</b> pill to assign a unique PIN or Password.</p>';

    function snapshotDraft() {
      secDraft.lockMethod = $('#secMethod').value;
      var boxes = $$('[data-seclock]');
      for (var j = 0; j < boxes.length; j++) secDraft.sectionLocks[boxes[j].getAttribute('data-seclock')] = boxes[j].checked;
    }

    showDialog({
      icon: '&#128274;', eyebrow: 'ZERO-SCROLL SECURITY', title: 'App & Section Locks',
      body: body,
      actions: [
        { label: 'Cancel', onClick: function () { secDraft = null; closeDialog(); } },
        { label: 'Save Locks', primary: true, onClick: function () {
          snapshotDraft();
          var anySec = false;
          for (var k in secDraft.sectionLocks) if (secDraft.sectionLocks[k]) anySec = true;
          if ((secDraft.appLock || anySec) && !secDraft.useBiometric) {
            if (secDraft.lockMethod === 'pin' && !lockConfig.hasPin) { showToast('Set an App PIN first.'); return; }
            if (secDraft.lockMethod === 'password' && !lockConfig.hasPassword) { showToast('Set an App Password first.'); return; }
          }
          if (hasNative() && window.NativeNotes.saveLockConfig) {
            window.NativeNotes.saveLockConfig(JSON.stringify(secDraft));
            refreshLockConfig();
          }
          secDraft = null; closeDialog(); updateOverview(); render(); showToast('Locks saved.');
        } }
      ]
    });

    $('#secMethod').value = secDraft.lockMethod || 'pin';
    $('#pillAppLock').onclick = function () { snapshotDraft(); secDraft.appLock = !secDraft.appLock; openSecuritySettings(); };
    if ($('#pillBioLock')) $('#pillBioLock').onclick = function () { snapshotDraft(); secDraft.useBiometric = !secDraft.useBiometric; openSecuritySettings(); };
    $('#tabStdSec').onclick = function () { snapshotDraft(); secModalTab = 'standard'; openSecuritySettings(); };
    $('#tabPrivSec').onclick = function () { snapshotDraft(); secModalTab = 'private'; openSecuritySettings(); };

    $('#btnSetPin').onclick = function () { snapshotDraft(); openSecretSetup('app', 'pin'); };
    $('#btnSetPass').onclick = function () { snapshotDraft(); openSecretSetup('app', 'password'); };
    if ($('#btnRstPin')) $('#btnRstPin').onclick = function () { snapshotDraft(); resetScopeCredential('app', 'pin'); };
    if ($('#btnRstPass')) $('#btnRstPass').onclick = function () { snapshotDraft(); resetScopeCredential('app', 'password'); };

    var secSets = $$('[data-secset]');
    for (var s = 0; s < secSets.length; s++) secSets[s].onclick = function () { snapshotDraft(); openSecretSetup(this.getAttribute('data-secset'), null); };
    var secRsts = $$('[data-secrst]');
    for (var r = 0; r < secRsts.length; r++) secRsts[r].onclick = function () { snapshotDraft(); resetScopeCredential(this.getAttribute('data-secrst'), 'both'); };
  }

  function resetScopeCredential(scope, type) {
    promptUnlock(scope, 'Verify to Reset Key', 'Verify current credential before resetting.', true, function () {
      if (hasNative() && window.NativeNotes.clearSectionSecret) { window.NativeNotes.clearSectionSecret(scope, type); refreshLockConfig(); }
      openSecuritySettings(); showToast('Credential reset.');
    });
  }

  function openSecretSetup(scope, fixedType) {
    var body =
      (!fixedType ? '<select class="dialog-select" id="secSetType"><option value="pin">PIN (Numeric)</option><option value="password">Password</option></select>' : '') +
      '<input class="dialog-input" id="newSecret1" type="' + (fixedType === 'pin' ? 'tel' : 'password') + '" placeholder="Enter 4+ characters">' +
      '<input class="dialog-input" id="newSecret2" type="' + (fixedType === 'pin' ? 'tel' : 'password') + '" placeholder="Confirm">';
    showDialog({
      icon: '&#128273;', eyebrow: 'KEY FOR ' + scope.toUpperCase(), title: 'Set PIN or Password',
      body: body,
      actions: [
        { label: 'Back', onClick: openSecuritySettings },
        { label: 'Save Key', primary: true, onClick: function () {
          var t = fixedType || $('#secSetType').value, s1 = $('#newSecret1').value.trim(), s2 = $('#newSecret2').value.trim();
          if (s1.length < 4) { showToast('Use at least 4 characters.'); return; }
          if (s1 !== s2) { showToast('Entries do not match.'); return; }
          if (hasNative() && window.NativeNotes.setSectionSecret) {
            var res = JSON.parse(window.NativeNotes.setSectionSecret(scope, t, s1));
            if (!res.ok) { showToast(res.error || 'Failed.'); return; }
            refreshLockConfig();
            if (scope === 'app' && secDraft) secDraft.lockMethod = t;
          }
          openSecuritySettings(); showToast('Saved key for ' + scope + '.');
        } }
      ]
    });
  }

  function openThemeSettings() {
    var curHex = state.prefs.themeHex || DEFAULT_HEX;
    var body =
      '<label class="dialog-label">Clock Format</label>' +
      '<select class="dialog-select" id="timeFmtSel"><option value="12h">12-Hour (AM / PM + seconds)</option><option value="24h">24-Hour (HH:MM:SS)</option></select>' +
      '<label class="dialog-label">Workspace Mode</label>' +
      '<select class="dialog-select" id="themeModeSel"><option value="DARK">Dark Cyber-Slate</option><option value="LIGHT">Light Mode</option></select>' +
      '<label class="dialog-label">Theme Accent Color (HEX)</label>' +
      '<div class="hex-row">' +
        '<div class="hex-swatch" id="hexSwatch" style="background:' + esc(curHex) + '"></div>' +
        '<input class="dialog-input" id="hexInput" maxlength="7" value="' + esc(curHex) + '" placeholder="#4F8EF7">' +
        '<button class="hex-btn" id="hexResetBtn" type="button">Default</button>' +
      '</div>';
    showDialog({
      icon: '&#9681;', eyebrow: 'APPEARANCE & TIME', title: 'Theme & Clock',
      body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Apply', primary: true, onClick: function () {
          var hex = validHex($('#hexInput').value); if (!hex) { showToast('Enter valid HEX like #4F8EF7'); return; }
          state.prefs.timeFormat = $('#timeFmtSel').value; state.prefs.theme = $('#themeModeSel').value; state.prefs.themeHex = hex;
          applyTheme(true); closeDialog(); persist('Theme & clock updated.');
        } }
      ]
    });
    $('#timeFmtSel').value = state.prefs.timeFormat || '12h';
    $('#themeModeSel').value = state.prefs.theme || 'DARK';
    $('#hexInput').oninput = function () { var h = validHex(this.value); if (h) $('#hexSwatch').style.backgroundColor = h; };
    $('#hexResetBtn').onclick = function () { $('#hexInput').value = DEFAULT_HEX; $('#hexSwatch').style.backgroundColor = DEFAULT_HEX; };
  }

  function openNotificationSettings() {
    var quickOn = hasNative() && window.NativeNotes.isQuickNotificationEnabled ? window.NativeNotes.isQuickNotificationEnabled() : true;
    showDialog({
      icon: '&#128276;', eyebrow: 'NOTIFICATIONS', title: 'Notification Bar',
      body: '<label class="toggle-row"><span>Quick Capture Notification Bar</span><input type="checkbox" id="notifQuickChk"' + (quickOn ? ' checked' : '') + '></label>' +
            '<p class="dialog-copy">Create notes with Title + Body directly from your notification shade, and pin multiple notes with Sticky toggle.</p>',
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Apply', primary: true, onClick: function () {
          var on = $('#notifQuickChk').checked;
          if (on && hasNative() && window.NativeNotes.requestNotificationPermission) window.NativeNotes.requestNotificationPermission();
          if (hasNative() && window.NativeNotes.syncNotifications) {
            var pinnedList = [];
            for (var i = 0; i < state.notes.length; i++) {
              var n = state.notes[i];
              if (n.pinnedNotif && !n.trashedAt && !n.archived && !n.hidden && !n.isPrivate) {
                pinnedList.push({ id: n.id, title: n.title || 'Pinned note', body: plainText(n.content) || 'Tap to open', sticky: n.notifSticky !== false });
              }
            }
            window.NativeNotes.syncNotifications(on, JSON.stringify(pinnedList));
          }
          closeDialog(); render(); showToast(on ? 'Notification bar active.' : 'Quick capture bar off.');
        } }
      ]
    });
  }

  function openFaqDialog() {
    var faqs = [
      ['How do I switch between Standard and Private Space?', 'Long-press Notes, Articles, Pinned, or Folders at the bottom to enter Private Space, or long-press any filter chip (Hidden, Archive, Trash) individually. Opening Private Space decrypts the AES-256 access gate.'],
      ['How do I set different PINs or Passwords per section?', 'Open Settings -> Security & Locks, switch between Standard Sections and Private Sections, check the section to lock, and tap its Set Key pill to assign a custom PIN or Password (or Rst to reset).'],
      ['How do I create Articles, Feature Images & PDF / Markdown?', 'Open the Articles tab and tap + New Article (or switch any note). Add a Cover via Camera or Gallery, assign Category, Tags, and # Count, use the bottom toolbar to insert Camera/Gallery images between paragraphs, tap any image to resize/align, and tap PDF to export as .pdf or .md with images embedded.'],
      ['How do Notepad Focus Lock & Notification Bar work?', 'Tap Lock in the editor header to make the notepad read-only and distraction-free. Use Pin -> Pin to Notification or Pin to Both (with Sticky option) to keep multiple pinned notes in your notification shade, and reorder them in the Pinned tab using Tap-to-Swap.'],
      ['How do Universal Search, Assigned Counts & Counts .txt export work?', 'Tap Global beside Search to search every note, article, folder, and file across all sections in the active space. Assign # Count to notes, articles, folders, or files, sort Ascending/Descending, and export Selected or All Counts & Titles as .txt.'],
      ['Where is Delete All / Delete Everything?', 'Long-press any card (or tap Select) and tap Delete to delete Selected items, Delete All in the current section (e.g. Archive, Trash, Notes), or Delete Everything across the entire app (PIN/Password verified).']
    ];
    var html = '<div class="trash-folder-list" style="max-height:56vh">';
    for (var i = 0; i < faqs.length; i++) html += '<div class="faq-item"><div class="faq-q">Q: ' + esc(faqs[i][0]) + '</div><div class="faq-a">' + esc(faqs[i][1]) + '</div></div>';
    html += '</div>';
    showDialog({ icon: '?', eyebrow: 'USER GUIDE', title: 'FAQ & How To Use', body: html, actions: [{ label: 'Close', primary: true, onClick: closeDialog }] });
  }

  function openAboutSupport() {
    var devInfo = { release: 'Android', sdk: 'API', model: 'Device' };
    if (hasNative() && window.NativeNotes.getDeviceInfo) { try { devInfo = JSON.parse(window.NativeNotes.getDeviceInfo()); } catch (e) { } }
    var devLine = (devInfo.model || 'Android') + ' · Android ' + (devInfo.release || '') + ' (API ' + (devInfo.sdk || '') + ')';
    var body =
      '<div class="about-hero-box">' +
        '<div class="about-hero-title">Notes <span class="about-ver">v2.6.7</span></div>' +
        '<p class="dialog-copy">By <strong>Unique Select</strong></p>' +
        '<div class="about-device-pill">' + esc(devLine) + '</div>' +
        '<p class="dialog-copy">Offline Notes, Articles &amp; File Manager hybrid with per-section locks, AES-256 gate, camera capture, PDF/MD export, and ZIP/7z tools.</p>' +
      '</div>' +
      '<label class="dialog-label">Support via Cryptocurrency</label>' +
      '<select class="dialog-select" id="selectCryptoCoin">' +
        '<option value="btc">Bitcoin (BTC)</option><option value="bnb">Binance (BNB / BEP20)</option>' +
        '<option value="usdc">USDC (ERC20 / Polygon)</option><option value="usdt">USDT (TRC20 / BEP20)</option>' +
        '<option value="sol">Solana (SOL)</option><option value="matic">Polygon (POL / MATIC)</option>' +
        '<option value="trx">Tron (TRX)</option><option value="ltc">Litecoin (LTC)</option>' +
      '</select>' +
      '<div class="crypto-address-card">' +
        '<div class="crypto-coin-badge" id="cryptoBadge">' + CRYPTO_DATA.btc.network + '</div>' +
        '<div class="crypto-address-text" id="cryptoAddr">' + CRYPTO_DATA.btc.address + '</div>' +
        '<button class="hex-btn" id="btnCopyCrypto" type="button" style="margin-left:0">Copy Address</button>' +
      '</div>';
    showDialog({
      icon: '#', eyebrow: 'ABOUT & SUPPORT US', title: 'Unique Select', body: body,
      actions: [
        { label: 'GitHub Repo', onClick: function () { if (hasNative() && window.NativeNotes.openUrl) window.NativeNotes.openUrl(REPO_URL); } },
        { label: 'Close', primary: true, onClick: closeDialog }
      ]
    });
    $('#selectCryptoCoin').onchange = function () { var d = CRYPTO_DATA[this.value] || CRYPTO_DATA.btc; $('#cryptoBadge').textContent = d.network; $('#cryptoAddr').textContent = d.address; };
    $('#btnCopyCrypto').onclick = function () { if (hasNative() && window.NativeNotes.copyText) window.NativeNotes.copyText($('#cryptoAddr').textContent); showToast('Address copied.'); };
  }

  // ---- Note / Article Editor (Bottom Toolbar + Camera + Pad Lock) ----
  function syncEditorFeatureBar() {
    var hasF = !!(editorNote && editorNote.featureImage && editorNote.featureImage.path);
    $('#editorFeatureBar').classList.toggle('hidden', !hasF);
    $('#editorFeatureBtn').classList.toggle('active', hasF);
    if (hasF) $('#editorFeaturePreview').src = attachmentUrl(editorNote.featureImage);
  }

  function setNotepadLock(locked) {
    editorPadLocked = !!locked;
    $('#editorPanel').classList.toggle('editor-locked', editorPadLocked);
    $('#noteContent').setAttribute('contenteditable', editorPadLocked ? 'false' : 'true');
    $('#noteTitle').readOnly = editorPadLocked;
    $('#editorPadLock').classList.toggle('active', editorPadLocked);
    $('#editorPadLock').textContent = editorPadLocked ? 'Unlock' : 'Lock';
  }

  function openEditor(note, defaultKind) {
    editingId = note ? note.id : null;
    var privDefault = isPrivateActive(), tsNow = now();
    editorNote = note ? clone(note) : {
      id: uid(), title: '', content: '', createdAt: tsNow, updatedAt: tsNow,
      folderId: folderId || '', kind: defaultKind || (view === 'articles' ? 'article' : 'note'),
      pinned: false, pinnedNotif: false, notifSticky: true, pinOrder: 999,
      assignedNumber: null, category: '', tags: '', featureImage: null,
      archived: false, hidden: false, isPrivate: privDefault, trashedAt: null,
      expiresAt: null, expireAction: 'archive', assets: []
    };
    editorNote.assets = editorNote.assets || [];

    var isArt = editorNote.kind === 'article';
    $('#editorKindLabel').textContent = isArt ? 'ARTICLE EDITOR' : 'NOTE EDITOR';
    $('#editorHeading').textContent = note ? (isArt ? 'Edit Article' : 'Edit Note') : (isArt ? 'New Article' : 'New Note');
    $('#noteTitle').value = editorNote.title || '';
    var folderOpts = '<option value="">No folder</option>';
    for (var i = 0; i < state.folders.length; i++) {
      var f = state.folders[i];
      if (!f.trashedAt && !f.archived && !!f.isPrivate === !!editorNote.isPrivate) folderOpts += '<option value="' + esc(f.id) + '">' + esc(f.name) + '</option>';
    }
    $('#editorFolder').innerHTML = folderOpts;
    $('#editorFolder').value = editorNote.folderId || '';
    $('#editorPin').classList.toggle('active', !!(editorNote.pinned || editorNote.pinnedNotif));
    $('#editorPin').textContent = (editorNote.pinned && editorNote.pinnedNotif) ? 'Pin: Both' : (editorNote.pinned ? 'Pin: Top' : (editorNote.pinnedNotif ? 'Pin: Bar' : 'Pin'));
    $('#editorPrivate').classList.toggle('active', !!editorNote.isPrivate);
    $('#editorPrivate').textContent = editorNote.isPrivate ? 'Private' : 'Normal';
    $('#editorAssignNum').value = (typeof editorNote.assignedNumber === 'number' && editorNote.assignedNumber > 0) ? String(editorNote.assignedNumber) : '';
    $('#editorCategory').value = editorNote.category || '';
    $('#editorTags').value = editorNote.tags || '';
    syncEditorFeatureBar();
    updateEditorTimer();
    $('#noteContent').innerHTML = hydrateContent(editorNote.content || '', editorNote.assets);
    $('#editorTimestamp').textContent = 'Created: ' + formatDateTimeSec(editorNote.createdAt);
    updateEditorCount();
    setNotepadLock(false);
    $('#editorScrim').classList.remove('hidden');
  }

  function hydrateContent(content, assets) {
    var holder = document.createElement('div');
    holder.innerHTML = sanitizeHtml(content);
    var nodes = $$('[data-asset-id]', holder);
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i], id = el.getAttribute('data-asset-id'), asset = null;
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
    var imgs = $$('img', holder); for (var i = 0; i < imgs.length; i++) imgs[i].removeAttribute('src');
    var links = $$('a[data-asset-id]', holder); for (var j = 0; j < links.length; j++) links[j].removeAttribute('href');
    return sanitizeHtml(holder.innerHTML);
  }

  function openImageFormatDialog(imgEl) {
    if (editorPadLocked) return;
    var curW = imgEl.getAttribute('data-width') || '100', curA = imgEl.getAttribute('data-align') || 'center';
    showDialog({
      icon: '&#9635;', eyebrow: 'ARTICLE IMAGE', title: 'Resize & Placement',
      body: '<div class="row-2"><div><label class="dialog-label">Width</label><select class="dialog-select" id="imgWidthSel"><option value="25">25%</option><option value="50">50%</option><option value="75">75%</option><option value="100">100% (Fit)</option></select></div>' +
            '<div><label class="dialog-label">Placement</label><select class="dialog-select" id="imgAlignSel"><option value="center">Center</option><option value="left">Left Float</option><option value="right">Right Float</option><option value="full">Full Block</option></select></div></div>',
      actions: [
        { label: 'Remove', danger: true, onClick: function () { imgEl.parentNode.removeChild(imgEl); closeDialog(); updateEditorCount(); } },
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Apply', primary: true, onClick: function () { imgEl.setAttribute('data-width', $('#imgWidthSel').value); imgEl.setAttribute('data-align', $('#imgAlignSel').value); closeDialog(); } }
      ]
    });
    $('#imgWidthSel').value = curW; $('#imgAlignSel').value = curA;
  }

  function saveEditor() {
    var title = $('#noteTitle').value.trim(), content = dehydrateContent($('#noteContent').innerHTML);
    if (!title && !plainText(content) && !(editorNote.assets || []).length && !editorNote.featureImage) {
      showToast('Add a title, text, or image.'); return;
    }
    var numRaw = parseInt($('#editorAssignNum').value, 10);
    editorNote.title = title; editorNote.content = content;
    editorNote.folderId = $('#editorFolder').value || null;
    editorNote.isPrivate = $('#editorPrivate').classList.contains('active');
    if (editorNote.isPrivate) editorNote.pinnedNotif = false;
    editorNote.assignedNumber = (!isNaN(numRaw) && numRaw > 0) ? numRaw : null;
    editorNote.category = $('#editorCategory').value.trim();
    editorNote.tags = $('#editorTags').value.trim();
    editorNote.updatedAt = now();
    var idx = -1;
    for (var i = 0; i < state.notes.length; i++) if (state.notes[i].id === editorNote.id) { idx = i; break; }
    if (idx >= 0) state.notes[idx] = editorNote; else state.notes.unshift(editorNote);
    closeEditor(); persist(idx >= 0 ? 'Updated.' : 'Saved.');
  }

  function closeEditor() { $('#editorScrim').classList.add('hidden'); editingId = null; editorNote = null; }
  function updateEditorCount() { $('#editorCount').textContent = plainText($('#noteContent').innerHTML).length + ' chars'; }
  function updateEditorTimer() { var btn = $('#editorTimer'); if (!btn || !editorNote) return; btn.classList.toggle('active', !!editorNote.expiresAt); btn.textContent = editorNote.expiresAt ? timeLeftLabel(editorNote.expiresAt) : 'Timer'; }

  function openTimerDialog(item, kind) {
    var expiresAt = item.expiresAt || null;
    var localVal = expiresAt ? new Date(expiresAt - new Date(expiresAt).getTimezoneOffset() * 60000).toISOString().slice(0, 19) : '';
    showDialog({
      icon: '&#9207;', eyebrow: 'EXACT TIMER', title: kind === 'folder' ? 'Folder Timer' : 'Note Timer',
      body: '<label class="dialog-label">Timer Mode</label><select class="dialog-select" id="timerMode"><option value="duration">Exact Duration (H : M : S)</option><option value="datetime">Exact Date &amp; Time</option><option value="none">Clear Timer</option></select>' +
            '<div id="timerDurBox" class="row-3"><div><label class="dialog-label">Hours</label><input class="dialog-input" id="tHours" type="number" min="0" value="0"></div><div><label class="dialog-label">Minutes</label><input class="dialog-input" id="tMins" type="number" min="0" value="0"></div><div><label class="dialog-label">Seconds</label><input class="dialog-input" id="tSecs" type="number" min="0" value="30"></div></div>' +
            '<div id="timerDtBox" class="hidden"><label class="dialog-label">Target Date &amp; Time</label><input class="dialog-input" id="timerExactDt" type="datetime-local" step="1" value="' + esc(localVal) + '"></div>' +
            '<label class="dialog-label">Action When Expired</label><select class="dialog-select" id="timerAction"><option value="archive">Move to Archive</option><option value="hide">Hide Item</option><option value="delete">Move to Trash</option></select>',
      actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Set Timer', primary: true, onClick: function () {
        var mode = $('#timerMode').value, ts = null;
        if (mode === 'duration') {
          var h = parseInt($('#tHours').value || '0', 10) || 0, m = parseInt($('#tMins').value || '0', 10) || 0, s = parseInt($('#tSecs').value || '0', 10) || 0;
          var ms = (h * 3600 + m * 60 + s) * 1000; if (ms <= 0) { showToast('Enter at least 1 second.'); return; }
          ts = now() + ms;
        } else if (mode === 'datetime') {
          var parsed = new Date($('#timerExactDt').value).getTime(); if (!isFinite(parsed) || parsed <= now()) { showToast('Choose a future time.'); return; }
          ts = parsed;
        }
        item.expiresAt = ts; item.expireAction = $('#timerAction').value; closeDialog();
        if (kind === 'folder') { item.updatedAt = now(); persist(ts ? 'Timer set.' : 'Timer cleared.'); } else updateEditorTimer();
      } }]
    });
    $('#timerAction').value = item.expireAction || 'archive';
    if (expiresAt) $('#timerMode').value = 'datetime';
    function syncTimerMode() { var m = $('#timerMode').value; $('#timerDurBox').classList.toggle('hidden', m !== 'duration'); $('#timerDtBox').classList.toggle('hidden', m !== 'datetime'); }
    syncTimerMode(); $('#timerMode').onchange = syncTimerMode;
  }

  function openAssignCountDialog(targetObj, label) {
    showDialog({
      icon: '#', eyebrow: 'ASSIGN COUNT', title: 'Assign # Count · ' + label,
      body: '<input class="dialog-input" id="assignNumInp" type="number" min="1" value="' + esc(targetObj.assignedNumber || '') + '" placeholder="Leave blank to clear">',
      actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Save', primary: true, onClick: function () {
        var v = parseInt($('#assignNumInp').value, 10);
        targetObj.assignedNumber = (!isNaN(v) && v > 0) ? v : null;
        targetObj.updatedAt = now(); closeDialog(); persist('Assigned count updated.');
      } }]
    });
  }

  function openFolderForm(folder) {
    var isEdit = !!folder;
    var coverHtml = folder ? (
      '<div class="cover-controls">' + (folder.cover && folder.cover.path ? '<img class="dialog-cover-preview" src="' + esc(attachmentUrl(folder.cover)) + '" alt="">' : '') +
      '<button class="dialog-input" id="chooseFolderCover" type="button">' + (folder.cover && folder.cover.path ? 'Replace Cover' : 'Add Cover Image') + '</button></div>'
    ) : '';
    showDialog({
      icon: '&#9635;', eyebrow: 'FOLDER', title: isEdit ? 'Edit Folder' : 'New Folder',
      body: '<input class="dialog-input" id="folderNameInput" maxlength="80" placeholder="Folder name" value="' + esc(folder ? folder.name : '') + '">' +
            '<input class="dialog-input" id="folderDescInput" maxlength="120" placeholder="Short description (optional)" value="' + esc(folder ? folder.description : '') + '">' +
            '<input class="dialog-input" id="folderAssignInput" type="number" min="1" placeholder="Assigned # Count (optional)" value="' + esc(folder && folder.assignedNumber ? folder.assignedNumber : '') + '">' +
            (isEdit ? '<p class="dialog-copy">Created: ' + esc(formatDateTimeSec(folder.createdAt)) + '</p>' : '') + coverHtml,
      actions: [{ label: 'Cancel', onClick: closeDialog }, { label: isEdit ? 'Save' : 'Create', primary: true, onClick: function () {
        var name = $('#folderNameInput').value.trim(); if (!name) { showToast('Enter a folder name.'); return; }
        var ts = now(), numV = parseInt($('#folderAssignInput').value, 10);
        var item = folder || { id: uid(), createdAt: ts, pinned: false, pinOrder: 999, hidden: false, archived: false, isPrivate: isPrivateActive(), trashedAt: null, expiresAt: null, expireAction: 'archive', attachments: [] };
        item.name = name; item.description = $('#folderDescInput').value.trim();
        item.assignedNumber = (!isNaN(numV) && numV > 0) ? numV : null;
        item.updatedAt = ts;
        if (!folder) state.folders.unshift(item);
        closeDialog(); view = 'folders'; folderId = null; page = 0; persist(isEdit ? 'Folder updated.' : 'Folder created.');
      } }]
    });
    if ($('#chooseFolderCover')) $('#chooseFolderCover').onclick = function () {
      folder.name = $('#folderNameInput').value.trim() || folder.name; pendingFolderId = folder.id; pendingAttachmentKind = 'cover';
      closeDialog(); if (hasNative()) window.NativeNotes.chooseAttachment('cover');
    };
  }

  function openNoteActions(id) {
    var note = null; for (var i = 0; i < state.notes.length; i++) if (state.notes[i].id === id) { note = state.notes[i]; break; }
    if (!note) return;
    var inTrash = !!note.trashedAt;
    var opts = inTrash
      ? [['restore', 'Restore', 'primary'], ['delete', 'Delete Forever', 'danger'], ['delsec', 'Delete All in Section', 'danger']]
      : [
          ['edit', 'Edit', 'primary'], ['pinopt', 'Pin (Top / Bar / Both)', ''],
          ['assign', 'Assign # Count', ''], ['exportdoc', 'Export (.pdf / .md)', ''],
          ['priv', note.isPrivate ? 'Move to Normal' : 'Move to Private', ''],
          ['kind', note.kind === 'article' ? 'Move to Notes' : 'Move to Articles', ''],
          ['move', 'Move to Folder', ''], ['timer', 'Set Exact Timer', ''],
          ['archive', note.archived ? 'Unarchive' : 'Archive', ''], ['hide', note.hidden ? 'Unhide' : 'Hide', ''],
          ['select', 'Multi-Select', ''], ['delete', 'Move to Trash', 'danger'],
          ['delsec', 'Delete All / Everything', 'danger']
        ];
    var html = '<p class="dialog-copy">Created: ' + esc(formatDateTimeSec(note.createdAt)) + '</p><div class="action-list">';
    for (var j = 0; j < opts.length; j++) html += '<button class="' + opts[j][2] + '" data-na="' + opts[j][0] + '">' + opts[j][1] + '</button>';
    html += '</div>';
    showDialog({ icon: '&#8942;', eyebrow: 'ITEM ACTIONS', title: note.title || 'Untitled', body: html, actions: [{ label: 'Close', onClick: closeDialog }] });
    var btns = $$('[data-na]');
    for (var b = 0; b < btns.length; b++) btns[b].onclick = function () {
      var act = this.getAttribute('data-na');
      if (act === 'edit') { closeDialog(); openEditor(note); return; }
      if (act === 'pinopt') { openPinOptionsDialog(note, 'note'); return; }
      if (act === 'exportdoc') { openExportNoteDocDialog(note); return; }
      if (act === 'assign') { openAssignCountDialog(note, note.title || 'Note'); return; }
      if (act === 'timer') { openTimerDialog(note, 'note'); return; }
      if (act === 'select') { closeDialog(); selectMode = true; selectedKeys['note:' + note.id] = true; render(); return; }
      if (act === 'move') { selectedKeys = {}; selectedKeys['note:' + note.id] = true; bulkMoveSelected(); return; }
      if (act === 'delsec') { selectedKeys = {}; selectedKeys['note:' + note.id] = true; openContextualDeleteDialog(); return; }
      if (act === 'kind') note.kind = (note.kind === 'article') ? 'note' : 'article';
      else if (act === 'priv') { note.isPrivate = !note.isPrivate; if (note.isPrivate) note.pinnedNotif = false; }
      else if (act === 'archive') note.archived = !note.archived;
      else if (act === 'hide') note.hidden = !note.hidden;
      else if (act === 'restore') { note.trashedAt = null; note.archived = false; note.hidden = false; }
      else if (act === 'delete') { if (inTrash) state.notes = state.notes.filter(function (x) { return x.id !== id; }); else { note.trashedAt = now(); note.pinnedNotif = false; } }
      note.updatedAt = now(); closeDialog(); persist('Updated.');
    };
  }

  function openFolderActions(id) {
    var folder = currentFolder(id); if (!folder) return;
    var inTrash = !!folder.trashedAt;
    var opts = inTrash
      ? [['restore', 'Restore', 'primary'], ['delete', 'Delete Forever', 'danger'], ['delsec', 'Delete All in Section', 'danger']]
      : [
          ['open', 'Open Folder', 'primary'], ['import', 'Import Device File', ''],
          ['edit', 'Edit Folder', ''], ['assign', 'Assign # Count', ''],
          ['pin', folder.pinned ? 'Unpin Top' : 'Pin to Top', ''], ['priv', folder.isPrivate ? 'Move to Normal' : 'Move to Private', ''],
          ['timer', 'Set Exact Timer', ''], ['archive', folder.archived ? 'Unarchive' : 'Archive', ''],
          ['hide', folder.hidden ? 'Unhide' : 'Hide', ''], ['select', 'Multi-Select', ''],
          ['delete', 'Move to Trash', 'danger'], ['delsec', 'Delete All / Everything', 'danger']
        ];
    var html = '<p class="dialog-copy">Created: ' + esc(formatDateTimeSec(folder.createdAt)) + '</p><div class="action-list">';
    for (var j = 0; j < opts.length; j++) html += '<button class="' + opts[j][2] + '" data-fa="' + opts[j][0] + '">' + opts[j][1] + '</button>';
    html += '</div>';
    showDialog({ icon: '&#9635;', eyebrow: 'FOLDER ACTIONS', title: folder.name, body: html, actions: [{ label: 'Close', onClick: closeDialog }] });
    var btns = $$('[data-fa]');
    for (var b = 0; b < btns.length; b++) btns[b].onclick = function () {
      var act = this.getAttribute('data-fa');
      if (act === 'open') { closeDialog(); folderId = folder.id; view = 'notes'; filter = 'all'; folderSubTab = 'all'; page = 0; render(); return; }
      if (act === 'import') { closeDialog(); attachToFolder(folder); return; }
      if (act === 'edit') { closeDialog(); openFolderForm(folder); return; }
      if (act === 'assign') { openAssignCountDialog(folder, folder.name); return; }
      if (act === 'timer') { openTimerDialog(folder, 'folder'); return; }
      if (act === 'select') { closeDialog(); selectMode = true; selectedKeys['folder:' + folder.id] = true; render(); return; }
      if (act === 'delsec') { selectedKeys = {}; selectedKeys['folder:' + folder.id] = true; openContextualDeleteDialog(); return; }
      if (act === 'priv') { moveFolderPrivacy(folder, !folder.isPrivate); closeDialog(); persist('Folder space updated.'); return; }
      if (act === 'pin') { if (!folder.pinned) folder.pinOrder = nextPinOrder(); folder.pinned = !folder.pinned; }
      else if (act === 'archive') folder.archived = !folder.archived;
      else if (act === 'hide') folder.hidden = !folder.hidden;
      else if (act === 'restore') { folder.trashedAt = null; folder.archived = false; folder.hidden = false; }
      else if (act === 'delete') {
        if (inTrash) { state.folders = state.folders.filter(function (x) { return x.id !== id; }); for (var k = 0; k < state.notes.length; k++) if (state.notes[k].folderId === id) state.notes[k].folderId = null; }
        else folder.trashedAt = now();
      }
      folder.updatedAt = now(); closeDialog(); persist('Folder updated.');
    };
  }

  function openFileActions(fid, fileId) {
    var folder = currentFolder(fid); if (!folder || !folder.attachments) return;
    var file = null; for (var i = 0; i < folder.attachments.length; i++) if (folder.attachments[i].id === fileId) { file = folder.attachments[i]; break; }
    if (!file) return;
    var opts = [
      ['open', 'Open File', 'primary'], ['save', 'Save to Device', ''], ['share', 'Share File', ''],
      ['assign', 'Assign # Count', ''], ['pin', file.pinned ? 'Unpin Top' : 'Pin to Top', ''],
      ['priv', file.isPrivate ? 'Move to Normal' : 'Move to Private', ''], ['move', 'Move to Folder', ''],
      ['rename', 'Rename File', ''], ['select', 'Multi-Select', ''], ['delete', 'Remove File', 'danger']
    ];
    var html = '<p class="dialog-copy">Added: ' + esc(formatDateTimeSec(file.addedAt)) + '</p><div class="action-list">';
    for (var j = 0; j < opts.length; j++) html += '<button class="' + opts[j][2] + '" data-fia="' + opts[j][0] + '">' + opts[j][1] + '</button>';
    html += '</div>';
    showDialog({ icon: '&#8613;', eyebrow: 'FILE ACTIONS', title: file.name || 'File', body: html, actions: [{ label: 'Close', onClick: closeDialog }] });
    var btns = $$('[data-fia]');
    for (var b = 0; b < btns.length; b++) btns[b].onclick = function () {
      var act = this.getAttribute('data-fia');
      if (act === 'open') { closeDialog(); if (hasNative()) window.NativeNotes.openAttachment(file.path, file.mimeType || 'application/octet-stream'); return; }
      if (act === 'share') { closeDialog(); if (hasNative()) window.NativeNotes.shareAttachment(file.path, file.mimeType || 'application/octet-stream', file.name || 'file'); return; }
      if (act === 'save') { closeDialog(); if (hasNative() && window.NativeNotes.saveAttachmentToDevice) window.NativeNotes.saveAttachmentToDevice(file.path, file.name || 'file', file.mimeType || 'application/octet-stream'); return; }
      if (act === 'assign') { openAssignCountDialog(file, file.name || 'File'); return; }
      if (act === 'pin') { if (!file.pinned) file.pinOrder = nextPinOrder(); file.pinned = !file.pinned; folder.updatedAt = now(); closeDialog(); persist('File pin updated.'); return; }
      if (act === 'select') { closeDialog(); selectMode = true; selectedKeys['file:' + folder.id + ':' + file.id] = true; render(); return; }
      if (act === 'move') { selectedKeys = {}; selectedKeys['file:' + folder.id + ':' + file.id] = true; bulkMoveSelected(); return; }
      if (act === 'rename') {
        showDialog({
          icon: '&#9998;', eyebrow: 'RENAME', title: 'Rename File',
          body: '<input class="dialog-input" id="renameFileInp" value="' + esc(file.name || '') + '">',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Rename', primary: true, onClick: function () {
            var nn = $('#renameFileInp').value.trim(); if (!nn) { showToast('Enter a name.'); return; }
            file.name = nn; folder.updatedAt = now(); closeDialog(); persist('File renamed.');
          } }]
        });
        return;
      }
      if (act === 'priv') { file.isPrivate = !file.isPrivate; folder.updatedAt = now(); closeDialog(); persist('File space updated.'); return; }
      if (act === 'delete') { folder.attachments = folder.attachments.filter(function (x) { return x.id !== file.id; }); folder.updatedAt = now(); closeDialog(); persist('File removed.'); }
    };
  }

  function attachToFolder(folder) {
    var priv = isPrivateActive();
    if (!folder) {
      var candidates = [];
      for (var i = 0; i < state.folders.length; i++) if (!state.folders[i].trashedAt && !!state.folders[i].isPrivate === priv) candidates.push(state.folders[i]);
      if (!candidates.length) {
        var ts = now(), newF = { id: uid(), name: priv ? 'Private Files' : 'Files', description: 'Imported files', createdAt: ts, updatedAt: ts, pinned: false, pinOrder: 999, hidden: false, archived: false, isPrivate: priv, trashedAt: null, expiresAt: null, expireAction: 'archive', attachments: [] };
        state.folders.unshift(newF); persist(); folder = newF;
      } else if (candidates.length === 1) folder = candidates[0];
      else {
        var opts = ''; for (var c = 0; c < candidates.length; c++) opts += '<option value="' + esc(candidates[c].id) + '">' + esc(candidates[c].name) + '</option>';
        showDialog({
          icon: '&#8613;', eyebrow: 'IMPORT FILE', title: 'Choose Target Folder',
          body: '<select class="dialog-select" id="importTargetFolder">' + opts + '</select>',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Choose Files', primary: true, onClick: function () {
            var fid = $('#importTargetFolder').value; closeDialog(); pendingAttachmentKind = 'folder-file'; pendingFolderId = fid;
            if (hasNative()) window.NativeNotes.chooseAttachment('folder-file');
          } }]
        });
        return;
      }
    }
    pendingAttachmentKind = 'folder-file'; pendingFolderId = folder.id;
    if (hasNative()) window.NativeNotes.chooseAttachment('folder-file');
  }

  function handleMore(action) {
    if (action === 'locks') openSecuritySettings();
    else if (action === 'theme') openThemeSettings();
    else if (action === 'notif') openNotificationSettings();
    else if (action === 'faq') openFaqDialog();
    else if (action === 'about') openAboutSupport();
    else if (action === 'backup') {
      showDialog({
        icon: '&#8681;', eyebrow: 'BACKUP & EXPORT', title: 'Workspace Backup & Lists',
        body: '<p class="dialog-copy">Export full workspace, export all assigned counts &amp; titles as <code>.txt</code>, or restore from JSON / ZIP.</p>' +
              '<input class="dialog-input" id="restorePw" type="password" placeholder="Archive password (for encrypted ZIP)" autocomplete="off">' +
              '<div class="action-list">' +
                '<button class="primary" id="btnFullExport">Export Full ZIP/7z</button>' +
                '<button id="btnRestoreFile">Restore File</button>' +
                '<button id="btnAllTxtExport" style="width:100%">All Assigned Counts &amp; Titles (.txt)</button>' +
              '</div>',
        actions: [{ label: 'Close', onClick: closeDialog }]
      });
      $('#btnFullExport').onclick = function () { openExportArchiveDialog(false); };
      $('#btnAllTxtExport').onclick = function () { openExportTxtDialog(false); };
      $('#btnRestoreFile').onclick = function () { var pw = $('#restorePw').value; closeDialog(); if (hasNative()) window.NativeNotes.chooseBackup(pw); };
    }
  }

  // ---- Native Callbacks ----
  window.onNativeAttachment = function (raw) {
    try {
      var res = JSON.parse(raw || '{}');
      if (!res.ok) { showToast(res.error || 'Import failed.'); return; }
      var items = res.batch ? res.batch : [res];
      if (pendingAttachmentKind === 'cover' && pendingFolderId) {
        var f = currentFolder(pendingFolderId);
        if (f && items[0]) { f.cover = { id: uid(), kind: 'image', path: items[0].path, name: items[0].name, mimeType: items[0].mimeType }; f.updatedAt = now(); persist('Folder cover updated.'); }
        return;
      }
      if (pendingAttachmentKind === 'feature' && editorNote && items[0]) {
        editorNote.featureImage = { id: uid(), kind: 'image', path: items[0].path, name: items[0].name, mimeType: items[0].mimeType };
        syncEditorFeatureBar(); showToast('Feature image added.'); return;
      }
      if (pendingAttachmentKind === 'folder-file' && pendingFolderId) {
        var tf = currentFolder(pendingFolderId);
        if (tf) {
          tf.attachments = tf.attachments || [];
          var ts = now(), privFlag = isPrivateActive() || !!tf.isPrivate;
          for (var i = 0; i < items.length; i++) tf.attachments.unshift({ id: uid(), kind: 'file', path: items[i].path, name: items[i].name, mimeType: items[i].mimeType, isPrivate: privFlag, addedAt: ts });
          tf.updatedAt = ts; persist(items.length + ' file(s) imported.');
        }
        return;
      }
      if (editorNote) {
        editorNote.assets = editorNote.assets || [];
        var ed = $('#noteContent'); ed.focus();
        for (var j = 0; j < items.length; j++) {
          var it = items[j], asset = { id: uid(), kind: (it.kind === 'image' || it.kind === 'feature') ? 'image' : 'file', path: it.path, name: it.name, mimeType: it.mimeType };
          editorNote.assets.push(asset);
          var html = asset.kind === 'image'
            ? '<p><img data-asset-id="' + asset.id + '" data-align="center" data-width="100" src="' + esc(attachmentUrl(asset)) + '" alt=""></p>'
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
    var chunks = [], chunkSize = 48 * 1024;
    for (var offset = 0; offset < totalLen; offset += chunkSize) chunks.push(window.NativeNotes.getBackupChunk(token, offset, chunkSize));
    window.NativeNotes.clearBackupPayload(token);
    try {
      var data = JSON.parse(chunks.join(''));
      var importedNotes = (data.state && data.state.notes) ? data.state.notes : (data.notes || []);
      var importedFolders = (data.state && data.state.folders) ? data.state.folders : (data.folders || []);
      var folderIdMap = {};
      for (var i = 0; i < importedFolders.length; i++) {
        var f = importedFolders[i], existing = currentFolder(f.id);
        if (!existing) { var newFid = f.id || uid(); folderIdMap[f.id] = newFid; f.id = newFid; state.folders.push(f); } else folderIdMap[f.id] = existing.id;
      }
      var added = 0;
      for (var j = 0; j < importedNotes.length; j++) {
        var n = importedNotes[j], dup = false;
        for (var k = 0; k < state.notes.length; k++) if (state.notes[k].id === n.id || (state.notes[k].title === n.title && state.notes[k].createdAt === n.createdAt)) { dup = true; break; }
        if (!dup) { n.id = n.id || uid(); if (n.folderId && folderIdMap[n.folderId]) n.folderId = folderIdMap[n.folderId]; state.notes.unshift(n); added++; }
      }
      persist('Restored ' + added + ' note(s) and ' + importedFolders.length + ' folder(s).');
    } catch (e) { showToast('Invalid backup file.'); }
  };

  window.receiveSharedText = function (text) { openEditor(null, 'note'); $('#noteContent').textContent = text; updateEditorCount(); };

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

  function showDialog(cfg) {
    $('#dialogIcon').innerHTML = cfg.icon || '*';
    $('#dialogEyebrow').textContent = cfg.eyebrow || 'WORKSPACE';
    $('#dialogTitle').textContent = cfg.title || '';
    $('#dialogBody').innerHTML = cfg.body || '';
    var actBox = $('#dialogActions'); actBox.innerHTML = '';
    var actions = cfg.actions || [];
    for (var i = 0; i < actions.length; i++) {
      (function (a) {
        var btn = document.createElement('button'); btn.type = 'button'; btn.textContent = a.label;
        if (a.primary) btn.className = 'primary'; if (a.danger) btn.className = 'danger';
        btn.onclick = a.onClick; actBox.appendChild(btn);
      })(actions[i]);
    }
    $('#dialogScrim').classList.remove('hidden');
  }
  function closeDialog() { $('#dialogScrim').classList.add('hidden'); }

  function bindTapAndLongPress(el, onTap, onLongPress) {
    var timer = null, fired = false, sx = 0, sy = 0;
    function getXY(e) { return (e.touches && e.touches.length) ? { x: e.touches[0].clientX, y: e.touches[0].clientY } : { x: e.clientX || 0, y: e.clientY || 0 }; }
    function start(e) { var p = getXY(e); sx = p.x; sy = p.y; fired = false; clearTimeout(timer); timer = setTimeout(function () { fired = true; onLongPress(e); }, 450); }
    function move(e) { var p = getXY(e); if ((p.x - sx) * (p.x - sx) + (p.y - sy) * (p.y - sy) > 196) clearTimeout(timer); }
    function cancel() { clearTimeout(timer); }
    el.addEventListener('touchstart', start); el.addEventListener('touchmove', move); el.addEventListener('touchend', cancel); el.addEventListener('touchcancel', cancel);
    el.addEventListener('mousedown', start); el.addEventListener('mousemove', move); el.addEventListener('mouseup', cancel); el.addEventListener('mouseleave', cancel);
    el.addEventListener('click', function (e) { if (fired) { e.preventDefault(); e.stopPropagation(); fired = false; return; } onTap(e); });
  }

  function wireEvents() {
    document.addEventListener('contextmenu', function (e) {
      var t = e.target;
      while (t && t !== document) {
        if (t.tagName === 'INPUT' || t.tagName === 'TEXTAREA' || (t.classList && (t.classList.contains('rich-editor') || t.classList.contains('crypto-address-text')))) return;
        t = t.parentNode;
      }
      e.preventDefault();
    });

    var segs = $$('.segment');
    for (var i = 0; i < segs.length; i++) {
      (function (btn) {
        var target = btn.getAttribute('data-view');
        bindTapAndLongPress(btn, function () {
          checkSectionAccess(target, target === 'folders' ? folderFilter : filter, function () {
            view = target; if (target !== 'notes') folderId = null; page = 0; clearSelection(); render();
          });
        }, function () {
          if (target === 'notes' || target === 'articles' || target === 'pinned' || target === 'folders') toggleWholePrivate(target);
        });
      })(segs[i]);
    }

    var chips = $$('#filterRow .filter-chip');
    for (var c = 0; c < chips.length; c++) {
      (function (chip) {
        var key = chip.getAttribute('data-filter');
        bindTapAndLongPress(chip, function () {
          checkSectionAccess(view, key, function () {
            if (view === 'folders') folderFilter = key; else filter = key;
            page = 0; clearSelection(); render();
          });
        }, function () { toggleSectionPrivate(key); });
      })(chips[c]);
    }

    $('#btnSpaceExit').onclick = function () {
      wholePrivate = false; sectionPrivate = { all: false, articles: false, pinned: false, folders: false, hidden: false, archived: false, trash: false };
      folderId = null; page = 0; clearSelection(); render(); showToast('Returned to Standard Space');
    };
    $('#spacePillBtn').onclick = function () { if (isPrivateActive()) $('#btnSpaceExit').click(); else toggleWholePrivate(); };
    $('#btnLockNow').onclick = function () {
      sessionUnlocked = { app: false };
      wholePrivate = false; sectionPrivate = { all: false, articles: false, pinned: false, folders: false, hidden: false, archived: false, trash: false };
      if (lockConfig.appLock) promptUnlock('app', 'Notes Locked', 'Verify to unlock workspace.', false, function () { render(); });
      else { render(); showToast('Sections locked.'); }
    };

    $('#searchInput').onfocus = enterSearchMode;
    $('#searchInput').oninput = function () { query = this.value; page = 0; render(); };
    $('#clearSearch').onclick = function () { query = ''; page = 0; render(); $('#searchInput').focus(); };
    $('#searchDoneBtn').onclick = function () { exitSearchMode(); render(); };
    $('#universalSearchBtn').onclick = function () { universalSearch = !universalSearch; page = 0; render(); showToast(universalSearch ? 'Universal Search ON' : 'Universal Search OFF'); };

    $('#sortButton').onclick = openSortFilterDialog;
    $('#selectToggleBtn').onclick = function () { selectMode = !selectMode; if (!selectMode) selectedKeys = {}; render(); };
    $('#pagePrev').onclick = function () { if (page > 0) { page--; render(); } };
    $('#pageNext').onclick = function () { page++; render(); };

    $('#btnSecondaryAction').onclick = function () {
      if (view === 'pinned') { openReorderPinnedDialog(); return; }
      if (view === 'folders' || folderId) attachToFolder(currentFolder(folderId));
      else openFolderForm();
    };
    $('#btnPrimaryAction').onclick = function () {
      if (view === 'folders') openFolderForm();
      else openEditor(null, view === 'articles' ? 'article' : 'note');
    };

    $('#selAllBtn').onclick = selectAllInSection;
    $('#selMoveBtn').onclick = bulkMoveSelected;
    $('#selPrivateBtn').onclick = bulkTogglePrivate;
    $('#selExportBtn').onclick = function () { openExportArchiveDialog(true); };
    $('#selDeleteBtn').onclick = openContextualDeleteDialog;
    $('#selCancelBtn').onclick = function () { clearSelection(); render(); };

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
      cardHoldFired = false; clearTimeout(cardHoldTimer);
      var p = (e.touches && e.touches.length) ? e.touches[0] : e;
      csx = p.clientX || 0; csy = p.clientY || 0;
      var key = findCardKey(e.target, $('#contentArea')); if (!key) return;
      cardHoldTimer = setTimeout(function () { cardHoldFired = true; if (!selectMode) selectMode = true; toggleKeySelected(key); }, 460);
    }
    function moveCardHold(e) { var p = (e.touches && e.touches.length) ? e.touches[0] : e; if ((p.clientX - csx) * (p.clientX - csx) + (p.clientY - csy) * (p.clientY - csy) > 196) clearTimeout(cardHoldTimer); }
    function cancelCardHold() { clearTimeout(cardHoldTimer); }
    $('#contentArea').addEventListener('touchstart', startCardHold); $('#contentArea').addEventListener('touchmove', moveCardHold);
    $('#contentArea').addEventListener('touchend', cancelCardHold); $('#contentArea').addEventListener('touchcancel', cancelCardHold);
    $('#contentArea').addEventListener('mousedown', startCardHold); $('#contentArea').addEventListener('mousemove', moveCardHold);
    $('#contentArea').addEventListener('mouseup', cancelCardHold); $('#contentArea').addEventListener('mouseleave', cancelCardHold);

    $('#contentArea').onclick = function (e) {
      if (cardHoldFired) { cardHoldFired = false; e.preventDefault(); return; }
      var t = e.target;
      while (t && t !== this) {
        if (t.getAttribute('data-note-menu')) { e.stopPropagation(); openNoteActions(t.getAttribute('data-note-menu')); return; }
        if (t.getAttribute('data-folder-menu')) { e.stopPropagation(); openFolderActions(t.getAttribute('data-folder-menu')); return; }
        if (t.getAttribute('data-file-menu')) { e.stopPropagation(); openFileActions(t.getAttribute('data-file-folder'), t.getAttribute('data-file-menu')); return; }
        if (t.getAttribute('data-more')) { handleMore(t.getAttribute('data-more')); return; }
        if (selectMode && t.getAttribute('data-item-key')) { toggleKeySelected(t.getAttribute('data-item-key')); return; }
        if (t.getAttribute('data-note-id')) {
          exitSearchMode();
          var nid = t.getAttribute('data-note-id');
          for (var i = 0; i < state.notes.length; i++) if (state.notes[i].id === nid) { openEditor(state.notes[i]); return; }
        }
        if (t.getAttribute('data-file-id')) {
          var fld = currentFolder(t.getAttribute('data-file-folder')), flid = t.getAttribute('data-file-id');
          if (fld && fld.attachments) for (var j = 0; j < fld.attachments.length; j++) if (fld.attachments[j].id === flid) { if (hasNative()) window.NativeNotes.openAttachment(fld.attachments[j].path, fld.attachments[j].mimeType || 'application/octet-stream'); return; }
        }
        if (t.getAttribute('data-folder-id')) {
          exitSearchMode(); universalSearch = false; folderId = t.getAttribute('data-folder-id');
          view = 'notes'; filter = 'all'; folderSubTab = 'all'; query = ''; page = 0; render(); return;
        }
        t = t.parentNode;
      }
    };

    $('#editorCancel').onclick = closeEditor;
    $('#saveNote').onclick = saveEditor;
    $('#editorPadLock').onclick = function () { setNotepadLock(!editorPadLocked); showToast(editorPadLocked ? 'Notepad locked for reading' : 'Notepad unlocked'); };
    $('#editorPin').onclick = function () { if (editorNote) openPinOptionsDialog(editorNote, 'note'); };
    $('#editorPrivate').onclick = function () { this.classList.toggle('active'); this.textContent = this.classList.contains('active') ? 'Private' : 'Normal'; };
    $('#editorTimer').onclick = function () { if (editorNote) openTimerDialog(editorNote, 'note'); };
    $('#editorFeatureBtn').onclick = function () {
      showDialog({
        icon: '&#9635;', eyebrow: 'FEATURE COVER', title: 'Add Feature Image',
        body: '<div class="action-list"><button class="primary" id="featCamBtn">Camera Photo</button><button class="primary" id="featGalBtn">Choose Gallery</button></div>',
        actions: [{ label: 'Cancel', onClick: closeDialog }]
      });
      $('#featCamBtn').onclick = function () { closeDialog(); pendingAttachmentKind = 'feature'; pendingFolderId = null; if (hasNative() && window.NativeNotes.chooseCameraImage) window.NativeNotes.chooseCameraImage('feature'); };
      $('#featGalBtn').onclick = function () { closeDialog(); pendingAttachmentKind = 'feature'; pendingFolderId = null; if (hasNative()) window.NativeNotes.chooseAttachment('feature'); };
    };
    $('#editorFeatureRemove').onclick = function () { if (editorNote) { editorNote.featureImage = null; syncEditorFeatureBar(); } };
    $('#noteContent').oninput = updateEditorCount;
    $('#noteContent').onclick = function (e) { if (e.target && e.target.tagName === 'IMG') openImageFormatDialog(e.target); };

    var fmtBtns = $$('.format-bar [data-command]');
    for (var f = 0; f < fmtBtns.length; f++) fmtBtns[f].onclick = function () { document.execCommand(this.getAttribute('data-command'), false, this.getAttribute('data-value') || null); $('#noteContent').focus(); };
    $('#insertLink').onclick = function () {
      var sel = window.getSelection(); richSelectionRange = sel && sel.rangeCount ? sel.getRangeAt(0).cloneRange() : null;
      showDialog({
        icon: '&#8599;', eyebrow: 'LINK', title: 'Insert Link',
        body: '<input class="dialog-input" id="linkUrlInp" type="url" placeholder="https://example.com">',
        actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Insert', primary: true, onClick: function () {
          var u = $('#linkUrlInp').value.trim(); if (!u) return; if (!/^[a-z]+:/i.test(u)) u = 'https://' + u;
          closeDialog(); $('#noteContent').focus();
          if (richSelectionRange) { var s = window.getSelection(); s.removeAllRanges(); s.addRange(richSelectionRange); }
          document.execCommand('createLink', false, u);
        } }]
      });
    };
    $('#attachCamera').onclick = function () { pendingAttachmentKind = 'image'; pendingFolderId = null; if (hasNative() && window.NativeNotes.chooseCameraImage) window.NativeNotes.chooseCameraImage('image'); };
    $('#attachImage').onclick = function () { pendingAttachmentKind = 'image'; pendingFolderId = null; if (hasNative()) window.NativeNotes.chooseAttachment('image'); };
    $('#attachFile').onclick = function () { pendingAttachmentKind = 'file'; pendingFolderId = null; if (hasNative()) window.NativeNotes.chooseAttachment('file'); };
    $('#exportCurrentBtn').onclick = function () {
      if (!editorNote) return;
      var draft = clone(editorNote);
      draft.title = $('#noteTitle').value.trim() || 'Untitled';
      draft.content = dehydrateContent($('#noteContent').innerHTML);
      draft.category = $('#editorCategory').value.trim();
      draft.tags = $('#editorTags').value.trim();
      var num = parseInt($('#editorAssignNum').value, 10);
      draft.assignedNumber = (!isNaN(num) && num > 0) ? num : null;
      openExportNoteDocDialog(draft);
    };
    $('#shareCurrent').onclick = function () { if (editorNote && hasNative()) window.NativeNotes.shareNote($('#noteTitle').value || 'Notes', $('#noteContent').innerHTML); };

    $('#dialogCloseX').onclick = closeDialog;
    $('#dialogScrim').onclick = function (e) { if (e.target === this) closeDialog(); };
    $('#lockCancelBtn').onclick = closeLockScreen;
    $('#lockBioBtn').onclick = function () {
      if (hasNative() && window.NativeNotes.requestBiometric) {
        $('#lockInputWrap').classList.add('hidden'); $('#lockUnlockBtn').classList.add('hidden');
        $('#lockSubtitle').textContent = 'Waiting for Biometric verification...';
        window.NativeNotes.requestBiometric($('#lockTitle').textContent, 'Verify your identity', scopeHasSecret(activeLockScope));
      }
    };
    $('#lockUnlockBtn').onclick = function () {
      var attempt = $('#lockSecretInput').value;
      var map = lockConfig.sectionSecrets || {}, sc = map[activeLockScope] || {}, hasSecCustom = !!(sc.hasPin || sc.hasPass);
      var type = hasSecCustom ? (sc.hasPin ? 'pin' : 'password') : ((lockConfig.lockMethod === 'password' && lockConfig.hasPassword) || !lockConfig.hasPin ? 'password' : 'pin');
      if (hasNative() && window.NativeNotes.verifySectionSecret) {
        var r = JSON.parse(window.NativeNotes.verifySectionSecret(activeLockScope, type, attempt));
        if (r.ok && lockCallback) { lockCallback(); return; }
      }
      showToast('Incorrect ' + (type === 'pin' ? 'PIN' : 'Password') + '.');
      $('#lockSecretInput').value = '';
    };

    setInterval(function () { processExpiredItems(); }, 1000);
  }

  function init() {
    refreshLockConfig();
    if (lockConfig.appLock && !sessionUnlocked.app) {
      promptUnlock('app', 'Unlock Notes', 'App Lock is enabled.', false, function () { render(); });
    }
    openDb(function (err) {
      if (err) { showToast(err.message); return; }
      readWorkspace(function (stored) {
        if (stored && stored.notes && stored.folders) {
          state.notes = stored.notes; state.folders = stored.folders;
          if (stored.prefs) {
            state.prefs.sort = stored.prefs.sort || 'recent';
            state.prefs.theme = stored.prefs.theme || 'DARK';
            state.prefs.themeHex = stored.prefs.themeHex || DEFAULT_HEX;
            state.prefs.timeFormat = stored.prefs.timeFormat || '12h';
          }
        }
        if (hasNative()) {
          if (window.NativeNotes.getTheme) state.prefs.theme = window.NativeNotes.getTheme() || state.prefs.theme;
          if (window.NativeNotes.getThemeHex) state.prefs.themeHex = window.NativeNotes.getThemeHex() || state.prefs.themeHex;
        }
        migrateLegacyVaultIfPresent();
        applyTheme(false);
        wireEvents();
        window.syncFromNativeQueue();
        syncNotificationsToNative();
        if (!lockConfig.appLock || sessionUnlocked.app) { render(); processExpiredItems(); }
      });
    });
  }

  init();
})();
