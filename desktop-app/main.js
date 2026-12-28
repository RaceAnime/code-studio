const { app, BrowserWindow, ipcMain, dialog, shell, nativeTheme } = require('electron');
const path = require('path');
const fs = require('fs');
const os = require('os');
const https = require('https');
const { spawn, execFileSync } = require('child_process');
const { LANGUAGES } = require('./languages');

let mainWindow = null;
let activeChild = null;
let activeRunAborted = false;

function logDebug(msg) {
  try {
    const dir = app.getPath('userData');
    fs.mkdirSync(dir, { recursive: true });
    fs.appendFileSync(path.join(dir, 'debug.log'), `[${new Date().toISOString()}] ${msg}\n`);
  } catch {}
}

function getRuntimesRoot() {
  const candidates = [
    path.join(process.resourcesPath || '', 'runtimes'),
    path.join(__dirname, '..', 'runtimes'),
    path.join(__dirname, 'runtimes')
  ];
  for (const c of candidates) {
    if (c && fs.existsSync(c)) return c;
  }
  return path.join(process.resourcesPath || __dirname, 'runtimes');
}

function getWorkspacePath() {
  const dir = path.join(app.getPath('userData'), 'workspace');
  fs.mkdirSync(dir, { recursive: true });
  return path.join(dir, 'state.json');
}

function findInPath(exe) {
  try {
    const out = execFileSync(process.platform === 'win32' ? 'where.exe' : 'which', [exe], {
      encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'], timeout: 2000
    });
    const first = out.split(/\r?\n/).map(s => s.trim()).find(Boolean);
    return first || null;
  } catch {
    return null;
  }
}

function resolveRuntimes() {
  const root = getRuntimesRoot();
  const w64Bin = path.join(root, 'w64devkit', 'bin');
  const bundledGcc = path.join(w64Bin, 'gcc.exe');
  const bundledGpp = path.join(w64Bin, 'g++.exe');
  const bundledPy = path.join(root, 'python', 'python.exe');
  const bundledSql = path.join(root, 'sqlite', 'sqlite3.exe');

  return {
    w64Bin: fs.existsSync(bundledGcc) ? w64Bin : null,
    gcc: fs.existsSync(bundledGcc) ? bundledGcc : (findInPath('gcc.exe') || findInPath('clang.exe')),
    gpp: fs.existsSync(bundledGpp) ? bundledGpp : (findInPath('g++.exe') || findInPath('clang++.exe')),
    python: fs.existsSync(bundledPy) ? bundledPy : (findInPath('python.exe') || findInPath('python3')),
    node: process.execPath,
    sqlite: fs.existsSync(bundledSql) ? bundledSql : findInPath('sqlite3.exe'),
    javac: findInPath('javac.exe'),
    java: findInPath('java.exe'),
    go: findInPath('go.exe'),
    rustc: findInPath('rustc.exe'),
    bash: findInPath('bash.exe') || findInPath('sh.exe'),
    bundledFlags: {
      gcc: fs.existsSync(bundledGcc),
      gpp: fs.existsSync(bundledGpp),
      python: fs.existsSync(bundledPy),
      node: true,
      sqlite: fs.existsSync(bundledSql)
    }
  };
}

function sendData(text, isError = false) {
  if (mainWindow && !mainWindow.isDestroyed()) {
    mainWindow.webContents.send('runner:data', { text, isError });
  }
}

function sendDone(engine, elapsedMs, code = 0) {
  if (mainWindow && !mainWindow.isDestroyed()) {
    mainWindow.webContents.send('runner:done', { engine, elapsedMs, code });
  }
}

function stopActive() {
  activeRunAborted = true;
  if (activeChild) {
    try {
      if (process.platform === 'win32' && activeChild.pid) {
        spawn('taskkill.exe', ['/PID', String(activeChild.pid), '/T', '/F'], { windowsHide: true });
      } else {
        activeChild.kill('SIGKILL');
      }
    } catch {}
    activeChild = null;
  }
}

