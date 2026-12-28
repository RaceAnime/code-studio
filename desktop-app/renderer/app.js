/* global LANGUAGES, detectLangId, Terminal, FitAddon, require */
(function () {
  const api = window.dayCoder;
  let editor = null;
  let term = null;
  let fitAddon = null;
  let runtimeStatus = { bundled: {}, local: {} };
  let sidebarMode = 'explorer';
  let openFolderPath = null;
  let folderEntries = [];
  let running = false;
  let fontSize = 14;
  let runMode = 'auto';
  let termLineBuf = '';
  let preRunStdinLines = [];

  let files = [
    makeStarterFile('c'),
    makeStarterFile('python'),
    makeStarterFile('javascript'),
    makeStarterFile('html'),
    makeStarterFile('sql')
  ];
  let activeId = files[0].id;
  const models = new Map();

  function uid() {
    return 'f_' + Math.random().toString(36).slice(2, 10) + Date.now().toString(36);
  }

  function makeStarterFile(langId) {
    const lang = LANGUAGES.find(l => l.id === langId) || LANGUAGES[0];
    return {
      id: uid(),
      name: lang.defaultFile,
      langId: lang.id,
      path: null,
      content: lang.template,
      dirty: false
    };
  }

  function getActive() {
    return files.find(f => f.id === activeId) || files[0];
  }

  function getLang(langId) {
    return LANGUAGES.find(l => l.id === langId) || LANGUAGES[0];
  }

  function persistWorkspace() {
    const f = getActive();
    if (f && editor && models.has(f.id)) {
      f.content = models.get(f.id).getValue();
    }
    api.saveWorkspace({ files, activeId, fontSize, runMode });
  }

  // ---- Terminal (single unified interactive surface — NO separate input bar!) ----
  function initTerminal() {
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
    fitAddon = new FitAddon.FitAddon();
    term.loadAddon(fitAddon);
    term.open(document.getElementById('xterm-host'));
    fitAddon.fit();

    term.writeln('\x1b[38;2;34;211;238mDay Coder Unified Terminal\x1b[0m — C (TinyCC), Python 3.12, Node.js, SQLite3 bundled offline.');
    term.writeln('\x1b[38;2;126;160;174mPress F5 or ▶ Run. Output & live stdin happen right here in one terminal.\x1b[0m\r\n');

    term.onData((data) => {
      if (data === '\x03') { // Ctrl+C
        if (running) {
          term.write('^C\r\n');
          api.stopRun();
        } else {
          termLineBuf = '';
          term.write('^C\r\n');
        }
        return;
      }
      for (let i = 0; i < data.length; i++) {
        const ch = data[i];
        if (ch === '\r' || ch === '\n') {
          term.write('\r\n');
          if (running) {
            api.sendStdin(termLineBuf);
          } else {
            preRunStdinLines.push(termLineBuf);
          }
          termLineBuf = '';
        } else if (ch === '\x7f' || ch === '\b') {
          if (termLineBuf.length > 0) {
            termLineBuf = termLineBuf.slice(0, -1);
            term.write('\b \b');
          }
        } else if (ch >= ' ') {
          termLineBuf += ch;
          term.write(ch);
        }
      }
    });

    api.onTermData(({ text, isError }) => {
      const normalized = text.replace(/\r?\n/g, '\r\n');
      if (isError) {
        term.write('\x1b[38;2;239;68;68m' + normalized + '\x1b[0m');
      } else {
        term.write(normalized);
      }
    });

    api.onRunDone(({ engine, elapsedMs, code }) => {
      running = false;
      updateRunButtons();
      const statusTxt = `${engine} · ${elapsedMs} ms · exit ${code}`;
      document.getElementById('engine-label').textContent = statusTxt;
      term.writeln(`\r\n\x1b[38;2;100;116;139m[${statusTxt}]\x1b[0m`);
    });

    window.addEventListener('resize', () => fitAddon && fitAddon.fit());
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
    if (!f || !editor) return;
    const code = editor.getValue();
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
    preRunStdinLines = [];
    termLineBuf = '';
    term.clear();
    running = true;
    updateRunButtons();
    document.getElementById('engine-label').textContent = 'Running…';
    term.focus();

    api.runCode({ langId: f.langId, code, mode: runMode, preStdin });
  }

  // ---- Monaco Editor (100% offline vendor/monaco) ----
  function initMonaco() {
    window.require.config({ paths: { vs: 'vendor/monaco/vs' } });
    window.require(['vs/editor/editor.main'], () => {
      monaco.editor.defineTheme('daycoder-dark', {
        base: 'vs-dark',
        inherit: true,
        rules: [
          { token: 'comment', foreground: '64748B', fontStyle: 'italic' },
          { token: 'keyword', foreground: '38BDF8', fontStyle: 'bold' },
          { token: 'type', foreground: '4EC9B0' },
          { token: 'string', foreground: '86EFAC' },
          { token: 'number', foreground: 'FBBF24' },
          { token: 'delimiter', foreground: '94A3B8' },
          { token: 'tag', foreground: 'FB7185' },
          { token: 'attribute.name', foreground: '7DD3FC' },
          { token: 'attribute.value', foreground: '86EFAC' }
        ],
        colors: {
          'editor.background': '#08131c',
          'editor.foreground': '#e6f4f8',
          'editor.lineHighlightBackground': '#0e2230',
          'editorCursor.foreground': '#22d3ee',
          'editorLineNumber.foreground': '#4f6d7d',
          'editorLineNumber.activeForeground': '#22d3ee',
          'editor.selectionBackground': '#22d3ee38',
          'editorIndentGuide.background': '#163042',
          'editorIndentGuide.activeBackground': '#22d3ee66',
          'editorWidget.background': '#0d1d29',
          'editorWidget.border': '#22d3ee44',
          'minimap.background': '#061017'
        }
      });

      editor = monaco.editor.create(document.getElementById('monaco-host'), {
        theme: 'daycoder-dark',
        fontFamily: "Consolas, 'Cascadia Mono', 'Courier New', monospace",
        fontSize,
        lineHeight: 22,
        tabSize: 4,
        insertSpaces: true,
        autoIndent: 'full',
        automaticLayout: true,
        minimap: { enabled: true },
        bracketPairColorization: { enabled: true },
        smoothScrolling: true,
        cursorBlinking: 'smooth',
        scrollBeyondLastLine: false,
        padding: { top: 8, bottom: 8 }
      });

      editor.onDidChangeCursorPosition((e) => {
        document.getElementById('sb-pos').textContent = `Ln ${e.position.lineNumber}, Col ${e.position.column}`;
      });

      editor.addCommand(monaco.KeyCode.F5, () => runActiveFile());
      editor.addCommand(monaco.KeyMod.CtrlCmd | monaco.KeyCode.Enter, () => runActiveFile());
      editor.addCommand(monaco.KeyMod.CtrlCmd | monaco.KeyCode.KeyS, () => saveActiveFile());

      openTab(activeId);
      renderTabs();
      renderSidebar();
    });
  }

  function getOrCreateModel(f) {
    if (!models.has(f.id)) {
      const lang = getLang(f.langId);
      const m = monaco.editor.createModel(f.content || '', lang.monaco);
      m.onDidChangeContent(() => {
        if (!f.dirty) {
          f.dirty = true;
          renderTabs();
        }
        clearTimeout(f._saveT);
        f._saveT = setTimeout(() => persistWorkspace(), 800);
      });
      models.set(f.id, m);
    }
    return models.get(f.id);
  }

  function openTab(id) {
    const f = files.find(x => x.id === id);
    if (!f) return;
    activeId = f.id;
    document.getElementById('active-file-pill').textContent = f.name;
    document.getElementById('sb-lang').value = f.langId;
    if (editor) {
      editor.setModel(getOrCreateModel(f));
      editor.focus();
    }
    updateRuntimeBadge();
    renderTabs();
    renderSidebar();
  }

  async function saveActiveFile() {
    const f = getActive();
    if (!f || !editor) return;
    const content = editor.getValue();
    f.content = content;
    const saved = await api.saveFile({ filePath: f.path, defaultName: f.name, content });
    if (saved) {
      f.path = saved.path;
      f.name = saved.name;
      f.langId = detectLangId(f.name);
      f.dirty = false;
      monaco.editor.setModelLanguage(models.get(f.id), getLang(f.langId).monaco);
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
    if (f.langId === 'c' && bundled.tcc) { el.textContent = '● Bundled TinyCC (Offline)'; el.className = 'sb-badge'; }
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
          if (models.has(f.id)) { models.get(f.id).dispose(); models.delete(f.id); }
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
      ['C (TinyCC 0.9.27 win64)', b.tcc || l.c, b.tcc ? 'Bundled Offline' : (l.c ? 'Local Compiler' : 'Online')],
      ['Python 3.12 (embed amd64)', b.python || l.python, b.python ? 'Bundled Offline' : (l.python ? 'Local Python' : 'Online')],
      ['JavaScript (Node.js built-in)', true, 'Bundled Offline'],
      ['SQL (SQLite 3 win64)', b.sqlite || l.sql, b.sqlite ? 'Bundled Offline' : (l.sql ? 'Local SQLite' : 'Online')],
      ['HTML / CSS / JS Preview', true, 'Built-in Offline'],
      ['JSON Validator / Formatter', true, 'Built-in Offline'],
      ['C++ (GCC 13 / local g++)', l.cpp, l.cpp ? 'Local Offline' : 'Online (Wandbox)'],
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
    if (editor && models.has(f.id)) monaco.editor.setModelLanguage(models.get(f.id), getLang(f.langId).monaco);
    updateRuntimeBadge();
    renderTabs();
    renderSidebar();
  };

  document.getElementById('mode-select').onchange = (e) => { runMode = e.target.value; persistWorkspace(); };
  document.getElementById('btn-run').onclick = runActiveFile;
  document.getElementById('btn-stop').onclick = () => api.stopRun();
  document.getElementById('btn-save').onclick = saveActiveFile;
  document.getElementById('btn-format').onclick = () => editor && editor.getAction('editor.action.formatDocument').run();
  document.getElementById('btn-term-clear').onclick = () => { term && term.clear(); termLineBuf = ''; preRunStdinLines = []; };
  document.getElementById('btn-term-copy').onclick = () => {
    if (!term) return;
    term.selectAll();
    document.execCommand('copy');
    term.clearSelection();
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
  document.getElementById('act-github').onclick = () => api.openExternal('https://github.com/RaceAnime/day-coder');
  document.getElementById('win-min').onclick = () => api.winMinimize();
  document.getElementById('win-max').onclick = () => api.winMaximize();
  document.getElementById('win-close').onclick = () => api.winClose();

  document.getElementById('sb-font-dn').onclick = () => {
    fontSize = Math.max(10, fontSize - 1);
    document.getElementById('sb-font').textContent = fontSize + 'px';
    editor && editor.updateOptions({ fontSize });
    persistWorkspace();
  };
  document.getElementById('sb-font-up').onclick = () => {
    fontSize = Math.min(26, fontSize + 1);
    document.getElementById('sb-font').textContent = fontSize + 'px';
    editor && editor.updateOptions({ fontSize });
    persistWorkspace();
  };

  document.querySelectorAll('.act-btn[data-panel]').forEach(b => {
    b.onclick = () => {
      document.querySelectorAll('.act-btn[data-panel]').forEach(x => x.classList.remove('active'));
      b.classList.add('active');
      sidebarMode = b.dataset.panel;
      renderSidebar();
    };
  });

  document.getElementById('act-open-file').onclick = async () => {
    const data = await api.openFile();
    if (!data) return;
    const nf = { id: uid(), name: data.name, path: data.path, langId: detectLangId(data.name), content: data.content, dirty: false };
    files.push(nf);
    openTab(nf.id);
    persistWorkspace();
  };

  document.getElementById('act-open-folder').onclick = async () => {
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
    fitAddon && fitAddon.fit();
  });
  window.addEventListener('mouseup', () => { dragging = false; });

  // Boot
  (async () => {
    runtimeStatus = await api.getRuntimes();
    const saved = await api.loadWorkspace();
    if (saved && Array.isArray(saved.files) && saved.files.length) {
      files = saved.files;
      activeId = saved.activeId || files[0].id;
      if (saved.fontSize) { fontSize = saved.fontSize; document.getElementById('sb-font').textContent = fontSize + 'px'; }
      if (saved.runMode) { runMode = saved.runMode; document.getElementById('mode-select').value = runMode; }
    }
    initTerminal();
    initMonaco();
  })();
})();
