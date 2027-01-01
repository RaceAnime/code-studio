/*
 * Day Coder Desktop — Resilient Multi-Provider Online Compiler Client
 * Uses Electron's Chromium `net.request` when running inside Electron (native
 * Windows Certificate Store, enterprise/ISP CAs, system proxy/PAC, TLS 1.3),
 * with Node `https.request` fallback for headless tests or non-Electron usage.
 *
 * Provider routing (all zero API key):
 *   - Go: Official Go Playground (go.dev/_/compile) -> Wandbox fallback
 *   - Rust: Official Rust Playground (play.rust-lang.org/execute) -> Godbolt -> Wandbox
 *   - Java: Rewrites `public class <Name>` -> `class <Name>` (Wandbox/Godbolt save as
 *           prog.java/example.java) -> Wandbox -> Godbolt fallback
 *   - C / C++ / Python / JS / SQL / TS / Bash: Wandbox -> fallback -> Godbolt fallback
 */
const https = require('https');

const USER_AGENT = 'DayCoderDesktop/4.2.0';

function prepareJavaSource(code) {
  return String(code || '').replace(/\bpublic\s+(final\s+|abstract\s+)?class\s+/, '$1class ');
}

function httpPost({ url, headers, body, timeoutMs = 25000, electronNet = null, onAbortRegister = null }) {
  return new Promise((resolve) => {
    let settled = false;
    let timer = null;
    let reqObj = null;

    const finish = (result) => {
      if (settled) return;
      settled = true;
      if (timer) clearTimeout(timer);
      if (onAbortRegister) onAbortRegister(null);
      resolve(result);
    };

    const abort = () => {
      try {
        if (reqObj && typeof reqObj.abort === 'function') reqObj.abort();
        else if (reqObj && typeof reqObj.destroy === 'function') reqObj.destroy(new Error('Aborted'));
      } catch {}
      finish({ ok: false, aborted: true, status: 0, body: '', error: 'Cancelled by user' });
    };
    if (onAbortRegister) onAbortRegister(abort);

    timer = setTimeout(() => {
      try {
        if (reqObj && typeof reqObj.abort === 'function') reqObj.abort();
        else if (reqObj && typeof reqObj.destroy === 'function') reqObj.destroy(new Error('Request timed out'));
      } catch {}
      finish({ ok: false, timedOut: true, status: 0, body: '', error: `Request timed out after ${Math.round(timeoutMs / 1000)}s` });
    }, timeoutMs);

    const bodyBuf = Buffer.from(body, 'utf8');

    // Prefer Electron Chromium net.request inside desktop app for Windows CA store + system proxy support
    if (electronNet && typeof electronNet.request === 'function') {
      try {
        const req = electronNet.request({ method: 'POST', url, redirect: 'follow' });
        reqObj = req;
        req.setHeader('User-Agent', USER_AGENT);
        Object.entries(headers || {}).forEach(([k, v]) => req.setHeader(k, v));

        req.on('response', (res) => {
          const chunks = [];
          res.on('data', (c) => chunks.push(Buffer.isBuffer(c) ? c : Buffer.from(c)));
          res.on('end', () => {
            const text = Buffer.concat(chunks).toString('utf8');
            finish({ ok: res.statusCode >= 200 && res.statusCode < 300, status: res.statusCode, body: text, error: '' });
          });
          res.on('error', (err) => finish({ ok: false, status: res.statusCode || 0, body: '', error: err.message }));
        });
        req.on('error', (err) => finish({ ok: false, status: 0, body: '', error: err.message || 'Network error' }));
        req.on('abort', () => finish({ ok: false, aborted: true, status: 0, body: '', error: 'Request aborted' }));
        req.write(bodyBuf);
        req.end();
        return;
      } catch (e) {
        // Fall through to Node https if electron.net is not yet ready
      }
    }

    // Fallback: Node https.request
    try {
      const parsed = new URL(url);
      const req = https.request({
        hostname: parsed.hostname,
        port: parsed.port || 443,
        path: parsed.pathname + parsed.search,
        method: 'POST',
        headers: Object.assign({
          'User-Agent': USER_AGENT,
          'Content-Length': bodyBuf.length
        }, headers || {})
      }, (res) => {
        const chunks = [];
        res.on('data', (c) => chunks.push(Buffer.isBuffer(c) ? c : Buffer.from(c)));
        res.on('end', () => {
          const text = Buffer.concat(chunks).toString('utf8');
          finish({ ok: res.statusCode >= 200 && res.statusCode < 300, status: res.statusCode, body: text, error: '' });
        });
      });
      reqObj = req;
      req.on('error', (err) => finish({ ok: false, status: 0, body: '', error: err.message || 'Network error' }));
      req.write(bodyBuf);
      req.end();
    } catch (e) {
      finish({ ok: false, status: 0, body: '', error: e.message || 'HTTPS error' });
    }
  });
}