function spawnInteractive(cmd, args, opts, cb) {
  let done = false;
  const finish = (code) => { if (!done) { done = true; cb(code); } };
  let child;
  try {
    child = spawn(cmd, args, {
      cwd: opts.cwd,
      env: opts.env || process.env,
      stdio: ['pipe', 'pipe', 'pipe'],
      windowsHide: true
    });
  } catch (err) {
    sendData(`Failed to start ${cmd}: ${err.message}\n`, true);
    finish(1);
    return;
  }
  activeChild = child;

  child.stdout.on('data', (buf) => sendData(buf.toString('utf8'), false));
  child.stderr.on('data', (buf) => sendData(buf.toString('utf8'), true));
  child.on('error', (err) => {
    sendData(`Failed to start ${cmd}: ${err.message}\n`, true);
    if (activeChild === child) activeChild = null;
    finish(1);
  });
  child.on('close', (code) => {
    if (activeChild === child) activeChild = null;
    finish(code ?? 0);
  });
}

function runOnlineWandbox(lang, code, stdinText, t0) {
  if (!lang.wandbox) {
    sendData(`${lang.label} runs locally only.\n`, true);
    sendDone('Local', Date.now() - t0, 1);
    return;
  }
  const payload = JSON.stringify({
    compiler: lang.wandbox,
    code,
    stdin: stdinText || '',
    save: false
  });
  const req = https.request({
    hostname: 'wandbox.org',
    path: '/api/compile.json',
    method: 'POST',
    timeout: 25000,
    headers: {
      'Content-Type': 'application/json; charset=UTF-8',
      'Content-Length': Buffer.byteLength(payload),
      'User-Agent': 'DayCoderDesktop/4.1.0'
    }
  }, (res) => {
    let body = '';
    res.on('data', (c) => { body += c.toString('utf8'); });
    res.on('end', () => {
      if (activeRunAborted) return;
      if (res.statusCode < 200 || res.statusCode >= 300) {
        sendData(`Online compiler error (HTTP ${res.statusCode}): ${body.slice(0, 300)}\n`, true);
        sendDone('Online error', Date.now() - t0, 1);
        return;
      }
      try {
        const json = JSON.parse(body);
        if (json.program_output) sendData(json.program_output, false);
        else if (json.compiler_output) sendData(json.compiler_output, false);
        if (json.compiler_error) sendData(json.compiler_error + '\n', true);
        if (json.program_error) sendData(json.program_error + '\n', true);
        if (!json.program_output && !json.compiler_output && !json.compiler_error && !json.program_error) {
          sendData(`(No output — exit code ${json.status ?? 0})\n`, false);
        }
        sendDone(`Online · ${lang.wandbox}`, Date.now() - t0, Number(json.status || 0));
      } catch (e) {
        sendData(`Invalid response: ${e.message}\n`, true);
        sendDone('Online error', Date.now() - t0, 1);
      }
    });
  });
  req.on('error', (err) => {
    if (activeRunAborted) return;
    sendData(`Online ${lang.label} failed: ${err.message}\nCheck internet connection or use bundled offline languages (C, C++, Python, JavaScript, SQL, HTML, JSON).\n`, true);
    sendDone('Online (offline?)', Date.now() - t0, 1);
  });
  req.on('timeout', () => req.destroy(new Error('Request timed out')));
  req.write(payload);
  req.end();
}

