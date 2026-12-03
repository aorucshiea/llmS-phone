(function () {
  if (window.__llmsSidebarV2) return;
  window.__llmsSidebarV2 = true;

  /* ---------- 样式：对齐桌面版侧栏（模型卡片 + 会话缩进列表） ---------- */
  function injectStyle() {
    if (document.getElementById('llms-sidebar-style')) return;
    var css = ''
      + '#llms-models{white-space:normal;font-family:inherit;}'
      + '#llms-models .llms-card{margin:6px 10px 10px;padding:10px 12px;background:#161617;border:1px solid #2A2A2D;border-radius:12px;}'
      + '#llms-models .llms-head{display:flex;align-items:center;gap:6px;min-width:0;}'
      + '#llms-models .llms-chev{width:22px;height:22px;flex:0 0 22px;display:flex;align-items:center;justify-content:center;'
      + 'background:transparent;border:0;border-radius:5px;color:#9A9AA0;font-size:11px;cursor:pointer;transition:transform .15s,background .15s;}'
      + '#llms-models .llms-chev:hover{background:rgba(255,255,255,.08);color:#E8E8EA;}'
      + '#llms-models .llms-chev.closed{transform:rotate(-90deg);}'
      + '#llms-models .llms-name{flex:1 1 auto;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;'
      + 'font-size:15px;font-weight:600;color:#EDEDEF;letter-spacing:-0.01em;}'
      + '#llms-models .llms-plus{width:26px;height:26px;flex:0 0 26px;display:flex;align-items:center;justify-content:center;'
      + 'background:transparent;border:0;border-radius:6px;color:#9A9AA0;font-size:19px;line-height:1;cursor:pointer;}'
      + '#llms-models .llms-plus:hover{background:rgba(255,255,255,.08);color:#E8E8EA;}'
      + '#llms-models .llms-load{height:30px;flex:0 0 auto;padding:0 12px;border:1px solid #3A3A3E;border-radius:8px;'
      + 'background:transparent;color:#E8E8EA;font-size:12px;font-weight:500;cursor:pointer;white-space:nowrap;}'
      + '#llms-models .llms-load:hover{background:rgba(255,255,255,.07);border-color:#4A4A4F;}'
      + '#llms-models .llms-load.loaded{color:#8B8B90;border-color:#2E2E31;cursor:default;background:transparent;}'
      + '#llms-models .llms-load.busy{color:#8B8B90;border-color:#2E2E31;cursor:default;}'
      + '#llms-models .llms-meta{display:flex;align-items:center;gap:6px;margin:4px 0 0 28px;font-size:11px;color:#8B8B90;'
      + 'white-space:nowrap;overflow:hidden;text-overflow:ellipsis;}'
      + '#llms-models .llms-dot{width:6px;height:6px;flex:0 0 6px;border-radius:50%;background:#6E6E73;}'
      + '#llms-models .llms-convs{margin:6px 0 0 18px;padding-left:10px;border-left:1px solid #2A2A2D;display:flex;flex-direction:column;}'
      + '#llms-models .llms-conv{display:flex;align-items:center;justify-content:space-between;gap:10px;width:100%;'
      + 'padding:8px 8px;border:0;border-radius:8px;background:transparent;color:#C9C9CD;font-size:13px;text-align:left;cursor:pointer;}'
      + '#llms-models .llms-conv:hover{background:rgba(255,255,255,.06);color:#F2F2F4;}'
      + '#llms-models .llms-conv.active{background:rgba(255,255,255,.09);color:#FFFFFF;}'
      + '#llms-models .llms-title{min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;}'
      + '#llms-models .llms-time{flex:0 0 auto;font-size:11px;color:#7E7E84;}'
      + '#llms-models .llms-empty{padding:8px;font-size:12px;color:#7E7E84;}'
      + '#llms-sidebar{white-space:normal;}'
      + '#llms-nav-chat,#llms-nav-rest{margin:4px 10px 2px;}'
      + '#llms-sidebar .llms-nav-row{display:flex;align-items:center;gap:10px;width:100%;height:40px;padding:0 10px;border:0;border-radius:9px;'
      + 'background:transparent;color:#C9C9CD;font-size:14px;text-align:left;cursor:pointer;}'
      + '#llms-sidebar .llms-nav-row:hover{background:rgba(255,255,255,.06);color:#F2F2F4;}'
      + '#llms-sidebar .llms-nav-row.active{background:rgba(255,255,255,.09);color:#FFFFFF;}'
      + '#llms-sidebar .llms-nav-ico{width:18px;height:18px;flex:0 0 18px;display:flex;align-items:center;justify-content:center;color:currentColor;}'
      + '#llms-sidebar .llms-nav-ico svg{width:18px;height:18px;}'
      + '#llms-sidebar .llms-nav-chev{margin-left:auto;font-size:10px;color:#7E7E84;}'
      + '#llms-sidebar .llms-nav-sep{height:1px;background:rgba(255,255,255,.08);margin:6px 8px;}'
      + '#llms-sidebar .llms-nav-sub{height:34px;padding-left:38px;font-size:13px;color:#B0B0B5;}';
    var st = document.createElement('style');
    st.id = 'llms-sidebar-style';
    st.textContent = css;
    document.head.appendChild(st);
  }

  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }

  function models() {
    try { return JSON.parse(window.LLMS ? LLMS.models() : '[]'); } catch (e) { return []; }
  }

  function current() {
    try { return window.LLMS ? window.LLMS.current() : ''; } catch (e) { return ''; }
  }

  /* ---------- 页面注册表（内核里的 ui.* 插件 + 外部 UI 插件） ---------- */
  function pages() {
    try { return JSON.parse(window.LLMS && LLMS.pages ? LLMS.pages() : '[]'); } catch (e) { return []; }
  }

  /* ---------- 当前工作区（空 = 全部会话） ---------- */
  function workspaceId() {
    try { return window.LLMS && LLMS.workspace ? window.LLMS.workspace() : ''; } catch (e) { return ''; }
  }

  /* ---------- 界面语言（跟随系统 / 设置里可覆盖） ---------- */
  function isZh() {
    try {
      return !(window.LLMS && LLMS.lang && LLMS.lang() === 'en');
    } catch (e) {
      return true;
    }
  }

  function T(cn, en) {
    return isZh() ? cn : en;
  }

  function rel(ts) {
    var d = Date.now() - (ts || 0);
    var m = 60000, h = 3600000, day = 86400000;
    if (d < m) return T('刚刚', 'just now');
    if (d < h) return Math.floor(d / m) + T(' 分钟前', ' min ago');
    if (d < day) return Math.floor(d / h) + T(' 小时前', ' h ago');
    if (d < 30 * day) return Math.floor(d / day) + T(' 天前', ' d ago');
    if (d < 365 * day) return Math.floor(d / (30 * day)) + T(' 个月前', ' mo ago');
    return Math.floor(d / (365 * day)) + T(' 年前', ' y ago');
  }

  /* ---------- 官方会话库（IndexedDB: LlamaUi.conversations） ---------- */
  function openDb() {
    return new Promise(function (res, rej) {
      var r = indexedDB.open('LlamaUi');
      r.onsuccess = function () { res(r.result); };
      r.onerror = function () { rej(r.error); };
    });
  }

  function loadConvs() {
    return openDb().then(function (db) {
      return new Promise(function (res, rej) {
        if (!db.objectStoreNames.contains('conversations')) { db.close(); res([]); return; }
        var req = db.transaction('conversations', 'readonly').objectStore('conversations').getAll();
        req.onsuccess = function () { db.close(); res(req.result || []); };
        req.onerror = function () { db.close(); rej(req.error); };
      });
    }).catch(function () { return []; });
  }

  function tagConv(conv, path, ws) {
    return openDb().then(function (db) {
      return new Promise(function (res) {
        var tx = db.transaction('conversations', 'readwrite');
        var rec = {};
        for (var k in conv) if (Object.prototype.hasOwnProperty.call(conv, k)) rec[k] = conv[k];
        if (path) rec.modelPath = path;
        if (ws) rec.workspaceId = ws;
        tx.objectStore('conversations').put(rec);
        tx.oncomplete = function () { db.close(); res(true); };
        tx.onerror = function () { db.close(); res(false); };
      });
    }).catch(function () { return false; });
  }

  var convs = [];
  var known = {};
  var firstLoad = true;
  var sessionStart = Date.now();
  var collapsed = {};
  var modelsOpen = false;
  var lastSig = '';

  function pollConvs() {
    loadConvs().then(function (list) {
      convs = list;
      var cur = current();
      var ws = workspaceId();
      list.forEach(function (c) {
        var prev = known[c.id];
        var touched = prev === undefined
          ? (c.lastModified || 0) > sessionStart
          : (c.lastModified || 0) > prev;
        // 新会话按当前模型和当前工作区归档；旧会话只补缺失的标签
        var needPath = cur && c.modelPath !== cur && (touched || (firstLoad && !c.modelPath));
        var needWs = ws && !c.workspaceId && (touched || firstLoad);
        if (needPath || needWs) {
          if (needPath) c.modelPath = cur;
          if (needWs) c.workspaceId = ws;
          tagConv(c, c.modelPath || '', c.workspaceId || '');
        }
        known[c.id] = c.lastModified;
      });
      firstLoad = false;
      render();
    });
  }

  function activeConvId() {
    var rows = document.querySelectorAll('[data-conversation-row]');
    for (var i = 0; i < rows.length; i++) {
      var cls = rows[i].className || '';
      if (cls.indexOf('text-foreground') >= 0 && cls.indexOf('text-foreground/75') < 0) {
        return rows[i].getAttribute('data-conversation-row') || '';
      }
    }
    return '';
  }

  function navIcon(kind) {
    var paths = {
      chat: '<path d="M21 11.5a8.5 8.5 0 0 1-8.5 8.5 8.4 8.4 0 0 1-3.8-.9L3 21l1.9-5.7A8.5 8.5 0 1 1 21 11.5z"/>',
      library: '<path d="m12 3 9 4.5-9 4.5-9-4.5L12 3z"/><path d="m3 12 9 4.5 9-4.5"/><path d="m3 16.5 9 4.5 9-4.5"/>',
      service: '<rect x="4" y="4" width="16" height="16" rx="2"/><rect x="9" y="9" width="6" height="6"/>'
        + '<path d="M9 2v2M15 2v2M9 20v2M15 20v2M2 9h2M2 15h2M20 9h2M20 15h2"/>',
      plugins: '<path d="m12 3 1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9L12 3z"/>'
        + '<path d="M5 17.5 6 20l2.5 1L6 22l-1 2.5L4 22l-2.5-1L4 20l1-2.5z"/>',
      automation: '<path d="M8 6h13M8 12h13M8 18h13"/><circle cx="3.5" cy="6" r="1"/><circle cx="3.5" cy="12" r="1"/><circle cx="3.5" cy="18" r="1"/>',
      workspace: '<path d="M4 20h16a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7l-2-2H4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2z"/>'
    };
    return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" '
      + 'stroke-linecap="round" stroke-linejoin="round">' + (paths[kind] || '') + '</svg>';
  }

  function navRow(key, label, icon, active, chev) {
    return '<button type="button" class="llms-nav-row' + (active ? ' active' : '') + '" data-nav="' + esc(key) + '">'
      + '<span class="llms-nav-ico">' + navIcon(icon) + '</span><span>' + esc(label) + '</span>'
      + (chev ? '<span class="llms-nav-chev">' + chev + '</span>' : '')
      + '</button>';
  }

  function renderNav() {
    var list = pages();
    var hasChat = false;
    for (var i = 0; i < list.length; i++) {
      if (list[i].key === 'chat') hasChat = true;
    }
    var chat = document.getElementById('llms-nav-chat');
    if (chat) {
      chat.innerHTML = hasChat
        ? navRow('chat', T('聊天', 'Chat'), 'chat', true, modelsOpen ? '▾' : '▸')
        : '';
    }
    var rest = document.getElementById('llms-nav-rest');
    if (rest) {
      var html = '<div class="llms-nav-sep"></div>';
      for (var j = 0; j < list.length; j++) {
        var p = list[j];
        if (p.key === 'chat') continue;
        if (p.kind !== 'builtin') {
          html += '<button type="button" class="llms-nav-row llms-nav-sub" data-nav="' + esc(p.key) + '">'
            + '<span>' + esc(p.title) + '</span></button>';
        } else {
          html += navRow(p.key, p.title, p.icon, false, '');
        }
      }
      rest.innerHTML = html;
    }
    var m = document.getElementById('llms-models');
    if (m) m.style.display = (hasChat && modelsOpen) ? '' : 'none';
  }

  function ensureSection() {
    var aside = document.querySelector('aside');
    if (!aside) return null;
    var recent = aside.querySelector('[data-sidebar-slot="recent"]');
    if (recent) recent.style.display = 'none';
    var wrap = document.getElementById('llms-sidebar');
    if (!wrap) {
      var host = recent ? recent.parentElement : aside;
      wrap = document.createElement('div');
      wrap.id = 'llms-sidebar';
      wrap.innerHTML = '<div id="llms-nav-chat"></div>'
        + '<div id="llms-models"><div id="llms-model-cards"></div></div>'
        + '<div id="llms-nav-rest"></div>';
      if (recent) host.insertBefore(wrap, recent); else host.appendChild(wrap);
    }
    if (!document.getElementById('llms-model-cards')) {
      var m = document.getElementById('llms-models');
      if (m) m.innerHTML = '<div id="llms-model-cards"></div>';
    }
    renderNav();
    return wrap;
  }

  function cardHtml(m, cur, activeId) {
    var active = m.path === cur;
    var isCollapsed = !!collapsed[m.path];
    var ws = workspaceId();
    var cardConvs = convs.filter(function (c) {
      if (ws && c.workspaceId !== ws) return false;
      return (c.modelPath || '') === m.path;
    }).sort(function (a, b) { return (b.lastModified || 0) - (a.lastModified || 0); });
    var convHtml = '';
    cardConvs.forEach(function (c) {
      convHtml += '<button type="button" class="llms-conv' + (c.id === activeId ? ' active' : '') + '" '
        + 'data-conv="' + esc(c.id) + '">'
        + '<span class="llms-title">' + esc(c.name || T('未命名会话', 'Untitled chat')) + '</span>'
        + '<span class="llms-time">' + esc(rel(c.lastModified)) + '</span></button>';
    });
    if (!cardConvs.length) {
      convHtml = '<div class="llms-empty">' + (ws
        ? T('当前工作区还没有会话', 'No chats in this workspace yet')
        : T('还没有会话', 'No chats yet')) + '</div>';
    }
    return '<div class="llms-card" data-path="' + esc(m.path) + '">'
      + '<div class="llms-head">'
      + '<button type="button" class="llms-chev' + (isCollapsed ? ' closed' : '') + '" data-toggle="' + esc(m.path) + '">▼</button>'
      + '<span class="llms-name">' + esc(m.name) + '</span>'
      + '<button type="button" class="llms-plus" data-new="' + esc(m.path) + '">＋</button>'
      + '<button type="button" class="llms-load' + (active ? ' loaded' : '') + '" data-load="' + esc(m.path) + '">'
      + (active ? T('已加载', 'Loaded') : T('加载', 'Load')) + '</button></div>'
      + '<div class="llms-meta"><span class="llms-dot"></span>' + esc(m.meta) + '</div>'
      + (isCollapsed ? '' : '<div class="llms-convs">' + convHtml + '</div>')
      + '</div>';
  }

  function render() {
    var sec = ensureSection();
    if (!sec) return;
    var host = sec.querySelector('#llms-model-cards');
    if (!host) return;

    var cur = current();
    var list = models();
    var activeId = activeConvId();
    var paths = {};
    list.forEach(function (m) { paths[m.path] = true; });
    // 会话所属模型已被删除时，仍把会话显示出来
    convs.forEach(function (c) {
      var p = c.modelPath || '';
      if (p && !paths[p]) {
        paths[p] = true;
        list.push({ name: p.split('/').pop().replace(/\.gguf$/i, ''), path: p, meta: T('模型文件已不存在', 'Model file missing'), missing: true });
      }
    });

    var sig = JSON.stringify(list) + '|' + cur + '|' + activeId + '|' + workspaceId() + '|' + JSON.stringify(collapsed) + '|'
      + JSON.stringify(convs.map(function (c) { return [c.id, c.name, c.lastModified, c.modelPath, c.workspaceId]; }));
    if (sig === lastSig && host.children.length) return;
    lastSig = sig;

    var html = '';
    list.forEach(function (m) { html += cardHtml(m, cur, activeId); });
    if (!list.length) {
      html = '<div class="llms-empty" style="padding:10px 16px;font-size:12px;color:#7E7E84;">'
        + T('还没有模型，去「设置」里选择 GGUF 或在线下载。',
            'No models yet. Pick a GGUF in Settings or download one.')
        + '</div>';
    }
    host.innerHTML = html;
  }

  function clickNewChat() {
    var btns = document.querySelectorAll('aside button');
    for (var i = 0; i < btns.length; i++) {
      if ((btns[i].textContent || '').trim() === 'New chat') {
        btns[i].click();
        return true;
      }
    }
    return false;
  }

  /* ---------- 把 App 设置入口放进官方 Settings 页面 ---------- */
  function leafByText(txt) {
    var all = document.querySelectorAll('span,div,p');
    for (var i = 0; i < all.length; i++) {
      var el = all[i];
      if (el.children.length) continue;
      if ((el.textContent || '').trim() === txt) return el;
    }
    return null;
  }

  function clickableRow(el) {
    var n = el;
    while (n && n !== document.body) {
      var tag = n.tagName;
      var role = n.getAttribute ? n.getAttribute('role') : null;
      if (tag === 'A' || tag === 'BUTTON' || role === 'button') return n;
      n = n.parentElement;
    }
    return el.parentElement;
  }

  function replaceLeafText(root, from, to) {
    var all = root.querySelectorAll('span,div,p');
    for (var i = 0; i < all.length; i++) {
      var el = all[i];
      if (el.children.length) continue;
      if ((el.textContent || '').trim() === from) {
        el.textContent = to;
        return true;
      }
    }
    return false;
  }

  function injectSettingsEntry() {
    if (document.getElementById('llms-settings-entry')) return;
    var general = leafByText('General');
    if (!general) return;
    var row = clickableRow(general);
    if (!row || !row.parentElement) return;

    var clone = row.cloneNode(true);
    clone.id = 'llms-settings-entry';
    if (clone.tagName === 'A') clone.removeAttribute('href');
    if (!replaceLeafText(clone, 'General', 'llmS-phone')) return;
    clone.addEventListener('click', function (e) {
      e.preventDefault();
      e.stopPropagation();
      try { window.LLMS.openSettings(); } catch (err) {}
    }, true);
    row.parentElement.insertBefore(clone, row.nextSibling);
  }

  setInterval(injectSettingsEntry, 800);

  function newChatFor(path) {
    if (path && path !== current()) {
      try { sessionStorage.setItem('llmsNewChatAfterModel', path); } catch (e) {}
      try { window.LLMS.loadModel(path); } catch (e) {}
      return;
    }
    clickNewChat();
  }

  function openConv(id) {
    if (!id) return;
    var el = document.querySelector('[data-conversation-row="' + String(id).replace(/"/g, '\\"') + '"]');
    if (!el) return;
    el.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, view: window }));
  }

  document.addEventListener('click', function (e) {
    var t = e.target;
    if (!t || !t.closest) return;
    var nav = t.closest('[data-nav]');
    if (nav) {
      var key = nav.getAttribute('data-nav');
      if (key === 'chat') {
        modelsOpen = !modelsOpen;
        renderNav();
      } else {
        try { window.LLMS.openPage(key); } catch (err) {}
      }
      return;
    }
    var load = t.closest('[data-load]');
    if (load) {
      var p = load.getAttribute('data-load');
      if (p === current()) return;
      load.textContent = T('切换中…', 'Switching…');
      load.classList.add('busy');
      try { window.LLMS.loadModel(p); } catch (err) {}
      return;
    }
    var plus = t.closest('[data-new]');
    if (plus) {
      newChatFor(plus.getAttribute('data-new'));
      return;
    }
    var chev = t.closest('[data-toggle]');
    if (chev) {
      var cp = chev.getAttribute('data-toggle');
      collapsed[cp] = !collapsed[cp];
      lastSig = '';
      render();
      return;
    }
    var conv = t.closest('[data-conv]');
    if (conv) {
      openConv(conv.getAttribute('data-conv'));
    }
  }, true);

  function boot() {
    injectStyle();
    if (ensureSection()) {
      pollConvs();
    } else {
      setTimeout(boot, 300);
      return;
    }
    injectSettingsEntry();
    try {
      var pending = sessionStorage.getItem('llmsNewChatAfterModel');
      if (pending) {
        sessionStorage.removeItem('llmsNewChatAfterModel');
        var tries = 0;
        var t = setInterval(function () {
          if (clickNewChat() || ++tries > 20) clearInterval(t);
        }, 400);
      }
    } catch (e) {}
  }
  boot();

  setInterval(function () {
    if (!document.getElementById('llms-sidebar')) {
      lastSig = '';
      injectStyle();
      ensureSection();
    }
    pollConvs();
  }, 2000);

  window.llmsRefresh = function () {
    lastSig = '';
    renderNav();
    pollConvs();
  };
})();
