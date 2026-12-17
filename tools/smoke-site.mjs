// A browser smoke test of interactive/: every page loads and boots (CT.ready) with no console error, no failed
// request and no sideways scrolling on a phone, at desktop width in the light theme and at 375 px in the dark theme;
// then the main flows run: a lesson quiz to its result, ticking a lesson section, a whole App courses lesson, and the
// theme switch. Drives headless Edge or Chrome over the DevTools protocol (no dependencies), on a fresh profile.
// Usage: node tools/smoke-site.mjs [page.html ...]      (BROWSER=<path> to pick the browser)
import { existsSync, mkdtempSync, readdirSync, readFileSync, rmSync } from 'node:fs';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
import { spawn, spawnSync } from 'node:child_process';
import { serve } from './serve.mjs';
import { root } from './lib/registry.mjs';

const exe = process.env.BROWSER || ['C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', 'C:/Program Files/Microsoft/Edge/Application/msedge.exe',
  'C:/Program Files/Google/Chrome/Application/chrome.exe', '/usr/bin/google-chrome', '/usr/bin/chromium', '/usr/bin/chromium-browser'].find(existsSync);
if (!exe) { console.error('No Edge or Chrome found; set BROWSER to its path'); process.exit(1); }

const only = process.argv.slice(2);
const pages = only.length ? only : readdirSync(root).filter((f) => f.endsWith('.html')).sort();
const failures = [];
const fail = (where, what) => { failures.push(where + ': ' + what); console.log('  FAIL ' + where + ': ' + what); };

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const site = await serve(0);
const url = `http://127.0.0.1:${site.address().port}/`;
const tmp = mkdtempSync(join(tmpdir(), 'smoke-site-'));
const profile = join(tmp, 'profile');
// port 0: the browser picks a free port and writes it to <profile>/DevToolsActivePort, so a stray browser can never be in the way
const browser = spawn(exe, ['--headless', '--disable-gpu', '--no-first-run', '--no-sandbox', '--remote-debugging-port=0', `--user-data-dir=${profile}`, 'about:blank'], { stdio: 'ignore' });
let port = 0;
/** Asks the browser to quit over the DevTools protocol: the launched process may have handed over to another one. */
const closeBrowser = async () => {
  if (!port) return;
  try {
    const v = await (await fetch(`http://127.0.0.1:${port}/json/version`, { signal: AbortSignal.timeout(2000) })).json();
    const b = new WebSocket(v.webSocketDebuggerUrl);
    await Promise.race([new Promise((r) => (b.onopen = r)), sleep(3000)]);
    b.send(JSON.stringify({ id: 1, method: 'Browser.close' }));
    await sleep(1000);
    b.close();
  } catch { /* already gone */ }
};
/** The fallback: ends the launched process and every process it started. */
const stopBrowser = () => {
  if (process.platform === 'win32') spawnSync('taskkill', ['/PID', String(browser.pid), '/T', '/F'], { stdio: 'ignore' });
  else browser.kill('SIGKILL');
};
process.on('exit', stopBrowser);
process.on('SIGINT', () => process.exit(130));
setTimeout(() => { console.error('smoke test timed out after 10 minutes'); process.exit(1); }, 10 * 60e3).unref();
/** A promise that rejects after `ms`. */
const deadline = (ms, what) => new Promise((_, no) => setTimeout(() => no(new Error(what + ' timed out')), ms));