async function runGoPlayground(code, ctx) {
  const form = `version=2&withVet=false&body=${encodeURIComponent(code)}`;
  const res = await httpPost({
    url: 'https://go.dev/_/compile?backend=',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded; charset=UTF-8' },
    body: form,
    timeoutMs: 20000,
    electronNet: ctx.electronNet,
    onAbortRegister: ctx.onAbortRegister
  });
  if (res.aborted) return { aborted: true };
  if (!res.ok) return { infraFail: true, error: res.error || `Go Playground HTTP ${res.status}` };
  try {
    const json = JSON.parse(res.body);
    let stdout = '';
    let stderr = json.Errors ? String(json.Errors) + '\n' : '';
    for (const ev of (json.Events || [])) {
      if (ev.Kind === 'stderr') stderr += ev.Message || '';
      else stdout += ev.Message || '';
    }
    return { ok: true, engine: 'Online · go.dev', stdout, stderr, exitCode: json.Errors ? 1 : 0 };
  } catch (e) {
    return { infraFail: true, error: `Go Playground parse error: ${e.message}` };
  }
}

async function runRustPlayground(code, ctx) {
  const payload = JSON.stringify({
    channel: 'stable', mode: 'debug', edition: '2021',
    crateType: 'bin', tests: false, code, backtrace: false
  });
  const res = await httpPost({
    url: 'https://play.rust-lang.org/execute',
    headers: { 'Content-Type': 'application/json; charset=UTF-8' },
    body: payload,
    timeoutMs: 30000,
    electronNet: ctx.electronNet,
    onAbortRegister: ctx.onAbortRegister
  });
  if (res.aborted) return { aborted: true };
  if (!res.ok) return { infraFail: true, error: res.error || `Rust Playground HTTP ${res.status}` };
  try {
    const json = JSON.parse(res.body);
    const success = Boolean(json.success);
    const stdout = String(json.stdout || '');
    const rawStderr = String(json.stderr || '');
    const onlyCargoNoise = success && stdout.length > 0 &&
      rawStderr.split(/\r?\n/).every((ln) => !ln.trim() || /Compiling|Finished|Running/.test(ln));
    return {
      ok: true,
      engine: 'Online · rust-lang',
      stdout,
      stderr: onlyCargoNoise ? '' : rawStderr,
      exitCode: success ? 0 : 1
    };
  } catch (e) {
    return { infraFail: true, error: `Rust Playground parse error: ${e.message}` };
  }
}

async function runWandbox(compiler, code, stdinText, ctx, timeoutMs = 25000) {
  const payload = JSON.stringify({
    compiler,
    code,
    stdin: stdinText || '',
    save: false
  });
  const res = await httpPost({
    url: 'https://wandbox.org/api/compile.json',
    headers: { 'Content-Type': 'application/json; charset=UTF-8' },
    body: payload,
    timeoutMs,
    electronNet: ctx.electronNet,
    onAbortRegister: ctx.onAbortRegister
  });
  if (res.aborted) return { aborted: true };
  if (!res.ok) return { infraFail: true, error: res.error || `Wandbox HTTP ${res.status}: ${res.body.slice(0, 200)}` };
  try {
    const json = JSON.parse(res.body);
    const compErr = String(json.compiler_error || '');
    if (/compiler.*not found/i.test(compErr)) return { infraFail: true, error: compErr };
    const stdout = String(json.program_output || json.compiler_output || '');
    const stderr = [compErr, String(json.program_error || '')].filter(Boolean).join('\n');
    return { ok: true, engine: `Online · ${compiler}`, stdout, stderr, exitCode: Number(json.status || 0) };
  } catch (e) {
    return { infraFail: true, error: `Wandbox parse error: ${e.message}` };
  }
}