function handleRun({ langId, code, mode, preStdin }) {
  stopActive();
  activeRunAborted = false;
  const t0 = Date.now();
  const lang = LANGUAGES.find(l => l.id === langId) || LANGUAGES[0];
  const rt = resolveRuntimes();
  const tmpDir = path.join(os.tmpdir(), 'daycoder-run');
  fs.mkdirSync(tmpDir, { recursive: true });

  if (lang.id === 'json') {
    try {
      const parsed = JSON.parse(code);
      sendData('Valid JSON!\n\n' + JSON.stringify(parsed, null, 2) + '\n', false);
      sendDone('Built-in JSON', Date.now() - t0, 0);
    } catch (e) {
      sendData(`JSON Error: ${e.message}\n`, true);
      sendDone('Built-in JSON', Date.now() - t0, 1);
    }
    return;
  }

  if (lang.id === 'html') {
    sendData('Live HTML/CSS/JS preview updated in the Preview tab.\n', false);
    sendDone('Built-in Preview', Date.now() - t0, 0);
    return;
  }

  const localAvailable = (
    (lang.id === 'c' && rt.gcc) ||
    (lang.id === 'cpp' && rt.gpp) ||
    (lang.id === 'python' && rt.python) ||
    (lang.id === 'javascript' && rt.node) ||
    (lang.id === 'java' && rt.javac && rt.java) ||
    (lang.id === 'sql' && rt.sqlite) ||
    (lang.id === 'go' && rt.go) ||
    (lang.id === 'rust' && rt.rustc) ||
    (lang.id === 'bash' && rt.bash)
  );

  const useOffline = mode === 'offline' || (mode === 'auto' && localAvailable);
  if (!useOffline) {
    runOnlineWandbox(lang, code, preStdin, t0);
    return;
  }

  if (!localAvailable) {
    sendData(`No local runtime installed for ${lang.label}. Switch mode to Auto or Online!\n`, true);
    sendDone('Missing local runtime', Date.now() - t0, 1);
    return;
  }

  const makeChildEnv = (extraPath) => {
    const env = Object.assign({}, process.env);
    if (extraPath) env.PATH = extraPath + path.delimiter + (env.PATH || '');
    return env;
  };

  if (lang.id === 'c') {
    const src = path.join(tmpDir, 'main.c');
    const exe = path.join(tmpDir, 'prog.exe');
    const unbufHdr = path.join(tmpDir, 'dc_unbuf.h');
    fs.writeFileSync(src, code, 'utf8');
    // Unbuffer stdout/stderr so printf prompts appear immediately before scanf in unified terminal
    fs.writeFileSync(unbufHdr, '#include <stdio.h>\n__attribute__((constructor)) static void _dc_u(void){ setvbuf(stdout,NULL,_IONBF,0); setvbuf(stderr,NULL,_IONBF,0); }\n', 'utf8');
    const env = makeChildEnv(rt.w64Bin);
    const label = rt.bundledFlags.gcc ? 'Bundled GCC (Full C, Offline)' : 'Local GCC (Offline C)';
    spawnInteractive(rt.gcc, ['-std=gnu17', '-O2', '-static', '-include', unbufHdr, src, '-o', exe, '-lm'], { cwd: tmpDir, env }, (rc) => {
      if (activeRunAborted) return;
      if (rc !== 0) { sendDone(label + ' · compile error', Date.now() - t0, rc); return; }
      spawnInteractive(exe, [], { cwd: tmpDir, env }, (ec) => sendDone(label, Date.now() - t0, ec));
    });
  } else if (lang.id === 'python') {
    const src = path.join(tmpDir, 'script.py');
    fs.writeFileSync(src, code, 'utf8');
    const env = Object.assign({}, process.env, { PYTHONUNBUFFERED: '1', PYTHONIOENCODING: 'utf-8' });
    const label = rt.bundledFlags.python ? 'Bundled Python 3.12 (Offline)' : 'Local Python';
    spawnInteractive(rt.python, ['-u', src], { cwd: tmpDir, env }, (ec) => sendDone(label, Date.now() - t0, ec));
  } else if (lang.id === 'javascript') {
    const src = path.join(tmpDir, 'app.js');
    fs.writeFileSync(src, code, 'utf8');
    const env = Object.assign({}, process.env, { ELECTRON_RUN_AS_NODE: '1' });
    spawnInteractive(rt.node, [src], { cwd: tmpDir, env }, (ec) => sendDone('Built-in Node.js (Offline)', Date.now() - t0, ec));
  } else if (lang.id === 'sql') {
    const src = path.join(tmpDir, 'query.sql');
    fs.writeFileSync(src, code, 'utf8');
    const label = rt.bundledFlags.sqlite ? 'Bundled SQLite 3 (Offline)' : 'Local SQLite';
    spawnInteractive(rt.sqlite, ['-header', '-column', ':memory:', `.read ${src.replace(/\\/g, '/')}`], { cwd: tmpDir }, (ec) => sendDone(label, Date.now() - t0, ec));
  } else if (lang.id === 'cpp') {
    const src = path.join(tmpDir, 'main.cpp');
    const exe = path.join(tmpDir, 'prog_cpp.exe');
    const unbufHdr = path.join(tmpDir, 'dc_unbuf_cpp.h');
    fs.writeFileSync(src, code, 'utf8');
    fs.writeFileSync(unbufHdr, '#include <cstdio>\n__attribute__((constructor)) static void _dc_u_cpp(){ setvbuf(stdout,nullptr,_IONBF,0); setvbuf(stderr,nullptr,_IONBF,0); }\n', 'utf8');
    const env = makeChildEnv(rt.w64Bin);
    const label = rt.bundledFlags.gpp ? 'Bundled G++ (Full C++, Offline)' : 'Local G++ (Offline C++)';
    spawnInteractive(rt.gpp, ['-std=gnu++20', '-O2', '-static', '-include', unbufHdr, src, '-o', exe], { cwd: tmpDir, env }, (rc) => {
      if (activeRunAborted) return;
      if (rc !== 0) { sendDone(label + ' · compile error', Date.now() - t0, rc); return; }
      spawnInteractive(exe, [], { cwd: tmpDir, env }, (ec) => sendDone(label, Date.now() - t0, ec));
    });
  } else if (lang.id === 'java') {
    const m = code.match(/public\s+class\s+([A-Za-z_][A-Za-z0-9_]*)/);
    const cls = m ? m[1] : 'Main';
    const src = path.join(tmpDir, `${cls}.java`);
    fs.writeFileSync(src, code, 'utf8');
    spawnInteractive(rt.javac, [src], { cwd: tmpDir }, (rc) => {
      if (activeRunAborted || rc !== 0) { sendDone('Local OpenJDK', Date.now() - t0, rc); return; }
      spawnInteractive(rt.java, ['-cp', tmpDir, cls], { cwd: tmpDir }, (ec) => sendDone('Local OpenJDK (Offline)', Date.now() - t0, ec));
    });
  } else if (lang.id === 'go') {
    const src = path.join(tmpDir, 'main.go');
    fs.writeFileSync(src, code, 'utf8');
    spawnInteractive(rt.go, ['run', src], { cwd: tmpDir }, (ec) => sendDone('Local Go', Date.now() - t0, ec));
  } else if (lang.id === 'rust') {
    const src = path.join(tmpDir, 'main.rs');
    const exe = path.join(tmpDir, 'prog_rs.exe');
    fs.writeFileSync(src, code, 'utf8');
    spawnInteractive(rt.rustc, [src, '-o', exe], { cwd: tmpDir }, (rc) => {
      if (activeRunAborted || rc !== 0) { sendDone('Local Rust', Date.now() - t0, rc); return; }
      spawnInteractive(exe, [], { cwd: tmpDir }, (ec) => sendDone('Local Rust', Date.now() - t0, ec));
    });
  } else if (lang.id === 'bash') {
    const src = path.join(tmpDir, 'script.sh');
    fs.writeFileSync(src, code, 'utf8');
    spawnInteractive(rt.bash, [src], { cwd: tmpDir }, (ec) => sendDone('Local Bash', Date.now() - t0, ec));
  }
}