try {
  for (let i = 0; i < 75 && !port; i++) { await sleep(200); try { port = +readFileSync(join(profile, 'DevToolsActivePort'), 'utf8').split('\n')[0]; } catch { /* not up yet */ } }
  if (!port) throw new Error('the browser did not start');
  let target = null;
  for (let i = 0; i < 50 && !target; i++) {
    try { target = (await (await fetch(`http://127.0.0.1:${port}/json`, { signal: AbortSignal.timeout(2000) })).json()).find((t) => t.type === 'page'); } catch { /* not ready */ }
    if (!target) await sleep(200);
  }
  if (!target) throw new Error('the browser has no page to drive');
  const ws = new WebSocket(target.webSocketDebuggerUrl);
  await Promise.race([new Promise((r) => (ws.onopen = r)), deadline(10000, 'connecting to the browser')]);
  let id = 0;
  const pending = new Map();
  let loaded = false;
  /** console errors, uncaught exceptions and failed requests since the last page load */
  let errors = [];
  ws.onmessage = (m) => {
    const d = JSON.parse(m.data);
    if (d.id && pending.has(d.id)) { pending.get(d.id)(d); pending.delete(d.id); return; }
    if (d.method === 'Page.loadEventFired') loaded = true;
    else if (d.method === 'Runtime.exceptionThrown') errors.push((d.params.exceptionDetails.exception || {}).description || d.params.exceptionDetails.text);
    else if (d.method === 'Runtime.consoleAPICalled' && d.params.type === 'error') errors.push(d.params.args.map((a) => a.value ?? a.description ?? '').join(' '));
    else if (d.method === 'Log.entryAdded' && d.params.entry.level === 'error') errors.push(d.params.entry.text + (d.params.entry.url ? ' ' + d.params.entry.url : ''));
  };
  const send = (method, params = {}) => new Promise((res, rej) => {
    const i = ++id;
    pending.set(i, (d) => (d.error ? rej(new Error(method + ': ' + d.error.message)) : res(d.result)));
    ws.send(JSON.stringify({ id: i, method, params }));
  });
  /** Runs an expression in the page (awaiting a promise) and returns its value; throws on an exception. */
  const run = async (expression) => {
    const r = await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
    if (r.exceptionDetails) throw new Error((r.exceptionDetails.exception || {}).description || r.exceptionDetails.text);
    return r.result.value;
  };
  const READY = `new Promise((ok, no) => { if (window.CT && CT.ready) return ok(true); document.addEventListener('ct:ready', () => ok(true));
    setTimeout(() => no(new Error('CT.ready never came')), 10000); })`;
  const open = async (page) => {
    loaded = false;
    errors = [];
    await send('Page.navigate', { url: url + page });
    for (let i = 0; i < 150 && !loaded; i++) await sleep(50);
    if (!loaded) throw new Error('the page did not load');
    await run(READY);
    await sleep(150);                                            // late widget errors
  };
  const view = async (width, height, scheme) => {
    await send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: width < 600 });
    await send('Emulation.setEmulatedMedia', { media: '', features: [{ name: 'prefers-color-scheme', value: scheme }] });
  };
  await send('Page.enable');
  await send('Runtime.enable');
  await send('Log.enable');

  /* ---- every page, desktop light and phone dark ---- */
  for (const [label, w, h, scheme] of [['desktop, light', 1280, 800, 'light'], ['375 px, dark', 375, 812, 'dark']]) {
    console.log(`Pages at ${label}:`);
    await view(w, h, scheme);
    let ok = 0;
    for (const p of pages) {
      try {
        await open(p);
        if (errors.length) fail(p + ' (' + label + ')', errors.slice(0, 3).join(' | '));
        const wide = await run(`document.documentElement.scrollWidth - innerWidth`);
        if (w < 600 && wide > 1) fail(p + ' (' + label + ')', `scrolls sideways by ${wide} px`);
        const dark = await run(`getComputedStyle(document.body).color`);
        if (scheme === 'dark' && /rgb\((\d+)/.exec(dark) && +/rgb\((\d+)/.exec(dark)[1] < 128) fail(p + ' (' + label + ')', 'dark text in the dark theme: ' + dark);
        if (!errors.length) ok++;
      } catch (e) { fail(p + ' (' + label + ')', e.message); }
    }
    console.log(`  ${ok} of ${pages.length} pages clean`);
  }

  /* ---- the flows ---- */
  if (!only.length) {
    await view(1280, 800, 'light');
    const flow = async (name, page, script, check) => {
      try {
        await open(page);
        await run(`(async () => { const sleep = (ms) => new Promise((r) => setTimeout(r, ms)); ${script} })()`);
        const v = await run(check);
        if (v !== true) fail(name, 'check failed: ' + JSON.stringify(v));
        else if (errors.length) fail(name, errors.slice(0, 3).join(' | '));
        else console.log('  ok  ' + name);
      } catch (e) { fail(name, e.message); }
    };
    console.log('Flows:');
    await flow('a lesson quiz runs to its result and saves the score', '01-basics-quiz.html', `
      document.getElementById('qstart').click();
      for (let i = 0; i < 100 && !document.querySelector('.score'); i++) {
        document.querySelector('.opt:not(:disabled)')?.click(); await sleep(20);
        document.getElementById('qnext')?.click(); await sleep(20);
      }`, `!!document.querySelector('.score') && !!localStorage.getItem('cpptrain:quiz:basics') && !!localStorage.getItem('cpptrain:log:basics')`);
    await flow('a lesson section is ticked from its Understood button', '01-basics.html', `
      document.querySelector('main section:not([hidden]) [data-done]').click(); await sleep(300);`,
      `JSON.parse(localStorage.getItem('cpptrain:done:basics') || '[]').length === 1`);
    await flow('an App courses lesson runs from start to done', 'courses.html#lesson=f-arith', `
      await sleep(500);
      for (let n = 0; n < 200; n++) {
        const side = document.querySelector('.ac-side'), ph = side.querySelector('.ph').textContent;
        if (ph === 'Done') break;
        const b = (s) => side.querySelector(s);
        if (b('[data-a="next"]')) b('[data-a="next"]').click();
        else if (b('[data-a="reveal"]')) b('[data-a="reveal"]').click();
        else if (ph === 'Read') b('.foot .btn').click();
        else {
          const opt = side.querySelector('.opt:not(:disabled)');
          if (opt) opt.click(); else side.querySelector('.tiles .tile:not(:disabled)')?.click();
          b('[data-a="check"]')?.click();
        }
        await sleep(40);
      }`, `document.querySelector('.ac-side .ph').textContent === 'Done' && JSON.parse(localStorage.getItem('cpptrain:app:done') || '[]').includes('f-arith')`);
    await flow('the theme switch cycles and is remembered', 'index.html', `
      const b = document.getElementById('theme'); b.click(); await sleep(50);`,
      `!!document.documentElement.dataset.theme && localStorage.getItem('cpptrain:theme') === JSON.stringify(document.documentElement.dataset.theme)`);
  }
} catch (e) {
  fail('smoke test', e.message);
} finally {
  await closeBrowser();
  stopBrowser();
  site.close();
  await sleep(500);
  try { rmSync(tmp, { recursive: true, force: true, maxRetries: 10, retryDelay: 200 }); } catch { /* the OS cleans its temp folder */ }
}

if (failures.length) { console.error(`\n${failures.length} problem(s)`); process.exit(1); }
console.log('\nsmoke test passed');
process.exit(0);                                         // the DevTools socket would keep Node waiting