async function runGodbolt(gbLang, gbId, code, stdinText, ctx) {
  const payload = JSON.stringify({
    source: code,
    lang: gbLang,
    allowStoreCodeDebug: false,
    options: {
      userArguments: '',
      executeParameters: { args: '', stdin: stdinText || '' },
      compilerOptions: { executorRequest: true },
      filters: { execute: true }
    }
  });
  const res = await httpPost({
    url: `https://godbolt.org/api/compiler/${encodeURIComponent(gbId)}/compile`,
    headers: { 'Content-Type': 'application/json; charset=UTF-8', Accept: 'application/json' },
    body: payload,
    timeoutMs: 25000,
    electronNet: ctx.electronNet,
    onAbortRegister: ctx.onAbortRegister
  });
  if (res.aborted) return { aborted: true };
  if (!res.ok) return { infraFail: true, error: res.error || `Godbolt HTTP ${res.status}` };
  try {
    const json = JSON.parse(res.body);
    const join = (arr) => Array.isArray(arr) ? arr.map((x) => x.text || '').join('\n') : '';
    const stdout = join(json.stdout);
    const buildErr = join(json.buildResult && json.buildResult.stderr);
    const runErr = join(json.stderr);
    const stderr = [buildErr, runErr].filter(Boolean).join('\n');
    return { ok: true, engine: `Online · Godbolt (${gbId})`, stdout, stderr, exitCode: Number(json.code || 0) };
  } catch (e) {
    return { infraFail: true, error: `Godbolt parse error: ${e.message}` };
  }
}

async function executeOnline(lang, code, stdinText, ctx = {}) {
  const preparedCode = lang.id === 'java' ? prepareJavaSource(code) : code;
  const errors = [];

  if (lang.id === 'go') {
    const r = await runGoPlayground(code, ctx);
    if (r.aborted || r.ok) return r;
    errors.push(r.error);
  } else if (lang.id === 'rust') {
    const r = await runRustPlayground(code, ctx);
    if (r.aborted || r.ok) return r;
    errors.push(r.error);
    if (lang.godbolt) {
      const g = await runGodbolt(lang.godbolt.lang, lang.godbolt.id, code, stdinText, ctx);
      if (g.aborted || g.ok) return g;
      errors.push(g.error);
    }
  }

  if (lang.wandbox) {
    const w1 = await runWandbox(lang.wandbox, preparedCode, stdinText, ctx, lang.id === 'typescript' ? 30000 : 25000);
    if (w1.aborted || w1.ok) return w1;
    errors.push(w1.error);

    if (lang.wandboxFallback) {
      const w2 = await runWandbox(lang.wandboxFallback, preparedCode, stdinText, ctx, 25000);
      if (w2.aborted || w2.ok) return w2;
      errors.push(w2.error);
    } else if (lang.id === 'typescript') {
      // Single retry for occasional cold Wandbox TypeScript worker
      const wRetry = await runWandbox(lang.wandbox, preparedCode, stdinText, ctx, 30000);
      if (wRetry.aborted || wRetry.ok) return wRetry;
      errors.push(wRetry.error);
    }
  }

  if (lang.id !== 'rust' && lang.godbolt) {
    const g = await runGodbolt(lang.godbolt.lang, lang.godbolt.id, preparedCode, stdinText, ctx);
    if (g.aborted || g.ok) return g;
    errors.push(g.error);
  }

  return {
    ok: false,
    infraFail: true,
    error: errors[0] || 'Could not reach any online compiler (check internet connection).'
  };
}

module.exports = { executeOnline, prepareJavaSource };
