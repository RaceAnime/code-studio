/* global LANGUAGES, detectLangId, CodeMirror, Terminal, FitAddon */
(function () {
  const api = window.dayCoder;
  let cm = null;
  let term = null;
  let fitAddon = null;
  let fallbackTermEl = null;
  let runtimeStatus = { bundled: {}, local: {} };
  let sidebarMode = 'explorer';
  let openFolderPath = null;
  let folderEntries = [];
  let running = false;
  let fontSize = 14;
  let runMode = 'auto';
  let termLineBuf = '';
  let preRunStdinLines = [];
  let loadingContent = false;

  let files = [
    makeStarterFile('c'),
    makeStarterFile('python'),
    makeStarterFile('javascript'),
    makeStarterFile('html'),
    makeStarterFile('sql')
  ];
  let activeId = files[0].id;

  function showErr(msg) {
    const el = document.getElementById('error-banner');
    if (el) { el.textContent = msg; el.classList.remove('hidden'); }
  }
  window.addEventListener('error', (e) => showErr('Error: ' + (e.message || e.error)));
  window.addEventListener('unhandledrejection', (e) => showErr('Promise error: ' + (e.reason && e.reason.message || e.reason)));

  function uid() {
    return 'f_' + Math.random().toString(36).slice(2, 10) + Date.now().toString(36);
  }

  function makeStarterFile(langId) {
    const lang = LANGUAGES.find(l => l.id === langId) || LANGUAGES[0];
    return { id: uid(), name: lang.defaultFile, langId: lang.id, path: null, content: lang.template, dirty: false };
  }

  function getActive() { return files.find(f => f.id === activeId) || files[0]; }
  function getLang(langId) { return LANGUAGES.find(l => l.id === langId) || LANGUAGES[0]; }

  function cmModeFor(langId) {
    switch (langId) {
      case 'c': return 'text/x-csrc';
      case 'cpp': return 'text/x-c++src';
      case 'java': return 'text/x-java';
      case 'python': return 'python';
      case 'javascript': return 'javascript';
      case 'typescript': return 'text/typescript';
      case 'json': return { name: 'javascript', json: true };
      case 'html': return 'htmlmixed';
      case 'sql': return 'text/x-sql';
      case 'go': return 'go';
      case 'rust': return 'rust';
      case 'bash': return 'shell';
      default: return 'text/plain';
    }
  }

  function getEditorText() {
    if (cm) return cm.getValue();
    return document.getElementById('code-textarea').value;
  }

  function setEditorText(txt, langId) {
    loadingContent = true;
    if (cm) {
      cm.setOption('mode', cmModeFor(langId));
      cm.setValue(txt || '');
      cm.clearHistory();
      cm.refresh();
    } else {
      document.getElementById('code-textarea').value = txt || '';
    }
    loadingContent = false;
  }

  function persistWorkspace() {
    const f = getActive();
    if (f) f.content = getEditorText();
    if (api && api.saveWorkspace) api.saveWorkspace({ files, activeId, fontSize, runMode });
  }

  // ---- CodeMirror 5 Editor (zero workers, zero file:// bugs, 100% reliable typing!) ----
  function initEditor() {
    const ta = document.getElementById('code-textarea');
    try {
      if (typeof window.CodeMirror !== 'function') throw new Error('CodeMirror missing');
      cm = CodeMirror.fromTextArea(ta, {
        theme: 'daycoder',
        mode: cmModeFor(getActive().langId),
        lineNumbers: true,
        styleActiveLine: true,
        matchBrackets: true,
        autoCloseBrackets: true,
        indentUnit: 4,
        tabSize: 4,
        indentWithTabs: false,
        smartIndent: true,
        electricChars: true,
        lineWrapping: false,
        extraKeys: {
          'Tab': (instance) => {
            if (instance.somethingSelected()) {
              instance.indentSelection('add');
            } else {
              const cur = instance.getCursor();
              const spaces = 4 - (cur.ch % 4);
              instance.replaceSelection(' '.repeat(spaces), 'end');
            }
          },
          'Shift-Tab': (instance) => instance.indentSelection('subtract'),
          'Ctrl-/': 'toggleComment',
          'Cmd-/': 'toggleComment',
          'F5': () => runActiveFile(),
          'Ctrl-Enter': () => runActiveFile(),
          'Cmd-Enter': () => runActiveFile(),
          'Ctrl-S': () => saveActiveFile(),
          'Cmd-S': () => saveActiveFile(),
          'Shift-Alt-F': () => formatActiveFile(),
          'Enter': (instance) => {
            const cur = instance.getCursor();
            const line = instance.getLine(cur.line);
            const before = line.slice(0, cur.ch);
            const after = line.slice(cur.ch);
            const b = before.trimEnd().slice(-1);
            const a = after.trimStart().slice(0, 1);
            const base = (line.match(/^\s*/) || [''])[0];
            if ((b === '{' && a === '}') || (b === '(' && a === ')') || (b === '[' && a === ']')) {
              const mid = base + '    ';
              instance.replaceSelection('\n' + mid + '\n' + base, 'end');
              instance.setCursor({ line: cur.line + 1, ch: mid.length });
            } else {
              const open = (b === '{' || b === '(' || b === '[' || b === ':');
              instance.replaceSelection('\n' + base + (open ? '    ' : ''), 'end');
            }
          }
        }
      });
      cm.on('change', () => {
        if (loadingContent) return;
        const f = getActive();
        if (f && !f.dirty) { f.dirty = true; renderTabs(); }
        clearTimeout(cm._st);
        cm._st = setTimeout(() => persistWorkspace(), 600);
      });
      cm.on('cursorActivity', () => {
        const cur = cm.getCursor();
        document.getElementById('sb-pos').textContent = `Ln ${cur.line + 1}, Col ${cur.ch + 1}`;
      });
      document.getElementById('editor-wrap').addEventListener('click', (e) => {
        if (e.target.id === 'editor-wrap') cm.focus();
      });
      applyFontSize();
    } catch (e) {
      showErr('Loaded fallback editor: ' + e.message);
      ta.addEventListener('input', () => {
        const f = getActive();
        if (f) { f.content = ta.value; f.dirty = true; }
      });
    }
  }

  function applyFontSize() {
    document.getElementById('sb-font').textContent = fontSize + 'px';
    if (cm) {
      cm.getWrapperElement().style.fontSize = fontSize + 'px';
      cm.refresh();
    } else {
      document.getElementById('code-textarea').style.fontSize = fontSize + 'px';
    }
  }

  function formatActiveFile() {
    if (!cm) return;
    const f = getActive();
    if (f && f.langId === 'json') {
      try {
        cm.setValue(JSON.stringify(JSON.parse(cm.getValue()), null, 2));
        return;
      } catch (e) {
        termWrite(`\r\n\x1b[38;2;239;68;68mJSON Format Error: ${e.message}\x1b[0m\r\n`);
        return;
      }
    }
    const total = cm.lineCount();
    cm.operation(() => {
      for (let i = 0; i < total; i++) cm.indentLine(i, 'smart');
    });
  }

  // ---- Unified Interactive Terminal (single surface — NO separate input box!) ----
  function termWrite(str) {
    if (term) {
      term.write(str);
    } else if (fallbackTermEl) {
      fallbackTermEl.value += str.replace(/\x1b\[[0-9;]*m/g, '').replace(/\r\n/g, '\n');
      fallbackTermEl.scrollTop = fallbackTermEl.scrollHeight;
    }
  }

  function termClear() {
    termLineBuf = '';
    preRunStdinLines = [];
    if (term) term.clear();
    else if (fallbackTermEl) fallbackTermEl.value = '';
  }

  function initTerminal() {
    const host = document.getElementById('xterm-host');
    try {
      if (typeof window.Terminal !== 'function') throw new Error('xterm missing');
      term = new Terminal({
        cursorBlink: true,
        cursorStyle: 'bar',
        fontFamily: "Consolas, 'Cascadia Mono', 'Courier New', monospace",
        fontSize: 13,
        lineHeight: 1.35,
        convertEol: true,
        theme: {
          background: '#06111a',
          foreground: '#e6f4f8',
          cursor: '#22d3ee',
          selectionBackground: 'rgba(34,211,238,0.28)',
          black: '#0f172a',
          red: '#ef4444',
          green: '#34d399',
          yellow: '#fbbf24',
          blue: '#38bdf8',
          magenta: '#c084fc',
          cyan: '#22d3ee',
          white: '#e6f4f8'
        }
      });
      if (window.FitAddon && window.FitAddon.FitAddon) {
        fitAddon = new FitAddon.FitAddon();
        term.loadAddon(fitAddon);
      }
      term.open(host);
      if (fitAddon) fitAddon.fit();

      termWrite('\x1b[38;2;34;211;238mDay Coder Unified Terminal\x1b[0m — Full GCC/G++ (C17/C++20), Python 3.12, Node.js, SQLite3 bundled offline.\r\n');
      termWrite('\x1b[38;2;126;160;174mPress F5 or ▶ Run. Output & live stdin happen right here in one terminal.\x1b[0m\r\n\r\n');

      term.onData((data) => {
        if (data === '\x03') {
          if (running) { termWrite('^C\r\n'); api && api.stopRun(); }
          else { termLineBuf = ''; termWrite('^C\r\n'); }
          return;
        }
        for (let i = 0; i < data.length; i++) {
          const ch = data[i];
          if (ch === '\r' || ch === '\n') {
            termWrite('\r\n');
            if (running) api && api.sendStdin(termLineBuf);
            else preRunStdinLines.push(termLineBuf);
            termLineBuf = '';
          } else if (ch === '\x7f' || ch === '\b') {
            if (termLineBuf.length > 0) {
              termLineBuf = termLineBuf.slice(0, -1);
              termWrite('\b \b');
            }
          } else if (ch >= ' ') {
            termLineBuf += ch;
            termWrite(ch);
          }
        }
      });
      host.addEventListener('click', () => term && term.focus());
      window.addEventListener('resize', () => fitAddon && fitAddon.fit());
    } catch (e) {
      showErr('Loaded fallback terminal: ' + e.message);
      fallbackTermEl = document.createElement('textarea');
      fallbackTermEl.className = 'fallback-term';
      fallbackTermEl.placeholder = 'Day Coder Terminal — output & stdin live here.';
      fallbackTermEl.addEventListener('keydown', (ev) => {
        if (ev.key === 'Enter' && running) {
          const lines = fallbackTermEl.value.split('\n');
          const last = lines[lines.length - 1] || '';
          api && api.sendStdin(last);
        }
      });
      host.innerHTML = '';
      host.appendChild(fallbackTermEl);
    }

    if (api) {
      api.onTermData(({ text, isError }) => {
        const norm = (text || '').replace(/\r?\n/g, '\r\n');
        termWrite(isError ? `\x1b[38;2;239;68;68m${norm}\x1b[0m` : norm);
      });
      api.onRunDone(({ engine, elapsedMs, code }) => {
        running = false;
        updateRunButtons();
        const statusTxt = `${engine} · ${elapsedMs} ms · exit ${code}`;
        document.getElementById('engine-label').textContent = statusTxt;
        termWrite(`\r\n\x1b[38;2;100;116;139m[${statusTxt}]\x1b[0m\r\n`);
      });
    }
  }

  function updateRunButtons() {
    document.getElementById('btn-run').classList.toggle('hidden', running);
    document.getElementById('btn-stop').classList.toggle('hidden', !running);
  }

  function switchPanelTab(tabName) {
    document.querySelectorAll('.ptab').forEach(b => b.classList.toggle('active', b.dataset.ptab === tabName));
    document.getElementById('terminal-pane').classList.toggle('active', tabName === 'terminal');
    document.getElementById('preview-pane').classList.toggle('active', tabName === 'preview');
    if (tabName === 'terminal' && fitAddon) setTimeout(() => fitAddon.fit(), 30);
  }

  function runActiveFile() {
    const f = getActive();
    if (!f) return;
    const code = getEditorText();
    f.content = code;
    persistWorkspace();

    if (f.langId === 'html') {
      document.getElementById('html-preview').srcdoc = code;
      switchPanelTab('preview');
      document.getElementById('engine-label').textContent = 'Live HTML/CSS/JS Preview';
      return;
    }

    switchPanelTab('terminal');
    const preStdin = preRunStdinLines.join('\n') + (termLineBuf ? (preRunStdinLines.length ? '\n' : '') + termLineBuf : '');
    termClear();
    running = true;
    updateRunButtons();
    document.getElementById('engine-label').textContent = 'Running…';
    if (term) term.focus();
    else if (fallbackTermEl) fallbackTermEl.focus();

    if (api && api.runCode) api.runCode({ langId: f.langId, code, mode: runMode, preStdin });
  }

  function openTab(id) {
    const cur = getActive();
    if (cur && cur.id !== id) cur.content = getEditorText();
    const f = files.find(x => x.id === id);
    if (!f) return;
    activeId = f.id;
    document.getElementById('active-file-pill').textContent = f.name;
    document.getElementById('sb-lang').value = f.langId;
    setEditorText(f.content, f.langId);
    updateRuntimeBadge();
    renderTabs();
    renderSidebar();
    if (cm) cm.focus();
    else document.getElementById('code-textarea').focus();
  }

  async function saveActiveFile() {
    const f = getActive();
    if (!f || !api) return;
    const content = getEditorText();
    f.content = content;
    const saved = await api.saveFile({ filePath: f.path, defaultName: f.name, content });
    if (saved) {
      f.path = saved.path;
      f.name = saved.name;
      f.langId = detectLangId(f.name);
      f.dirty = false;
      if (cm) cm.setOption('mode', cmModeFor(f.langId));
      document.getElementById('active-file-pill').textContent = f.name;
      renderTabs();
      renderSidebar();
      persistWorkspace();
    }
  }

  function updateRuntimeBadge() {
    const f = getActive();
    if (!f) return;
    const el = document.getElementById('sb-runtime');
    const bundled = runtimeStatus.bundled || {};
    const local = runtimeStatus.local || {};
    if (runMode === 'online' && !['html', 'json'].includes(f.langId)) {
      const onlineLabel = f.langId === 'go' ? 'go.dev' : (f.langId === 'rust' ? 'rust-lang' : 'Wandbox/Godbolt');
      el.textContent = `☁ Online (${onlineLabel})`;
      el.className = 'sb-badge online';
      return;
    }
    if (f.langId === 'c' && bundled.gcc) { el.textContent = '● Bundled GCC (Full C, Offline)'; el.className = 'sb-badge'; }
    else if (f.langId === 'cpp' && bundled.gpp) { el.textContent = '● Bundled G++ (Full C++, Offline)'; el.className = 'sb-badge'; }
    else if (f.langId === 'python' && bundled.python) { el.textContent = '● Bundled Python 3.12 (Offline)'; el.className = 'sb-badge'; }
    else if (f.langId === 'javascript') { el.textContent = '● Built-in Node.js (Offline)'; el.className = 'sb-badge'; }
    else if (f.langId === 'sql' && bundled.sqlite) { el.textContent = '● Bundled SQLite 3 (Offline)'; el.className = 'sb-badge'; }
    else if (f.langId === 'html') { el.textContent = '● Live Preview (Offline)'; el.className = 'sb-badge'; }
    else if (f.langId === 'json') { el.textContent = '● Built-in JSON (Offline)'; el.className = 'sb-badge'; }
    else if (local[f.langId]) { el.textContent = '● Local Compiler (Offline)'; el.className = 'sb-badge'; }
    else { el.textContent = '☁ Online Compiler (Ready)'; el.className = 'sb-badge online'; }
  }

  function renderTabs() {
    const bar = document.getElementById('tabs-bar');
    bar.innerHTML = '';
    files.forEach(f => {
      const lang = getLang(f.langId);
      const t = document.createElement('div');
      t.className = 'tab' + (f.id === activeId ? ' active' : '');
      t.innerHTML = `<span class="sb-dot" style="background:${lang.accent}"></span><span>${f.name}${f.dirty ? ' ●' : ''}</span>`;
      if (files.length > 1) {
        const cl = document.createElement('span');
        cl.className = 'tab-close';
        cl.textContent = '×';
        cl.onclick = (e) => {
          e.stopPropagation();
          const idx = files.findIndex(x => x.id === f.id);
          files.splice(idx, 1);
          if (activeId === f.id) openTab(files[Math.max(0, idx - 1)].id);
          else renderTabs();
          persistWorkspace();
        };
        t.appendChild(cl);
      }
      t.onclick = () => openTab(f.id);
      bar.appendChild(t);
    });
  }

  function renderSidebar() {
    const body = document.getElementById('sidebar-body');
    const title = document.getElementById('sidebar-title');
    body.innerHTML = '';

    if (sidebarMode === 'templates') {
      title.textContent = 'NEW LANGUAGE';
      LANGUAGES.forEach(l => {
        const isOffline = l.bundled || runtimeStatus.local[l.id];
        const row = document.createElement('div');
        row.className = 'sb-item';
        row.innerHTML = `<span class="sb-dot" style="background:${l.accent}"></span><span class="sb-item-name">${l.label} (${l.defaultFile})</span><span class="sb-tag ${isOffline ? '' : 'online'}">${isOffline ? 'OFFLINE' : 'ONLINE'}</span>`;
        row.onclick = () => {
          const nf = makeStarterFile(l.id);
          files.push(nf);
          openTab(nf.id);
          persistWorkspace();
        };
        body.appendChild(row);
      });
      return;
    }

    title.textContent = openFolderPath ? openFolderPath.split(/[\\/]/).pop().toUpperCase() : 'WORKSPACE';
    if (openFolderPath && folderEntries.length) {
      folderEntries.forEach(ent => {
        if (ent.isDir) return;
        const row = document.createElement('div');
        row.className = 'sb-item';
        row.innerHTML = `<span class="sb-item-name">${ent.name}</span>`;
        row.onclick = async () => {
          const existing = files.find(x => x.path === ent.path);
          if (existing) { openTab(existing.id); return; }
          const data = await api.readFile(ent.path);
          if (!data) return;
          const nf = { id: uid(), name: data.name, path: data.path, langId: detectLangId(data.name), content: data.content, dirty: false };
          files.push(nf);
          openTab(nf.id);
        };
        body.appendChild(row);
      });
      const sep = document.createElement('div');
      sep.style.cssText = 'height:1px;background:var(--border);margin:8px 0;';
      body.appendChild(sep);
    }

    files.forEach(f => {
      const lang = getLang(f.langId);
      const row = document.createElement('div');
      row.className = 'sb-item' + (f.id === activeId ? ' active' : '');
      row.innerHTML = `<span class="sb-dot" style="background:${lang.accent}"></span><span class="sb-item-name">${f.name}</span>`;
      row.onclick = () => openTab(f.id);
      body.appendChild(row);
    });
  }

  function showRuntimesModal() {
    const list = document.getElementById('runtimes-list');
    list.innerHTML = '';
    const b = runtimeStatus.bundled || {};
    const l = runtimeStatus.local || {};
    const rows = [
      ['C (Full GCC · w64devkit win64)', b.gcc || l.c, b.gcc ? 'Bundled Offline' : (l.c ? 'Local GCC' : 'Online')],
      ['C++ (Full G++ C++20 · w64devkit)', b.gpp || l.cpp, b.gpp ? 'Bundled Offline' : (l.cpp ? 'Local G++' : 'Online')],
      ['Python 3.12 (embed amd64)', b.python || l.python, b.python ? 'Bundled Offline' : (l.python ? 'Local Python' : 'Online')],
      ['JavaScript (Node.js built-in)', true, 'Bundled Offline'],
      ['SQL (SQLite 3 win64)', b.sqlite || l.sql, b.sqlite ? 'Bundled Offline' : (l.sql ? 'Local SQLite' : 'Online')],
      ['HTML / CSS / JS Preview', true, 'Built-in Offline'],
      ['JSON Validator / Formatter', true, 'Built-in Offline'],
      ['Java (OpenJDK 21 / local javac)', l.java, l.java ? 'Local Offline' : 'Online (Wandbox)'],
      ['Go 1.24', l.go, l.go ? 'Local Offline' : 'Online (Wandbox)'],
      ['Rust', l.rust, l.rust ? 'Local Offline' : 'Online (Wandbox)'],
      ['TypeScript', false, 'Online (Wandbox)'],
      ['Bash', l.bash, l.bash ? 'Local Offline' : 'Online (Wandbox)']
    ];
    rows.forEach(([name, offline, badge]) => {
      const div = document.createElement('div');
      div.className = 'rt-row';
      div.innerHTML = `<span>${name}</span><span class="${offline ? 'rt-ok' : 'rt-cloud'}">${badge}</span>`;
      list.appendChild(div);
    });
    document.getElementById('runtimes-modal').classList.remove('hidden');
  }

  // ---- Wire UI ----
  const sbLang = document.getElementById('sb-lang');
  LANGUAGES.forEach(l => {
    const opt = document.createElement('option');
    opt.value = l.id;
    opt.textContent = l.label;
    sbLang.appendChild(opt);
  });
  sbLang.onchange = () => {
    const f = getActive();
    if (!f) return;
    f.langId = sbLang.value;
    if (cm) cm.setOption('mode', cmModeFor(f.langId));
    updateRuntimeBadge();
    renderTabs();
    renderSidebar();
  };

  document.getElementById('mode-select').onchange = (e) => { runMode = e.target.value; updateRuntimeBadge(); persistWorkspace(); };
  document.getElementById('btn-run').onclick = runActiveFile;
  document.getElementById('btn-stop').onclick = () => api && api.stopRun();
  document.getElementById('btn-save').onclick = saveActiveFile;
  document.getElementById('btn-format').onclick = formatActiveFile;
  document.getElementById('btn-comment').onclick = () => cm && cm.execCommand('toggleComment');
  document.getElementById('btn-find').onclick = () => cm && cm.execCommand('find');
  document.getElementById('btn-term-clear').onclick = termClear;
  document.getElementById('btn-term-copy').onclick = () => {
    if (term) { term.selectAll(); document.execCommand('copy'); term.clearSelection(); }
    else if (fallbackTermEl) { fallbackTermEl.select(); document.execCommand('copy'); }
  };
  document.getElementById('btn-new-file').onclick = () => {
    const f = makeStarterFile(getActive()?.langId || 'c');
    files.push(f);
    openTab(f.id);
    persistWorkspace();
  };
  document.getElementById('btn-runtimes').onclick = showRuntimesModal;
  document.getElementById('act-runtimes').onclick = showRuntimesModal;
  document.getElementById('modal-close').onclick = () => document.getElementById('runtimes-modal').classList.add('hidden');
  document.getElementById('act-github').onclick = () => api && api.openExternal('https://github.com/RaceAnime/day-coder');

  document.getElementById('sb-font-dn').onclick = () => { fontSize = Math.max(10, fontSize - 1); applyFontSize(); persistWorkspace(); };
  document.getElementById('sb-font-up').onclick = () => { fontSize = Math.min(26, fontSize + 1); applyFontSize(); persistWorkspace(); };

  document.querySelectorAll('.act-btn[data-panel]').forEach(b => {
    b.onclick = () => {
      document.querySelectorAll('.act-btn[data-panel]').forEach(x => x.classList.remove('active'));
      b.classList.add('active');
      sidebarMode = b.dataset.panel;
      renderSidebar();
    };
  });

  document.getElementById('act-open-file').onclick = async () => {
    if (!api) return;
    const data = await api.openFile();
    if (!data) return;
    const nf = { id: uid(), name: data.name, path: data.path, langId: detectLangId(data.name), content: data.content, dirty: false };
    files.push(nf);
    openTab(nf.id);
    persistWorkspace();
  };

  document.getElementById('act-open-folder').onclick = async () => {
    if (!api) return;
    const dir = await api.openFolder();
    if (!dir) return;
    openFolderPath = dir;
    folderEntries = await api.listDir(dir);
    sidebarMode = 'explorer';
    renderSidebar();
  };

  document.querySelectorAll('.ptab').forEach(b => b.onclick = () => switchPanelTab(b.dataset.ptab));

  // Resizable splitter
  const splitter = document.getElementById('splitter');
  const bottom = document.getElementById('bottom-panel');
  let dragging = false;
  splitter.addEventListener('mousedown', () => { dragging = true; });
  window.addEventListener('mousemove', (e) => {
    if (!dragging) return;
    const h = Math.max(110, Math.min(window.innerHeight - 200, window.innerHeight - e.clientY - 24));
    bottom.style.height = h + 'px';
    if (fitAddon) fitAddon.fit();
  });
  window.addEventListener('mouseup', () => { dragging = false; });

  // Safe boot — editor & terminal ALWAYS initialize and accept typing immediately!
  (async () => {
    initEditor();
    initTerminal();
    openTab(activeId);
    try {
      if (api) {
        const saved = await api.loadWorkspace();
        if (saved && Array.isArray(saved.files) && saved.files.length) {
          files = saved.files;
          activeId = saved.activeId || files[0].id;
          if (saved.fontSize) { fontSize = saved.fontSize; applyFontSize(); }
          if (saved.runMode) { runMode = saved.runMode; document.getElementById('mode-select').value = runMode; }
          openTab(activeId);
        }
        runtimeStatus = await api.getRuntimes();
        updateRuntimeBadge();
        renderSidebar();
      }
    } catch (e) {
      showErr('Startup warning: ' + e.message);
    }
  })();
})();
