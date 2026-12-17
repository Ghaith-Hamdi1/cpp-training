// Headless Edge or Chrome for the tools that drive the site (build-lessons-pdf, smoke-site), over the DevTools protocol.
// The browser picks a free debugging port (so a stray browser can never be in the way), runs on a throwaway profile,
// and is shut down for good: Edge's launcher can hand over to another process, so kill() alone may leave it running.
import { existsSync, mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
import { spawn, spawnSync } from 'node:child_process';

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

/** The browser to use: BROWSER, else Edge or Chrome where they usually are. */
export const browserPath = () => process.env.BROWSER || ['C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', 'C:/Program Files/Microsoft/Edge/Application/msedge.exe',
  'C:/Program Files/Google/Chrome/Application/chrome.exe', '/usr/bin/google-chrome', '/usr/bin/chromium', '/usr/bin/chromium-browser'].find(existsSync);

/**
 * Starts the browser and connects to its page. Resolves to { ws, close }: ws is the open DevTools socket of the page,
 * close() ends the browser and removes its profile (also run if the process exits early).
 * @param {string} name a short name for the temp profile folder
 */
export async function launchBrowser(name) {
  const exe = browserPath();
  if (!exe) throw new Error('No Edge or Chrome found; set BROWSER to its path');
  const tmp = mkdtempSync(join(tmpdir(), name + '-'));
  const profile = join(tmp, 'profile');
  const proc = spawn(exe, ['--headless', '--disable-gpu', '--no-first-run', '--no-sandbox', '--remote-debugging-port=0', `--user-data-dir=${profile}`, 'about:blank'], { stdio: 'ignore' });
  let port = 0, closed = false;
  const kill = () => {
    if (process.platform === 'win32') spawnSync('taskkill', ['/PID', String(proc.pid), '/T', '/F'], { stdio: 'ignore' });
    else proc.kill('SIGKILL');
  };
  process.on('exit', kill);
  const close = async () => {
    if (closed) return;
    closed = true;
    if (port) {
      try {                                                // ask it to quit: this reaches the real browser process
        const v = await (await fetch(`http://127.0.0.1:${port}/json/version`, { signal: AbortSignal.timeout(2000) })).json();
        const b = new WebSocket(v.webSocketDebuggerUrl);
        await Promise.race([new Promise((r) => (b.onopen = r)), sleep(3000)]);
        b.send(JSON.stringify({ id: 1, method: 'Browser.close' }));
        await sleep(1000);
        b.close();
      } catch { /* already gone */ }
    }
    kill();
    await sleep(500);
    try { rmSync(tmp, { recursive: true, force: true, maxRetries: 10, retryDelay: 200 }); } catch { /* the OS cleans its temp folder */ }
  };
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
    await Promise.race([new Promise((r) => (ws.onopen = r)), sleep(10000).then(() => { throw new Error('connecting to the browser timed out'); })]);
    return { ws, close };
  } catch (e) {
    await close();
    throw e;
  }
}
