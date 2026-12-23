(function () {
  'use strict';

  var DB_NAME = 'unique-select-notes-263';
  var DB_VERSION = 1;
  var DEFAULT_HEX = '#38BDF8';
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
  function t(key) { return window.usnTranslate ? window.usnTranslate(state.prefs.lang || 'en', key) : key; }

  var SVG_PLUS = '<svg class="btn-svg" viewBox="0 0 24 24" aria-hidden="true"><path d="M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z"/></svg>';
  var SVG_UPLOAD = '<svg class="btn-svg" viewBox="0 0 24 24" aria-hidden="true"><path d="M9 16h6v-6h4l-7-7-7 7h4v6zm-4 2h14v2H5v-2z"/></svg>';
  var SVG_REORDER = '<svg class="btn-svg" viewBox="0 0 24 24" aria-hidden="true"><path d="M16 17.01V10h-2v7.01h-3L15 21l4-3.99h-3zM9 3L5 6.99h3V14h2V6.99h3L9 3z"/></svg>';
  var SVG_FOLDER = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 4H4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-8l-2-2z"/></svg>';
  var SVG_UP = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 5h16v2H4zm8 3l-6 6h4v5h4v-5h4l-6-6z"/></svg>';
  var SVG_DN = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 17h16v2H4zm8-2l6-6h-4V4h-4v5H6l6 6z"/></svg>';
  var SVG_RESET = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5V1L7 6l5 5V7c3.31 0 6 2.69 6 6s-2.69 6-6 6-6-2.69-6-6H4c0 4.42 3.58 8 8 8s8-3.58 8-8-3.58-8-8-8z"/></svg>';
  var SVG_PIN = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M16 12V4h1V2H7v2h1v8l-2 2v2h5.2v6h1.6v-6H18v-2l-2-2z"/></svg>';
  var SVG_BELL = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 22c1.1 0 2-.9 2-2h-4a2 2 0 0 0 2 2zm6-6v-5c0-3.07-1.64-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2z"/></svg>';
  var SVG_LOCK = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M17 9h-1V7a4 4 0 0 0-8 0v2H7a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-8a2 2 0 0 0-2-2zm-7-2a2 2 0 1 1 4 0v2h-4V7z"/></svg>';
  var SVG_NOTE = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8l-6-6zm2 16H8v-2h8v2zm0-4H8v-2h8v2zm-3-5V3.5L18.5 9H13z"/></svg>';
  var SVG_ART = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-5 14H7v-2h7v2zm3-4H7v-2h10v2zm0-4H7V7h10v2z"/></svg>';
  var SVG_FILE = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8l-6-6zm-1 7V3.5L18.5 9H13z"/></svg>';
  var SVG_EDIT_SM = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25z"/></svg>';
  var SVG_CAT = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 2l-5.5 9h11L12 2zm5.5 11a4.5 4.5 0 1 0 0 9 4.5 4.5 0 0 0 0-9zM3 21.5h8v-8H3v8z"/></svg>';
  var SVG_TAG = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M21.41 11.58l-9-9C12.05 2.22 11.55 2 11 2H4c-1.1 0-2 .9-2 2v7c0 .55.22 1.05.59 1.42l9 9c.36.36.86.58 1.41.58.55 0 1.05-.22 1.41-.59l7-7c.37-.36.59-.86.59-1.41s-.23-1.06-.59-1.42z"/></svg>';
  var SVG_SHARE = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92s2.92-1.31 2.92-2.92-1.31-2.92-2.92-2.92z"/></svg>';
  var SVG_EXP = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 20h14v-2H5v2zM19 9h-4V3H9v6H5l7 7 7-7z"/></svg>';
  var SVG_MOVE = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 4H4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-8l-2-2z"/></svg>';
  var SVG_TIMER = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M15 1H9v2h6V1zm-4 13h2V8h-2v6zm8.03-6.61l1.42-1.42c-.43-.51-.9-.99-1.41-1.41l-1.42 1.42A8.962 8.962 0 0 0 12 4c-4.97 0-9 4.03-9 9s4.02 9 9 9a8.994 8.994 0 0 0 7.03-14.61z"/></svg>';
  var SVG_ARCHIVE = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20.54 5.23l-1.39-1.68C18.88 3.21 18.47 3 18 3H6c-.47 0-.88.21-1.16.55L3.46 5.23C3.17 5.57 3 6.02 3 6.5V19c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V6.5c0-.48-.17-.93-.46-1.27z"/></svg>';
  var SVG_HIDE = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16z"/></svg>';
  var SVG_DEL = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z"/></svg>';
  var SVG_COVER = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M21 19V5c0-1.1-.9-2-2-2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2zM8.5 13.5l2.5 3.01L14.5 12l4.5 6H5l3.5-4.5z"/></svg>';
  var SVG_SPACE = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4z"/></svg>';
  var SVG_RESTORE = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M13 3a9 9 0 0 0-9 9H1l3.89 3.89.07.14L9 12H6c0-3.87 3.13-7 7-7s7 3.13 7 7-3.13 7-7 7c-1.93 0-3.68-.79-4.94-2.06l-1.42 1.42A8.954 8.954 0 0 0 13 21a9 9 0 0 0 0-18z"/></svg>';
  var SVG_GLOBE = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm-1 17.93c-3.95-.49-7-3.85-7-7.93 0-.62.08-1.21.21-1.79L9 15v1c0 1.1.9 2 2 2v1.93zm6.9-2.54c-.26-.81-1-1.39-1.9-1.39h-1v-3c0-.55-.45-1-1-1H8v-2h2c.55 0 1-.45 1-1V7h2c1.1 0 2-.9 2-2v-.41c2.93 1.19 5 4.06 5 7.41 0 2.08-.8 3.97-2.1 5.39z"/></svg>';
  var SVG_COPY = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M16 1H4c-1.1 0-2 .9-2 2v14h2V3h12V1zm3 4H8c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h11c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 16H8V7h11v14z"/></svg>';
  var SVG_PLAY = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M8 5v14l11-7z"/></svg>';
  var SVG_CLIPBOARD = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M19 3h-4.18C14.4 1.84 13.3 1 12 1s-2.4.84-2.82 2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-7 0c.55 0 1 .45 1 1s-.45 1-1 1-1-.45-1-1 .45-1 1-1zm7 16H5V5h2v3h10V5h2v14z"/></svg>';
  var SVG_PASTE = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M19 2h-4.18C14.4.84 13.3 0 12 0S9.6.84 9.18 2H5c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-7 0c.55 0 1 .45 1 1s-.45 1-1 1-1-.45-1-1 .45-1 1-1zm5 12h-3v3h-4v-3H7v-2h3V9h4v3h3v2z"/></svg>';
  var SVG_UNARCH = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20.54 5.23l-1.39-1.68C18.88 3.21 18.47 3 18 3H6c-.47 0-.88.21-1.16.55L3.46 5.23C3.17 5.57 3 6.02 3 6.5V19c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V6.5c0-.48-.17-.93-.46-1.27zM12 9.5l5.5 5.5H14v2h-4v-2H6.5L12 9.5z"/></svg>';
  var SVG_INFO = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z"/></svg>';
  var PROPRIETARY_LICENSE =
    'PROPRIETARY SOFTWARE LICENSE\n' +
    'ALL RIGHTS RESERVED\n\n' +
    'Copyright (c) 2026 Unique Select.\n' +
    'All rights reserved.\n\n' +
    '1. OWNERSHIP\n\n' +
    'All rights, title and interest in the original software, source code, architecture, original\n' +
    'designs, UI/UX, graphics, documentation and associated materials remain with their respective copyright holders.\n\n' +
    '2. PUBLICATION\n\n' +
    'The source code is publicly available for viewing\n' +
    'and inspection purposes only.\n\n' +
    'Public availability does not constitute permission\n' +
    'to use, reproduce, modify, distribute, sublicense, commercialize or create derivative works.\n\n' +
    '3. RESTRICTIONS\n\n' +
    'Without prior written permission from the copyright holder, no person or organization may:\n\n' +
    '- Copy or reproduce the software.\n' +
    '- Modify or adapt the source code.\n' +
    '- Create derivative applications.\n' +
    '- Reuse or reproduce protected UI/UX designs.\n' +
    '- Redistribute or republish the software.\n' +
    '- Commercialize or sublicense the software.\n' +
    '- Rebrand or present the software as their own.\n\n' +
    '4. INTELLECTUAL PROPERTY\n\n' +
    'All applicable copyright, trademark, patent and other intellectual property rights are reserved.\n\n' +
    'No patent licence or trademark licence is granted under this agreement.\n\n' +
    '5. PERMISSIONS\n\n' +
    'Any additional rights must be expressly granted in writing by the copyright holder.\n\n' +
    '6. NO WARRANTY\n\n' +
    'The software is provided "AS IS", without warranty of any kind, to the extent permitted by law.';

  var db = null;
  var state = {
    notes: [],
    folders: [],
    files: [],
    subsections: [],
    themes: [],
    combinedThemes: [],
    soundPacks: [],
    plugins: [],
    trackballs: [],
    cursors: [],
    mtItems: [],
    fmMeta: {},
    taxMeta: { std_cat: {}, priv_cat: {}, std_tag: {}, priv_tag: {} },
    sectionTaxMeta: {},
    prefs: {
      sort: 'recent', theme: 'DARK', themeHex: DEFAULT_HEX,
      activeThemeId: '',
      activeCombinedId: '',
      activeSoundPackId: '',
      activeTrackballId: '',
      activeCursorId: '',
      trackballThemeColor: true,
      trackballSize: 58,
      trackballSensitivity: 2.2,
      cursorSize: 26,
      themeOpacity: 82,
      timeFormat: '12h', timezone: 'auto', lang: 'en',
      defaultMediaWidth: 50, defaultMediaHeight: 0,
      scrollWidth: 5, scrollOpacity: 55,
      appFullscreen: false,
      notepadSeeThrough: false,
      sounds: { enabled: true, preset: 'crystal', volume: 70, map: {} },
      ambience: {
        enabled: false, inheritInEditor: true, image: null, gif: null, video: null, audio: null,
        opacity: 40, timingMode: 'always', startTime: '00:00:00', endTime: '23:59:59',
        stopAtTs: 0, audioPlaying: false
      }
    }
  };
  var advFilter = {
    category: '', tag: '', dateMode: 'all', customDate: '',
    timeFrom: '', timeTo: '', timeWindow: 'all', onlyAssigned: false
  };

  var view = 'notes';          // 'notes' | 'articles' | 'pinned' | 'folders' | 'filemanager' | 'files' | 'categories' | 'tags' | 'more'
  var filter = 'all';          // 'all' | 'drafts' | 'hidden' | 'archived' | 'trash'
  var fmMode = 'off';          // 'off' | 'standard'
  var fmVolumes = [], fmPrivateRoot = '', fmCurrentPath = '', fmEntries = [], fmHasPerm = false, fmLastError = '';
  var fmLastTapSegTs = 0;
  var miniTheatreOpen = false, miniTheatreMinimized = false, miniTheatreFullscreen = false;
  var miniTheatreHeight = 128, miniTheatreContent = { kind: 'none', title: '', text: '', path: '', mimeType: '' };
  var miniTheatreUnlockedMap = {}, mtQuery = '', mtFilter = 'all';
  var mgrShowFilters = false;
  var folderFilter = 'all';
  var folderId = null;
  var folderSubTab = 'all';
  var folderCatFilter = '';
  var folderTagFilter = '';
  var secTaxFilterState = {};
  var pinnedSubTab = 'all';
  var pinnedFilter = 'all';
  var fileTypeTab = 'all';
  var fileExtFilter = 'all';
  var fileExtQuery = '';
  var activeCatFilter = '';
  var activeTagFilter = '';
  var query = '';
  var universalSearch = false;
  var searchScope = 'current';
  var homeDrawerOpen = false;
  var topDrawerOpen = false;
  var workspaceLoaded = false;
  var notepadFullscreen = false;
  var pendingAmbienceTarget = 'global';
  var modalStack = [];
  var currentDialogSpec = null;
  var isReopeningDialog = false;

  var wholePrivate = false;
  var sectionPrivate = {
    all: false, drafts: false, articles: false, pinned: false,
    folders: false, files: false, categories: false, tags: false, hidden: false, archived: false, trash: false
  };
  function resetAllSectionPrivate() {
    sectionPrivate = {
      all: false, drafts: false, articles: false, pinned: false,
      folders: false, files: false, categories: false, tags: false, hidden: false, archived: false, trash: false
    };
  }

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
  var secModalTab = 'standard';

  var selectMode = false;
  var selectedKeys = {};
  var selectionOrder = [];
  var clipboardTasks = [];
  var pendingExportHereTarget = null;
  var swapPickedId = null;
  var activeSubSections = {};
  var activeSubSecSearch = '';
  var activeTaxSearch = '';
  var createContextOverride = null;
  var pendingBulkEditDraft = null;

  var editingId = null;
  var editorNote = null;
  var editorFileTarget = null;
  var editorOrigNote = null;
  var editorExistedBeforeOpen = false;
  var editorInitialSnap = '';
  var editorPadLocked = false;
  var editorLockReadOnly = false;
  var pastePlainMode = false;
  var editorHtmlMode = false;
  var lastBgGifPath = '';
  var stableViewportH = 0, stableViewportW = 0;
  var pendingAttachmentKind = 'image';
  var pendingFolderId = null;
  var pendingFolderDraft = null;
  var pendingSubSectionId = null;
  var pendingOriginSection = null;
  var pendingImportMode = 'files';
  var richSelectionRange = null;
  var toastTimer = null;
  var toastHideTimer = null;
  var iceDragMoveFn = null;
  var iceDragUpFn = null;
  var dragCleanupFn = null;
  var dragAutoScrollTimer = null;
  var pendingSoundEventKey = '';
  var pendingThemeImportCallback = null;
  var pendingThemeMediaTarget = null;
  var pendingThemeEditId = '';
  var pendingShortcutLabel = 'My Space';
  var activeDialogTriggerId = '';
  var activeThemeCat = '';
  var activeThemeCatQ = '';
  var activeThemeTag = '';
  var activeThemeTagQ = '';
  var activeThemeSub = '__all__';
  var activeThemeQuery = '';
  var activeCombinedCat = '';
  var activeCombinedCatQ = '';
  var activeCombinedTag = '';
  var activeCombinedTagQ = '';
  var activeCombinedSub = '__all__';
  var activeCombinedQuery = '';
  var pendingCombinedEditId = '';
  var activeSoundCat = '';
  var activeSoundCatQ = '';
  var activeSoundTag = '';
  var activeSoundTagQ = '';
  var activeSoundSub = '__all__';
  var activeSoundQuery = '';
  var pendingSoundPackEditId = '';
  var pendingSoundAttachPackId = '';
  var reorderSortDir = {};
  var uiAudioCtx = null;
  var uiAudioPlayer = null;
  var calcUnlockedSession = false;
  var calcAutoBioFired = false;
  var lastBgImgPath = '';
  var lastBgVidPath = '';
  var lastBgAudPath = '';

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

  function flashControl(el, holdMs) {
    if (!el || !el.classList) return;
    el.classList.add('tap-flash');
    setTimeout(function () { try { el.classList.remove('tap-flash'); } catch (e) { } }, holdMs || 340);
  }
  function setBtnLabel(btn, label) {
    if (!btn) return;
    var sp = btn.querySelector ? btn.querySelector('span') : null;
    if (sp) sp.textContent = label;
    else btn.textContent = label;
  }

  function syncWidgetSnapshotToNative() {
    if (!hasNative() || !window.NativeNotes.syncWidgetSnapshot) return;
    try {
      function mkRow(item, kind) {
        var title = kind === 'folder' ? (item.name || 'Folder') : (kind === 'sfile' ? (item.name || 'File') : (item.title || 'Untitled'));
        var bodyTxt = kind === 'folder' ? (item.description || '') : (kind === 'sfile' ? (item.textPreview || '') : plainText(item.content || ''));
        var sub = kind === 'folder' ? (item.description || ((item.attachments || []).length + ' file(s)'))
                : (kind === 'sfile' ? (item.mimeType || 'File') : (item.description || bodyTxt || 'Note'));
        return {
          id: item.id || '',
          num: (typeof item.assignedNumber === 'number' && item.assignedNumber > 0) ? item.assignedNumber : 0,
          title: String(title).slice(0, 80),
          description: String(item.description || '').slice(0, 140),
          body: String(bodyTxt).slice(0, 1600),
          sub: String(sub).slice(0, 90),
          category: String(item.category || '').slice(0, 48),
          tags: String(item.tags || '').slice(0, 80),
          folderId: item.folderId || '',
          subSectionId: item.subSectionId || '',
          isPrivate: !!item.isPrivate,
          kind: kind === 'note' ? (item.kind === 'article' ? 'article' : 'note') : kind
        };
      }
      var snap = { notes: [], articles: [], pinned: [], folders: [], files: [], subsections: [], categories: [], tags: [], themeHex: state.prefs.themeHex || DEFAULT_HEX };
      var i;
      var tm = state.taxMeta || {};
      function pushTaxSnap(mapObj, dest) {
        if (!mapObj) return;
        for (var tk in mapObj) if (mapObj.hasOwnProperty(tk) && mapObj[tk]) {
          dest.push({ id: tk, name: mapObj[tk].name || tk, num: mapObj[tk].assignedNumber || 0 });
        }
      }
      pushTaxSnap(tm.std_cat, snap.categories);
      pushTaxSnap(tm.std_tag, snap.tags);
      var allSubs = state.subsections || [];
      for (i = 0; i < allSubs.length; i++) {
        if (!allSubs[i].isPrivate) snap.subsections.push({ id: allSubs[i].id, name: allSubs[i].name, sectionKey: allSubs[i].sectionKey || 'notes', order: allSubs[i].order || (i + 1) });
      }
      for (i = 0; i < state.notes.length; i++) {
        var n = state.notes[i];
        if (n.isPrivate || n.trashedAt || n.hidden || n.archived || n.isDraft || n.locked) continue;
        var nr = mkRow(n, 'note');
        if (n.kind === 'article') snap.articles.push(nr); else snap.notes.push(nr);
        if (n.pinned) snap.pinned.push(nr);
      }
      for (i = 0; i < state.folders.length; i++) {
        var f = state.folders[i];
        if (f.isPrivate || f.trashedAt || f.hidden || f.archived || f.locked) continue;
        var fr = mkRow(f, 'folder');
        snap.folders.push(fr);
        if (f.pinned) snap.pinned.push(fr);
      }
      var sfs = state.files || [];
      for (i = 0; i < sfs.length; i++) {
        var sf = sfs[i];
        if (sf.isPrivate || sf.trashedAt || sf.hidden || sf.archived) continue;
        var sfr = mkRow(sf, 'sfile');
        snap.files.push(sfr);
        if (sf.pinned) snap.pinned.push(sfr);
      }
      window.NativeNotes.syncWidgetSnapshot(JSON.stringify(snap));
    } catch (e) { }
  }

  function resolveAudioSrc(audObj) {
    if (!audObj) return '';
    if (audObj.dataUri && String(audObj.dataUri).indexOf('data:') === 0) return audObj.dataUri;
    if (audObj.path && hasNative() && window.NativeNotes.attachmentUrl) {
      return window.NativeNotes.attachmentUrl(audObj.path, audObj.mimeType || 'audio/*');
    }
    return '';
  }

  function soundFallbackKey(eventKey) {
    if (!eventKey) return 'tap';
    var k = String(eventKey);
    if (k.indexOf('add_') === 0) return 'add';
    if (k.indexOf('ed_') === 0 || k === 'editor_format' || k === 'editor_html') return k === 'ed_save' ? 'save' : (k === 'ed_share' ? 'share' : (k === 'ed_export' ? 'export' : 'tap'));
    if (k.indexOf('sel_') === 0) return k === 'sel_delete' ? 'delete' : (k === 'sel_export' ? 'export' : (k === 'sel_move' ? 'move' : 'select_toggle'));
    if (k.indexOf('badge_') === 0) return k === 'badge_lock' ? 'lock' : 'tap';
    if (k.indexOf('sec_cat_') === 0 || k.indexOf('sec_tag_') === 0 || k.indexOf('subsec_') === 0) return k.indexOf('reorder') >= 0 ? 'reorder' : 'filter';
    if (k.indexOf('dialog_') === 0) return k === 'dialog_confirm' ? 'save' : 'tap';
    if (k.indexOf('trackball_') === 0 || k === 'radial_item') return 'tap';
    if (k.indexOf('plugin_') === 0) return 'open';
    var fallbacks = {
      nav_tab: 'tap', drawer_toggle: 'tap', top_drawer_toggle: 'drawer_toggle',
      space_switch: 'lock', space_pill: 'space_switch', space_exit: 'space_switch',
      fullscreen_toggle: 'tap', select_toggle: 'tap',
      filter: 'tap', sort_filter: 'filter', search: 'tap', search_global: 'search', search_scope: 'search',
      menu: 'open', card_menu: 'menu', quick_actions: 'menu', card_open: 'open',
      move: 'reorder', section_reorder: 'reorder', export: 'save', share: 'save',
      cat_section: 'nav_tab', tag_section: 'nav_tab', folder_back: 'tap',
      topbar_brand: 'tap', audio_toggle: 'tap', overview_stats: 'tap',
      card_assign_num: 'tap', card_select_chk: 'select_toggle', scroll_jump: 'tap'
    };
    return fallbacks[k] || 'tap';
  }

  function playUiSound(eventKey) {
    try {
      var snd = state.prefs && state.prefs.sounds;
      if (!snd || !snd.enabled || snd.preset === 'none') return;
      var vol = Math.max(0.05, Math.min(1, (snd.volume || 70) / 100));
      var mp = snd.map || {};
      var custom = mp[eventKey] || mp[soundFallbackKey(eventKey)] || snd.defaultAudio || null;
      if (hasNative() && window.NativeNotes.playUiSoundNative) {
        window.NativeNotes.playUiSoundNative(
          snd.preset || 'crystal',
          eventKey || 'tap',
          vol,
          custom && custom.path ? String(custom.path) : '',
          custom && custom.dataUri ? String(custom.dataUri) : ''
        );
        return;
      }
      var audSrc = resolveAudioSrc(custom);
      if (audSrc) {
        if (!uiAudioPlayer) uiAudioPlayer = document.createElement('audio');
        uiAudioPlayer.src = audSrc;
        uiAudioPlayer.volume = vol;
        uiAudioPlayer.currentTime = 0;
        var pr = uiAudioPlayer.play();
        if (pr && pr.catch) pr.catch(function () { });
        return;
      }
      var Ctx = window.AudioContext || window.webkitAudioContext;
      if (!Ctx) return;
      if (!uiAudioCtx) uiAudioCtx = new Ctx();
      var startOsc = function () {
        var baseFreq = {
          tap: 640, open: 780, save: 880, delete: 240, lock: 330, unlock: 960, reorder: 520, error: 190, notify: 1040,
          nav_tab: 680, drawer_toggle: 580, space_switch: 440, fullscreen_toggle: 740,
          add_note: 720, add_article: 760, add_folder: 690, add_file: 710, add_import: 820,
          select_toggle: 610, filter: 660, search: 750, menu: 630, move: 560, export: 860, share: 900,
          editor_format: 700, editor_html: 540
        }[eventKey] || 600;
        var mult = snd.preset === 'mechanical' ? 0.72 : (snd.preset === 'soft' ? 0.85 : (snd.preset === 'sci-fi' ? 1.35 : (snd.preset === 'retro' ? 1.1 : 1)));
        var osc = uiAudioCtx.createOscillator(), gain = uiAudioCtx.createGain();
        osc.type = snd.preset === 'retro' ? 'square' : (snd.preset === 'mechanical' ? 'triangle' : (snd.preset === 'sci-fi' ? 'sawtooth' : 'sine'));
        osc.frequency.setValueAtTime(baseFreq * mult, uiAudioCtx.currentTime);
        if (eventKey === 'save' || eventKey === 'unlock' || eventKey === 'notify') osc.frequency.exponentialRampToValueAtTime(baseFreq * mult * 1.35, uiAudioCtx.currentTime + 0.08);
        if (eventKey === 'delete' || eventKey === 'error') osc.frequency.exponentialRampToValueAtTime(Math.max(110, baseFreq * mult * 0.65), uiAudioCtx.currentTime + 0.11);
        gain.gain.setValueAtTime(vol * 0.18, uiAudioCtx.currentTime);
        gain.gain.exponentialRampToValueAtTime(0.001, uiAudioCtx.currentTime + 0.12);
        osc.connect(gain); gain.connect(uiAudioCtx.destination);
        osc.start(); osc.stop(uiAudioCtx.currentTime + 0.13);
      };
      if (uiAudioCtx.state === 'suspended' && uiAudioCtx.resume) {
        uiAudioCtx.resume().then(startOsc).catch(function () { });
      } else {
        startOsc();
      }
    } catch (e) { }
  }

  function persist(message) {
    ensureSectionCounts();
    writeWorkspace(function (err) {
      if (err) { playUiSound('error'); showToast(err.message || 'Could not save changes.'); return; }
      syncNotificationsToNative();
      syncWidgetSnapshotToNative();
      syncAmbienceDom();
      updateOverview();
      render();
      if (message) showToast(message);
    });
  }

  function currentFolder(id) {
    if (!id) return null;
    for (var i = 0; i < state.folders.length; i++) if (state.folders[i].id === id) return state.folders[i];
    return null;
  }

  // ---- Per-Section Independent # Count (Sequential 1..N per Container: Folders First, Notes, Files) ----
  function getItemBucket(item, kind, parentFolder) {
    var priv = !!(item && item.isPrivate) ? 'p' : 's';
    if (kind === 'file') {
      if (parentFolder && parentFolder.trashedAt) return priv + ':trash';
      return parentFolder ? (priv + ':container:' + parentFolder.id) : (priv + ':sec:files');
    }
    if (item && item.trashedAt) return priv + ':trash';
    if (item && item.archived) return priv + ':archived';
    if (item && item.hidden) return priv + ':hidden';
    if (kind === 'folder') {
      var pid = (item && item.parentId && currentFolder(item.parentId) && !currentFolder(item.parentId).trashedAt) ? item.parentId : 'root';
      if (pid !== 'root') return priv + ':container:' + pid;
      var fSec = (item && item.originSection) || 'folders';
      return priv + ':sec:' + fSec;
    }
    if (kind === 'sfile') {
      var sfSec = (item && item.originSection && item.originSection !== 'shared') ? item.originSection : 'files';
      return priv + ':sec:' + sfSec;
    }
    if (item && item.isDraft) return priv + ':drafts';
    if (item && item.folderId && currentFolder(item.folderId) && !currentFolder(item.folderId).trashedAt) {
      return priv + ':container:' + item.folderId;
    }
    var nDef = (item && item.kind === 'article') ? 'articles' : 'notes';
    var nSec = (item && item.originSection) || nDef;
    if (nSec === 'notes' && nDef === 'articles') nSec = 'articles';
    return priv + ':sec:' + nSec;
  }

  function listBucketEntries(bucketKey) {
    var arr = [];
    for (var i = 0; i < state.notes.length; i++) {
      var n = state.notes[i];
      if (getItemBucket(n, 'note') === bucketKey) arr.push({ item: n, rk: 1, ts: n.createdAt || n.updatedAt || 0 });
    }
    for (var j = 0; j < state.folders.length; j++) {
      var f = state.folders[j];
      if (getItemBucket(f, 'folder') === bucketKey) arr.push({ item: f, rk: 0, ts: f.createdAt || f.updatedAt || 0 });
      var atts = f.attachments || [];
      for (var k = 0; k < atts.length; k++) {
        var fl = atts[k];
        if (getItemBucket(fl, 'file', f) === bucketKey) arr.push({ item: fl, rk: 2, ts: fl.addedAt || f.createdAt || 0 });
      }
    }
    var sf = state.files || [];
    for (var s = 0; s < sf.length; s++) {
      if (getItemBucket(sf[s], 'sfile') === bucketKey) arr.push({ item: sf[s], rk: 2, ts: sf[s].createdAt || sf[s].updatedAt || 0 });
    }
    var isContainer = bucketKey.indexOf(':container:') >= 0;
    arr.sort(function (a, b) {
      if (isContainer && a.rk !== b.rk) return a.rk - b.rk;
      var na = (typeof a.item.assignedNumber === 'number' && a.item.assignedNumber > 0) ? a.item.assignedNumber : 9999999;
      var nb = (typeof b.item.assignedNumber === 'number' && b.item.assignedNumber > 0) ? b.item.assignedNumber : 9999999;
      if (na !== nb) return na - nb;
      return b.ts - a.ts;
    });
    return arr;
  }

  function firstFreeNumberInBucket(bucketKey, excludeItem) {
    var entries = listBucketEntries(bucketKey), used = {};
    for (var i = 0; i < entries.length; i++) {
      if (excludeItem && entries[i].item === excludeItem) continue;
      var n = entries[i].item.assignedNumber;
      if (typeof n === 'number' && n > 0) used[n] = true;
    }
    var cand = 1;
    while (used[cand]) cand++;
    return cand;
  }

  function nextFreeNumberInBucket(bucketKey) {
    return firstFreeNumberInBucket(bucketKey, null);
  }

  function ensureSectionCounts() {
    var seen = {}, allBuckets = [];
    function track(b) { if (!seen[b]) { seen[b] = true; allBuckets.push(b); } }
    for (var i = 0; i < state.notes.length; i++) track(getItemBucket(state.notes[i], 'note'));
    for (var j = 0; j < state.folders.length; j++) {
      var f = state.folders[j];
      track(getItemBucket(f, 'folder'));
      var atts = f.attachments || [];
      for (var k = 0; k < atts.length; k++) track(getItemBucket(atts[k], 'file', f));
    }
    var sf = state.files || [];
    for (var s = 0; s < sf.length; s++) track(getItemBucket(sf[s], 'sfile'));
    for (var b = 0; b < allBuckets.length; b++) {
      var entries = listBucketEntries(allBuckets[b]);
      for (var e = 0; e < entries.length; e++) {
        entries[e].item.assignedNumber = e + 1;
      }
    }
  }

  function shiftBucketAfterRemove(bucketKey, removedNumber) {
    if (!(typeof removedNumber === 'number' && removedNumber > 0)) return;
    var entries = listBucketEntries(bucketKey);
    for (var i = 0; i < entries.length; i++) {
      var n = entries[i].item.assignedNumber;
      if (typeof n === 'number' && n > removedNumber) entries[i].item.assignedNumber = n - 1;
    }
  }

  function insertIntoBucketAt(item, bucketKey, targetNumber) {
    var pos = (typeof targetNumber === 'number' && targetNumber > 0) ? targetNumber : firstFreeNumberInBucket(bucketKey, item);
    var entries = listBucketEntries(bucketKey);
    var conflict = false;
    for (var i = 0; i < entries.length; i++) {
      if (entries[i].item === item) continue;
      if (entries[i].item.assignedNumber === pos) { conflict = true; break; }
    }
    if (conflict) {
      for (var j = 0; j < entries.length; j++) {
        if (entries[j].item === item) continue;
        var cur = entries[j].item.assignedNumber;
        if (typeof cur === 'number' && cur >= pos) entries[j].item.assignedNumber = cur + 1;
      }
    }
    item.assignedNumber = pos;
  }

  function swapOrAssignNumber(item, bucketKey, targetNumber) {
    var desired = (typeof targetNumber === 'number' && targetNumber > 0) ? targetNumber : firstFreeNumberInBucket(bucketKey, item);
    var entries = listBucketEntries(bucketKey);
    var oldNum = null, inBucket = false, holder = null;
    for (var i = 0; i < entries.length; i++) {
      var cur = entries[i].item;
      if (cur === item) {
        inBucket = true;
        if (typeof cur.assignedNumber === 'number' && cur.assignedNumber > 0) oldNum = cur.assignedNumber;
      } else if (cur.assignedNumber === desired) {
        holder = cur;
      }
    }
    item.assignedNumber = desired;
    if (holder) {
      if (inBucket && typeof oldNum === 'number' && oldNum > 0 && oldNum !== desired) {
        holder.assignedNumber = oldNum;
      } else {
        holder.assignedNumber = firstFreeNumberInBucket(bucketKey, holder);
      }
    }
    return holder;
  }

  function restoreItemCleanly(item, kind) {
    var oldBucket = getItemBucket(item, kind), trashNum = item.assignedNumber;
    item.trashedAt = null; item.archived = false; item.hidden = false;
    if (kind === 'note' && item.folderId) {
      var fld = currentFolder(item.folderId);
      if (!fld || fld.trashedAt) item.folderId = null;
    }
    if (kind === 'folder' && item.parentId) {
      var pf = currentFolder(item.parentId);
      if (!pf || pf.trashedAt) item.parentId = null;
    }
    var desired = (typeof item.savedOrderBeforeTrash === 'number' && item.savedOrderBeforeTrash > 0) ? item.savedOrderBeforeTrash : 1;
    item.savedOrderBeforeTrash = null;
    var newBucket = getItemBucket(item, kind);
    if (oldBucket !== newBucket) shiftBucketAfterRemove(oldBucket, trashNum);
    insertIntoBucketAt(item, newBucket, desired);
    item.updatedAt = now();
  }

  function trashItemCleanly(item, kind, permanent) {
    var oldBucket = getItemBucket(item, kind), oldNum = item.assignedNumber;
    if (permanent && item.reminderAt && hasNative() && window.NativeNotes.cancelItemReminder) {
      item.reminderAt = null;
      window.NativeNotes.cancelItemReminder(reminderNativeId(item, kind, null));
    }
    if (!permanent && oldNum > 0) item.savedOrderBeforeTrash = oldNum;
    if (kind === 'note') {
      if (permanent) state.notes = state.notes.filter(function (x) { return x.id !== item.id; });
      else { item.trashedAt = now(); item.pinnedNotif = false; item.assignedNumber = null; item.updatedAt = now(); }
    } else if (kind === 'folder') {
      if (permanent) {
        state.folders = state.folders.filter(function (x) { return x.id !== item.id; });
        for (var k = 0; k < state.notes.length; k++) if (state.notes[k].folderId === item.id) state.notes[k].folderId = null;
        for (var cf = 0; cf < state.folders.length; cf++) if (state.folders[cf].parentId === item.id) state.folders[cf].parentId = null;
      } else { item.trashedAt = now(); item.assignedNumber = null; item.updatedAt = now(); }
    } else if (kind === 'sfile') {
      if (permanent) state.files = (state.files || []).filter(function (x) { return x.id !== item.id; });
      else { item.trashedAt = now(); item.pinnedNotif = false; item.assignedNumber = null; item.updatedAt = now(); }
    }
    shiftBucketAfterRemove(oldBucket, oldNum);
    if (!permanent) {
      var tb = getItemBucket(item, kind);
      insertIntoBucketAt(item, tb, firstFreeNumberInBucket(tb, item));
    }
  }

  // ---- Theme, Frosted Ice Blue, Liquid Glass, Language, Timezone & Ambience ----
  function validHex(val) {
    var s = String(val || '').replace(/\s/g, '');
    if (s && s.charAt(0) !== '#') s = '#' + s;
    return /^#[0-9a-fA-F]{6}$/.test(s) ? s.toUpperCase() : null;
  }

  function lockStableViewportHeight() {
    var w = window.innerWidth || document.documentElement.clientWidth || 0;
    var h = window.innerHeight || document.documentElement.clientHeight || 0;
    if (!document.body.classList.contains('searching') && h > 300) {
      if (!stableViewportH || !stableViewportW || Math.abs(w - stableViewportW) > 60 || h > stableViewportH) {
        stableViewportH = h;
        stableViewportW = w;
      }
      document.documentElement.style.setProperty('--usn-stable-vh', stableViewportH + 'px');
    }
    syncVisualViewportHeight();
  }

  function syncVisualViewportHeight() {
    var vvH = (window.visualViewport && window.visualViewport.height) ? Math.round(window.visualViewport.height) : (window.innerHeight || document.documentElement.clientHeight || 0);
    if (vvH > 180) {
      document.documentElement.style.setProperty('--usn-vv-h', vvH + 'px');
    }
    var edOpen = $('#editorScrim') && !$('#editorScrim').classList.contains('hidden');
    var imeUp = !!(edOpen && stableViewportH > 320 && vvH > 160 && vvH < (stableViewportH - 110));
    document.body.classList.toggle('editor-ime-active', imeUp);
    if (window.visualViewport && window.visualViewport.offsetTop > 0) {
      try { window.scrollTo(0, 0); } catch (e) { }
    }
  }

  function isSeeThroughNow() {
    var edOpen = $('#editorScrim') && !$('#editorScrim').classList.contains('hidden');
    if (!edOpen || !editorNote) return false;
    var nAmb = editorNote.ambience;
    var nMode = (nAmb && nAmb.mode) ? nAmb.mode : ((nAmb && nAmb.enabled) ? 'custom' : 'inherit');
    if (nMode === 'seethrough') return true;
    if (nMode === 'none' || nMode === 'custom') return false;
    return !!state.prefs.notepadSeeThrough;
  }

  function applyTheme(saveHex) {
    var rawMode = state.prefs.theme || 'DARK';
    var mode = rawMode === 'LIGHT' ? 'light' : (rawMode === 'GLASS' ? 'glass' : (rawMode === 'FROST' ? 'frost' : (rawMode === 'BW' ? 'bw' : 'dark')));
    document.body.setAttribute('data-theme', mode);
    var lang = state.prefs.lang || 'en';
    document.documentElement.setAttribute('lang', lang);
    document.body.setAttribute('dir', lang === 'ar' ? 'rtl' : 'ltr');

    var hex = validHex(state.prefs.themeHex) || DEFAULT_HEX;
    state.prefs.themeHex = hex;
    if (mode === 'bw') hex = '#FFFFFF';
    var r = parseInt(hex.substr(1, 2), 16), g = parseInt(hex.substr(3, 2), 16), b = parseInt(hex.substr(5, 2), 16);
    var lum = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255;
    var onColor = lum > 0.78 ? '#0b1626' : '#ffffff';
    if (mode === 'bw') onColor = '#000000';
    var scrW = Math.max(3, Math.min(12, parseInt(state.prefs.scrollWidth || 5, 10) || 5));
    var scrAlpha = (Math.max(20, Math.min(100, parseInt(state.prefs.scrollOpacity || 55, 10) || 55)) / 100).toFixed(2);
    var surfOpPct = Math.max(20, Math.min(100, parseInt(state.prefs.themeOpacity || 82, 10) || 82));
    var surfAlpha = (surfOpPct / 100).toFixed(2);
    var seeThru = isSeeThroughNow();
    var visAmb = isAmbienceVisualActiveNow();
    var edAlpha = seeThru
      ? Math.min(0.68, surfOpPct / 100).toFixed(2)
      : (visAmb ? Math.min(0.76, surfOpPct / 100).toFixed(2) : Math.max(0.95, surfOpPct / 100).toFixed(2));
    var subAlpha = Math.max(0.18, Math.min(0.95, (surfOpPct / 100) * 0.92)).toFixed(2);

    var style = $('#dynamicTheme');
    if (!style) {
      style = document.createElement('style'); style.id = 'dynamicTheme';
      document.getElementsByTagName('head')[0].appendChild(style);
    }
    var isLight = mode === 'light', isBw = mode === 'bw';
    var tintText = isLight
      ? 'color:#132235 !important;-webkit-text-fill-color:#132235 !important;'
      : (isBw ? 'color:#ffffff !important;-webkit-text-fill-color:#ffffff !important;'
              : 'color:#dff0ff !important;-webkit-text-fill-color:#dff0ff !important;');
    var tintSurface = isBw
      ? ('background:rgba(14,14,14,' + surfAlpha + ') !important;border-color:rgba(255,255,255,0.30) !important;' + tintText)
      : (isLight
          ? ('background:linear-gradient(155deg,rgba(255,255,255,' + surfAlpha + '),rgba(' + r + ',' + g + ',' + b + ',' + (0.08 * (surfOpPct / 100)).toFixed(2) + ')) !important;border-color:rgba(' + r + ',' + g + ',' + b + ',0.30) !important;' + tintText)
          : (mode === 'glass'
              ? ('background:linear-gradient(142deg,rgba(255,255,255,' + (0.24 * (surfOpPct / 100)).toFixed(2) + ') 0%,rgba(' + r + ',' + g + ',' + b + ',' + (0.12 * (surfOpPct / 100)).toFixed(2) + ') 52%,rgba(255,255,255,' + (0.16 * (surfOpPct / 100)).toFixed(2) + ') 100%) !important;border-color:rgba(255,255,255,0.36) !important;' + tintText)
              : (mode === 'frost'
                  ? ('background:rgba(14,48,86,' + Math.min(0.88, (surfOpPct / 100) * 0.85).toFixed(2) + ') !important;border-color:rgba(' + r + ',' + g + ',' + b + ',0.38) !important;' + tintText)
                  : ('background:linear-gradient(160deg,rgba(16,35,61,' + surfAlpha + '),rgba(' + Math.round(r * 0.22 + 12) + ',' + Math.round(g * 0.22 + 24) + ',' + Math.round(b * 0.22 + 44) + ',' + surfAlpha + ')) !important;border-color:rgba(' + r + ',' + g + ',' + b + ',0.30) !important;' + tintText))));

    var panelBg = isBw
      ? ('background:rgba(8,8,8,' + edAlpha + ') !important;')
      : (isLight
          ? ('background:rgba(244,248,252,' + edAlpha + ') !important;')
          : (mode === 'glass'
              ? ('background:linear-gradient(155deg,rgba(32,40,56,' + edAlpha + '),rgba(16,22,34,' + edAlpha + ')) !important;')
              : ('background:linear-gradient(165deg,rgba(12,26,46,' + edAlpha + '),rgba(' + Math.round(r * 0.14 + 12) + ',' + Math.round(g * 0.14 + 24) + ',' + Math.round(b * 0.14 + 42) + ',' + edAlpha + ')) !important;')));

    var subSurface = isBw
      ? ('background:rgba(24,24,24,' + subAlpha + ') !important;border-color:rgba(255,255,255,0.28) !important;color:#ffffff !important;-webkit-text-fill-color:#ffffff !important;')
      : (isLight
          ? ('background:rgba(255,255,255,' + surfAlpha + ') !important;border-color:rgba(' + r + ',' + g + ',' + b + ',0.30) !important;color:#132235 !important;-webkit-text-fill-color:#132235 !important;')
          : ('background:rgba(' + Math.round(r * 0.16 + 16) + ',' + Math.round(g * 0.16 + 32) + ',' + Math.round(b * 0.16 + 54) + ',' + subAlpha + ') !important;border-color:rgba(' + r + ',' + g + ',' + b + ',0.32) !important;color:#e8f3ff !important;-webkit-text-fill-color:#e8f3ff !important;'));

    var bodyGrad = isBw
      ? 'background:#000000 !important;'
      : (isLight
          ? ('background:linear-gradient(165deg,#eef4fa 0%,rgba(' + r + ',' + g + ',' + b + ',0.12) 100%) !important;')
          : (mode === 'glass' || mode === 'frost' ? '' : ('background:linear-gradient(165deg,#0b1628 0%,rgb(' + Math.round(r * 0.14 + 10) + ',' + Math.round(g * 0.14 + 22) + ',' + Math.round(b * 0.14 + 40) + ') 58%,#0b1526 100%) !important;')));

    var glassPrimary = mode === 'glass'
      ? ('background:linear-gradient(142deg,rgba(' + r + ',' + g + ',' + b + ',0.58),rgba(255,255,255,0.18) 48%,rgba(' + r + ',' + g + ',' + b + ',0.48)) !important;border:1px solid rgba(255,255,255,0.62) !important;color:#ffffff !important;-webkit-text-fill-color:#ffffff !important;box-shadow:inset 0 1.5px 1px rgba(255,255,255,0.72),0 8px 20px rgba(0,0,0,0.35) !important;')
      : ('background:' + hex + ' !important;border-color:' + hex + ' !important;color:' + onColor + ' !important;-webkit-text-fill-color:' + onColor + ' !important;');

    var inputRules = isLight
      ? 'color:#132235 !important;-webkit-text-fill-color:#132235 !important;caret-color:#0369a1 !important;'
      : (isBw ? 'color:#ffffff !important;-webkit-text-fill-color:#ffffff !important;caret-color:#ffffff !important;'
              : 'color:#eef6ff !important;-webkit-text-fill-color:#eef6ff !important;caret-color:' + hex + ' !important;');

    style.textContent =
      (bodyGrad ? ('html,body{' + bodyGrad + '}') : '') +
      '.brand-mark span,.live-pill i{background:' + hex + ' !important;}' +
      '.more-icon,.more-card .value,.crypto-coin-badge,.swap-rank{color:' + hex + ' !important;}' +
      '.overview-card,.note-card,.folder-card,.more-card:not(.active):not(.tap-flash),.theme-studio-card:not(.active),.sound-studio-card:not(.active),.tax-select,.tax-act-btn:not(.danger):not(.active):not(.active-opt):not(.tap-flash),.apply-chk-btn:not(.active-opt):not(.tap-flash),.subtab-btn:not(.active),.reorder-pill-btn:not(.active),.subsec-chip.reorder-chip:not(.active),.mini-pill:not(.active):not(.danger),.mt-pill-btn:not(.active),.home-drawer,.lock-tile,.lock-tabs,.mini-pill-row button:not(.on),.mini-pill-row select,.action-list button:not(.danger):not(.active-opt),.action-hub-btn:not(.danger):not(.active-opt),.toggle-row,.about-hero-box,.crypto-address-card,.faq-item,.sec-row,.secondary-action,.primary-action:not(.active),.save-button:not(.active):not(.tap-flash),.dialog-actions button:not(.danger):not(.active),.act5-btn:not(.active),.sel-btn:not(.active):not(.danger),.float-op-btn:not(.active),.reorder-sort-btn:not(.active),.filter-chip:not(.active),.segment:not(.active),.strip-icon-btn:not(.active){' + tintSurface + '}' +
      '.card-selected .sel-check{' + glassPrimary + '}' +
      '.dialog-card{' + panelBg + 'border-color:rgba(' + r + ',' + g + ',' + b + ',0.38) !important;}' +
      '.editor-panel{' + panelBg + '}' +
      '.search-box,.search-scope-sel,.dialog-input,.dialog-select,.meta-input,.meta-input-num,.lock-key-pill,.ed-icon-pill:not(.active),.ed-hdr-icon:not(.active),.meta-toggle:not(.active){' + subSurface + '}' +
      'input,select,textarea{' + inputRules + '}' +
      '.badge.num-btn{border-color:' + hex + ' !important;box-shadow:0 2px 8px rgba(' + r + ',' + g + ',' + b + ',0.32),inset 0 1px 0 rgba(255,255,255,0.28) !important;}' +
      '.tax-act-btn.danger,.action-hub-btn.danger,.action-list button.danger,.lock-rst-pill{background:rgba(190,40,62,0.24) !important;border-color:rgba(248,113,113,0.48) !important;color:' + (isLight ? '#b91c1c' : '#fecaca') + ' !important;-webkit-text-fill-color:' + (isLight ? '#b91c1c' : '#fecaca') + ' !important;}' +
      '.pinned-group-head{background:linear-gradient(90deg,rgba(' + r + ',' + g + ',' + b + ',0.24),rgba(' + r + ',' + g + ',' + b + ',0.09)) !important;border-bottom-color:rgba(' + r + ',' + g + ',' + b + ',0.30) !important;}' +
      '.segment.active,.filter-chip.active,.strip-icon-btn.active,.more-card.active,.more-card.tap-flash,.lock-tab-btn.active,.lock-tab-btn.tap-flash,.lock-key-pill.active,.lock-key-pill.tap-flash,.lock-rst-pill.active,.lock-rst-pill.tap-flash,.tool-btn.active,.meta-toggle.active,.subtab-btn.active,.subsec-chip.active,.ed-icon-pill.active,.ed-hdr-icon.active,.icon-pill.active,.mini-pill-row button.on,.sel-btn.active,.float-op-btn.active,.float-op-btn.tap-flash,.save-button.active,.save-button.tap-flash,.mt-pill-btn.active,.mt-pill-btn.tap-flash,.mt-icon-btn.active,.mt-icon-btn.tap-flash,.radial-arc-btn.active,.radial-arc-btn.tap-flash,.radial-item.active,.mini-pill.active,.mini-pill.tap-flash,.dialog-actions button.tap-flash,.action-hub-btn.tap-flash,.reorder-sort-btn.active,.reorder-pill-btn.active,.reorder-pill-btn.tap-flash,.subsec-chip.reorder-chip.active,.tax-act-btn.active,.tax-act-btn.tap-flash,.apply-chk-btn.active,.apply-chk-btn.active-opt,.apply-chk-btn.tap-flash,.action-list button.active-opt,.action-hub-btn.active-opt,.act5-btn.active,.act5-btn.tap-flash,.prop-tile.active,.prop-tile.tap-flash,.swap-row.swap-picked,.card-selected,.theme-studio-card.active,.combined-studio-card.active,.sound-studio-card.active{background:' + hex + ' !important;border:2px solid ' + (isLight ? '#082f49' : '#ffffff') + ' !important;color:' + onColor + ' !important;-webkit-text-fill-color:' + onColor + ' !important;font-weight:900 !important;box-shadow:0 0 0 2px rgba(' + r + ',' + g + ',' + b + ',0.45),0 4px 14px rgba(' + r + ',' + g + ',' + b + ',0.50) !important;}' +
      '.filter-chip.active b,.segment.active svg,.filter-chip.active svg,.strip-icon-btn.active svg,.more-card.active h3,.more-card.tap-flash h3,.more-card.active p,.more-card.tap-flash p,.more-card.active .more-icon,.more-card.tap-flash .more-icon,.subtab-btn.active svg,.sel-btn.active svg,.float-op-btn.active svg,.float-op-btn.tap-flash svg,.float-op-btn.active .float-badge,.ed-icon-pill.active svg,.ed-hdr-icon.active svg,.act5-btn.active svg,.act5-btn.tap-flash svg,.mini-pill.active svg,.mini-pill.tap-flash svg,.tax-act-btn.active svg,.tax-act-btn.tap-flash svg,.reorder-pill-btn.active svg,.apply-chk-btn.active svg,.apply-chk-btn.active-opt svg,.apply-chk-btn.tap-flash svg,.action-hub-btn.active-opt svg,.action-hub-btn.tap-flash svg,.radial-arc-btn.active svg,.radial-arc-btn.tap-flash svg,.radial-item.active svg,.swap-row.swap-picked .swap-rank,.swap-row.swap-picked .swap-title,.theme-studio-card.active .swap-title,.theme-studio-card.active .dialog-copy,.combined-studio-card.active .swap-title,.combined-studio-card.active .dialog-copy,.sound-studio-card.active .swap-title,.sound-studio-card.active .dialog-copy{color:' + onColor + ' !important;fill:' + onColor + ' !important;-webkit-text-fill-color:' + onColor + ' !important;}' +
      '.live-pill{border-color:rgba(' + r + ',' + g + ',' + b + ',0.45) !important;background:rgba(' + r + ',' + g + ',' + b + ',0.16) !important;}' +
      '.trackball-orb.theme-tinted{background:radial-gradient(circle at 34% 30%,rgba(255,255,255,0.44),' + hex + ' 56%,rgba(' + Math.round(r * 0.2) + ',' + Math.round(g * 0.2) + ',' + Math.round(b * 0.2) + ',0.95) 100%) !important;box-shadow:0 8px 24px rgba(0,0,0,0.48),0 0 18px rgba(' + r + ',' + g + ',' + b + ',0.55) !important;}' +
      '.radial-arc-btn{border-color:' + hex + ' !important;box-shadow:0 6px 18px rgba(0,0,0,0.46),0 0 12px rgba(' + r + ',' + g + ',' + b + ',0.38) !important;}' +
      '.desktop-cursor svg path{fill:' + hex + ' !important;stroke:' + (isLight ? '#041527' : '#ffffff') + ' !important;}' +
      '.overview-card{border-color:rgba(' + r + ',' + g + ',' + b + ',0.34) !important;}' +
      '.ice-scrollbar{width:' + scrW + 'px !important;opacity:' + scrAlpha + ' !important;}' +
      '.ice-thumb{background:linear-gradient(180deg,rgba(224,242,254,0.92),' + hex + ') !important;}' +
      '.dialog-input:focus,.dialog-select:focus,.tax-select:focus,.search-box:focus-within,.meta-input:focus,.meta-input-num:focus,.desc-input:focus{border-color:' + hex + ' !important;}';
    applyThemeRuntimeEffects();
    if (saveHex && hasNative()) {
      if (window.NativeNotes.setThemeHex) window.NativeNotes.setThemeHex(state.prefs.themeHex);
      if (window.NativeNotes.setTheme) window.NativeNotes.setTheme(rawMode);
    }
  }

  function activeThemePackObj() {
    var aid = state.prefs && state.prefs.activeThemeId;
    if (!aid || !state.themes) return null;
    for (var i = 0; i < state.themes.length; i++) if (state.themes[i].id === aid) return state.themes[i];
    return null;
  }

  function safeCssVal(v) {
    var s = String(v == null ? '' : v).trim();
    if (!s || /[;{}<>\\]|expression|javascript|url\s*\(\s*http/i.test(s)) return '';
    return s;
  }

  function buildTokenOverrideCss(tk) {
    if (!tk || typeof tk !== 'object') return '';
    var css = '';
    var vBg = safeCssVal(tk.appBg); if (vBg) css += 'html,body{background:' + vBg + ' !important;}';
    var vCard = safeCssVal(tk.cardBg), vBorder = safeCssVal(tk.cardBorder);
    if (vCard || vBorder) {
      css += '.overview-card,.note-card,.folder-card,.more-card,.theme-studio-card:not(.active),.sound-studio-card:not(.active){' +
        (vCard ? ('background:' + vCard + ' !important;') : '') +
        (vBorder ? ('border-color:' + vBorder + ' !important;') : '') + '}';
    }
    var vPan = safeCssVal(tk.panelBg), vPanB = safeCssVal(tk.panelBorder);
    if (vPan || vPanB) {
      css += '.dialog-card,.editor-panel,.home-drawer{' +
        (vPan ? ('background:' + vPan + ' !important;') : '') +
        (vPanB ? ('border-color:' + vPanB + ' !important;') : '') + '}';
    }
    var vInp = safeCssVal(tk.inputBg);
    if (vInp) css += '.search-box,.search-scope-sel,.dialog-input,.dialog-select,.meta-input,.meta-input-num,.tax-select{background:' + vInp + ' !important;}';
    var vTp = safeCssVal(tk.textPrimary), vTs = safeCssVal(tk.textSecondary);
    if (vTp) css += '.note-card h3,.folder-card h3,.brand-name,.swap-title,.more-card h3,.overview-card h1{color:' + vTp + ' !important;-webkit-text-fill-color:' + vTp + ' !important;}';
    if (vTs) css += '.note-preview,.folder-desc,.card-bottom,.dialog-copy,.more-card p,.brand-sub{color:' + vTs + ' !important;-webkit-text-fill-color:' + vTs + ' !important;}';
    var vSel = safeCssVal(tk.selectedFill), vSelB = safeCssVal(tk.selectedBorder), vSelT = safeCssVal(tk.selectedText);
    if (vSel || vSelB || vSelT) {
      css += '.act5-btn.active,.segment.active,.filter-chip.active,.strip-icon-btn.active,.apply-chk-btn.active-opt,.theme-studio-card.active,.sound-studio-card.active,.card-selected{' +
        (vSel ? ('background:' + vSel + ' !important;') : '') +
        (vSelB ? ('border-color:' + vSelB + ' !important;') : '') +
        (vSelT ? ('color:' + vSelT + ' !important;-webkit-text-fill-color:' + vSelT + ' !important;') : '') + '}';
    }
    var vBdg = safeCssVal(tk.badgeBg), vBdgT = safeCssVal(tk.badgeText);
    if (vBdg || vBdgT) css += '.badge{' + (vBdg ? ('background:' + vBdg + ' !important;') : '') + (vBdgT ? ('color:' + vBdgT + ' !important;') : '') + '}';
    var vThm = safeCssVal(tk.scrollbarThumb), vTrk = safeCssVal(tk.scrollbarTrack);
    if (vThm) css += '.ice-thumb{background:' + vThm + ' !important;}';
    if (vTrk) css += '.ice-scrollbar-bar{background:' + vTrk + ' !important;}';
    return css;
  }

  function applyThemeIconOverrides(iconOv) {
    var slots = {
      '#btnAddNote svg': 'note', '#btnAddArticle svg': 'article', '#btnAddFolder svg': 'folder',
      '#btnAddFile svg': 'file', '#btnAddImport svg': 'import', '#universalSearchBtn svg': 'globe',
      '#btnHomeFullscreen svg': 'fullscreen', '#btnLockNow svg': 'lock', '#btnRefresh svg': 'refresh',
      '#btnQuickActions svg': 'actions', '#sortButton svg': 'filter', '#btnCatSection svg': 'categories',
      '#btnTagSection svg': 'tags'
    };
    var ov = (iconOv && typeof iconOv === 'object') ? iconOv : {};
    for (var sel in slots) {
      if (!slots.hasOwnProperty(sel)) continue;
      var el = $(sel);
      if (!el) continue;
      if (!el.getAttribute('data-orig-inner')) el.setAttribute('data-orig-inner', el.innerHTML);
      var key = slots[sel], rawSvg = ov[key];
      if (rawSvg && typeof rawSvg === 'string') {
        var clean = rawSvg.replace(/<script[\s\S]*?<\/script>/gi, '').replace(/\son\w+\s*=/gi, ' data-blocked=');
        var pathMatch = /<svg[^>]*>([\s\S]*?)<\/svg>/i.exec(clean);
        el.innerHTML = pathMatch ? pathMatch[1] : clean;
      } else {
        el.innerHTML = el.getAttribute('data-orig-inner');
      }
    }
  }

  function applyThemeRuntimeEffects() {
    var shell = $('#appShell');
    var anim = (state.prefs && state.prefs.themeAnim) ? state.prefs.themeAnim : { preset: 'none', speedSec: 4, customCss: '' };
    var actPack = activeThemePackObj();
    if (shell) {
      shell.setAttribute('data-theme-anim', anim.preset || 'none');
      shell.style.setProperty('--theme-anim-speed', (parseFloat(anim.speedSec) || 4) + 's');
    }
    var cssEl = $('#themeCustomCssStyle');
    if (!cssEl) {
      cssEl = document.createElement('style'); cssEl.id = 'themeCustomCssStyle';
      document.getElementsByTagName('head')[0].appendChild(cssEl);
    }
    var tokCss = actPack ? buildTokenOverrideCss(actPack.tokens) : '';
    var extraCss = actPack && actPack.cssRules ? String(actPack.cssRules || '') : '';
    cssEl.textContent = tokCss + '\n' + extraCss + '\n' + String(anim.customCss || '');
    applyThemeIconOverrides(actPack && actPack.iconOverrides);
  }

  function syncFullscreenMode() {
    var edOpen = $('#editorScrim') && !$('#editorScrim').classList.contains('hidden');
    var wantFs = edOpen ? (!!notepadFullscreen || !!state.prefs.appFullscreen) : !!state.prefs.appFullscreen;
    document.body.classList.toggle('is-fullscreen', wantFs);
    if ($('#btnHomeFullscreen')) $('#btnHomeFullscreen').classList.toggle('active', wantFs);
    if (hasNative() && window.NativeNotes.setFullscreen) window.NativeNotes.setFullscreen(wantFs);
    if ($('#editorFullscreenBtn')) $('#editorFullscreenBtn').classList.toggle('active', wantFs);
  }

  function applyStaticTranslations() {
    var stealthSt = (hasNative() && window.NativeNotes.getStealthState) ? JSON.parse(window.NativeNotes.getStealthState() || '{}') : {};
    var customHead = (stealthSt.customTitle && stealthSt.customTitle !== 'Notes') ? stealthSt.customTitle : '';
    $('#brandTitleText').textContent = customHead || t('appName');
    var brandImg = $('#brandCustomIconImg');
    if (brandImg) {
      if (stealthSt.customIconPath && hasNative() && window.NativeNotes.attachmentUrl) {
        brandImg.src = window.NativeNotes.attachmentUrl(stealthSt.customIconPath, 'image/png');
        brandImg.classList.remove('hidden');
      } else {
        brandImg.classList.add('hidden');
      }
    }
    $('#lblStatNotes').textContent = t('statNotes');
    $('#lblStatArticles').textContent = t('statArticles');
    $('#lblStatDrafts').textContent = t('statDrafts');
    $('#lblStatFolders').textContent = t('statFolders');
    $('#lblStatFiles').textContent = t('statFiles');
    var chipSpans = $$('#filterRow [data-i18n]');
    for (var i = 0; i < chipSpans.length; i++) chipSpans[i].textContent = t(chipSpans[i].getAttribute('data-i18n'));
    $('#searchDoneBtn').textContent = t('done');
    var segMap = { notes: 'notes', articles: 'articles', pinned: 'pinned', folders: 'folders', files: 'files', more: 'settings' };
    var segs = $$('.segment');
    for (var s = 0; s < segs.length; s++) {
      var vk = segs[s].getAttribute('data-view');
      var segSpan = segs[s].querySelector('[data-seg]') || segs[s];
      segSpan.textContent = t(segMap[vk] || vk);
    }
    setBtnLabel($('#selAllBtn'), t('all'));
    setBtnLabel($('#selExportBtn'), t('exp'));
    setBtnLabel($('#selActionsBtn'), t('actions'));
    setBtnLabel($('#selDeleteBtn'), t('del'));
    setBtnLabel($('#selCancelBtn'), t('done'));
    $('#editorCancel').textContent = t('back');
    if ($('#saveNote')) $('#saveNote').setAttribute('title', t('save'));
    if ($('#exportCurrentBtn')) $('#exportCurrentBtn').setAttribute('title', t('exp'));
    if ($('#editorMoreActions')) $('#editorMoreActions').setAttribute('title', t('actions'));
    $('#noteTitle').placeholder = t('titlePh');
    $('#noteContent').setAttribute('data-placeholder', t('writePh'));
    if ($('#editorDesc')) $('#editorDesc').placeholder = 'Short description (optional)';
    $('#editorCategory').placeholder = t('catPh');
    $('#editorTags').placeholder = t('tagsPh');
  }

  function tzOffsetMinForId(tzId) {
    var list = window.USN_TIMEZONES || [];
    for (var i = 0; i < list.length; i++) if (list[i].id === tzId) return list[i].offsetMin;
    return null;
  }

  function getDatePartsInZone(ts) {
    var tz = state.prefs.timezone || 'auto';
    var d = new Date(ts);
    if (tz !== 'auto' && typeof Intl !== 'undefined' && Intl.DateTimeFormat) {
      try {
        var fmt = new Intl.DateTimeFormat('en-US', {
          timeZone: tz, year: 'numeric', month: '2-digit', day: '2-digit',
          hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false
        });
        if (fmt.formatToParts) {
          var parts = fmt.formatToParts(d), out = {};
          for (var i = 0; i < parts.length; i++) out[parts[i].type] = parts[i].value;
          var hr = parseInt(out.hour, 10); if (hr === 24) hr = 0;
          return {
            year: parseInt(out.year, 10), month: parseInt(out.month, 10), day: parseInt(out.day, 10),
            hour: hr, minute: parseInt(out.minute, 10), second: parseInt(out.second, 10)
          };
        }
      } catch (e) { }
      var fixedMin = tzOffsetMinForId(tz);
      if (fixedMin !== null) {
        var shifted = new Date(ts + fixedMin * 60000);
        return {
          year: shifted.getUTCFullYear(), month: shifted.getUTCMonth() + 1, day: shifted.getUTCDate(),
          hour: shifted.getUTCHours(), minute: shifted.getUTCMinutes(), second: shifted.getUTCSeconds()
        };
      }
    }
    return {
      year: d.getFullYear(), month: d.getMonth() + 1, day: d.getDate(),
      hour: d.getHours(), minute: d.getMinutes(), second: d.getSeconds()
    };
  }

  function formatDateTimeSec(ts) {
    if (!ts) return '--';
    var p = getDatePartsInZone(ts);
    var months = ['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'];
    var prefix = months[Math.max(0, Math.min(11, p.month - 1))] + ' ' + pad2(p.day) + ', ';
    if ((state.prefs.timeFormat || '12h') === '12h') {
      var ap = p.hour >= 12 ? 'PM' : 'AM', h12 = p.hour % 12; if (h12 === 0) h12 = 12;
      return prefix + pad2(h12) + ':' + pad2(p.minute) + ':' + pad2(p.second) + ' ' + ap;
    }
    return prefix + pad2(p.hour) + ':' + pad2(p.minute) + ':' + pad2(p.second);
  }

  function formatDateTimeMs(ts) {
    if (!ts) return '--';
    var dt = new Date(ts), ms = String(dt.getMilliseconds());
    while (ms.length < 3) ms = '0' + ms;
    var p = getDatePartsInZone(ts);
    var months = ['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'];
    var prefix = p.year + ' ' + months[Math.max(0, Math.min(11, p.month - 1))] + ' ' + pad2(p.day) + ', ';
    if ((state.prefs.timeFormat || '12h') === '12h') {
      var ap = p.hour >= 12 ? 'PM' : 'AM', h12 = p.hour % 12; if (h12 === 0) h12 = 12;
      return prefix + pad2(h12) + ':' + pad2(p.minute) + ':' + pad2(p.second) + '.' + ms + ' ' + ap;
    }
    return prefix + pad2(p.hour) + ':' + pad2(p.minute) + ':' + pad2(p.second) + '.' + ms;
  }

  function computeTextByteSize(str) {
    try { return unescape(encodeURIComponent(String(str || ''))).length; }
    catch (e) { return String(str || '').length; }
  }

  function computeFolderSizeStats(fld) {
    if (!fld) return { bytes: 0, items: 0 };
    var bytes = computeTextByteSize((fld.name || '') + (fld.description || '')), cnt = 0;
    var atts = fld.attachments || [];
    for (var i = 0; i < atts.length; i++) {
      bytes += Number(atts[i].size || computeTextByteSize(atts[i].name || ''));
      cnt++;
    }
    for (var n = 0; n < state.notes.length; n++) {
      var nt = state.notes[n];
      if (!nt.trashedAt && nt.folderId === fld.id) {
        bytes += computeTextByteSize((nt.title || '') + (nt.description || '') + plainText(nt.content || ''));
        cnt++;
      }
    }
    for (var f = 0; f < state.folders.length; f++) {
      if (!state.folders[f].trashedAt && state.folders[f].parentId === fld.id) cnt++;
    }
    return { bytes: bytes, items: cnt };
  }

  function timeLeftLabel(expiresAt) {
    var leftSec = Math.max(0, Math.ceil((expiresAt - now()) / 1000));
    if (leftSec < 60) return leftSec + 's';
    if (leftSec < 3600) return Math.floor(leftSec / 60) + 'm ' + pad2(leftSec % 60) + 's';
    if (leftSec < 86400) return Math.floor(leftSec / 3600) + 'h ' + pad2(Math.floor((leftSec % 3600) / 60)) + 'm';
    return Math.ceil(leftSec / 86400) + 'd';
  }

  // ---- Simple Future-Proof Ambience Engine (Background Image, Muted Video & Song w/ Timings) ----
  function isAmbienceWithinSchedule(amb) {
    if (!amb || !amb.enabled) return false;
    if (amb.timingMode === 'duration') {
      if (amb.stopAtTs && now() >= amb.stopAtTs) {
        amb.enabled = false; amb.audioPlaying = false; amb.stopAtTs = 0;
        writeWorkspace();
        return false;
      }
      return true;
    }
    if (amb.timingMode === 'window') {
      var fSec = parseHmsToSec(amb.startTime || '00:00:00');
      var tSec = parseHmsToSec(amb.endTime || '23:59:59');
      if (fSec === null || tSec === null) return true;
      var p = getDatePartsInZone(now()), curSec = p.hour * 3600 + p.minute * 60 + p.second;
      if (fSec <= tSec) return curSec >= fSec && curSec <= tSec;
      return curSec >= fSec || curSec <= tSec; // overnight wrap
    }
    return true;
  }

  function getActiveAmbience() {
    var edOpen = $('#editorScrim') && !$('#editorScrim').classList.contains('hidden');
    var gAmb = state.prefs.ambience || {};
    if (edOpen && editorNote) {
      var nAmb = editorNote.ambience;
      var nMode = (nAmb && nAmb.mode) ? nAmb.mode : ((nAmb && nAmb.enabled) ? 'custom' : 'inherit');
      if (nMode === 'none' || nMode === 'seethrough') return { enabled: false };
      if (nMode === 'custom') return (nAmb && nAmb.enabled) ? nAmb : { enabled: false };
      if (gAmb.inheritInEditor === false) return { enabled: false };
    }
    return gAmb;
  }

  function isAmbienceVisualActiveNow() {
    var amb = getActiveAmbience();
    if (!isAmbienceWithinSchedule(amb)) return false;
    return !!((amb.video && amb.video.path) || (amb.gif && amb.gif.path) || (amb.image && amb.image.path));
  }

  function syncAmbienceDom() {
    var edOpen = $('#editorScrim') && !$('#editorScrim').classList.contains('hidden');
    var seeThru = isSeeThroughNow();
    var amb = getActiveAmbience();
    var active = isAmbienceWithinSchedule(amb);
    var layer = $('#bgMediaLayer'), imgEl = $('#bgImageEl'), vidEl = $('#bgVideoEl'), audEl = $('#bgAudioEl');
    var hasVid = !!(active && amb.video && (amb.video.path || amb.video.dataUri));
    var hasGif = !!(active && !hasVid && amb.gif && (amb.gif.path || amb.gif.dataUri));
    var hasImg = !!(active && !hasVid && !hasGif && amb.image && (amb.image.path || amb.image.dataUri));
    var hasVisual = hasVid || hasGif || hasImg;
    document.body.classList.toggle('editor-open', !!edOpen);
    document.body.classList.toggle('notepad-seethrough', !!seeThru);
    document.body.classList.toggle('ambience-visual-on', !!hasVisual);
    layer.classList.toggle('hidden', !hasVisual);
    layer.style.opacity = String(Math.max(0.15, Math.min(0.95, (amb.opacity || 40) / 100)));

    if (hasVid) {
      var vKey = amb.video.path || amb.video.dataUri;
      vidEl.classList.remove('hidden'); imgEl.classList.add('hidden');
      if (lastBgVidPath !== vKey) { lastBgVidPath = vKey; vidEl.src = attachmentUrl(amb.video); }
      try { if (vidEl.paused) vidEl.play(); } catch (e) { }
    } else if (hasGif) {
      var gKey = amb.gif.path || amb.gif.dataUri;
      imgEl.classList.remove('hidden'); vidEl.classList.add('hidden');
      if (lastBgGifPath !== gKey || imgEl.getAttribute('data-kind') !== 'gif') {
        lastBgGifPath = gKey; imgEl.setAttribute('data-kind', 'gif'); imgEl.src = attachmentUrl(amb.gif);
      }
      try { vidEl.pause(); } catch (e) { }
    } else if (hasImg) {
      var iKey = amb.image.path || amb.image.dataUri;
      imgEl.classList.remove('hidden'); vidEl.classList.add('hidden');
      if (lastBgImgPath !== iKey || imgEl.getAttribute('data-kind') !== 'img') {
        lastBgImgPath = iKey; imgEl.setAttribute('data-kind', 'img'); imgEl.src = attachmentUrl(amb.image);
      }
      try { vidEl.pause(); } catch (e) { }
    } else {
      imgEl.classList.add('hidden'); vidEl.classList.add('hidden');
      try { vidEl.pause(); } catch (e) { }
    }

    var hasAudio = !!(active && amb.audio && (amb.audio.path || amb.audio.dataUri));
    $('#btnAudioQuickToggle').classList.toggle('hidden', !hasAudio);
    if (hasAudio) {
      var aKey = amb.audio.path || amb.audio.dataUri;
      if (lastBgAudPath !== aKey) { lastBgAudPath = aKey; audEl.src = attachmentUrl(amb.audio); }
      $('#btnAudioQuickToggle').innerHTML = amb.audioPlaying ? '&#9835; On' : '&#9835; Off';
      try {
        if (amb.audioPlaying) { if (audEl.paused) audEl.play(); }
        else { if (!audEl.paused) audEl.pause(); }
      } catch (e) { }
    } else {
      try { if (!audEl.paused) audEl.pause(); } catch (e) { }
    }
    if ($('#editorAmbienceBtn')) {
      var edCustomOn = !!(editorNote && editorNote.ambience && editorNote.ambience.mode === 'custom' && editorNote.ambience.enabled);
      $('#editorAmbienceBtn').classList.toggle('active', edCustomOn || hasVisual || hasAudio || seeThru);
    }
  }

  function defaultAmbienceObj() {
    return { enabled: false, mode: 'inherit', inheritInEditor: true, image: null, gif: null, video: null, audio: null, opacity: 40, timingMode: 'always', startTime: '00:00:00', endTime: '23:59:59', stopAtTs: 0, audioPlaying: false };
  }

  function openAmbienceDialog(targetNote) {
    var isNoteScope = !!(targetNote && targetNote.id);
    pendingAmbienceTarget = isNoteScope ? 'note' : 'global';
    var baseAmb = isNoteScope ? (targetNote.ambience || defaultAmbienceObj()) : (state.prefs.ambience || defaultAmbienceObj());
    var amb = clone(baseAmb);
    if (!amb.mode) amb.mode = isNoteScope ? (amb.enabled ? 'custom' : 'inherit') : 'custom';
    if (amb.video) { amb.image = null; amb.gif = null; }
    else if (amb.gif) { amb.image = null; }
    var body =
      '<p class="dialog-copy">' + (isNoteScope ? 'Choose Note background: inherit App Ambience, set Exclusive Image/GIF/Video/Song, Show Workspace Notes behind Notepad, or Off.' : 'App background Image, GIF, or Video (mutually exclusive) + optional Song &amp; schedule.') + '</p>' +
      (isNoteScope
        ? '<label class="dialog-label">Note Ambience Source</label><select class="dialog-select" id="ambNoteModeSel"><option value="inherit">Use App Global Ambience</option><option value="custom">Custom Exclusive for This Note</option><option value="seethrough">Show App Workspace Behind Notepad</option><option value="none">Off (Solid Notepad Background)</option></select>'
        : '<label class="toggle-row"><span>Enable App Ambience</span><input type="checkbox" id="ambEnabledChk"' + (amb.enabled ? ' checked' : '') + '></label>' +
          '<label class="toggle-row"><span>Auto-Apply Global Ambience Inside Notes/Articles</span><input type="checkbox" id="ambInheritEdChk"' + (amb.inheritInEditor !== false ? ' checked' : '') + '></label>' +
          '<label class="toggle-row"><span>Show App Workspace Notes Behind Notepad</span><input type="checkbox" id="ambSeeThruChk"' + (state.prefs.notepadSeeThrough ? ' checked' : '') + '></label>') +
      '<div id="ambCustomFields" class="' + (isNoteScope && amb.mode !== 'custom' ? 'hidden' : '') + '">' +
        '<div class="action-hub-grid">' +
          '<button type="button" id="ambPickImg" class="action-hub-btn' + (amb.image ? ' active-opt' : '') + '">' + SVG_COVER + '<span>' + (amb.image ? 'Img: ' + esc(amb.image.name.slice(0, 12)) : 'Background Image') + '</span></button>' +
          '<button type="button" id="ambPickGif" class="action-hub-btn' + (amb.gif ? ' active-opt' : '') + '">' + SVG_COVER + '<span>' + (amb.gif ? 'GIF: ' + esc(amb.gif.name.slice(0, 12)) : 'Background GIF') + '</span></button>' +
          '<button type="button" id="ambPickVid" class="action-hub-btn' + (amb.video ? ' active-opt' : '') + '">' + SVG_ART + '<span>' + (amb.video ? 'Vid: ' + esc(amb.video.name.slice(0, 12)) : 'Background Video') + '</span></button>' +
          '<button type="button" id="ambPickAud" class="action-hub-btn' + (amb.audio ? ' active-opt' : '') + '">' + SVG_BELL + '<span>' + (amb.audio ? 'Song: ' + esc(amb.audio.name.slice(0, 12)) : 'Background Song') + '</span></button>' +
          '<button type="button" class="action-hub-btn danger full-span" id="ambClearMedia">' + SVG_DEL + '<span>Clear All Media Files</span></button>' +
        '</div>' +
        (amb.audio ? '<label class="toggle-row"><span>Play Background Song Now</span><input type="checkbox" id="ambAudPlayChk"' + (amb.audioPlaying ? ' checked' : '') + '></label>' : '') +
        '<div class="range-row"><div class="range-row-head"><span>Background Visibility</span><b id="ambOpVal">' + (amb.opacity || 40) + '%</b></div><input id="ambOpRng" type="range" min="15" max="90" step="5" value="' + (amb.opacity || 40) + '"></div>' +
        '<label class="dialog-label">Timing Schedule</label>' +
        '<select class="dialog-select" id="ambTimingSel"><option value="always">Always Active</option><option value="window">Daily Time Window (From - To)</option><option value="duration">Play / Show for Duration</option></select>' +
        '<div id="ambWinBox" class="row-2 ' + (amb.timingMode === 'window' ? '' : 'hidden') + '">' +
          '<div><label class="dialog-label">Start (HH:MM:SS)</label><input class="dialog-input" id="ambStartInp" value="' + esc(amb.startTime || '00:00:00') + '"></div>' +
          '<div><label class="dialog-label">End (HH:MM:SS)</label><input class="dialog-input" id="ambEndInp" value="' + esc(amb.endTime || '23:59:59') + '"></div>' +
        '</div>' +
        '<div id="ambDurBox" class="row-2 ' + (amb.timingMode === 'duration' ? '' : 'hidden') + '">' +
          '<div><label class="dialog-label">Minutes</label><input class="dialog-input" id="ambDurMin" type="number" min="0" value="15"></div>' +
          '<div><label class="dialog-label">Seconds</label><input class="dialog-input" id="ambDurSec" type="number" min="0" value="0"></div>' +
        '</div>' +
      '</div>';

    showDialog({
      dialogId: 'ambience',
      reopen: function () { openAmbienceDialog(targetNote); },
      icon: '&#9835;', eyebrow: isNoteScope ? 'NOTE AMBIENCE' : 'AMBIENCE & TIMINGS', title: isNoteScope ? 'Note Background' : 'Background Media', body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Apply', primary: true, onClick: function () {
          if (isNoteScope) {
            amb.mode = $('#ambNoteModeSel').value;
            amb.enabled = (amb.mode === 'custom');
          } else {
            amb.enabled = $('#ambEnabledChk').checked;
            amb.inheritInEditor = $('#ambInheritEdChk') ? $('#ambInheritEdChk').checked : true;
            if ($('#ambSeeThruChk')) state.prefs.notepadSeeThrough = $('#ambSeeThruChk').checked;
          }
          amb.opacity = parseInt($('#ambOpRng').value, 10) || 40;
          amb.timingMode = $('#ambTimingSel').value;
          if ($('#ambAudPlayChk')) amb.audioPlaying = $('#ambAudPlayChk').checked;
          if (amb.timingMode === 'window') {
            amb.startTime = $('#ambStartInp').value.trim() || '00:00:00';
            amb.endTime = $('#ambEndInp').value.trim() || '23:59:59';
          } else if (amb.timingMode === 'duration') {
            var ms = ((parseInt($('#ambDurMin').value, 10) || 0) * 60 + (parseInt($('#ambDurSec').value, 10) || 0)) * 1000;
            amb.stopAtTs = ms > 0 ? (now() + ms) : 0;
          }
    if (isNoteScope) { targetNote.ambience = amb; syncAmbienceDom(); applyTheme(false); syncAmbienceDom(); closeDialog(); showToast('Note ambience updated.'); }
    else { state.prefs.ambience = amb; syncAmbienceDom(); applyTheme(false); syncAmbienceDom(); closeDialog(); persist('Ambience updated.'); }
        } }
      ]
    });
    if ($('#ambNoteModeSel')) {
      $('#ambNoteModeSel').value = amb.mode || 'inherit';
      $('#ambNoteModeSel').onchange = function () { $('#ambCustomFields').classList.toggle('hidden', this.value !== 'custom'); };
    }
    $('#ambTimingSel').value = amb.timingMode || 'always';
    $('#ambTimingSel').onchange = function () {
      $('#ambWinBox').classList.toggle('hidden', this.value !== 'window');
      $('#ambDurBox').classList.toggle('hidden', this.value !== 'duration');
    };
    $('#ambOpRng').oninput = function () { $('#ambOpVal').textContent = this.value + '%'; };
    $('#ambPickImg').onclick = function () { closeDialog(); pendingAttachmentKind = 'bg-image'; pendingFolderId = null; if (hasNative()) window.NativeNotes.chooseAttachment('bg-image'); };
    $('#ambPickGif').onclick = function () { closeDialog(); pendingAttachmentKind = 'bg-gif'; pendingFolderId = null; if (hasNative()) window.NativeNotes.chooseAttachment('bg-gif'); };
    $('#ambPickVid').onclick = function () { closeDialog(); pendingAttachmentKind = 'bg-video'; pendingFolderId = null; if (hasNative()) window.NativeNotes.chooseAttachment('bg-video'); };
    $('#ambPickAud').onclick = function () { closeDialog(); pendingAttachmentKind = 'bg-audio'; pendingFolderId = null; if (hasNative()) window.NativeNotes.chooseAttachment('bg-audio'); };
    $('#ambClearMedia').onclick = function () {
      amb.image = null; amb.gif = null; amb.video = null; amb.audio = null; amb.enabled = false; amb.audioPlaying = false;
      if (isNoteScope) { amb.mode = 'none'; targetNote.ambience = amb; syncAmbienceDom(); applyTheme(false); syncAmbienceDom(); closeDialog(); showToast('Note ambience cleared.'); }
      else { state.prefs.ambience = amb; syncAmbienceDom(); applyTheme(false); syncAmbienceDom(); closeDialog(); persist('Ambience cleared.'); }
    };
  }

  function processExpiredItems() {
    var changed = false, list = state.notes.slice().concat(state.folders.slice()).concat((state.files || []).slice());
    for (var i = 0; i < list.length; i++) {
      var item = list[i], isFld = item.hasOwnProperty('attachments'), isSfile = !isFld && item.kind === 'file' && !item.hasOwnProperty('content'), kind = isFld ? 'folder' : (isSfile ? 'sfile' : 'note');
      if (!item.expiresAt || item.expiresAt > now() || item.trashedAt) continue;
      var act = item.expireAction || 'archive', oldB = getItemBucket(item, kind), oldN = item.assignedNumber;
      if (act === 'delete_perm' || act === 'discard') { trashItemCleanly(item, kind, true); item.expiresAt = null; changed = true; continue; }
      if (act === 'delete') { trashItemCleanly(item, kind, false); item.expiresAt = null; changed = true; continue; }
      if (act === 'lock') {
        item.locked = true;
        if (kind === 'note' && editorNote && editorNote.id === item.id) { editorNote.locked = true; setNotepadLock(true, false); }
      } else if (act === 'draft' && kind === 'note') { item.isDraft = true; item.archived = false; item.hidden = false; }
      else if (act === 'hide') { item.hidden = true; item.archived = false; item.isDraft = false; }
      else if (act === 'pin') { if (!item.pinned) item.pinOrder = nextPinOrder(); item.pinned = true; }
      else if (act === 'article' && kind === 'note') { item.kind = 'article'; item.isDraft = false; }
      else if (act === 'note' && kind === 'note') { item.kind = 'note'; item.isDraft = false; }
      else if (act === 'private') {
        if (isFld) moveFolderPrivacy(item, true);
        else { item.isPrivate = true; item.pinnedNotif = false; }
      } else if (act === 'standard') {
        if (isFld) moveFolderPrivacy(item, false);
        else item.isPrivate = false;
      } else if (act === 'folder' && kind === 'note') {
        var dstFid = (item.expireFolderId && item.expireFolderId !== '__root__') ? item.expireFolderId : null;
        var dstFld = dstFid ? currentFolder(dstFid) : null;
        item.folderId = dstFld ? dstFld.id : null;
        if (dstFld) item.isPrivate = !!dstFld.isPrivate;
        if (item.isPrivate) item.pinnedNotif = false;
      } else {
        item.archived = true; item.hidden = false; item.isDraft = false;
      }
      var newB = getItemBucket(item, kind);
      if (oldB !== newB) { shiftBucketAfterRemove(oldB, oldN); insertIntoBucketAt(item, newB, 1); }
      item.expiresAt = null; item.expireFolderId = null; item.updatedAt = now(); changed = true;
    }
    syncAmbienceDom();
    if (changed) { persist('Timer finished and action applied.'); return; }
    for (var j = 0; j < list.length; j++) {
      if (list[j].expiresAt && list[j].expiresAt > now() && !list[j].trashedAt) { render(); break; }
    }
  }

  function sanitizeHtml(input) {
    var holder = document.createElement('div');
    holder.innerHTML = String(input || '');
    var allowed = { P:1, BR:1, DIV:1, SPAN:1, B:1, STRONG:1, I:1, EM:1, U:1, S:1, STRIKE:1, DEL:1, UL:1, OL:1, LI:1, H1:1, H2:1, H3:1, H4:1, BLOCKQUOTE:1, PRE:1, CODE:1, HR:1, SUB:1, SUP:1, TABLE:1, TR:1, TD:1, TH:1, THEAD:1, TBODY:1, A:1, IMG:1, VIDEO:1 };
    var blocked = { SCRIPT:1, STYLE:1, IFRAME:1, OBJECT:1, EMBED:1, FORM:1, AUDIO:1, LINK:1, META:1 };
    function safeInlineStyle(rawStyle) {
      if (!rawStyle) return '';
      var parts = String(rawStyle).split(';'), kept = [];
      for (var i = 0; i < parts.length; i++) {
        var kv = parts[i].split(':');
        if (kv.length < 2) continue;
        var k = kv[0].trim().toLowerCase(), v = kv.slice(1).join(':').trim();
        if (!v || /url\(|expression|javascript:/i.test(v)) continue;
        if (k === 'font-weight' || k === 'font-style' || k === 'text-decoration' || k === 'color' || k === 'background-color' || k === 'font-size' || k === 'text-align' || k === 'width' || k === 'height') {
          kept.push(k + ':' + v);
        }
      }
      return kept.join(';');
    }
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
            if (name === 'data-asset-id' && (tag === 'IMG' || tag === 'VIDEO' || tag === 'A')) continue;
            if ((name === 'data-align' || name === 'data-width' || name === 'data-height' || name === 'alt') && (tag === 'IMG' || tag === 'VIDEO')) continue;
            if (name === 'style') {
              var cleanedSt = safeInlineStyle(val);
              if (cleanedSt) { child.setAttribute('style', cleanedSt); continue; }
            }
            if ((name === 'controls' || name === 'playsinline') && tag === 'VIDEO') continue;
            if (name === 'href' && tag === 'A' && /^(https?:|mailto:)/i.test(val)) continue;
            child.removeAttribute(attrs[k]);
          }
          if ((tag === 'IMG' || tag === 'VIDEO') && !child.getAttribute('data-asset-id')) { node.removeChild(child); continue; }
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
    var el = $('#toast');
    if (!el) return;
    clearTimeout(toastTimer);
    clearTimeout(toastHideTimer);
    el.textContent = String(msg == null ? '' : msg);
    el.style.display = 'block';
    el.style.opacity = '';
    el.style.visibility = '';
    void el.offsetWidth;
    el.classList.add('show');
    toastTimer = setTimeout(function () {
      el.classList.remove('show');
      toastHideTimer = setTimeout(function () {
        if (!el.classList.contains('show')) {
          el.style.display = 'none';
          el.style.opacity = '0';
          el.style.visibility = 'hidden';
        }
      }, 220);
    }, 2200);
  }

  // ---- Notifications (Notes, Articles, Folders, Files, Categories & Tags) ----
  function syncNotificationsToNative(overrideQuickOn) {
    if (!hasNative() || !window.NativeNotes.syncNotifications) return;
    var quickOn = (typeof overrideQuickOn === 'boolean') ? overrideQuickOn : (window.NativeNotes.isQuickNotificationEnabled ? window.NativeNotes.isQuickNotificationEnabled() : true);
    var pinnedList = [];
    for (var i = 0; i < state.notes.length; i++) {
      var n = state.notes[i];
      if (n.pinnedNotif && !n.trashedAt && !n.archived && !n.hidden && !n.isPrivate && !n.isDraft) {
        pinnedList.push({ id: n.id, title: n.title || 'Pinned note', body: plainText(n.content) || 'Tap to open', sticky: n.notifSticky !== false });
      }
    }
    for (var j = 0; j < state.folders.length; j++) {
      var f = state.folders[j];
      if (f.pinnedNotif && !f.trashedAt && !f.archived && !f.hidden && !f.isPrivate) {
        pinnedList.push({ id: 'folder:' + f.id, title: 'Folder: ' + (f.name || 'Untitled'), body: f.description || 'Tap to open folder', sticky: f.notifSticky !== false });
      }
      var atts = f.attachments || [];
      for (var a = 0; a < atts.length; a++) {
        var fl = atts[a];
        if (fl.pinnedNotif && !f.trashedAt && !fl.isPrivate) {
          pinnedList.push({ id: 'file:' + f.id + ':' + fl.id, title: 'File: ' + (fl.name || 'File'), body: 'In ' + (f.name || 'Folder'), sticky: fl.notifSticky !== false });
        }
      }
    }
    var sfiles = state.files || [];
    for (var sfi = 0; sfi < sfiles.length; sfi++) {
      var sfl = sfiles[sfi];
      if (sfl.pinnedNotif && !sfl.trashedAt && !sfl.archived && !sfl.hidden && !sfl.isPrivate) {
        pinnedList.push({ id: 'sfile:' + sfl.id, title: 'File: ' + (sfl.name || 'File'), body: 'From ' + sectionOriginName(sfl.originSection || 'files'), sticky: sfl.notifSticky !== false });
      }
    }
    var tm = state.taxMeta || {};
    function pushTaxNotif(mapObj, prefix, label) {
      if (!mapObj) return;
      for (var k in mapObj) if (mapObj.hasOwnProperty(k) && mapObj[k] && mapObj[k].pinnedNotif) {
        pinnedList.push({ id: prefix + ':' + k, title: label + ': ' + mapObj[k].name, body: 'Tap to open ' + label.toLowerCase(), sticky: mapObj[k].notifSticky !== false });
      }
    }
    pushTaxNotif(tm.std_cat, 'cat', 'Category');
    pushTaxNotif(tm.std_tag, 'tag', 'Tag');
    window.NativeNotes.syncNotifications(!!quickOn, JSON.stringify(pinnedList));
  }

  window.syncFromNativeQueue = function () {
    if (!hasNative() || !workspaceLoaded) return false;
    var changed = false;
    if (window.NativeNotes.drainPendingQuickNotes) {
      try {
        var arr = JSON.parse(window.NativeNotes.drainPendingQuickNotes());
        for (var i = 0; i < arr.length; i++) {
          var qn = arr[i], ts = qn.createdAt || now(), qPriv = !!qn.isPrivate;
          var qOp = qn.op || 'commit', qDraftId = qn.draftId || '';

          if (qOp === 'discard_draft' && qDraftId) {
            for (var di = state.notes.length - 1; di >= 0; di--) {
              if (state.notes[di].id === qDraftId && state.notes[di].isDraft) {
                var rmObj = state.notes[di];
                var rmBkt = getItemBucket(rmObj, 'note'), rmNum = rmObj.assignedNumber;
                state.notes.splice(di, 1);
                shiftBucketAfterRemove(rmBkt, rmNum);
                changed = true;
              }
            }
            continue;
          }

          var qKind = (qn.kind === 'article' || qn.kind === 'file') ? qn.kind : 'note';
          var secKey = qKind === 'article' ? 'articles' : (qKind === 'file' ? 'files' : 'notes');

          if (qOp === 'upsert_draft' && qDraftId) {
            var existIdx = -1;
            for (var edI = 0; edI < state.notes.length; edI++) {
              if (state.notes[edI].id === qDraftId) { existIdx = edI; break; }
            }
            var draftTitle = qn.title || (qn.folderName ? ('Draft (' + qn.folderName + ')') : (qn.category ? ('Draft (' + qn.category + ')') : 'Untitled Draft'));
            var draftBodyHtml = qn.body ? ('<p>' + esc(qn.body).replace(/\n/g, '</p><p>') + '</p>') : '';
            if (existIdx >= 0) {
              var oldD = state.notes[existIdx], oldDBkt = getItemBucket(oldD, 'note'), oldDNum = oldD.assignedNumber;
              oldD.title = draftTitle;
              oldD.content = draftBodyHtml;
              oldD.kind = (qKind === 'article') ? 'article' : 'note';
              oldD.isDraft = true;
              oldD.originSection = 'drafts';
              oldD.isPrivate = qPriv;
              oldD.category = qn.category || '';
              oldD.tags = qn.tags || '';
              oldD.updatedAt = qn.updatedAt || now();
              oldD.featureImage = null;
              oldD.noAutoCover = true;
              var newDBkt = getItemBucket(oldD, 'note');
              if (oldDBkt !== newDBkt) {
                shiftBucketAfterRemove(oldDBkt, oldDNum);
                insertIntoBucketAt(oldD, newDBkt, nextFreeNumberInBucket(newDBkt));
              }
            } else {
              var dObj = {
                id: qDraftId, title: draftTitle, content: draftBodyHtml,
                createdAt: ts, updatedAt: qn.updatedAt || ts, folderId: qn.folderId || null,
                originSection: 'drafts', subSectionId: qn.subSectionId || null,
                kind: (qKind === 'article') ? 'article' : 'note', isDraft: true,
                pinned: false, pinnedNotif: false, notifSticky: true, pinOrder: 999,
                assignedNumber: null, category: qn.category || '', tags: qn.tags || '',
                featureImage: null, featureAuto: false, noAutoCover: true,
                archived: false, hidden: false, isPrivate: qPriv, trashedAt: null,
                expiresAt: null, expireAction: 'archive', assets: []
              };
              insertIntoBucketAt(dObj, getItemBucket(dObj, 'note'), nextFreeNumberInBucket(getItemBucket(dObj, 'note')));
              state.notes.unshift(dObj);
            }
            changed = true;
            continue;
          }

          if (qDraftId) {
            for (var pdi = state.notes.length - 1; pdi >= 0; pdi--) {
              if (state.notes[pdi].id === qDraftId && state.notes[pdi].isDraft) {
                var pdObj = state.notes[pdi];
                var pdBkt = getItemBucket(pdObj, 'note'), pdNum = pdObj.assignedNumber;
                state.notes.splice(pdi, 1);
                shiftBucketAfterRemove(pdBkt, pdNum);
              }
            }
          }

          // Resolve Folder by ID, #assignedNumber, or exact name (create if newly named on Done)
          var resolvedFldId = qn.folderId || null;
          if (!resolvedFldId && qn.folderName) {
            var fnTrim = String(qn.folderName).trim(), fnNumMatch = /^#?(\d+)$/.exec(fnTrim);
            for (var fi = 0; fi < state.folders.length; fi++) {
              var candF = state.folders[fi];
              if (candF.trashedAt || !!candF.isPrivate !== qPriv) continue;
              if (fnNumMatch && candF.assignedNumber === parseInt(fnNumMatch[1], 10)) { resolvedFldId = candF.id; break; }
              if ((candF.name || '').toLowerCase() === fnTrim.toLowerCase()) { resolvedFldId = candF.id; break; }
            }
            if (!resolvedFldId && fnTrim) {
              var newNFld = {
                id: 'fld_' + uid(), name: fnTrim, description: 'Created via Notification / Widget',
                parentId: null, originSection: secKey, subSectionId: null,
                createdAt: ts, updatedAt: ts, assignedNumber: null,
                pinned: false, pinnedNotif: false, archived: false, hidden: false, isPrivate: qPriv, trashedAt: null,
                attachments: []
              };
              insertIntoBucketAt(newNFld, getItemBucket(newNFld, 'folder'), nextFreeNumberInBucket(getItemBucket(newNFld, 'folder')));
              state.folders.unshift(newNFld);
              resolvedFldId = newNFld.id;
            }
          }

          // Resolve Subsection by ID, #order, or exact name (create if newly named)
          var resolvedSubId = qn.subSectionId || null;
          if (!resolvedSubId && qn.subSectionName) {
            var snTrim = String(qn.subSectionName).trim(), snNumMatch = /^#?(\d+)$/.exec(snTrim);
            state.subsections = state.subsections || [];
            for (var si = 0; si < state.subsections.length; si++) {
              var candS = state.subsections[si];
              if (!!candS.isPrivate !== qPriv) continue;
              if (snNumMatch && candS.order === parseInt(snNumMatch[1], 10) && candS.sectionKey === secKey) { resolvedSubId = candS.id; break; }
              if ((candS.name || '').toLowerCase() === snTrim.toLowerCase() && candS.sectionKey === secKey) { resolvedSubId = candS.id; break; }
            }
            if (!resolvedSubId && snTrim) {
              resolvedSubId = 'sub_' + uid();
              state.subsections.push({ id: resolvedSubId, name: snTrim, sectionKey: secKey, isPrivate: qPriv, order: state.subsections.length + 1, createdAt: ts });
            }
          }

          if (qn.category) getTaxMetaObj('categories', qn.category, qPriv);
          if (qn.tags) {
            var qTags = String(qn.tags).split(',');
            for (var ti = 0; ti < qTags.length; ti++) if (qTags[ti].trim()) getTaxMetaObj('tags', qTags[ti].trim(), qPriv);
          }

          if (qKind === 'file' && window.NativeNotes.createLocalFile) {
            var qFname = qn.title || 'quick-file.txt';
            if (qFname.indexOf('.') < 0) qFname += '.txt';
            try {
              var qSv = JSON.parse(window.NativeNotes.createLocalFile(qFname, qn.body || '', inferMimeFromName(qFname)) || '{}');
              if (qSv.ok && qSv.path) {
                state.files = state.files || [];
                var qSf = {
                  id: uid(), name: qSv.name || qFname, description: '',
                  path: qSv.path, mimeType: qSv.mimeType || inferMimeFromName(qFname), size: (qn.body || '').length,
                  kind: 'file', originSection: 'files', folderId: resolvedFldId, subSectionId: resolvedSubId,
                  category: qn.category || '', tags: qn.tags || '', textPreview: String(qn.body || '').slice(0, 1600),
                  createdAt: ts, updatedAt: ts, assignedNumber: null,
                  pinned: false, pinnedNotif: false, archived: false, hidden: false, isPrivate: qPriv, trashedAt: null
                };
                insertIntoBucketAt(qSf, getItemBucket(qSf, 'sfile'), nextFreeNumberInBucket(getItemBucket(qSf, 'sfile')));
                state.files.unshift(qSf);
                changed = true;
              }
            } catch (ef2) { }
          } else {
            var finalKind = (qKind === 'article') ? 'article' : 'note';
            var newNote = {
              id: uid(), title: qn.title || (finalKind === 'article' ? 'Untitled Article' : 'Untitled Note'),
              content: '<p>' + esc(qn.body || '').replace(/\n/g, '</p><p>') + '</p>',
              createdAt: ts, updatedAt: ts, folderId: resolvedFldId,
              originSection: finalKind === 'article' ? 'articles' : 'notes',
              subSectionId: resolvedSubId,
              kind: finalKind, isDraft: false,
              pinned: false, pinnedNotif: false, notifSticky: true, pinOrder: 999,
              assignedNumber: null, category: qn.category || '', tags: qn.tags || '', featureImage: null, featureAuto: false, noAutoCover: true,
              archived: false, hidden: false, isPrivate: qPriv, trashedAt: null,
              expiresAt: null, expireAction: 'archive', assets: []
            };
            insertIntoBucketAt(newNote, getItemBucket(newNote, 'note'), nextFreeNumberInBucket(getItemBucket(newNote, 'note')));
            state.notes.unshift(newNote);
            changed = true;
          }
        }
      } catch (e) { }
    }
    if (window.NativeNotes.drainPendingNotifUnpins) {
      try {
        var ids = JSON.parse(window.NativeNotes.drainPendingNotifUnpins());
        for (var j = 0; j < ids.length; j++) {
          var rawId = String(ids[j] || '');
          if (rawId.indexOf('folder:') === 0) {
            var uf = currentFolder(rawId.slice(7));
            if (uf) { uf.pinnedNotif = false; uf.updatedAt = now(); changed = true; }
          } else if (rawId.indexOf('file:') === 0) {
            var ps = rawId.split(':'), uff = currentFolder(ps[1]);
            if (uff && uff.attachments) for (var fa = 0; fa < uff.attachments.length; fa++) if (uff.attachments[fa].id === ps[2]) { uff.attachments[fa].pinnedNotif = false; uff.updatedAt = now(); changed = true; }
          } else if (rawId.indexOf('sfile:') === 0) {
            var sfId = rawId.slice(6), sfs = state.files || [];
            for (var sfu = 0; sfu < sfs.length; sfu++) if (sfs[sfu].id === sfId) { sfs[sfu].pinnedNotif = false; sfs[sfu].updatedAt = now(); changed = true; }
          } else if (rawId.indexOf('cat:') === 0 && state.taxMeta && state.taxMeta.std_cat && state.taxMeta.std_cat[rawId.slice(4)]) {
            state.taxMeta.std_cat[rawId.slice(4)].pinnedNotif = false; changed = true;
          } else if (rawId.indexOf('tag:') === 0 && state.taxMeta && state.taxMeta.std_tag && state.taxMeta.std_tag[rawId.slice(4)]) {
            state.taxMeta.std_tag[rawId.slice(4)].pinnedNotif = false; changed = true;
          } else {
            for (var k = 0; k < state.notes.length; k++) if (state.notes[k].id === rawId) { state.notes[k].pinnedNotif = false; state.notes[k].updatedAt = now(); changed = true; }
          }
        }
      } catch (e) { }
    }
    if (window.NativeNotes.drainWidgetPendingOps) {
      try {
        var wOps = JSON.parse(window.NativeNotes.drainWidgetPendingOps());
        for (var wi = 0; wi < wOps.length; wi++) {
          var wo = wOps[wi]; if (!wo || !wo.op) continue;
          var wTs = wo.updatedAt || now(), wPriv = !!wo.isPrivate;
          if (wo.op === 'update_note') {
            for (var wn = 0; wn < state.notes.length; wn++) {
              if (state.notes[wn].id === wo.id) {
                var oNb = getItemBucket(state.notes[wn], 'note'), oNn = state.notes[wn].assignedNumber;
                state.notes[wn].title = wo.title || state.notes[wn].title;
                state.notes[wn].description = wo.description || '';
                state.notes[wn].content = '<p>' + esc(wo.body || '').replace(/\n/g, '</p><p>') + '</p>';
                if (wo.folderId !== undefined) state.notes[wn].folderId = wo.folderId || null;
                if (wo.subSectionId !== undefined) state.notes[wn].subSectionId = wo.subSectionId || null;
                if (wo.category !== undefined) state.notes[wn].category = wo.category || '';
                if (wo.tags !== undefined) state.notes[wn].tags = wo.tags || '';
                if (wo.isPrivate !== undefined) { state.notes[wn].isPrivate = wPriv; if (wPriv) state.notes[wn].pinnedNotif = false; }
                state.notes[wn].updatedAt = wTs;
                var nNb = getItemBucket(state.notes[wn], 'note');
                if (oNb !== nNb) { shiftBucketAfterRemove(oNb, oNn); insertIntoBucketAt(state.notes[wn], nNb, nextFreeNumberInBucket(nNb)); }
                changed = true;
              }
            }
          } else if (wo.op === 'update_folder') {
            var wf = currentFolder(wo.id);
            if (wf) {
              var oFb = getItemBucket(wf, 'folder'), oFn = wf.assignedNumber;
              wf.name = wo.title || wf.name;
              wf.description = wo.description || '';
              if (wo.subSectionId !== undefined) wf.subSectionId = wo.subSectionId || null;
              if (wo.category !== undefined) wf.category = wo.category || '';
              if (wo.tags !== undefined) wf.tags = wo.tags || '';
              if (wo.isPrivate !== undefined) moveFolderPrivacy(wf, wPriv);
              wf.updatedAt = wTs;
              var nFb = getItemBucket(wf, 'folder');
              if (oFb !== nFb) { shiftBucketAfterRemove(oFb, oFn); insertIntoBucketAt(wf, nFb, nextFreeNumberInBucket(nFb)); }
              changed = true;
            }
          } else if (wo.op === 'create_subsection') {
            state.subsections = state.subsections || [];
            var secK = wo.sectionKey || 'notes';
            var subExists = false;
            for (var sbi = 0; sbi < state.subsections.length; sbi++) if (state.subsections[sbi].id === wo.id) { subExists = true; break; }
            if (!subExists && wo.title) {
              state.subsections.push({ id: wo.id || ('sub_' + uid()), name: wo.title, sectionKey: secK, isPrivate: wPriv, order: state.subsections.length + 1, createdAt: wTs });
              changed = true;
            }
          } else if (wo.op === 'create_category' || wo.op === 'create_tag') {
            var tkKind = wo.op === 'create_category' ? 'categories' : 'tags';
            if (wo.title) { getTaxMetaObj(tkKind, wo.title, wPriv); changed = true; }
          } else if (wo.op === 'create_folder') {
            var nFld = {
              id: wo.id || uid(), name: wo.title || 'Widget Folder', description: wo.description || '',
              parentId: wo.folderId || null, originSection: 'folders', subSectionId: wo.subSectionId || null,
              category: wo.category || '', tags: wo.tags || '',
              createdAt: wTs, updatedAt: wTs, assignedNumber: null,
              pinned: false, pinnedNotif: false, archived: false, hidden: false, isPrivate: wPriv, trashedAt: null,
              attachments: []
            };
            insertIntoBucketAt(nFld, getItemBucket(nFld, 'folder'), nextFreeNumberInBucket(getItemBucket(nFld, 'folder')));
            state.folders.unshift(nFld);
            changed = true;
          } else if (wo.op === 'create_file') {
            var fileName = wo.title || 'widget-note.txt';
            if (fileName.indexOf('.') < 0) fileName += '.txt';
            if (hasNative() && window.NativeNotes.createLocalFile) {
              try {
                var svf = JSON.parse(window.NativeNotes.createLocalFile(fileName, wo.body || '', inferMimeFromName(fileName)) || '{}');
                if (svf.ok && svf.path) {
                  state.files = state.files || [];
                  var sfItem = {
                    id: wo.id || uid(), name: svf.name || fileName, description: wo.description || '',
                    path: svf.path, mimeType: svf.mimeType || inferMimeFromName(fileName), size: (wo.body || '').length,
                    kind: 'file', originSection: 'files', folderId: wo.folderId || null, subSectionId: wo.subSectionId || null,
                    category: wo.category || '', tags: wo.tags || '',
                    textPreview: String(wo.body || '').slice(0, 1600),
                    createdAt: wTs, updatedAt: wTs, assignedNumber: null,
                    pinned: false, pinnedNotif: false, archived: false, hidden: false, isPrivate: wPriv, trashedAt: null
                  };
                  insertIntoBucketAt(sfItem, getItemBucket(sfItem, 'sfile'), nextFreeNumberInBucket(getItemBucket(sfItem, 'sfile')));
                  state.files.unshift(sfItem);
                  changed = true;
                }
              } catch (ef) { }
            }
          } else {
            var kindStr = (wo.op === 'create_article') ? 'article' : 'note';
            var wNote = {
              id: wo.id || uid(), title: wo.title || (kindStr === 'article' ? 'Widget Article' : 'Widget Note'),
              description: wo.description || '',
              content: '<p>' + esc(wo.body || '').replace(/\n/g, '</p><p>') + '</p>',
              createdAt: wTs, updatedAt: wTs, folderId: wo.folderId || null, kind: kindStr, originSection: kindStr === 'article' ? 'articles' : 'notes',
              subSectionId: wo.subSectionId || null, isDraft: false, pinned: false, pinnedNotif: false, notifSticky: true, pinOrder: 999,
              assignedNumber: null, category: wo.category || '', tags: wo.tags || '', featureImage: null,
              archived: false, hidden: false, isPrivate: wPriv, trashedAt: null,
              expiresAt: null, expireAction: 'archive', assets: []
            };
            insertIntoBucketAt(wNote, getItemBucket(wNote, 'note'), nextFreeNumberInBucket(getItemBucket(wNote, 'note')));
            state.notes.unshift(wNote);
            changed = true;
          }
        }
      } catch (e) { }
    }
    if (changed) persist();
    return changed;
  };
  window.onWidgetPendingSync = function () {
    if (window.syncFromNativeQueue && window.syncFromNativeQueue()) {
      render();
      showToast('Synced notification / widget update.');
    }
  };

  window.openNoteById = function (id) {
    var s = String(id || '');
    if (s.indexOf('folder:') === 0) {
      var fld = currentFolder(s.slice(7));
      if (fld) { openFolderSafely(fld); }
      return;
    }
    if (s.indexOf('file:') === 0) {
      var ps = s.split(':'), ff = currentFolder(ps[1]);
      if (ff && ff.attachments) for (var fa = 0; fa < ff.attachments.length; fa++) if (ff.attachments[fa].id === ps[2] && hasNative()) { window.NativeNotes.openAttachment(ff.attachments[fa].path, ff.attachments[fa].mimeType || 'application/octet-stream'); return; }
      return;
    }
    if (s.indexOf('sfile:') === 0) {
      var sfid = s.slice(6), sfs = state.files || [];
      for (var sfi = 0; sfi < sfs.length; sfi++) if (sfs[sfi].id === sfid && hasNative()) { window.NativeNotes.openAttachment(sfs[sfi].path, sfs[sfi].mimeType || 'application/octet-stream'); return; }
      return;
    }
    if (s.indexOf('cat:') === 0) {
      var ck = s.slice(4), cm = getTaxMetaObj('categories', ck, false);
      view = 'categories'; wholePrivate = false; resetAllSectionPrivate(); activeCatFilter = cm.name || ck; render(); return;
    }
    if (s.indexOf('tag:') === 0) {
      var tk = s.slice(4), tm = getTaxMetaObj('tags', tk, false);
      view = 'tags'; wholePrivate = false; resetAllSectionPrivate(); activeTagFilter = tm.name || tk; render(); return;
    }
    for (var i = 0; i < state.notes.length; i++) if (state.notes[i].id === s) { openEditor(state.notes[i]); return; }
  };
  window.openNewNoteFromNotif = function () { wholePrivate = false; resetAllSectionPrivate(); openEditor(null, 'note'); };

  // ---- Space & Sections (Including Private Categories & Private Tags) ----
  function activeFilterKey() {
    if (view === 'folders') return folderFilter;
    if (view === 'pinned') return pinnedFilter;
    return filter;
  }
  function isPrivateActive() {
    if (view === 'filemanager') return false;
    if (wholePrivate) return true;
    if (view === 'categories') return !!sectionPrivate.categories;
    if (view === 'tags') return !!sectionPrivate.tags;
    if (view === 'articles' && filter === 'all') return !!sectionPrivate.articles;
    if (view === 'pinned') return !!sectionPrivate.pinned;
    if (view === 'files') return !!sectionPrivate.files;
    if (view === 'folders') return !!sectionPrivate.folders || !!sectionPrivate[folderFilter];
    return !!sectionPrivate[filter];
  }

  function currentSectionLockScope(targetView, targetFilter) {
    if (targetView === 'filemanager') {
      return (lockConfig.sectionLocks && lockConfig.sectionLocks.std_whole && !(lockConfig.sectionLocks && lockConfig.sectionLocks.std_filemanager)) ? 'std_whole' : 'std_filemanager';
    }
    var priv = wholePrivate || (targetView === 'categories' && sectionPrivate.categories) ||
      (targetView === 'tags' && sectionPrivate.tags) ||
      (targetView === 'articles' && targetFilter === 'all' && sectionPrivate.articles) ||
      (targetView === 'pinned' && sectionPrivate.pinned) ||
      (targetView === 'files' && sectionPrivate.files) ||
      (targetView === 'folders' && (sectionPrivate.folders || sectionPrivate[targetFilter])) ||
      ((targetView === 'notes' || targetView === 'articles') && sectionPrivate[targetFilter]);
    if (priv) {
      if (wholePrivate) return 'whole';
      if (targetView === 'categories') return 'categories';
      if (targetView === 'tags') return 'tags';
      if (targetView === 'articles' && (!targetFilter || targetFilter === 'all')) return 'articles';
      if (targetView === 'pinned') return 'pinned';
      if (targetView === 'files') return 'files';
      if (targetView === 'folders') return (targetFilter && targetFilter !== 'all') ? targetFilter : 'folders';
      return targetFilter || 'all';
    }
    if (lockConfig.sectionLocks && lockConfig.sectionLocks.std_whole && !sessionUnlocked.std_whole) return 'std_whole';
    if (targetView === 'categories') return 'std_categories';
    if (targetView === 'tags') return 'std_tags';
    if (targetView === 'articles' && (!targetFilter || targetFilter === 'all')) return 'std_articles';
    if (targetView === 'pinned') return 'std_pinned';
    if (targetView === 'files') return 'std_files';
    if (targetView === 'folders') return (targetFilter && targetFilter !== 'all') ? ('std_' + targetFilter) : 'std_folders';
    return 'std_' + (targetFilter || 'all');
  }

  function checkSectionAccess(targetView, targetFilter, onGranted) {
    var scope = currentSectionLockScope(targetView, targetFilter);
    var needLock = lockConfig.sectionLocks && lockConfig.sectionLocks[scope];
    if (needLock && !sessionUnlocked[scope]) {
      promptUnlock(scope, scope === 'std_whole' ? 'Standard Space Locked' : 'Section Locked', 'Verify credential for this section.', true, function () {
        if (scope === 'std_whole') checkSectionAccess(targetView, targetFilter, onGranted);
        else onGranted();
      });
    } else onGranted();
  }

  // ---- Nested Folders & Section Subsections (Root vs Organized Subsections + Reorder) ----
  function folderPathName(fid) {
    var f = currentFolder(fid); if (!f) return '';
    var parts = [f.name || 'Folder'], guard = 0, seen = {}; seen[f.id] = true;
    while (f && f.parentId && guard < 12) {
      guard++;
      if (seen[f.parentId]) break;
      seen[f.parentId] = true;
      f = currentFolder(f.parentId);
      if (f) parts.unshift(f.name || 'Folder');
    }
    return parts.join(' / ');
  }

  function folderHierarchyList(priv) {
    var all = [], byParent = {};
    for (var i = 0; i < state.folders.length; i++) {
      var f = state.folders[i];
      if (f.trashedAt || !!f.isPrivate !== !!priv) continue;
      all.push(f);
      var pid = (f.parentId && currentFolder(f.parentId)) ? f.parentId : '__root__';
      if (!byParent[pid]) byParent[pid] = [];
      byParent[pid].push(f);
    }
    for (var k in byParent) if (byParent.hasOwnProperty(k)) byParent[k].sort(function (a, b) { return (a.assignedNumber || 999999) - (b.assignedNumber || 999999); });
    var out = [], seen = {};
    function walk(parentKey, depth) {
      var arr = byParent[parentKey] || [];
      for (var x = 0; x < arr.length; x++) {
        var cur = arr[x];
        if (seen[cur.id]) continue;
        seen[cur.id] = true;
        out.push({ folder: cur, depth: depth });
        if (depth < 8) walk(cur.id, depth + 1);
      }
    }
    walk('__root__', 0);
    for (var y = 0; y < all.length; y++) if (!seen[all[y].id]) out.push({ folder: all[y], depth: 0 });
    return out;
  }

  function currentSectionSubKey() {
    if (view === 'categories') return 'categories';
    if (view === 'tags') return 'tags';
    if (view === 'folders') return 'folders';
    if (view === 'files') return 'files';
    if (view === 'pinned') return 'pinned';
    if (view === 'articles') return 'articles';
    return 'notes';
  }

  function effectiveSubSecKey() {
    if (folderId && currentFolder(folderId)) return 'folder:' + folderId;
    return currentSectionSubKey();
  }

  function getSubsectionsFor(secKey, priv) {
    var subs = (state.subsections || []).filter(function (s) {
      return s && s.sectionKey === secKey && !!s.isPrivate === !!priv;
    });
    subs.sort(function (a, b) {
      var oa = (typeof a.order === 'number') ? a.order : 999999;
      var ob = (typeof b.order === 'number') ? b.order : 999999;
      if (oa !== ob) return oa - ob;
      return (a.createdAt || 0) - (b.createdAt || 0);
    });
    for (var i = 0; i < subs.length; i++) subs[i].order = i + 1;
    return subs;
  }

  function getActiveSubFilter(secKey) {
    return activeSubSections[secKey] || '__all__';
  }

  var BUILTIN_SUBSECTIONS = [
    ['__type_notes', 'Notes'],
    ['__type_articles', 'Articles'],
    ['__type_folders', 'Folders'],
    ['__type_files', 'Files'],
    ['__pinned_sub', 'Pinned']
  ];

  function itemMatchesSubsection(item, secKey, kindOverride) {
    var subF = getActiveSubFilter(secKey);
    if (subF === '__all__') return true;
    if (subF === '__root__') return !item || !item.subSectionId;
    var k = kindOverride || (item && item.kind) || '';
    if (subF === '__type_notes') return (k === 'note' && (!item || item.kind !== 'article') && !(item && item.isDir));
    if (subF === '__type_articles') return k === 'article' || (k === 'note' && item && item.kind === 'article');
    if (subF === '__type_folders') return k === 'folder' || !!(item && item.isDir);
    if (subF === '__type_files') return k === 'file' || k === 'sfile' || k === 'nasset' || (k === 'fm' && !(item && item.isDir));
    if (subF === '__pinned_sub') return !!(item && item.pinnedSub);
    return !!(item && item.subSectionId === subF);
  }

  function wireDragReorder(containerSel, rowSel, onCommitMove) {
    if (dragCleanupFn) { try { dragCleanupFn(); } catch (e) { } dragCleanupFn = null; }
    var listEl = $(containerSel); if (!listEl) return;
    var origRows = $$(rowSel, listEl);
    if (origRows.length < 2) return;
    var activeRow = null, startIdx = -1, lastClientY = 0;
    var dlgBody = $('#dialogBody');

    function liveRows() { return $$(rowSel, listEl); }
    function clientYOf(ev) {
      if (ev.touches && ev.touches.length) return ev.touches[0].clientY;
      if (ev.changedTouches && ev.changedTouches.length) return ev.changedTouches[0].clientY;
      return ev.clientY || 0;
    }
    function stopAutoScroll() {
      if (dragAutoScrollTimer) { clearInterval(dragAutoScrollTimer); dragAutoScrollTimer = null; }
    }
    function scrollTargetForEdge() {
      if (listEl && listEl.scrollHeight > listEl.clientHeight + 2) return listEl;
      if (dlgBody && dlgBody.scrollHeight > dlgBody.clientHeight + 2) return dlgBody;
      return listEl;
    }
    function placeDraggedAtY(y) {
      if (!activeRow) return;
      var cur = liveRows();
      for (var i = 0; i < cur.length; i++) {
        var rEl = cur[i];
        if (rEl === activeRow || rEl.classList.contains('hidden')) continue;
        var rect = rEl.getBoundingClientRect();
        var mid = rect.top + (rect.height / 2);
        var actIdx = cur.indexOf(activeRow);
        if (actIdx > i && y < mid) {
          listEl.insertBefore(activeRow, rEl);
          break;
        } else if (actIdx < i && y > mid) {
          listEl.insertBefore(activeRow, rEl.nextSibling || null);
          break;
        }
      }
    }
    function stepAutoScroll() {
      if (!activeRow) return;
      var sc = scrollTargetForEdge(); if (!sc || !sc.getBoundingClientRect) return;
      var sr = sc.getBoundingClientRect(), zone = 56, delta = 0;
      if (sr.height > 0) {
        if (lastClientY < sr.top + zone) delta = -14;
        else if (lastClientY > sr.bottom - zone) delta = 14;
      }
      if (delta !== 0) {
        var prev = sc.scrollTop || 0;
        sc.scrollTop = Math.max(0, prev + delta);
        placeDraggedAtY(lastClientY);
      }
    }
    function onMove(ev) {
      if (!activeRow) return;
      if (ev.cancelable) ev.preventDefault();
      lastClientY = clientYOf(ev);
      placeDraggedAtY(lastClientY);
    }
    function cleanupListeners() {
      stopAutoScroll();
      document.removeEventListener('touchmove', onMove);
      document.removeEventListener('touchend', onEnd);
      document.removeEventListener('touchcancel', onEnd);
      document.removeEventListener('mousemove', onMove);
      document.removeEventListener('mouseup', onEnd);
    }
    dragCleanupFn = function () {
      cleanupListeners();
      listEl.classList.remove('drag-jiggle');
      var cur = liveRows();
      for (var i = 0; i < cur.length; i++) cur[i].classList.remove('dragging-row');
      activeRow = null; startIdx = -1;
    };
    function onEnd() {
      if (!activeRow) return;
      var cur = liveRows(), endIdx = cur.indexOf(activeRow);
      listEl.classList.remove('drag-jiggle');
      activeRow.classList.remove('dragging-row');
      var fIdx = startIdx;
      activeRow = null; startIdx = -1;
      cleanupListeners();
      dragCleanupFn = null;
      if (fIdx >= 0 && endIdx >= 0 && fIdx !== endIdx) {
        playUiSound('reorder');
        onCommitMove(fIdx, endIdx);
      }
    }
    function startDrag(rowEl, ev) {
      if (ev.cancelable) ev.preventDefault();
      ev.stopPropagation();
      var cur = liveRows();
      startIdx = cur.indexOf(rowEl);
      if (startIdx < 0) return;
      activeRow = rowEl;
      lastClientY = clientYOf(ev);
      listEl.classList.add('drag-jiggle');
      rowEl.classList.add('dragging-row');
      stopAutoScroll();
      dragAutoScrollTimer = setInterval(stepAutoScroll, 22);
      document.addEventListener('touchmove', onMove, { passive: false });
      document.addEventListener('touchend', onEnd);
      document.addEventListener('touchcancel', onEnd);
      document.addEventListener('mousemove', onMove);
      document.addEventListener('mouseup', onEnd);
    }
    for (var i = 0; i < origRows.length; i++) {
      (function (row) {
        var grip = $('.drag-grip', row);
        if (!grip) return;
        grip.ontouchstart = function (ev) { startDrag(row, ev); };
        grip.onmousedown = function (ev) { startDrag(row, ev); };
      })(origRows[i]);
    }
  }

  function buildReorderToolbarHtml(prefix, curSort) {
    return '<div class="reorder-toolbar">' +
      '<input class="dialog-input" id="' + prefix + 'ReorderQ" placeholder="Search # or title..." autocomplete="off">' +
      '<button type="button" class="reorder-sort-btn' + (curSort === 'asc' ? ' active' : '') + '" id="' + prefix + 'SortAsc">Asc #</button>' +
      '<button type="button" class="reorder-sort-btn' + (curSort === 'desc' ? ' active' : '') + '" id="' + prefix + 'SortDesc">Desc #</button>' +
    '</div>';
  }

  function wireReorderToolbar(prefix, listSel, rowSel, onSortClick, onPosApply) {
    var qEl = $('#' + prefix + 'ReorderQ');
    if (qEl) qEl.oninput = function () {
      var ql = String(this.value || '').trim().toLowerCase(), listEl = $(listSel);
      if (!listEl) return;
      var rows = $$(rowSel, listEl);
      for (var i = 0; i < rows.length; i++) {
        var txt = (rows[i].getAttribute('data-rsearch') || rows[i].textContent || '').toLowerCase();
        rows[i].classList.toggle('hidden', !!(ql && txt.indexOf(ql) < 0));
      }
    };
    if ($('#' + prefix + 'SortAsc')) $('#' + prefix + 'SortAsc').onclick = function () { onSortClick('asc'); };
    if ($('#' + prefix + 'SortDesc')) $('#' + prefix + 'SortDesc').onclick = function () { onSortClick('desc'); };
    var posInps = $$('.reorder-pos-inp', $(listSel));
    for (var j = 0; j < posInps.length; j++) {
      (function (inp) {
        inp.onclick = function (e) { e.stopPropagation(); };
        inp.ontouchstart = function (e) { e.stopPropagation(); };
        inp.onchange = function (e) {
          e.stopPropagation();
          var targetPos = parseInt(this.value, 10);
          if (!isNaN(targetPos) && targetPos >= 1) onPosApply(this.getAttribute('data-rpos-key'), targetPos);
        };
      })(posInps[j]);
    }
  }

  function buildSubsecQuickOptionsHtml(secKey, priv, act, qText) {
    var subs = getSubsectionsFor(secKey, priv), ql = String(qText || '').trim().toLowerCase();
    var opts = ql ? '' : ('<option value="__all__">All Subsections (' + (BUILTIN_SUBSECTIONS.length + subs.length) + ')</option>');
    var matchCount = 0;
    for (var b = 0; b < BUILTIN_SUBSECTIONS.length; b++) {
      var bk = BUILTIN_SUBSECTIONS[b][0], bn = BUILTIN_SUBSECTIONS[b][1];
      if (ql && bn.toLowerCase().indexOf(ql) < 0) continue;
      matchCount++;
      opts += '<option value="' + esc(bk) + '"' + (act === bk ? ' selected' : '') + '>' + esc(bn) + '</option>';
    }
    for (var i = 0; i < subs.length; i++) {
      var s = subs[i], lbl = '#' + (s.order || (i + 1)) + ' ' + s.name;
      if (ql && lbl.toLowerCase().indexOf(ql) < 0) continue;
      matchCount++;
      opts += '<option value="' + esc(s.id) + '"' + (act === s.id ? ' selected' : '') + '>' + esc(lbl) + '</option>';
    }
    if (ql && !matchCount) opts = '<option value="">No matching subsection</option>';
    return opts;
  }

  function renderSubsectionBar(secKey, priv) {
    if (!secKey) return '';
    if (folderId && secKey.indexOf('folder:') !== 0) return '';
    var subs = getSubsectionsFor(secKey, priv), act = getActiveSubFilter(secKey);
    var ql = String(activeSubSecSearch || '').trim().toLowerCase();
    var html = '<div class="subsec-quick-row">' +
      '<input class="dialog-input" id="subsecQuickSearch" placeholder="Quick search subsection..." value="' + esc(activeSubSecSearch || '') + '" autocomplete="off">' +
      '<select class="tax-select" id="subsecQuickSel" aria-label="Subsection">' + buildSubsecQuickOptionsHtml(secKey, priv, act, ql) + '</select>' +
    '</div>';
    html += '<div class="subsec-bar-wrap">' +
      '<div class="subsec-all-pinned"><button type="button" class="subsec-chip' + (act === '__all__' ? ' active' : '') + '" data-subsec="__all__">All</button></div>' +
      '<div class="subsec-bar" id="subsecBar">';
    if (!ql) {
      html += '<button type="button" class="subsec-chip' + (act === '__root__' ? ' active' : '') + '" data-subsec="__root__">Root</button>';
    }
    for (var b = 0; b < BUILTIN_SUBSECTIONS.length; b++) {
      var bk = BUILTIN_SUBSECTIONS[b][0], bn = BUILTIN_SUBSECTIONS[b][1];
      if (ql && bn.toLowerCase().indexOf(ql) < 0) continue;
      html += '<button type="button" class="subsec-chip' + (act === bk ? ' active' : '') + '" data-subsec="' + esc(bk) + '">' + esc(bn) + '</button>';
    }
    for (var i = 0; i < subs.length; i++) {
      var s = subs[i], lbl = '#' + (s.order || (i + 1)) + ' ' + s.name;
      if (ql && lbl.toLowerCase().indexOf(ql) < 0) continue;
      html += '<button type="button" class="subsec-chip' + (act === s.id ? ' active' : '') + '" data-subsec="' + esc(s.id) + '">' +
        '<b>#' + (s.order || (i + 1)) + '</b> ' + esc(s.name) + '</button>';
    }
    html += '</div><div class="subsec-fixed-btns">' +
      '<button type="button" class="subsec-chip add-chip" id="btnAddSubsec" title="Add Subsection" aria-label="Add Subsection">+</button>' +
      '<button type="button" class="subsec-chip reorder-chip' + (activeDialogTriggerId === 'btnReorderSubsec' ? ' active' : '') + '" id="btnReorderSubsec" title="Reorder Subsections">&#8645;</button>' +
    '</div></div>';
    return html;
  }

  function findSubsectionById(subId) {
    if (!subId) return null;
    var list = state.subsections || [];
    for (var i = 0; i < list.length; i++) if (list[i].id === subId) return list[i];
    return null;
  }

  function itemBelongsToSection(item, targetSecKey) {
    if (!item) return false;
    if (item.originSection === targetSecKey) return true;
    if (item.subSectionId) {
      var s = findSubsectionById(item.subSectionId);
      if (s && s.sectionKey === targetSecKey) return true;
    }
    return false;
  }

  function wireSubsectionBar(secKey) {
    var wrap = $('.subsec-bar-wrap'), bar = $('#subsecBar'); if (!bar) return;
    function bindChips() {
      var chips = $$('[data-subsec]', wrap || bar);
      for (var i = 0; i < chips.length; i++) chips[i].onclick = function () {
        flashControl(this);
        activeSubSections[secKey] = this.getAttribute('data-subsec') || '__all__';
        if (view === 'more') { view = 'notes'; filter = 'all'; folderId = null; }
        render();
      };
      if ($('#btnAddSubsec')) $('#btnAddSubsec').onclick = function () { flashControl(this); openCreateSubsectionDialog(secKey); };
      if ($('#btnReorderSubsec')) $('#btnReorderSubsec').onclick = function () {
        activeDialogTriggerId = this.id; this.classList.add('active');
        flashControl(this);
        if (!getSubsectionsFor(secKey, isPrivateActive()).length) { showToast('Tap + to create a subsection first.'); return; }
        openReorderSubsectionsDialog(secKey);
      };
    }
    bindChips();
    var qEl = $('#subsecQuickSearch'), sEl = $('#subsecQuickSel');
    if (sEl) {
      var act0 = getActiveSubFilter(secKey);
      sEl.value = (act0 === '__root__' && !activeSubSecSearch) ? '__all__' : act0;
      sEl.onchange = function () {
        if (!this.value) return;
        activeSubSections[secKey] = this.value || '__all__';
        if (view === 'more') { view = 'notes'; filter = 'all'; folderId = null; }
        render();
      };
    }
    if (qEl) qEl.oninput = function () {
      activeSubSecSearch = this.value || '';
      var priv = isPrivateActive(), subs = getSubsectionsFor(secKey, priv), act = getActiveSubFilter(secKey), ql = activeSubSecSearch.trim().toLowerCase();
      if (sEl) {
        sEl.innerHTML = buildSubsecQuickOptionsHtml(secKey, priv, act, ql);
        if (!ql && act !== '__root__') sEl.value = act;
      }
      var cHtml = '';
      if (!ql) {
        cHtml += '<button type="button" class="subsec-chip' + (act === '__root__' ? ' active' : '') + '" data-subsec="__root__">Root</button>';
      }
      for (var bi = 0; bi < BUILTIN_SUBSECTIONS.length; bi++) {
        var bbk = BUILTIN_SUBSECTIONS[bi][0], bbn = BUILTIN_SUBSECTIONS[bi][1];
        if (ql && bbn.toLowerCase().indexOf(ql) < 0) continue;
        cHtml += '<button type="button" class="subsec-chip' + (act === bbk ? ' active' : '') + '" data-subsec="' + esc(bbk) + '">' + esc(bbn) + '</button>';
      }
      for (var i = 0; i < subs.length; i++) {
        var s = subs[i], lbl = '#' + (s.order || (i + 1)) + ' ' + s.name;
        if (ql && lbl.toLowerCase().indexOf(ql) < 0) continue;
        cHtml += '<button type="button" class="subsec-chip' + (act === s.id ? ' active' : '') + '" data-subsec="' + esc(s.id) + '"><b>#' + (s.order || (i + 1)) + '</b> ' + esc(s.name) + '</button>';
      }
      bar.innerHTML = cHtml;
      bindChips();
    };
  }

  function openCreateSubsectionDialog(secKey, onCreated, privOverride) {
    var priv = (typeof privOverride === 'boolean') ? privOverride : isPrivateActive();
    showDialog({
      icon: '&#9635;', eyebrow: 'SUBSECTION · ' + esc(secKey.toUpperCase()), title: 'New Subsection',
      body: '<p class="dialog-copy">Keep folders, files, or notes neatly organized inside subsections instead of crowding Root.</p>' +
            '<input class="dialog-input" id="newSubsecName" maxlength="50" placeholder="Subsection name">',
      actions: [{ label: 'Cancel', onClick: function () { closeDialog(); if (onCreated) onCreated(null); } }, { label: 'Create', primary: true, onClick: function () {
        var name = $('#newSubsecName').value.trim();
        if (!name) { showToast('Enter a subsection name.'); return; }
        state.subsections = state.subsections || [];
        var subs = getSubsectionsFor(secKey, priv);
        var sub = { id: 'sub_' + uid(), name: name, sectionKey: secKey, isPrivate: !!priv, order: subs.length + 1, createdAt: now(), updatedAt: now() };
        state.subsections.push(sub);
        activeSubSections[secKey] = sub.id;
        closeDialog();
        if (onCreated) { persist('Subsection "' + name + '" created.'); onCreated(sub); }
        else persist('Subsection "' + name + '" created.');
      } }]
    });
    setTimeout(function () { if ($('#newSubsecName')) $('#newSubsecName').focus(); }, 60);
  }

  function openReorderSubsectionsDialog(secKey, onDone, privOverride) {
    var priv = (typeof privOverride === 'boolean') ? privOverride : isPrivateActive(), subs = getSubsectionsFor(secKey, priv).slice();
    var sortDir = reorderSortDir['subsec:' + secKey] || 'asc';
    subs.sort(function (a, b) {
      var na = a.order || 999999, nb = b.order || 999999;
      return sortDir === 'desc' ? (nb - na) : (na - nb);
    });
    var rows = '';
    for (var k = 0; k < subs.length; k++) {
      var s = subs[k], pickedCls = swapPickedId === s.id ? ' swap-picked' : '', ord = s.order || (k + 1);
      rows += '<div class="swap-row' + pickedCls + '" data-sswap-pick="' + esc(s.id) + '" data-rsearch="' + esc('#' + ord + ' ' + s.name) + '">' +
        '<div class="swap-row-main"><span class="drag-grip" data-drag-grip="1" title="Drag to reorder">&#8942;&#8942;</span><span class="swap-rank">#' + ord + '</span>' +
        '<input type="number" min="1" class="reorder-pos-inp" data-rpos-key="' + esc(s.id) + '" value="' + ord + '" title="Enter position">' +
        '<span class="swap-title">' + esc(s.name) + '</span></div>' +
        '<div class="swap-btns"><button type="button" data-sswap-top="' + esc(s.id) + '">Top</button><button type="button" data-sswap-up="' + esc(s.id) + '">&#9650;</button><button type="button" data-sswap-dn="' + esc(s.id) + '">&#9660;</button><button type="button" class="danger" data-sswap-del="' + esc(s.id) + '">&times;</button></div></div>';
    }
    showDialog({
      dialogId: 'reorder-subsec:' + secKey,
      reopen: function () { openReorderSubsectionsDialog(secKey, onDone, privOverride); },
      icon: '&#8645;', eyebrow: 'SUBSECTIONS', title: 'Reorder / Manage Subsections',
      body: buildReorderToolbarHtml('ss', sortDir) +
            '<p class="dialog-copy">Drag &#8942;&#8942;, type # position, tap two rows to swap, or use Top / ▲ / ▼.</p>' +
            '<div class="trash-folder-list" id="subsecReorderList">' + (rows || '<p class="dialog-copy">No subsections yet.</p>') + '</div>',
      actions: [{ label: 'Done', primary: true, onClick: function () { swapPickedId = null; closeDialog(); persist('Subsections updated.'); if (onDone) onDone(); } }]
    });
    wireDragReorder('#subsecReorderList', '[data-sswap-pick]', function (fromIdx, toIdx) {
      var moved = subs.splice(fromIdx, 1)[0];
      subs.splice(toIdx, 0, moved);
      for (var i = 0; i < subs.length; i++) subs[i].order = i + 1;
      reorderSortDir['subsec:' + secKey] = 'asc';
      swapPickedId = null; openReorderSubsectionsDialog(secKey, onDone, privOverride);
    });
    wireReorderToolbar('ss', '#subsecReorderList', '[data-sswap-pick]', function (dir) {
      reorderSortDir['subsec:' + secKey] = dir;
      openReorderSubsectionsDialog(secKey, onDone, privOverride);
    }, function (sid, targetPos) {
      var curIdx = -1;
      for (var i = 0; i < subs.length; i++) if (subs[i].id === sid) { curIdx = i; break; }
      if (curIdx < 0) return;
      var moved = subs.splice(curIdx, 1)[0];
      var dest = Math.max(0, Math.min(subs.length, targetPos - 1));
      subs.splice(dest, 0, moved);
      for (var j = 0; j < subs.length; j++) subs[j].order = j + 1;
      reorderSortDir['subsec:' + secKey] = 'asc';
      playUiSound('reorder');
      openReorderSubsectionsDialog(secKey, onDone, privOverride);
    });
    function swapIds(aId, bId) {
      var a = null, b = null;
      for (var i = 0; i < subs.length; i++) { if (subs[i].id === aId) a = subs[i]; if (subs[i].id === bId) b = subs[i]; }
      if (!a || !b) return;
      var tOrd = a.order; a.order = b.order; b.order = tOrd;
    }
    var picks = $$('[data-sswap-pick]');
    for (var p = 0; p < picks.length; p++) picks[p].onclick = function (e) {
      if (e.target.tagName === 'BUTTON' || e.target.tagName === 'INPUT') return;
      var id = this.getAttribute('data-sswap-pick');
      if (!swapPickedId) { swapPickedId = id; openReorderSubsectionsDialog(secKey, onDone, privOverride); }
      else if (swapPickedId === id) { swapPickedId = null; openReorderSubsectionsDialog(secKey, onDone, privOverride); }
      else { swapIds(swapPickedId, id); swapPickedId = null; openReorderSubsectionsDialog(secKey, onDone, privOverride); }
    };
    var tops = $$('[data-sswap-top]'); for (var tp = 0; tp < tops.length; tp++) tops[tp].onclick = function (e) {
      e.stopPropagation(); var id = this.getAttribute('data-sswap-top');
      for (var i = 0; i < subs.length; i++) subs[i].order = (subs[i].id === id) ? 1 : (i + 2);
      swapPickedId = null; openReorderSubsectionsDialog(secKey, onDone, privOverride);
    };
    var ups = $$('[data-sswap-up]'); for (var up = 0; up < ups.length; up++) ups[up].onclick = function (e) {
      e.stopPropagation(); var id = this.getAttribute('data-sswap-up');
      for (var i = 1; i < subs.length; i++) if (subs[i].id === id) { swapIds(id, subs[i - 1].id); break; }
      swapPickedId = null; openReorderSubsectionsDialog(secKey, onDone, privOverride);
    };
    var dns = $$('[data-sswap-dn]'); for (var dn = 0; dn < dns.length; dn++) dns[dn].onclick = function (e) {
      e.stopPropagation(); var id = this.getAttribute('data-sswap-dn');
      for (var i = 0; i < subs.length - 1; i++) if (subs[i].id === id) { swapIds(id, subs[i + 1].id); break; }
      swapPickedId = null; openReorderSubsectionsDialog(secKey, onDone, privOverride);
    };
    var dels = $$('[data-sswap-del]'); for (var dl = 0; dl < dels.length; dl++) dels[dl].onclick = function (e) {
      e.stopPropagation(); var id = this.getAttribute('data-sswap-del');
      state.subsections = (state.subsections || []).filter(function (x) { return x.id !== id; });
      for (var i = 0; i < state.notes.length; i++) if (state.notes[i].subSectionId === id) state.notes[i].subSectionId = null;
      for (var j = 0; j < state.folders.length; j++) if (state.folders[j].subSectionId === id) state.folders[j].subSectionId = null;
      var sfs = state.files || []; for (var k = 0; k < sfs.length; k++) if (sfs[k].subSectionId === id) sfs[k].subSectionId = null;
      var mts = state.mtItems || []; for (var m = 0; m < mts.length; m++) if (mts[m].subSectionId === id) mts[m].subSectionId = null;
      if (activeSubSections[secKey] === id) activeSubSections[secKey] = '__all__';
      swapPickedId = null; openReorderSubsectionsDialog(secKey, onDone, privOverride);
    };
  }

  function buildSubSectionOptionsHtml(secKey, priv, selectedSubId) {
    var subs = getSubsectionsFor(secKey, priv);
    var opts = '<option value="__root__">Keep at Root (No Subsection)</option>';
    for (var i = 0; i < subs.length; i++) {
      var sel = (selectedSubId && selectedSubId === subs[i].id) ? ' selected' : '';
      opts += '<option value="' + esc(subs[i].id) + '"' + sel + '>Subsection: #' + (subs[i].order || (i + 1)) + ' ' + esc(subs[i].name) + '</option>';
    }
    return opts;
  }

  function countAllFiles(privOnly) {
    return computeFilesItemsForSpace(privOnly).length;
  }

  function noteOriginLabel(n) {
    var base = (n.kind === 'article' ? 'Article: ' : 'Note: ') + (n.title || 'Untitled');
    if (n.trashedAt) return 'Trash · ' + base;
    if (n.archived) return 'Archive · ' + base;
    if (n.hidden) return 'Hidden · ' + base;
    if (n.isDraft) return 'Draft · ' + base;
    return base;
  }

  function sectionOriginName(sec) {
    var m = { notes: 'Notes', articles: 'Articles', pinned: 'Pinned', folders: 'Folders', files: 'Files', categories: 'Categories', tags: 'Tags', shared: 'External Share', drafts: 'Drafts', hidden: 'Hidden', archived: 'Archive', trash: 'Trash' };
    return m[sec] || 'Files';
  }

  function computeFilesItemsForSpace(priv, typeFilter) {
    var items = [];
    // 1. Standalone Files created/imported across ANY section
    var sfiles = state.files || [];
    for (var si = 0; si < sfiles.length; si++) {
      var sf = sfiles[si];
      if (!!sf.isPrivate !== !!priv) continue;
      if (sf.trashedAt && filter !== 'trash') continue;
      var grpS = fileTypeGroup(sf);
      if (typeFilter && typeFilter !== 'all' && grpS !== typeFilter) continue;
      if (advFilter.onlyAssigned && !(typeof sf.assignedNumber === 'number' && sf.assignedNumber > 0)) continue;
      if (!itemMatchesDateAdv(sf.createdAt || 0)) continue;
      if (advFilter.category && (sf.category || '').toLowerCase().indexOf(advFilter.category.toLowerCase()) < 0) continue;
      if (advFilter.tag && (sf.tags || '').toLowerCase().indexOf(advFilter.tag.toLowerCase()) < 0) continue;
      var origS = sectionOriginName(sf.originSection || 'files');
      var hayS = (sf.name || '') + ' ' + (sf.description || '') + ' ' + (sf.mimeType || '') + ' ' + (sf.category || '') + ' ' + (sf.tags || '') + ' ' + origS + ' ' + grpS;
      if (!queryMatchesItem(hayS, sf.assignedNumber, query)) continue;
      items.push({ kind: 'sfile', key: 'sfile:' + sf.id, sfile: sf, file: sf, originLabel: origS, fileGroup: grpS, assignedNumber: sf.assignedNumber, createdAt: sf.createdAt || 0, updatedAt: sf.updatedAt || sf.createdAt || 0, title: sf.name || '' });
    }
    // 2. Files attached inside Folders / Subfolders
    for (var i = 0; i < state.folders.length; i++) {
      var f = state.folders[i];
      if (f.trashedAt && filter !== 'trash') continue;
      var atts = f.attachments || [];
      for (var a = 0; a < atts.length; a++) {
        var fl = atts[a];
        if (!!fl.isPrivate !== !!priv) continue;
        var grp = fileTypeGroup(fl);
        if (typeFilter && typeFilter !== 'all' && grp !== typeFilter) continue;
        if (advFilter.onlyAssigned && !(typeof fl.assignedNumber === 'number' && fl.assignedNumber > 0)) continue;
        if (!itemMatchesDateAdv(fl.addedAt || 0)) continue;
        if (advFilter.category && (fl.category || '').toLowerCase().indexOf(advFilter.category.toLowerCase()) < 0) continue;
        if (advFilter.tag && (fl.tags || '').toLowerCase().indexOf(advFilter.tag.toLowerCase()) < 0) continue;
        var origF = (f.trashedAt ? 'Trash · ' : (f.archived ? 'Archive · ' : (f.hidden ? 'Hidden · ' : ''))) + 'Folder: ' + folderPathName(f.id);
        var hay = (fl.name || '') + ' ' + (fl.description || '') + ' ' + (fl.mimeType || '') + ' ' + (fl.category || '') + ' ' + (fl.tags || '') + ' ' + origF + ' ' + grp;
        if (!queryMatchesItem(hay, fl.assignedNumber, query)) continue;
        items.push({ kind: 'file', key: 'file:' + f.id + ':' + fl.id, folder: f, file: fl, originLabel: origF, fileGroup: grp, assignedNumber: fl.assignedNumber, createdAt: fl.addedAt || 0, updatedAt: fl.addedAt || 0, title: fl.name || '' });
      }
    }
    // 3. Inline Assets & Cover Images inside Notes / Articles / Drafts / Hidden / Archive / Trash
    for (var ni = 0; ni < state.notes.length; ni++) {
      var nt = state.notes[ni];
      if (!!nt.isPrivate !== !!priv) continue;
      if (nt.trashedAt && filter !== 'trash') continue;
      var origN = noteOriginLabel(nt);
      var assets = (nt.assets || []).slice();
      if (nt.featureImage && nt.featureImage.path) {
        var dupCov = false;
        for (var ai = 0; ai < assets.length; ai++) if (assets[ai].path === nt.featureImage.path) { dupCov = true; break; }
        if (!dupCov) assets.push(nt.featureImage);
      }
      for (var aj = 0; aj < assets.length; aj++) {
        var as = assets[aj];
        if (!as || !as.path) continue;
        var grpN = fileTypeGroup(as);
        if (typeFilter && typeFilter !== 'all' && grpN !== typeFilter) continue;
        if (advFilter.onlyAssigned && !(typeof nt.assignedNumber === 'number' && nt.assignedNumber > 0)) continue;
        if (!itemMatchesDateAdv(nt.updatedAt || nt.createdAt || 0)) continue;
        if (advFilter.category && (nt.category || '').toLowerCase().indexOf(advFilter.category.toLowerCase()) < 0) continue;
        if (advFilter.tag && (nt.tags || '').toLowerCase().indexOf(advFilter.tag.toLowerCase()) < 0) continue;
        var hayN = (as.name || 'Media') + ' ' + (as.mimeType || '') + ' ' + origN + ' ' + (nt.category || '') + ' ' + (nt.tags || '') + ' ' + grpN;
        if (!queryMatchesItem(hayN, nt.assignedNumber, query)) continue;
        items.push({ kind: 'nasset', key: 'nasset:' + nt.id + ':' + (as.id || ('cov_' + aj)), note: nt, asset: as, file: as, originLabel: origN, fileGroup: grpN, assignedNumber: nt.assignedNumber, createdAt: nt.createdAt || 0, updatedAt: nt.updatedAt || 0, title: as.name || 'Note Attachment' });
      }
    }
    sortMixedItems(items);
    return items;
  }

  function isUniversalSearchActive() {
    return universalSearch && (query.trim().length > 0 || hasActiveAdvFilter());
  }

  function isScopedSearchActive() {
    return !universalSearch && searchScope && searchScope !== 'current';
  }

  function updateOverview() {
    var priv = isPrivateActive();
    var nCount = 0, aCount = 0, dCount = 0, fCount = 0, fileCount = 0;
    var activeF = activeFilterKey(), selFolder = currentFolder(folderId);

    function tallyNote(n) {
      if (n.isDraft) dCount++;
      else if (n.kind === 'article') aCount++;
      else nCount++;
    }
    function matchStatus(item, fKey) {
      if (fKey === 'trash') return !!item.trashedAt;
      if (item.trashedAt) return false;
      if (fKey === 'archived') return !!item.archived;
      if (item.archived) return false;
      if (fKey === 'hidden') return !!item.hidden;
      if (item.hidden) return false;
      if (fKey === 'drafts') return !!item.isDraft;
      return !item.isDraft;
    }

    if (isUniversalSearchActive() || isScopedSearchActive()) {
      var resItems = isUniversalSearchActive() ? computeUniversalItems() : computeScopedItems(searchScope);
      for (var s = 0; s < resItems.length; s++) {
        var r = resItems[s];
        if (r.kind === 'folder') fCount++;
        else if (r.kind === 'file' || r.kind === 'sfile' || r.kind === 'nasset') fileCount++;
        else if (r.note) tallyNote(r.note);
      }
    } else if (selFolder) {
      fCount = 1;
      for (var fi = 0; fi < state.notes.length; fi++) {
        var fn = state.notes[fi];
        if (fn.folderId === selFolder.id && !!fn.isPrivate === priv && matchStatus(fn, filter)) tallyNote(fn);
      }
      var fatts = selFolder.attachments || [];
      for (var fa = 0; fa < fatts.length; fa++) if (!!fatts[fa].isPrivate === priv) fileCount++;
    } else if (view === 'files') {
      var flItems = computeFilesItems(fileTypeTab);
      fileCount = flItems.length;
    } else if (view === 'pinned') {
      var pItems = computePinnedSectionItems();
      for (var pi = 0; pi < pItems.length; pi++) {
        var p = pItems[pi];
        if (p.kind === 'folder') fCount++;
        else if (p.kind === 'file' || p.kind === 'sfile') fileCount++;
        else if (p.note) tallyNote(p.note);
      }
    } else if (view === 'categories' || view === 'tags') {
      var tItems = computeCategoryOrTagItems(view).items;
      for (var ti = 0; ti < tItems.length; ti++) {
        var tx = tItems[ti];
        if (tx.kind === 'folder') fCount++;
        else if (tx.kind === 'file' || tx.kind === 'sfile') fileCount++;
        else if (tx.note) tallyNote(tx.note);
      }
    } else {
      for (var ni = 0; ni < state.notes.length; ni++) {
        var n = state.notes[ni];
        if (!!n.isPrivate !== priv || !matchStatus(n, activeF)) continue;
        if (activeF === 'all' && n.pinned) continue;
        tallyNote(n);
      }
      if (activeF !== 'drafts') {
        for (var j = 0; j < state.folders.length; j++) {
          var f = state.folders[j];
          if (!!f.isPrivate !== priv || !matchStatus(f, activeF)) continue;
          fCount++;
          var atts = f.attachments || [];
          for (var ai = 0; ai < atts.length; ai++) if (!!atts[ai].isPrivate === priv) fileCount++;
        }
        var uSfs = state.files || [];
        for (var usi = 0; usi < uSfs.length; usi++) {
          if (!!uSfs[usi].isPrivate === priv && matchStatus(uSfs[usi], activeF)) fileCount++;
        }
      }
    }

    $('#statNotes').textContent = String(nCount);
    $('#statArticles').textContent = String(aCount);
    $('#statDrafts').textContent = String(dCount);
    $('#statFolders').textContent = String(fCount);
    $('#statFiles').textContent = String(fileCount);

    var labelMap = { all: t('all'), drafts: t('drafts'), hidden: t('hidden'), archived: t('archived'), trash: t('trash') };
    var titleText = t('notes');
    if (view === 'more') titleText = t('settingsTools');
    else if (view === 'categories') titleText = activeCatFilter ? ('Category: ' + activeCatFilter) : t('cats');
    else if (view === 'tags') titleText = activeTagFilter ? ('Tag: #' + activeTagFilter) : t('tagsSec');
    else if (view === 'pinned') titleText = (pinnedFilter !== 'all' ? (labelMap[pinnedFilter] + ' ') : '') + t('pinned');
    else if (view === 'files') titleText = t('files');
    else if (view === 'articles') titleText = labelMap[filter] + ' ' + t('articles');
    else if (view === 'folders') titleText = labelMap[folderFilter] + ' ' + t('folders');
    else if (selFolder) titleText = selFolder.name;
    else titleText = labelMap[filter] + ' ' + t('notes');

    if (isUniversalSearchActive()) titleText = t('global') + ' ' + t('search');
    else if (isScopedSearchActive()) titleText = t('search') + ' · ' + searchScope.toUpperCase();
    $('#greetingTitle').textContent = (priv ? (t('priv') + ' · ') : '') + titleText;
    $('#overviewEyebrow').textContent = priv ? t('privWork') : t('stdWork');
    $('#spacePillLabel').textContent = priv ? t('priv') : t('standard');
    $('#spaceSubtitle').textContent = (priv ? t('privSpace') : t('stdSpace')) + ' · ' + t('onDevice');
    $('#btnSpaceExit').classList.toggle('hidden', !priv);
    $('#overviewHint').textContent = selectMode ? (selectedCount() + ' ' + t('hintSelected')) : (isUniversalSearchActive() ? t('hintGlobal') : (universalSearch ? 'Global ready · type to search all' : t('hintLongPress')));
    var sc = selectedCount();
    $('#btnQuickActions').classList.toggle('active', sc > 0);
    $('#btnQuickActions').setAttribute('title', sc > 0 ? (t('actions') + ' (' + sc + ')') : t('actions'));
    syncFilterCounts();
  }

  function syncFilterCounts() {
    var chips = $$('#filterRow .filter-chip');
    var isF = view === 'folders', isArt = view === 'articles', isPin = view === 'pinned', isFl = view === 'files';
    var isCatSec = view === 'categories', isTagSec = view === 'tags';
    var counts = { all: 0, drafts: 0, hidden: 0, archived: 0, trash: 0 };
    var keys = ['all', 'drafts', 'hidden', 'archived', 'trash'];
    var secKeyNow = (view === 'articles' ? 'articles' : (view === 'folders' ? 'folders' : (view === 'pinned' ? 'pinned' : (view === 'files' ? 'files' : 'notes'))));

    function matchStatusCount(it, key) {
      if (key === 'trash') return !!it.trashedAt;
      if (it.trashedAt) return false;
      if (key === 'archived') return !!it.archived;
      if (it.archived) return false;
      if (key === 'hidden') return !!it.hidden;
      if (it.hidden) return false;
      if (key === 'drafts') return !!it.isDraft;
      return !it.isDraft;
    }

    for (var k = 0; k < keys.length; k++) {
      var key = keys[k];
      if ((isF || isFl || isCatSec || isTagSec) && key === 'drafts') continue;
      var secPriv = wholePrivate || !!sectionPrivate[key] || (isF && !!sectionPrivate.folders) || (isPin && !!sectionPrivate.pinned) || (isArt && key === 'all' && !!sectionPrivate.articles) || (isFl && !!sectionPrivate.files) || (isCatSec && !!sectionPrivate.categories) || (isTagSec && !!sectionPrivate.tags);
      if (isCatSec || isTagSec) {
        if (key === 'all') counts[key] = computeCategoryOrTagItems(view).groups.length;
        continue;
      }
      if (isFl) {
        var flList = state.files || [];
        for (var ufi = 0; ufi < flList.length; ufi++) {
          if (!!flList[ufi].isPrivate === secPriv && matchStatusCount(flList[ufi], key)) counts[key]++;
        }
        for (var ffi = 0; ffi < state.folders.length; ffi++) {
          var ffld = state.folders[ffi];
          var fatts2 = ffld.attachments || [];
          for (var fai = 0; fai < fatts2.length; fai++) {
            if (!!fatts2[fai].isPrivate !== secPriv) continue;
            if (key === 'trash' ? !!ffld.trashedAt : (key === 'archived' ? !!ffld.archived && !ffld.trashedAt : (key === 'hidden' ? !!ffld.hidden && !ffld.archived && !ffld.trashedAt : (key === 'all' && !ffld.trashedAt && !ffld.archived && !ffld.hidden)))) counts[key]++;
          }
        }
        if (key === 'all') {
          for (var nfi = 0; nfi < state.notes.length; nfi++) {
            var nfld = state.notes[nfi];
            if (!!nfld.isPrivate !== secPriv || nfld.trashedAt || nfld.archived || nfld.hidden) continue;
            counts[key] += (nfld.attachments || []).length;
          }
        }
        continue;
      }
      if (isPin) {
        for (var ni = 0; ni < state.notes.length; ni++) {
          var pn = state.notes[ni];
          if (!!pn.isPrivate !== secPriv || (!pn.pinned && !pn.pinnedNotif)) continue;
          if (matchStatusCount(pn, key)) counts[key]++;
        }
        for (var fi = 0; fi < state.folders.length; fi++) {
          var pf = state.folders[fi];
          if (!!pf.isPrivate === secPriv && pf.pinned && key !== 'drafts' && matchStatusCount(pf, key)) counts[key]++;
          var patts = pf.attachments || [];
          for (var pa = 0; pa < patts.length; pa++) {
            var pfl = patts[pa];
            if (!!pfl.isPrivate === secPriv && (pfl.pinned || pfl.pinnedNotif)) {
              if (key === 'trash' ? !!pf.trashedAt : (key === 'archived' ? !!pf.archived && !pf.trashedAt : (key === 'hidden' ? !!pf.hidden && !pf.archived && !pf.trashedAt : (key === 'all' && !pf.trashedAt && !pf.archived && !pf.hidden)))) counts[key]++;
            }
          }
        }
        var psfs = state.files || [];
        for (var psi = 0; psi < psfs.length; psi++) {
          if (!!psfs[psi].isPrivate === secPriv && (psfs[psi].pinned || psfs[psi].pinnedNotif) && key !== 'drafts' && matchStatusCount(psfs[psi], key)) counts[key]++;
        }
        continue;
      }
      var list = isF ? state.folders : state.notes;
      for (var i = 0; i < list.length; i++) {
        var item = list[i];
        if (!!item.isPrivate !== secPriv) continue;
        if (!isF && folderId && item.folderId !== folderId) continue;
        if (!isF && !folderId) {
          var itemIsArt = item.kind === 'article';
          if (isArt && !itemIsArt) continue;
          if (!isArt && itemIsArt) continue;
          if (key === 'all' && item.pinned && !item.trashedAt && !item.archived && !item.hidden && !item.isDraft) continue;
        }
        if (isF && item.parentId && currentFolder(item.parentId) && key === 'all') continue;
        if (matchStatusCount(item, key)) counts[key]++;
      }
      if (!isF && key !== 'drafts') {
        if (folderId) {
          var openF = currentFolder(folderId);
          for (var cfi = 0; cfi < state.folders.length; cfi++) {
            var cfld = state.folders[cfi];
            if (!!cfld.isPrivate === secPriv && cfld.parentId === folderId && matchStatusCount(cfld, key)) counts[key]++;
          }
          if (openF && key === 'all') counts[key] += (openF.attachments || []).filter(function (a) { return !!a.isPrivate === secPriv; }).length;
          for (var fsi = 0; fsi < (state.files || []).length; fsi++) {
            var sfInF = state.files[fsi];
            if (!!sfInF.isPrivate === secPriv && sfInF.folderId === folderId && matchStatusCount(sfInF, key)) counts[key]++;
          }
        } else {
          for (var rfi = 0; rfi < state.folders.length; rfi++) {
            var rf = state.folders[rfi];
            if (!!rf.isPrivate === secPriv && itemBelongsToSection(rf, secKeyNow) && !(rf.parentId && currentFolder(rf.parentId)) && matchStatusCount(rf, key)) counts[key]++;
          }
          for (var rsi = 0; rsi < (state.files || []).length; rsi++) {
            var rs = state.files[rsi];
            if (!!rs.isPrivate === secPriv && itemBelongsToSection(rs, secKeyNow) && matchStatusCount(rs, key)) counts[key]++;
          }
        }
      }
    }

    var active = activeFilterKey();
    for (var c = 0; c < chips.length; c++) {
      var chip = chips[c], ck = chip.getAttribute('data-filter');
      chip.classList.toggle('hidden', (isF || isFl || isCatSec || isTagSec) && ck === 'drafts');
      chip.classList.toggle('active', ck === active);
      chip.classList.toggle('priv-sec', !!sectionPrivate[ck] && !wholePrivate);
      var b = chip.querySelector('b');
      if (b) b.textContent = String(counts[ck] || 0);
    }

    // Also update live section counts inside bottom slide-panel menu buttons
    var nPriv = wholePrivate || !!sectionPrivate.all, aPriv = wholePrivate || !!sectionPrivate.articles;
    var pPriv = wholePrivate || !!sectionPrivate.pinned, fPriv = wholePrivate || !!sectionPrivate.folders;
    var flPriv = wholePrivate || !!sectionPrivate.files, catPriv = wholePrivate || !!sectionPrivate.categories, tagPriv = wholePrivate || !!sectionPrivate.tags;
    var sCnt = { notes: 0, articles: 0, pinned: 0, folders: 0, files: 0, categories: 0, tags: 0 };
    var catSetM = {}, tagSetM = {};
    for (var si = 0; si < state.notes.length; si++) {
      var sn = state.notes[si];
      if (!sn.trashedAt && !sn.archived && !sn.hidden && !sn.isDraft) {
        if (!!sn.isPrivate === nPriv && sn.kind !== 'article' && !sn.pinned) sCnt.notes++;
        if (!!sn.isPrivate === aPriv && sn.kind === 'article' && !sn.pinned) sCnt.articles++;
        if (!!sn.isPrivate === pPriv && (sn.pinned || sn.pinnedNotif)) sCnt.pinned++;
      }
      if (!sn.trashedAt) {
        if (!!sn.isPrivate === catPriv && sn.category) catSetM[sn.category.toLowerCase()] = true;
        if (!!sn.isPrivate === tagPriv && sn.tags) { var tgs1 = splitTags(sn.tags); for (var z1 = 0; z1 < tgs1.length; z1++) tagSetM[tgs1[z1].toLowerCase()] = true; }
      }
    }
    for (var sfi2 = 0; sfi2 < state.folders.length; sfi2++) {
      var sf2 = state.folders[sfi2];
      if (!sf2.trashedAt && !sf2.archived && !sf2.hidden) {
        if (!!sf2.isPrivate === fPriv && !(sf2.parentId && currentFolder(sf2.parentId))) sCnt.folders++;
        if (!!sf2.isPrivate === nPriv && itemBelongsToSection(sf2, 'notes') && !(sf2.parentId && currentFolder(sf2.parentId))) sCnt.notes++;
        if (!!sf2.isPrivate === aPriv && itemBelongsToSection(sf2, 'articles') && !(sf2.parentId && currentFolder(sf2.parentId))) sCnt.articles++;
        if (!!sf2.isPrivate === pPriv && sf2.pinned) sCnt.pinned++;
      }
      if (!sf2.trashedAt) {
        if (!!sf2.isPrivate === catPriv && sf2.category) catSetM[sf2.category.toLowerCase()] = true;
        if (!!sf2.isPrivate === tagPriv && sf2.tags) { var tgs2 = splitTags(sf2.tags); for (var z2 = 0; z2 < tgs2.length; z2++) tagSetM[tgs2[z2].toLowerCase()] = true; }
      }
    }
    for (var sfli = 0; sfli < (state.files || []).length; sfli++) {
      var sfl = state.files[sfli];
      if (!sfl.trashedAt && !sfl.archived && !sfl.hidden) {
        if (!!sfl.isPrivate === nPriv && itemBelongsToSection(sfl, 'notes')) sCnt.notes++;
        if (!!sfl.isPrivate === aPriv && itemBelongsToSection(sfl, 'articles')) sCnt.articles++;
        if (!!sfl.isPrivate === pPriv && (sfl.pinned || sfl.pinnedNotif)) sCnt.pinned++;
      }
      if (!sfl.trashedAt) {
        if (!!sfl.isPrivate === catPriv && sfl.category) catSetM[sfl.category.toLowerCase()] = true;
        if (!!sfl.isPrivate === tagPriv && sfl.tags) { var tgs3 = splitTags(sfl.tags); for (var z3 = 0; z3 < tgs3.length; z3++) tagSetM[tgs3[z3].toLowerCase()] = true; }
      }
    }
    sCnt.files = computeFilesItemsForSpace(flPriv, 'all').length;
    var catMetaKeys = Object.keys((state.taxMeta && state.taxMeta[catPriv ? 'priv_cat' : 'std_cat']) || {});
    for (var cm = 0; cm < catMetaKeys.length; cm++) catSetM[catMetaKeys[cm].toLowerCase()] = true;
    var tagMetaKeys = Object.keys((state.taxMeta && state.taxMeta[tagPriv ? 'priv_tag' : 'std_tag']) || {});
    for (var tm = 0; tm < tagMetaKeys.length; tm++) tagSetM[tagMetaKeys[tm].toLowerCase()] = true;
    sCnt.categories = Object.keys(catSetM).length;
    sCnt.tags = Object.keys(tagSetM).length;

    var segElMap = { segCntNotes: sCnt.notes, segCntArticles: sCnt.articles, segCntPinned: sCnt.pinned, segCntFolders: sCnt.folders, segCntFiles: sCnt.files, segCntCategories: sCnt.categories, segCntTags: sCnt.tags };
    var segKeys = Object.keys(segElMap);
    for (var sk = 0; sk < segKeys.length; sk++) {
      var sb = $('#' + segKeys[sk]);
      if (sb) sb.textContent = String(segElMap[segKeys[sk]]);
    }
  }

  // ---- Filtering, Search & Sorting ----
  function parseHmsToSec(str) {
    if (!str) return null;
    var parts = String(str).trim().split(':');
    var h = parseInt(parts[0], 10);
    if (isNaN(h) || h < 0 || h > 23) return null;
    var m = parts.length > 1 ? parseInt(parts[1], 10) : 0;
    var s = parts.length > 2 ? parseInt(parts[2], 10) : 0;
    if (isNaN(m) || m < 0 || m > 59 || isNaN(s) || s < 0 || s > 59) return null;
    return h * 3600 + m * 60 + s;
  }

  function itemMatchesDateAdv(ts) {
    if (!ts) return true;
    var p = getDatePartsInZone(ts), np = getDatePartsInZone(now());
    if (advFilter.dateMode === 'today') { if (p.year !== np.year || p.month !== np.month || p.day !== np.day) return false; }
    else if (advFilter.dateMode === 'week') { if (now() - ts > 7 * 86400000) return false; }
    else if (advFilter.dateMode === 'custom') {
      if (advFilter.customDate) {
        var iso = p.year + '-' + pad2(p.month) + '-' + pad2(p.day);
        if (iso !== advFilter.customDate) return false;
      }
      var itemSec = p.hour * 3600 + p.minute * 60 + p.second;
      var fSec = parseHmsToSec(advFilter.timeFrom), tSec = parseHmsToSec(advFilter.timeTo);
      if (fSec !== null && tSec !== null) { if (itemSec < Math.min(fSec, tSec) || itemSec > Math.max(fSec, tSec)) return false; }
      else if (fSec !== null) { if (itemSec !== fSec) return false; }
      else if (tSec !== null) { if (itemSec > tSec) return false; }
    }
    if (advFilter.timeWindow !== 'all') {
      var hr = p.hour;
      if (advFilter.timeWindow === 'morning' && (hr < 6 || hr >= 12)) return false;
      if (advFilter.timeWindow === 'afternoon' && (hr < 12 || hr >= 18)) return false;
      if (advFilter.timeWindow === 'evening' && (hr >= 6 && hr < 18)) return false;
    }
    return true;
  }

  function noteMatchesAdv(note) {
    if (advFilter.category && (note.category || '').toLowerCase().indexOf(advFilter.category.toLowerCase()) < 0) return false;
    if (advFilter.tag && (note.tags || '').toLowerCase().indexOf(advFilter.tag.toLowerCase()) < 0) return false;
    if (advFilter.onlyAssigned && !(typeof note.assignedNumber === 'number' && note.assignedNumber > 0)) return false;
    return itemMatchesDateAdv(note.createdAt || note.updatedAt || 0);
  }

  function queryMatchesItem(hayBase, assignedNum, qRaw) {
    if (!qRaw) return true;
    var ql = qRaw.toLowerCase().trim();
    var numStr = (typeof assignedNum === 'number' && assignedNum > 0) ? String(assignedNum) : '';
    if (ql.charAt(0) === '#' && ql.length > 1) {
      var target = ql.slice(1);
      return numStr === target || ('#' + numStr).indexOf(ql) >= 0 || hayBase.toLowerCase().indexOf(ql) >= 0;
    }
    var hay = (hayBase + ' #' + numStr + ' ' + numStr).toLowerCase();
    return hay.indexOf(ql) >= 0;
  }

  function comparePinnedOrder(a, b) {
    var oa = typeof a.pinOrder === 'number' ? a.pinOrder : 999999;
    var ob = typeof b.pinOrder === 'number' ? b.pinOrder : 999999;
    if (oa !== ob) return oa - ob;
    return (b.createdAt || b.updatedAt || 0) - (a.createdAt || a.updatedAt || 0);
  }

  function sortMixedItems(items) {
    var sortMode = state.prefs.sort || 'recent';
    function itemKindOrder(x) {
      if (!x) return 3;
      if (x.kind === 'folder') return 0;
      if (x.kind === 'note') return 1;
      return 2;
    }
    items.sort(function (a, b) {
      if (sortMode === 'alpha') return (a.title || '').localeCompare(b.title || '');
      if (sortMode === 'alpha_desc') return (b.title || '').localeCompare(a.title || '');
      if (sortMode === 'created') return (a.createdAt || 0) - (b.createdAt || 0);
      if (sortMode === 'count_desc') {
        var cda = (typeof a.assignedNumber === 'number' && a.assignedNumber > 0) ? a.assignedNumber : -1;
        var cdb = (typeof b.assignedNumber === 'number' && b.assignedNumber > 0) ? b.assignedNumber : -1;
        if (cda !== cdb) return cdb - cda;
      }
      if (sortMode === 'count_asc') {
        var caa = (typeof a.assignedNumber === 'number' && a.assignedNumber > 0) ? a.assignedNumber : 9999999;
        var cbb = (typeof b.assignedNumber === 'number' && b.assignedNumber > 0) ? b.assignedNumber : 9999999;
        if (caa !== cbb) return caa - cbb;
      }
      var ka = itemKindOrder(a), kb = itemKindOrder(b);
      if (ka !== kb) return ka - kb;
      if (sortMode === 'recent') {
        var ca = (typeof a.assignedNumber === 'number' && a.assignedNumber > 0) ? a.assignedNumber : 9999999;
        var cb = (typeof b.assignedNumber === 'number' && b.assignedNumber > 0) ? b.assignedNumber : 9999999;
        if (ca !== cb) return ca - cb;
      }
      return (b.createdAt || b.updatedAt || 0) - (a.createdAt || a.updatedAt || 0);
    });
  }

  function computeUniversalItems() {
    var priv = isPrivateActive(), items = [];
    for (var i = 0; i < state.notes.length; i++) {
      var n = state.notes[i];
      if (!!n.isPrivate !== priv) continue;
      if (!noteMatchesAdv(n)) continue;
      var nf = currentFolder(n.folderId);
      var hay = (n.title || '') + ' ' + (n.description || '') + ' ' + plainText(n.content) + ' ' + (n.category || '') + ' ' + (n.tags || '') + ' ' + (nf ? nf.name : '');
      if (!queryMatchesItem(hay, n.assignedNumber, query)) continue;
      items.push({ kind: 'note', key: 'note:' + n.id, note: n, assignedNumber: n.assignedNumber, createdAt: n.createdAt || 0, updatedAt: n.updatedAt || 0, title: n.title || '' });
    }
    for (var j = 0; j < state.folders.length; j++) {
      var f = state.folders[j];
      if (!!f.isPrivate !== priv) continue;
      if (itemMatchesDateAdv(f.createdAt || f.updatedAt || 0) && queryMatchesItem((f.name || '') + ' ' + (f.description || '') + ' ' + (f.category || '') + ' ' + (f.tags || ''), f.assignedNumber, query)) {
        if (!advFilter.onlyAssigned || (typeof f.assignedNumber === 'number' && f.assignedNumber > 0)) {
          items.push({ kind: 'folder', key: 'folder:' + f.id, folder: f, assignedNumber: f.assignedNumber, createdAt: f.createdAt || 0, updatedAt: f.updatedAt || 0, title: f.name || '' });
        }
      }
      var atts = f.attachments || [];
      for (var a = 0; a < atts.length; a++) {
        var fl = atts[a];
        if (!!fl.isPrivate !== priv) continue;
        if (itemMatchesDateAdv(fl.addedAt || 0) && queryMatchesItem((fl.name || '') + ' ' + (fl.description || '') + ' ' + (fl.mimeType || '') + ' ' + (fl.category || '') + ' ' + (fl.tags || ''), fl.assignedNumber, query)) {
          if (!advFilter.onlyAssigned || (typeof fl.assignedNumber === 'number' && fl.assignedNumber > 0)) {
            items.push({ kind: 'file', key: 'file:' + f.id + ':' + fl.id, folder: f, file: fl, assignedNumber: fl.assignedNumber, createdAt: fl.addedAt || 0, updatedAt: fl.addedAt || 0, title: fl.name || '' });
          }
        }
      }
    }
    var sfs = state.files || [];
    for (var sfi = 0; sfi < sfs.length; sfi++) {
      var sfl = sfs[sfi];
      if (!!sfl.isPrivate !== priv) continue;
      if (itemMatchesDateAdv(sfl.createdAt || 0) && queryMatchesItem((sfl.name || '') + ' ' + (sfl.description || '') + ' ' + (sfl.mimeType || '') + ' ' + (sfl.category || '') + ' ' + (sfl.tags || '') + ' ' + sectionOriginName(sfl.originSection || 'files'), sfl.assignedNumber, query)) {
        if (!advFilter.onlyAssigned || (typeof sfl.assignedNumber === 'number' && sfl.assignedNumber > 0)) {
          items.push({ kind: 'sfile', key: 'sfile:' + sfl.id, sfile: sfl, file: sfl, originLabel: sectionOriginName(sfl.originSection || 'files'), assignedNumber: sfl.assignedNumber, createdAt: sfl.createdAt || 0, updatedAt: sfl.updatedAt || sfl.createdAt || 0, title: sfl.name || '' });
        }
      }
    }
    sortMixedItems(items);
    return items;
  }

  function computeScopedItems(scope) {
    var priv = isPrivateActive(), items = [], sc = scope || 'notes';
    if (sc === 'folders') {
      for (var fi = 0; fi < state.folders.length; fi++) {
        var f = state.folders[fi];
        if (!!f.isPrivate !== priv || f.trashedAt || f.archived || f.hidden) continue;
        if (advFilter.onlyAssigned && !(typeof f.assignedNumber === 'number' && f.assignedNumber > 0)) continue;
        if (!itemMatchesDateAdv(f.createdAt || 0)) continue;
        if (!queryMatchesItem((f.name || '') + ' ' + (f.description || '') + ' ' + (f.category || '') + ' ' + (f.tags || ''), f.assignedNumber, query)) continue;
        items.push({ kind: 'folder', key: 'folder:' + f.id, folder: f, assignedNumber: f.assignedNumber, createdAt: f.createdAt || 0, updatedAt: f.updatedAt || 0, title: f.name || '' });
      }
      sortMixedItems(items);
      return items;
    }
    if (sc === 'files') return computeFilesItems('all');
    if (sc === 'categories') return computeCategoryOrTagItems('categories').items;
    if (sc === 'tags') return computeCategoryOrTagItems('tags').items;
    if (sc === 'pinned') return computePinnedSectionItems();
    for (var ni = 0; ni < state.notes.length; ni++) {
      var n = state.notes[ni];
      if (!!n.isPrivate !== priv) continue;
      if (sc === 'trash') { if (!n.trashedAt) continue; }
      else {
        if (n.trashedAt) continue;
        if (sc === 'archived' && !n.archived) continue;
        else if (sc === 'hidden' && (!n.hidden || n.archived)) continue;
        else if (sc === 'drafts' && (!n.isDraft || n.hidden || n.archived)) continue;
        else if (sc === 'articles' && (n.kind !== 'article' || n.isDraft || n.hidden || n.archived)) continue;
        else if (sc === 'notes' && (n.kind === 'article' || n.isDraft || n.hidden || n.archived)) continue;
      }
      if (!noteMatchesAdv(n)) continue;
      var nf = currentFolder(n.folderId);
      var hay = (n.title || '') + ' ' + (n.description || '') + ' ' + plainText(n.content) + ' ' + (n.category || '') + ' ' + (n.tags || '') + ' ' + (nf ? nf.name : '');
      if (!queryMatchesItem(hay, n.assignedNumber, query)) continue;
      items.push({ kind: 'note', key: 'note:' + n.id, note: n, assignedNumber: n.assignedNumber, updatedAt: n.updatedAt || n.createdAt || 0, createdAt: n.createdAt || 0, title: n.title || '' });
    }
    if (sc === 'hidden' || sc === 'archived' || sc === 'trash') {
      for (var fj = 0; fj < state.folders.length; fj++) {
        var fd = state.folders[fj];
        if (!!fd.isPrivate !== priv) continue;
        if (sc === 'trash' && !fd.trashedAt) continue;
        if (sc === 'archived' && (fd.trashedAt || !fd.archived)) continue;
        if (sc === 'hidden' && (fd.trashedAt || fd.archived || !fd.hidden)) continue;
        if (!itemMatchesDateAdv(fd.createdAt || 0)) continue;
        if (!queryMatchesItem((fd.name || '') + ' ' + (fd.description || '') + ' ' + (fd.category || '') + ' ' + (fd.tags || ''), fd.assignedNumber, query)) continue;
        items.push({ kind: 'folder', key: 'folder:' + fd.id, folder: fd, assignedNumber: fd.assignedNumber, createdAt: fd.createdAt || 0, updatedAt: fd.updatedAt || 0, title: fd.name || '' });
      }
    }
    sortMixedItems(items);
    return items;
  }

  function activeSecTaxKey() {
    if (folderId) return 'folder_' + folderId;
    var fKey = (view === 'folders') ? folderFilter : ((view === 'pinned') ? pinnedFilter : filter);
    if (fKey === 'archived') return 'archived';
    if (fKey === 'trash') return 'trash';
    if (view === 'articles' || view === 'folders' || view === 'files' || view === 'pinned' || view === 'notes') return view;
    return 'notes';
  }

  function getSecTaxFilter(scKey) {
    if (!secTaxFilterState[scKey]) secTaxFilterState[scKey] = { cat: '', catQ: '', tag: '', tagQ: '' };
    return secTaxFilterState[scKey];
  }

  function ensureSecTaxStore() {
    if (!state.sectionTaxMeta || typeof state.sectionTaxMeta !== 'object') state.sectionTaxMeta = {};
    return state.sectionTaxMeta;
  }

  function secTaxBucketKey(scKey, mode, priv) {
    return String(scKey || 'notes') + '_' + (priv ? 'priv_' : 'std_') + (mode === 'categories' ? 'cat' : 'tag');
  }

  function getSecTaxMetaObj(scKey, mode, name, priv) {
    var st = ensureSecTaxStore(), bk = secTaxBucketKey(scKey, mode, priv);
    if (!st[bk]) st[bk] = {};
    var lk = String(name || '').trim().toLowerCase();
    if (!lk) return null;
    if (!st[bk][lk]) st[bk][lk] = { name: String(name).trim(), assignedNumber: null, updatedAt: now() };
    else if (!st[bk][lk].name) st[bk][lk].name = String(name).trim();
    return st[bk][lk];
  }

  function collectSecTaxCounts(scKey, itemsList, mode, priv) {
    var counts = {}, st = ensureSecTaxStore(), bk = secTaxBucketKey(scKey, mode, priv);
    var bkt = st[bk] || {};
    Object.keys(bkt).forEach(function (k) { if (bkt[k] && bkt[k].name) counts[bkt[k].name] = 0; });
    for (var i = 0; i < (itemsList || []).length; i++) {
      var it = itemsList[i];
      var obj = it.note || it.folder || it.file || it.sfile || it;
      if (!obj) continue;
      if (mode === 'categories') {
        var c = String(obj.category || '').trim();
        if (c) counts[c] = (counts[c] || 0) + 1;
      } else {
        var pts = splitTags(obj.tags || '');
        for (var p = 0; p < pts.length; p++) counts[pts[p]] = (counts[pts[p]] || 0) + 1;
      }
    }
    return counts;
  }

  function ensureSecTaxNumbers(scKey, mode, taxMap, priv) {
    var objs = [], keys = Object.keys(taxMap || {});
    for (var i = 0; i < keys.length; i++) {
      var o = getSecTaxMetaObj(scKey, mode, keys[i], priv);
      if (o) objs.push(o);
    }
    var used = {}, nextF = 1;
    objs.sort(function (a, b) {
      var na = (typeof a.assignedNumber === 'number' && a.assignedNumber > 0) ? a.assignedNumber : 999999;
      var nb = (typeof b.assignedNumber === 'number' && b.assignedNumber > 0) ? b.assignedNumber : 999999;
      if (na !== nb) return na - nb;
      return (a.name || '').localeCompare(b.name || '');
    });
    for (var j = 0; j < objs.length; j++) {
      var num = objs[j].assignedNumber;
      if (typeof num === 'number' && num > 0 && !used[num]) used[num] = true;
      else objs[j].assignedNumber = null;
    }
    for (var k = 0; k < objs.length; k++) {
      if (!(typeof objs[k].assignedNumber === 'number' && objs[k].assignedNumber > 0)) {
        while (used[nextF]) nextF++;
        objs[k].assignedNumber = nextF;
        used[nextF] = true;
      }
    }
    objs.sort(function (a, b) { return (a.assignedNumber || 999999) - (b.assignedNumber || 999999); });
    return objs;
  }

  function itemMatchesSectionTax(item, scKey) {
    var obj = (item && (item.note || item.folder || item.file || item.sfile)) || item;
    if (!obj) return true;
    var flt = getSecTaxFilter(scKey);
    if (flt.cat && String(obj.category || '').trim().toLowerCase() !== flt.cat.toLowerCase()) return false;
    if (flt.tag) {
      var pts = splitTags(obj.tags || '').map(function (x) { return x.toLowerCase(); });
      if (pts.indexOf(flt.tag.toLowerCase()) < 0) return false;
    }
    return true;
  }

  function buildSecTaxOptsHtml(mode, objs, counts, totalLen, qText) {
    var isCat = mode === 'categories', ql = String(qText || '').trim().toLowerCase();
    var h = '<option value="">All ' + (isCat ? 'Categories' : 'Tags') + ' (' + objs.length + ' · ' + totalLen + ')</option>';
    for (var i = 0; i < objs.length; i++) {
      var o = objs[i], lbl = '#' + o.assignedNumber + ' · ' + (isCat ? '' : '#') + o.name + ' (' + (counts[o.name] || 0) + ')';
      if (ql && lbl.toLowerCase().indexOf(ql) < 0) continue;
      h += '<option value="' + esc(o.name) + '">' + esc(lbl) + '</option>';
    }
    return h;
  }

  function renderSectionTaxBlocksHtml(scKey, rawItems, priv) {
    var flt = getSecTaxFilter(scKey);
    var catCounts = collectSecTaxCounts(scKey, rawItems, 'categories', priv);
    var tagCounts = collectSecTaxCounts(scKey, rawItems, 'tags', priv);
    var catObjs = ensureSecTaxNumbers(scKey, 'categories', catCounts, priv);
    var tagObjs = ensureSecTaxNumbers(scKey, 'tags', tagCounts, priv);
    if (flt.cat) {
      var cFound = false;
      for (var ci = 0; ci < catObjs.length; ci++) if (catObjs[ci].name.toLowerCase() === flt.cat.toLowerCase()) { cFound = true; break; }
      if (!cFound) flt.cat = '';
    }
    if (flt.tag) {
      var tFound = false;
      for (var ti = 0; ti < tagObjs.length; ti++) if (tagObjs[ti].name.toLowerCase() === flt.tag.toLowerCase()) { tFound = true; break; }
      if (!tFound) flt.tag = '';
    }

    function mkBox(mode, objs, counts, activeVal, qVal) {
      var isCat = mode === 'categories', pfx = isCat ? 'Cat' : 'Tag', lbl = isCat ? 'Category' : 'Tag';
      var pills = '<button type="button" class="subsec-chip' + (!activeVal ? ' active' : '') + '" data-sectax-' + mode + '="">All</button>';
      for (var i = 0; i < objs.length; i++) {
        var o = objs[i], on = activeVal && o.name.toLowerCase() === activeVal.toLowerCase();
        pills += '<button type="button" class="subsec-chip' + (on ? ' active' : '') + '" data-sectax-' + mode + '="' + esc(o.name) + '"><b>#' + o.assignedNumber + '</b> ' + (isCat ? '' : '#') + esc(o.name) + ' (' + (counts[o.name] || 0) + ')</button>';
      }
      return '<div class="sec-tax-box">' +
        '<div class="sec-tax-head">' +
          '<span class="sec-tax-title">' + (isCat ? 'Section Categories' : 'Section Tags') + ' <span class="sec-tax-cnt">(' + objs.length + ')</span></span>' +
          '<div style="display:flex;gap:5px;align-items:center">' +
            '<button type="button" class="subsec-chip add-chip" id="secAdd' + pfx + 'Btn" title="Add ' + lbl + '">+ ' + lbl + '</button>' +
            '<button type="button" class="subsec-chip reorder-chip' + (activeDialogTriggerId === ('secReorder' + pfx + 'Btn') ? ' active' : '') + '" id="secReorder' + pfx + 'Btn" title="Reorder ' + (isCat ? 'Categories' : 'Tags') + '">&#8645;</button>' +
          '</div>' +
        '</div>' +
        '<div class="sec-tax-controls">' +
          '<input class="dialog-input" id="sec' + pfx + 'SearchInp" placeholder="Search ' + lbl.toLowerCase() + '..." value="' + esc(qVal || '') + '" autocomplete="off">' +
          '<select class="tax-select" id="sec' + pfx + 'Sel">' + buildSecTaxOptsHtml(mode, objs, counts, rawItems.length, qVal) + '</select>' +
        '</div>' +
        '<div class="sec-tax-pills">' + pills + '</div>' +
      '</div>';
    }

    return '<div class="sec-tax-stack">' +
      mkBox('categories', catObjs, catCounts, flt.cat, flt.catQ) +
      mkBox('tags', tagObjs, tagCounts, flt.tag, flt.tagQ) +
    '</div>';
  }

  function wireSectionTaxBlocks(scKey, priv, rawItems) {
    var flt = getSecTaxFilter(scKey);
    var catCounts = collectSecTaxCounts(scKey, rawItems, 'categories', priv);
    var tagCounts = collectSecTaxCounts(scKey, rawItems, 'tags', priv);
    var catObjs = ensureSecTaxNumbers(scKey, 'categories', catCounts, priv);
    var tagObjs = ensureSecTaxNumbers(scKey, 'tags', tagCounts, priv);

    if ($('#secCatSel')) { $('#secCatSel').value = flt.cat || ''; $('#secCatSel').onchange = function () { flt.cat = this.value || ''; if (folderId) folderCatFilter = flt.cat; if (view === 'more') { view = 'notes'; filter = 'all'; folderId = null; } render(); }; }
    if ($('#secTagSel')) { $('#secTagSel').value = flt.tag || ''; $('#secTagSel').onchange = function () { flt.tag = this.value || ''; if (folderId) folderTagFilter = flt.tag; if (view === 'more') { view = 'notes'; filter = 'all'; folderId = null; } render(); }; }
    if ($('#secCatSearchInp')) $('#secCatSearchInp').oninput = function () {
      flt.catQ = this.value || '';
      if ($('#secCatSel')) { $('#secCatSel').innerHTML = buildSecTaxOptsHtml('categories', catObjs, catCounts, rawItems.length, flt.catQ); $('#secCatSel').value = flt.cat || ''; }
    };
    if ($('#secTagSearchInp')) $('#secTagSearchInp').oninput = function () {
      flt.tagQ = this.value || '';
      if ($('#secTagSel')) { $('#secTagSel').innerHTML = buildSecTaxOptsHtml('tags', tagObjs, tagCounts, rawItems.length, flt.tagQ); $('#secTagSel').value = flt.tag || ''; }
    };
    var cPicks = $$('[data-sectax-categories]');
    for (var cp = 0; cp < cPicks.length; cp++) cPicks[cp].onclick = function () { flt.cat = this.getAttribute('data-sectax-categories') || ''; if (folderId) folderCatFilter = flt.cat; if (view === 'more') { view = 'notes'; filter = 'all'; folderId = null; } render(); };
    var tPicks = $$('[data-sectax-tags]');
    for (var tp = 0; tp < tPicks.length; tp++) tPicks[tp].onclick = function () { flt.tag = this.getAttribute('data-sectax-tags') || ''; if (folderId) folderTagFilter = flt.tag; if (view === 'more') { view = 'notes'; filter = 'all'; folderId = null; } render(); };
    if ($('#secAddCatBtn')) $('#secAddCatBtn').onclick = function () { activeDialogTriggerId = this.id; openCreateSecTaxDialog(scKey, 'categories', priv); };
    if ($('#secAddTagBtn')) $('#secAddTagBtn').onclick = function () { activeDialogTriggerId = this.id; openCreateSecTaxDialog(scKey, 'tags', priv); };
    if ($('#secReorderCatBtn')) $('#secReorderCatBtn').onclick = function () { activeDialogTriggerId = this.id; this.classList.add('active'); openReorderSecTaxDialog(scKey, 'categories', priv, rawItems); };
    if ($('#secReorderTagBtn')) $('#secReorderTagBtn').onclick = function () { activeDialogTriggerId = this.id; this.classList.add('active'); openReorderSecTaxDialog(scKey, 'tags', priv, rawItems); };
  }

  function openCreateSecTaxDialog(scKey, mode, priv, onDone) {
    var isCat = mode === 'categories', lbl = isCat ? 'Category' : 'Tag';
    showDialog({
      dialogId: 'create-sectax:' + scKey + ':' + mode,
      icon: isCat ? '&#9635;' : '#', eyebrow: 'SECTION ' + lbl.toUpperCase() + ' (INDEPENDENT)', title: 'New Section ' + lbl,
      body: '<p class="dialog-copy">Scoped strictly to this section — will NOT appear in global ' + (isCat ? 'Categories' : 'Tags') + ' section.</p>' +
            '<input class="dialog-input" id="newSecTaxInp" maxlength="40" placeholder="' + lbl + ' name">',
      actions: [{ label: 'Cancel', onClick: function () { closeDialog(); if (onDone) onDone(); } }, { label: 'Create', primary: true, onClick: function () {
        var name = ($('#newSecTaxInp').value || '').trim();
        if (!name) { showToast('Enter a ' + lbl.toLowerCase() + ' name.'); return; }
        var obj = getSecTaxMetaObj(scKey, mode, name, priv);
        if (obj && !obj.assignedNumber) {
          var st = ensureSecTaxStore()[secTaxBucketKey(scKey, mode, priv)] || {};
          obj.assignedNumber = Object.keys(st).length;
        }
        var flt = getSecTaxFilter(scKey);
        if (isCat) { flt.cat = name; if (folderId) folderCatFilter = name; }
        else { flt.tag = name; if (folderId) folderTagFilter = name; }
        closeDialog();
        persist(lbl + ' "' + name + '" added to this section.');
        if (onDone) onDone();
      } }]
    });
    setTimeout(function () { if ($('#newSecTaxInp')) $('#newSecTaxInp').focus(); }, 60);
  }

  function openReorderSecTaxDialog(scKey, mode, priv, rawItems, onDone) {
    var isCat = mode === 'categories';
    var counts = collectSecTaxCounts(scKey, rawItems, mode, priv);
    var objs = ensureSecTaxNumbers(scKey, mode, counts, priv).slice();
    var sortKey = 'sectax:' + scKey + ':' + mode, sortDir = reorderSortDir[sortKey] || 'asc';
    objs.sort(function (a, b) {
      return sortDir === 'desc' ? ((b.assignedNumber || 0) - (a.assignedNumber || 0)) : ((a.assignedNumber || 0) - (b.assignedNumber || 0));
    });
    var rows = '';
    for (var k = 0; k < objs.length; k++) {
      var o = objs[k], lk = (o.name || '').toLowerCase(), pickedCls = swapPickedId === lk ? ' swap-picked' : '';
      rows += '<div class="swap-row' + pickedCls + '" data-stswap-pick="' + esc(lk) + '" data-rsearch="' + esc('#' + o.assignedNumber + ' ' + o.name) + '">' +
        '<div class="swap-row-main"><span class="drag-grip" data-drag-grip="1" title="Drag to reorder">&#8942;&#8942;</span><span class="swap-rank">#' + o.assignedNumber + '</span>' +
        '<input type="number" min="1" class="reorder-pos-inp" data-rpos-key="' + esc(lk) + '" value="' + o.assignedNumber + '" title="Enter position">' +
        '<span class="swap-title">' + (isCat ? '' : '#') + esc(o.name) + ' (' + (counts[o.name] || 0) + ')</span></div>' +
        '<div class="swap-btns"><button type="button" data-stswap-up="' + esc(lk) + '">&#9650;</button><button type="button" data-stswap-dn="' + esc(lk) + '">&#9660;</button></div></div>';
    }
    showDialog({
      dialogId: 'reorder-sectax:' + scKey + ':' + mode,
      reopen: function () { openReorderSecTaxDialog(scKey, mode, priv, rawItems, onDone); },
      icon: '&#8645;', eyebrow: 'SECTION REORDER', title: 'Reorder ' + (isCat ? 'Categories' : 'Tags'),
      body: buildReorderToolbarHtml('stx', sortDir) +
            '<div class="trash-folder-list" id="secTaxReorderList">' + (rows || '<p class="dialog-copy">Nothing to reorder.</p>') + '</div>',
      actions: [{ label: 'Done', primary: true, onClick: function () { swapPickedId = null; closeDialog(); persist('Order updated.'); if (onDone) onDone(); } }]
    });
    function swp(aK, bK) {
      var a = null, b = null;
      for (var i = 0; i < objs.length; i++) { var l = (objs[i].name || '').toLowerCase(); if (l === aK) a = objs[i]; if (l === bK) b = objs[i]; }
      if (!a || !b) return;
      var tmp = a.assignedNumber; a.assignedNumber = b.assignedNumber; b.assignedNumber = tmp;
    }
    wireDragReorder('#secTaxReorderList', '[data-stswap-pick]', function (fIdx, tIdx) {
      var mv = objs.splice(fIdx, 1)[0]; objs.splice(tIdx, 0, mv);
      for (var n = 0; n < objs.length; n++) objs[n].assignedNumber = n + 1;
      reorderSortDir[sortKey] = 'asc'; swapPickedId = null; openReorderSecTaxDialog(scKey, mode, priv, rawItems, onDone);
    });
    wireReorderToolbar('stx', '#secTaxReorderList', '[data-stswap-pick]', function (dir) {
      reorderSortDir[sortKey] = dir; openReorderSecTaxDialog(scKey, mode, priv, rawItems, onDone);
    }, function (lk, targetPos) {
      var obj = null; for (var i = 0; i < objs.length; i++) if ((objs[i].name || '').toLowerCase() === lk) { obj = objs[i]; break; }
      if (obj) {
        var desired = Math.max(1, targetPos || 1), oldNum = obj.assignedNumber, holder = null;
        for (var j = 0; j < objs.length; j++) if (objs[j] !== obj && objs[j].assignedNumber === desired) { holder = objs[j]; break; }
        obj.assignedNumber = desired;
        if (holder) holder.assignedNumber = (typeof oldNum === 'number' && oldNum > 0 && oldNum !== desired) ? oldNum : (objs.length + 1);
        reorderSortDir[sortKey] = 'asc'; playUiSound('reorder');
      }
      openReorderSecTaxDialog(scKey, mode, priv, rawItems, onDone);
    });
    var picks = $$('[data-stswap-pick]'); for (var p = 0; p < picks.length; p++) picks[p].onclick = function (e) {
      if (e.target.tagName === 'BUTTON' || e.target.tagName === 'INPUT') return;
      var k = this.getAttribute('data-stswap-pick');
      swapPickedId = (!swapPickedId ? k : (swapPickedId === k ? null : (swp(swapPickedId, k), null)));
      openReorderSecTaxDialog(scKey, mode, priv, rawItems, onDone);
    };
    var ups = $$('[data-stswap-up]'); for (var u = 0; u < ups.length; u++) ups[u].onclick = function (e) {
      e.stopPropagation(); var k = this.getAttribute('data-stswap-up');
      for (var i = 1; i < objs.length; i++) if ((objs[i].name || '').toLowerCase() === k) { swp(k, (objs[i - 1].name || '').toLowerCase()); break; }
      openReorderSecTaxDialog(scKey, mode, priv, rawItems, onDone);
    };
    var dns = $$('[data-stswap-dn]'); for (var d = 0; d < dns.length; d++) dns[d].onclick = function (e) {
      e.stopPropagation(); var k = this.getAttribute('data-stswap-dn');
      for (var i = 0; i < objs.length - 1; i++) if ((objs[i].name || '').toLowerCase() === k) { swp(k, (objs[i + 1].name || '').toLowerCase()); break; }
      openReorderSecTaxDialog(scKey, mode, priv, rawItems, onDone);
    };
  }

  function ensureTaxMetaStore() {
    if (!state.taxMeta) state.taxMeta = {};
    var ks = ['std_cat', 'priv_cat', 'std_tag', 'priv_tag'];
    for (var i = 0; i < ks.length; i++) if (!state.taxMeta[ks[i]]) state.taxMeta[ks[i]] = {};
    return state.taxMeta;
  }

  function taxMetaBucket(mode, priv) {
    return (priv ? 'priv_' : 'std_') + (mode === 'categories' ? 'cat' : 'tag');
  }

  function getTaxMetaObj(mode, name, priv) {
    var tm = ensureTaxMetaStore(), bkt = tm[taxMetaBucket(mode, priv)];
    var lk = String(name || '').trim().toLowerCase();
    if (!lk) return null;
    if (!bkt[lk]) bkt[lk] = { name: String(name).trim(), pinned: false, pinnedNotif: false, notifSticky: true, pinOrder: 999, assignedNumber: null, updatedAt: now() };
    else if (!bkt[lk].name) bkt[lk].name = String(name).trim();
    return bkt[lk];
  }

  function ensureTaxNumbers(mode, taxonomyMap, priv) {
    var objs = [], keys = Object.keys(taxonomyMap || {});
    for (var i = 0; i < keys.length; i++) {
      var o = getTaxMetaObj(mode, keys[i], priv);
      if (o) objs.push(o);
    }
    var used = {}, nextF = 1;
    objs.sort(function (a, b) {
      var na = (typeof a.assignedNumber === 'number' && a.assignedNumber > 0) ? a.assignedNumber : 999999;
      var nb = (typeof b.assignedNumber === 'number' && b.assignedNumber > 0) ? b.assignedNumber : 999999;
      if (na !== nb) return na - nb;
      return (a.name || '').localeCompare(b.name || '');
    });
    for (var j = 0; j < objs.length; j++) {
      var num = objs[j].assignedNumber;
      if (typeof num === 'number' && num > 0 && !used[num]) used[num] = true;
      else objs[j].assignedNumber = null;
    }
    for (var k = 0; k < objs.length; k++) {
      if (!(typeof objs[k].assignedNumber === 'number' && objs[k].assignedNumber > 0)) {
        while (used[nextF]) nextF++;
        objs[k].assignedNumber = nextF;
        used[nextF] = true;
      }
    }
    objs.sort(function (a, b) { return (a.assignedNumber || 999999) - (b.assignedNumber || 999999); });
    return objs;
  }

  function swapTaxNumber(mode, priv, metaObj, targetNum) {
    var res = computeCategoryOrTagItems(mode);
    var objs = ensureTaxNumbers(mode, res.taxonomy, priv);
    var desired = (typeof targetNum === 'number' && targetNum > 0) ? targetNum : 1;
    var oldNum = metaObj.assignedNumber, holder = null;
    for (var i = 0; i < objs.length; i++) {
      if (objs[i] !== metaObj && objs[i].assignedNumber === desired) { holder = objs[i]; break; }
    }
    metaObj.assignedNumber = desired;
    if (holder) holder.assignedNumber = (typeof oldNum === 'number' && oldNum > 0 && oldNum !== desired) ? oldNum : (objs.length + 1);
    metaObj.updatedAt = now();
    return holder;
  }

  function computeCategoryOrTagItems(mode) {
    var priv = isPrivateActive(), items = [], mapCounts = {};
    function recordTax(raw) {
      if (!raw) return [];
      var list = mode === 'categories' ? [raw.trim()] : raw.split(','), out = [];
      for (var x = 0; x < list.length; x++) {
        var s = list[x].trim();
        if (s) { out.push(s); mapCounts[s] = (mapCounts[s] || 0) + 1; }
      }
      return out;
    }
    function matchesSelected(arr) {
      var sel = mode === 'categories' ? activeCatFilter : activeTagFilter;
      if (!sel) return arr.length > 0;
      for (var x = 0; x < arr.length; x++) if (arr[x].toLowerCase() === sel.toLowerCase()) return true;
      return false;
    }

    for (var i = 0; i < state.notes.length; i++) {
      var n = state.notes[i];
      if (!!n.isPrivate !== priv || n.trashedAt) continue;
      var vals = recordTax(mode === 'categories' ? n.category : n.tags);
      if (!matchesSelected(vals)) continue;
      if (!itemMatchesSubsection(n, mode)) continue;
      if (!queryMatchesItem((n.title || '') + ' ' + plainText(n.content) + ' ' + (n.category || '') + ' ' + (n.tags || ''), n.assignedNumber, query)) continue;
      items.push({ kind: 'note', key: 'note:' + n.id, note: n, assignedNumber: n.assignedNumber, createdAt: n.createdAt || 0, updatedAt: n.updatedAt || 0, title: n.title || '' });
    }
    for (var j = 0; j < state.folders.length; j++) {
      var f = state.folders[j];
      if (!!f.isPrivate === priv && !f.trashedAt) {
        var fvals = recordTax(mode === 'categories' ? f.category : f.tags);
        if (matchesSelected(fvals) && itemMatchesSubsection(f, mode) && queryMatchesItem((f.name || '') + ' ' + (f.description || ''), f.assignedNumber, query)) {
          items.push({ kind: 'folder', key: 'folder:' + f.id, folder: f, assignedNumber: f.assignedNumber, createdAt: f.createdAt || 0, updatedAt: f.updatedAt || 0, title: f.name || '' });
        }
      }
      var atts = f.attachments || [];
      for (var a = 0; a < atts.length; a++) {
        var fl = atts[a];
        if (!!fl.isPrivate !== priv) continue;
        var flVals = recordTax(mode === 'categories' ? fl.category : fl.tags);
        if (matchesSelected(flVals) && itemMatchesSubsection(f, mode) && queryMatchesItem(fl.name || '', fl.assignedNumber, query)) {
          items.push({ kind: 'file', key: 'file:' + f.id + ':' + fl.id, folder: f, file: fl, assignedNumber: fl.assignedNumber, createdAt: fl.addedAt || 0, updatedAt: fl.addedAt || 0, title: fl.name || '' });
        }
      }
    }
    var taxSfs = state.files || [];
    for (var tsi = 0; tsi < taxSfs.length; tsi++) {
      var tsf = taxSfs[tsi];
      if (!!tsf.isPrivate !== priv || tsf.trashedAt) continue;
      var sfVals = recordTax(mode === 'categories' ? tsf.category : tsf.tags);
      if (matchesSelected(sfVals) && itemMatchesSubsection(tsf, mode) && queryMatchesItem((tsf.name || '') + ' ' + (tsf.description || '') + ' ' + (tsf.category || '') + ' ' + (tsf.tags || ''), tsf.assignedNumber, query)) {
        items.push({ kind: 'sfile', key: 'sfile:' + tsf.id, sfile: tsf, file: tsf, originLabel: sectionOriginName(tsf.originSection || 'files'), assignedNumber: tsf.assignedNumber, createdAt: tsf.createdAt || 0, updatedAt: tsf.updatedAt || 0, title: tsf.name || '' });
      }
    }
    var tmBkt = ensureTaxMetaStore()[taxMetaBucket(mode, priv)] || {};
    for (var tk in tmBkt) {
      if (tmBkt.hasOwnProperty(tk) && tmBkt[tk] && tmBkt[tk].name) {
        var nm = tmBkt[tk].name;
        if (mapCounts[nm] === undefined) mapCounts[nm] = 0;
      }
    }
    ensureTaxNumbers(mode, mapCounts, priv);
    sortMixedItems(items);
    return { items: items, taxonomy: mapCounts };
  }

  function computePinnedSectionItems() {
    var priv = isPrivateActive(), items = [], pfKey = pinnedFilter || 'all';
    function pinnedStatusMatches(it) {
      if (pfKey === 'trash') return !!it.trashedAt;
      if (it.trashedAt) return false;
      if (pfKey === 'archived') return !!it.archived;
      if (it.archived) return false;
      if (pfKey === 'hidden') return !!it.hidden;
      if (it.hidden) return false;
      if (pfKey === 'drafts') return !!it.isDraft;
      return !it.isDraft;
    }
    for (var i = 0; i < state.notes.length; i++) {
      var n = state.notes[i];
      if (!!n.isPrivate !== priv || (!n.pinned && !n.pinnedNotif)) continue;
      if (!pinnedStatusMatches(n)) continue;
      if (!itemMatchesSubsection(n, 'pinned', 'note')) continue;
      if (!noteMatchesAdv(n)) continue;
      if (!queryMatchesItem((n.title || '') + ' ' + plainText(n.content) + ' ' + (n.category || ''), n.assignedNumber, query)) continue;
      items.push({ kind: 'note', key: 'note:' + n.id, note: n, pinOrder: n.pinOrder, assignedNumber: n.assignedNumber, createdAt: n.createdAt || 0, updatedAt: n.updatedAt || 0, title: n.title || '' });
    }
    for (var j = 0; j < state.folders.length; j++) {
      var f = state.folders[j];
      if (!!f.isPrivate === priv && (f.pinned || f.pinnedNotif) && pfKey !== 'drafts' && pinnedStatusMatches(f) && itemMatchesSubsection(f, 'pinned', 'folder')) {
        if (itemMatchesDateAdv(f.createdAt || 0) && queryMatchesItem((f.name || '') + ' ' + (f.category || ''), f.assignedNumber, query)) {
          items.push({ kind: 'folder', key: 'folder:' + f.id, folder: f, pinOrder: f.pinOrder, assignedNumber: f.assignedNumber, createdAt: f.createdAt || 0, updatedAt: f.updatedAt || 0, title: f.name || '' });
        }
      }
      var atts = f.attachments || [];
      for (var a = 0; a < atts.length; a++) {
        var fl = atts[a];
        if (!!fl.isPrivate === priv && (fl.pinned || fl.pinnedNotif) && (pfKey === 'trash' ? !!f.trashedAt : (!f.trashedAt && pfKey === 'all'))) {
          if (itemMatchesDateAdv(fl.addedAt || 0) && queryMatchesItem((fl.name || '') + ' ' + (fl.category || ''), fl.assignedNumber, query)) {
            items.push({ kind: 'file', key: 'file:' + f.id + ':' + fl.id, folder: f, file: fl, pinOrder: fl.pinOrder, assignedNumber: fl.assignedNumber, createdAt: fl.addedAt || 0, updatedAt: fl.addedAt || 0, title: fl.name || '' });
          }
        }
      }
    }
    if (pfKey === 'all') {
      var tm = ensureTaxMetaStore();
      var catBkt = tm[taxMetaBucket('categories', priv)], tagBkt = tm[taxMetaBucket('tags', priv)];
      for (var ck in catBkt) if (catBkt.hasOwnProperty(ck) && (catBkt[ck].pinned || catBkt[ck].pinnedNotif)) {
        var cm = catBkt[ck];
        if (queryMatchesItem(cm.name || '', cm.assignedNumber, query)) {
          items.push({ kind: 'cat', key: 'cat:' + ck, taxKey: ck, taxMode: 'categories', meta: cm, pinOrder: cm.pinOrder, assignedNumber: cm.assignedNumber, createdAt: cm.updatedAt || 0, updatedAt: cm.updatedAt || 0, title: cm.name || ck });
        }
      }
      for (var tk in tagBkt) if (tagBkt.hasOwnProperty(tk) && (tagBkt[tk].pinned || tagBkt[tk].pinnedNotif)) {
        var tg = tagBkt[tk];
        if (queryMatchesItem('#' + (tg.name || ''), tg.assignedNumber, query)) {
          items.push({ kind: 'tag', key: 'tag:' + tk, taxKey: tk, taxMode: 'tags', meta: tg, pinOrder: tg.pinOrder, assignedNumber: tg.assignedNumber, createdAt: tg.updatedAt || 0, updatedAt: tg.updatedAt || 0, title: tg.name || tk });
        }
      }
      var sfs = state.files || [];
      for (var sf = 0; sf < sfs.length; sf++) {
        var sfl = sfs[sf];
        if (!!sfl.isPrivate === priv && !sfl.trashedAt && (sfl.pinned || sfl.pinnedNotif) && itemMatchesSubsection(sfl, 'pinned')) {
          if (itemMatchesDateAdv(sfl.createdAt || 0) && queryMatchesItem((sfl.name || '') + ' ' + (sfl.category || ''), sfl.assignedNumber, query)) {
            items.push({ kind: 'sfile', key: 'sfile:' + sfl.id, sfile: sfl, file: sfl, originLabel: sectionOriginName(sfl.originSection || 'files'), pinOrder: sfl.pinOrder, assignedNumber: sfl.assignedNumber, createdAt: sfl.createdAt || 0, updatedAt: sfl.updatedAt || 0, title: sfl.name || '' });
          }
        }
      }
    }
    if ((state.prefs.sort || 'recent') === 'recent') items.sort(comparePinnedOrder);
    else sortMixedItems(items);
    return items;
  }

  function matchesFolderCatTag(item) {
    if (!item) return false;
    if (folderCatFilter && String(item.category || '').trim().toLowerCase() !== folderCatFilter.toLowerCase()) return false;
    if (folderTagFilter) {
      var pts = splitTags(item.tags || '').map(function (x) { return x.toLowerCase(); });
      if (pts.indexOf(folderTagFilter.toLowerCase()) < 0) return false;
    }
    return true;
  }

  function computeNotesOrFolderItems(tabOverride) {
    if (isUniversalSearchActive()) return computeUniversalItems();
    var priv = isPrivateActive(), isArt = view === 'articles', secKey = isArt ? 'articles' : 'notes', selFolder = currentFolder(folderId), items = [];
    var fSubTab = tabOverride || folderSubTab || 'all';
    if (selFolder) {
      var fSubKey = 'folder:' + selFolder.id;
      if (fSubTab === 'all' || fSubTab === 'folders') {
        for (var cfi = 0; cfi < state.folders.length; cfi++) {
          var cf = state.folders[cfi];
          if (!!cf.isPrivate !== priv || cf.parentId !== selFolder.id) continue;
          if (filter === 'trash') { if (!cf.trashedAt) continue; }
          else {
            if (cf.trashedAt) continue;
            if (filter === 'archived' && !cf.archived) continue;
            if (filter === 'hidden' && (!cf.hidden || cf.archived)) continue;
            if (filter === 'drafts') continue;
            if (filter === 'all' && (cf.archived || cf.hidden)) continue;
          }
          if (!itemMatchesSubsection(cf, fSubKey, 'folder')) continue;
          if (!matchesFolderCatTag(cf)) continue;
          if (advFilter.category && (cf.category || '').toLowerCase().indexOf(advFilter.category.toLowerCase()) < 0) continue;
          if (advFilter.tag && (cf.tags || '').toLowerCase().indexOf(advFilter.tag.toLowerCase()) < 0) continue;
          if (advFilter.onlyAssigned && !(typeof cf.assignedNumber === 'number' && cf.assignedNumber > 0)) continue;
          if (!itemMatchesDateAdv(cf.createdAt || 0)) continue;
          if (!queryMatchesItem((cf.name || '') + ' ' + (cf.description || '') + ' ' + (cf.category || '') + ' ' + (cf.tags || ''), cf.assignedNumber, query)) continue;
          items.push({ kind: 'folder', key: 'folder:' + cf.id, folder: cf, assignedNumber: cf.assignedNumber, createdAt: cf.createdAt || 0, updatedAt: cf.updatedAt || 0, title: cf.name || '' });
        }
      }
      if (fSubTab === 'all' || fSubTab === 'files') {
        var files = selFolder.attachments || [];
        for (var fi = 0; fi < files.length; fi++) {
          var f = files[fi];
          if (!!f.isPrivate !== priv) continue;
          if (filter === 'trash' && !selFolder.trashedAt) continue;
          if (filter !== 'trash' && filter !== 'all' && !f.trashedAt) {
            if (filter === 'archived' && !selFolder.archived) continue;
            if (filter === 'hidden' && !selFolder.hidden) continue;
            if (filter === 'drafts') continue;
          }
          if (!itemMatchesSubsection(f, fSubKey, 'file')) continue;
          if (!matchesFolderCatTag(f)) continue;
          if (advFilter.category && (f.category || '').toLowerCase().indexOf(advFilter.category.toLowerCase()) < 0) continue;
          if (advFilter.tag && (f.tags || '').toLowerCase().indexOf(advFilter.tag.toLowerCase()) < 0) continue;
          if (advFilter.onlyAssigned && !(typeof f.assignedNumber === 'number' && f.assignedNumber > 0)) continue;
          if (!itemMatchesDateAdv(f.addedAt || 0)) continue;
          var grpA = fileTypeGroup(f);
          if (!queryMatchesItem((f.name || '') + ' ' + (f.description || '') + ' ' + (f.category || '') + ' ' + (f.tags || '') + ' ' + grpA, f.assignedNumber, query)) continue;
          items.push({ kind: 'file', key: 'file:' + selFolder.id + ':' + f.id, folder: selFolder, file: f, originLabel: 'Folder: ' + selFolder.name, fileGroup: grpA, assignedNumber: f.assignedNumber, updatedAt: f.addedAt || selFolder.updatedAt || 0, createdAt: f.addedAt || 0, title: f.name || 'File' });
        }
        var sfsF = state.files || [];
        for (var sffi = 0; sffi < sfsF.length; sffi++) {
          var sff = sfsF[sffi];
          if (!!sff.isPrivate !== priv || sff.folderId !== selFolder.id) continue;
          if (filter === 'trash') { if (!sff.trashedAt) continue; }
          else {
            if (sff.trashedAt) continue;
            if (filter === 'archived' && !sff.archived) continue;
            if (filter === 'hidden' && (!sff.hidden || sff.archived)) continue;
            if (filter === 'drafts') continue;
            if (filter === 'all' && (sff.archived || sff.hidden)) continue;
          }
          if (!itemMatchesSubsection(sff, fSubKey, 'sfile')) continue;
          if (!matchesFolderCatTag(sff)) continue;
          if (advFilter.category && (sff.category || '').toLowerCase().indexOf(advFilter.category.toLowerCase()) < 0) continue;
          if (advFilter.tag && (sff.tags || '').toLowerCase().indexOf(advFilter.tag.toLowerCase()) < 0) continue;
          if (advFilter.onlyAssigned && !(typeof sff.assignedNumber === 'number' && sff.assignedNumber > 0)) continue;
          if (!itemMatchesDateAdv(sff.createdAt || 0)) continue;
          var grpSf = fileTypeGroup(sff);
          if (!queryMatchesItem((sff.name || '') + ' ' + (sff.description || '') + ' ' + (sff.category || '') + ' ' + (sff.tags || '') + ' ' + grpSf, sff.assignedNumber, query)) continue;
          items.push({ kind: 'sfile', key: 'sfile:' + sff.id, sfile: sff, file: sff, originLabel: 'Folder: ' + selFolder.name, fileGroup: grpSf, assignedNumber: sff.assignedNumber, createdAt: sff.createdAt || 0, updatedAt: sff.updatedAt || sff.createdAt || 0, title: sff.name || 'File' });
        }
      }
      if (fSubTab === 'all' || fSubTab === 'notes' || fSubTab === 'articles') {
        for (var fni = 0; fni < state.notes.length; fni++) {
          var fn = state.notes[fni];
          if (!!fn.isPrivate !== priv || fn.folderId !== selFolder.id) continue;
          if (fSubTab === 'notes' && fn.kind === 'article') continue;
          if (fSubTab === 'articles' && fn.kind !== 'article') continue;
          if (filter === 'trash') { if (!fn.trashedAt) continue; }
          else {
            if (fn.trashedAt) continue;
            if (filter === 'archived' && !fn.archived) continue;
            if (filter === 'hidden' && (!fn.hidden || fn.archived)) continue;
            if (filter === 'drafts' && (!fn.isDraft || fn.hidden || fn.archived)) continue;
            if (filter === 'all' && (fn.archived || fn.hidden || fn.isDraft)) continue;
          }
          if (!itemMatchesSubsection(fn, fSubKey, 'note')) continue;
          if (!matchesFolderCatTag(fn)) continue;
          if (!noteMatchesAdv(fn)) continue;
          var hayFn = (fn.title || '') + ' ' + (fn.description || '') + ' ' + plainText(fn.content) + ' ' + (fn.category || '') + ' ' + (fn.tags || '') + ' ' + selFolder.name;
          if (!queryMatchesItem(hayFn, fn.assignedNumber, query)) continue;
          items.push({ kind: 'note', key: 'note:' + fn.id, note: fn, assignedNumber: fn.assignedNumber, updatedAt: fn.updatedAt || fn.createdAt || 0, createdAt: fn.createdAt || 0, title: fn.title || '' });
        }
      }
    }
    if (!selFolder) {
      for (var ni = 0; ni < state.notes.length; ni++) {
        var n = state.notes[ni];
        if (!!n.isPrivate !== priv) continue;
        var nIsArt = n.kind === 'article';
        if (isArt && !nIsArt) continue;
        if (!isArt && nIsArt) continue;
        if (filter === 'all' && n.pinned && !n.trashedAt && !n.archived && !n.hidden && !n.isDraft) continue;
        if (!itemMatchesSubsection(n, secKey, 'note')) continue;
        if (filter === 'trash') { if (!n.trashedAt) continue; }
        else {
          if (n.trashedAt) continue;
          if (filter === 'archived' && !n.archived) continue;
          if (filter === 'hidden' && (!n.hidden || n.archived)) continue;
          if (filter === 'drafts' && (!n.isDraft || n.hidden || n.archived)) continue;
          if (filter === 'all' && (n.archived || n.hidden || n.isDraft)) continue;
        }
        if (!noteMatchesAdv(n)) continue;
        var nf = currentFolder(n.folderId);
        var hay = (n.title || '') + ' ' + (n.description || '') + ' ' + plainText(n.content) + ' ' + (n.category || '') + ' ' + (n.tags || '') + ' ' + (nf ? nf.name : '');
        if (!queryMatchesItem(hay, n.assignedNumber, query)) continue;
        items.push({ kind: 'note', key: 'note:' + n.id, note: n, assignedNumber: n.assignedNumber, updatedAt: n.updatedAt || n.createdAt || 0, createdAt: n.createdAt || 0, title: n.title || '' });
      }
    }
    if (!selFolder) {
      // Include folders and standalone files placed inside this section/subsection
      for (var fli = 0; fli < state.folders.length; fli++) {
        var fld = state.folders[fli];
        if (!!fld.isPrivate !== priv || !itemBelongsToSection(fld, secKey)) continue;
        if (fld.parentId && currentFolder(fld.parentId)) continue;
        if (filter === 'trash') { if (!fld.trashedAt) continue; }
        else {
          if (fld.trashedAt) continue;
          if (filter === 'archived' && !fld.archived) continue;
          if (filter === 'hidden' && (!fld.hidden || fld.archived)) continue;
          if (filter === 'drafts') continue;
          if (filter === 'all' && (fld.archived || fld.hidden)) continue;
        }
        if (!itemMatchesSubsection(fld, secKey, 'folder')) continue;
        if (!queryMatchesItem((fld.name || '') + ' ' + (fld.description || ''), fld.assignedNumber, query)) continue;
        items.push({ kind: 'folder', key: 'folder:' + fld.id, folder: fld, assignedNumber: fld.assignedNumber, createdAt: fld.createdAt || 0, updatedAt: fld.updatedAt || 0, title: fld.name || '' });
      }
      var sfs2 = state.files || [];
      for (var sfi = 0; sfi < sfs2.length; sfi++) {
        var sf2 = sfs2[sfi];
        if (!!sf2.isPrivate !== priv || !itemBelongsToSection(sf2, secKey)) continue;
        if (filter === 'trash') { if (!sf2.trashedAt) continue; }
        else {
          if (sf2.trashedAt) continue;
          if (filter === 'archived' && !sf2.archived) continue;
          if (filter === 'hidden' && (!sf2.hidden || sf2.archived)) continue;
          if (filter === 'drafts') continue;
          if (filter === 'all' && (sf2.archived || sf2.hidden)) continue;
        }
        if (!itemMatchesSubsection(sf2, secKey, 'sfile')) continue;
        if (!queryMatchesItem((sf2.name || '') + ' ' + (sf2.description || '') + ' ' + (sf2.category || ''), sf2.assignedNumber, query)) continue;
        items.push({ kind: 'sfile', key: 'sfile:' + sf2.id, sfile: sf2, file: sf2, originLabel: sectionOriginName(secKey), assignedNumber: sf2.assignedNumber, createdAt: sf2.createdAt || 0, updatedAt: sf2.updatedAt || 0, title: sf2.name || '' });
      }
    }
    sortMixedItems(items);
    return items;
  }

  function computeScopedItems(scope) {
    var priv = isPrivateActive(), items = [], sc = scope || 'notes';
    if (sc === 'folders') {
      for (var fi = 0; fi < state.folders.length; fi++) {
        var f = state.folders[fi];
        if (!!f.isPrivate !== priv || f.trashedAt || f.archived || f.hidden) continue;
        if (advFilter.onlyAssigned && !(typeof f.assignedNumber === 'number' && f.assignedNumber > 0)) continue;
        if (!itemMatchesDateAdv(f.createdAt || 0)) continue;
        if (!queryMatchesItem((f.name || '') + ' ' + (f.description || '') + ' ' + (f.category || '') + ' ' + (f.tags || ''), f.assignedNumber, query)) continue;
        items.push({ kind: 'folder', key: 'folder:' + f.id, folder: f, assignedNumber: f.assignedNumber, createdAt: f.createdAt || 0, updatedAt: f.updatedAt || 0, title: f.name || '' });
      }
      sortMixedItems(items);
      return items;
    }
    if (sc === 'files') return computeFilesItems('all');
    if (sc === 'categories') return computeCategoryOrTagItems('categories').items;
    if (sc === 'tags') return computeCategoryOrTagItems('tags').items;
    if (sc === 'pinned') return computePinnedSectionItems();
    for (var ni = 0; ni < state.notes.length; ni++) {
      var n = state.notes[ni];
      if (!!n.isPrivate !== priv) continue;
      if (sc === 'trash') { if (!n.trashedAt) continue; }
      else {
        if (n.trashedAt) continue;
        if (sc === 'archived' && !n.archived) continue;
        else if (sc === 'hidden' && (!n.hidden || n.archived)) continue;
        else if (sc === 'drafts' && (!n.isDraft || n.hidden || n.archived)) continue;
        else if (sc === 'articles' && (n.kind !== 'article' || n.isDraft || n.hidden || n.archived)) continue;
        else if (sc === 'notes' && (n.kind === 'article' || n.isDraft || n.hidden || n.archived)) continue;
      }
      if (!noteMatchesAdv(n)) continue;
      var nf = currentFolder(n.folderId);
      var hay = (n.title || '') + ' ' + (n.description || '') + ' ' + plainText(n.content) + ' ' + (n.category || '') + ' ' + (n.tags || '') + ' ' + (nf ? nf.name : '');
      if (!queryMatchesItem(hay, n.assignedNumber, query)) continue;
      items.push({ kind: 'note', key: 'note:' + n.id, note: n, assignedNumber: n.assignedNumber, updatedAt: n.updatedAt || n.createdAt || 0, createdAt: n.createdAt || 0, title: n.title || '' });
    }
    if (sc === 'hidden' || sc === 'archived' || sc === 'trash') {
      for (var fj = 0; fj < state.folders.length; fj++) {
        var fd = state.folders[fj];
        if (!!fd.isPrivate !== priv) continue;
        if (sc === 'trash' && !fd.trashedAt) continue;
        if (sc === 'archived' && (fd.trashedAt || !fd.archived)) continue;
        if (sc === 'hidden' && (fd.trashedAt || fd.archived || !fd.hidden)) continue;
        if (!itemMatchesDateAdv(fd.createdAt || 0)) continue;
        if (!queryMatchesItem((fd.name || '') + ' ' + (fd.description || '') + ' ' + (fd.category || '') + ' ' + (fd.tags || ''), fd.assignedNumber, query)) continue;
        items.push({ kind: 'folder', key: 'folder:' + fd.id, folder: fd, assignedNumber: fd.assignedNumber, createdAt: fd.createdAt || 0, updatedAt: fd.updatedAt || 0, title: fd.name || '' });
      }
    }
    sortMixedItems(items);
    return items;
  }

  function computeFolderItems() {
    if (isUniversalSearchActive()) return computeUniversalItems();
    var priv = isPrivateActive(), list = [];
    for (var i = 0; i < state.folders.length; i++) {
      var f = state.folders[i];
      if (!!f.isPrivate !== priv) continue;
      if (folderFilter === 'trash') { if (!f.trashedAt) continue; }
      else {
        if (f.trashedAt) continue;
        if (f.parentId && currentFolder(f.parentId)) continue;
        if (folderFilter === 'hidden' && (!f.hidden || f.archived)) continue;
        if (folderFilter === 'archived' && !f.archived) continue;
        if (folderFilter === 'all' && (f.hidden || f.archived)) continue;
      }
      if (!itemMatchesSubsection(f, 'folders', 'folder')) continue;
      if (advFilter.onlyAssigned && !(typeof f.assignedNumber === 'number' && f.assignedNumber > 0)) continue;
      if (!itemMatchesDateAdv(f.createdAt || 0)) continue;
      if (!queryMatchesItem((f.name || '') + ' ' + (f.description || '') + ' ' + (f.category || '') + ' ' + (f.tags || ''), f.assignedNumber, query)) continue;
      list.push({ kind: 'folder', key: 'folder:' + f.id, folder: f, assignedNumber: f.assignedNumber, createdAt: f.createdAt || 0, updatedAt: f.updatedAt || 0, title: f.name || '' });
    }
    sortMixedItems(list);
    return list;
  }

  // ---- Sleek Frosted Draggable Scrollbar + Quick Jump Top / Bottom ----
  function wireIceScrollbar(wrap, rail, bar, thumb, pill, btnUp, btnDn, totalItems) {
    if (!wrap || !rail || !bar || !thumb) return;
    function sync() {
      var ch = wrap.clientHeight, sh = wrap.scrollHeight;
      if (sh <= ch + 4) { rail.classList.add('hidden'); return; }
      rail.classList.remove('hidden'); bar.classList.remove('hidden');
      var barH = bar.clientHeight, thumbH = Math.max(28, Math.round(barH * (ch / sh))), maxTop = Math.max(1, barH - thumbH);
      var ratio = wrap.scrollTop / Math.max(1, sh - ch);
      thumb.style.height = thumbH + 'px';
      thumb.style.top = Math.round(maxTop * ratio) + 'px';
    }
    wrap.onscroll = sync;
    setTimeout(sync, 25);

    if (btnUp) btnUp.onclick = function (e) {
      e.stopPropagation();
      if (wrap.scrollTo) wrap.scrollTo({ top: 0, behavior: 'smooth' }); else wrap.scrollTop = 0;
    };
    if (btnDn) btnDn.onclick = function (e) {
      e.stopPropagation();
      var maxY = Math.max(0, wrap.scrollHeight - wrap.clientHeight);
      if (wrap.scrollTo) wrap.scrollTo({ top: maxY, behavior: 'smooth' }); else wrap.scrollTop = maxY;
    };

    var dragging = false, hidePillTimer = null;
    function scrubToClientY(clientY) {
      var rect = bar.getBoundingClientRect(), barH = Math.max(1, rect.height), thumbH = thumb.offsetHeight || 30;
      var ratio = Math.max(0, Math.min(1, (clientY - rect.top - thumbH / 2) / Math.max(1, barH - thumbH)));
      wrap.scrollTop = ratio * Math.max(0, wrap.scrollHeight - wrap.clientHeight);
      sync();
      if (pill && totalItems > 0) {
        var est = Math.max(1, Math.min(totalItems, Math.round(ratio * (totalItems - 1)) + 1));
        pill.textContent = est + ' / ' + totalItems;
        pill.classList.add('show');
        clearTimeout(hidePillTimer);
      }
    }
    function stopDrag() {
      if (!dragging) return; dragging = false;
      if (pill) { clearTimeout(hidePillTimer); hidePillTimer = setTimeout(function () { pill.classList.remove('show'); }, 600); }
    }
    bar.addEventListener('touchstart', function (e) { e.preventDefault(); dragging = true; scrubToClientY(e.touches[0].clientY); });
    bar.addEventListener('touchmove', function (e) { if (dragging) { e.preventDefault(); scrubToClientY(e.touches[0].clientY); } });
    bar.addEventListener('touchend', stopDrag); bar.addEventListener('touchcancel', stopDrag);
    bar.addEventListener('mousedown', function (e) { dragging = true; scrubToClientY(e.clientY); });
    iceDragMoveFn = function (e) { if (dragging) scrubToClientY(e.clientY); };
    iceDragUpFn = stopDrag;
  }

  function mountScrollableContent(area, bodyEl, totalItems) {
    var outer = document.createElement('div'); outer.className = 'grid-scroll-outer';
    var wrap = document.createElement('div'); wrap.className = 'grid-scroll-wrap';
    wrap.appendChild(bodyEl);
    var rail = document.createElement('div'); rail.className = 'ice-scroll-rail hidden';
    var btnUp = document.createElement('button'); btnUp.type = 'button'; btnUp.className = 'ice-jump-btn'; btnUp.title = 'Scroll to Top'; btnUp.innerHTML = SVG_UP;
    var bar = document.createElement('div'); bar.className = 'ice-scrollbar';
    var thumb = document.createElement('div'); thumb.className = 'ice-thumb'; bar.appendChild(thumb);
    var btnDn = document.createElement('button'); btnDn.type = 'button'; btnDn.className = 'ice-jump-btn'; btnDn.title = 'Scroll to Bottom'; btnDn.innerHTML = SVG_DN;
    rail.appendChild(btnUp); rail.appendChild(bar); rail.appendChild(btnDn);
    var pill = document.createElement('div'); pill.className = 'ice-scroll-pill';
    outer.appendChild(wrap); outer.appendChild(rail); outer.appendChild(pill);
    area.appendChild(outer);
    wireIceScrollbar(wrap, rail, bar, thumb, pill, btnUp, btnDn, totalItems);
  }

  var lastOpenedHomeTray = 'bottom';
  function applyHomeDrawerZStack() {
    var topDrw = $('#topDrawer'), botDock = $('#bottomDock');
    var topTop = (lastOpenedHomeTray === 'top' && topDrawerOpen) || !homeDrawerOpen;
    if (topDrw) topDrw.style.zIndex = topTop ? '34' : '24';
    if (botDock) botDock.style.zIndex = topTop ? '24' : '34';
  }

  var editorToolsOpen = false, lastOpenedEdTray = 'tools';
  function applyEditorDrawerZStack() {
    var edTHost = $('#editorToolsHost'), mtTSlot = $('#mtToolsSlot'), edT = $('#editorToolsDrawer');
    var edSlot = $('#editorDockSlot'), mtSlot = $('#mtDockSlot');
    var toolsOnTop = (lastOpenedEdTray === 'tools' && editorToolsOpen) || !homeDrawerOpen;
    var zTools = toolsOnTop ? '36' : '27', zBot = toolsOnTop ? '27' : '36';
    if (edT) edT.style.zIndex = zTools;
    if (edTHost) edTHost.style.zIndex = zTools;
    if (mtTSlot) mtTSlot.style.zIndex = zTools;
    if (edSlot) edSlot.style.zIndex = zBot;
    if (mtSlot) mtSlot.style.zIndex = zBot;
  }

  function syncEditorToolsDrawer() {
    var bodyEl = $('#editorToolsBody'), handleEl = $('#editorToolsHandleBtn');
    if (editorToolsOpen) {
      lastOpenedEdTray = 'tools';
      if (homeDrawerOpen) { homeDrawerOpen = false; syncHomeDrawerState(true); }
    }
    if (bodyEl) bodyEl.classList.toggle('hidden', !editorToolsOpen);
    if (handleEl) handleEl.setAttribute('aria-expanded', editorToolsOpen ? 'true' : 'false');
    applyEditorDrawerZStack();
  }

  function syncDockPlacement() {
    var host = $('#homeBottomHost'), botDock = $('#bottomDock'), edSlot = $('#editorDockSlot'), mtSlot = $('#mtDockSlot');
    var toolsDrw = $('#editorToolsDrawer'), edTHost = $('#editorToolsHost'), mtTSlot = $('#mtToolsSlot');
    var bAct = $('#bottomActions'), drw = $('#homeDrawer'), drwBody = $('#homeDrawerBody'), tb = $('#toolbar');
    if (!host || !botDock) return;
    var edOpen = !!($('#editorScrim') && !$('#editorScrim').classList.contains('hidden'));
    var inMtFs = !!(edOpen && miniTheatreOpen && miniTheatreFullscreen);
    var target = botDock;
    if (inMtFs && mtSlot) target = mtSlot;
    else if (edOpen && edSlot) target = edSlot;
    if (host.parentNode !== target) {
      if (target === botDock) botDock.appendChild(host);
      else target.appendChild(host);
    }
    if (toolsDrw) {
      var toolsTarget = (inMtFs && mtTSlot) ? mtTSlot : edTHost;
      if (toolsTarget && toolsDrw.parentNode !== toolsTarget) toolsTarget.appendChild(toolsDrw);
    }
    if (bAct) {
      if (edOpen && drwBody) {
        if (bAct.parentNode !== drwBody) {
          if (tb && tb.parentNode === drwBody) drwBody.insertBefore(bAct, tb);
          else drwBody.insertBefore(bAct, drwBody.firstChild);
        }
        bAct.classList.remove('hidden');
      } else {
        if (bAct.parentNode !== host) {
          if (drw && drw.parentNode === host) host.insertBefore(bAct, drw);
          else host.insertBefore(bAct, host.firstChild);
        }
        bAct.classList.toggle('hidden', !!selectMode);
      }
    }
    applyEditorDrawerZStack();
    if (typeof syncRightFloatOps === 'function') syncRightFloatOps();
  }

  function leaveSubScreensForHome(keepDrawerOpen) {
    var edScrim = $('#editorScrim'), inEd = !!(edScrim && !edScrim.classList.contains('hidden'));
    if (inEd && editorPadLocked) { showToast('Notepad is locked. Tap Unlock first.'); return false; }
    if (miniTheatreFullscreen) {
      miniTheatreFullscreen = false;
      syncMiniTheatreUi();
    }
    if (inEd) {
      if (editorFileTarget && editorFileTarget.item) {
        saveEditor(true);
        closeEditor();
      } else if (editorNote) {
        if (editorHtmlMode) syncHtmlModeToVisual();
        var ttl = $('#noteTitle').value.trim(), cHtml = dehydrateContent($('#noteContent').innerHTML);
        var dV = $('#editorDesc') ? $('#editorDesc').value.trim() : '';
        var hasBody = !!(ttl || dV || plainText(cHtml) || (editorNote.assets || []).length || editorNote.featureImage);
        if (hasBody) {
          var curSnap = JSON.stringify({
            t: ttl, d: dV, c: cHtml, f: editorNote.folderId || null,
            cat: $('#editorCategory').value.trim(), tags: $('#editorTags').value.trim(),
            num: $('#editorAssignNum').value, priv: !!editorNote.isPrivate
          });
          if (curSnap !== editorInitialSnap) {
            applyEditorFieldsToNote(!editingId || !!editorNote.isDraft);
            writeWorkspace();
          }
        }
        closeEditor();
      } else {
        closeEditor();
      }
    }
    if (!keepDrawerOpen) { homeDrawerOpen = false; syncHomeDrawerState(); }
    syncDockPlacement();
    return true;
  }

  function syncHomeDrawerState(skipToolsClose) {
    var bodyEl = $('#homeDrawerBody'), handleEl = $('#homeHandleBtn');
    var edOpen = !!($('#editorScrim') && !$('#editorScrim').classList.contains('hidden'));
    if (homeDrawerOpen) {
      lastOpenedHomeTray = 'bottom'; lastOpenedEdTray = 'bottom';
      if (edOpen && !skipToolsClose && editorToolsOpen) { editorToolsOpen = false; syncEditorToolsDrawer(); }
    }
    if (bodyEl) bodyEl.classList.toggle('hidden', !homeDrawerOpen);
    if (handleEl) handleEl.setAttribute('aria-expanded', homeDrawerOpen ? 'true' : 'false');
    syncDockPlacement();
    applyHomeDrawerZStack();
  }

  function syncTopDrawerState() {
    var bodyEl = $('#topDrawerBody'), handleEl = $('#topHandleBtn');
    if (topDrawerOpen) lastOpenedHomeTray = 'top';
    if (bodyEl) bodyEl.classList.toggle('hidden', !topDrawerOpen);
    if (handleEl) handleEl.setAttribute('aria-expanded', topDrawerOpen ? 'true' : 'false');
    applyHomeDrawerZStack();
  }

  function setTopSlideContent(html) {
    var tb = $('#topDrawerBody');
    if (tb) tb.innerHTML = html || '';
  }

  function wireDrawerGestures(el, bodyEl, handleBtn, onOpen, onClose, openDir, allowOpenOnly) {
    if (!el) return;
    var sy = 0, tracking = false, swiped = false, lastTouchAt = 0;
    function getY(e) { return (e.touches && e.touches.length) ? e.touches[0].clientY : (e.clientY || 0); }
    function start(e) {
      if (e.type === 'mousedown') {
        if (e.button !== 0 || (Date.now() - lastTouchAt < 700)) return;
      } else if (e.type === 'touchstart') {
        lastTouchAt = Date.now();
      }
      sy = getY(e); tracking = true; swiped = false;
    }
    function move(e) {
      if (!tracking) return;
      var dy = getY(e) - sy;
      if (openDir === 'down') {
        if (dy > 22) { swiped = true; el._usnSwiped = true; onOpen(); tracking = false; }
        else if (!allowOpenOnly && dy < -22) {
          if (!bodyEl || bodyEl.scrollTop <= 2 || e.target === handleBtn || (handleBtn && handleBtn.contains(e.target))) {
            swiped = true; el._usnSwiped = true; onClose(); tracking = false;
          }
        }
      } else {
        if (dy < -22) { swiped = true; el._usnSwiped = true; onOpen(); tracking = false; }
        else if (!allowOpenOnly && dy > 22) {
          if (!bodyEl || bodyEl.scrollTop <= 2 || e.target === handleBtn || (handleBtn && handleBtn.contains(e.target))) {
            swiped = true; el._usnSwiped = true; onClose(); tracking = false;
          }
        }
      }
    }
    function end() { tracking = false; setTimeout(function () { el._usnSwiped = false; }, 60); }
    el.addEventListener('touchstart', start);
    el.addEventListener('touchmove', move);
    el.addEventListener('touchend', end);
    el.addEventListener('touchcancel', end);
    el.addEventListener('mousedown', start);
    document.addEventListener('mousemove', move);
    document.addEventListener('mouseup', end);
  }

  function wireTopDrawer() {
    var drawerEl = $('#topDrawer'), handleBtn = $('#topHandleBtn'), ovEl = $('.overview-card');
    if (!drawerEl || !handleBtn) return;
    var openTop = function () { topDrawerOpen = true; syncTopDrawerState(); };
    var closeTop = function () { topDrawerOpen = false; syncTopDrawerState(); };
    wireDrawerGestures(drawerEl, $('#topDrawerBody'), handleBtn, openTop, closeTop, 'down', false);
    wireDrawerGestures(ovEl, null, handleBtn, openTop, closeTop, 'down', true);
    handleBtn.onclick = function (e) {
      e.preventDefault();
      if (drawerEl._usnSwiped || (ovEl && ovEl._usnSwiped)) { drawerEl._usnSwiped = false; if (ovEl) ovEl._usnSwiped = false; return; }
      topDrawerOpen = !topDrawerOpen;
      syncTopDrawerState();
    };
  }

  var trackballOpen = false, radialOpen = false, dragLocked = false;
  var trackballFloatPos = null, trackballFloatDragReady = false;
  var cursorX = 180, cursorY = 300;
  var activePluginObj = null, pluginFullscreen = false;
  var managerQueryMap = { plugins: '', trackballs: '', cursors: '' };

  function syncTrackballUi() {
    var stage = $('#trackballStage'), orb = $('#trackballOrb'), rad = $('#trackballRadial');
    var curEl = $('#desktopCursor'), cSvg = $('#desktopCursorSvg'), cImg = $('#desktopCursorImg');
    var sph = $('#trackballSphere'), tImg = $('#trackballCustomImg'), core = $('#trackballCore');
    var hh = $('#homeHandleBtn'), fBtn = $('#radialFloatBtn');
    if (hh) hh.classList.toggle('active', !!trackballOpen);
    if (!stage || !curEl) return;
    if (stage.parentNode && stage.parentNode !== document.body) document.body.appendChild(stage);
    stage.classList.remove('track-docked');
    if (!trackballOpen) {
      radialOpen = false; dragLocked = false; trackballFloatDragReady = false;
      stage.classList.add('hidden');
      if (rad) rad.classList.add('hidden');
      curEl.classList.add('hidden');
      return;
    }
    var w = window.innerWidth || 360, h = window.innerHeight || 640;
    cursorX = Math.max(8, Math.min(w - 8, cursorX || Math.round(w * 0.5)));
    cursorY = Math.max(8, Math.min(h - 8, cursorY || Math.round(h * 0.42)));
    var tbSz = Math.max(42, Math.min(88, parseInt(state.prefs.trackballSize, 10) || 58));
    var curSz = Math.max(18, Math.min(48, parseInt(state.prefs.cursorSize, 10) || 26));
    if (trackballFloatPos) {
      var fx = Math.max(24, Math.min(w - 24, trackballFloatPos.x));
      var fy = Math.max(36, Math.min(h - 24, trackballFloatPos.y));
      trackballFloatPos.x = fx; trackballFloatPos.y = fy;
      stage.classList.add('floating-active');
      stage.style.left = fx + 'px';
      stage.style.top = fy + 'px';
      stage.style.bottom = 'auto';
    } else {
      stage.classList.remove('floating-active');
      stage.style.left = '';
      stage.style.top = '';
      stage.style.bottom = '';
    }
    if (orb) {
      orb.style.width = tbSz + 'px';
      orb.style.height = tbSz + 'px';
      orb.classList.toggle('theme-tinted', state.prefs.trackballThemeColor !== false);
      orb.classList.toggle('drag-locked', !!dragLocked);
      orb.classList.toggle('float-moving', !!trackballFloatDragReady);
    }
    if (fBtn) fBtn.classList.toggle('active', !!(trackballFloatDragReady || trackballFloatPos));
    curEl.style.left = cursorX + 'px';
    curEl.style.top = cursorY + 'px';
    curEl.style.width = curSz + 'px';
    curEl.style.height = curSz + 'px';
    curEl.classList.toggle('drag-locked', !!dragLocked);

    var actTb = null, tbs = state.trackballs || [];
    for (var ti = 0; ti < tbs.length; ti++) if (tbs[ti].id === state.prefs.activeTrackballId) { actTb = tbs[ti]; break; }
    if (actTb && actTb.path) {
      var tu = attachmentUrl(actTb);
      if (tImg) { if (tImg.getAttribute('src') !== tu) tImg.src = tu; tImg.classList.remove('hidden'); }
      if (sph) sph.classList.add('hidden');
      if (core) core.classList.add('hidden');
    } else {
      if (tImg) tImg.classList.add('hidden');
      if (sph) sph.classList.remove('hidden');
      if (core) core.classList.remove('hidden');
    }

    var actCur = null, curs = state.cursors || [];
    for (var ci = 0; ci < curs.length; ci++) if (curs[ci].id === state.prefs.activeCursorId) { actCur = curs[ci]; break; }
    if (actCur && actCur.path) {
      var cu = attachmentUrl(actCur);
      if (cImg) { if (cImg.getAttribute('src') !== cu) cImg.src = cu; cImg.classList.remove('hidden'); }
      if (cSvg) cSvg.classList.add('hidden');
    } else {
      if (cImg) cImg.classList.add('hidden');
      if (cSvg) cSvg.classList.remove('hidden');
    }

    stage.classList.remove('hidden');
    curEl.classList.remove('hidden');
    if (rad) rad.classList.toggle('hidden', !radialOpen);
  }

  function toggleTrackball(forceVal) {
    var next = (typeof forceVal === 'boolean') ? forceVal : !trackballOpen;
    trackballOpen = next;
    if (next) {
      var w = window.innerWidth || 360, h = window.innerHeight || 640;
      if (!cursorX || cursorX < 12 || cursorX > w - 12) cursorX = Math.round(w * 0.5);
      if (!cursorY || cursorY < 12 || cursorY > h - 12) cursorY = Math.round(h * 0.42);
      playUiSound('trackball_tap');
    } else {
      radialOpen = false; dragLocked = false; trackballFloatDragReady = false;
      playUiSound('drawer_toggle');
    }
    syncTrackballUi();
  }

  function closestInteractiveTarget(doc, el) {
    var cur = el;
    while (cur && cur !== doc && cur !== doc.body && cur.nodeType === 1) {
      var tn = cur.tagName;
      if (tn === 'BUTTON' || tn === 'A' || tn === 'INPUT' || tn === 'SELECT' || tn === 'TEXTAREA' || cur.isContentEditable) return cur;
      if (cur.hasAttribute && (cur.hasAttribute('data-note-id') || cur.hasAttribute('data-folder-id') || cur.hasAttribute('data-file-id') ||
          cur.hasAttribute('data-sfile-id') || cur.hasAttribute('data-fm-path') || cur.hasAttribute('data-fm-dir') ||
          cur.hasAttribute('data-more') || cur.hasAttribute('data-tax-card') || cur.hasAttribute('data-mt-item'))) return cur;
      var cls = cur.classList;
      if (cls && (cls.contains('edge-handle') || cls.contains('segment') || cls.contains('filter-chip') || cls.contains('strip-icon-btn') ||
          cls.contains('subsec-chip') || cls.contains('badge') || cls.contains('note-card') || cls.contains('folder-card') || cls.contains('mini-theatre-resize'))) return cur;
      cur = cur.parentNode;
    }
    return el;
  }

  function dispatchSyntheticPointerClick(doc, el, cx, cy) {
    if (!el) return;
    var target = closestInteractiveTarget(doc, el) || el;
    try {
      if (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA' || target.isContentEditable) target.focus();
      if (doc && doc.defaultView && typeof MouseEvent === 'function') {
        ['mousedown', 'mouseup', 'click'].forEach(function (tp) {
          target.dispatchEvent(new MouseEvent(tp, { view: doc.defaultView, bubbles: true, cancelable: true, clientX: cx, clientY: cy, button: 0 }));
        });
      } else if (typeof target.click === 'function') {
        target.click();
      }
    } catch (e) {
      try { if (typeof target.click === 'function') target.click(); } catch (e2) { }
    }
  }

  function triggerCursorEventAt(type, x, y) {
    var curEl = $('#desktopCursor');
    if (curEl) curEl.style.visibility = 'hidden';
    var hit = document.elementFromPoint(x, y);
    if (curEl) curEl.style.visibility = '';
    if (!hit) return null;
    if (hit.id === 'pluginIframe') {
      try {
        var r = hit.getBoundingClientRect(), ix = x - r.left, iy = y - r.top;
        var pDoc = hit.contentDocument || (hit.contentWindow && hit.contentWindow.document);
        var pEl = pDoc ? pDoc.elementFromPoint(ix, iy) : null;
        if (pEl && pDoc.defaultView && typeof MouseEvent === 'function') {
          pEl.dispatchEvent(new MouseEvent(type, { view: pDoc.defaultView, bubbles: true, cancelable: true, clientX: ix, clientY: iy, button: 0 }));
        }
      } catch (e) { }
      return hit;
    }
    var target = closestInteractiveTarget(document, hit) || hit;
    if (typeof MouseEvent === 'function') {
      target.dispatchEvent(new MouseEvent(type, { view: window, bubbles: true, cancelable: true, clientX: x, clientY: y, button: 0 }));
    }
    return target;
  }

  function triggerCursorClickAt(x, y) {
    var curEl = $('#desktopCursor');
    if (curEl) {
      curEl.classList.add('clicking');
      setTimeout(function () { if (curEl) curEl.classList.remove('clicking'); }, 180);
      curEl.style.visibility = 'hidden';
    }
    var hit = document.elementFromPoint(x, y);
    if (curEl) curEl.style.visibility = '';
    if (!hit) return;
    if (hit.id === 'pluginIframe') {
      try {
        var r = hit.getBoundingClientRect(), ix = x - r.left, iy = y - r.top;
        var pDoc = hit.contentDocument || (hit.contentWindow && hit.contentWindow.document);
        var pEl = pDoc ? pDoc.elementFromPoint(ix, iy) : null;
        if (pEl) dispatchSyntheticPointerClick(pDoc, pEl, ix, iy);
      } catch (e) { }
      return;
    }
    dispatchSyntheticPointerClick(document, hit, x, y);
  }

  function syncPluginFullscreen() {
    var scrim = $('#pluginViewerScrim'), hdr = $('.plugin-viewer-hdr'), btn = $('#pluginViewerFullscreenBtn');
    if (!scrim) return;
    scrim.classList.toggle('fullscreen', !!pluginFullscreen);
    if (hdr) hdr.classList.toggle('compact-fs', !!pluginFullscreen);
    if (btn) {
      btn.classList.toggle('active', !!pluginFullscreen);
      btn.setAttribute('title', pluginFullscreen ? 'Exit Fullscreen' : 'Fullscreen');
    }
    if (hasNative() && window.NativeNotes.setFullscreen) {
      window.NativeNotes.setFullscreen(!!(pluginFullscreen || notepadFullscreen || state.prefs.appFullscreen));
    }
  }

  function closeHtml5PluginViewer() {
    var scrim = $('#pluginViewerScrim'), ifr = $('#pluginIframe');
    if (ifr) ifr.src = 'about:blank';
    if (scrim) scrim.classList.add('hidden');
    document.body.classList.remove('plugin-open');
    activePluginObj = null;
    pluginFullscreen = false;
    syncPluginFullscreen();
    syncTrackballUi();
  }

  function openHtml5PluginViewer(plg) {
    if (!plg || !plg.entryUrl) { showToast('Plugin entry file missing.'); return; }
    closeDialog();
    activePluginObj = plg;
    pluginFullscreen = false;
    if ($('#pluginViewerTitle')) $('#pluginViewerTitle').textContent = plg.name || 'HTML5 Plugin';
    if ($('#pluginIframe')) $('#pluginIframe').src = plg.entryUrl;
    if ($('#pluginViewerScrim')) $('#pluginViewerScrim').classList.remove('hidden');
    document.body.classList.add('plugin-open');
    syncPluginFullscreen();
    syncTrackballUi();
    playUiSound('plugin_open');
  }

  function ensureAssetNumbers(list) {
    list = list || [];
    var used = {}, nextN = 1;
    for (var i = 0; i < list.length; i++) if (typeof list[i].assignedNumber === 'number' && list[i].assignedNumber > 0) used[list[i].assignedNumber] = true;
    for (var j = 0; j < list.length; j++) if (typeof list[j].assignedNumber !== 'number' || list[j].assignedNumber <= 0) {
      while (used[nextN]) nextN++;
      list[j].assignedNumber = nextN; used[nextN] = true;
    }
  }

  function swapAssetNumber(list, item, targetPos) {
    if (!item || !targetPos || targetPos < 1) return;
    ensureAssetNumbers(list);
    var desired = Math.max(1, parseInt(targetPos, 10) || 1), oldNum = item.assignedNumber, holder = null;
    for (var i = 0; i < list.length; i++) if (list[i] !== item && list[i].assignedNumber === desired) { holder = list[i]; break; }
    item.assignedNumber = desired;
    if (holder) holder.assignedNumber = (typeof oldNum === 'number' && oldNum > 0 && oldNum !== desired) ? oldNum : (list.length + 1);
    playUiSound('reorder');
  }

  function openQuickPluginsDialog() {
    state.plugins = state.plugins || [];
    ensureAssetNumbers(state.plugins);
    var sorted = state.plugins.slice().sort(function (a, b) { return (a.assignedNumber || 999) - (b.assignedNumber || 999); });
    var rows = '';
    for (var i = 0; i < sorted.length; i++) {
      var p = sorted[i];
      rows += '<div class="theme-studio-card" style="margin-bottom:6px">' +
        '<div class="theme-card-head"><div class="swap-row-main"><span class="badge">#' + p.assignedNumber + '</span>' +
        '<div><div class="swap-title">' + esc(p.name || 'HTML5 Plugin') + '</div>' +
        '<div class="dialog-copy" style="margin:0">' + esc((p.category ? p.category : 'Game / Plugin') + (p.tags ? (' · #' + p.tags) : '')) + '</div></div></div>' +
        '<button type="button" class="tax-act-btn" data-qplg-run="' + esc(p.id) + '">&#9654; Play</button></div></div>';
    }
    var body =
      '<div class="studio-tabs-3" style="margin-bottom:8px">' +
        '<button type="button" class="lock-tab-btn" id="qplgAddGameBtn">+ Plugin (HTML5 / ZIP)</button>' +
        '<button type="button" class="lock-tab-btn" id="qplgMgrBtn">Plugins Manager</button>' +
      '</div>' +
      '<div class="trash-folder-list studio-card-list">' + (rows || '<p class="dialog-copy">No HTML5 games or plugins yet. Tap <b>+ Plugin</b> to import any offline <b>.html</b>, <b>.htm</b>, or <b>.zip</b> game bundle.</p>') + '</div>';
    showDialog({
      dialogId: 'quick-plugins',
      reopen: openQuickPluginsDialog,
      icon: '&#9654;', eyebrow: 'TRACKBALL + PLUGINS', title: '+ Plugins & Games', wide: true, body: body,
      actions: [{ label: 'Close', onClick: closeDialog }]
    });
    if ($('#qplgAddGameBtn')) $('#qplgAddGameBtn').onclick = function () {
      pendingAttachmentKind = 'plugin-html';
      if (hasNative()) window.NativeNotes.chooseAttachment('plugin-html');
      else showToast('Native file picker required.');
    };
    if ($('#qplgMgrBtn')) $('#qplgMgrBtn').onclick = function () { openTopPanelAssetManager('plugins'); };
    var runs = $$('[data-qplg-run]'); for (var r = 0; r < runs.length; r++) runs[r].onclick = function () {
      var id = this.getAttribute('data-qplg-run');
      for (var k = 0; k < state.plugins.length; k++) if (state.plugins[k].id === id) { openHtml5PluginViewer(state.plugins[k]); return; }
    };
  }

  function openReorderAssetListDialog(kind) {
    var listKey = (kind === 'plugins') ? 'plugins' : (kind === 'cursors' ? 'cursors' : 'trackballs');
    state[listKey] = state[listKey] || [];
    ensureAssetNumbers(state[listKey]);
    var sortKey = 'mgr:' + kind, sortDir = reorderSortDir[sortKey] || 'asc';
    var list = state[listKey].slice().sort(function (a, b) {
      return sortDir === 'desc' ? ((b.assignedNumber || 0) - (a.assignedNumber || 0)) : ((a.assignedNumber || 0) - (b.assignedNumber || 0));
    });
    var rows = '';
    for (var i = 0; i < list.length; i++) {
      var it = list[i], pickedCls = swapPickedId === it.id ? ' swap-picked' : '';
      rows += '<div class="swap-row' + pickedCls + '" data-mgrswap="' + esc(it.id) + '" data-rsearch="' + esc('#' + it.assignedNumber + ' ' + it.name) + '">' +
        '<div class="swap-row-main"><span class="drag-grip" data-drag-grip="1">&#8942;&#8942;</span><span class="swap-rank">#' + it.assignedNumber + '</span>' +
        '<input type="number" min="1" class="reorder-pos-inp" data-rpos-key="' + esc(it.id) + '" value="' + it.assignedNumber + '">' +
        '<span class="swap-title">' + esc(it.name || 'Item') + '</span></div>' +
        '<div class="swap-btns"><button type="button" data-mgrup="' + esc(it.id) + '">&#9650;</button><button type="button" data-mgrdn="' + esc(it.id) + '">&#9660;</button></div></div>';
    }
    showDialog({
      dialogId: 'reorder-mgr-' + kind,
      reopen: function () { openReorderAssetListDialog(kind); },
      icon: '&#8645;', eyebrow: 'REORDER', title: 'Reorder ' + (kind === 'plugins' ? 'Plugins' : (kind === 'cursors' ? 'Cursors' : 'Trackballs')),
      body: buildReorderToolbarHtml('mg', sortDir) + '<div class="trash-folder-list" id="mgrReorderList">' + (rows || '<p class="dialog-copy">Nothing to reorder.</p>') + '</div>',
      actions: [{ label: 'Done', primary: true, onClick: function () { swapPickedId = null; closeDialog(); persist('Order updated.'); openTopPanelAssetManager(kind); } }]
    });
    function swp(aId, bId) {
      var a = null, b = null;
      for (var k = 0; k < list.length; k++) { if (list[k].id === aId) a = list[k]; if (list[k].id === bId) b = list[k]; }
      if (!a || !b) return;
      var t0 = a.assignedNumber; a.assignedNumber = b.assignedNumber; b.assignedNumber = t0;
    }
    wireDragReorder('#mgrReorderList', '[data-mgrswap]', function (fIdx, tIdx) {
      var mv = list.splice(fIdx, 1)[0]; list.splice(tIdx, 0, mv);
      for (var n = 0; n < list.length; n++) list[n].assignedNumber = n + 1;
      reorderSortDir[sortKey] = 'asc'; swapPickedId = null; openReorderAssetListDialog(kind);
    });
    wireReorderToolbar('mg', '#mgrReorderList', '[data-mgrswap]', function (dir) {
      reorderSortDir[sortKey] = dir; openReorderAssetListDialog(kind);
    }, function (id, pos) {
      for (var n = 0; n < list.length; n++) if (list[n].id === id) { swapAssetNumber(state[listKey], list[n], pos); break; }
      reorderSortDir[sortKey] = 'asc'; openReorderAssetListDialog(kind);
    });
    var pks = $$('[data-mgrswap]'); for (var p = 0; p < pks.length; p++) pks[p].onclick = function (e) {
      if (e.target.tagName === 'BUTTON' || e.target.tagName === 'INPUT') return;
      var k = this.getAttribute('data-mgrswap');
      swapPickedId = (!swapPickedId ? k : (swapPickedId === k ? null : (swp(swapPickedId, k), null)));
      openReorderAssetListDialog(kind);
    };
    var ups = $$('[data-mgrup]'); for (var u = 0; u < ups.length; u++) ups[u].onclick = function (e) {
      e.stopPropagation(); var k = this.getAttribute('data-mgrup');
      for (var i = 1; i < list.length; i++) if (list[i].id === k) { swp(k, list[i - 1].id); break; }
      openReorderAssetListDialog(kind);
    };
    var dns = $$('[data-mgrdn]'); for (var d = 0; d < dns.length; d++) dns[d].onclick = function (e) {
      e.stopPropagation(); var k = this.getAttribute('data-mgrdn');
      for (var i = 0; i < list.length - 1; i++) if (list[i].id === k) { swp(k, list[i + 1].id); break; }
      openReorderAssetListDialog(kind);
    };
  }

  function openTopPanelAssetManager(kind) {
    var k = (kind === 'plugins' || kind === 'cursors' || kind === 'trackballs') ? kind : 'trackballs';
    closeDialog();
    view = k;
    folderId = null;
    render();
  }

  function renderAssetManagerView(kind) {
    var isPlug = (kind === 'plugins'), isCur = (kind === 'cursors');
    var listKey = isPlug ? 'plugins' : (isCur ? 'cursors' : 'trackballs');
    var secKey = isPlug ? 'plugins_mgr' : (isCur ? 'cursor_mgr' : 'trackball_mgr');
    var priv = isPrivateActive();
    state[listKey] = state[listKey] || [];
    var allItems = state[listKey];
    ensureAssetNumbers(allItems);

    var subs = getSubsectionsFor(secKey, priv), actSub = getActiveSubFilter(secKey);
    var flt = getSecTaxFilter(secKey), ql = String(managerQueryMap[kind] || '').trim().toLowerCase();

    var catCounts = collectSecTaxCounts(secKey, allItems, 'categories', priv);
    var tagCounts = collectSecTaxCounts(secKey, allItems, 'tags', priv);
    var catObjs = ensureSecTaxNumbers(secKey, 'categories', catCounts, priv);
    var tagObjs = ensureSecTaxNumbers(secKey, 'tags', tagCounts, priv);

    function filterItems() {
      var out = [];
      for (var i = 0; i < allItems.length; i++) {
        var it = allItems[i];
        if (!itemMatchesSubsection(it, secKey, isPlug ? 'file' : 'folder')) continue;
        if (flt.cat && (it.category || '').toLowerCase() !== flt.cat.toLowerCase()) continue;
        if (flt.tag && splitTags(it.tags || '').map(function (x) { return x.toLowerCase(); }).indexOf(flt.tag.toLowerCase()) < 0) continue;
        if (ql && ('#' + it.assignedNumber + ' ' + (it.name || '') + ' ' + (it.category || '') + ' ' + (it.tags || '')).toLowerCase().indexOf(ql) < 0) continue;
        out.push(it);
      }
      out.sort(function (a, b) { return (a.assignedNumber || 999) - (b.assignedNumber || 999); });
      return out;
    }

    var filtered = filterItems();
    var topControls = '';
    if (!isPlug) {
      topControls += '<div class="stealth-block" style="margin-bottom:0">' +
        '<div class="mgr-compact-tune">' +
          '<div><label class="dialog-label" style="margin:0;font-size:9px">Ball <span id="mgrTbSzVal">' + (state.prefs.trackballSize || 58) + 'px</span></label><input id="mgrTbSzRng" type="range" min="42" max="88" step="2" value="' + (state.prefs.trackballSize || 58) + '" style="width:100%"></div>' +
          '<div><label class="dialog-label" style="margin:0;font-size:9px">Speed <span id="mgrTbSpdVal">' + (state.prefs.trackballSensitivity || 2.2) + 'x</span></label><input id="mgrTbSpdRng" type="range" min="1.0" max="4.5" step="0.2" value="' + (state.prefs.trackballSensitivity || 2.2) + '" style="width:100%"></div>' +
          '<div><label class="dialog-label" style="margin:0;font-size:9px">Cursor <span id="mgrCurSzVal">' + (state.prefs.cursorSize || 26) + 'px</span></label><input id="mgrCurSzRng" type="range" min="18" max="48" step="2" value="' + (state.prefs.cursorSize || 26) + '" style="width:100%"></div>' +
        '</div>' +
        '<label class="toggle-row" style="margin:4px 0 0;padding:4px 7px;font-size:10px"><span>Theme Color Match</span><input type="checkbox" id="mgrTbThemeChk"' + (state.prefs.trackballThemeColor !== false ? ' checked' : '') + '></label>' +
      '</div>';
    }
    topControls += '<div class="stealth-block" style="margin-bottom:0"><div class="studio-dock-6" style="margin-bottom:5px">' +
      '<button type="button" class="act5-btn" id="mgrPrimaryAddBtn">' + SVG_PLUS + '<span>' + (isPlug ? '+ Plugin' : (isCur ? '+ Cursor Image' : '+ Trackball Image')) + '</span></button>' +
      (isPlug ? ('<button type="button" class="act5-btn" id="mgrSecBtn">' + SVG_PLAY + '<span>Quick Play</span></button>') : ('<button type="button" class="act5-btn" id="mgrResetDefBtn">' + SVG_RESTORE + '<span>Use Default</span></button>')) +
      '<button type="button" class="act5-btn" id="mgrOrderActBtn">' + SVG_EDIT_SM + '<span>' + esc(t('reorder')) + '</span></button>' +
    '</div><input class="dialog-input" id="mgrSearchInp" style="margin-bottom:0" placeholder="Search ' + (isPlug ? 'plugin / game' : (isCur ? 'cursor' : 'trackball')) + ', #, keyword..." value="' + esc(managerQueryMap[kind] || '') + '"></div>';

    var subBarHtml = renderSubsectionBar(secKey, priv);
    var taxHtml = renderSectionTaxBlocksHtml(secKey, allItems, priv);
    var secReorderBtn = '<button type="button" class="subtab-btn reorder-pill-btn" id="mgrReorderBtn" style="margin-left:7px">&#8645; ' + esc(t('reorder')) + '</button>';
    var topHtml = '<div class="content-heading"><div class="content-heading-left">' +
      '<button type="button" class="folder-back" id="mgrBackSettings">&lsaquo; Settings</button>' +
      '<h2>' + (isPlug ? 'Plugins' : (isCur ? 'Cursors' : 'Trackballs')) + '</h2>' + secReorderBtn +
      '</div><span class="result-total" id="mgrResultTotal">' + filtered.length + ' items</span></div>' +
      subBarHtml + taxHtml + topControls;

    setTopSlideContent(topHtml);
    wireSubsectionBar(secKey);
    wireSectionTaxBlocks(secKey, priv, allItems);

    var area = $('#contentArea');
    area.innerHTML = '';
    var frontHead = document.createElement('div');
    frontHead.className = 'stealth-block';
    frontHead.style.marginBottom = '6px';
    var fHeadHtml = '<div class="content-heading" style="margin:0' + (!isPlug ? ' 0 6px' : '') + '"><div class="content-heading-left">' +
      '<button type="button" class="folder-back" id="mgrFrontBackBtn">&lsaquo; Settings</button>' +
      '<h2>' + (isPlug ? 'HTML5 Plugins & Games' : (isCur ? 'Desktop Cursors' : 'Trackballs')) + '</h2>' +
      '</div><span class="result-total">' + filtered.length + ' items</span></div>';
    if (!isPlug) {
      fHeadHtml += '<div class="studio-tabs-3" style="margin:0">' +
        '<button type="button" class="lock-tab-btn' + (!isCur ? ' active' : '') + '" id="mgrTabTb">Trackballs</button>' +
        '<button type="button" class="lock-tab-btn' + (isCur ? ' active' : '') + '" id="mgrTabCur">Cursors</button>' +
      '</div>';
    }
    frontHead.innerHTML = fHeadHtml;
    area.appendChild(frontHead);

    function renderCardsHtml() {
      var list = filterItems(), h = '';
      for (var i = 0; i < list.length; i++) {
        var it = list[i];
        var isAct = isPlug ? (activePluginObj && activePluginObj.id === it.id) : ((isCur ? state.prefs.activeCursorId : state.prefs.activeTrackballId) === it.id);
        var thumbHtml = (!isPlug && it.path) ? ('<img src="' + esc(attachmentUrl(it)) + '" alt="" style="width:28px;height:28px;border-radius:50%;object-fit:cover;border:1px solid rgba(255,255,255,0.28);margin-right:6px">') : '';
        var subNm = it.subSectionId && findSubsectionById(it.subSectionId) ? (' · ' + findSubsectionById(it.subSectionId).name) : '';
        h += '<div class="theme-studio-card' + (isAct ? ' active' : '') + '">' +
          '<div class="theme-card-head"><div class="swap-row-main">' + thumbHtml +
          '<button type="button" class="badge num-btn" data-mgrnum="' + esc(it.id) + '" style="margin-right:6px">#' + it.assignedNumber + '</button>' +
          '<div><div class="swap-title">' + esc(it.name || 'Item') + '</div>' +
          '<div class="dialog-copy" style="margin:0">' + esc((it.category || (isPlug ? 'HTML5' : 'Custom')) + (it.tags ? (' · #' + it.tags) : '') + subNm) + '</div></div></div>' +
          (isPlug ? ('<button type="button" class="tax-act-btn" data-mgruse="' + esc(it.id) + '">&#9654; Launch</button>') : renderApplyCheckboxBtn('data-mgruse', it.id, isAct)) + '</div>' +
          '<div class="theme-card-acts">' +
            '<button type="button" class="tax-act-btn" data-mgrpin="' + esc(it.id) + '">Pin' + (it.pinnedSub ? ' (Sub)' : '') + '</button>' +
            '<button type="button" class="tax-act-btn" data-mgredit="' + esc(it.id) + '">Edit Info</button>' +
            '<button type="button" class="tax-act-btn danger" data-mgrdel="' + esc(it.id) + '">Delete</button>' +
          '</div></div>';
      }
      return h || '<div class="empty-state" style="padding:18px 10px"><div class="empty-icon">' + (isPlug ? '&#9654;' : '&#9737;') + '</div><h3>No ' + esc(listKey) + ' yet</h3><p>Slide down Top Slide Panel to import or configure ' + esc(listKey) + '.</p></div>';
    }

    var holder = document.createElement('div');
    holder.className = 'studio-card-list';
    holder.id = 'mgrCardsList';
    holder.innerHTML = renderCardsHtml();
    mountScrollableContent(area, holder, filtered.length);

    function bindMgrCards() {
      var uBtns = $$('[data-mgruse]', area); for (var u = 0; u < uBtns.length; u++) uBtns[u].onclick = function () {
        var id = this.getAttribute('data-mgruse');
        for (var k = 0; k < allItems.length; k++) if (allItems[k].id === id) {
          if (isPlug) { openHtml5PluginViewer(allItems[k]); return; }
          if (isCur) state.prefs.activeCursorId = id; else state.prefs.activeTrackballId = id;
          syncTrackballUi(); persist((isCur ? 'Cursor "' : 'Trackball "') + allItems[k].name + '" active.'); return;
        }
      };
      var pBtns = $$('[data-mgrpin]', area); for (var p0 = 0; p0 < pBtns.length; p0++) pBtns[p0].onclick = function () {
        var id = this.getAttribute('data-mgrpin');
        for (var k = 0; k < allItems.length; k++) if (allItems[k].id === id) {
          allItems[k].pinnedSub = !allItems[k].pinnedSub;
          persist(allItems[k].pinnedSub ? 'Pinned to Subsection.' : 'Unpinned.'); return;
        }
      };
      var nBtns = $$('[data-mgrnum]', area); for (var n = 0; n < nBtns.length; n++) nBtns[n].onclick = function () {
        var id = this.getAttribute('data-mgrnum'), ob = null;
        for (var k = 0; k < allItems.length; k++) if (allItems[k].id === id) { ob = allItems[k]; break; }
        if (!ob) return;
        showDialog({
          icon: '#', eyebrow: 'ASSIGN COUNT', title: 'Item # · ' + ob.name,
          body: '<input class="dialog-input" id="mgrNumInp" type="number" min="1" value="' + ob.assignedNumber + '">',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Swap', onClick: function () {
            var v = parseInt($('#mgrNumInp').value, 10); if (!v || v < 1) return;
            swapAssetNumber(allItems, ob, v); closeDialog(); persist('Assigned #' + v + '.');
          } }]
        });
      };
      var eBtns = $$('[data-mgredit]', area); for (var e0 = 0; e0 < eBtns.length; e0++) eBtns[e0].onclick = function () {
        var id = this.getAttribute('data-mgredit'), ob = null;
        for (var k = 0; k < allItems.length; k++) if (allItems[k].id === id) { ob = allItems[k]; break; }
        if (!ob) return;
        var sOpts = '<option value="">None (Root)</option>';
        for (var si = 0; si < subs.length; si++) sOpts += '<option value="' + esc(subs[si].id) + '">#' + (subs[si].order || (si + 1)) + ' ' + esc(subs[si].name) + '</option>';
        showDialog({
          icon: '&#9998;', eyebrow: 'EDIT DETAILS', title: ob.name || 'Item',
          body: '<input class="dialog-input" id="mgEdName" value="' + esc(ob.name || '') + '" placeholder="Name">' +
                '<input class="dialog-input" id="mgEdCat" value="' + esc(ob.category || '') + '" placeholder="Category">' +
                '<input class="dialog-input" id="mgEdTags" value="' + esc(ob.tags || '') + '" placeholder="Tags (comma separated)">' +
                '<select class="tax-select" id="mgEdSub">' + sOpts + '</select>',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Save', onClick: function () {
            ob.name = ($('#mgEdName').value || '').trim() || ob.name;
            ob.category = ($('#mgEdCat').value || '').trim();
            ob.tags = ($('#mgEdTags').value || '').trim();
            ob.subSectionId = $('#mgEdSub').value || null;
            ob.updatedAt = now();
            closeDialog(); persist('Updated "' + ob.name + '".');
          } }]
        });
        if ($('#mgEdSub')) $('#mgEdSub').value = ob.subSectionId || '';
      };
      var dBtns = $$('[data-mgrdel]', area); for (var d0 = 0; d0 < dBtns.length; d0++) dBtns[d0].onclick = function () {
        var id = this.getAttribute('data-mgrdel');
        if (isPlug && hasNative() && window.NativeNotes.removeHtmlPluginPackage) window.NativeNotes.removeHtmlPluginPackage(id);
        state[listKey] = allItems.filter(function (x) { return x.id !== id; });
        if (!isPlug && !isCur && state.prefs.activeTrackballId === id) { state.prefs.activeTrackballId = ''; syncTrackballUi(); }
        if (isCur && state.prefs.activeCursorId === id) { state.prefs.activeCursorId = ''; syncTrackballUi(); }
        persist('Removed.');
      };
    }
    bindMgrCards();

    if ($('#mgrBackSettings')) $('#mgrBackSettings').onclick = function () { view = 'more'; render(); };
    if ($('#mgrFrontBackBtn')) $('#mgrFrontBackBtn').onclick = function () { view = 'more'; render(); };
    if ($('#mgrTabTb')) $('#mgrTabTb').onclick = function () { openTopPanelAssetManager('trackballs'); };
    if ($('#mgrTabCur')) $('#mgrTabCur').onclick = function () { openTopPanelAssetManager('cursors'); };
    if ($('#mgrTbThemeChk')) $('#mgrTbThemeChk').onchange = function () { state.prefs.trackballThemeColor = !!this.checked; syncTrackballUi(); persist(); };
    if ($('#mgrTbSzRng')) $('#mgrTbSzRng').oninput = function () { state.prefs.trackballSize = parseInt(this.value, 10) || 58; if ($('#mgrTbSzVal')) $('#mgrTbSzVal').textContent = state.prefs.trackballSize + 'px'; syncTrackballUi(); };
    if ($('#mgrTbSpdRng')) $('#mgrTbSpdRng').oninput = function () { state.prefs.trackballSensitivity = parseFloat(this.value) || 2.2; if ($('#mgrTbSpdVal')) $('#mgrTbSpdVal').textContent = state.prefs.trackballSensitivity + 'x'; };
    if ($('#mgrCurSzRng')) $('#mgrCurSzRng').oninput = function () { state.prefs.cursorSize = parseInt(this.value, 10) || 26; if ($('#mgrCurSzVal')) $('#mgrCurSzVal').textContent = state.prefs.cursorSize + 'px'; syncTrackballUi(); };
    if ($('#mgrResetDefBtn')) $('#mgrResetDefBtn').onclick = function () {
      if (isCur) state.prefs.activeCursorId = ''; else state.prefs.activeTrackballId = '';
      syncTrackballUi(); persist('Using default ' + (isCur ? 'cursor.' : 'trackball.'));
    };
    if ($('#mgrPrimaryAddBtn')) $('#mgrPrimaryAddBtn').onclick = function () {
      pendingAttachmentKind = isPlug ? 'plugin-html' : (isCur ? 'cursor-img' : 'trackball-img');
      if (hasNative()) window.NativeNotes.chooseAttachment(pendingAttachmentKind);
      else showToast('Native file picker unavailable.');
    };
    if ($('#mgrSecBtn')) $('#mgrSecBtn').onclick = openQuickPluginsDialog;
    if ($('#mgrReorderBtn')) $('#mgrReorderBtn').onclick = function () { openReorderAssetListDialog(kind); };
    if ($('#mgrOrderActBtn')) $('#mgrOrderActBtn').onclick = function () { openReorderAssetListDialog(kind); };
    if ($('#mgrSearchInp')) $('#mgrSearchInp').oninput = function () {
      managerQueryMap[kind] = this.value || '';
      var l = filterItems();
      if ($('#mgrResultTotal')) $('#mgrResultTotal').textContent = l.length + ' items';
      if ($('#mgrCardsList')) { $('#mgrCardsList').innerHTML = renderCardsHtml(); bindMgrCards(); }
    };
  }

  function wireTrackballSystem() {
    var orb = $('#trackballOrb'), core = $('#trackballCore'), pBtn = $('#radialPluginsBtn'), sBtn = $('#radialSettingsBtn'), fBtn = $('#radialFloatBtn');
    var pvBack = $('#pluginViewerBack'), pvFs = $('#pluginViewerFullscreenBtn');
    var bh = $('#homeHandleBtn');
    if (bh) bh.setAttribute('title', 'Tap: Bottom Desk · Long-press: Trackball');
    var edTDrw = $('#editorToolsDrawer'), edTBtn = $('#editorToolsHandleBtn'), edTBody = $('#editorToolsBody');
    if (edTDrw && edTBtn && edTBody) {
      wireDrawerGestures(edTDrw, edTBody, edTBtn,
        function () { editorToolsOpen = true; syncEditorToolsDrawer(); },
        function () { editorToolsOpen = false; syncEditorToolsDrawer(); },
        'up', false);
      edTBtn.onclick = function (e) {
        e.preventDefault();
        if (edTDrw._usnSwiped) { edTDrw._usnSwiped = false; return; }
        editorToolsOpen = !editorToolsOpen;
        syncEditorToolsDrawer();
      };
    }
    if (pvBack) pvBack.onclick = closeHtml5PluginViewer;
    if (pvFs) pvFs.onclick = function () { pluginFullscreen = !pluginFullscreen; syncPluginFullscreen(); playUiSound('plugin_fullscreen'); };
    if (pBtn) {
      bindTapAndLongPress(pBtn, function () {
        radialOpen = false; syncTrackballUi(); playUiSound('radial_item'); openQuickPluginsDialog();
      }, function () {
        radialOpen = false; syncTrackballUi(); playUiSound('radial_item'); openTopPanelAssetManager('plugins');
      });
    }
    if (sBtn) sBtn.onclick = function (e) {
      e.preventDefault(); e.stopPropagation();
      radialOpen = false; syncTrackballUi(); playUiSound('radial_item'); openTopPanelAssetManager('trackballs');
    };
    if (fBtn) {
      var fbTimer = null, fbFired = false, fbSx = 0, fbSy = 0;
      function fbXY(ev) { return (ev.touches && ev.touches.length) ? { x: ev.touches[0].clientX, y: ev.touches[0].clientY } : { x: ev.clientX || 0, y: ev.clientY || 0 }; }
      function fbStart(ev) {
        if (ev.cancelable) ev.preventDefault();
        if (ev.stopPropagation) ev.stopPropagation();
        var pt = fbXY(ev);
        fbSx = pt.x; fbSy = pt.y; fbFired = false;
        clearTimeout(fbTimer);
        fbTimer = setTimeout(function () {
          fbFired = true;
          trackballFloatDragReady = false;
          trackballFloatPos = null;
          fBtn.classList.add('float-resetting');
          if (orb) orb.classList.add('float-resetting');
          syncTrackballUi();
          playUiSound('radial_item');
          showToast('Trackball reset to centered default position.');
          setTimeout(function () {
            radialOpen = false;
            syncTrackballUi();
          }, 260);
          setTimeout(function () {
            fBtn.classList.remove('float-resetting');
            if (orb) orb.classList.remove('float-resetting');
          }, 680);
        }, 380);
      }
      function fbMove(ev) {
        var pt = fbXY(ev);
        if ((pt.x - fbSx) * (pt.x - fbSx) + (pt.y - fbSy) * (pt.y - fbSy) > 576) clearTimeout(fbTimer);
      }
      function fbEnd(ev) {
        clearTimeout(fbTimer);
        if (!fbFired) {
          if (ev && ev.stopPropagation) ev.stopPropagation();
          radialOpen = false;
          trackballFloatDragReady = !trackballFloatDragReady;
          syncTrackballUi();
          playUiSound('radial_item');
          if (trackballFloatDragReady) showToast('Drag Trackball anywhere on screen — release to place.');
        }
        fbFired = false;
      }
      fBtn.addEventListener('touchstart', fbStart, { passive: false });
      fBtn.addEventListener('touchmove', fbMove);
      fBtn.addEventListener('touchend', fbEnd);
      fBtn.addEventListener('touchcancel', function () { clearTimeout(fbTimer); });
      fBtn.addEventListener('mousedown', fbStart);
      fBtn.addEventListener('mousemove', fbMove);
      fBtn.addEventListener('mouseup', fbEnd);
      fBtn.addEventListener('contextmenu', function (ev) { ev.preventDefault(); });
      fBtn.onclick = function (ev) {
        if (ev) { ev.preventDefault(); ev.stopPropagation(); }
      };
    }
    if (!orb) return;

    var down = false, moved = false, lpFired = false, lpTimer = null, movedResetT = null, lastTapTs = 0, lastTouchAt = 0;
    var sx = 0, sy = 0, lx = 0, ly = 0, swipeZone = '', swipeDyAccum = 0;
    function ptrXY(e) { return (e.touches && e.touches.length) ? { x: e.touches[0].clientX, y: e.touches[0].clientY } : { x: e.clientX || 0, y: e.clientY || 0 }; }
    function updateCursorFastDom() {
      var w = window.innerWidth || 360, h = window.innerHeight || 640;
      cursorX = Math.max(8, Math.min(w - 8, cursorX));
      cursorY = Math.max(8, Math.min(h - 8, cursorY));
      var curEl = $('#desktopCursor');
      if (curEl) {
        curEl.style.left = cursorX + 'px';
        curEl.style.top = cursorY + 'px';
      }
    }
    function detectCursorZone(x, y) {
      var curEl = $('#desktopCursor');
      if (curEl) curEl.style.visibility = 'hidden';
      var el = document.elementFromPoint(x, y);
      if (curEl) curEl.style.visibility = '';
      if (!el) return '';
      if ($('#topDrawer') && ($('#topDrawer') === el || $('#topDrawer').contains(el))) return 'top';
      if ($('#homeDrawer') && ($('#homeDrawer') === el || $('#homeDrawer').contains(el))) return 'home';
      if ($('#miniTheatreDrawer') && ($('#miniTheatreDrawer') === el || $('#miniTheatreDrawer').contains(el))) return 'mt';
      if ($('.overview-card') && ($('.overview-card') === el || $('.overview-card').contains(el))) return 'top';
      return '';
    }
    function onStart(e) {
      if (e.type === 'mousedown') { if (e.button !== 0 || (Date.now() - lastTouchAt < 700)) return; }
      else if (e.type === 'touchstart') { lastTouchAt = Date.now(); }
      clearTimeout(movedResetT);
      var p = ptrXY(e);
      down = true; moved = false; lpFired = false; sx = p.x; sy = p.y; lx = p.x; ly = p.y;
      swipeZone = detectCursorZone(cursorX, cursorY);
      swipeDyAccum = 0;
      clearTimeout(lpTimer);
      lpTimer = setTimeout(function () {
        if (!down || moved) return;
        lpFired = true;
        radialOpen = !radialOpen;
        syncTrackballUi();
        playUiSound('trackball_longpress');
      }, 430);
    }
    function onMove(e) {
      if (!down) return;
      if (e.type === 'mousemove' && (Date.now() - lastTouchAt < 700)) return;
      if (e.type === 'touchmove') {
        lastTouchAt = Date.now();
        if (e.touches && e.touches.length > 1) return;
      }
      var p = ptrXY(e), dxT = p.x - sx, dyT = p.y - sy;
      if (!moved && (dxT * dxT + dyT * dyT) > 36) {
        moved = true; clearTimeout(lpTimer);
        if (radialOpen) { radialOpen = false; syncTrackballUi(); }
        orb.classList.add('rolling');
      }
      if (!moved) return;
      if (e.cancelable) e.preventDefault();
      if (trackballFloatDragReady) {
        trackballFloatPos = { x: p.x, y: p.y };
        lx = p.x; ly = p.y;
        syncTrackballUi();
        return;
      }
      var spd = parseFloat(state.prefs.trackballSensitivity) || 2.2;
      var rawDx = Math.max(-40, Math.min(40, p.x - lx));
      var rawDy = Math.max(-40, Math.min(40, p.y - ly));
      var stepDx = rawDx * spd, stepDy = rawDy * spd;
      cursorX += stepDx;
      cursorY += stepDy;
      swipeDyAccum += stepDy;
      lx = p.x; ly = p.y;

      if (swipeZone === 'top') {
        if (!topDrawerOpen && swipeDyAccum > 18) { topDrawerOpen = true; syncTopDrawerState(); swipeZone = ''; }
        else if (topDrawerOpen && swipeDyAccum < -18) { topDrawerOpen = false; syncTopDrawerState(); swipeZone = ''; }
      } else if (swipeZone === 'home') {
        if (!homeDrawerOpen && swipeDyAccum < -18) { homeDrawerOpen = true; syncHomeDrawerState(); swipeZone = ''; }
        else if (homeDrawerOpen && swipeDyAccum > 18) { homeDrawerOpen = false; syncHomeDrawerState(); swipeZone = ''; }
      } else if (swipeZone === 'mt') {
        if (!miniTheatreOpen && swipeDyAccum > 18) { toggleMiniTheatreFromHandle(true); swipeZone = ''; }
        else if (miniTheatreOpen && swipeDyAccum < -18) { toggleMiniTheatreFromHandle(false); swipeZone = ''; }
      }

      if (core) {
        var ox = Math.max(-11, Math.min(11, dxT * 0.28)), oy = Math.max(-11, Math.min(11, dyT * 0.28));
        core.style.transform = 'translate(' + ox + 'px,' + oy + 'px)';
      }
      updateCursorFastDom();
      if (dragLocked) triggerCursorEventAt('mousemove', cursorX, cursorY);
    }
    function onEnd(e) {
      if (e && e.type === 'mouseup' && (Date.now() - lastTouchAt < 700)) return;
      if (e && (e.type === 'touchend' || e.type === 'touchcancel')) lastTouchAt = Date.now();
      var wasFloatingMove = !!(down && moved && trackballFloatDragReady);
      down = false; clearTimeout(lpTimer);
      orb.classList.remove('rolling');
      if (core) core.style.transform = '';
      if (moved) {
        clearTimeout(movedResetT);
        movedResetT = setTimeout(function () { moved = false; }, 160);
      }
      if (wasFloatingMove) {
        trackballFloatDragReady = false;
        syncTrackballUi();
        showToast('Trackball positioned.');
      }
    }
    window.addEventListener('blur', function () { down = false; moved = false; lpFired = false; clearTimeout(lpTimer); orb.classList.remove('rolling'); if (core) core.style.transform = ''; });
    orb.addEventListener('touchstart', onStart, { passive: false });
    orb.addEventListener('touchmove', onMove, { passive: false });
    orb.addEventListener('touchend', onEnd);
    orb.addEventListener('touchcancel', onEnd);
    orb.addEventListener('mousedown', onStart);
    document.addEventListener('mousemove', onMove);
    document.addEventListener('mouseup', onEnd);
    orb.onclick = function (e) {
      e.preventDefault(); e.stopPropagation();
      if (moved || lpFired) { moved = false; lpFired = false; return; }
      if (radialOpen) { radialOpen = false; syncTrackballUi(); playUiSound('trackball_longpress'); return; }
      if (dragLocked) {
        dragLocked = false;
        triggerCursorEventAt('mouseup', cursorX, cursorY);
        syncTrackballUi();
        showToast('Trackball drag released.');
        return;
      }
      var tNow = Date.now();
      if (tNow - lastTapTs <= 330) {
        lastTapTs = 0;
        dragLocked = true;
        triggerCursorEventAt('mousedown', cursorX, cursorY);
        syncTrackballUi();
        showToast('Trackball drag/swipe lock ON — roll to drag, tap to drop.');
        return;
      }
      lastTapTs = tNow;
      playUiSound('trackball_tap');
      triggerCursorClickAt(cursorX, cursorY);
    };
  }

  function wireHomeDrawer() {
    var drawerEl = $('#homeDrawer'), handleBtn = $('#homeHandleBtn');
    if (drawerEl && handleBtn) {
      wireDrawerGestures(drawerEl, null, handleBtn,
        function () { homeDrawerOpen = true; syncHomeDrawerState(); },
        function () { homeDrawerOpen = false; syncHomeDrawerState(); },
        'up', false);
      bindTapAndLongPress(handleBtn, function () {
        if (drawerEl._usnSwiped) { drawerEl._usnSwiped = false; return; }
        homeDrawerOpen = !homeDrawerOpen;
        syncHomeDrawerState();
      }, function () {
        if (drawerEl._usnSwiped) { drawerEl._usnSwiped = false; return; }
        toggleTrackball();
      });
    }
    wireTrackballSystem();
  }

  function splitTags(raw) {
    var list = String(raw || '').split(','), out = [];
    for (var i = 0; i < list.length; i++) {
      var s = list[i].trim();
      if (s) out.push(s);
    }
    return out;
  }

  function updateSearchScopeOptionCounts() {
    var sel = $('#searchScopeSel');
    if (!sel) return;
    var priv = isPrivateActive();
    var c = { notes: 0, articles: 0, pinned: 0, folders: 0, files: 0, drafts: 0, categories: 0, tags: 0, hidden: 0, archived: 0, trash: 0 };
    var catSet = {}, tagSet = {};
    for (var i = 0; i < state.notes.length; i++) {
      var n = state.notes[i];
      if (!!n.isPrivate !== priv) continue;
      if (n.pinned || n.pinnedNotif) if (!n.trashedAt && !n.archived && !n.hidden && !n.isDraft) c.pinned++;
      if (n.trashedAt) { c.trash++; continue; }
      if (n.archived) { c.archived++; continue; }
      if (n.hidden) { c.hidden++; continue; }
      if (n.isDraft) { c.drafts++; continue; }
      if (n.kind === 'article') c.articles++; else c.notes++;
      if (n.category) catSet[n.category.toLowerCase()] = true;
      var nTags = splitTags(n.tags);
      for (var t1 = 0; t1 < nTags.length; t1++) tagSet[nTags[t1].toLowerCase()] = true;
    }
    for (var j = 0; j < state.folders.length; j++) {
      var f = state.folders[j];
      if (!!f.isPrivate === priv) {
        if (f.pinned && !f.trashedAt && !f.archived && !f.hidden) c.pinned++;
        if (f.trashedAt) c.trash++;
        else if (f.archived) c.archived++;
        else if (f.hidden) c.hidden++;
        else {
          c.folders++;
          if (f.category) catSet[f.category.toLowerCase()] = true;
          var fTags = splitTags(f.tags);
          for (var t2 = 0; t2 < fTags.length; t2++) tagSet[fTags[t2].toLowerCase()] = true;
        }
      }
      var atts = f.attachments || [];
      for (var a = 0; a < atts.length; a++) {
        var fl = atts[a];
        if (!!fl.isPrivate !== priv || f.trashedAt) continue;
        c.files++;
        if (fl.pinned) c.pinned++;
        if (fl.category) catSet[fl.category.toLowerCase()] = true;
        var flTags = splitTags(fl.tags);
        for (var t3 = 0; t3 < flTags.length; t3++) tagSet[flTags[t3].toLowerCase()] = true;
      }
    }
    c.files = computeFilesItemsForSpace(priv, 'all').length;
    c.categories = Object.keys(catSet).length;
    c.tags = Object.keys(tagSet).length;
    var curCount = getCurrentSectionKeys().length;
    var labels = {
      current: 'Current (' + curCount + ')',
      notes: 'Notes (' + c.notes + ')',
      articles: 'Articles (' + c.articles + ')',
      pinned: 'Pinned (' + c.pinned + ')',
      folders: 'Folders (' + c.folders + ')',
      files: 'Files (' + c.files + ')',
      drafts: 'Drafts (' + c.drafts + ')',
      categories: 'Categories (' + c.categories + ')',
      tags: 'Tags (' + c.tags + ')',
      hidden: 'Hidden (' + c.hidden + ')',
      archived: 'Archive (' + c.archived + ')',
      trash: 'Trash (' + c.trash + ')'
    };
    for (var o = 0; o < sel.options.length; o++) {
      var val = sel.options[o].value;
      if (labels[val]) sel.options[o].text = labels[val];
    }
  }

  // ---- Rendering ----
  function render() {
    ensureSectionCounts();
    applyStaticTranslations();
    syncAmbienceDom();
    syncHomeDrawerState();
    syncTopDrawerState();

    var shell = $('#appShell');
    shell.setAttribute('data-view', view);
    var segs = $$('.segment');
    for (var i = 0; i < segs.length; i++) {
      var sv = segs[i].getAttribute('data-view');
      segs[i].classList.toggle('active', sv === view || (sv === 'files' && view === 'filemanager'));
    }
    syncFilesTabButtonUi();

    var isMoreOrMgr = (view === 'more' || view === 'plugins' || view === 'trackballs' || view === 'cursors');
    var inSubEditor = !!($('#editorScrim') && !$('#editorScrim').classList.contains('hidden'));
    if ($('#filterRow')) $('#filterRow').classList.toggle('hidden', false);
    if ($('#homeIconStrip')) $('#homeIconStrip').classList.toggle('hidden', false);
    $('#toolbar').classList.toggle('hidden', false);
    $('#bottomActions').classList.toggle('hidden', !inSubEditor && !!selectMode);
    $('#selectActions').classList.toggle('hidden', inSubEditor || isMoreOrMgr || !selectMode);
    for (var si0 = 0; si0 < segs.length; si0++) {
      var sv0 = segs[si0].getAttribute('data-view');
      if (isMoreOrMgr && sv0 === 'more') segs[si0].classList.add('active');
    }
    syncDockPlacement();
    $('#universalSearchBtn').classList.toggle('active', universalSearch);
    if ($('#searchScopeSel')) {
      $('#searchScopeSel').value = searchScope || 'current';
      $('#searchScopeSel').disabled = !!universalSearch;
    }
    $('#btnCatSection').classList.toggle('active', view === 'categories');
    $('#btnCatSection').classList.toggle('priv-sec', !!sectionPrivate.categories && !wholePrivate);
    $('#btnTagSection').classList.toggle('active', view === 'tags');
    $('#btnTagSection').classList.toggle('priv-sec', !!sectionPrivate.tags && !wholePrivate);

    var phKeyMap = {
      notes: 'searchNotes', articles: 'searchArticles', pinned: 'searchPinned',
      folders: 'searchFolders', files: 'searchFiles', categories: 'searchCats', tags: 'searchTags'
    };
    var phDefault = t(phKeyMap[folderId ? 'notes' : view] || 'search');
    var scPhMap = { notes: 'searchNotes', articles: 'searchArticles', pinned: 'searchPinned', folders: 'searchFolders', files: 'searchFiles', categories: 'searchCats', tags: 'searchTags' };
    var scPlaceholder = isScopedSearchActive() ? (scPhMap[searchScope] ? t(scPhMap[searchScope]) : ('Search ' + searchScope + '...')) : phDefault;
    $('#searchInput').placeholder = universalSearch ? (isPrivateActive() ? t('searchAllPriv') : t('searchAllStd')) : scPlaceholder;
    $('#searchInput').value = query;
    $('#clearSearch').classList.toggle('hidden', !query);

    var hasF = hasActiveAdvFilter() || (state.prefs.sort && state.prefs.sort !== 'recent');
    $('#sortButton').classList.toggle('active', hasF || activeDialogTriggerId === 'sortButton');
    if ($('#btnLockNow')) $('#btnLockNow').classList.toggle('active', activeDialogTriggerId === 'btnLockNow');
    if ($('#btnQuickActions')) $('#btnQuickActions').classList.toggle('active', selectedCount() > 0 || activeDialogTriggerId === 'btnQuickActions');

    updateBottomButtons();
    updateOverview();
    updateSearchScopeOptionCounts();
    if ($('#selCancelBtn span')) {
      var selTotal = selectedCount();
      $('#selCancelBtn span').textContent = selTotal ? (t('done') + ' (' + selTotal + ')') : t('done');
    }
    if ($('#selAllBtn')) {
      var secKs = selectMode ? getCurrentSectionKeys() : [], allOn = secKs.length > 0;
      for (var skIdx = 0; skIdx < secKs.length; skIdx++) if (!selectedKeys[secKs[skIdx]]) { allOn = false; break; }
      $('#selAllBtn').classList.toggle('active', allOn);
    }

    if (isUniversalSearchActive()) renderUniversalList();
    else if (isScopedSearchActive()) renderScopedList();
    else if (view === 'filemanager') renderFileManagerSection();
    else if (view === 'categories') renderTaxonomySection('categories');
    else if (view === 'tags') renderTaxonomySection('tags');
    else if (view === 'files') renderFilesSection();
    else if (view === 'notes' || view === 'articles') renderNotesOrFolder();
    else if (view === 'pinned') renderPinnedSection();
    else if (view === 'folders') renderFolders();
    else if (view === 'plugins' || view === 'trackballs' || view === 'cursors') renderAssetManagerView(view);
    else renderMore();
  }

  function renderScopedList() {
    var priv = isPrivateActive(), items = computeScopedItems(searchScope);
    renderItemGrid(t('search') + ' · ' + esc(searchScope.toUpperCase()) + ' (' + (priv ? t('priv') : t('standard')) + ')', items, priv, '', '');
  }

  function hasActiveAdvFilter() {
    return !!(advFilter.category || advFilter.tag || advFilter.dateMode !== 'all' || advFilter.timeWindow !== 'all' || advFilter.onlyAssigned);
  }

  function updateBottomButtons() {
    var sc = selectedCount();
    var btns = ['#btnAddNote', '#btnAddArticle', '#btnAddFolder', '#btnAddFile', '#btnAddImport'];
    for (var i = 0; i < btns.length; i++) {
      var el = $(btns[i]);
      if (el) el.classList.toggle('active', ('#' + activeDialogTriggerId) === btns[i]);
    }
    if ($('#selCancelBtn span')) $('#selCancelBtn span').textContent = sc ? (t('done') + ' (' + sc + ')') : t('done');
    if (typeof syncRightFloatOps === 'function') syncRightFloatOps();
    if (typeof renderTransferTile === 'function') renderTransferTile();
  }

  function fileTypeGroup(file) {
    var m = (file.mimeType || '').toLowerCase(), n = (file.name || '').toLowerCase();
    if (m.indexOf('image/') === 0 || /\.(jpe?g|png|gif|webp|bmp|svg|heic|ico)$/.test(n)) return 'images';
    if (m.indexOf('video/') === 0 || /\.(mp4|mkv|webm|avi|mov|3gp|flv|m4v)$/.test(n)) return 'videos';
    if (m.indexOf('audio/') === 0 || /\.(mp3|wav|flac|ogg|aac|m4a|opus)$/.test(n)) return 'audio';
    if (m.indexOf('pdf') >= 0 || m.indexOf('text/') === 0 || m.indexOf('word') >= 0 || m.indexOf('excel') >= 0 || m.indexOf('sheet') >= 0 || m.indexOf('powerpoint') >= 0 ||
        /\.(pdf|docx?|xlsx?|pptx?|txt|md|csv|json|xml|html?|rtf|log)$/.test(n)) return 'docs';
    if (m.indexOf('zip') >= 0 || m.indexOf('7z') >= 0 || m.indexOf('compressed') >= 0 || m.indexOf('tar') >= 0 || m.indexOf('rar') >= 0 ||
        /\.(zip|7z|rar|tar|gz|bz2|xz)$/.test(n)) return 'archives';
    return 'other';
  }

  function computeFilesItems(typeFilter) {
    var priv = isPrivateActive();
    var all = computeFilesItemsForSpace(priv, typeFilter);
    var subF = getActiveSubFilter('files');
    if (subF === '__all__') return all;
    return all.filter(function (it) {
      if (it.kind === 'sfile') return itemMatchesSubsection(it.sfile, 'files', 'sfile');
      if (it.kind === 'file') {
        if (subF === '__pinned_sub') return !!(it.file && it.file.pinnedSub);
        if (subF === '__type_files') return true;
        if (subF === '__type_folders' || subF === '__type_notes' || subF === '__type_articles') return false;
        return itemMatchesSubsection(it.folder, 'files', 'file');
      }
      return subF === '__root__';
    });
  }

  function fileItemExtLabel(fi) {
    if (fi.kind === 'fm' && fi.entry && fi.entry.isDir) return 'DIR';
    var obj = fi.kind === 'fm' ? fi.entry : (fi.kind === 'sfile' ? fi.sfile : (fi.kind === 'nasset' ? fi.asset : fi.file));
    var name = (obj && obj.name) || '';
    var dot = name.lastIndexOf('.');
    if (dot > 0 && dot < name.length - 1) return name.slice(dot + 1).toUpperCase().slice(0, 8);
    var mime = (obj && obj.mimeType) || '';
    if (mime.indexOf('/') > 0) return mime.split('/')[1].toUpperCase().slice(0, 8);
    return 'FILE';
  }

  function fileItemSearchText(fi) {
    var obj = fi.kind === 'fm' ? fi.entry : (fi.kind === 'sfile' ? fi.sfile : (fi.kind === 'nasset' ? fi.asset : fi.file));
    var numV = (fi.meta && fi.meta.assignedNumber) || (obj && obj.assignedNumber) || '';
    return (((obj && obj.name) || '') + ' ' + ((obj && obj.description) || '') + ' ' + fileItemExtLabel(fi) + ' #' + numV).toLowerCase();
  }

  function fileItemMatchesQuery(fi, eq) {
    if (!eq) return true;
    var ex = fileItemExtLabel(fi).toLowerCase();
    if (ex.indexOf(eq) === 0 || ex.indexOf(eq) >= 0) return true;
    var obj = fi.kind === 'fm' ? fi.entry : (fi.kind === 'sfile' ? fi.sfile : (fi.kind === 'nasset' ? fi.asset : fi.file));
    var nameLow = ((obj && obj.name) || '').toLowerCase();
    var words = nameLow.split(/[\s._-]+/);
    for (var w = 0; w < words.length; w++) if (words[w].indexOf(eq) === 0) return true;
    return fileItemSearchText(fi).indexOf(eq) >= 0;
  }

  function buildExtScrollChipsHtml(activePool, extCounts, extsSorted, eq) {
    var html = '<button type="button" class="subtab-btn' + (fileExtFilter === 'all' ? ' active' : '') + '" data-fext="all">All Ext (' + activePool.length + ')</button>';
    var shown = 0;
    for (var xi = 0; xi < extsSorted.length; xi++) {
      var xk = extsSorted[xi], xLow = xk.toLowerCase();
      if (eq && xLow.indexOf(eq) < 0) continue;
      shown++;
      html += '<button type="button" class="subtab-btn' + (fileExtFilter === xk ? ' active' : '') + '" data-fext="' + esc(xk) + '">' + esc(xk) + ' (' + extCounts[xk] + ')</button>';
    }
    return { html: html, shown: shown };
  }

  function filterFilesPoolByTypeAndExt(allFiles) {
    var groups = { folders: [], images: [], videos: [], docs: [], archives: [], audio: [], other: [] };
    for (var i = 0; i < allFiles.length; i++) {
      var it = allFiles[i];
      var fg = (it.kind === 'fm' && it.entry && it.entry.isDir) ? 'folders' : (it.fileGroup || fileTypeGroup(it.entry || it.file || it.sfile || it));
      it.fileGroup = fg;
      (groups[fg] || groups.other).push(it);
    }
    var activePool = (fileTypeTab === 'all') ? allFiles : (groups[fileTypeTab] || []);
    var extCounts = {}, extsSorted = [];
    for (var ei = 0; ei < activePool.length; ei++) {
      var ex = fileItemExtLabel(activePool[ei]);
      if (!extCounts[ex]) { extCounts[ex] = 0; extsSorted.push(ex); }
      extCounts[ex]++;
    }
    extsSorted.sort();
    if (fileExtFilter !== 'all' && !extCounts[fileExtFilter]) fileExtFilter = 'all';
    var eq = String(fileExtQuery || '').trim().toLowerCase();
    var filteredPool = activePool.filter(function (fi) {
      if (fileExtFilter !== 'all' && fileItemExtLabel(fi) !== fileExtFilter) return false;
      if (eq && !fileItemMatchesQuery(fi, eq)) return false;
      return true;
    });
    var pills = '<div class="sec-tax-box"><div class="sec-tax-head"><span class="sec-tax-title">Formats <span class="sec-tax-cnt">(' + allFiles.length + ')</span></span></div>' +
      '<div class="folder-subtabs">' +
      '<button class="subtab-btn' + (fileTypeTab === 'all' ? ' active' : '') + '" data-ftype="all">All (' + allFiles.length + ')</button>' +
      (groups.folders.length ? ('<button class="subtab-btn' + (fileTypeTab === 'folders' ? ' active' : '') + '" data-ftype="folders">Folders (' + groups.folders.length + ')</button>') : '') +
      '<button class="subtab-btn' + (fileTypeTab === 'images' ? ' active' : '') + '" data-ftype="images">Images (' + groups.images.length + ')</button>' +
      '<button class="subtab-btn' + (fileTypeTab === 'videos' ? ' active' : '') + '" data-ftype="videos">Videos (' + groups.videos.length + ')</button>' +
      '<button class="subtab-btn' + (fileTypeTab === 'docs' ? ' active' : '') + '" data-ftype="docs">Docs (' + groups.docs.length + ')</button>' +
      '<button class="subtab-btn' + (fileTypeTab === 'archives' ? ' active' : '') + '" data-ftype="archives">Archives (' + groups.archives.length + ')</button>' +
      '<button class="subtab-btn' + (fileTypeTab === 'audio' ? ' active' : '') + '" data-ftype="audio">Audio (' + groups.audio.length + ')</button>' +
      '<button class="subtab-btn' + (fileTypeTab === 'other' ? ' active' : '') + '" data-ftype="other">Other (' + groups.other.length + ')</button>' +
    '</div></div>';
    if (activePool.length) {
      var chipRes = buildExtScrollChipsHtml(activePool, extCounts, extsSorted, eq);
      var extHtml = '<div class="sec-tax-box"><div class="sec-tax-head"><span class="sec-tax-title">Subformats / Extensions <span class="sec-tax-cnt" id="extMatchCnt">(' + chipRes.shown + ')</span></span></div>' +
        '<div class="file-ext-bar">' +
        '<input class="dialog-input file-ext-search" id="fileExtSearchInp" placeholder="Search ext/name..." value="' + esc(fileExtQuery || '') + '" autocomplete="off">' +
        '<div class="file-ext-scroll" id="fileExtScroll">' + chipRes.html + '</div></div></div>';
      pills += extHtml;
    }
    return { filteredPool: filteredPool, pillsHtml: pills, activePool: activePool, extCounts: extCounts, extsSorted: extsSorted };
  }

  function renderFileCardItem(fi, priv) {
    if (fi.kind === 'fm') return renderDeviceFmCard(fi.entry, fi.meta, priv);
    if (fi.kind === 'sfile') return renderStandaloneFileCard(fi.sfile, priv, fi.originLabel);
    if (fi.kind === 'nasset') return renderNoteAssetFileCard(fi.note, fi.asset, priv, fi.originLabel);
    return renderFileCard(fi.folder, fi.file, priv, fi.originLabel);
  }

  function buildOrganizedFilesHtml(filteredPool, priv) {
    var html = '';
    if (fileTypeTab === 'all' && fileExtFilter === 'all') {
      html += '<div class="note-grid" style="margin-bottom:6px">';
      for (var u = 0; u < filteredPool.length; u++) html += renderFileCardItem(filteredPool[u], priv);
      html += '</div>';
      return html;
    }
    var grpLbl = fileTypeTab !== 'all' ? fileTypeTab.toUpperCase() : fileExtFilter;
    var byExt = {}, extOrder = [];
    for (var fi = 0; fi < filteredPool.length; fi++) {
      var exLbl = fileItemExtLabel(filteredPool[fi]);
      if (!byExt[exLbl]) { byExt[exLbl] = []; extOrder.push(exLbl); }
      byExt[exLbl].push(filteredPool[fi]);
    }
    extOrder.sort();
    for (var eo = 0; eo < extOrder.length; eo++) {
      var exK = extOrder[eo], exArr = byExt[exK];
      html += '<div class="pinned-group-head"><span>' + esc(grpLbl + ' · .' + exK) + '</span><b>' + exArr.length + '</b></div><div class="note-grid" style="margin-bottom:6px">';
      for (var exIdx = 0; exIdx < exArr.length; exIdx++) html += renderFileCardItem(exArr[exIdx], priv);
      html += '</div>';
    }
    return html;
  }

  function wireFileOrgControls(orgRes, onLiveExtRefresh) {
    var fBtns = $$('[data-ftype]');
    for (var b = 0; b < fBtns.length; b++) fBtns[b].onclick = function () { fileTypeTab = this.getAttribute('data-ftype') || 'all'; fileExtFilter = 'all'; render(); };
    function bindExtBtns() {
      var eBtns = $$('[data-fext]');
      for (var eb = 0; eb < eBtns.length; eb++) eBtns[eb].onclick = function () { fileExtFilter = this.getAttribute('data-fext') || 'all'; render(); };
    }
    bindExtBtns();
    if ($('#fileExtSearchInp')) $('#fileExtSearchInp').oninput = function () {
      fileExtQuery = this.value || '';
      if (orgRes && typeof onLiveExtRefresh === 'function') {
        var eq = String(fileExtQuery || '').trim().toLowerCase();
        var chipRes = buildExtScrollChipsHtml(orgRes.activePool, orgRes.extCounts, orgRes.extsSorted, eq);
        if ($('#fileExtScroll')) {
          $('#fileExtScroll').innerHTML = chipRes.html;
          bindExtBtns();
        }
        if ($('#extMatchCnt')) $('#extMatchCnt').textContent = '(' + chipRes.shown + ')';
        var newPool = orgRes.activePool.filter(function (fi) {
          if (fileExtFilter !== 'all' && fileItemExtLabel(fi) !== fileExtFilter) return false;
          if (eq && !fileItemMatchesQuery(fi, eq)) return false;
          return true;
        });
        onLiveExtRefresh(newPool);
        return;
      }
      render(); var inp = $('#fileExtSearchInp'); if (inp) { inp.focus(); inp.setSelectionRange(inp.value.length, inp.value.length); }
    };
  }

  function renderFilesSection() {
    var priv = isPrivateActive(), allFilesRaw = computeFilesItems('all');
    var scTaxKey = activeSecTaxKey(), taxHtml = renderSectionTaxBlocksHtml(scTaxKey, allFilesRaw, priv);
    var allFiles = allFilesRaw.filter(function (fi) { return itemMatchesSectionTax(fi, scTaxKey); });
    var subHtml = renderSubsectionBar('files', priv);
    var res = filterFilesPoolByTypeAndExt(allFiles);
    var filteredPool = res.filteredPool, pills = subHtml + taxHtml + res.pillsHtml;

    var area = $('#contentArea'), liveFilesPool = filteredPool.slice();
    var secReorderBtn = '<button class="subtab-btn reorder-pill-btn' + (activeDialogTriggerId === 'btnReorderFilesSec' ? ' active' : '') + '" id="btnReorderFilesSec" style="margin-left:7px">&#8645; ' + esc(t('reorder')) + '</button>';
    if (filteredPool.length) {
      var titleSuffix = fileTypeTab !== 'all' ? (' · ' + fileTypeTab.toUpperCase()) : '';
      setTopSlideContent('<div class="content-heading"><div class="content-heading-left"><h2>' + esc((priv ? t('priv') + ' ' : '') + t('files') + titleSuffix) + '</h2>' + secReorderBtn + '</div><span class="result-total">' + filteredPool.length + ' items</span></div>' + pills);
      area.innerHTML = '';
      var holder = document.createElement('div');
      holder.innerHTML = buildOrganizedFilesHtml(filteredPool, priv);
      mountScrollableContent(area, holder, filteredPool.length);
    } else {
      renderItemGrid((priv ? t('priv') + ' ' : '') + t('files'), [], priv, '', 'Files created or imported in any section, folder, or note appear here organized by type & extension.', null, pills);
    }
    if ($('#btnReorderFilesSec')) $('#btnReorderFilesSec').onclick = function () {
      activeDialogTriggerId = this.id; this.classList.add('active');
      if (liveFilesPool.length < 2) { showToast('Add 2+ files to reorder.'); return; }
      openReorderSectionDialog(liveFilesPool);
    };
    wireSubsectionBar('files');
    wireSectionTaxBlocks(scTaxKey, priv, allFilesRaw);
    wireFileOrgControls(res, function (newPool) {
      liveFilesPool = newPool;
      var cntEl = $('#topDrawerBody .result-total');
      if (cntEl) cntEl.textContent = newPool.length + ' items';
      area.innerHTML = '';
      if (newPool.length) {
        var h2 = document.createElement('div');
        h2.innerHTML = buildOrganizedFilesHtml(newPool, priv);
        mountScrollableContent(area, h2, newPool.length);
      } else {
        var em = document.createElement('div'); em.className = 'empty-state';
        em.innerHTML = '<div class="empty-icon">&#128193;</div><h3>No matching files</h3><p>Try another extension or search letter.</p>';
        area.appendChild(em);
      }
    });
  }

  function renderUniversalList() {
    var priv = isPrivateActive(), items = computeUniversalItems();
    renderItemGrid(t('global') + ' ' + t('search') + ' (' + (priv ? t('priv') : t('standard')) + ')', items, priv, '', '');
  }

  function removeTaxonomyValues(mode, valuesToRemove) {
    if (!valuesToRemove || !valuesToRemove.length) return 0;
    var priv = isPrivateActive(), lookup = {}, touched = 0, ts = now();
    for (var v = 0; v < valuesToRemove.length; v++) {
      var lv = String(valuesToRemove[v] || '').trim().toLowerCase();
      if (lv) lookup[lv] = true;
    }
    function scrubItem(item) {
      if (!item || !!item.isPrivate !== priv) return false;
      if (mode === 'categories') {
        var c = (item.category || '').trim().toLowerCase();
        if (c && lookup[c]) { item.category = ''; item.updatedAt = ts; return true; }
      } else {
        if (!item.tags) return false;
        var parts = item.tags.split(','), kept = [], changed = false;
        for (var p = 0; p < parts.length; p++) {
          var s = parts[p].trim();
          if (!s) continue;
          if (lookup[s.toLowerCase()]) changed = true;
          else kept.push(s);
        }
        if (changed) { item.tags = kept.join(', '); item.updatedAt = ts; return true; }
      }
      return false;
    }
    for (var i = 0; i < state.notes.length; i++) if (!state.notes[i].trashedAt && scrubItem(state.notes[i])) touched++;
    for (var j = 0; j < state.folders.length; j++) {
      var f = state.folders[j];
      if (!f.trashedAt && scrubItem(f)) touched++;
      var atts = f.attachments || [];
      for (var a = 0; a < atts.length; a++) if (scrubItem(atts[a])) touched++;
    }
    var rSfs = state.files || [];
    for (var rsi = 0; rsi < rSfs.length; rsi++) if (!rSfs[rsi].trashedAt && scrubItem(rSfs[rsi])) touched++;
    var tm = ensureTaxMetaStore(), bkt = tm[taxMetaBucket(mode, priv)];
    if (bkt) for (var lk in lookup) if (lookup.hasOwnProperty(lk) && bkt[lk]) delete bkt[lk];
    return touched;
  }

  function openManageTaxonomyDialog(mode) {
    var res = computeCategoryOrTagItems(mode), keys = Object.keys(res.taxonomy).sort();
    var isCat = mode === 'categories', labelSingle = isCat ? 'Category' : 'Tag', labelPlural = isCat ? 'Categories' : 'Tags';
    if (!keys.length) { showToast('No ' + labelPlural.toLowerCase() + ' to manage.'); return; }
    var rows = '';
    for (var i = 0; i < keys.length; i++) {
      var k = keys[i];
      rows += '<label class="toggle-row"><span>' + (isCat ? '' : '#') + esc(k) + ' <b style="opacity:0.7">(' + res.taxonomy[k] + ')</b></span><input type="checkbox" class="tax-rm-chk" value="' + esc(k) + '"></label>';
    }
    showDialog({
      dialogId: 'tax-manage:' + mode,
      icon: isCat ? '&#9635;' : '#',
      eyebrow: 'REMOVE ' + labelPlural.toUpperCase(),
      title: 'Manage ' + labelPlural,
      body: '<p class="dialog-copy">Select ' + labelPlural.toLowerCase() + ' to remove across ' + (isPrivateActive() ? 'Private' : 'Standard') + ' items (your notes, folders &amp; files remain intact).</p>' +
            '<div class="trash-folder-list" style="max-height:48vh">' + rows + '</div>',
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Remove Selected', danger: true, onClick: function () {
          var chks = $$('.tax-rm-chk'), picks = [];
          for (var c = 0; c < chks.length; c++) if (chks[c].checked) picks.push(chks[c].value);
          if (!picks.length) { showToast('Select at least one ' + labelSingle.toLowerCase() + '.'); return; }
          var nTouched = removeTaxonomyValues(mode, picks);
          if (isCat) { for (var p = 0; p < picks.length; p++) if (activeCatFilter.toLowerCase() === picks[p].toLowerCase()) activeCatFilter = ''; }
          else { for (var q = 0; q < picks.length; q++) if (activeTagFilter.toLowerCase() === picks[q].toLowerCase()) activeTagFilter = ''; }
          closeDialog();
          persist('Removed ' + picks.length + ' ' + (picks.length === 1 ? labelSingle : labelPlural).toLowerCase() + ' (' + nTouched + ' updated).');
        } }
      ]
    });
  }

  function renderTaxPinCard(item, priv) {
    var m = item.meta || {}, isCat = item.taxMode === 'categories';
    var badges = '<span class="badge num-btn" style="pointer-events:none">' + esc('#' + (m.assignedNumber || '-')) + '</span>';
    badges += '<span class="badge type-badge">' + (isCat ? SVG_CAT : SVG_TAG) + (isCat ? 'Category' : 'Tag') + '</span>';
    if (priv) badges += '<span class="badge priv">Private</span>';
    if (m.pinned) badges += '<span class="badge pin">' + SVG_PIN + 'PIN</span>';
    if (m.pinnedNotif) badges += '<span class="badge notif icon-only-badge" title="Pinned to Notification Bar">' + SVG_BELL + '</span>';
    return '<article class="note-card" data-tax-card="' + esc(item.key) + '">' +
      '<div class="card-top"><div class="card-badges">' + badges + '</div>' +
      '<button class="card-menu" data-tax-menu="' + esc(item.key) + '" aria-label="Tax actions">&#8942;</button></div>' +
      '<h3>' + (isCat ? '' : '#') + esc(m.name || item.title) + '</h3>' +
      '<div class="note-preview">Tap to filter items under this ' + (isCat ? 'category' : 'tag') + '.</div>' +
      '<div class="card-bottom"><span>' + (isCat ? 'Category' : 'Tag') + '</span><span>Pinned</span></div></article>';
  }

  function openTaxCardActions(taxKeyFull) {
    var parts = String(taxKeyFull || '').split(':'), isCat = parts[0] === 'cat';
    var mode = isCat ? 'categories' : 'tags', rawKey = parts.slice(1).join(':'), priv = isPrivateActive();
    var mObj = getTaxMetaObj(mode, rawKey, priv); if (!mObj) return;
    var label = (isCat ? '' : '#') + (mObj.name || rawKey);
    var opts = [
      ['open', SVG_CAT, 'Open ' + (isCat ? 'Category' : 'Tag'), 'full-span'],
      ['pinopt', SVG_PIN, 'Pin Options', (mObj.pinned || mObj.pinnedNotif) ? 'active-opt' : ''],
      ['assign', SVG_EDIT_SM, 'Assign # (#' + (mObj.assignedNumber || '-') + ')', ''],
      ['remove', SVG_DEL, 'Remove ' + (isCat ? 'Category' : 'Tag'), 'danger full-span']
    ];
    var html = '<div class="action-hub-grid">';
    for (var i = 0; i < opts.length; i++) html += '<button class="action-hub-btn ' + opts[i][3] + '" data-ta="' + opts[i][0] + '">' + opts[i][1] + '<span>' + opts[i][2] + '</span></button>';
    html += '</div>';
    showDialog({
      dialogId: 'tax-actions:' + taxKeyFull,
      reopen: function () { openTaxCardActions(taxKeyFull); },
      icon: isCat ? '&#9635;' : '#', eyebrow: isCat ? 'CATEGORY ACTIONS' : 'TAG ACTIONS', title: label, body: html,
      actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
    var btns = $$('[data-ta]');
    for (var b = 0; b < btns.length; b++) btns[b].onclick = function () {
      var a = this.getAttribute('data-ta');
      if (a === 'open') {
        closeDialog();
        if (isCat) { view = 'categories'; activeCatFilter = mObj.name || rawKey; }
        else { view = 'tags'; activeTagFilter = mObj.name || rawKey; }
        render(); return;
      }
      if (a === 'pinopt') { openPinOptionsDialog(mObj, isCat ? 'cat' : 'tag'); return; }
      if (a === 'assign') { openAssignTaxNumberDialog(mode, mObj, priv); return; }
      if (a === 'remove') {
        removeTaxonomyValues(mode, [mObj.name || rawKey]);
        mObj.pinned = false; mObj.pinnedNotif = false;
        closeDialog(); persist('Removed ' + label + '.');
      }
    };
  }

  function openAssignTaxNumberDialog(mode, mObj, priv) {
    showDialog({
      dialogId: 'assign-tax-num',
      icon: '#', eyebrow: 'ASSIGN COUNT', title: 'Set # Count · ' + (mObj.name || ''),
      body: '<input class="dialog-input" id="assignTaxNumInp" type="number" min="1" value="' + esc(mObj.assignedNumber || '') + '" placeholder="Enter count number">' +
            '<p class="dialog-copy">Swaps numbers cleanly within ' + (mode === 'categories' ? 'Categories' : 'Tags') + '.</p>',
      actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Apply Swap', primary: true, onClick: function () {
        var v = parseInt($('#assignTaxNumInp').value, 10); if (isNaN(v) || v < 1) { showToast('Enter 1 or higher.'); return; }
        swapTaxNumber(mode, priv, mObj, v);
        closeDialog(); persist('Assigned #' + v + '.');
      } }]
    });
  }

  function openCreateTaxonomyDialog(mode) {
    var priv = isPrivateActive(), isCat = mode === 'categories', lbl = isCat ? 'Category' : 'Tag';
    showDialog({
      dialogId: 'create-tax:' + mode,
      icon: isCat ? '&#9635;' : '#', eyebrow: 'NEW ' + lbl.toUpperCase(), title: 'Add ' + lbl,
      body: '<p class="dialog-copy">Create a ' + lbl.toLowerCase() + ' right here, then tap + Note, + Article, + Folder, + File, or + Import below to add items directly inside it across sections.</p>' +
            '<input class="dialog-input" id="newTaxNameInp" maxlength="40" placeholder="' + lbl + ' name">',
      actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Create', primary: true, onClick: function () {
        var name = ($('#newTaxNameInp').value || '').trim();
        if (!name) { showToast('Enter a ' + lbl.toLowerCase() + ' name.'); return; }
        var obj = getTaxMetaObj(mode, name, priv);
        if (obj) {
          obj.name = name;
          var res = computeCategoryOrTagItems(mode);
          ensureTaxNumbers(mode, res.taxonomy, priv);
        }
        if (isCat) activeCatFilter = name; else activeTagFilter = name;
        closeDialog();
        persist(lbl + ' "' + name + '" ready — create items inside it below.');
      } }]
    });
    setTimeout(function () { if ($('#newTaxNameInp')) $('#newTaxNameInp').focus(); }, 60);
  }

  function openReorderTaxonomyDialog(mode) {
    var priv = isPrivateActive(), res = computeCategoryOrTagItems(mode);
    var objs = ensureTaxNumbers(mode, res.taxonomy, priv).slice(), isCat = mode === 'categories';
    var sortDir = reorderSortDir['tax:' + mode] || 'asc';
    objs.sort(function (a, b) {
      return sortDir === 'desc' ? ((b.assignedNumber || 0) - (a.assignedNumber || 0)) : ((a.assignedNumber || 0) - (b.assignedNumber || 0));
    });
    var rows = '';
    for (var k = 0; k < objs.length; k++) {
      var o = objs[k], key = (o.name || '').toLowerCase(), pickedCls = swapPickedId === key ? ' swap-picked' : '';
      rows += '<div class="swap-row' + pickedCls + '" data-tswap-pick="' + esc(key) + '" data-rsearch="' + esc('#' + o.assignedNumber + ' ' + o.name) + '">' +
        '<div class="swap-row-main"><span class="drag-grip" data-drag-grip="1" title="Drag to reorder">&#8942;&#8942;</span><span class="swap-rank">#' + o.assignedNumber + '</span>' +
        '<input type="number" min="1" class="reorder-pos-inp" data-rpos-key="' + esc(key) + '" value="' + o.assignedNumber + '" title="Enter position">' +
        '<span class="swap-title">' + (isCat ? '' : '#') + esc(o.name) + ' (' + (res.taxonomy[o.name] || 0) + ')</span></div>' +
        '<div class="swap-btns"><button type="button" data-tswap-up="' + esc(key) + '">&#9650;</button><button type="button" data-tswap-dn="' + esc(key) + '">&#9660;</button></div></div>';
    }
    showDialog({
      dialogId: 'reorder-tax:' + mode,
      reopen: function () { openReorderTaxonomyDialog(mode); },
      icon: '&#8645;', eyebrow: 'DRAG OR TAP TO REORDER', title: 'Reorder ' + (isCat ? 'Categories' : 'Tags'),
      body: buildReorderToolbarHtml('tax', sortDir) +
            '<p class="dialog-copy">' + (swapPickedId ? 'Tap another row to swap numbers.' : 'Drag &#8942;&#8942;, enter # position, or tap two rows.') + '</p><div class="trash-folder-list" id="taxReorderList">' + (rows || '<p class="dialog-copy">Nothing to reorder.</p>') + '</div>',
      actions: [{ label: 'Done', primary: true, onClick: function () { swapPickedId = null; closeDialog(); persist('Order updated.'); } }]
    });
    wireDragReorder('#taxReorderList', '[data-tswap-pick]', function (fromIdx, toIdx) {
      var moved = objs.splice(fromIdx, 1)[0];
      objs.splice(toIdx, 0, moved);
      for (var n = 0; n < objs.length; n++) objs[n].assignedNumber = n + 1;
      reorderSortDir['tax:' + mode] = 'asc';
      swapPickedId = null; openReorderTaxonomyDialog(mode);
    });
    wireReorderToolbar('tax', '#taxReorderList', '[data-tswap-pick]', function (dir) {
      reorderSortDir['tax:' + mode] = dir;
      openReorderTaxonomyDialog(mode);
    }, function (lk, targetPos) {
      var obj = null; for (var i = 0; i < objs.length; i++) if ((objs[i].name || '').toLowerCase() === lk) { obj = objs[i]; break; }
      if (obj) { swapTaxNumber(mode, priv, obj, targetPos); reorderSortDir['tax:' + mode] = 'asc'; playUiSound('reorder'); }
      openReorderTaxonomyDialog(mode);
    });
    function byK(lk) { for (var i = 0; i < objs.length; i++) if ((objs[i].name || '').toLowerCase() === lk) return objs[i]; return null; }
    function swp(aK, bK) { var a = byK(aK), b = byK(bK); if (!a || !b) return; var tmp = a.assignedNumber; a.assignedNumber = b.assignedNumber; b.assignedNumber = tmp; }
    var picks = $$('[data-tswap-pick]');
    for (var p = 0; p < picks.length; p++) picks[p].onclick = function (e) {
      if (e.target.tagName === 'BUTTON' || e.target.tagName === 'INPUT') return;
      var k = this.getAttribute('data-tswap-pick');
      if (!swapPickedId) swapPickedId = k;
      else if (swapPickedId === k) swapPickedId = null;
      else { swp(swapPickedId, k); swapPickedId = null; }
      openReorderTaxonomyDialog(mode);
    };
    var ups = $$('[data-tswap-up]'); for (var u = 0; u < ups.length; u++) ups[u].onclick = function (e) {
      e.stopPropagation(); var k = this.getAttribute('data-tswap-up');
      for (var i = 1; i < objs.length; i++) if ((objs[i].name || '').toLowerCase() === k) { swp(k, (objs[i - 1].name || '').toLowerCase()); break; }
      swapPickedId = null; openReorderTaxonomyDialog(mode);
    };
    var dns = $$('[data-tswap-dn]'); for (var d = 0; d < dns.length; d++) dns[d].onclick = function (e) {
      e.stopPropagation(); var k = this.getAttribute('data-tswap-dn');
      for (var i = 0; i < objs.length - 1; i++) if ((objs[i].name || '').toLowerCase() === k) { swp(k, (objs[i + 1].name || '').toLowerCase()); break; }
      swapPickedId = null; openReorderTaxonomyDialog(mode);
    };
  }

  function buildTaxSelectOptionsHtml(mode, taxObjs, taxonomy, totalLen, qText) {
    var isCat = mode === 'categories', ql = String(qText || '').trim().toLowerCase();
    var opts = '<option value="">All ' + (isCat ? t('cats') : t('tagsSec')) + ' (' + taxObjs.length + ' · ' + totalLen + ' items)</option>';
    for (var i = 0; i < taxObjs.length; i++) {
      var to = taxObjs[i], k = to.name;
      var lbl = '#' + to.assignedNumber + ' · ' + (isCat ? '' : '#') + k + ' (' + (taxonomy[k] || 0) + ')';
      if (ql && lbl.toLowerCase().indexOf(ql) < 0) continue;
      opts += '<option value="' + esc(k) + '">' + esc(lbl) + '</option>';
    }
    return opts;
  }

  function renderTaxonomySection(mode) {
    var priv = isPrivateActive(), res = computeCategoryOrTagItems(mode);
    var taxObjs = ensureTaxNumbers(mode, res.taxonomy, priv), isCat = mode === 'categories';
    var keys = []; for (var tx = 0; tx < taxObjs.length; tx++) keys.push(taxObjs[tx].name);
    var activeVal = isCat ? activeCatFilter : activeTagFilter;
    if (activeVal) {
      var foundKey = false;
      for (var fx = 0; fx < keys.length; fx++) if (keys[fx].toLowerCase() === activeVal.toLowerCase()) { foundKey = true; break; }
      if (!foundKey) { activeVal = ''; if (isCat) activeCatFilter = ''; else activeTagFilter = ''; }
    }
    var activeMeta = activeVal ? getTaxMetaObj(mode, activeVal, priv) : null;
    var opts = buildTaxSelectOptionsHtml(mode, taxObjs, res.taxonomy, res.items.length, activeTaxSearch);
    var taxPills = '';
    if (taxObjs.length) {
      taxPills = '<div class="subsec-bar-wrap"><div class="subsec-bar" id="taxChipStrip">' +
        '<button type="button" class="subsec-chip' + (!activeVal ? ' active' : '') + '" data-taxpick="">All</button>';
      for (var tp = 0; tp < taxObjs.length; tp++) {
        var to = taxObjs[tp], onT = activeVal && to.name.toLowerCase() === activeVal.toLowerCase();
        taxPills += '<button type="button" class="subsec-chip' + (onT ? ' active' : '') + '" data-taxpick="' + esc(to.name) + '"><b>#' + to.assignedNumber + '</b> ' + (isCat ? '' : '#') + esc(to.name) + ' (' + (res.taxonomy[to.name] || 0) + ')</button>';
      }
      taxPills += '</div><div class="subsec-fixed-btns"><button type="button" class="subsec-chip add-chip" data-tax-add="1" title="Add ' + (isCat ? 'Category' : 'Tag') + '">+</button></div></div>';
    }
    var barHtml =
      '<div class="tax-bar">' +
        '<div class="tax-search-row">' +
          '<input class="dialog-input" id="taxQuickSearch" placeholder="Search ' + (isCat ? 'category' : 'tag') + '..." value="' + esc(activeTaxSearch || '') + '" autocomplete="off">' +
          '<select class="tax-select" id="taxFilterSel" aria-label="Select ' + (isCat ? 'category' : 'tag') + '">' + opts + '</select>' +
        '</div>' +
        '<div class="tax-tools-row">' +
          '<button class="tax-act-btn active" id="taxAddBtn" type="button" title="Add ' + (isCat ? 'Category' : 'Tag') + '">+ ' + (isCat ? 'Category' : 'Tag') + '</button>' +
          (activeMeta ? '<button class="tax-act-btn" id="taxAssignNumBtn" type="button" title="Assign # Count">#' + (activeMeta.assignedNumber || '-') + '</button>' : '') +
          (activeMeta ? '<button class="tax-act-btn' + ((activeMeta.pinned || activeMeta.pinnedNotif) ? ' active' : '') + '" id="taxPinOneBtn" type="button" title="Pin ' + (isCat ? 'Category' : 'Tag') + '">' + SVG_PIN + '<span>Pin</span></button>' : '') +
          (keys.length > 1 ? '<button class="tax-act-btn reorder-pill-btn' + (activeDialogTriggerId === 'taxReorderBtn' ? ' active' : '') + '" id="taxReorderBtn" type="button" title="Reorder">' + SVG_REORDER + '<span>Reorder</span></button>' : '') +
          (keys.length ? '<button class="tax-act-btn" id="taxManageBtn" type="button" title="Manage">' + SVG_EDIT_SM + '<span>Manage</span></button>' : '') +
          (activeVal ? '<button class="tax-act-btn danger" id="taxRemoveOneBtn" type="button" title="Remove">' + SVG_DEL + '<span>Remove</span></button>' : '') +
        '</div>' +
      '</div>';
    var subBarHtml = renderSubsectionBar(mode, priv);
    var combinedBarHtml = subBarHtml + taxPills + barHtml;
    var emptyTaxMsg = activeVal
      ? ('Empty ' + (isCat ? 'Category' : 'Tag') + ' "' + activeVal + '" — tap + Note, + Article, + Folder, + File, or + Import below to create inside it.')
      : (isCat ? 'Tap + to add a Category right here, or set a Category on any Note, Article, Folder, or File.' : 'Tap + to add a Tag right here, or add Tags on any Note, Article, Folder, or File.');
    renderItemGrid((priv ? t('priv') + ' ' : '') + (activeVal ? ((isCat ? '' : '#') + activeVal) : (isCat ? t('cats') : t('tagsSec'))), res.items, priv, '', emptyTaxMsg, null, combinedBarHtml);
    wireSubsectionBar(mode);
    var addTaxBtns = $$('[data-tax-add], #taxAddBtn');
    for (var at = 0; at < addTaxBtns.length; at++) addTaxBtns[at].onclick = function () { openCreateTaxonomyDialog(mode); };
    var tPicks = $$('[data-taxpick]');
    for (var tk = 0; tk < tPicks.length; tk++) tPicks[tk].onclick = function () {
      var v = this.getAttribute('data-taxpick') || '';
      if (isCat) activeCatFilter = v; else activeTagFilter = v;
      render();
    };
    if ($('#taxQuickSearch')) {
      $('#taxQuickSearch').oninput = function () {
        activeTaxSearch = this.value || '';
        if ($('#taxFilterSel')) {
          $('#taxFilterSel').innerHTML = buildTaxSelectOptionsHtml(mode, taxObjs, res.taxonomy, res.items.length, activeTaxSearch);
          $('#taxFilterSel').value = activeVal || '';
        }
      };
    }
    if ($('#taxFilterSel')) {
      $('#taxFilterSel').value = activeVal || '';
      $('#taxFilterSel').onchange = function () {
        var v = this.value || '';
        if (isCat) activeCatFilter = v; else activeTagFilter = v;
        render();
      };
    }
    if ($('#taxAssignNumBtn') && activeMeta) $('#taxAssignNumBtn').onclick = function () { openAssignTaxNumberDialog(mode, activeMeta, priv); };
    if ($('#taxPinOneBtn') && activeMeta) $('#taxPinOneBtn').onclick = function () { openPinOptionsDialog(activeMeta, isCat ? 'cat' : 'tag'); };
    if ($('#taxReorderBtn')) $('#taxReorderBtn').onclick = function () { activeDialogTriggerId = this.id; this.classList.add('active'); openReorderTaxonomyDialog(mode); };
    if ($('#taxRemoveOneBtn')) $('#taxRemoveOneBtn').onclick = function () {
      var label = (isCat ? '' : '#') + activeVal;
      showDialog({
        icon: '&times;', eyebrow: 'REMOVE ' + (isCat ? 'CATEGORY' : 'TAG'), title: 'Remove ' + label + '?',
        body: '<p class="dialog-copy">Clears <b>' + esc(label) + '</b> from all matching items in ' + (priv ? 'Private' : 'Standard') + ' space without deleting your notes or files.</p>',
        actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Remove', danger: true, onClick: function () {
          removeTaxonomyValues(mode, [activeVal]);
          if (activeMeta) { activeMeta.pinned = false; activeMeta.pinnedNotif = false; }
          if (isCat) activeCatFilter = ''; else activeTagFilter = '';
          closeDialog();
          persist('Removed ' + label + '.');
        } }]
      });
    };
    if ($('#taxManageBtn')) $('#taxManageBtn').onclick = function () { openManageTaxonomyDialog(mode); };
  }

  function renderPinnedSection() {
    var priv = isPrivateActive(), allPinnedRaw = computePinnedSectionItems();
    var scTaxKey = activeSecTaxKey(), taxHtml = renderSectionTaxBlocksHtml(scTaxKey, allPinnedRaw, priv);
    var allPinned = allPinnedRaw.filter(function (pi) { return itemMatchesSectionTax(pi, scTaxKey); });
    var subBarHtml = renderSubsectionBar('pinned', priv);
    var pNotes = [], pFolders = [], pFiles = [], pTax = [];
    for (var i = 0; i < allPinned.length; i++) {
      var it = allPinned[i];
      if (it.kind === 'folder') pFolders.push(it);
      else if (it.kind === 'file' || it.kind === 'sfile') pFiles.push(it);
      else if (it.kind === 'cat' || it.kind === 'tag') pTax.push(it);
      else pNotes.push(it);
    }
    var pills = subBarHtml + taxHtml + '<div class="folder-subtabs" style="margin:0 0 6px">' +
      '<button class="subtab-btn' + (pinnedSubTab === 'all' ? ' active' : '') + '" data-pintab="all">All (' + allPinned.length + ')</button>' +
      '<button class="subtab-btn' + (pinnedSubTab === 'notes' ? ' active' : '') + '" data-pintab="notes">Notes (' + pNotes.length + ')</button>' +
      '<button class="subtab-btn' + (pinnedSubTab === 'folders' ? ' active' : '') + '" data-pintab="folders">Folders (' + pFolders.length + ')</button>' +
      '<button class="subtab-btn' + (pinnedSubTab === 'files' ? ' active' : '') + '" data-pintab="files">Files (' + pFiles.length + ')</button>' +
      (pTax.length ? ('<button class="subtab-btn' + (pinnedSubTab === 'tax' ? ' active' : '') + '" data-pintab="tax">Cats/Tags (' + pTax.length + ')</button>') : '') +
    '</div>';
    var reorderBtn = '<button class="subtab-btn reorder-pill-btn' + (activeDialogTriggerId === 'btnReorderPinned' ? ' active' : '') + '" id="btnReorderPinned" style="margin-left:8px">&#8645; ' + esc(t('reorder')) + '</button>';

    if (pinnedSubTab !== 'all') {
      var subItems = pinnedSubTab === 'notes' ? pNotes : (pinnedSubTab === 'folders' ? pFolders : (pinnedSubTab === 'tax' ? pTax : pFiles));
      var subName = pinnedSubTab === 'notes' ? 'Pinned Notes' : (pinnedSubTab === 'folders' ? 'Pinned Folders' : (pinnedSubTab === 'tax' ? 'Pinned Categories & Tags' : 'Pinned Files'));
      renderItemGrid((priv ? t('priv') + ' ' : '') + subName, subItems, priv, reorderBtn, 'No pinned ' + pinnedSubTab + ' yet (unlimited pinning supported).', null, pills);
    } else {
      var area = $('#contentArea');
      setTopSlideContent('<div class="content-heading"><div class="content-heading-left"><h2>' + esc((priv ? t('priv') + ' ' : '') + t('pinned')) + '</h2>' + reorderBtn +
        '</div><span class="result-total">' + allPinned.length + ' items</span></div>' + pills);

      if (allPinned.length) {
        area.innerHTML = '';
        var holder = document.createElement('div');
        function renderGroup(label, list) {
          if (!list.length) return '';
          var html = '<div class="pinned-group-head"><span>' + esc(label) + '</span><b>' + list.length + '</b></div><div class="note-grid" style="margin-bottom:6px">';
          for (var g = 0; g < list.length; g++) {
            var item = list[g];
            if (item.kind === 'sfile') html += renderStandaloneFileCard(item.sfile, priv, item.originLabel);
            else if (item.kind === 'file') html += renderFileCard(item.folder, item.file, priv, item.originLabel);
            else if (item.kind === 'folder') html += renderFolderCard(item.folder, priv);
            else if (item.kind === 'cat' || item.kind === 'tag') html += renderTaxPinCard(item, priv);
            else html += renderNoteCard(item.note, priv);
          }
          html += '</div>';
          return html;
        }
        holder.innerHTML =
          renderGroup('Pinned Notes', pNotes) +
          renderGroup('Pinned Folders', pFolders) +
          renderGroup('Pinned Files', pFiles) +
          renderGroup('Pinned Categories & Tags', pTax);
        mountScrollableContent(area, holder, allPinned.length);
      } else {
        var emptyPinLabel = pinnedFilter !== 'all' ? ('No pinned items in ' + pinnedFilter + '.') : 'Pin unlimited notes, articles, folders, files, categories, or tags here.';
        renderItemGrid((priv ? t('priv') + ' ' : '') + t('pinned'), [], priv, reorderBtn, emptyPinLabel, null, pills);
      }
    }

    wireSubsectionBar('pinned');
    wireSectionTaxBlocks(scTaxKey, priv, allPinnedRaw);
    if ($('#btnReorderPinned')) $('#btnReorderPinned').onclick = function () {
      activeDialogTriggerId = this.id; this.classList.add('active');
      if (allPinned.length < 2) { showToast('Pin 2+ items to reorder.'); return; }
      openReorderPinnedDialog();
    };
    var pTabs = $$('[data-pintab]');
    for (var b = 0; b < pTabs.length; b++) pTabs[b].onclick = function () { pinnedSubTab = this.getAttribute('data-pintab') || 'all'; render(); };
  }

  function renderNotesOrFolder() {
    var priv = isPrivateActive(), selFolder = currentFolder(folderId);
    var secKey = view === 'articles' ? 'articles' : 'notes';
    var fMap = { all: t('all'), drafts: t('drafts'), hidden: t('hidden'), archived: t('archived'), trash: t('trash') };
    var headingTitle = selFolder ? esc(folderPathName(selFolder.id)) : (fMap[filter] + ' ' + (view === 'articles' ? t('articles') : t('notes')));
    var scTaxKey = activeSecTaxKey();

    if (selFolder) {
      var fSubKey = 'folder:' + selFolder.id;
      var allItemsRaw = computeNotesOrFolderItems('all');
      var allItems = allItemsRaw.filter(function (it) { return itemMatchesSectionTax(it, scTaxKey); });
      var cntF = 0, cntN = 0, cntA = 0, cntFl = 0;
      for (var ci = 0; ci < allItems.length; ci++) {
        var itc = allItems[ci];
        if (itc.kind === 'folder') cntF++;
        else if (itc.kind === 'file' || itc.kind === 'sfile') cntFl++;
        else if (itc.kind === 'note' && itc.note && itc.note.kind === 'article') cntA++;
        else cntN++;
      }
      var items = computeNotesOrFolderItems(folderSubTab).filter(function (it) { return itemMatchesSectionTax(it, scTaxKey); });
      var subSecHtml = renderSubsectionBar(fSubKey, priv);
      var folderDescHtml = selFolder.description ? ('<div class="folder-open-desc">' + esc(selFolder.description) + '</div>') : '';
      var subTabsHtml = '<div class="folder-subtabs">' +
        '<button class="subtab-btn' + (folderSubTab === 'all' ? ' active' : '') + '" data-subtab="all">' + esc(t('all')) + ' (' + allItems.length + ')</button>' +
        '<button class="subtab-btn' + (folderSubTab === 'folders' ? ' active' : '') + '" data-subtab="folders">Folders (' + cntF + ')</button>' +
        '<button class="subtab-btn' + (folderSubTab === 'notes' ? ' active' : '') + '" data-subtab="notes">' + esc(t('notes')) + ' (' + cntN + ')</button>' +
        '<button class="subtab-btn' + (folderSubTab === 'articles' ? ' active' : '') + '" data-subtab="articles">' + esc(t('articles')) + ' (' + cntA + ')</button>' +
        '<button class="subtab-btn' + (folderSubTab === 'files' ? ' active' : '') + '" data-subtab="files">Files (' + cntFl + ')</button>' +
      '</div>';

      var taxBarHtml = renderSectionTaxBlocksHtml(scTaxKey, allItemsRaw, priv);

      var isFileView = folderSubTab === 'files';
      if (isFileView) {
        var fRes = filterFilesPoolByTypeAndExt(items), liveFolderPool = fRes.filteredPool.slice();
        var bannerHtml = folderDescHtml + subSecHtml + taxBarHtml + subTabsHtml + fRes.pillsHtml;
        var area = $('#contentArea');
        var secReorderBtn = '<button class="subtab-btn reorder-pill-btn' + (activeDialogTriggerId === 'btnReorderSection' ? ' active' : '') + '" id="btnReorderSection" style="margin-left:7px">&#8645; ' + esc(t('reorder')) + '</button>';
        if (fRes.filteredPool.length) {
          setTopSlideContent('<div class="content-heading"><div class="content-heading-left">' +
            '<button class="folder-back" id="folderBack">&lsaquo; ' + esc(selFolder.parentId ? 'Up' : t('folders')) + '</button>' +
            '<h2>' + esc((priv ? t('priv') + ' ' : '')) + headingTitle + '</h2>' + secReorderBtn +
            '</div><span class="result-total">' + fRes.filteredPool.length + ' items</span></div>' + bannerHtml);
          area.innerHTML = '';
          var fHolder = document.createElement('div');
          fHolder.innerHTML = buildOrganizedFilesHtml(fRes.filteredPool, priv);
          mountScrollableContent(area, fHolder, fRes.filteredPool.length);
        } else {
          renderItemGrid((priv ? t('priv') + ' ' : '') + headingTitle, [], priv, '', 'No matching files in this folder.', selFolder, bannerHtml);
        }
        if ($('#btnReorderSection')) $('#btnReorderSection').onclick = function () {
          activeDialogTriggerId = this.id; this.classList.add('active');
          if (liveFolderPool.length < 2) { showToast('Add 2+ files to reorder.'); return; }
          openReorderSectionDialog(liveFolderPool);
        };
        wireFileOrgControls(fRes, function (newPool) {
          liveFolderPool = newPool;
          var cntEl = $('#topDrawerBody .result-total');
          if (cntEl) cntEl.textContent = newPool.length + ' items';
          area.innerHTML = '';
          if (newPool.length) {
            var h2 = document.createElement('div');
            h2.innerHTML = buildOrganizedFilesHtml(newPool, priv);
            mountScrollableContent(area, h2, newPool.length);
          } else {
            var em = document.createElement('div'); em.className = 'empty-state';
            em.innerHTML = '<div class="empty-icon">&#128193;</div><h3>No matching files</h3><p>Try another extension or search letter.</p>';
            area.appendChild(em);
          }
        });
      } else {
        var fullBannerHtml = folderDescHtml + subSecHtml + taxBarHtml + subTabsHtml;
        renderItemGrid((priv ? t('priv') + ' ' : '') + headingTitle, items, priv, '', 'Use + Note, + Article, + Folder, + File, or + Import below inside this folder.', selFolder, fullBannerHtml);
      }
      wireSubsectionBar(fSubKey);
      wireSectionTaxBlocks(scTaxKey, priv, allItemsRaw);
    } else {
      var itemsRootRaw = computeNotesOrFolderItems();
      var taxRootHtml = renderSectionTaxBlocksHtml(scTaxKey, itemsRootRaw, priv);
      var itemsRoot = itemsRootRaw.filter(function (ri) { return itemMatchesSectionTax(ri, scTaxKey); });
      var subSecRootHtml = renderSubsectionBar(secKey, priv) + taxRootHtml;
      renderItemGrid((priv ? t('priv') + ' ' : '') + headingTitle, itemsRoot, priv, '', 'Use Create / Import below or organize items inside Subsections.', null, subSecRootHtml);
      wireSubsectionBar(secKey);
      wireSectionTaxBlocks(scTaxKey, priv, itemsRootRaw);
    }
    if ($('#folderBack')) $('#folderBack').onclick = function () {
      folderCatFilter = ''; folderTagFilter = '';
      if (selFolder && selFolder.parentId && currentFolder(selFolder.parentId)) { folderId = selFolder.parentId; folderSubTab = 'all'; render(); }
      else { folderId = null; view = 'folders'; render(); }
    };
    var subBtns = $$('[data-subtab]');
    for (var s = 0; s < subBtns.length; s++) subBtns[s].onclick = function () { folderSubTab = this.getAttribute('data-subtab'); render(); };
  }

  function fmMetaKey(p, isPriv) {
    return (isPriv ? 'priv:' : 'std:') + String(p || '');
  }

  function getFmOverlay(p, isPriv) {
    state.fmMeta = state.fmMeta || {};
    var k = fmMetaKey(p, isPriv);
    if (!state.fmMeta[k]) state.fmMeta[k] = { category: '', tags: '', subSectionId: null, pinned: false, hidden: false, archived: false, locked: false, assignedNumber: null, description: '' };
    return state.fmMeta[k];
  }

  function pinnedPropLabel(item) {
    if (!item) return '';
    var pts = [];
    if (item.pinned) pts.push('Section');
    if (item.pinnedSub) pts.push('Subsection');
    if (item.pinnedNotif) pts.push('Notification Bar');
    return pts.join(', ');
  }

  function subSectionLabelOf(item) {
    if (!item || !item.subSectionId) return '';
    var sub = findSubsectionById(item.subSectionId);
    return sub ? sub.name : '';
  }

  function openItemPropertiesDialog(info) {
    if (!info) return;
    var pathStr = String(info.path || '');
    var hasBytes = (info.size !== undefined && info.size !== null);
    var sizeText = hasBytes ? (fmFormatBytes(info.size) + ' (' + Number(info.size || 0).toLocaleString() + ' bytes)') : '—';
    var tiles = [
      { k: 'Name', v: info.name || 'Untitled', full: true },
      { k: 'Type', v: info.type || 'Item' },
      { k: 'Size', v: sizeText },
      { k: 'Count #', v: info.assignedNumber ? ('#' + info.assignedNumber) : '—' },
      { k: 'Space', v: info.space || 'Standard' },
      { k: 'Location', v: info.location || 'Root', full: true },
      info.subSectionName ? { k: 'Subsection', v: info.subSectionName } : null,
      info.mimeType ? { k: 'MIME Type', v: info.mimeType } : null,
      info.category ? { k: 'Category', v: info.category } : null,
      info.pinnedLabel ? { k: 'Pinned', v: info.pinnedLabel } : null,
      info.locked !== undefined ? { k: 'Lock', v: info.locked ? 'Locked' : 'Unlocked' } : null,
      info.details ? { k: 'Contents', v: info.details } : null,
      info.tags ? { k: 'Tags', v: info.tags, full: true } : null,
      { k: 'Created', v: info.createdAt ? formatDateTimeMs(info.createdAt) : '--' },
      { k: 'Last Modified', v: info.updatedAt ? formatDateTimeMs(info.updatedAt) : '--' },
      pathStr ? { k: 'Path', v: pathStr, full: true } : null
    ].filter(Boolean);
    var html = '<p class="dialog-copy" style="margin:0 0 6px;font-size:10px;opacity:0.78">Long-press any block to copy its value.</p><div class="prop-grid">';
    for (var i = 0; i < tiles.length; i++) {
      var tl = tiles[i];
      html += '<div class="prop-tile' + (tl.full ? ' full' : '') + '" data-prop-lbl="' + esc(tl.k) + '" data-prop-val="' + esc(String(tl.v)) + '">' +
        '<span class="prop-k">' + esc(tl.k) + '</span>' +
        '<span class="prop-v">' + esc(String(tl.v)) + '</span>' +
      '</div>';
    }
    html += '</div>';
    showDialog({
      dialogId: 'item-props:' + (info.id || info.name || ''),
      icon: '&#9432;', eyebrow: 'ITEM PROPERTIES', title: info.name || 'Properties',
      wide: true, modalClass: 'prop-modal', body: html,
      actions: [{ label: 'Close', onClick: closeDialog }]
    });
    var propTiles = $$('.prop-tile', $('#dialogBody'));
    for (var pt = 0; pt < propTiles.length; pt++) {
      (function (tileEl) {
        bindTapAndLongPress(tileEl, function () {}, function () {
          var v = tileEl.getAttribute('data-prop-val') || '', lbl = tileEl.getAttribute('data-prop-lbl') || 'Value';
          if (hasNative() && window.NativeNotes.copyText) window.NativeNotes.copyText(v);
          flashControl(tileEl, 360);
          showToast('Copied ' + lbl + '.');
        });
      })(propTiles[pt]);
    }
  }

  function fmEnsureEntryNumbers(list, isPriv) {
    var combined = (list || []).slice();
    combined.sort(function (a, b) {
      if (!!a.isDir !== !!b.isDir) return a.isDir ? -1 : 1;
      var ma = getFmOverlay(a.path, isPriv), mb = getFmOverlay(b.path, isPriv);
      var na = (typeof ma.assignedNumber === 'number' && ma.assignedNumber > 0) ? ma.assignedNumber : 9999999;
      var nb = (typeof mb.assignedNumber === 'number' && mb.assignedNumber > 0) ? mb.assignedNumber : 9999999;
      if (na !== nb) return na - nb;
      return (a.name || '').localeCompare(b.name || '');
    });
    for (var j = 0; j < combined.length; j++) {
      getFmOverlay(combined[j].path, isPriv).assignedNumber = j + 1;
    }
  }

  function fmFormatBytes(bytes) {
    var n = Number(bytes || 0);
    if (!isFinite(n) || n <= 0) return '0 B';
    if (n < 1024) return n + ' B';
    if (n < 1048576) return (n / 1024).toFixed(1) + ' KB';
    if (n < 1073741824) return (n / 1048576).toFixed(1) + ' MB';
    return (n / 1073741824).toFixed(2) + ' GB';
  }

  function deviceFileUrl(path, mime) {
    return 'https://appassets.androidplatform.net/device-file?path=' + encodeURIComponent(path || '') + '&mime=' + encodeURIComponent(mime || 'application/octet-stream');
  }

  function syncFilesTabButtonUi() {
    var btn = $('#navFilesSeg'), svg = $('#navFilesSvg'), lbl = $('#navFilesLabel');
    if (!btn || !svg || !lbl) return;
    btn.classList.remove('fm-standard', 'fm-private');
    var curMode = btn.getAttribute('data-fm-ui') || '';
    if (fmMode !== 'off') {
      fmMode = 'standard';
      btn.classList.add('fm-standard');
      if (lbl.textContent !== 'Files +') lbl.textContent = 'Files +';
      if (curMode !== 'standard') {
        svg.innerHTML = '<path d="M20 6h-8l-2-2H4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2zm-2 9H6v-2h12v2zm0-4H6V9h12v2z"/>';
        btn.setAttribute('data-fm-ui', 'standard');
      }
    } else {
      var tf = t('files');
      if (lbl.textContent !== tf) lbl.textContent = tf;
      if (curMode !== 'off') {
        svg.innerHTML = '<path d="M16.5 6.5l-7.8 7.8a2.5 2.5 0 1 0 3.5 3.5l7.8-7.8a4.5 4.5 0 1 0-6.4-6.4L5.8 11.4a6.5 6.5 0 1 0 9.2 9.2l7-7" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>';
        btn.setAttribute('data-fm-ui', 'off');
      }
    }
  }

  function fmLoadVolumes() {
    if (!hasNative() || !window.NativeNotes.getStorageVolumes) {
      fmHasPerm = false; fmVolumes = []; fmPrivateRoot = ''; return;
    }
    try {
      var res = JSON.parse(window.NativeNotes.getStorageVolumes() || '{}');
      fmHasPerm = !!res.hasPermission;
      fmVolumes = Array.isArray(res.volumes) ? res.volumes : [];
      fmPrivateRoot = res.privateRoot || '';
    } catch (e) { fmVolumes = []; }
  }

  function fmLoadDir(targetPath) {
    fmEntries = [];
    fmLastError = '';
    if (!targetPath || !hasNative() || !window.NativeNotes.listDeviceDir) return;
    try {
      var res = JSON.parse(window.NativeNotes.listDeviceDir(targetPath) || '{}');
      if (res.ok && Array.isArray(res.entries)) fmEntries = res.entries;
      else if (res.error) fmLastError = res.error;
    } catch (e) { fmLastError = 'Could not read storage directory.'; }
  }

  function fmActiveVolumeRoot() {
    for (var i = 0; i < fmVolumes.length; i++) {
      var vp = fmVolumes[i].path || '';
      if (vp && (fmCurrentPath === vp || fmCurrentPath.indexOf(vp + '/') === 0)) return vp;
    }
    return (fmVolumes[0] && fmVolumes[0].path) || '';
  }

  function enterFileManagerMode() {
    var scope = 'std_filemanager';
    refreshLockConfig();
    var needLock = lockConfig.sectionLocks && lockConfig.sectionLocks[scope];
    var finish = function () {
      fmMode = 'standard';
      view = 'filemanager';
      filter = 'all';
      fileTypeTab = 'all';
      fileExtFilter = 'all';
      fileExtQuery = '';
      universalSearch = false;
      folderId = null;
      clearSelection();
      fmLoadVolumes();
      if (!fmCurrentPath || (fmPrivateRoot && fmCurrentPath.indexOf(fmPrivateRoot) === 0)) {
        fmCurrentPath = (fmVolumes[0] && fmVolumes[0].path) || '';
      }
      if (!fmHasPerm && hasNative() && window.NativeNotes.requestStorageAccess) {
        window.NativeNotes.requestStorageAccess();
      }
      render();
      showToast('Files + enabled');
    };
    if (needLock && !sessionUnlocked[scope]) {
      promptUnlock(scope, 'Files + Locked', 'Verify PIN, Password, or Biometric to open Files +.', true, finish);
    } else {
      finish();
    }
  }

  function toggleFileManagerModeCycle() {
    if (fmMode === 'off') enterFileManagerMode();
    else {
      fmMode = 'off';
      view = 'files';
      folderId = null;
      clearSelection();
      render();
      showToast('Returned to Files');
    }
  }

  window.onStoragePermissionChanged = function (granted) {
    fmHasPerm = !!granted;
    if (view === 'filemanager') {
      fmLoadVolumes();
      if (fmHasPerm && (!fmCurrentPath || (fmPrivateRoot && fmCurrentPath.indexOf(fmPrivateRoot) === 0)) && fmVolumes.length) {
        fmCurrentPath = fmVolumes[0].path;
      }
      render();
    }
  };

  function buildFmFilteredEntries() {
    var priv = false, isTr = (filter === 'trash');
    var qLow = String(query || '').trim().toLowerCase();
    var subF = getActiveSubFilter('filemanager'), flt = getSecTaxFilter('filemanager');
    fmEnsureEntryNumbers(fmEntries, priv);
    var out = [];
    for (var i = 0; i < fmEntries.length; i++) {
      var en = fmEntries[i], m = getFmOverlay(en.path, priv);
      if (!isTr && filter === 'hidden' && !(m.hidden || en.hiddenDot)) continue;
      if (!isTr && filter === 'archived' && !m.archived) continue;
      if ((filter === 'all' || isTr || filter === 'drafts') && (m.hidden || m.archived)) continue;
      var subCheckItem = { subSectionId: m.subSectionId, pinnedSub: !!m.pinnedSub, isDir: !!en.isDir };
      if (!itemMatchesSubsection(subCheckItem, 'filemanager', en.isDir ? 'folder' : 'fm')) continue;
      if (flt.cat && (m.category || '').toLowerCase() !== flt.cat.toLowerCase()) continue;
      if (flt.tag && splitTags(m.tags || '').map(function (x) { return x.toLowerCase(); }).indexOf(flt.tag.toLowerCase()) < 0) continue;
      if (qLow && ('#' + (m.assignedNumber || '') + ' ' + en.name + ' ' + (m.category || '') + ' ' + (m.tags || '') + ' ' + (en.ext || '')).toLowerCase().indexOf(qLow) < 0) continue;
      out.push({ entry: en, meta: m });
    }
    var sortMode = state.prefs.sort || 'recent';
    out.sort(function (a, b) {
      if (sortMode === 'count_desc') return (b.meta.assignedNumber || 0) - (a.meta.assignedNumber || 0);
      if (sortMode === 'count_asc') return (a.meta.assignedNumber || 99999) - (b.meta.assignedNumber || 99999);
      if (a.entry.isDir !== b.entry.isDir) return a.entry.isDir ? -1 : 1;
      if (sortMode === 'alpha') return (a.entry.name || '').localeCompare(b.entry.name || '');
      if (sortMode === 'alpha_desc') return (b.entry.name || '').localeCompare(a.entry.name || '');
      if (sortMode === 'created') return (a.entry.updatedAt || 0) - (b.entry.updatedAt || 0);
      var ca = a.meta.assignedNumber || 99999, cb = b.meta.assignedNumber || 99999;
      if (ca !== cb) return ca - cb;
      return (b.entry.updatedAt || 0) - (a.entry.updatedAt || 0);
    });
    return out;
  }

  function openDeviceFileInNotepad(entry) {
    if (!entry || !entry.path) return;
    var readRes = {};
    if (hasNative() && window.NativeNotes.readDeviceTextFile) {
      try { readRes = JSON.parse(window.NativeNotes.readDeviceTextFile(entry.path) || '{}'); } catch (e) { }
    }
    if (!readRes.ok) { showToast(readRes.error || 'Could not read text file.'); return; }
    var priv = (fmMode === 'private'), m = getFmOverlay(entry.path, priv);
    editorFileTarget = { kind: 'device', isDeviceFile: true, item: entry, folder: null };
    editingId = null; editorOrigNote = null; editorExistedBeforeOpen = true;
    editorNote = {
      id: 'dev_' + uid(), title: entry.name || 'File', description: m.description || entry.path,
      content: '', createdAt: entry.updatedAt || now(), updatedAt: entry.updatedAt || now(),
      folderId: null, subSectionId: m.subSectionId || null, originSection: 'filemanager',
      kind: 'note', isDraft: false, locked: !!m.locked, pinned: !!m.pinned, isPrivate: priv,
      assignedNumber: m.assignedNumber || null, category: m.category || '', tags: m.tags || '', assets: []
    };
    editorHtmlMode = false;
    if ($('#noteHtmlSource')) $('#noteHtmlSource').classList.add('hidden');
    if ($('#noteContent')) $('#noteContent').classList.remove('hidden');
    if ($('#editorHtmlToggleBtn')) $('#editorHtmlToggleBtn').classList.remove('active');
    $('#editorKindLabel').textContent = 'FILES +';
    $('#editorHeading').textContent = entry.name || 'Edit File';
    $('#noteTitle').value = entry.name || '';
    if ($('#editorDesc')) $('#editorDesc').value = m.description || '';
    updateEditorFolderButton(); updateEditorPinButton(); updateEditorSpaceButton(priv);
    $('#editorAssignNum').value = m.assignedNumber ? String(m.assignedNumber) : '';
    $('#editorCategory').value = m.category || '';
    $('#editorTags').value = m.tags || '';
    syncEditorFeatureBar(); updateEditorTimer();
    $('#noteContent').innerHTML = rawTextToEditorHtml(readRes.text || '');
    updateEditorCount();
    editorLockReadOnly = false; setNotepadLock(false, false);
    if ($('#textFloatBar')) $('#textFloatBar').classList.add('hidden');
    editorInitialSnap = JSON.stringify({ t: $('#noteTitle').value.trim(), d: ($('#editorDesc') ? $('#editorDesc').value.trim() : ''), raw: readRes.text || '', cat: $('#editorCategory').value.trim(), tags: $('#editorTags').value.trim(), num: $('#editorAssignNum').value, priv: priv });
    $('#editorScrim').classList.remove('hidden');
    document.body.classList.add('editor-open');
    document.body.classList.remove('editor-ime-active');
    miniTheatreOpen = false;
    miniTheatreFullscreen = false;
    notepadFullscreen = false;
    editorToolsOpen = false;
    homeDrawerOpen = false;
    syncEditorToolsDrawer();
    syncHomeDrawerState();
    syncFullscreenMode();
    syncMiniTheatreUi();
    applyTheme(false);
  }

  function openDeviceFilePreview(entry) {
    var mLow = (entry.mimeType || '').toLowerCase(), nLow = (entry.name || '').toLowerCase();
    var isImg = mLow.indexOf('image/') === 0 || /\.(jpe?g|png|gif|webp|bmp|svg)$/.test(nLow);
    var isAud = mLow.indexOf('audio/') === 0 || /\.(mp3|wav|ogg|m4a|flac|aac)$/.test(nLow);
    var isVid = mLow.indexOf('video/') === 0 || /\.(mp4|webm|mkv|3gp|mov)$/.test(nLow);
    var u = deviceFileUrl(entry.path, entry.mimeType);
    var body = '<p class="dialog-copy">' + esc(entry.path) + ' · ' + esc(fmFormatBytes(entry.size)) + '</p>';
    if (isImg) body += '<div style="text-align:center;margin:6px 0"><img src="' + esc(u) + '" style="max-width:100%;max-height:42vh;border-radius:10px"></div>';
    else if (isVid) body += '<video controls playsinline src="' + esc(u) + '" style="width:100%;max-height:40vh;border-radius:10px"></video>';
    else if (isAud) body += '<audio controls src="' + esc(u) + '" style="width:100%"></audio>';
    showDialog({
      dialogId: 'fm-preview:' + entry.path,
      icon: '&#128196;', eyebrow: 'DEVICE FILE PREVIEW', title: entry.name, wide: true, body: body,
      actions: [
        { label: 'Actions', onClick: function () { closeDialog(); openDeviceEntryActions(entry); } },
        { label: 'Other App', onClick: function () { closeDialog(); if (hasNative() && window.NativeNotes.openDeviceFileExternal) window.NativeNotes.openDeviceFileExternal(entry.path, entry.mimeType || ''); } },
        { label: 'Close', primary: true, onClick: closeDialog }
      ]
    });
  }

  function openDeviceMoveCopyDialog(srcPaths, isMove) {
    fmLoadVolumes();
    var navPath = fmCurrentPath || fmPrivateRoot || (fmVolumes[0] && fmVolumes[0].path) || '';
    function renderPicker() {
      var vBtns = '';
      if (fmMode === 'private' && fmPrivateRoot) {
        vBtns += '<button type="button" class="fm-vol-chip' + (navPath.indexOf(fmPrivateRoot) === 0 ? ' active' : '') + '" data-fmpvol="' + esc(fmPrivateRoot) + '">Private Vault</button>';
      }
      for (var i = 0; i < fmVolumes.length; i++) {
        var v = fmVolumes[i];
        vBtns += '<button type="button" class="fm-vol-chip' + (navPath.indexOf(v.path) === 0 ? ' active' : '') + '" data-fmpvol="' + esc(v.path) + '">' + esc(v.name) + '</button>';
      }
      var dirRows = '';
      if (navPath && hasNative() && window.NativeNotes.listDeviceDir) {
        try {
          var dr = JSON.parse(window.NativeNotes.listDeviceDir(navPath) || '{}');
          if (dr.parent) dirRows += '<div class="swap-row" data-fmpdir="' + esc(dr.parent) + '"><div class="swap-row-main"><span class="swap-rank">&#8593;</span><span class="swap-title">.. (Up)</span></div></div>';
          var ens = dr.entries || [];
          for (var j = 0; j < ens.length; j++) if (ens[j].isDir) {
            dirRows += '<div class="swap-row" data-fmpdir="' + esc(ens[j].path) + '"><div class="swap-row-main"><span class="swap-rank">&#128193;</span><span class="swap-title">' + esc(ens[j].name) + '</span></div></div>';
          }
        } catch (e) { }
      }
      showDialog({
        dialogId: 'fm-movecopy',
        icon: '&#8646;', eyebrow: isMove ? 'MOVE TO STORAGE / VAULT' : 'COPY TO STORAGE / VAULT',
        title: (isMove ? 'Move ' : 'Copy ') + srcPaths.length + ' item(s)',
        body: '<p class="dialog-copy" style="word-break:break-all">Destination: <b>' + esc(navPath) + '</b></p>' +
              '<div class="fm-volumes-bar">' + vBtns + '</div>' +
              '<div class="trash-folder-list" style="max-height:36vh">' + (dirRows || '<p class="dialog-copy">No subfolders here.</p>') + '</div>',
        actions: [
          { label: 'Cancel', onClick: closeDialog },
          { label: isMove ? 'Move Here' : 'Copy Here', primary: true, onClick: function () {
            if (!navPath || !hasNative() || !window.NativeNotes.copyOrMoveDeviceEntry) return;
            var okCnt = 0, lastErr = '';
            for (var k = 0; k < srcPaths.length; k++) {
              try {
                var r = JSON.parse(window.NativeNotes.copyOrMoveDeviceEntry(srcPaths[k], navPath, !!isMove) || '{}');
                if (r.ok) okCnt++; else if (r.error) lastErr = r.error;
              } catch (e) { }
            }
            closeDialog();
            clearSelection();
            render();
            showToast(okCnt ? ((isMove ? 'Moved ' : 'Copied ') + okCnt + ' item(s).') : (lastErr || 'Operation failed.'));
          } }
        ]
      });
      var vb = $$('[data-fmpvol]'); for (var a = 0; a < vb.length; a++) vb[a].onclick = function () { navPath = this.getAttribute('data-fmpvol'); renderPicker(); };
      var db = $$('[data-fmpdir]'); for (var b = 0; b < db.length; b++) db[b].onclick = function () { navPath = this.getAttribute('data-fmpdir'); renderPicker(); };
    }
    renderPicker();
  }

  function openDeviceEntryActions(entry) {
    if (!entry) return;
    var priv = false, m = getFmOverlay(entry.path, priv);
    var isTxt = !entry.isDir && isTextBasedFile(entry);
    var opts = [
      (entry.isDir ? ['open_dir', SVG_FOLDER, 'Open Folder', ''] : null),
      (isTxt ? ['open_np', SVG_NOTE, 'In Notepad', ''] : null),
      (!entry.isDir ? ['preview', SVG_COVER, 'Preview', ''] : null),
      (!entry.isDir ? ['open_ext', SVG_UPLOAD, 'Other App', ''] : null),
      (!entry.isDir ? ['to_mt', SVG_PLAY, 'Mini Theatre', ''] : null),
      ['pinopt', SVG_PIN, (m.pinned || m.pinnedSub) ? 'Pin (ON)' : 'Pin Options', (m.pinned || m.pinnedSub) ? 'active-opt' : ''],
      ['assign', SVG_EDIT_SM, 'Assign # (' + (m.assignedNumber || '-') + ')', ''],
      ['subsec', SVG_CAT, 'Subsection', m.subSectionId ? 'active-opt' : ''],
      ['category', SVG_TAG, 'Category', m.category ? 'active-opt' : ''],
      ['tags', SVG_TAG, 'Tags', m.tags ? 'active-opt' : ''],
      (!entry.isDir ? ['export', SVG_EXP, 'Export', ''] : null),
      ['archive', SVG_ARCHIVE, m.archived ? 'Unarchive' : 'Archive', m.archived ? 'active-opt' : ''],
      ['hide', SVG_HIDE, m.hidden ? 'Unhide' : 'Hide', m.hidden ? 'active-opt' : ''],
      ['rename', SVG_EDIT_SM, 'Rename', ''],
      (!entry.isDir ? ['import_app', SVG_UPLOAD, 'Save Into Notes', ''] : null),
      ['props', SVG_INFO, 'Properties', ''],
      ['delete', SVG_DEL, 'Delete Permanently', 'danger'],
      (!entry.isDir ? ['share', SVG_SHARE, 'Share', ''] : null)
    ];
    var html = '<p class="dialog-copy" style="word-break:break-all">' + esc(entry.path) + (entry.isDir ? '' : (' · ' + fmFormatBytes(entry.size))) + '</p><div class="action-hub-grid">';
    for (var i = 0; i < opts.length; i++) if (opts[i]) html += '<button class="action-hub-btn ' + opts[i][3] + '" data-fma="' + opts[i][0] + '">' + opts[i][1] + '<span>' + opts[i][2] + '</span></button>';
    html += '</div>';
    showDialog({
      dialogId: 'fm-act:' + entry.path,
      reopen: function () { openDeviceEntryActions(entry); },
      icon: entry.isDir ? '&#128193;' : '&#128196;', eyebrow: 'FILES +', title: entry.name, body: html,
      actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
    var btns = $$('[data-fma]');
    for (var b = 0; b < btns.length; b++) btns[b].onclick = function () {
      var act = this.getAttribute('data-fma');
      if (act === 'open_dir') { closeDialog(); fmCurrentPath = entry.path; render(); return; }
      if (act === 'open_np') { closeDialog(); openDeviceFileInNotepad(entry); return; }
      if (act === 'preview') { closeDialog(); openDeviceFilePreview(entry); return; }
      if (act === 'open_ext') {
        closeDialog();
        if (hasNative() && window.NativeNotes.openDeviceFileExternal) {
          var er = JSON.parse(window.NativeNotes.openDeviceFileExternal(entry.path, entry.mimeType || '') || '{}');
          if (er && er.ok === false) showToast(er.error || 'Could not open externally.');
        }
        return;
      }
      if (act === 'props') {
        openItemPropertiesDialog({
          id: entry.path, name: entry.name, type: entry.isDir ? 'Storage Folder' : ('File' + (entry.ext ? (' (.' + entry.ext.toUpperCase() + ')') : '')),
          assignedNumber: m.assignedNumber, space: 'Files + (Device Storage)', location: fmCurrentPath,
          subSectionName: subSectionLabelOf(m), pinnedLabel: pinnedPropLabel(m),
          size: entry.isDir ? null : Number(entry.size || 0), mimeType: entry.mimeType, category: m.category, tags: m.tags,
          createdAt: entry.createdAt || entry.updatedAt, updatedAt: entry.updatedAt, path: entry.path
        });
        return;
      }
      if (act === 'to_mt') {
        var mL = (entry.mimeType || '').toLowerCase();
        var knd = mL.indexOf('image/') === 0 ? 'image' : (mL.indexOf('video/') === 0 ? 'video' : (mL.indexOf('audio/') === 0 ? 'audio' : 'file'));
        miniTheatreContent = { kind: knd, title: entry.name, text: entry.path, path: deviceFileUrl(entry.path, entry.mimeType), mimeType: entry.mimeType };
        miniTheatreOpen = true; closeDialog(); syncMiniTheatreUi(); showToast('Loaded "' + entry.name + '" into Mini Theatre.'); return;
      }
      if (act === 'export') {
        closeDialog();
        if (hasNative() && window.NativeNotes.saveAttachmentToDevice) window.NativeNotes.saveAttachmentToDevice(entry.path, entry.name, entry.mimeType || 'application/octet-stream');
        else showToast('Export unavailable.');
        return;
      }
      if (act === 'import_app') {
        var appDest = (fmVolumes[0] && fmVolumes[0].path);
        closeDialog();
        var tName = entry.name || 'Imported', tMime = entry.mimeType || inferMimeFromName(tName);
        if (isTextBasedFile(entry) && hasNative() && window.NativeNotes.readDeviceTextFile && window.NativeNotes.createLocalFile) {
          try {
            var rd = JSON.parse(window.NativeNotes.readDeviceTextFile(entry.path) || '{}');
            var cr = JSON.parse(window.NativeNotes.createLocalFile(tName, rd.text || '', tMime) || '{}');
            if (cr.ok && cr.path) {
              var sObj = { id: uid(), kind: 'file', path: cr.path, name: cr.name || tName, mimeType: cr.mimeType || tMime, description: '', category: m.category || '', tags: m.tags || '', originSection: 'files', subSectionId: null, createdAt: now(), updatedAt: now(), pinned: !!m.pinned, pinnedNotif: false, notifSticky: true, pinOrder: m.pinned ? nextPinOrder() : 999, archived: false, hidden: false, isPrivate: priv, trashedAt: null, assignedNumber: null };
              var sbk = getItemBucket(sObj, 'sfile');
              insertIntoBucketAt(sObj, sbk, nextFreeNumberInBucket(sbk));
              state.files = state.files || []; state.files.unshift(sObj);
              persist('Saved "' + tName + '" into Notes Files.');
              return;
            }
          } catch (e) { }
        }
        if (hasNative() && window.NativeNotes.shareDeviceFile) window.NativeNotes.shareDeviceFile(entry.path, tMime);
        else if (appDest) showToast('Share/Import to Notes ready.');
        return;
      }
      if (act === 'archive') { m.archived = !m.archived; if (m.archived) m.hidden = false; closeDialog(); persist(m.archived ? 'Archived in Files +.' : 'Unarchived.'); return; }
      if (act === 'hide') { m.hidden = !m.hidden; if (m.hidden) m.archived = false; closeDialog(); persist(m.hidden ? 'Hidden in Files +.' : 'Unhidden.'); return; }
      if (act === 'share') {
        closeDialog();
        if (hasNative() && window.NativeNotes.shareDeviceFile) {
          var sr = JSON.parse(window.NativeNotes.shareDeviceFile(entry.path, entry.mimeType || '') || '{}');
          if (sr && sr.ok === false) showToast(sr.error || 'Share failed.');
        } else showToast('Share unavailable.');
        return;
      }
      if (act === 'pinopt') { openPinOptionsDialog(m, 'fm'); return; }
      if (act === 'assign') {
        showDialog({
          icon: '#', eyebrow: 'ASSIGN COUNT', title: entry.name,
          body: '<input class="dialog-input" id="fmNumInp" type="number" min="1" value="' + (m.assignedNumber || 1) + '">',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Assign', primary: true, onClick: function () {
            m.assignedNumber = Math.max(1, parseInt($('#fmNumInp').value, 10) || 1); closeDialog(); persist('Assigned #' + m.assignedNumber);
          } }]
        });
        return;
      }
      if (act === 'rename') {
        showDialog({
          icon: '&#9998;', eyebrow: 'RENAME ON STORAGE', title: entry.name,
          body: '<input class="dialog-input" id="fmRenInp" value="' + esc(entry.name) + '">',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Rename', primary: true, onClick: function () {
            var nn = ($('#fmRenInp').value || '').trim(); if (!nn) return;
            if (hasNative() && window.NativeNotes.renameDeviceEntry) {
              var rr = JSON.parse(window.NativeNotes.renameDeviceEntry(entry.path, nn) || '{}');
              closeDialog();
              if (rr.ok) { render(); showToast('Renamed to ' + rr.name); } else showToast(rr.error || 'Rename failed.');
            }
          } }]
        });
        return;
      }
      if (act === 'subsec') {
        var subs = getSubsectionsFor('filemanager', priv);
        var sOpts = '<option value="">Root (No Subsection)</option>';
        for (var si = 0; si < subs.length; si++) sOpts += '<option value="' + esc(subs[si].id) + '"' + (m.subSectionId === subs[si].id ? ' selected' : '') + '>#' + (subs[si].order || (si + 1)) + ' ' + esc(subs[si].name) + '</option>';
        showDialog({
          icon: '&#9635;', eyebrow: 'FILES + SUBSECTION', title: entry.name,
          body: '<select class="tax-select" id="fmSubSel" style="width:100%">' + sOpts + '</select>',
          actions: [
            { label: 'New Subsection', onClick: function () { openCreateSubsectionDialog('filemanager', function (ns) { if (ns) { m.subSectionId = ns.id; persist('Assigned Subsection.'); } }, priv); } },
            { label: 'Save', primary: true, onClick: function () { m.subSectionId = ($('#fmSubSel') && $('#fmSubSel').value) || null; closeDialog(); persist('Subsection updated.'); } }
          ]
        });
        return;
      }
      if (act === 'category') {
        showDialog({
          icon: '&#9635;', eyebrow: 'FILES + CATEGORY', title: entry.name,
          body: '<input class="dialog-input" id="fmCatOnlyInp" maxlength="40" value="' + esc(m.category || '') + '" placeholder="Category">',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Save', primary: true, onClick: function () {
            m.category = ($('#fmCatOnlyInp').value || '').trim(); closeDialog(); persist('Category updated.');
          } }]
        });
        return;
      }
      if (act === 'tags') {
        showDialog({
          icon: '#', eyebrow: 'FILES + TAGS', title: entry.name,
          body: '<input class="dialog-input" id="fmTagsOnlyInp" maxlength="80" value="' + esc(m.tags || '') + '" placeholder="Tags (comma separated)">',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Save', primary: true, onClick: function () {
            m.tags = ($('#fmTagsOnlyInp').value || '').trim(); closeDialog(); persist('Tags updated.');
          } }]
        });
        return;
      }
      if (act === 'delete') {
        showDialog({
          icon: '&#9003;', eyebrow: 'DELETE FROM STORAGE', title: 'Delete "' + entry.name + '"?',
          body: '<p class="dialog-copy">This permanently deletes <b>' + esc(entry.name) + '</b> from storage.</p>',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Delete Permanently', danger: true, onClick: function () {
            if (hasNative() && window.NativeNotes.deleteDeviceEntry) {
              var dr = JSON.parse(window.NativeNotes.deleteDeviceEntry(entry.path) || '{}');
              closeDialog();
              if (dr.ok) { render(); showToast('Deleted ' + entry.name); } else showToast(dr.error || 'Delete failed.');
            }
          } }]
        });
      }
    };
  }

  function renderDeviceFmCard(en, m, priv) {
    var key = 'fm:' + en.path, selected = !!selectedKeys[key];
    var badges = '<button class="badge num-btn" type="button" data-fm-num="' + esc(en.path) + '">#' + (m.assignedNumber || '-') + '</button>';
    if (priv) badges += '<span class="badge priv">Private</span>';
    if (m.pinned) badges += '<span class="badge pin">' + SVG_PIN + 'PIN</span>';
    badges += '<span class="badge ' + (en.isDir ? 'folder' : 'file') + '">' + (en.isDir ? (SVG_FOLDER + 'Folder') : (SVG_FILE + esc((en.ext || 'FILE').toUpperCase()))) + '</span>';
    if (m.category) badges += '<span class="badge">' + esc(m.category) + '</span>';
    return '<article class="' + (en.isDir ? 'folder-card' : 'note-card') + (selected ? ' card-selected' : '') + '" data-item-key="' + esc(key) + '" data-fm-path="' + esc(en.path) + '" data-fm-isdir="' + (en.isDir ? '1' : '0') + '">' +
      '<div class="card-top"><div class="card-badges">' + badges + '</div>' +
      (selectMode ? '<span class="sel-check">' + (selected ? '&#10003;' : '') + '</span>' : '<button class="card-menu" data-fm-menu="' + esc(en.path) + '" aria-label="Actions">&#8942;</button>') +
      '</div><h3>' + esc(en.name) + '</h3>' +
      '<div class="note-preview">' + esc(en.isDir ? 'Storage Directory · Tap to open' : (fmFormatBytes(en.size) + ' · ' + (en.mimeType || 'File'))) + '</div>' +
      '<div class="card-bottom"><span>' + esc(formatDateTimeSec(en.updatedAt || now())) + '</span><span>' + (m.tags ? ('#' + esc(m.tags.split(',')[0].trim())) : (en.isDir ? 'Open Folder' : 'Tap to open')) + '</span></div></article>';
  }

  function renderFileManagerSection() {
    var priv = false;
    fmLoadVolumes();
    if (!fmCurrentPath || (fmPrivateRoot && fmCurrentPath.indexOf(fmPrivateRoot) === 0)) {
      fmCurrentPath = (fmVolumes[0] && fmVolumes[0].path) || '';
    }
    fmLoadDir(fmCurrentPath);
    if (fmLastError && fmVolumes.length && fmCurrentPath !== fmVolumes[0].path) {
      fmCurrentPath = fmVolumes[0].path;
      fmLoadDir(fmCurrentPath);
    }

    var filtered = buildFmFilteredEntries();
    var fmPool = filtered.map(function (pair) {
      return { kind: 'fm', entry: pair.entry, meta: pair.meta, name: pair.entry.name, mimeType: pair.entry.mimeType, category: pair.meta.category, tags: pair.meta.tags, assignedNumber: pair.meta.assignedNumber, description: pair.meta.description || '' };
    });
    var fmTypeRes = filterFilesPoolByTypeAndExt(fmPool);
    var displayedPool = fmTypeRes.filteredPool;
    var taxHtml = renderSectionTaxBlocksHtml('filemanager', fmPool, priv);
    var subBarHtml = renderSubsectionBar('filemanager', priv) + taxHtml + fmTypeRes.pillsHtml;
    var secReorderBtn = '<button class="subtab-btn reorder-pill-btn' + (activeDialogTriggerId === 'btnReorderSection' ? ' active' : '') + '" id="btnReorderSection" style="margin-left:7px">&#8645; ' + esc(t('reorder')) + '</button>';
    var modeTitle = 'Files +';

    setTopSlideContent('<div class="content-heading"><div class="content-heading-left">' +
      '<h2>' + esc(modeTitle) + '</h2>' + secReorderBtn +
      '</div><span class="result-total">' + displayedPool.length + ' items</span></div>' + subBarHtml);

    function bindFmCards(targetArea) {
      var fMenus = $$('[data-fm-menu]', targetArea);
      for (var fmi = 0; fmi < fMenus.length; fmi++) fMenus[fmi].onclick = function (e) {
        e.stopPropagation();
        var p = this.getAttribute('data-fm-menu');
        for (var j = 0; j < fmEntries.length; j++) if (fmEntries[j].path === p) { openDeviceEntryActions(fmEntries[j]); return; }
      };
      var fNums = $$('[data-fm-num]', targetArea);
      for (var fni = 0; fni < fNums.length; fni++) fNums[fni].onclick = function (e) {
        e.stopPropagation();
        var p = this.getAttribute('data-fm-num'), m0 = getFmOverlay(p, priv);
        showDialog({
          icon: '#', eyebrow: 'ASSIGN COUNT', title: p.split('/').pop(),
          body: '<input class="dialog-input" id="fmCardNumInp" type="number" min="1" value="' + (m0.assignedNumber || 1) + '">',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Assign', primary: true, onClick: function () {
            m0.assignedNumber = Math.max(1, parseInt($('#fmCardNumInp').value, 10) || 1); closeDialog(); persist('Assigned #' + m0.assignedNumber);
          } }]
        });
      };
    }

    wireSubsectionBar('filemanager');
    wireSectionTaxBlocks('filemanager', priv, fmPool);
    wireFileOrgControls(fmTypeRes, function (newPool) {
      var cntEl = $('#topDrawerBody .result-total');
      if (cntEl) cntEl.textContent = newPool.length + ' items';
      var listHost = $('#fmListHost'); if (!listHost) return;
      listHost.innerHTML = '';
      if (newPool.length) {
        var h2 = document.createElement('div');
        h2.innerHTML = buildOrganizedFilesHtml(newPool, priv);
        mountScrollableContent(listHost, h2, newPool.length);
        bindFmCards(listHost);
      } else {
        var em = document.createElement('div'); em.className = 'empty-state';
        em.innerHTML = '<div class="empty-icon">&#128193;</div><h3>No matching files</h3><p>Try another extension or search letter.</p>';
        listHost.appendChild(em);
      }
    });
    if ($('#btnReorderSection')) $('#btnReorderSection').onclick = function () {
      var list = filtered.slice();
      if (list.length < 2) { showToast('Need 2+ items to reorder.'); return; }
      var rows = '';
      for (var k = 0; k < list.length; k++) {
        var rEn = list[k].entry, rM = list[k].meta;
        rows += '<div class="swap-row" data-fmswap="' + esc(rEn.path) + '"><div class="swap-row-main"><span class="swap-rank">#' + (rM.assignedNumber || (k + 1)) + '</span>' +
          '<input type="number" min="1" class="reorder-pos-inp" data-fmpos="' + esc(rEn.path) + '" value="' + (rM.assignedNumber || (k + 1)) + '">' +
          '<span class="swap-title">' + esc(rEn.name) + '</span></div></div>';
      }
      showDialog({
        dialogId: 'fm-reorder', icon: '&#8645;', eyebrow: 'FILES + ORDER', title: 'Assign / Reorder #' ,
        body: '<div class="trash-folder-list">' + rows + '</div>',
        actions: [{ label: 'Done', primary: true, onClick: function () {
          var inps = $$('[data-fmpos]');
          for (var i = 0; i < inps.length; i++) {
            var p = inps[i].getAttribute('data-fmpos'), v = parseInt(inps[i].value, 10);
            if (p && v > 0) getFmOverlay(p, priv).assignedNumber = v;
          }
          state.prefs.sort = 'count_asc';
          closeDialog(); persist('Order saved.');
        } }]
      });
    };

    var area = $('#contentArea');
    area.innerHTML = '';

    // 1. Storage Permission Prompt Banner if needed
    if (!fmHasPerm) {
      var pCard = document.createElement('div');
      pCard.className = 'stealth-block';
      pCard.style.marginBottom = '6px';
      pCard.innerHTML = '<div class="split-org-head"><span>STORAGE ACCESS PERMISSION REQUIRED</span><span>ALL FILES</span></div>' +
        '<p class="dialog-copy" style="margin:2px 0 6px">Grant Storage Access to browse Internal Storage, External SD Card &amp; USB OTG directly in Notes.</p>' +
        '<button type="button" class="act5-btn" id="fmGrantPermBtn" style="width:100%">' + SVG_LOCK + '<span>Grant Internal / External / OTG Access</span></button>';
      area.appendChild(pCard);
      setTimeout(function () { if ($('#fmGrantPermBtn')) $('#fmGrantPermBtn').onclick = function () { if (hasNative() && window.NativeNotes.requestStorageAccess) window.NativeNotes.requestStorageAccess(); }; }, 0);
    }

    // 2. Non-Scrolling Volumes Grid (Internal, External SD, USB OTG all immediately visible)
    var volBar = document.createElement('div');
    volBar.className = 'fm-volumes-grid';
    var vHtml = '';
    for (var v = 0; v < fmVolumes.length; v++) {
      var vl = fmVolumes[v], isV = fmCurrentPath && fmCurrentPath.indexOf(vl.path) === 0;
      var ico = vl.kind === 'otg' ? '&#128268;' : (vl.kind === 'sdcard' ? '&#128190;' : '&#128241;');
      vHtml += '<button type="button" class="fm-vol-chip' + (isV ? ' active' : '') + '" data-fm-vol="' + esc(vl.path) + '">' + ico + ' ' + esc(vl.name) + ' (' + esc(fmFormatBytes(vl.freeBytes)) + ' free)</button>';
    }
    volBar.innerHTML = vHtml;
    area.appendChild(volBar);

    // 3. Breadcrumbs & Up Bar
    var activeRoot = fmActiveVolumeRoot();
    var canGoUp = fmCurrentPath && activeRoot && fmCurrentPath !== activeRoot && fmCurrentPath.length > activeRoot.length;
    var crumbBar = document.createElement('div');
    crumbBar.className = 'fm-crumb-bar';
    var relPath = (activeRoot && fmCurrentPath.indexOf(activeRoot) === 0) ? fmCurrentPath.slice(activeRoot.length) : fmCurrentPath;
    var segs = String(relPath || '').split('/').filter(Boolean);
    var cHtml = (canGoUp ? '<button type="button" class="fm-vol-chip" id="fmUpDirBtn">&lsaquo; Up</button>' : '') +
      '<button type="button" class="fm-vol-chip" data-fm-vol="' + esc(activeRoot) + '">Root</button>';
    var accPath = activeRoot;
    for (var c0 = 0; c0 < segs.length; c0++) {
      accPath += '/' + segs[c0];
      cHtml += '<button type="button" class="fm-vol-chip' + (c0 === segs.length - 1 ? ' active' : '') + '" data-fm-vol="' + esc(accPath) + '">/ ' + esc(segs[c0]) + '</button>';
    }
    crumbBar.innerHTML = cHtml;
    area.appendChild(crumbBar);

    var volBtns = $$('[data-fm-vol]', area);
    for (var vb = 0; vb < volBtns.length; vb++) volBtns[vb].onclick = function () {
      fmCurrentPath = this.getAttribute('data-fm-vol');
      filter = 'all'; fileTypeTab = 'all'; fileExtFilter = 'all'; fileExtQuery = '';
      activeSubSections.filemanager = '__all__';
      clearSelection(); render();
    };
    if ($('#fmUpDirBtn')) $('#fmUpDirBtn').onclick = function () {
      var idx = fmCurrentPath.lastIndexOf('/');
      if (idx > 0) fmCurrentPath = fmCurrentPath.slice(0, idx);
      if (activeRoot && fmCurrentPath.length < activeRoot.length) fmCurrentPath = activeRoot;
      clearSelection(); render();
    };

    // 4. Organized by Format & Sub-Format Grid (Full Files Section Parity)
    var fmListHost = document.createElement('div');
    fmListHost.id = 'fmListHost';
    area.appendChild(fmListHost);
    if (displayedPool.length) {
      var holder = document.createElement('div');
      holder.innerHTML = buildOrganizedFilesHtml(displayedPool, priv);
      mountScrollableContent(fmListHost, holder, displayedPool.length);
      bindFmCards(fmListHost);
    } else {
      var empty = document.createElement('div'); empty.className = 'empty-state';
      var isFilteredOut = !!(fmHasPerm && fmEntries.length > 0 && !displayedPool.length);
      var emptyTitle = !fmHasPerm ? 'Storage access needed' : (fmLastError ? 'Cannot read directory' : (isFilteredOut ? ('0 shown (' + fmEntries.length + ' hidden by filter)') : 'Empty folder'));
      var emptyDesc = !fmHasPerm ? 'Tap Grant Storage Access above to unlock Internal, SD Card & USB OTG browsing.'
        : (fmLastError ? fmLastError : (isFilteredOut ? 'A format, extension, category, tag, or section filter is hiding items here.' : 'Use + Folder, + File, or + Import at the bottom.'));
      empty.innerHTML = '<div class="empty-icon">&#128193;</div><h3>' + esc(emptyTitle) + '</h3>' +
        '<p>' + esc(emptyDesc) + '</p>' +
        (isFilteredOut ? '<button type="button" class="act5-btn" id="fmResetFiltersBtn" style="margin-top:8px"><span>Reset Filters &amp; Show All (' + fmEntries.length + ')</span></button>' : '');
      fmListHost.appendChild(empty);
      if ($('#fmResetFiltersBtn')) $('#fmResetFiltersBtn').onclick = function () {
        filter = 'all'; fileTypeTab = 'all'; fileExtFilter = 'all'; fileExtQuery = ''; query = '';
        activeSubSections.filemanager = '__all__'; secTaxFilterState.filemanager = { cat: '', tag: '', catQ: '', tagQ: '' };
        render();
      };
    }
  }

  function renderFolders() {
    var priv = isPrivateActive(), itemsRaw = computeFolderItems();
    var scTaxKey = activeSecTaxKey(), taxHtml = renderSectionTaxBlocksHtml(scTaxKey, itemsRaw, priv);
    var items = itemsRaw.filter(function (fi) { return itemMatchesSectionTax(fi, scTaxKey); });
    var subSecHtml = renderSubsectionBar('folders', priv) + taxHtml;
    renderItemGrid((priv ? t('priv') + ' ' : '') + t('folders'), items, priv, '', 'Use Create / Import below to create folders, subfolders, or import device directories.', null, subSecHtml);
    wireSubsectionBar('folders');
    wireSectionTaxBlocks(scTaxKey, priv, itemsRaw);
  }

  function renderItemGrid(titleHtml, items, priv, extraHeaderHtml, emptyText, selFolder, subBannerHtml) {
    var area = $('#contentArea');
    var showSecReorder = (view !== 'pinned' && view !== 'more');
    var secReorderBtn = showSecReorder ? '<button class="subtab-btn reorder-pill-btn' + (activeDialogTriggerId === 'btnReorderSection' ? ' active' : '') + '" id="btnReorderSection" style="margin-left:7px">&#8645; ' + esc(t('reorder')) + '</button>' : '';
    setTopSlideContent('<div class="content-heading"><div class="content-heading-left">' +
      (selFolder ? '<button class="folder-back" id="folderBack">&lsaquo; ' + esc(selFolder.parentId ? 'Up' : t('folders')) + '</button>' : '') +
      '<h2>' + titleHtml + '</h2>' + secReorderBtn + (extraHeaderHtml || '') +
      '</div><span class="result-total">' + items.length + ' items</span></div>' + (subBannerHtml || ''));
    area.innerHTML = '';

    if (items.length) {
      var grid = document.createElement('div'); grid.className = 'note-grid';
      var html = '';
      for (var k = 0; k < items.length; k++) {
        var it = items[k];
        if (it.kind === 'sfile') html += renderStandaloneFileCard(it.sfile, priv, it.originLabel);
        else if (it.kind === 'nasset') html += renderNoteAssetFileCard(it.note, it.asset, priv, it.originLabel);
        else if (it.kind === 'file') html += renderFileCard(it.folder, it.file, priv, it.originLabel);
        else if (it.kind === 'folder') html += renderFolderCard(it.folder, priv);
        else if (it.kind === 'cat' || it.kind === 'tag') html += renderTaxPinCard(it, priv);
        else html += renderNoteCard(it.note, priv);
      }
      grid.innerHTML = html;
      mountScrollableContent(area, grid, items.length);
    } else {
      var empty = document.createElement('div'); empty.className = 'empty-state';
      empty.innerHTML =
        '<div class="empty-icon">' + (priv ? '&#128274;' : '&#10035;') + '</div>' +
        '<h3>' + (query || hasActiveAdvFilter() ? 'No matching items' : 'Nothing here yet') + '</h3>' +
        '<p>' + esc(emptyText || 'Use Create / Import at the bottom, or swipe up bottom handle for Categories, Tags & Filters.') + '</p>';
      area.appendChild(empty);
    }
    if ($('#btnReorderSection')) $('#btnReorderSection').onclick = function () {
      activeDialogTriggerId = this.id; this.classList.add('active');
      if (items.length < 2) { showToast('Add 2+ items to reorder.'); return; }
      openReorderSectionDialog(items);
    };
  }

  function renderNoteCard(note, priv) {
    var key = 'note:' + note.id, selected = !!selectedKeys[key], f = currentFolder(note.folderId);
    var numLabel = (typeof note.assignedNumber === 'number' && note.assignedNumber > 0) ? ('#' + note.assignedNumber) : '#';
    var badges = '<button class="badge num-btn" type="button" data-assign-key="' + esc(key) + '" title="Tap to change or swap # Count">' + SVG_EDIT_SM + esc(numLabel) + '</button>';
    if (note.isDraft) badges += '<span class="badge draft">Draft</span>';
    else badges += '<span class="badge type-badge">' + (note.kind === 'article' ? (SVG_ART + 'Article') : (SVG_NOTE + 'Note')) + '</span>';
    if (note.locked) badges += '<span class="badge locked-badge">' + SVG_LOCK + 'Locked</span>';
    if (priv) badges += '<span class="badge priv">Private</span>';
    if (note.pinned) badges += '<span class="badge pin">' + SVG_PIN + 'PIN</span>';
    if (note.pinnedNotif) badges += '<span class="badge notif icon-only-badge" title="Pinned to Notification Bar">' + SVG_BELL + '</span>';
    if (note.category) badges += '<span class="badge">' + esc(note.category) + '</span>';
    if (f && !folderId) badges += '<span class="badge">' + esc(f.name) + '</span>';

    var img = (note.featureImage && note.featureImage.path && !note.featureAuto) ? note.featureImage : null, assets = note.assets || [];
    var preview = plainText(note.content) || (note.tags ? ('Tags: ' + note.tags) : (assets.length ? (assets.length + ' media/file(s)') : 'Tap to edit...'));
    var descHtml = note.description ? '<div class="folder-desc">' + esc(note.description) + '</div>' : '';
    var imgHtml = img ? '<img class="card-image" src="' + esc(attachmentUrl(img)) + '" alt="">' : '';
    var footerRight = note.reminderAt ? ('R ' + formatDateTimeSec(note.reminderAt)) : (note.expiresAt ? ('T ' + timeLeftLabel(note.expiresAt)) : (note.tags ? ('#' + esc(note.tags.split(',')[0].trim())) : (assets.length ? (assets.length + ' file' + (assets.length === 1 ? '' : 's')) : '')));
    if (note.reminderAt && note.reminderAt > now()) badges += '<span class="badge notif" title="Reminder: ' + esc(formatDateTimeSec(note.reminderAt)) + '">' + SVG_BELL + esc(formatDateTimeSec(note.reminderAt)) + '</span>';

    return '<article class="note-card' + (selected ? ' card-selected' : '') + '" data-item-key="' + esc(key) + '" data-note-id="' + esc(note.id) + '">' +
      '<div class="card-top"><div class="card-badges">' + badges + '</div>' +
      (selectMode ? '<span class="sel-check">' + (selected ? '&#10003;' : '') + '</span>' : '<button class="card-menu" data-note-menu="' + esc(note.id) + '" aria-label="Note actions">&#8942;</button>') +
      '</div><h3>' + esc(note.title || 'Untitled') + '</h3>' + descHtml + imgHtml +
      '<div class="note-preview">' + esc(preview) + '</div>' +
      '<div class="card-bottom"><span>' + esc(formatDateTimeSec(note.createdAt || note.updatedAt)) + '</span><span>' + esc(footerRight) + '</span></div></article>';
  }

  function renderFolderCard(fld, priv) {
    var key = 'folder:' + fld.id, selected = !!selectedKeys[key], noteCount = 0, fileCount = 0;
    for (var ni = 0; ni < state.notes.length; ni++) if (state.notes[ni].folderId === fld.id && !state.notes[ni].trashedAt && !!state.notes[ni].isPrivate === priv) noteCount++;
    var atts = fld.attachments || [];
    for (var ai = 0; ai < atts.length; ai++) if (!!atts[ai].isPrivate === priv) fileCount++;
    var cover = (fld.cover && fld.cover.path) ? '<img class="folder-cover" src="' + esc(attachmentUrl(fld.cover)) + '" alt="">' : '';
    var numLabel = (typeof fld.assignedNumber === 'number' && fld.assignedNumber > 0) ? ('#' + fld.assignedNumber) : '#';
    var badges = '<button class="badge num-btn" type="button" data-assign-key="' + esc(key) + '" title="Tap to change or swap # Count">' + SVG_EDIT_SM + esc(numLabel) + '</button>';
    badges += '<span class="badge type-badge">' + SVG_FOLDER + 'Folder</span>';
    if (fld.locked) badges += '<span class="badge locked-badge">' + SVG_LOCK + 'Locked</span>';
    if (priv) badges += '<span class="badge priv">Private</span>';
    if (fld.pinned) badges += '<span class="badge pin">' + SVG_PIN + 'PIN</span>';
    if (fld.pinnedNotif) badges += '<span class="badge notif icon-only-badge" title="Pinned to Notification Bar">' + SVG_BELL + '</span>';
    if (fld.category) badges += '<span class="badge">' + esc(fld.category) + '</span>';
    if (fld.reminderAt && fld.reminderAt > now()) badges += '<span class="badge notif" title="Reminder: ' + esc(formatDateTimeSec(fld.reminderAt)) + '">' + SVG_BELL + esc(formatDateTimeSec(fld.reminderAt)) + '</span>';
    var descHtml = fld.description ? ('<div class="folder-desc">' + esc(fld.description) + '</div>') : '';
    return '<article class="folder-card' + (selected ? ' card-selected' : '') + '" data-item-key="' + esc(key) + '" data-folder-id="' + esc(fld.id) + '">' +
      cover + '<div class="card-top"><div class="card-badges">' + badges + '</div>' +
      (selectMode ? '<span class="sel-check">' + (selected ? '&#10003;' : '') + '</span>' : '<button class="card-menu" data-folder-menu="' + esc(fld.id) + '" aria-label="Folder actions">&#8942;</button>') +
      '</div><h3>' + esc(fld.name || 'Untitled folder') + '</h3>' + descHtml +
      '<div class="card-bottom"><span>' + noteCount + ' items · ' + fileCount + ' files</span><span>' + esc(formatDateTimeSec(fld.createdAt || fld.updatedAt)) + '</span></div></article>';
  }

  function renderFileCard(folder, file, priv, originLabel) {
    var key = 'file:' + folder.id + ':' + file.id, selected = !!selectedKeys[key];
    var name = file.name || 'File', dot = name.lastIndexOf('.'), ext = dot > 0 ? name.slice(dot + 1).toUpperCase().slice(0, 6) : 'FILE';
    var numLabel = (typeof file.assignedNumber === 'number' && file.assignedNumber > 0) ? ('#' + file.assignedNumber) : '#';
    var badges = '<button class="badge num-btn" type="button" data-assign-key="' + esc(key) + '" title="Tap to change or swap # Count">' + SVG_EDIT_SM + esc(numLabel) + '</button>';
    if (priv) badges += '<span class="badge priv">Private</span>';
    if (file.pinned) badges += '<span class="badge pin">' + SVG_PIN + 'PIN</span>';
    if (file.pinnedNotif) badges += '<span class="badge notif icon-only-badge" title="Pinned to Notification Bar">' + SVG_BELL + '</span>';
    if (file.reminderAt && file.reminderAt > now()) badges += '<span class="badge notif" title="Reminder: ' + esc(formatDateTimeSec(file.reminderAt)) + '">' + SVG_BELL + esc(formatDateTimeSec(file.reminderAt)) + '</span>';
    badges += '<span class="badge file">' + SVG_FILE + esc(ext) + '</span>';
    if (file.category) badges += '<span class="badge">' + esc(file.category) + '</span>';
    var origTxt = originLabel || ('Folder: ' + folder.name);
    badges += '<span class="badge origin-badge" title="' + esc(origTxt) + '">' + esc(origTxt) + '</span>';
    var descHtml = file.description ? ('<div class="folder-desc">' + esc(file.description) + '</div>') : '';
    return '<article class="note-card' + (selected ? ' card-selected' : '') + '" data-item-key="' + esc(key) + '" data-file-id="' + esc(file.id) + '" data-file-folder="' + esc(folder.id) + '">' +
      '<div class="card-top"><div class="card-badges">' + badges + '</div>' +
      (selectMode ? '<span class="sel-check">' + (selected ? '&#10003;' : '') + '</span>' : '<button class="card-menu" data-file-menu="' + esc(file.id) + '" data-file-folder="' + esc(folder.id) + '" aria-label="File actions">&#8942;</button>') +
      '</div><h3>' + esc(name) + '</h3>' + descHtml +
      '<div class="note-preview">' + esc(origTxt + ' · ' + (file.mimeType || 'File')) + '</div>' +
      '<div class="card-bottom"><span>' + esc(formatDateTimeSec(file.addedAt || folder.createdAt)) + '</span><span>' + (file.tags ? ('#' + esc(file.tags.split(',')[0].trim())) : 'Tap to open') + '</span></div></article>';
  }

  function renderStandaloneFileCard(sfile, priv, originLabel) {
    var key = 'sfile:' + sfile.id, selected = !!selectedKeys[key];
    var name = sfile.name || 'File', dot = name.lastIndexOf('.'), ext = dot > 0 ? name.slice(dot + 1).toUpperCase().slice(0, 6) : 'FILE';
    var numLabel = (typeof sfile.assignedNumber === 'number' && sfile.assignedNumber > 0) ? ('#' + sfile.assignedNumber) : '#';
    var badges = '<button class="badge num-btn" type="button" data-assign-key="' + esc(key) + '" title="Tap to change or swap # Count">' + SVG_EDIT_SM + esc(numLabel) + '</button>';
    if (priv) badges += '<span class="badge priv">Private</span>';
    if (sfile.pinned) badges += '<span class="badge pin">' + SVG_PIN + 'PIN</span>';
    if (sfile.pinnedNotif) badges += '<span class="badge notif icon-only-badge" title="Pinned to Notification Bar">' + SVG_BELL + '</span>';
    if (sfile.reminderAt && sfile.reminderAt > now()) badges += '<span class="badge notif" title="Reminder: ' + esc(formatDateTimeSec(sfile.reminderAt)) + '">' + SVG_BELL + esc(formatDateTimeSec(sfile.reminderAt)) + '</span>';
    badges += '<span class="badge file">' + SVG_FILE + esc(ext) + '</span>';
    if (sfile.category) badges += '<span class="badge">' + esc(sfile.category) + '</span>';
    var origTxt = originLabel || sectionOriginName(sfile.originSection || 'files');
    badges += '<span class="badge origin-badge" title="' + esc(origTxt) + '">' + esc(origTxt) + '</span>';
    var descHtml = sfile.description ? ('<div class="folder-desc">' + esc(sfile.description) + '</div>') : '';
    return '<article class="note-card' + (selected ? ' card-selected' : '') + '" data-item-key="' + esc(key) + '" data-sfile-id="' + esc(sfile.id) + '">' +
      '<div class="card-top"><div class="card-badges">' + badges + '</div>' +
      (selectMode ? '<span class="sel-check">' + (selected ? '&#10003;' : '') + '</span>' : '<button class="card-menu" data-sfile-menu="' + esc(sfile.id) + '" aria-label="File actions">&#8942;</button>') +
      '</div><h3>' + esc(name) + '</h3>' + descHtml +
      '<div class="note-preview">' + esc('From ' + origTxt + ' · ' + (sfile.mimeType || 'File')) + '</div>' +
      '<div class="card-bottom"><span>' + esc(formatDateTimeSec(sfile.createdAt || sfile.updatedAt)) + '</span><span>' + (sfile.tags ? ('#' + esc(sfile.tags.split(',')[0].trim())) : 'Tap to open') + '</span></div></article>';
  }

  function renderNoteAssetFileCard(note, asset, priv, originLabel) {
    var aid = asset.id || 'cov';
    var name = asset.name || (asset.kind === 'image' ? 'Image' : (asset.kind === 'video' ? 'Video' : 'Attachment'));
    var dot = name.lastIndexOf('.'), ext = dot > 0 ? name.slice(dot + 1).toUpperCase().slice(0, 6) : (asset.kind ? asset.kind.toUpperCase() : 'FILE');
    var origTxt = originLabel || noteOriginLabel(note);
    var badges = '<span class="badge num-btn" style="pointer-events:none">' + esc('#' + (note.assignedNumber || '-')) + '</span>';
    if (priv) badges += '<span class="badge priv">Private</span>';
    badges += '<span class="badge file">' + SVG_FILE + esc(ext) + '</span>';
    if (note.category) badges += '<span class="badge">' + esc(note.category) + '</span>';
    badges += '<span class="badge origin-badge" title="' + esc(origTxt) + '">' + esc(origTxt) + '</span>';
    return '<article class="note-card" data-nasset-note="' + esc(note.id) + '" data-nasset-path="' + esc(asset.path || '') + '" data-nasset-mime="' + esc(asset.mimeType || 'application/octet-stream') + '" data-nasset-name="' + esc(name) + '">' +
      '<div class="card-top"><div class="card-badges">' + badges + '</div>' +
      '<button class="card-menu" data-nasset-menu="' + esc(note.id) + ':' + esc(aid) + '" aria-label="Attachment actions">&#8942;</button>' +
      '</div><h3>' + esc(name) + '</h3>' +
      '<div class="note-preview">' + esc('Origin: ' + origTxt) + '</div>' +
      '<div class="card-bottom"><span>' + esc(formatDateTimeSec(note.updatedAt || note.createdAt)) + '</span><span>Tap to open</span></div></article>';
  }

  function renderMore() {
    var area = $('#contentArea');
    var quickOn = hasNative() && window.NativeNotes.isQuickNotificationEnabled ? window.NativeNotes.isQuickNotificationEnabled() : false;
    var lockText = lockConfig.appLock ? ('App Lock: ' + (lockConfig.useBiometric ? 'Bio+' : '') + lockConfig.lockMethod.toUpperCase()) : (hasAnySectionLock() ? 'Section locks on' : 'Unlocked');
    var langLabel = (state.prefs.lang || 'en').toUpperCase();
    var opLabel = (state.prefs.themeOpacity || 82) + '%';
    var stState = (hasNative() && window.NativeNotes.getStealthState) ? JSON.parse(window.NativeNotes.getStealthState() || '{}') : { mode: 'default' };
    var sndOn = state.prefs && state.prefs.sounds && state.prefs.sounds.enabled;
    var themeCount = (state.themes || []).length;
    var cards = [
      ['locks', '&#128274;', t('secLocks'), t('secDesc'), lockText],
      ['theme', '&#9681;', 'Theme Studio', 'Themes, Categories, Tags, Reorder & AI Map', (state.prefs.theme || 'DARK') + ' · ' + opLabel + (themeCount ? (' · ' + themeCount) : '')],
      ['stealth', '&#9737;', 'Icon & Disguise', 'KitKat Calculator, Import Storage Icon & Title', (stState.mode || 'default').toUpperCase()],
      ['ambience', '&#9835;', 'Sounds & Ambience', 'Element SFX, Image, GIF, Video & Song', sndOn ? 'SFX ON · ' + ((state.prefs.ambience && state.prefs.ambience.enabled) ? 'BG ON' : 'BG Off') : 'SFX Off'],
      ['notif', '&#128276;', t('notifBar'), '7-Step Capture, Notification Tile Targets & Reminders', quickOn ? 'Active · Targets' : 'Widget · Targets'],
      ['backup', '&#8681;', t('backupExp'), 'Settings, ZIP/7z, .txt & Restore', 'On device'],
      ['faq', '?', 'How to Use · FAQ', 'Interactive Guide, Shortcuts & Widget', 'Guide'],
      ['about', '#', t('aboutSup'), 'Unique Select · License & Repo (' + langLabel + ')', 'Notes 3.0.7']
    ];
    area.innerHTML = '<div class="content-heading"><div class="content-heading-left"><h2>' + esc(t('settingsTools')) + '</h2></div><span class="result-total">Notes 3.0.7</span></div>';
    var grid = document.createElement('div'); grid.className = 'more-grid more-grid-4';
    var html = '';
    for (var c = 0; c < cards.length; c++) {
      var row = cards[c];
      html += '<button class="more-card" data-more="' + row[0] + '"><div><div class="more-icon">' + row[1] + '</div><h3>' + esc(row[2]) + '</h3><p>' + esc(row[3]) + '</p></div><span class="value">' + esc(row[4]) + '</span></button>';
    }
    grid.innerHTML = html; area.appendChild(grid);

    // Keep All Notes, Reorder, Quick Search, Subsections & Section Taxonomy accessible even while in Settings
    var mPriv = isPrivateActive(), notesAllRaw = computeScopedItems('notes');
    var notesTopReorder = '<button class="subtab-btn reorder-pill-btn' + (activeDialogTriggerId === 'btnReorderSection' ? ' active' : '') + '" id="btnReorderSection" style="margin-left:7px">&#8645; ' + esc(t('reorder')) + '</button>';
    var notesTopHtml = '<div class="content-heading"><div class="content-heading-left"><h2 id="topAllNotesJump" style="cursor:pointer">' + esc((mPriv ? t('priv') + ' ' : '') + t('all') + ' ' + t('notes')) + '</h2>' + notesTopReorder +
      '</div><span class="result-total">' + notesAllRaw.length + ' items</span></div>' +
      renderSubsectionBar('notes', mPriv) + renderSectionTaxBlocksHtml('notes', notesAllRaw, mPriv);
    setTopSlideContent(notesTopHtml);
    wireSubsectionBar('notes');
    wireSectionTaxBlocks('notes', mPriv, notesAllRaw);
    if ($('#topAllNotesJump')) $('#topAllNotesJump').onclick = function () { view = 'notes'; filter = 'all'; folderId = null; render(); };
    if ($('#btnReorderSection')) $('#btnReorderSection').onclick = function () {
      activeDialogTriggerId = this.id; this.classList.add('active');
      if (notesAllRaw.length < 2) { showToast('Add 2+ items to reorder.'); return; }
      openReorderSectionDialog(notesAllRaw);
    };
  }

  function attachmentUrl(asset) {
    if (!asset) return '';
    if (asset.dataUri) return asset.dataUri;
    if (!asset.path || !hasNative() || !window.NativeNotes.attachmentUrl) return '';
    return window.NativeNotes.attachmentUrl(asset.path, asset.mimeType || 'application/octet-stream');
  }

  // ---- Security & Single-Prompt Biometrics (with Key Reset on EVERY Scope) ----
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
    if (scope && scope.indexOf('mt_') === 0) return !!(sc.hasPin || sc.hasPass);
    return !!(sc.hasPin || sc.hasPass || lockConfig.hasPin || lockConfig.hasPassword);
  }

  var mtUnlockState = null;

  function promptUnlock(scopeKey, title, subtitle, cancelable, onGranted) {
    activeLockScope = scopeKey || 'app';
    refreshLockConfig();
    var map = lockConfig.sectionSecrets || {}, sc = map[activeLockScope] || {};
    var isMtScope = activeLockScope.indexOf('mt_') === 0;
    var bioAvail = !!lockConfig.biometricAvailable;

    if (isMtScope) {
      var mtNote = (editorNote && ('mt_' + editorNote.id) === activeLockScope) ? editorNote : null;
      var mtCfg = (mtNote && mtNote.mtLock) || { mode: 'pin', requireBoth: false };
      var m = mtCfg.mode || 'pin', reqBoth = !!mtCfg.requireBoth;
      var hasMtPin = !!sc.hasPin && (m === 'pin' || m === 'bio_pin' || m === 'pin_pass');
      var hasMtPass = !!sc.hasPass && (m === 'password' || m === 'bio_pass' || m === 'pin_pass');
      var useMtBio = bioAvail && (m === 'biometric' || m === 'bio_pin' || m === 'bio_pass');
      if (m === 'none' || (!hasMtPin && !hasMtPass && !useMtBio)) { onGranted(); return; }

      mtUnlockState = {
        mode: m, requireBoth: reqBoth,
        needBio: useMtBio && (m === 'biometric' || reqBoth),
        needPin: hasMtPin, needPass: hasMtPass,
        bioOk: false, pinOk: false, passOk: false
      };
      lockCallback = function () { sessionUnlocked[activeLockScope] = true; mtUnlockState = null; closeLockScreen(); onGranted(); };
      lockCancelable = cancelable;
      $('#lockEyebrow').textContent = 'MINI THEATRE LOCK';
      $('#lockTitle').textContent = title || 'Unlock Mini Theatre';
      $('#lockSecretInput').value = '';
      var showPassFirst = !hasMtPin && hasMtPass;
      $('#lockSecretInput').type = showPassFirst ? 'password' : 'tel';
      $('#lockSecretInput').placeholder = showPassFirst ? 'Enter Dedicated Password' : 'Enter Dedicated PIN';
      $('#lockBioBtn').classList.toggle('hidden', !useMtBio);
      $('#lockCancelBtn').classList.toggle('hidden', !cancelable);
      $('#lockScrim').classList.remove('hidden');

      if (useMtBio && hasNative() && window.NativeNotes.requestBiometric) {
        $('#lockSubtitle').textContent = 'Waiting for Biometric verification...';
        $('#lockInputWrap').classList.toggle('hidden', m === 'biometric' || reqBoth);
        $('#lockUnlockBtn').classList.toggle('hidden', m === 'biometric' || reqBoth);
        window.NativeNotes.requestBiometric(title || 'Unlock Mini Theatre', subtitle || 'Verify identity for Mini Theatre', !!(hasMtPin || hasMtPass));
      } else {
        $('#lockSubtitle').textContent = subtitle || (hasMtPin && hasMtPass && reqBoth ? 'Step 1/2: Enter Dedicated PIN.' : 'Enter Dedicated PIN or Password (app lock PIN/Pass not accepted).');
        $('#lockInputWrap').classList.remove('hidden');
        $('#lockUnlockBtn').classList.remove('hidden');
        setTimeout(function () { $('#lockSecretInput').focus(); }, 60);
      }
      return;
    }

    mtUnlockState = null;
    var secMode = sc.mode || '';
    var hasSecCustom = !!(sc.hasPin || sc.hasPass || sc.hasBio || secMode === 'biometric');
    var hasPin = hasSecCustom ? !!sc.hasPin : !!lockConfig.hasPin;
    var hasPass = hasSecCustom ? !!sc.hasPass : !!lockConfig.hasPassword;
    var hasAnyCred = hasPin || hasPass;
    var method = secMode || lockConfig.lockMethod || 'biometric';
    var tryBio = (lockConfig.useBiometric || method === 'biometric') && bioAvail;

    if (!hasAnyCred && !tryBio) { onGranted(); return; }

    lockCallback = function () { sessionUnlocked[activeLockScope] = true; closeLockScreen(); onGranted(); };
    lockCancelable = cancelable;

    $('#lockEyebrow').textContent = activeLockScope === 'app' ? 'APP LOCK' : (activeLockScope === 'notepad' ? 'NOTEPAD LOCK' : 'SECTION LOCK');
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

  function closeLockScreen() { mtUnlockState = null; $('#lockScrim').classList.add('hidden'); $('#lockSecretInput').value = ''; lockCallback = null; }

  window.onBiometricResult = function (ok) {
    if (ok && lockCallback) {
      if (activeLockScope && activeLockScope.indexOf('mt_') === 0 && mtUnlockState && mtUnlockState.requireBoth && (mtUnlockState.needPin || mtUnlockState.needPass)) {
        mtUnlockState.bioOk = true;
        if ((mtUnlockState.needPin && !mtUnlockState.pinOk) || (mtUnlockState.needPass && !mtUnlockState.passOk)) {
          var askPass = (!mtUnlockState.needPin && mtUnlockState.needPass) || (mtUnlockState.needPin && mtUnlockState.pinOk);
          $('#lockSubtitle').textContent = 'Biometric verified. Now enter Dedicated ' + (askPass ? 'Password.' : 'PIN.');
          $('#lockSecretInput').type = askPass ? 'password' : 'tel';
          $('#lockSecretInput').placeholder = askPass ? 'Enter Dedicated Password' : 'Enter Dedicated PIN';
          $('#lockSecretInput').value = '';
          $('#lockInputWrap').classList.remove('hidden');
          $('#lockUnlockBtn').classList.remove('hidden');
          setTimeout(function () { $('#lockSecretInput').focus(); }, 60);
          return;
        }
      }
      lockCallback(); return;
    }
    var map = lockConfig.sectionSecrets || {}, sc = map[activeLockScope] || {};
    var hasAnyCred = (activeLockScope && activeLockScope.indexOf('mt_') === 0)
      ? !!(sc.hasPin || sc.hasPass)
      : !!(sc.hasPin || sc.hasPass || lockConfig.hasPin || lockConfig.hasPassword);
    if (hasAnyCred) {
      $('#lockSubtitle').textContent = 'Enter PIN or Password to continue.';
      $('#lockInputWrap').classList.remove('hidden');
      $('#lockUnlockBtn').classList.remove('hidden');
      setTimeout(function () { $('#lockSecretInput').focus(); }, 60);
    } else {
      showToast((activeLockScope && activeLockScope.indexOf('mt_') === 0) ? 'Biometric verification required.' : 'Set a backup PIN or Password in Security.');
      if (lockCancelable) closeLockScreen();
    }
  };

  window.onAppResumeLockCheck = function () {
    calcUnlockedSession = false;
    syncCalculatorDisguise();
    refreshLockConfig();
    var stdLocked = lockConfig.sectionLocks && lockConfig.sectionLocks.std_whole;
    if (lockConfig.appLock || stdLocked || isPrivateActive()) {
      sessionUnlocked = { app: false };
      if (isPrivateActive()) { wholePrivate = false; resetAllSectionPrivate(); }
      if (lockConfig.appLock) promptUnlock('app', 'Notes Locked', 'App Lock is enabled.', false, function () { render(); });
      else if (stdLocked) promptUnlock('std_whole', 'Standard Space Locked', 'Verify to open Standard workspace.', false, function () { render(); });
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

  function exitPrivateToStandard(targetView) {
    var finish = function () {
      wholePrivate = false; resetAllSectionPrivate();
      if (targetView) view = targetView;
      folderId = null; clearSelection(); render(); showToast('Returned to Standard Space');
    };
    if (lockConfig.sectionLocks && lockConfig.sectionLocks.std_whole && !sessionUnlocked.std_whole) {
      promptUnlock('std_whole', 'Standard Space Locked', 'Verify to enter Standard Space.', true, finish);
    } else finish();
  }

  function toggleWholePrivate(targetView) {
    if (wholePrivate) { exitPrivateToStandard(targetView); return; }
    var lockKey = (targetView === 'articles' || targetView === 'pinned' || targetView === 'folders' || targetView === 'categories' || targetView === 'tags')
      ? ((lockConfig.sectionLocks && lockConfig.sectionLocks[targetView] && !lockConfig.sectionLocks.whole) ? targetView : 'whole')
      : 'whole';
    enterPrivateScope(lockKey, 'Private Space', function () {
      wholePrivate = true; if (targetView) view = targetView;
      folderId = null; clearSelection(); render(); showToast('Private Space active');
    });
  }

  function toggleSectionPrivate(secKey) {
    if (wholePrivate) { showToast('Whole Private Space is active. Tap Private × to exit.'); return; }
    if (sectionPrivate[secKey]) {
      var targetV = (secKey === 'categories' || secKey === 'tags') ? secKey : view;
      checkSectionAccess(targetV, secKey, function () {
        sectionPrivate[secKey] = false;
        if (secKey === 'categories' || secKey === 'tags') view = secKey;
        else if (view === 'folders') folderFilter = secKey;
        else filter = secKey;
        clearSelection(); render(); showToast('Standard ' + secKey);
      });
      return;
    }
    enterPrivateScope(secKey, 'Private ' + secKey, function () {
      sectionPrivate[secKey] = true;
      if (secKey === 'categories' || secKey === 'tags') view = secKey;
      else if (view === 'folders') folderFilter = secKey;
      else filter = secKey;
      clearSelection(); render(); showToast('Private ' + secKey + ' active');
    });
  }

  // ---- Pinning ----
  function nextPinOrder() {
    var max = 0, list = state.notes.concat(state.folders);
    for (var i = 0; i < list.length; i++) if (list[i].pinned && typeof list[i].pinOrder === 'number' && list[i].pinOrder >= max) max = list[i].pinOrder + 1;
    return max;
  }

  function openPinOptionsDialog(item, itemKind) {
    var canNotif = (itemKind !== 'fm' && itemKind !== 'mt');
    var isSec = !!item.pinned, isSub = !!item.pinnedSub, isBar = canNotif && !!item.pinnedNotif;
    var stickyChecked = item.notifSticky !== false ? ' checked' : '';
    var clsSec = isSec ? ' active-opt' : '';
    var clsSub = isSub ? ' active-opt' : '';
    var clsBar = isBar ? ' active-opt' : '';
    var clsBoth = (isSec && isSub && (!canNotif || isBar)) ? ' active-opt' : '';

    var body =
      (canNotif ? '<label class="toggle-row"><span>Sticky Notification (Non-dismissible)</span><input type="checkbox" id="pinStickyChk"' + stickyChecked + '></label>' : '') +
      '<div class="action-hub-grid">' +
        '<button class="action-hub-btn' + clsSec + '" data-pinopt="sec">' + SVG_PIN + '<span>' + (isSec ? 'Pin Section (ON)' : 'Pin Section') + '</span></button>' +
        '<button class="action-hub-btn' + clsSub + '" data-pinopt="sub">' + SVG_CAT + '<span>' + (isSub ? 'Pin Subsection (ON)' : 'Pin Subsection') + '</span></button>' +
        (canNotif ? ('<button class="action-hub-btn' + clsBar + '" data-pinopt="notif">' + SVG_BELL + '<span>' + (isBar ? 'Notification Bar (ON)' : 'Notification Bar') + '</span></button>') : '') +
        (canNotif ? ('<button class="action-hub-btn' + clsBoth + '" data-pinopt="both">' + SVG_PIN + '<span>Pin to Both</span></button>') : '') +
        '<button class="action-hub-btn danger" data-pinopt="none">' + SVG_DEL + '<span>Unpin All</span></button>' +
      '</div>';
    showDialog({
      dialogId: 'pin-opt:' + (item.id || item.name || itemKind),
      icon: '&#9733;', eyebrow: 'PIN OPTIONS', title: item.title || item.name || 'Pin', body: body,
      actions: [{ label: 'Cancel', onClick: closeDialog }]
    });

    var btns = $$('[data-pinopt]');
    for (var i = 0; i < btns.length; i++) btns[i].onclick = function () {
      var opt = this.getAttribute('data-pinopt'), isSticky = $('#pinStickyChk') ? $('#pinStickyChk').checked : true;
      var blockedPriv = !!item.isPrivate || ((itemKind === 'cat' || itemKind === 'tag') && isPrivateActive());
      if (opt === 'sec') {
        if (isSec) item.pinned = false;
        else { if (!item.pinned) item.pinOrder = nextPinOrder(); item.pinned = true; }
      } else if (opt === 'sub') {
        item.pinnedSub = !item.pinnedSub;
      } else if (opt === 'notif') {
        if (blockedPriv) { showToast('Private items stay off the notification bar.'); return; }
        if (isBar) item.pinnedNotif = false;
        else { item.pinnedNotif = true; item.notifSticky = isSticky; }
      } else if (opt === 'both') {
        if (blockedPriv) { showToast('Private items stay off the notification bar.'); return; }
        if (!item.pinned) item.pinOrder = nextPinOrder();
        item.pinned = true; item.pinnedSub = true; item.pinnedNotif = true; item.notifSticky = isSticky;
      } else { item.pinned = false; item.pinnedSub = false; item.pinnedNotif = false; }
      if (item.pinnedNotif && hasNative() && window.NativeNotes.requestNotificationPermission) window.NativeNotes.requestNotificationPermission();
      if (item.updatedAt !== undefined) item.updatedAt = now();
      closeDialog();
      if (itemKind === 'mt') { writeWorkspace(); syncMiniTheatreUi(); showToast('Pin updated.'); }
      else if (editorNote && item === editorNote) { updateEditorPinButton(); showToast('Pin updated.'); }
      else persist('Pin updated.');
    };
  }

  function updateEditorPinButton() {
    if (!editorNote) return;
    var active = !!(editorNote.pinned || editorNote.pinnedSub || editorNote.pinnedNotif);
    $('#editorPin').classList.toggle('active', active);
    var lbl = (editorNote.pinned && editorNote.pinnedNotif) ? 'Pinned: Section & Bar'
      : (editorNote.pinnedSub ? 'Pinned to Subsection'
      : (editorNote.pinned ? 'Pinned to Section' : (editorNote.pinnedNotif ? 'Pinned to Notification Bar' : t('pin'))));
    $('#editorPin').setAttribute('title', lbl);
  }

  function updateEditorSpaceButton(isPriv) {
    var btn = $('#editorPrivate');
    if (!btn) return;
    btn.classList.toggle('active', !!isPriv);
    btn.classList.toggle('priv-on', !!isPriv);
    btn.setAttribute('title', isPriv ? 'Private Space (tap for Standard)' : 'Standard Space (tap for Private)');
  }

  function openReorderPinnedDialog() {
    var pinnedItems = computePinnedSectionItems().slice();
    for (var n = 0; n < pinnedItems.length; n++) {
      var po = pinnedItems[n].note || pinnedItems[n].folder || pinnedItems[n].file;
      if (typeof po.pinOrder !== 'number' || po.pinOrder === 999) po.pinOrder = n + 1;
    }
    var sortDir = reorderSortDir.pinned || 'asc';
    pinnedItems.sort(function (a, b) {
      var oa = (a.note || a.folder || a.file).pinOrder || 0, ob = (b.note || b.folder || b.file).pinOrder || 0;
      return sortDir === 'desc' ? (ob - oa) : (oa - ob);
    });
    var rows = '';
    for (var k = 0; k < pinnedItems.length; k++) {
      var it = pinnedItems[k], objRef = it.note || it.folder || it.file, idVal = it.key;
      var pickedCls = swapPickedId === idVal ? ' swap-picked' : '';
      var assignBadge = (typeof objRef.assignedNumber === 'number' && objRef.assignedNumber > 0) ? (' (#' + objRef.assignedNumber + ')') : '';
      rows += '<div class="swap-row' + pickedCls + '" data-swap-pick="' + esc(idVal) + '" data-rsearch="' + esc('#' + (k + 1) + ' ' + assignBadge + ' ' + (it.title || '')) + '">' +
        '<div class="swap-row-main"><span class="drag-grip" data-drag-grip="1" title="Drag to reorder">&#8942;&#8942;</span><span class="swap-rank">#' + (k + 1) + '</span>' +
        '<input type="number" min="1" class="reorder-pos-inp" data-rpos-key="' + esc(idVal) + '" value="' + (k + 1) + '" title="Enter position">' +
        '<span class="swap-title">' + esc((it.title || 'Untitled') + assignBadge) + '</span></div>' +
        '<div class="swap-btns"><button type="button" data-swap-top="' + esc(idVal) + '">Top</button><button type="button" data-swap-up="' + esc(idVal) + '">&#9650;</button><button type="button" data-swap-dn="' + esc(idVal) + '">&#9660;</button></div></div>';
    }
    showDialog({
      dialogId: 'reorder-pinned',
      reopen: openReorderPinnedDialog,
      icon: '&#8645;', eyebrow: 'DRAG OR TAP TO REORDER', title: 'Reorder Pinned',
      body: buildReorderToolbarHtml('pin', sortDir) +
            '<p class="dialog-copy">' + (swapPickedId ? 'Tap another row to swap positions.' : 'Drag &#8942;&#8942;, type # position, tap rows to swap, or use Top / ▲ / ▼.') + '</p><div class="trash-folder-list" id="pinReorderList">' + (rows || '<p class="dialog-copy">No pinned items.</p>') + '</div>',
      actions: [{ label: 'Done', primary: true, onClick: function () { swapPickedId = null; closeDialog(); persist('Pinned order saved.'); } }]
    });
    wireDragReorder('#pinReorderList', '[data-swap-pick]', function (fromIdx, toIdx) {
      var moved = pinnedItems.splice(fromIdx, 1)[0];
      pinnedItems.splice(toIdx, 0, moved);
      for (var n = 0; n < pinnedItems.length; n++) (pinnedItems[n].note || pinnedItems[n].folder || pinnedItems[n].file).pinOrder = n + 1;
      reorderSortDir.pinned = 'asc';
      swapPickedId = null; openReorderPinnedDialog();
    });
    wireReorderToolbar('pin', '#pinReorderList', '[data-swap-pick]', function (dir) {
      reorderSortDir.pinned = dir;
      openReorderPinnedDialog();
    }, function (keyVal, targetPos) {
      var curIdx = -1;
      for (var i = 0; i < pinnedItems.length; i++) if (pinnedItems[i].key === keyVal) { curIdx = i; break; }
      if (curIdx < 0) return;
      var moved = pinnedItems.splice(curIdx, 1)[0];
      var dest = Math.max(0, Math.min(pinnedItems.length, targetPos - 1));
      pinnedItems.splice(dest, 0, moved);
      for (var j = 0; j < pinnedItems.length; j++) (pinnedItems[j].note || pinnedItems[j].folder || pinnedItems[j].file).pinOrder = j + 1;
      reorderSortDir.pinned = 'asc';
      playUiSound('reorder');
      openReorderPinnedDialog();
    });
    function objByKey(key) { for (var i = 0; i < pinnedItems.length; i++) if (pinnedItems[i].key === key) return pinnedItems[i].note || pinnedItems[i].folder || pinnedItems[i].file; return null; }
    function swapKeys(kA, kB) { var a = objByKey(kA), b = objByKey(kB); if (!a || !b) return; var tmp = a.pinOrder; a.pinOrder = b.pinOrder; b.pinOrder = tmp; }
    var picks = $$('[data-swap-pick]');
    for (var p = 0; p < picks.length; p++) picks[p].onclick = function (e) {
      if (e.target.tagName === 'BUTTON' || e.target.tagName === 'INPUT') return;
      var id = this.getAttribute('data-swap-pick');
      if (!swapPickedId) { swapPickedId = id; openReorderPinnedDialog(); }
      else if (swapPickedId === id) { swapPickedId = null; openReorderPinnedDialog(); }
      else { swapKeys(swapPickedId, id); swapPickedId = null; openReorderPinnedDialog(); }
    };
    var tops = $$('[data-swap-top]'); for (var tp = 0; tp < tops.length; tp++) tops[tp].onclick = function (e) {
      e.stopPropagation(); var id = this.getAttribute('data-swap-top');
      for (var i = 0; i < pinnedItems.length; i++) (pinnedItems[i].note || pinnedItems[i].folder || pinnedItems[i].file).pinOrder = (pinnedItems[i].key === id) ? -1 : i + 1;
      swapPickedId = null; openReorderPinnedDialog();
    };
    var ups = $$('[data-swap-up]'); for (var up = 0; up < ups.length; up++) ups[up].onclick = function (e) {
      e.stopPropagation(); var id = this.getAttribute('data-swap-up');
      for (var i = 1; i < pinnedItems.length; i++) if (pinnedItems[i].key === id) { swapKeys(id, pinnedItems[i - 1].key); break; }
      swapPickedId = null; openReorderPinnedDialog();
    };
    var dns = $$('[data-swap-dn]'); for (var dn = 0; dn < dns.length; dn++) dns[dn].onclick = function (e) {
      e.stopPropagation(); var id = this.getAttribute('data-swap-dn');
      for (var i = 0; i < pinnedItems.length - 1; i++) if (pinnedItems[i].key === id) { swapKeys(id, pinnedItems[i + 1].key); break; }
      swapPickedId = null; openReorderPinnedDialog();
    };
  }

  function openReorderSectionDialog(sectionItems) {
    var rawKeys = [];
    if (sectionItems && sectionItems.length) {
      for (var s = 0; s < sectionItems.length; s++) rawKeys.push(sectionItems[s].key);
    } else rawKeys = getCurrentSectionKeys();

    var sortKey = 'sec:' + view + ':' + activeFilterKey();
    var sortDir = reorderSortDir[sortKey] || 'asc';
    var entries = [];
    for (var i = 0; i < rawKeys.length; i++) {
      var res = resolveKeyObject(rawKeys[i]);
      if (res && res.item) entries.push({ key: rawKeys[i], kind: res.kind, item: res.item, folder: res.folder });
    }
    if (sortDir === 'desc' || sortDir === 'asc') {
      entries.sort(function (a, b) {
        var na = (typeof a.item.assignedNumber === 'number' && a.item.assignedNumber > 0) ? a.item.assignedNumber : 999999;
        var nb = (typeof b.item.assignedNumber === 'number' && b.item.assignedNumber > 0) ? b.item.assignedNumber : 999999;
        return sortDir === 'desc' ? (nb - na) : (na - nb);
      });
    }
    var rows = '';
    for (var k = 0; k < entries.length; k++) {
      var en = entries[k], obj = en.item;
      var pickedCls = swapPickedId === en.key ? ' swap-picked' : '';
      var numVal = (typeof obj.assignedNumber === 'number' && obj.assignedNumber > 0) ? obj.assignedNumber : (k + 1);
      var numStr = '#' + numVal;
      var nm = obj.title || obj.name || 'Untitled';
      rows += '<div class="swap-row' + pickedCls + '" data-secswap-pick="' + esc(en.key) + '" data-rsearch="' + esc(numStr + ' ' + nm) + '">' +
        '<div class="swap-row-main"><span class="drag-grip" data-drag-grip="1" title="Drag to reorder">&#8942;&#8942;</span><span class="swap-rank">' + esc(numStr) + '</span>' +
        '<input type="number" min="1" class="reorder-pos-inp" data-rpos-key="' + esc(en.key) + '" value="' + numVal + '" title="Enter # number">' +
        '<span class="swap-title">' + esc(nm) + '</span></div>' +
        '<div class="swap-btns"><button type="button" data-secswap-top="' + esc(en.key) + '">Top</button><button type="button" data-secswap-up="' + esc(en.key) + '">&#9650;</button><button type="button" data-secswap-dn="' + esc(en.key) + '">&#9660;</button></div></div>';
    }
    showDialog({
      dialogId: 'reorder-sec:' + view + ':' + activeFilterKey(),
      icon: '&#8645;', eyebrow: 'REORDER ' + esc(sectionDisplayName().toUpperCase()), title: 'Reorder Items',
      body: buildReorderToolbarHtml('sec', sortDir) +
            '<p class="dialog-copy">' + (swapPickedId ? 'Tap another row to swap positions.' : 'Drag &#8942;&#8942;, type # number, tap rows to swap, or use Top / ▲ / ▼.') + '</p><div class="trash-folder-list" id="secReorderList">' + (rows || '<p class="dialog-copy">No items in section.</p>') + '</div>',
      actions: [{ label: 'Done', primary: true, onClick: function () { swapPickedId = null; closeDialog(); persist('Order saved.'); } }]
    });
    wireDragReorder('#secReorderList', '[data-secswap-pick]', function (fromIdx, toIdx) {
      if (fromIdx < toIdx) {
        for (var a = fromIdx; a < toIdx; a++) { swapPair(entries[a].key, entries[a + 1].key); var t1 = entries[a]; entries[a] = entries[a + 1]; entries[a + 1] = t1; }
      } else {
        for (var b = fromIdx; b > toIdx; b--) { swapPair(entries[b].key, entries[b - 1].key); var t2 = entries[b]; entries[b] = entries[b - 1]; entries[b - 1] = t2; }
      }
      swapPickedId = null; refreshSelf();
    });
    wireReorderToolbar('sec', '#secReorderList', '[data-secswap-pick]', function (dir) {
      reorderSortDir[sortKey] = dir;
      if (state.prefs) state.prefs.sort = (dir === 'desc' ? 'count_desc' : 'count_asc');
      refreshSelf();
    }, function (kVal, targetNum) {
      var r = resolveKeyObject(kVal);
      if (r && r.item) {
        swapOrAssignNumber(r.item, getItemBucket(r.item, r.kind, r.folder), targetNum);
        playUiSound('reorder');
      }
      swapPickedId = null; refreshSelf();
    });
    function swapPair(kA, kB) {
      var rA = resolveKeyObject(kA), rB = resolveKeyObject(kB);
      if (!rA || !rB) return;
      var bA = getItemBucket(rA.item, rA.kind, rA.folder), bB = getItemBucket(rB.item, rB.kind, rB.folder);
      var nA = rA.item.assignedNumber, nB = rB.item.assignedNumber;
      if (bA === bB) {
        rA.item.assignedNumber = nB; rB.item.assignedNumber = nA;
      } else {
        if (typeof nB === 'number' && nB > 0) swapOrAssignNumber(rA.item, bA, nB);
        if (typeof nA === 'number' && nA > 0) swapOrAssignNumber(rB.item, bB, nA);
      }
      if (rA.item.updatedAt !== undefined) rA.item.updatedAt = now();
      if (rB.item.updatedAt !== undefined) rB.item.updatedAt = now();
    }
    function refreshSelf() {
      var updated = [];
      for (var u = 0; u < entries.length; u++) updated.push({ key: entries[u].key });
      openReorderSectionDialog(updated);
    }
    var picks = $$('[data-secswap-pick]');
    for (var p = 0; p < picks.length; p++) picks[p].onclick = function (e) {
      if (e.target.tagName === 'BUTTON' || e.target.tagName === 'INPUT') return;
      var id = this.getAttribute('data-secswap-pick');
      if (!swapPickedId) { swapPickedId = id; refreshSelf(); }
      else if (swapPickedId === id) { swapPickedId = null; refreshSelf(); }
      else { swapPair(swapPickedId, id); swapPickedId = null; refreshSelf(); }
    };
    var tops = $$('[data-secswap-top]');
    for (var tp = 0; tp < tops.length; tp++) tops[tp].onclick = function (e) {
      e.stopPropagation(); var id = this.getAttribute('data-secswap-top'), r = resolveKeyObject(id);
      if (r) swapOrAssignNumber(r.item, getItemBucket(r.item, r.kind, r.folder), 1);
      swapPickedId = null; refreshSelf();
    };
    var ups = $$('[data-secswap-up]');
    for (var up = 0; up < ups.length; up++) ups[up].onclick = function (e) {
      e.stopPropagation(); var id = this.getAttribute('data-secswap-up');
      for (var x = 1; x < entries.length; x++) if (entries[x].key === id) { swapPair(id, entries[x - 1].key); entries.splice(x - 1, 2, entries[x], entries[x - 1]); break; }
      swapPickedId = null; refreshSelf();
    };
    var dns2 = $$('[data-secswap-dn]');
    for (var dn2 = 0; dn2 < dns2.length; dn2++) dns2[dn2].onclick = function (e) {
      e.stopPropagation(); var id = this.getAttribute('data-secswap-dn');
      for (var x = 0; x < entries.length - 1; x++) if (entries[x].key === id) { swapPair(id, entries[x + 1].key); entries.splice(x, 2, entries[x + 1], entries[x]); break; }
      swapPickedId = null; refreshSelf();
    };
  }

  // ---- Selection, Quick/Bulk Actions & Dual-Space Folder Modal (Std + Priv Dropdowns w/ # Numbers & ✓ Checkmarks) ----
  function selectedCount() { var c = 0; for (var k in selectedKeys) if (selectedKeys.hasOwnProperty(k) && selectedKeys[k]) c++; return c; }
  var cardHoldTimer = null, cardHoldResetT = null, cardHoldFired = false;
  function clearSelection() { selectedKeys = {}; selectionOrder = []; selectMode = false; cardHoldFired = false; clearTimeout(cardHoldResetT); }
  function toggleKeySelected(key) {
    if (selectedKeys[key]) {
      delete selectedKeys[key];
      selectionOrder = selectionOrder.filter(function (x) { return x !== key; });
    } else {
      selectedKeys[key] = true;
      if (selectionOrder.indexOf(key) < 0) selectionOrder.push(key);
    }
    render();
  }

  function resolveKeyObject(key) {
    var parts = key.split(':');
    if (parts[0] === 'note') { for (var i = 0; i < state.notes.length; i++) if (state.notes[i].id === parts[1]) return { kind: 'note', item: state.notes[i], folder: null }; }
    else if (parts[0] === 'folder') { var fl = currentFolder(parts[1]); if (fl) return { kind: 'folder', item: fl, folder: fl }; }
    else if (parts[0] === 'file') {
      var fld = currentFolder(parts[1]);
      if (fld && fld.attachments) for (var a = 0; a < fld.attachments.length; a++) if (fld.attachments[a].id === parts[2]) return { kind: 'file', item: fld.attachments[a], folder: fld };
    } else if (parts[0] === 'sfile') {
      var sfs = state.files || [];
      for (var s = 0; s < sfs.length; s++) if (sfs[s].id === parts[1]) return { kind: 'sfile', item: sfs[s], folder: null };
    }
    return null;
  }

  function getCurrentSectionKeys() {
    if (view === 'filemanager') {
      return buildFmFilteredEntries().map(function (p) { return 'fm:' + p.entry.path; });
    }
    var items = isUniversalSearchActive() ? computeUniversalItems()
      : (isScopedSearchActive() ? computeScopedItems(searchScope)
      : (view === 'files' ? computeFilesItems(fileTypeTab)
      : (view === 'categories' ? computeCategoryOrTagItems('categories').items
      : (view === 'tags' ? computeCategoryOrTagItems('tags').items
      : (view === 'pinned' ? computePinnedSectionItems()
      : (view === 'folders' ? computeFolderItems() : computeNotesOrFolderItems()))))));
    var keys = [];
    for (var i = 0; i < items.length; i++) if (items[i].kind !== 'nasset') keys.push(items[i].key);
    return keys;
  }

  function selectAllInSection() {
    var keys = getCurrentSectionKeys(); if (!keys.length) return;
    var allSel = true;
    for (var a = 0; a < keys.length; a++) if (!selectedKeys[keys[a]]) { allSel = false; break; }
    for (var b = 0; b < keys.length; b++) {
      if (allSel) {
        delete selectedKeys[keys[b]];
        selectionOrder = selectionOrder.filter(function (x) { return x !== keys[b]; });
      } else {
        selectedKeys[keys[b]] = true;
        if (selectionOrder.indexOf(keys[b]) < 0) selectionOrder.push(keys[b]);
      }
    }
    render();
    showToast(allSel ? 'Cleared section selection' : ('Selected ' + keys.length + ' (' + selectedCount() + ' total selected)'));
  }

  function gatherSelectedItems() {
    var notes = [], folders = [], files = [], sfiles = [], ordered = [], seen = {};
    function collect(k) {
      if (!selectedKeys[k] || seen[k]) return;
      seen[k] = true;
      var resolved = resolveKeyObject(k); if (!resolved) return;
      ordered.push({ key: k, kind: resolved.kind, item: resolved.item, folder: resolved.folder });
      if (resolved.kind === 'note') notes.push(resolved.item);
      else if (resolved.kind === 'folder') folders.push(resolved.item);
      else if (resolved.kind === 'file') files.push({ folder: resolved.folder, file: resolved.item });
      else if (resolved.kind === 'sfile') sfiles.push(resolved.item);
    }
    for (var o = 0; o < selectionOrder.length; o++) collect(selectionOrder[o]);
    for (var k in selectedKeys) if (selectedKeys.hasOwnProperty(k) && selectedKeys[k]) collect(k);
    return { notes: notes, folders: folders, files: files, sfiles: sfiles, ordered: ordered };
  }

  function activeRealSubId(secKey) {
    var sk = secKey || effectiveSubSecKey(), subF = getActiveSubFilter(sk);
    return (subF && subF !== '__all__' && subF !== '__root__') ? subF : null;
  }

  function buildActiveCreateContext() {
    var sec = currentSectionSubKey(), effSk = effectiveSubSecKey(), scTax = getSecTaxFilter(activeSecTaxKey());
    var cCat = (view === 'categories' && activeCatFilter) ? activeCatFilter : (scTax.cat || (folderId ? folderCatFilter : ''));
    var cTag = (view === 'tags' && activeTagFilter) ? activeTagFilter : (scTax.tag || (folderId ? folderTagFilter : ''));
    return {
      originSection: sec,
      subSectionId: activeRealSubId(effSk),
      category: cCat,
      tags: cTag
    };
  }

  function currentExportScopeFromView() {
    if (view === 'articles') return 'articles';
    if (view === 'pinned') return 'pinned';
    if (view === 'folders') {
      if (folderFilter === 'hidden' || folderFilter === 'archived' || folderFilter === 'trash') return folderFilter;
      return 'folders';
    }
    if (view === 'files') return 'files';
    if (view === 'categories') return 'categories';
    if (view === 'tags') return 'tags';
    if (filter === 'drafts' || filter === 'hidden' || filter === 'archived' || filter === 'trash') return filter;
    return 'notes';
  }

  function inferMimeFromName(fname) {
    var ext = (String(fname || '').split('.').pop() || '').toLowerCase();
    var m = {
      txt: 'text/plain', md: 'text/markdown', html: 'text/html', htm: 'text/html',
      css: 'text/css', js: 'application/javascript', json: 'application/json',
      xml: 'application/xml', csv: 'text/csv', py: 'text/x-python', sh: 'text/x-shellscript',
      java: 'text/x-java-source', c: 'text/x-c', cpp: 'text/x-c++src', yaml: 'text/yaml',
      yml: 'text/yaml', log: 'text/plain', svg: 'image/svg+xml', rtf: 'application/rtf',
      ini: 'text/plain', sql: 'application/sql'
    };
    return m[ext] || 'application/octet-stream';
  }

  function isFolderDescendant(candId, ancestorId) {
    if (!candId || !ancestorId) return false;
    if (candId === ancestorId) return true;
    var cur = currentFolder(candId), guard = 0, seen = {};
    while (cur && cur.parentId && guard < 15) {
      if (cur.parentId === ancestorId) return true;
      if (seen[cur.id]) break;
      seen[cur.id] = true; guard++;
      cur = currentFolder(cur.parentId);
    }
    return false;
  }

  function openQuickActionsHub() {
    if (selectedCount() > 0) { openSelectedActionsMenu(); return; }
    var priv = isPrivateActive();
    var secKeys = getCurrentSectionKeys();
    var btns = [
      ['switchspace', SVG_SPACE, priv ? 'To Standard Space' : 'To Private Space', 'full-span'],
      ['merge', SVG_REORDER, 'Merge Items', ''],
      ['expsec', SVG_EXP, 'Export Section', ''],
      ['exptxt', SVG_FILE, 'Counts (.txt)', ''],
      ['expzip', SVG_EXP, 'Export All', ''],
      (secKeys.length > 1 ? ['reorder', SVG_REORDER, 'Reorder', ''] : null),
      ['delmenu', SVG_DEL, 'Delete Items', 'danger' + (secKeys.length > 1 ? '' : ' full-span')]
    ];
    var html = '<p class="dialog-copy">Long-press cards across ANY sections to build a cross-section selection, then Merge or Export. Current: <b>' + esc(sectionDisplayName()) + '</b></p><div class="action-hub-grid">';
    for (var i = 0; i < btns.length; i++) if (btns[i]) html += '<button class="action-hub-btn ' + btns[i][3] + '" data-qa="' + btns[i][0] + '">' + btns[i][1] + '<span>' + btns[i][2] + '</span></button>';
    html += '</div>';
    showDialog({
      dialogId: 'quick-actions',
      reopen: openQuickActionsHub,
      icon: '&#9776;', eyebrow: 'SECTION ACTIONS', title: 'Workspace Actions', body: html,
      actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
    var els = $$('[data-qa]');
    for (var j = 0; j < els.length; j++) els[j].onclick = function () {
      var a = this.getAttribute('data-qa');
      if (a === 'switchspace') { closeDialog(); toggleWholePrivate(); return; }
      if (a === 'merge') { openMergeDialog(null); return; }
      if (a === 'expsec') { openExportArchiveDialog(false, currentExportScopeFromView()); return; }
      if (a === 'exptxt') { openExportTxtDialog(false); return; }
      if (a === 'expzip') { openExportArchiveDialog(false, 'all'); return; }
      if (a === 'reorder') {
        if (view === 'pinned') openReorderPinnedDialog();
        else if (view === 'categories' || view === 'tags') openReorderTaxonomyDialog(view);
        else openReorderSectionDialog(null);
        return;
      }
      if (a === 'delmenu') { openContextualDeleteDialog(); }
    };
  }

  function isTextBasedFile(fileObj) {
    if (!fileObj) return false;
    var m = (fileObj.mimeType || '').toLowerCase(), n = (fileObj.name || '').toLowerCase();
    if (m.indexOf('text/') === 0 || m === 'application/json' || m === 'application/javascript' || m === 'application/xml' || m === 'application/sql' || m === 'application/x-python' || m === 'application/rtf') return true;
    return /\.(txt|md|log|csv|json|xml|html?|css|js|ts|jsx|tsx|py|java|c|cpp|h|sh|ya?ml|ini|conf|env|sql|rtf)$/.test(n);
  }

  function topParentFolderId(fid) {
    var cur = currentFolder(fid), guard = 0, seen = {};
    while (cur && cur.parentId && currentFolder(cur.parentId) && guard < 15) {
      if (seen[cur.id]) break;
      seen[cur.id] = true; guard++;
      cur = currentFolder(cur.parentId);
    }
    return cur ? cur.id : null;
  }

  function buildSplitOrgHtml(cfg) {
    var showSpace = !cfg.hideSpace, showFolder = !cfg.hideFolder, showSection = !cfg.hideSection;
    var priv = !!cfg.initialPrivate;
    var html = '';
    if (showSpace) {
      html += '<div class="row-2" style="margin-bottom:6px">' +
        '<button type="button" class="action-hub-btn ' + (!priv ? 'primary' : '') + '" id="orgSpaceStd" style="min-height:42px;padding:6px 8px;flex-direction:row">' + SVG_SPACE + '<span>Standard Space</span></button>' +
        '<button type="button" class="action-hub-btn ' + (priv ? 'primary' : '') + '" id="orgSpacePriv" style="min-height:42px;padding:6px 8px;flex-direction:row">' + SVG_LOCK + '<span>Private Space</span></button>' +
      '</div>';
    }
    if (showFolder) {
      html += '<div class="split-org-block">' +
        '<div class="split-org-head"><span class="org-ico-lbl">' + SVG_FOLDER + '<span>Folder &amp; Subfolder</span></span><span id="orgFldCountLbl">0</span></div>' +
        '<div class="row-2">' +
          '<div><label class="dialog-label" style="margin-top:0">Parent Folder</label>' +
          '<input class="dialog-input split-search-inp" id="orgParentQ" placeholder="Search parent">' +
          '<select class="dialog-select" id="orgParentSel" style="margin-bottom:0"></select></div>' +
          '<div><label class="dialog-label" style="margin-top:0">Subfolder</label>' +
          '<input class="dialog-input split-search-inp" id="orgSubFldQ" placeholder="Search subfolder">' +
          '<select class="dialog-select" id="orgSubFldSel" style="margin-bottom:0"></select></div>' +
        '</div>' +
        '<div class="split-path-pill" id="orgFldPathPill">Destination: Root</div>' +
      '</div>';
    }
    if (showSection) {
      var secOpts = (cfg.allowKeepSection ? '<option value="__keep__">Keep Current Section</option>' : '') +
        '<option value="notes">Notes</option><option value="articles">Articles</option>' +
        '<option value="pinned">Pinned</option><option value="folders">Folders</option>' +
        '<option value="files">Files</option><option value="categories">Categories</option>' +
        '<option value="tags">Tags</option>' +
        (cfg.allowStatusSections ? '<option value="drafts">Drafts</option><option value="hidden">Hidden</option><option value="archived">Archive</option>' : '');
      html += '<div class="split-org-block">' +
        '<div class="split-org-head"><span class="org-ico-lbl">' + SVG_CAT + '<span>Section &amp; Subsection</span></span><button type="button" class="subsec-chip add-chip" id="orgAddSubBtn" title="New Subsection" style="height:24px;min-width:28px;font-size:14px">+</button></div>' +
        '<div class="row-2">' +
          '<div><label class="dialog-label" style="margin-top:0">Section</label>' +
          '<select class="dialog-select" id="orgSecSel" style="margin-bottom:0">' + secOpts + '</select></div>' +
          '<div><label class="dialog-label" style="margin-top:0">Subsection</label>' +
          '<select class="dialog-select" id="orgSubSecSel" style="margin-bottom:0"></select></div>' +
        '</div>' +
        '<div class="split-org-span">' +
          '<input class="dialog-input split-search-inp" id="orgSubSecQ" placeholder="Search subsections" style="margin-bottom:0 !important">' +
        '</div>' +
      '</div>';
    }
    return html;
  }

  function wireSplitOrgPicker(cfg) {
    var priv = !!cfg.initialPrivate;
    var exIds = cfg.excludeFolderIds || {};
    var selParent = cfg.initialFolderId && cfg.initialFolderId !== '__root__' ? (topParentFolderId(cfg.initialFolderId) || '__root__') : '__root__';
    var selSubFld = (cfg.initialFolderId && cfg.initialFolderId !== '__root__' && selParent !== cfg.initialFolderId) ? cfg.initialFolderId : '__none__';
    var selSec = cfg.initialSection || (cfg.allowKeepSection ? '__keep__' : currentSectionSubKey());
    var selSubSec = cfg.initialSubSectionId || '__root__';

    function refreshFolderDropdowns() {
      if (!$('#orgParentSel') || !$('#orgSubFldSel')) return;
      var pq = ($('#orgParentQ') ? $('#orgParentQ').value : '').trim().toLowerCase();
      var sq = ($('#orgSubFldQ') ? $('#orgSubFldQ').value : '').trim().toLowerCase();
      var parents = [], subs = [];
      for (var i = 0; i < state.folders.length; i++) {
        var f = state.folders[i];
        if (f.trashedAt || !!f.isPrivate !== priv || exIds[f.id]) continue;
        if (!f.parentId || !currentFolder(f.parentId)) parents.push(f);
        else subs.push(f);
      }
      parents.sort(function (a, b) { return (a.assignedNumber || 999999) - (b.assignedNumber || 999999); });
      var pHtml = '<option value="__root__">Root</option>';
      var shownP = 0;
      for (var pi = 0; pi < parents.length; pi++) {
        var pf = parents[pi];
        var lbl = '#' + (pf.assignedNumber || '-') + ' · ' + pf.name;
        if (pq && lbl.toLowerCase().indexOf(pq) < 0 && !(pf.id === selParent)) continue;
        shownP++;
        pHtml += '<option value="' + esc(pf.id) + '">' + esc(lbl) + '</option>';
      }
      $('#orgParentSel').innerHTML = pHtml;
      $('#orgParentSel').value = (selParent !== '__root__' && parents.some(function (x) { return x.id === selParent; })) ? selParent : '__root__';
      selParent = $('#orgParentSel').value;

      var subList = [];
      for (var si = 0; si < subs.length; si++) {
        var sf = subs[si];
        if (selParent !== '__root__' && !isFolderDescendant(sf.id, selParent)) continue;
        var pathLbl = (selParent !== '__root__' ? folderPathName(sf.id).replace(/^[^/]+\s*\/\s*/, '') : folderPathName(sf.id));
        var fullLbl = '#' + (sf.assignedNumber || '-') + ' · ' + pathLbl;
        if (sq && fullLbl.toLowerCase().indexOf(sq) < 0 && sf.id !== selSubFld) continue;
        subList.push({ f: sf, label: fullLbl });
      }
      subList.sort(function (a, b) { return (a.f.assignedNumber || 999999) - (b.f.assignedNumber || 999999); });
      var sHtml = '<option value="__none__">' + (selParent === '__root__' ? 'None' : 'Inside Parent') + '</option>';
      for (var sj = 0; sj < subList.length; sj++) {
        sHtml += '<option value="' + esc(subList[sj].f.id) + '">' + esc(subList[sj].label) + '</option>';
      }
      $('#orgSubFldSel').innerHTML = sHtml;
      $('#orgSubFldSel').value = (selSubFld !== '__none__' && subList.some(function (x) { return x.f.id === selSubFld; })) ? selSubFld : '__none__';
      selSubFld = $('#orgSubFldSel').value;

      var finalFid = (selSubFld !== '__none__') ? selSubFld : (selParent !== '__root__' ? selParent : null);
      if ($('#orgFldCountLbl')) $('#orgFldCountLbl').textContent = shownP + ' · ' + subList.length;
      if ($('#orgFldPathPill')) {
        var fldObj = currentFolder(finalFid);
        $('#orgFldPathPill').textContent = 'Folder: ' + (fldObj ? ('#' + (fldObj.assignedNumber || '-') + ' ' + folderPathName(fldObj.id)) : (priv ? 'Root (Private)' : 'Root (Standard)'));
      }
      refreshSectionDropdown();
    }

    function currentChosenFolderId() {
      if ($('#orgSubFldSel') && $('#orgSubFldSel').value && $('#orgSubFldSel').value !== '__none__') return $('#orgSubFldSel').value;
      if ($('#orgParentSel') && $('#orgParentSel').value && $('#orgParentSel').value !== '__root__') return $('#orgParentSel').value;
      return (selSubFld !== '__none__') ? selSubFld : (selParent !== '__root__' ? selParent : null);
    }

    function refreshSectionDropdown() {
      if (!$('#orgSecSel') || !$('#orgSubSecSel')) return;
      $('#orgSecSel').value = selSec;
      var sq = ($('#orgSubSecQ') ? $('#orgSubSecQ').value : '').trim().toLowerCase();
      var chosenFid = currentChosenFolderId();
      var effSec = chosenFid ? ('folder:' + chosenFid) : ((selSec === '__keep__') ? currentSectionSubKey() : selSec);
      var subs = [];
      if (selSec === '__keep__' && sq) {
        var allS = (state.subsections || []).filter(function (s) { return s && !!s.isPrivate === priv; });
        for (var i = 0; i < allS.length; i++) {
          var lb = '[' + sectionOriginName(allS[i].sectionKey) + '] #' + (allS[i].order || 1) + ' ' + allS[i].name;
          if (lb.toLowerCase().indexOf(sq) >= 0) subs.push({ id: allS[i].id, label: lb });
        }
      } else {
        var secSubs = getSubsectionsFor(effSec, priv);
        for (var j = 0; j < secSubs.length; j++) {
          var lb2 = 'Subsection #' + (secSubs[j].order || (j + 1)) + ' · ' + secSubs[j].name;
          if (!sq || lb2.toLowerCase().indexOf(sq) >= 0) subs.push({ id: secSubs[j].id, label: lb2 });
        }
      }
      var optsHtml = sq ? '' : '<option value="__root__">None (Root)</option>';
      for (var k = 0; k < subs.length; k++) optsHtml += '<option value="' + esc(subs[k].id) + '">' + esc(subs[k].label) + '</option>';
      if (sq && !subs.length) optsHtml = '<option value="__root__">No matching subsection</option>';
      $('#orgSubSecSel').innerHTML = optsHtml;
      $('#orgSubSecSel').value = (selSubSec && subs.some(function (x) { return x.id === selSubSec; })) ? selSubSec : (sq && subs.length ? subs[0].id : '__root__');
      selSubSec = $('#orgSubSecSel').value;
    }

    if ($('#orgSpaceStd')) $('#orgSpaceStd').onclick = function () {
      priv = false;
      $('#orgSpaceStd').classList.add('primary');
      if ($('#orgSpacePriv')) $('#orgSpacePriv').classList.remove('primary');
      refreshFolderDropdowns(); refreshSectionDropdown();
      if (cfg.onSpaceChange) cfg.onSpaceChange(false);
    };
    if ($('#orgSpacePriv')) $('#orgSpacePriv').onclick = function () {
      priv = true;
      $('#orgSpacePriv').classList.add('primary');
      if ($('#orgSpaceStd')) $('#orgSpaceStd').classList.remove('primary');
      refreshFolderDropdowns(); refreshSectionDropdown();
      if (cfg.onSpaceChange) cfg.onSpaceChange(true);
    };
    if ($('#orgParentQ')) $('#orgParentQ').oninput = refreshFolderDropdowns;
    if ($('#orgSubFldQ')) $('#orgSubFldQ').oninput = refreshFolderDropdowns;
    if ($('#orgParentSel')) $('#orgParentSel').onchange = function () {
      selParent = this.value || '__root__'; selSubFld = '__none__'; refreshFolderDropdowns();
    };
    if ($('#orgSubFldSel')) $('#orgSubFldSel').onchange = function () {
      selSubFld = this.value || '__none__';
      if (selSubFld !== '__none__' && selParent === '__root__') {
        selParent = topParentFolderId(selSubFld) || '__root__';
      }
      refreshFolderDropdowns();
    };
    if ($('#orgSecSel')) $('#orgSecSel').onchange = function () {
      selSec = this.value || 'notes'; selSubSec = '__root__'; refreshSectionDropdown();
    };
    if ($('#orgSubSecQ')) $('#orgSubSecQ').oninput = refreshSectionDropdown;
    if ($('#orgSubSecSel')) $('#orgSubSecSel').onchange = function () { selSubSec = this.value || '__root__'; };
    if ($('#orgAddSubBtn')) $('#orgAddSubBtn').onclick = function () {
      var chosenFid = currentChosenFolderId();
      var targetSk = chosenFid ? ('folder:' + chosenFid) : (($('#orgSecSel') && $('#orgSecSel').value !== '__keep__') ? $('#orgSecSel').value : currentSectionSubKey());
      openCreateSubsectionDialog(targetSk, function (newSub) {
        if (newSub) {
          selSubSec = newSub.id;
          if (newSub.sectionKey.indexOf('folder:') !== 0) selSec = newSub.sectionKey;
        }
        if (cfg.onReopen) cfg.onReopen({ isPrivate: priv, targetFolderId: chosenFid, targetSection: selSec, targetSubSectionId: (selSubSec === '__root__' ? null : selSubSec) });
      }, priv);
    };

    refreshFolderDropdowns();

    return {
      getResult: function () {
        var fid = null;
        if ($('#orgSubFldSel') && $('#orgSubFldSel').value && $('#orgSubFldSel').value !== '__none__') fid = $('#orgSubFldSel').value;
        else if ($('#orgParentSel') && $('#orgParentSel').value && $('#orgParentSel').value !== '__root__') fid = $('#orgParentSel').value;
        var secV = $('#orgSecSel') ? $('#orgSecSel').value : selSec;
        var subV = $('#orgSubSecSel') ? $('#orgSubSecSel').value : selSubSec;
        var subId = (subV && subV !== '__root__') ? subV : null;
        if (subId && secV === '__keep__') {
          var subObj = findSubsectionById(subId);
          if (subObj) secV = subObj.sectionKey;
        }
        return {
          isPrivate: priv,
          targetFolderId: fid,
          targetFolder: currentFolder(fid),
          targetSection: secV,
          targetSubSectionId: subId
        };
      },
      setPrivate: function (p) {
        priv = !!p;
        if ($('#orgSpaceStd')) $('#orgSpaceStd').classList.toggle('primary', !priv);
        if ($('#orgSpacePriv')) $('#orgSpacePriv').classList.toggle('primary', priv);
        refreshFolderDropdowns(); refreshSectionDropdown();
      }
    };
  }

  function applyUniversalSectionToItem(item, kind, targetSec, targetSubId) {
    if (!item || !targetSec || targetSec === '__keep__') {
      if (targetSubId !== undefined) {
        item.subSectionId = targetSubId;
        var sub = findSubsectionById(targetSubId);
        if (sub && sub.sectionKey && !item.originSection) item.originSection = sub.sectionKey;
      }
      return;
    }
    var oldB = getItemBucket(item, kind), oldN = item.assignedNumber;
    if (kind === 'note') {
      if (targetSec === 'articles') { item.kind = 'article'; item.isDraft = false; item.hidden = false; item.archived = false; }
      else if (targetSec === 'notes') { item.kind = 'note'; item.isDraft = false; item.hidden = false; item.archived = false; }
      else if (targetSec === 'pinned') { if (!item.pinned) item.pinOrder = nextPinOrder(); item.pinned = true; item.archived = false; item.hidden = false; item.isDraft = false; }
      else if (targetSec === 'drafts') { item.isDraft = true; item.hidden = false; item.archived = false; }
      else if (targetSec === 'hidden') { item.hidden = true; item.archived = false; }
      else if (targetSec === 'archived') { item.archived = true; }
      item.originSection = targetSec;
      item.subSectionId = (targetSubId !== undefined) ? targetSubId : null;
    } else if (kind === 'folder' || kind === 'sfile') {
      if (targetSec === 'pinned') { if (!item.pinned) item.pinOrder = nextPinOrder(); item.pinned = true; item.hidden = false; item.archived = false; }
      else if (targetSec === 'hidden') { item.hidden = true; item.archived = false; }
      else if (targetSec === 'archived') { item.archived = true; }
      else { item.hidden = false; item.archived = false; }
      item.originSection = targetSec;
      item.subSectionId = (targetSubId !== undefined) ? targetSubId : null;
    }
    item.updatedAt = now();
    var newB = getItemBucket(item, kind);
    if (oldB !== newB) { shiftBucketAfterRemove(oldB, oldN); insertIntoBucketAt(item, newB, nextFreeNumberInBucket(newB)); }
  }

  function startSectionImport(mode) {
    var sec = currentSectionSubKey(), priv = isPrivateActive();
    if (folderId && mode === 'files') {
      pendingAttachmentKind = 'folder-file';
      pendingFolderId = folderId;
      pendingSubSectionId = null;
      pendingOriginSection = sec;
      pendingImportMode = 'files';
      if (hasNative()) window.NativeNotes.chooseAttachment('folder-file');
      return;
    }
    var modeTitle = mode === 'tree' ? 'Import Folder From Storage / SD' : 'Import File(s) From Device';
    var orgCfg = {
      initialPrivate: priv,
      initialFolderId: folderId || '__root__',
      initialSection: sec,
      initialSubSectionId: activeRealSubId(sec),
      allowKeepSection: false,
      allowStatusSections: false,
      onReopen: function () { startSectionImport(mode); }
    };
    var body = '<p class="dialog-copy">Pick Parent Folder / Subfolder OR any Section &amp; Subsection where imported items should go.</p>' + buildSplitOrgHtml(orgCfg);
    var pickerCtrl = null;
    showDialog({
      dialogId: 'import-place:' + mode,
      reopen: function () { startSectionImport(mode); },
      withBottomDrawer: true,
      icon: '&#8613;', eyebrow: 'IMPORT · CHOOSE PLACEMENT', title: modeTitle, wide: true, body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Choose & Import', primary: true, onClick: function () {
          var res = pickerCtrl.getResult();
          pendingOriginSection = res.targetSection || sec;
          pendingImportMode = mode;
          pendingFolderId = res.targetFolderId || null;
          pendingSubSectionId = res.targetSubSectionId || null;
          if (res.isPrivate !== priv) {
            // respect chosen target space cleanly if toggled
            if (res.isPrivate) toggleWholePrivate();
          }
          closeDialog();
          if (mode === 'tree') {
            if (hasNative() && window.NativeNotes.chooseFolderTree) window.NativeNotes.chooseFolderTree();
            else showToast('Folder tree picker unavailable on this device.');
          } else {
            pendingAttachmentKind = pendingFolderId ? 'folder-file' : 'standalone-file';
            if (hasNative()) window.NativeNotes.chooseAttachment(pendingAttachmentKind);
          }
        } }
      ]
    });
    pickerCtrl = wireSplitOrgPicker(orgCfg);
  }

  function quickCreateFolderFromTopPanel() {
    if (view === 'filemanager' && fmCurrentPath) {
      showDialog({
        dialogId: 'quick-folder-fm', icon: '+', eyebrow: 'FILES + · ' + esc(fmCurrentPath.split('/').filter(Boolean).pop() || 'STORAGE'), title: '+ Folder',
        body: '<input class="dialog-input" id="fmNewDirInp" placeholder="Folder name" autocomplete="off">',
        actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Create', onClick: function () {
          var nm = ($('#fmNewDirInp').value || '').trim() || 'New Folder';
          if (hasNative() && window.NativeNotes.createDeviceFolder) {
            var dr = JSON.parse(window.NativeNotes.createDeviceFolder(fmCurrentPath, nm) || '{}');
            closeDialog();
            if (dr.ok) { render(); showToast('Created folder ' + dr.name); } else showToast(dr.error || 'Could not create folder.');
          }
        } }]
      });
      setTimeout(function () { if ($('#fmNewDirInp')) $('#fmNewDirInp').focus(); }, 40);
      return;
    }
    var ctx = buildActiveCreateContext(), priv = isPrivateActive();
    var parentFld = folderId ? currentFolder(folderId) : null;
    var locLbl = parentFld ? ('Folder: ' + parentFld.name) : ((priv ? 'Private ' : 'Standard ') + sectionOriginName(ctx.originSection));
    showDialog({
      dialogId: 'quick-folder-ws', icon: '&#128193;', eyebrow: 'CREATE IN · ' + locLbl, title: parentFld ? 'New Subfolder' : t('newFolder'),
      body: '<input class="dialog-input" id="quickFldNameInp" maxlength="80" placeholder="Folder name" autocomplete="off">',
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Create', onClick: function () {
          var nm = ($('#quickFldNameInp').value || '').trim() || 'New Folder';
          var ts = now(), sec = ctx.originSection || 'folders';
          var item = {
            id: uid(), name: nm, description: '', category: ctx.category || '', tags: ctx.tags || '',
            parentId: parentFld ? parentFld.id : null, subSectionId: ctx.subSectionId || null,
            originSection: sec,
            pinned: (sec === 'pinned' || view === 'pinned' || folderFilter === 'pinned'),
            pinOrder: (sec === 'pinned' || view === 'pinned') ? nextPinOrder() : 999,
            archived: (sec === 'archived' || filter === 'archived' || folderFilter === 'archived'),
            hidden: (sec === 'hidden' || filter === 'hidden' || folderFilter === 'hidden'),
            isPrivate: priv, trashedAt: null, expiresAt: null, expireAction: 'archive',
            createdAt: ts, updatedAt: ts, attachments: [], assignedNumber: null, cover: null
          };
          var bkt = getItemBucket(item, 'folder');
          item.assignedNumber = nextFreeNumberInBucket(bkt);
          state.folders.unshift(item);
          closeDialog();
          persist('Created folder "' + item.name + '"');
        } }
      ]
    });
    setTimeout(function () { if ($('#quickFldNameInp')) $('#quickFldNameInp').focus(); }, 40);
  }

  function quickCreateFileFromTopPanel() {
    function defaultTxtName() {
      var d = new Date();
      return 'Untitled-' + padTwoDigits(d.getHours()) + padTwoDigits(d.getMinutes()) + padTwoDigits(d.getSeconds()) + '.txt';
    }
    if (view === 'filemanager' && fmCurrentPath) {
      showDialog({
        dialogId: 'quick-file-fm', icon: '+', eyebrow: 'FILES + · ' + (fmCurrentPath.split('/').filter(Boolean).pop() || 'STORAGE'), title: '+ File',
        body: '<input class="dialog-input" id="fmNewFileName" placeholder="File name (e.g. notes.txt)" autocomplete="off">',
        actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Create', onClick: function () {
          var nm = ($('#fmNewFileName').value || '').trim() || defaultTxtName();
          if (nm.indexOf('.') < 0) nm += '.txt';
          if (hasNative() && window.NativeNotes.createDeviceTextFile) {
            var fr = JSON.parse(window.NativeNotes.createDeviceTextFile(fmCurrentPath, nm, '') || '{}');
            closeDialog();
            if (fr.ok && fr.path) {
              var createdEn = { name: fr.name || nm, path: fr.path, isDir: false, size: fr.size || 0, updatedAt: now(), ext: ((fr.name || nm).split('.').pop() || '').toLowerCase(), mimeType: fr.mimeType || inferMimeFromName(fr.name || nm) };
              fmEntries.unshift(createdEn);
              render();
              if (isTextBasedFile(createdEn)) openDeviceFileInNotepad(createdEn);
              else showToast('Created ' + createdEn.name);
            } else {
              showToast((fr && fr.error) || 'Could not create file.');
            }
          }
        } }]
      });
      setTimeout(function () { if ($('#fmNewFileName')) $('#fmNewFileName').focus(); }, 40);
      return;
    }
    var ctx = buildActiveCreateContext(), priv = isPrivateActive();
    var parentFld = folderId ? currentFolder(folderId) : null;
    var locLbl = parentFld ? ('Folder: ' + parentFld.name) : ((priv ? 'Private ' : 'Standard ') + sectionOriginName(ctx.originSection));
    showDialog({
      dialogId: 'quick-file-ws', icon: '&#128196;', eyebrow: 'CREATE IN · ' + locLbl, title: '+ File',
      body: '<input class="dialog-input" id="cfQuickNameInp" maxlength="120" placeholder="File name (e.g. notes.txt)" autocomplete="off">',
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Create', onClick: function () {
          var fname = ($('#cfQuickNameInp').value || '').trim() || defaultTxtName();
          if (fname.indexOf('.') < 0) fname += '.txt';
          var mime = inferMimeFromName(fname);
          if (!hasNative() || !window.NativeNotes.createLocalFile) { showToast('Native file creation unavailable.'); return; }
          try {
            var res = JSON.parse(window.NativeNotes.createLocalFile(fname, '', mime) || '{}');
            if (!res.ok || !res.path) { showToast(res.error || 'Could not create file.'); return; }
            var ts = now(), finalName = res.name || fname, finalMime = res.mimeType || mime;
            if (parentFld) {
              parentFld.attachments = parentFld.attachments || [];
              var fObj = { id: uid(), kind: 'file', path: res.path, name: finalName, mimeType: finalMime, description: '', subSectionId: ctx.subSectionId || null, isPrivate: !!parentFld.isPrivate, addedAt: ts, assignedNumber: null, category: ctx.category || '', tags: ctx.tags || '' };
              var bkt = getItemBucket(fObj, 'file', parentFld);
              insertIntoBucketAt(fObj, bkt, nextFreeNumberInBucket(bkt));
              parentFld.attachments.unshift(fObj); parentFld.updatedAt = ts;
              closeDialog(); persist();
              if (isTextBasedFile(fObj)) openFileInNotepad({ kind: 'file', item: fObj, folder: parentFld });
              else showToast('Created ' + fObj.name);
              return;
            }
            var targetSec = ctx.originSection || 'files';
            var sObj = {
              id: uid(), kind: 'file', path: res.path, name: finalName, mimeType: finalMime,
              description: '', category: ctx.category || '', tags: ctx.tags || '',
              originSection: targetSec, subSectionId: ctx.subSectionId || null,
              createdAt: ts, updatedAt: ts, pinned: (targetSec === 'pinned' || view === 'pinned'), pinnedNotif: false, notifSticky: true,
              pinOrder: (targetSec === 'pinned' || view === 'pinned') ? nextPinOrder() : 999,
              archived: (filter === 'archived'), hidden: (filter === 'hidden'),
              isPrivate: priv, trashedAt: null, assignedNumber: null
            };
            var sbkt = getItemBucket(sObj, 'sfile');
            insertIntoBucketAt(sObj, sbkt, nextFreeNumberInBucket(sbkt));
            state.files = state.files || [];
            state.files.unshift(sObj);
            closeDialog(); persist();
            if (isTextBasedFile(sObj)) openFileInNotepad({ kind: 'sfile', item: sObj, folder: null });
            else showToast('Created ' + sObj.name);
          } catch (e) { showToast('Could not create file.'); }
        } }
      ]
    });
    setTimeout(function () { if ($('#cfQuickNameInp')) $('#cfQuickNameInp').focus(); }, 40);
  }

  function openImportHub() {
    var sec = currentSectionSubKey(), secLabel = sectionOriginName(sec), subId = activeRealSubId(sec);
    var ctxNote = folderId ? ('Destination: <b>' + esc(folderPathName(folderId)) + '</b>')
      : ('Active Section: <b>' + esc(secLabel) + '</b>' + (subId ? ' · Subsection active' : ' · Root'));
    var html = '<p class="dialog-copy">' + ctxNote + '</p><div class="action-hub-grid">' +
      '<button class="action-hub-btn" data-ci="imp_files">' + SVG_UPLOAD + '<span>Import File</span></button>' +
      '<button class="action-hub-btn" data-ci="imp_tree">' + SVG_FOLDER + '<span>Import Folder</span></button>' +
    '</div>';
    showDialog({
      dialogId: 'import-hub',
      reopen: openImportHub,
      withBottomDrawer: false,
      icon: '&#8613;', eyebrow: 'IMPORT INTO NOTES', title: '+ Import', body: html,
      actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
    var els = $$('[data-ci]');
    for (var k = 0; k < els.length; k++) els[k].onclick = function () {
      var a = this.getAttribute('data-ci');
      closeDialog();
      if (a === 'imp_files') startSectionImport('files');
      else if (a === 'imp_tree') startSectionImport('tree');
    };
  }

  function openMergeDialog(preSel) {
    var sel = preSel || gatherSelectedItems();
    var mNotes = [], mFolders = [];
    if (sel.ordered && sel.ordered.length) {
      for (var o = 0; o < sel.ordered.length; o++) {
        if (sel.ordered[o].kind === 'note') mNotes.push(sel.ordered[o].item);
        else if (sel.ordered[o].kind === 'folder') mFolders.push(sel.ordered[o].item);
      }
    } else {
      mNotes = (sel.notes || []).slice();
      mFolders = (sel.folders || []).slice();
    }
    var canMergeNotes = mNotes.length >= 2, canMergeFolders = mFolders.length >= 2;
    if (!canMergeNotes && !canMergeFolders) {
      // Offer multi-checkbox picker from active space so user can also merge directly from Workspace Actions
      var priv = isPrivateActive();
      var availNotes = [], availFolders = [];
      for (var i = 0; i < state.notes.length; i++) if (!!state.notes[i].isPrivate === priv && !state.notes[i].trashedAt) availNotes.push(state.notes[i]);
      for (var j = 0; j < state.folders.length; j++) if (!!state.folders[j].isPrivate === priv && !state.folders[j].trashedAt) availFolders.push(state.folders[j]);
      if (availNotes.length < 2 && availFolders.length < 2) {
        showToast('Need at least 2 notes, articles, or folders to merge.');
        return;
      }
      var listHtml = '<p class="dialog-copy">Pick 2 or more items to merge in order, or long-press cards across sections first.</p>' +
        '<div class="trash-folder-list" style="max-height:46vh">';
      for (var ni = 0; ni < availNotes.length; ni++) {
        var an = availNotes[ni];
        listHtml += '<label class="toggle-row"><span>' + (an.kind === 'article' ? '[Article] ' : '') + '#' + (an.assignedNumber || '-') + ' ' + esc(an.title || 'Untitled') + '</span><input type="checkbox" class="merge-pick-chk" data-mtype="note" value="' + esc(an.id) + '"></label>';
      }
      for (var fi = 0; fi < availFolders.length; fi++) {
        var af = availFolders[fi];
        listHtml += '<label class="toggle-row"><span>[Folder] #' + (af.assignedNumber || '-') + ' ' + esc(folderPathName(af.id)) + '</span><input type="checkbox" class="merge-pick-chk" data-mtype="folder" value="' + esc(af.id) + '"></label>';
      }
      listHtml += '</div>';
      showDialog({
        dialogId: 'merge-picker',
        reopen: function () { openMergeDialog(null); },
        icon: '&#8645;', eyebrow: 'MERGE ITEMS', title: 'Select Items to Merge', body: listHtml,
        actions: [
          { label: 'Cancel', onClick: closeDialog },
          { label: 'Next', primary: true, onClick: function () {
            var chks = $$('.merge-pick-chk'), pNotes = [], pFlds = [];
            for (var c = 0; c < chks.length; c++) if (chks[c].checked) {
              var id = chks[c].value;
              if (chks[c].getAttribute('data-mtype') === 'note') { for (var x = 0; x < state.notes.length; x++) if (state.notes[x].id === id) pNotes.push(state.notes[x]); }
              else { var f = currentFolder(id); if (f) pFlds.push(f); }
            }
            if (pNotes.length < 2 && pFlds.length < 2) { showToast('Check at least 2 notes/articles or 2 folders.'); return; }
            openMergeDialog({ notes: pNotes, folders: pFlds, files: [], sfiles: [], ordered: [] });
          } }
        ]
      });
      return;
    }

    var mergeType = (canMergeNotes && (!canMergeFolders || mNotes.length >= mFolders.length)) ? 'notes' : 'folders';
    var itemsArr = mergeType === 'notes' ? mNotes : mFolders;
    var orderPreview = '';
    for (var p = 0; p < itemsArr.length; p++) {
      var lbl = mergeType === 'notes' ? (itemsArr[p].title || 'Untitled') : folderPathName(itemsArr[p].id);
      orderPreview += (p + 1) + '. #' + (itemsArr[p].assignedNumber || '-') + ' ' + lbl + (p < itemsArr.length - 1 ? '  |  ' : '');
    }
    var hasArt = false;
    for (var ha = 0; ha < mNotes.length; ha++) if (mNotes[ha].kind === 'article') { hasArt = true; break; }
    var privTarget = isPrivateActive();
    var body =
      (canMergeNotes && canMergeFolders
        ? '<label class="dialog-label">What to Merge</label><select class="dialog-select" id="mergeWhatSel"><option value="notes" selected>Notes / Articles (' + mNotes.length + ')</option><option value="folders">Folders (' + mFolders.length + ')</option></select>'
        : '') +
      '<label class="dialog-label">New Merged Title</label>' +
      '<input class="dialog-input" id="mergeTitleInp" maxlength="120" placeholder="Enter title for merged ' + (mergeType === 'notes' ? 'note / article' : 'folder') + '">' +
      '<div class="row-2"><div><label class="dialog-label">Merge Order</label><select class="dialog-select" id="mergeOrderSel"><option value="asc">Ascending (Selection Order: 1 → ' + itemsArr.length + ')</option><option value="desc">Descending (Reverse Order: ' + itemsArr.length + ' → 1)</option><option value="num_asc">Assigned # Ascending</option><option value="num_desc">Assigned # Descending</option></select></div>' +
      (mergeType === 'notes' ? ('<div><label class="dialog-label">Result Type</label><select class="dialog-select" id="mergeKindSel"><option value="note"' + (hasArt ? '' : ' selected') + '>Note</option><option value="article"' + (hasArt ? ' selected' : '') + '>Article</option></select></div></div>')
                             : ('<div><label class="dialog-label">Placement</label><select class="dialog-select" id="mergeSubSel">' + buildSubSectionOptionsHtml('folders', privTarget, activeRealSubId('folders')) + '</select></div></div>')) +
      '<label class="toggle-row"><span>Keep Original Items (uncheck to move originals to Trash)</span><input type="checkbox" id="mergeKeepOrigChk" checked></label>' +
      '<p class="dialog-copy" style="word-break:break-word">Selection sequence: ' + esc(orderPreview) + '</p>';

    showDialog({
      dialogId: 'merge-config',
      reopen: function () { openMergeDialog(preSel); },
      icon: '&#8645;', eyebrow: 'MERGE ' + (mergeType === 'notes' ? 'NOTES / ARTICLES' : 'FOLDERS'), title: 'Merge ' + itemsArr.length + ' Items',
      wide: true, body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Merge Now', primary: true, onClick: function () {
          var chosenWhat = $('#mergeWhatSel') ? $('#mergeWhatSel').value : mergeType;
          var newTitle = ($('#mergeTitleInp').value || '').trim();
          if (!newTitle) { showToast('Enter a title for the merged item.'); return; }
          var ordMode = $('#mergeOrderSel').value;
          var keepOrig = $('#mergeKeepOrigChk').checked;
          var ts = now();

          function sortForMerge(arr) {
            var copy = arr.slice();
            if (ordMode === 'desc') copy.reverse();
            else if (ordMode === 'num_asc') copy.sort(function (a, b) { return (a.assignedNumber || 999999) - (b.assignedNumber || 999999); });
            else if (ordMode === 'num_desc') copy.sort(function (a, b) { return (b.assignedNumber || -1) - (a.assignedNumber || -1); });
            return copy;
          }

          if (chosenWhat === 'notes') {
            var seq = sortForMerge(mNotes), htmlParts = [], descParts = [], catList = [], tagList = [], mergedAssets = [], cover = null;
            for (var i = 0; i < seq.length; i++) {
              var src = seq[i], rawC = src.content || '';
              if (src.title && seq.length > 1) htmlParts.push('<h3>' + esc(src.title) + '</h3>');
              if (src.description) descParts.push(src.description);
              var sAssets = src.assets || [];
              if (sAssets.length) {
                for (var a = 0; a < sAssets.length; a++) {
                  var oldAid = sAssets[a].id, newAid = uid();
                  var aCopy = clone(sAssets[a]); aCopy.id = newAid;
                  mergedAssets.push(aCopy);
                  rawC = rawC.split('data-asset-id="' + oldAid + '"').join('data-asset-id="' + newAid + '"')
                             .split('data-vid-cfg="' + oldAid + '"').join('data-vid-cfg="' + newAid + '"');
                }
              }
              if (rawC) htmlParts.push(rawC);
              if (!cover && src.featureImage && src.featureImage.path) cover = clone(src.featureImage);
              if (src.category && catList.indexOf(src.category) < 0) catList.push(src.category);
              if (src.tags) {
                var sp = splitTags(src.tags);
                for (var ti = 0; ti < sp.length; ti++) if (tagList.indexOf(sp[ti]) < 0) tagList.push(sp[ti]);
              }
            }
            var targetKind = $('#mergeKindSel') ? $('#mergeKindSel').value : (hasArt ? 'article' : 'note');
            var firstN = seq[0];
            var mergedNote = {
              id: uid(), title: newTitle,
              description: descParts.join(' · ').slice(0, 120),
              content: htmlParts.join('<hr>'),
              createdAt: ts, updatedAt: ts,
              folderId: firstN.folderId || null,
              subSectionId: firstN.subSectionId || activeRealSubId(targetKind === 'article' ? 'articles' : 'notes'),
              kind: targetKind, isDraft: false, locked: false,
              pinned: false, pinnedNotif: false, notifSticky: true, pinOrder: 999,
              assignedNumber: null, category: catList[0] || '', tags: tagList.join(', '),
              featureImage: cover, featureAuto: false, noAutoCover: false,
              archived: false, hidden: false, isPrivate: !!firstN.isPrivate, trashedAt: null,
              expiresAt: null, expireAction: 'archive', expireFolderId: null, ambience: null,
              assets: mergedAssets
            };
            var mBkt = getItemBucket(mergedNote, 'note');
            insertIntoBucketAt(mergedNote, mBkt, nextFreeNumberInBucket(mBkt));
            state.notes.unshift(mergedNote);
            if (!keepOrig) {
              for (var r = 0; r < seq.length; r++) trashItemCleanly(seq[r], 'note', false);
            }
            clearSelection(); closeDialog(); persist('Merged ' + seq.length + ' item(s) into "' + newTitle + '".');
          } else {
            var fSeq = sortForMerge(mFolders), fFirst = fSeq[0], subVal = $('#mergeSubSel') ? $('#mergeSubSel').value : '__root__';
            var mergedFolder = {
              id: uid(), name: newTitle, description: '',
              category: fFirst.category || '', tags: fFirst.tags || '',
              parentId: fFirst.parentId || null,
              subSectionId: (subVal && subVal !== '__root__') ? subVal : null,
              originSection: fFirst.originSection || 'folders',
              createdAt: ts, updatedAt: ts, pinned: false, pinnedNotif: false, notifSticky: true, pinOrder: 999,
              hidden: false, archived: false, locked: false, isPrivate: !!fFirst.isPrivate, trashedAt: null,
              expiresAt: null, expireAction: 'archive', attachments: [], assignedNumber: null,
              cover: fFirst.cover ? clone(fFirst.cover) : null
            };
            var mfBkt = getItemBucket(mergedFolder, 'folder');
            insertIntoBucketAt(mergedFolder, mfBkt, nextFreeNumberInBucket(mfBkt));
            state.folders.unshift(mergedFolder);
            var mergedDescParts = [], movedNotesCount = 0;
            for (var fi = 0; fi < fSeq.length; fi++) {
              var srcF = fSeq[fi];
              if (srcF.description) mergedDescParts.push(srcF.description);
              var sAtts = srcF.attachments || [];
              for (var ai = 0; ai < sAtts.length; ai++) {
                var fCopy = clone(sAtts[ai]);
                fCopy.id = uid(); fCopy.isPrivate = !!mergedFolder.isPrivate; fCopy.assignedNumber = null;
                var abkt = getItemBucket(fCopy, 'file', mergedFolder);
                insertIntoBucketAt(fCopy, abkt, nextFreeNumberInBucket(abkt));
                mergedFolder.attachments.push(fCopy);
              }
              for (var ni = 0; ni < state.notes.length; ni++) {
                var sn = state.notes[ni];
                if (sn.folderId === srcF.id && !sn.trashedAt) {
                  movedNotesCount++;
                  if (keepOrig) {
                    var nClone = clone(sn); nClone.id = uid(); nClone.folderId = mergedFolder.id;
                    nClone.isPrivate = !!mergedFolder.isPrivate; nClone.assignedNumber = null;
                    var nb = getItemBucket(nClone, 'note');
                    insertIntoBucketAt(nClone, nb, nextFreeNumberInBucket(nb));
                    state.notes.unshift(nClone);
                  } else {
                    var oldNB = getItemBucket(sn, 'note'), oldNN = sn.assignedNumber;
                    sn.folderId = mergedFolder.id; sn.isPrivate = !!mergedFolder.isPrivate; sn.updatedAt = ts;
                    var newNB = getItemBucket(sn, 'note');
                    if (oldNB !== newNB) { shiftBucketAfterRemove(oldNB, oldNN); insertIntoBucketAt(sn, newNB, nextFreeNumberInBucket(newNB)); }
                  }
                }
              }
              if (!keepOrig) {
                for (var cfi = 0; cfi < state.folders.length; cfi++) {
                  if (state.folders[cfi].parentId === srcF.id) state.folders[cfi].parentId = mergedFolder.id;
                }
              }
            }
            mergedFolder.description = mergedDescParts.join(' · ').slice(0, 120);
            if (!keepOrig) {
              for (var rf = 0; rf < fSeq.length; rf++) trashItemCleanly(fSeq[rf], 'folder', false);
            }
            clearSelection(); closeDialog(); persist('Merged ' + fSeq.length + ' folders (' + movedNotesCount + ' notes, ' + mergedFolder.attachments.length + ' files).');
          }
        } }
      ]
    });
  }

  function openSelectedActionsMenu() {
    if (view === 'filemanager') {
      var fp = fmSelectedPaths();
      if (!fp.length) { showToast('Select at least 1 item first.'); return; }
      if (fp.length === 1) {
        for (var fi0 = 0; fi0 < fmEntries.length; fi0++) if (fmEntries[fi0].path === fp[0]) { openDeviceEntryActions(fmEntries[fi0]); return; }
      }
      var fmBtns = [
        ['delete', SVG_DEL, 'Delete (' + fp.length + ')', 'danger']
      ];
      var fmh = '<p class="dialog-copy">' + fp.length + ' storage item(s) selected.</p><div class="action-hub-grid">';
      for (var fmbi = 0; fmbi < fmBtns.length; fmbi++) fmh += '<button class="action-hub-btn ' + fmBtns[fmbi][3] + '" data-fmba="' + fmBtns[fmbi][0] + '">' + fmBtns[fmbi][1] + '<span>' + fmBtns[fmbi][2] + '</span></button>';
      fmh += '</div>';
      showDialog({ dialogId: 'fm-bulk-acts', icon: '&#9776;', eyebrow: 'FILES + BULK', title: fp.length + ' Selected', body: fmh, actions: [{ label: 'Cancel', onClick: closeDialog }] });
      var fba = $$('[data-fmba]');
      for (var fbj = 0; fbj < fba.length; fbj++) fba[fbj].onclick = function () {
        var ac = this.getAttribute('data-fmba');
        if (ac === 'delete') openContextualDeleteDialog();
      };
      return;
    }
    var sel = gatherSelectedItems(), total = sel.notes.length + sel.folders.length + sel.files.length + sel.sfiles.length;
    if (!total) { showToast('Select at least 1 item first.'); return; }
    if (total === 1) {
      if (sel.notes.length === 1) { openNoteActions(sel.notes[0].id); return; }
      if (sel.folders.length === 1) { openFolderActions(sel.folders[0].id); return; }
      if (sel.files.length === 1) { openFileActions(sel.files[0].folder.id, sel.files[0].file.id); return; }
      if (sel.sfiles.length === 1) { openStandaloneFileActions(sel.sfiles[0].id); return; }
    }
    var toPrivate = !isPrivateActive();
    var hasTrashedOrHidden = activeFilterKey() === 'trash' || activeFilterKey() === 'archived' || activeFilterKey() === 'hidden' || activeFilterKey() === 'drafts';
    var canMerge = (sel.notes.length >= 2 || sel.folders.length >= 2);
    var btns = [
      (hasTrashedOrHidden ? ['restore', SVG_RESTORE, 'Restore (' + total + ')', 'full-span'] : null),
      (canMerge ? ['merge', SVG_REORDER, 'Merge (' + (sel.notes.length >= 2 ? (sel.notes.length + ' Notes') : (sel.folders.length + ' Folders')) + ')', 'full-span'] : null),
      ['editbulk', SVG_EDIT_SM, 'Bulk Edit', ''],
      ['priv', SVG_SPACE, toPrivate ? 'To Private' : 'To Standard', ''],
      ['pin', SVG_PIN, 'Pin Section', ''], ['unpin', SVG_PIN, 'Unpin', ''],
      ['remindbulk', SVG_BELL, 'Set Reminder', ''],
      ['notifpin', SVG_BELL, 'Notify Bar', ''], ['notifunpin', SVG_BELL, 'Clear Bar', ''],
      ['mv_hidden', SVG_HIDE, 'Hide', ''], ['mv_arch', SVG_ARCHIVE, 'Archive', ''],
      ['mv_art', SVG_ART, 'To Articles', ''], ['mv_note', SVG_NOTE, 'To Notes', ''],
      ['exptxt', SVG_FILE, 'Counts (.txt)', ''], ['expzip', SVG_EXP, 'Export', '']
    ];
    var html = '<p class="dialog-copy">' + total + ' item(s) selected across workspace.</p><div class="action-hub-grid">';
    for (var i = 0; i < btns.length; i++) if (btns[i]) html += '<button class="action-hub-btn ' + btns[i][3] + '" data-ba="' + btns[i][0] + '">' + btns[i][1] + '<span>' + btns[i][2] + '</span></button>';
    html += '</div>';
    showDialog({
      dialogId: 'bulk-actions',
      reopen: openSelectedActionsMenu,
      icon: '&#9776;', eyebrow: 'BULK ITEM ACTIONS', title: total + ' Selected Items', body: html,
      actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
    var els = $$('[data-ba]');
    for (var b = 0; b < els.length; b++) els[b].onclick = function () {
      var act = this.getAttribute('data-ba');
      if (act === 'editbulk') { openBulkEditSelectedDialog(); return; }
      if (act === 'merge') { openMergeDialog(sel); return; }
      if (act === 'remindbulk') { openBulkReminderDialog(sel); return; }
      if (act === 'exptxt') { openExportTxtDialog(true); return; }
      if (act === 'expzip') { openExportArchiveDialog(true); return; }
      var k;
      if (act === 'restore') {
        for (k = 0; k < sel.notes.length; k++) { restoreItemCleanly(sel.notes[k], 'note'); sel.notes[k].isDraft = false; }
        for (k = 0; k < sel.folders.length; k++) restoreItemCleanly(sel.folders[k], 'folder');
        for (k = 0; k < sel.sfiles.length; k++) restoreItemCleanly(sel.sfiles[k], 'sfile');
        clearSelection(); closeDialog(); persist('Restored ' + total + ' item(s).'); return;
      }
      if (act === 'pin' || act === 'unpin') {
        var doPin = act === 'pin';
        for (k = 0; k < sel.notes.length; k++) { if (doPin && !sel.notes[k].pinned) sel.notes[k].pinOrder = nextPinOrder(); sel.notes[k].pinned = doPin; sel.notes[k].updatedAt = now(); }
        for (k = 0; k < sel.folders.length; k++) { if (doPin && !sel.folders[k].pinned) sel.folders[k].pinOrder = nextPinOrder(); sel.folders[k].pinned = doPin; sel.folders[k].updatedAt = now(); }
        for (k = 0; k < sel.files.length; k++) { if (doPin && !sel.files[k].file.pinned) sel.files[k].file.pinOrder = nextPinOrder(); sel.files[k].file.pinned = doPin; sel.files[k].folder.updatedAt = now(); }
        for (k = 0; k < sel.sfiles.length; k++) { if (doPin && !sel.sfiles[k].pinned) sel.sfiles[k].pinOrder = nextPinOrder(); sel.sfiles[k].pinned = doPin; sel.sfiles[k].updatedAt = now(); }
        clearSelection(); closeDialog(); persist(doPin ? 'Pinned selected.' : 'Unpinned selected.'); return;
      }
      if (act === 'notifpin' || act === 'notifunpin') {
        var np = act === 'notifpin';
        if (np && hasNative() && window.NativeNotes.requestNotificationPermission) window.NativeNotes.requestNotificationPermission();
        for (k = 0; k < sel.notes.length; k++) { if (np && sel.notes[k].isPrivate) continue; sel.notes[k].pinnedNotif = np; sel.notes[k].notifSticky = true; sel.notes[k].updatedAt = now(); }
        for (k = 0; k < sel.folders.length; k++) { if (np && sel.folders[k].isPrivate) continue; sel.folders[k].pinnedNotif = np; sel.folders[k].notifSticky = true; sel.folders[k].updatedAt = now(); }
        for (k = 0; k < sel.files.length; k++) { if (np && sel.files[k].file.isPrivate) continue; sel.files[k].file.pinnedNotif = np; sel.files[k].file.notifSticky = true; sel.files[k].folder.updatedAt = now(); }
        for (k = 0; k < sel.sfiles.length; k++) { if (np && sel.sfiles[k].isPrivate) continue; sel.sfiles[k].pinnedNotif = np; sel.sfiles[k].notifSticky = true; sel.sfiles[k].updatedAt = now(); }
        clearSelection(); closeDialog(); persist(np ? 'Pinned to Notification Bar.' : 'Cleared from Notification Bar.'); return;
      }
      if (act === 'priv') { bulkTogglePrivate(); return; }
      if (act === 'mv_hidden' || act === 'mv_arch' || act === 'mv_art' || act === 'mv_note') {
        for (k = 0; k < sel.notes.length; k++) {
          var nn = sel.notes[k], oldB = getItemBucket(nn, 'note'), oldN = nn.assignedNumber;
          if (act === 'mv_hidden') nn.hidden = true;
          else if (act === 'mv_arch') nn.archived = true;
          else if (act === 'mv_art') { nn.kind = 'article'; nn.isDraft = false; }
          else { nn.kind = 'note'; nn.isDraft = false; }
          var newB = getItemBucket(nn, 'note');
          if (oldB !== newB) { shiftBucketAfterRemove(oldB, oldN); insertIntoBucketAt(nn, newB, 1); }
          nn.updatedAt = now();
        }
        for (k = 0; k < sel.folders.length; k++) {
          var fl = sel.folders[k];
          if (act === 'mv_hidden') fl.hidden = true; else if (act === 'mv_arch') fl.archived = true;
          fl.updatedAt = now();
        }
        for (k = 0; k < sel.sfiles.length; k++) {
          var sf = sel.sfiles[k];
          if (act === 'mv_hidden') sf.hidden = true; else if (act === 'mv_arch') sf.archived = true;
          sf.updatedAt = now();
        }
        clearSelection(); closeDialog(); persist('Moved selected items.');
      }
    };
  }

  function openDualSpaceFolderModal(cfg) {
    var orgCfg = {
      initialPrivate: !!cfg.initialPrivate,
      initialFolderId: cfg.initialFolderId || '__root__',
      initialSection: cfg.initialSection || (cfg.allowKeepSection ? '__keep__' : currentSectionSubKey()),
      initialSubSectionId: cfg.initialSubSectionId || null,
      excludeFolderIds: cfg.excludeFolderIds || {},
      hideSection: !!cfg.hideSection,
      allowKeepSection: cfg.allowKeepSection !== false,
      allowStatusSections: !!cfg.allowStatusSections,
      onReopen: function () { openDualSpaceFolderModal(cfg); }
    };
    var body =
      '<p class="dialog-copy">' + esc(cfg.summary || 'Pick Space, Parent Folder, Subfolder, Section & Subsection (with instant search), or create a folder below.') + '</p>' +
      buildSplitOrgHtml(orgCfg) +
      '<div class="split-org-block">' +
        '<div class="split-org-head"><span>+ QUICK CREATE NEW FOLDER / SUBFOLDER (OPTIONAL)</span></div>' +
        '<input class="dialog-input" id="moveNewFolderName" maxlength="80" placeholder="New folder name (leave blank to move/assign above)">' +
        '<input class="dialog-input" id="moveNewFolderDesc" maxlength="120" placeholder="Short description (optional)" style="margin-bottom:0">' +
      '</div>';

    var pickerCtrl = null;
    showDialog({
      dialogId: 'dual-folder-modal',
      icon: '&#9635;', eyebrow: cfg.eyebrow || 'MOVE & ORGANIZE', title: cfg.title || 'Move & Organize',
      wide: true, body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: '✓ Apply', primary: true, onClick: function () {
          var res = pickerCtrl.getResult();
          var newName = $('#moveNewFolderName').value.trim();
          if (newName) {
            var isP = res.isPrivate, ts = now();
            var targetSec = (res.targetSection && res.targetSection !== '__keep__') ? res.targetSection : 'folders';
            var nf = {
              id: uid(), name: newName, description: $('#moveNewFolderDesc').value.trim(),
              category: '', tags: '', parentId: res.targetFolderId || null,
              originSection: targetSec, subSectionId: res.targetSubSectionId || null,
              createdAt: ts, updatedAt: ts, pinned: (targetSec === 'pinned'), pinOrder: (targetSec === 'pinned' ? nextPinOrder() : 999),
              hidden: false, archived: false, isPrivate: isP, trashedAt: null, expiresAt: null, expireAction: 'archive',
              attachments: [], assignedNumber: null
            };
            insertIntoBucketAt(nf, getItemBucket(nf, 'folder'), nextFreeNumberInBucket(getItemBucket(nf, 'folder')));
            state.folders.unshift(nf);
            cfg.onApply(nf.id, isP, nf, true, targetSec, res.targetSubSectionId);
            return;
          }
          cfg.onApply(res.targetFolderId, res.isPrivate, res.targetFolder, false, res.targetSection, res.targetSubSectionId);
        } }
      ]
    });

    pickerCtrl = wireSplitOrgPicker(orgCfg);
  }

  function fmSelectedPaths() {
    var out = [];
    for (var k in selectedKeys) if (selectedKeys.hasOwnProperty(k) && selectedKeys[k] && k.indexOf('fm:') === 0) out.push(k.slice(3));
    return out;
  }

  function applyWorkspaceMoveSel(sel, targetId, targetPriv, targetSec, targetSubId) {
    if (!sel) return;
    if (targetPriv && hasNative() && window.NativeNotes.openPrivateGate) {
      try { window.NativeNotes.openPrivateGate(); } catch (e) { }
    }
    var tf = targetId ? currentFolder(targetId) : null;
    var effSec = (targetSec && targetSec !== '__keep__') ? targetSec : null;
    for (var i = 0; i < sel.notes.length; i++) {
      var n = sel.notes[i], oldB = getItemBucket(n, 'note'), oldN = n.assignedNumber;
      n.folderId = targetId || null; n.isPrivate = !!targetPriv;
      if (targetPriv) n.pinnedNotif = false;
      if (effSec) applyUniversalSectionToItem(n, 'note', effSec, targetSubId);
      else if (targetSubId !== undefined) n.subSectionId = targetSubId;
      n.updatedAt = now();
      var newB = getItemBucket(n, 'note');
      if (oldB !== newB) { shiftBucketAfterRemove(oldB, oldN); insertIntoBucketAt(n, newB, nextFreeNumberInBucket(newB)); }
    }
    for (var fi = 0; fi < sel.folders.length; fi++) {
      var mvF = sel.folders[fi];
      var oldFb = getItemBucket(mvF, 'folder'), oldFn = mvF.assignedNumber;
      if (!(targetId && isFolderDescendant(targetId, mvF.id))) mvF.parentId = targetId || null;
      if (!!mvF.isPrivate !== !!targetPriv) moveFolderPrivacy(mvF, !!targetPriv);
      if (effSec) applyUniversalSectionToItem(mvF, 'folder', effSec, targetSubId);
      else if (targetSubId !== undefined) mvF.subSectionId = targetSubId;
      var newFb2 = getItemBucket(mvF, 'folder');
      if (oldFb !== newFb2) {
        shiftBucketAfterRemove(oldFb, oldFn);
        insertIntoBucketAt(mvF, newFb2, nextFreeNumberInBucket(newFb2));
      }
      mvF.updatedAt = now();
    }
    if (sel.files.length) {
      if (tf) {
        tf.attachments = tf.attachments || [];
        for (var j = 0; j < sel.files.length; j++) {
          var pair = sel.files[j], oldFb = getItemBucket(pair.file, 'file', pair.folder), oldFn = pair.file.assignedNumber;
          pair.file.isPrivate = !!tf.isPrivate;
          if (pair.folder.id !== tf.id) {
            pair.folder.attachments = (pair.folder.attachments || []).filter(function (x) { return x.id !== pair.file.id; });
            shiftBucketAfterRemove(oldFb, oldFn);
            var newFb = getItemBucket(pair.file, 'file', tf);
            insertIntoBucketAt(pair.file, newFb, nextFreeNumberInBucket(newFb));
            tf.attachments.push(pair.file); tf.updatedAt = now();
          }
        }
      } else {
        state.files = state.files || [];
        for (var j2 = 0; j2 < sel.files.length; j2++) {
          var pr = sel.files[j2], oFb = getItemBucket(pr.file, 'file', pr.folder), oFn = pr.file.assignedNumber;
          pr.folder.attachments = (pr.folder.attachments || []).filter(function (x) { return x.id !== pr.file.id; });
          shiftBucketAfterRemove(oFb, oFn); pr.folder.updatedAt = now();
          var newS = {
            id: pr.file.id || uid(), kind: 'file', path: pr.file.path, name: pr.file.name, mimeType: pr.file.mimeType,
            description: pr.file.description || '', category: pr.file.category || '', tags: pr.file.tags || '',
            originSection: effSec || currentSectionSubKey(), subSectionId: targetSubId || null,
            createdAt: pr.file.addedAt || now(), updatedAt: now(),
            pinned: !!pr.file.pinned || (effSec === 'pinned'), pinnedNotif: !!pr.file.pinnedNotif && !targetPriv, notifSticky: pr.file.notifSticky !== false, pinOrder: pr.file.pinOrder || 999,
            archived: (effSec === 'archived'), hidden: (effSec === 'hidden'), isPrivate: !!targetPriv, trashedAt: null, assignedNumber: null
          };
          var nSb = getItemBucket(newS, 'sfile');
          insertIntoBucketAt(newS, nSb, nextFreeNumberInBucket(nSb));
          state.files.unshift(newS);
        }
      }
    }
    if (sel.sfiles.length) {
      for (var si = 0; si < sel.sfiles.length; si++) {
        var sfl = sel.sfiles[si], oldSb = getItemBucket(sfl, 'sfile'), oldSn = sfl.assignedNumber;
        if (tf) {
          tf.attachments = tf.attachments || [];
          state.files = (state.files || []).filter(function (x) { return x.id !== sfl.id; });
          shiftBucketAfterRemove(oldSb, oldSn);
          var fAtt = { id: sfl.id || uid(), kind: 'file', path: sfl.path, name: sfl.name, mimeType: sfl.mimeType, description: sfl.description || '', category: sfl.category || '', tags: sfl.tags || '', isPrivate: !!tf.isPrivate, addedAt: sfl.createdAt || now(), assignedNumber: null };
          var tFb = getItemBucket(fAtt, 'file', tf);
          insertIntoBucketAt(fAtt, tFb, nextFreeNumberInBucket(tFb));
          tf.attachments.push(fAtt); tf.updatedAt = now();
        } else {
          sfl.isPrivate = !!targetPriv;
          if (targetPriv) sfl.pinnedNotif = false;
          if (effSec) applyUniversalSectionToItem(sfl, 'sfile', effSec, targetSubId);
          else if (targetSubId !== undefined) sfl.subSectionId = targetSubId;
          sfl.updatedAt = now();
          var newSb = getItemBucket(sfl, 'sfile');
          if (oldSb !== newSb) { shiftBucketAfterRemove(oldSb, oldSn); insertIntoBucketAt(sfl, newSb, nextFreeNumberInBucket(newSb)); }
        }
      }
    }
  }

  function applyWorkspaceCopySel(sel, targetId, targetPriv, targetSec, targetSubId) {
    if (!sel) return;
    if (targetPriv && hasNative() && window.NativeNotes.openPrivateGate) {
      try { window.NativeNotes.openPrivateGate(); } catch (e) { }
    }
    var effSec = (targetSec && targetSec !== '__keep__') ? targetSec : null;
    for (var i = 0; i < sel.notes.length; i++) cloneNoteItemTo(sel.notes[i], targetId, targetPriv, effSec, targetSubId);
    var fSeen = {};
    for (var fi = 0; fi < sel.folders.length; fi++) cloneFolderRecursive(sel.folders[fi], targetId, targetPriv, effSec, targetSubId, fSeen);
    for (var j = 0; j < sel.files.length; j++) copyFileItemTo(sel.files[j].file, targetId, targetPriv, effSec, targetSubId);
    for (var si = 0; si < sel.sfiles.length; si++) copyFileItemTo(sel.sfiles[si], targetId, targetPriv, effSec, targetSubId);
  }

  function bulkMoveSelected() {
    if (view === 'filemanager') {
      var fp = fmSelectedPaths();
      if (!fp.length) { showToast('Select files or folders to move.'); return; }
      openDeviceMoveCopyDialog(fp, true); return;
    }
    var sel = gatherSelectedItems();
    if (!sel.notes.length && !sel.folders.length && !sel.files.length && !sel.sfiles.length) { showToast('Select notes, folders, or files to move.'); return; }
    var exIds = {};
    if (sel.folders.length) {
      for (var ei = 0; ei < state.folders.length; ei++) {
        for (var sf = 0; sf < sel.folders.length; sf++) {
          if (isFolderDescendant(state.folders[ei].id, sel.folders[sf].id)) exIds[state.folders[ei].id] = true;
        }
      }
    }
    openDualSpaceFolderModal({
      eyebrow: 'UNIVERSAL MOVE & ORGANIZE',
      title: 'Move Across Any Section / Folder',
      summary: 'Move ' + sel.notes.length + ' note(s), ' + sel.folders.length + ' folder(s), and ' + (sel.files.length + sel.sfiles.length) + ' file(s) into ANY folder, subfolder, space, section, or subsection.',
      initialPrivate: isPrivateActive(),
      initialFolderId: folderId || '__root__',
      initialSection: '__keep__',
      initialSubSectionId: activeRealSubId(currentSectionSubKey()),
      allowKeepSection: true,
      allowStatusSections: true,
      excludeFolderIds: exIds,
      onApply: function (targetId, targetPriv, tf, createdNew, targetSec, targetSubId) {
        applyWorkspaceMoveSel(sel, targetId, targetPriv, targetSec, targetSubId);
        clearSelection(); closeDialog(); persist(createdNew ? 'Folder created & items moved.' : 'Moved across workspace cleanly.');
      }
    });
  }

  function cloneNoteItemTo(srcNote, targetFolderId, targetPriv, effSec, targetSubId) {
    var cp = clone(srcNote), ts = now();
    cp.id = uid();
    cp.createdAt = ts; cp.updatedAt = ts; cp.trashedAt = null;
    cp.folderId = targetFolderId || null;
    cp.isPrivate = !!targetPriv;
    if (targetPriv) cp.pinnedNotif = false;
    cp.assignedNumber = null;
    if (cp.assets && cp.assets.length) {
      for (var ai = 0; ai < cp.assets.length; ai++) cp.assets[ai].id = uid();
    }
    if (effSec) {
      applyUniversalSectionToItem(cp, 'note', effSec, targetSubId);
    } else if (targetSubId !== undefined) {
      cp.subSectionId = targetSubId;
    }
    var nb = getItemBucket(cp, 'note');
    insertIntoBucketAt(cp, nb, nextFreeNumberInBucket(nb));
    state.notes.unshift(cp);
    return cp;
  }

  function copyFileItemTo(fileObj, targetFolderId, targetPriv, effSec, targetSubId) {
    var tf = targetFolderId ? currentFolder(targetFolderId) : null, ts = now();
    if (tf) {
      tf.attachments = tf.attachments || [];
      var att = {
        id: uid(), kind: 'file', path: fileObj.path, name: fileObj.name || 'File',
        mimeType: fileObj.mimeType || 'application/octet-stream',
        description: fileObj.description || '', category: fileObj.category || '', tags: fileObj.tags || '',
        pinned: !!fileObj.pinned || (effSec === 'pinned'), pinnedNotif: false, notifSticky: true,
        pinOrder: fileObj.pinOrder || 999, isPrivate: !!tf.isPrivate, addedAt: ts, assignedNumber: null
      };
      var fB = getItemBucket(att, 'file', tf);
      insertIntoBucketAt(att, fB, nextFreeNumberInBucket(fB));
      tf.attachments.push(att); tf.updatedAt = ts;
      return att;
    }
    state.files = state.files || [];
    var sSec = effSec || fileObj.originSection || currentSectionSubKey();
    var sf = {
      id: uid(), kind: 'file', path: fileObj.path, name: fileObj.name || 'File',
      mimeType: fileObj.mimeType || 'application/octet-stream',
      description: fileObj.description || '', category: fileObj.category || '', tags: fileObj.tags || '',
      originSection: sSec, subSectionId: (targetSubId !== undefined ? targetSubId : (fileObj.subSectionId || null)),
      createdAt: ts, updatedAt: ts,
      pinned: !!fileObj.pinned || (sSec === 'pinned'), pinnedNotif: !!fileObj.pinnedNotif && !targetPriv,
      notifSticky: fileObj.notifSticky !== false, pinOrder: fileObj.pinOrder || 999,
      archived: (sSec === 'archived'), hidden: (sSec === 'hidden'),
      isPrivate: !!targetPriv, trashedAt: null, expiresAt: null, expireAction: 'archive', assignedNumber: null
    };
    if (effSec) applyUniversalSectionToItem(sf, 'sfile', effSec, targetSubId);
    var sB = getItemBucket(sf, 'sfile');
    insertIntoBucketAt(sf, sB, nextFreeNumberInBucket(sB));
    state.files.unshift(sf);
    return sf;
  }

  function cloneFolderRecursive(srcFld, newParentId, targetPriv, effSec, targetSubId, seenMap) {
    seenMap = seenMap || {};
    if (!srcFld || seenMap[srcFld.id]) return null;
    seenMap[srcFld.id] = true;
    var ts = now(), cp = clone(srcFld);
    cp.id = uid();
    cp.parentId = newParentId || null;
    cp.createdAt = ts; cp.updatedAt = ts; cp.trashedAt = null;
    cp.isPrivate = !!targetPriv;
    if (targetPriv) cp.pinnedNotif = false;
    cp.assignedNumber = null;
    cp.attachments = [];
    if (effSec) applyUniversalSectionToItem(cp, 'folder', effSec, targetSubId);
    else if (targetSubId !== undefined) cp.subSectionId = targetSubId;
    var fb = getItemBucket(cp, 'folder');
    insertIntoBucketAt(cp, fb, nextFreeNumberInBucket(fb));
    state.folders.unshift(cp);

    var atts = (srcFld.attachments || []).slice();
    for (var a = 0; a < atts.length; a++) copyFileItemTo(atts[a], cp.id, targetPriv, effSec, targetSubId);
    var origNotes = state.notes.slice();
    for (var ni = 0; ni < origNotes.length; ni++) {
      var sn = origNotes[ni];
      if (!sn.trashedAt && sn.folderId === srcFld.id) cloneNoteItemTo(sn, cp.id, targetPriv, effSec, targetSubId);
    }
    var origFolders = state.folders.slice();
    for (var fi = 0; fi < origFolders.length; fi++) {
      var ch = origFolders[fi];
      if (!ch.trashedAt && ch.parentId === srcFld.id && !seenMap[ch.id]) {
        cloneFolderRecursive(ch, cp.id, targetPriv, effSec, targetSubId, seenMap);
      }
    }
    return cp;
  }

  function bulkCopySelected() {
    if (view === 'filemanager') {
      var fp = fmSelectedPaths();
      if (!fp.length) { showToast('Select files or folders to copy.'); return; }
      openDeviceMoveCopyDialog(fp, false); return;
    }
    var sel = gatherSelectedItems();
    if (!sel.notes.length && !sel.folders.length && !sel.files.length && !sel.sfiles.length) { showToast('Select items to copy.'); return; }
    openDualSpaceFolderModal({
      eyebrow: 'UNIVERSAL COPY & ORGANIZE',
      title: 'Copy Across Any Section / Folder',
      summary: 'Duplicate ' + sel.notes.length + ' note(s), ' + sel.folders.length + ' folder(s), and ' + (sel.files.length + sel.sfiles.length) + ' file(s) into ANY folder, subfolder, space, section, or subsection.',
      initialPrivate: isPrivateActive(),
      initialFolderId: folderId || '__root__',
      initialSection: '__keep__',
      initialSubSectionId: activeRealSubId(currentSectionSubKey()),
      allowKeepSection: true,
      allowStatusSections: true,
      onApply: function (targetId, targetPriv, tf, createdNew, targetSec, targetSubId) {
        applyWorkspaceCopySel(sel, targetId, targetPriv, targetSec, targetSubId);
        clearSelection(); closeDialog(); persist(createdNew ? 'Folder created & items copied.' : 'Copied across workspace cleanly.');
      }
    });
  }

  // ---- MiXplorer-Style Task Queue, Floating Paste/Clipboard & Archive Extract/Unarchive ----
  function isExtractableArchiveName(name, mime) {
    var n = String(name || '').toLowerCase(), m = String(mime || '').toLowerCase();
    return /\.(zip|7z|tar\.gz|tgz|tar|gz)$/i.test(n) ||
      m === 'application/zip' || m === 'application/x-zip-compressed' ||
      m === 'application/x-7z-compressed' || m === 'application/x-tar' || m === 'application/gzip';
  }

  function gatherSelectedArchives() {
    var out = [];
    if (view === 'filemanager') {
      var fp = fmSelectedPaths();
      for (var i = 0; i < fp.length; i++) {
        for (var j = 0; j < fmEntries.length; j++) {
          if (fmEntries[j].path === fp[i] && !fmEntries[j].isDir && isExtractableArchiveName(fmEntries[j].name, fmEntries[j].mimeType)) {
            out.push({ sourceType: 'device', path: fmEntries[j].path, name: fmEntries[j].name, mimeType: fmEntries[j].mimeType || 'application/zip' });
            break;
          }
        }
      }
      return out;
    }
    var sel = gatherSelectedItems();
    for (var s = 0; s < sel.sfiles.length; s++) {
      var sf = sel.sfiles[s];
      if (sf && sf.path && isExtractableArchiveName(sf.name, sf.mimeType)) {
        out.push({ sourceType: 'attachment', path: sf.path, name: sf.name, mimeType: sf.mimeType || 'application/zip' });
      }
    }
    for (var f = 0; f < sel.files.length; f++) {
      var fl = sel.files[f].file;
      if (fl && fl.path && isExtractableArchiveName(fl.name, fl.mimeType)) {
        out.push({ sourceType: 'attachment', path: fl.path, name: fl.name, mimeType: fl.mimeType || 'application/zip' });
      }
    }
    return out;
  }

  function gatherArchivesFromTask(task) {
    if (!task) return [];
    if (task.archives && task.archives.length) return task.archives;
    var out = [];
    if (task.sourceKind === 'fm' && task.fmEntriesSnap) {
      for (var i = 0; i < task.fmEntriesSnap.length; i++) {
        var fe = task.fmEntriesSnap[i];
        if (!fe.isDir && isExtractableArchiveName(fe.name, fe.mimeType)) {
          out.push({ sourceType: 'device', path: fe.path, name: fe.name, mimeType: fe.mimeType || 'application/zip' });
        }
      }
    } else if (task.itemRefs) {
      for (var r = 0; r < task.itemRefs.length; r++) {
        var ref = task.itemRefs[r], obj = resolveKeyObject(ref.key);
        var it = obj && obj.item;
        if (it && (obj.kind === 'file' || obj.kind === 'sfile') && it.path && isExtractableArchiveName(it.name, it.mimeType)) {
          out.push({ sourceType: 'attachment', path: it.path, name: it.name, mimeType: it.mimeType || 'application/zip' });
        }
      }
    }
    return out;
  }

  function gatherClipboardArchives() {
    var out = [], seen = {};
    for (var i = 0; i < clipboardTasks.length; i++) {
      var list = gatherArchivesFromTask(clipboardTasks[i]);
      for (var j = 0; j < list.length; j++) {
        var k = list[j].sourceType + ':' + list[j].path;
        if (!seen[k]) { seen[k] = true; out.push(list[j]); }
      }
    }
    return out;
  }

  function captureCurrentLocationContext() {
    var priv = isPrivateActive();
    if (view === 'filemanager') {
      var p = fmCurrentPath || fmPrivateRoot || '';
      var tail = p ? (p.split('/').filter(Boolean).pop() || p) : 'Storage';
      var fmLbl = 'Files + · ' + tail;
      return {
        view: 'filemanager', isPrivate: false, fmCurrentPath: p,
        folderId: null, sectionKey: 'filemanager', subSectionId: null,
        label: fmLbl, shortLabel: tail.slice(0, 18)
      };
    }
    var fld = folderId ? currentFolder(folderId) : null;
    if (fld) {
      return {
        view: view, isPrivate: !!fld.isPrivate, folderId: fld.id,
        sectionKey: currentSectionSubKey(), subSectionId: activeRealSubId(effectiveSubSecKey()),
        fmCurrentPath: '',
        label: 'Folder: ' + (fld.name || 'Untitled'), shortLabel: (fld.name || 'Folder').slice(0, 18)
      };
    }
    var sk = currentSectionSubKey();
    var secTitle = sectionDisplayName();
    var subId = activeRealSubId(sk), subObj = subId ? findSubsectionById(subId) : null;
    var spaceTag = priv ? 'Private ' : 'Standard ';
    var fullLbl = spaceTag + secTitle + (subObj ? (' · ' + subObj.name) : '');
    var shortLbl = subObj ? subObj.name : secTitle;
    return {
      view: view, isPrivate: priv, folderId: null, sectionKey: sk, subSectionId: subId,
      activeCat: (view === 'categories' ? activeCatFilter : ''),
      activeTag: (view === 'tags' ? activeTagFilter : ''),
      fmCurrentPath: '', label: fullLbl, shortLabel: (shortLbl || 'Here').slice(0, 18)
    };
  }

  function resolveLiveTaskSel(task) {
    var notes = [], folders = [], files = [], sfiles = [], seen = {};
    var refs = task.itemRefs || [];
    for (var i = 0; i < refs.length; i++) {
      var res = resolveKeyObject(refs[i].key);
      if (!res || seen[refs[i].key]) continue;
      seen[refs[i].key] = true;
      if (res.kind === 'note') notes.push(res.item);
      else if (res.kind === 'folder') folders.push(res.item);
      else if (res.kind === 'file') files.push({ folder: res.folder, file: res.item });
      else if (res.kind === 'sfile') sfiles.push(res.item);
    }
    return { notes: notes, folders: folders, files: files, sfiles: sfiles };
  }

  function queueSelectionTask(op) {
    var loc = captureCurrentLocationContext();
    if (view === 'filemanager') {
      var fp = fmSelectedPaths();
      if (!fp.length) { showToast('Select item(s) first.'); return; }
      var snapEntries = [];
      for (var i = 0; i < fp.length; i++) {
        for (var j = 0; j < fmEntries.length; j++) if (fmEntries[j].path === fp[i]) { snapEntries.push(clone(fmEntries[j])); break; }
      }
      var archsFm = op === 'unarchive' ? gatherSelectedArchives() : [];
      var lblFm = snapEntries.length === 1 ? (snapEntries[0].name || 'Item') : (snapEntries.length + ' storage item(s)');
      clipboardTasks.push({
        id: 'task_' + uid(), op: op, sourceKind: 'fm', label: lblFm,
        fmPaths: fp.slice(), fmEntriesSnap: snapEntries, archives: archsFm,
        srcLabel: loc.label, createdAt: now()
      });
      clearSelection(); render();
      showToast((op === 'move' ? 'Move queued: ' : (op === 'unarchive' ? 'Unarchive queued: ' : 'Copy queued: ')) + lblFm);
      return;
    }
    var sel = gatherSelectedItems();
    var total = sel.notes.length + sel.folders.length + sel.files.length + sel.sfiles.length;
    if (!total) { showToast('Select item(s) first.'); return; }
    var refs = [];
    for (var o = 0; o < sel.ordered.length; o++) {
      var ord = sel.ordered[o];
      refs.push({ key: ord.key, kind: ord.kind, name: (ord.item && (ord.item.title || ord.item.name)) || 'Item' });
    }
    var firstNm = refs[0] ? refs[0].name : 'Item';
    var lblWs = refs.length === 1 ? firstNm : (refs.length + ' item(s)');
    clipboardTasks.push({
      id: 'task_' + uid(), op: op, sourceKind: 'workspace', label: lblWs,
      itemRefs: refs, archives: (op === 'unarchive' ? gatherSelectedArchives() : []),
      srcLabel: loc.label, createdAt: now()
    });
    clearSelection(); render();
    showToast((op === 'move' ? 'Move queued: ' : (op === 'unarchive' ? 'Unarchive queued: ' : 'Copy queued: ')) + lblWs);
  }

  function exportWorkspaceFolderToDeviceDir(fld, destDirPath, isMove, seenMap) {
    if (!fld || !hasNative() || !window.NativeNotes.createDeviceFolder) return 0;
    seenMap = seenMap || {};
    if (seenMap[fld.id]) return 0;
    seenMap[fld.id] = true;
    var dr = JSON.parse(window.NativeNotes.createDeviceFolder(destDirPath, fld.name || 'Folder') || '{}');
    var targetDir = (dr && dr.ok && dr.path) ? dr.path : destDirPath;
    var cnt = 0;
    var atts = (fld.attachments || []).slice();
    for (var a = 0; a < atts.length; a++) {
      var ir = JSON.parse(window.NativeNotes.importAttachmentIntoDeviceDir(targetDir, atts[a].path, atts[a].name || 'file') || '{}');
      if (ir && ir.ok) cnt++;
    }
    var origNotes = state.notes.slice();
    for (var ni = 0; ni < origNotes.length; ni++) {
      var cn = origNotes[ni];
      if (!cn.trashedAt && cn.folderId === fld.id) {
        var nName = ((cn.title || 'Note').replace(/[\\/:*?"<>|]+/g, '_').trim() || 'Note') + '.txt';
        var nr = JSON.parse(window.NativeNotes.createDeviceTextFile(targetDir, nName, plainText(cn.content) || cn.description || '') || '{}');
        if (nr && nr.ok) cnt++;
        if (isMove) trashItemCleanly(cn, 'note', true);
      }
    }
    var origFolders = state.folders.slice();
    for (var fi = 0; fi < origFolders.length; fi++) {
      var ch = origFolders[fi];
      if (!ch.trashedAt && ch.parentId === fld.id && !seenMap[ch.id]) {
        cnt += exportWorkspaceFolderToDeviceDir(ch, targetDir, isMove, seenMap);
      }
    }
    if (isMove) trashItemCleanly(fld, 'folder', true);
    return cnt;
  }

  function importDeviceEntryToWorkspace(srcPath, isMove, targetId, targetPriv, effSec, targetSubId) {
    if (!hasNative()) return 0;
    var cnt = 0;
    var dr = window.NativeNotes.listDeviceDir ? JSON.parse(window.NativeNotes.listDeviceDir(srcPath) || '{}') : null;
    if (dr && dr.ok) {
      var tail = srcPath.split('/').filter(Boolean).pop() || 'Imported Folder';
      var ts = now(), nf = {
        id: uid(), name: tail, description: '', category: '', tags: '',
        originSection: effSec || 'folders', subSectionId: targetSubId || null,
        parentId: targetId || null, createdAt: ts, updatedAt: ts,
        pinned: (effSec === 'pinned'), pinOrder: nextPinOrder(),
        hidden: (effSec === 'hidden'), archived: (effSec === 'archived'),
        isPrivate: !!targetPriv, trashedAt: null, attachments: [], assignedNumber: null
      };
      var fb = getItemBucket(nf, 'folder');
      insertIntoBucketAt(nf, fb, nextFreeNumberInBucket(fb));
      state.folders.unshift(nf);
      var ens = dr.entries || [];
      for (var i = 0; i < ens.length; i++) {
        cnt += importDeviceEntryToWorkspace(ens[i].path, isMove, nf.id, targetPriv, effSec, targetSubId);
      }
      if (isMove && window.NativeNotes.deleteDeviceEntry) window.NativeNotes.deleteDeviceEntry(srcPath);
      return cnt + 1;
    }
    if (window.NativeNotes.importDeviceFileToApp) {
      var imp = JSON.parse(window.NativeNotes.importDeviceFileToApp(srcPath) || '{}');
      if (imp && imp.ok && imp.path) {
        var ts2 = now(), tf = targetId ? currentFolder(targetId) : null;
        if (tf) {
          tf.attachments = tf.attachments || [];
          var att = {
            id: uid(), kind: 'file', path: imp.path, name: imp.name || 'File',
            mimeType: imp.mimeType || inferMimeFromName(imp.name || ''),
            description: '', category: '', tags: '',
            pinned: (effSec === 'pinned'), pinnedNotif: false, notifSticky: true, pinOrder: 999,
            isPrivate: !!tf.isPrivate, addedAt: ts2, assignedNumber: null
          };
          var fb2 = getItemBucket(att, 'file', tf);
          insertIntoBucketAt(att, fb2, nextFreeNumberInBucket(fb2));
          tf.attachments.push(att); tf.updatedAt = ts2;
        } else {
          state.files = state.files || [];
          var sfObj = {
            id: uid(), kind: 'file', path: imp.path, name: imp.name || 'File',
            mimeType: imp.mimeType || inferMimeFromName(imp.name || ''),
            description: '', category: '', tags: '',
            originSection: effSec || 'files', subSectionId: targetSubId || null,
            createdAt: ts2, updatedAt: ts2, pinned: (effSec === 'pinned'), pinnedNotif: false,
            notifSticky: true, pinOrder: nextPinOrder(), archived: (effSec === 'archived'),
            hidden: (effSec === 'hidden'), isPrivate: !!targetPriv, trashedAt: null, assignedNumber: null
          };
          if (effSec) applyUniversalSectionToItem(sfObj, 'sfile', effSec, targetSubId);
          var sb = getItemBucket(sfObj, 'sfile');
          insertIntoBucketAt(sfObj, sb, nextFreeNumberInBucket(sb));
          state.files.unshift(sfObj);
        }
        if (isMove && window.NativeNotes.deleteDeviceEntry) window.NativeNotes.deleteDeviceEntry(srcPath);
        cnt++;
      }
    }
    return cnt;
  }

  function removeClipboardTask(taskId) {
    clipboardTasks = clipboardTasks.filter(function (x) { return x.id !== taskId; });
    syncRightFloatOps();
  }

  var activeTransferState = null;
  var transferHistory = [];
  var pendingNativeTransferMeta = {};

  function formatElapsedMs(ms) {
    var v = Math.max(0, Number(ms || 0));
    if (v < 1000) return (v / 1000).toFixed(2) + 's';
    if (v < 60000) return (v / 1000).toFixed(1) + 's';
    var sec = Math.floor(v / 1000), mins = Math.floor(sec / 60), rem = sec % 60;
    return mins + 'm ' + padTwoDigits(rem) + 's';
  }

  function renderTransferTile() {
    var el = $('#transferTile');
    if (!el) return;
    var edOpen = !!($('#editorScrim') && !$('#editorScrim').classList.contains('hidden'));
    var searching = document.body.classList.contains('searching');
    if (!activeTransferState || activeTransferState.hidden || edOpen || searching) {
      el.classList.add('hidden');
      return;
    }
    var st = activeTransferState;
    el.classList.remove('hidden', 'is-success', 'is-error');
    if (st.status === 'success') el.classList.add('is-success');
    else if (st.status === 'error') el.classList.add('is-error');
    var pct = st.total > 0 ? Math.min(100, Math.round((st.done / st.total) * 100)) : (st.status === 'success' ? 100 : 12);
    var headLeft = st.status === 'running'
      ? (esc(st.opLabel || 'Working') + ' (' + (st.done || 0) + '/' + (st.total || 1) + ' · ' + pct + '%)')
      : (st.status === 'success' ? ('✓ ' + esc(st.opLabel || 'Done') + ' Completed') : ('✕ ' + esc(st.opLabel || 'Task') + ' Error'));
    var elLbl = formatElapsedMs(st.elapsedMs || (st.startedAt ? (now() - st.startedAt) : 0));
    var subLine = st.status === 'running'
      ? ((st.itemLabel || 'Preparing...') + ' · ' + elLbl)
      : (st.status === 'error' ? ((st.error || 'Failed') + ' · ' + elLbl) : ((st.summary || 'Completed') + ' · Took ' + elLbl));
    el.innerHTML =
      '<div class="transfer-tile-head"><span>' + headLeft + '</span><div class="transfer-tile-actions"><span>' + esc(elLbl) + '</span>' +
      (st.status !== 'running' ? '<button type="button" class="transfer-tile-x" id="transferTileDismiss" aria-label="Dismiss">&times;</button>' : '') +
      '</div></div>' +
      '<div class="transfer-tile-sub">' + esc(subLine) + '</div>' +
      '<div class="transfer-bar-track"><div class="transfer-bar-fill" style="width:' + pct + '%"></div></div>';
    if ($('#transferTileDismiss')) $('#transferTileDismiss').onclick = function (e) {
      e.stopPropagation(); activeTransferState.hidden = true; renderTransferTile();
    };
    el.onclick = openTransferHistoryDialog;
  }

  function openTransferHistoryDialog() {
    var rows = '';
    if (activeTransferState && activeTransferState.status === 'running') {
      var a = activeTransferState;
      rows += '<div class="swap-row"><div class="swap-row-main"><span class="swap-rank">LIVE</span><span class="swap-title">' + esc(a.opLabel + ' (' + a.done + '/' + a.total + ')') +
        '<small style="display:block;opacity:0.8">' + esc(a.itemLabel || '') + ' · ' + esc(formatElapsedMs(now() - a.startedAt)) + '</small></span></div></div>';
    }
    for (var i = 0; i < transferHistory.length; i++) {
      var h = transferHistory[i];
      rows += '<div class="swap-row"><div class="swap-row-main"><span class="swap-rank">' + (h.ok ? 'DONE' : 'ERR') + '</span><span class="swap-title">' +
        esc(h.opLabel + ' · ' + formatElapsedMs(h.elapsedMs)) +
        '<small style="display:block;opacity:0.8">' + esc(h.ok ? h.summary : h.error) + '</small></span></div></div>';
    }
    showDialog({
      dialogId: 'transfer-history', icon: '&#8645;', eyebrow: 'TRANSFER MONITOR', title: 'Tasks & Progress',
      body: '<div class="trash-folder-list" style="max-height:48vh">' + (rows || '<p class="dialog-copy">No transfer tasks recorded yet.</p>') + '</div>',
      actions: [
        { label: 'Close', onClick: closeDialog },
        transferHistory.length ? { label: 'Clear Log', onClick: function () { transferHistory = []; activeTransferState = null; renderTransferTile(); closeDialog(); } } : null
      ].filter(Boolean)
    });
  }

  function beginTransferTask(id, opLabel, total, itemLabel) {
    activeTransferState = { id: id, status: 'running', opLabel: opLabel, itemLabel: itemLabel || '', done: 0, total: Math.max(1, total || 1), startedAt: now(), elapsedMs: 0, summary: '', error: '', hidden: false };
    renderTransferTile();
    if (hasNative() && window.NativeNotes.updateTransferNotification) {
      window.NativeNotes.updateTransferNotification(opLabel, itemLabel || '', 0, Math.max(1, total || 1), 0);
    }
  }

  function stepTransferTask(id, itemLabel, done, total) {
    if (!activeTransferState || activeTransferState.id !== id) return;
    activeTransferState.itemLabel = itemLabel || activeTransferState.itemLabel;
    activeTransferState.done = done;
    if (total > 0) activeTransferState.total = total;
    activeTransferState.elapsedMs = Math.max(1, now() - activeTransferState.startedAt);
    renderTransferTile();
    if (hasNative() && window.NativeNotes.updateTransferNotification) {
      window.NativeNotes.updateTransferNotification(activeTransferState.opLabel, activeTransferState.itemLabel, done, activeTransferState.total, activeTransferState.elapsedMs);
    }
  }

  function completeTransferTask(id, ok, opLabel, summary, errorMsg, explicitElapsedMs) {
    var elMs = (typeof explicitElapsedMs === 'number' && explicitElapsedMs > 0)
      ? explicitElapsedMs
      : (activeTransferState && activeTransferState.startedAt ? Math.max(1, now() - activeTransferState.startedAt) : 1);
    var rec = { id: id, status: ok ? 'success' : 'error', ok: !!ok, opLabel: opLabel || 'Task', summary: summary || '', error: errorMsg || '', elapsedMs: elMs, done: activeTransferState ? activeTransferState.total : 1, total: activeTransferState ? activeTransferState.total : 1, hidden: false };
    activeTransferState = rec;
    transferHistory.unshift(rec);
    if (transferHistory.length > 20) transferHistory.length = 20;
    renderTransferTile();
    if (hasNative() && window.NativeNotes.finishTransferNotification) {
      window.NativeNotes.finishTransferNotification(!!ok, rec.opLabel, rec.summary, elMs, rec.error);
    }
    showToast((ok ? ('✓ ' + rec.opLabel + ' done in ' + formatElapsedMs(elMs)) : ('✕ ' + rec.opLabel + ' failed: ' + rec.error)));
  }

  window.onNativeTransferProgress = function (raw) {
    try {
      var p = JSON.parse(raw || '{}');
      if (!activeTransferState || activeTransferState.id !== p.id) {
        activeTransferState = { id: p.id || 'native', status: 'running', opLabel: p.opLabel || 'Working', itemLabel: p.itemLabel || '', done: p.done || 0, total: Math.max(1, p.total || 1), startedAt: now() - (p.elapsedMs || 0), elapsedMs: p.elapsedMs || 0, hidden: false };
      } else {
        activeTransferState.itemLabel = p.itemLabel || '';
        activeTransferState.done = p.done || 0;
        activeTransferState.total = Math.max(1, p.total || 1);
        activeTransferState.elapsedMs = p.elapsedMs || 0;
      }
      renderTransferTile();
    } catch (e) { }
  };

  window.onNativeTransferDone = function (raw) {
    try {
      var d = JSON.parse(raw || '{}'), meta = pendingNativeTransferMeta[d.id] || {};
      delete pendingNativeTransferMeta[d.id];
      if (!d.ok && d.needPassword && meta.archives) {
        activeTransferState = null; renderTransferTile();
        showDialog({
          icon: '&#128274;', eyebrow: 'ENCRYPTED ARCHIVE', title: (meta.archives[0] && meta.archives[0].name) || 'Password Required',
          body: '<input class="dialog-input" id="unarchPwInp" type="password" placeholder="Enter archive password" autocomplete="off">',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Extract', onClick: function () {
            var pw = ($('#unarchPwInp').value || ''); closeDialog();
            extractArchivesAt(meta.archives, meta.targetCtx, pw, meta.doneCb);
          } }]
        });
        return;
      }
      activeTransferState = {
        id: d.id || 'native', status: d.ok ? 'success' : 'error', ok: !!d.ok,
        opLabel: d.opLabel || 'Task', summary: d.summary || '', error: d.error || '',
        elapsedMs: d.elapsedMs || 1, done: 1, total: 1, hidden: false
      };
      transferHistory.unshift(activeTransferState);
      if (transferHistory.length > 20) transferHistory.length = 20;
      renderTransferTile();
      if (d.ok && d.destMode === 'app' && Array.isArray(d.batches)) {
        var ctxA = meta.targetCtx || captureCurrentLocationContext(), added = 0;
        for (var bi = 0; bi < d.batches.length; bi++) {
          added += ingestExtractedEntriesIntoWorkspace(d.batches[bi].entries || [], d.batches[bi].archiveName || 'Archive', ctxA);
        }
        if (meta.taskId && added > 0) removeClipboardTask(meta.taskId);
        clearSelection();
        persist('✓ Extracted ' + added + ' file(s) in ' + formatElapsedMs(d.elapsedMs));
        if (meta.doneCb) meta.doneCb(added);
        return;
      }
      if (d.ok && d.destMode === 'device') {
        if (meta.taskId) removeClipboardTask(meta.taskId);
        clearSelection();
        persist('✓ Extracted ' + (d.extractedCount || 0) + ' file(s) in ' + formatElapsedMs(d.elapsedMs));
        if (meta.doneCb) meta.doneCb(d.extractedCount || 0);
        return;
      }
      if (d.isMove !== undefined) {
        if (d.ok && d.isMove && meta.fmPaths) {
          for (var mi = 0; mi < meta.fmPaths.length; mi++) delete (state.fmMeta || {})[fmMetaKey(meta.fmPaths[mi], !!meta.fmPriv)];
        }
        if (d.ok && meta.taskId) removeClipboardTask(meta.taskId);
        persist(d.ok ? ('✓ ' + (d.summary || 'Completed') + ' (' + formatElapsedMs(d.elapsedMs) + ')') : ('✕ ' + (d.error || 'Error')));
        if (meta.doneCb) meta.doneCb(d.count || 0);
        return;
      }
      showToast(d.ok ? ('✓ ' + d.opLabel + ' done in ' + formatElapsedMs(d.elapsedMs)) : ('✕ ' + d.opLabel + ' failed: ' + (d.error || 'Error')));
    } catch (e) { }
  };

  function pasteTaskAtCurrentLocation(task, doneCb) {
    if (!task) return;
    var loc = captureCurrentLocationContext();
    if (task.op === 'unarchive') {
      extractArchivesAt(gatherArchivesFromTask(task), loc, '', function (cnt) {
        if (cnt > 0) removeClipboardTask(task.id);
        if (doneCb) doneCb(cnt);
      }, task.id);
      return;
    }
    if (view === 'more') { showToast('Switch to a section, folder, or Files + to paste.'); return; }
    var isMove = (task.op === 'move'), opLabel = isMove ? 'Moving' : 'Copying';

    if (loc.view === 'filemanager') {
      if (!loc.fmCurrentPath) { showToast('Open a storage folder first.'); return; }
      if (task.sourceKind === 'fm' && hasNative() && window.NativeNotes.copyOrMoveDeviceBatchAsync) {
        var tid = 'tr_' + uid();
        pendingNativeTransferMeta[tid] = { taskId: task.id, fmPaths: (task.fmPaths || []).slice(), fmPriv: !!task.fmPriv, doneCb: doneCb };
        beginTransferTask(tid, opLabel, (task.fmPaths || []).length, task.label);
        window.NativeNotes.copyOrMoveDeviceBatchAsync(JSON.stringify(task.fmPaths || []), loc.fmCurrentPath, !!isMove, tid);
        return;
      }
      var trId = 'tr_' + uid(), pasted = 0, ws = resolveLiveTaskSel(task);
      var tot = task.sourceKind === 'fm' ? (task.fmPaths || []).length : (ws.notes.length + ws.folders.length + ws.files.length + ws.sfiles.length);
      beginTransferTask(trId, opLabel, Math.max(1, tot), task.label);
      try {
        if (task.sourceKind === 'fm') {
          if (hasNative() && window.NativeNotes.copyOrMoveDeviceEntry) {
            for (var i = 0; i < (task.fmPaths || []).length; i++) {
              stepTransferTask(trId, String(task.fmPaths[i]).split('/').pop(), i, tot);
              var r = JSON.parse(window.NativeNotes.copyOrMoveDeviceEntry(task.fmPaths[i], loc.fmCurrentPath, isMove) || '{}');
              if (r && r.ok) {
                pasted++;
                if (isMove && state.fmMeta) delete state.fmMeta[fmMetaKey(task.fmPaths[i], !!task.fmPriv)];
              }
            }
          }
        } else {
          var stepIdx = 0;
          for (var n = 0; n < ws.notes.length; n++) {
            var nt = ws.notes[n], fn = ((nt.title || 'Note').replace(/[\\/:*?"<>|]+/g, '_').trim() || 'Note') + '.txt';
            stepTransferTask(trId, fn, stepIdx++, tot);
            if (hasNative() && window.NativeNotes.createDeviceTextFile) {
              var tr = JSON.parse(window.NativeNotes.createDeviceTextFile(loc.fmCurrentPath, fn, plainText(nt.content) || nt.description || '') || '{}');
              if (tr && tr.ok) { pasted++; if (isMove) trashItemCleanly(nt, 'note', true); }
            }
          }
          var fSeen = {};
          for (var fi = 0; fi < ws.folders.length; fi++) {
            stepTransferTask(trId, ws.folders[fi].name || 'Folder', stepIdx++, tot);
            pasted += exportWorkspaceFolderToDeviceDir(ws.folders[fi], loc.fmCurrentPath, isMove, fSeen);
          }
          for (var a = 0; a < ws.files.length; a++) {
            var pr = ws.files[a];
            stepTransferTask(trId, pr.file.name || 'file', stepIdx++, tot);
            if (hasNative() && window.NativeNotes.importAttachmentIntoDeviceDir) {
              var ir = JSON.parse(window.NativeNotes.importAttachmentIntoDeviceDir(loc.fmCurrentPath, pr.file.path, pr.file.name || 'file') || '{}');
              if (ir && ir.ok) {
                pasted++;
                if (isMove) {
                  var ob = getItemBucket(pr.file, 'file', pr.folder), on = pr.file.assignedNumber;
                  pr.folder.attachments = (pr.folder.attachments || []).filter(function (x) { return x.id !== pr.file.id; });
                  shiftBucketAfterRemove(ob, on); pr.folder.updatedAt = now();
                }
              }
            }
          }
          for (var s = 0; s < ws.sfiles.length; s++) {
            var sf = ws.sfiles[s];
            stepTransferTask(trId, sf.name || 'file', stepIdx++, tot);
            if (hasNative() && window.NativeNotes.importAttachmentIntoDeviceDir) {
              var sr = JSON.parse(window.NativeNotes.importAttachmentIntoDeviceDir(loc.fmCurrentPath, sf.path, sf.name || 'file') || '{}');
              if (sr && sr.ok) { pasted++; if (isMove) trashItemCleanly(sf, 'sfile', true); }
            }
          }
        }
        if (pasted > 0) removeClipboardTask(task.id);
        completeTransferTask(trId, pasted > 0, isMove ? 'Move' : 'Copy', pasted + ' item(s) → ' + loc.shortLabel, pasted ? '' : 'No items transferred');
        persist();
      } catch (err1) {
        completeTransferTask(trId, false, isMove ? 'Move' : 'Copy', '', (err1 && err1.message) || 'Transfer error');
      }
      if (doneCb) doneCb(pasted);
      return;
    }

    var targetPriv = !!loc.isPrivate, targetId = loc.folderId || null, effSec = loc.sectionKey || 'notes', targetSubId = loc.subSectionId;
    var okCnt = 0, wsTrId = 'tr_' + uid();
    if (task.sourceKind === 'fm') {
      var fmTotal = (task.fmPaths || []).length;
      beginTransferTask(wsTrId, opLabel, Math.max(1, fmTotal), task.label);
      try {
        for (var p = 0; p < fmTotal; p++) {
          stepTransferTask(wsTrId, String(task.fmPaths[p]).split('/').pop(), p, fmTotal);
          okCnt += importDeviceEntryToWorkspace(task.fmPaths[p], isMove, targetId, targetPriv, effSec, targetSubId);
        }
        if (okCnt > 0) removeClipboardTask(task.id);
        completeTransferTask(wsTrId, okCnt > 0, isMove ? 'Move' : 'Copy', okCnt + ' item(s) → ' + loc.shortLabel, okCnt ? '' : 'Import failed');
        persist();
      } catch (err2) {
        completeTransferTask(wsTrId, false, isMove ? 'Move' : 'Copy', '', (err2 && err2.message) || 'Import error');
      }
    } else {
      var ws2 = resolveLiveTaskSel(task);
      okCnt = ws2.notes.length + ws2.folders.length + ws2.files.length + ws2.sfiles.length;
      beginTransferTask(wsTrId, opLabel, Math.max(1, okCnt), task.label);
      try {
        if (okCnt > 0) {
          stepTransferTask(wsTrId, task.label, Math.max(1, okCnt), Math.max(1, okCnt));
          if (isMove) applyWorkspaceMoveSel(ws2, targetId, targetPriv, effSec, targetSubId);
          else applyWorkspaceCopySel(ws2, targetId, targetPriv, effSec, targetSubId);
          removeClipboardTask(task.id);
        }
        completeTransferTask(wsTrId, okCnt > 0, isMove ? 'Move' : 'Copy', okCnt + ' item(s) → ' + loc.shortLabel, okCnt ? '' : 'No source items available');
        persist();
      } catch (err3) {
        completeTransferTask(wsTrId, false, isMove ? 'Move' : 'Copy', '', (err3 && err3.message) || 'Transfer error');
      }
    }
    if (doneCb) doneCb(okCnt);
  }

  function ingestExtractedEntriesIntoWorkspace(entries, arcName, targetCtx) {
    var priv = !!targetCtx.isPrivate, subId = targetCtx.subSectionId || null, secKey = targetCtx.sectionKey || 'files';
    var rootFld = targetCtx.folderId ? currentFolder(targetCtx.folderId) : null;
    var hasDirs = false;
    for (var i = 0; i < entries.length; i++) if ((entries[i].relPath || '').indexOf('/') >= 0) { hasDirs = true; break; }
    if (!rootFld && hasDirs) {
      var baseTitle = String(arcName || 'Extracted').replace(/\.(zip|7z|tar\.gz|tgz|tar|gz)$/i, '') || 'Extracted';
      var ts0 = now(), rf = {
        id: uid(), name: baseTitle, description: 'Extracted from ' + arcName, category: '', tags: '',
        originSection: secKey, subSectionId: subId, parentId: null, createdAt: ts0, updatedAt: ts0,
        pinned: (secKey === 'pinned'), pinOrder: nextPinOrder(), hidden: (secKey === 'hidden'), archived: (secKey === 'archived'),
        isPrivate: priv, trashedAt: null, attachments: [], assignedNumber: null
      };
      var rfb = getItemBucket(rf, 'folder');
      insertIntoBucketAt(rf, rfb, nextFreeNumberInBucket(rfb));
      state.folders.unshift(rf);
      rootFld = rf;
    }
    var dirCache = {}, count = 0;
    function ensureSubFolder(parts) {
      var curId = rootFld ? rootFld.id : null, acc = '';
      for (var p = 0; p < parts.length; p++) {
        acc += (acc ? '/' : '') + parts[p];
        if (!dirCache[acc]) {
          var tsD = now(), nf = {
            id: uid(), name: parts[p], description: '', category: '', tags: '',
            originSection: secKey, subSectionId: subId, parentId: curId, createdAt: tsD, updatedAt: tsD,
            pinned: false, pinOrder: 999, hidden: (secKey === 'hidden'), archived: (secKey === 'archived'),
            isPrivate: priv, trashedAt: null, attachments: [], assignedNumber: null
          };
          var fb = getItemBucket(nf, 'folder');
          insertIntoBucketAt(nf, fb, nextFreeNumberInBucket(fb));
          state.folders.unshift(nf);
          dirCache[acc] = nf;
        }
        curId = dirCache[acc].id;
      }
      return curId ? currentFolder(curId) : null;
    }
    state.files = state.files || [];
    for (var e = 0; e < entries.length; e++) {
      var ent = entries[e], rel = String(ent.relPath || ent.name || ''), segs = rel.split('/').filter(Boolean);
      var fName = segs.pop() || ent.name || 'file', parentFld = segs.length ? ensureSubFolder(segs) : rootFld;
      var tsE = now();
      if (parentFld) {
        parentFld.attachments = parentFld.attachments || [];
        var att = {
          id: uid(), kind: 'file', path: ent.path, name: fName, mimeType: ent.mimeType || inferMimeFromName(fName),
          description: '', category: '', tags: '', pinned: false, pinnedNotif: false, notifSticky: true, pinOrder: 999,
          isPrivate: !!parentFld.isPrivate, addedAt: tsE, assignedNumber: null
        };
        var ab = getItemBucket(att, 'file', parentFld);
        insertIntoBucketAt(att, ab, nextFreeNumberInBucket(ab));
        parentFld.attachments.push(att); parentFld.updatedAt = tsE;
      } else {
        var sf = {
          id: uid(), kind: 'file', path: ent.path, name: fName, mimeType: ent.mimeType || inferMimeFromName(fName),
          description: '', category: '', tags: '', originSection: secKey, subSectionId: subId,
          createdAt: tsE, updatedAt: tsE, pinned: (secKey === 'pinned'), pinnedNotif: false, notifSticky: true, pinOrder: nextPinOrder(),
          archived: (secKey === 'archived'), hidden: (secKey === 'hidden'), isPrivate: priv, trashedAt: null, assignedNumber: null
        };
        if (targetCtx.activeCat) sf.category = targetCtx.activeCat;
        if (targetCtx.activeTag) sf.tags = targetCtx.activeTag;
        var sb = getItemBucket(sf, 'sfile');
        insertIntoBucketAt(sf, sb, nextFreeNumberInBucket(sb));
        state.files.unshift(sf);
      }
      count++;
    }
    return count;
  }

  function extractArchivesAt(archives, targetCtx, password, doneCb, taskId) {
    if (!archives || !archives.length) { showToast('No extractable archives selected.'); return; }
    if (!hasNative()) { showToast('Native extraction unavailable.'); return; }
    var toDevice = !!(targetCtx && targetCtx.view === 'filemanager' && targetCtx.fmCurrentPath);
    if (window.NativeNotes.extractArchiveAsync) {
      var tid = 'ua_' + uid();
      pendingNativeTransferMeta[tid] = { archives: archives, targetCtx: targetCtx || captureCurrentLocationContext(), doneCb: doneCb, taskId: taskId };
      beginTransferTask(tid, 'Unarchiving', archives.length, archives[0].name || 'Archive');
      window.NativeNotes.extractArchiveAsync(JSON.stringify(archives), toDevice ? 'device' : 'app', toDevice ? targetCtx.fmCurrentPath : '', password || '', tid);
      return;
    }
    var trId = 'ua_' + uid(), totalExtracted = 0, needPwArc = null, lastErr = '';
    beginTransferTask(trId, 'Unarchiving', archives.length, archives[0].name || 'Archive');
    if (toDevice) {
      if (!window.NativeNotes.extractArchiveToDeviceDir) { completeTransferTask(trId, false, 'Unarchive', '', 'Native extractor unavailable'); return; }
      for (var i = 0; i < archives.length; i++) {
        stepTransferTask(trId, archives[i].name || 'Archive', i, archives.length);
        var r = JSON.parse(window.NativeNotes.extractArchiveToDeviceDir(archives[i].sourceType, archives[i].path, archives[i].name, targetCtx.fmCurrentPath, password || '') || '{}');
        if (r && r.ok) totalExtracted += (r.count || 0);
        else { if (r && r.needPassword) { needPwArc = archives[i]; break; } lastErr = (r && r.error) || 'Extraction failed.'; }
      }
      if (needPwArc) {
        activeTransferState = null; renderTransferTile();
        showDialog({
          icon: '&#128274;', eyebrow: 'ENCRYPTED ARCHIVE', title: needPwArc.name || 'Password Required',
          body: '<input class="dialog-input" id="unarchPwInp" type="password" placeholder="Enter archive password" autocomplete="off">',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Extract', onClick: function () {
            var pw = ($('#unarchPwInp').value || ''); closeDialog();
            extractArchivesAt(archives, targetCtx, pw, doneCb, taskId);
          } }]
        });
        return;
      }
      if (taskId && totalExtracted > 0) removeClipboardTask(taskId);
      clearSelection();
      completeTransferTask(trId, totalExtracted > 0, 'Unarchive', totalExtracted + ' file(s) → ' + (targetCtx.shortLabel || 'folder'), lastErr);
      persist();
      if (doneCb) doneCb(totalExtracted);
      return;
    }
    if (!window.NativeNotes.extractArchiveToAppAttachments) { completeTransferTask(trId, false, 'Unarchive', '', 'Native extractor unavailable'); return; }
    for (var j = 0; j < archives.length; j++) {
      stepTransferTask(trId, archives[j].name || 'Archive', j, archives.length);
      var res = JSON.parse(window.NativeNotes.extractArchiveToAppAttachments(archives[j].sourceType, archives[j].path, archives[j].name, password || '') || '{}');
      if (res && res.ok && Array.isArray(res.entries)) {
        totalExtracted += ingestExtractedEntriesIntoWorkspace(res.entries, archives[j].name, targetCtx || captureCurrentLocationContext());
      } else {
        if (res && res.needPassword) { needPwArc = archives[j]; break; }
        lastErr = (res && res.error) || 'Extraction failed.';
      }
    }
    if (needPwArc) {
      activeTransferState = null; renderTransferTile();
      showDialog({
        icon: '&#128274;', eyebrow: 'ENCRYPTED ARCHIVE', title: needPwArc.name || 'Password Required',
        body: '<input class="dialog-input" id="unarchPwInp" type="password" placeholder="Enter archive password" autocomplete="off">',
        actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Extract', onClick: function () {
          var pw = ($('#unarchPwInp').value || ''); closeDialog();
          extractArchivesAt(archives, targetCtx, pw, doneCb, taskId);
        } }]
      });
      return;
    }
    if (taskId && totalExtracted > 0) removeClipboardTask(taskId);
    clearSelection();
    completeTransferTask(trId, totalExtracted > 0, 'Unarchive', totalExtracted + ' file(s) → ' + ((targetCtx && targetCtx.shortLabel) || 'Workspace'), lastErr);
    persist();
    if (doneCb) doneCb(totalExtracted);
  }

  function openClipboardTasksDialog() {
    var loc = captureCurrentLocationContext();
    var rows = '';
    for (var i = 0; i < clipboardTasks.length; i++) {
      var tk = clipboardTasks[i];
      var opTag = tk.op === 'move' ? 'MOVE' : (tk.op === 'unarchive' ? 'UNARCHIVE' : 'COPY');
      var btnLbl = tk.op === 'unarchive' ? 'Unarchive Here' : 'Paste Here';
      rows +=
        '<div class="swap-row" style="gap:6px">' +
          '<div class="swap-row-main" style="min-width:0;flex:1">' +
            '<span class="swap-rank">' + opTag + '</span>' +
            '<span class="swap-title" style="display:block">' + esc(tk.label) + '<small style="display:block;opacity:0.75;font-weight:600">From: ' + esc(tk.srcLabel || 'Workspace') + '</small></span>' +
          '</div>' +
          '<button type="button" class="tax-act-btn" data-task-run="' + esc(tk.id) + '" style="flex:0 0 auto">' + btnLbl + '</button>' +
          '<button type="button" class="tax-act-btn danger" data-task-rm="' + esc(tk.id) + '" style="flex:0 0 auto" aria-label="Remove">&times;</button>' +
        '</div>';
    }
    showDialog({
      dialogId: 'mixplorer-tasks',
      icon: '&#128203;',
      eyebrow: 'CLIPBOARD TASK QUEUE (' + clipboardTasks.length + ')',
      title: 'Tasks List',
      body: '<p class="dialog-copy">Current Target: <b>' + esc(loc.label) + '</b></p>' +
            '<div class="trash-folder-list" style="max-height:44vh">' + (rows || '<p class="dialog-copy">Clipboard task queue is empty.</p>') + '</div>',
      actions: [
        { label: 'Close', onClick: function () { closeDialog(); syncRightFloatOps(); } },
        clipboardTasks.length ? { label: 'Clear All', danger: true, onClick: function () { clipboardTasks = []; closeDialog(); syncRightFloatOps(); showToast('Clipboard cleared.'); } } : null,
        clipboardTasks.length ? { label: 'Paste All Here', onClick: function () {
          closeDialog();
          var list = clipboardTasks.slice();
          for (var j = 0; j < list.length; j++) pasteTaskAtCurrentLocation(list[j]);
        } } : null
      ].filter(Boolean)
    });
    syncRightFloatOps();
    var runs = $$('[data-task-run]');
    for (var r = 0; r < runs.length; r++) runs[r].onclick = function () {
      var id = this.getAttribute('data-task-run');
      for (var k = 0; k < clipboardTasks.length; k++) if (clipboardTasks[k].id === id) { closeDialog(); pasteTaskAtCurrentLocation(clipboardTasks[k]); return; }
    };
    var rms = $$('[data-task-rm]');
    for (var d = 0; d < rms.length; d++) rms[d].onclick = function () {
      removeClipboardTask(this.getAttribute('data-task-rm'));
      if (clipboardTasks.length) openClipboardTasksDialog(); else { closeDialog(); syncRightFloatOps(); }
    };
  }

  function syncRightFloatOps() {
    var host = $('#rightFloatOps');
    if (!host) return;
    var edOpen = !!($('#editorScrim') && !$('#editorScrim').classList.contains('hidden'));
    var searching = document.body.classList.contains('searching');
    if (edOpen || searching) { host.classList.add('hidden'); return; }
    var sc = selectMode ? selectedCount() : 0;
    var hasTasks = clipboardTasks.length > 0;
    if (sc === 0 && !hasTasks) {
      host.innerHTML = '';
      host.classList.add('hidden');
      return;
    }
    var tasksDialogOpen = !!(currentDialogSpec && currentDialogSpec.dialogId === 'mixplorer-tasks' && $('#dialogScrim') && !$('#dialogScrim').classList.contains('hidden'));
    var html = '';
    if (sc > 0) {
      var selArcs = gatherSelectedArchives();
      if (selArcs.length > 0) {
        html += '<button type="button" class="float-op-btn" id="floatExtractToBtn">' + SVG_UNARCH + '<span>Extract To...</span></button>';
        html += '<button type="button" class="float-op-btn" id="floatExtractHereBtn">' + SVG_UNARCH + '<span>Extract Here</span></button>';
      }
      html += '<button type="button" class="float-op-btn" id="floatCopyBtn">' + SVG_COPY + '<span>Copy</span></button>';
      html += '<button type="button" class="float-op-btn" id="floatMoveBtn">' + SVG_MOVE + '<span>Move</span></button>';
    }
    if (hasTasks) {
      var qArcs = gatherClipboardArchives();
      var pasteTasks = clipboardTasks.filter(function (tk) { return tk.op === 'copy' || tk.op === 'move'; });
      if (view !== 'more' && qArcs.length > 0) {
        html += '<button type="button" class="float-op-btn" id="floatUnarchiveBtn">' + SVG_UNARCH + '<span>Unarchive</span></button>';
      }
      if (view !== 'more' && pasteTasks.length > 0) {
        html += '<button type="button" class="float-op-btn" id="floatPasteBtn">' + SVG_PASTE + '<span>Paste' + (pasteTasks.length > 1 ? (' (' + pasteTasks.length + ')') : '') + '</span></button>';
      }
      html += '<button type="button" class="float-op-btn' + (tasksDialogOpen ? ' active' : '') + '" id="floatClipboardBtn">' + SVG_CLIPBOARD + '<span>Clipboard</span><b class="float-badge">' + clipboardTasks.length + '</b></button>';
    }
    host.innerHTML = html;
    host.classList.toggle('hidden', !html);
    if ($('#floatCopyBtn')) $('#floatCopyBtn').onclick = function () { queueSelectionTask('copy'); };
    if ($('#floatMoveBtn')) $('#floatMoveBtn').onclick = function () { queueSelectionTask('move'); };
    if ($('#floatExtractHereBtn')) $('#floatExtractHereBtn').onclick = function () { extractArchivesAt(gatherSelectedArchives(), captureCurrentLocationContext(), ''); };
    if ($('#floatExtractToBtn')) $('#floatExtractToBtn').onclick = function () { queueSelectionTask('unarchive'); };
    if ($('#floatClipboardBtn')) $('#floatClipboardBtn').onclick = openClipboardTasksDialog;
    if ($('#floatPasteBtn')) $('#floatPasteBtn').onclick = function () {
      var pts = clipboardTasks.filter(function (tk) { return tk.op === 'copy' || tk.op === 'move'; });
      if (pts.length) pasteTaskAtCurrentLocation(pts[pts.length - 1]);
    };
    if ($('#floatUnarchiveBtn')) $('#floatUnarchiveBtn').onclick = function () {
      var arcTasks = clipboardTasks.filter(function (tk) { return tk.op === 'unarchive'; });
      if (arcTasks.length) { pasteTaskAtCurrentLocation(arcTasks[arcTasks.length - 1]); return; }
      var qArcs2 = gatherClipboardArchives();
      if (qArcs2.length) extractArchivesAt(qArcs2, captureCurrentLocationContext(), '');
    };
  }

  function openBulkEditSelectedDialog(draft) {
    var sel = gatherSelectedItems(), total = sel.notes.length + sel.folders.length + sel.files.length + sel.sfiles.length;
    if (!total) { showToast('Select items to edit first.'); return; }
    var d = draft || {
      nameMode: 'keep', nameVal: '',
      descMode: 'keep', descVal: '',
      catMode: 'keep', catVal: '',
      tagMode: 'keep', tagVal: '',
      coverAction: 'keep', coverImg: null,
      kindMode: 'keep', pinMode: 'keep', spaceMode: 'keep'
    };
    var priv = isPrivateActive();
    var catSet = computeCategoryOrTagItems('categories').taxonomy || {};
    var tagSet = computeCategoryOrTagItems('tags').taxonomy || {};
    var catOpts = '<option value="">Pick existing category...</option>';
    var ck; for (ck in catSet) if (catSet.hasOwnProperty(ck)) catOpts += '<option value="' + esc(ck) + '">' + esc(ck) + ' (' + catSet[ck] + ')</option>';
    var tagOpts = '<option value="">Pick existing tag...</option>';
    var tk; for (tk in tagSet) if (tagSet.hasOwnProperty(tk)) tagOpts += '<option value="' + esc(tk) + '">#' + esc(tk) + ' (' + tagSet[tk] + ')</option>';
    var covLbl = d.coverAction === 'clear' ? 'Will Remove Covers' : (d.coverImg ? ('New Cover: ' + (d.coverImg.name || 'Image')) : 'Keep Existing Covers');
    var body =
      '<p class="dialog-copy">Batch-update <b>' + total + '</b> selected item(s) (Notes, Articles, Folders &amp; Files). Any field left on Keep stays unchanged.</p>' +
      '<div class="split-org-block">' +
        '<div class="split-org-head"><span>NAME &amp; DESCRIPTION</span><span>' + total + ' SELECTED</span></div>' +
        '<div class="row-2" style="margin-bottom:5px">' +
          '<div><select class="dialog-select" id="beNameMode" style="margin-bottom:0"><option value="keep">Keep Name</option><option value="set">Set Exact Name</option><option value="prefix">Add Prefix</option><option value="suffix">Add Suffix</option></select></div>' +
          '<div><input class="dialog-input" id="beNameVal" maxlength="120" placeholder="Name / prefix / suffix" value="' + esc(d.nameVal) + '" style="margin-bottom:0"></div>' +
        '</div>' +
        '<div class="row-2">' +
          '<div><select class="dialog-select" id="beDescMode" style="margin-bottom:0"><option value="keep">Keep Description</option><option value="set">Set Description</option><option value="clear">Clear Description</option></select></div>' +
          '<div><input class="dialog-input" id="beDescVal" maxlength="160" placeholder="Short description" value="' + esc(d.descVal) + '" style="margin-bottom:0"></div>' +
        '</div>' +
      '</div>' +
      '<div class="split-org-block">' +
        '<div class="split-org-head"><span>CATEGORIES &amp; TAGS</span></div>' +
        '<div class="row-2" style="margin-bottom:5px">' +
          '<div><select class="dialog-select" id="beCatMode" style="margin-bottom:4px"><option value="keep">Keep Category</option><option value="set">Set Category</option><option value="clear">Clear Category</option></select>' +
          '<select class="dialog-select" id="beCatPick" style="margin-bottom:0">' + catOpts + '</select></div>' +
          '<div><label class="dialog-label" style="margin-top:0">Category Value</label>' +
          '<input class="dialog-input" id="beCatVal" maxlength="32" placeholder="Category" value="' + esc(d.catVal) + '" style="margin-bottom:0"></div>' +
        '</div>' +
        '<div class="row-2">' +
          '<div><select class="dialog-select" id="beTagMode" style="margin-bottom:4px"><option value="keep">Keep Tags</option><option value="set">Replace Tags</option><option value="append">Append Tags</option><option value="clear">Clear Tags</option></select>' +
          '<select class="dialog-select" id="beTagPick" style="margin-bottom:0">' + tagOpts + '</select></div>' +
          '<div><label class="dialog-label" style="margin-top:0">Tags (comma separated)</label>' +
          '<input class="dialog-input" id="beTagVal" maxlength="120" placeholder="tag1, tag2" value="' + esc(d.tagVal) + '" style="margin-bottom:0"></div>' +
        '</div>' +
      '</div>' +
      '<div class="split-org-block">' +
        '<div class="split-org-head"><span>COVER IMAGE &amp; ATTRIBUTES</span><span>' + esc(covLbl) + '</span></div>' +
        '<div class="cover-inline-row" style="margin-bottom:5px">' +
          (d.coverImg && d.coverAction === 'set' ? '<img class="dialog-cover-preview" src="' + esc(attachmentUrl(d.coverImg)) + '" alt="">' : '') +
          '<div class="five-action-dock">' +
            '<button type="button" class="act5-btn" id="bePickCover">' + SVG_COVER + '<span>' + (d.coverImg ? 'Change Cover' : 'Set Cover') + '</span></button>' +
            '<button type="button" class="act5-btn" id="beClearCover">' + SVG_DEL + '<span>Remove Cover</span></button>' +
          '</div>' +
        '</div>' +
        '<div class="row-3">' +
          '<div><label class="dialog-label" style="margin-top:0">Type</label><select class="dialog-select" id="beKindMode" style="margin-bottom:0"><option value="keep">Keep Type</option><option value="note">To Note</option><option value="article">To Article</option></select></div>' +
          '<div><label class="dialog-label" style="margin-top:0">Pin State</label><select class="dialog-select" id="bePinMode" style="margin-bottom:0"><option value="keep">Keep Pin</option><option value="section">Pin Section</option><option value="notif">Pin Notif</option><option value="both">Pin Both</option><option value="unpin">Unpin All</option></select></div>' +
          '<div><label class="dialog-label" style="margin-top:0">Space</label><select class="dialog-select" id="beSpaceMode" style="margin-bottom:0"><option value="keep">Keep Space</option><option value="standard">Standard</option><option value="private">Private</option></select></div>' +
        '</div>' +
      '</div>';

    showDialog({
      dialogId: 'bulk-edit-selected',
      reopen: function () { openBulkEditSelectedDialog(d); },
      icon: '&#9998;', eyebrow: 'BATCH EDITOR', title: 'Edit ' + total + ' Selected Items', wide: true, body: body,
      actions: [
        { label: 'Cancel', onClick: function () { pendingBulkEditDraft = null; closeDialog(); } },
        { label: 'Apply Changes', primary: true, onClick: applyBulkEdit }
      ]
    });
    $('#beNameMode').value = d.nameMode; $('#beDescMode').value = d.descMode;
    $('#beCatMode').value = d.catMode; $('#beTagMode').value = d.tagMode;
    $('#beKindMode').value = d.kindMode; $('#bePinMode').value = d.pinMode; $('#beSpaceMode').value = d.spaceMode;
    function syncDraftFromDom() {
      d.nameMode = $('#beNameMode').value; d.nameVal = $('#beNameVal').value;
      d.descMode = $('#beDescMode').value; d.descVal = $('#beDescVal').value;
      d.catMode = $('#beCatMode').value; d.catVal = $('#beCatVal').value;
      d.tagMode = $('#beTagMode').value; d.tagVal = $('#beTagVal').value;
      d.kindMode = $('#beKindMode').value; d.pinMode = $('#bePinMode').value; d.spaceMode = $('#beSpaceMode').value;
    }
    $('#beCatPick').onchange = function () {
      if (this.value) { $('#beCatVal').value = this.value; $('#beCatMode').value = 'set'; }
    };
    $('#beTagPick').onchange = function () {
      if (!this.value) return;
      var curT = $('#beTagVal').value.trim();
      $('#beTagVal').value = curT ? (curT + ', ' + this.value) : this.value;
      if ($('#beTagMode').value === 'keep') $('#beTagMode').value = 'append';
    };
    $('#bePickCover').onclick = function () {
      syncDraftFromDom();
      pendingBulkEditDraft = d;
      pendingAttachmentKind = 'bulk-cover';
      if (hasNative()) window.NativeNotes.chooseAttachment('bulk-cover');
    };
    $('#beClearCover').onclick = function () {
      syncDraftFromDom(); d.coverAction = 'clear'; d.coverImg = null; openBulkEditSelectedDialog(d);
    };

    function applyBulkEdit() {
      syncDraftFromDom();
      function newTitleVal(oldName) {
        var cur = String(oldName || '');
        if (d.nameMode === 'set' && d.nameVal.trim()) return d.nameVal.trim();
        if (d.nameMode === 'prefix' && d.nameVal) return d.nameVal + cur;
        if (d.nameMode === 'suffix' && d.nameVal) return cur + d.nameVal;
        return cur;
      }
      function mergedTags(oldTags) {
        if (d.tagMode === 'clear') return '';
        if (d.tagMode === 'set') return d.tagVal.trim();
        if (d.tagMode === 'append' && d.tagVal.trim()) {
          var seen = {}, out = [], both = (String(oldTags || '') + ',' + d.tagVal).split(',');
          for (var ti = 0; ti < both.length; ti++) {
            var tv = both[ti].trim();
            if (tv && !seen[tv.toLowerCase()]) { seen[tv.toLowerCase()] = true; out.push(tv); }
          }
          return out.join(', ');
        }
        return oldTags || '';
      }
      function applyPinFields(obj, canNotif) {
        if (d.pinMode === 'section') { if (!obj.pinned) obj.pinOrder = nextPinOrder(); obj.pinned = true; obj.pinnedNotif = false; }
        else if (d.pinMode === 'notif' && canNotif) { obj.pinned = false; obj.pinnedNotif = true; obj.notifSticky = true; }
        else if (d.pinMode === 'both') { if (!obj.pinned) obj.pinOrder = nextPinOrder(); obj.pinned = true; if (canNotif) { obj.pinnedNotif = true; obj.notifSticky = true; } }
        else if (d.pinMode === 'unpin') { obj.pinned = false; obj.pinnedNotif = false; }
      }
      if (d.pinMode === 'notif' || d.pinMode === 'both') {
        if (hasNative() && window.NativeNotes.requestNotificationPermission) window.NativeNotes.requestNotificationPermission();
      }
      var ts = now(), k;
      for (k = 0; k < sel.notes.length; k++) {
        var nn = sel.notes[k], oldNb = getItemBucket(nn, 'note'), oldNn = nn.assignedNumber;
        nn.title = newTitleVal(nn.title);
        if (d.descMode === 'set') nn.description = d.descVal.trim(); else if (d.descMode === 'clear') nn.description = '';
        if (d.catMode === 'set') nn.category = d.catVal.trim(); else if (d.catMode === 'clear') nn.category = '';
        nn.tags = mergedTags(nn.tags);
        if (d.coverAction === 'set' && d.coverImg) { nn.featureImage = clone(d.coverImg); nn.featureAuto = false; nn.noAutoCover = false; }
        else if (d.coverAction === 'clear') { nn.featureImage = null; nn.featureAuto = false; nn.noAutoCover = true; }
        if (d.kindMode === 'note' || d.kindMode === 'article') { nn.kind = d.kindMode; nn.isDraft = false; }
        if (d.spaceMode === 'standard' || d.spaceMode === 'private') { nn.isPrivate = (d.spaceMode === 'private'); if (nn.isPrivate) nn.pinnedNotif = false; }
        applyPinFields(nn, !nn.isPrivate);
        nn.updatedAt = ts;
        var newNb = getItemBucket(nn, 'note');
        if (oldNb !== newNb) { shiftBucketAfterRemove(oldNb, oldNn); insertIntoBucketAt(nn, newNb, nextFreeNumberInBucket(newNb)); }
      }
      for (k = 0; k < sel.folders.length; k++) {
        var fl = sel.folders[k];
        fl.name = newTitleVal(fl.name);
        if (d.descMode === 'set') fl.description = d.descVal.trim(); else if (d.descMode === 'clear') fl.description = '';
        if (d.catMode === 'set') fl.category = d.catVal.trim(); else if (d.catMode === 'clear') fl.category = '';
        fl.tags = mergedTags(fl.tags);
        if (d.coverAction === 'set' && d.coverImg) fl.cover = clone(d.coverImg);
        else if (d.coverAction === 'clear') fl.cover = null;
        if (d.spaceMode === 'standard' || d.spaceMode === 'private') moveFolderPrivacy(fl, d.spaceMode === 'private');
        applyPinFields(fl, !fl.isPrivate);
        fl.updatedAt = ts;
      }
      for (k = 0; k < sel.files.length; k++) {
        var pair = sel.files[k], ff = pair.file;
        ff.name = newTitleVal(ff.name);
        if (d.descMode === 'set') ff.description = d.descVal.trim(); else if (d.descMode === 'clear') ff.description = '';
        if (d.catMode === 'set') ff.category = d.catVal.trim(); else if (d.catMode === 'clear') ff.category = '';
        ff.tags = mergedTags(ff.tags);
        if (d.spaceMode === 'standard' || d.spaceMode === 'private') { ff.isPrivate = (d.spaceMode === 'private'); if (ff.isPrivate) ff.pinnedNotif = false; }
        applyPinFields(ff, !ff.isPrivate);
        pair.folder.updatedAt = ts;
      }
      for (k = 0; k < sel.sfiles.length; k++) {
        var sf = sel.sfiles[k], oldSb = getItemBucket(sf, 'sfile'), oldSn = sf.assignedNumber;
        sf.name = newTitleVal(sf.name);
        if (d.descMode === 'set') sf.description = d.descVal.trim(); else if (d.descMode === 'clear') sf.description = '';
        if (d.catMode === 'set') sf.category = d.catVal.trim(); else if (d.catMode === 'clear') sf.category = '';
        sf.tags = mergedTags(sf.tags);
        if (d.spaceMode === 'standard' || d.spaceMode === 'private') { sf.isPrivate = (d.spaceMode === 'private'); if (sf.isPrivate) sf.pinnedNotif = false; }
        applyPinFields(sf, !sf.isPrivate);
        sf.updatedAt = ts;
        var newSb = getItemBucket(sf, 'sfile');
        if (oldSb !== newSb) { shiftBucketAfterRemove(oldSb, oldSn); insertIntoBucketAt(sf, newSb, nextFreeNumberInBucket(newSb)); }
      }
      pendingBulkEditDraft = null;
      clearSelection(); closeDialog(); persist('Updated ' + total + ' item(s).');
    }
  }

  function moveFolderPrivacy(folder, toPrivate) {
    var oldFb = getItemBucket(folder, 'folder'), oldFn = folder.assignedNumber;
    folder.isPrivate = toPrivate; folder.updatedAt = now();
    shiftBucketAfterRemove(oldFb, oldFn);
    var newFb = getItemBucket(folder, 'folder');
    insertIntoBucketAt(folder, newFb, nextFreeNumberInBucket(newFb));
    var atts = folder.attachments || [];
    for (var i = 0; i < atts.length; i++) atts[i].isPrivate = toPrivate;
    for (var j = 0; j < state.notes.length; j++) {
      if (state.notes[j].folderId === folder.id) {
        var n = state.notes[j], oldNb = getItemBucket(n, 'note'), oldNn = n.assignedNumber;
        n.isPrivate = toPrivate; if (toPrivate) n.pinnedNotif = false; n.updatedAt = now();
        shiftBucketAfterRemove(oldNb, oldNn);
        var newNb = getItemBucket(n, 'note');
        insertIntoBucketAt(n, newNb, nextFreeNumberInBucket(newNb));
      }
    }
    for (var cf = 0; cf < state.folders.length; cf++) {
      if (state.folders[cf].parentId === folder.id && state.folders[cf].id !== folder.id) {
        moveFolderPrivacy(state.folders[cf], toPrivate);
      }
    }
  }

  function bulkTogglePrivate() {
    var sel = gatherSelectedItems();
    if (!sel.notes.length && !sel.folders.length && !sel.files.length && !sel.sfiles.length) { showToast('Nothing selected.'); return; }
    var toPrivate = !isPrivateActive();
    for (var i = 0; i < sel.notes.length; i++) {
      var n = sel.notes[i], oldB = getItemBucket(n, 'note'), oldN = n.assignedNumber;
      n.isPrivate = toPrivate; if (toPrivate) n.pinnedNotif = false; n.updatedAt = now();
      shiftBucketAfterRemove(oldB, oldN);
      var nb = getItemBucket(n, 'note');
      insertIntoBucketAt(n, nb, nextFreeNumberInBucket(nb));
    }
    for (var j = 0; j < sel.files.length; j++) { sel.files[j].file.isPrivate = toPrivate; sel.files[j].folder.updatedAt = now(); }
    for (var s = 0; s < sel.sfiles.length; s++) {
      var sfl = sel.sfiles[s], oSb = getItemBucket(sfl, 'sfile'), oSn = sfl.assignedNumber;
      sfl.isPrivate = toPrivate; if (toPrivate) sfl.pinnedNotif = false; sfl.updatedAt = now();
      shiftBucketAfterRemove(oSb, oSn);
      var nSb = getItemBucket(sfl, 'sfile');
      insertIntoBucketAt(sfl, nSb, nextFreeNumberInBucket(nSb));
    }
    for (var k = 0; k < sel.folders.length; k++) moveFolderPrivacy(sel.folders[k], toPrivate);
    clearSelection(); closeDialog(); persist(toPrivate ? 'Moved to Private Space.' : 'Moved to Standard Space.');
  }

  function sectionDisplayName() {
    var fMap = { all: t('all'), drafts: t('drafts'), hidden: t('hidden'), archived: t('archived'), trash: t('trash') };
    var prefix = isPrivateActive() ? (t('priv') + ' ') : '';
    if (view === 'categories') return prefix + t('cats');
    if (view === 'tags') return prefix + t('tagsSec');
    if (view === 'files') return prefix + t('files');
    if (view === 'pinned') return prefix + t('pinned');
    if (view === 'folders') return prefix + fMap[folderFilter] + ' ' + t('folders');
    if (view === 'articles') return prefix + fMap[filter] + ' ' + t('articles');
    return prefix + fMap[filter] + ' ' + t('notes');
  }

  function deleteItemsByKeys(keys, permanent) {
    for (var i = 0; i < keys.length; i++) {
      var parts = keys[i].split(':');
      if (parts[0] === 'note') {
        for (var j = 0; j < state.notes.length; j++) if (state.notes[j].id === parts[1]) { trashItemCleanly(state.notes[j], 'note', permanent); break; }
      } else if (parts[0] === 'folder') {
        for (var k = 0; k < state.folders.length; k++) if (state.folders[k].id === parts[1]) { trashItemCleanly(state.folders[k], 'folder', permanent); break; }
      } else if (parts[0] === 'sfile') {
        var sfs = state.files || [];
        for (var s = 0; s < sfs.length; s++) if (sfs[s].id === parts[1]) { trashItemCleanly(sfs[s], 'sfile', permanent); break; }
      } else if (parts[0] === 'file') {
        var f = currentFolder(parts[1]);
        if (f && f.attachments) {
          var flObj = null;
          for (var a = 0; a < f.attachments.length; a++) if (f.attachments[a].id === parts[2]) { flObj = f.attachments[a]; break; }
          var bkt = flObj ? getItemBucket(flObj, 'file', f) : null, oldNum = flObj ? flObj.assignedNumber : null;
          f.attachments = f.attachments.filter(function (x) { return x.id !== parts[2]; });
          if (bkt) shiftBucketAfterRemove(bkt, oldNum);
          f.updatedAt = now();
        }
      }
    }
  }

  function openContextualDeleteDialog() {
    if (view === 'filemanager') {
      var fp = fmSelectedPaths();
      if (!fp.length) { showToast('Select at least 1 file or folder to delete.'); return; }
      showDialog({
        dialogId: 'fm-del-ctx', icon: '&#9003;', eyebrow: 'FILES + DELETE', title: 'Delete ' + fp.length + ' item(s)?',
        body: '<p class="dialog-copy">This permanently deletes ' + fp.length + ' selected item(s) from device storage.</p>',
        actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Delete Permanently', danger: true, onClick: function () {
          var okC = 0;
          if (hasNative() && window.NativeNotes.deleteDeviceEntry) {
            for (var i = 0; i < fp.length; i++) {
              try { if (JSON.parse(window.NativeNotes.deleteDeviceEntry(fp[i]) || '{}').ok) okC++; } catch (e) { }
            }
          }
          clearSelection(); closeDialog(); render(); showToast('Deleted ' + okC + ' item(s).');
        } }]
      });
      return;
    }
    var selCount = selectedCount(), secKeys = getCurrentSectionKeys(), secLabel = sectionDisplayName(), inTrash = activeFilterKey() === 'trash';
    var body =
      '<div class="action-hub-grid">' +
        (selCount ? '<button class="action-hub-btn danger" id="delSelAct">' + SVG_DEL + '<span>' + (inTrash ? 'Delete Forever' : 'Delete Selected') + ' (' + selCount + ')</span></button>' : '') +
        (secKeys.length ? '<button class="action-hub-btn danger" id="delSecAct">' + SVG_DEL + '<span>' + (inTrash ? 'Empty ' : 'Clear ') + esc(secLabel) + ' (' + secKeys.length + ')</span></button>' : '') +
        '<button class="action-hub-btn danger full-span" id="delAllAppAct">' + SVG_LOCK + '<span>Delete Everything (App PIN / Password)</span></button>' +
      '</div>';
    showDialog({
      dialogId: 'del-ctx',
      reopen: openContextualDeleteDialog,
      icon: '&#9003;', eyebrow: 'DELETE OPTIONS', title: 'Delete Items', body: body, actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
    if ($('#delSelAct')) $('#delSelAct').onclick = function () {
      var keys = []; for (var k in selectedKeys) if (selectedKeys.hasOwnProperty(k) && selectedKeys[k]) keys.push(k);
      deleteItemsByKeys(keys, inTrash); clearSelection(); closeDialog(); persist(inTrash ? 'Deleted permanently.' : 'Moved to trash.');
    };
    if ($('#delSecAct')) $('#delSecAct').onclick = function () {
      showDialog({
        icon: '&#9003;', eyebrow: 'CONFIRM SECTION DELETE', title: inTrash ? ('Empty ' + secLabel + '?') : ('Delete all in ' + secLabel + '?'),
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
      openSecretSetup('app', 'pin'); return;
    }
    promptUnlock('app', 'Delete Everything?', 'Verify PIN or Password to wipe the entire app.', true, function () {
      state.notes = []; state.folders = [];
      wholePrivate = false; resetAllSectionPrivate();
      if (hasNative() && window.NativeNotes.wipeAllAppData) window.NativeNotes.wipeAllAppData();
      clearSelection(); persist('Everything deleted.');
    });
  }

  function gatherScopeItems(scope) {
    var priv = isPrivateActive();
    if (scope === 'all' || !scope) {
      return { notes: state.notes.slice(), folders: state.folders.slice(), files: [], sfiles: (state.files || []).slice(), subsections: (state.subsections || []).slice() };
    }
    if (scope === 'current') {
      scope = currentExportScopeFromView();
    }
    var outNotes = [], outFolders = [], outFiles = [], outSfiles = [];
    if (scope === 'folders') {
      for (var fi = 0; fi < state.folders.length; fi++) {
        var f = state.folders[fi];
        if (!!f.isPrivate === priv && !f.trashedAt && !f.archived && !f.hidden) {
          outFolders.push(f);
          for (var n1 = 0; n1 < state.notes.length; n1++) if (state.notes[n1].folderId === f.id && !state.notes[n1].trashedAt) outNotes.push(state.notes[n1]);
        }
      }
      return { notes: outNotes, folders: outFolders, files: outFiles, sfiles: outSfiles, subsections: [] };
    }
    if (scope === 'files') {
      var fls = computeFilesItemsForSpace(priv, 'all');
      for (var i = 0; i < fls.length; i++) {
        if (fls[i].kind === 'sfile') outSfiles.push(fls[i].sfile);
        else if (fls[i].kind === 'file') outFiles.push({ folder: fls[i].folder, file: fls[i].file });
        else if (fls[i].kind === 'nasset' && fls[i].note) {
          var seenN = false;
          for (var sn = 0; sn < outNotes.length; sn++) if (outNotes[sn].id === fls[i].note.id) { seenN = true; break; }
          if (!seenN) outNotes.push(fls[i].note);
        }
      }
      return { notes: outNotes, folders: outFolders, files: outFiles, sfiles: outSfiles, subsections: [] };
    }
    if (scope === 'pinned') {
      var pIt = computePinnedSectionItems();
      for (var pi = 0; pi < pIt.length; pi++) {
        if (pIt[pi].kind === 'note') outNotes.push(pIt[pi].note);
        else if (pIt[pi].kind === 'folder') outFolders.push(pIt[pi].folder);
        else if (pIt[pi].kind === 'file') outFiles.push({ folder: pIt[pi].folder, file: pIt[pi].file });
        else if (pIt[pi].kind === 'sfile') outSfiles.push(pIt[pi].sfile);
      }
      return { notes: outNotes, folders: outFolders, files: outFiles, sfiles: outSfiles, subsections: [] };
    }
    if (scope === 'categories' || scope === 'tags') {
      var tIt = computeCategoryOrTagItems(scope).items;
      for (var ti = 0; ti < tIt.length; ti++) {
        if (tIt[ti].kind === 'note') outNotes.push(tIt[ti].note);
        else if (tIt[ti].kind === 'folder') outFolders.push(tIt[ti].folder);
        else if (tIt[ti].kind === 'file') outFiles.push({ folder: tIt[ti].folder, file: tIt[ti].file });
        else if (tIt[ti].kind === 'sfile') outSfiles.push(tIt[ti].sfile);
      }
      return { notes: outNotes, folders: outFolders, files: outFiles, sfiles: outSfiles, subsections: [] };
    }
    for (var ni = 0; ni < state.notes.length; ni++) {
      var n = state.notes[ni];
      if (!!n.isPrivate !== priv) continue;
      if (scope === 'trash') { if (!n.trashedAt) continue; }
      else {
        if (n.trashedAt) continue;
        if (scope === 'archived' && !n.archived) continue;
        else if (scope === 'hidden' && (!n.hidden || n.archived)) continue;
        else if (scope === 'drafts' && (!n.isDraft || n.hidden || n.archived)) continue;
        else if (scope === 'articles' && (n.kind !== 'article' || n.isDraft || n.hidden || n.archived)) continue;
        else if (scope === 'notes' && (n.kind === 'article' || n.isDraft || n.hidden || n.archived)) continue;
      }
      outNotes.push(n);
    }
    var sfs = state.files || [];
    for (var s = 0; s < sfs.length; s++) {
      var sf = sfs[s];
      if (!!sf.isPrivate !== priv) continue;
      if (scope === 'trash') { if (!sf.trashedAt) continue; }
      else if (sf.trashedAt) continue;
      if ((sf.originSection || 'files') === scope || (scope === 'hidden' && sf.hidden) || (scope === 'archived' && sf.archived)) outSfiles.push(sf);
    }
    if (scope === 'hidden' || scope === 'archived' || scope === 'trash' || scope === 'notes' || scope === 'articles') {
      for (var fj = 0; fj < state.folders.length; fj++) {
        var fd = state.folders[fj];
        if (!!fd.isPrivate !== priv) continue;
        if (scope === 'trash' && !fd.trashedAt) continue;
        if (scope === 'archived' && (fd.trashedAt || !fd.archived)) continue;
        if (scope === 'hidden' && (fd.trashedAt || fd.archived || !fd.hidden)) continue;
        if ((scope === 'notes' || scope === 'articles') && (fd.trashedAt || fd.archived || fd.hidden || fd.originSection !== scope)) continue;
        outFolders.push(fd);
      }
    }
    return { notes: outNotes, folders: outFolders, files: outFiles, sfiles: outSfiles, subsections: [] };
  }

  function buildCountsTitlesText(useSelected) {
    var priv = isPrivateActive(), lines = [];
    if (useSelected) {
      var sel = gatherSelectedItems();
      var sfCount = (sel.sfiles || []).length;
      lines.push('Selected Count: ' + (sel.notes.length + sel.folders.length + sel.files.length + sfCount));
      lines.push('---');
      for (var i = 0; i < sel.notes.length; i++) lines.push('#' + (sel.notes[i].assignedNumber || '-') + ' · ' + (sel.notes[i].title || 'Untitled'));
      for (var j = 0; j < sel.folders.length; j++) lines.push('#' + (sel.folders[j].assignedNumber || '-') + ' · [Folder] ' + (sel.folders[j].name || 'Untitled'));
      for (var k = 0; k < sel.files.length; k++) lines.push('#' + (sel.files[k].file.assignedNumber || '-') + ' · [File] ' + (sel.files[k].file.name || 'File'));
      for (var s = 0; s < sfCount; s++) lines.push('#' + (sel.sfiles[s].assignedNumber || '-') + ' · [File] ' + (sel.sfiles[s].name || 'File'));
    } else {
      var groups = { notes: [], articles: [], drafts: [], hidden: [], archived: [], folders: [], files: [] };
      for (var ni = 0; ni < state.notes.length; ni++) {
        var nt = state.notes[ni];
        if (!!nt.isPrivate !== priv || nt.trashedAt) continue;
        var rowN = { c: nt.assignedNumber || 999999, label: nt.title || 'Untitled' };
        if (nt.archived) groups.archived.push(rowN);
        else if (nt.hidden) groups.hidden.push(rowN);
        else if (nt.isDraft) groups.drafts.push(rowN);
        else if (nt.kind === 'article') groups.articles.push(rowN);
        else groups.notes.push(rowN);
      }
      for (var fi = 0; fi < state.folders.length; fi++) {
        var fd = state.folders[fi];
        if (!!fd.isPrivate === priv && !fd.trashedAt) {
          var rowF = { c: fd.assignedNumber || 999999, label: fd.name || 'Folder' };
          if (fd.archived) groups.archived.push(rowF);
          else if (fd.hidden) groups.hidden.push(rowF);
          else groups.folders.push(rowF);
        }
        var atts = fd.attachments || [];
        for (var ai = 0; ai < atts.length; ai++) {
          if (!!atts[ai].isPrivate === priv && !fd.trashedAt) {
            groups.files.push({ c: atts[ai].assignedNumber || 999999, label: atts[ai].name || 'File' });
          }
        }
      }
      var sfs = state.files || [];
      for (var si = 0; si < sfs.length; si++) {
        if (!!sfs[si].isPrivate === priv && !sfs[si].trashedAt) groups.files.push({ c: sfs[si].assignedNumber || 999999, label: sfs[si].name || 'File' });
      }
      lines.push('Independent Section Counts (' + (priv ? 'Private' : 'Standard') + ')');
      var secOrder = [
        ['notes', 'Notes'], ['articles', 'Articles'], ['drafts', 'Drafts'],
        ['hidden', 'Hidden'], ['archived', 'Archived'], ['folders', 'Folders'], ['files', 'Files']
      ];
      for (var so = 0; so < secOrder.length; so++) {
        var gk = secOrder[so][0], gList = groups[gk];
        if (!gList.length) continue;
        gList.sort(function (a, b) { return a.c - b.c; });
        lines.push('');
        lines.push('[' + secOrder[so][1] + ' · ' + gList.length + ']');
        for (var x = 0; x < gList.length; x++) lines.push('#' + gList[x].c + ' · ' + gList[x].label);
      }
    }
    return lines.join('\n') + '\n';
  }

  function captureExportSaveHereContext() {
    var edOpen = !!($('#editorScrim') && !$('#editorScrim').classList.contains('hidden'));
    if (edOpen) {
      if (view === 'filemanager' && fmCurrentPath) {
        var fmTail = fmCurrentPath.split('/').filter(Boolean).pop() || fmCurrentPath;
        return { view: 'filemanager', fmCurrentPath: fmCurrentPath, isPrivate: false, folderId: null, sectionKey: 'filemanager', subSectionId: null, label: 'Files + · ' + fmTail, shortLabel: fmTail.slice(0, 18) };
      }
      if (editorNote) {
        if (editorNote.folderId && currentFolder(editorNote.folderId)) {
          var ef = currentFolder(editorNote.folderId);
          return { view: 'folders', folderId: ef.id, isPrivate: !!ef.isPrivate, sectionKey: ef.originSection || 'folders', subSectionId: editorNote.subSectionId || ef.subSectionId || null, fmCurrentPath: '', label: 'Folder: ' + (ef.name || 'Folder'), shortLabel: (ef.name || 'Folder').slice(0, 18) };
        }
        var esk = editorNote.kind === 'article' ? 'articles' : 'notes';
        return { view: esk, folderId: null, isPrivate: !!editorNote.isPrivate, sectionKey: esk, subSectionId: editorNote.subSectionId || null, fmCurrentPath: '', label: (editorNote.isPrivate ? 'Private ' : 'Standard ') + sectionOriginName(esk), shortLabel: sectionOriginName(esk).slice(0, 18) };
      }
    }
    var loc = captureCurrentLocationContext();
    if (loc.view === 'more') {
      return { view: 'notes', isPrivate: !!loc.isPrivate, folderId: null, sectionKey: 'notes', subSectionId: null, fmCurrentPath: '', label: (loc.isPrivate ? 'Private ' : 'Standard ') + 'Notes', shortLabel: 'Notes' };
    }
    return loc;
  }

  function openExportTxtDialog(useSelected) {
    var txt = buildCountsTitlesText(useSelected), hereCtx = captureExportSaveHereContext();
    showDialog({
      icon: 'TXT', eyebrow: 'COUNTS & TITLES (.TXT)', title: useSelected ? 'Selected Counts & Titles' : 'All Counts & Titles',
      body: '<input class="dialog-input" id="txtFileName" value="" placeholder="Type file name (.txt)">' +
            '<p class="dialog-copy">Exports count numbers and titles as a plain text file.<br>Save Here target: <b>' + esc(hereCtx.label) + '</b></p>',
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Share', onClick: function () { runTxt('share'); } },
        { label: 'Save Here (' + hereCtx.shortLabel + ')', onClick: function () { pendingExportHereTarget = clone(hereCtx); runTxt('save_here'); } },
        { label: 'Save to Device', primary: true, onClick: function () { pendingExportHereTarget = null; runTxt('save'); } }
      ]
    });
    function runTxt(mode) {
      var name = $('#txtFileName').value.trim(); if (!name) { pendingExportHereTarget = null; showToast('Type a file name first.'); return; }
      closeDialog();
      if (hasNative() && window.NativeNotes.exportTextFile) window.NativeNotes.exportTextFile(txt, name, mode);
    }
  }

  function openExportArchiveDialog(useSelection, presetScope) {
    var sel = useSelection ? gatherSelectedItems() : gatherScopeItems(presetScope || 'all');
    if (useSelection && !sel.notes.length && !sel.folders.length && !sel.files.length && !(sel.sfiles || []).length) { showToast('Select items first.'); return; }
    var initScope = presetScope || 'all', hereCtx = captureExportSaveHereContext();
    var scopeHtml = useSelection ? (
      '<p class="dialog-copy">Exporting cross-section selection: <b>' + sel.notes.length + ' note(s), ' + sel.folders.length + ' folder(s), ' + (sel.files.length + (sel.sfiles || []).length) + ' file(s)</b>.</p>' +
      '<button class="dialog-input" id="btnExportSelTxt" type="button" style="font-weight:700;color:#7dd3fc">Export Selected Counts &amp; Titles (.txt)</button>'
    ) : (
      '<label class="dialog-label">Export Scope (Specific Section or All)</label>' +
      '<select class="dialog-select" id="expScopeSel">' +
        '<option value="all">Entire Workspace (All Sections + Spaces)</option>' +
        '<option value="current">Current Section (' + esc(sectionDisplayName()) + ')</option>' +
        '<option value="notes">Notes (' + (isPrivateActive() ? 'Private' : 'Standard') + ')</option>' +
        '<option value="articles">Articles</option>' +
        '<option value="pinned">Pinned</option>' +
        '<option value="folders">Folders</option>' +
        '<option value="files">Files (Unified Files + Origins)</option>' +
        '<option value="categories">Categories</option>' +
        '<option value="tags">Tags</option>' +
        '<option value="drafts">Drafts</option>' +
        '<option value="hidden">Hidden</option>' +
        '<option value="archived">Archive</option>' +
        '<option value="trash">Trash</option>' +
      '</select>'
    );
    var body =
      scopeHtml +
      '<p class="dialog-copy">Save Here target: <b>' + esc(hereCtx.label) + '</b></p>' +
      '<label class="dialog-label">Archive Name (required)</label>' +
      '<input class="dialog-input" id="expFileName" value="" placeholder="Type archive name">' +
      '<div class="row-2"><div><label class="dialog-label">Format</label><select class="dialog-select" id="expFormat"><option value="zip">ZIP (.zip)</option><option value="7z">7z (.7z)</option></select></div>' +
      '<div><label class="dialog-label">Method</label><select class="dialog-select" id="expMethod"><option value="deflate">Deflate</option><option value="store">Store (Copy)</option></select></div></div>' +
      '<div class="row-2"><div><label class="dialog-label">Level</label><select class="dialog-select" id="expLevel"><option value="0">0 - Store</option><option value="1">1 - Fastest</option><option value="3">3 - Fast</option><option value="6" selected>6 - Normal</option><option value="7">7 - Maximum</option><option value="9">9 - Ultra</option></select></div>' +
      '<div><label class="dialog-label">Solid / Block Size</label><select class="dialog-select" id="expBlock"><option value="non-solid">Non-solid</option><option value="1mb">1 MB</option><option value="4mb" selected>4 MB</option><option value="16mb">16 MB</option><option value="64mb">64 MB</option><option value="solid">Solid</option></select></div></div>' +
      '<div class="row-2"><div><label class="dialog-label">Split Volumes</label><select class="dialog-select" id="expSplit"><option value="0">Single file</option><option value="1">1 MB</option><option value="5">5 MB</option><option value="10">10 MB</option><option value="25">25 MB</option><option value="100">100 MB</option></select></div>' +
      '<div><label class="dialog-label">Encryption (ZIP)</label><select class="dialog-select" id="expEncrypt"><option value="none">None</option><option value="aes256">AES-256</option><option value="zipcrypto">ZipCrypto</option></select></div></div>' +
      '<input class="dialog-input" id="expPassword" type="password" placeholder="Optional password (encrypts as ZIP)" autocomplete="off">' +
      '<label class="toggle-row"><span>Notes as .txt</span><input type="checkbox" id="expTxt" checked></label>' +
      '<label class="toggle-row"><span>Notes as .html</span><input type="checkbox" id="expHtml" checked></label>' +
      '<label class="toggle-row"><span>Include notes-export.json (restorable)</span><input type="checkbox" id="expJson" checked></label>';
    showDialog({
      dialogId: 'exp-zip:' + !!useSelection,
      reopen: function () { openExportArchiveDialog(useSelection, presetScope); },
      icon: '&#8679;', eyebrow: 'ARCHIVE EXPORT', title: 'Export ZIP / 7z', body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Share', onClick: function () {
          var activeSel = (!useSelection && $('#expScopeSel')) ? gatherScopeItems($('#expScopeSel').value) : sel;
          pendingExportHereTarget = null;
          runArchiveExport(activeSel, 'share');
        } },
        { label: 'Save Here (' + hereCtx.shortLabel + ')', onClick: function () {
          var activeSel = (!useSelection && $('#expScopeSel')) ? gatherScopeItems($('#expScopeSel').value) : sel;
          pendingExportHereTarget = clone(hereCtx);
          runArchiveExport(activeSel, 'save_here');
        } },
        { label: 'Save to Device', primary: true, onClick: function () {
          var activeSel = (!useSelection && $('#expScopeSel')) ? gatherScopeItems($('#expScopeSel').value) : sel;
          pendingExportHereTarget = null;
          runArchiveExport(activeSel, 'save');
        } }
      ]
    });
    if ($('#expScopeSel')) $('#expScopeSel').value = initScope;
    if ($('#btnExportSelTxt')) $('#btnExportSelTxt').onclick = function () { openExportTxtDialog(true); };
    $('#expFormat').onchange = function () {
      $('#expMethod').innerHTML = ($('#expFormat').value === '7z') ? '<option value="deflate">Deflate</option><option value="bzip2">BZip2</option><option value="copy">Copy (Store)</option>' : '<option value="deflate">Deflate</option><option value="store">Store (Copy)</option>';
    };
  }

  function runArchiveExport(sel, actionMode) {
    var fname = $('#expFileName').value.trim(); if (!fname) { pendingExportHereTarget = null; showToast('Type an archive name first.'); return; }
    if (!hasNative() || !window.NativeNotes.exportArchive) { pendingExportHereTarget = null; showToast('Native export unavailable.'); return; }
    var notesOut = []; for (var i = 0; i < sel.notes.length; i++) { var n = clone(sel.notes[i]); n.plainText = plainText(n.content); notesOut.push(n); }
    var filesOut = [];
    for (var j = 0; j < sel.files.length; j++) { var pair = sel.files[j], fCopy = clone(pair.file); fCopy.folderName = pair.folder.name; filesOut.push(fCopy); }
    var sfList = sel.sfiles || [];
    for (var s = 0; s < sfList.length; s++) { var sfCopy = clone(sfList[s]); sfCopy.folderName = sectionOriginName(sfList[s].originSection || 'files'); filesOut.push(sfCopy); }
    if (!notesOut.length && !sel.folders.length && !filesOut.length) { pendingExportHereTarget = null; showToast('Selected scope has no items to export.'); return; }
    var payload = { folders: sel.folders, notes: notesOut, files: filesOut };
    if ($('#expJson').checked) payload.backup = { format: 'unique-select-notes', version: 3, exportedAt: now(), state: { notes: sel.notes, folders: sel.folders, files: sfList, subsections: sel.subsections || (state.subsections || []) } };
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
    var hasFiles = false, assets = note.assets || [], hereCtx = captureExportSaveHereContext();
    for (var i = 0; i < assets.length; i++) if (assets[i].kind !== 'image') { hasFiles = true; break; }
    var body =
      '<label class="dialog-label">Export File Name</label>' +
      '<input class="dialog-input" id="docFileName" value="" placeholder="Type file name">' +
      '<label class="dialog-label">Format Selection</label>' +
      '<select class="dialog-select" id="docFormat">' +
        '<option value="zip">Rich Media Bundle (.zip — HTML + MD + Videos/Files)</option>' +
        '<option value="html">Standalone Web Doc (.html — Plays Video &amp; Images)</option>' +
        '<option value="pdf">PDF Document (.pdf — Text &amp; Images)</option>' +
        '<option value="md">Markdown (.md — Text &amp; Images)</option>' +
      '</select>' +
      '<p class="dialog-copy">' + (hasFiles ? 'Attached videos/files detected: <b>.zip Bundle</b> or <b>.html</b> keeps videos &amp; files intact.' : 'Includes Cover image, inline aligned/sized images, category &amp; tags.') + '<br>Save Here target: <b>' + esc(hereCtx.label) + '</b></p>';
    showDialog({
      dialogId: 'exp-doc:' + (note.id || ''),
      icon: '&#8679;', eyebrow: 'EXPORT NOTE / ARTICLE', title: 'Export Document', body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Share', onClick: function () { pendingExportHereTarget = null; runDocExport('share'); } },
        { label: 'Save Here (' + hereCtx.shortLabel + ')', onClick: function () { pendingExportHereTarget = clone(hereCtx); runDocExport('save_here'); } },
        { label: 'Save to Device', primary: true, onClick: function () { pendingExportHereTarget = null; runDocExport('save'); } }
      ]
    });
    $('#docFormat').value = hasFiles ? 'zip' : 'pdf';
    function runDocExport(mode) {
      var name = $('#docFileName').value.trim(); if (!name) { pendingExportHereTarget = null; showToast('Type a file name first.'); return; }
      var fmt = $('#docFormat').value, payload = clone(note);
      payload.dateLabel = formatDateTimeSec(note.createdAt || note.updatedAt);
      if (typeof note.assignedNumber === 'number' && note.assignedNumber > 0) payload.assignedLabel = '#' + note.assignedNumber;
      closeDialog(); showToast('Exporting ' + fmt.toUpperCase() + '...');
      if (hasNative() && window.NativeNotes.exportNoteDocument) window.NativeNotes.exportNoteDocument(JSON.stringify(payload), fmt, name, mode);
    }
  }

  window.onArchiveExportResult = function (raw) {
    try {
      var res = JSON.parse(raw || '{}');
      if (res.ok) {
        if (res.actionMode === 'save_here' && Array.isArray(res.savedFiles) && res.savedFiles.length) {
          var tgt = pendingExportHereTarget || captureExportSaveHereContext();
          pendingExportHereTarget = null;
          var savedCnt = 0;
          if (tgt.view === 'filemanager' && tgt.fmCurrentPath && hasNative() && window.NativeNotes.importAttachmentIntoDeviceDir) {
            for (var fi = 0; fi < res.savedFiles.length; fi++) {
              var sf0 = res.savedFiles[fi];
              var dr = JSON.parse(window.NativeNotes.importAttachmentIntoDeviceDir(tgt.fmCurrentPath, sf0.path, sf0.name) || '{}');
              if (dr && dr.ok) savedCnt++;
            }
          } else if (tgt.folderId && currentFolder(tgt.folderId)) {
            var fld = currentFolder(tgt.folderId);
            fld.attachments = fld.attachments || [];
            for (var ai = 0; ai < res.savedFiles.length; ai++) {
              var sf1 = res.savedFiles[ai], ts1 = now();
              var att = { id: uid(), kind: 'file', path: sf1.path, name: sf1.name, mimeType: sf1.mimeType || inferMimeFromName(sf1.name), description: 'Exported file', category: '', tags: '', pinned: false, pinnedNotif: false, notifSticky: true, pinOrder: 999, isPrivate: !!fld.isPrivate, addedAt: ts1, assignedNumber: null };
              var ab = getItemBucket(att, 'file', fld);
              insertIntoBucketAt(att, ab, nextFreeNumberInBucket(ab));
              fld.attachments.push(att); fld.updatedAt = ts1; savedCnt++;
            }
          } else {
            state.files = state.files || [];
            for (var si = 0; si < res.savedFiles.length; si++) {
              var sf2 = res.savedFiles[si], ts2 = now(), sk = tgt.sectionKey || 'files';
              var sObj = { id: uid(), kind: 'file', path: sf2.path, name: sf2.name, mimeType: sf2.mimeType || inferMimeFromName(sf2.name), description: 'Exported file', category: tgt.activeCat || '', tags: tgt.activeTag || '', originSection: sk, subSectionId: tgt.subSectionId || null, createdAt: ts2, updatedAt: ts2, pinned: (sk === 'pinned'), pinnedNotif: false, notifSticky: true, pinOrder: nextPinOrder(), archived: (sk === 'archived'), hidden: (sk === 'hidden'), isPrivate: !!tgt.isPrivate, trashedAt: null, assignedNumber: null };
              var sb = getItemBucket(sObj, 'sfile');
              insertIntoBucketAt(sObj, sb, nextFreeNumberInBucket(sb));
              state.files.unshift(sObj); savedCnt++;
            }
          }
          clearSelection();
          persist('Saved ' + savedCnt + ' exported file(s) in ' + tgt.label);
          return;
        }
        clearSelection(); render(); showToast('Ready: ' + (res.name || 'exported'));
      } else {
        pendingExportHereTarget = null;
        showToast(res.error || 'Export failed.');
      }
    } catch (e) { pendingExportHereTarget = null; showToast('Export finished.'); }
  };

  // ---- Filter & Sort Dialog ----
  function openSortFilterDialog() {
    var body =
      '<label class="dialog-label">Sort Order</label>' +
      '<select class="dialog-select" id="sfSort">' +
        '<option value="recent">Default Order (#1 = Newest)</option>' +
        '<option value="created">Oldest First</option>' +
        '<option value="count_asc">Assigned Count: Ascending (1 to 99)</option>' +
        '<option value="count_desc">Assigned Count: Descending (99 to 1)</option>' +
        '<option value="alpha">Alphabetical (A-Z)</option>' +
        '<option value="alpha_desc">Alphabetical (Z-A)</option>' +
      '</select>' +
      '<div class="row-2"><div><label class="dialog-label">Category</label><input class="dialog-input" id="sfCat" value="' + esc(advFilter.category) + '" placeholder="Any category"></div>' +
      '<div><label class="dialog-label">Tag</label><input class="dialog-input" id="sfTag" value="' + esc(advFilter.tag) + '" placeholder="Any tag"></div></div>' +
      '<div class="row-2"><div><label class="dialog-label">Date Range</label><select class="dialog-select" id="sfDateMode"><option value="all">All dates</option><option value="today">Today</option><option value="week">Last 7 days</option><option value="custom">Specific Date &amp; Time</option></select></div>' +
      '<div><label class="dialog-label">Time of Day</label><select class="dialog-select" id="sfTimeWin"><option value="all">Any time</option><option value="morning">Morning (6a-12p)</option><option value="afternoon">Afternoon (12p-6p)</option><option value="evening">Evening/Night</option></select></div></div>' +
      '<div id="sfCustomBox" class="' + (advFilter.dateMode === 'custom' ? '' : 'hidden') + '">' +
        '<label class="dialog-label">Exact Date</label><input class="dialog-input" id="sfCustomDate" type="date" value="' + esc(advFilter.customDate) + '">' +
        '<div class="row-2"><div><label class="dialog-label">From Time (HH:MM:SS)</label><input class="dialog-input" id="sfTimeFrom" placeholder="00:00:00" value="' + esc(advFilter.timeFrom) + '"></div>' +
        '<div><label class="dialog-label">To Time (HH:MM:SS)</label><input class="dialog-input" id="sfTimeTo" placeholder="23:59:59" value="' + esc(advFilter.timeTo) + '"></div></div></div>' +
      '<label class="toggle-row"><span>Only items with Assigned Count (#)</span><input type="checkbox" id="sfOnlyAssigned"' + (advFilter.onlyAssigned ? ' checked' : '') + '></label>';
    showDialog({
      icon: '&#8645;', eyebrow: 'FILTER & SORT', title: 'Filter', body: body,
      actions: [
        { label: 'Reset', onClick: function () {
          state.prefs.sort = 'recent';
          advFilter = { category: '', tag: '', dateMode: 'all', customDate: '', timeFrom: '', timeTo: '', timeWindow: 'all', onlyAssigned: false };
          closeDialog(); persist('Filters cleared.');
        } },
        { label: 'Apply', primary: true, onClick: function () {
          state.prefs.sort = $('#sfSort').value; advFilter.category = $('#sfCat').value.trim(); advFilter.tag = $('#sfTag').value.trim();
          advFilter.dateMode = $('#sfDateMode').value; advFilter.customDate = $('#sfCustomDate').value;
          advFilter.timeFrom = $('#sfTimeFrom').value.trim(); advFilter.timeTo = $('#sfTimeTo').value.trim();
          advFilter.timeWindow = $('#sfTimeWin').value; advFilter.onlyAssigned = $('#sfOnlyAssigned').checked;
          closeDialog(); persist();
        } }
      ]
    });
    $('#sfSort').value = state.prefs.sort || 'recent';
    $('#sfDateMode').value = advFilter.dateMode || 'all';
    $('#sfTimeWin').value = advFilter.timeWindow || 'all';
    $('#sfDateMode').onchange = function () { $('#sfCustomBox').classList.toggle('hidden', this.value !== 'custom'); };
  }

  // ---- Security & Locks (Wide Modal + Categories/Tags + Reset Available for EVERY App/Section/Notepad Key) ----
  function openSecuritySettings(fromNotepad) {
    refreshLockConfig();
    if (!secDraft) {
      secModalTab = 'standard';
      secDraft = { appLock: !!lockConfig.appLock, lockMethod: lockConfig.lockMethod || 'biometric', useBiometric: !!lockConfig.useBiometric, sectionLocks: clone(lockConfig.sectionLocks || {}) };
    }
    var sec = secDraft.sectionLocks || {}, secSecrets = lockConfig.sectionSecrets || {};
    var stdSections = [
      ['std_whole', SVG_GLOBE, 'Whole'], ['std_all', '', 'Notes'], ['std_articles', '', 'Articles'],
      ['std_drafts', '', 'Drafts'], ['std_folders', '', 'Folders'], ['std_filemanager', SVG_FILE, 'Files +'],
      ['std_files', '', 'Files'], ['std_pinned', '', 'Pinned'], ['std_categories', '', 'Categories'],
      ['std_tags', '', 'Tags'], ['std_hidden', '', 'Hidden'], ['std_archived', '', 'Archive'], ['std_trash', '', 'Trash']
    ];
    var privSections = [
      ['whole', SVG_SPACE + SVG_GLOBE, 'Whole'], ['all', SVG_SPACE, 'Notes'], ['articles', SVG_SPACE, 'Articles'],
      ['drafts', SVG_SPACE, 'Drafts'], ['folders', SVG_SPACE, 'Folders'],
      ['files', SVG_SPACE, 'Files'], ['pinned', SVG_SPACE, 'Pinned'], ['categories', SVG_SPACE, 'Categories'],
      ['tags', SVG_SPACE, 'Tags'], ['hidden', SVG_SPACE, 'Hidden'], ['archived', SVG_SPACE, 'Archive'], ['trash', SVG_SPACE, 'Trash']
    ];
    var shownSections = secModalTab === 'standard' ? stdSections : privSections;

    function formatScopeKeyLabel(ss) {
      var m = (ss && ss.mode) || '';
      if (m === 'biometric' || (ss && ss.hasBio && !ss.hasPin && !ss.hasPass)) return 'Bio';
      if (m === 'pin' && ss && ss.hasPin) return 'PIN';
      if (m === 'password' && ss && ss.hasPass) return 'Pass';
      if (ss && ss.hasPin) return 'PIN';
      if (ss && ss.hasPass) return 'Pass';
      return 'Key';
    }

    var gridHtml = '<div class="lock-grid-3">';
    for (var i = 0; i < shownSections.length; i++) {
      var sk = shownSections[i][0], sIcon = shownSections[i][1], sl = shownSections[i][2], ss = secSecrets[sk] || {};
      var keyText = formatScopeKeyLabel(ss);
      gridHtml += '<div class="lock-tile"><div class="lock-tile-top"><span>' + sIcon + esc(sl) + '</span><input type="checkbox" data-seclock="' + sk + '"' + (sec[sk] ? ' checked' : '') + '></div>' +
        '<div class="lock-tile-btns"><button type="button" class="lock-key-pill" data-secset="' + sk + '">' + keyText + '</button>' +
        '<button type="button" class="lock-rst-pill" data-secrst="' + sk + '" title="Reset ' + esc(sl) + '" aria-label="Reset">' + SVG_RESET + '</button></div></div>';
    }
    gridHtml += '</div>';

    var npSec = secSecrets.notepad || {};
    var npKeyTxt = (npSec.mode === 'biometric' || npSec.hasBio) ? 'Notepad Bio' : (npSec.hasPin ? 'Notepad PIN' : (npSec.hasPass ? 'Notepad Pass' : 'Set Notepad Key'));

    var body =
      '<div class="mini-pill-row">' +
        '<button type="button" id="pillAppLock" class="' + (secDraft.appLock ? 'on' : '') + '">App Lock: ' + (secDraft.appLock ? 'ON' : 'OFF') + '</button>' +
        (lockConfig.biometricAvailable ? '<button type="button" id="pillBioLock" class="' + (secDraft.useBiometric ? 'on' : '') + '">Biometric: ' + (secDraft.useBiometric ? 'ON' : 'OFF') + '</button>' : '') +
        '<select id="secMethod"><option value="biometric">Biometric</option><option value="pin">PIN</option><option value="password">Password</option></select>' +
      '</div>' +
      '<div class="mini-pill-row">' +
        '<button type="button" id="btnSetPin">' + (lockConfig.hasPin ? 'Change PIN' : 'Set App PIN') + '</button>' +
        '<button type="button" id="btnRstPin">Reset PIN</button>' +
        '<button type="button" id="btnSetPass">' + (lockConfig.hasPassword ? 'Change Password' : 'Set App Password') + '</button>' +
        '<button type="button" id="btnRstPass">Reset Password</button>' +
      '</div>' +
      '<div class="mini-pill-row">' +
        '<button type="button" id="pillPadAuth" class="' + (sec.notepad ? 'on' : '') + '">Notepad Auth: ' + (sec.notepad ? 'ON' : 'OFF') + '</button>' +
        '<button type="button" id="btnPadSetKey">' + npKeyTxt + '</button>' +
        '<button type="button" id="btnPadRstKey">Reset Key</button>' +
      '</div>' +
      '<div class="lock-tabs">' +
        '<button type="button" class="lock-tab-btn' + (secModalTab === 'standard' ? ' active' : '') + '" id="tabStdSec">Standard Sections</button>' +
        '<button type="button" class="lock-tab-btn' + (secModalTab === 'private' ? ' active' : '') + '" id="tabPrivSec">Private Sections</button>' +
      '</div>' +
      gridHtml +
      '<p class="dialog-copy" style="margin:4px 0 0">Tap <b>Key</b> to choose Biometric, PIN, or Password, or Reset icon to clear for App, Notepad, or any section.</p>';

    function snapshotDraft() {
      secDraft.lockMethod = $('#secMethod').value || 'biometric';
      var boxes = $$('[data-seclock]');
      for (var j = 0; j < boxes.length; j++) secDraft.sectionLocks[boxes[j].getAttribute('data-seclock')] = boxes[j].checked;
    }

    showDialog({
      dialogId: 'sec-settings',
      reopen: function () { openSecuritySettings(fromNotepad); },
      icon: '&#128274;', eyebrow: 'SPACED ZERO-SCROLL SECURITY', title: 'App, Section & Notepad Locks',
      wide: true, body: body,
      actions: [
        { label: 'Cancel', onClick: function () { secDraft = null; closeDialog(); } },
        { label: 'Save Locks', primary: true, onClick: function () {
          snapshotDraft();
          var anySec = false; for (var k in secDraft.sectionLocks) if (secDraft.sectionLocks[k]) anySec = true;
          if (secDraft.appLock || anySec) {
            if (secDraft.lockMethod === 'biometric' && !lockConfig.biometricAvailable && !lockConfig.hasPin && !lockConfig.hasPassword) {
              showToast('Biometric unavailable — choose PIN or Password.'); return;
            }
            if (!secDraft.useBiometric && secDraft.lockMethod !== 'biometric') {
              if (secDraft.lockMethod === 'pin' && !lockConfig.hasPin && !secDraft.sectionLocks.notepad) { showToast('Set an App PIN first.'); return; }
              if (secDraft.lockMethod === 'password' && !lockConfig.hasPassword && !secDraft.sectionLocks.notepad) { showToast('Set an App Password first.'); return; }
            }
          }
          if (hasNative() && window.NativeNotes.saveLockConfig) { window.NativeNotes.saveLockConfig(JSON.stringify(secDraft)); refreshLockConfig(); }
          secDraft = null; closeDialog(); updateOverview(); render(); showToast('Locks saved.');
        } }
      ]
    });

    $('#secMethod').value = secDraft.lockMethod || 'biometric';
    $('#pillAppLock').onclick = function () { snapshotDraft(); secDraft.appLock = !secDraft.appLock; openSecuritySettings(fromNotepad); };
    if ($('#pillBioLock')) $('#pillBioLock').onclick = function () { snapshotDraft(); secDraft.useBiometric = !secDraft.useBiometric; openSecuritySettings(fromNotepad); };
    $('#pillPadAuth').onclick = function () { snapshotDraft(); secDraft.sectionLocks.notepad = !secDraft.sectionLocks.notepad; openSecuritySettings(fromNotepad); };
    $('#btnPadSetKey').onclick = function () { snapshotDraft(); openSecretSetup('notepad', null); };
    $('#btnPadRstKey').onclick = function () { snapshotDraft(); resetScopeCredential('notepad', 'both'); };
    $('#tabStdSec').onclick = function () { snapshotDraft(); secModalTab = 'standard'; openSecuritySettings(fromNotepad); };
    $('#tabPrivSec').onclick = function () { snapshotDraft(); secModalTab = 'private'; openSecuritySettings(fromNotepad); };
    $('#btnSetPin').onclick = function () { snapshotDraft(); openSecretSetup('app', 'pin'); };
    $('#btnSetPass').onclick = function () { snapshotDraft(); openSecretSetup('app', 'password'); };
    $('#btnRstPin').onclick = function () { snapshotDraft(); resetScopeCredential('app', 'pin'); };
    $('#btnRstPass').onclick = function () { snapshotDraft(); resetScopeCredential('app', 'password'); };
    var secSets = $$('[data-secset]'); for (var s = 0; s < secSets.length; s++) secSets[s].onclick = function () { snapshotDraft(); openSecretSetup(this.getAttribute('data-secset'), null); };
    var secRsts = $$('[data-secrst]'); for (var r = 0; r < secRsts.length; r++) secRsts[r].onclick = function () { snapshotDraft(); resetScopeCredential(this.getAttribute('data-secrst'), 'both'); };
  }

  function resetScopeCredential(scope, type) {
    var secSecrets = lockConfig.sectionSecrets || {}, sc = secSecrets[scope] || {};
    var hasSpecific = scope === 'app'
      ? (type === 'pin' ? !!lockConfig.hasPin : (type === 'password' ? !!lockConfig.hasPassword : (lockConfig.hasPin || lockConfig.hasPassword)))
      : !!(sc.hasPin || sc.hasPass || sc.hasBio || sc.mode === 'biometric');
    if (!hasSpecific && !(secDraft && secDraft.sectionLocks && secDraft.sectionLocks[scope])) {
      showToast('No key or lock active on ' + scope + '.'); return;
    }
    var verifyFn = function () {
      if (hasNative() && window.NativeNotes.clearSectionSecret) { window.NativeNotes.clearSectionSecret(scope, type); refreshLockConfig(); }
      if (secDraft && secDraft.sectionLocks && scope !== 'app') secDraft.sectionLocks[scope] = false;
      openSecuritySettings(); showToast('Reset key/lock for ' + scope + '.');
    };
    if (hasSpecific) promptUnlock(scope, 'Verify to Reset Key', 'Verify current credential before resetting.', true, verifyFn);
    else verifyFn();
  }

  function openSecretSetup(scope, fixedType) {
    var bioAvail = !!lockConfig.biometricAvailable;
    var initType = fixedType || 'biometric';
    var body =
      (!fixedType ? '<select class="dialog-select" id="secSetType"><option value="biometric">Biometric</option><option value="pin">PIN (Numeric)</option><option value="password">Password</option></select>' : '') +
      '<p class="dialog-copy' + (initType === 'biometric' ? '' : ' hidden') + '" id="secBioHint" style="margin:2px 0 4px">' + (bioAvail ? ('Use device Biometric authentication for <b>' + esc(scope) + '</b>.') : 'Device Biometric unavailable — choose PIN or Password below.') + '</p>' +
      '<div id="secSecretFields"' + (initType === 'biometric' ? ' class="hidden"' : '') + '>' +
        '<input class="dialog-input" id="newSecret1" type="' + (initType === 'pin' ? 'tel' : 'password') + '" placeholder="Enter 4+ characters">' +
        '<input class="dialog-input" id="newSecret2" type="' + (initType === 'pin' ? 'tel' : 'password') + '" placeholder="Confirm">' +
      '</div>';
    showDialog({
      icon: '&#128273;', eyebrow: 'KEY FOR ' + scope.toUpperCase(), title: fixedType ? ('Set ' + (fixedType === 'pin' ? 'PIN' : 'Password')) : 'Set Biometric, PIN or Password', body: body,
      actions: [
        { label: 'Cancel', onClick: function () { secDraft = null; closeDialog(); } },
        { label: 'Save Key', primary: true, onClick: function () {
          var tpe = fixedType || ($('#secSetType') ? $('#secSetType').value : 'biometric');
          if (tpe === 'biometric') {
            if (!bioAvail) { showToast('Device biometric unavailable — choose PIN or Password.'); return; }
            if (hasNative() && window.NativeNotes.setSectionAuthMode) {
              var bRes = JSON.parse(window.NativeNotes.setSectionAuthMode(scope, 'biometric') || '{}');
              if (!bRes.ok) { showToast(bRes.error || 'Failed.'); return; }
              refreshLockConfig();
            }
            if (scope === 'app' && secDraft) secDraft.lockMethod = 'biometric';
            if (scope === 'notepad' && secDraft) secDraft.sectionLocks.notepad = true;
            openSecuritySettings(); showToast('Saved Biometric key for ' + scope + '.');
            return;
          }
          var s1 = $('#newSecret1').value.trim(), s2 = $('#newSecret2').value.trim();
          if (s1.length < 4) { showToast('Use at least 4 characters.'); return; }
          if (s1 !== s2) { showToast('Entries do not match.'); return; }
          if (hasNative() && window.NativeNotes.setSectionSecret) {
            var res = JSON.parse(window.NativeNotes.setSectionSecret(scope, tpe, s1));
            if (!res.ok) { showToast(res.error || 'Failed.'); return; }
            if (window.NativeNotes.setSectionAuthMode) window.NativeNotes.setSectionAuthMode(scope, tpe);
            refreshLockConfig();
            if (scope === 'app' && secDraft) secDraft.lockMethod = tpe;
            if (scope === 'notepad' && secDraft) secDraft.sectionLocks.notepad = true;
          }
          openSecuritySettings(); showToast('Saved ' + (tpe === 'pin' ? 'PIN' : 'Password') + ' key for ' + scope + '.');
        } }
      ]
    });
    if (!fixedType && $('#secSetType')) {
      $('#secSetType').value = 'biometric';
      $('#secSetType').onchange = function () {
        var v = this.value || 'biometric';
        if ($('#secSecretFields')) $('#secSecretFields').classList.toggle('hidden', v === 'biometric');
        if ($('#secBioHint')) $('#secBioHint').classList.toggle('hidden', v !== 'biometric');
        if ($('#newSecret1')) $('#newSecret1').type = (v === 'pin' ? 'tel' : 'password');
        if ($('#newSecret2')) $('#newSecret2').type = (v === 'pin' ? 'tel' : 'password');
      };
    }
  }

  // ---- Theme Studio (Categories, Tags, Subsections, Reorder, # Count, Search, Element SFX, Official AI Map & Import) ----
  function ensureThemeNumbers() {
    state.themes = state.themes || [];
    var used = {}, nextF = 1;
    for (var i = 0; i < state.themes.length; i++) {
      var th = state.themes[i], n = th.assignedNumber;
      if (typeof n === 'number' && n > 0 && !used[n]) used[n] = true;
      else th.assignedNumber = null;
    }
    for (var j = 0; j < state.themes.length; j++) {
      if (!(typeof state.themes[j].assignedNumber === 'number' && state.themes[j].assignedNumber > 0)) {
        while (used[nextF]) nextF++;
        state.themes[j].assignedNumber = nextF;
        used[nextF] = true;
      }
    }
    state.themes.sort(function (a, b) { return (a.assignedNumber || 999999) - (b.assignedNumber || 999999); });
    return state.themes;
  }

  function swapThemeNumber(themeObj, targetNum) {
    ensureThemeNumbers();
    var desired = Math.max(1, parseInt(targetNum, 10) || 1), oldNum = themeObj.assignedNumber, holder = null;
    for (var i = 0; i < state.themes.length; i++) if (state.themes[i] !== themeObj && state.themes[i].assignedNumber === desired) { holder = state.themes[i]; break; }
    themeObj.assignedNumber = desired;
    if (holder) holder.assignedNumber = (typeof oldNum === 'number' && oldNum > 0 && oldNum !== desired) ? oldNum : (state.themes.length + 1);
    themeObj.updatedAt = now();
  }

  function audioMimeOrExt(obj) {
    if (!obj) return false;
    var k = String(obj.kind || '').toLowerCase();
    var m = String(obj.mimeType || '').toLowerCase();
    var n = String(obj.name || obj.archivePath || '').toLowerCase();
    return k === 'audio' || m.indexOf('audio/') === 0 || /\.(mp3|wav|ogg|m4a|aac|opus|flac|weba)$/.test(n);
  }

  function ensureSoundPackNumbers() {
    state.soundPacks = state.soundPacks || [];
    var used = {}, nextF = 1;
    for (var i = 0; i < state.soundPacks.length; i++) {
      var sp = state.soundPacks[i], n = sp.assignedNumber;
      if (typeof n === 'number' && n > 0 && !used[n]) used[n] = true;
      else sp.assignedNumber = null;
    }
    for (var j = 0; j < state.soundPacks.length; j++) {
      if (!(typeof state.soundPacks[j].assignedNumber === 'number' && state.soundPacks[j].assignedNumber > 0)) {
        while (used[nextF]) nextF++;
        state.soundPacks[j].assignedNumber = nextF;
        used[nextF] = true;
      }
    }
    state.soundPacks.sort(function (a, b) { return (a.assignedNumber || 999999) - (b.assignedNumber || 999999); });
    return state.soundPacks;
  }

  function swapSoundPackNumber(spObj, targetNum) {
    ensureSoundPackNumbers();
    var desired = Math.max(1, parseInt(targetNum, 10) || 1), oldNum = spObj.assignedNumber, holder = null;
    for (var i = 0; i < state.soundPacks.length; i++) if (state.soundPacks[i] !== spObj && state.soundPacks[i].assignedNumber === desired) { holder = state.soundPacks[i]; break; }
    spObj.assignedNumber = desired;
    if (holder) holder.assignedNumber = (typeof oldNum === 'number' && oldNum > 0 && oldNum !== desired) ? oldNum : (state.soundPacks.length + 1);
    spObj.updatedAt = now();
  }

  function normalizeAudioSlot(val, keyHint) {
    if (!val) return null;
    if (typeof val === 'string') {
      var s = val.trim();
      if (!s) return null;
      if (s.indexOf('data:') === 0) return { dataUri: s, name: (keyHint || 'sound') + '.mp3', mimeType: 'audio/*' };
      return { path: s, name: s.split('/').pop() || (keyHint || 'sound'), mimeType: 'audio/*' };
    }
    if (typeof val === 'object') {
      var p = val.path || val.archivePath || val.file || '';
      var d = val.dataUri || val.base64 || val.uri || val.src || val.url || '';
      if (!p && d && String(d).indexOf('data:') !== 0) { p = d; d = ''; }
      if (!p && !d) return null;
      return {
        path: String(p || ''),
        dataUri: String(d || ''),
        name: String(val.name || (p ? String(p).split('/').pop() : (keyHint || 'Audio'))),
        mimeType: String(val.mimeType || 'audio/*')
      };
    }
    return null;
  }

  function extractAudioBundleFromImport(obj) {
    var rawSnd = (obj && obj.sounds && typeof obj.sounds === 'object') ? obj.sounds : {};
    var srcSnd = {
      enabled: rawSnd.enabled !== false,
      preset: rawSnd.preset || 'crystal',
      volume: typeof rawSnd.volume === 'number' ? rawSnd.volume : 70,
      map: {},
      defaultAudio: normalizeAudioSlot(rawSnd.defaultAudio || (obj && obj.defaultAudio), 'default'),
      bgAudio: normalizeAudioSlot(rawSnd.bgAudio || (obj && obj.bgAudio), 'bg')
    };
    var sources = [rawSnd.map, obj && obj.elementSounds, obj && obj.soundMap, rawSnd];
    var metaKeys = { enabled: 1, preset: 1, volume: 1, map: 1, defaultAudio: 1, bgAudio: 1, importedVideoMedia: 1 };
    for (var s = 0; s < sources.length; s++) {
      var mp = sources[s];
      if (!mp || typeof mp !== 'object') continue;
      Object.keys(mp).forEach(function (evKey) {
        if (s === 3 && metaKeys[evKey]) return;
        var norm = normalizeAudioSlot(mp[evKey], evKey);
        if (norm) srcSnd.map[evKey] = norm;
      });
    }
    var med = obj && obj.media, ambAud = obj && obj.ambience && obj.ambience.audio;
    if (ambAud && (ambAud.path || ambAud.dataUri)) {
      if (!srcSnd.bgAudio) srcSnd.bgAudio = normalizeAudioSlot(ambAud, 'ambient');
      if (!srcSnd.defaultAudio) srcSnd.defaultAudio = clone(srcSnd.bgAudio);
      if (!srcSnd.map.notify) srcSnd.map.notify = clone(srcSnd.bgAudio);
    }
    if (med && (med.path || med.dataUri)) {
      if (audioMimeOrExt(med)) {
        if (!srcSnd.defaultAudio) srcSnd.defaultAudio = normalizeAudioSlot(med, 'media');
        if (!srcSnd.bgAudio) srcSnd.bgAudio = clone(srcSnd.defaultAudio);
        if (!srcSnd.map.tap) srcSnd.map.tap = clone(srcSnd.defaultAudio);
      } else if (med.kind === 'video') {
        if (!srcSnd.importedVideoMedia) srcSnd.importedVideoMedia = { path: med.path || '', dataUri: med.dataUri || '', name: med.name || 'Video Audio', mimeType: med.mimeType || 'video/mp4' };
        if (!srcSnd.defaultAudio && (med.path || med.dataUri)) srcSnd.defaultAudio = clone(srcSnd.importedVideoMedia);
        if (!srcSnd.map.open && !Object.keys(srcSnd.map).length) srcSnd.map.open = clone(srcSnd.importedVideoMedia);
      }
    }
    return srcSnd;
  }

  function upsertSoundPackFromSource(name, cat, tags, subId, sndCfg, sourceTag) {
    if (!sndCfg) return null;
    ensureSoundPackNumbers();
    var evKeys = Object.keys(sndCfg.map || {});
    var hasMediaAudio = !!(evKeys.length || sndCfg.defaultAudio || sndCfg.bgAudio || sndCfg.importedVideoMedia);
    if (!hasMediaAudio && (!sndCfg.preset || sndCfg.preset === 'none')) return null;
    var sp = {
      id: 'snd_' + uid(),
      name: String(name || 'Imported UI Sound').slice(0, 50),
      category: String(cat || 'Imported').trim(),
      tags: String(tags || '').trim(),
      subSectionId: subId || null,
      enabled: sndCfg.enabled !== false,
      preset: sndCfg.preset || 'crystal',
      volume: typeof sndCfg.volume === 'number' ? sndCfg.volume : 70,
      map: clone(sndCfg.map || {}),
      defaultAudio: sndCfg.defaultAudio ? clone(sndCfg.defaultAudio) : null,
      bgAudio: sndCfg.bgAudio ? clone(sndCfg.bgAudio) : null,
      source: sourceTag || 'theme-import',
      assignedNumber: state.soundPacks.length + 1,
      createdAt: now(),
      updatedAt: now()
    };
    if (sp.category) ensureTaxInStore('categories', sp.category);
    if (sp.tags) ensureTaxInStore('tags', sp.tags);
    state.soundPacks.unshift(sp);
    return sp;
  }

  function applySoundPackObj(sp, silentToast) {
    if (!sp) return;
    state.prefs.sounds = {
      enabled: sp.enabled !== false,
      preset: sp.preset || 'crystal',
      volume: typeof sp.volume === 'number' ? sp.volume : 70,
      map: clone(sp.map || {}),
      defaultAudio: sp.defaultAudio ? clone(sp.defaultAudio) : null,
      bgAudio: sp.bgAudio ? clone(sp.bgAudio) : null
    };
    if (sp.bgAudio && (sp.bgAudio.path || sp.bgAudio.dataUri)) {
      state.prefs.ambience = state.prefs.ambience || defaultAmbienceObj();
      state.prefs.ambience.enabled = true;
      state.prefs.ambience.audio = clone(sp.bgAudio);
      state.prefs.ambience.audioPlaying = true;
    }
    state.prefs.activeSoundPackId = sp.id || '';
    syncAmbienceDom();
    playUiSound('tap');
    persist(silentToast ? '' : ('UI Sound pack "' + (sp.name || 'Pack') + '" active.'));
  }

  function buildOfficialThemeSpecObj(sampleName, baseThemeObj) {
    var base = baseThemeObj || {};
    var anim = clone(base.animation || (state.prefs && state.prefs.themeAnim) || { preset: 'glass-shimmer', speedSec: 4, customCss: '' });
    var med = clone(base.media || (state.prefs && state.prefs.themeMedia) || { kind: 'none', path: '', dataUri: '', name: '', opacity: 45 });
    return {
      format: 'unique-select-notes-theme',
      schemaVersion: 6,
      appVersion: '3.0.7',
      studioKind: 'visual-theme',
      _documentation: {
        guide: 'Complete Unique Select Notes v3.0.7 Visual & Element Design Map. Covers EVERY button, icon, tiny badge/indicator, top & bottom slide panels, ice-frost 10-button Notepad slide panel (#editorToolsDrawer), unified Home dock inside slide panel across Notepad & Mini Theatre Fullscreen, movable floating trackball, desktop cursor, radial menu, Files + mode, Mini Theatre in Notepad (with Dedicated Lock), Biometric default security, HTML5 plugin viewer, and CSS animation hook. Supply .usntheme ZIP (manifest.json + theme.css + media/*) OR .usntheme.json.',
        usnthemeZipLayout: {
          'manifest.json': 'Visual theme specification with tokens, cssRules, iconOverrides, elementAnimations, animation & background media',
          'theme.css': 'Custom CSS & @keyframes applied across every surface, badge, indicator, card, drawer, dock, trackball & dialog',
          'media/': 'Background wallpaper image (.png/.jpg/.webp), .gif, or looping .mp4/.webm'
        },
        baseModes: ['DARK', 'FROST', 'GLASS', 'BW', 'LIGHT'],
        animationPresets: ['none', 'pulse-glow', 'glass-shimmer', 'kinetic-float', 'neon-scan'],
        animationTargets: 'Supply @keyframes + rules in animation.customCss or theme.css targeting any selector in designMap.locations or designMap.tinyElements',
        mediaKinds: ['none', 'image', 'gif', 'video']
      },
      designMap: {
        locations: {
          appRoot: { selector: 'html, body, #appShell', description: 'Root background, base font color & animation stage ([data-theme-anim])' },
          backgroundMedia: { selector: '#bgMediaLayer, #bgImageEl, #bgVideoEl, #bgMediaScrim, .glass-bg-orb', description: 'Wallpaper image/GIF/video ambience layer and glass caustics' },
          topBar: { selector: '.topbar, .brand-lockup, .brand-mark, #brandCustomIconImg, #brandTitleText, #appVersionBadge, #spaceSubtitle, #btnAudioQuickToggle, #btnSpaceExit, #btnHomeFullscreen', description: 'Header logo dots/icon, title/version badge, subtitle, audio pill, exit private pill & fullscreen button' },
          overviewCard: { selector: '.overview-card, #overviewEyebrow, #greetingTitle, #spacePillBtn, #spacePillLabel, .overview-bottom, .stat-block, #statNotes, #statArticles, #statDrafts, #statFolders, #statFiles, #overviewHint', description: 'Overview card, Space pill, dot indicator, all 5 stat blocks & hint' },
          transferTile: { selector: '#transferTile, .transfer-tile, .transfer-tile-head, .transfer-tile-op, .transfer-tile-time, .transfer-tile-sub, .transfer-tile-bar, .transfer-tile-fill, .transfer-tile-x', description: 'Live In-App Copy/Move/Archive/Unarchive/Export progress & elapsed-time completion tile' },
          topSlidePanel: { selector: '#topDrawer, #topHandleBtn, #topDrawer .edge-grip, #topDrawerBody, .content-heading, #folderBack, #btnReorderSection, .result-total', description: 'Drag-down Top Slide Panel handle/grip, All Notes / active section heading, Reorder button & total badge' },
          subsectionBar: { selector: '.subsec-quick-row, #subsecQuickSearch, #subsecQuickSel, .subsec-bar-wrap, .subsec-all-pinned .subsec-chip, #subsecBar .subsec-chip, #btnAddSubsec, #btnReorderSubsec', description: 'Quick search + select dropdown, All/Root/numbered subsection pills, + button & Reorder arrows button' },
          sectionTaxonomy: { selector: '.sec-tax-stack, .sec-tax-box, .sec-tax-head, #secCatSearchInp, #secCatSel, #secAddCatBtn, #secReorderCatBtn, [data-sectax-categories], #secTagSearchInp, #secTagSel, #secAddTagBtn, #secReorderTagBtn, [data-sectax-tags]', description: 'Independent Section Categories & Section Tags boxes, inputs, dropdowns, + buttons, reorder buttons & scrollable pills' },
          folderAndFileWorkspace: { selector: '.folder-open-desc, .folder-subtabs, [data-subtab], [data-pintab], [data-ftype], .file-ext-bar, #fileExtSearchInp, [data-fext], .pinned-group-head', description: 'Opened Folder description, Folders/Notes/Articles/Files tabs, Pinned sub-tabs, File Type tabs & File extension search/filter chips' },
          itemCardsAndIndicators: { selector: '.note-card, .folder-card, .card-selected, .card-top, .card-badges, .badge.num-btn, .badge.type-badge, .badge.draft, .badge.priv, .badge.pin, .badge.notif, .badge.locked-badge, .badge.origin-badge, .card-menu, .sel-check, .card-image, .folder-cover, .card-bottom', description: 'All item cards plus EVERY tiny badge/indicator (# assign pill, Draft, Type, Locked, Private, Pin, Notification Bell, Origin badge, 3-dot card menu, Selection check)' },
          bottomActionDock: { selector: '#bottomDock, #bottomActions, #btnAddNote, #btnAddArticle, #btnAddFolder, #btnAddFile, #btnAddImport, .act5-btn', description: '5 balanced primary bottom buttons (+ Note, + Article, + Folder, + File, + Import)' },
          selectionActionBar: { selector: '#selectActions, #selAllBtn, #selExportBtn, #selActionsBtn, #selDeleteBtn, #selCancelBtn, .sel-btn, #rightFloatOps, .float-op-btn, #floatCopyBtn, #floatMoveBtn, #floatExtractHereBtn, #floatExtractToBtn, #floatUnarchiveBtn, #floatPasteBtn, #floatClipboardBtn, .float-badge', description: 'Selection action bar (All, Export, Actions, Delete, Done) & right-edge MiXplorer floating Copy/Move/Extract/Unarchive/Paste/Clipboard stack' },
          bottomSlideDesk: { selector: '#homeDrawer, #homeHandleBtn, #homeDrawer .edge-grip, #homeDrawerBody, .search-full, #universalSearchBtn, #searchInput, #clearSearch, #searchScopeSel, #searchDoneBtn, #filterRow .filter-chip, #filterRow .filter-chip b, .segmented .segment, .seg-cnt, #homeIconStrip .strip-icon-btn', description: 'Collapsible handle (tap: Trackball, swipe: Desk), Search bar + Globe + Scope, Filter chips + counters, Section grid + corner .seg-cnt counters & Utility tools' },
          notepadEditor: { selector: '#editorScrim, .editor-panel, .editor-header, #editorCancel, #editorKindLabel, #editorCount, #editorHeading, #editorFullscreenBtn, #exportCurrentBtn, #shareCurrent, #noteTitle, #editorDesc, #editorFolderBtn, #editorAssignNum, #editorCategory, #editorTags, #editorFeatureBar, #noteContent, #noteHtmlSource, #textFloatBar, #editorFormatBar .fmt-icon-btn, #editorToolsHost, #mtToolsSlot, #editorToolsDrawer, #editorToolsHandleBtn, #editorBottomActions .act5-btn, #editorMtFsBtn, #saveNote, #editorDockSlot, #mtDockSlot, #homeBottomHost', description: 'Notepad full editor: top bar, counters, metadata, rich editor/HTML, selection float bar, format icons, minimal ice-frost 10-button Notepad tools slide panel (#editorToolsDrawer) & non-colliding Home bottom slide panel across Notepad & Fullscreen' },
          trackballCursorPlugins: { selector: '#trackballStage, #trackballOrb, .trackball-ring, .trackball-sphere, .trackball-core, .trackball-custom-img, #trackballRadial, #radialPluginsBtn, #radialSettingsBtn, #desktopCursor, #pluginViewerScrim, .plugin-viewer-header, #pluginViewerBack, #pluginViewerFullscreenBtn, #pluginIframe', description: 'Trackball orb/sphere/ring/custom image, Curved Radial Menu (+ Plugins & + Settings), Floating Desktop Cursor & HTML5 Plugin Fullscreen Viewer' },
          scrollbar: { selector: '.ice-scroll-rail, .ice-jump-btn, .ice-scrollbar, .ice-thumb, .ice-scroll-pill', description: 'Top/Bottom jump icon buttons, custom scrollbar rail, thumb & scroll index pill' },
          dialogsAndStudios: { selector: '#dialogScrim, .dialog-card, #dialogBackBtn, #dialogCloseX, .stealth-block, .split-org-block, .studio-tabs-3, .studio-tax-split, .studio-tax-block, .theme-studio-card, .combined-studio-card, .sound-studio-card, .studio-dock-6, .tax-act-btn, .apply-chk-btn, .chk-box, .action-hub-btn, .swap-row, .toggle-row, .lock-tile, #toast', description: 'Dialogs, Back/Close buttons, 3 Studios, Cards, Schedule buttons, Checkbox ticks, Action hubs, Reorder rows, Toggles, Lock tiles & Toasts' }
        },
        iconSlots: {
          note: 'Bottom + Note & card Note type badge (#btnAddNote svg)',
          article: 'Bottom + Article & card Article badge (#btnAddArticle svg)',
          folder: 'Bottom + Folder & Folder badge (#btnAddFolder svg)',
          file: 'Bottom + File & File attachment badge (#btnAddFile svg)',
          import: 'Bottom + Import button (#btnAddImport svg)',
          globe: 'Global search toggle inside Search bar (#universalSearchBtn svg)',
          fullscreen: 'Topbar, Notepad & Plugin Viewer Fullscreen buttons (#btnHomeFullscreen svg, #editorFullscreenBtn svg, #pluginViewerFullscreenBtn svg)',
          lock: 'Tools Desk Lock, Editor Lock & Locked badge (#btnLockNow svg)',
          refresh: 'Tools Desk & Editor Refresh icon (#btnRefresh svg, #editorRefreshBtn svg)',
          actions: 'Tools Desk Actions 3-dot icon (#btnQuickActions svg)',
          filter: 'Tools Desk Filter icon (#sortButton svg)',
          categories: 'Tools Desk Categories icon (#btnCatSection svg)',
          tags: 'Tools Desk Tags icon (#btnTagSection svg)',
          plugins: 'Curved Radial + Plugins button (#radialPluginsBtn svg)',
          settings: 'Curved Radial + Settings button (#radialSettingsBtn svg)'
        }
      },
      id: base.id || ('theme_' + uid()),
      name: sampleName || base.name || 'Custom Visual Theme',
      author: base.author || 'Unique Select Community',
      description: base.description || 'Created for Unique Select Notes 3.0.7 Visual Studio',
      category: base.category || 'Custom',
      tags: base.tags || 'cinema, animated, palette',
      subSection: base.subSection || '',
      baseMode: base.baseMode || state.prefs.theme || 'GLASS',
      accentHex: validHex(base.accentHex) || state.prefs.themeHex || DEFAULT_HEX,
      themeOpacity: typeof base.themeOpacity === 'number' ? base.themeOpacity : (state.prefs.themeOpacity || 82),
      scrollWidth: typeof base.scrollWidth === 'number' ? base.scrollWidth : (state.prefs.scrollWidth || 5),
      scrollOpacity: typeof base.scrollOpacity === 'number' ? base.scrollOpacity : (state.prefs.scrollOpacity || 55),
      animation: anim,
      media: med,
      tokens: clone(base.tokens || {
        appBg: '#0B1628',
        cardBg: 'rgba(16, 35, 61, 0.84)',
        cardBorder: 'rgba(56, 189, 248, 0.34)',
        panelBg: 'rgba(12, 26, 46, 0.94)',
        panelBorder: 'rgba(56, 189, 248, 0.42)',
        inputBg: 'rgba(18, 38, 66, 0.85)',
        textPrimary: '#F1F5F9',
        textSecondary: '#93C5FD',
        textOnAccent: '#041527',
        selectedFill: '#38BDF8',
        selectedBorder: '#FFFFFF',
        selectedText: '#041527',
        badgeBg: 'rgba(56, 189, 248, 0.18)',
        badgeText: '#E0F2FE',
        scrollbarThumb: '#38BDF8',
        scrollbarTrack: 'rgba(125, 211, 252, 0.14)'
      }),
      iconOverrides: clone(base.iconOverrides || {}),
      cssRules: String(base.cssRules || '')
    };
  }

  function buildOfficialCombinedSpecObj(sampleName, baseCmbObj) {
    var base = baseCmbObj || {};
    var vis = buildOfficialThemeSpecObj(sampleName || base.name || 'Combined Pack', base);
    var snd = clone((base.sounds || (state.prefs && state.prefs.sounds)) || { enabled: true, preset: 'crystal', volume: 70, map: {} });
    vis.format = 'unique-select-notes-combined';
    vis.studioKind = 'combined-theme-audio';
    vis.appVersion = '3.0.7';
    vis._documentation.guide = 'Unique Select Notes v3.0.7 Combined Theme + UI Audio + Background Media Map. Combines complete Visual Design tokens/animations/media + ALL ' + UI_SOUND_EVENTS.length + ' tiny element sound mappings & ambient audio.';
    vis._documentation.usnthemeZipLayout['sounds/'] = 'UI element audio files auto-mapped to ALL ' + UI_SOUND_EVENTS.length + ' UI_SOUND_EVENTS + bgAudio';
    vis._documentation.soundPresets = ['crystal', 'mechanical', 'soft', 'sci-fi', 'retro', 'none'];
    vis._documentation.soundEvents = UI_SOUND_EVENTS.map(function (ev) { return { key: ev[0], element: ev[1] }; });
    vis.sounds = snd;
    return vis;
  }

  function ensureTaxInStore(mode, namesCsv) {
    var priv = isPrivateActive();
    var parts = (mode === 'tags') ? splitTags(namesCsv || '') : (String(namesCsv || '').trim() ? [String(namesCsv || '').trim()] : []);
    for (var i = 0; i < parts.length; i++) {
      var o = getTaxMetaObj(mode, parts[i], priv);
      if (o && !o.assignedNumber) {
        var bkt = ensureTaxMetaStore()[taxMetaBucket(mode, priv)];
        o.assignedNumber = Object.keys(bkt).length;
      }
    }
  }

  function applyThemePackObj(th) {
    if (!th) return;
    if (th.baseMode) state.prefs.theme = th.baseMode;
    if (validHex(th.accentHex)) state.prefs.themeHex = validHex(th.accentHex);
    if (typeof th.themeOpacity === 'number') state.prefs.themeOpacity = th.themeOpacity;
    if (typeof th.scrollWidth === 'number') state.prefs.scrollWidth = th.scrollWidth;
    if (typeof th.scrollOpacity === 'number') state.prefs.scrollOpacity = th.scrollOpacity;
    state.prefs.themeAnim = clone(th.animation || { preset: 'none', speedSec: 4, customCss: '' });
    if (th.media && (th.media.path || th.media.dataUri) && th.media.kind && th.media.kind !== 'none') {
      state.prefs.ambience = state.prefs.ambience || defaultAmbienceObj();
      state.prefs.ambience.enabled = true;
      state.prefs.ambience.opacity = Math.max(15, Math.min(90, parseInt(th.media.opacity || 45, 10) || 45));
      if (audioMimeOrExt(th.media)) {
        state.prefs.ambience.audio = { path: th.media.path || '', dataUri: th.media.dataUri || '', name: th.media.name || (th.name + ' Audio'), mimeType: th.media.mimeType || 'audio/*' };
        state.prefs.ambience.audioPlaying = true;
      } else {
        var mObj = { path: th.media.path || '', dataUri: th.media.dataUri || '', name: th.media.name || (th.name + ' BG'), mimeType: th.media.mimeType || '' };
        state.prefs.ambience.image = th.media.kind === 'image' ? mObj : null;
        state.prefs.ambience.gif = th.media.kind === 'gif' ? mObj : null;
        state.prefs.ambience.video = th.media.kind === 'video' ? mObj : null;
      }
    }
    var extractedSnd = extractAudioBundleFromImport(th);
    if (extractedSnd) {
      state.prefs.sounds = extractedSnd;
      if (extractedSnd.bgAudio && (extractedSnd.bgAudio.path || extractedSnd.bgAudio.dataUri)) {
        state.prefs.ambience = state.prefs.ambience || defaultAmbienceObj();
        state.prefs.ambience.enabled = true;
        state.prefs.ambience.audio = clone(extractedSnd.bgAudio);
        state.prefs.ambience.audioPlaying = true;
      }
    }
    if (th.soundPackId) state.prefs.activeSoundPackId = th.soundPackId;
    state.prefs.activeThemeId = th.id || '';
    applyTheme(true);
    syncAmbienceDom();
    playUiSound('unlock');
    persist('Theme "' + (th.name || 'Pack') + '" applied.');
  }

  function ensureCombinedNumbers() {
    state.combinedThemes = state.combinedThemes || [];
    var used = {}, nextF = 1, arr = state.combinedThemes;
    for (var i = 0; i < arr.length; i++) {
      var n = arr[i].assignedNumber;
      if (typeof n === 'number' && n > 0 && !used[n]) used[n] = true;
      else arr[i].assignedNumber = null;
    }
    for (var j = 0; j < arr.length; j++) {
      if (!(typeof arr[j].assignedNumber === 'number' && arr[j].assignedNumber > 0)) {
        while (used[nextF]) nextF++;
        arr[j].assignedNumber = nextF; used[nextF] = true;
      }
    }
  }

  function swapCombinedNumber(cObj, targetNum) {
    ensureCombinedNumbers();
    var desired = (typeof targetNum === 'number' && targetNum > 0) ? targetNum : 1;
    var oldNum = cObj.assignedNumber, holder = null, arr = state.combinedThemes || [];
    for (var i = 0; i < arr.length; i++) {
      if (arr[i] !== cObj && arr[i].assignedNumber === desired) { holder = arr[i]; break; }
    }
    cObj.assignedNumber = desired;
    if (holder) holder.assignedNumber = (typeof oldNum === 'number' && oldNum > 0 && oldNum !== desired) ? oldNum : (arr.length + 1);
    cObj.updatedAt = now();
  }

  function applyCombinedPackObj(cmb) {
    if (!cmb) return;
    applyThemePackObj(cmb);
    state.prefs.activeCombinedId = cmb.id || '';
    persist('Combined pack "' + (cmb.name || 'Pack') + '" applied.');
  }

  function ingestImportedThemeJson(rawStr, opts) {
    try {
      var obj = JSON.parse(rawStr || '{}');
      var mode = (opts && opts.mode) ? opts.mode : ((opts && opts.soundsOnly) ? 'sounds' : '');
      var looksLikeSound = obj && (obj.format === 'unique-select-notes-soundpack' || (obj.sounds && typeof obj.sounds === 'object') || audioMimeOrExt(obj.media) || (obj.ambience && obj.ambience.audio));
      var looksLikeTheme = obj && (obj.format === 'unique-select-notes-theme' || obj.format === 'unique-select-notes-combined' || obj.accentHex || obj.baseMode || obj.tokens);
      if (!obj || (!looksLikeTheme && !looksLikeSound)) {
        showToast('Invalid theme / sound package JSON.'); return false;
      }
      var cat = String(obj.category || 'Imported').trim();
      var tags = String(obj.tags || '').trim();
      if (cat) ensureTaxInStore('categories', cat);
      if (tags) ensureTaxInStore('tags', tags);

      var extractedSnd = extractAudioBundleFromImport(obj);
      var hasImportedAudio = !!(extractedSnd && (Object.keys(extractedSnd.map || {}).length || extractedSnd.defaultAudio || extractedSnd.bgAudio || (obj.sounds && typeof obj.sounds === 'object')));
      if (mode === 'sounds' || (!looksLikeTheme && mode !== 'combined')) {
        var targetSndSub = (activeSoundSub && activeSoundSub !== '__all__' && activeSoundSub !== '__root__') ? activeSoundSub : null;
        var spDirect = upsertSoundPackFromSource(obj.name || 'Imported UI Sound', cat, tags, targetSndSub, extractedSnd, 'sound-import');
        if (!spDirect) {
          spDirect = upsertSoundPackFromSource(obj.name || 'Imported UI Sound', cat, tags, targetSndSub, { enabled: true, preset: 'crystal', volume: 70, map: {} }, 'sound-import');
        }
        applySoundPackObj(spDirect, false);
        return true;
      }

      if (mode === 'combined' || obj.format === 'unique-select-notes-combined' || hasImportedAudio) {
        var syncedSnd = hasImportedAudio ? upsertSoundPackFromSource((obj.name || 'Theme') + ' Sounds', cat, tags, null, extractedSnd, (mode === 'combined' || obj.format === 'unique-select-notes-combined') ? 'combined-import' : 'theme-import') : null;
        if (syncedSnd) state.prefs.activeSoundPackId = syncedSnd.id;
        if (mode === 'combined' || obj.format === 'unique-select-notes-combined') {
          var targetCmbSub = (activeCombinedSub && activeCombinedSub !== '__all__' && activeCombinedSub !== '__root__') ? activeCombinedSub : null;
          var cmb = {
            id: 'cmb_' + uid(),
            name: String(obj.name || 'Imported Combined Pack').slice(0, 50),
            author: String(obj.author || 'Imported').slice(0, 40),
            description: String(obj.description || '').slice(0, 120),
            category: cat, tags: tags, subSectionId: targetCmbSub,
            baseMode: (/^(DARK|FROST|GLASS|BW|LIGHT)$/.test(obj.baseMode) ? obj.baseMode : 'DARK'),
            accentHex: validHex(obj.accentHex) || DEFAULT_HEX,
            themeOpacity: Math.max(20, Math.min(100, parseInt(obj.themeOpacity || 82, 10) || 82)),
            scrollWidth: Math.max(3, Math.min(12, parseInt(obj.scrollWidth || 5, 10) || 5)),
            scrollOpacity: Math.max(20, Math.min(100, parseInt(obj.scrollOpacity || 55, 10) || 55)),
            animation: obj.animation || { preset: 'none', speedSec: 4, customCss: '' },
            media: obj.media || { kind: 'none', path: '', dataUri: '', name: '', opacity: 45 },
            tokens: obj.tokens || {}, iconOverrides: obj.iconOverrides || {}, cssRules: obj.cssRules || '',
            sounds: extractedSnd || { enabled: true, preset: 'crystal', volume: 70, map: {} },
            soundPackId: syncedSnd ? syncedSnd.id : '',
            appVersion: obj.appVersion || '3.0.7', assignedNumber: null, createdAt: now(), updatedAt: now()
          };
          state.combinedThemes = state.combinedThemes || [];
          ensureCombinedNumbers();
          cmb.assignedNumber = state.combinedThemes.length + 1;
          state.combinedThemes.unshift(cmb);
          applyCombinedPackObj(cmb);
          return true;
        }
        var targetSubWithSnd = (activeThemeSub && activeThemeSub !== '__all__' && activeThemeSub !== '__root__') ? activeThemeSub : null;
        var thWithSnd = {
          id: 'th_' + uid(),
          name: String(obj.name || 'Imported Theme').slice(0, 50),
          author: String(obj.author || 'Imported').slice(0, 40),
          description: String(obj.description || '').slice(0, 120),
          category: cat, tags: tags, subSectionId: targetSubWithSnd,
          baseMode: (/^(DARK|FROST|GLASS|BW|LIGHT)$/.test(obj.baseMode) ? obj.baseMode : 'DARK'),
          accentHex: validHex(obj.accentHex) || DEFAULT_HEX,
          themeOpacity: Math.max(20, Math.min(100, parseInt(obj.themeOpacity || 82, 10) || 82)),
          scrollWidth: Math.max(3, Math.min(12, parseInt(obj.scrollWidth || 5, 10) || 5)),
          scrollOpacity: Math.max(20, Math.min(100, parseInt(obj.scrollOpacity || 55, 10) || 55)),
          animation: obj.animation || { preset: 'none', speedSec: 4, customCss: '' },
          media: obj.media || { kind: 'none', path: '', dataUri: '', name: '', opacity: 45 },
          tokens: obj.tokens || {}, iconOverrides: obj.iconOverrides || {}, cssRules: obj.cssRules || '',
          sounds: extractedSnd, soundPackId: syncedSnd ? syncedSnd.id : '',
          appVersion: obj.appVersion || '3.0.7', assignedNumber: null, createdAt: now(), updatedAt: now()
        };
        state.themes = state.themes || [];
        ensureThemeNumbers();
        thWithSnd.assignedNumber = state.themes.length + 1;
        state.themes.unshift(thWithSnd);
        applyThemePackObj(thWithSnd);
        return true;
      }

      var targetSub = (activeThemeSub && activeThemeSub !== '__all__' && activeThemeSub !== '__root__') ? activeThemeSub : null;
      if (!targetSub && obj.subSection) {
        var subs = getSubsectionsFor('themes', isPrivateActive());
        for (var si = 0; si < subs.length; si++) {
          if (subs[si].name.toLowerCase() === String(obj.subSection).trim().toLowerCase()) { targetSub = subs[si].id; break; }
        }
      }
      var th = {
        id: 'th_' + uid(),
        name: String(obj.name || 'Imported Theme').slice(0, 50),
        author: String(obj.author || 'Imported').slice(0, 40),
        description: String(obj.description || '').slice(0, 120),
        category: cat, tags: tags, subSectionId: targetSub,
        baseMode: (/^(DARK|FROST|GLASS|BW|LIGHT)$/.test(obj.baseMode) ? obj.baseMode : 'DARK'),
        accentHex: validHex(obj.accentHex) || DEFAULT_HEX,
        themeOpacity: Math.max(20, Math.min(100, parseInt(obj.themeOpacity || 82, 10) || 82)),
        scrollWidth: Math.max(3, Math.min(12, parseInt(obj.scrollWidth || 5, 10) || 5)),
        scrollOpacity: Math.max(20, Math.min(100, parseInt(obj.scrollOpacity || 55, 10) || 55)),
        animation: obj.animation || { preset: 'none', speedSec: 4, customCss: '' },
        media: obj.media || { kind: 'none', path: '', dataUri: '', name: '', opacity: 45 },
        tokens: obj.tokens || {}, iconOverrides: obj.iconOverrides || {}, cssRules: obj.cssRules || '',
        appVersion: obj.appVersion || '3.0.7', assignedNumber: null, createdAt: now(), updatedAt: now()
      };
      state.themes = state.themes || [];
      ensureThemeNumbers();
      th.assignedNumber = state.themes.length + 1;
      state.themes.unshift(th);
      applyThemePackObj(th);
      return true;
    } catch (e) {
      showToast('Could not parse theme pack JSON.'); return false;
    }
  }

  var UI_SOUND_EVENTS = [
    ['tap', 'Tap / General Click'], ['open', 'Open Item / File'], ['save', 'Save / Persist'],
    ['delete', 'Delete / Trash'], ['lock', 'Lock Engaged'], ['unlock', 'Unlocked'],
    ['reorder', 'Reorder / Swap / Drop'], ['error', 'Error / Blocked'], ['notify', 'Alert / Timer / Reminder'],
    ['topbar_brand', 'Topbar App Brand Mark'], ['audio_toggle', 'Topbar Ambience Audio Pill'],
    ['space_exit', 'Topbar Private Exit Pill'], ['fullscreen_toggle', 'Home Fullscreen Icon'],
    ['space_pill', 'Overview Standard/Private Pill'], ['overview_stats', 'Overview Stat Blocks'],
    ['top_drawer_toggle', 'Top Slide Panel Handle'], ['folder_back', 'Folder Back Arrow Button'],
    ['section_reorder', 'Section Reorder Pill'],
    ['subsec_chip', 'Subsection Chip Pick'], ['subsec_add', 'Subsection + Add Button'],
    ['subsec_reorder', 'Subsection Reorder Button'], ['subsec_search', 'Subsection Quick Search / Dropdown'],
    ['sec_cat_chip', 'Section Category Pill'], ['sec_cat_add', 'Section + Category Button'], ['sec_cat_reorder', 'Section Category Reorder'],
    ['sec_tag_chip', 'Section Tag Pill'], ['sec_tag_add', 'Section + Tag Button'], ['sec_tag_reorder', 'Section Tag Reorder'],
    ['card_open', 'Card Body Tap'], ['card_menu', 'Card 3-Dot Menu Icon'], ['card_assign_num', 'Card # Count Pill'],
    ['card_select_chk', 'Card Selection Checkbox'],
    ['badge_pin', 'Pin Indicator Icon'], ['badge_notif', 'Notification Bell Badge'],
    ['badge_lock', 'Locked Item Badge'], ['badge_priv', 'Private Space Badge'],
    ['badge_draft', 'Draft Badge'], ['badge_type', 'Type / Extension / Origin Badge'],
    ['add_note', 'Bottom Dock + Note'], ['add_article', 'Bottom Dock + Article'],
    ['add_folder', 'Bottom Dock + Folder'], ['add_file', 'Bottom Dock + File'], ['add_import', 'Bottom Dock + Import'],
    ['sel_all', 'Select Bar All'], ['sel_export', 'Select Bar Export'],
    ['sel_actions', 'Select Bar Actions'], ['sel_delete', 'Select Bar Delete'], ['sel_done', 'Select Bar Done'],
    ['float_copy', 'Floating Copy Button'], ['float_move', 'Floating Move Button'],
    ['float_paste', 'Floating Paste Button'], ['float_clipboard', 'Floating Clipboard Button'],
    ['float_unarchive', 'Floating Extract / Unarchive Button'],
    ['select_toggle', 'Select Mode Toggle'], ['drawer_toggle', 'Bottom Slide Panel Handle'],
    ['filter', 'Filter Chips (All/Drafts/Hidden/Archive/Trash)'], ['search', 'Search Bar Input / Clear / Done'],
    ['search_global', 'Search Global Globe Button'], ['search_scope', 'Search Scope Dropdown'],
    ['nav_tab', 'Section Tabs (Notes/Articles/Pinned/Folders/Files/Settings)'],
    ['cat_section', 'Slide Desk Categories Tool'], ['tag_section', 'Slide Desk Tags Tool'],
    ['sort_filter', 'Slide Desk Filter Tool'], ['refresh', 'Slide Desk Refresh Icon'], ['quick_actions', 'Slide Desk Actions Tool'],
    ['menu', 'Action Hub Option Button'], ['move', 'Move / Folder Transfer'], ['export', 'Export / Backup Action'], ['share', 'Share Action'],
    ['ed_back', 'Notepad Back Button'], ['ed_fullscreen', 'Notepad Fullscreen Icon'],
    ['ed_export', 'Notepad Export Icon'], ['ed_share', 'Notepad Share Icon'],
    ['ed_folder_pick', 'Notepad Folder Picker'],
    ['ed_camera', 'Notepad Camera Icon'], ['ed_image', 'Notepad Image Icon'], ['ed_video', 'Notepad Video Icon'], ['ed_file', 'Notepad File Icon'],
    ['editor_format', 'Notepad Text Style (B/I/U/S/H/List)'], ['ed_link', 'Notepad Hyperlink Icon'],
    ['ed_paste_mode', 'Notepad Paste Rich/Plain Button'], ['editor_html', 'Notepad <> HTML Toggle'],
    ['ed_space', 'Notepad Space Icon'], ['ed_pin', 'Notepad Pin Icon'], ['ed_timer', 'Notepad Timer Icon'],
    ['ed_ambience', 'Notepad Ambience Icon'], ['ed_cover', 'Notepad Cover Icon'], ['ed_refresh', 'Notepad Refresh Icon'],
    ['ed_lock', 'Notepad Lock Icon'], ['ed_more', 'Notepad More (...) Icon'], ['ed_save', 'Notepad Save Check Button'],
    ['dialog_back', 'Dialog Back Arrow'], ['dialog_close', 'Dialog Close X'],
    ['dialog_confirm', 'Dialog Confirm / Primary'], ['dialog_cancel', 'Dialog Cancel Button'],
    ['scroll_jump', 'Scrollbar Top/Bottom Jump Icon'],
    ['trackball_tap', 'Trackball Cursor Click'], ['trackball_longpress', 'Trackball Long-Press Curved Menu'],
    ['radial_item', 'Curved Radial (+ Plugins / + Settings)'],
    ['plugin_open', 'Launch HTML5 Plugin / Game'], ['plugin_fullscreen', 'Plugin Viewer Fullscreen Icon']
  ];

  function buildStudioFilterMeta(list, secKey, subFilterVal, catQuery, tagQuery) {
    ensureTaxMetaStore();
    var cats = {}, tags = {}, priv = isPrivateActive();
    var tm = state.taxMeta || {}, catStore = tm[taxMetaBucket('categories', priv)] || {}, tagStore = tm[taxMetaBucket('tags', priv)] || {};
    Object.keys(catStore).forEach(function (ck) { if (catStore[ck] && catStore[ck].name) cats[catStore[ck].name] = 0; });
    Object.keys(tagStore).forEach(function (tk) { if (tagStore[tk] && tagStore[tk].name) tags[tagStore[tk].name] = 0; });
    for (var i = 0; i < list.length; i++) {
      var ti = list[i];
      if (ti.category) cats[ti.category] = (cats[ti.category] || 0) + 1;
      var tgs = splitTags(ti.tags || '');
      for (var g = 0; g < tgs.length; g++) tags[tgs[g]] = (tags[tgs[g]] || 0) + 1;
    }
    var cq = String(catQuery || '').trim().toLowerCase(), tq = String(tagQuery || '').trim().toLowerCase();
    var subs = getSubsectionsFor(secKey, priv);
    var catOpts = '<option value="">All Categories (' + Object.keys(cats).length + ')</option>';
    Object.keys(cats).sort().forEach(function (c) {
      if (cq && c.toLowerCase().indexOf(cq) < 0) return;
      catOpts += '<option value="' + esc(c) + '">' + esc(c) + ' (' + cats[c] + ')</option>';
    });
    var tagOpts = '<option value="">All Tags (' + Object.keys(tags).length + ')</option>';
    Object.keys(tags).sort().forEach(function (tg) {
      if (tq && tg.toLowerCase().indexOf(tq) < 0) return;
      tagOpts += '<option value="' + esc(tg) + '">#' + esc(tg) + ' (' + tags[tg] + ')</option>';
    });
    var subOpts = '<option value="__all__">All Subsections</option>' + buildSubsecQuickOptionsHtml(secKey, priv, subFilterVal, '').replace(/<option value="__all__">.*?<\/option>/, '');
    return { cats: cats, tags: tags, subs: subs, catOpts: catOpts, tagOpts: tagOpts, subOpts: subOpts };
  }

  function studioTabsHtml(which) {
    return '<div class="studio-tabs-3">' +
      '<button type="button" class="subtab-btn' + (which === 'sounds' ? ' active' : '') + '" data-st-tab="sounds">UI Sounds</button>' +
      '<button type="button" class="subtab-btn' + (which === 'visual' ? ' active' : '') + '" data-st-tab="visual">Themes</button>' +
      '<button type="button" class="subtab-btn' + (which === 'combined' ? ' active' : '') + '" data-st-tab="combined">Combined</button>' +
    '</div>';
  }

  function wireStudioTabs() {
    var tabs = $$('[data-st-tab]');
    for (var i = 0; i < tabs.length; i++) tabs[i].onclick = function () {
      var w = this.getAttribute('data-st-tab');
      if (w === 'visual') openThemeStudioDialog();
      else if (w === 'combined') openCombinedStudioDialog();
      else openThemeSoundsDialog();
    };
  }

  function buildStudioCatTagSplitHtml(pfx, meta, catQ, tagQ, subSelHtml) {
    return '<div class="studio-tax-split">' +
      '<div class="studio-tax-block">' +
        '<div class="dialog-label" style="margin:0 0 3px">CATEGORIES (' + Object.keys(meta.cats).length + ')</div>' +
        '<input class="dialog-input" id="' + pfx + 'CatSearchInp" placeholder="Search category..." value="' + esc(catQ || '') + '" autocomplete="off">' +
        '<select class="tax-select" id="' + pfx + 'CatSel">' + meta.catOpts + '</select>' +
      '</div>' +
      '<div class="studio-tax-block">' +
        '<div class="dialog-label" style="margin:0 0 3px">TAGS (' + Object.keys(meta.tags).length + ')</div>' +
        '<input class="dialog-input" id="' + pfx + 'TagSearchInp" placeholder="Search tag..." value="' + esc(tagQ || '') + '" autocomplete="off">' +
        '<select class="tax-select" id="' + pfx + 'TagSel">' + meta.tagOpts + '</select>' +
      '</div>' +
    '</div>' + (meta.subs.length ? ('<select class="tax-select" id="' + pfx + 'SubSel" style="margin:4px 0 0">' + meta.subOpts + '</select>') : '') + (subSelHtml || '');
  }

  function renderApplyCheckboxBtn(attrName, id, isAct) {
    return '<button type="button" class="tax-act-btn apply-chk-btn' + (isAct ? ' active-opt' : '') + '" ' + attrName + '="' + esc(id) + '">' +
      '<span class="chk-box' + (isAct ? ' checked' : '') + '">' + (isAct ? '&#10003;' : '') + '</span>' +
      '<span>' + (isAct ? 'Active' : 'Apply') + '</span></button>';
  }

  function buildOfficialSoundSpecObj(sampleName, baseSp) {
    var base = baseSp || {};
    var curSnd = state.prefs && state.prefs.sounds ? state.prefs.sounds : { enabled: true, preset: 'crystal', volume: 70, map: {} };
    var sndBlock = {
      enabled: base.enabled !== undefined ? !!base.enabled : (curSnd.enabled !== false),
      preset: base.preset || curSnd.preset || 'crystal',
      volume: typeof base.volume === 'number' ? base.volume : (curSnd.volume || 70),
      map: clone(base.map || curSnd.map || {}),
      defaultAudio: base.defaultAudio ? clone(base.defaultAudio) : (curSnd.defaultAudio ? clone(curSnd.defaultAudio) : null),
      bgAudio: base.bgAudio ? clone(base.bgAudio) : (curSnd.bgAudio ? clone(curSnd.bgAudio) : null)
    };
    return {
      format: 'unique-select-notes-soundpack',
      schemaVersion: 4,
      appVersion: '3.0.7',
      studioKind: 'ui-sounds',
      _documentation: {
        guide: 'Complete UI Sounds Library & Package Map for Unique Select Notes v3.0.7. Assign synthesized presets or custom audio files (.mp3/.wav/.ogg/.m4a or base64 dataUri) to ANY of all ' + UI_SOUND_EVENTS.length + ' UI element/badge/indicator sound events or bgAudio.',
        usnthemeZipLayout: {
          'manifest.json': 'Sound pack manifest with sounds.preset, sounds.volume, sounds.map, sounds.defaultAudio & sounds.bgAudio',
          'sounds/': 'Audio files named <eventKey>_<file>.mp3/.wav/.ogg for auto-mapping on import'
        },
        soundPresets: ['crystal', 'mechanical', 'soft', 'sci-fi', 'retro', 'none'],
        soundEvents: UI_SOUND_EVENTS.map(function (ev) { return { key: ev[0], element: ev[1] }; })
      },
      id: base.id || ('snd_' + uid()),
      name: sampleName || base.name || 'Custom Sound Blueprint',
      category: base.category || 'Custom',
      tags: base.tags || 'ui, tactile, sfx',
      subSection: base.subSection || '',
      sounds: sndBlock
    };
  }

  function formatPackScheduleBadge(pack) {
    var sc = pack && pack.schedule;
    if (!sc || !sc.mode || sc.mode === 'off') return '';
    if (sc.mode === 'daily') return ' · Auto Daily ' + (sc.time || '08:00');
    if (sc.mode === 'once') return ' · Auto ' + (sc.date || '') + ' ' + (sc.time || '');
    return '';
  }

  function openStudioScheduleDialog(kind, pack, onDone) {
    if (!pack) return;
    var sc = pack.schedule || { mode: 'off', date: todayDateKey(), time: '08:00', lastFiredKey: '' };
    var body =
      '<p class="dialog-copy">Automatically activate <b>' + esc(pack.name || 'Pack') + '</b> at a specific Date &amp; Time or Daily Schedule.</p>' +
      '<label class="dialog-label">Schedule Mode</label>' +
      '<select class="dialog-select" id="packSchedMode"><option value="off">Off (Manual Only)</option><option value="once">Specific Date &amp; Time</option><option value="daily">Daily at Time</option></select>' +
      '<div class="row-2" id="packSchedDateRow">' +
        '<div id="packSchedDateWrap"><label class="dialog-label">Date</label><input class="dialog-input" id="packSchedDate" type="date" value="' + esc(sc.date || todayDateKey()) + '"></div>' +
        '<div><label class="dialog-label">Time (HH:MM)</label><input class="dialog-input" id="packSchedTime" type="time" value="' + esc(sc.time || '08:00') + '"></div>' +
      '</div>';
    showDialog({
      dialogId: 'pack-sched:' + kind + ':' + pack.id,
      icon: '&#9200;', eyebrow: 'AUTO ACTIVATE SCHEDULE', title: 'Schedule · ' + (pack.name || 'Pack'), body: body,
      actions: [
        { label: 'Cancel', onClick: function () { closeDialog(); if (onDone) onDone(); } },
        { label: 'Save Schedule', primary: true, onClick: function () {
          var m = $('#packSchedMode').value || 'off';
          var d = ($('#packSchedDate') ? $('#packSchedDate').value : '') || todayDateKey();
          var tVal = ($('#packSchedTime') ? $('#packSchedTime').value : '') || '08:00';
          pack.schedule = { mode: m, date: d, time: tVal, lastFiredKey: '' };
          pack.updatedAt = now();
          closeDialog();
          persist(m === 'off' ? 'Schedule cleared.' : ('Scheduled ' + (m === 'daily' ? ('daily at ' + tVal) : (d + ' ' + tVal)) + '.'));
          if (onDone) onDone();
        } }
      ]
    });
    function syncSchedVis() {
      var v = $('#packSchedMode').value;
      if ($('#packSchedDateRow')) $('#packSchedDateRow').classList.toggle('hidden', v === 'off');
      if ($('#packSchedDateWrap')) $('#packSchedDateWrap').classList.toggle('hidden', v !== 'once');
    }
    $('#packSchedMode').value = sc.mode || 'off';
    syncSchedVis();
    $('#packSchedMode').onchange = syncSchedVis;
  }

  function padTwoDigits(n) { return n < 10 ? ('0' + n) : String(n); }

  function checkThemeSchedules() {
    var dObj = new Date();
    var yyyy = dObj.getFullYear(), mm = padTwoDigits(dObj.getMonth() + 1), dd = padTwoDigits(dObj.getDate());
    var todayStr = yyyy + '-' + mm + '-' + dd;
    var hh = padTwoDigits(dObj.getHours()), mi = padTwoDigits(dObj.getMinutes());
    var curHm = hh + ':' + mi;

    function scan(list, applyFn) {
      if (!list || !list.length) return;
      for (var i = 0; i < list.length; i++) {
        var pk = list[i], sc = pk && pk.schedule;
        if (!sc || !sc.mode || sc.mode === 'off') continue;
        var tTarget = sc.time || '00:00';
        if (sc.mode === 'once') {
          var targetKey = (sc.date || '') + 'T' + tTarget;
          if (!sc.date || sc.date > todayStr) continue;
          if (sc.date === todayStr && curHm < tTarget) continue;
          if (sc.lastFiredKey === targetKey) continue;
          sc.lastFiredKey = targetKey;
          sc.mode = 'off';
          applyFn(pk);
          return;
        }
        if (sc.mode === 'daily') {
          var dayKey = todayStr + '@' + tTarget;
          if (curHm === tTarget && sc.lastFiredKey !== dayKey) {
            sc.lastFiredKey = dayKey;
            applyFn(pk);
            return;
          }
        }
      }
    }
    scan(state.combinedThemes, function (cb) { applyCombinedPackObj(cb); });
    scan(state.themes, function (th) { applyThemePackObj(th); });
    scan(state.soundPacks, function (sp) { applySoundPackObj(sp, false); });
  }

  function openSoundPackEditorDialog(spObj) {
    if (!spObj) return;
    pendingSoundPackEditId = spObj.id;
    var priv = isPrivateActive();
    var subs = getSubsectionsFor('sounds', priv);
    var tm = ensureTaxMetaStore(), catBkt = tm[taxMetaBucket('categories', priv)] || {};
    var catKeys = Object.keys(catBkt).sort();
    var catPickOpts = '<option value="">-- Category --</option>';
    for (var ci = 0; ci < catKeys.length; ci++) catPickOpts += '<option value="' + esc(catBkt[catKeys[ci]].name || catKeys[ci]) + '">' + esc(catBkt[catKeys[ci]].name || catKeys[ci]) + '</option>';
    var subOpts = '<option value="">None (Root)</option>';
    for (var si = 0; si < subs.length; si++) subOpts += '<option value="' + esc(subs[si].id) + '">#' + (subs[si].order || (si + 1)) + ' ' + esc(subs[si].name) + '</option>';

    spObj.map = spObj.map || {};
    function renderSpeRows(q) {
      var ql = String(q || '').trim().toLowerCase(), mr = '';
      for (var i = 0; i < UI_SOUND_EVENTS.length; i++) {
        var k = UI_SOUND_EVENTS[i][0], lbl = UI_SOUND_EVENTS[i][1], cur = spObj.map[k];
        if (ql && (k + ' ' + lbl + ' ' + (cur && cur.name ? cur.name : '')).toLowerCase().indexOf(ql) < 0) continue;
        mr += '<div class="swap-row"><div class="swap-row-main"><span class="swap-title">' + esc(lbl) +
          (cur && cur.name ? (' <b style="opacity:0.8">(' + esc(cur.name) + ')</b>') : ' (Synth Preset)') + '</span></div>' +
          '<div class="swap-btns"><button type="button" data-spev-test="' + k + '">&#9654;</button>' +
          '<button type="button" data-spev-pick="' + k + '">File</button>' +
          (cur ? '<button type="button" class="danger" data-spev-clr="' + k + '">&times;</button>' : '') + '</div></div>';
      }
      return mr || '<p class="dialog-copy">No matching UI element sound.</p>';
    }
    var bgLbl = (spObj.bgAudio && spObj.bgAudio.name) ? spObj.bgAudio.name : 'None';

    var body =
      '<div class="compact-form">' +
      '<div class="row-2"><input class="dialog-input" id="speName" value="' + esc(spObj.name || '') + '" placeholder="Sound Pack Name">' +
      '<select class="tax-select" id="speSubSel">' + subOpts + '</select></div>' +
      '<div class="row-2"><input class="dialog-input" id="speCat" value="' + esc(spObj.category || '') + '" placeholder="Category">' +
      '<select class="tax-select" id="speCatQuick">' + catPickOpts + '</select></div>' +
      '<input class="dialog-input" id="speTags" value="' + esc(spObj.tags || '') + '" placeholder="Tags (comma separated)">' +
      '<div class="row-2"><select class="tax-select" id="spePresetSel"><option value="crystal">Crystal Glass</option><option value="mechanical">Mechanical Tactile</option><option value="soft">Soft Minimal</option><option value="sci-fi">Sci-Fi Synth</option><option value="retro">Retro Chime</option><option value="none">Silent</option></select>' +
      '<input class="dialog-input" id="speVolInp" type="number" min="10" max="100" step="5" value="' + esc(spObj.volume || 70) + '" placeholder="Volume %"></div>' +
      '<div class="split-org-block"><div class="split-org-head"><span>ELEMENT &amp; BG AUDIO (' + Object.keys(spObj.map).length + '/' + UI_SOUND_EVENTS.length + ')</span><span>BG: ' + esc(bgLbl) + '</span></div>' +
        '<input class="dialog-input" id="speEvSearchInp" placeholder="Search all ' + UI_SOUND_EVENTS.length + ' UI elements, icons, indicators..." style="margin-bottom:5px">' +
        '<div class="trash-folder-list" id="speRowsList" style="max-height:28vh">' + renderSpeRows('') + '</div>' +
      '</div></div>';

    showDialog({
      dialogId: 'sound-pack-editor',
      reopen: function () { openSoundPackEditorDialog(spObj); },
      icon: '&#9835;', eyebrow: 'EDIT SOUND PACK & AUDIO', title: 'Edit · ' + (spObj.name || 'Sound Pack'), wide: true, body: body,
      actions: [
        { label: 'Themes', onClick: function () { pendingSoundPackEditId = ''; openThemeStudioDialog(); } },
        { label: 'Cancel', onClick: function () { pendingSoundPackEditId = ''; openThemeSoundsDialog(); } },
        { label: 'Save & Apply', primary: true, onClick: function () {
          spObj.name = ($('#speName').value || '').trim() || spObj.name;
          spObj.category = ($('#speCat').value || '').trim() || 'Custom';
          spObj.tags = ($('#speTags').value || '').trim();
          spObj.subSectionId = $('#speSubSel').value || null;
          spObj.preset = $('#spePresetSel').value || 'crystal';
          spObj.volume = Math.max(10, Math.min(100, parseInt($('#speVolInp').value, 10) || 70));
          ensureTaxInStore('categories', spObj.category);
          if (spObj.tags) ensureTaxInStore('tags', spObj.tags);
          pendingSoundPackEditId = '';
          spObj.updatedAt = now();
          applySoundPackObj(spObj, false);
          openThemeSoundsDialog();
        } }
      ]
    });
    if ($('#speSubSel')) $('#speSubSel').value = spObj.subSectionId || '';
    if ($('#spePresetSel')) $('#spePresetSel').value = spObj.preset || 'crystal';
    if ($('#speCatQuick')) $('#speCatQuick').onchange = function () { if (this.value) $('#speCat').value = this.value; };
    function bindSpeRowButtons() {
      var evT = $$('[data-spev-test]'); for (var t0 = 0; t0 < evT.length; t0++) evT[t0].onclick = function () {
        var evK = this.getAttribute('data-spev-test');
        var prevSnd = clone(state.prefs.sounds || {});
        state.prefs.sounds = { enabled: true, preset: $('#spePresetSel').value || 'crystal', volume: parseInt($('#speVolInp').value, 10) || 70, map: spObj.map || {}, defaultAudio: spObj.defaultAudio || null };
        playUiSound(evK);
        state.prefs.sounds = prevSnd;
      };
      var evP = $$('[data-spev-pick]'); for (var p0 = 0; p0 < evP.length; p0++) evP[p0].onclick = function () {
        pendingSoundEventKey = this.getAttribute('data-spev-pick');
        pendingSoundAttachPackId = spObj.id;
        pendingAttachmentKind = 'theme-audio';
        if (hasNative()) window.NativeNotes.chooseAttachment('theme-audio');
      };
      var evC = $$('[data-spev-clr]'); for (var c0 = 0; c0 < evC.length; c0++) evC[c0].onclick = function () {
        if (spObj.map) delete spObj.map[this.getAttribute('data-spev-clr')];
        openSoundPackEditorDialog(spObj);
      };
    }
    bindSpeRowButtons();
    if ($('#speEvSearchInp')) $('#speEvSearchInp').oninput = function () {
      var rl = $('#speRowsList');
      if (rl) { rl.innerHTML = renderSpeRows(this.value); bindSpeRowButtons(); }
    };
  }

  function openReorderSoundPacksDialog() {
    ensureSoundPackNumbers();
    var sortDir = reorderSortDir.soundPacks || 'asc';
    var list = (state.soundPacks || []).slice().sort(function (a, b) {
      return sortDir === 'desc' ? ((b.assignedNumber || 0) - (a.assignedNumber || 0)) : ((a.assignedNumber || 0) - (b.assignedNumber || 0));
    });
    var rows = '';
    for (var k = 0; k < list.length; k++) {
      var sp = list[k], pickedCls = swapPickedId === sp.id ? ' swap-picked' : '';
      rows += '<div class="swap-row' + pickedCls + '" data-spswap-pick="' + esc(sp.id) + '" data-rsearch="' + esc('#' + sp.assignedNumber + ' ' + sp.name + ' ' + (sp.category || '') + ' ' + (sp.tags || '')) + '">' +
        '<div class="swap-row-main"><span class="drag-grip" data-drag-grip="1" title="Drag to reorder">&#8942;&#8942;</span><span class="swap-rank">#' + sp.assignedNumber + '</span>' +
        '<input type="number" min="1" class="reorder-pos-inp" data-rpos-key="' + esc(sp.id) + '" value="' + sp.assignedNumber + '" title="Enter position">' +
        '<span class="swap-title">' + esc(sp.name) + '</span></div>' +
        '<div class="swap-btns"><button type="button" data-spswap-up="' + esc(sp.id) + '">&#9650;</button><button type="button" data-spswap-dn="' + esc(sp.id) + '">&#9660;</button></div></div>';
    }
    showDialog({
      dialogId: 'reorder-soundpacks',
      reopen: openReorderSoundPacksDialog,
      icon: '&#8645;', eyebrow: 'UI SOUNDS REORDER', title: 'Reorder Sound Packs',
      body: buildReorderToolbarHtml('sp', sortDir) + '<div class="trash-folder-list" id="soundReorderList">' + (rows || '<p class="dialog-copy">No saved sound packs yet.</p>') + '</div>',
      actions: [{ label: 'Done', primary: true, onClick: function () { swapPickedId = null; closeDialog(); persist('Sound pack order saved.'); openThemeSoundsDialog(); } }]
    });
    wireDragReorder('#soundReorderList', '[data-spswap-pick]', function (fIdx, tIdx) {
      var mv = list.splice(fIdx, 1)[0]; list.splice(tIdx, 0, mv);
      for (var i = 0; i < list.length; i++) list[i].assignedNumber = i + 1;
      reorderSortDir.soundPacks = 'asc'; swapPickedId = null; openReorderSoundPacksDialog();
    });
    wireReorderToolbar('sp', '#soundReorderList', '[data-spswap-pick]', function (dir) {
      reorderSortDir.soundPacks = dir; openReorderSoundPacksDialog();
    }, function (spId, pos) {
      var ob = null; for (var i = 0; i < list.length; i++) if (list[i].id === spId) { ob = list[i]; break; }
      if (ob) { swapSoundPackNumber(ob, pos); reorderSortDir.soundPacks = 'asc'; playUiSound('reorder'); }
      openReorderSoundPacksDialog();
    });
    function byId(id) { for (var i = 0; i < list.length; i++) if (list[i].id === id) return list[i]; return null; }
    function swpS(a, b) { var x = byId(a), y = byId(b); if (!x || !y) return; var tmp = x.assignedNumber; x.assignedNumber = y.assignedNumber; y.assignedNumber = tmp; }
    var picks = $$('[data-spswap-pick]');
    for (var p = 0; p < picks.length; p++) picks[p].onclick = function (e) {
      if (e.target.tagName === 'BUTTON' || e.target.tagName === 'INPUT') return;
      var k = this.getAttribute('data-spswap-pick');
      swapPickedId = (!swapPickedId ? k : (swapPickedId === k ? null : (swpS(swapPickedId, k), null)));
      openReorderSoundPacksDialog();
    };
    var ups = $$('[data-spswap-up]'); for (var u = 0; u < ups.length; u++) ups[u].onclick = function (e) {
      e.stopPropagation(); var k = this.getAttribute('data-spswap-up');
      for (var i = 1; i < list.length; i++) if (list[i].id === k) { swpS(k, list[i - 1].id); break; }
      openReorderSoundPacksDialog();
    };
    var dns = $$('[data-spswap-dn]'); for (var d = 0; d < dns.length; d++) dns[d].onclick = function (e) {
      e.stopPropagation(); var k = this.getAttribute('data-spswap-dn');
      for (var i = 0; i < list.length - 1; i++) if (list[i].id === k) { swpS(k, list[i + 1].id); break; }
      openReorderSoundPacksDialog();
    };
  }

  function openThemeSoundsDialog() {
    ensureSoundPackNumbers();
    state.prefs.sounds = state.prefs.sounds || { enabled: true, preset: 'crystal', volume: 70, map: {} };
    var snd = state.prefs.sounds, allPacks = state.soundPacks || [];
    var meta = buildStudioFilterMeta(allPacks, 'sounds', activeSoundSub, activeSoundCatQ, activeSoundTagQ);

    function renderSoundCards() {
      var ql = String(activeSoundQuery || '').trim().toLowerCase(), h = '';
      for (var k = 0; k < allPacks.length; k++) {
        var sp = allPacks[k];
        if (activeSoundCat && (sp.category || '').toLowerCase() !== activeSoundCat.toLowerCase()) continue;
        if (activeSoundTag && splitTags(sp.tags || '').map(function (x) { return x.toLowerCase(); }).indexOf(activeSoundTag.toLowerCase()) < 0) continue;
        if (activeSoundSub && activeSoundSub !== '__all__' && sp.subSectionId !== activeSoundSub) continue;
        var searchBlob = ('#' + sp.assignedNumber + ' ' + sp.name + ' ' + (sp.category || '') + ' ' + (sp.tags || '') + ' ' + (sp.preset || '')).toLowerCase();
        if (ql && searchBlob.indexOf(ql) < 0) continue;
        var isAct = state.prefs.activeSoundPackId === sp.id;
        var evCount = sp.map ? Object.keys(sp.map).length : 0;
        var extraLbl = (evCount ? (' · ' + evCount + ' SFX') : '') + (sp.bgAudio ? ' · Audio Media' : (sp.defaultAudio ? ' · Default Audio' : '')) + formatPackScheduleBadge(sp);
        h += '<div class="sound-studio-card' + (isAct ? ' active' : '') + '">' +
          '<div class="theme-card-head"><div class="swap-row-main">' +
          '<button type="button" class="badge num-btn" data-sp-num="' + esc(sp.id) + '" style="margin-right:6px">#' + sp.assignedNumber + '</button>' +
          '<div><div class="swap-title">' + esc(sp.name) + '</div><div class="dialog-copy" style="margin:0">' + esc((sp.preset || 'crystal') + ' · ' + (sp.volume || 70) + '%' + (sp.category ? ' · ' + sp.category : '') + (sp.tags ? ' · #' + sp.tags : '') + extraLbl) + '</div></div></div>' +
          renderApplyCheckboxBtn('data-sp-apply', sp.id, isAct) + '</div>' +
          '<div class="theme-card-acts">' +
            '<button type="button" class="tax-act-btn" data-sp-test="' + esc(sp.id) + '">&#9654; Test</button>' +
            '<button type="button" class="tax-act-btn" data-sp-edit="' + esc(sp.id) + '">Edit / Audio</button>' +
            '<button type="button" class="tax-act-btn" data-sp-sched="' + esc(sp.id) + '">&#9200; Schedule</button>' +
            '<button type="button" class="tax-act-btn" data-sp-exp="' + esc(sp.id) + '">Export Pack</button>' +
            '<button type="button" class="tax-act-btn danger" data-sp-del="' + esc(sp.id) + '">Delete</button>' +
          '</div></div>';
      }
      return h || '<p class="dialog-copy">No saved UI sound packs yet. Tap Save, Import a sound theme, or tap Elements to map any of ' + UI_SOUND_EVENTS.length + ' UI elements.</p>';
    }

    var curCustomCount = snd.map ? Object.keys(snd.map).length : 0;
    var body =
      '<div class="compact-form">' + studioTabsHtml('sounds') +
      '<div class="stealth-block"><div class="split-org-head"><span>SOUND ACTIONS (EXCLUSIVE UI SOUNDS)</span><span>' + allPacks.length + ' PACKS · ' + curCustomCount + ' MAPPED</span></div>' +
        '<div class="studio-dock-6">' +
          '<button class="act5-btn" id="spSaveCurBtn" title="Save Current Sound Pack">' + SVG_PLUS + '<span>Save</span></button>' +
          '<button class="act5-btn" id="spAddCatBtn" title="Add Category">' + SVG_CAT + '<span>+ Category</span></button>' +
          '<button class="act5-btn" id="spAddTagBtn" title="Add Tag">' + SVG_TAG + '<span>+ Tag</span></button>' +
          '<button class="act5-btn" id="spAddSubBtn" title="Add Subsection">' + SVG_FOLDER + '<span>+ Subsection</span></button>' +
          '<button class="act5-btn" id="spMapBtn" title="Download UI Sounds Map">' + SVG_EXP + '<span>Sound Map</span></button>' +
          '<button class="act5-btn" id="spImportBtn" title="Import UI Sound Package">' + SVG_FILE + '<span>Import</span></button>' +
        '</div>' +
      '</div>' +
      '<div class="stealth-block">' +
        '<label class="toggle-row" style="margin-bottom:5px;padding:6px 8px"><span>Enable App UI Sounds</span><input type="checkbox" id="sndOnChk"' + (snd.enabled ? ' checked' : '') + '></label>' +
        '<div class="row-2" style="margin-bottom:0">' +
          '<select class="tax-select" id="sndPresetSel" style="margin:0"><option value="crystal">Crystal Glass</option><option value="mechanical">Mechanical Tactile</option><option value="soft">Soft Minimal</option><option value="sci-fi">Sci-Fi Synth</option><option value="retro">Retro Chime</option><option value="none">Silent</option></select>' +
          '<div class="reorder-toolbar" style="margin:0"><input id="sndVolRng" type="range" min="10" max="100" step="5" value="' + (snd.volume || 70) + '" style="flex:1"><button type="button" class="tax-act-btn" id="sndEngineEditBtn" style="flex:0 0 auto;min-height:31px;padding:0 8px">&#9654; ' + UI_SOUND_EVENTS.length + ' Elements (' + curCustomCount + ')</button></div>' +
        '</div>' +
      '</div>' +
      '<div class="stealth-block"><div class="reorder-toolbar" style="margin-bottom:5px">' +
          '<input class="dialog-input" id="spQueryInp" placeholder="Search sound pack, #, keyword" value="' + esc(activeSoundQuery) + '">' +
          '<button type="button" class="reorder-sort-btn reorder-pill-btn' + (activeDialogTriggerId === 'spReorderBtn' ? ' active' : '') + '" id="spReorderBtn">&#8645; Order</button>' +
        '</div>' +
        buildStudioCatTagSplitHtml('sp', meta, activeSoundCatQ, activeSoundTagQ, '') +
      '</div>' +
      '<div class="trash-folder-list studio-card-list" id="spCardsList">' + renderSoundCards() + '</div>' +
      '</div>';

    showDialog({
      dialogId: 'theme-sounds',
      reopen: openThemeSoundsDialog,
      icon: '&#9835;', eyebrow: 'UI SOUNDS STUDIO · v3.0.7', title: 'UI Sounds Library & Studio', wide: true, body: body,
      actions: [
        { label: 'Save Engine', primary: true, onClick: function () {
          snd.enabled = !!$('#sndOnChk').checked;
          snd.preset = $('#sndPresetSel').value;
          snd.volume = parseInt($('#sndVolRng').value, 10) || 70;
          closeDialog(); persist('UI sounds updated.');
        } },
        { label: 'Done', onClick: closeDialog }
      ]
    });
    wireStudioTabs();
    function bindSoundCards() {
      var spApp = $$('[data-sp-apply]'); for (var a0 = 0; a0 < spApp.length; a0++) spApp[a0].onclick = function () {
        var id = this.getAttribute('data-sp-apply');
        for (var i = 0; i < state.soundPacks.length; i++) if (state.soundPacks[i].id === id) { applySoundPackObj(state.soundPacks[i]); openThemeSoundsDialog(); return; }
      };
      var spTst = $$('[data-sp-test]'); for (var t1 = 0; t1 < spTst.length; t1++) spTst[t1].onclick = function () {
        var id = this.getAttribute('data-sp-test');
        for (var i = 0; i < state.soundPacks.length; i++) if (state.soundPacks[i].id === id) {
          var p0 = state.soundPacks[i], saved = clone(state.prefs.sounds || {});
          state.prefs.sounds = { enabled: true, preset: p0.preset || 'crystal', volume: p0.volume || 70, map: p0.map || {}, defaultAudio: p0.defaultAudio || null };
          playUiSound('tap');
          state.prefs.sounds = saved;
          return;
        }
      };
      var spEd = $$('[data-sp-edit]'); for (var e0 = 0; e0 < spEd.length; e0++) spEd[e0].onclick = function () {
        var id = this.getAttribute('data-sp-edit');
        for (var i = 0; i < state.soundPacks.length; i++) if (state.soundPacks[i].id === id) { openSoundPackEditorDialog(state.soundPacks[i]); return; }
      };
      var spSc = $$('[data-sp-sched]'); for (var s0 = 0; s0 < spSc.length; s0++) spSc[s0].onclick = function () {
        var id = this.getAttribute('data-sp-sched');
        for (var i = 0; i < state.soundPacks.length; i++) if (state.soundPacks[i].id === id) { openStudioScheduleDialog('sound', state.soundPacks[i], openThemeSoundsDialog); return; }
      };
      var spNum = $$('[data-sp-num]'); for (var n0 = 0; n0 < spNum.length; n0++) spNum[n0].onclick = function () {
        var id = this.getAttribute('data-sp-num'), sobj = null;
        for (var i = 0; i < state.soundPacks.length; i++) if (state.soundPacks[i].id === id) { sobj = state.soundPacks[i]; break; }
        if (!sobj) return;
        showDialog({
          icon: '#', eyebrow: 'ASSIGN COUNT', title: 'Sound Pack # · ' + sobj.name,
          body: '<input class="dialog-input" id="spNumAssignInp" type="number" min="1" value="' + sobj.assignedNumber + '">',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Swap', primary: true, onClick: function () {
            var v = parseInt($('#spNumAssignInp').value, 10); if (!v || v < 1) return;
            swapSoundPackNumber(sobj, v); closeDialog(); persist('Assigned #' + v + '.'); openThemeSoundsDialog();
          } }]
        });
      };
      var spExp = $$('[data-sp-exp]'); for (var x0 = 0; x0 < spExp.length; x0++) spExp[x0].onclick = function () {
        var id = this.getAttribute('data-sp-exp');
        for (var i = 0; i < state.soundPacks.length; i++) if (state.soundPacks[i].id === id) {
          var json = JSON.stringify(buildOfficialSoundSpecObj(state.soundPacks[i].name, state.soundPacks[i]), null, 2);
          var cleanNm = (state.soundPacks[i].name || 'sound').replace(/\W+/g, '_');
          if (hasNative() && window.NativeNotes.exportThemePackage) {
            window.NativeNotes.exportThemePackage(json, cleanNm + '.usntheme', 'save');
          } else if (hasNative() && window.NativeNotes.exportRawFile) {
            window.NativeNotes.exportRawFile(json, cleanNm + '.usnsound.json', 'application/json', 'save');
          }
          return;
        }
      };
      var spDel = $$('[data-sp-del]'); for (var d0 = 0; d0 < spDel.length; d0++) spDel[d0].onclick = function () {
        var id = this.getAttribute('data-sp-del');
        state.soundPacks = (state.soundPacks || []).filter(function (x) { return x.id !== id; });
        if (state.prefs.activeSoundPackId === id) state.prefs.activeSoundPackId = '';
        persist('Sound pack removed.'); openThemeSoundsDialog();
      };
    }
    function refreshSoundList() {
      var listEl = $('#spCardsList');
      if (listEl) { listEl.innerHTML = renderSoundCards(); bindSoundCards(); }
    }
    bindSoundCards();

    if ($('#sndPresetSel')) { $('#sndPresetSel').value = snd.preset || 'crystal'; $('#sndPresetSel').onchange = function () { snd.preset = this.value; playUiSound('tap'); }; }
    if ($('#sndOnChk')) $('#sndOnChk').onchange = function () { snd.enabled = !!this.checked; if (snd.enabled) playUiSound('unlock'); };
    if ($('#sndVolRng')) $('#sndVolRng').oninput = function () { snd.volume = parseInt(this.value, 10) || 70; };
    if ($('#sndEngineEditBtn')) $('#sndEngineEditBtn').onclick = function () {
      var tempPack = null;
      for (var i = 0; i < state.soundPacks.length; i++) if (state.soundPacks[i].id === state.prefs.activeSoundPackId) { tempPack = state.soundPacks[i]; break; }
      if (!tempPack) {
        tempPack = { id: 'snd_' + uid(), name: 'Active Engine Mix', category: 'Custom', tags: 'engine', subSectionId: null, enabled: snd.enabled !== false, preset: snd.preset || 'crystal', volume: snd.volume || 70, map: clone(snd.map || {}), defaultAudio: snd.defaultAudio || null, bgAudio: snd.bgAudio || null, assignedNumber: allPacks.length + 1, createdAt: now(), updatedAt: now() };
        state.soundPacks.unshift(tempPack); state.prefs.activeSoundPackId = tempPack.id;
      }
      openSoundPackEditorDialog(tempPack);
    };

    if ($('#spCatSel')) { $('#spCatSel').value = activeSoundCat; $('#spCatSel').onchange = function () { activeSoundCat = this.value; refreshSoundList(); }; }
    if ($('#spTagSel')) { $('#spTagSel').value = activeSoundTag; $('#spTagSel').onchange = function () { activeSoundTag = this.value; refreshSoundList(); }; }
    if ($('#spCatSearchInp')) $('#spCatSearchInp').oninput = function () {
      activeSoundCatQ = this.value || '';
      var m2 = buildStudioFilterMeta(allPacks, 'sounds', activeSoundSub, activeSoundCatQ, activeSoundTagQ);
      if ($('#spCatSel')) { $('#spCatSel').innerHTML = m2.catOpts; $('#spCatSel').value = activeSoundCat; }
    };
    if ($('#spTagSearchInp')) $('#spTagSearchInp').oninput = function () {
      activeSoundTagQ = this.value || '';
      var m2 = buildStudioFilterMeta(allPacks, 'sounds', activeSoundSub, activeSoundCatQ, activeSoundTagQ);
      if ($('#spTagSel')) { $('#spTagSel').innerHTML = m2.tagOpts; $('#spTagSel').value = activeSoundTag; }
    };
    if ($('#spSubSel')) { $('#spSubSel').value = activeSoundSub || '__all__'; $('#spSubSel').onchange = function () { activeSoundSub = this.value; refreshSoundList(); }; }
    if ($('#spQueryInp')) $('#spQueryInp').oninput = function () { activeSoundQuery = this.value || ''; refreshSoundList(); };
    if ($('#spAddSubBtn')) $('#spAddSubBtn').onclick = function () { openCreateSubsectionDialog('sounds', function () { openThemeSoundsDialog(); }); };
    if ($('#spAddCatBtn')) $('#spAddCatBtn').onclick = function () {
      showDialog({
        icon: '+', eyebrow: 'SOUND CATEGORY', title: 'New Sound Category',
        body: '<input class="dialog-input" id="spCatNewInp" placeholder="Category name (e.g. Retro, Anime, Minimal)">',
        actions: [{ label: 'Cancel', onClick: openThemeSoundsDialog }, { label: 'Create', primary: true, onClick: function () {
          var cname = ($('#spCatNewInp').value || '').trim(); if (!cname) return;
          ensureTaxInStore('categories', cname); activeSoundCat = cname; persist('Category "' + cname + '" added.'); openThemeSoundsDialog();
        } }]
      });
    };
    if ($('#spAddTagBtn')) $('#spAddTagBtn').onclick = function () {
      showDialog({
        icon: '#', eyebrow: 'SOUND TAG', title: 'New Sound Tag',
        body: '<input class="dialog-input" id="spTagNewInp" placeholder="Tag name (e.g. click, chime, bass)">',
        actions: [{ label: 'Cancel', onClick: openThemeSoundsDialog }, { label: 'Create', primary: true, onClick: function () {
          var tname = ($('#spTagNewInp').value || '').trim(); if (!tname) return;
          ensureTaxInStore('tags', tname); activeSoundTag = tname; persist('Tag "#' + tname + '" added.'); openThemeSoundsDialog();
        } }]
      });
    };
    if ($('#spReorderBtn')) $('#spReorderBtn').onclick = function () {
      activeDialogTriggerId = this.id; this.classList.add('active');
      if ((state.soundPacks || []).length < 2) { showToast('Add 2+ sound packs to reorder.'); return; }
      openReorderSoundPacksDialog();
    };
    if ($('#spMapBtn')) $('#spMapBtn').onclick = function () {
      var spec = JSON.stringify(buildOfficialSoundSpecObj('Unique-Select-Notes-v3.0.7-UI-Sounds-Map'), null, 2);
      if (hasNative() && window.NativeNotes.exportRawFile) {
        window.NativeNotes.exportRawFile(spec, 'usn-ui-sounds-v3.0.7-map.usnsound.json', 'application/json', 'save');
      } else showToast('Native file save unavailable.');
    };
    if ($('#spImportBtn')) $('#spImportBtn').onclick = function () {
      showDialog({
        icon: '&#8613;', eyebrow: 'IMPORT UI SOUNDS ONLY', title: 'Import .usnsound / .usntheme / Audio',
        body: '<p class="dialog-copy">Pick a <b>.usnsound.json</b>, <b>.usntheme</b> audio pack, or audio file — OR paste UI sound JSON below.</p>' +
              '<textarea class="dialog-input" id="spPasteJson" rows="4" style="height:auto;min-height:76px;padding:8px;font-family:monospace" placeholder=\'{"format":"unique-select-notes-soundpack","name":"Arcade SFX","sounds":{"preset":"retro","volume":80}}\'></textarea>',
        actions: [
          { label: 'Pick Package', onClick: function () { pendingAttachmentKind = 'sound-json'; if (hasNative()) window.NativeNotes.chooseAttachment('theme-json'); } },
          { label: 'Import Pasted', primary: true, onClick: function () { if (ingestImportedThemeJson($('#spPasteJson').value, { mode: 'sounds', soundsOnly: true })) { closeDialog(); openThemeSoundsDialog(); } } }
        ]
      });
    };
    if ($('#spSaveCurBtn')) $('#spSaveCurBtn').onclick = function () {
      var curCatOpts = '<option value="">-- Pick Existing Category --</option>';
      Object.keys(meta.cats).sort().forEach(function (c) { curCatOpts += '<option value="' + esc(c) + '">' + esc(c) + '</option>'; });
      var subPickOpts = '<option value="">None (Root)</option>';
      for (var si = 0; si < meta.subs.length; si++) subPickOpts += '<option value="' + esc(meta.subs[si].id) + '">#' + (meta.subs[si].order || (si + 1)) + ' ' + esc(meta.subs[si].name) + '</option>';
      showDialog({
        icon: '+', eyebrow: 'SAVE CURRENT SOUND ENGINE', title: 'New UI Sound Pack',
        body: '<input class="dialog-input" id="spNewName" placeholder="Sound Pack Name (e.g. Crystal Glass)">' +
              '<div class="row-2"><input class="dialog-input" id="spNewCat" value="' + esc(activeSoundCat || '') + '" placeholder="Category"><select class="tax-select" id="spNewCatPick">' + curCatOpts + '</select></div>' +
              '<div class="row-2"><input class="dialog-input" id="spNewTags" value="' + esc(activeSoundTag || '') + '" placeholder="Tags (click, retro)"><select class="tax-select" id="spNewSubPick">' + subPickOpts + '</select></div>',
        actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Save Pack', primary: true, onClick: function () {
          var nm = ($('#spNewName').value || '').trim(); if (!nm) { showToast('Enter sound pack name.'); return; }
          var cVal = ($('#spNewCat').value || '').trim() || 'Custom';
          var tVal = ($('#spNewTags').value || '').trim();
          var sVal = ($('#spNewSubPick') && $('#spNewSubPick').value) ? $('#spNewSubPick').value : null;
          ensureTaxInStore('categories', cVal);
          if (tVal) ensureTaxInStore('tags', tVal);
          var spNew = {
            id: 'snd_' + uid(), name: nm, category: cVal, tags: tVal, subSectionId: sVal,
            enabled: !!$('#sndOnChk').checked, preset: $('#sndPresetSel').value || 'crystal', volume: parseInt($('#sndVolRng').value, 10) || 70,
            map: clone(snd.map || {}), defaultAudio: snd.defaultAudio || null, bgAudio: snd.bgAudio || null,
            assignedNumber: (state.soundPacks || []).length + 1, createdAt: now(), updatedAt: now()
          };
          state.soundPacks = state.soundPacks || []; state.soundPacks.unshift(spNew); state.prefs.activeSoundPackId = spNew.id;
          closeDialog(); persist('Saved sound pack "' + nm + '".'); openThemeSoundsDialog();
        } }]
      });
      if ($('#spNewCatPick')) $('#spNewCatPick').onchange = function () { if (this.value) $('#spNewCat').value = this.value; };
      if ($('#spNewSubPick') && activeSoundSub && activeSoundSub !== '__all__' && activeSoundSub !== '__root__') $('#spNewSubPick').value = activeSoundSub;
    };
  }

  function openReorderCombinedDialog() {
    ensureCombinedNumbers();
    var sortDir = reorderSortDir.combined || 'asc';
    var list = (state.combinedThemes || []).slice().sort(function (a, b) {
      return sortDir === 'desc' ? ((b.assignedNumber || 0) - (a.assignedNumber || 0)) : ((a.assignedNumber || 0) - (b.assignedNumber || 0));
    });
    var rows = '';
    for (var k = 0; k < list.length; k++) {
      var cb = list[k], pickedCls = swapPickedId === cb.id ? ' swap-picked' : '';
      rows += '<div class="swap-row' + pickedCls + '" data-cbswap-pick="' + esc(cb.id) + '" data-rsearch="' + esc('#' + cb.assignedNumber + ' ' + cb.name + ' ' + (cb.category || '') + ' ' + (cb.tags || '')) + '">' +
        '<div class="swap-row-main"><span class="drag-grip" data-drag-grip="1" title="Drag to reorder">&#8942;&#8942;</span><span class="swap-rank">#' + cb.assignedNumber + '</span>' +
        '<input type="number" min="1" class="reorder-pos-inp" data-rpos-key="' + esc(cb.id) + '" value="' + cb.assignedNumber + '" title="Enter position">' +
        '<span class="swap-title">' + esc(cb.name) + '</span></div>' +
        '<div class="swap-btns"><button type="button" data-cbswap-up="' + esc(cb.id) + '">&#9650;</button><button type="button" data-cbswap-dn="' + esc(cb.id) + '">&#9660;</button></div></div>';
    }
    showDialog({
      dialogId: 'reorder-combined',
      reopen: openReorderCombinedDialog,
      icon: '&#8645;', eyebrow: 'COMBINED STUDIO REORDER', title: 'Reorder Combined Packs',
      body: buildReorderToolbarHtml('cb', sortDir) + '<div class="trash-folder-list" id="cmbReorderList">' + (rows || '<p class="dialog-copy">Nothing to reorder.</p>') + '</div>',
      actions: [{ label: 'Done', primary: true, onClick: function () { swapPickedId = null; closeDialog(); persist('Order saved.'); openCombinedStudioDialog(); } }]
    });
    function byId(id) { for (var i = 0; i < list.length; i++) if (list[i].id === id) return list[i]; return null; }
    function swp(a, b) { var x = byId(a), y = byId(b); if (!x || !y) return; var tmp = x.assignedNumber; x.assignedNumber = y.assignedNumber; y.assignedNumber = tmp; }
    wireDragReorder('#cmbReorderList', '[data-cbswap-pick]', function (fIdx, tIdx) {
      var mv = list.splice(fIdx, 1)[0]; list.splice(tIdx, 0, mv);
      for (var i = 0; i < list.length; i++) list[i].assignedNumber = i + 1;
      reorderSortDir.combined = 'asc'; swapPickedId = null; openReorderCombinedDialog();
    });
    wireReorderToolbar('cb', '#cmbReorderList', '[data-cbswap-pick]', function (dir) {
      reorderSortDir.combined = dir; openReorderCombinedDialog();
    }, function (cid, pos) {
      var ob = byId(cid); if (ob) { swapCombinedNumber(ob, pos); reorderSortDir.combined = 'asc'; playUiSound('reorder'); }
      openReorderCombinedDialog();
    });
    var picks = $$('[data-cbswap-pick]'); for (var p = 0; p < picks.length; p++) picks[p].onclick = function (e) {
      if (e.target.tagName === 'BUTTON' || e.target.tagName === 'INPUT') return;
      var k = this.getAttribute('data-cbswap-pick');
      swapPickedId = (!swapPickedId ? k : (swapPickedId === k ? null : (swp(swapPickedId, k), null)));
      openReorderCombinedDialog();
    };
    var ups = $$('[data-cbswap-up]'); for (var u = 0; u < ups.length; u++) ups[u].onclick = function (e) {
      e.stopPropagation(); var k = this.getAttribute('data-cbswap-up');
      for (var i = 1; i < list.length; i++) if (list[i].id === k) { swp(k, list[i - 1].id); break; }
      openReorderCombinedDialog();
    };
    var dns = $$('[data-cbswap-dn]'); for (var d = 0; d < dns.length; d++) dns[d].onclick = function (e) {
      e.stopPropagation(); var k = this.getAttribute('data-cbswap-dn');
      for (var i = 0; i < list.length - 1; i++) if (list[i].id === k) { swp(k, list[i + 1].id); break; }
      openReorderCombinedDialog();
    };
  }

  function openCombinedStudioDialog() {
    ensureCombinedNumbers();
    var allPacks = state.combinedThemes || [];
    var meta = buildStudioFilterMeta(allPacks, 'combined', activeCombinedSub, activeCombinedCatQ, activeCombinedTagQ);

    function renderCmbCards() {
      var ql = String(activeCombinedQuery || '').trim().toLowerCase(), h = '';
      for (var k = 0; k < allPacks.length; k++) {
        var cb = allPacks[k];
        if (activeCombinedCat && (cb.category || '').toLowerCase() !== activeCombinedCat.toLowerCase()) continue;
        if (activeCombinedTag && splitTags(cb.tags || '').map(function (x) { return x.toLowerCase(); }).indexOf(activeCombinedTag.toLowerCase()) < 0) continue;
        if (activeCombinedSub && activeCombinedSub !== '__all__' && cb.subSectionId !== activeCombinedSub) continue;
        var searchBlob = ('#' + cb.assignedNumber + ' ' + cb.name + ' ' + (cb.category || '') + ' ' + (cb.tags || '') + ' ' + (cb.baseMode || '')).toLowerCase();
        if (ql && searchBlob.indexOf(ql) < 0) continue;
        var isAct = state.prefs.activeCombinedId === cb.id;
        var evCnt = (cb.sounds && cb.sounds.map) ? Object.keys(cb.sounds.map).length : 0;
        var infoStr = (cb.baseMode || 'DARK') + ' + ' + ((cb.sounds && cb.sounds.preset) || 'crystal') + (evCnt ? (' (' + evCnt + ' SFX)') : '') + (cb.category ? (' · ' + cb.category) : '') + formatPackScheduleBadge(cb);
        h += '<div class="combined-studio-card' + (isAct ? ' active' : '') + '">' +
          '<div class="theme-card-head"><div class="swap-row-main"><div class="theme-card-swatch" style="background:' + esc(cb.accentHex || DEFAULT_HEX) + '"></div>' +
          '<button type="button" class="badge num-btn" data-cb-num="' + esc(cb.id) + '" style="margin:0 6px">#' + cb.assignedNumber + '</button>' +
          '<div><div class="swap-title">' + esc(cb.name) + '</div><div class="dialog-copy" style="margin:0">' + esc(infoStr) + '</div></div></div>' +
          renderApplyCheckboxBtn('data-cb-apply', cb.id, isAct) + '</div>' +
          '<div class="theme-card-acts">' +
            '<button type="button" class="tax-act-btn" data-cb-sched="' + esc(cb.id) + '">&#9200; Schedule</button>' +
            '<button type="button" class="tax-act-btn" data-cb-exp="' + esc(cb.id) + '">Export Pack</button>' +
            '<button type="button" class="tax-act-btn danger" data-cb-del="' + esc(cb.id) + '">Delete</button>' +
          '</div></div>';
      }
      return h || '<p class="dialog-copy">No combined packs yet. Tap Save to bundle your current Visual Theme + Media + UI Sounds together, or Import a full bundle.</p>';
    }

    var body =
      '<div class="compact-form">' + studioTabsHtml('combined') +
      '<div class="stealth-block"><div class="split-org-head"><span>COMBINED THEME + AUDIO PACKS</span><span>' + allPacks.length + ' BUNDLES</span></div>' +
        '<div class="studio-dock-6">' +
          '<button class="act5-btn" id="cbSaveCurBtn" title="Save Current Theme + Audio">' + SVG_PLUS + '<span>Save</span></button>' +
          '<button class="act5-btn" id="cbAddCatBtn" title="Add Category">' + SVG_CAT + '<span>+ Category</span></button>' +
          '<button class="act5-btn" id="cbAddTagBtn" title="Add Tag">' + SVG_TAG + '<span>+ Tag</span></button>' +
          '<button class="act5-btn" id="cbAddSubBtn" title="Add Subsection">' + SVG_FOLDER + '<span>+ Subsection</span></button>' +
          '<button class="act5-btn" id="cbMapBtn" title="Download Combined Map">' + SVG_EXP + '<span>Combined Map</span></button>' +
          '<button class="act5-btn" id="cbImportBtn" title="Import Combined Pack">' + SVG_FILE + '<span>Import</span></button>' +
        '</div>' +
      '</div>' +
      '<div class="stealth-block"><div class="reorder-toolbar" style="margin-bottom:5px">' +
          '<input class="dialog-input" id="cbQueryInp" placeholder="Search combined pack, #, keyword" value="' + esc(activeCombinedQuery) + '">' +
          '<button type="button" class="reorder-sort-btn reorder-pill-btn' + (activeDialogTriggerId === 'cbReorderBtn' ? ' active' : '') + '" id="cbReorderBtn">&#8645; Order</button>' +
        '</div>' +
        buildStudioCatTagSplitHtml('cb', meta, activeCombinedCatQ, activeCombinedTagQ, '') +
      '</div>' +
      '<div class="trash-folder-list studio-card-list" id="cbCardsList">' + renderCmbCards() + '</div>' +
      '</div>';

    showDialog({
      dialogId: 'combined-studio',
      reopen: openCombinedStudioDialog,
      icon: '&#10022;', eyebrow: 'COMBINED STUDIO · v3.0.7', title: 'Combined Theme & Audio Studio', wide: true, body: body,
      actions: [{ label: 'Done', primary: true, onClick: closeDialog }]
    });
    wireStudioTabs();
    function bindCmbCards() {
      var ap = $$('[data-cb-apply]'); for (var a = 0; a < ap.length; a++) ap[a].onclick = function () {
        var id = this.getAttribute('data-cb-apply');
        for (var i = 0; i < state.combinedThemes.length; i++) if (state.combinedThemes[i].id === id) { applyCombinedPackObj(state.combinedThemes[i]); openCombinedStudioDialog(); return; }
      };
      var nms = $$('[data-cb-num]'); for (var n = 0; n < nms.length; n++) nms[n].onclick = function () {
        var id = this.getAttribute('data-cb-num'), ob = null;
        for (var i = 0; i < state.combinedThemes.length; i++) if (state.combinedThemes[i].id === id) { ob = state.combinedThemes[i]; break; }
        if (!ob) return;
        showDialog({
          icon: '#', eyebrow: 'ASSIGN COUNT', title: 'Pack # · ' + ob.name,
          body: '<input class="dialog-input" id="cbNumInp" type="number" min="1" value="' + ob.assignedNumber + '">',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Swap', primary: true, onClick: function () {
            var v = parseInt($('#cbNumInp').value, 10); if (!v || v < 1) return;
            swapCombinedNumber(ob, v); closeDialog(); persist('Assigned #' + v + '.'); openCombinedStudioDialog();
          } }]
        });
      };
      var ex = $$('[data-cb-exp]'); for (var e = 0; e < ex.length; e++) ex[e].onclick = function () {
        var id = this.getAttribute('data-cb-exp');
        for (var i = 0; i < state.combinedThemes.length; i++) if (state.combinedThemes[i].id === id) {
          var json = JSON.stringify(buildOfficialCombinedSpecObj(state.combinedThemes[i].name, state.combinedThemes[i]), null, 2);
          var cleanNm = (state.combinedThemes[i].name || 'combined').replace(/\W+/g, '_');
          if (hasNative() && window.NativeNotes.exportThemePackage) window.NativeNotes.exportThemePackage(json, cleanNm + '.usntheme', 'save');
          else if (hasNative() && window.NativeNotes.exportRawFile) window.NativeNotes.exportRawFile(json, cleanNm + '.usntheme.json', 'application/json', 'save');
          return;
        }
      };
      var cs = $$('[data-cb-sched]'); for (var sc = 0; sc < cs.length; sc++) cs[sc].onclick = function () {
        var id = this.getAttribute('data-cb-sched');
        for (var i = 0; i < state.combinedThemes.length; i++) if (state.combinedThemes[i].id === id) { openStudioScheduleDialog('combined', state.combinedThemes[i], openCombinedStudioDialog); return; }
      };
      var dl = $$('[data-cb-del]'); for (var d = 0; d < dl.length; d++) dl[d].onclick = function () {
        var id = this.getAttribute('data-cb-del');
        state.combinedThemes = (state.combinedThemes || []).filter(function (x) { return x.id !== id; });
        if (state.prefs.activeCombinedId === id) state.prefs.activeCombinedId = '';
        persist('Combined pack removed.'); openCombinedStudioDialog();
      };
    }
    function refreshCmbList() {
      var listEl = $('#cbCardsList');
      if (listEl) { listEl.innerHTML = renderCmbCards(); bindCmbCards(); }
    }
    bindCmbCards();
    if ($('#cbCatSel')) { $('#cbCatSel').value = activeCombinedCat; $('#cbCatSel').onchange = function () { activeCombinedCat = this.value; refreshCmbList(); }; }
    if ($('#cbTagSel')) { $('#cbTagSel').value = activeCombinedTag; $('#cbTagSel').onchange = function () { activeCombinedTag = this.value; refreshCmbList(); }; }
    if ($('#cbCatSearchInp')) $('#cbCatSearchInp').oninput = function () {
      activeCombinedCatQ = this.value || '';
      var m2 = buildStudioFilterMeta(allPacks, 'combined', activeCombinedSub, activeCombinedCatQ, activeCombinedTagQ);
      if ($('#cbCatSel')) { $('#cbCatSel').innerHTML = m2.catOpts; $('#cbCatSel').value = activeCombinedCat; }
    };
    if ($('#cbTagSearchInp')) $('#cbTagSearchInp').oninput = function () {
      activeCombinedTagQ = this.value || '';
      var m2 = buildStudioFilterMeta(allPacks, 'combined', activeCombinedSub, activeCombinedCatQ, activeCombinedTagQ);
      if ($('#cbTagSel')) { $('#cbTagSel').innerHTML = m2.tagOpts; $('#cbTagSel').value = activeCombinedTag; }
    };
    if ($('#cbSubSel')) { $('#cbSubSel').value = activeCombinedSub || '__all__'; $('#cbSubSel').onchange = function () { activeCombinedSub = this.value; refreshCmbList(); }; }
    if ($('#cbQueryInp')) $('#cbQueryInp').oninput = function () { activeCombinedQuery = this.value || ''; refreshCmbList(); };
    if ($('#cbAddSubBtn')) $('#cbAddSubBtn').onclick = function () { openCreateSubsectionDialog('combined', openCombinedStudioDialog); };
    if ($('#cbAddCatBtn')) $('#cbAddCatBtn').onclick = function () {
      showDialog({
        icon: '+', eyebrow: 'COMBINED CATEGORY', title: 'New Combined Category',
        body: '<input class="dialog-input" id="cbCatNewInp" placeholder="Category name">',
        actions: [{ label: 'Cancel', onClick: openCombinedStudioDialog }, { label: 'Create', primary: true, onClick: function () {
          var cname = ($('#cbCatNewInp').value || '').trim(); if (!cname) return;
          ensureTaxInStore('categories', cname); activeCombinedCat = cname; persist('Category "' + cname + '" added.'); openCombinedStudioDialog();
        } }]
      });
    };
    if ($('#cbAddTagBtn')) $('#cbAddTagBtn').onclick = function () {
      showDialog({
        icon: '#', eyebrow: 'COMBINED TAG', title: 'New Combined Tag',
        body: '<input class="dialog-input" id="cbTagNewInp" placeholder="Tag name">',
        actions: [{ label: 'Cancel', onClick: openCombinedStudioDialog }, { label: 'Create', primary: true, onClick: function () {
          var tname = ($('#cbTagNewInp').value || '').trim(); if (!tname) return;
          ensureTaxInStore('tags', tname); activeCombinedTag = tname; persist('Tag "#' + tname + '" added.'); openCombinedStudioDialog();
        } }]
      });
    };
    if ($('#cbReorderBtn')) $('#cbReorderBtn').onclick = function () {
      activeDialogTriggerId = this.id; this.classList.add('active');
      if ((state.combinedThemes || []).length < 2) { showToast('Add 2+ combined packs to reorder.'); return; }
      openReorderCombinedDialog();
    };
    if ($('#cbMapBtn')) $('#cbMapBtn').onclick = function () {
      var spec = JSON.stringify(buildOfficialCombinedSpecObj('Unique-Select-Notes-v3.0.7-Combined-Map'), null, 2);
      if (hasNative() && window.NativeNotes.exportRawFile) {
        window.NativeNotes.exportRawFile(spec, 'usn-combined-v3.0.7-map.usntheme.json', 'application/json', 'save');
      } else showToast('Native file save unavailable.');
    };
    if ($('#cbImportBtn')) $('#cbImportBtn').onclick = function () {
      showDialog({
        icon: '&#8613;', eyebrow: 'IMPORT COMBINED PACK', title: 'Import Combined Theme + Audio',
        body: '<p class="dialog-copy">Pick a <b>.usntheme</b> ZIP or <b>.usntheme.json</b> containing both visual styling &amp; per-element audio, OR paste JSON below.</p>' +
              '<textarea class="dialog-input" id="cbPasteJson" rows="4" style="height:auto;min-height:76px;padding:8px;font-family:monospace" placeholder=\'{"format":"unique-select-notes-combined","name":"Anime Ultra","baseMode":"GLASS","accentHex":"#F43F5E","sounds":{"preset":"sci-fi"}}\'></textarea>',
        actions: [
          { label: 'Pick Package', onClick: function () { pendingAttachmentKind = 'combined-json'; if (hasNative()) window.NativeNotes.chooseAttachment('theme-json'); } },
          { label: 'Import Pasted', primary: true, onClick: function () { if (ingestImportedThemeJson($('#cbPasteJson').value, { mode: 'combined' })) { closeDialog(); openCombinedStudioDialog(); } } }
        ]
      });
    };
    if ($('#cbSaveCurBtn')) $('#cbSaveCurBtn').onclick = function () {
      var curCatOpts = '<option value="">-- Pick Category --</option>';
      Object.keys(meta.cats).sort().forEach(function (c) { curCatOpts += '<option value="' + esc(c) + '">' + esc(c) + '</option>'; });
      var subPickOpts = '<option value="">None (Root)</option>';
      for (var si = 0; si < meta.subs.length; si++) subPickOpts += '<option value="' + esc(meta.subs[si].id) + '">#' + (meta.subs[si].order || (si + 1)) + ' ' + esc(meta.subs[si].name) + '</option>';
      showDialog({
        icon: '+', eyebrow: 'SAVE COMBINED BUNDLE', title: 'New Combined Theme + Audio Pack',
        body: '<input class="dialog-input" id="cbNewName" placeholder="Bundle Name (e.g. Cyberpunk Full)">' +
              '<div class="row-2"><input class="dialog-input" id="cbNewCat" value="' + esc(activeCombinedCat || '') + '" placeholder="Category"><select class="tax-select" id="cbNewCatPick">' + curCatOpts + '</select></div>' +
              '<div class="row-2"><input class="dialog-input" id="cbNewTags" value="' + esc(activeCombinedTag || '') + '" placeholder="Tags"><select class="tax-select" id="cbNewSubPick">' + subPickOpts + '</select></div>',
        actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Save Bundle', primary: true, onClick: function () {
          var nm = ($('#cbNewName').value || '').trim(); if (!nm) { showToast('Enter name.'); return; }
          var cVal = ($('#cbNewCat').value || '').trim() || 'Combined';
          var tVal = ($('#cbNewTags').value || '').trim();
          var sVal = ($('#cbNewSubPick') && $('#cbNewSubPick').value) ? $('#cbNewSubPick').value : null;
          ensureTaxInStore('categories', cVal); if (tVal) ensureTaxInStore('tags', tVal);
          var curAmb = state.prefs.ambience || {};
          var packMed = (curAmb.enabled && (curAmb.gif || curAmb.video || curAmb.image))
            ? (curAmb.gif ? { kind: 'gif', path: curAmb.gif.path || '', dataUri: curAmb.gif.dataUri || '', name: curAmb.gif.name || '', opacity: curAmb.opacity || 45 }
              : (curAmb.video ? { kind: 'video', path: curAmb.video.path || '', dataUri: curAmb.video.dataUri || '', name: curAmb.video.name || '', opacity: curAmb.opacity || 45 }
              : { kind: 'image', path: curAmb.image.path || '', dataUri: curAmb.image.dataUri || '', name: curAmb.image.name || '', opacity: curAmb.opacity || 45 }))
            : { kind: 'none', path: '', dataUri: '', name: '', opacity: 45 };
          var cbPack = {
            id: 'cmb_' + uid(), name: nm, category: cVal, tags: tVal, subSectionId: sVal,
            baseMode: state.prefs.theme, accentHex: state.prefs.themeHex, themeOpacity: state.prefs.themeOpacity,
            scrollWidth: state.prefs.scrollWidth, scrollOpacity: state.prefs.scrollOpacity,
            animation: clone(state.prefs.themeAnim || { preset: 'none', speedSec: 4, customCss: '' }),
            media: packMed, sounds: clone(state.prefs.sounds || { enabled: true, preset: 'crystal', volume: 70, map: {} }),
            appVersion: '3.0.7', assignedNumber: (state.combinedThemes || []).length + 1, createdAt: now(), updatedAt: now()
          };
          state.combinedThemes = state.combinedThemes || []; state.combinedThemes.unshift(cbPack); state.prefs.activeCombinedId = cbPack.id;
          closeDialog(); persist('Saved combined pack "' + nm + '".'); openCombinedStudioDialog();
        } }]
      });
      if ($('#cbNewCatPick')) $('#cbNewCatPick').onchange = function () { if (this.value) $('#cbNewCat').value = this.value; };
    };
  }

  function openReorderThemesDialog() {
    ensureThemeNumbers();
    var sortDir = reorderSortDir.themes || 'asc';
    var list = (state.themes || []).slice().sort(function (a, b) {
      return sortDir === 'desc' ? ((b.assignedNumber || 0) - (a.assignedNumber || 0)) : ((a.assignedNumber || 0) - (b.assignedNumber || 0));
    });
    var rows = '';
    for (var k = 0; k < list.length; k++) {
      var th = list[k], pickedCls = swapPickedId === th.id ? ' swap-picked' : '';
      rows += '<div class="swap-row' + pickedCls + '" data-thswap-pick="' + esc(th.id) + '" data-rsearch="' + esc('#' + th.assignedNumber + ' ' + th.name + ' ' + (th.category || '') + ' ' + (th.tags || '')) + '">' +
        '<div class="swap-row-main"><span class="drag-grip" data-drag-grip="1" title="Drag to reorder">&#8942;&#8942;</span><span class="swap-rank">#' + th.assignedNumber + '</span>' +
        '<input type="number" min="1" class="reorder-pos-inp" data-rpos-key="' + esc(th.id) + '" value="' + th.assignedNumber + '" title="Enter position">' +
        '<span class="swap-title">' + esc(th.name) + '</span></div>' +
        '<div class="swap-btns"><button type="button" data-thswap-up="' + esc(th.id) + '">&#9650;</button><button type="button" data-thswap-dn="' + esc(th.id) + '">&#9660;</button></div></div>';
    }
    showDialog({
      dialogId: 'reorder-themes',
      reopen: openReorderThemesDialog,
      icon: '&#8645;', eyebrow: 'THEMES REORDER', title: 'Reorder Themes',
      body: buildReorderToolbarHtml('th', sortDir) + '<div class="trash-folder-list" id="themeReorderList">' + (rows || '<p class="dialog-copy">No saved themes yet.</p>') + '</div>',
      actions: [{ label: 'Done', primary: true, onClick: function () { swapPickedId = null; closeDialog(); persist('Theme order saved.'); } }]
    });
    wireDragReorder('#themeReorderList', '[data-thswap-pick]', function (fIdx, tIdx) {
      var mv = list.splice(fIdx, 1)[0]; list.splice(tIdx, 0, mv);
      for (var i = 0; i < list.length; i++) list[i].assignedNumber = i + 1;
      reorderSortDir.themes = 'asc'; swapPickedId = null; openReorderThemesDialog();
    });
    wireReorderToolbar('th', '#themeReorderList', '[data-thswap-pick]', function (dir) {
      reorderSortDir.themes = dir; openReorderThemesDialog();
    }, function (tid, pos) {
      var ob = null; for (var i = 0; i < list.length; i++) if (list[i].id === tid) { ob = list[i]; break; }
      if (ob) { swapThemeNumber(ob, pos); reorderSortDir.themes = 'asc'; playUiSound('reorder'); }
      openReorderThemesDialog();
    });
    function byId(id) { for (var i = 0; i < list.length; i++) if (list[i].id === id) return list[i]; return null; }
    function swpT(a, b) { var x = byId(a), y = byId(b); if (!x || !y) return; var tmp = x.assignedNumber; x.assignedNumber = y.assignedNumber; y.assignedNumber = tmp; }
    var picks = $$('[data-thswap-pick]');
    for (var p = 0; p < picks.length; p++) picks[p].onclick = function (e) {
      if (e.target.tagName === 'BUTTON' || e.target.tagName === 'INPUT') return;
      var k = this.getAttribute('data-thswap-pick');
      swapPickedId = (!swapPickedId ? k : (swapPickedId === k ? null : (swpT(swapPickedId, k), null)));
      openReorderThemesDialog();
    };
    var ups = $$('[data-thswap-up]'); for (var u = 0; u < ups.length; u++) ups[u].onclick = function (e) {
      e.stopPropagation(); var k = this.getAttribute('data-thswap-up');
      for (var i = 1; i < list.length; i++) if (list[i].id === k) { swpT(k, list[i - 1].id); break; }
      openReorderThemesDialog();
    };
    var dns = $$('[data-thswap-dn]'); for (var d = 0; d < dns.length; d++) dns[d].onclick = function (e) {
      e.stopPropagation(); var k = this.getAttribute('data-thswap-dn');
      for (var i = 0; i < list.length - 1; i++) if (list[i].id === k) { swpT(k, list[i + 1].id); break; }
      openReorderThemesDialog();
    };
  }

  function openThemePackEditorDialog(thObj) {
    if (!thObj) return;
    pendingThemeEditId = thObj.id;
    var priv = isPrivateActive();
    var subs = getSubsectionsFor('themes', priv);
    var anim = thObj.animation || { preset: 'none', speedSec: 4, customCss: '' };
    var med = pendingThemeMediaTarget || thObj.media || { kind: 'none', path: '', dataUri: '', name: '', opacity: 45 };
    var tm = ensureTaxMetaStore(), catBkt = tm[taxMetaBucket('categories', priv)] || {}, tagBkt = tm[taxMetaBucket('tags', priv)] || {};
    var catKeys = Object.keys(catBkt).sort(), tagKeys = Object.keys(tagBkt).sort();
    var catPickOpts = '<option value="">-- Category --</option>';
    for (var ci = 0; ci < catKeys.length; ci++) catPickOpts += '<option value="' + esc(catBkt[catKeys[ci]].name || catKeys[ci]) + '">' + esc(catBkt[catKeys[ci]].name || catKeys[ci]) + '</option>';
    var subOpts = '<option value="">None (Root)</option>';
    for (var si = 0; si < subs.length; si++) subOpts += '<option value="' + esc(subs[si].id) + '">#' + (subs[si].order || (si + 1)) + ' ' + esc(subs[si].name) + '</option>';
    var mStatus = med.gif ? ('GIF: ' + med.gif.name) : (med.video ? ('Video: ' + med.video.name) : (med.image ? ('Image: ' + med.image.name) : (med.dataUri ? ('DataURI ' + med.kind) : 'No Media')));

    var body =
      '<div class="compact-form">' +
      '<div class="row-2"><input class="dialog-input" id="teName" value="' + esc(thObj.name || '') + '" placeholder="Theme Name">' +
      '<select class="tax-select" id="teSubSel">' + subOpts + '</select></div>' +
      '<div class="row-2"><input class="dialog-input" id="teCat" value="' + esc(thObj.category || '') + '" placeholder="Category">' +
      '<select class="tax-select" id="teCatQuick">' + catPickOpts + '</select></div>' +
      '<input class="dialog-input" id="teTags" value="' + esc(thObj.tags || '') + '" placeholder="Tags (comma separated)">' +
      '<div class="row-2"><select class="tax-select" id="teAnimPreset"><option value="none">No Animation</option><option value="pulse-glow">Pulse Glow</option><option value="glass-shimmer">Glass Shimmer</option><option value="kinetic-float">Kinetic Float</option><option value="neon-scan">Neon Border Scan</option></select>' +
      '<input class="dialog-input" id="teAnimSpd" type="number" min="1" max="20" step="0.5" value="' + esc(anim.speedSec || 4) + '" placeholder="Speed (sec)"></div>' +
      '<label class="dialog-label">Custom @keyframes / Interactive CSS (Optional)</label>' +
      '<textarea class="dialog-input" id="teCustomCss" rows="2" style="height:auto;min-height:46px;padding:6px;font-family:monospace" placeholder="@keyframes heroGlow { ... }">' + esc(anim.customCss || '') + '</textarea>' +
      '<div class="split-org-block"><div class="split-org-head"><span>THEME MEDIA (IMG / GIF / VIDEO)</span><span>' + esc(mStatus) + '</span></div>' +
        '<div class="action-hub-grid" style="margin-bottom:0">' +
          '<button type="button" class="action-hub-btn" id="tePickImg">' + SVG_COVER + '<span>Pick Image</span></button>' +
          '<button type="button" class="action-hub-btn" id="tePickGif">' + SVG_COVER + '<span>Pick GIF</span></button>' +
          '<button type="button" class="action-hub-btn" id="tePickVid">' + SVG_ART + '<span>Pick Video</span></button>' +
          '<button type="button" class="action-hub-btn danger" id="teClrMed">' + SVG_DEL + '<span>Clear Media</span></button>' +
        '</div>' +
      '</div>' +
      '</div>';

    showDialog({
      dialogId: 'theme-pack-editor',
      reopen: function () { openThemePackEditorDialog(thObj); },
      icon: '&#9998;', eyebrow: 'ORGANIZE, ANIMATE & MEDIA', title: 'Edit Theme · ' + (thObj.name || 'Pack'), wide: true, body: body,
      actions: [
        { label: 'Sounds', onClick: openThemeSoundsDialog },
        { label: 'Cancel', onClick: function () { pendingThemeMediaTarget = null; pendingThemeEditId = ''; openThemeStudioDialog(); } },
        { label: 'Save & Apply', primary: true, onClick: function () {
          thObj.name = ($('#teName').value || '').trim() || thObj.name;
          thObj.category = ($('#teCat').value || '').trim() || 'Custom';
          thObj.tags = ($('#teTags').value || '').trim();
          thObj.subSectionId = $('#teSubSel').value || null;
          ensureTaxInStore('categories', thObj.category);
          if (thObj.tags) ensureTaxInStore('tags', thObj.tags);
          thObj.animation = {
            preset: $('#teAnimPreset').value || 'none',
            speedSec: Math.max(1, Math.min(20, parseFloat($('#teAnimSpd').value) || 4)),
            customCss: $('#teCustomCss').value || ''
          };
          if (pendingThemeMediaTarget) {
            if (pendingThemeMediaTarget.gif) thObj.media = { kind: 'gif', path: pendingThemeMediaTarget.gif.path, name: pendingThemeMediaTarget.gif.name, mimeType: pendingThemeMediaTarget.gif.mimeType, opacity: 45 };
            else if (pendingThemeMediaTarget.video) thObj.media = { kind: 'video', path: pendingThemeMediaTarget.video.path, name: pendingThemeMediaTarget.video.name, mimeType: pendingThemeMediaTarget.video.mimeType, opacity: 45 };
            else if (pendingThemeMediaTarget.image) thObj.media = { kind: 'image', path: pendingThemeMediaTarget.image.path, name: pendingThemeMediaTarget.image.name, mimeType: pendingThemeMediaTarget.image.mimeType, opacity: 45 };
            else if (pendingThemeMediaTarget.cleared) thObj.media = { kind: 'none', path: '', dataUri: '', name: '', opacity: 45 };
          }
          pendingThemeMediaTarget = null; pendingThemeEditId = '';
          thObj.updatedAt = now();
          applyThemePackObj(thObj);
          openThemeStudioDialog();
        } }
      ]
    });
    if ($('#teSubSel')) $('#teSubSel').value = thObj.subSectionId || '';
    if ($('#teAnimPreset')) $('#teAnimPreset').value = anim.preset || 'none';
    if ($('#teCatQuick')) $('#teCatQuick').onchange = function () { if (this.value) $('#teCat').value = this.value; };
    $('#tePickImg').onclick = function () { pendingAttachmentKind = 'th-bg-image'; if (hasNative()) window.NativeNotes.chooseAttachment('bg-image'); };
    $('#tePickGif').onclick = function () { pendingAttachmentKind = 'th-bg-gif'; if (hasNative()) window.NativeNotes.chooseAttachment('bg-gif'); };
    $('#tePickVid').onclick = function () { pendingAttachmentKind = 'th-bg-video'; if (hasNative()) window.NativeNotes.chooseAttachment('bg-video'); };
    $('#teClrMed').onclick = function () { pendingThemeMediaTarget = { cleared: true }; thObj.media = { kind: 'none', path: '', dataUri: '', name: '', opacity: 45 }; openThemePackEditorDialog(thObj); };
  }

  function openThemeStudioDialog() {
    ensureThemeNumbers();
    var allThemes = state.themes || [], meta = buildStudioFilterMeta(allThemes, 'themes', activeThemeSub, activeThemeCatQ, activeThemeTagQ);
    var cats = meta.cats, subs = meta.subs;

    function renderThemeCards() {
      var ql = String(activeThemeQuery || '').trim().toLowerCase(), h = '';
      for (var k = 0; k < allThemes.length; k++) {
        var th = allThemes[k];
        if (activeThemeCat && (th.category || '').toLowerCase() !== activeThemeCat.toLowerCase()) continue;
        if (activeThemeTag && splitTags(th.tags || '').map(function (x) { return x.toLowerCase(); }).indexOf(activeThemeTag.toLowerCase()) < 0) continue;
        if (activeThemeSub && activeThemeSub !== '__all__' && th.subSectionId !== activeThemeSub) continue;
        var searchBlob = ('#' + th.assignedNumber + ' ' + th.name + ' ' + (th.category || '') + ' ' + (th.tags || '') + ' ' + (th.baseMode || '')).toLowerCase();
        if (ql && searchBlob.indexOf(ql) < 0) continue;
        var isAct = state.prefs.activeThemeId === th.id;
        var animInfo = (th.animation && th.animation.preset && th.animation.preset !== 'none') ? (' · ' + th.animation.preset) : '';
        var medInfo = (th.media && th.media.kind && th.media.kind !== 'none') ? (' · ' + th.media.kind.toUpperCase()) : '';
        h += '<div class="theme-studio-card' + (isAct ? ' active' : '') + '">' +
          '<div class="theme-card-head"><div class="swap-row-main"><div class="theme-card-swatch" style="background:' + esc(th.accentHex || DEFAULT_HEX) + '"></div>' +
          '<button type="button" class="badge num-btn" data-th-num="' + esc(th.id) + '" style="margin:0 6px">#' + th.assignedNumber + '</button>' +
          '<div><div class="swap-title">' + esc(th.name) + '</div><div class="dialog-copy" style="margin:0">' + esc((th.baseMode || 'DARK') + (th.category ? ' · ' + th.category : '') + (th.tags ? ' · #' + th.tags : '') + animInfo + medInfo + formatPackScheduleBadge(th)) + '</div></div></div>' +
          renderApplyCheckboxBtn('data-th-apply', th.id, isAct) + '</div>' +
          '<div class="theme-card-acts">' +
            '<button type="button" class="tax-act-btn" data-th-edit="' + esc(th.id) + '">Edit / Media</button>' +
            '<button type="button" class="tax-act-btn" data-th-sched="' + esc(th.id) + '">&#9200; Schedule</button>' +
            '<button type="button" class="tax-act-btn" data-th-exp="' + esc(th.id) + '">Export Pack</button>' +
            '<button type="button" class="tax-act-btn danger" data-th-del="' + esc(th.id) + '">Delete</button>' +
          '</div></div>';
      }
      return h || '<p class="dialog-copy">No saved visual themes match yet. Tap Save or Import above.</p>';
    }

    var body =
      '<div class="compact-form">' + studioTabsHtml('visual') +
      '<div class="stealth-block"><div class="split-org-head"><span>VISUAL THEME ACTIONS</span><span>' + allThemes.length + ' PACKS</span></div>' +
        '<div class="studio-dock-6">' +
          '<button class="act5-btn" id="thSaveCurBtn" title="Save Current Theme">' + SVG_COVER + '<span>Save</span></button>' +
          '<button class="act5-btn" id="thAddCatBtn" title="Add Category">' + SVG_CAT + '<span>+ Category</span></button>' +
          '<button class="act5-btn" id="thAddTagBtn" title="Add Tag">' + SVG_TAG + '<span>+ Tag</span></button>' +
          '<button class="act5-btn" id="thAddSubBtn" title="Add Subsection">' + SVG_FOLDER + '<span>+ Subsection</span></button>' +
          '<button class="act5-btn" id="thMapBtn" title="Download Visual Theme Map">' + SVG_EXP + '<span>Visual Map</span></button>' +
          '<button class="act5-btn" id="thImportBtn" title="Import Visual Theme Only">' + SVG_FILE + '<span>Import</span></button>' +
        '</div>' +
      '</div>' +
      '<div class="stealth-block"><div class="reorder-toolbar" style="margin-bottom:5px">' +
          '<input class="dialog-input" id="thQueryInp" placeholder="Search visual theme, #, keyword" value="' + esc(activeThemeQuery) + '">' +
          '<button type="button" class="reorder-sort-btn reorder-pill-btn' + (activeDialogTriggerId === 'thReorderBtn' ? ' active' : '') + '" id="thReorderBtn">&#8645; Order</button>' +
        '</div>' +
        buildStudioCatTagSplitHtml('th', meta, activeThemeCatQ, activeThemeTagQ, '') +
      '</div>' +
      '<div class="trash-folder-list studio-card-list" id="thCardsList">' + renderThemeCards() + '</div>' +
      '</div>';

    showDialog({
      dialogId: 'theme-studio',
      reopen: openThemeStudioDialog,
      icon: '&#9681;', eyebrow: 'VISUAL THEME STUDIO · v3.0.7', title: 'Theme Library & Studio', wide: true, body: body,
      actions: [{ label: 'Done', primary: true, onClick: closeDialog }]
    });
    wireStudioTabs();
    function bindThemeCards() {
      var appBtns = $$('[data-th-apply]'); for (var a = 0; a < appBtns.length; a++) appBtns[a].onclick = function () {
        var id = this.getAttribute('data-th-apply');
        for (var i = 0; i < state.themes.length; i++) if (state.themes[i].id === id) { applyThemePackObj(state.themes[i]); openThemeStudioDialog(); return; }
      };
      var editBtns = $$('[data-th-edit]'); for (var edb = 0; edb < editBtns.length; edb++) editBtns[edb].onclick = function () {
        var id = this.getAttribute('data-th-edit');
        for (var i = 0; i < state.themes.length; i++) if (state.themes[i].id === id) { openThemePackEditorDialog(state.themes[i]); return; }
      };
      var thSchedBtns = $$('[data-th-sched]'); for (var sb = 0; sb < thSchedBtns.length; sb++) thSchedBtns[sb].onclick = function () {
        var id = this.getAttribute('data-th-sched');
        for (var i = 0; i < state.themes.length; i++) if (state.themes[i].id === id) { openStudioScheduleDialog('theme', state.themes[i], openThemeStudioDialog); return; }
      };
      var numBtns = $$('[data-th-num]'); for (var nb = 0; nb < numBtns.length; nb++) numBtns[nb].onclick = function () {
        var id = this.getAttribute('data-th-num'), tobj = null;
        for (var i = 0; i < state.themes.length; i++) if (state.themes[i].id === id) { tobj = state.themes[i]; break; }
        if (!tobj) return;
        showDialog({
          icon: '#', eyebrow: 'ASSIGN COUNT', title: 'Theme # · ' + tobj.name,
          body: '<input class="dialog-input" id="thNumAssignInp" type="number" min="1" value="' + tobj.assignedNumber + '">',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Swap', primary: true, onClick: function () {
            var v = parseInt($('#thNumAssignInp').value, 10); if (!v || v < 1) return;
            swapThemeNumber(tobj, v); closeDialog(); persist('Assigned #' + v + '.'); openThemeStudioDialog();
          } }]
        });
      };
      var expBtns = $$('[data-th-exp]'); for (var eb = 0; eb < expBtns.length; eb++) expBtns[eb].onclick = function () {
        var id = this.getAttribute('data-th-exp');
        for (var i = 0; i < state.themes.length; i++) if (state.themes[i].id === id) {
          var json = JSON.stringify(buildOfficialThemeSpecObj(state.themes[i].name, state.themes[i]), null, 2);
          var cleanNm = (state.themes[i].name || 'theme').replace(/\W+/g, '_');
          if (hasNative() && window.NativeNotes.exportThemePackage) {
            window.NativeNotes.exportThemePackage(json, cleanNm + '.usntheme', 'save');
          } else if (hasNative() && window.NativeNotes.exportRawFile) {
            window.NativeNotes.exportRawFile(json, cleanNm + '.usntheme.json', 'application/json', 'save');
          }
          return;
        }
      };
      var delBtns = $$('[data-th-del]'); for (var db0 = 0; db0 < delBtns.length; db0++) delBtns[db0].onclick = function () {
        var id = this.getAttribute('data-th-del');
        state.themes = (state.themes || []).filter(function (x) { return x.id !== id; });
        if (state.prefs.activeThemeId === id) state.prefs.activeThemeId = '';
        persist('Theme removed.'); openThemeStudioDialog();
      };
    }
    function refreshThemeList() {
      var listEl = $('#thCardsList');
      if (listEl) { listEl.innerHTML = renderThemeCards(); bindThemeCards(); }
    }
    bindThemeCards();

    if ($('#thCatSel')) { $('#thCatSel').value = activeThemeCat; $('#thCatSel').onchange = function () { activeThemeCat = this.value; refreshThemeList(); }; }
    if ($('#thTagSel')) { $('#thTagSel').value = activeThemeTag; $('#thTagSel').onchange = function () { activeThemeTag = this.value; refreshThemeList(); }; }
    if ($('#thCatSearchInp')) $('#thCatSearchInp').oninput = function () {
      activeThemeCatQ = this.value || '';
      var m2 = buildStudioFilterMeta(allThemes, 'themes', activeThemeSub, activeThemeCatQ, activeThemeTagQ);
      if ($('#thCatSel')) { $('#thCatSel').innerHTML = m2.catOpts; $('#thCatSel').value = activeThemeCat; }
    };
    if ($('#thTagSearchInp')) $('#thTagSearchInp').oninput = function () {
      activeThemeTagQ = this.value || '';
      var m2 = buildStudioFilterMeta(allThemes, 'themes', activeThemeSub, activeThemeCatQ, activeThemeTagQ);
      if ($('#thTagSel')) { $('#thTagSel').innerHTML = m2.tagOpts; $('#thTagSel').value = activeThemeTag; }
    };
    if ($('#thSubSel')) { $('#thSubSel').value = activeThemeSub || '__all__'; $('#thSubSel').onchange = function () { activeThemeSub = this.value; refreshThemeList(); }; }
    if ($('#thQueryInp')) $('#thQueryInp').oninput = function () { activeThemeQuery = this.value || ''; refreshThemeList(); };
    if ($('#thAddSubBtn')) $('#thAddSubBtn').onclick = function () { openCreateSubsectionDialog('themes', function () { openThemeStudioDialog(); }); };
    if ($('#thAddCatBtn')) $('#thAddCatBtn').onclick = function () {
      showDialog({
        icon: '+', eyebrow: 'THEME CATEGORY', title: 'New Theme Category',
        body: '<input class="dialog-input" id="thCatNewInp" placeholder="Category name (e.g. Anime, Sci-Fi)">',
        actions: [{ label: 'Cancel', onClick: openThemeStudioDialog }, { label: 'Create', primary: true, onClick: function () {
          var cname = ($('#thCatNewInp').value || '').trim(); if (!cname) return;
          ensureTaxInStore('categories', cname); activeThemeCat = cname; persist('Category "' + cname + '" added.'); openThemeStudioDialog();
        } }]
      });
    };
    if ($('#thAddTagBtn')) $('#thAddTagBtn').onclick = function () {
      showDialog({
        icon: '#', eyebrow: 'THEME TAG', title: 'New Theme Tag',
        body: '<input class="dialog-input" id="thTagNewInp" placeholder="Tag name (e.g. neon, kitkat, glass)">',
        actions: [{ label: 'Cancel', onClick: openThemeStudioDialog }, { label: 'Create', primary: true, onClick: function () {
          var tname = ($('#thTagNewInp').value || '').trim(); if (!tname) return;
          ensureTaxInStore('tags', tname); activeThemeTag = tname; persist('Tag "#' + tname + '" added.'); openThemeStudioDialog();
        } }]
      });
    };
    if ($('#thReorderBtn')) $('#thReorderBtn').onclick = function () {
      activeDialogTriggerId = this.id; this.classList.add('active');
      if ((state.themes || []).length < 2) { showToast('Add 2+ saved themes to reorder.'); return; }
      openReorderThemesDialog();
    };
    if ($('#thMapBtn')) $('#thMapBtn').onclick = function () {
      var spec = JSON.stringify(buildOfficialThemeSpecObj('Unique-Select-Notes-v3.0.7-Visual-Theme-Map'), null, 2);
      if (hasNative() && window.NativeNotes.exportRawFile) {
        window.NativeNotes.exportRawFile(spec, 'usn-visual-theme-v3.0.7-map.usntheme.json', 'application/json', 'save');
      } else showToast('Native file save unavailable.');
    };
    if ($('#thImportBtn')) $('#thImportBtn').onclick = function () {
      showDialog({
        icon: '&#8613;', eyebrow: 'IMPORT VISUAL THEME ONLY', title: 'Import .usntheme / .json',
        body: '<p class="dialog-copy">Pick a <b>.usntheme</b> ZIP bundle or <b>.usntheme.json</b> visual theme, OR paste JSON below.</p>' +
              '<textarea class="dialog-input" id="thPasteJson" rows="5" style="height:auto;min-height:84px;padding:8px;font-family:monospace" placeholder=\'{"format":"unique-select-notes-theme","name":"Cyberpunk","baseMode":"GLASS","accentHex":"#F43F5E"}\'></textarea>',
        actions: [
          { label: 'Pick .usntheme / JSON', onClick: function () { pendingAttachmentKind = 'theme-json'; if (hasNative()) window.NativeNotes.chooseAttachment('theme-json'); } },
          { label: 'Import Pasted', primary: true, onClick: function () { if (ingestImportedThemeJson($('#thPasteJson').value, { mode: 'visual' })) { closeDialog(); openThemeStudioDialog(); } } }
        ]
      });
    };
    if ($('#thSaveCurBtn')) $('#thSaveCurBtn').onclick = function () {
      var curCatOpts = '<option value="">-- Pick Existing Category --</option>';
      Object.keys(cats).sort().forEach(function (c) { curCatOpts += '<option value="' + esc(c) + '">' + esc(c) + '</option>'; });
      var subPickOpts = '<option value="">None (Root)</option>';
      for (var si = 0; si < subs.length; si++) subPickOpts += '<option value="' + esc(subs[si].id) + '">#' + (subs[si].order || (si + 1)) + ' ' + esc(subs[si].name) + '</option>';
      showDialog({
        icon: '+', eyebrow: 'SAVE CURRENT AS VISUAL THEME', title: 'New Visual Theme Preset',
        body: '<input class="dialog-input" id="thNewName" placeholder="Theme Name (e.g. Akira Neon)">' +
              '<div class="row-2"><input class="dialog-input" id="thNewCat" value="' + esc(activeThemeCat || '') + '" placeholder="Category (e.g. Anime)"><select class="tax-select" id="thNewCatPick">' + curCatOpts + '</select></div>' +
              '<div class="row-2"><input class="dialog-input" id="thNewTags" value="' + esc(activeThemeTag || '') + '" placeholder="Tags (neon, retro)"><select class="tax-select" id="thNewSubPick">' + subPickOpts + '</select></div>' +
              '<select class="tax-select" id="thNewAnimSel" style="margin-bottom:6px"><option value="none">Animation: None</option><option value="pulse-glow">Animation: Pulse Glow</option><option value="glass-shimmer">Animation: Glass Shimmer</option><option value="kinetic-float">Animation: Kinetic Float</option><option value="neon-scan">Animation: Neon Border Scan</option></select>' +
              '<input class="dialog-input" id="thNewDesc" placeholder="Short description (optional)">',
        actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Save Pack', primary: true, onClick: function () {
          var nm = ($('#thNewName').value || '').trim(); if (!nm) { showToast('Enter theme name.'); return; }
          var cVal = ($('#thNewCat').value || '').trim() || 'Custom';
          var tVal = ($('#thNewTags').value || '').trim();
          var sVal = ($('#thNewSubPick') && $('#thNewSubPick').value) ? $('#thNewSubPick').value : null;
          ensureTaxInStore('categories', cVal);
          if (tVal) ensureTaxInStore('tags', tVal);
          var curAmb = state.prefs.ambience || {};
          var packMed = (curAmb.enabled && (curAmb.gif || curAmb.video || curAmb.image))
            ? (curAmb.gif ? { kind: 'gif', path: curAmb.gif.path || '', dataUri: curAmb.gif.dataUri || '', name: curAmb.gif.name || '', opacity: curAmb.opacity || 45 }
              : (curAmb.video ? { kind: 'video', path: curAmb.video.path || '', dataUri: curAmb.video.dataUri || '', name: curAmb.video.name || '', opacity: curAmb.opacity || 45 }
              : { kind: 'image', path: curAmb.image.path || '', dataUri: curAmb.image.dataUri || '', name: curAmb.image.name || '', opacity: curAmb.opacity || 45 }))
            : { kind: 'none', path: '', dataUri: '', name: '', opacity: 45 };
          var pack = {
            id: 'th_' + uid(), name: nm, category: cVal,
            tags: tVal, description: ($('#thNewDesc').value || '').trim(),
            subSectionId: sVal,
            baseMode: state.prefs.theme, accentHex: state.prefs.themeHex, themeOpacity: state.prefs.themeOpacity,
            scrollWidth: state.prefs.scrollWidth, scrollOpacity: state.prefs.scrollOpacity,
            animation: { preset: ($('#thNewAnimSel') && $('#thNewAnimSel').value) || (state.prefs.themeAnim && state.prefs.themeAnim.preset) || 'none', speedSec: 4, customCss: (state.prefs.themeAnim && state.prefs.themeAnim.customCss) || '' },
            media: packMed, appVersion: '3.0.7', assignedNumber: (state.themes || []).length + 1,
            createdAt: now(), updatedAt: now()
          };
          state.themes = state.themes || []; state.themes.unshift(pack); state.prefs.activeThemeId = pack.id;
          closeDialog(); persist('Saved visual theme "' + nm + '".'); openThemeStudioDialog();
        } }]
      });
      if ($('#thNewCatPick')) $('#thNewCatPick').onchange = function () { if (this.value) $('#thNewCat').value = this.value; };
      if ($('#thNewSubPick') && activeThemeSub && activeThemeSub !== '__all__' && activeThemeSub !== '__root__') $('#thNewSubPick').value = activeThemeSub;
    };
  }

  function openThemeSettings() {
    var curHex = state.prefs.themeHex || DEFAULT_HEX;
    var curOp = (typeof state.prefs.themeOpacity === 'number') ? state.prefs.themeOpacity : 82;
    var defW = state.prefs.defaultMediaWidth || 50, defH = state.prefs.defaultMediaHeight || 0;
    var scrW = state.prefs.scrollWidth || 5, scrOp = state.prefs.scrollOpacity || 55;
    var langOpts = '', langs = window.USN_LANGUAGES || [{ id: 'en', label: 'English' }];
    for (var i = 0; i < langs.length; i++) langOpts += '<option value="' + esc(langs[i].id) + '">' + esc(langs[i].label) + '</option>';
    var tzOpts = '', tzs = window.USN_TIMEZONES || [{ id: 'auto', label: 'System Default' }];
    for (var j = 0; j < tzs.length; j++) tzOpts += '<option value="' + esc(tzs[j].id) + '">' + esc(tzs[j].label) + '</option>';

    var body =
      '<div class="compact-form">' +
      '<div class="stealth-block"><div class="five-action-dock" style="margin-bottom:0">' +
          '<button class="act5-btn" id="openThemeSoundsBtn">' + SVG_BELL + '<span>UI Sounds</span></button>' +
          '<button class="act5-btn" id="openThemeStudioBtn">' + SVG_COVER + '<span>Themes</span></button>' +
          '<button class="act5-btn" id="openCombinedStudioBtn">' + SVG_CAT + '<span>Combined</span></button>' +
        '</div>' +
      '</div>' +
      '<div class="stealth-block">' +
        '<div class="row-2"><div><label class="dialog-label">Language</label><select class="dialog-select" id="langSel">' + langOpts + '</select></div>' +
        '<div><label class="dialog-label">Clock Format</label><select class="dialog-select" id="timeFmtSel"><option value="12h">12-Hour (AM/PM)</option><option value="24h">24-Hour</option></select></div></div>' +
        '<div class="row-2" style="margin-bottom:0"><div><label class="dialog-label">Time Zone</label><select class="dialog-select" id="tzSel" style="margin-bottom:0">' + tzOpts + '</select></div>' +
        '<div><label class="dialog-label">Workspace Theme</label><select class="dialog-select" id="themeModeSel" style="margin-bottom:0"><option value="DARK">Dark Slate</option><option value="FROST">Ice Blue Frost</option><option value="GLASS">Liquid Glass (Refractive)</option><option value="BW">Black &amp; White</option><option value="LIGHT">Light Mode</option></select></div></div>' +
      '</div>' +
      '<div class="stealth-block" style="margin-bottom:0">' +
        '<div class="row-2" style="align-items:center">' +
          '<div><label class="dialog-label">Accent HEX</label><div class="hex-row" style="margin:0"><div class="hex-swatch" id="hexSwatch" style="width:28px;height:28px;margin-right:5px;background:' + esc(curHex) + '"></div><input class="dialog-input" id="hexInput" maxlength="7" value="' + esc(curHex) + '" placeholder="#38BDF8"><button class="hex-btn" id="hexResetBtn" type="button" style="height:30px;padding:0 7px;margin-left:4px">Def</button></div></div>' +
          '<div class="range-row" style="margin:0;padding:4px 7px"><div class="range-row-head"><span>Opacity</span><b id="themeOpVal">' + curOp + '%</b></div><input id="themeOpRange" type="range" min="20" max="100" step="5" value="' + curOp + '"></div>' +
        '</div>' +
        '<div class="row-2" style="margin-top:4px">' +
          '<label class="toggle-row" style="margin:0;padding:5px 8px"><span>Fullscreen</span><input type="checkbox" id="appFsChk"' + (state.prefs.appFullscreen ? ' checked' : '') + '></label>' +
          '<label class="toggle-row" style="margin:0;padding:5px 8px"><span>Note Wallpaper</span><input type="checkbox" id="npSeeThruChk"' + (state.prefs.notepadSeeThrough ? ' checked' : '') + '></label>' +
        '</div>' +
        '<div class="row-2" style="margin-top:4px"><div><div class="range-row" style="margin:0;padding:4px 7px"><div class="range-row-head"><span>Scrollbar Width</span><b id="scrWVal">' + scrW + 'px</b></div><input id="scrWRange" type="range" min="3" max="12" step="1" value="' + scrW + '"></div></div>' +
        '<div><div class="range-row" style="margin:0;padding:4px 7px"><div class="range-row-head"><span>Scroll Opacity</span><b id="scrOVal">' + scrOp + '%</b></div><input id="scrORange" type="range" min="20" max="100" step="5" value="' + scrOp + '"></div></div></div>' +
        '<div class="row-2" style="margin-top:4px;margin-bottom:0"><div><div class="range-row" style="margin:0;padding:4px 7px"><div class="range-row-head"><span>Media Width</span><b id="defWVal">' + defW + '%</b></div><input id="defWRange" type="range" min="20" max="100" step="5" value="' + defW + '"></div></div>' +
        '<div><div class="range-row" style="margin:0;padding:4px 7px"><div class="range-row-head"><span>Media Height</span><b id="defHVal">' + (defH > 0 ? (defH + ' px') : 'Auto') + '</b></div><input id="defHRange" type="range" min="0" max="480" step="20" value="' + defH + '"></div></div></div>' +
      '</div>' +
      '</div>';

    showDialog({
      dialogId: 'theme-settings',
      reopen: openThemeSettings,
      icon: '&#9681;', eyebrow: 'APPEARANCE, THEME STUDIO & SOUNDS', title: 'Theme Studio & Time', wide: true, body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Apply', primary: true, onClick: function () {
          var hex = validHex($('#hexInput').value); if (!hex) { showToast('Enter valid HEX like #38BDF8'); return; }
          state.prefs.lang = $('#langSel').value; state.prefs.timezone = $('#tzSel').value; state.prefs.timeFormat = $('#timeFmtSel').value;
          state.prefs.theme = $('#themeModeSel').value; state.prefs.themeHex = hex;
          state.prefs.themeOpacity = parseInt($('#themeOpRange').value, 10) || 82;
          state.prefs.appFullscreen = !!($('#appFsChk') && $('#appFsChk').checked);
          state.prefs.notepadSeeThrough = !!($('#npSeeThruChk') && $('#npSeeThruChk').checked);
          state.prefs.scrollWidth = parseInt($('#scrWRange').value, 10) || 5;
          state.prefs.scrollOpacity = parseInt($('#scrORange').value, 10) || 55;
          state.prefs.defaultMediaWidth = parseInt($('#defWRange').value, 10) || 50;
          state.prefs.defaultMediaHeight = parseInt($('#defHRange').value, 10) || 0;
          applyTheme(true); syncFullscreenMode(); closeDialog(); persist('Preferences saved.');
        } }
      ]
    });
    if ($('#openThemeSoundsBtn')) $('#openThemeSoundsBtn').onclick = openThemeSoundsDialog;
    if ($('#openThemeStudioBtn')) $('#openThemeStudioBtn').onclick = openThemeStudioDialog;
    if ($('#openCombinedStudioBtn')) $('#openCombinedStudioBtn').onclick = openCombinedStudioDialog;
    $('#langSel').value = state.prefs.lang || 'en'; $('#tzSel').value = state.prefs.timezone || 'auto';
    $('#timeFmtSel').value = state.prefs.timeFormat || '12h'; $('#themeModeSel').value = state.prefs.theme || 'DARK';
    $('#hexInput').oninput = function () { var h = validHex(this.value); if (h) $('#hexSwatch').style.backgroundColor = h; };
    $('#hexResetBtn').onclick = function () { $('#hexInput').value = DEFAULT_HEX; $('#hexSwatch').style.backgroundColor = DEFAULT_HEX; };
    $('#themeOpRange').oninput = function () { $('#themeOpVal').textContent = this.value + '%'; };
    $('#scrWRange').oninput = function () { $('#scrWVal').textContent = this.value + 'px'; };
    $('#scrORange').oninput = function () { $('#scrOVal').textContent = this.value + '%'; };
    $('#defWRange').oninput = function () { $('#defWVal').textContent = this.value + '%'; };
    $('#defHRange').oninput = function () { var v = parseInt(this.value, 10); $('#defHVal').textContent = v > 0 ? (v + ' px') : 'Auto'; };
  }

  // ---- Stealth Mode: KitKat Calculator Disguise, Staged Confirmation Apply, Storage Icon + Safe Reset ----
  var pendingStealthDraft = null;
  function openStealthSettings(draftOverride) {
    var st = (hasNative() && window.NativeNotes.getStealthState) ? JSON.parse(window.NativeNotes.getStealthState() || '{}') : { mode: 'default', calcAuthMode: 'none', customTitle: 'Notes', customIconPath: '' };
    var d = draftOverride || pendingStealthDraft || {
      mode: (st.mode === 'calculator' || st.mode === 'hidden') ? st.mode : 'default',
      authMode: st.calcAuthMode || 'none',
      customTitle: st.customTitle || 'Notes',
      customIconPath: st.customIconPath || '',
      hint: st.calcHint || '',
      requireBoth: !!st.calcRequireBoth,
      pinVal: '',
      passVal: ''
    };
    pendingStealthDraft = d;

    function snapshotStealthUi() {
      if ($('#customAppTitleInp')) d.customTitle = ($('#customAppTitleInp').value || '').trim() || 'Notes';
      if ($('#calcAuthModeSel')) d.authMode = $('#calcAuthModeSel').value || 'none';
      if ($('#calcPinInp')) d.pinVal = ($('#calcPinInp').value || '').trim();
      if ($('#calcPassInp')) d.passVal = ($('#calcPassInp').value || '').trim();
      if ($('#calcHintInp')) d.hint = ($('#calcHintInp').value || '').trim();
      if ($('#calcBothChk')) d.requireBoth = !!$('#calcBothChk').checked;
    }

    var modes = [
      ['default', SVG_NOTE, 'Notes'],
      ['calculator', SVG_LOCK, 'KitKat Calculator'],
      ['hidden', SVG_HIDE, 'Hide App Icon']
    ];
    var grid = '<div class="stealth-mode-row">';
    for (var i = 0; i < modes.length; i++) {
      var m = modes[i], on = d.mode === m[0];
      grid += '<button type="button" class="action-hub-btn' + (on ? ' active-opt' : '') + '" data-stmode="' + m[0] + '">' + m[1] + '<span>' + m[2] + '</span></button>';
    }
    grid += '</div>';

    var needPinBox = d.authMode === 'pin' || d.authMode === 'bio_pin';
    var needPassBox = d.authMode === 'password' || d.authMode === 'bio_pass';

    var body =
      '<div class="stealth-block"><div class="split-org-head"><span>LAUNCHER MODE</span><span>CURRENT: ' + esc((st.mode || 'default').toUpperCase()) + '</span></div>' +
        grid +
      '</div>' +
      '<div class="stealth-block"><div class="split-org-head"><span>CUSTOM ICON &amp; TITLE</span><span>' + (d.customIconPath ? 'CUSTOM ICON' : 'DEFAULT') + '</span></div>' +
        '<div class="row-2"><input class="dialog-input" id="customAppTitleInp" maxlength="24" placeholder="App Title (Bar / Recents)" value="' + esc(d.customTitle || 'Notes') + '">' +
        '<button type="button" class="tax-act-btn" id="btnPickCustomShortcut">+ Home Shortcut</button></div>' +
        '<div class="action-hub-grid" style="margin-top:2px">' +
          '<button type="button" class="action-hub-btn" id="btnImportStorageAppIcon">' + SVG_COVER + '<span>Import Icon (Storage)</span></button>' +
          (d.customIconPath ? '<button type="button" class="action-hub-btn danger" id="btnClearStorageAppIcon">' + SVG_DEL + '<span>Restore Default Icon</span></button>' : '') +
        '</div>' +
      '</div>' +
      '<div class="stealth-block"><div class="split-org-head"><span>CALCULATOR DISGUISE AUTHENTICATION</span><span>' + esc((d.authMode || 'none').toUpperCase()) + '</span></div>' +
        '<select class="tax-select" id="calcAuthModeSel" style="margin-bottom:5px;width:100%">' +
          '<option value="none">None (Disguise Auth Disabled)</option>' +
          '<option value="biometric">Biometric Only</option>' +
          '<option value="pin">PIN Only (code + = on Calculator)</option>' +
          '<option value="password">Password Only (Key icon / long-press =)</option>' +
          '<option value="bio_pin">Biometric + PIN</option>' +
          '<option value="bio_pass">Biometric + Password</option>' +
        '</select>' +
        '<div class="row-2' + ((needPinBox || needPassBox) ? '' : ' hidden') + '" id="calcCredRow">' +
          '<input class="dialog-input' + (needPinBox ? '' : ' hidden') + '" id="calcPinInp" type="password" inputmode="numeric" value="' + esc(d.pinVal || '') + '" placeholder="' + (st.hasCalcPin ? 'PIN set (change)' : 'Enter PIN') + '">' +
          '<input class="dialog-input' + (needPassBox ? '' : ' hidden') + '" id="calcPassInp" type="password" value="' + esc(d.passVal || '') + '" placeholder="' + (st.hasCalcPassword ? 'Password set (change)' : 'Enter Password') + '">' +
        '</div>' +
        '<div class="row-2' + (d.authMode === 'none' ? ' hidden' : '') + '" id="calcHintRow"><input class="dialog-input" id="calcHintInp" placeholder="Hint (optional)" value="' + esc(d.hint || '') + '">' +
        '<label id="calcBothWrap" class="' + ((d.authMode === 'bio_pin' || d.authMode === 'bio_pass') ? '' : 'hidden') + '" style="font-size:10px;display:inline-flex;align-items:center;gap:4px"><input type="checkbox" id="calcBothChk"' + (d.requireBoth ? ' checked' : '') + '><span>Require Both</span></label></div>' +
        '<div class="tax-tools-row">' +
          (st.hasCalcPin ? '<button type="button" class="tax-act-btn danger" id="btnResetCalcPin">Reset PIN</button>' : '') +
          (st.hasCalcPassword ? '<button type="button" class="tax-act-btn danger" id="btnResetCalcPass">Reset Password</button>' : '') +
        '</div>' +
      '</div>';

    function commitStealthChanges(needRelaunchConfirm) {
      snapshotStealthUi();
      if (d.mode === 'calculator' && d.authMode === 'none') {
        showToast('Select an Unlock Method (Biometric / PIN / Password) first.');
        return;
      }
      if (hasNative() && window.NativeNotes.setCalcAuthConfig) {
        var ar = JSON.parse(window.NativeNotes.setCalcAuthConfig(d.authMode, d.pinVal, d.passVal, d.hint, !!d.requireBoth) || '{}');
        if (!ar.ok) { showToast(ar.error || 'Could not save disguise auth.'); return; }
      }
      if (hasNative() && window.NativeNotes.setCustomAppTitle) window.NativeNotes.setCustomAppTitle(d.customTitle);
      if (hasNative() && window.NativeNotes.setCustomAppIcon) window.NativeNotes.setCustomAppIcon(d.customIconPath || '');
      if (hasNative() && window.NativeNotes.setStealthMode) {
        var sr = JSON.parse(window.NativeNotes.setStealthMode(d.mode) || '{}');
        if (!sr.ok) { showToast(sr.error || 'Could not update launcher mode.'); return; }
      }
      pendingStealthDraft = null;
      calcUnlockedSession = true;
      applyStaticTranslations();
      closeDialog();
      showToast(d.mode === 'calculator' ? 'KitKat Calculator Disguise enabled!' : (d.mode === 'hidden' ? 'Drawer icon hidden. Dial *#*#<code>#*#*.' : 'Icon & Disguise saved.'));
      if (needRelaunchConfirm && d.mode === 'calculator' && window.NativeNotes.relaunchStealthTask) {
        setTimeout(function () { window.NativeNotes.relaunchStealthTask(); }, 220);
      }
    }

    showDialog({
      dialogId: 'stealth-settings',
      reopen: function () { openStealthSettings(d); },
      icon: '&#9737;', eyebrow: 'ONE-GLANCE STEALTH & DISGUISE', title: 'Icon & Disguise', wide: true, body: body,
      actions: [
        { label: 'Cancel', onClick: function () { pendingStealthDraft = null; closeDialog(); } },
        { label: 'Apply & Save', primary: true, onClick: function () {
          snapshotStealthUi();
          if (d.mode === 'calculator' && d.authMode === 'none') {
            showToast('Select Biometric, PIN, or Password before applying Calculator Disguise.');
            return;
          }
          var modeChanged = d.mode !== (st.mode || 'default');
          if (modeChanged || d.mode === 'calculator' || d.mode === 'hidden') {
            var descMsg = d.mode === 'calculator'
              ? 'Switch drawer/app to KitKat Calculator Disguise? Notes widgets & notifications will hide.'
              : (d.mode === 'hidden'
                  ? 'Hide app icon from drawer? Use *#*#<code>#*#* on dialer to reopen Notes.'
                  : 'Restore Notes app icon, widgets, and notification bar?');
            showDialog({
              icon: '&#9737;', eyebrow: 'CONFIRM CHANGES', title: 'Apply ' + d.mode.toUpperCase() + '?',
              body: '<p class="dialog-copy">' + descMsg + '</p>',
              actions: [
                { label: 'Back', onClick: function () { openStealthSettings(d); } },
                { label: 'Confirm & Apply', primary: true, onClick: function () { commitStealthChanges(modeChanged); } }
              ]
            });
          } else {
            commitStealthChanges(false);
          }
        } }
      ]
    });

    if ($('#calcAuthModeSel')) {
      $('#calcAuthModeSel').value = d.authMode || 'none';
      $('#calcAuthModeSel').onchange = function () {
        snapshotStealthUi();
        d.authMode = this.value || 'none';
        openStealthSettings(d);
      };
    }
    if ($('#btnImportStorageAppIcon')) $('#btnImportStorageAppIcon').onclick = function () {
      snapshotStealthUi();
      pendingAttachmentKind = 'custom-app-icon';
      if (hasNative()) window.NativeNotes.chooseAttachment('custom-app-icon');
    };
    if ($('#btnClearStorageAppIcon')) $('#btnClearStorageAppIcon').onclick = function () {
      snapshotStealthUi();
      d.customIconPath = '';
      openStealthSettings(d);
    };
    function handleResetCalcKey(keyType) {
      var label = keyType === 'pin' ? 'PIN' : 'Password';
      var needsWarning = (st.mode === 'calculator') && (
        (keyType === 'pin' && (st.calcAuthMode === 'pin' || st.calcAuthMode === 'bio_pin')) ||
        (keyType === 'password' && (st.calcAuthMode === 'password' || st.calcAuthMode === 'bio_pass'))
      );
      var execReset = function () {
        var r = (hasNative() && window.NativeNotes.resetCalcSecret) ? JSON.parse(window.NativeNotes.resetCalcSecret(keyType) || '{}') : {};
        if (keyType === 'pin') d.pinVal = ''; else d.passVal = '';
        if (r.revertedDisguise) {
          d.mode = 'default'; d.authMode = 'none';
          showToast(label + ' reset. Calculator Disguise disabled to prevent lockout.');
        } else {
          showToast('Calculator ' + label + ' reset.');
        }
        openStealthSettings(d);
      };
      if (needsWarning) {
        showDialog({
          icon: '&#9888;', eyebrow: 'LOCKOUT PROTECTION', title: 'Reset Calculator ' + label + '?',
          body: '<p class="dialog-copy">Calculator Disguise currently requires this ' + label + ' to open Notes. Resetting it will clear Disguise and restore the Notes icon so you are never locked out.</p>',
          actions: [{ label: 'Cancel', onClick: function () { openStealthSettings(d); } }, { label: 'Reset & Exit Disguise', danger: true, onClick: execReset }]
        });
      } else {
        execReset();
      }
    }
    if ($('#btnResetCalcPin')) $('#btnResetCalcPin').onclick = function () { handleResetCalcKey('pin'); };
    if ($('#btnResetCalcPass')) $('#btnResetCalcPass').onclick = function () { handleResetCalcKey('password'); };
    if ($('#btnPickCustomShortcut')) $('#btnPickCustomShortcut').onclick = function () {
      snapshotStealthUi();
      pendingShortcutLabel = d.customTitle || 'Notes';
      pendingAttachmentKind = 'shortcut-icon';
      if (hasNative()) window.NativeNotes.chooseAttachment('shortcut-icon');
    };
    var mBtns = $$('[data-stmode]');
    for (var mb = 0; mb < mBtns.length; mb++) mBtns[mb].onclick = function () {
      snapshotStealthUi();
      d.mode = this.getAttribute('data-stmode') || 'default';
      openStealthSettings(d);
    };
  }

  function openNotifTargetsDialog() {
    var nt = {};
    if (hasNative() && window.NativeNotes.getNotifTargetsJson) {
      try { nt = JSON.parse(window.NativeNotes.getNotifTargetsJson() || '{}'); } catch (e) { }
    }
    var curPriv = !!nt.isPrivate;
    var curKind = (nt.kind === 'article' || nt.kind === 'file') ? nt.kind : 'note';
    var fOpts = '<option value="">Root (None)</option>';
    var flds = (state.folders || []).filter(function (f) { return f && !f.trashedAt; }).sort(function (a, b) { return (a.assignedNumber || 9999) - (b.assignedNumber || 9999); });
    for (var fi = 0; fi < flds.length; fi++) {
      var fd = flds[fi];
      fOpts += '<option value="' + esc(fd.id) + '" data-fname="' + esc(fd.name) + '">' + esc((fd.isPrivate ? '[Private] ' : '') + '#' + (fd.assignedNumber || '-') + ' · ' + fd.name) + '</option>';
    }
    var sOpts = '<option value="">Root (None)</option>';
    var subs = state.subsections || [];
    for (var si = 0; si < subs.length; si++) {
      var sb = subs[si];
      sOpts += '<option value="' + esc(sb.id) + '" data-sname="' + esc(sb.name) + '">' + esc((sb.isPrivate ? '[Private] ' : '') + '[' + sectionOriginName(sb.sectionKey) + '] #' + (sb.order || 1) + ' · ' + sb.name) + '</option>';
    }

    var body =
      '<div class="compact-form">' +
      '<div class="stealth-block"><div class="split-org-head"><span class="org-ico-lbl">' + SVG_SPACE + '<span>Space &amp; Default Type</span></span><span>DEFAULTS</span></div>' +
        '<div class="five-action-dock" style="margin-bottom:4px">' +
          '<button type="button" class="act5-btn' + (!curPriv ? ' primary' : '') + '" id="ntSpaceStd">' + SVG_SPACE + '<span>Standard</span></button>' +
          '<button type="button" class="act5-btn' + (curPriv ? ' primary' : '') + '" id="ntSpacePriv">' + SVG_LOCK + '<span>Private</span></button>' +
          '<button type="button" class="act5-btn' + (curKind === 'note' ? ' primary' : '') + '" data-ntkind="note">' + SVG_NOTE + '<span>Note</span></button>' +
          '<button type="button" class="act5-btn' + (curKind === 'article' ? ' primary' : '') + '" data-ntkind="article">' + SVG_ART + '<span>Article</span></button>' +
          '<button type="button" class="act5-btn' + (curKind === 'file' ? ' primary' : '') + '" data-ntkind="file">' + SVG_FILE + '<span>File</span></button>' +
        '</div>' +
      '</div>' +
      '<div class="stealth-block"><div class="split-org-head"><span class="org-ico-lbl">' + SVG_FOLDER + '<span>Folder &amp; Subsection Targets</span></span><span>DESTINATION</span></div>' +
        '<div class="row-2">' +
          '<div><label class="dialog-label" style="margin-top:0">Subsection</label>' +
          '<select class="dialog-select" id="ntSubSel">' + sOpts + '</select>' +
          '<input class="dialog-input" id="ntSubInp" style="margin-bottom:0" placeholder="Or type subsection" value="' + esc(nt.subSectionName || '') + '"></div>' +
          '<div><label class="dialog-label" style="margin-top:0">Folder</label>' +
          '<select class="dialog-select" id="ntFldSel">' + fOpts + '</select>' +
          '<input class="dialog-input" id="ntFldInp" style="margin-bottom:0" placeholder="Or type folder" value="' + esc(nt.folderName || '') + '"></div>' +
        '</div>' +
      '</div>' +
      '<div class="stealth-block" style="margin-bottom:0"><div class="split-org-head"><span class="org-ico-lbl">' + SVG_CAT + '<span>Category &amp; Tags Targets</span></span><span>OPTIONAL</span></div>' +
        '<div class="row-2">' +
          '<input class="dialog-input" id="ntCatInp" style="margin-bottom:0" placeholder="Category" value="' + esc(nt.category || '') + '">' +
          '<input class="dialog-input" id="ntTagInp" style="margin-bottom:0" placeholder="Tags" value="' + esc(nt.tag || '') + '">' +
        '</div>' +
      '</div>' +
      '</div>';

    showDialog({
      dialogId: 'notif-targets',
      reopen: openNotifTargetsDialog,
      icon: '&#127919;', eyebrow: 'SETTINGS · CAPTURE TARGETS', title: 'Notification Tile Targets', wide: true, body: body,
      actions: [
        { label: 'Cancel', onClick: openNotificationSettings },
        { label: 'Clear Targets', danger: true, onClick: function () {
          if (hasNative() && window.NativeNotes.clearNotifTargets) window.NativeNotes.clearNotifTargets();
          showToast('Notification Tile Targets cleared.');
          openNotificationSettings();
        } },
        { label: 'Done', primary: true, onClick: function () {
          var subSel = $('#ntSubSel'), fldSel = $('#ntFldSel');
          var sId = subSel && subSel.value ? subSel.value : '';
          var fId = fldSel && fldSel.value ? fldSel.value : '';
          var sName = ($('#ntSubInp') ? $('#ntSubInp').value : '').trim();
          var fName = ($('#ntFldInp') ? $('#ntFldInp').value : '').trim();
          var payload = {
            isPrivate: curPriv,
            kind: curKind,
            subSectionId: sId,
            subSectionName: sName,
            folderId: fId,
            folderName: fName,
            category: ($('#ntCatInp') ? $('#ntCatInp').value : '').trim(),
            tag: ($('#ntTagInp') ? $('#ntTagInp').value : '').trim()
          };
          if (hasNative() && window.NativeNotes.setNotifTargetsJson) {
            window.NativeNotes.setNotifTargetsJson(JSON.stringify(payload));
          }
          showToast('Notification Tile Targets saved.');
          openNotificationSettings();
        } }
      ]
    });
    if ($('#ntSubSel') && nt.subSectionId) $('#ntSubSel').value = nt.subSectionId;
    if ($('#ntFldSel') && nt.folderId) $('#ntFldSel').value = nt.folderId;
    if ($('#ntSubSel')) $('#ntSubSel').onchange = function () {
      var op = this.options[this.selectedIndex];
      if ($('#ntSubInp')) $('#ntSubInp').value = (op && op.getAttribute('data-sname')) ? op.getAttribute('data-sname') : '';
    };
    if ($('#ntFldSel')) $('#ntFldSel').onchange = function () {
      var op = this.options[this.selectedIndex];
      if ($('#ntFldInp')) $('#ntFldInp').value = (op && op.getAttribute('data-fname')) ? op.getAttribute('data-fname') : '';
    };
    if ($('#ntSpaceStd')) $('#ntSpaceStd').onclick = function () {
      curPriv = false;
      this.classList.add('primary');
      if ($('#ntSpacePriv')) $('#ntSpacePriv').classList.remove('primary');
    };
    if ($('#ntSpacePriv')) $('#ntSpacePriv').onclick = function () {
      curPriv = true;
      this.classList.add('primary');
      if ($('#ntSpaceStd')) $('#ntSpaceStd').classList.remove('primary');
    };
    var kBtns = $$('[data-ntkind]');
    for (var kb = 0; kb < kBtns.length; kb++) kBtns[kb].onclick = function () {
      curKind = this.getAttribute('data-ntkind') || 'note';
      for (var kj = 0; kj < kBtns.length; kj++) kBtns[kj].classList.toggle('primary', kBtns[kj].getAttribute('data-ntkind') === curKind);
    };
  }

  function openNotificationSettings() {
    var quickOn = hasNative() && window.NativeNotes.isQuickNotificationEnabled ? window.NativeNotes.isQuickNotificationEnabled() : true;
    var nt = {};
    if (hasNative() && window.NativeNotes.getNotifTargetsJson) {
      try { nt = JSON.parse(window.NativeNotes.getNotifTargetsJson() || '{}'); } catch (e) { }
    }
    var tgtParts = [];
    if (nt.isPrivate) tgtParts.push('Private Space');
    if (nt.kind && nt.kind !== 'note') tgtParts.push(nt.kind === 'article' ? 'Article' : 'File');
    if (nt.subSectionName) tgtParts.push('Subsection: ' + nt.subSectionName);
    if (nt.folderName) tgtParts.push('Folder: ' + nt.folderName);
    if (nt.category) tgtParts.push('Category: ' + nt.category);
    if (nt.tag) tgtParts.push('Tags: ' + nt.tag);
    var tgtSummary = tgtParts.length ? tgtParts.join(' · ') : 'Default (Standard · Notes Root)';

    showDialog({
      dialogId: 'notif-settings',
      reopen: openNotificationSettings,
      icon: '&#128276;', eyebrow: 'NOTIFICATIONS & WIDGET', title: t('notifBar'),
      body: '<label class="toggle-row"><span>Notification Quick Capture Bar</span><input type="checkbox" id="notifQuickChk"' + (quickOn ? ' checked' : '') + '></label>' +
            '<div class="stealth-block" style="margin-top:8px"><div class="split-org-head"><span class="org-ico-lbl">' + SVG_EDIT_SM + '<span>Notification Tile Targets</span></span><span>' + (tgtParts.length ? 'SET' : 'DEFAULT') + '</span></div>' +
              '<p class="dialog-copy" id="notifTgtSummaryTxt" style="margin:2px 0 8px">' + esc(tgtSummary) + '</p>' +
              '<div class="five-action-dock" style="margin-bottom:0">' +
                '<button type="button" class="act5-btn" id="btnOpenNotifTargets">' + SVG_EDIT_SM + '<span>Notification Tile Targets</span></button>' +
                '<button type="button" class="act5-btn" id="btnClearNotifTargets">' + SVG_DEL + '<span>Clear Targets</span></button>' +
              '</div>' +
            '</div>' +
            '<p class="dialog-copy">Steps: Title -> Content -> Type -> Subsection -> Folder -> Category -> Tags. Type &amp; send "reset" on Reset to clear; Done saves immediately at any step (Drafts sync automatically even when app is closed).</p>',
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Apply', primary: true, onClick: function () {
          var on = $('#notifQuickChk').checked;
          if (on && hasNative() && window.NativeNotes.requestNotificationPermission) window.NativeNotes.requestNotificationPermission();
          syncNotificationsToNative(on);
          closeDialog(); render(); showToast(on ? 'Notification bar active.' : 'Quick capture bar off.');
        } }
      ]
    });
    if ($('#btnOpenNotifTargets')) $('#btnOpenNotifTargets').onclick = openNotifTargetsDialog;
    if ($('#btnClearNotifTargets')) $('#btnClearNotifTargets').onclick = function () {
      if (hasNative() && window.NativeNotes.clearNotifTargets) window.NativeNotes.clearNotifTargets();
      if ($('#notifTgtSummaryTxt')) $('#notifTgtSummaryTxt').textContent = 'Default (Standard · Notes Root)';
      showToast('Cleared Notification Tile Targets.');
    };
  }

  function openFaqDialog() {
    var faqs = [
      ['1. 5 Balanced Bottom Action Buttons & + Import', 'Tap + Note, + Article, + Folder, + File, or + Import directly at the bottom from any section (including Categories & Tags). Tapping + Import gives quick Import File or Import Folder with Storage/SD directory support.'],
      ['2. Independent Section # Counts & Cross-Section Move', 'Notes, Articles, Folders, Files, Drafts, Hidden, Archived, Trash, Categories & Tags each maintain their own independent #1, #2, #3... count per space. Moving any item (e.g. Article #1 -> Notes) automatically reassigns the next free # in the destination section and shifts the source cleanly.'],
      ['3. Step-by-Step Notification Tile & In-Widget Replica', 'Notification Tile runs on a dedicated Foreground Service so every step (Title -> Content -> Type -> Subsection -> Folder -> Category -> Tags), Reset ("reset"), and Done work even when the app is closed. On the Home Screen Widget, Type, Space, Subsection, Folder, Category, Tags, navigation & Reset confirmation all run inside the widget without popups; freeform typing opens a minimal IME bar due to Android launcher security rules.'],
      ['4. Nested Subfolders & External Share Import', 'Create nested subfolders and move folders inside subfolders cleanly. Sharing any file(s) from an external app directly into Notes imports them automatically into Files with origin tracking.'],
      ['5. Cross-Section Multi-Select, Merge & Scoped Export', 'Long-press cards across multiple sections without losing your selection ("Done (N)"), then Merge 2+ Notes/Articles or Folders in Ascending/Descending order or Export any Specific Section or selection as ZIP / 7z.'],
      ['6. Settings Backup & Restore + Exact Timer', 'In Settings -> Backup & Export, use the top Settings Backup & Restore controls to back up or restore themes, HEX color, opacity, lock toggles, ambience, sounds, and time/language separately from Workspace backups. Exact Timer also supports "Delete Permanently" when a countdown expires.'],
      ['7. Visual Theme, Combined & UI Sounds Studios + 3 Maps (v3.0.7)', 'Switch cleanly between UI Sounds Studio, Theme Studio, and Combined Studio. Search Categories & Tags independently, assign any of ' + UI_SOUND_EVENTS.length + ' per-element UI sounds, schedule packs by Date & Time, bundle .usntheme packages, or download the dedicated v3.0.7 Maps.'],
      ['8. Trackball, Files +, Notepad Slide Panel & Mini Theatre (v3.0.7)', 'Open the minimal ice-frost arrow handle in Notepad for 10 uniform tool buttons (including direct Fullscreen Mini Theatre launch), Pick Folder/File in Mini Theatre Set Content, or pull up the Bottom Slide Panel for + Note..+ Import above Search. Security & Locks default to Biometric.']
    ];
    var html = '<div class="trash-folder-list" style="max-height:58vh">';
    for (var i = 0; i < faqs.length; i++) html += '<div class="faq-item"><div class="faq-q">' + esc(faqs[i][0]) + '</div><div class="faq-a">' + esc(faqs[i][1]) + '</div></div>';
    html += '</div>';
    showDialog({ dialogId: 'faq-guide', icon: '?', eyebrow: 'USER GUIDE · v3.0.7', title: t('faqGuide'), wide: true, body: html, actions: [{ label: 'Close', primary: true, onClick: closeDialog }] });
  }

  function openLicenseDialog() {
    showDialog({
      icon: '&copy;', eyebrow: 'LEGAL · UNIQUE SELECT', title: 'Proprietary Software License', wide: true,
      body: '<pre class="license-pre">' + esc(PROPRIETARY_LICENSE) + '</pre>',
      actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
  }

  function openAboutSupport() {
    var devInfo = { release: 'Android', sdk: 'API', model: 'Device' };
    if (hasNative() && window.NativeNotes.getDeviceInfo) { try { devInfo = JSON.parse(window.NativeNotes.getDeviceInfo()); } catch (e) { } }
    var devLine = (devInfo.model || 'Android') + ' · Android ' + (devInfo.release || '') + ' (API ' + (devInfo.sdk || '') + ')';
    var body =
      '<div class="about-hero-box"><div class="about-hero-title">Notes <span class="about-ver">v3.0.7</span></div><p class="dialog-copy">By <strong>Unique Select</strong></p><div class="about-device-pill">' + esc(devLine) + '</div>' +
      '<p class="dialog-copy">Proprietary Software License · Copyright (c) 2026 Unique Select. All rights reserved.</p></div>' +
      '<div class="action-hub-grid" style="margin-bottom:6px"><button class="action-hub-btn" id="aboutFaqBtn">' + SVG_ART + '<span>FAQ &amp; Guide</span></button><button class="action-hub-btn" id="aboutLicBtn">' + SVG_FILE + '<span>License</span></button></div>' +
      '<label class="dialog-label">Support via Cryptocurrency</label>' +
      '<select class="dialog-select" id="selectCryptoCoin"><option value="btc">Bitcoin (BTC)</option><option value="bnb">Binance (BNB / BEP20)</option><option value="usdc">USDC (ERC20 / Polygon)</option><option value="usdt">USDT (TRC20 / BEP20)</option><option value="sol">Solana (SOL)</option><option value="matic">Polygon (POL / MATIC)</option><option value="trx">Tron (TRX)</option><option value="ltc">Litecoin (LTC)</option></select>' +
      '<div class="crypto-address-card"><div class="crypto-coin-badge" id="cryptoBadge">' + CRYPTO_DATA.btc.network + '</div><div class="crypto-address-text" id="cryptoAddr">' + CRYPTO_DATA.btc.address + '</div><button class="hex-btn" id="btnCopyCrypto" type="button" style="margin-left:0">Copy Address</button></div>';
    showDialog({
      dialogId: 'about-support',
      reopen: openAboutSupport,
      icon: '#', eyebrow: 'ABOUT & SUPPORT US', title: 'Unique Select', body: body,
      actions: [{ label: 'GitHub Repo', onClick: function () { if (hasNative() && window.NativeNotes.openUrl) window.NativeNotes.openUrl(REPO_URL); } }, { label: 'Close', primary: true, onClick: closeDialog }]
    });
    $('#aboutFaqBtn').onclick = openFaqDialog;
    $('#aboutLicBtn').onclick = openLicenseDialog;
    $('#selectCryptoCoin').onchange = function () { var d = CRYPTO_DATA[this.value] || CRYPTO_DATA.btc; $('#cryptoBadge').textContent = d.network; $('#cryptoAddr').textContent = d.address; };
    $('#btnCopyCrypto').onclick = function () { if (hasNative() && window.NativeNotes.copyText) window.NativeNotes.copyText($('#cryptoAddr').textContent); showToast('Address copied.'); };
  }

  // ---- Note / Article Editor ----
  function syncEditorFeatureBar() {
    if (!editorNote) return;
    if (editorNote.featureAuto) {
      editorNote.featureImage = null;
      editorNote.featureAuto = false;
      editorNote.noAutoCover = true;
    }
    var hasF = !!(editorNote.featureImage && editorNote.featureImage.path);
    $('#editorFeatureBar').classList.toggle('hidden', !hasF);
    $('#editorFeatureBtn').classList.toggle('active', hasF);
    if (hasF) { $('#editorFeaturePreview').src = attachmentUrl(editorNote.featureImage); $('#editorFeatureBadge').textContent = 'Custom Cover'; }
  }

  function updateEditorFolderButton() {
    if (!editorNote) return;
    var f = currentFolder(editorNote.folderId);
    var label = f ? ('#' + (f.assignedNumber || '-') + ' ' + f.name + (f.isPrivate ? ' (Private)' : '')) : (editorNote.isPrivate ? 'Root (Private)' : t('folder'));
    $('#editorFolderBtn').innerHTML = SVG_FOLDER + '<span>' + esc(label) + '</span>';
    $('#editorFolderBtn').classList.toggle('active', !!f);
  }

  function openEditorFolderPicker() {
    if (!editorNote) return;
    if (editorFileTarget) {
      var ft = editorFileTarget;
      openDualSpaceFolderModal({
        eyebrow: 'FILE FOLDER & SECTION',
        title: 'Move / Place File',
        summary: 'Move "' + (ft.item.name || 'File') + '" to any Parent Folder, Subfolder, Section, or Subsection.',
        initialPrivate: !!ft.item.isPrivate,
        initialFolderId: ft.folder ? ft.folder.id : '__root__',
        initialSection: ft.item.originSection || currentSectionSubKey(),
        initialSubSectionId: ft.item.subSectionId || null,
        allowKeepSection: true,
        onApply: function (targetFid, targetPriv, fld, createdNew, targetSec, targetSubId) {
          if (ft.kind === 'sfile') {
            ft.item.isPrivate = !!targetPriv;
            if (targetSec && targetSec !== '__keep__') applyUniversalSectionToItem(ft.item, 'sfile', targetSec, targetSubId);
            else ft.item.subSectionId = targetSubId || null;
          }
          closeDialog();
          persist(createdNew ? 'Folder created & assigned.' : 'Placement updated.');
        }
      });
      return;
    }
    openDualSpaceFolderModal({
      eyebrow: 'NOTEPAD FOLDER & SPACE',
      title: 'Select or Create Folder',
      summary: 'Search & select Parent Folder, Subfolder, Section & Subsection, or create one below.',
      initialPrivate: !!editorNote.isPrivate,
      initialFolderId: editorNote.folderId || '__root__',
      initialSection: editorNote.originSection || (editorNote.kind === 'article' ? 'articles' : 'notes'),
      initialSubSectionId: editorNote.subSectionId || null,
      allowKeepSection: true,
      onApply: function (targetFid, targetPriv, fld, createdNew, targetSec, targetSubId) {
        editorNote.folderId = targetFid;
        editorNote.isPrivate = !!targetPriv;
        if (fld) editorNote.isPrivate = !!fld.isPrivate;
        if (targetSec && targetSec !== '__keep__') editorNote.originSection = targetSec;
        if (targetSubId !== undefined) editorNote.subSectionId = targetSubId;
        updateEditorSpaceButton(!!editorNote.isPrivate);
        updateEditorFolderButton();
        closeDialog();
        if (createdNew) writeWorkspace(function () { updateOverview(); render(); showToast('Folder created & assigned.'); });
        else showToast('Folder & placement selected.');
      }
    });
  }

  function applyFocusLockState() {
    $('#editorPanel').classList.toggle('editor-locked', editorPadLocked);
    $('#editorPanel').classList.toggle('editor-readonly', editorPadLocked && editorLockReadOnly);
    if ($('#editorToolsDrawer')) $('#editorToolsDrawer').classList.toggle('hidden', editorPadLocked);
    if (editorPadLocked) { editorToolsOpen = false; syncEditorToolsDrawer(); }
    $('#editorLockedBar').classList.toggle('hidden', !editorPadLocked);
    var editable = !editorPadLocked || !editorLockReadOnly;
    $('#noteContent').setAttribute('contenteditable', editable ? 'true' : 'false');
    $('#noteTitle').readOnly = !editable;
    if ($('#editorDesc')) $('#editorDesc').readOnly = !editable;
    if (editorPadLocked) {
      $('#editorLockModeBadge').textContent = editorLockReadOnly ? t('padReadMode') : t('padWriteMode');
      $('#editorLockedSave').classList.toggle('hidden', editorLockReadOnly);
    }
  }

  function setNotepadLock(locked, readOnly) {
    editorPadLocked = !!locked;
    if (typeof readOnly === 'boolean') editorLockReadOnly = readOnly;
    applyFocusLockState();
  }

  function openFolderSafely(fld) {
    if (!fld) return;
    var scope = 'folder_' + fld.id;
    var enter = function () {
      exitSearchMode(); universalSearch = false; folderId = fld.id;
      view = 'notes'; filter = 'all'; folderSubTab = 'all'; query = ''; render();
    };
    if (fld.locked && !sessionUnlocked[scope]) {
      promptUnlock(scope, 'Folder Locked', 'Verify PIN, Password, or Biometric to open "' + (fld.name || 'Folder') + '".', true, function () {
        sessionUnlocked[scope] = true; enter();
      });
    } else enter();
  }

  function openItemSecretSetup(scope, fixedType, onDone) {
    var body =
      (!fixedType ? '<select class="dialog-select" id="itemSetType"><option value="pin">PIN (Numeric)</option><option value="password">Password</option></select>' : '') +
      '<input class="dialog-input" id="itemSecret1" type="' + (fixedType === 'pin' ? 'tel' : 'password') + '" placeholder="Enter 4+ characters">' +
      '<input class="dialog-input" id="itemSecret2" type="' + (fixedType === 'pin' ? 'tel' : 'password') + '" placeholder="Confirm">';
    showDialog({
      icon: '&#128273;', eyebrow: 'EXCLUSIVE LOCK KEY', title: fixedType === 'pin' ? 'Set Exclusive PIN' : 'Set Exclusive Password', body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Save Key', primary: true, onClick: function () {
          var tpe = fixedType || ($('#itemSetType') ? $('#itemSetType').value : 'pin');
          var s1 = $('#itemSecret1').value.trim(), s2 = $('#itemSecret2').value.trim();
          if (s1.length < 4) { showToast('Use at least 4 characters.'); return; }
          if (s1 !== s2) { showToast('Entries do not match.'); return; }
          if (hasNative() && window.NativeNotes.setSectionSecret) {
            var res = JSON.parse(window.NativeNotes.setSectionSecret(scope, tpe, s1));
            if (!res.ok) { showToast(res.error || 'Failed.'); return; }
            refreshLockConfig();
          }
          if (onDone) onDone(tpe);
        } }
      ]
    });
  }

  function openItemLockDialog(item, kind, fromEditor) {
    refreshLockConfig();
    var scope = (kind === 'folder' ? 'folder_' : 'note_') + item.id;
    var sc = (lockConfig.sectionSecrets && lockConfig.sectionSecrets[scope]) || {};
    var titleTxt = item.title || item.name || (kind === 'folder' ? 'Folder' : 'Note');
    var pinTxt = sc.hasPin ? 'Custom PIN Set' : 'Set Exclusive PIN';
    var passTxt = sc.hasPass ? 'Custom Pass Set' : 'Set Exclusive Password';
    var body =
      '<p class="dialog-copy">Status: <b>' + (item.locked ? 'Locked' : 'Unlocked') + '</b> · PIN: <b>' + (sc.hasPin ? 'Exclusive' : 'Inherited') + '</b> · Password: <b>' + (sc.hasPass ? 'Exclusive' : 'Inherited') + '</b></p>' +
      '<div class="action-hub-grid">' +
        '<button type="button" class="action-hub-btn ' + (item.locked ? 'active-opt ' : '') + 'full-span" id="itemLockToggle">' + SVG_LOCK + '<span>' + (item.locked ? 'Unlock / Remove Lock' : 'Enable Lock Now') + '</span></button>' +
        '<button type="button" class="action-hub-btn' + (sc.hasPin ? ' active-opt' : '') + '" id="itemSetPin">' + SVG_EDIT_SM + '<span>' + pinTxt + '</span></button>' +
        '<button type="button" class="action-hub-btn' + (sc.hasPass ? ' active-opt' : '') + '" id="itemSetPass">' + SVG_EDIT_SM + '<span>' + passTxt + '</span></button>' +
        '<button type="button" class="action-hub-btn danger full-span" id="itemRstKey">' + SVG_RESET + '<span>Reset Exclusive Keys</span></button>' +
      '</div>';
    showDialog({
      dialogId: 'item-lock:' + scope,
      reopen: function () { openItemLockDialog(item, kind, fromEditor); },
      icon: '&#128274;', eyebrow: kind === 'folder' ? 'FOLDER LOCK' : 'NOTE LOCK', title: titleTxt, body: body,
      actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
    function finishLockChange(msg) {
      item.updatedAt = now();
      if (fromEditor && editorNote && editorNote.id === item.id) { editorNote.locked = !!item.locked; showToast(msg); }
      persist(msg);
    }
    $('#itemLockToggle').onclick = function () {
      if (item.locked) {
        promptUnlock(scope, 'Unlock ' + (kind === 'folder' ? 'Folder' : 'Note'), 'Verify PIN, Password, or Biometric to unlock.', true, function () {
          item.locked = false; closeDialog(); finishLockChange((kind === 'folder' ? 'Folder' : 'Note') + ' unlocked.');
        });
      } else {
        item.locked = true; sessionUnlocked[scope] = true; closeDialog(); finishLockChange((kind === 'folder' ? 'Folder' : 'Note') + ' locked.');
      }
    };
    $('#itemSetPin').onclick = function () {
      var applyPin = function () {
        openItemSecretSetup(scope, 'pin', function () {
          item.locked = true; sessionUnlocked[scope] = true; closeDialog(); finishLockChange('Exclusive PIN saved & lock enabled.');
        });
      };
      if (item.locked || sc.hasPin || sc.hasPass) promptUnlock(scope, 'Verify Identity', 'Verify current key to change PIN.', true, applyPin);
      else applyPin();
    };
    $('#itemSetPass').onclick = function () {
      var applyPass = function () {
        openItemSecretSetup(scope, 'password', function () {
          item.locked = true; sessionUnlocked[scope] = true; closeDialog(); finishLockChange('Exclusive Password saved & lock enabled.');
        });
      };
      if (item.locked || sc.hasPin || sc.hasPass) promptUnlock(scope, 'Verify Identity', 'Verify current key to change Password.', true, applyPass);
      else applyPass();
    };
    $('#itemRstKey').onclick = function () {
      if (!sc.hasPin && !sc.hasPass) { showToast('No exclusive PIN or Password set.'); return; }
      promptUnlock(scope, 'Reset Exclusive Key', 'Verify before clearing exclusive credentials.', true, function () {
        if (hasNative() && window.NativeNotes.clearSectionSecret) { window.NativeNotes.clearSectionSecret(scope, 'both'); refreshLockConfig(); }
        openItemLockDialog(item, kind, fromEditor); showToast('Exclusive key reset to inherited security.');
      });
    };
  }

  function openNotepadLockPicker() {
    refreshLockConfig();
    var hasNpAuth = !!(lockConfig.sectionLocks && lockConfig.sectionLocks.notepad);
    var npSec = (lockConfig.sectionSecrets && lockConfig.sectionSecrets.notepad) || {};
    var authStatus = hasNpAuth ? ('PIN / Pass / Bio ON' + ((npSec.hasPin || npSec.hasPass) ? ' (Custom Key)' : '')) : 'Tap to set PIN / Pass / Bio';
    var body =
      '<p class="dialog-copy">Choose Focus Lock mode. You cannot leave Notepad until unlocked.</p>' +
      '<div class="action-hub-grid">' +
        '<button class="action-hub-btn" id="lockModeWriteBtn">' + SVG_EDIT_SM + '<span>Write &amp; Read Mode</span></button>' +
        '<button class="action-hub-btn" id="lockModeReadBtn">' + SVG_LOCK + '<span>Read-Only Mode</span></button>' +
        '<button class="action-hub-btn" id="lockModeMtBtn">&#128274;<span>Mini Theatre Lock</span></button>' +
        '<button class="action-hub-btn" id="lockModeAuthBtn">' + SVG_SPACE + '<span>Notepad Security (' + esc(authStatus) + ')</span></button>' +
      '</div>';
    showDialog({
      dialogId: 'pad-lock',
      reopen: openNotepadLockPicker,
      icon: '&#128274;', eyebrow: 'NOTEPAD FOCUS LOCK', title: 'Choose Lock Mode', body: body, actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
    function engage(isReadOnly) {
      closeDialog();
      if (hasNpAuth && !sessionUnlocked.notepad) {
        promptUnlock('notepad', 'Authorize Notepad Lock', 'Verify PIN, Password, or Biometric to engage lock.', true, function () {
          setNotepadLock(true, isReadOnly); showToast(isReadOnly ? 'Locked: Read-Only Mode' : 'Locked: Write & Read Mode');
        });
      } else { setNotepadLock(true, isReadOnly); showToast(isReadOnly ? 'Locked: Read-Only Mode' : 'Locked: Write & Read Mode'); }
    }
    $('#lockModeWriteBtn').onclick = function () { engage(false); };
    $('#lockModeReadBtn').onclick = function () { engage(true); };
    if ($('#lockModeMtBtn')) $('#lockModeMtBtn').onclick = function () { openMiniTheatreSecurityDialog(null, editorNote); };
    $('#lockModeAuthBtn').onclick = function () { openSecuritySettings(true); };
  }

  function applyMediaLayout(el) {
    if (!el) return;
    var w = parseInt(el.getAttribute('data-width'), 10);
    if (isNaN(w) || w < 15 || w > 100) w = state.prefs.defaultMediaWidth || 50;
    var h = parseInt(el.getAttribute('data-height'), 10);
    if (isNaN(h) || h < 0) h = state.prefs.defaultMediaHeight || 0;
    var align = el.getAttribute('data-align') || 'center';
    if (align === 'full') w = 100;
    var target = (el.parentNode && el.parentNode.classList && el.parentNode.classList.contains('media-vid-wrap')) ? el.parentNode : el;
    target.setAttribute('data-align', align);
    target.style.width = w + '%';
    el.style.width = (target === el) ? (w + '%') : '100%';
    el.style.height = h > 0 ? (h + 'px') : 'auto';
  }

  function hydrateContent(content, assets) {
    var holder = document.createElement('div');
    holder.innerHTML = sanitizeHtml(content);
    var nodes = $$('[data-asset-id]', holder);
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i], id = el.getAttribute('data-asset-id'), asset = null;
      for (var j = 0; j < assets.length; j++) if (assets[j].id === id) { asset = assets[j]; break; }
      if (!asset || !asset.path) { el.parentNode.removeChild(el); continue; }
      if (el.tagName === 'IMG' || el.tagName === 'VIDEO') {
        el.src = attachmentUrl(asset);
        if (!el.getAttribute('data-width')) el.setAttribute('data-width', String(state.prefs.defaultMediaWidth || 50));
        if (!el.getAttribute('data-height')) el.setAttribute('data-height', String(state.prefs.defaultMediaHeight || 0));
        if (!el.getAttribute('data-align')) el.setAttribute('data-align', 'center');
        if (el.tagName === 'IMG') { el.alt = asset.name || 'Image'; applyMediaLayout(el); }
        else {
          el.setAttribute('controls', ''); el.setAttribute('playsinline', '');
          var wrap = document.createElement('div'); wrap.className = 'media-vid-wrap'; wrap.setAttribute('contenteditable', 'false');
          el.parentNode.insertBefore(wrap, el); wrap.appendChild(el);
          var btn = document.createElement('button'); btn.type = 'button'; btn.className = 'media-cfg-pill';
          btn.setAttribute('data-vid-cfg', id); btn.textContent = 'Resize / Position';
          wrap.appendChild(btn); applyMediaLayout(el);
        }
      } else el.textContent = asset.name || 'Attachment';
    }
    return holder.innerHTML;
  }

  function dehydrateContent(content) {
    var holder = document.createElement('div');
    holder.innerHTML = content || '';
    var wraps = $$('.media-vid-wrap', holder);
    for (var w = 0; w < wraps.length; w++) {
      var wr = wraps[w], vid = wr.querySelector('video');
      if (vid) wr.parentNode.insertBefore(vid, wr);
      wr.parentNode.removeChild(wr);
    }
    holder.innerHTML = sanitizeHtml(holder.innerHTML);
    var media = $$('img,video', holder); for (var i = 0; i < media.length; i++) media[i].removeAttribute('src');
    var links = $$('a[data-asset-id]', holder); for (var j = 0; j < links.length; j++) links[j].removeAttribute('href');
    return sanitizeHtml(holder.innerHTML);
  }

  function openMediaFormatDialog(mediaEl) {
    if (editorPadLocked && editorLockReadOnly) return;
    var isVid = mediaEl.tagName === 'VIDEO';
    var curW = parseInt(mediaEl.getAttribute('data-width'), 10); if (isNaN(curW)) curW = state.prefs.defaultMediaWidth || 50;
    var curH = parseInt(mediaEl.getAttribute('data-height'), 10); if (isNaN(curH)) curH = state.prefs.defaultMediaHeight || 0;
    var curA = mediaEl.getAttribute('data-align') || 'center';

    var body =
      '<div class="range-row"><div class="range-row-head"><span>Width</span><b id="medWVal">' + curW + '%</b></div><input id="medWRng" type="range" min="20" max="100" step="5" value="' + curW + '"></div>' +
      '<div class="mini-pill-row" style="margin-bottom:8px"><button type="button" data-wpre="25">25%</button><button type="button" data-wpre="50">50%</button><button type="button" data-wpre="75">75%</button><button type="button" data-wpre="100">100%</button></div>' +
      '<div class="range-row"><div class="range-row-head"><span>Height (0 = Auto)</span><b id="medHVal">' + (curH > 0 ? (curH + ' px') : 'Auto') + '</b></div><input id="medHRng" type="range" min="0" max="480" step="20" value="' + curH + '"></div>' +
      '<label class="dialog-label">Position / Alignment</label>' +
      '<select class="dialog-select" id="medAlignSel"><option value="center">Center</option><option value="left">Left</option><option value="right">Right</option><option value="float-left">Wrap Left</option><option value="float-right">Wrap Right</option><option value="full">Full Width</option></select>' +
      '<div class="action-hub-grid" style="margin-top:6px"><button type="button" class="action-hub-btn" id="medUpBtn">' + SVG_UP + '<span>Move Up</span></button><button type="button" class="action-hub-btn" id="medDnBtn">' + SVG_DN + '<span>Move Down</span></button>' +
      '<button type="button" class="action-hub-btn full-span" id="medSaveDefBtn">' + SVG_COVER + '<span>Save W &amp; H as Default</span></button></div>';

    showDialog({
      icon: '&#9635;', eyebrow: isVid ? 'VIDEO LAYOUT' : 'IMAGE LAYOUT', title: 'Size & Position', body: body,
      actions: [
        { label: 'Remove', danger: true, onClick: function () {
          var blk = (mediaEl.parentNode && (mediaEl.parentNode.tagName === 'P' || mediaEl.parentNode.classList.contains('media-vid-wrap'))) ? mediaEl.parentNode : mediaEl;
          blk.parentNode.removeChild(blk); closeDialog(); updateEditorCount(); syncEditorFeatureBar();
        } },
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Apply', primary: true, onClick: function () {
          var w = parseInt($('#medWRng').value, 10) || 50, h = parseInt($('#medHRng').value, 10) || 0, a = $('#medAlignSel').value;
          if (a === 'full') w = 100;
          mediaEl.setAttribute('data-width', String(w)); mediaEl.setAttribute('data-height', String(h)); mediaEl.setAttribute('data-align', a);
          applyMediaLayout(mediaEl); closeDialog(); showToast('Updated.');
        } }
      ]
    });
    $('#medAlignSel').value = curA;
    $('#medWRng').oninput = function () { $('#medWVal').textContent = this.value + '%'; };
    $('#medHRng').oninput = function () { var v = parseInt(this.value, 10); $('#medHVal').textContent = v > 0 ? (v + ' px') : 'Auto'; };
    var pres = $$('[data-wpre]');
    for (var p = 0; p < pres.length; p++) pres[p].onclick = function () { var v = this.getAttribute('data-wpre'); $('#medWRng').value = v; $('#medWVal').textContent = v + '%'; };
    $('#medAlignSel').onchange = function () {
      var a = this.value;
      if (a === 'full') { $('#medWRng').value = '100'; $('#medWVal').textContent = '100%'; }
      else if ((a === 'left' || a === 'right' || a === 'float-left' || a === 'float-right') && $('#medWRng').value === '100') {
        $('#medWRng').value = '50'; $('#medWVal').textContent = '50%';
      }
    };
    $('#medSaveDefBtn').onclick = function () {
      state.prefs.defaultMediaWidth = parseInt($('#medWRng').value, 10) || 50;
      state.prefs.defaultMediaHeight = parseInt($('#medHRng').value, 10) || 0;
      writeWorkspace(); showToast('Saved default: ' + state.prefs.defaultMediaWidth + '% / ' + (state.prefs.defaultMediaHeight || 'Auto'));
    };
    function blockContainer(el) {
      var par = el.parentNode;
      if (par && par !== $('#noteContent') && (par.tagName === 'P' || par.classList.contains('media-vid-wrap'))) return par;
      return el;
    }
    $('#medUpBtn').onclick = function () { var blk = blockContainer(mediaEl); if (blk.previousElementSibling) blk.parentNode.insertBefore(blk, blk.previousElementSibling); closeDialog(); showToast('Moved up.'); };
    $('#medDnBtn').onclick = function () { var blk = blockContainer(mediaEl); if (blk.nextElementSibling) blk.parentNode.insertBefore(blk.nextElementSibling, blk); closeDialog(); showToast('Moved down.'); };
  }

  function rawTextToEditorHtml(rawText) {
    var lines = String(rawText || '').replace(/\r\n/g, '\n').split('\n'), out = '';
    for (var i = 0; i < lines.length; i++) out += '<p>' + (lines[i] ? esc(lines[i]) : '<br>') + '</p>';
    return out || '<p><br></p>';
  }

  function editorHtmlToRawText(html) {
    if (!html) return '';
    var box = document.createElement('div');
    box.innerHTML = String(html);
    var blocks = box.childNodes;
    if (!blocks || !blocks.length) return box.textContent || '';
    var lines = [], sawBlock = false;
    for (var i = 0; i < blocks.length; i++) {
      var ch = blocks[i];
      if (ch.nodeType === 1 && (ch.tagName === 'P' || ch.tagName === 'DIV' || /^H[1-6]$/.test(ch.tagName) || ch.tagName === 'LI')) {
        sawBlock = true;
        var inner = (ch.innerHTML || '').toLowerCase();
        if (inner === '<br>' || inner === '<br/>') lines.push('');
        else lines.push(ch.textContent || '');
      }
    }
    if (sawBlock) return lines.join('\n');
    return String(html).replace(/<br\s*\/?>/gi, '\n').replace(/<[^>]+>/g, '');
  }

  function openExternalWithExactName(fileObj) {
    if (!fileObj || !hasNative()) return;
    if (window.NativeNotes.openAttachmentNamed) {
      window.NativeNotes.openAttachmentNamed(fileObj.path, fileObj.mimeType || 'application/octet-stream', fileObj.name || 'file');
    } else if (window.NativeNotes.openAttachment) {
      window.NativeNotes.openAttachment(fileObj.path, fileObj.mimeType || 'application/octet-stream');
    }
  }

  function openFileInNotepad(target) {
    var fileObj = target && target.item;
    if (!fileObj || !fileObj.path) return;
    var text = '';
    if (hasNative() && window.NativeNotes.readAttachmentText) {
      try {
        var r = JSON.parse(window.NativeNotes.readAttachmentText(fileObj.path) || '{}');
        if (r.ok) text = r.text || '';
      } catch (e) { }
    }
    editorFileTarget = target;
    editingId = null;
    editorOrigNote = null;
    editorExistedBeforeOpen = true;
    editorNote = {
      id: 'filedoc_' + (fileObj.id || uid()),
      title: fileObj.name || 'Untitled File',
      description: fileObj.description || '',
      content: '',
      createdAt: fileObj.createdAt || fileObj.addedAt || now(),
      updatedAt: fileObj.updatedAt || fileObj.addedAt || now(),
      folderId: target.folder ? target.folder.id : null,
      subSectionId: fileObj.subSectionId || null,
      originSection: fileObj.originSection || 'files',
      kind: 'note', isDraft: false, locked: false,
      pinned: !!fileObj.pinned, pinnedNotif: !!fileObj.pinnedNotif, notifSticky: fileObj.notifSticky !== false, pinOrder: fileObj.pinOrder || 999,
      assignedNumber: fileObj.assignedNumber || null, category: fileObj.category || '', tags: fileObj.tags || '',
      featureImage: null, featureAuto: false, noAutoCover: true,
      archived: !!fileObj.archived, hidden: !!fileObj.hidden, isPrivate: !!fileObj.isPrivate, trashedAt: null,
      expiresAt: fileObj.expiresAt || null, expireAction: fileObj.expireAction || 'archive', expireFolderId: null, ambience: null, assets: []
    };
    editorHtmlMode = false;
    if ($('#noteHtmlSource')) $('#noteHtmlSource').classList.add('hidden');
    if ($('#noteContent')) $('#noteContent').classList.remove('hidden');
    if ($('#editorHtmlToggleBtn')) $('#editorHtmlToggleBtn').classList.remove('active');
    if ($('#editorPasteModeBtn')) {
      $('#editorPasteModeBtn').classList.toggle('active', !!pastePlainMode);
      $('#editorPasteModeBtn').textContent = pastePlainMode ? 'Paste: Plain' : 'Paste: Rich';
    }
    $('#editorKindLabel').textContent = 'TEXT FILE';
    $('#editorHeading').textContent = fileObj.name || 'Edit File';
    $('#noteTitle').value = fileObj.name || '';
    if ($('#editorDesc')) $('#editorDesc').value = fileObj.description || '';
    updateEditorFolderButton(); updateEditorPinButton();
    updateEditorSpaceButton(!!fileObj.isPrivate);
    $('#editorAssignNum').value = (typeof fileObj.assignedNumber === 'number' && fileObj.assignedNumber > 0) ? String(fileObj.assignedNumber) : '';
    $('#editorCategory').value = fileObj.category || ''; $('#editorTags').value = fileObj.tags || '';
    syncEditorFeatureBar(); updateEditorTimer();
    $('#noteContent').innerHTML = rawTextToEditorHtml(text);
    updateEditorCount();
    editorLockReadOnly = false; setNotepadLock(false, false);
    if ($('#textFloatBar')) $('#textFloatBar').classList.add('hidden');
    editorInitialSnap = JSON.stringify({
      t: $('#noteTitle').value.trim(), d: $('#editorDesc') ? $('#editorDesc').value.trim() : '',
      raw: text, cat: $('#editorCategory').value.trim(), tags: $('#editorTags').value.trim(),
      num: $('#editorAssignNum').value, priv: !!fileObj.isPrivate
    });
    $('#editorScrim').classList.remove('hidden');
    document.body.classList.add('editor-open');
    document.body.classList.remove('editor-ime-active');
    miniTheatreOpen = false;
    miniTheatreFullscreen = false;
    notepadFullscreen = false;
    editorToolsOpen = false;
    homeDrawerOpen = false;
    syncEditorToolsDrawer();
    syncHomeDrawerState();
    syncFullscreenMode();
    syncMiniTheatreUi();
    syncAmbienceDom();
    applyTheme(false);
    syncAmbienceDom();
  }

  function openFileOrPrompt(target) {
    var f = target && target.item;
    if (!f) return;
    if (isTextBasedFile(f)) { openFileInNotepad(target); return; }
    openExternalWithExactName(f);
  }

  window.onExternalFileSynced = function () {
    if (editorFileTarget && editorFileTarget.item && $('#editorScrim') && !$('#editorScrim').classList.contains('hidden')) {
      if (hasNative() && window.NativeNotes.readAttachmentText) {
        try {
          var r = JSON.parse(window.NativeNotes.readAttachmentText(editorFileTarget.item.path) || '{}');
          if (r.ok) {
            $('#noteContent').innerHTML = rawTextToEditorHtml(r.text || '');
            updateEditorCount();
            showToast('Updated from external editor.');
          }
        } catch (e) { }
      }
    }
  };

  // ---- Mini Theatre inside Notepad (Slide Panel + Draggable Split + Dedicated Lock + Independent Fullscreen Workspace) ----
  function mtActiveSecKey() { return 'mini_theatre'; }
  function mtEnsureItems() { if (!Array.isArray(state.mtItems)) state.mtItems = []; return state.mtItems; }
  function mtNextNum() {
    var list = mtEnsureItems(), mx = 0;
    for (var i = 0; i < list.length; i++) if (typeof list[i].assignedNumber === 'number' && list[i].assignedNumber > mx) mx = list[i].assignedNumber;
    return mx + 1;
  }
  function mtNormalizeNumbers() {
    var list = mtEnsureItems().slice().sort(function (a, b) { return (a.assignedNumber || 999999) - (b.assignedNumber || 999999); });
    for (var i = 0; i < list.length; i++) list[i].assignedNumber = i + 1;
    state.mtItems = list;
    return list;
  }
  function mtFilteredItems() {
    var list = mtNormalizeNumbers(), secKey = mtActiveSecKey(), subF = getActiveSubFilter(secKey);
    var flt = getSecTaxFilter(secKey), ql = String(mtQuery || '').trim().toLowerCase();
    return list.filter(function (it) {
      if (!itemMatchesSubsection(it, secKey, it.kind || 'note')) return false;
      if (flt.cat && String(it.category || '').trim().toLowerCase() !== flt.cat.toLowerCase()) return false;
      if (flt.tag) {
        var pts = splitTags(it.tags || '').map(function (x) { return x.toLowerCase(); });
        if (pts.indexOf(flt.tag.toLowerCase()) < 0) return false;
      }
      if (mtFilter === 'pinned' && !it.pinned) return false;
      if (mtFilter === 'notes' && it.kind !== 'note') return false;
      if (mtFilter === 'articles' && it.kind !== 'article') return false;
      if (mtFilter === 'folders' && it.kind !== 'folder') return false;
      if (mtFilter === 'files' && it.kind !== 'file') return false;
      if (ql) {
        var hay = ((it.title || '') + ' ' + (it.name || '') + ' ' + (it.content || '') + ' ' + (it.description || '') + ' ' + (it.category || '') + ' ' + (it.tags || '')).toLowerCase();
        if (hay.indexOf(ql) < 0) return false;
      }
      return true;
    });
  }

  function unlockMiniTheatreGate(onGranted) {
    if (!editorNote || !editorNote.mtLock || !editorNote.mtLock.enabled || editorNote.mtLock.mode === 'none') {
      onGranted(); return;
    }
    var scope = 'mt_' + editorNote.id;
    if (miniTheatreUnlockedMap[editorNote.id]) { onGranted(); return; }
    promptUnlock(scope, 'Mini Theatre Locked', 'Verify Mini Theatre Lock for this Notepad.', true, function () {
      miniTheatreUnlockedMap[editorNote.id] = true;
      onGranted();
    });
  }

  function toggleMiniTheatreFromHandle(forceState) {
    var wantOpen = (typeof forceState === 'boolean') ? forceState : !miniTheatreOpen;
    if (!wantOpen) {
      miniTheatreOpen = false;
      miniTheatreFullscreen = false;
      syncMiniTheatreUi();
      return;
    }
    unlockMiniTheatreGate(function () {
      miniTheatreOpen = true;
      miniTheatreMinimized = false;
      syncMiniTheatreUi();
    });
  }

  function openMiniTheatreSecurityDialog(draftOverride, targetNoteOverride) {
    var tgtNote = targetNoteOverride || editorNote;
    if (!tgtNote) return;
    refreshLockConfig();
    var scope = 'mt_' + tgtNote.id;
    var sc = (lockConfig.sectionSecrets && lockConfig.sectionSecrets[scope]) || {};
    var cur = tgtNote.mtLock || { enabled: false, mode: 'none', requireBoth: false };
    var d = draftOverride || {
      enabled: !!cur.enabled,
      mode: cur.mode || 'none',
      requireBoth: !!cur.requireBoth,
      pinVal: '', passVal: ''
    };
    var bioAvail = !!lockConfig.biometricAvailable;
    var needPinBox = d.mode === 'pin' || d.mode === 'bio_pin' || d.mode === 'pin_pass';
    var needPassBox = d.mode === 'password' || d.mode === 'bio_pass' || d.mode === 'pin_pass';
    var showBothBox = d.mode === 'bio_pin' || d.mode === 'bio_pass' || d.mode === 'pin_pass';

    var body =
      '<div class="compact-form">' +
        '<div class="stealth-block">' +
          '<div class="split-org-head"><span>MINI THEATRE DEDICATED LOCK (' + esc((tgtNote.title || 'THIS NOTEPAD').slice(0, 18)) + ')</span><span>' + (d.enabled ? 'ON' : 'OFF') + '</span></div>' +
          '<p class="dialog-copy" style="margin:0 0 6px">Uses its own PIN &amp; Password separate from App Lock, plus App Biometric (' + (bioAvail ? 'Ready' : 'Unavailable') + ').</p>' +
          '<label class="split-org-head" style="justify-content:flex-start;gap:8px;cursor:pointer;margin-bottom:6px">' +
            '<input type="checkbox" id="mtLockEnabledChk"' + (d.enabled ? ' checked' : '') + '>' +
            '<span>Enable Dedicated Lock for this Notepad&#39;s Mini Theatre</span>' +
          '</label>' +
          '<select class="tax-select" id="mtAuthModeSel" style="width:100%;margin-bottom:6px">' +
            '<option value="none">None (Unlocked)</option>' +
            '<option value="biometric">Biometric Only</option>' +
            '<option value="pin">Dedicated PIN Only</option>' +
            '<option value="password">Dedicated Password Only</option>' +
            '<option value="bio_pin">Biometric + Dedicated PIN</option>' +
            '<option value="bio_pass">Biometric + Dedicated Password</option>' +
            '<option value="pin_pass">Dedicated PIN + Dedicated Password</option>' +
          '</select>' +
          '<div class="row-2' + ((needPinBox || needPassBox) ? '' : ' hidden') + '">' +
            '<input class="dialog-input' + (needPinBox ? '' : ' hidden') + '" id="mtPinInp" type="password" inputmode="numeric" value="' + esc(d.pinVal || '') + '" placeholder="' + (sc.hasPin ? 'Dedicated PIN set (change)' : 'Set Dedicated PIN (4+)') + '">' +
            '<input class="dialog-input' + (needPassBox ? '' : ' hidden') + '" id="mtPassInp" type="password" value="' + esc(d.passVal || '') + '" placeholder="' + (sc.hasPass ? 'Dedicated Pass set (change)' : 'Set Dedicated Pass (4+)') + '">' +
          '</div>' +
          '<label id="mtBothWrap" class="' + (showBothBox ? '' : 'hidden') + '" style="font-size:11px;display:inline-flex;align-items:center;gap:5px;margin:2px 0 6px"><input type="checkbox" id="mtBothChk"' + (d.requireBoth ? ' checked' : '') + '><span>Require Both Selected Factors to Unlock</span></label>' +
          '<div class="tax-tools-row">' +
            (sc.hasPin ? '<button type="button" class="tax-act-btn danger" id="mtClrPinBtn">Reset Dedicated PIN</button>' : '') +
            (sc.hasPass ? '<button type="button" class="tax-act-btn danger" id="mtClrPassBtn">Reset Dedicated Pass</button>' : '') +
            (cur.enabled ? '<button type="button" class="tax-act-btn" id="mtLockNowBtn">&#128274; Lock Now</button>' : '') +
          '</div>' +
        '</div>' +
      '</div>';

    function snapMtDraft() {
      if ($('#mtLockEnabledChk')) d.enabled = !!$('#mtLockEnabledChk').checked;
      if ($('#mtAuthModeSel')) d.mode = $('#mtAuthModeSel').value || 'none';
      if ($('#mtBothChk')) d.requireBoth = !!$('#mtBothChk').checked;
      if ($('#mtPinInp')) d.pinVal = ($('#mtPinInp').value || '').trim();
      if ($('#mtPassInp')) d.passVal = ($('#mtPassInp').value || '').trim();
    }

    function syncTargetNoteRecord(lockObj) {
      tgtNote.mtLock = lockObj;
      tgtNote.updatedAt = now();
      if (editorNote && editorNote.id === tgtNote.id) editorNote.mtLock = lockObj;
      for (var ni = 0; ni < state.notes.length; ni++) if (state.notes[ni].id === tgtNote.id) state.notes[ni].mtLock = lockObj;
    }

    showDialog({
      dialogId: 'mt-security:' + tgtNote.id,
      reopen: function () { openMiniTheatreSecurityDialog(d, tgtNote); },
      icon: '&#128274;', eyebrow: 'PER-NOTEPAD SECURITY', title: 'Mini Theatre Lock',
      body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Save Lock', primary: true, onClick: function () {
          snapMtDraft();
          if (d.mode !== 'none') d.enabled = true;
          if (!d.enabled || d.mode === 'none') {
            syncTargetNoteRecord({ enabled: false, mode: 'none', requireBoth: false });
            miniTheatreUnlockedMap[tgtNote.id] = true;
            closeDialog(); syncMiniTheatreUi(); writeWorkspace(); showToast('Mini Theatre Lock disabled for this Notepad.');
            return;
          }
          var reqPin = d.mode === 'pin' || d.mode === 'bio_pin' || d.mode === 'pin_pass';
          var reqPass = d.mode === 'password' || d.mode === 'bio_pass' || d.mode === 'pin_pass';
          if (reqPin && !sc.hasPin && d.pinVal.length < 4) { showToast('Enter a Dedicated PIN (4+ digits).'); return; }
          if (reqPass && !sc.hasPass && d.passVal.length < 4) { showToast('Enter a Dedicated Password (4+ chars).'); return; }
          if (d.mode === 'biometric' && !bioAvail) { showToast('Device biometric unavailable. Pick PIN or Password.'); return; }
          if (hasNative() && window.NativeNotes.setSectionSecret) {
            if (d.pinVal.length >= 4) {
              var pr = JSON.parse(window.NativeNotes.setSectionSecret(scope, 'pin', d.pinVal) || '{}');
              if (!pr.ok) { showToast(pr.error || 'Could not save PIN.'); return; }
            }
            if (d.passVal.length >= 4) {
              var psr = JSON.parse(window.NativeNotes.setSectionSecret(scope, 'password', d.passVal) || '{}');
              if (!psr.ok) { showToast(psr.error || 'Could not save Password.'); return; }
            }
            refreshLockConfig();
          }
          syncTargetNoteRecord({ enabled: true, mode: d.mode, requireBoth: !!d.requireBoth });
          closeDialog(); syncMiniTheatreUi(); writeWorkspace();
          showToast('Mini Theatre Lock saved (' + d.mode.toUpperCase() + ').');
        } }
      ]
    });

    if ($('#mtLockEnabledChk')) {
      $('#mtLockEnabledChk').onchange = function () {
        snapMtDraft();
        d.enabled = !!this.checked;
        if (!d.enabled) d.mode = 'none';
        else if (d.mode === 'none') d.mode = bioAvail ? 'biometric' : 'pin';
        openMiniTheatreSecurityDialog(d, tgtNote);
      };
    }
    if ($('#mtAuthModeSel')) {
      $('#mtAuthModeSel').value = d.mode || 'none';
      $('#mtAuthModeSel').onchange = function () {
        snapMtDraft();
        d.mode = this.value || 'none';
        d.enabled = (d.mode !== 'none');
        openMiniTheatreSecurityDialog(d, tgtNote);
      };
    }
    if ($('#mtClrPinBtn')) $('#mtClrPinBtn').onclick = function () {
      if (hasNative() && window.NativeNotes.clearSectionSecret) { window.NativeNotes.clearSectionSecret(scope, 'pin'); refreshLockConfig(); }
      showToast('Dedicated PIN cleared.'); openMiniTheatreSecurityDialog(d, tgtNote);
    };
    if ($('#mtClrPassBtn')) $('#mtClrPassBtn').onclick = function () {
      if (hasNative() && window.NativeNotes.clearSectionSecret) { window.NativeNotes.clearSectionSecret(scope, 'password'); refreshLockConfig(); }
      showToast('Dedicated Password cleared.'); openMiniTheatreSecurityDialog(d, tgtNote);
    };
    if ($('#mtLockNowBtn')) $('#mtLockNowBtn').onclick = function () {
      miniTheatreUnlockedMap[tgtNote.id] = false;
      if (!editorNote || editorNote.id === tgtNote.id) {
        miniTheatreOpen = false;
        miniTheatreFullscreen = false;
        syncMiniTheatreUi();
      }
      closeDialog();
      showToast('Mini Theatre locked.');
    };
  }

  function openMtItemCreateDialog(kind) {
    var secKey = mtActiveSecKey(), subId = activeRealSubId(secKey), flt = getSecTaxFilter(secKey);
    var subs = getSubsectionsFor(secKey, false);
    var subOpts = '<option value="">Root (No Subsection)</option>';
    for (var s = 0; s < subs.length; s++) subOpts += '<option value="' + esc(subs[s].id) + '"' + (subId === subs[s].id ? ' selected' : '') + '>#' + (subs[s].order || (s + 1)) + ' ' + esc(subs[s].name) + '</option>';
    var lbl = kind === 'folder' ? 'Folder' : (kind === 'file' ? 'File' : (kind === 'article' ? 'Article' : 'Note'));
    var body =
      '<div class="compact-form">' +
        '<input class="dialog-input" id="mtNewTitle" maxlength="120" placeholder="' + (kind === 'file' ? 'File name (e.g. memo.txt)' : 'Title') + '">' +
        (kind !== 'folder' ? '<textarea class="dialog-input" id="mtNewBody" rows="4" style="height:auto;min-height:84px;padding:8px" placeholder=""></textarea>' : '<input class="dialog-input" id="mtNewBody" placeholder="Description">') +
        '<div class="row-2"><input class="dialog-input" id="mtNewCat" placeholder="Category" value="' + esc(flt.cat || '') + '"><input class="dialog-input" id="mtNewTags" placeholder="Tags" value="' + esc(flt.tag || '') + '"></div>' +
        '<select class="tax-select" id="mtNewSub" style="width:100%">' + subOpts + '</select>' +
      '</div>';
    showDialog({
      dialogId: 'mt-create:' + kind, icon: '+', eyebrow: 'MINI THEATRE · INDEPENDENT', title: '+ ' + lbl, body: body,
      actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Done', primary: true, onClick: function () {
        var ttl = ($('#mtNewTitle').value || '').trim(), txt = $('#mtNewBody') ? $('#mtNewBody').value : '';
        if (!ttl && !txt.trim()) { showToast('Enter title or content.'); return; }
        if (kind === 'file') {
          if (!ttl) ttl = 'mt-file-' + Date.now() + '.txt';
          if (ttl.indexOf('.') < 0) ttl += '.txt';
          var filePath = '', fileMime = inferMimeFromName(ttl);
          if (hasNative() && window.NativeNotes.createLocalFile) {
            try {
              var fr = JSON.parse(window.NativeNotes.createLocalFile(ttl, txt || '', fileMime) || '{}');
              if (fr.ok && fr.path) { filePath = fr.path; fileMime = fr.mimeType || fileMime; }
            } catch (e) { }
          }
          mtEnsureItems().unshift({
            id: 'mt_' + uid(), kind: 'file', title: ttl, name: ttl, content: txt || '', path: filePath, mimeType: fileMime,
            category: ($('#mtNewCat').value || '').trim(), tags: ($('#mtNewTags').value || '').trim(),
            subSectionId: $('#mtNewSub').value || null, pinned: false, assignedNumber: mtNextNum(), createdAt: now(), updatedAt: now()
          });
        } else {
          mtEnsureItems().unshift({
            id: 'mt_' + uid(), kind: kind, title: ttl, name: ttl, content: txt || '', description: kind === 'folder' ? (txt || '') : '',
            category: ($('#mtNewCat').value || '').trim(), tags: ($('#mtNewTags').value || '').trim(),
            subSectionId: $('#mtNewSub').value || null, pinned: false, assignedNumber: mtNextNum(), createdAt: now(), updatedAt: now()
          });
        }
        miniTheatreContent = { kind: 'quote', title: ttl, text: txt || '', path: '', mimeType: '' };
        closeDialog(); writeWorkspace(); syncMiniTheatreUi(); showToast('Added to Mini Theatre.');
      } }]
    });
    setTimeout(function () { if ($('#mtNewTitle')) $('#mtNewTitle').focus(); }, 60);
  }

  var activeMtItemId = '';
  var mtTopOpen = false;
  function findMtItem(id) {
    var list = mtEnsureItems();
    for (var i = 0; i < list.length; i++) if (list[i].id === id) return list[i];
    return null;
  }

  function renderMiniTheatreStage() {
    var stg = $('#miniTheatreStage'); if (!stg) return;
    var mc = miniTheatreContent || { kind: 'none', title: '', text: '', path: '', mimeType: '' };
    var fsHtml = '';
    if (miniTheatreFullscreen) {
      var list = mtFilteredItems();
      fsHtml += '<div class="sec-tax-box" style="margin-bottom:6px"><div class="sec-tax-head"><span class="sec-tax-title">Mini Theatre Items <span class="sec-tax-cnt">(' + list.length + ')</span></span><div style="display:flex;gap:5px;align-items:center"><button type="button" class="mini-pill" id="mtSaveStageBtn">&#10003; Save to List</button>' + (activeMtItemId ? '<button type="button" class="mini-pill" id="mtPinStageBtn">&#9733; Pin</button><button type="button" class="mini-pill danger" id="mtDelStageBtn">' + SVG_DEL + '<span>Delete</span></button>' : '') + '</div></div>';
      if (list.length) {
        fsHtml += '<div class="sec-tax-pills">';
        for (var i = 0; i < list.length; i++) {
          var it = list[i], lbl = '#' + (it.assignedNumber || (i + 1)) + ' ' + (it.title || it.name || 'Untitled');
          fsHtml += '<button type="button" class="subsec-chip' + (activeMtItemId === it.id ? ' active' : '') + '" data-mt-item="' + esc(it.id) + '">' + esc(lbl) + '</button>';
        }
        fsHtml += '</div>';
      } else {
        fsHtml += '<p class="dialog-copy" style="margin:2px 0">Empty — tap + Note / + Article / + Folder / + File / + Import below or type straight inside the box.</p>';
      }
      fsHtml += '</div>';
    }

    if (mc.kind === 'image' && mc.path) {
      var iSrc = mc.path.indexOf('http') === 0 ? mc.path : attachmentUrl({ path: mc.path, mimeType: mc.mimeType || 'image/*' });
      stg.innerHTML = fsHtml + '<input class="mt-inline-title" id="mtStageTitleInp" placeholder="" value="' + esc(mc.title || '') + '"><img src="' + esc(iSrc) + '" alt="">';
    } else if (mc.kind === 'video' && mc.path) {
      var vSrc = mc.path.indexOf('http') === 0 ? mc.path : attachmentUrl({ path: mc.path, mimeType: mc.mimeType || 'video/*' });
      stg.innerHTML = fsHtml + '<input class="mt-inline-title" id="mtStageTitleInp" placeholder="" value="' + esc(mc.title || '') + '"><video controls playsinline src="' + esc(vSrc) + '" style="max-height:100%"></video>';
    } else if (mc.kind === 'audio' && mc.path) {
      var aSrc = mc.path.indexOf('http') === 0 ? mc.path : attachmentUrl({ path: mc.path, mimeType: mc.mimeType || 'audio/*' });
      stg.innerHTML = fsHtml + '<input class="mt-inline-title" id="mtStageTitleInp" placeholder="" value="' + esc(mc.title || '') + '"><audio controls src="' + esc(aSrc) + '"></audio>';
    } else if (mc.kind === 'file' && mc.path) {
      stg.innerHTML = fsHtml + '<div class="mt-inline-wrap"><input class="mt-inline-title" id="mtStageTitleInp" placeholder="" value="' + esc(mc.title || '') + '"><textarea class="mt-inline-body" id="mtStageBodyInp" placeholder="">' + esc(mc.text || '') + '</textarea></div>';
    } else {
      stg.innerHTML = fsHtml + '<div class="mt-inline-wrap"><input class="mt-inline-title" id="mtStageTitleInp" placeholder="" value="' + esc(mc.title || '') + '"><textarea class="mt-inline-body" id="mtStageBodyInp" placeholder="">' + esc(mc.text || '') + '</textarea></div>';
    }

    if ($('#mtStageTitleInp')) $('#mtStageTitleInp').oninput = function () {
      if (!miniTheatreContent || miniTheatreContent.kind === 'none') miniTheatreContent = { kind: 'quote', title: '', text: '', path: '', mimeType: '' };
      miniTheatreContent.title = this.value;
      if (activeMtItemId) { var li = findMtItem(activeMtItemId); if (li) { li.title = this.value; li.name = this.value; li.updatedAt = now(); writeWorkspace(); } }
    };
    if ($('#mtStageBodyInp')) $('#mtStageBodyInp').oninput = function () {
      if (!miniTheatreContent || miniTheatreContent.kind === 'none') miniTheatreContent = { kind: 'quote', title: '', text: '', path: '', mimeType: '' };
      miniTheatreContent.text = this.value;
      if (activeMtItemId) { var bi = findMtItem(activeMtItemId); if (bi) { if (bi.kind === 'folder') bi.description = this.value; else bi.content = this.value; bi.updatedAt = now(); writeWorkspace(); } }
    };
    if ($('#mtSaveStageBtn')) $('#mtSaveStageBtn').onclick = function () {
      var tV = ($('#mtStageTitleInp') && $('#mtStageTitleInp').value || '').trim(), bV = ($('#mtStageBodyInp') && $('#mtStageBodyInp').value || '');
      if (!tV && !bV.trim()) { showToast('Enter title or text first.'); return; }
      if (activeMtItemId && findMtItem(activeMtItemId)) {
        writeWorkspace(); renderMiniTheatreFullscreenChrome(); renderMiniTheatreStage(); showToast('Updated Mini Theatre item.'); return;
      }
      var secKey = mtActiveSecKey(), subId = activeRealSubId(secKey), flt = getSecTaxFilter(secKey);
      var ni = { id: 'mt_' + uid(), kind: 'note', title: tV, name: tV, content: bV, category: flt.cat || '', tags: flt.tag || '', subSectionId: subId || null, pinned: false, assignedNumber: mtNextNum(), createdAt: now(), updatedAt: now() };
      mtEnsureItems().unshift(ni); activeMtItemId = ni.id;
      writeWorkspace(); renderMiniTheatreFullscreenChrome(); renderMiniTheatreStage(); showToast('Saved to Mini Theatre.');
    };
    if ($('#mtPinStageBtn')) $('#mtPinStageBtn').onclick = function () {
      var curMt = findMtItem(activeMtItemId);
      if (curMt) openPinOptionsDialog(curMt, 'mt');
    };
    if ($('#mtDelStageBtn')) $('#mtDelStageBtn').onclick = function () {
      state.mtItems = mtEnsureItems().filter(function (x) { return x.id !== activeMtItemId; });
      activeMtItemId = ''; miniTheatreContent = { kind: 'none', title: '', text: '', path: '', mimeType: '' };
      writeWorkspace(); syncMiniTheatreUi(); showToast('Deleted from Mini Theatre.');
    };
    var itemBtns = $$('[data-mt-item]', stg);
    for (var bi = 0; bi < itemBtns.length; bi++) itemBtns[bi].onclick = function () {
      var mid = this.getAttribute('data-mt-item'), items = mtEnsureItems();
      for (var j = 0; j < items.length; j++) if (items[j].id === mid) {
        var o = items[j], knd = o.kind === 'file' && o.path ? ((o.mimeType || '').indexOf('image/') === 0 ? 'image' : ((o.mimeType || '').indexOf('video/') === 0 ? 'video' : ((o.mimeType || '').indexOf('audio/') === 0 ? 'audio' : 'file'))) : 'quote';
        activeMtItemId = o.id;
        miniTheatreContent = { kind: knd, title: o.title || o.name || '', text: o.content || o.description || '', path: o.path || '', mimeType: o.mimeType || '' };
        renderMiniTheatreStage();
        showToast('Loaded into Mini Theatre.');
        return;
      }
    };
  }

  function renderMiniTheatreFullscreenChrome() {
    var topRep = $('#miniTheatreTopReplica');
    if (!topRep || !miniTheatreFullscreen) return;
    var secKey = mtActiveSecKey(), allMt = mtEnsureItems(), filtered = mtFilteredItems();
    var subs = getSubsectionsFor(secKey, false), actSub = getActiveSubFilter(secKey), qSub = String(activeSubSecSearch || '').trim().toLowerCase();
    var subBarHtml = '<div class="subsec-quick-row">' +
      '<input class="dialog-input" id="mtSubQInp" placeholder="Quick search subsection..." value="' + esc(activeSubSecSearch || '') + '" autocomplete="off">' +
      '<select class="tax-select" id="mtSubQSel">' + buildSubsecQuickOptionsHtml(secKey, false, actSub, qSub) + '</select>' +
    '</div><div class="subsec-bar-wrap">' +
      '<div class="subsec-all-pinned"><button type="button" class="subsec-chip' + (actSub === '__all__' ? ' active' : '') + '" data-mtsub="__all__">All</button></div>' +
      '<div class="subsec-bar"><button type="button" class="subsec-chip' + (actSub === '__root__' ? ' active' : '') + '" data-mtsub="__root__">Root</button>';
    for (var bs = 0; bs < BUILTIN_SUBSECTIONS.length; bs++) {
      var bso = BUILTIN_SUBSECTIONS[bs];
      if (qSub && bso[1].toLowerCase().indexOf(qSub) < 0) continue;
      subBarHtml += '<button type="button" class="subsec-chip' + (actSub === bso[0] ? ' active' : '') + '" data-mtsub="' + esc(bso[0]) + '">' + esc(bso[1]) + '</button>';
    }
    for (var s = 0; s < subs.length; s++) {
      var subObj = subs[s];
      subBarHtml += '<button type="button" class="subsec-chip' + (actSub === subObj.id ? ' active' : '') + '" data-mtsub="' + esc(subObj.id) + '"><b>#' + (subObj.order || (s + 1)) + '</b> ' + esc(subObj.name) + '</button>';
    }
    subBarHtml += '</div><div class="subsec-fixed-btns">' +
      '<button type="button" class="subsec-chip add-chip" id="mtAddSubBtn" title="Add Subsection">+</button>' +
      '<button type="button" class="subsec-chip reorder-chip" id="mtReoSubBtn" title="Reorder Subsections">&#8645;</button>' +
    '</div></div>';

    var flt = getSecTaxFilter(secKey);
    var catCounts = collectSecTaxCounts(secKey, allMt, 'categories', false);
    var tagCounts = collectSecTaxCounts(secKey, allMt, 'tags', false);
    var catObjs = ensureSecTaxNumbers(secKey, 'categories', catCounts, false);
    var tagObjs = ensureSecTaxNumbers(secKey, 'tags', tagCounts, false);
    function mkMtTaxBox(mode, objs, counts, actV, qV) {
      var isC = mode === 'categories', p = isC ? 'Cat' : 'Tag', l = isC ? 'Category' : 'Tag';
      var pills = '<button type="button" class="subsec-chip' + (!actV ? ' active' : '') + '" data-mt' + (isC ? 'cat' : 'tag') + '="">All</button>';
      for (var i = 0; i < objs.length; i++) {
        var o = objs[i], on = actV && o.name.toLowerCase() === actV.toLowerCase();
        pills += '<button type="button" class="subsec-chip' + (on ? ' active' : '') + '" data-mt' + (isC ? 'cat' : 'tag') + '="' + esc(o.name) + '"><b>#' + o.assignedNumber + '</b> ' + (isC ? '' : '#') + esc(o.name) + ' (' + (counts[o.name] || 0) + ')</button>';
      }
      return '<div class="sec-tax-box"><div class="sec-tax-head"><span class="sec-tax-title">Theatre ' + (isC ? 'Categories' : 'Tags') + ' <span class="sec-tax-cnt">(' + objs.length + ')</span></span>' +
        '<div style="display:flex;gap:5px;align-items:center"><button type="button" class="subsec-chip add-chip" id="mt' + p + 'AddBtn">+ ' + l + '</button>' +
        '<button type="button" class="subsec-chip reorder-chip" id="mt' + p + 'ReoBtn">&#8645;</button></div></div>' +
        '<div class="sec-tax-controls"><input class="dialog-input" id="mt' + p + 'SearchInp" placeholder="Search ' + l.toLowerCase() + '..." value="' + esc(qV || '') + '"><select class="tax-select" id="mt' + p + 'Sel">' + buildSecTaxOptsHtml(mode, objs, counts, allMt.length, qV) + '</select></div>' +
        '<div class="sec-tax-pills">' + pills + '</div></div>';
    }

    topRep.innerHTML =
      '<div class="content-heading" style="margin:0 0 4px"><div class="content-heading-left"><h2>Mini Theatre</h2><button type="button" class="mini-pill exit-pill" id="mtExitFsTopBtn">&#8617; Exit Fullscreen</button></div><span class="result-total">' + filtered.length + ' / ' + allMt.length + '</span></div>' +
      subBarHtml +
      '<div class="sec-tax-stack">' + mkMtTaxBox('categories', catObjs, catCounts, flt.cat, flt.catQ) + mkMtTaxBox('tags', tagObjs, tagCounts, flt.tag, flt.tagQ) + '</div>';

    if ($('#mtExitFsTopBtn')) $('#mtExitFsTopBtn').onclick = function () { miniTheatreFullscreen = false; syncMiniTheatreUi(); };
    var subBtns = $$('[data-mtsub]', topRep);
    for (var sb = 0; sb < subBtns.length; sb++) subBtns[sb].onclick = function () {
      activeSubSections[secKey] = this.getAttribute('data-mtsub') || '__all__';
      syncMiniTheatreUi();
    };
    if ($('#mtSubQSel')) {
      $('#mtSubQSel').value = (actSub === '__root__' && !activeSubSecSearch) ? '__all__' : actSub;
      $('#mtSubQSel').onchange = function () { if (this.value) { activeSubSections[secKey] = this.value; syncMiniTheatreUi(); } };
    }
    if ($('#mtSubQInp')) $('#mtSubQInp').oninput = function () { activeSubSecSearch = this.value || ''; renderMiniTheatreFullscreenChrome(); };
    if ($('#mtAddSubBtn')) $('#mtAddSubBtn').onclick = function () { openCreateSubsectionDialog(secKey, function () { syncMiniTheatreUi(); }, false); };
    if ($('#mtReoSubBtn')) $('#mtReoSubBtn').onclick = function () {
      if (!subs.length) { showToast('Tap + to create a Mini Theatre subsection.'); return; }
      openReorderSubsectionsDialog(secKey, function () { syncMiniTheatreUi(); }, false);
    };

    var catBtns = $$('[data-mtcat]', topRep);
    for (var cb = 0; cb < catBtns.length; cb++) catBtns[cb].onclick = function () { flt.cat = this.getAttribute('data-mtcat') || ''; syncMiniTheatreUi(); };
    var tagBtns = $$('[data-mttag]', topRep);
    for (var tb = 0; tb < tagBtns.length; tb++) tagBtns[tb].onclick = function () { flt.tag = this.getAttribute('data-mttag') || ''; syncMiniTheatreUi(); };
    if ($('#mtCatSel')) { $('#mtCatSel').value = flt.cat || ''; $('#mtCatSel').onchange = function () { flt.cat = this.value || ''; syncMiniTheatreUi(); }; }
    if ($('#mtTagSel')) { $('#mtTagSel').value = flt.tag || ''; $('#mtTagSel').onchange = function () { flt.tag = this.value || ''; syncMiniTheatreUi(); }; }
    if ($('#mtCatSearchInp')) $('#mtCatSearchInp').oninput = function () {
      flt.catQ = this.value || '';
      if ($('#mtCatSel')) { $('#mtCatSel').innerHTML = buildSecTaxOptsHtml('categories', catObjs, catCounts, allMt.length, flt.catQ); $('#mtCatSel').value = flt.cat || ''; }
    };
    if ($('#mtTagSearchInp')) $('#mtTagSearchInp').oninput = function () {
      flt.tagQ = this.value || '';
      if ($('#mtTagSel')) { $('#mtTagSel').innerHTML = buildSecTaxOptsHtml('tags', tagObjs, tagCounts, allMt.length, flt.tagQ); $('#mtTagSel').value = flt.tag || ''; }
    };
    if ($('#mtCatAddBtn')) $('#mtCatAddBtn').onclick = function () { openCreateSecTaxDialog(secKey, 'categories', false, function () { syncMiniTheatreUi(); }); };
    if ($('#mtTagAddBtn')) $('#mtTagAddBtn').onclick = function () { openCreateSecTaxDialog(secKey, 'tags', false, function () { syncMiniTheatreUi(); }); };
    if ($('#mtCatReoBtn')) $('#mtCatReoBtn').onclick = function () { openReorderSecTaxDialog(secKey, 'categories', false, allMt, function () { syncMiniTheatreUi(); }); };
    if ($('#mtTagReoBtn')) $('#mtTagReoBtn').onclick = function () { openReorderSecTaxDialog(secKey, 'tags', false, allMt, function () { syncMiniTheatreUi(); }); };
  }

  function syncMiniTheatreUi() {
    var pan = $('#miniTheatrePanel'), hBtn = $('#miniTheatreHandleBtn'), stg = $('#miniTheatreStage');
    var topRep = $('#miniTheatreTopReplica'), rsz = $('#miniTheatreResizeBar'), fsBot = $('#miniTheatreFsBottom');
    var minBtn = $('#mtMinBtn'), fsBtn = $('#mtFsBtn'), lkBtn = $('#mtLockBtn');
    var isLocked = !!(editorNote && editorNote.mtLock && editorNote.mtLock.enabled);
    if (hBtn) {
      hBtn.setAttribute('aria-expanded', miniTheatreOpen ? 'true' : 'false');
      hBtn.classList.toggle('active', !!miniTheatreOpen);
    }
    if (lkBtn) lkBtn.classList.toggle('active', isLocked);
    if (pan) pan.classList.toggle('hidden', !miniTheatreOpen);
    if (!miniTheatreOpen) {
      miniTheatreFullscreen = false;
      mtTopOpen = false;
      if (pan) pan.classList.remove('fullscreen');
      if ($('#mtTopDrawer')) $('#mtTopDrawer').classList.add('hidden');
      if (fsBot) fsBot.classList.add('hidden');
      if ($('#editorMtFsBtn')) $('#editorMtFsBtn').classList.remove('active');
      syncDockPlacement();
      return;
    }
    pan.classList.toggle('fullscreen', !!miniTheatreFullscreen);
    if (!miniTheatreFullscreen) mtTopOpen = false;
    if ($('#mtTopDrawer')) $('#mtTopDrawer').classList.toggle('hidden', !miniTheatreFullscreen);
    if ($('#mtTopHandleBtn')) {
      $('#mtTopHandleBtn').classList.toggle('active', !!mtTopOpen);
      $('#mtTopHandleBtn').setAttribute('aria-expanded', mtTopOpen ? 'true' : 'false');
    }
    if (topRep) topRep.classList.toggle('hidden', !(miniTheatreFullscreen && mtTopOpen));
    if (fsBot) fsBot.classList.toggle('hidden', !miniTheatreFullscreen);
    if (rsz) rsz.classList.toggle('hidden', !!miniTheatreFullscreen || !!miniTheatreMinimized);
    if (minBtn) minBtn.classList.toggle('active', !!miniTheatreMinimized);
    if (fsBtn) fsBtn.classList.toggle('active', !!miniTheatreFullscreen);
    syncDockPlacement();

    if (stg) {
      stg.classList.toggle('hidden', !!miniTheatreMinimized && !miniTheatreFullscreen);
      if (!miniTheatreFullscreen && !miniTheatreMinimized) {
        var maxH = Math.max(88, Math.floor((window.innerHeight || 640) - 420));
        var hPx = Math.max(68, Math.min(maxH, parseInt(miniTheatreHeight, 10) || 128));
        miniTheatreHeight = hPx;
        stg.style.height = hPx + 'px';
      } else if (miniTheatreFullscreen) {
        stg.style.height = '';
      }
    }
    if ($('#editorMtFsBtn')) $('#editorMtFsBtn').classList.toggle('active', !!(miniTheatreOpen && miniTheatreFullscreen));
    renderMiniTheatreStage();
    if (miniTheatreFullscreen) renderMiniTheatreFullscreenChrome();
  }

  function openMiniTheatreContentPicker() {
    var html = '<div class="action-hub-grid">' +
      '<button type="button" class="action-hub-btn" data-mtp="quote">' + SVG_EDIT_SM + '<span>Blank / Text Card</span></button>' +
      '<button type="button" class="action-hub-btn" data-mtp="picknote">' + SVG_NOTE + '<span>Pick App Note</span></button>' +
      '<button type="button" class="action-hub-btn" data-mtp="pickfolder">' + SVG_FOLDER + '<span>Pick Folder</span></button>' +
      '<button type="button" class="action-hub-btn" data-mtp="pickfile">' + SVG_FILE + '<span>Pick File</span></button>' +
      '<button type="button" class="action-hub-btn" data-mtp="img">' + SVG_COVER + '<span>Pick Image / GIF</span></button>' +
      '<button type="button" class="action-hub-btn" data-mtp="vid">' + SVG_PLAY + '<span>Pick Video</span></button>' +
      '<button type="button" class="action-hub-btn" data-mtp="aud">' + SVG_ART + '<span>Pick Audio</span></button>' +
      '<button type="button" class="action-hub-btn danger" data-mtp="clear">' + SVG_DEL + '<span>Clear Theatre</span></button>' +
    '</div>';
    showDialog({
      dialogId: 'mt-picker', icon: '&#9654;', eyebrow: 'MINI THEATRE STAGE', title: 'Set Theatre Content', body: html,
      actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
    var bs = $$('[data-mtp]');
    for (var i = 0; i < bs.length; i++) bs[i].onclick = function () {
      var k = this.getAttribute('data-mtp');
      if (k === 'clear') {
        miniTheatreContent = { kind: 'none', title: '', text: '', path: '', mimeType: '' };
        closeDialog(); syncMiniTheatreUi(); return;
      }
      if (k === 'quote') {
        showDialog({
          icon: '&#9998;', eyebrow: 'MINI THEATRE', title: 'Title & Content',
          body: '<input class="dialog-input" id="mtQtTitle" value="' + esc(miniTheatreContent.title || '') + '" placeholder="">' +
                '<textarea class="dialog-input" id="mtQtBody" rows="4" style="height:auto;min-height:84px;padding:8px" placeholder="">' + esc(miniTheatreContent.text || '') + '</textarea>',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Show in Theatre', primary: true, onClick: function () {
            miniTheatreContent = { kind: 'quote', title: ($('#mtQtTitle').value || '').trim(), text: $('#mtQtBody').value || '', path: '', mimeType: '' };
            miniTheatreMinimized = false; closeDialog(); syncMiniTheatreUi();
          } }]
        });
        return;
      }
      if (k === 'picknote') {
        var priv = isPrivateActive(), rows = '';
        for (var n = 0; n < state.notes.length; n++) {
          var nt = state.notes[n];
          if (nt.trashedAt || !!nt.isPrivate !== priv) continue;
          rows += '<div class="swap-row" data-mt-npick="' + esc(nt.id) + '"><div class="swap-row-main"><span class="swap-rank">#' + (nt.assignedNumber || '-') + '</span><span class="swap-title">' + esc(nt.title || 'Untitled') + '</span></div></div>';
        }
        showDialog({
          icon: '&#128221;', eyebrow: 'PICK NOTE', title: 'Load Into Mini Theatre',
          body: '<div class="trash-folder-list" style="max-height:42vh">' + (rows || '<p class="dialog-copy">No notes in active space.</p>') + '</div>',
          actions: [{ label: 'Cancel', onClick: closeDialog }]
        });
        var nps = $$('[data-mt-npick]'); for (var j = 0; j < nps.length; j++) nps[j].onclick = function () {
          var nid = this.getAttribute('data-mt-npick');
          for (var z = 0; z < state.notes.length; z++) if (state.notes[z].id === nid) {
            miniTheatreContent = { kind: 'note', title: state.notes[z].title || '', text: plainText(state.notes[z].content || ''), path: '', mimeType: '' };
            miniTheatreMinimized = false; closeDialog(); syncMiniTheatreUi(); return;
          }
        };
        return;
      }
      if (k === 'pickfolder') {
        var privF = isPrivateActive(), fRows = '';
        for (var fi = 0; fi < state.folders.length; fi++) {
          var fd = state.folders[fi];
          if (fd.trashedAt || !!fd.isPrivate !== privF) continue;
          fRows += '<div class="swap-row" data-mt-fpick="' + esc(fd.id) + '"><div class="swap-row-main"><span class="swap-rank">#' + (fd.assignedNumber || '-') + '</span><span class="swap-title">' + esc(fd.name || 'Folder') + '</span></div></div>';
        }
        showDialog({
          icon: '&#128193;', eyebrow: 'PICK FOLDER', title: 'Load Folder Into Mini Theatre',
          body: '<div class="trash-folder-list" style="max-height:42vh">' + (fRows || '<p class="dialog-copy">No folders in active space.</p>') + '</div>',
          actions: [{ label: 'Cancel', onClick: closeDialog }]
        });
        function applyPickedFolder(fld) {
          var lines = [];
          if (fld.description) lines.push(fld.description);
          if (fld.category || fld.tags) lines.push((fld.category ? ('Category: ' + fld.category) : '') + (fld.tags ? (' · Tags: ' + fld.tags) : ''));
          var subCnt = 0, childNotes = [];
          for (var si = 0; si < state.folders.length; si++) if (!state.folders[si].trashedAt && state.folders[si].parentId === fld.id) subCnt++;
          for (var ni = 0; ni < state.notes.length; ni++) if (!state.notes[ni].trashedAt && state.notes[ni].folderId === fld.id) childNotes.push(state.notes[ni].title || 'Untitled');
          var atts = fld.attachments || [];
          lines.push('Contents: ' + childNotes.length + ' note(s), ' + subCnt + ' subfolder(s), ' + atts.length + ' file(s)');
          if (childNotes.length) lines.push('\nNotes:\n- ' + childNotes.slice(0, 20).join('\n- '));
          if (atts.length) lines.push('\nFiles:\n- ' + atts.slice(0, 20).map(function (a) { return a.name || 'file'; }).join('\n- '));
          miniTheatreContent = { kind: 'quote', title: fld.name || 'Folder', text: lines.join('\n').trim(), path: '', mimeType: '' };
          miniTheatreMinimized = false; closeDialog(); syncMiniTheatreUi();
        }
        var fps = $$('[data-mt-fpick]'); for (var fx = 0; fx < fps.length; fx++) fps[fx].onclick = function () {
          var pfid = this.getAttribute('data-mt-fpick');
          var pf = currentFolder(pfid);
          if (!pf) return;
          if (pf.locked && !sessionUnlocked['folder_' + pf.id]) {
            promptUnlock('folder_' + pf.id, 'Folder Locked', 'Verify PIN, Password, or Biometric to load "' + (pf.name || 'Folder') + '".', true, function () {
              sessionUnlocked['folder_' + pf.id] = true; applyPickedFolder(pf);
            });
          } else applyPickedFolder(pf);
        };
        return;
      }
      if (k === 'pickfile') {
        var privFl = isPrivateActive(), pool = computeFilesItemsForSpace(privFl, 'all'), flRows = '';
        for (var pi = 0; pi < pool.length; pi++) {
          var pItem = pool[pi], fObj = pItem.sfile || pItem.file || pItem.asset || {};
          var numV = (fObj.assignedNumber || (pi + 1));
          flRows += '<div class="swap-row" data-mt-flpick="' + pi + '"><div class="swap-row-main"><span class="swap-rank">#' + numV + '</span><span class="swap-title">' + esc(fObj.name || 'Untitled File') + '</span></div></div>';
        }
        showDialog({
          icon: '&#128196;', eyebrow: 'PICK FILE', title: 'Load File Into Mini Theatre',
          body: '<div class="trash-folder-list" style="max-height:42vh">' + (flRows || '<p class="dialog-copy">No files in active space.</p>') + '</div>',
          actions: [{ label: 'Cancel', onClick: closeDialog }]
        });
        var flPs = $$('[data-mt-flpick]'); for (var flx = 0; flx < flPs.length; flx++) flPs[flx].onclick = function () {
          var idx = parseInt(this.getAttribute('data-mt-flpick'), 10), picked = pool[idx];
          if (!picked) return;
          var fo = picked.sfile || picked.file || picked.asset || {}, fg = fileTypeGroup(fo);
          var mtK = (fg === 'images') ? 'image' : ((fg === 'videos') ? 'video' : ((fg === 'audio') ? 'audio' : 'file'));
          var fTxt = fo.description || '';
          if (mtK === 'file' && fo.path && hasNative() && window.NativeNotes.readAttachmentText && isTextBasedFile(fo)) {
            try {
              var rr = JSON.parse(window.NativeNotes.readAttachmentText(fo.path) || '{}');
              if (rr.ok && typeof rr.text === 'string') fTxt = rr.text;
            } catch (e) { }
          }
          miniTheatreContent = { kind: mtK, title: fo.name || 'File', text: fTxt, path: fo.path || '', mimeType: fo.mimeType || inferMimeFromName(fo.name || '') };
          miniTheatreMinimized = false; closeDialog(); syncMiniTheatreUi();
        };
        return;
      }
      closeDialog();
      pendingAttachmentKind = (k === 'img') ? 'mt-image' : ((k === 'vid') ? 'mt-video' : 'mt-audio');
      if (hasNative()) window.NativeNotes.chooseAttachment(k === 'img' ? 'image' : (k === 'vid' ? 'video' : 'audio'));
      else showToast('Native file picker unavailable.');
    };
  }

  function wireMiniTheatre() {
    var drw = $('#miniTheatreDrawer'), hBtn = $('#miniTheatreHandleBtn'), rsz = $('#miniTheatreResizeBar');
    var fsBtn = $('#mtFsBtn'), minBtn = $('#mtMinBtn'), clsBtn = $('#mtCloseBtn'), setBtn = $('#mtSetBtn'), lkBtn = $('#mtLockBtn');
    if (drw && hBtn) {
      wireDrawerGestures(drw, $('#miniTheatreStage'), hBtn,
        function () { toggleMiniTheatreFromHandle(true); },
        function () { toggleMiniTheatreFromHandle(false); },
        'down', false);
      hBtn.onclick = function (e) {
        e.preventDefault();
        if (drw._usnSwiped) { drw._usnSwiped = false; return; }
        toggleMiniTheatreFromHandle();
      };
    }
    var mtTopDrw = $('#mtTopDrawer'), mtTopHBtn = $('#mtTopHandleBtn');
    if (mtTopDrw && mtTopHBtn) {
      var openMtTop = function () { mtTopOpen = true; syncMiniTheatreUi(); };
      var closeMtTop = function () { mtTopOpen = false; syncMiniTheatreUi(); };
      wireDrawerGestures(mtTopDrw, $('#miniTheatreTopReplica'), mtTopHBtn, openMtTop, closeMtTop, 'down', false);
      mtTopHBtn.onclick = function (e) {
        e.preventDefault();
        if (mtTopDrw._usnSwiped) { mtTopDrw._usnSwiped = false; return; }
        mtTopOpen = !mtTopOpen;
        syncMiniTheatreUi();
      };
    }
    if (setBtn) setBtn.onclick = openMiniTheatreContentPicker;
    if (lkBtn) lkBtn.onclick = function () { openMiniTheatreSecurityDialog(); };
    if (minBtn) minBtn.onclick = function () {
      miniTheatreFullscreen = false;
      miniTheatreMinimized = !miniTheatreMinimized;
      syncMiniTheatreUi();
    };
    if (fsBtn) fsBtn.onclick = function () {
      miniTheatreMinimized = false;
      miniTheatreFullscreen = !miniTheatreFullscreen;
      syncMiniTheatreUi();
    };
    if (clsBtn) clsBtn.onclick = function () {
      miniTheatreOpen = false; miniTheatreFullscreen = false;
      syncMiniTheatreUi();
    };
    if (rsz) {
      var dragging = false, sy = 0, sh = 128;
      function getY(e) { return (e.touches && e.touches.length) ? e.touches[0].clientY : (e.clientY || 0); }
      function rStart(e) {
        dragging = true; sy = getY(e); sh = miniTheatreHeight || 128;
        if (e.cancelable) e.preventDefault();
      }
      function rMove(e) {
        if (!dragging) return;
        if (e.cancelable) e.preventDefault();
        var maxH = Math.max(88, Math.floor((window.innerHeight || 640) - 420));
        miniTheatreHeight = Math.max(68, Math.min(maxH, sh + (getY(e) - sy)));
        syncMiniTheatreUi();
      }
      function rEnd() { dragging = false; }
      rsz.addEventListener('touchstart', rStart, { passive: false });
      rsz.addEventListener('touchmove', rMove, { passive: false });
      rsz.addEventListener('touchend', rEnd);
      rsz.addEventListener('mousedown', rStart);
      document.addEventListener('mousemove', rMove);
      document.addEventListener('mouseup', rEnd);
    }
  }

  function openEditor(note, defaultKind) {
    if (note && note.locked && !sessionUnlocked['note_' + note.id]) {
      promptUnlock('note_' + note.id, 'Note Locked', 'Verify PIN, Password, or Biometric to open this locked note.', true, function () {
        sessionUnlocked['note_' + note.id] = true;
        openEditor(note, defaultKind);
      });
      return;
    }
    editorFileTarget = null;
    editingId = note ? note.id : null;
    editorOrigNote = note ? clone(note) : null;
    editorExistedBeforeOpen = !!note;
    var ctx = !note ? createContextOverride : null;
    createContextOverride = null;
    var privDefault = isPrivateActive(), tsNow = now();
    var initSec = (ctx && ctx.originSection) || currentSectionSubKey();
    var initSub = (ctx && ctx.subSectionId !== undefined) ? ctx.subSectionId : activeRealSubId(effectiveSubSecKey());
    var initCat = (ctx && ctx.category) ? ctx.category : (folderId ? folderCatFilter : ((view === 'categories' && activeCatFilter) ? activeCatFilter : ''));
    var initTag = (ctx && ctx.tags) ? ctx.tags : (folderId ? folderTagFilter : ((view === 'tags' && activeTagFilter) ? activeTagFilter : ''));
    editorNote = note ? clone(note) : {
      id: uid(), title: '', description: '', content: '', createdAt: tsNow, updatedAt: tsNow,
      folderId: folderId || null, subSectionId: initSub, originSection: initSec,
      kind: defaultKind || (view === 'articles' ? 'article' : 'note'),
      isDraft: false, locked: false, mtLock: { enabled: false, mode: 'none', requireBoth: false }, pinned: (view === 'pinned'), pinnedNotif: false, notifSticky: true, pinOrder: (view === 'pinned' ? nextPinOrder() : 999),
      assignedNumber: null, category: initCat, tags: initTag, featureImage: null, featureAuto: false, noAutoCover: true,
      archived: false, hidden: false, isPrivate: privDefault, trashedAt: null,
      expiresAt: null, expireAction: 'archive', expireFolderId: null, ambience: null, assets: []
    };
    editorNote.assets = editorNote.assets || [];

    editorHtmlMode = false;
    if ($('#noteHtmlSource')) $('#noteHtmlSource').classList.add('hidden');
    if ($('#noteContent')) $('#noteContent').classList.remove('hidden');
    if ($('#editorHtmlToggleBtn')) $('#editorHtmlToggleBtn').classList.remove('active');
    if ($('#editorPasteModeBtn')) {
      $('#editorPasteModeBtn').classList.toggle('active', !!pastePlainMode);
      $('#editorPasteModeBtn').textContent = pastePlainMode ? 'Paste: Plain' : 'Paste: Rich';
    }

    var isArt = editorNote.kind === 'article';
    $('#editorKindLabel').textContent = editorNote.isDraft ? 'DRAFT' : (isArt ? 'ARTICLE' : 'NOTE');
    $('#editorHeading').textContent = note ? (isArt ? 'Edit Article' : 'Edit Note') : (isArt ? t('newArticle') : t('newNote'));
    $('#noteTitle').value = editorNote.title || '';
    if ($('#editorDesc')) $('#editorDesc').value = editorNote.description || '';
    updateEditorFolderButton(); updateEditorPinButton();
    updateEditorSpaceButton(!!editorNote.isPrivate);
    $('#editorAssignNum').value = (typeof editorNote.assignedNumber === 'number' && editorNote.assignedNumber > 0) ? String(editorNote.assignedNumber) : '';
    $('#editorCategory').value = editorNote.category || ''; $('#editorTags').value = editorNote.tags || '';
    syncEditorFeatureBar(); updateEditorTimer();
    $('#noteContent').innerHTML = hydrateContent(editorNote.content || '', editorNote.assets);
    updateEditorCount();
    editorLockReadOnly = false; setNotepadLock(false, false);
    if ($('#textFloatBar')) $('#textFloatBar').classList.add('hidden');
    editorInitialSnap = JSON.stringify({
      t: $('#noteTitle').value.trim(), d: $('#editorDesc') ? $('#editorDesc').value.trim() : '',
      c: dehydrateContent($('#noteContent').innerHTML), f: editorNote.folderId || null,
      cat: $('#editorCategory').value.trim(), tags: $('#editorTags').value.trim(),
      num: $('#editorAssignNum').value, priv: !!editorNote.isPrivate
    });
    $('#editorScrim').classList.remove('hidden');
    document.body.classList.add('editor-open');
    document.body.classList.remove('editor-ime-active');
    miniTheatreOpen = false;
    miniTheatreFullscreen = false;
    notepadFullscreen = false;
    editorToolsOpen = false;
    homeDrawerOpen = false;
    syncEditorToolsDrawer();
    syncHomeDrawerState();
    syncFullscreenMode();
    syncMiniTheatreUi();
    syncAmbienceDom();
    applyTheme(false);
    syncAmbienceDom();
  }

  function prettifyHtmlSource(rawHtml) {
    return String(rawHtml || '')
      .replace(/>\s*</g, '>\n<')
      .replace(/<\/(p|div|h1|h2|h3|blockquote|ul|ol|li|pre)>/gi, '</$1>\n')
      .replace(/\n{3,}/g, '\n\n')
      .trim();
  }

  function ingestDataUrlImages(rawHtml, targetNote) {
    if (!rawHtml || rawHtml.indexOf('data:image/') < 0 || !hasNative() || !window.NativeNotes.savePastedImage) return rawHtml;
    var box = document.createElement('div');
    box.innerHTML = sanitizeHtml(rawHtml);
    var imgs = $$('img', box), defW = String(state.prefs.defaultMediaWidth || 50), defH = String(state.prefs.defaultMediaHeight || 0);
    targetNote.assets = targetNote.assets || [];
    for (var i = 0; i < imgs.length; i++) {
      var im = imgs[i], s = im.getAttribute('src') || '';
      if (s.indexOf('data:image/') !== 0) continue;
      try {
        var r = JSON.parse(window.NativeNotes.savePastedImage(s, '', 'pasted.png'));
        if (r && r.ok && r.path) {
          var asset = { id: uid(), kind: 'image', path: r.path, name: r.name || 'Pasted Image', mimeType: r.mimeType || 'image/png' };
          targetNote.assets.push(asset);
          im.setAttribute('data-asset-id', asset.id);
          im.removeAttribute('src');
          if (!im.getAttribute('data-width')) im.setAttribute('data-width', defW);
          if (!im.getAttribute('data-height')) im.setAttribute('data-height', defH);
          if (!im.getAttribute('data-align')) im.setAttribute('data-align', 'center');
        }
      } catch (e) { }
    }
    return box.innerHTML;
  }

  function syncHtmlModeToVisual() {
    if (!editorHtmlMode || !$('#noteHtmlSource') || !$('#noteContent') || !editorNote) return;
    var cleaned = ingestDataUrlImages($('#noteHtmlSource').value || '', editorNote);
    $('#noteContent').innerHTML = hydrateContent(cleaned, editorNote.assets || []);
    updateEditorCount();
    syncEditorFeatureBar();
  }

  function applyEditorFieldsToNote(asDraft) {
    if (editorHtmlMode) syncHtmlModeToVisual();
    var title = $('#noteTitle').value.trim(), content = dehydrateContent($('#noteContent').innerHTML);
    var numRaw = parseInt($('#editorAssignNum').value, 10), newPriv = $('#editorPrivate').classList.contains('active');
    editorNote.title = title; editorNote.content = content; editorNote.isDraft = !!asDraft;
    if ($('#editorDesc')) editorNote.description = $('#editorDesc').value.trim();
    editorNote.isPrivate = newPriv; if (editorNote.isPrivate) editorNote.pinnedNotif = false;
    editorNote.category = $('#editorCategory').value.trim(); editorNote.tags = $('#editorTags').value.trim();
    editorNote.updatedAt = now();
    syncEditorFeatureBar();

    var targetBucket = getItemBucket(editorNote, 'note'), idx = -1;
    for (var i = 0; i < state.notes.length; i++) if (state.notes[i].id === editorNote.id) { idx = i; break; }
    if (idx < 0) {
      var freeN = nextFreeNumberInBucket(targetBucket);
      if (!isNaN(numRaw) && numRaw > 0) swapOrAssignNumber(editorNote, targetBucket, numRaw);
      else editorNote.assignedNumber = freeN;
      state.notes.unshift(editorNote);
    } else {
      var oldNote = state.notes[idx], oldBucket = getItemBucket(oldNote, 'note');
      editorNote.assignedNumber = oldNote.assignedNumber;
      if (oldBucket !== targetBucket) {
        shiftBucketAfterRemove(oldBucket, oldNote.assignedNumber);
        editorNote.assignedNumber = null;
        var chosenN = (!isNaN(numRaw) && numRaw > 0) ? numRaw : nextFreeNumberInBucket(targetBucket);
        swapOrAssignNumber(editorNote, targetBucket, chosenN);
      } else if (!isNaN(numRaw) && numRaw > 0 && numRaw !== oldNote.assignedNumber) {
        swapOrAssignNumber(editorNote, targetBucket, numRaw);
      }
      state.notes[idx] = editorNote;
    }
    return idx >= 0;
  }

  function saveEditor(stayOpen) {
    if (editorFileTarget && editorFileTarget.item) {
      var ft = editorFileTarget, fObj = ft.item;
      var newName = $('#noteTitle').value.trim() || fObj.name || 'file.txt';
      var rawTxt = editorHtmlMode && $('#noteHtmlSource') ? ($('#noteHtmlSource').value || '') : editorHtmlToRawText($('#noteContent').innerHTML);
      if (ft.isDeviceFile) {
        if (hasNative() && window.NativeNotes.writeDeviceTextFile) {
          try {
            var dwr = JSON.parse(window.NativeNotes.writeDeviceTextFile(fObj.path, rawTxt) || '{}');
            if (!dwr.ok) { showToast(dwr.error || 'Could not save device file.'); return; }
          } catch (e) { showToast('Could not save file.'); return; }
        }
        if (newName !== fObj.name && hasNative() && window.NativeNotes.renameDeviceEntry) {
          try {
            var rnr = JSON.parse(window.NativeNotes.renameDeviceEntry(fObj.path, newName) || '{}');
            if (rnr && rnr.ok && rnr.path) { fObj.path = rnr.path; fObj.name = rnr.name || newName; }
          } catch (e) { }
        }
        var dPriv = (fmMode === 'private'), dMeta = getFmOverlay(fObj.path, dPriv);
        if ($('#editorDesc')) dMeta.description = $('#editorDesc').value.trim();
        dMeta.category = $('#editorCategory').value.trim();
        dMeta.tags = $('#editorTags').value.trim();
        var dNum = parseInt($('#editorAssignNum').value, 10);
        if (!isNaN(dNum) && dNum > 0) dMeta.assignedNumber = dNum;
        if (stayOpen) {
          editorInitialSnap = JSON.stringify({ t: $('#noteTitle').value.trim(), d: dMeta.description || '', raw: rawTxt, cat: dMeta.category, tags: dMeta.tags, num: $('#editorAssignNum').value, priv: dPriv });
          persist('Saved ' + fObj.name); return;
        }
        closeEditor(); persist('Saved ' + fObj.name); return;
      }
      if (hasNative() && window.NativeNotes.writeAttachmentText) {
        try {
          var wr = JSON.parse(window.NativeNotes.writeAttachmentText(fObj.path, rawTxt) || '{}');
          if (!wr.ok) { showToast(wr.error || 'Could not save file.'); return; }
        } catch (e) { showToast('Could not save file.'); return; }
      }
      fObj.name = newName;
      if ($('#editorDesc')) fObj.description = $('#editorDesc').value.trim();
      fObj.category = $('#editorCategory').value.trim();
      fObj.tags = $('#editorTags').value.trim();
      fObj.isPrivate = $('#editorPrivate').classList.contains('active');
      var numR = parseInt($('#editorAssignNum').value, 10);
      if (!isNaN(numR) && numR > 0 && numR !== fObj.assignedNumber) {
        swapOrAssignNumber(fObj, getItemBucket(fObj, ft.kind, ft.folder), numR);
      }
      fObj.updatedAt = now();
      if (ft.folder) ft.folder.updatedAt = now();
      if (stayOpen) {
        editorInitialSnap = JSON.stringify({
          t: $('#noteTitle').value.trim(), d: $('#editorDesc') ? $('#editorDesc').value.trim() : '',
          raw: rawTxt, cat: $('#editorCategory').value.trim(), tags: $('#editorTags').value.trim(),
          num: $('#editorAssignNum').value, priv: !!fObj.isPrivate
        });
        persist('Saved ' + fObj.name); return;
      }
      closeEditor(); persist('Saved ' + fObj.name); return;
    }
    if (editorHtmlMode) syncHtmlModeToVisual();
    var title = $('#noteTitle').value.trim(), content = dehydrateContent($('#noteContent').innerHTML);
    if (!title && !plainText(content) && !(editorNote.assets || []).length && !editorNote.featureImage) { showToast('Add a title, text, or media.'); return; }
    var existed = applyEditorFieldsToNote(false);
    if (stayOpen) {
      editorInitialSnap = JSON.stringify({
        t: $('#noteTitle').value.trim(), d: $('#editorDesc') ? $('#editorDesc').value.trim() : '',
        c: content, f: editorNote.folderId || null,
        cat: $('#editorCategory').value.trim(), tags: $('#editorTags').value.trim(),
        num: $('#editorAssignNum').value, priv: !!editorNote.isPrivate
      });
      persist('Saved.'); return;
    }
    closeEditor(); persist(existed ? 'Saved.' : 'Created.');
  }

  function handleEditorCancelClick() {
    if (!editorNote) { closeEditor(); return; }
    if (editorPadLocked) { showToast('Notepad is locked. Tap Unlock to exit.'); return; }
    if (editorFileTarget) {
      var curFileRaw = editorHtmlMode && $('#noteHtmlSource') ? ($('#noteHtmlSource').value || '') : editorHtmlToRawText($('#noteContent').innerHTML);
      var fSnap = JSON.stringify({
        t: $('#noteTitle').value.trim(), d: $('#editorDesc') ? $('#editorDesc').value.trim() : '',
        raw: curFileRaw, cat: $('#editorCategory').value.trim(), tags: $('#editorTags').value.trim(),
        num: $('#editorAssignNum').value, priv: !!editorFileTarget.item.isPrivate
      });
      if (fSnap === editorInitialSnap) { closeEditor(); return; }
      showDialog({
        icon: '&#9998;', eyebrow: 'UNSAVED FILE EDITS', title: 'Save Changes to File?',
        body: '<p class="dialog-copy">Save changes back to <b>' + esc(editorFileTarget.item.name) + '</b> or discard?</p>',
        actions: [
          { label: 'Discard', danger: true, onClick: function () { closeDialog(); closeEditor(); } },
          { label: 'Save', primary: true, onClick: function () { closeDialog(); saveEditor(false); } }
        ]
      });
      return;
    }
    if (editorHtmlMode) syncHtmlModeToVisual();
    var title = $('#noteTitle').value.trim(), content = dehydrateContent($('#noteContent').innerHTML);
    var descV = $('#editorDesc') ? $('#editorDesc').value.trim() : '';
    var hasBody = !!(title || descV || plainText(content) || (editorNote.assets || []).length || editorNote.featureImage);
    var curSnap = JSON.stringify({
      t: title, d: descV, c: content, f: editorNote.folderId || null,
      cat: $('#editorCategory').value.trim(), tags: $('#editorTags').value.trim(),
      num: $('#editorAssignNum').value, priv: !!editorNote.isPrivate
    });
    if (!hasBody || curSnap === editorInitialSnap) { closeEditor(); return; }
    if (!editingId || editorNote.isDraft) { applyEditorFieldsToNote(true); closeEditor(); persist('Saved to Drafts.'); return; }
    showDialog({
      icon: '&#9998;', eyebrow: 'UNSAVED CHANGES', title: 'Save or Move to Drafts?',
      body: '<p class="dialog-copy">Save your edits, keep in Drafts, or discard unsaved changes.</p>',
      actions: [
        { label: 'Discard', danger: true, onClick: function () { closeDialog(); closeEditor(); } },
        { label: 'To Drafts', onClick: function () { applyEditorFieldsToNote(true); closeDialog(); closeEditor(); persist('Saved to Drafts.'); } },
        { label: 'Save', primary: true, onClick: function () { closeDialog(); saveEditor(false); } }
      ]
    });
  }

  function closeEditor() {
    setNotepadLock(false, false);
    if ($('#textFloatBar')) $('#textFloatBar').classList.add('hidden');
    $('#editorScrim').classList.add('hidden');
    document.body.classList.remove('editor-open');
    document.body.classList.remove('editor-ime-active');
    miniTheatreOpen = false;
    miniTheatreFullscreen = false;
    syncMiniTheatreUi();
    notepadFullscreen = false;
    editorToolsOpen = false;
    homeDrawerOpen = false;
    syncEditorToolsDrawer();
    syncHomeDrawerState();
    syncFullscreenMode();
    editingId = null; editorNote = null; editorFileTarget = null; editorOrigNote = null; editorExistedBeforeOpen = false;
    syncDockPlacement();
    syncAmbienceDom();
    applyTheme(false);
    syncAmbienceDom();
  }
  function updateEditorCount() { $('#editorCount').textContent = plainText($('#noteContent').innerHTML).length + ' chars'; }
  function updateEditorTimer() {
    var btn = $('#editorTimer'); if (!btn || !editorNote) return;
    btn.classList.toggle('active', !!editorNote.expiresAt);
    btn.setAttribute('title', editorNote.expiresAt ? ('Timer: ' + timeLeftLabel(editorNote.expiresAt)) : t('timer'));
  }

  function openTimerDialog(item, kind) {
    var expiresAt = item.expiresAt || null;
    var localVal = expiresAt ? new Date(expiresAt - new Date(expiresAt).getTimezoneOffset() * 60000).toISOString().slice(0, 19) : '';
    var isFld = kind === 'folder';
    var fOpts = '<option value="__root__">Root (No Folder)</option>';
    for (var fi = 0; fi < state.folders.length; fi++) {
      var fd = state.folders[fi];
      if (!fd.trashedAt) fOpts += '<option value="' + esc(fd.id) + '">' + (fd.isPrivate ? '[Private] ' : '[Standard] ') + '#' + (fd.assignedNumber || '-') + ' ' + esc(fd.name) + '</option>';
    }
    var actionOpts = isFld
      ? '<option value="archive">Move to Archive</option><option value="hide">Move to Hidden</option><option value="pin">Pin to Pinned</option><option value="private">Move to Private Space</option><option value="standard">Move to Standard Space</option><option value="delete">Move to Trash</option><option value="delete_perm">Delete Permanently</option>'
      : '<option value="draft">Move to Drafts</option><option value="lock">Lock Note</option><option value="archive">Move to Archive</option><option value="hide">Move to Hidden</option><option value="pin">Pin to Pinned</option><option value="private">Move to Private Space</option><option value="standard">Move to Standard Space</option><option value="article">Move to Articles</option><option value="note">Move to Notes</option><option value="folder">Move to Folder...</option><option value="delete">Move to Trash</option><option value="delete_perm">Delete Permanently</option>';

    showDialog({
      icon: '&#9207;', eyebrow: 'EXACT TIMER', title: isFld ? 'Folder Timer' : 'Note Timer',
      body: '<label class="dialog-label">Timer Mode</label><select class="dialog-select" id="timerMode"><option value="duration">Exact Duration (H : M : S)</option><option value="datetime">Exact Date &amp; Time</option><option value="none">Clear Timer</option></select>' +
            '<div id="timerDurBox" class="row-3"><div><label class="dialog-label">Hours</label><input class="dialog-input" id="tHours" type="number" min="0" value="0"></div><div><label class="dialog-label">Minutes</label><input class="dialog-input" id="tMins" type="number" min="0" value="0"></div><div><label class="dialog-label">Seconds</label><input class="dialog-input" id="tSecs" type="number" min="0" value="30"></div></div>' +
            '<div id="timerDtBox" class="hidden"><label class="dialog-label">Target Date &amp; Time</label><input class="dialog-input" id="timerExactDt" type="datetime-local" step="1" value="' + esc(localVal) + '"></div>' +
            '<label class="dialog-label">Action When Expired</label><select class="dialog-select" id="timerAction">' + actionOpts + '</select>' +
            (!isFld ? '<div id="timerFolderBox" class="hidden"><label class="dialog-label">Destination Folder</label><select class="dialog-select" id="timerFolderSel">' + fOpts + '</select></div>' : ''),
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
        item.expiresAt = ts; item.expireAction = $('#timerAction').value;
        item.expireFolderId = ($('#timerFolderSel') && item.expireAction === 'folder') ? $('#timerFolderSel').value : null;
        closeDialog();
        if (editorNote && editorNote.id === item.id) { updateEditorTimer(); showToast(ts ? 'Timer armed (Save note or keep open).' : 'Timer cleared.'); }
        else { item.updatedAt = now(); persist(ts ? 'Timer set.' : 'Timer cleared.'); }
      } }]
    });
    var mappedAct = (item.expireAction === 'discard') ? 'delete_perm' : (item.expireAction || 'archive');
    $('#timerAction').value = mappedAct;
    if ($('#timerFolderSel') && item.expireFolderId) $('#timerFolderSel').value = item.expireFolderId;
    if (expiresAt) $('#timerMode').value = 'datetime';
    function syncTimerMode() { var m = $('#timerMode').value; $('#timerDurBox').classList.toggle('hidden', m !== 'duration'); $('#timerDtBox').classList.toggle('hidden', m !== 'datetime'); }
    function syncTimerFolder() { if ($('#timerFolderBox')) $('#timerFolderBox').classList.toggle('hidden', $('#timerAction').value !== 'folder'); }
    syncTimerMode(); syncTimerFolder();
    $('#timerMode').onchange = syncTimerMode;
    $('#timerAction').onchange = syncTimerFolder;
  }

  function reminderNativeId(item, kind, parentFolder) {
    if (!item) return '';
    if (kind === 'folder') return 'folder:' + item.id;
    if (kind === 'file') return 'file:' + (parentFolder ? parentFolder.id : '') + ':' + item.id;
    if (kind === 'sfile') return 'sfile:' + item.id;
    return String(item.id || '');
  }

  function applyReminderToItem(item, kind, ts, remMsg, parentFolder) {
    if (!item) return;
    var isPriv = !!(item.isPrivate || (parentFolder && parentFolder.isPrivate));
    var nid = reminderNativeId(item, kind, parentFolder);
    item.reminderAt = ts || null;
    item.reminderText = ts ? (remMsg || '') : '';
    item.updatedAt = now();
    if (parentFolder) parentFolder.updatedAt = now();
    if (hasNative()) {
      if (ts && window.NativeNotes.scheduleItemReminder) {
        var title = item.title || item.name || 'Reminder';
        var body = remMsg || (kind === 'folder' ? 'Scheduled folder reminder' : (kind === 'note' ? previewText(item.content || '', 110) : 'Scheduled file reminder'));
        window.NativeNotes.scheduleItemReminder(nid, title, body || 'Scheduled reminder', kind || 'note', isPriv, ts);
      } else if (!ts && window.NativeNotes.cancelItemReminder) {
        window.NativeNotes.cancelItemReminder(nid);
      }
    }
  }

  function openReminderFormModal(opts) {
    var curTs = opts.initialAt || null;
    var curMsg = opts.initialMsg || '';
    var localVal = curTs ? new Date(curTs - new Date(curTs).getTimezoneOffset() * 60000).toISOString().slice(0, 19) : '';
    showDialog({
      icon: '&#128276;', eyebrow: opts.eyebrow || 'SCHEDULE REMINDER', title: opts.title || 'Set Reminder',
      body: '<label class="dialog-label">Reminder Mode</label><select class="dialog-select" id="remMode">' +
            '<option value="datetime">Exact Date &amp; Time</option>' +
            '<option value="duration">After Delay (H : M : S)</option>' +
            '<option value="none">Clear Reminder</option></select>' +
            '<div id="remDtBox"><label class="dialog-label">Date &amp; Time (with Seconds)</label><input class="dialog-input" id="remExactDt" type="datetime-local" step="1" value="' + esc(localVal) + '"></div>' +
            '<div id="remDurBox" class="hidden row-3"><div><label class="dialog-label">Hours</label><input class="dialog-input" id="rHours" type="number" min="0" value="0"></div><div><label class="dialog-label">Minutes</label><input class="dialog-input" id="rMins" type="number" min="0" value="5"></div><div><label class="dialog-label">Seconds</label><input class="dialog-input" id="rSecs" type="number" min="0" value="0"></div></div>' +
            '<div id="remMsgBox"><label class="dialog-label">Reminder Message (Optional)</label><input class="dialog-input" id="remMsgInp" maxlength="120" placeholder="Custom reminder text..." value="' + esc(curMsg) + '"></div>',
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Save Reminder', primary: true, onClick: function () {
          var mode = $('#remMode').value, ts = null;
          if (mode === 'datetime') {
            var parsed = new Date($('#remExactDt').value).getTime();
            if (!isFinite(parsed) || parsed <= now()) { showToast('Choose a future date & time.'); return; }
            ts = parsed;
          } else if (mode === 'duration') {
            var h = parseInt($('#rHours').value || '0', 10) || 0, m = parseInt($('#rMins').value || '0', 10) || 0, s = parseInt($('#rSecs').value || '0', 10) || 0;
            var ms = (h * 3600 + m * 60 + s) * 1000;
            if (ms <= 0) { showToast('Enter at least 1 second.'); return; }
            ts = now() + ms;
          }
          var remMsg = ($('#remMsgInp') ? $('#remMsgInp').value.trim() : '');
          opts.onApply(ts, remMsg);
        } }
      ]
    });
    $('#remMode').value = curTs ? 'datetime' : 'datetime';
    function syncRemMode() {
      var m = $('#remMode').value;
      $('#remDtBox').classList.toggle('hidden', m !== 'datetime');
      $('#remDurBox').classList.toggle('hidden', m !== 'duration');
      $('#remMsgBox').classList.toggle('hidden', m === 'none');
    }
    syncRemMode();
    $('#remMode').onchange = syncRemMode;
  }

  function openReminderDialog(item, kind, parentFolder) {
    if (!item) return;
    if (hasNative() && window.NativeNotes.requestNotificationPermission) window.NativeNotes.requestNotificationPermission();
    openReminderFormModal({
      eyebrow: 'EXACT REMINDER',
      title: 'Remind · ' + (item.title || item.name || 'Item'),
      initialAt: item.reminderAt || null,
      initialMsg: item.reminderText || '',
      onApply: function (ts, msg) {
        applyReminderToItem(item, kind, ts, msg, parentFolder);
        closeDialog();
        persist(ts ? ('Reminder set for ' + formatDateTimeSec(ts) + '.') : 'Reminder cleared.');
      }
    });
  }

  function openBulkReminderDialog(sel) {
    if (!sel) return;
    if (hasNative() && window.NativeNotes.requestNotificationPermission) window.NativeNotes.requestNotificationPermission();
    var total = sel.notes.length + sel.folders.length + sel.files.length + sel.sfiles.length;
    if (!total) return;
    openReminderFormModal({
      eyebrow: 'BULK REMINDER',
      title: 'Remind ' + total + ' Selected Item(s)',
      initialAt: null,
      initialMsg: '',
      onApply: function (ts, msg) {
        var i;
        for (i = 0; i < sel.notes.length; i++) applyReminderToItem(sel.notes[i], 'note', ts, msg, null);
        for (i = 0; i < sel.folders.length; i++) applyReminderToItem(sel.folders[i], 'folder', ts, msg, null);
        for (i = 0; i < sel.files.length; i++) applyReminderToItem(sel.files[i].file, 'file', ts, msg, sel.files[i].folder);
        for (i = 0; i < sel.sfiles.length; i++) applyReminderToItem(sel.sfiles[i], 'sfile', ts, msg, null);
        clearSelection(); closeDialog();
        persist(ts ? ('Reminder scheduled for ' + total + ' item(s).') : ('Cleared reminders on ' + total + ' item(s).'));
      }
    });
  }

  window.openReminderTarget = function (remId, remKind, remPriv) {
    var s = String(remId || '');
    function locateAndOpen() {
      if (remKind === 'folder' || s.indexOf('folder:') === 0) {
        var fid = s.indexOf('folder:') === 0 ? s.slice(7) : s;
        var fld = currentFolder(fid);
        if (fld) {
          view = 'folders'; filter = fld.archived ? 'archived' : (fld.hidden ? 'hidden' : (fld.trashedAt ? 'trash' : 'all'));
          folderId = null; render(); openFolderSafely(fld);
        }
        return;
      }
      if (remKind === 'file' || s.indexOf('file:') === 0) {
        var ps = s.split(':'), pf = currentFolder(ps[1]);
        if (pf) {
          view = 'folders'; filter = 'all'; folderId = pf.id; render();
          openFileActions(pf.id, ps[2]);
        }
        return;
      }
      if (remKind === 'sfile' || s.indexOf('sfile:') === 0) {
        var sfid = s.indexOf('sfile:') === 0 ? s.slice(6) : s;
        view = 'files'; filter = 'all'; folderId = null; render();
        openStandaloneFileActions(sfid);
        return;
      }
      for (var i = 0; i < state.notes.length; i++) {
        if (state.notes[i].id === s) {
          var n = state.notes[i];
          view = n.kind === 'article' ? 'articles' : 'notes';
          folderId = null; render(); openEditor(n);
          return;
        }
      }
      showToast('Reminded item is no longer present.');
    }
    if (remPriv) {
      enterPrivateScope('whole', 'Private Space Reminder', function () {
        wholePrivate = true; resetAllSectionPrivate(); locateAndOpen();
      });
    } else {
      wholePrivate = false; resetAllSectionPrivate();
      checkSectionAccess('notes', 'all', locateAndOpen);
    }
  };

  function openAssignCountDialog(targetObj, label, bucketKind, parentFolder) {
    showDialog({
      dialogId: 'assign-count',
      icon: '#', eyebrow: 'ASSIGN COUNT', title: 'Set # Count · ' + label,
      body: '<input class="dialog-input" id="assignNumInp" type="tel" inputmode="numeric" value="' + esc(targetObj.assignedNumber || '') + '" placeholder="Enter count number">' +
            '<p class="dialog-copy">Every item has a unique # in its space. Entering a number currently held by another item automatically swaps them.</p>',
      actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Apply Swap', primary: true, onClick: function () {
        var v = parseInt($('#assignNumInp').value, 10); if (isNaN(v) || v < 1) { showToast('Enter 1 or higher.'); return; }
        var bkt = getItemBucket(targetObj, bucketKind || 'note', parentFolder);
        var swappedWith = swapOrAssignNumber(targetObj, bkt, v);
        targetObj.updatedAt = now(); closeDialog();
        persist(swappedWith ? ('Swapped to #' + v + '.') : ('Assigned #' + v + '.'));
      } }]
    });
    setTimeout(function () {
      var el = $('#assignNumInp');
      if (el) {
        el.focus();
        var len = (el.value || '').length;
        try { el.setSelectionRange(len, len); } catch (e) { }
      }
    }, 60);
  }

  function openSetSubsectionDialog(item, itemTitle, secKey, onDone) {
    var kind = item.hasOwnProperty('attachments') ? 'folder' : (item.kind === 'file' && !item.hasOwnProperty('content') ? 'sfile' : 'note');
    var orgCfg = {
      hideSpace: true,
      hideFolder: true,
      initialPrivate: !!item.isPrivate,
      initialSection: secKey || item.originSection || currentSectionSubKey(),
      initialSubSectionId: item.subSectionId || null,
      allowKeepSection: false,
      allowStatusSections: false,
      onReopen: function () { openSetSubsectionDialog(item, itemTitle, secKey, onDone); }
    };
    var body =
      '<p class="dialog-copy">Move <b>' + esc(itemTitle || 'Item') + '</b> to <b>ANY Section</b> and <b>ANY Subsection</b> or Keep at Root.</p>' +
      buildSplitOrgHtml(orgCfg);
    var pickerCtrl = null;
    showDialog({
      dialogId: 'set-subsec:' + (item.id || ''),
      reopen: function () { openSetSubsectionDialog(item, itemTitle, secKey, onDone); },
      icon: '&#9635;', eyebrow: 'UNIVERSAL SECTION & SUBSECTION', title: 'Move Across Sections', wide: true, body: body,
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Apply', primary: true, onClick: function () {
          var res = pickerCtrl.getResult();
          applyUniversalSectionToItem(item, kind, res.targetSection, res.targetSubSectionId);
          closeDialog();
          if (onDone) onDone();
          else persist('Moved to ' + sectionOriginName(res.targetSection) + '.');
        } }
      ]
    });
    pickerCtrl = wireSplitOrgPicker(orgCfg);
  }

  function openFolderForm(folder, opts, draftObj) {
    var isEdit = !!folder, priv = folder ? !!folder.isPrivate : isPrivateActive();
    var oSec = (opts && opts.originSection) || (folder && folder.originSection) || currentSectionSubKey();
    if (oSec === 'pinned' && !(opts && opts.pinned)) oSec = 'folders';
    var initSub = (opts && opts.subSectionId !== undefined) ? opts.subSectionId : (folder ? folder.subSectionId : activeRealSubId(effectiveSubSecKey()));
    var initParent = (opts && opts.parentId !== undefined) ? opts.parentId : (folder ? folder.parentId : (folderId || null));
    var defFCat = folderId ? folderCatFilter : ((view === 'categories' && activeCatFilter) ? activeCatFilter : '');
    var defFTag = folderId ? folderTagFilter : ((view === 'tags' && activeTagFilter) ? activeTagFilter : '');
    var ref = folder || draftObj || { id: uid(), name: '', description: '', category: defFCat, tags: defFTag, assignedNumber: null, cover: null, pinned: !!(opts && opts.pinned), parentId: initParent, subSectionId: initSub, originSection: oSec };
    var hasCov = !!(ref.cover && ref.cover.path);
    var exIds = {};
    if (folder) for (var ei = 0; ei < state.folders.length; ei++) if (isFolderDescendant(state.folders[ei].id, folder.id)) exIds[state.folders[ei].id] = true;
    var orgCfg = {
      hideSpace: true,
      initialPrivate: priv,
      initialFolderId: ref.parentId || '__root__',
      initialSection: oSec,
      initialSubSectionId: ref.subSectionId || null,
      excludeFolderIds: exIds,
      allowKeepSection: false,
      allowStatusSections: false,
      onReopen: function () { openFolderForm(folder, opts, ref); }
    };
    var coverHtml =
      '<div class="stealth-block"><div class="split-org-head"><span class="org-ico-lbl">' + SVG_COVER + '<span>Folder Cover</span></span><span>' + (hasCov ? 'SET' : 'NONE') + '</span></div>' +
        '<div class="cover-inline-row">' +
          (hasCov ? '<img class="dialog-cover-preview" src="' + esc(attachmentUrl(ref.cover)) + '" alt="">' : '') +
          '<div class="five-action-dock">' +
            '<button class="act5-btn" id="chooseFolderCover" type="button">' + SVG_COVER + '<span>' + (hasCov ? 'Replace Cover' : 'Add Cover Image') + '</span></button>' +
            (hasCov ? '<button class="act5-btn" id="removeFolderCover" type="button">' + SVG_DEL + '<span>Remove Cover</span></button>' : '') +
          '</div>' +
        '</div>' +
      '</div>';
    var pickerCtrl = null;
    showDialog({
      dialogId: folder ? ('folder-form:' + folder.id) : 'folder-new',
      reopen: orgCfg.onReopen,
      withBottomDrawer: false,
      icon: '&#9635;', eyebrow: isEdit ? 'EDIT FOLDER' : (initParent ? 'NEW SUBFOLDER' : 'NEW FOLDER'), title: isEdit ? 'Edit Folder' : (initParent ? 'New Subfolder' : t('newFolder')),
      wide: true,
      body: '<div class="compact-form">' +
            '<div class="stealth-block"><div class="split-org-head"><span class="org-ico-lbl">' + SVG_FOLDER + '<span>Folder Details</span></span><span>INFO</span></div>' +
              '<input class="dialog-input" id="folderNameInput" maxlength="80" placeholder="Folder name" value="' + esc(ref.name || '') + '">' +
              '<input class="dialog-input" id="folderDescInput" maxlength="120" style="margin-bottom:0" placeholder="Short description" value="' + esc(ref.description || '') + '">' +
            '</div>' +
            coverHtml +
            buildSplitOrgHtml(orgCfg) +
            '<div class="stealth-block" style="margin-bottom:0"><div class="split-org-head"><span class="org-ico-lbl">' + SVG_TAG + '<span>Category, Tags &amp; Count</span></span><span>OPTIONAL</span></div>' +
              '<div class="row-2"><input class="dialog-input" id="folderCatInput" maxlength="32" placeholder="Category" value="' + esc(ref.category || '') + '">' +
              '<input class="dialog-input" id="folderTagsInput" maxlength="80" placeholder="Tags" value="' + esc(ref.tags || '') + '"></div>' +
              '<input class="dialog-input" id="folderAssignInput" type="number" min="1" style="margin-bottom:0" placeholder="Assigned # Count" value="' + esc(ref.assignedNumber ? ref.assignedNumber : '') + '">' +
            '</div>' +
            (isEdit ? '<p class="dialog-copy" style="margin:4px 0 0">Created: ' + esc(formatDateTimeSec(folder.createdAt)) + '</p>' : '') +
            '</div>',
      actions: [{ label: 'Cancel', onClick: function () { pendingFolderDraft = null; closeDialog(); } }, { label: 'Done', primary: true, onClick: function () {
        var name = $('#folderNameInput').value.trim(); if (!name) { showToast('Enter a folder name.'); return; }
        var pRes = pickerCtrl.getResult();
        var ts = now(), numV = parseInt($('#folderAssignInput').value, 10), pinDefault = !!(ref.pinned || (opts && opts.pinned));
        var chosenSec = pRes.targetSection || oSec;
        var item = folder || {
          id: ref.id || uid(), createdAt: ts, pinned: pinDefault || (chosenSec === 'pinned'), pinnedNotif: false, notifSticky: true,
          pinOrder: (pinDefault || chosenSec === 'pinned') ? nextPinOrder() : 999, hidden: false, archived: false, locked: false,
          isPrivate: isPrivateActive(), trashedAt: null, expiresAt: null, expireAction: 'archive',
          attachments: [], assignedNumber: null, cover: ref.cover || null, originSection: chosenSec
        };
        item.name = name; item.description = $('#folderDescInput').value.trim();
        item.category = $('#folderCatInput').value.trim(); item.tags = $('#folderTagsInput').value.trim();
        var oldEdFb = folder ? getItemBucket(item, 'folder') : null, oldEdFn = folder ? item.assignedNumber : null;
        item.parentId = (pRes.targetFolderId && (!folder || !isFolderDescendant(pRes.targetFolderId, folder.id))) ? pRes.targetFolderId : null;
        item.subSectionId = pRes.targetSubSectionId || null;
        item.originSection = chosenSec;
        if (chosenSec === 'pinned') item.pinned = true;
        item.cover = ref.cover || null;
        item.updatedAt = ts;
        pendingFolderDraft = null;
        if (!folder) {
          var fbkt = getItemBucket(item, 'folder');
          if (!isNaN(numV) && numV > 0) swapOrAssignNumber(item, fbkt, numV);
          else item.assignedNumber = nextFreeNumberInBucket(fbkt);
          state.folders.unshift(item);
        } else {
          var newEdFb = getItemBucket(item, 'folder');
          if (oldEdFb !== newEdFb) {
            shiftBucketAfterRemove(oldEdFb, oldEdFn);
            if (!isNaN(numV) && numV > 0 && numV !== oldEdFn) insertIntoBucketAt(item, newEdFb, numV);
            else insertIntoBucketAt(item, newEdFb, nextFreeNumberInBucket(newEdFb));
          } else if (!isNaN(numV) && numV > 0 && numV !== item.assignedNumber) {
            swapOrAssignNumber(item, newEdFb, numV);
          }
        }
        closeDialog();
        if (!isEdit && item.parentId && folderId === item.parentId) { /* stay inside parent folder */ }
        else if (!isEdit && item.originSection && item.originSection !== 'folders' && view === item.originSection) { /* stay in current section */ }
        else if (!pinDefault && view !== 'pinned' && !folderId) { view = 'folders'; }
        persist(isEdit ? 'Folder updated.' : 'Folder created.');
      } }]
    });
    pickerCtrl = wireSplitOrgPicker(orgCfg);
    if ($('#chooseFolderCover')) $('#chooseFolderCover').onclick = function () {
      var pRes = pickerCtrl.getResult();
      ref.name = $('#folderNameInput').value.trim(); ref.description = $('#folderDescInput').value.trim();
      ref.category = $('#folderCatInput').value.trim(); ref.tags = $('#folderTagsInput').value.trim();
      ref.parentId = pRes.targetFolderId || null;
      ref.subSectionId = pRes.targetSubSectionId || null;
      ref.originSection = pRes.targetSection || oSec;
      var nv = parseInt($('#folderAssignInput').value, 10); ref.assignedNumber = (!isNaN(nv) && nv > 0) ? nv : null;
      if (folder) { pendingFolderDraft = null; pendingFolderId = folder.id; }
      else { pendingFolderDraft = ref; pendingFolderId = '__draft__'; }
      pendingAttachmentKind = 'cover';
      closeDialog(); if (hasNative()) window.NativeNotes.chooseAttachment('cover');
    };
    if ($('#removeFolderCover')) $('#removeFolderCover').onclick = function () {
      ref.cover = null;
      if (folder) { folder.cover = null; folder.updatedAt = now(); persist('Folder cover removed.'); openFolderForm(folder, opts); }
      else openFolderForm(null, opts, ref);
    };
  }

  function openNoteActions(id, fromEditor) {
    var note = null; for (var i = 0; i < state.notes.length; i++) if (state.notes[i].id === id) { note = state.notes[i]; break; }
    if (!note) return;
    var inSpecial = !!(note.trashedAt || note.archived || note.hidden || note.isDraft);
    var opts = note.trashedAt
      ? (fromEditor
          ? [['restore', SVG_RESTORE, 'Restore', 'full-span'], ['assign', SVG_EDIT_SM, 'Assign # Count', ''], ['delete', SVG_DEL, 'Delete Forever', 'danger'], ['share', SVG_SHARE, 'Share', 'full-span']]
          : [['restore', SVG_RESTORE, 'Restore', 'full-span'], ['assign', SVG_EDIT_SM, 'Assign # Count', ''], ['delete', SVG_DEL, 'Delete Forever', 'danger'], ['delsec', SVG_DEL, 'Delete Section', 'danger'], ['share', SVG_SHARE, 'Share', 'full-span']])
      : (fromEditor
          ? [
              (inSpecial ? ['restore', SVG_RESTORE, 'Restore Item', 'full-span'] : null),
              ['pinopt', SVG_PIN, 'Pin Options', (note.pinned || note.pinnedNotif) ? 'active-opt' : ''],
              ['assign', SVG_EDIT_SM, 'Assign # (' + (note.assignedNumber || '-') + ')', ''],
              ['folderpick', SVG_FOLDER, 'Folder & Space', ''],
              ['subsec', SVG_CAT, 'Subsection', ''],
              ['exportdoc', SVG_EXP, 'Export', ''],
              ['priv', SVG_SPACE, note.isPrivate ? 'To Standard' : 'To Private', ''],
              ['kind', SVG_ART, note.kind === 'article' ? 'To Note' : 'To Article', ''],
              ['timer', SVG_TIMER, 'Exact Timer', note.expiresAt ? 'active-opt' : ''],
              ['remind', SVG_BELL, 'Remind', note.reminderAt ? 'active-opt' : ''],
              ['archive', SVG_ARCHIVE, note.archived ? 'Unarchive' : 'Archive', note.archived ? 'active-opt' : ''],
              ['hide', SVG_HIDE, note.hidden ? 'Unhide' : 'Hide', note.hidden ? 'active-opt' : ''],
              ['notelock', SVG_LOCK, note.locked ? 'Locked Key' : 'Lock & Key', note.locked ? 'active-opt' : ''],
              ['mtlock', SVG_LOCK, 'Mini Theatre Lock', (note.mtLock && note.mtLock.enabled) ? 'active-opt' : ''],
              ['props', SVG_INFO, 'Properties', ''],
              ['delete', SVG_DEL, 'Trash', 'danger'],
              ['discard', SVG_RESET, 'Discard', 'danger'],
              ['delete_perm', SVG_DEL, 'Delete Note', 'danger'],
              ['share', SVG_SHARE, 'Share', '']
            ]
          : [
              ['edit', SVG_EDIT_SM, 'Open / Edit', ''],
              (inSpecial ? ['restore', SVG_RESTORE, 'Restore', ''] : null),
              ['pinopt', SVG_PIN, 'Pin Options', (note.pinned || note.pinnedNotif) ? 'active-opt' : ''],
              ['assign', SVG_EDIT_SM, 'Assign # (' + (note.assignedNumber || '-') + ')', ''],
              ['exportdoc', SVG_EXP, 'Export', ''],
              ['subsec', SVG_CAT, 'Subsection', ''],
              ['priv', SVG_SPACE, note.isPrivate ? 'To Standard' : 'To Private', ''],
              ['kind', SVG_ART, note.kind === 'article' ? 'To Notes' : 'To Articles', ''],
              ['timer', SVG_TIMER, 'Exact Timer', note.expiresAt ? 'active-opt' : ''],
              ['remind', SVG_BELL, 'Remind', note.reminderAt ? 'active-opt' : ''],
              ['notelock', SVG_LOCK, note.locked ? 'Locked Key' : 'Lock & Key', note.locked ? 'active-opt' : ''],
              ['mtlock', SVG_LOCK, 'Mini Theatre Lock', (note.mtLock && note.mtLock.enabled) ? 'active-opt' : ''],
              ['archive', SVG_ARCHIVE, note.archived ? 'Unarchive' : 'Archive', note.archived ? 'active-opt' : ''],
              ['hide', SVG_HIDE, note.hidden ? 'Unhide' : 'Hide', note.hidden ? 'active-opt' : ''],
              ['props', SVG_INFO, 'Properties', ''],
              ['delete', SVG_DEL, 'Trash', 'danger'],
              ['delete_perm', SVG_DEL, 'Delete Note', 'danger'],
              ['delsec', SVG_DEL, 'Delete All', 'danger'],
              ['share', SVG_SHARE, 'Share', '']
            ]);
    var html = '<p class="dialog-copy">Created: ' + esc(formatDateTimeSec(note.createdAt)) + '</p><div class="action-hub-grid">';
    for (var j = 0; j < opts.length; j++) if (opts[j]) html += '<button class="action-hub-btn ' + opts[j][3] + '" data-na="' + opts[j][0] + '">' + opts[j][1] + '<span>' + opts[j][2] + '</span></button>';
    html += '</div>';
    showDialog({
      dialogId: 'note-actions:' + id + ':' + (!!fromEditor),
      reopen: function () { openNoteActions(id, fromEditor); },
      icon: '&#8942;', eyebrow: fromEditor ? 'NOTE TOOLS' : 'ITEM ACTIONS', title: note.title || 'Untitled', body: html,
      actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
    var btns = $$('[data-na]');
    for (var b = 0; b < btns.length; b++) btns[b].onclick = function () {
      var act = this.getAttribute('data-na');
      if (act === 'edit') { closeDialog(); openEditor(note); return; }
      if (act === 'props') {
        var nFld = note.folderId ? currentFolder(note.folderId) : null;
        var nSec = sectionOriginName(note.kind === 'article' ? 'articles' : 'notes');
        var nPath = (note.isPrivate ? 'Private' : 'Standard') + '/' + nSec + (nFld ? ('/' + folderPathName(nFld.id)) : '') + '/' + (note.title || 'Untitled');
        openItemPropertiesDialog({
          id: note.id, name: note.title || 'Untitled', type: note.isDraft ? 'Draft' : (note.kind === 'article' ? 'Article' : 'Note'),
          assignedNumber: note.assignedNumber, space: note.isPrivate ? 'Private' : 'Standard',
          location: nFld ? folderPathName(nFld.id) : nSec,
          subSectionName: subSectionLabelOf(note), pinnedLabel: pinnedPropLabel(note), locked: !!note.locked,
          size: computeTextByteSize((note.title || '') + ' ' + (note.description || '') + ' ' + plainText(note.content || '')),
          category: note.category, tags: note.tags, createdAt: note.createdAt, updatedAt: note.updatedAt, path: nPath
        });
        return;
      }
      if (act === 'share') { closeDialog(); shareNoteObject(note.title || '', note.description || '', note.content || '', note); return; }
      if (act === 'pinopt') { openPinOptionsDialog(note, 'note'); return; }
      if (act === 'folderpick') { openEditorFolderPicker(); return; }
      if (act === 'subsec') { openSetSubsectionDialog(note, note.title || 'Note', note.kind === 'article' ? 'articles' : 'notes'); return; }
      if (act === 'exportdoc') { openExportNoteDocDialog(note); return; }
      if (act === 'assign') { openAssignCountDialog(note, note.title || 'Note', 'note'); return; }
      if (act === 'timer') { openTimerDialog(note, 'note'); return; }
      if (act === 'remind') { openReminderDialog(note, 'note'); return; }
      if (act === 'notelock') { openItemLockDialog(note, 'note', fromEditor); return; }
      if (act === 'mtlock') { openMiniTheatreSecurityDialog(null, note); return; }
      if (act === 'delsec') { selectedKeys = {}; selectedKeys['note:' + note.id] = true; openContextualDeleteDialog(); return; }
      if (act === 'restore') { restoreItemCleanly(note, 'note'); note.isDraft = false; closeDialog(); persist('Restored cleanly.'); return; }
      if (act === 'delete') {
        var wasT = !!note.trashedAt;
        trashItemCleanly(note, 'note', wasT); closeDialog();
        if (fromEditor) closeEditor();
        persist(wasT ? 'Deleted permanently.' : 'Moved to Trash.'); return;
      }
      if (act === 'delete_perm') {
        trashItemCleanly(note, 'note', true); closeDialog();
        if (fromEditor) closeEditor();
        persist('Note deleted permanently.'); return;
      }
      if (act === 'discard') {
        closeDialog();
        if (editorExistedBeforeOpen && editorOrigNote) {
          for (var di = 0; di < state.notes.length; di++) if (state.notes[di].id === editorOrigNote.id) { state.notes[di] = clone(editorOrigNote); break; }
        } else {
          trashItemCleanly(note, 'note', true);
        }
        closeEditor();
        persist('Changes discarded.'); return;
      }
      var oldB = getItemBucket(note, 'note'), oldN = note.assignedNumber;
      if (act === 'kind') note.kind = (note.kind === 'article') ? 'note' : 'article';
      else if (act === 'priv') { note.isPrivate = !note.isPrivate; if (note.isPrivate) note.pinnedNotif = false; }
      else if (act === 'archive') note.archived = !note.archived;
      else if (act === 'hide') note.hidden = !note.hidden;
      var newB = getItemBucket(note, 'note');
      if (oldB !== newB) { shiftBucketAfterRemove(oldB, oldN); insertIntoBucketAt(note, newB, nextFreeNumberInBucket(newB)); }
      note.updatedAt = now();
      if (fromEditor && editorNote && editorNote.id === note.id) {
        updateEditorSpaceButton(!!note.isPrivate);
        $('#editorKindLabel').textContent = note.isDraft ? 'DRAFT' : (note.kind === 'article' ? 'ARTICLE' : 'NOTE');
      }
      closeDialog(); persist('Updated.');
    };
  }

  function openFolderActions(id) {
    var folder = currentFolder(id); if (!folder) return;
    var inSpecial = !!(folder.trashedAt || folder.archived || folder.hidden);
    var opts = folder.trashedAt
      ? [['restore', SVG_RESTORE, 'Restore', 'full-span'], ['delete', SVG_DEL, 'Delete Forever', 'danger'], ['delsec', SVG_DEL, 'Delete All', 'danger']]
      : [
          ['open', SVG_FOLDER, 'Open Folder', ''],
          (inSpecial ? ['restore', SVG_RESTORE, 'Restore Folder', ''] : null),
          ['import', SVG_UPLOAD, 'Import File', ''], ['edit', SVG_EDIT_SM, 'Edit Folder', ''],
          ['subsec', SVG_CAT, 'Subsection', ''],
          ['cover', SVG_COVER, (folder.cover && folder.cover.path) ? 'Change Cover' : 'Add Cover', ''],
          ((folder.cover && folder.cover.path) ? ['rmcover', SVG_DEL, 'Remove Cover', 'danger'] : null),
          ['assign', SVG_EDIT_SM, 'Assign # (' + (folder.assignedNumber || '-') + ')', ''],
          ['pinopt', SVG_PIN, 'Pin Options', (folder.pinned || folder.pinnedNotif) ? 'active-opt' : ''],
          ['priv', SVG_SPACE, folder.isPrivate ? 'To Standard' : 'To Private', ''],
          ['fldlock', SVG_LOCK, folder.locked ? 'Locked Key' : 'Lock & Key', folder.locked ? 'active-opt' : ''],
          ['timer', SVG_TIMER, 'Exact Timer', folder.expiresAt ? 'active-opt' : ''],
          ['remind', SVG_BELL, 'Remind', folder.reminderAt ? 'active-opt' : ''],
          ['archive', SVG_ARCHIVE, folder.archived ? 'Unarchive' : 'Archive', folder.archived ? 'active-opt' : ''],
          ['hide', SVG_HIDE, folder.hidden ? 'Unhide' : 'Hide', folder.hidden ? 'active-opt' : ''],
          ['props', SVG_INFO, 'Properties', ''],
          ['delete', SVG_DEL, 'Trash', 'danger'], ['delete_perm', SVG_DEL, 'Delete Folder', 'danger'], ['delsec', SVG_DEL, 'Delete All', 'danger']
        ];
    var html = '<p class="dialog-copy">Created: ' + esc(formatDateTimeSec(folder.createdAt)) + '</p><div class="action-hub-grid">';
    for (var j = 0; j < opts.length; j++) if (opts[j]) html += '<button class="action-hub-btn ' + opts[j][3] + '" data-fa="' + opts[j][0] + '">' + opts[j][1] + '<span>' + opts[j][2] + '</span></button>';
    html += '</div>';
    showDialog({
      dialogId: 'folder-actions:' + id,
      reopen: function () { openFolderActions(id); },
      icon: '&#9635;', eyebrow: 'FOLDER ACTIONS', title: folder.name, body: html,
      actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
    var needLock = !!(folder.locked && !sessionUnlocked['folder_' + folder.id]);
    var btns = $$('[data-fa]');
    for (var b = 0; b < btns.length; b++) btns[b].onclick = function () {
      var act = this.getAttribute('data-fa');
      if (act === 'open') { closeDialog(); openFolderSafely(folder); return; }
      if (act === 'props') {
        var fPath = (folder.isPrivate ? 'Private' : 'Standard') + '/' + sectionOriginName(folder.originSection || 'folders') + '/' + folderPathName(folder.id);
        var fStats = computeFolderSizeStats(folder);
        openItemPropertiesDialog({
          id: folder.id, name: folder.name, type: folder.parentId ? 'Subfolder' : 'Folder',
          assignedNumber: folder.assignedNumber, space: folder.isPrivate ? 'Private' : 'Standard',
          location: folder.parentId ? folderPathName(folder.parentId) : 'Root',
          subSectionName: subSectionLabelOf(folder), pinnedLabel: pinnedPropLabel(folder), locked: !!folder.locked,
          size: fStats.bytes, details: fStats.items + ' item(s)',
          category: folder.category, tags: folder.tags, createdAt: folder.createdAt, updatedAt: folder.updatedAt, path: fPath
        });
        return;
      }
      if (act === 'fldlock') { openItemLockDialog(folder, 'folder', false); return; }
      if (needLock && (act === 'edit' || act === 'import' || act === 'delete' || act === 'cover' || act === 'rmcover' || act === 'priv')) {
        promptUnlock('folder_' + folder.id, 'Folder Locked', 'Verify PIN, Password, or Biometric to modify "' + folder.name + '".', true, function () {
          sessionUnlocked['folder_' + folder.id] = true; openFolderActions(id);
        });
        return;
      }
      if (act === 'import') { closeDialog(); attachToFolder(folder); return; }
      if (act === 'edit') { openFolderForm(folder); return; }
      if (act === 'subsec') { openSetSubsectionDialog(folder, folder.name, folder.originSection || currentSectionSubKey()); return; }
      if (act === 'cover') { pendingFolderDraft = null; pendingFolderId = folder.id; pendingAttachmentKind = 'cover'; closeDialog(); if (hasNative()) window.NativeNotes.chooseAttachment('cover'); return; }
      if (act === 'rmcover') { folder.cover = null; folder.updatedAt = now(); closeDialog(); persist('Folder cover removed.'); return; }
      if (act === 'assign') { openAssignCountDialog(folder, folder.name, 'folder'); return; }
      if (act === 'pinopt') { openPinOptionsDialog(folder, 'folder'); return; }
      if (act === 'timer') { openTimerDialog(folder, 'folder'); return; }
      if (act === 'remind') { openReminderDialog(folder, 'folder'); return; }
      if (act === 'delsec') { selectedKeys = {}; selectedKeys['folder:' + folder.id] = true; openContextualDeleteDialog(); return; }
      if (act === 'priv') { moveFolderPrivacy(folder, !folder.isPrivate); closeDialog(); persist('Folder space updated.'); return; }
      if (act === 'restore') { restoreItemCleanly(folder, 'folder'); closeDialog(); persist('Folder restored.'); return; }
      if (act === 'delete') { var wasFT = !!folder.trashedAt; trashItemCleanly(folder, 'folder', wasFT); closeDialog(); persist(wasFT ? 'Deleted permanently.' : 'Moved to Trash.'); return; }
      if (act === 'delete_perm') { trashItemCleanly(folder, 'folder', true); closeDialog(); persist('Folder deleted permanently.'); return; }
      var oldB = getItemBucket(folder, 'folder'), oldN = folder.assignedNumber;
      if (act === 'archive') folder.archived = !folder.archived;
      else if (act === 'hide') folder.hidden = !folder.hidden;
      var newB = getItemBucket(folder, 'folder');
      if (oldB !== newB) { shiftBucketAfterRemove(oldB, oldN); insertIntoBucketAt(folder, newB, nextFreeNumberInBucket(newB)); }
      folder.updatedAt = now(); closeDialog(); persist('Folder updated.');
    };
  }

  function openFileActions(fid, fileId) {
    var folder = currentFolder(fid); if (!folder || !folder.attachments) return;
    var file = null; for (var i = 0; i < folder.attachments.length; i++) if (folder.attachments[i].id === fileId) { file = folder.attachments[i]; break; }
    if (!file) return;
    var isTxtF = isTextBasedFile(file);
    var opts = [
      (isTxtF ? ['opennp', SVG_NOTE, 'In Notepad', ''] : null),
      ['open', SVG_FILE, isTxtF ? 'Other App' : 'Open File', ''],
      ['save', SVG_EXP, 'Save Device', ''],
      ['assign', SVG_EDIT_SM, 'Assign # (' + (file.assignedNumber || '-') + ')', ''],
      ['pinopt', SVG_PIN, 'Pin Options', (file.pinned || file.pinnedNotif) ? 'active-opt' : ''],
      ['remind', SVG_BELL, 'Remind', file.reminderAt ? 'active-opt' : ''],
      ['priv', SVG_SPACE, file.isPrivate ? 'To Standard' : 'To Private', ''],
      ['meta', SVG_CAT, 'Edit Info', ''],
      ['props', SVG_INFO, 'Properties', ''],
      ['delete', SVG_DEL, 'Remove File', 'danger'],
      ['share', SVG_SHARE, 'Share', '']
    ];
    var html = '<p class="dialog-copy">Added: ' + esc(formatDateTimeSec(file.addedAt)) + '</p><div class="action-hub-grid">';
    for (var j = 0; j < opts.length; j++) if (opts[j]) html += '<button class="action-hub-btn ' + opts[j][3] + '" data-fia="' + opts[j][0] + '">' + opts[j][1] + '<span>' + opts[j][2] + '</span></button>';
    html += '</div>';
    showDialog({
      dialogId: 'file-actions:' + fid + ':' + fileId,
      reopen: function () { openFileActions(fid, fileId); },
      icon: '&#8613;', eyebrow: 'FILE ACTIONS', title: file.name || 'File', body: html,
      actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
    var btns = $$('[data-fia]');
    for (var b = 0; b < btns.length; b++) btns[b].onclick = function () {
      var act = this.getAttribute('data-fia');
      if (act === 'opennp') { closeDialog(); openFileInNotepad({ kind: 'file', item: file, folder: folder }); return; }
      if (act === 'props') {
        openItemPropertiesDialog({
          id: file.id, name: file.name || 'File', type: 'Folder File', assignedNumber: file.assignedNumber,
          space: file.isPrivate ? 'Private' : 'Standard', location: folderPathName(folder.id),
          subSectionName: subSectionLabelOf(folder), pinnedLabel: pinnedPropLabel(file),
          size: Number(file.size || computeTextByteSize(file.name || '')),
          mimeType: file.mimeType, category: file.category, tags: file.tags,
          createdAt: file.addedAt, updatedAt: file.updatedAt || file.addedAt,
          path: file.path || ((file.isPrivate ? 'Private' : 'Standard') + '/' + folderPathName(folder.id) + '/' + (file.name || 'file'))
        });
        return;
      }
      if (act === 'open') { closeDialog(); openExternalWithExactName(file); return; }
      if (act === 'share') { closeDialog(); if (hasNative()) window.NativeNotes.shareAttachment(file.path, file.mimeType || 'application/octet-stream', file.name || 'file'); return; }
      if (act === 'save') { closeDialog(); if (hasNative() && window.NativeNotes.saveAttachmentToDevice) window.NativeNotes.saveAttachmentToDevice(file.path, file.name || 'file', file.mimeType || 'application/octet-stream'); return; }
      if (act === 'assign') { openAssignCountDialog(file, file.name || 'File', 'file', folder); return; }
      if (act === 'pinopt') { openPinOptionsDialog(file, 'file'); return; }
      if (act === 'remind') { openReminderDialog(file, 'file', folder); return; }
      if (act === 'meta') {
        showDialog({
          icon: '&#9998;', eyebrow: 'FILE DETAILS', title: 'Edit File Info',
          body: '<input class="dialog-input" id="renameFileInp" placeholder="File name" value="' + esc(file.name || '') + '">' +
                '<input class="dialog-input" id="fileDescInp" maxlength="120" placeholder="Short description (optional)" value="' + esc(file.description || '') + '">' +
                '<input class="dialog-input" id="fileCatInp" maxlength="32" placeholder="Category" value="' + esc(file.category || '') + '">' +
                '<input class="dialog-input" id="fileTagsInp" maxlength="80" placeholder="Tags (a, b)" value="' + esc(file.tags || '') + '">',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Save', primary: true, onClick: function () {
            var nn = $('#renameFileInp').value.trim(); if (!nn) { showToast('Enter a name.'); return; }
            file.name = nn; file.description = $('#fileDescInp').value.trim(); file.category = $('#fileCatInp').value.trim(); file.tags = $('#fileTagsInp').value.trim();
            folder.updatedAt = now(); closeDialog(); persist('File updated.');
          } }]
        });
        return;
      }
      if (act === 'priv') { file.isPrivate = !file.isPrivate; if (file.isPrivate) file.pinnedNotif = false; folder.updatedAt = now(); closeDialog(); persist('File space updated.'); return; }
      if (act === 'delete') {
        if (file.reminderAt && hasNative() && window.NativeNotes.cancelItemReminder) {
          file.reminderAt = null;
          window.NativeNotes.cancelItemReminder(reminderNativeId(file, 'file', folder));
        }
        var bkt = getItemBucket(file, 'file', folder), oldN = file.assignedNumber;
        folder.attachments = folder.attachments.filter(function (x) { return x.id !== file.id; });
        shiftBucketAfterRemove(bkt, oldN); folder.updatedAt = now(); closeDialog(); persist('File removed.');
      }
    };
  }

  function openStandaloneFileActions(sfileId) {
    var sf = null, sfs = state.files || [];
    for (var i = 0; i < sfs.length; i++) if (sfs[i].id === sfileId) { sf = sfs[i]; break; }
    if (!sf) return;
    var origSec = sf.originSection || 'files';
    var isTxtSf = isTextBasedFile(sf);
    var opts = [
      (isTxtSf ? ['opennp', SVG_NOTE, 'In Notepad', ''] : null),
      ['open', SVG_FILE, isTxtSf ? 'Other App' : 'Open File', ''],
      ['save', SVG_EXP, 'Save Device', ''],
      ['assign', SVG_EDIT_SM, 'Assign # (' + (sf.assignedNumber || '-') + ')', ''],
      ['pinopt', SVG_PIN, 'Pin Options', (sf.pinned || sf.pinnedNotif) ? 'active-opt' : ''],
      ['subsec', SVG_CAT, 'Subsection', ''],
      ['timer', SVG_TIMER, 'Exact Timer', sf.expiresAt ? 'active-opt' : ''],
      ['remind', SVG_BELL, 'Remind', sf.reminderAt ? 'active-opt' : ''],
      ['priv', SVG_SPACE, sf.isPrivate ? 'To Standard' : 'To Private', ''],
      ['meta', SVG_EDIT_SM, 'Edit Info', ''],
      ['origin', SVG_FOLDER, 'Open ' + sectionOriginName(origSec), ''],
      ['props', SVG_INFO, 'Properties', ''],
      ['delete', SVG_DEL, sf.trashedAt ? 'Delete Forever' : 'Trash', 'danger'],
      (!sf.trashedAt ? ['delete_perm', SVG_DEL, 'Delete File', 'danger'] : null),
      (sf.trashedAt ? ['restore', SVG_RESTORE, 'Restore', ''] : null),
      ['share', SVG_SHARE, 'Share', '']
    ];
    var html = '<p class="dialog-copy">Origin: <b>' + esc(sectionOriginName(origSec)) + '</b> · Added: ' + esc(formatDateTimeSec(sf.createdAt)) + '</p><div class="action-hub-grid">';
    for (var j = 0; j < opts.length; j++) if (opts[j]) html += '<button class="action-hub-btn ' + opts[j][3] + '" data-sfa="' + opts[j][0] + '">' + opts[j][1] + '<span>' + opts[j][2] + '</span></button>';
    html += '</div>';
    showDialog({
      dialogId: 'sfile-actions:' + sfileId,
      reopen: function () { openStandaloneFileActions(sfileId); },
      icon: '&#8613;', eyebrow: 'FILE ACTIONS', title: sf.name || 'File', body: html,
      actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
    var btns = $$('[data-sfa]');
    for (var b = 0; b < btns.length; b++) btns[b].onclick = function () {
      var act = this.getAttribute('data-sfa');
      if (act === 'opennp') { closeDialog(); openFileInNotepad({ kind: 'sfile', item: sf, folder: null }); return; }
      if (act === 'props') {
        openItemPropertiesDialog({
          id: sf.id, name: sf.name || 'File', type: 'File', assignedNumber: sf.assignedNumber,
          space: sf.isPrivate ? 'Private' : 'Standard', location: sectionOriginName(origSec),
          subSectionName: subSectionLabelOf(sf), pinnedLabel: pinnedPropLabel(sf),
          size: Number(sf.size || computeTextByteSize(sf.name || '')),
          mimeType: sf.mimeType, category: sf.category, tags: sf.tags,
          createdAt: sf.createdAt, updatedAt: sf.updatedAt,
          path: sf.path || ((sf.isPrivate ? 'Private' : 'Standard') + '/' + sectionOriginName(origSec) + '/' + (sf.name || 'file'))
        });
        return;
      }
      if (act === 'open') { closeDialog(); openExternalWithExactName(sf); return; }
      if (act === 'timer') { openTimerDialog(sf, 'sfile'); return; }
      if (act === 'remind') { openReminderDialog(sf, 'sfile'); return; }
      if (act === 'share') { closeDialog(); if (hasNative()) window.NativeNotes.shareAttachment(sf.path, sf.mimeType || 'application/octet-stream', sf.name || 'file'); return; }
      if (act === 'save') { closeDialog(); if (hasNative() && window.NativeNotes.saveAttachmentToDevice) window.NativeNotes.saveAttachmentToDevice(sf.path, sf.name || 'file', sf.mimeType || 'application/octet-stream'); return; }
      if (act === 'assign') { openAssignCountDialog(sf, sf.name || 'File', 'sfile'); return; }
      if (act === 'pinopt') { openPinOptionsDialog(sf, 'sfile'); return; }
      if (act === 'subsec') { openSetSubsectionDialog(sf, sf.name, sf.originSection || currentSectionSubKey()); return; }
      if (act === 'origin') {
        closeDialog(); folderId = null;
        if (origSec === 'articles' || origSec === 'pinned' || origSec === 'folders' || origSec === 'categories' || origSec === 'tags') view = origSec;
        else if (origSec === 'drafts' || origSec === 'hidden' || origSec === 'archived' || origSec === 'trash') { view = 'notes'; filter = origSec; }
        else view = 'notes';
        render(); return;
      }
      if (act === 'meta') {
        showDialog({
          icon: '&#9998;', eyebrow: 'FILE DETAILS', title: 'Edit File Info',
          body: '<input class="dialog-input" id="renameSfInp" placeholder="File name" value="' + esc(sf.name || '') + '">' +
                '<input class="dialog-input" id="sfDescInp" maxlength="120" placeholder="Short description (optional)" value="' + esc(sf.description || '') + '">' +
                '<input class="dialog-input" id="sfCatInp" maxlength="32" placeholder="Category" value="' + esc(sf.category || '') + '">' +
                '<input class="dialog-input" id="sfTagsInp" maxlength="80" placeholder="Tags (a, b)" value="' + esc(sf.tags || '') + '">',
          actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Save', primary: true, onClick: function () {
            var nn = $('#renameSfInp').value.trim(); if (!nn) { showToast('Enter a name.'); return; }
            sf.name = nn; sf.description = $('#sfDescInp').value.trim(); sf.category = $('#sfCatInp').value.trim(); sf.tags = $('#sfTagsInp').value.trim();
            sf.updatedAt = now(); closeDialog(); persist('File updated.');
          } }]
        });
        return;
      }
      if (act === 'priv') {
        var oSb = getItemBucket(sf, 'sfile'), oSn = sf.assignedNumber;
        sf.isPrivate = !sf.isPrivate; if (sf.isPrivate) sf.pinnedNotif = false;
        shiftBucketAfterRemove(oSb, oSn);
        var nSb = getItemBucket(sf, 'sfile');
        insertIntoBucketAt(sf, nSb, nextFreeNumberInBucket(nSb));
        sf.updatedAt = now(); closeDialog(); persist('File space updated.'); return;
      }
      if (act === 'restore') { restoreItemCleanly(sf, 'sfile'); closeDialog(); persist('File restored.'); return; }
      if (act === 'delete') {
        var wasT = !!sf.trashedAt;
        trashItemCleanly(sf, 'sfile', wasT); closeDialog(); persist(wasT ? 'Deleted permanently.' : 'Moved to Trash.');
      }
      if (act === 'delete_perm') {
        trashItemCleanly(sf, 'sfile', true); closeDialog(); persist('File deleted permanently.');
      }
    };
  }

  function openNoteAssetFileActions(noteId, assetId) {
    var nt = null; for (var i = 0; i < state.notes.length; i++) if (state.notes[i].id === noteId) { nt = state.notes[i]; break; }
    if (!nt) return;
    var asset = null;
    if (assetId && assetId.indexOf('cov_') === 0) asset = nt.featureImage;
    else {
      var assets = nt.assets || [];
      for (var a = 0; a < assets.length; a++) if (assets[a].id === assetId) { asset = assets[a]; break; }
    }
    if (!asset && nt.featureImage) asset = nt.featureImage;
    if (!asset || !asset.path) return;
    var opts = [
      ['open', SVG_FILE, 'Open File', ''],
      ['opennote', SVG_NOTE, 'Origin ' + (nt.kind === 'article' ? 'Article' : 'Note'), ''],
      ['save', SVG_EXP, 'Save Device', ''],
      ['props', SVG_INFO, 'Properties', ''],
      ['share', SVG_SHARE, 'Share', '']
    ];
    var html = '<p class="dialog-copy">Origin: <b>' + esc(noteOriginLabel(nt)) + '</b></p><div class="action-hub-grid">';
    for (var j = 0; j < opts.length; j++) html += '<button class="action-hub-btn ' + opts[j][3] + '" data-naa="' + opts[j][0] + '">' + opts[j][1] + '<span>' + opts[j][2] + '</span></button>';
    html += '</div>';
    showDialog({
      dialogId: 'nasset-actions:' + noteId + ':' + assetId,
      reopen: function () { openNoteAssetFileActions(noteId, assetId); },
      icon: '&#8613;', eyebrow: 'NOTE ATTACHMENT', title: asset.name || 'Attachment', body: html,
      actions: [{ label: 'Cancel', onClick: closeDialog }]
    });
    var btns = $$('[data-naa]');
    for (var b = 0; b < btns.length; b++) btns[b].onclick = function () {
      var act = this.getAttribute('data-naa');
      if (act === 'open') { closeDialog(); openExternalWithExactName(asset); return; }
      if (act === 'opennote') { closeDialog(); openEditor(nt); return; }
      if (act === 'props') {
        openItemPropertiesDialog({
          id: asset.id || nt.id, name: asset.name || 'Attachment', type: 'Note Attachment',
          assignedNumber: nt.assignedNumber, space: nt.isPrivate ? 'Private' : 'Standard',
          location: nt.title || 'Note', mimeType: asset.mimeType, pinnedLabel: pinnedPropLabel(nt),
          size: Number(asset.size || computeTextByteSize(asset.name || '')),
          createdAt: nt.createdAt, updatedAt: nt.updatedAt, path: asset.path
        });
        return;
      }
      if (act === 'save') { closeDialog(); if (hasNative() && window.NativeNotes.saveAttachmentToDevice) window.NativeNotes.saveAttachmentToDevice(asset.path, asset.name || 'file', asset.mimeType || 'application/octet-stream'); return; }
      if (act === 'share') { closeDialog(); if (hasNative()) window.NativeNotes.shareAttachment(asset.path, asset.mimeType || 'application/octet-stream', asset.name || 'file'); }
    };
  }

  function attachToFolder(folder) {
    var priv = isPrivateActive();
    if (!folder) {
      var candidates = [];
      for (var i = 0; i < state.folders.length; i++) if (!state.folders[i].trashedAt && !!state.folders[i].isPrivate === priv) candidates.push(state.folders[i]);
      if (!candidates.length) {
        var ts = now(), newF = { id: uid(), name: priv ? 'Private Files' : 'Files', description: 'Imported files', category: '', tags: '', createdAt: ts, updatedAt: ts, pinned: false, pinOrder: 999, hidden: false, archived: false, isPrivate: priv, trashedAt: null, expiresAt: null, expireAction: 'archive', attachments: [], assignedNumber: null };
        insertIntoBucketAt(newF, getItemBucket(newF, 'folder'), nextFreeNumberInBucket(getItemBucket(newF, 'folder')));
        state.folders.unshift(newF); persist(); folder = newF;
      } else if (candidates.length === 1) folder = candidates[0];
      else {
        var opts = ''; for (var c = 0; c < candidates.length; c++) opts += '<option value="' + esc(candidates[c].id) + '">#' + (candidates[c].assignedNumber || '-') + ' · ' + esc(candidates[c].name) + '</option>';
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

  function openSettingsBackupDialog() {
    refreshLockConfig();
    var hereCtx = captureExportSaveHereContext();
    var payload = {
      format: 'unique-select-notes-settings',
      version: 1,
      exportedAt: now(),
      prefs: clone(state.prefs || {}),
      themes: clone(state.themes || []),
      soundPacks: clone(state.soundPacks || []),
      locks: {
        appLock: !!lockConfig.appLock,
        lockMethod: lockConfig.lockMethod || 'pin',
        useBiometric: !!lockConfig.useBiometric,
        sectionLocks: clone(lockConfig.sectionLocks || {})
      }
    };
    showDialog({
      dialogId: 'settings-backup',
      reopen: openSettingsBackupDialog,
      icon: '&#9881;', eyebrow: 'SETTINGS BACKUP', title: 'Backup Settings (.json)',
      body: '<p class="dialog-copy">Saves your Theme, HEX Accent, Opacity, Language, Time Format, Scrollbar, Ambience &amp; Lock toggles cleanly without notes/files.<br>Save Here target: <b>' + esc(hereCtx.label) + '</b></p>' +
            '<input class="dialog-input" id="setBakName" value="notes-settings.json" placeholder="File name (.json)">',
      actions: [
        { label: 'Cancel', onClick: closeDialog },
        { label: 'Share', onClick: function () { pendingExportHereTarget = null; runSetBak('share'); } },
        { label: 'Save Here (' + hereCtx.shortLabel + ')', onClick: function () { pendingExportHereTarget = clone(hereCtx); runSetBak('save_here'); } },
        { label: 'Save to Device', primary: true, onClick: function () { pendingExportHereTarget = null; runSetBak('save'); } }
      ]
    });
    function runSetBak(mode) {
      var fn = ($('#setBakName').value || '').trim() || 'notes-settings.json';
      if (!/\.json$/i.test(fn)) fn += '.json';
      closeDialog();
      if (hasNative() && window.NativeNotes.exportRawFile) {
        window.NativeNotes.exportRawFile(JSON.stringify(payload, null, 2), fn, 'application/json', mode);
      } else { pendingExportHereTarget = null; showToast('Native settings export unavailable.'); }
    }
  }

  function handleMore(action) {
    if (action === 'locks') openSecuritySettings();
    else if (action === 'theme') openThemeSettings();
    else if (action === 'stealth') openStealthSettings();
    else if (action === 'ambience') openAmbienceDialog();
    else if (action === 'notif') openNotificationSettings();
    else if (action === 'faq') openFaqDialog();
    else if (action === 'about') openAboutSupport();
    else if (action === 'license') openLicenseDialog();
    else if (action === 'backup') {
      showDialog({
        dialogId: 'backup-hub',
        reopen: function () { handleMore('backup'); },
        icon: '&#8681;', eyebrow: 'BACKUP & EXPORT', title: t('backupExp'),
        body: '<div class="backup-section-block">' +
                '<div class="split-org-head"><span>SETTINGS BACKUP &amp; RESTORE</span><span>PREFERENCES + LOCKS</span></div>' +
                '<p class="dialog-copy" style="margin-bottom:6px">Save or restore theme, preferences, typography &amp; lock toggles (<code>.json</code>).</p>' +
                '<div class="action-hub-grid" style="margin-bottom:0">' +
                  '<button class="action-hub-btn" id="btnSettingsBackup">' + SVG_EXP + '<span>Backup Settings</span></button>' +
                  '<button class="action-hub-btn" id="btnSettingsRestore">' + SVG_RESTORE + '<span>Restore Settings</span></button>' +
                '</div>' +
              '</div>' +
              '<div class="backup-section-block">' +
                '<div class="split-org-head"><span>WORKSPACE BACKUP &amp; RESTORE</span><span>ZIP / 7Z / JSON</span></div>' +
                '<p class="dialog-copy" style="margin-bottom:6px">Export all notes, articles, folders &amp; files as ZIP / 7z, or restore from JSON / ZIP.</p>' +
                '<input class="dialog-input" id="restorePw" type="password" placeholder="Archive password (for encrypted ZIP)" autocomplete="off">' +
                '<div class="action-hub-grid" style="margin-bottom:0"><button class="action-hub-btn" id="btnFullExport">' + SVG_EXP + '<span>Export ZIP / 7z</span></button><button class="action-hub-btn" id="btnRestoreFile">' + SVG_RESTORE + '<span>Restore File</span></button></div>' +
              '</div>' +
              '<div class="backup-section-block">' +
                '<div class="split-org-head"><span>ASSIGNED COUNTS BACKUP</span><span>NUMERICAL INDEX (.TXT)</span></div>' +
                '<p class="dialog-copy" style="margin-bottom:6px">Export every item&#39;s assigned <code>#</code> number &amp; title across the workspace.</p>' +
                '<div class="action-hub-grid" style="margin-bottom:0"><button class="action-hub-btn full-span" id="btnAllTxtExport">' + SVG_FILE + '<span>All Assigned Counts &amp; Titles (.txt)</span></button></div>' +
              '</div>',
        actions: [{ label: 'Cancel', onClick: closeDialog }]
      });
      $('#btnSettingsBackup').onclick = openSettingsBackupDialog;
      $('#btnSettingsRestore').onclick = function () { closeDialog(); if (hasNative()) window.NativeNotes.chooseBackup(''); };
      $('#btnFullExport').onclick = function () { openExportArchiveDialog(false, 'all'); };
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
      if ((pendingAttachmentKind === 'th-bg-image' || pendingAttachmentKind === 'th-bg-gif' || pendingAttachmentKind === 'th-bg-video') && items[0]) {
        if (!pendingThemeMediaTarget) pendingThemeMediaTarget = {};
        var tmObj = { path: items[0].path, name: items[0].name, mimeType: items[0].mimeType };
        if (pendingAttachmentKind === 'th-bg-image') { pendingThemeMediaTarget.image = tmObj; pendingThemeMediaTarget.gif = null; pendingThemeMediaTarget.video = null; }
        else if (pendingAttachmentKind === 'th-bg-gif') { pendingThemeMediaTarget.gif = tmObj; pendingThemeMediaTarget.image = null; pendingThemeMediaTarget.video = null; }
        else { pendingThemeMediaTarget.video = tmObj; pendingThemeMediaTarget.image = null; pendingThemeMediaTarget.gif = null; }
        showToast('Theme background media selected.');
        if (pendingThemeEditId) {
          for (var thi = 0; thi < (state.themes || []).length; thi++) if (state.themes[thi].id === pendingThemeEditId) { openThemePackEditorDialog(state.themes[thi]); return; }
        }
        openThemeStudioDialog();
        return;
      }
      if (pendingAttachmentKind === 'theme-audio' && items[0]) {
        var audObj = { path: items[0].path, name: items[0].name || 'Custom Sound', mimeType: items[0].mimeType || 'audio/*' };
        var targetPack = null;
        if (pendingSoundAttachPackId) {
          for (var spi = 0; spi < (state.soundPacks || []).length; spi++) {
            if (state.soundPacks[spi].id === pendingSoundAttachPackId) { targetPack = state.soundPacks[spi]; break; }
          }
        }
        if (targetPack) {
          targetPack.map = targetPack.map || {};
          if (pendingSoundEventKey) targetPack.map[pendingSoundEventKey] = clone(audObj);
          if (state.prefs.activeSoundPackId === targetPack.id) {
            state.prefs.sounds = state.prefs.sounds || { enabled: true, preset: 'crystal', volume: 70, map: {} };
            state.prefs.sounds.map = state.prefs.sounds.map || {};
            if (pendingSoundEventKey) state.prefs.sounds.map[pendingSoundEventKey] = clone(audObj);
            playUiSound(pendingSoundEventKey);
          }
          pendingSoundAttachPackId = '';
          openSoundPackEditorDialog(targetPack); showToast('Sound pack event audio updated.');
        } else {
          state.prefs.sounds = state.prefs.sounds || { enabled: true, preset: 'crystal', volume: 70, map: {} };
          state.prefs.sounds.map = state.prefs.sounds.map || {};
          if (pendingSoundEventKey) {
            state.prefs.sounds.map[pendingSoundEventKey] = audObj;
            playUiSound(pendingSoundEventKey);
          }
          openThemeSoundsDialog(); showToast('Custom UI sound attached.');
        }
        return;
      }
      if ((pendingAttachmentKind === 'theme-json' || pendingAttachmentKind === 'combined-json' || pendingAttachmentKind === 'sound-json') && items[0]) {
        var impMode = pendingAttachmentKind === 'sound-json' ? 'sounds' : (pendingAttachmentKind === 'combined-json' ? 'combined' : 'visual');
        var isSoundImport = impMode === 'sounds';
        if (audioMimeOrExt(items[0])) {
          var directPack = upsertSoundPackFromSource(items[0].name || 'Audio Sound', 'Imported', '', null, {
            enabled: true, preset: 'crystal', volume: 70,
            defaultAudio: { path: items[0].path, name: items[0].name || 'Audio', mimeType: items[0].mimeType || 'audio/*' },
            bgAudio: { path: items[0].path, name: items[0].name || 'Audio', mimeType: items[0].mimeType || 'audio/*' },
            map: { tap: { path: items[0].path, name: items[0].name || 'Audio', mimeType: items[0].mimeType || 'audio/*' } }
          }, 'audio-import');
          applySoundPackObj(directPack, false);
          closeDialog(); openThemeSoundsDialog(); return;
        }
        if (hasNative() && window.NativeNotes.readThemePackage) {
          var tp = JSON.parse(window.NativeNotes.readThemePackage(items[0].path) || '{}');
          if (tp.ok && ingestImportedThemeJson(tp.text || '', { mode: impMode, soundsOnly: isSoundImport })) {
            closeDialog();
            if (impMode === 'sounds') openThemeSoundsDialog();
            else if (impMode === 'combined') openCombinedStudioDialog();
            else openThemeStudioDialog();
            return;
          }
        } else if (hasNative() && window.NativeNotes.readAttachmentText) {
          var tr = JSON.parse(window.NativeNotes.readAttachmentText(items[0].path) || '{}');
          if (tr.ok && ingestImportedThemeJson(tr.text || '', { mode: impMode, soundsOnly: isSoundImport })) {
            closeDialog();
            if (impMode === 'sounds') openThemeSoundsDialog();
            else if (impMode === 'combined') openCombinedStudioDialog();
            else openThemeStudioDialog();
            return;
          }
        }
        showToast('Could not import package.');
        return;
      }
      if (pendingAttachmentKind === 'plugin-html' && items[0]) {
        if (!hasNative() || !window.NativeNotes.installHtmlPluginPackage) { showToast('Native plugin installer unavailable.'); return; }
        var pRes = JSON.parse(window.NativeNotes.installHtmlPluginPackage(items[0].path, items[0].name || 'HTML5 Plugin') || '{}');
        if (!pRes.ok || !pRes.entryUrl) { showToast(pRes.error || 'Could not install HTML5 plugin.'); return; }
        state.plugins = state.plugins || [];
        var plgObj = {
          id: pRes.id || ('plg_' + uid()), name: pRes.name || items[0].name || 'HTML5 Game',
          entryPath: pRes.entryPath || items[0].path, entryUrl: pRes.entryUrl,
          category: getSecTaxFilter('plugins_mgr').cat || 'HTML5',
          tags: getSecTaxFilter('plugins_mgr').tag || 'game, plugin',
          subSectionId: activeRealSubId('plugins_mgr'), assignedNumber: null,
          createdAt: now(), updatedAt: now()
        };
        state.plugins.unshift(plgObj);
        ensureAssetNumbers(state.plugins);
        var fromPlugMgr = !!(currentDialogSpec && currentDialogSpec.dialogId === 'mgr-plugins');
        persist('Installed plugin "' + plgObj.name + '".');
        if (fromPlugMgr) openTopPanelAssetManager('plugins'); else openQuickPluginsDialog();
        return;
      }
      if ((pendingAttachmentKind === 'trackball-img' || pendingAttachmentKind === 'cursor-img') && items[0]) {
        var isCurImg = (pendingAttachmentKind === 'cursor-img');
        var lstK = isCurImg ? 'cursors' : 'trackballs', sKeyM = isCurImg ? 'cursor_mgr' : 'trackball_mgr';
        state[lstK] = state[lstK] || [];
        var customObj = {
          id: (isCurImg ? 'cur_' : 'tb_') + uid(),
          name: (items[0].name || (isCurImg ? 'Custom Cursor' : 'Custom Trackball')).replace(/\.[a-z0-9]+$/i, ''),
          path: items[0].path, mimeType: items[0].mimeType || 'image/png',
          category: getSecTaxFilter(sKeyM).cat || 'Custom',
          tags: getSecTaxFilter(sKeyM).tag || '',
          subSectionId: activeRealSubId(sKeyM), assignedNumber: null,
          createdAt: now(), updatedAt: now()
        };
        state[lstK].unshift(customObj);
        ensureAssetNumbers(state[lstK]);
        if (isCurImg) state.prefs.activeCursorId = customObj.id;
        else state.prefs.activeTrackballId = customObj.id;
        syncTrackballUi();
        persist((isCurImg ? 'Cursor "' : 'Trackball "') + customObj.name + '" applied.');
        openTopPanelAssetManager(lstK);
        return;
      }
      if (pendingAttachmentKind === 'custom-app-icon' && items[0]) {
        if (pendingStealthDraft) {
          pendingStealthDraft.customIconPath = items[0].path;
          showToast('Icon staged. Tap Apply & Save to confirm.');
          openStealthSettings(pendingStealthDraft);
        } else if (hasNative() && window.NativeNotes.setCustomAppIcon) {
          window.NativeNotes.setCustomAppIcon(items[0].path);
          applyStaticTranslations();
          showToast('Imported custom app icon from storage.');
          openStealthSettings();
        }
        return;
      }
      if (pendingAttachmentKind === 'shortcut-icon' && items[0]) {
        if (hasNative() && window.NativeNotes.pinCustomShortcut) {
          var pr = JSON.parse(window.NativeNotes.pinCustomShortcut(pendingShortcutLabel || 'Notes', items[0].path) || '{}');
          showToast(pr.ok ? 'Custom Home shortcut requested.' : (pr.error || 'Could not pin shortcut.'));
        }
        return;
      }
      if ((pendingAttachmentKind === 'bg-image' || pendingAttachmentKind === 'bg-gif' || pendingAttachmentKind === 'bg-video' || pendingAttachmentKind === 'bg-audio') && items[0]) {
        var useNoteAmb = (pendingAmbienceTarget === 'note' && !!editorNote);
        var tgtAmb = useNoteAmb ? (editorNote.ambience || defaultAmbienceObj()) : (state.prefs.ambience || defaultAmbienceObj());
        tgtAmb.enabled = true;
        if (useNoteAmb) tgtAmb.mode = 'custom';
        var aObj = { path: items[0].path, name: items[0].name, mimeType: items[0].mimeType };
        if (pendingAttachmentKind === 'bg-image') { tgtAmb.image = aObj; tgtAmb.gif = null; tgtAmb.video = null; }
        else if (pendingAttachmentKind === 'bg-gif') { tgtAmb.gif = aObj; tgtAmb.image = null; tgtAmb.video = null; }
        else if (pendingAttachmentKind === 'bg-video') { tgtAmb.video = aObj; tgtAmb.image = null; tgtAmb.gif = null; }
        else { tgtAmb.audio = aObj; tgtAmb.audioPlaying = true; }
        if (useNoteAmb) { editorNote.ambience = tgtAmb; syncAmbienceDom(); showToast('Note background selected.'); openAmbienceDialog(editorNote); }
        else { state.prefs.ambience = tgtAmb; persist('Background media selected.'); openAmbienceDialog(); }
        return;
      }
      if (pendingAttachmentKind === 'bulk-cover' && items[0]) {
        if (!pendingBulkEditDraft) pendingBulkEditDraft = { nameMode: 'keep', nameVal: '', descMode: 'keep', descVal: '', catMode: 'keep', catVal: '', tagMode: 'keep', tagVal: '', coverAction: 'set', coverImg: null, kindMode: 'keep', pinMode: 'keep', spaceMode: 'keep' };
        pendingBulkEditDraft.coverAction = 'set';
        pendingBulkEditDraft.coverImg = { id: uid(), kind: 'image', path: items[0].path, name: items[0].name, mimeType: items[0].mimeType };
        openBulkEditSelectedDialog(pendingBulkEditDraft);
        return;
      }
      if (pendingAttachmentKind === 'cover' && pendingFolderId) {
        if (pendingFolderId === '__draft__' && pendingFolderDraft && items[0]) {
          pendingFolderDraft.cover = { id: uid(), kind: 'image', path: items[0].path, name: items[0].name, mimeType: items[0].mimeType };
          openFolderForm(null, { pinned: !!pendingFolderDraft.pinned }, pendingFolderDraft);
          return;
        }
        var f = currentFolder(pendingFolderId);
        if (f && items[0]) { f.cover = { id: uid(), kind: 'image', path: items[0].path, name: items[0].name, mimeType: items[0].mimeType }; f.updatedAt = now(); persist('Folder cover updated.'); }
        return;
      }
      if (pendingAttachmentKind === 'feature' && editorNote && items[0]) {
        editorNote.featureImage = { id: uid(), kind: 'image', path: items[0].path, name: items[0].name, mimeType: items[0].mimeType };
        editorNote.featureAuto = false; editorNote.noAutoCover = false;
        syncEditorFeatureBar(); showToast('Custom Cover added.'); return;
      }
      if (pendingAttachmentKind === 'folder-file' && pendingFolderId) {
        var tf = currentFolder(pendingFolderId);
        if (tf) {
          tf.attachments = tf.attachments || [];
          var ts = now(), privFlag = isPrivateActive() || !!tf.isPrivate;
          for (var i = 0; i < items.length; i++) {
            var nfObj = { id: uid(), kind: 'file', path: items[i].path, name: items[i].name, mimeType: items[i].mimeType, description: '', isPrivate: privFlag, addedAt: ts, assignedNumber: null, category: '', tags: '' };
            var bkt = getItemBucket(nfObj, 'file', tf);
            insertIntoBucketAt(nfObj, bkt, nextFreeNumberInBucket(bkt));
            tf.attachments.unshift(nfObj);
          }
          tf.updatedAt = ts; persist(items.length + ' file(s) imported.');
        }
        return;
      }
      if ((pendingAttachmentKind === 'mt-image' || pendingAttachmentKind === 'mt-video' || pendingAttachmentKind === 'mt-audio') && items[0]) {
        var mtKind = pendingAttachmentKind === 'mt-image' ? 'image' : (pendingAttachmentKind === 'mt-video' ? 'video' : 'audio');
        miniTheatreContent = { kind: mtKind, title: items[0].name || mtKind.toUpperCase(), text: '', path: items[0].path, mimeType: items[0].mimeType || (mtKind + '/*') };
        miniTheatreOpen = true; miniTheatreMinimized = false;
        syncMiniTheatreUi();
        showToast('Loaded "' + miniTheatreContent.title + '" into Mini Theatre.');
        return;
      }
      if (pendingAttachmentKind === 'mt-library-file') {
        var mSecKey = mtActiveSecKey(), mSubId = activeRealSubId(mSecKey);
        for (var mi = 0; mi < items.length; mi++) {
          var mItem = {
            id: 'mt_' + uid(), kind: 'file', title: items[mi].name || 'Imported File', name: items[mi].name || 'Imported File',
            content: '', path: items[mi].path, mimeType: items[mi].mimeType || 'application/octet-stream',
            category: '', tags: '', subSectionId: mSubId || null, pinned: false, assignedNumber: mtNextNum(), createdAt: now(), updatedAt: now()
          };
          mtEnsureItems().unshift(mItem);
        }
        miniTheatreOpen = true; miniTheatreFullscreen = true;
        writeWorkspace(); syncMiniTheatreUi();
        showToast(items.length + ' file(s) imported into Mini Theatre.');
        return;
      }
      if (pendingAttachmentKind === 'fm-import' && fmCurrentPath) {
        var fmImpOk = 0;
        if (hasNative() && window.NativeNotes.importAttachmentIntoDeviceDir) {
          for (var fmi = 0; fmi < items.length; fmi++) {
            try {
              var imRes = JSON.parse(window.NativeNotes.importAttachmentIntoDeviceDir(fmCurrentPath, items[fmi].path, items[fmi].name || 'imported') || '{}');
              if (imRes.ok) fmImpOk++;
            } catch (e) { }
          }
        }
        render();
        showToast(fmImpOk ? ('Imported ' + fmImpOk + ' file(s) into Files +.') : 'Could not import into current folder.');
        return;
      }
      if (pendingAttachmentKind === 'standalone-file') {
        var stTs = now(), stPriv = isPrivateActive(), oSec = pendingOriginSection || currentSectionSubKey(), oSub = pendingSubSectionId || null;
        state.files = state.files || [];
        for (var sfIdx = 0; sfIdx < items.length; sfIdx++) {
          var sfObj = {
            id: uid(), kind: 'file', path: items[sfIdx].path, name: items[sfIdx].name || 'Imported File', mimeType: items[sfIdx].mimeType || 'application/octet-stream',
            description: '', category: (view === 'categories' && activeCatFilter) ? activeCatFilter : '', tags: (view === 'tags' && activeTagFilter) ? activeTagFilter : '',
            originSection: oSec, subSectionId: oSub, createdAt: stTs, updatedAt: stTs,
            pinned: (oSec === 'pinned'), pinnedNotif: false, notifSticky: true, pinOrder: (oSec === 'pinned' ? nextPinOrder() : 999),
            archived: (filter === 'archived'), hidden: (filter === 'hidden'), isPrivate: stPriv, trashedAt: null, assignedNumber: null
          };
          var sbk = getItemBucket(sfObj, 'sfile');
          insertIntoBucketAt(sfObj, sbk, nextFreeNumberInBucket(sbk));
          state.files.unshift(sfObj);
        }
        persist(items.length + ' file(s) imported into ' + sectionOriginName(oSec) + '.');
        return;
      }
      if (editorNote) {
        editorNote.assets = editorNote.assets || [];
        var defW = String(state.prefs.defaultMediaWidth || 50), defH = String(state.prefs.defaultMediaHeight || 0);
        var ed = $('#noteContent'); ed.focus();
        for (var j = 0; j < items.length; j++) {
          var it = items[j], mime = (it.mimeType || '').toLowerCase();
          var kind = (it.kind === 'image' || it.kind === 'feature' || mime.indexOf('image/') === 0) ? 'image'
                   : ((it.kind === 'video' || mime.indexOf('video/') === 0) ? 'video' : 'file');
          var asset = { id: uid(), kind: kind, path: it.path, name: it.name, mimeType: it.mimeType };
          editorNote.assets.push(asset);
          var html;
          if (kind === 'image') {
            html = '<p><img data-asset-id="' + asset.id + '" data-align="center" data-width="' + defW + '" data-height="' + defH + '" style="width:' + defW + '%;height:' + (defH > 0 ? (defH + 'px') : 'auto') + '" src="' + esc(attachmentUrl(asset)) + '" alt=""></p><p><br></p>';
          } else if (kind === 'video') {
            html = '<div class="media-vid-wrap" contenteditable="false" data-align="center" style="width:' + defW + '%">' +
                   '<video controls playsinline data-asset-id="' + asset.id + '" data-align="center" data-width="' + defW + '" data-height="' + defH + '" style="width:100%;height:' + (defH > 0 ? (defH + 'px') : 'auto') + '" src="' + esc(attachmentUrl(asset)) + '"></video>' +
                   '<button type="button" class="media-cfg-pill" data-vid-cfg="' + asset.id + '">Resize / Position</button></div><p><br></p>';
          } else {
            html = '<p><a data-asset-id="' + asset.id + '">' + esc(asset.name) + '</a></p><p><br></p>';
          }
          document.execCommand('insertHTML', false, html);
        }
        syncEditorFeatureBar();
        updateEditorCount();
      }
    } catch (e) { showToast('Could not attach media.'); }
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
      if (data && data.format === 'unique-select-notes-settings' && data.prefs) {
        for (var pk in data.prefs) if (data.prefs.hasOwnProperty(pk)) state.prefs[pk] = data.prefs[pk];
        if (Array.isArray(data.themes)) state.themes = data.themes;
        if (Array.isArray(data.soundPacks)) state.soundPacks = data.soundPacks;
        if (data.locks && hasNative() && window.NativeNotes.applySettingsLocks) {
          window.NativeNotes.applySettingsLocks(JSON.stringify(data.locks));
          refreshLockConfig();
        }
        applyTheme(true);
        syncFullscreenMode();
        syncAmbienceDom();
        persist('Settings restored cleanly.');
        return;
      }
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
      var importedSFiles = (data.state && data.state.files) ? data.state.files : [];
      var importedSubs = (data.state && data.state.subsections) ? data.state.subsections : [];
      state.files = state.files || [];
      for (var sf = 0; sf < importedSFiles.length; sf++) {
        var sfl = importedSFiles[sf], sDup = false;
        for (var x = 0; x < state.files.length; x++) if (state.files[x].id === sfl.id) { sDup = true; break; }
        if (!sDup) { sfl.id = sfl.id || uid(); state.files.unshift(sfl); }
      }
      state.subsections = state.subsections || [];
      for (var sb = 0; sb < importedSubs.length; sb++) {
        var sbi = importedSubs[sb], subDup = false;
        for (var y = 0; y < state.subsections.length; y++) if (state.subsections[y].id === sbi.id) { subDup = true; break; }
        if (!subDup) state.subsections.push(sbi);
      }
      persist('Restored ' + added + ' note(s), ' + importedFolders.length + ' folder(s) & ' + importedSFiles.length + ' file(s).');
    } catch (e) { showToast('Invalid backup file.'); }
  };

  window.onNativeFolderTree = function (raw) {
    try {
      var res = JSON.parse(raw || '{}');
      if (!res.ok || !res.root) { showToast(res.error || 'Could not import folder.'); return; }
      var priv = isPrivateActive(), oSec = pendingOriginSection || currentSectionSubKey(), oSub = pendingSubSectionId || null, ts = now();
      var totalFiles = 0, totalFolders = 0;
      function ingestNode(node, parentFid, depth) {
        if (!node || depth > 8) return;
        var fObj = {
          id: uid(), name: node.name || 'Imported Folder', description: 'Imported folder',
          category: '', tags: '', parentId: parentFid || null,
          originSection: oSec, subSectionId: parentFid ? null : oSub,
          createdAt: ts, updatedAt: ts, pinned: false, pinnedNotif: false, notifSticky: true, pinOrder: 999,
          hidden: false, archived: false, locked: false, isPrivate: priv, trashedAt: null,
          expiresAt: null, expireAction: 'archive', attachments: [], assignedNumber: null
        };
        var fb = getItemBucket(fObj, 'folder');
        insertIntoBucketAt(fObj, fb, nextFreeNumberInBucket(fb));
        var files = node.files || [];
        for (var i = 0; i < files.length; i++) {
          var fl = files[i];
          var aObj = {
            id: uid(), kind: 'file', path: fl.path, name: fl.name || 'File', mimeType: fl.mimeType || 'application/octet-stream',
            description: '', category: '', tags: '', isPrivate: priv, addedAt: ts, assignedNumber: null
          };
          var ab = getItemBucket(aObj, 'file', fObj);
          insertIntoBucketAt(aObj, ab, nextFreeNumberInBucket(ab));
          fObj.attachments.push(aObj);
          totalFiles++;
        }
        state.folders.unshift(fObj);
        totalFolders++;
        var kids = node.folders || [];
        for (var j = 0; j < kids.length; j++) ingestNode(kids[j], fObj.id, depth + 1);
      }
      ingestNode(res.root, pendingFolderId || folderId || null, 0);
      persist('Imported ' + totalFolders + ' folder(s) & ' + totalFiles + ' file(s).');
    } catch (e) { showToast('Folder import error.'); }
  };

  window.onNativeSharedImport = function (raw) {
    try {
      var res = JSON.parse(raw || '{}');
      if (!res.ok) { showToast(res.error || 'Could not receive shared items.'); return; }
      var files = res.files || [], txt = res.text || '', subj = res.subject || '', ts = now();
      if (files.length) {
        state.files = state.files || [];
        for (var i = 0; i < files.length; i++) {
          var sf = {
            id: uid(), kind: 'file', path: files[i].path, name: files[i].name || 'Shared File', mimeType: files[i].mimeType || 'application/octet-stream',
            description: subj ? ('Shared: ' + subj.slice(0, 80)) : 'Imported via Share',
            category: '', tags: '', originSection: 'shared', subSectionId: null,
            createdAt: ts, updatedAt: ts, pinned: false, pinnedNotif: false, notifSticky: true, pinOrder: 999,
            archived: false, hidden: false, isPrivate: isPrivateActive(), trashedAt: null, assignedNumber: null
          };
          var sb = getItemBucket(sf, 'sfile');
          insertIntoBucketAt(sf, sb, nextFreeNumberInBucket(sb));
          state.files.unshift(sf);
        }
        view = 'files'; folderId = null;
        persist('Imported ' + files.length + ' shared file(s) into Files.');
      } else if (txt) {
        openEditor(null, 'note');
        if (subj) $('#noteTitle').value = subj;
        $('#noteContent').textContent = txt;
        updateEditorCount();
      }
    } catch (e) { showToast('Could not process shared import.'); }
  };

  window.receiveSharedText = function (text) { openEditor(null, 'note'); $('#noteContent').textContent = text; updateEditorCount(); };

  function htmlToShareText(html) {
    if (!html) return '';
    var norm = String(html)
      .replace(/<br\s*\/?>/gi, '\n')
      .replace(/<\/(p|div|li|h1|h2|h3|h4|h5|h6|blockquote|tr)>/gi, '\n');
    var holder = document.createElement('div');
    holder.innerHTML = sanitizeHtml(norm);
    return (holder.innerText || holder.textContent || '').replace(/\n{3,}/g, '\n\n').trim();
  }

  function shareNoteObject(title, desc, html, noteObj) {
    if (!hasNative()) { showToast('Share unavailable.'); return; }
    var images = [], seen = {};
    function pushImg(path) { if (path && !seen[path]) { seen[path] = true; images.push(path); } }
    if (noteObj) {
      if (noteObj.featureImage && noteObj.featureImage.path && !noteObj.noAutoCover) pushImg(noteObj.featureImage.path);
      var assets = noteObj.assets || [];
      for (var i = 0; i < assets.length; i++) if (assets[i].kind === 'image' && assets[i].path) pushImg(assets[i].path);
    }
    var payload = {
      title: title || '',
      description: desc || '',
      contentText: htmlToShareText(html || ''),
      images: images
    };
    if (window.NativeNotes.shareNoteRich) {
      window.NativeNotes.shareNoteRich(JSON.stringify(payload));
      showToast(images.length ? 'Sharing text & image(s) (copied to clipboard).' : 'Sharing note (copied to clipboard).');
    } else if (window.NativeNotes.shareNote) {
      window.NativeNotes.shareNote(title || 'Notes', html || '');
    }
  }

  window.handleBackFromAndroid = function () {
    if ($('#calcDisguiseScreen') && !$('#calcDisguiseScreen').classList.contains('hidden')) return false;
    if (!$('#lockScrim').classList.contains('hidden')) return lockCancelable ? (closeLockScreen(), true) : true;
    if (radialOpen) { radialOpen = false; syncTrackballUi(); return true; }
    if ($('#pluginViewerScrim') && !$('#pluginViewerScrim').classList.contains('hidden')) {
      if (!$('#dialogScrim').classList.contains('hidden')) {
        if (modalStack.length > 0) goDialogBack(); else closeDialog();
        return true;
      }
      closeHtml5PluginViewer(); return true;
    }
    if (!$('#editorScrim').classList.contains('hidden')) {
      if (miniTheatreFullscreen) { miniTheatreFullscreen = false; syncMiniTheatreUi(); return true; }
      if (!$('#dialogScrim').classList.contains('hidden')) {
        if (modalStack.length > 0) goDialogBack(); else closeDialog();
        return true;
      }
      if (editorPadLocked) { showToast('Notepad is locked. Tap Unlock to exit.'); return true; }
      if (homeDrawerOpen) { homeDrawerOpen = false; syncHomeDrawerState(); return true; }
      if (editorToolsOpen) { editorToolsOpen = false; syncEditorToolsDrawer(); return true; }
      handleEditorCancelClick(); return true;
    }
    if (document.body.classList.contains('searching')) { exitSearchMode(); return true; }
    if (!$('#dialogScrim').classList.contains('hidden')) {
      if (modalStack.length > 0) goDialogBack(); else closeDialog();
      return true;
    }
    if (topDrawerOpen) { topDrawerOpen = false; syncTopDrawerState(); return true; }
    if (homeDrawerOpen) { homeDrawerOpen = false; syncHomeDrawerState(); return true; }
    if (selectMode) { clearSelection(); render(); return true; }
    if (view === 'filemanager') {
      var vr = fmActiveVolumeRoot();
      if (fmCurrentPath && vr && fmCurrentPath.length > vr.length) {
        var idx = fmCurrentPath.lastIndexOf('/');
        if (idx > 0) { fmCurrentPath = fmCurrentPath.slice(0, idx); render(); return true; }
      }
      fmMode = 'off'; view = 'files'; render(); return true;
    }
    if (folderId) { folderId = null; view = 'folders'; render(); return true; }
    if (view !== 'notes') { view = 'notes'; render(); return true; }
    return false;
  };

  function enterSearchMode() {
    if (!leaveSubScreensForHome(true)) return;
    document.body.classList.add('searching');
    $('#searchDoneBtn').classList.remove('hidden');
    updateSearchScopeOptionCounts();
    syncVisualViewportHeight();
    setTimeout(syncVisualViewportHeight, 120);
    setTimeout(syncVisualViewportHeight, 300);
    setTimeout(syncVisualViewportHeight, 500);
  }
  function exitSearchMode() {
    document.body.classList.remove('searching');
    $('#searchDoneBtn').classList.add('hidden');
    $('#searchInput').blur();
    syncVisualViewportHeight();
  }

  function goDialogBack() {
    if (!modalStack.length) { closeDialog(); return; }
    var prevReopen = modalStack.pop();
    currentDialogSpec = null;
    if (prevReopen) {
      isReopeningDialog = true;
      try { prevReopen(); } finally { isReopeningDialog = false; }
    } else {
      closeDialog();
    }
  }

  function normalizeOddGridLastItems(rootEl) {
    if (!rootEl || !rootEl.querySelectorAll) return;
    var grids = rootEl.querySelectorAll('.action-hub-grid, .action-list, .stealth-mode-row');
    for (var g = 0; g < grids.length; g++) {
      var children = grids[g].children, rowItems = [];
      for (var c = 0; c < children.length; c++) {
        var ch = children[c];
        if (!ch || ch.nodeType !== 1 || (ch.classList && ch.classList.contains('hidden'))) continue;
        if (ch.classList && ch.classList.contains('full-span')) {
          if (rowItems.length % 2 === 1) rowItems[rowItems.length - 1].classList.add('full-span');
          rowItems = [];
        } else {
          rowItems.push(ch);
        }
      }
      if (rowItems.length % 2 === 1) rowItems[rowItems.length - 1].classList.add('full-span');
    }
  }

  var dlgBottomWired = false, dlgBottomOpen = false;
  function syncDialogBottomDrawer(cfg) {
    var drw = $('#dialogBottomDrawer'), btn = $('#dlgBottomHandleBtn'), body = $('#dlgBottomDrawerBody');
    if (!drw || !btn || !body) return;
    var show = !!(cfg && cfg.withBottomDrawer);
    drw.classList.toggle('hidden', !show);
    dlgBottomOpen = false;
    body.classList.add('hidden');
    btn.setAttribute('aria-expanded', 'false');
    if (!show) return;

    function renderDlgBotBody() {
      var priv = isPrivateActive();
      var homeBar = $('#homeBottomHost');
      body.innerHTML = homeBar ? '' : '<p class="dialog-copy" style="margin:2px 0">Home bottom dock active.</p>';
      if (homeBar && body.firstChild !== homeBar) {
        body.appendChild(homeBar);
      }
      if ($('#bottomActions')) $('#bottomActions').classList.remove('hidden');
      if ($('#toolbar')) $('#toolbar').classList.remove('hidden');
    }

    if (!dlgBottomWired) {
      dlgBottomWired = true;
      wireDrawerGestures(drw, body, btn,
        function () { dlgBottomOpen = true; body.classList.remove('hidden'); btn.setAttribute('aria-expanded', 'true'); },
        function () { dlgBottomOpen = false; body.classList.add('hidden'); btn.setAttribute('aria-expanded', 'false'); },
        'up', false);
      bindTapAndLongPress(btn, function () {
        if (drw._usnSwiped) { drw._usnSwiped = false; return; }
        dlgBottomOpen = !dlgBottomOpen;
        body.classList.toggle('hidden', !dlgBottomOpen);
        btn.setAttribute('aria-expanded', dlgBottomOpen ? 'true' : 'false');
      }, function () {
        if (drw._usnSwiped) { drw._usnSwiped = false; return; }
        toggleTrackball();
      });
    }
    renderDlgBotBody();
  }

  function showDialog(cfg) {
    var scrim = $('#dialogScrim');
    if (!isReopeningDialog && scrim && !scrim.classList.contains('hidden') && currentDialogSpec) {
      if (!(cfg.dialogId && currentDialogSpec.dialogId && cfg.dialogId === currentDialogSpec.dialogId)) {
        if (currentDialogSpec.reopen) modalStack.push(currentDialogSpec.reopen);
      }
    }
    currentDialogSpec = { dialogId: cfg.dialogId || null, reopen: cfg.reopen || null };
    if ($('#dialogBackBtn')) $('#dialogBackBtn').classList.toggle('hidden', modalStack.length === 0);

    var card = $('#dialogCard');
    if (card) {
      card.classList.toggle('wide-modal', !!cfg.wide);
      card.classList.toggle('prop-modal', cfg.modalClass === 'prop-modal');
    }
    $('#dialogIcon').innerHTML = cfg.icon || '*';
    $('#dialogEyebrow').textContent = cfg.eyebrow || 'WORKSPACE';
    $('#dialogTitle').textContent = cfg.title || '';
    $('#dialogBody').innerHTML = cfg.body || '';
    normalizeOddGridLastItems($('#dialogBody'));
    var actBox = $('#dialogActions'); actBox.innerHTML = '';
    var actions = (cfg.actions || []).slice();
    if (modalStack.length > 0) {
      var hasBackBtn = false;
      for (var k = 0; k < actions.length; k++) if (actions[k].isBack || actions[k].label === 'Back') { hasBackBtn = true; break; }
      if (!hasBackBtn) actions.unshift({ label: 'Back', isBack: true, onClick: goDialogBack });
    }
    for (var i = 0; i < actions.length; i++) {
      (function (a) {
        var btn = document.createElement('button'); btn.type = 'button';
        btn.textContent = (a.isBack || a.label === 'Back') ? '\u2039 Back' : a.label;
        if (a.primary) btn.className = 'primary'; if (a.danger) btn.className = 'danger';
        btn.onclick = a.onClick; actBox.appendChild(btn);
      })(actions[i]);
    }
    scrim.classList.remove('hidden');
    syncDialogBottomDrawer(cfg);
    syncTrackballUi();
  }
  function closeDialog() {
    if (dragCleanupFn) { try { dragCleanupFn(); } catch (e) { } dragCleanupFn = null; }
    if ($('#dialogCard')) $('#dialogCard').classList.remove('prop-modal');
    $('#dialogScrim').classList.add('hidden');
    syncDialogBottomDrawer(null);
    if (typeof syncDockPlacement === 'function') syncDockPlacement();
    modalStack = [];
    currentDialogSpec = null;
    syncTrackballUi();
    if (activeDialogTriggerId) {
      var trig = $('#' + activeDialogTriggerId);
      activeDialogTriggerId = '';
      if (trig && trig.classList) trig.classList.remove('active');
      updateBottomButtons();
    }
  }

  function bindTapAndLongPress(el, onTap, onLongPress) {
    var timer = null, fired = false, sx = 0, sy = 0, lastTouchAt = 0;
    function getXY(e) { return (e.touches && e.touches.length) ? { x: e.touches[0].clientX, y: e.touches[0].clientY } : { x: e.clientX || 0, y: e.clientY || 0 }; }
    function start(e) {
      if (e.type === 'mousedown') {
        if (e.button !== 0 || (Date.now() - lastTouchAt < 700)) return;
      } else if (e.type === 'touchstart') {
        lastTouchAt = Date.now();
      }
      var p = getXY(e); sx = p.x; sy = p.y; fired = false; clearTimeout(timer);
      timer = setTimeout(function () { fired = true; onLongPress(e); }, 450);
    }
    function move(e) { var p = getXY(e); if ((p.x - sx) * (p.x - sx) + (p.y - sy) * (p.y - sy) > 196) clearTimeout(timer); }
    function cancel() { clearTimeout(timer); }
    el.addEventListener('touchstart', start); el.addEventListener('touchmove', move); el.addEventListener('touchend', cancel); el.addEventListener('touchcancel', cancel);
    el.addEventListener('mousedown', start); el.addEventListener('mousemove', move); el.addEventListener('mouseup', cancel); el.addEventListener('mouseleave', cancel);
    el.addEventListener('click', function (e) { clearTimeout(timer); if (fired) { e.preventDefault(); e.stopPropagation(); fired = false; return; } onTap(e); });
  }

  function resolveClickedSoundKey(tEl) {
    var cur = tEl;
    while (cur && cur !== document && cur.nodeType === 1) {
      if (cur.hasAttribute('data-sp-test') || cur.hasAttribute('data-spev-test') || cur.hasAttribute('data-snd-test')) return '';
      var id = cur.id || '';
      if (id === 'trackballOrb') return 'trackball_tap';
      if (id === 'radialPluginsBtn' || id === 'radialSettingsBtn') return 'radial_item';
      if (id === 'pluginViewerFullscreenBtn') return 'plugin_fullscreen';
      if (id === 'pluginViewerBack') return 'ed_back';
      if (id === 'miniTheatreHandleBtn') return 'top_drawer_toggle';
      if (id === 'mtFsBtn') return 'ed_fullscreen';
      if (id === 'mtSetBtn' || id === 'mtMinBtn' || id === 'mtCloseBtn') return 'tap';
      if (id === 'btnAddNote') return 'add_note';
      if (id === 'btnAddArticle') return 'add_article';
      if (id === 'btnAddFolder') return 'add_folder';
      if (id === 'btnAddFile') return 'add_file';
      if (id === 'btnAddImport') return 'add_import';
      if (id === 'selAllBtn') return 'sel_all';
      if (id === 'selExportBtn') return 'sel_export';
      if (id === 'selActionsBtn') return 'sel_actions';
      if (id === 'selDeleteBtn') return 'sel_delete';
      if (id === 'selCancelBtn') return 'sel_done';
      if (id === 'floatCopyBtn') return 'float_copy';
      if (id === 'floatMoveBtn') return 'float_move';
      if (id === 'floatPasteBtn') return 'float_paste';
      if (id === 'floatClipboardBtn') return 'float_clipboard';
      if (id === 'floatExtractHereBtn' || id === 'floatExtractToBtn' || id === 'floatUnarchiveBtn') return 'float_unarchive';
      if (id === 'homeHandleBtn' || id === 'editorToolsHandleBtn') return 'drawer_toggle';
      if (id === 'editorMtFsBtn') return 'ed_fullscreen';
      if (id === 'topHandleBtn') return 'top_drawer_toggle';
      if (id === 'audioPillBtn') return 'audio_toggle';
      if (id === 'spacePillBtn') return 'space_pill';
      if (id === 'btnSpaceExit') return 'space_exit';
      if (id === 'btnHomeFullscreen') return 'fullscreen_toggle';
      if (id === 'folderBackBtn') return 'folder_back';
      if (id === 'btnReorderSection') return 'section_reorder';
      if (id === 'btnAddSubsec') return 'subsec_add';
      if (id === 'btnReorderSubsec') return 'subsec_reorder';
      if (id === 'subsecQuickSearch' || id === 'subsecQuickSel') return 'subsec_search';
      if (id === 'secAddCatBtn') return 'sec_cat_add';
      if (id === 'secReorderCatBtn') return 'sec_cat_reorder';
      if (id === 'secAddTagBtn') return 'sec_tag_add';
      if (id === 'secReorderTagBtn') return 'sec_tag_reorder';
      if (id === 'universalSearchBtn') return 'search_global';
      if (id === 'searchScopeSel') return 'search_scope';
      if (id === 'searchDoneBtn' || id === 'clearSearch') return 'search';
      if (id === 'btnNavCats') return 'cat_section';
      if (id === 'btnNavTags') return 'tag_section';
      if (id === 'btnFilterSort') return 'sort_filter';
      if (id === 'btnRefresh') return 'refresh';
      if (id === 'btnQuickActions') return 'quick_actions';
      if (id === 'btnSelectToggle') return 'select_toggle';
      if (id === 'btnLockNow') return 'lock';
      if (id === 'editorBack' || id === 'editorCancel') return 'ed_back';
      if (id === 'editorFullscreenBtn') return 'ed_fullscreen';
      if (id === 'exportCurrentBtn') return 'ed_export';
      if (id === 'shareCurrent') return 'ed_share';
      if (id === 'editorFolderBtn') return 'ed_folder_pick';
      if (id === 'attachCamera') return 'ed_camera';
      if (id === 'attachImage') return 'ed_image';
      if (id === 'attachVideo') return 'ed_video';
      if (id === 'attachFile') return 'ed_file';
      if (id === 'editorLink') return 'ed_link';
      if (id === 'editorPasteModeBtn') return 'ed_paste_mode';
      if (id === 'editorHtmlToggleBtn') return 'editor_html';
      if (id === 'editorPrivate') return 'ed_space';
      if (id === 'editorPin') return 'ed_pin';
      if (id === 'editorTimer') return 'ed_timer';
      if (id === 'editorAmbience') return 'ed_ambience';
      if (id === 'editorCover') return 'ed_cover';
      if (id === 'editorRefreshBtn') return 'ed_refresh';
      if (id === 'editorLockBtn') return 'ed_lock';
      if (id === 'editorMoreBtn') return 'ed_more';
      if (id === 'saveNote') return 'ed_save';
      if (id === 'dialogBackBtn') return 'dialog_back';
      if (id === 'dialogCloseX') return 'dialog_close';
      var cls = cur.classList;
      if (cls) {
        if (cls.contains('topbar-brand')) return 'topbar_brand';
        if (cls.contains('overview-stats') || cls.contains('stat-pill')) return 'overview_stats';
        if (cls.contains('ice-jump-btn')) return 'scroll_jump';
        if (cls.contains('card-check')) return 'card_select_chk';
        if (cls.contains('badge')) {
          if (cls.contains('num-btn')) return 'card_assign_num';
          if (cls.contains('pin')) return 'badge_pin';
          if (cls.contains('notif')) return 'badge_notif';
          if (cls.contains('locked-badge')) return 'badge_lock';
          if (cls.contains('priv')) return 'badge_priv';
          if (cls.contains('draft')) return 'badge_draft';
          return 'badge_type';
        }
        if (cur.hasAttribute && cur.hasAttribute('data-sectax-categories')) return 'sec_cat_chip';
        if (cur.hasAttribute && cur.hasAttribute('data-sectax-tags')) return 'sec_tag_chip';
        if (cls.contains('subsec-chip')) return 'subsec_chip';
        if (cls.contains('danger')) return 'delete';
        if (cls.contains('segment')) return 'nav_tab';
        if (cls.contains('filter-chip') || cls.contains('subtab-btn')) return 'filter';
        if (cls.contains('card-menu')) return 'card_menu';
        if (cls.contains('reorder-pill-btn') || cls.contains('reorder-sort-btn')) return 'reorder';
        if (cls.contains('ed-icon-pill') || cls.contains('fmt-icon-btn')) return 'editor_format';
        if (cls.contains('primary') && cur.closest && cur.closest('.dialog-actions')) return 'dialog_confirm';
        if (cur.closest && cur.closest('.dialog-actions')) return 'dialog_cancel';
        if (cls.contains('note-card') || cls.contains('folder-card')) return 'card_open';
        if (cls.contains('apply-chk-btn') || cls.contains('tax-act-btn') || cls.contains('action-hub-btn') || cls.contains('act5-btn') || cls.contains('sel-btn') || cls.contains('strip-icon-btn') || cls.contains('more-card') || cls.contains('pill-btn')) return 'tap';
      }
      if (cur.tagName === 'BUTTON') return 'tap';
      cur = cur.parentNode;
    }
    return '';
  }

  function wireEvents() {
    document.addEventListener('click', function (e) {
      var sk = resolveClickedSoundKey(e.target);
      if (sk) playUiSound(sk);
    }, true);
    document.addEventListener('mousemove', function (e) { if (iceDragMoveFn) iceDragMoveFn(e); });
    document.addEventListener('mouseup', function () { if (iceDragUpFn) iceDragUpFn(); });
    document.addEventListener('contextmenu', function (e) {
      var tEl = e.target;
      while (tEl && tEl !== document) {
        if (tEl.tagName === 'INPUT' || tEl.tagName === 'TEXTAREA' || (tEl.classList && (tEl.classList.contains('rich-editor') || tEl.classList.contains('crypto-address-text')))) return;
        tEl = tEl.parentNode;
      }
      e.preventDefault();
    });

    wireTopDrawer();
    wireHomeDrawer();
    wireMiniTheatre();

    document.addEventListener('click', function (e) {
      var el = e.target;
      while (el && el !== document) {
        if (el.classList && (el.classList.contains('act5-btn') || el.classList.contains('sel-btn') ||
            el.classList.contains('float-op-btn') || el.classList.contains('mt-pill-btn') ||
            el.classList.contains('mini-pill') || el.classList.contains('reorder-pill-btn') ||
            el.classList.contains('strip-icon-btn') || el.classList.contains('pill-btn') ||
            el.classList.contains('ed-icon-pill') || el.classList.contains('ed-act-btn') ||
            el.classList.contains('ed-hdr-icon') || el.classList.contains('count-badge') ||
            el.classList.contains('action-hub-btn') || el.classList.contains('icon-pill') ||
            el.classList.contains('more-card') || el.classList.contains('lock-tab-btn') ||
            el.classList.contains('lock-key-pill') || el.classList.contains('lock-rst-pill') ||
            el.classList.contains('apply-chk-btn') || el.classList.contains('tax-act-btn') ||
            el.classList.contains('mt-icon-btn') || el.classList.contains('radial-arc-btn') ||
            el.classList.contains('radial-item') || el.classList.contains('prop-tile'))) {
          flashControl(el, 280);
          break;
        }
        el = el.parentNode;
      }
    }, true);

    $('#btnAudioQuickToggle').onclick = function () {
      var cur = getActiveAmbience();
      if (!cur || !cur.audio) return;
      cur.audioPlaying = !cur.audioPlaying;
      syncAmbienceDom();
      if (!( !$('#editorScrim').classList.contains('hidden') && editorNote && editorNote.ambience && editorNote.ambience.enabled )) writeWorkspace();
    };

    $('#btnRefresh').onclick = function () {
      var self = this; self.classList.add('active'); flashControl(self, 450);
      refreshLockConfig();
      var hadNative = window.syncFromNativeQueue();
      processExpiredItems();
      setTimeout(function () { if (self) self.classList.remove('active'); }, 450);
      if (!hadNative) persist(t('refreshDone')); else showToast(t('refreshDone'));
    };

    bindTapAndLongPress($('#btnCatSection'), function () {
      if (!leaveSubScreensForHome(true)) return;
      checkSectionAccess('categories', filter, function () {
        view = (view === 'categories') ? 'notes' : 'categories';
        folderId = null; activeCatFilter = ''; render();
      });
    }, function () { if (!leaveSubScreensForHome(true)) return; toggleSectionPrivate('categories'); });

    bindTapAndLongPress($('#btnTagSection'), function () {
      if (!leaveSubScreensForHome(true)) return;
      checkSectionAccess('tags', filter, function () {
        view = (view === 'tags') ? 'notes' : 'tags';
        folderId = null; activeTagFilter = ''; render();
      });
    }, function () { if (!leaveSubScreensForHome(true)) return; toggleSectionPrivate('tags'); });

    $('#btnQuickActions').onclick = function () {
      activeDialogTriggerId = 'btnQuickActions';
      $('#btnQuickActions').classList.add('active');
      openQuickActionsHub();
    };

    var segs = $$('.segment');
    for (var i = 0; i < segs.length; i++) {
      (function (btn) {
        var target = btn.getAttribute('data-view');
        bindTapAndLongPress(btn, function () {
          if (!leaveSubScreensForHome(true)) return;
          if (target === 'files') {
            var nowTs = now();
            if (nowTs - fmLastTapSegTs <= 650) {
              fmLastTapSegTs = 0;
              toggleFileManagerModeCycle();
              return;
            }
            fmLastTapSegTs = nowTs;
            if (fmMode !== 'off') { enterFileManagerMode(fmMode); return; }
          }
          checkSectionAccess(target, target === 'folders' ? folderFilter : filter, function () {
            if (target !== 'files') fmMode = fmMode === 'off' ? 'off' : fmMode;
            view = target; if (target !== 'notes') folderId = null; render();
          });
        }, function () {
          if (!leaveSubScreensForHome(true)) return;
          if (target === 'files' && fmMode !== 'off') { enterFileManagerMode(fmMode === 'private' ? 'standard' : 'private'); return; }
          if (target === 'notes' || target === 'articles' || target === 'pinned' || target === 'folders' || target === 'files') toggleWholePrivate(target);
        });
      })(segs[i]);
    }

    var chips = $$('#filterRow .filter-chip');
    for (var c = 0; c < chips.length; c++) {
      (function (chip) {
        var key = chip.getAttribute('data-filter');
        bindTapAndLongPress(chip, function () {
          if (!leaveSubScreensForHome(true)) return;
          checkSectionAccess(view, key, function () {
            if (view === 'folders') folderFilter = key;
            else if (view === 'pinned') pinnedFilter = key;
            else filter = key;
            if (view === 'categories' || view === 'tags') view = 'notes';
            render();
          });
        }, function () { if (!leaveSubScreensForHome(true)) return; toggleSectionPrivate(key); });
      })(chips[c]);
    }

    $('#btnSpaceExit').onclick = function () { exitPrivateToStandard(); };
    if ($('#btnHomeFullscreen')) $('#btnHomeFullscreen').onclick = function () {
      state.prefs.appFullscreen = !state.prefs.appFullscreen;
      syncFullscreenMode();
      writeWorkspace();
      showToast(state.prefs.appFullscreen ? 'Fullscreen ON' : 'Status bar restored');
    };
    $('#spacePillBtn').onclick = function () { if (isPrivateActive()) $('#btnSpaceExit').click(); else toggleWholePrivate(); };
    $('#btnLockNow').onclick = function () {
      $('#btnLockNow').classList.add('active');
      refreshLockConfig();
      sessionUnlocked = { app: false };
      wholePrivate = false; resetAllSectionPrivate();
      if (lockConfig.appLock) promptUnlock('app', 'Notes Locked', 'Verify to unlock workspace.', false, function () { render(); });
      else if (lockConfig.sectionLocks && lockConfig.sectionLocks.std_whole) promptUnlock('std_whole', 'Standard Space Locked', 'Verify to continue.', false, function () { render(); });
      else { render(); showToast('Workspace locked. Configure App/Section locks in Settings.'); }
    };

    $('#searchInput').onfocus = enterSearchMode;
    $('#searchInput').oninput = function () { if (!document.body.classList.contains('searching') && !leaveSubScreensForHome(true)) return; query = this.value; render(); };
    $('#clearSearch').onclick = function () { query = ''; render(); $('#searchInput').focus(); };
    $('#searchDoneBtn').onclick = function () { exitSearchMode(); render(); };
    $('#universalSearchBtn').onclick = function () {
      if (!leaveSubScreensForHome(true)) return;
      universalSearch = !universalSearch; render();
      showToast(universalSearch ? 'Global enabled · type to search all sections' : 'Global Search OFF');
    };
    if ($('#searchScopeSel')) $('#searchScopeSel').onchange = function () {
      if (!leaveSubScreensForHome(true)) return;
      searchScope = this.value || 'current';
      folderId = null; render();
    };

    $('#sortButton').onclick = function () {
      activeDialogTriggerId = 'sortButton';
      $('#sortButton').classList.add('active');
      openSortFilterDialog();
    };

    $('#btnAddNote').onclick = function () {
      activeDialogTriggerId = 'btnAddNote'; updateBottomButtons();
      if (!leaveSubScreensForHome(false)) return;
      if (view === 'filemanager' && fmCurrentPath && hasNative() && window.NativeNotes.createDeviceTextFile) {
        var nn = 'Note-' + padTwoDigits(new Date().getHours()) + padTwoDigits(new Date().getMinutes()) + padTwoDigits(new Date().getSeconds()) + '.txt';
        var cr = JSON.parse(window.NativeNotes.createDeviceTextFile(fmCurrentPath, nn, '') || '{}');
        if (cr.ok && cr.path) { fmEntries.unshift({ name: cr.name, path: cr.path, isDir: false, size: 0, updatedAt: now(), ext: 'txt', mimeType: 'text/plain' }); openDeviceFileInNotepad({ name: cr.name, path: cr.path, mimeType: 'text/plain', ext: 'txt', updatedAt: now() }); return; }
      }
      createContextOverride = buildActiveCreateContext();
      openEditor(null, 'note');
    };
    $('#btnAddArticle').onclick = function () {
      activeDialogTriggerId = 'btnAddArticle'; updateBottomButtons();
      if (!leaveSubScreensForHome(false)) return;
      if (view === 'filemanager' && fmCurrentPath && hasNative() && window.NativeNotes.createDeviceTextFile) {
        var an = 'Article-' + padTwoDigits(new Date().getHours()) + padTwoDigits(new Date().getMinutes()) + padTwoDigits(new Date().getSeconds()) + '.md';
        var acr = JSON.parse(window.NativeNotes.createDeviceTextFile(fmCurrentPath, an, '') || '{}');
        if (acr.ok && acr.path) { fmEntries.unshift({ name: acr.name, path: acr.path, isDir: false, size: 0, updatedAt: now(), ext: 'md', mimeType: 'text/markdown' }); openDeviceFileInNotepad({ name: acr.name, path: acr.path, mimeType: 'text/markdown', ext: 'md', updatedAt: now() }); return; }
      }
      createContextOverride = buildActiveCreateContext();
      openEditor(null, 'article');
    };
    $('#btnAddFolder').onclick = function () {
      activeDialogTriggerId = 'btnAddFolder'; updateBottomButtons();
      quickCreateFolderFromTopPanel();
    };
    $('#btnAddFile').onclick = function () {
      activeDialogTriggerId = 'btnAddFile'; updateBottomButtons();
      quickCreateFileFromTopPanel();
    };
    $('#btnAddImport').onclick = function () {
      activeDialogTriggerId = 'btnAddImport'; updateBottomButtons();
      if (view === 'filemanager' && fmCurrentPath) {
        pendingAttachmentKind = 'fm-import';
        if (hasNative()) window.NativeNotes.chooseAttachment('standalone-file');
        return;
      }
      openImportHub();
    };

    $('#selAllBtn').onclick = selectAllInSection;
    $('#selExportBtn').onclick = function () { openExportArchiveDialog(true); };
    if ($('#selActionsBtn')) $('#selActionsBtn').onclick = openSelectedActionsMenu;
    $('#selDeleteBtn').onclick = openContextualDeleteDialog;
    $('#selCancelBtn').onclick = function () { clearSelection(); render(); };

    var csx = 0, csy = 0;
    function findCardKey(node, root) {
      while (node && node !== root) {
        if (node.getAttribute && (node.getAttribute('data-note-menu') || node.getAttribute('data-folder-menu') || node.getAttribute('data-file-menu') || node.getAttribute('data-sfile-menu') || node.getAttribute('data-nasset-menu') || node.getAttribute('data-fm-menu') || node.getAttribute('data-fm-num') || node.getAttribute('data-assign-key'))) return null;
        if (node.getAttribute && node.getAttribute('data-item-key')) return node.getAttribute('data-item-key');
        node = node.parentNode;
      }
      return null;
    }
    function startCardHold(e) {
      clearTimeout(cardHoldResetT);
      cardHoldFired = false; clearTimeout(cardHoldTimer);
      var p = (e.touches && e.touches.length) ? e.touches[0] : e;
      csx = p.clientX || 0; csy = p.clientY || 0;
      var key = findCardKey(e.target, $('#contentArea')); if (!key) return;
      cardHoldTimer = setTimeout(function () { cardHoldFired = true; if (!selectMode) selectMode = true; toggleKeySelected(key); }, 460);
    }
    function moveCardHold(e) { var p = (e.touches && e.touches.length) ? e.touches[0] : e; if ((p.clientX - csx) * (p.clientX - csx) + (p.clientY - csy) * (p.clientY - csy) > 196) clearTimeout(cardHoldTimer); }
    function cancelCardHold() {
      clearTimeout(cardHoldTimer);
      if (cardHoldFired) {
        clearTimeout(cardHoldResetT);
        cardHoldResetT = setTimeout(function () { cardHoldFired = false; }, 140);
      }
    }
    $('#contentArea').addEventListener('touchstart', startCardHold); $('#contentArea').addEventListener('touchmove', moveCardHold);
    $('#contentArea').addEventListener('touchend', cancelCardHold); $('#contentArea').addEventListener('touchcancel', cancelCardHold);
    $('#contentArea').addEventListener('mousedown', startCardHold); $('#contentArea').addEventListener('mousemove', moveCardHold);
    $('#contentArea').addEventListener('mouseup', cancelCardHold); $('#contentArea').addEventListener('mouseleave', cancelCardHold);

    $('#contentArea').onclick = function (e) {
      if (cardHoldFired) { cardHoldFired = false; e.preventDefault(); return; }
      var tEl = e.target;
      while (tEl && tEl !== this) {
        if (tEl.getAttribute('data-assign-key')) {
          e.stopPropagation();
          var ak = tEl.getAttribute('data-assign-key'), res = resolveKeyObject(ak);
          if (res) openAssignCountDialog(res.item, res.item.title || res.item.name || 'Item', res.kind, res.folder);
          return;
        }
        if (tEl.getAttribute('data-note-menu')) { e.stopPropagation(); openNoteActions(tEl.getAttribute('data-note-menu')); return; }
        if (tEl.getAttribute('data-folder-menu')) { e.stopPropagation(); openFolderActions(tEl.getAttribute('data-folder-menu')); return; }
        if (tEl.getAttribute('data-file-menu')) { e.stopPropagation(); openFileActions(tEl.getAttribute('data-file-folder'), tEl.getAttribute('data-file-menu')); return; }
        if (tEl.getAttribute('data-sfile-menu')) { e.stopPropagation(); openStandaloneFileActions(tEl.getAttribute('data-sfile-menu')); return; }
        if (tEl.getAttribute('data-nasset-menu')) {
          e.stopPropagation();
          var nap = tEl.getAttribute('data-nasset-menu').split(':');
          openNoteAssetFileActions(nap[0], nap.slice(1).join(':'));
          return;
        }
        if (tEl.getAttribute('data-tax-menu')) { e.stopPropagation(); openTaxCardActions(tEl.getAttribute('data-tax-menu')); return; }
        if (tEl.getAttribute('data-more')) { handleMore(tEl.getAttribute('data-more')); return; }
        if (selectMode && tEl.getAttribute('data-item-key')) { toggleKeySelected(tEl.getAttribute('data-item-key')); return; }
        if (tEl.getAttribute('data-fm-path')) {
          var fmP = tEl.getAttribute('data-fm-path'), fmIsD = tEl.getAttribute('data-fm-isdir') === '1';
          if (fmIsD) { fmCurrentPath = fmP; clearSelection(); render(); return; }
          for (var fxi = 0; fxi < fmEntries.length; fxi++) if (fmEntries[fxi].path === fmP) {
            if (isTextBasedFile(fmEntries[fxi])) openDeviceFileInNotepad(fmEntries[fxi]);
            else openDeviceFilePreview(fmEntries[fxi]);
            return;
          }
          return;
        }
        if (tEl.getAttribute('data-tax-card')) {
          var tkey = tEl.getAttribute('data-tax-card'), tp = tkey.split(':'), tm = tp[0] === 'cat' ? 'categories' : 'tags', tv = tp.slice(1).join(':');
          var tMeta = getTaxMetaObj(tm, tv, isPrivateActive());
          exitSearchMode(); universalSearch = false; view = tm;
          if (tm === 'categories') activeCatFilter = (tMeta && tMeta.name) || tv;
          else activeTagFilter = (tMeta && tMeta.name) || tv;
          render(); return;
        }
        if (tEl.getAttribute('data-note-id')) {
          exitSearchMode();
          var nid = tEl.getAttribute('data-note-id');
          for (var i = 0; i < state.notes.length; i++) if (state.notes[i].id === nid) { openEditor(state.notes[i]); return; }
        }
        if (tEl.getAttribute('data-file-id')) {
          var fld = currentFolder(tEl.getAttribute('data-file-folder')), flid = tEl.getAttribute('data-file-id');
          if (fld && fld.attachments) for (var j = 0; j < fld.attachments.length; j++) if (fld.attachments[j].id === flid) { openFileOrPrompt({ kind: 'file', item: fld.attachments[j], folder: fld }); return; }
        }
        if (tEl.getAttribute('data-sfile-id')) {
          var sfid = tEl.getAttribute('data-sfile-id'), sfs = state.files || [];
          for (var si = 0; si < sfs.length; si++) if (sfs[si].id === sfid) { openFileOrPrompt({ kind: 'sfile', item: sfs[si], folder: null }); return; }
        }
        if (tEl.getAttribute('data-nasset-note')) {
          var np = tEl.getAttribute('data-nasset-path'), nm = tEl.getAttribute('data-nasset-mime') || 'application/octet-stream', nname = tEl.getAttribute('data-nasset-name') || 'file';
          if (np) { openExternalWithExactName({ path: np, mimeType: nm, name: nname }); return; }
        }
        if (tEl.getAttribute('data-folder-id')) {
          var targetFld = currentFolder(tEl.getAttribute('data-folder-id'));
          if (targetFld) openFolderSafely(targetFld);
          return;
        }
        tEl = tEl.parentNode;
      }
    };

    $('#editorCancel').onclick = handleEditorCancelClick;
    if ($('#editorFullscreenBtn')) $('#editorFullscreenBtn').onclick = function () {
      notepadFullscreen = !notepadFullscreen;
      syncFullscreenMode();
      showToast(notepadFullscreen ? 'Notepad Fullscreen ON' : (state.prefs.appFullscreen ? 'App Fullscreen Active' : 'Status bar restored'));
    };
    $('#saveNote').onclick = function () { saveEditor(false); };
    $('#editorLockedSave').onclick = function () { saveEditor(true); };
    $('#editorRefreshBtn').onclick = function () {
      refreshLockConfig();
      if (editorFileTarget && editorFileTarget.item && hasNative() && window.NativeNotes.readAttachmentText) {
        try {
          var rr = JSON.parse(window.NativeNotes.readAttachmentText(editorFileTarget.item.path) || '{}');
          if (rr.ok) $('#noteContent').innerHTML = rawTextToEditorHtml(rr.text || '');
        } catch (e) { }
      }
      syncEditorFeatureBar();
      updateEditorFolderButton();
      updateEditorTimer();
      updateEditorCount();
      showToast('Refreshed.');
    };
    $('#editorPadLock').onclick = openNotepadLockPicker;
    $('#editorLockModeBadge').onclick = function () { showToast(editorLockReadOnly ? 'Locked in Read-Only mode' : 'Locked in Write & Read mode'); };
    $('#editorUnlockBtn').onclick = function () {
      refreshLockConfig();
      if (lockConfig.sectionLocks && lockConfig.sectionLocks.notepad) {
        promptUnlock('notepad', 'Unlock Notepad', 'Verify PIN, Password, or Biometric to unlock.', true, function () {
          setNotepadLock(false, false); showToast('Notepad unlocked.');
        });
      } else { setNotepadLock(false, false); showToast('Notepad unlocked.'); }
    };

    $('#editorFolderBtn').onclick = openEditorFolderPicker;
    $('#editorPin').onclick = function () {
      if (editorFileTarget) { openPinOptionsDialog(editorFileTarget.item, editorFileTarget.kind); return; }
      if (editorNote) openPinOptionsDialog(editorNote, 'note');
    };
    $('#editorPrivate').onclick = function () {
      var isP = !this.classList.contains('active');
      updateEditorSpaceButton(isP);
      if (editorNote) editorNote.isPrivate = isP;
    };
    $('#editorTimer').onclick = function () {
      if (editorFileTarget) { openTimerDialog(editorFileTarget.item, editorFileTarget.kind); return; }
      if (editorNote) openTimerDialog(editorNote, 'note');
    };
    if ($('#editorAmbienceBtn')) $('#editorAmbienceBtn').onclick = function () { if (editorNote) openAmbienceDialog(editorNote); };
    if ($('#editorMtFsBtn')) $('#editorMtFsBtn').onclick = function () {
      if (miniTheatreOpen && miniTheatreFullscreen) {
        miniTheatreFullscreen = false;
        miniTheatreOpen = false;
        miniTheatreMinimized = false;
        editorToolsOpen = false;
        syncEditorToolsDrawer();
        syncMiniTheatreUi();
        return;
      }
      unlockMiniTheatreGate(function () {
        editorToolsOpen = false;
        syncEditorToolsDrawer();
        miniTheatreOpen = true;
        miniTheatreMinimized = false;
        miniTheatreFullscreen = true;
        syncMiniTheatreUi();
      });
    };
    $('#editorMoreActions').onclick = function () {
      if (editorFileTarget && editorFileTarget.item) {
        if (editorFileTarget.kind === 'file' && editorFileTarget.folder) openFileActions(editorFileTarget.folder.id, editorFileTarget.item.id);
        else if (editorFileTarget.kind === 'sfile') openStandaloneFileActions(editorFileTarget.item.id);
        return;
      }
      if (!editorNote) return;
      applyEditorFieldsToNote(!!editorNote.isDraft);
      editingId = editorNote.id;
      writeWorkspace(function () { openNoteActions(editorNote.id, true); });
    };
    $('#editorFeatureBtn').onclick = function () {
      showDialog({
        icon: '&#9635;', eyebrow: 'FEATURE COVER', title: 'Add Feature Image',
        body: '<div class="action-hub-grid"><button class="action-hub-btn" id="featCamBtn">' + SVG_COVER + '<span>Camera Photo</span></button><button class="action-hub-btn" id="featGalBtn">' + SVG_COVER + '<span>Choose Gallery</span></button></div>',
        actions: [{ label: 'Cancel', onClick: closeDialog }]
      });
      $('#featCamBtn').onclick = function () { closeDialog(); pendingAttachmentKind = 'feature'; pendingFolderId = null; if (hasNative() && window.NativeNotes.chooseCameraImage) window.NativeNotes.chooseCameraImage('feature'); };
      $('#featGalBtn').onclick = function () { closeDialog(); pendingAttachmentKind = 'feature'; pendingFolderId = null; if (hasNative()) window.NativeNotes.chooseAttachment('feature'); };
    };
    $('#editorFeatureRemove').onclick = function () {
      if (editorNote) { editorNote.featureImage = null; editorNote.featureAuto = false; editorNote.noAutoCover = true; syncEditorFeatureBar(); }
    };
    $('#noteContent').oninput = updateEditorCount;
    $('#noteContent').addEventListener('paste', function (e) {
      if (editorPadLocked && editorLockReadOnly) { e.preventDefault(); return; }
      var cd = e.clipboardData;
      var defW = String(state.prefs.defaultMediaWidth || 50), defH = String(state.prefs.defaultMediaHeight || 0);
      function insertPastedImageRes(r) {
        if (!r || !r.ok || !r.path || !editorNote) return;
        editorNote.assets = editorNote.assets || [];
        var asset = { id: uid(), kind: 'image', path: r.path, name: r.name || 'Pasted Image', mimeType: r.mimeType || 'image/png' };
        editorNote.assets.push(asset);
        var html = '<p><img data-asset-id="' + asset.id + '" data-align="center" data-width="' + defW + '" data-height="' + defH + '" style="width:' + defW + '%;height:' + (defH > 0 ? (defH + 'px') : 'auto') + '" src="' + esc(attachmentUrl(asset)) + '" alt=""></p><p><br></p>';
        document.execCommand('insertHTML', false, html);
        updateEditorCount(); syncEditorFeatureBar();
      }
      function saveBlobFile(blobFile) {
        var reader = new FileReader();
        reader.onload = function () {
          if (hasNative() && window.NativeNotes.savePastedImage) {
            try { insertPastedImageRes(JSON.parse(window.NativeNotes.savePastedImage(reader.result, blobFile.type || 'image/png', blobFile.name || 'pasted.png'))); } catch (err) { }
          }
        };
        reader.readAsDataURL(blobFile);
      }

      if (pastePlainMode) {
        e.preventDefault();
        var plain = cd ? (cd.getData('text/plain') || '') : '';
        document.execCommand('insertText', false, plain);
        updateEditorCount();
        return;
      }

      if (cd && cd.files && cd.files.length) {
        var handledImg = false;
        for (var fi = 0; fi < cd.files.length; fi++) {
          if (cd.files[fi].type && cd.files[fi].type.indexOf('image/') === 0) {
            if (!handledImg) { e.preventDefault(); handledImg = true; }
            saveBlobFile(cd.files[fi]);
          }
        }
        if (handledImg) return;
      }
      if (cd && cd.items && cd.items.length) {
        for (var ci = 0; ci < cd.items.length; ci++) {
          if (cd.items[ci].kind === 'file' && cd.items[ci].type && cd.items[ci].type.indexOf('image/') === 0) {
            var bf = cd.items[ci].getAsFile();
            if (bf) { e.preventDefault(); saveBlobFile(bf); return; }
          }
        }
      }

      var htmlData = cd ? (cd.getData('text/html') || '') : '';
      if (htmlData) {
        e.preventDefault();
        var processed = ingestDataUrlImages(htmlData, editorNote);
        var hydrated = hydrateContent(processed, editorNote ? (editorNote.assets || []) : []);
        document.execCommand('insertHTML', false, hydrated);
        updateEditorCount(); syncEditorFeatureBar();
        return;
      }

      if (hasNative() && window.NativeNotes.readClipboardRich) {
        try {
          var natClip = JSON.parse(window.NativeNotes.readClipboardRich() || '{}');
          if (natClip.ok && natClip.image) {
            e.preventDefault(); insertPastedImageRes(natClip.image); return;
          }
          if (natClip.ok && natClip.html) {
            e.preventDefault();
            var np = ingestDataUrlImages(natClip.html, editorNote);
            document.execCommand('insertHTML', false, hydrateContent(np, editorNote ? (editorNote.assets || []) : []));
            updateEditorCount(); syncEditorFeatureBar(); return;
          }
        } catch (err2) { }
      }
    });
    if ($('#editorPasteModeBtn')) $('#editorPasteModeBtn').onclick = function () {
      pastePlainMode = !pastePlainMode;
      this.classList.toggle('active', !!pastePlainMode);
      this.textContent = pastePlainMode ? 'Paste: Plain' : 'Paste: Rich';
      showToast(pastePlainMode ? 'Paste mode: Plain Text (no formatting)' : 'Paste mode: Rich Formatting + Images');
    };
    if ($('#editorHtmlToggleBtn')) $('#editorHtmlToggleBtn').onclick = function () {
      if (!editorNote) return;
      var srcEl = $('#noteHtmlSource'), edEl = $('#noteContent');
      if (!srcEl || !edEl) return;
      if (!editorHtmlMode) {
        srcEl.value = prettifyHtmlSource(dehydrateContent(edEl.innerHTML));
        edEl.classList.add('hidden');
        srcEl.classList.remove('hidden');
        editorHtmlMode = true;
        this.classList.add('active');
        this.textContent = 'Compose';
        srcEl.focus();
      } else {
        syncHtmlModeToVisual();
        srcEl.classList.add('hidden');
        edEl.classList.remove('hidden');
        editorHtmlMode = false;
        this.classList.remove('active');
        this.innerHTML = '&lt;&gt; HTML';
        edEl.focus();
      }
    };
    if ($('#noteHtmlSource')) $('#noteHtmlSource').oninput = function () {
      $('#editorCount').textContent = plainText(this.value || '').length + ' chars';
    };
    $('#noteContent').onclick = function (e) {
      var target = e.target;
      if (target && target.getAttribute && target.getAttribute('data-vid-cfg')) {
        var vid = target.parentNode ? target.parentNode.querySelector('video') : null;
        if (vid) openMediaFormatDialog(vid);
        return;
      }
      if (target && target.tagName === 'IMG') { openMediaFormatDialog(target); return; }
      if (target && target.tagName === 'A' && target.getAttribute('data-asset-id') && editorNote) {
        e.preventDefault();
        var aid = target.getAttribute('data-asset-id'), assets = editorNote.assets || [];
        for (var i = 0; i < assets.length; i++) if (assets[i].id === aid && hasNative()) { window.NativeNotes.openAttachment(assets[i].path, assets[i].mimeType || 'application/octet-stream'); break; }
      }
    };

    var fmtBtns = $$('.format-bar [data-command]');
    for (var f = 0; f < fmtBtns.length; f++) {
      fmtBtns[f].addEventListener('mousedown', function (e) { e.preventDefault(); });
      fmtBtns[f].onclick = function () { document.execCommand(this.getAttribute('data-command'), false, this.getAttribute('data-value') || null); $('#noteContent').focus(); };
    }
    function openLinkInsertPrompt(savedRange) {
      richSelectionRange = savedRange || (window.getSelection() && window.getSelection().rangeCount ? window.getSelection().getRangeAt(0).cloneRange() : null);
      showDialog({
        icon: '&#8599;', eyebrow: 'HYPERLINK', title: 'Insert Hyperlink',
        body: '<input class="dialog-input" id="linkUrlInp" type="url" placeholder="https://example.com">',
        actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Insert', primary: true, onClick: function () {
          var u = $('#linkUrlInp').value.trim(); if (!u) return; if (!/^[a-z]+:/i.test(u)) u = 'https://' + u;
          closeDialog(); $('#noteContent').focus();
          if (richSelectionRange) { var s = window.getSelection(); s.removeAllRanges(); s.addRange(richSelectionRange); }
          document.execCommand('createLink', false, u);
          if ($('#textFloatBar')) $('#textFloatBar').classList.add('hidden');
        } }]
      });
    }
    $('#insertLink').addEventListener('mousedown', function (e) { e.preventDefault(); });
    $('#insertLink').onclick = function () { openLinkInsertPrompt(null); };

    // Floating Selection Bubble clear of Keyboard Suggestion Strip AND Android Cut/Copy Popup
    function syncTextFloatBar() {
      var bar = $('#textFloatBar'), ed = $('#noteContent');
      if (!bar || !ed || $('#editorScrim').classList.contains('hidden') || (editorPadLocked && editorLockReadOnly)) {
        if (bar) bar.classList.add('hidden'); return;
      }
      var sel = window.getSelection();
      if (!sel || sel.rangeCount === 0 || sel.isCollapsed || !sel.toString().trim()) { bar.classList.add('hidden'); return; }
      var anchor = sel.anchorNode;
      if (!ed.contains(anchor)) { bar.classList.add('hidden'); return; }
      var range = sel.getRangeAt(0), rect = range.getBoundingClientRect();
      if (!rect || (!rect.width && !rect.height)) { bar.classList.add('hidden'); return; }
      richSelectionRange = range.cloneRange();
      bar.classList.remove('hidden');

      var vvTop = (window.visualViewport && typeof window.visualViewport.offsetTop === 'number') ? window.visualViewport.offsetTop : 0;
      var vvH = (window.visualViewport && window.visualViewport.height) ? window.visualViewport.height : window.innerHeight;
      var topMeta = $('#editorTopMeta'), fmtBar = $('#editorFormatBar');
      var safeTop = Math.max(vvTop + 56, (topMeta ? topMeta.getBoundingClientRect().bottom : 112) + 6);
      var safeBot = Math.min(vvTop + vvH - 10, (fmtBar ? fmtBar.getBoundingClientRect().top : (vvTop + vvH)) - 8);
      var barH = bar.offsetHeight || 42;

      // Keep 76px gap above selection (clears native Android Copy/Paste popup ~56px) OR 48px below (clears handles + sits above keyboard toolbar)
      var abovePos = rect.top - barH - 76;
      var belowPos = rect.bottom + 48;
      var chosenTop;
      if (abovePos >= safeTop) chosenTop = abovePos;
      else if (belowPos + barH <= safeBot) chosenTop = belowPos;
      else chosenTop = Math.max(safeTop, safeBot - barH - 2);

      var bw = bar.offsetWidth || 195;
      var left = Math.max(10, Math.min(window.innerWidth - bw - 10, rect.left + (rect.width - bw) / 2));
      bar.style.top = Math.round(chosenTop) + 'px';
      bar.style.left = Math.round(left) + 'px';
    }
    if (window.visualViewport) window.visualViewport.addEventListener('resize', syncTextFloatBar);
    document.addEventListener('selectionchange', syncTextFloatBar);
    $('#noteContent').addEventListener('mouseup', function () { setTimeout(syncTextFloatBar, 20); });
    $('#noteContent').addEventListener('touchend', function () { setTimeout(syncTextFloatBar, 40); });
    $('#noteContent').addEventListener('scroll', syncTextFloatBar);
    var flBtns = $$('[data-float-cmd]');
    for (var fli = 0; fli < flBtns.length; fli++) {
      flBtns[fli].addEventListener('mousedown', function (e) { e.preventDefault(); });
      flBtns[fli].onclick = function (e) {
        e.preventDefault();
        var cmd = this.getAttribute('data-float-cmd');
        $('#noteContent').focus();
        if (richSelectionRange) { var s = window.getSelection(); s.removeAllRanges(); s.addRange(richSelectionRange); }
        if (cmd === 'h2') document.execCommand('formatBlock', false, '<h2>');
        else document.execCommand(cmd, false, null);
        setTimeout(syncTextFloatBar, 20);
      };
    }
    if ($('#floatLinkBtn')) {
      $('#floatLinkBtn').addEventListener('mousedown', function (e) { e.preventDefault(); });
      $('#floatLinkBtn').onclick = function (e) { e.preventDefault(); openLinkInsertPrompt(richSelectionRange); };
    }
    $('#attachCamera').onclick = function () { pendingAttachmentKind = 'image'; pendingFolderId = null; if (hasNative() && window.NativeNotes.chooseCameraImage) window.NativeNotes.chooseCameraImage('image'); };
    $('#attachVideo').onclick = function () { pendingAttachmentKind = 'video'; pendingFolderId = null; if (hasNative()) window.NativeNotes.chooseAttachment('video'); };
    $('#attachImage').onclick = function () { pendingAttachmentKind = 'image'; pendingFolderId = null; if (hasNative()) window.NativeNotes.chooseAttachment('image'); };
    $('#attachFile').onclick = function () { pendingAttachmentKind = 'file'; pendingFolderId = null; if (hasNative()) window.NativeNotes.chooseAttachment('file'); };
    $('#exportCurrentBtn').onclick = function () {
      if (!editorNote && !editorFileTarget) return;
      if (editorHtmlMode) syncHtmlModeToVisual();
      var draft = editorNote ? clone(editorNote) : {
        id: (editorFileTarget && editorFileTarget.item && editorFileTarget.item.id) || uid(),
        kind: 'note', createdAt: now(), updatedAt: now(), assets: []
      };
      draft.title = $('#noteTitle').value.trim() || (editorFileTarget && editorFileTarget.item && editorFileTarget.item.name) || 'Untitled';
      draft.content = dehydrateContent($('#noteContent').innerHTML);
      draft.category = $('#editorCategory').value.trim();
      draft.tags = $('#editorTags').value.trim();
      var num = parseInt($('#editorAssignNum').value, 10);
      draft.assignedNumber = (!isNaN(num) && num > 0) ? num : null;
      openExportNoteDocDialog(draft);
    };
    $('#shareCurrent').onclick = function () {
      if (editorFileTarget && editorFileTarget.item) {
        saveEditor(true);
        if (hasNative()) window.NativeNotes.shareAttachment(editorFileTarget.item.path, editorFileTarget.item.mimeType || 'text/plain', editorFileTarget.item.name || 'file.txt');
        return;
      }
      if (!editorNote) return;
      if (editorHtmlMode) syncHtmlModeToVisual();
      shareNoteObject(
        $('#noteTitle').value.trim(),
        $('#editorDesc') ? $('#editorDesc').value.trim() : '',
        $('#noteContent').innerHTML,
        editorNote
      );
    };

    if ($('#dialogBackBtn')) $('#dialogBackBtn').onclick = goDialogBack;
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
      if (activeLockScope && activeLockScope.indexOf('mt_') === 0) {
        var st = mtUnlockState || { mode: 'pin', requireBoth: false, needPin: !!sc.hasPin, needPass: !!sc.hasPass };
        var tryType = (st.needPin && !st.pinOk) ? 'pin' : (st.needPass ? 'password' : 'pin');
        var matchedType = '';
        if (hasNative() && window.NativeNotes.verifySectionSecret) {
          if ((tryType === 'pin' ? sc.hasPin : sc.hasPass) && JSON.parse(window.NativeNotes.verifySectionSecret(activeLockScope, tryType, attempt) || '{}').ok) {
            matchedType = tryType;
          } else if (!st.requireBoth && sc.hasPin && sc.hasPass) {
            var altT = (tryType === 'pin') ? 'password' : 'pin';
            if (JSON.parse(window.NativeNotes.verifySectionSecret(activeLockScope, altT, attempt) || '{}').ok) matchedType = altT;
          }
        }
        if (matchedType && lockCallback) {
          if (matchedType === 'pin') st.pinOk = true;
          if (matchedType === 'password') st.passOk = true;
          if (st.requireBoth) {
            if (st.needPass && !st.passOk) {
              $('#lockSubtitle').textContent = 'Dedicated PIN verified. Now enter Dedicated Password.';
              $('#lockSecretInput').type = 'password';
              $('#lockSecretInput').placeholder = 'Enter Dedicated Password';
              $('#lockSecretInput').value = '';
              setTimeout(function () { $('#lockSecretInput').focus(); }, 60);
              return;
            }
            if (st.needBio && !st.bioOk) {
              $('#lockSubtitle').textContent = 'Verified. Now complete Biometric verification.';
              $('#lockInputWrap').classList.add('hidden'); $('#lockUnlockBtn').classList.add('hidden');
              if (hasNative() && window.NativeNotes.requestBiometric) window.NativeNotes.requestBiometric($('#lockTitle').textContent, 'Verify Biometric for Mini Theatre', false);
              return;
            }
          }
          lockCallback(); return;
        }
        showToast('Incorrect Dedicated ' + (tryType === 'pin' ? 'PIN' : 'Password') + '.');
        $('#lockSecretInput').value = '';
        return;
      }
      var type = hasSecCustom ? (sc.hasPin ? 'pin' : 'password') : ((lockConfig.lockMethod === 'password' && lockConfig.hasPassword) || !lockConfig.hasPin ? 'password' : 'pin');
      if (hasNative() && window.NativeNotes.verifySectionSecret) {
        var r = JSON.parse(window.NativeNotes.verifySectionSecret(activeLockScope, type, attempt));
        if (r.ok && lockCallback) { lockCallback(); return; }
        var hasAlt = hasSecCustom ? (sc.hasPin && sc.hasPass) : (lockConfig.hasPin && lockConfig.hasPassword);
        if (hasAlt) {
          var altType = (type === 'pin') ? 'password' : 'pin';
          var r2 = JSON.parse(window.NativeNotes.verifySectionSecret(activeLockScope, altType, attempt));
          if (r2.ok && lockCallback) { lockCallback(); return; }
        }
      }
      showToast('Incorrect ' + (type === 'pin' ? 'PIN' : 'Password') + '.');
      $('#lockSecretInput').value = '';
    };

    setInterval(function () { processExpiredItems(); checkThemeSchedules(); }, 1000);
  }

  function syncCalculatorDisguise() {
    var scr = $('#calcDisguiseScreen'); if (!scr) return;
    var st = (hasNative() && window.NativeNotes.getStealthState) ? JSON.parse(window.NativeNotes.getStealthState() || '{}') : { mode: 'default' };
    var active = (st.mode === 'calculator') && !calcUnlockedSession;
    var am = st.calcAuthMode || 'pin';
    scr.classList.toggle('hidden', !active);
    if (active && window.resetCalculatorInputState) window.resetCalculatorInputState();
    var showBio = active && (am === 'biometric' || am === 'bio_pin' || am === 'bio_pass') && !!lockConfig.biometricAvailable;
    var showPass = active && (am === 'password' || am === 'bio_pass');
    if ($('#calcBioBtn')) $('#calcBioBtn').classList.toggle('hidden', !showBio);
    if ($('#calcPassBtn')) $('#calcPassBtn').classList.toggle('hidden', !showPass);
    if (active && am === 'biometric' && lockConfig.biometricAvailable && !calcAutoBioFired && $('#calcBioBtn')) {
      calcAutoBioFired = true;
      setTimeout(function () { if ($('#calcBioBtn') && !calcUnlockedSession) $('#calcBioBtn').click(); }, 180);
    }
  }

  function wireCalculatorDisguise() {
    var grid = $('#calcGrid'), disp = $('#calcVal'), expr = $('#calcExpr');
    if (!grid || !disp) return;
    var cur = '0', prev = '', op = '', typedRaw = '', justEval = false;
    var bioPassedStep = false, credPassedStep = false;
    function refreshCalcDisplay() {
      disp.textContent = cur;
      if (expr) expr.textContent = prev ? (prev + ' ' + op) : '';
    }
    window.resetCalculatorInputState = function () {
      cur = '0'; prev = ''; op = ''; typedRaw = ''; justEval = false;
      bioPassedStep = false; credPassedStep = false;
      refreshCalcDisplay();
      if ($('#calcPassModalInp')) { $('#calcPassModalInp').value = ''; closeDialog(); }
    };
    window.onStealthBackgroundReset = function () {
      var st = currentStealthState();
      if (st.mode === 'calculator') {
        calcUnlockedSession = false;
        calcAutoBioFired = false;
        window.resetCalculatorInputState();
        syncCalculatorDisguise();
      }
    };
    document.addEventListener('visibilitychange', function () {
      if (document.hidden && window.onStealthBackgroundReset) window.onStealthBackgroundReset();
    });
    function completeCalcUnlock() {
      typedRaw = ''; cur = '0'; prev = ''; op = ''; justEval = false;
      bioPassedStep = false; credPassedStep = false;
      refreshCalcDisplay();
      calcUnlockedSession = true;
      syncCalculatorDisguise();
      playUiSound('unlock');
      render();
    }
    function currentStealthState() {
      return (hasNative() && window.NativeNotes.getStealthState) ? JSON.parse(window.NativeNotes.getStealthState() || '{}') : {};
    }
    function openCalcPasswordPrompt() {
      var st = currentStealthState();
      showDialog({
        icon: '&#9919;', eyebrow: 'CALCULATOR', title: 'Unlock Notes',
        body: (st.calcHint ? ('<p class="dialog-copy">Hint: ' + esc(st.calcHint) + '</p>') : '') +
              '<input class="dialog-input" id="calcPassModalInp" type="password" placeholder="Enter Password" autocomplete="off">',
        actions: [{ label: 'Cancel', onClick: closeDialog }, { label: 'Unlock', primary: true, onClick: function () {
          var v = $('#calcPassModalInp') ? $('#calcPassModalInp').value : '';
          var ok = hasNative() && window.NativeNotes.verifyCalcAuth && JSON.parse(window.NativeNotes.verifyCalcAuth('password', v) || '{}').ok;
          if (!ok) { showToast('Incorrect password.'); return; }
          closeDialog();
          credPassedStep = true;
          var stNow = currentStealthState();
          if (stNow.calcAuthMode === 'bio_pass' && stNow.calcRequireBoth && !bioPassedStep) {
            showToast('Password verified. Now verify Biometric.');
            if ($('#calcBioBtn')) $('#calcBioBtn').click();
            return;
          }
          completeCalcUnlock();
        } }]
      });
      setTimeout(function () { if ($('#calcPassModalInp')) $('#calcPassModalInp').focus(); }, 60);
    }
    if ($('#calcPassBtn')) $('#calcPassBtn').onclick = openCalcPasswordPrompt;
    if ($('#calcBioBtn')) $('#calcBioBtn').onclick = function () {
      if (hasNative() && window.NativeNotes.requestBiometric) {
        lockCallback = function () {
          bioPassedStep = true;
          var st = currentStealthState();
          if ((st.calcAuthMode === 'bio_pin' || st.calcAuthMode === 'bio_pass') && st.calcRequireBoth && !credPassedStep) {
            showToast(st.calcAuthMode === 'bio_pass' ? 'Biometric OK. Enter Password.' : 'Biometric OK. Enter PIN + =.');
            if (st.calcAuthMode === 'bio_pass') openCalcPasswordPrompt();
            return;
          }
          completeCalcUnlock();
          showToast('Unlocked.');
        };
        window.NativeNotes.requestBiometric('Verify Identity', 'Unlock workspace', false);
      }
    };
    var keys = $$('[data-ck]', grid);
    for (var i = 0; i < keys.length; i++) (function (keyEl) {
      var kCode = keyEl.getAttribute('data-ck');
      if (kCode === '=') {
        bindTapAndLongPress(keyEl, function () { handleCalcKey('='); }, function () {
          var st = currentStealthState();
          if (st.calcAuthMode === 'password' || st.calcAuthMode === 'bio_pass' || st.hasCalcPassword) openCalcPasswordPrompt();
        });
      } else {
        keyEl.onclick = function () { handleCalcKey(kCode); };
      }
    })(keys[i]);
    function handleCalcKey(k) {
      if (k === 'C') { cur = '0'; prev = ''; op = ''; typedRaw = ''; justEval = false; refreshCalcDisplay(); return; }
      if (k === 'del') {
        typedRaw = typedRaw.slice(0, -1);
        cur = cur.length > 1 ? cur.slice(0, -1) : '0';
        refreshCalcDisplay(); return;
      }
      if (k === 'neg') { cur = cur.charAt(0) === '-' ? cur.slice(1) : (cur === '0' ? '0' : ('-' + cur)); refreshCalcDisplay(); return; }
      if (k === '%') { var v = parseFloat(cur) / 100; cur = isFinite(v) ? String(v) : '0'; refreshCalcDisplay(); return; }
      if (k === '+' || k === '-' || k === '*' || k === '/') {
        if (prev && op && !justEval) {
          var r0 = evalCalcOp(parseFloat(prev), parseFloat(cur), op);
          prev = String(r0); cur = prev;
        } else { prev = cur; }
        op = k; justEval = true; typedRaw += k; refreshCalcDisplay(); return;
      }
      if (k === '=') {
        var attempt = typedRaw || cur;
        var st = currentStealthState();
        if (attempt && hasNative() && window.NativeNotes.verifyCalcCode) {
          var vr = JSON.parse(window.NativeNotes.verifyCalcCode(attempt) || '{}');
          if (vr.ok) {
            credPassedStep = true;
            if ((st.calcAuthMode === 'bio_pin' || st.calcAuthMode === 'bio_pass') && st.calcRequireBoth && !bioPassedStep) {
              typedRaw = ''; cur = '0'; prev = ''; op = ''; refreshCalcDisplay();
              showToast('Code verified. Now verify Biometric.');
              if ($('#calcBioBtn')) $('#calcBioBtn').click();
              return;
            }
            completeCalcUnlock();
            return;
          }
        }
        if (prev && op) {
          cur = String(evalCalcOp(parseFloat(prev), parseFloat(cur), op));
          prev = ''; op = ''; justEval = true;
        }
        typedRaw = ''; refreshCalcDisplay(); return;
      }
      if (k === '.') {
        typedRaw += '.';
        if (justEval) { cur = '0.'; justEval = false; }
        else if (cur.indexOf('.') < 0) cur += '.';
        refreshCalcDisplay(); return;
      }
      typedRaw += k;
      if (justEval || cur === '0') { cur = k; justEval = false; }
      else if (cur.length < 16) cur += k;
      refreshCalcDisplay();
    }
    function evalCalcOp(a, b, sym) {
      if (isNaN(a) || isNaN(b)) return 0;
      if (sym === '+') return +(a + b).toFixed(8);
      if (sym === '-') return +(a - b).toFixed(8);
      if (sym === '*') return +(a * b).toFixed(8);
      if (sym === '/') return b === 0 ? 0 : +(a / b).toFixed(8);
      return b;
    }
  }

  window.unlockCalculatorDisguiseFromNative = function () {
    calcUnlockedSession = true;
    syncCalculatorDisguise();
    render();
  };

  window.openFolderById = function (fid) {
    if (!fid) return;
    var fld = currentFolder(fid);
    if (!fld) return;
    view = 'folders';
    openFolderSafely(fld);
  };

  window.onNativeWidgetAction = function (act) {
    if (!act) return;
    if (act === 'new_note') { createContextOverride = buildActiveCreateContext(); openEditor(null, 'note'); }
    else if (act === 'new_article') { createContextOverride = buildActiveCreateContext(); openEditor(null, 'article'); }
    else if (act === 'new_folder') { quickCreateFolderFromTopPanel(); }
    else if (act === 'new_file') { quickCreateFileFromTopPanel(); }
    else if (act === 'focus_search') { view = 'notes'; render(); enterSearchMode(); if ($('#searchInput')) $('#searchInput').focus(); }
    else if (act === 'view_files') { view = 'files'; folderId = null; render(); }
  };

  function init() {
    lockStableViewportHeight();
    window.addEventListener('resize', function () {
      lockStableViewportHeight();
      setTimeout(syncVisualViewportHeight, 120);
    });
    if (window.visualViewport) {
      window.visualViewport.addEventListener('resize', syncVisualViewportHeight);
      window.visualViewport.addEventListener('scroll', syncVisualViewportHeight);
    }
    document.addEventListener('focusin', function () { setTimeout(syncVisualViewportHeight, 50); });
    document.addEventListener('focusout', function () { setTimeout(syncVisualViewportHeight, 90); });
    refreshLockConfig();
    syncCalculatorDisguise();
    var stdWholeLocked = lockConfig.sectionLocks && lockConfig.sectionLocks.std_whole;
    if (lockConfig.appLock && !sessionUnlocked.app) {
      promptUnlock('app', 'Unlock Notes', 'App Lock is enabled.', false, function () { render(); });
    } else if (stdWholeLocked && !sessionUnlocked.std_whole) {
      promptUnlock('std_whole', 'Standard Space Locked', 'Verify to enter Notes.', false, function () { render(); });
    }
    openDb(function (err) {
      if (err) { showToast(err.message); return; }
      readWorkspace(function (stored) {
        if (stored && stored.notes && stored.folders) {
          state.notes = stored.notes; state.folders = stored.folders;
          state.files = Array.isArray(stored.files) ? stored.files : [];
          state.subsections = Array.isArray(stored.subsections) ? stored.subsections : [];
          state.themes = Array.isArray(stored.themes) ? stored.themes : [];
          state.combinedThemes = Array.isArray(stored.combinedThemes) ? stored.combinedThemes : [];
          state.soundPacks = Array.isArray(stored.soundPacks) ? stored.soundPacks : [];
          state.plugins = Array.isArray(stored.plugins) ? stored.plugins : [];
          state.trackballs = Array.isArray(stored.trackballs) ? stored.trackballs : [];
          state.cursors = Array.isArray(stored.cursors) ? stored.cursors : [];
          state.mtItems = Array.isArray(stored.mtItems) ? stored.mtItems : [];
          if (stored.taxMeta) state.taxMeta = stored.taxMeta;
          if (stored.sectionTaxMeta) state.sectionTaxMeta = stored.sectionTaxMeta;
          if (stored.fmMeta) state.fmMeta = stored.fmMeta;
          if (stored.prefs) {
            state.prefs.sort = stored.prefs.sort || 'recent';
            state.prefs.theme = stored.prefs.theme || 'DARK';
            state.prefs.themeHex = stored.prefs.themeHex || DEFAULT_HEX;
            if (typeof stored.prefs.activeThemeId === 'string') state.prefs.activeThemeId = stored.prefs.activeThemeId;
            if (typeof stored.prefs.activeCombinedId === 'string') state.prefs.activeCombinedId = stored.prefs.activeCombinedId;
            if (typeof stored.prefs.activeSoundPackId === 'string') state.prefs.activeSoundPackId = stored.prefs.activeSoundPackId;
            if (typeof stored.prefs.activeTrackballId === 'string') state.prefs.activeTrackballId = stored.prefs.activeTrackballId;
            if (typeof stored.prefs.activeCursorId === 'string') state.prefs.activeCursorId = stored.prefs.activeCursorId;
            if (typeof stored.prefs.trackballThemeColor === 'boolean') state.prefs.trackballThemeColor = stored.prefs.trackballThemeColor;
            if (typeof stored.prefs.trackballSize === 'number') state.prefs.trackballSize = stored.prefs.trackballSize;
            if (typeof stored.prefs.trackballSensitivity === 'number') state.prefs.trackballSensitivity = stored.prefs.trackballSensitivity;
            if (typeof stored.prefs.cursorSize === 'number') state.prefs.cursorSize = stored.prefs.cursorSize;
            if (typeof stored.prefs.themeOpacity === 'number') state.prefs.themeOpacity = stored.prefs.themeOpacity;
            state.prefs.timeFormat = stored.prefs.timeFormat || '12h';
            state.prefs.timezone = stored.prefs.timezone || 'auto';
            state.prefs.lang = stored.prefs.lang || 'en';
            if (typeof stored.prefs.defaultMediaWidth === 'number') state.prefs.defaultMediaWidth = stored.prefs.defaultMediaWidth;
            if (typeof stored.prefs.defaultMediaHeight === 'number') state.prefs.defaultMediaHeight = stored.prefs.defaultMediaHeight;
            if (typeof stored.prefs.scrollWidth === 'number') state.prefs.scrollWidth = stored.prefs.scrollWidth;
            if (typeof stored.prefs.scrollOpacity === 'number') state.prefs.scrollOpacity = stored.prefs.scrollOpacity;
            if (typeof stored.prefs.appFullscreen === 'boolean') state.prefs.appFullscreen = stored.prefs.appFullscreen;
            if (typeof stored.prefs.notepadSeeThrough === 'boolean') state.prefs.notepadSeeThrough = stored.prefs.notepadSeeThrough;
            if (stored.prefs.sounds) state.prefs.sounds = stored.prefs.sounds;
            if (stored.prefs.themeAnim) state.prefs.themeAnim = stored.prefs.themeAnim;
            if (stored.prefs.ambience) state.prefs.ambience = stored.prefs.ambience;
          }
        }
        if (hasNative()) {
          if (window.NativeNotes.getTheme) state.prefs.theme = window.NativeNotes.getTheme() || state.prefs.theme;
          if (window.NativeNotes.getThemeHex) state.prefs.themeHex = window.NativeNotes.getThemeHex() || state.prefs.themeHex;
        }
        migrateLegacyVaultIfPresent();
        ensureSectionCounts();
        ensureTaxMetaStore();
        applyTheme(false);
        syncFullscreenMode();
        wireCalculatorDisguise();
        wireEvents();
        workspaceLoaded = true;
        window.syncFromNativeQueue();
        syncNotificationsToNative();
        syncWidgetSnapshotToNative();
        syncAmbienceDom();
        syncCalculatorDisguise();
        document.addEventListener('visibilitychange', function () {
          if (!document.hidden && workspaceLoaded && window.syncFromNativeQueue && window.syncFromNativeQueue()) {
            render();
          }
        });
        if ((!lockConfig.appLock || sessionUnlocked.app) && (!stdWholeLocked || sessionUnlocked.std_whole)) {
          checkThemeSchedules();
          render(); processExpiredItems();
        }
      });
    });
  }

  init();
})();