function createWindow() {
  nativeTheme.themeSource = 'dark';
  mainWindow = new BrowserWindow({
    width: 1280,
    height: 820,
    minWidth: 780,
    minHeight: 520,
    backgroundColor: '#061017',
    title: 'Day Coder',
    frame: true,
    autoHideMenuBar: true,
    show: false,
    icon: path.join(__dirname, 'icon.png'),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: false
    }
  });

  mainWindow.once('ready-to-show', () => {
    mainWindow.show();
    mainWindow.focus();
    mainWindow.webContents.focus();
  });

  mainWindow.webContents.on('did-finish-load', () => {
    mainWindow.focus();
    mainWindow.webContents.focus();
  });

  mainWindow.webContents.on('console-message', (_e, level, message, line, sourceId) => {
    if (level >= 2) logDebug(`console[${level}] ${sourceId}:${line} ${message}`);
  });

  mainWindow.loadFile(path.join(__dirname, 'renderer', 'index.html'));
}

app.whenReady().then(() => {
  createWindow();
  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('window-all-closed', () => {
  stopActive();
  if (process.platform !== 'darwin') app.quit();
});

ipcMain.handle('runtimes:status', () => {
  const rt = resolveRuntimes();
  return {
    bundled: rt.bundledFlags,
    local: {
      c: Boolean(rt.gcc),
      cpp: Boolean(rt.gpp),
      python: Boolean(rt.python),
      javascript: Boolean(rt.node),
      java: Boolean(rt.javac && rt.java),
      sql: Boolean(rt.sqlite),
      go: Boolean(rt.go),
      rust: Boolean(rt.rustc),
      bash: Boolean(rt.bash),
      html: true,
      json: true,
      typescript: false
    }
  };
});

ipcMain.handle('workspace:load', () => {
  const p = getWorkspacePath();
  if (fs.existsSync(p)) {
    try { return JSON.parse(fs.readFileSync(p, 'utf8')); } catch {}
  }
  return null;
});

ipcMain.handle('workspace:save', (_e, data) => {
  try {
    fs.writeFileSync(getWorkspacePath(), JSON.stringify(data, null, 2), 'utf8');
    return true;
  } catch { return false; }
});

ipcMain.handle('fs:openFile', async () => {
  const res = await dialog.showOpenDialog(mainWindow, {
    properties: ['openFile'],
    filters: [
      { name: 'Code Files', extensions: ['c','cpp','h','hpp','py','js','ts','java','html','css','sql','go','rs','sh','json','txt'] },
      { name: 'All Files', extensions: ['*'] }
    ]
  });
  if (res.canceled || !res.filePaths[0]) return null;
  const p = res.filePaths[0];
  return { path: p, name: path.basename(p), content: fs.readFileSync(p, 'utf8') };
});

ipcMain.handle('fs:openFolder', async () => {
  const res = await dialog.showOpenDialog(mainWindow, { properties: ['openDirectory'] });
  if (res.canceled || !res.filePaths[0]) return null;
  return res.filePaths[0];
});

ipcMain.handle('fs:listDir', (_e, dir) => {
  try {
    return fs.readdirSync(dir, { withFileTypes: true })
      .filter(d => !d.name.startsWith('.') && d.name !== 'node_modules')
      .map(d => ({ name: d.name, path: path.join(dir, d.name), isDir: d.isDirectory() }))
      .sort((a, b) => (b.isDir - a.isDir) || a.name.localeCompare(b.name));
  } catch { return []; }
});

ipcMain.handle('fs:readFile', (_e, p) => {
  try { return { path: p, name: path.basename(p), content: fs.readFileSync(p, 'utf8') }; }
  catch { return null; }
});

ipcMain.handle('fs:saveFile', async (_e, { filePath, defaultName, content }) => {
  let target = filePath;
  if (!target) {
    const res = await dialog.showSaveDialog(mainWindow, { defaultPath: defaultName || 'main.c' });
    if (res.canceled || !res.filePath) return null;
    target = res.filePath;
  }
  fs.writeFileSync(target, content, 'utf8');
  return { path: target, name: path.basename(target) };
});

ipcMain.handle('fs:createFileInDir', (_e, { dir, name, content }) => {
  const target = path.join(dir, name);
  fs.writeFileSync(target, content || '', 'utf8');
  return { path: target, name };
});

ipcMain.handle('runner:run', (_e, payload) => {
  handleRun(payload);
  return true;
});

ipcMain.on('runner:stdin', (_e, line) => {
  if (activeChild && activeChild.stdin && !activeChild.stdin.destroyed) {
    try { activeChild.stdin.write(line + '\n'); } catch {}
  }
});

ipcMain.on('runner:stop', () => stopActive());
ipcMain.on('shell:openExternal', (_e, url) => shell.openExternal(url));
ipcMain.on('win:minimize', () => mainWindow && mainWindow.minimize());
ipcMain.on('win:maximize', () => {
  if (!mainWindow) return;
  mainWindow.isMaximized() ? mainWindow.unmaximize() : mainWindow.maximize();
});
ipcMain.on('win:close', () => mainWindow && mainWindow.close());
